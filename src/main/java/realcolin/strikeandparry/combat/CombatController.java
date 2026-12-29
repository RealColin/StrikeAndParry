package realcolin.strikeandparry.combat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.decoration.Cushion;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.neoforge.network.PacketDistributor;
import realcolin.strikeandparry.StrikeandParry;
import realcolin.strikeandparry.network.PlayAnimationPayload;
import realcolin.strikeandparry.util.BlockBreakingReset;

public class CombatController {

    public static void startAttack(LivingEntity attacker) {
        if (!attacker.isAlive() || attacker.isSpectator())
            return;

        var state = attacker.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT);
        var attackSpeed = attacker.getAttributeValue(Attributes.ATTACK_SPEED);
        var attackSet = AttackSets.resolve(attacker);

        var started = state.startAttack(attackSpeed, attackSet, attacker);
        if (!started)
            return;

        // make sure attacker speed is slowed during the attack
        syncAttackMovement(attacker, state);

        // don't let player break blocks and attack at the same time
        if (attacker instanceof ServerPlayer player)
            ((BlockBreakingReset) player.gameMode).strikeandparry$resetBlockBreaking();

        var animSpeed = 20.0 / state.getAttackDurationTicks();
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(attacker, new PlayAnimationPayload(attacker.getId(), state.getAttack().id(), animSpeed));
    }

    public static void startParry(LivingEntity parryer) {
        if (!parryer.isAlive() || parryer.isSpectator())
            return;

        var state = parryer.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT);

        var started = state.startParry(parryer);
        if (!started)
            return;

        // sync movement here

        if (parryer instanceof ServerPlayer player)
            ((BlockBreakingReset) player.gameMode).strikeandparry$resetBlockBreaking();

        PacketDistributor.sendToPlayersTrackingEntityAndSelf(parryer, new PlayAnimationPayload(parryer.getId(), "parry", 1.0));
    }

    public static void stopParry(LivingEntity parryer) {
        if (!parryer.isAlive() || parryer.isSpectator())
            return;

        var state = parryer.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT);
        var stopped = state.stopParry(parryer);
        if (!stopped)
            return;

        // return the animation back to idle or something
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(parryer, new PlayAnimationPayload(parryer.getId(), "idle_pose", 1.0));

    }

    public static void tickCombat(LivingEntity entity) {
        var state = entity.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT);

        if (!entity.isAlive() || entity.isSpectator()) {
            state.reset();
            syncAttackMovement(entity, state);
            return;
        }

        // Keep these through the damage tick, even if tickAttack finishes and clears the state.
        var weapon = state.getWeapon();
        var slot = state.getAttackSlot();
        if (state.isActing() && !matchesAttackWeapon(entity, weapon, slot)) {
            state.interruptDamage();
            stopParry(entity);
        }

        var attack = state.getAttack();
        var result = state.tick();
        syncAttackMovement(entity, state);
        switch (result) {
            case CombatState.TickResult.NONE -> {}
            case CombatState.TickResult.ATTACK -> {
                if (attack == null)
                    return;

                applyAttack(entity, attack, weapon, slot);
            }
        }
    }

    private static void syncAttackMovement(LivingEntity entity, CombatState state) {
        if (!(entity instanceof ServerPlayer player))
            return;

        var acting = state.isActing();
        if (player.getData(StrikeandParry.ATTACK_MOVEMENT_SLOWED) != acting)
            player.setData(StrikeandParry.ATTACK_MOVEMENT_SLOWED, acting);

        if (acting)
            player.setSprinting(false);
    }

    private static boolean matchesAttackWeapon(LivingEntity attacker, ItemStack weapon, int slot) {
        if (attacker instanceof Player player && player.getInventory().getSelectedSlot() != slot)
            return false;

        return attacker.getMainHandItem() == weapon;
    }

    private static void applyAttack(LivingEntity attacker, Attack attack, ItemStack weapon, int slot) {
        var targets = attack.targeting().getTargets(attacker);

        for (var target : targets) {
            if (!matchesAttackWeapon(attacker, weapon, slot)) {
                attacker.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT).interruptDamage();
                return;
            }

            applyDamage(attacker, target, attack);
        }
    }

    private static void applyDamage(LivingEntity attacker, Entity target, Attack attack) {
        if (!(attacker.level() instanceof ServerLevel level)
                || !attack.targeting().canTarget(attacker, target)
                || !canDamage(attacker, target))
            return;

        var damage = (float)(attacker.getAttributeValue(Attributes.ATTACK_DAMAGE) * attack.damageMultiplier());

        var stack = attacker.getMainHandItem();
        var stackDamageSource = stack.getDamageSource(attacker);
        var bonusDamage = stack.getItem().getAttackDamageBonus(target, damage, stackDamageSource);
        var modifiedDamage = EnchantmentHelper.modifyDamage(level, stack, target, stackDamageSource, damage);

        if (!target.hurtServer(level, stackDamageSource, modifiedDamage + bonusDamage))
            return;

        var livingTarget = target instanceof LivingEntity living ? living : null;
        var itemHurtEnemy = livingTarget != null && stack.hurtEnemy(livingTarget, attacker);
        EnchantmentHelper.doPostAttackEffectsWithItemSource(level, target, stackDamageSource, stack);

        if (itemHurtEnemy && !stack.isEmpty())
            stack.postHurtEnemy(livingTarget, attacker);
    }

    private static boolean canDamage(LivingEntity attacker, Entity target) {
        if (!(attacker.level() instanceof ServerLevel level))
            return false;

        if (!level.getWorldBorder().isWithinBounds(target.blockPosition()))
            return false;

        if (attacker instanceof Player player) {
            if (target instanceof Player targetPlayer && !player.canHarmPlayer(targetPlayer))
                return false;

            // Mirrors the permission checks normally performed by skipAttackInteraction,
            // without calling that method: it can actually break attached decorations.
            if (target instanceof BlockAttachedEntity attached) {
                if (!level.mayInteract(player, attached.getPos()))
                    return false;
            } else if (target instanceof ArmorStand && !level.mayInteract(player, target.blockPosition())) {
                return false;
            }

            if ((target instanceof Cushion || target instanceof ArmorStand) && !player.mayBuild())
                return false;
        }

        return true;
    }
}
