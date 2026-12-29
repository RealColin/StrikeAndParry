package realcolin.strikeandparry.combat;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class CombatState {

    // generic state
    private CombatAction currentAction = CombatAction.IDLE;
    private int actionTick = 0;
    private int actionDurationTicks = 0;
    private ItemStack attackWeapon = ItemStack.EMPTY;
    private int attackSlot = -1;


    // attack specific state
    private int damageTick = 0;
    private String attackSetId = null;
    private Attack activeAttack = null;
    private int sequenceIndex = 0;
    private int ticksUntilSequenceReset = 0;

    // parry specific state

    // do I even need this? why is this here?
    public CombatState() {

    }

    public boolean startAttack(double attackSpeed, AttackSet attackSet, LivingEntity attacker) {
        if (currentAction != CombatAction.IDLE) return false;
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
        if (currentAction != CombatAction.IDLE) return false;

        this.attackWeapon = parryer.getMainHandItem();
        this.attackSlot = parryer instanceof Player player ? player.getInventory().getSelectedSlot() : -1;

        this.actionDurationTicks = 10;
        this.damageTick = 5;

        this.actionTick = 0;
        this.currentAction = CombatAction.PARRY_WINDUP;

        return true;
    }

    public boolean stopParry(LivingEntity parryer) {
        if ((currentAction != CombatAction.PARRY_WINDUP)
                && (currentAction != CombatAction.PARRY)
                && (currentAction != CombatAction.BLOCK))
            return false;

        // reset the action stuff
        this.currentAction = CombatAction.IDLE;
        this.actionDurationTicks = 0;
        this.damageTick = 0;
        this.actionTick = 0;
        this.attackWeapon = ItemStack.EMPTY;
        this.attackSlot = -1;

        return true;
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
            if (currentAction == CombatAction.ATTACK)
                finishAttack();
            else if (currentAction == CombatAction.PARRY)
                currentAction = CombatAction.BLOCK;
        }

//        if (currentAction == CombatAction.ATTACK_WINDUP && actionTick >= damageTick) {
//            currentAction = CombatAction.ATTACK;
//            result = TickResult.ATTACK;
//        }
//
//        if (actionTick >= actionDurationTicks) {
//            // change this to something else
//            finishAttack();
//        }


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

        // attack specific
        damageTick = 0;
        activeAttack = null;
    }

    private void finishAttack() {
        currentAction = CombatAction.IDLE;
        actionTick = 0;
        actionDurationTicks = 0;
        damageTick = 0;
        activeAttack = null;
        attackWeapon = ItemStack.EMPTY;
        attackSlot = -1;
        sequenceIndex++;
    }

    public Attack getAttack() {
        return this.activeAttack;
    }

    public int getAttackDurationTicks() {
        return this.actionDurationTicks;
    }

    public boolean isActing() {
        return currentAction != CombatAction.IDLE;
    }

    public ItemStack getWeapon() {
        return attackWeapon;
    }

    int getAttackSlot() {
        return attackSlot;
    }

    public void reset() {
        this.currentAction = CombatAction.IDLE;
        this.actionTick = 0;
        this.actionDurationTicks = 0;
        this.damageTick = 0;
        sequenceIndex = 0;
        attackSetId = null;
        activeAttack = null;
        attackWeapon = ItemStack.EMPTY;
        attackSlot = -1;
        ticksUntilSequenceReset = 0;
    }

    public enum TickResult {
        NONE,
        ATTACK
    }
}
