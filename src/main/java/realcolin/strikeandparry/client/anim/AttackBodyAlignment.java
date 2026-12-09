package realcolin.strikeandparry.client.anim;

import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.accessors.IAvatarAnimationState;
import com.zigythebird.playeranimcore.animation.AnimationController;
import com.zigythebird.playeranimcore.animation.ExtraAnimationData;
import com.zigythebird.playeranimcore.easing.EasingType;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Pose;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import realcolin.strikeandparry.Constants;

import java.util.Map;
import java.util.WeakHashMap;

public final class AttackBodyAlignment extends AvatarRenderStateModifier {
    private static final float TRANSITION_TICKS = 4;
    private static final ContextKey<Float> FIRST_PERSON_FLIGHT_OFFSET = new ContextKey<>(
            Identifier.fromNamespaceAndPath(Constants.MOD_ID, "first_person_flight_offset"));

    // Separate transitions for local and remote players. Weak keys do not retain
    // entities after they leave the client level.
    private final Map<Avatar, Transition> transitions = new WeakHashMap<>();

    @Override
    public <T extends Avatar & ClientAvatarEntity> void accept(T player, AvatarRenderState state) {
        var layer = PlayerAnimationAccess.getPlayerAnimationLayer(player, Constants.PAL_ID);
        if (!(layer instanceof PlayerAnimationController controller))
            return;

        updateLegBodyYaw(controller, 0);
        updateAim(controller, state);

        if (!player.isAlive() || player.isSpectator() || state.hasPose(Pose.SLEEPING)) {
            transitions.remove(player);
            return;
        }

        var playing = controller.isActive();
        var transition = transitions.get(player);
        var time = player.tickCount + (double) state.partialTick;
        if (transition == null) {
            if (!playing)
                return;

            transition = new Transition(time);
            transitions.put(player, transition);
        }

        var step = (float) Math.max(0, time - transition.lastUpdateTime) / TRANSITION_TICKS;
        // Release base alignment while the torso itself fades, rather than
        // waiting until PAL stops and starting a second return transition.
        transition.weight = playing
                ? Math.min(getReturnWeight(controller), transition.weight + step)
                : Math.max(0, transition.weight - step);
        transition.lastUpdateTime = time;
        if (transition.weight <= 0 && !playing) {
            transitions.remove(player);
            return;
        }

        var headYaw = Mth.rotLerp(state.partialTick, player.yHeadRotO, player.yHeadRot);
        var vanillaBodyYaw = state.bodyRot;
        // This base yaw is shared by the torso and legs, including walking legs.
        state.bodyRot = Mth.rotLerp(transition.weight, state.bodyRot, headYaw);
        updateLegBodyYaw(controller, Mth.wrapDegrees(state.bodyRot - vanillaBodyYaw) * Mth.DEG_TO_RAD);
        // Vanilla head yaw is relative to the body. Recompute it so rotating the
        // body's base does not also turn the head away from its world direction.
        state.yRot = Mth.wrapDegrees(headYaw - state.bodyRot);
        if (state.isUpsideDown)
            state.yRot = -state.yRot;
        updateAim(controller, state);
    }

    private static void updateLegBodyYaw(PlayerAnimationController controller, float radians) {
        for (var i = 0; i < controller.getModifierCount(); i++) {
            if (controller.getModifier(i) instanceof LegMovementModifier modifier) {
                modifier.setBodyYawOffset(radians);
                return;
            }
        }
    }

    private static void updateAim(PlayerAnimationController controller, AvatarRenderState state) {
        for (var i = 0; i < controller.getModifierCount(); i++) {
            if (controller.getModifier(i) instanceof AttackAimModifier modifier) {
                modifier.setAim(state);
                return;
            }
        }
    }

    public static void beginFirstPersonRender(AvatarRenderState state, PoseStack poseStack) {
        state.setRenderData(FIRST_PERSON_FLIGHT_OFFSET, null);
        if (!state.isFallFlying || state.isAutoSpinAttack
                || !(state instanceof IAvatarAnimationState animationState)
                || !animationState.playerAnimLib$isFirstPersonPass())
            return;

        var manager = animationState.playerAnimLib$getAnimManager();
        if (manager == null)
            return;

        var player = manager.getAvatar();
        var layer = PlayerAnimationAccess.getPlayerAnimationLayer(player, Constants.PAL_ID);
        if (!(layer instanceof PlayerAnimationController controller) || !controller.isActive()
                || !controller.isFirstPersonFollowsCamera())
            return;

        // This render state belongs to the first-person pass. Give its hidden
        // body the normal arm layout, anchored at the actual gliding camera.
        // The entity's pose, camera, and third-person render states stay intact.
        var offset = prepareFirstPersonFlightPose(state, player.getEyeHeight(Pose.STANDING));
        poseStack.translate(0, offset, 0);
        state.setRenderData(FIRST_PERSON_FLIGHT_OFFSET, offset);
        updateAim(controller, state);
    }

    static float prepareFirstPersonFlightPose(AvatarRenderState state, float standingEyeHeight) {
        var offset = state.eyeHeight - standingEyeHeight;
        state.eyeHeight = standingEyeHeight;
        state.isFallFlying = false;
        state.shouldApplyFlyingYRot = false;
        state.flyingYRot = 0;
        state.swimAmount = 0;
        state.isVisuallySwimming = false;
        state.isCrouching = false;
        state.pose = Pose.STANDING;
        return offset;
    }

    public static void endFirstPersonRender(AvatarRenderState state, PoseStack poseStack) {
        var offset = state.getRenderData(FIRST_PERSON_FLIGHT_OFFSET);
        if (offset != null) {
            poseStack.translate(0, -offset, 0);
            state.setRenderData(FIRST_PERSON_FLIGHT_OFFSET, null);
        }
    }

    static float getReturnWeight(AnimationController controller) {
        var queued = controller.getCurrentAnimation();
        if (queued == null || !queued.hasEndTick())
            return 1;

        var animation = queued.animation();
        var endTick = animation.data().<Float>get(ExtraAnimationData.END_TICK_KEY).orElse(animation.length());
        return returnWeight(controller.getAnimationTicks(), endTick, animation.length());
    }

    static float returnWeight(float tick, float endTick, float length) {
        if (tick <= endTick)
            return 1;
        if (length <= endTick)
            return 0;

        var progress = Math.clamp((tick - endTick) / (length - endTick), 0, 1);
        // Matches PAL's default begin/end-tick interpolation used by our assets.
        return EasingType.EASE_IN_OUT_SINE.apply(1, 0, progress);
    }

    private static final class Transition {
        private double lastUpdateTime;
        private float weight;

        private Transition(double time) {
            lastUpdateTime = time;
        }
    }
}
