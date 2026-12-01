package realcolin.strikeandparry.util;

import net.minecraft.world.phys.Vec3;

import java.util.List;

import static realcolin.strikeandparry.util.GjkCollision.EPSILON;
import static realcolin.strikeandparry.util.GjkCollision.EPSILON_SQR;

final class GjkSimplex {

    /* Reduces the newest-first simplex in place and chooses the next search direction. */
    static SimplexResult update(List<SupportPoint> simplex) {
        return switch (simplex.size()) {
            case 2 -> handleLine(simplex);
            case 3 -> handleTriangle(simplex);
            case 4 -> handleTetrahedron(simplex);
            default -> throw new IllegalArgumentException("Expected a simplex of 2 to 4 points");
        };
    }

    /* Finds the origin-facing region of a line, reducing coincident endpoints to one point. */
    private static SimplexResult handleLine(List<SupportPoint> simplex) {
        var pointA = simplex.get(0);
        var a = pointA.difference();
        var pointB = simplex.get(1);
        var b = pointB.difference();

        var ab = b.subtract(a);
        var ao = a.scale(-1.0);

        if (ab.lengthSqr() < EPSILON_SQR) {
            simplex.clear();
            simplex.add(pointA);

            return new SimplexResult(false, ao);
        }

        if (ab.dot(ao) > 0.0) {
            var direction = ab.cross(ao).cross(ab);

            if (direction.lengthSqr() < EPSILON_SQR) {
                var t = ao.dot(ab) / ab.lengthSqr();

                if (t >= 0.0 && t <= 1.0)
                    return new SimplexResult(true, Vec3.ZERO);

                simplex.clear();
                simplex.add(pointB);

                return new SimplexResult(false, b.scale(-1.0));
            }

            return new SimplexResult(false, direction);
        }

        simplex.clear();
        simplex.add(pointA);

        return new SimplexResult(false, ao);
    }

    /* Selects the triangle face or an edge; degenerate triangles fall back to line handling. */
    private static SimplexResult handleTriangle(List<SupportPoint> simplex) {
        var pointA = simplex.get(0);
        var a = pointA.difference();
        var pointB = simplex.get(1);
        var b = pointB.difference();
        var pointC = simplex.get(2);
        var c = pointC.difference();

        var ab = b.subtract(a);
        var ac = c.subtract(a);
        var ao = a.scale(-1.0);

        var abc = ab.cross(ac);

        if (abc.lengthSqr() < EPSILON_SQR) {
            if (ac.lengthSqr() > ab.lengthSqr()) {
                simplex.clear();
                simplex.add(pointA);
                simplex.add(pointC);
            } else {
                simplex.clear();
                simplex.add(pointA);
                simplex.add(pointB);
            }

            return handleLine(simplex);
        }

        var outsideAC = abc.cross(ac);

        if (outsideAC.dot(ao) > 0.0) {
            if (ac.dot(ao) > 0.0) {
                simplex.clear();
                simplex.add(pointA);
                simplex.add(pointC);

                return handleLine(simplex);
            }

            simplex.clear();
            simplex.add(pointA);
            simplex.add(pointB);

            return handleLine(simplex);
        }

        var outsideAB = ab.cross(abc);

        if (outsideAB.dot(ao) > 0.0) {
            simplex.clear();
            simplex.add(pointA);
            simplex.add(pointB);

            return handleLine(simplex);
        }

        var side = abc.dot(ao);

        if (Math.abs(side) < EPSILON)
            return new SimplexResult(true, Vec3.ZERO);

        if (side > 0.0) {
            return new SimplexResult(false, abc);
        }

        simplex.clear();
        simplex.add(pointA);
        simplex.add(pointC);
        simplex.add(pointB);

        return new SimplexResult(false, abc.scale(-1.0));
    }

    /* Selects an outside face or reports containment, reducing degenerate tetrahedra first. */
    private static SimplexResult handleTetrahedron(List<SupportPoint> simplex) {
        var pointA = simplex.get(0);
        var a = pointA.difference();
        var pointB = simplex.get(1);
        var b = pointB.difference();
        var pointC = simplex.get(2);
        var c = pointC.difference();
        var pointD = simplex.get(3);
        var d = pointD.difference();

        var ab = b.subtract(a);
        var ac = c.subtract(a);
        var ad = d.subtract(a);
        var ao = a.scale(-1.0);

        var volume = ab.dot(ac.cross(ad));

        if (Math.abs(volume) < EPSILON) {
            // Prefer the largest usable face; fall back to an edge if every face collapses.
            var abcAreaSqr = ab.cross(ac).lengthSqr();
            var acdAreaSqr = ac.cross(ad).lengthSqr();
            var adbAreaSqr = ad.cross(ab).lengthSqr();

            if (abcAreaSqr >= acdAreaSqr &&
                    abcAreaSqr >= adbAreaSqr &&
                    abcAreaSqr >= EPSILON_SQR) {

                simplex.clear();
                simplex.add(pointA);
                simplex.add(pointB);
                simplex.add(pointC);

                return handleTriangle(simplex);
            }

            if (acdAreaSqr >= adbAreaSqr &&
                    acdAreaSqr >= EPSILON_SQR) {

                simplex.clear();
                simplex.add(pointA);
                simplex.add(pointC);
                simplex.add(pointD);

                return handleTriangle(simplex);
            }

            if (adbAreaSqr >= EPSILON_SQR) {
                simplex.clear();
                simplex.add(pointA);
                simplex.add(pointD);
                simplex.add(pointB);

                return handleTriangle(simplex);
            }

            var abLengthSqr = ab.lengthSqr();
            var acLengthSqr = ac.lengthSqr();
            var adLengthSqr = ad.lengthSqr();

            simplex.clear();
            simplex.add(pointA);

            if (abLengthSqr >= acLengthSqr &&
                    abLengthSqr >= adLengthSqr) {

                simplex.add(pointB);

            } else if (acLengthSqr >= adLengthSqr) {

                simplex.add(pointC);

            } else {

                simplex.add(pointD);
            }

            return handleLine(simplex);
        }

        // Orient each face away from its opposite vertex before testing the origin.
        var abc = ab.cross(ac);

        if (abc.dot(ad) > 0.0)
            abc = abc.scale(-1.0);

        if (abc.dot(ao) > EPSILON) {
            simplex.clear();
            simplex.add(pointA);
            simplex.add(pointB);
            simplex.add(pointC);

            return handleTriangle(simplex);
        }

        var acd = ac.cross(ad);

        if (acd.dot(ab) > 0.0)
            acd = acd.scale(-1.0);

        if (acd.dot(ao) > EPSILON) {
            simplex.clear();
            simplex.add(pointA);
            simplex.add(pointC);
            simplex.add(pointD);

            return handleTriangle(simplex);
        }

        var adb = ad.cross(ab);

        if (adb.dot(ac) > 0.0)
            adb = adb.scale(-1.0);

        if (adb.dot(ao) > EPSILON) {
            simplex.clear();
            simplex.add(pointA);
            simplex.add(pointD);
            simplex.add(pointB);

            return handleTriangle(simplex);
        }

        return new SimplexResult(true, Vec3.ZERO);
    }

    record SimplexResult(boolean containsOrigin, Vec3 direction) {}

    /* Static utility; the caller owns the mutable simplex. */
    private GjkSimplex() {}
}
