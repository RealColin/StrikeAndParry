package realcolin.strikeandparry.combat.target;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

public interface Targeting {
    List<Entity> getTargets(LivingEntity attacker);
    double reach();
    boolean canTarget(LivingEntity attacker, Entity target);
}
