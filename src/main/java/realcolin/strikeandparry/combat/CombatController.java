package realcolin.strikeandparry.combat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import realcolin.strikeandparry.Constants;
import realcolin.strikeandparry.StrikeandParry;
import realcolin.strikeandparry.dev.ParryTestMannequin;
import realcolin.strikeandparry.network.PlayAnimationPayload;
import realcolin.strikeandparry.util.BlockBreakingReset;

public class CombatController {
    private static final float BLOCK_DAMAGE_MULTIPLIER = 0.5F;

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

        playTimedAnimation(attacker, state, state.getAttack().id());
    }

    private static void playTimedAnimation(LivingEntity entity, CombatState state, String animation) {
        var speed = 20.0 / state.getActionDurationTicks();
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, new PlayAnimationPayload(entity.getId(), animation, speed));
    }

    public static void startParry(LivingEntity parryer) {
        if (!parryer.isAlive() || parryer.isSpectator())
            return;

        var state = parryer.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT);

        var started = state.startParry(parryer);
        if (!started)
            return;

        syncAttackMovement(parryer, state);

        if (parryer instanceof ServerPlayer player)
            ((BlockBreakingReset) player.gameMode).strikeandparry$resetBlockBreaking();

        PacketDistributor.sendToPlayersTrackingEntityAndSelf(parryer, new PlayAnimationPayload(parryer.getId(), "parry", 1.0));
    }

    public static void stopParry(LivingEntity parryer) {
        if (!parryer.isAlive() || parryer.isSpectator())
            return;

        var state = parryer.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT);
        var stopped = state.stopParry(parryer.level().getGameTime());
        if (!stopped)
            return;

        syncAttackMovement(parryer, state);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(parryer, new PlayAnimationPayload(parryer.getId(), "idle_pose", 1.0));
    }

    public static void tickCombat(LivingEntity entity) {
        var state = entity.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT);

        if (!entity.isAlive() || entity.isSpectator()) {
            state.reset();
            syncAttackMovement(entity, state);
            return;
        }

        // A one-tick attack can finish and clear the state on its damage tick.
        var weapon = state.getWeapon();
        var slot = state.getAttackSlot();
        if (state.isActing() && state.getCurrentAction() != CombatAction.STAGGER
                && !matchesWeapon(entity, weapon, slot)) {
            state.interruptDamage();
            stopParry(entity);
        }

        var attack = state.getAttack();
        var result = state.tick(entity.level().getGameTime());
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

    private static boolean matchesWeapon(LivingEntity entity, ItemStack weapon, int slot) {
        if (entity instanceof Player player && player.getInventory().getSelectedSlot() != slot)
            return false;

        return entity.getMainHandItem() == weapon;
    }

    private static void applyAttack(LivingEntity attacker, Attack attack, ItemStack weapon, int slot) {
        var targets = attack.targeting().getTargets(attacker);

        for (var target : targets) {
            if (!matchesWeapon(attacker, weapon, slot)) {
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

        var livingTarget = target instanceof LivingEntity living ? living : null;
        var defense = livingTarget == null ? CombatAction.IDLE : defenseAgainst(livingTarget, attacker);
        if (defense == CombatAction.PARRY) {
            Constants.LOGGER.debug("Attack was parried");
            level.playSound(null, target, SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.55F, 1.7F);
            staggerAttacker(attacker);
            ParryTestMannequin.onSuccessfulParry(livingTarget, attacker);
            return;
        }

        var damage = (float)(attacker.getAttributeValue(Attributes.ATTACK_DAMAGE) * attack.damageMultiplier());
        var stack = attacker.getMainHandItem();
        var stackDamageSource = stack.getDamageSource(attacker);
        var bonusDamage = stack.getItem().getAttackDamageBonus(target, damage, stackDamageSource);
        var modifiedDamage = EnchantmentHelper.modifyDamage(level, stack, target, stackDamageSource, damage);

        var totalDamage = modifiedDamage + bonusDamage;
        if (defense == CombatAction.BLOCK) {
            totalDamage *= BLOCK_DAMAGE_MULTIPLIER;
            Constants.LOGGER.debug("Attack was blocked ({} damage before armor)", totalDamage);
            level.playSound(null, target, SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8F, 1.0F);
        }

        if (!target.hurtServer(level, stackDamageSource, totalDamage))
            return;

        var itemHurtEnemy = livingTarget != null && stack.hurtEnemy(livingTarget, attacker);
        EnchantmentHelper.doPostAttackEffectsWithItemSource(level, target, stackDamageSource, stack);

        if (itemHurtEnemy && !stack.isEmpty())
            stack.postHurtEnemy(livingTarget, attacker);
    }

    private static CombatAction defenseAgainst(LivingEntity defender, LivingEntity attacker) {
        var state = defender.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT);
        var action = state.getCurrentAction();
        if (action != CombatAction.PARRY && action != CombatAction.BLOCK)
            return CombatAction.IDLE;

        // The attacker may tick before the defender notices a weapon change.
        if (!matchesWeapon(defender, state.getWeapon(), state.getAttackSlot()))
            return CombatAction.IDLE;

        // Use horizontal facing like a shield, so looking up or down doesn't change the arc.
        var forward = Entity.calculateViewVector(0.0F, defender.getYHeadRot());
        var toAttacker = attacker.position().subtract(defender.position());
        return forward.dot(toAttacker) > 0.0 ? action : CombatAction.IDLE;
    }

    private static void staggerAttacker(LivingEntity attacker) {
        // Each target defends independently, but a sweep can only stagger its attacker once.
        var state = attacker.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT);
        if (state.getCurrentAction() == CombatAction.STAGGER)
            return;

        state.stagger(attacker.level().getGameTime());
        syncAttackMovement(attacker, state);
        playTimedAnimation(attacker, state, "stagger");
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
