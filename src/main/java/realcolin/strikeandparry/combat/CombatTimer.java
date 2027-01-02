package realcolin.strikeandparry.combat;

public class CombatTimer {
    private int currentTick;
    private final int activationTick;
    private final int durationTicks;

    public CombatTimer(int activationTick, int durationTicks) {
        if (activationTick < 1 || durationTicks < activationTick) throw new IllegalArgumentException();
        this.activationTick = activationTick;
        this.durationTicks = durationTicks;
        currentTick = 0;
    }

    public void tick() {
        currentTick++;
    }

    public void reset() {
        currentTick = 0;
    }

    public boolean activated() {
        return currentTick >= activationTick;
    }

    public boolean expired() {
        return currentTick >= durationTicks;
    }

    public int remaining() {
        return Math.max(durationTicks - currentTick, 0);
    }

    public int untilActivated() {
        return Math.max(activationTick - currentTick, 0);
    }

    public int getDurationTicks() {
        return durationTicks;
    }
}
