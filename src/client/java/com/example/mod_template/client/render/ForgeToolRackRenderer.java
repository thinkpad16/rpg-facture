package com.example.mod_template.client.render;

import com.example.mod_template.forge.ForgeToolRackBlock;
import com.example.mod_template.forge.ForgeToolRackBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * Renders the massive 3D {@code mod_template:forge_hammer} (left iron cradle hooks, head up)
 * and {@code mod_template:forge_tongs} (right iron cradle hooks, glowing jaws up) hanging at
 * shoulder height on the tall 2-block {@link ForgeToolRackBlockEntity}.
 */
public class ForgeToolRackRenderer implements BlockEntityRenderer<ForgeToolRackBlockEntity> {

    public ForgeToolRackRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public int getViewDistance() {
        return 48;
    }

    @Override
    public boolean shouldRenderOffScreen(ForgeToolRackBlockEntity be) {
        // Hanging tools sit in the UPPER block half (Y = 17..33px above LOWER controller).
        return true;
    }

    @Override
    public void render(
        ForgeToolRackBlockEntity be,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        int packedOverlay
    ) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof ForgeToolRackBlock)
            || state.getValue(ForgeToolRackBlock.HALF) != DoubleBlockHalf.LOWER) {
            return;
        }
        ItemStack hammer = be.hammerStack();
        ItemStack tongs = be.tongsStack();
        if (hammer.isEmpty() && tongs.isEmpty()) {
            return;
        }

        Direction facing = state.getValue(ForgeToolRackBlock.FACING);
        Level level = be.getLevel();
        // Sample bright light from the upper half where the tools actually hang!
        int upperLight = level != null ? LevelRenderer.getLightColor(level, be.getBlockPos().above()) : packedLight;
        ItemRenderer itemRenderer = Minecraft.getInstance().getItemRenderer();

        poseStack.pushPose();
        // Exact match with blockstate Y rotations (SOUTH=0, WEST=90 -> -90 OpenGL, NORTH=180, EAST=270 -> +90 OpenGL)
        poseStack.translate(0.5, 0.0, 0.5);
        float rotDeg = switch (facing) {
            case WEST  -> -90.0f;
            case NORTH -> 180.0f;
            case EAST  -> 90.0f;
            default    -> 0.0f;
        };
        poseStack.mulPose(Axis.YP.rotationDegrees(rotDeg));
        poseStack.translate(-0.5, 0.0, -0.5);

        // 1. Left iron cradle hooks (X=5.0, hook top Y=26.8, Z=10.6): Massive Cross-Peen Hammer hanging head-up!
        if (!hammer.isEmpty()) {
            poseStack.pushPose();
            poseStack.translate(5.0f / 16.0f, 24.79f / 16.0f, 10.6f / 16.0f);
            poseStack.mulPose(Axis.YP.rotationDegrees(90.0f));
            poseStack.scale(0.62f, 0.62f, 0.62f);
            itemRenderer.renderStatic(
                hammer,
                ItemDisplayContext.NONE,
                upperLight,
                OverlayTexture.NO_OVERLAY,
                poseStack,
                bufferSource,
                level,
                0
            );
            poseStack.popPose();
        }

        // 2. Right iron cradle hooks (X=11.3, hook top Y=26.8, Z=10.6): Forge Tongs hanging glowing-jaws-up!
        if (!tongs.isEmpty()) {
            poseStack.pushPose();
            poseStack.translate(11.3f / 16.0f, 25.36f / 16.0f, 10.6f / 16.0f);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
            poseStack.scale(0.62f, 0.62f, 0.62f);
            itemRenderer.renderStatic(
                tongs,
                ItemDisplayContext.NONE,
                upperLight,
                OverlayTexture.NO_OVERLAY,
                poseStack,
                bufferSource,
                level,
                1
            );
            poseStack.popPose();
        }

        poseStack.popPose();
    }
}
