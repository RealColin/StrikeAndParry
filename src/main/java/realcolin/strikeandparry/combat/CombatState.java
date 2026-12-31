package realcolin.strikeandparry.combat;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class CombatState {
    public static final int MAX_GUARD = 100;
    private static final int MIN_STAGGER_TICKS = 20;
    private static final int GUARD_REGEN_DELAY_TICKS = 40;
    private static final int GUARD_REGEN_INTERVAL_TICKS = 2;

    private int guard = MAX_GUARD;
    private long nextGuardRegenTick = 0;

    // generic state
    private CombatAction currentAction = CombatAction.IDLE;
    private int actionTick = 0;
    private int actionDurationTicks = 0;
    private long staggerEndsAtTick = 0;
    private ItemStack attackWeapon = ItemStack.EMPTY;
    private int attackSlot = -1;

    // attack specific state
    private int damageTick = 0;
    private String attackSetId = null;
    private Attack activeAttack = null;
    private int sequenceIndex = 0;
    private int ticksUntilSequenceReset = 0;

    public int getGuard() {
        return guard;
    }

    public void setGuard(int guard) {
        var clampedGuard = Mth.clamp(guard, 0, MAX_GUARD);
        if (clampedGuard < this.guard)
            nextGuardRegenTick = 0;
        this.guard = clampedGuard;
    }

    boolean tickGuard(long now) {
        if (guard == MAX_GUARD)
            return false;

        if (nextGuardRegenTick == 0)
            nextGuardRegenTick = now + GUARD_REGEN_DELAY_TICKS;

        if (now < nextGuardRegenTick)
            return false;

        guard++;
        nextGuardRegenTick = now + GUARD_REGEN_INTERVAL_TICKS;
        return true;
    }

    public boolean startAttack(double attackSpeed, AttackSet attackSet, LivingEntity attacker, long now) {
        if (isActing(now)) return false;
        if (attackSpeed <= 0.0) return false;

        if (!attackSet.id().equals(attackSetId)) {
            attackSetId = attackSet.id();
            sequenceIndex = 0;
        }

        this.activeAttack = attackSet.get(sequenceIndex);
        this.attackWeapon = attacker.getMainHandItem();
        this.attackSlot = attacker instanceof Player player ? player.getInventory().getSelectedSlot() : -1;

        double windup = activeAttack.windupRatio();

        // figure out how many ticks the attack will last, and at which tick damage is applied
        this.actionDurationTicks = Math.max(1, Mth.floor((20.0 / attackSpeed)));
        this.damageTick = Math.max(1, Mth.floor(this.actionDurationTicks * windup));

        // then, finalize the state
        this.actionTick = 0;
        this.currentAction = CombatAction.ATTACK_WINDUP;
        ticksUntilSequenceReset = 40;

        return true;
    }

    public boolean startParry(LivingEntity parryer) {
        if (currentAction != CombatAction.IDLE || guard == 0) return false;

        var set = AttackSets.resolve(parryer);
        if (set == AttackSets.PUNCH) return false;

        this.attackWeapon = parryer.getMainHandItem();
        this.attackSlot = parryer instanceof Player player ? player.getInventory().getSelectedSlot() : -1;

        this.actionDurationTicks = 10;
        this.damageTick = 5;

        this.actionTick = 0;
        this.currentAction = CombatAction.PARRY_WINDUP;

        return true;
    }

    public boolean stopParry() {
        if ((currentAction != CombatAction.PARRY_WINDUP)
                && (currentAction != CombatAction.PARRY)
                && (currentAction != CombatAction.BLOCK))
            return false;

        finishAction();
        return true;
    }

    int stagger(long now) {
        // Break the combo and preserve any longer recovery or existing stagger.
        var duration = Math.max(MIN_STAGGER_TICKS, actionDurationTicks - actionTick);
        var deadline = Math.max(staggerEndsAtTick, now + duration);
        reset();
        staggerEndsAtTick = deadline;
        return (int) (deadline - now);
    }

    public boolean isStaggered(long now) {
        return now < staggerEndsAtTick;
    }

    public TickResult tick() {
        // no ongoing attack or parry, begin cooldown for the attack sequence to reset
        if (currentAction == CombatAction.IDLE) {
            if (ticksUntilSequenceReset > 0) {
                ticksUntilSequenceReset--;

                if (ticksUntilSequenceReset == 0)
                    sequenceIndex = 0;
            }

            return TickResult.NONE;
        }

        if (currentAction == CombatAction.BLOCK)
            return TickResult.NONE;

        actionTick++;
        var result = TickResult.NONE;

        if (actionTick >= damageTick) {
            if (currentAction == CombatAction.ATTACK_WINDUP) {
                currentAction = CombatAction.ATTACK;
                result = TickResult.ATTACK;
            } else if (currentAction == CombatAction.PARRY_WINDUP) {
                currentAction = CombatAction.PARRY;
            }
        }

        if (actionTick >= actionDurationTicks) {
            if (currentAction == CombatAction.ATTACK) {
                sequenceIndex++;
                finishAction();
            } else if (currentAction == CombatAction.PARRY) {
                currentAction = CombatAction.BLOCK;
            }
        }

        return result;
    }

    /** Suppresses pending damage without ending the attack or shortening its recovery. */
    public void interruptDamage() {
        if (currentAction == CombatAction.ATTACK_WINDUP)
            currentAction = CombatAction.ATTACK;
    }

    private void finishAction() {
        currentAction = CombatAction.IDLE;
        actionTick = 0;
        actionDurationTicks = 0;
        damageTick = 0;
        activeAttack = null;
        attackWeapon = ItemStack.EMPTY;
        attackSlot = -1;
    }

    public Attack getAttack() {
        return this.activeAttack;
    }

    public int getActionDurationTicks() {
        return this.actionDurationTicks;
    }

    /** Returns zero when there is no pending attack damage. */
    public int getTicksUntilAttackDamage() {
        return currentAction == CombatAction.ATTACK_WINDUP ? damageTick - actionTick : 0;
    }

    public CombatAction getCurrentAction() {
        return currentAction;
    }

    public boolean isActing(long now) {
        return currentAction != CombatAction.IDLE || isStaggered(now);
    }

    public ItemStack getWeapon() {
        return attackWeapon;
    }

    int getAttackSlot() {
        return attackSlot;
    }

    public void reset() {
        finishAction();
        staggerEndsAtTick = 0;
        sequenceIndex = 0;
        attackSetId = null;
        ticksUntilSequenceReset = 0;
    }

    public enum TickResult {
        NONE,
        ATTACK
    }
}
