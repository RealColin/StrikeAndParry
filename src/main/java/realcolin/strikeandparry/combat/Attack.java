package realcolin.strikeandparry.combat;

import realcolin.strikeandparry.combat.target.Targeting;

public record Attack(
        String id,
        double windupRatio,
        double damageMultiplier,
        int guardDamage,
        Targeting targeting
) {
    public Attack {
        if (guardDamage < 0)
            throw new IllegalArgumentException("Guard damage must be non-negative");
    }
}
