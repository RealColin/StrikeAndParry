package realcolin.strikeandparry.combat.target;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;

import java.util.List;
import java.util.Optional;

public record Direct(double reach) implements Targeting {

    public Direct {
        if (!Double.isFinite(reach) || reach < 0.0)
            throw new IllegalArgumentException("Invalid reach for Direct");
    }

    @Override
    public List<Entity> getTargets(LivingEntity attacker) {
        if (reach == 0.0)
            return List.of();

        var origin = attacker.getEyePosition();
        var end = origin.add(attacker.getLookAngle().scale(reach));
        var blockHit = attacker.level().clip(new ClipContext(
                origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, attacker
        ));
        var blocked = blockHit.getType() == HitResult.Type.BLOCK;
        var blockDistanceSqr = blocked ? origin.distanceToSqr(blockHit.getLocation()) : Double.POSITIVE_INFINITY;
        var searchEnd = blocked ? blockHit.getLocation() : end;

        // Padding keeps axis-aligned segments searchable without enlarging target hitboxes.
        var searchBox = new AABB(origin, searchEnd).inflate(1e-7);
        var candidates = attacker.level().getEntities(attacker, searchBox,
                target -> canTarget(attacker, target));

        Entity nearestTarget = null;
        var nearestDistanceSqr = Double.POSITIVE_INFINITY;
        for (var target : candidates) {
            var box = target.getBoundingBox();
            var intersection = box.contains(origin) ? Optional.of(origin) : box.clip(origin, end);
            if (intersection.isEmpty())
                continue;

            var distanceSqr = origin.distanceToSqr(intersection.get());
            // A block wins a tie, so entities at or behind its surface cannot be hit.
            if (distanceSqr >= blockDistanceSqr || distanceSqr >= nearestDistanceSqr)
                continue;

            nearestTarget = target;
            nearestDistanceSqr = distanceSqr;
        }

        return nearestTarget == null ? List.of() : List.of(nearestTarget);
    }

    @Override
    public boolean canTarget(LivingEntity attacker, Entity target) {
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
}
