package realcolin.strikeandparry.util;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static realcolin.strikeandparry.util.GjkCollision.EPSILON;
import static realcolin.strikeandparry.util.GjkCollision.EPSILON_SQR;

final class GjkOverlapPoint {

    /* Recovers a common point without modifying the simplex or changing the collision decision. */
    static Optional<Vec3> reconstruct(List<SupportPoint> simplex) {
        if (simplex.isEmpty() || simplex.size() > 4)
            return Optional.empty();

        // Try the full simplex first, then all faces, edges, and vertices.
        for (var size = simplex.size(); size >= 1; size--) {
            for (var mask = 1; mask < (1 << simplex.size()); mask++) {
                if (Integer.bitCount(mask) != size)
                    continue;

                var subset = new ArrayList<SupportPoint>(size);
                for (var index = 0; index < simplex.size(); index++) {
                    if ((mask & (1 << index)) != 0)
                        subset.add(simplex.get(index));
                }

                var point = reconstructSimplexPoint(subset);
                if (point.isPresent())
                    return point;
            }
        }

        return Optional.empty();
    }

    /* Solves barycentric weights for the origin within one simplex subset. */
    private static Optional<Vec3> reconstructSimplexPoint(List<SupportPoint> simplex) {
        var weights = new double[simplex.size()];
        var a = simplex.getFirst().difference();

        if (simplex.size() == 1) {
            weights[0] = 1.0;
        } else {
            // Scale edges to make the degeneracy checks independent of world units.
            var edgeScaleSqr = 0.0;
            for (var index = 1; index < simplex.size(); index++) {
                edgeScaleSqr = Math.max(edgeScaleSqr,
                        simplex.get(index).difference().subtract(a).lengthSqr());
            }

            if (!Double.isFinite(edgeScaleSqr) || edgeScaleSqr <= EPSILON_SQR)
                return Optional.empty();

            var inverseScale = 1.0 / Math.sqrt(edgeScaleSqr);
            var ab = simplex.get(1).difference().subtract(a).scale(inverseScale);
            var ao = a.scale(-inverseScale);

            if (simplex.size() == 2) {
                weights[1] = ao.dot(ab) / ab.lengthSqr();
                weights[0] = 1.0 - weights[1];
            } else {
                var ac = simplex.get(2).difference().subtract(a).scale(inverseScale);
                var normal = ab.cross(ac);

                if (simplex.size() == 3) {
                    var areaSqr = normal.lengthSqr();
                    if (areaSqr <= EPSILON_SQR)
                        return Optional.empty();

                    weights[1] = ao.cross(ac).dot(normal) / areaSqr;
                    weights[2] = ab.cross(ao).dot(normal) / areaSqr;
                    weights[0] = 1.0 - weights[1] - weights[2];
                } else {
                    var ad = simplex.get(3).difference().subtract(a).scale(inverseScale);
                    var volume = normal.dot(ad);
                    if (Math.abs(volume) <= EPSILON)
                        return Optional.empty();

                    weights[1] = ao.dot(ac.cross(ad)) / volume;
                    weights[2] = ab.dot(ao.cross(ad)) / volume;
                    weights[3] = normal.dot(ao) / volume;
                    weights[0] = 1.0 - weights[1] - weights[2] - weights[3];
                }
            }
        }

        return validateOverlapPoint(simplex, weights);
    }

    /* Validates the weights and requires both reconstructed points to agree within 1e-7 blocks. */
    private static Optional<Vec3> validateOverlapPoint(List<SupportPoint> simplex, double[] weights) {
        var weightSum = 0.0;
        for (var index = 0; index < weights.length; index++) {
            var weight = weights[index];
            if (!Double.isFinite(weight) || weight < -EPSILON || weight > 1.0 + EPSILON)
                return Optional.empty();

            // Only correct rounding-sized negative weights, then renormalize.
            weights[index] = Math.max(0.0, weight);
            weightSum += weights[index];
        }

        if (!Double.isFinite(weightSum) || Math.abs(weightSum - 1.0) > EPSILON)
            return Optional.empty();

        for (var index = 0; index < weights.length; index++)
            weights[index] /= weightSum;

        // Use local offsets to reduce loss of precision far from the world origin.
        var firstOrigin = simplex.getFirst().firstPoint();
        var secondOrigin = simplex.getFirst().secondPoint();
        var firstPoint = firstOrigin;
        var secondPoint = secondOrigin;
        for (var index = 1; index < simplex.size(); index++) {
            var support = simplex.get(index);
            firstPoint = firstPoint.add(support.firstPoint().subtract(firstOrigin).scale(weights[index]));
            secondPoint = secondPoint.add(support.secondPoint().subtract(secondOrigin).scale(weights[index]));
        }

        var distanceTolerance = 1e-7;
        if (!(firstPoint.subtract(secondPoint).lengthSqr() <= distanceTolerance * distanceTolerance))
            return Optional.empty();

        return Optional.of(firstPoint);
    }

    /* Static utility; reconstruction operates only on the supplied support points. */
    private GjkOverlapPoint() {}
}
