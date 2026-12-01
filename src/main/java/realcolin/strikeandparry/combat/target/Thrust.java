package realcolin.strikeandparry.combat.target;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public record Thrust(double reach, double radius) implements AreaTargeting {

    public Thrust {
        if (!Double.isFinite(reach) || !Double.isFinite(radius) || radius < 0.0 || reach < radius)
            throw new IllegalArgumentException("Invalid dimensions for Thrust");
    }

    @Override
    public Vec3 support(LivingEntity attacker, Vec3 direction) {
        var forward = attacker.getLookAngle().normalize();
        var origin = getOrigin(attacker);

        var length = direction.length();
        var dir = length > 0.0
                ? direction.scale(1.0 / length)
                : forward;

        var centerlineLength = reach - radius;

        var point = direction.dot(forward) >= 0.0
                ? origin.add(forward.scale(centerlineLength))
                : origin;

        return point.add(dir.scale(radius));
    }
}
