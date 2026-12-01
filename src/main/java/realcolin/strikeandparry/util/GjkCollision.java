package realcolin.strikeandparry.util;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Optional;
import java.util.function.Function;

public final class GjkCollision {
    static final double EPSILON = 1e-8;
    static final double EPSILON_SQR = EPSILON * EPSILON;
    private static final int MAX_ITERATIONS = 32;

    /*
     * Checks two convex volumes whose support functions return extreme points in the same coordinate space.
     * The initial direction is a search seed, usually the vector between the volumes' centers.
     * An intersection can have no overlap point if numerical reconstruction fails.
     */
    public static CollisionResult check(Function<Vec3, Vec3> firstSupport,
                                        Function<Vec3, Vec3> secondSupport,
                                        Vec3 initialDirection) {
        var simplex = new ArrayList<SupportPoint>();
        var direction = initialDirection;

        if (direction.lengthSqr() < EPSILON_SQR)
            direction = new Vec3(1.0, 0.0, 0.0);

        var point = support(firstSupport, secondSupport, direction);
        simplex.addFirst(point);
        direction = point.difference().scale(-1.0);

        for (var iteration = 0; iteration < MAX_ITERATIONS; iteration++) {
            if (direction.lengthSqr() < EPSILON_SQR)
                return new CollisionResult(true, GjkOverlapPoint.reconstruct(simplex));

            point = support(firstSupport, secondSupport, direction);
            if (point.difference().dot(direction) < -EPSILON)
                return new CollisionResult(false, Optional.empty());

            simplex.addFirst(point);
            if (simplex.size() > 4)
                throw new IllegalStateException("GJK simplex exceeded 4 points");

            var result = GjkSimplex.update(simplex);
            if (result.containsOrigin())
                return new CollisionResult(true, GjkOverlapPoint.reconstruct(simplex));

            direction = result.direction();
        }

        return new CollisionResult(false, Optional.empty());
    }

    /* Queries opposite directions to obtain a point on the Minkowski difference. */
    private static SupportPoint support(Function<Vec3, Vec3> firstSupport,
                                        Function<Vec3, Vec3> secondSupport,
                                        Vec3 direction) {
        return new SupportPoint(firstSupport.apply(direction), secondSupport.apply(direction.scale(-1.0)));
    }

    /* Holds the intersection decision independently of overlap-point reconstruction. */
    public record CollisionResult(boolean intersects, Optional<Vec3> overlapPoint) {}

    /* Static utility; collision state belongs to each check invocation. */
    private GjkCollision() {}
}
