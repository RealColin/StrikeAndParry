package realcolin.strikeandparry.client;

import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractFadeModifier;
import com.zigythebird.playeranimcore.animation.layered.modifier.SpeedModifier;
import com.zigythebird.playeranimcore.easing.EasingType;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import realcolin.strikeandparry.Constants;
import realcolin.strikeandparry.network.PlayAnimationPayload;

public class PayloadHandler {
    public static void handlePlayAnimation(PlayAnimationPayload payload, IPayloadContext context) {
        // animation speed must be positive and finite
        if (!Double.isFinite(payload.speed()) || payload.speed() <= 0)
            return;

        var localPlayer = context.player();
        var actingEntity = localPlayer.level().getEntity(payload.entityId());

        // Stop local block breaking when the server plays a combat animation for this player.
        if (localPlayer == actingEntity) {
            if (!localPlayer.isAlive() || localPlayer.isSpectator())
                return;

            var mc = Minecraft.getInstance();
            if (mc.gameMode != null)
                mc.gameMode.stopDestroyBlock();
        }

        // get the anim layer and controller
        if (!(actingEntity instanceof Avatar avatar))
            return;

        var animLayer = PlayerAnimationAccess.getPlayerAnimationLayer(avatar, Constants.PAL_ID);

        if (!(animLayer instanceof PlayerAnimationController controller))
            return;

        // play the animation for the player
        controller.removeModifierIf(modifier -> modifier instanceof SpeedModifier);
        controller.addModifierLast(new SpeedModifier((float)payload.speed()));

        var animID = Identifier.fromNamespaceAndPath(Constants.MOD_ID, payload.attackId());

        if (controller.isActive()) {
            // A deflection needs to interrupt the swing at contact.
            int fadeTicks = payload.attackId().equals("stagger") ? 2 : 7;
            controller.replaceAnimationWithFade(
                    AbstractFadeModifier.standardFadeIn(fadeTicks, EasingType.EASE_IN_OUT_SINE), animID
            );
        } else {
            controller.triggerAnimation(animID);
        }
    }
}
