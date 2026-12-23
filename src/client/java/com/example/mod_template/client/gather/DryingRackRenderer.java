package com.example.mod_template.client.gather;

import com.example.mod_template.gather.DryingRackBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/** The bunches hanging from the drying rack: a curled one swings hard and turns, a dried one hangs still and dark. */
public final class DryingRackRenderer implements BlockEntityRenderer<DryingRackBlockEntity> {

    public DryingRackRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(DryingRackBlockEntity rack, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Direction facing = rack.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        boolean alongX = facing.getAxis() == Direction.Axis.Z;
        // Whole cycles keep interpolation smooth even in long-running worlds.
        float cycle = ((rack.getLevel() == null ? 0 : rack.getLevel().getGameTime() % 1600L) + partial)
            * (Mth.TWO_PI / 1600f);
        float phase = (rack.getBlockPos().hashCode() & 255) * (Mth.TWO_PI / 256f);
        float breeze = 0.72f + 0.28f * Mth.sin(cycle * 7 + phase);
        for (int h = 0; h < DryingRackBlockEntity.HOOKS; h++) {
            ItemStack stack = rack.stack(h);
            if (stack.isEmpty()) {
                continue;
            }
            float along = (3.125f + 3.25f * h) / 16f;
            pose.pushPose();
            pose.translate(alongX ? along : 0.5f, 0.77f, alongX ? 0.5f : along);
            if (!alongX) {
                pose.mulPose(Axis.YP.rotationDegrees(90));
            }
            float offset = phase + h * 0.65f;
            float swing;
            if (rack.curled(h)) {
                swing = Mth.sin(cycle * 130 + offset) * (16f + 7f * breeze);
                pose.mulPose(Axis.YP.rotationDegrees(Mth.sin(cycle * 65 + offset) * 40f));
            } else if (rack.dried(h)) {
                swing = 0;
            } else {
                swing = Mth.sin(cycle * 20 + offset) * 4f * breeze;
                pose.mulPose(Axis.YP.rotationDegrees(Mth.cos(cycle * 13 + offset) * 6f * breeze));
            }
            pose.mulPose(Axis.ZP.rotationDegrees(swing));
            pose.translate(0, -0.17f, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(180)); // hanging head down
            // Compact scale (~75% of hook spacing) so 4 hanging items never overlap side-by-side
            float s = rack.dried(h) ? 0.24f : 0.26f;
            pose.scale(s, s, s);
            // Smooth darkening as the herb dries (fresh -> mid -> dried)
            int dim = rack.dried(h) ? 4 : Math.round(rack.progress(h) * 3f);
            int shade = dim <= 0 ? light : LightTexture.pack(
                Math.max(0, LightTexture.block(light) - dim),
                Math.max(0, LightTexture.sky(light) - dim));
            Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, shade,
                OverlayTexture.NO_OVERLAY, pose, buffers, rack.getLevel(), (int) rack.getBlockPos().asLong() + h);
            pose.popPose();
        }
    }
}
