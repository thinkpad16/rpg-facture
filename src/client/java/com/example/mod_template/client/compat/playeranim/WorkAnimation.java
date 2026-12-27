package com.example.mod_template.client.compat.playeranim;

import com.example.mod_template.client.craft.WorkPoses;
import com.example.mod_template.craft.WorkPose;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

/**
 * The master's work as a layer of Player Animation Lib: arms and head move into the pose, follow it and ease back.
 * Loaded only when the library is there; first person is left as it is.
 */
public final class WorkAnimation implements IAnimation {

    /** Below the layers of Better Combat and Spell Engine: a blow or a spell is always seen over the work. */
    private static final int PRIORITY = 400;
    private static final float FADE_TICKS = 6f;

    private final AbstractClientPlayer player;
    private WorkPose pose = WorkPose.NONE;
    private int ticks;
    private float shown;
    private float shownBefore;
    private float partial;

    private WorkAnimation(AbstractClientPlayer player) {
        this.player = player;
    }

    public static void register() {
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, stack) -> stack.addAnimLayer(PRIORITY, new WorkAnimation(player)));
    }

    @Override
    public void tick() {
        ticks++;
        shownBefore = shown;
        WorkPose now = WorkPoses.of(player.getId());
        boolean same = now != WorkPose.NONE && (now == pose || shown <= 0f);
        if (same) {
            if (pose != now) {
                pose = now;
                ticks = 0;
            }
            shown = Math.min(1f, shown + 1f / FADE_TICKS);
        } else {
            shown = Math.max(0f, shown - 1f / FADE_TICKS);
        }
    }

    @Override
    public boolean isActive() {
        return shown > 0f || shownBefore > 0f || WorkPoses.of(player.getId()) != WorkPose.NONE;
    }

    @Override
    public void setupAnim(float tickDelta) {
        partial = tickDelta;
    }

    @Override
    public Vec3f get3DTransform(String part, TransformType type, float tickDelta, Vec3f value) {
        if (type != TransformType.ROTATION || pose == WorkPose.NONE) {
            return value;
        }
        float part01 = Mth.lerp(partial, shownBefore, shown);
        float k = part01 * part01 * (3f - 2f * part01);
        float[] to;
        switch (part) {
            case "rightArm" -> to = pose.arm(true, ticks + partial);
            case "leftArm" -> to = pose.arm(false, ticks + partial);
            case "head" -> to = new float[] {Math.max(value.getX(), pose.headDown()), value.getY(), value.getZ()};
            default -> to = null;
        }
        if (to == null || k <= 0f) {
            return value;
        }
        return new Vec3f(Mth.lerp(k, value.getX(), to[0]), Mth.lerp(k, value.getY(), to[1]), Mth.lerp(k, value.getZ(), to[2]));
    }
}
