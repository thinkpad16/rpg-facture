package com.example.mod_template.client.gather;

import com.example.mod_template.client.alchemy.BrewClient;
import com.example.mod_template.client.alchemy.BrewPaint;
import com.example.mod_template.client.render.PlantMesh;
import com.example.mod_template.client.render.PxBoxes;
import com.example.mod_template.client.render.SandGlass;
import com.example.mod_template.client.render.Sketch;
import com.example.mod_template.gather.DryingRackBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * The bunches on the drying rack: they pale, shrink and curl as they dry. Over each hook stands a small hourglass that
 * runs for as long as its bunch dries; the two rings on it are the moments the bunch is to be turned over.
 */
public final class DryingRackRenderer implements BlockEntityRenderer<DryingRackBlockEntity> {

    private static final float[] MARKS = {1f / 3f, 2f / 3f};
    private static final int HAY = 0xD6A860;
    /** So much lower does every second bunch hang. */
    private static final float STEP = 4.3f;

    public DryingRackRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(DryingRackBlockEntity rack, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Direction facing = rack.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        boolean alongX = facing.getAxis() == Direction.Axis.Z;
        // Whole cycles keep interpolation smooth even in long-running worlds.
        float cycle = ((rack.getLevel() == null ? 0 : rack.getLevel().getGameTime() % 1600L) + partial) * (Mth.TWO_PI / 1600f);
        float phase = (rack.getBlockPos().hashCode() & 255) * (Mth.TWO_PI / 256f);
        for (int h = 0; h < DryingRackBlockEntity.HOOKS; h++) {
            ItemStack stack = rack.stack(h);
            if (stack.isEmpty()) {
                continue;
            }
            float along = DryingRackBlockEntity.along(h) / 16f;
            pose.pushPose();
            pose.translate(alongX ? along : 0.5f, 0, alongX ? 0.5f : along);
            if (!alongX) {
                pose.mulPose(Axis.YP.rotationDegrees(90));
            }
            pose.pushPose();
            pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
            bunch(rack, h, stack, cycle, phase + h * 0.65f, pose, buffers, light);
            boolean curled = rack.curled(h);
            pose.translate(0, 14.5f + 3.2f * 0.52f, 0);
            pose.scale(0.52f, 0.52f, 0.52f);
            float calls = curled ? 0.6f + 0.4f * Mth.sin(cycle * 130) : 0f;
            SandGlass.draw(pose, buffers, rack.dried(h) ? 1f : rack.progress(h), !curled && !rack.dried(h), 1f, MARKS, calls, light);
            pose.popPose();
            if (curled) {
                sign(rack, h, cycle, pose, buffers);
            }
            pose.popPose();
        }
    }

    private static void bunch(DryingRackBlockEntity rack, int h, ItemStack stack, float cycle, float offset, PoseStack pose, MultiBufferSource buffers, int light) {
        boolean curled = rack.curled(h);
        float dry = rack.dried(h) ? 1f : rack.progress(h);
        float breeze = 0.72f + 0.28f * Mth.sin(cycle * 7 + offset);
        float sway = curled ? Mth.sin(cycle * 130 + offset) * 9f : rack.dried(h) ? 0f : Mth.sin(cycle * 20 + offset) * 3.5f * breeze;
        // after each turn it hangs with its other side out
        int turns = rack.turned(h);
        float since = (dry - turns / 3f) * DryingRackBlockEntity.DRY_TICKS / 9f;
        float other = turns == 0 ? 0f : turns - 1 + Mth.clamp(since, 0f, 1f);
        float top = 11.4f;
        if (DryingRackBlockEntity.low(h)) { // a longer string
            top -= STEP;
            PxBoxes.box(pose, buffers.getBuffer(PxBoxes.SOLID), PxBoxes.sprite("white_wool"), -0.2, top - 0.7, -0.2, 0.2, 10.7, 0.2, 0xFFFFFFFF, light);
        }
        pose.pushPose();
        pose.translate(0, top, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(180 + sway)); // hanging head down
        pose.mulPose(Axis.YP.rotationDegrees(180f * other + Mth.cos(cycle * 13 + offset) * 6f * breeze));
        float size = 4.4f * (1f - 0.1f * dry);
        float curl = (curled ? 0.42f : 0.04f) + 0.10f * dry;
        PlantMesh.Bend bend = (u, v, p) -> {
            float x = p[0];
            p[0] = x * (1f - 0.12f * dry - curl * 0.55f * v);
            p[2] -= x * x * curl * 0.55f + v * v * curl * 1.6f;
            p[1] -= v * v * curl * size * 0.28f;
        };
        // the green goes first, then the light
        int tint = PxBoxes.mix(0xFFFFFF, HAY, dry * 0.85f);
        PlantMesh.draw(pose, buffers.getBuffer(PxBoxes.SOLID), Sketch.sprite(stack), 0, 0, 1, 1, size, bend, tint, light);
        pose.popPose();
    }

    /** «Turn it over»: a tag over the glass; how long there is still time for it is seen by the sand. */
    private static void sign(DryingRackBlockEntity rack, int h, float cycle, PoseStack pose, MultiBufferSource buffers) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !BrewClient.hints() || mc.player.distanceToSqr(rack.getBlockPos().getCenter()) > 10 * 10) {
            return;
        }
        // it calls from afar; whoever looks at the rack itself reads the same in the block's own words
        if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(rack.getBlockPos())) {
            return;
        }
        pose.pushPose();
        pose.translate(0, 1.33 + 0.012 * Mth.sin(cycle * 90), 0);
        if (rack.getBlockState().getValue(HorizontalDirectionalBlock.FACING).getAxis() != Direction.Axis.Z) {
            pose.mulPose(Axis.YP.rotationDegrees(-90));
        }
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(0.0105f, -0.0105f, 0.0105f);
        float left = rack.turnLeft(h);
        float beat = left < 0.35f ? 1.2f * Mth.sin(cycle * 420) : 0f; // it grows restless when there is little time left
        BrewPaint.tag(pose, buffers, 13);
        BrewPaint.icon(pose, buffers, BrewClient.picture("turn"), -9 - beat / 2, -10 - beat / 2, 18 + beat);
        pose.popPose();
    }
}
