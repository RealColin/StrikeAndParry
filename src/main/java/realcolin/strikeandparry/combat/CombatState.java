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

    // cleaned up state
    private CombatAction currentAction = CombatAction.IDLE;
    private ItemStack weapon = ItemStack.EMPTY;
    private String attackSetId = null;
    private Attack activeAttack = null;
    private int attackSlot = -1;
    private int sequenceIndex = 0;
    private CombatTimer actionTimer;
    private  CombatTimer staggerTimer;
    private final CombatTimer sequenceTimer = new CombatTimer(40, 40);

    /* Core methods and logic for managing state of combat for an entity */

    public TickResult tick() {
        if (isStaggered()) {
            staggerTimer.tick();
        }

        // no ongoing attack or parry, begin cooldown for the attack sequence to reset
        if (currentAction == CombatAction.IDLE) {
            if (sequenceIndex != 0) {
                sequenceTimer.tick();
                if (sequenceTimer.expired())
                    sequenceIndex = 0;
            }
            return TickResult.NONE;
        }

        if (currentAction == CombatAction.BLOCK)
            return TickResult.NONE;

        actionTimer.tick();
        var result = TickResult.NONE;

        if (actionTimer.activated()) {
            if (currentAction == CombatAction.ATTACK_WINDUP) {
                currentAction = CombatAction.ATTACK;
                result = TickResult.ATTACK;
            } else if (currentAction == CombatAction.PARRY_WINDUP) {
                currentAction = CombatAction.PARRY;
            }
        }

        if (actionTimer.expired()) {
            if (currentAction == CombatAction.ATTACK) {
                sequenceIndex++;
                finishAction();
            } else if (currentAction == CombatAction.PARRY) {
                currentAction = CombatAction.BLOCK;
            }
        }

        return result;
    }

    // TODO revisit whether i can do weapon hand validation here and also add comments and tidy this
    public boolean startAttack(double attackSpeed, AttackSet attackSet, LivingEntity attacker, long now) {
        if (isActing() || attackSpeed <= 0.0) return false;

        if (!attackSet.id().equals(attackSetId)) {
            attackSetId = attackSet.id();
            sequenceIndex = 0;
        }

        this.activeAttack = attackSet.get(sequenceIndex);
        this.weapon = attacker.getMainHandItem();
        this.attackSlot = attacker instanceof Player player ? player.getInventory().getSelectedSlot() : -1;

        var windup = activeAttack.windupRatio();
        var actionDuration = Math.max(1, Mth.floor(20.0 / attackSpeed));
        var damageTick = Math.max(1, Mth.floor(actionDuration * windup));
        this.actionTimer = new CombatTimer(damageTick, actionDuration);
        this.currentAction = CombatAction.ATTACK_WINDUP;
        sequenceTimer.reset();

        return true;
    }

    public boolean startParry(LivingEntity parryer) {
        if (currentAction != CombatAction.IDLE || guard == 0) return false;

        var set = AttackSets.resolve(parryer);
        if (set == AttackSets.PUNCH) return false;

        this.weapon = parryer.getMainHandItem();
        this.attackSlot = parryer instanceof Player player ? player.getInventory().getSelectedSlot() : -1;

        this.actionTimer = new CombatTimer(5, 10);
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

    public void stagger() {
        reset();
        staggerTimer = new CombatTimer(20, 20);
    }

    /* Helper methods */
    private void finishAction() {
        currentAction = CombatAction.IDLE;
        weapon = ItemStack.EMPTY;
        activeAttack = null;
        attackSlot = -1;
        actionTimer = null;
    }

    public void reset() {
        finishAction();
        attackSetId = null;
        sequenceIndex = 0;
        staggerTimer = null;
    }

    // Suppresses pending damage without ending the attack or shortening its recovery.
    public void interruptDamage() {
        if (currentAction == CombatAction.ATTACK_WINDUP)
            currentAction = CombatAction.ATTACK;
    }

    /* Getters */
    public boolean isActing() {
        return currentAction != CombatAction.IDLE || isStaggered();
    }

    public CombatAction getCurrentAction() {
        return currentAction;
    }

    public ItemStack getWeapon() {
        return weapon;
    }

    public Attack getAttack() {
        return this.activeAttack;
    }

    int getAttackSlot() {
        return attackSlot;
    }

    public int getActionDurationTicks() {
        return actionTimer == null ? 0 : actionTimer.getDurationTicks();
    }

    // Returns zero when there is no pending attack damage.
    public int getTicksUntilAttackDamage() {
        return currentAction == CombatAction.ATTACK_WINDUP ? actionTimer.untilActivated() : 0;
    }

    public boolean isStaggered() {
        return staggerTimer != null && !staggerTimer.expired();
    }


    /* Unsorted */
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


    public enum TickResult {
        NONE,
        ATTACK
    }
}
