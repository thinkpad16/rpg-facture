package com.example.mod_template.client.render;

import com.example.mod_template.alchemy.StationBlockEntity;
import com.example.mod_template.alchemy.brew.HandWork;
import com.example.mod_template.client.alchemy.WorkHand;
import com.example.mod_template.client.alchemy.StationClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import org.jetbrains.annotations.Nullable;

/** The frame of a small station's drawing: turned as the block is and measured in its pixels, its front at z 0. */
abstract class StationRenderer implements BlockEntityRenderer<StationBlockEntity> {

    static final int WHITE = 0xFFFFFFFF;

    @Override
    public final void render(StationBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (be.getLevel() == null) {
            return;
        }
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-switch (be.getBlockState().getValue(HorizontalDirectionalBlock.FACING)) {
            case EAST -> 90f;
            case SOUTH -> 180f;
            case WEST -> 270f;
            default -> 0f;
        }));
        pose.translate(-0.5, 0, -0.5);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        draw(be, partial, pose, buffers, light);
        float[] at = glass();
        if (at != null) {
            hourglass(be, at, partial, pose, buffers, light);
        }
        pose.popPose();
        float[] tag = tag();
        StationClient.over(be, tag[0], tag[1], partial, pose, buffers);
    }

    /** It stands by the block all the time, its sand down while nobody works. */
    private static void hourglass(StationBlockEntity be, float[] at, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        HandWork work = be.work();
        pose.pushPose();
        if (work == null) {
            pose.translate(at[0], at[1], at[2]);
            pose.scale(at[3], at[3], at[3]);
            SandGlass.draw(pose, buffers, 1f, false, 1f, SandGlass.NO_MARKS, 0f, light);
            pose.popPose();
            return;
        }
        float now = work.time() + partial;
        boolean waits = work.turnedAt() < 0;
        float turned = waits ? 1f : ease((now - work.turnedAt()) / 9f);
        pose.translate(at[0], at[1] + Mth.sin(turned * Mth.PI) * 4.6f, at[2]); // high enough to pass over what stands beside it
        pose.scale(at[3], at[3], at[3]);
        if (turned < 1f && StationClient.hands(be)) {
            WorkHand.hold(pose, 0f, 0f, 0f);
        }
        float sand = work.sand(partial);
        float hurry = sand > 0.8f && sand < 1f && work.marks().length == 0 ? 0.4f + 0.4f * Mth.sin(now * 0.6f) : 0f;
        SandGlass.draw(pose, buffers, sand, !waits && sand > 0f, turned, work.marks(), hurry, light);
        pose.popPose();
    }

    /** Where the tag with the step hangs: so far to the left of the block's middle as one looks at it, and so high, in blocks. */
    abstract float[] tag();

    /** Where the hourglass stands: the middle of it, and its size; null where something else tells the time. */
    @Nullable
    abstract float[] glass();

    abstract void draw(StationBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light);

    static float ease(float p) {
        float c = Mth.clamp(p, 0f, 1f);
        return c * c * (3f - 2f * c);
    }
}
