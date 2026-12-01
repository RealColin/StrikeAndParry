package realcolin.strikeandparry.util;

import net.minecraft.world.phys.Vec3;

record SupportPoint(Vec3 firstPoint, Vec3 secondPoint, Vec3 difference) {

    /* Keeps the original points so overlap reconstruction can recover their common position. */
    SupportPoint(Vec3 firstPoint, Vec3 secondPoint) {
        this(firstPoint, secondPoint, firstPoint.subtract(secondPoint));
    }
}
