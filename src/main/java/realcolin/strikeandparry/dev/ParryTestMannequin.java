package realcolin.strikeandparry.dev;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import realcolin.strikeandparry.Constants;
import realcolin.strikeandparry.combat.CombatController;

/*
 * In a Creative dev world, look straight ahead to summon a sparring partner.
 * /summon minecraft:mannequin ^ ^ ^2 {Tags:["sap_parry_test"],equipment:{mainhand:{id:"minecraft:wooden_axe"}}}
 *
 * The axe hits 12 ticks into the swing. Press parry about 5 ticks after it starts.
 * To remove nearby test mannequins when done, use
 * /kill @e[type=minecraft:mannequin,tag=sap_parry_test,distance=..5]
 */
@EventBusSubscriber(modid = Constants.MOD_ID)
public final class ParryTestMannequin {
    private static final int ATTACK_INTERVAL_TICKS = 40;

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
                || FMLEnvironment.isProduction()
                || mannequin.tickCount % ATTACK_INTERVAL_TICKS != 0
                || !mannequin.entityTags().contains("sap_parry_test"))
            return;

        var player = level.getNearestPlayer(mannequin, 3.0);
        if (player == null || !player.isAlive())
            return;

        mannequin.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
        CombatController.startAttack(mannequin);
    }
}
