package com.example.mod_template.client.gather;

import com.example.mod_template.gather.DryingRackBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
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
        float time = (rack.getLevel() == null ? 0 : rack.getLevel().getGameTime()) + partial;
        for (int h = 0; h < DryingRackBlockEntity.HOOKS; h++) {
            ItemStack stack = rack.stack(h);
            if (stack.isEmpty()) {
                continue;
            }
            float along = (3.5f + 3f * h) / 16f;
            pose.pushPose();
            pose.translate(alongX ? along : 0.5f, 0.78f, alongX ? 0.5f : along);
            if (!alongX) {
                pose.mulPose(Axis.YP.rotationDegrees(90));
            }
            float swing;
            if (rack.curled(h)) {
                swing = Mth.sin(time * 0.9f + h) * 28f;
                pose.mulPose(Axis.YP.rotationDegrees(Mth.sin(time * 0.35f + h) * 60f));
            } else if (rack.dried(h)) {
                swing = 0;
            } else {
                swing = Mth.sin(time * 0.08f + h * 1.7f) * 4f;
            }
            pose.mulPose(Axis.ZP.rotationDegrees(swing));
            pose.translate(0, -0.2f, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(180)); // hanging head down
            float s = rack.dried(h) ? 0.36f : 0.4f;
            pose.scale(s, s, s);
            int shade = rack.dried(h) ? Math.max(0, light - 0x300030) : light;
            Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, shade,
                OverlayTexture.NO_OVERLAY, pose, buffers, rack.getLevel(), (int) rack.getBlockPos().asLong() + h);
            pose.popPose();
        }
    }
}
