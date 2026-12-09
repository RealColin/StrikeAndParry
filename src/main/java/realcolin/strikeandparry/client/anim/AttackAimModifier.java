package realcolin.strikeandparry.client.anim;

import com.zigythebird.playeranimcore.animation.AnimationData;
import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractModifier;
import com.zigythebird.playeranimcore.bones.PlayerAnimBone;
import com.zigythebird.playeranimcore.math.Vec3f;
import com.zigythebird.playeranimcore.util.MatrixUtil;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class AttackAimModifier extends AbstractModifier {
    private static final float TRANSITION_TICKS = 4;
    private static final float TORSO_PITCH_SHARE = 0.35F;
    private static final float MAX_TORSO_PITCH = 30 * Mth.DEG_TO_RAD;

    private final Avatar player;
    private double lastUpdateTime = Double.NaN;
    private float weight;
    private final Quaternionf aim = new Quaternionf();
    private final Quaternionf cameraAim = new Quaternionf();
    private boolean fallFlying;
    private boolean cameraFollowsPitch;

    public AttackAimModifier(Avatar player) {
        this.player = player;
    }

    void setAim(float pitchDegrees, float relativeYawDegrees) {
        var pitch = Mth.clamp(pitchDegrees, -90, 90) * Mth.DEG_TO_RAD;
        var yaw = relativeYawDegrees * Mth.DEG_TO_RAD;
        aim.set(aimRotation(pitch, yaw));
        cameraAim.rotationY(yaw).rotateX(pitch);
        fallFlying = false;
    }

    void setAim(AvatarRenderState state) {
        setAim(state.xRot, state.yRot);
        fallFlying = state.isFallFlying;
        if (fallFlying) {
            var flightPitch = state.isAutoSpinAttack ? 0 : state.fallFlyingScale() * (-90 - state.xRot);
            var flightYaw = state.shouldApplyFlyingYRot ? state.flyingYRot : 0;
            aim.set(flightAim(state.xRot * Mth.DEG_TO_RAD, state.yRot * Mth.DEG_TO_RAD,
                    flightPitch * Mth.DEG_TO_RAD, flightYaw));
        }
    }

    @Override
    public void setupAnim(AnimationData state) {
        // Save unscaled render time before the inner speed modifier changes it.
        var time = player.tickCount + (double) state.getPartialTick();
        var controller = getController();
        cameraFollowsPitch = state.isFirstPersonPass() && controller != null && controller.isFirstPersonFollowsCamera();
        super.setupAnim(state);

        var target = controller != null && controller.getCurrentAnimation() != null
                && player.isAlive() && !player.isSpectator() && !player.isSleeping()
                ? AttackBodyAlignment.getReturnWeight(controller) : 0;
        var step = Double.isNaN(lastUpdateTime) ? 0 : (float) Math.max(0, time - lastUpdateTime) / TRANSITION_TICKS;
        weight = Math.min(target, weight + step);
        lastUpdateTime = time;
    }

    @Override
    public void get3DTransform(PlayerAnimBone bone) {
        super.get3DTransform(bone);
        if (weight <= 0 || (cameraFollowsPitch && !fallFlying))
            return;

        var controller = getController();
        if (controller == null)
            return;

        var correction = new Quaternionf(aim);
        // PAL already adds camera yaw/pitch in first person. During flight only
        // the remaining correction for Minecraft's prone/banked root is needed.
        if (cameraFollowsPitch)
            correction.set(cameraAim).invert().mul(aim);
        var weighted = new Quaternionf().slerp(correction, weight);
        applyAim(bone, controller.getBonePosition(bone.getName()), weighted);
    }

    static void applyPitch(PlayerAnimBone bone, Vec3f pivot, float pitch, float yaw) {
        applyAim(bone, pivot, aimRotation(pitch, yaw));
    }

    static Quaternionf flightAim(float pitch, float relativeYaw, float flightPitch, float flightYaw) {
        // Inverse of AvatarRenderer's flight rotations in PAL/model coordinates,
        // followed by the desired look frame. Rotation order matters when banking.
        return new Quaternionf().rotationY(flightYaw).rotateX(flightPitch).rotateY(relativeYaw).rotateX(pitch);
    }

    static void applyAim(PlayerAnimBone bone, Vec3f pivot, Quaternionf rotation) {
        var name = bone.getName();
        var arm = name.equals("left_arm") || name.equals("right_arm");
        var head = name.equals("head");
        // PAL's cape and wing layers already inherit the torso transform. Adding
        // the same tilt to their local bones moves/rotates the attachments twice.
        if (!arm && !head && !name.equals("torso"))
            return;

        var angle = 2 * (float) Math.acos(Math.clamp(Math.abs(rotation.w), 0, 1));
        var torsoShare = angle > 0 ? Math.min(TORSO_PITCH_SHARE, MAX_TORSO_PITCH / angle) : 0;
        // Tilt around the waist in the look direction, before the animation's
        // authored torso twist. Legs and the root body transform remain intact.
        var torsoRotation = new Quaternionf().slerp(rotation, torsoShare);
        var matrix = new Matrix4f().translation(0, 12, 0).rotate(torsoRotation).translate(0, -12, 0);
        if (arm) {
            // Shoulder positions follow the torso; the remaining pitch rotates
            // each arm around its own shoulder. Held items already follow arms.
            matrix.translate(pivot.x(), pivot.y(), -pivot.z())
                    .rotate(new Quaternionf(torsoRotation).invert().mul(rotation))
                    .translate(-pivot.x(), -pivot.y(), pivot.z());
        }

        var headRotation = head ? new Vector3f(bone.rotation) : null;
        MatrixUtil.applyMatrixToBone(bone, matrix, pivot);
        // Move the neck with the chest, keeping the head's existing look angle.
        if (headRotation != null)
            bone.rotation.set(headRotation);
    }

    private static Quaternionf aimRotation(float pitch, float yaw) {
        return new Quaternionf().rotationY(yaw).rotateX(pitch).rotateY(-yaw);
    }
}
