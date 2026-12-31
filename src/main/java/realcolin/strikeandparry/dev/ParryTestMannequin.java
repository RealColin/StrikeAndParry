package realcolin.strikeandparry.dev;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import realcolin.strikeandparry.Constants;
import realcolin.strikeandparry.StrikeandParry;
import realcolin.strikeandparry.combat.CombatAction;
import realcolin.strikeandparry.combat.CombatController;

/*
 * In a Creative dev world, look straight ahead to summon a sparring partner.
 * /summon minecraft:mannequin ^ ^ ^2 {Tags:["sap_parry_test"],equipment:{mainhand:{id:"minecraft:wooden_axe"}}}
 *
 * The axe hits 12 ticks into the swing. Press parry about 5 ticks after it starts.
 * For guard-break follow-ups, use a mannequin that swings again as soon as its recovery ends.
 * /summon minecraft:mannequin ^ ^ ^2 {Tags:["sap_attack_loop"],equipment:{mainhand:{id:"minecraft:wooden_sword"}}}
 *
 * To test getting staggered, summon a defender instead and swing at it with a sword or axe.
 * /summon minecraft:mannequin ^ ^ ^2 {Tags:["sap_parry_defender"],equipment:{mainhand:{id:"minecraft:wooden_sword"}}}
 *
 * To test a follow-up swing, add the counter tag to the defender's summon command.
 * /summon minecraft:mannequin ^ ^ ^2 {Tags:["sap_parry_defender","sap_parry_counter"],equipment:{mainhand:{id:"minecraft:wooden_sword"}}}
 *
 * To remove nearby test mannequins when done, use
 * /kill @e[type=minecraft:mannequin,tag=sap_parry_test,distance=..5]
 * /kill @e[type=minecraft:mannequin,tag=sap_attack_loop,distance=..5]
 * /kill @e[type=minecraft:mannequin,tag=sap_parry_defender,distance=..5]
 */
@EventBusSubscriber(modid = Constants.MOD_ID)
public final class ParryTestMannequin {
    private static final int ATTACK_INTERVAL_TICKS = 40;
    private static final int COUNTER_DELAY_TICKS = 6;
    private static final double TEST_RANGE = 3.0;
    private static final String DEFENDER_TAG = "sap_parry_defender";
    private static final String COUNTER_TAG = "sap_parry_counter";
    private static final Map<Mannequin, CounterAttack> COUNTERS = new WeakHashMap<>();

    @SubscribeEvent
    static void addAttackAttributes(EntityAttributeModificationEvent event) {
        if (FMLEnvironment.isProduction())
            return;

        // Mannequins lack the base player attributes that weapons modify.
        if (!event.has(EntityTypes.MANNEQUIN, Attributes.ATTACK_SPEED))
            event.add(EntityTypes.MANNEQUIN, Attributes.ATTACK_SPEED);
        if (!event.has(EntityTypes.MANNEQUIN, Attributes.ATTACK_DAMAGE))
            event.add(EntityTypes.MANNEQUIN, Attributes.ATTACK_DAMAGE, 1.0);
    }

    // Start after tickCombat so the first windup tick happens next tick.
    @SubscribeEvent(priority = EventPriority.LOW)
    static void attackNearbyPlayer(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mannequin mannequin)
                || !(mannequin.level() instanceof ServerLevel level)
                || FMLEnvironment.isProduction())
            return;

        var tags = mannequin.entityTags();
        var continuous = tags.contains("sap_attack_loop");
        var intervalElapsed = tags.contains("sap_parry_test") && mannequin.tickCount % ATTACK_INTERVAL_TICKS == 0;
        if (continuous ? CombatController.isActing(mannequin) : !intervalElapsed)
            return;

        var player = level.getNearestPlayer(mannequin, TEST_RANGE);
        if (player == null || !player.isAlive())
            return;

        mannequin.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
        CombatController.startAttack(mannequin);
    }

    // Start before tickCombat so the parry windup advances on this tick.
    @SubscribeEvent
    static void parryNearbyPlayer(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Mannequin mannequin)
                || !(mannequin.level() instanceof ServerLevel level)
                || FMLEnvironment.isProduction()
                || !mannequin.entityTags().contains(DEFENDER_TAG))
            return;

        var counter = COUNTERS.get(mannequin);
        if (counter != null) {
            if (level.getGameTime() >= counter.attackTick()) {
                COUNTERS.remove(mannequin);
                if (level.getEntity(counter.attackerId()) instanceof Player player
                        && player.isAlive() && !player.isSpectator()
                        && mannequin.distanceToSqr(player) <= TEST_RANGE * TEST_RANGE) {
                    mannequin.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
                    CombatController.startAttack(mannequin);
                }
            }
            return;
        }

        var state = mannequin.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT);
        if (state.getCurrentAction() == CombatAction.BLOCK) {
            CombatController.stopParry(mannequin);
            return;
        }

        var player = level.getNearestPlayer(mannequin, TEST_RANGE);
        if (player == null || !player.isAlive() || player.isSpectator())
            return;

        mannequin.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
        var ticksUntilHit = player.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT).getTicksUntilAttackDamage();
        // A sword can already be one tick into its windup when the mannequin sees it.
        if (ticksUntilHit >= 5 && ticksUntilHit <= 7)
            CombatController.startParry(mannequin);
    }

    public static void onSuccessfulParry(LivingEntity defender, LivingEntity attacker) {
        if (FMLEnvironment.isProduction()
                || !(defender instanceof Mannequin mannequin)
                || !(attacker instanceof Player)
                || !mannequin.entityTags().contains(DEFENDER_TAG)
                || !mannequin.entityTags().contains(COUNTER_TAG))
            return;

        COUNTERS.put(mannequin, new CounterAttack(attacker.getId(), mannequin.level().getGameTime() + COUNTER_DELAY_TICKS));
        CombatController.stopParry(mannequin);
    }

    private record CounterAttack(int attackerId, long attackTick) {}
}
