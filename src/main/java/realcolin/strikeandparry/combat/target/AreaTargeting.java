package realcolin.strikeandparry.combat.target;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import realcolin.strikeandparry.Constants;
import realcolin.strikeandparry.combat.TargetSelector;
import realcolin.strikeandparry.util.GjkCollision;

import java.util.List;

public interface AreaTargeting extends Targeting {
    Vec3 support(LivingEntity attacker, Vec3 direction);

    @Override
    default boolean canTarget(LivingEntity attacker, Entity target) {
        if (attacker == target || attacker.level() != target.level()
                || !attacker.isAlive() || attacker.isSpectator()
                || !target.isAlive() || target.isSpectator()
                || !target.isAttackable() || !target.isPickable())
            return false;

        // Do not hit the mount carrying the attacker, including nested vehicles.
        if (target.hasIndirectPassenger(attacker))
            return false;

        // Explicitly support damageable combat targets, not dropped items or projectiles.
        return target instanceof LivingEntity
                || target instanceof VehicleEntity
                || target instanceof BlockAttachedEntity
                || target instanceof EndCrystal;
    }

    /* Selects eligible candidates that overlap the attack volume and have an unobstructed hit. */
    @Override
    default List<Entity> getTargets(LivingEntity attacker) {
        var searchBox = attacker.getBoundingBox().inflate(reach());

        var candidates = attacker.level().getEntities(attacker, searchBox,
                target -> canTarget(attacker, target));

        return candidates.stream()
                .filter(target -> hasUnobstructedHit(attacker, target))
                .toList();
    }

    /* Places the attack origin slightly below eye level, matching the existing attack shapes. */
    default Vec3 getOrigin(LivingEntity attacker) {
        return attacker.getEyePosition()
                .subtract(0.0, attacker.getBbHeight() * 0.15, 0.0);
    }

    /* Checks the whole hitbox first, then subdivisions only when its overlap point is obstructed. */
    private boolean hasUnobstructedHit(LivingEntity attacker, Entity target) {
        var box = target.getBoundingBox();
        var collision = checkCollision(attacker, box);
        if (!collision.intersects())
            return false;

        if (collision.overlapPoint().isEmpty()) {
            Constants.LOGGER.debug("Skipping hit from entity {} to {}: overlap-point reconstruction failed",
                    attacker.getId(), target.getId());
            return false;
        }

        if (isUnobstructed(attacker, collision.overlapPoint().get()))
            return true;

        // Preserve the bounded fallback: at most eight extra GJK tests and obstruction rays.
        var center = box.getCenter();
        for (var octant = 0; octant < 8; octant++) {
            var upperX = (octant & 1) != 0;
            var upperY = (octant & 2) != 0;
            var upperZ = (octant & 4) != 0;
            var subBox = new AABB(
                    upperX ? center.x : box.minX,
                    upperY ? center.y : box.minY,
                    upperZ ? center.z : box.minZ,
                    upperX ? box.maxX : center.x,
                    upperY ? box.maxY : center.y,
                    upperZ ? box.maxZ : center.z
            );
            var subCollision = checkCollision(attacker, subBox);
            if (subCollision.intersects() && subCollision.overlapPoint().isPresent()
                    && isUnobstructed(attacker, subCollision.overlapPoint().get()))
                return true;
        }

        return false;
    }

    /* Adapts the attack volume and target box to the geometry-only GJK utility. */
    private GjkCollision.CollisionResult checkCollision(LivingEntity attacker, AABB targetBox) {
        return GjkCollision.check(
                direction -> support(attacker, direction),
                direction -> supportAabb(targetBox, direction),
                targetBox.getCenter().subtract(getOrigin(attacker))
        );
    }

    /* Returns the corner of the target box farthest along the requested direction. */
    private static Vec3 supportAabb(AABB box, Vec3 direction) {
        return new Vec3(
                direction.x >= 0.0 ? box.maxX : box.minX,
                direction.y >= 0.0 ? box.maxY : box.minY,
                direction.z >= 0.0 ? box.maxZ : box.minZ
        );
    }

    /* Tests block collision shapes toward a validated overlap point, ignoring fluids. */
    private boolean isUnobstructed(LivingEntity attacker, Vec3 overlapPoint) {
        var hit = attacker.level().clip(new ClipContext(
                getOrigin(attacker),
                overlapPoint,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                attacker
        ));
        return hit.getType() == HitResult.Type.MISS;
    }
}
