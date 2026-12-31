package realcolin.strikeandparry.combat;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import realcolin.strikeandparry.combat.target.Direct;
import realcolin.strikeandparry.combat.target.Sweep;
import realcolin.strikeandparry.combat.target.Thrust;

import java.util.List;

public final class AttackSets {

    public static AttackSet resolve(LivingEntity entity) {
        if (entity.getMainHandItem().is(ItemTags.SWORDS)) {
            return SWORD;
        } else if (entity.getMainHandItem().is(ItemTags.AXES)) {
            return AXE;
        } else if (entity.getMainHandItem().is(ItemTags.SPEARS)) {
            return SPEAR;
        } else if (entity.getMainHandItem().is(Items.MACE)) {
            return MACE;
        } else if (entity.getMainHandItem().is(ItemTags.PICKAXES)) {
            return PICKAXE;
        } else if (entity.getMainHandItem().is(ItemTags.SHOVELS)) {
            return SHOVEL;
        }

        return PUNCH;
    }

    public static final AttackSet SWORD = new AttackSet(
            "sword",
            List.of(
                    new Attack("horizontal_sweep_1", 0.5, 1.0, 30, new Sweep(3.0, 130.0, 0.6, 0.0)),
                    new Attack("horizontal_sweep_2", 0.5, 1.0, 30, new Sweep(3.0, 130.0, 0.6, 0.0)),
                    new Attack("thrust_1", 0.5, 1.0, 30, new Thrust(3.0, 0.5))
            )
    );

    public static final AttackSet AXE = new AttackSet(
            "axe",
            List.of(
                    new Attack("horizontal_sweep_1", 0.5, 1.0, 50, new Sweep(3.0, 120.0, 0.5, 0.0)),
                    new Attack("horizontal_sweep_3", 0.5, 1.0, 50, new Sweep(3.0, 120.0, 0.5, 0.0))
            )
    );

    public static final AttackSet SPEAR = new AttackSet(
            "spear",
            List.of(
                    new Attack("thrust_2", 0.5, 1.0, 20, new Thrust(3.5, 0.6))
            )
    );

    public static final AttackSet MACE = new AttackSet(
            "mace",
            List.of(
                    new Attack("vertical_sweep_1", 0.5, 1.0, 60, new Sweep(3.0, 140.0, 0.5, 90.0)),
                    new Attack("horizontal_sweep_1", 0.5, 1.0, 60, new Sweep(3.0, 120.0, 0.5, 0.0)),
                    new Attack("horizontal_sweep_2", 0.5, 1.0, 60, new Sweep(3.0, 120.0, 0.5, 0.0))
            )
    );

    public static final AttackSet PICKAXE = new AttackSet(
            "pickaxe",
            List.of(
                    new Attack("vertical_sweep_1", 0.5, 1.0, 10, new Sweep(2.5, 140.0, 0.5, 90.0))
            )
    );

    public static final AttackSet SHOVEL = new AttackSet(
            "shovel",
            List.of(
                    new Attack("vertical_sweep_2", 0.5, 1.0, 10, new Sweep(2.5, 140.0, 0.5, 90.0))
            )
    );

    public static final AttackSet PUNCH = new AttackSet(
            "punch",
            List.of(
                    new Attack("punch", 0.5, 1.0, 0, new Direct(2.0))
            )
    );
}
