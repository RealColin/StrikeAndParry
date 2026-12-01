package realcolin.strikeandparry.combat.target;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;

import java.util.List;

public class Direct implements Targeting {

    @Override
    public List<Entity> getTargets(LivingEntity attacker) {
        return List.of();
    }

    @Override
    public double reach() {
        return 0;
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
