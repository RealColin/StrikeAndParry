package realcolin.strikeandparry.combat;

import realcolin.strikeandparry.combat.target.Targeting;

public record Attack(
        String id,
        double windupRatio,
        double damageMultiplier,
        Targeting targeting
) {
}
