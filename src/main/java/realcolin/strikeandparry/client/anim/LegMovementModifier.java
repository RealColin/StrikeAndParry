package realcolin.strikeandparry.client.anim;

import com.zigythebird.playeranimcore.animation.AnimationData;
import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractModifier;
import com.zigythebird.playeranimcore.bones.PlayerAnimBone;
import com.zigythebird.playeranimcore.math.Vec3f;
import com.zigythebird.playeranimcore.util.MatrixUtil;
import net.minecraft.world.entity.Avatar;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import realcolin.strikeandparry.StrikeandParry;

public final class LegMovementModifier extends AbstractModifier {
    private static final float TRANSITION_TICKS = 4;

    private final Avatar player;
    private double lastUpdateTime = Double.NaN;
    private float attackWeight;
    private boolean mounted;
    private float bodyYawOffset;

    public LegMovementModifier(Avatar player) {
        this.player = player;
    }

    void setBodyYawOffset(float radians) {
        bodyYawOffset = radians;
    }

    @Override
    public void setupAnim(AnimationData state) {
        mounted = player.isPassenger();
        var slowed = player.getData(StrikeandParry.ATTACK_MOVEMENT_SLOWED);
        // Standing players keep the authored leg pose through its normal fade.
        // Only moving players need an early return to the walking animation.
        var keepAttackPose = slowed || !state.isMoving();
        // Read time before SpeedModifier changes the partial tick. Multiple render
        // passes at the same time must not advance the transition again.
        var time = player.tickCount + (double) state.getPartialTick();
        if (mounted) {
            attackWeight = 0;
        } else if (Double.isNaN(lastUpdateTime)) {
            attackWeight = keepAttackPose ? 1 : 0;
        } else {
            var step = (float) Math.max(0, time - lastUpdateTime) / TRANSITION_TICKS;
            attackWeight = keepAttackPose ? Math.min(1, attackWeight + step) : Math.max(0, attackWeight - step);
        }
        lastUpdateTime = time;
        super.setupAnim(state);
    }

    @Override
    public void get3DTransform(PlayerAnimBone bone) {
        var leg = bone.getName().equals("left_leg") || bone.getName().equals("right_leg");
        if (leg && mounted) {
            // The incoming pose already includes Minecraft's seated leg angles.
            // Counter only the attack's shared yaw so feet stay with the mount.
            compensateMountedYaw(bone, bodyYawOffset);
            return;
        }
        if (!leg || attackWeight >= 1) {
            super.get3DTransform(bone);
            return;
        }
        if (attackWeight <= 0)
            return;

        // Keep the incoming vanilla/lower-layer pose, then blend in the complete
        // combat pose, including any crossfade from the previous attack.
        // Both poses retain the shared body-facing adjustment. Only the local
        // leg pose releases early; facing returns with AttackBodyAlignment.
        var animated = new PlayerAnimBone(bone);
        super.get3DTransform(animated);
        var walkingRotation = new Quaternionf().rotationZYX(bone.rotation.z, bone.rotation.y, bone.rotation.x);
        var attackRotation = new Quaternionf().rotationZYX(animated.rotation.z, animated.rotation.y, animated.rotation.x);
        walkingRotation.slerp(attackRotation, attackWeight).getEulerAnglesZYX(bone.rotation);
        bone.position.lerp(animated.position, attackWeight);
        bone.scale.lerp(animated.scale, attackWeight);
    }

    static void compensateMountedYaw(PlayerAnimBone bone, float radians) {
        if (radians == 0)
            return;

        // PAL's pivot X has the opposite sign to PlayerModel's +/-1.9 hip offset.
        // Move the hip and rotate the leg together, preserving the seated pose.
        var pivot = new Vec3f(bone.getName().equals("left_leg") ? -1.9F : 1.9F, 12, 0);
        MatrixUtil.applyMatrixToBone(bone, new Matrix4f().rotationY(-radians), pivot);
    }
}
