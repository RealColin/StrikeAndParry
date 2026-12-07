package realcolin.strikeandparry.client.anim;

import com.zigythebird.playeranim.animation.PlayerAnimResources;
import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranimcore.animation.layered.modifier.FirstPersonOffsetModifier;
import com.zigythebird.playeranimcore.animation.layered.modifier.SpeedModifier;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonConfiguration;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonMode;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import realcolin.strikeandparry.Constants;

public class CombatAnimationController extends PlayerAnimationController {
    public CombatAnimationController(Avatar avatar, AnimationStateHandler animationHandler) {
        super(avatar, animationHandler);

        setFirstPersonMode(FirstPersonMode.THIRD_PERSON_MODEL);
        setFirstPersonFollowsCamera(true);

        setFirstPersonConfiguration(
                new FirstPersonConfiguration()
                        .setShowLeftArm(true)
                        .setShowRightArm(true)
        );

        addModifier(new FirstPersonOffsetModifier(), 0);
    }

    public boolean playAttack(String attackId, double speed) {
        if (!Double.isFinite(speed) || speed <= 0)
            return false;

        var animationId = Identifier.fromNamespaceAndPath(
                Constants.MOD_ID, attackId
        );

        if (!PlayerAnimResources.hasAnimation(animationId))
            return false;

        removeModifierIf(modifier -> modifier instanceof SpeedModifier);
        addModifierLast(new SpeedModifier((float) speed));

        return triggerAnimation(animationId);
    }
}
