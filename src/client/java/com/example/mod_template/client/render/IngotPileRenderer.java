package com.example.mod_template.client.render;

import com.example.mod_template.client.smith.ForgePixels;
import com.example.mod_template.client.smith.ForgeShapes;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.forge.IngotPileBlock;
import com.example.mod_template.forge.IngotPileBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Renders placeable floor ingot piles ({@link IngotPileBlockEntity}) using the exact same sculpted 3D bevelled ingot
 * geometry as the forge hearth and anvil ({@link ForgeShapes#drawBar}), scaled to match the anvil/hearth bars
 * ({@value #BAR_SIZE}) and cross-stacked cleanly in 3×2 layers with live blackbody glow when hot.
 */
public final class IngotPileRenderer implements BlockEntityRenderer<IngotPileBlockEntity> {

    /** Scaled tightly to match the forge anvil's ingots (~0.36f) for cohesive proportions right beside the anvil. */
    public static final float BAR_SIZE = 0.36f;

    /** Centered (x, z) positions inside a single layer of 1..6 ingots. */
    private static final float[][][] LAYER_LAYOUT = {
        // 1 ingot: dead-center
        {{0.0f, 0.0f}},
        // 2 ingots: snug pair side-by-side
        {{-0.092f, 0.0f}, {0.092f, 0.0f}},
        // 3 ingots: neat centered row of 3
        {{-0.180f, 0.0f}, {0.0f, 0.0f}, {0.180f, 0.0f}},
        // 4 ingots: tidy 2×2 grid
        {{-0.092f, -0.145f}, {0.092f, -0.145f}, {-0.092f, 0.145f}, {0.092f, 0.145f}},
        // 5 ingots: back row of 3 + centered front pair
        {{-0.180f, -0.145f}, {0.0f, -0.145f}, {0.180f, -0.145f}, {-0.092f, 0.145f}, {0.092f, 0.145f}},
        // 6 ingots: full 3×2 foundry layer
        {{-0.180f, -0.145f}, {0.0f, -0.145f}, {0.180f, -0.145f}, {-0.180f, 0.145f}, {0.0f, 0.145f}, {0.180f, 0.145f}}
    };

    private static final float[] YAW_JITTER = {1.8f, -1.6f, 1.2f, -2.1f, 1.5f, -1.3f, -1.9f, 2.0f};

    public IngotPileRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(IngotPileBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        List<ItemStack> ingots = be.ingots();
        Level level = be.getLevel();
        if (ingots.isEmpty() || level == null) {
            return;
        }
        BlockState state = be.getBlockState();
        Direction facing = state.hasProperty(IngotPileBlock.FACING) ? state.getValue(IngotPileBlock.FACING) : Direction.NORTH;
        long now = level.getGameTime();
        int blockLight = maxLight(light, LevelRenderer.getLightColor(level, be.getBlockPos()));

        float barL = BAR_SIZE * 0.62f;
        float barW = BAR_SIZE * 0.30f;
        float barH = BAR_SIZE * 0.15f;

        pose.pushPose();
        pose.translate(0.5, 0.001, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));

        int total = Math.min(ingots.size(), IngotPileBlockEntity.MAX_INGOTS);
        int layerCount = IngotPileBlockEntity.layersForCount(total);
        float y = 0.0f;

        for (int layer = 0; layer < layerCount; layer++) {
            int start = layer * IngotPileBlockEntity.PER_LAYER;
            int end = Math.min(total, start + IngotPileBlockEntity.PER_LAYER);
            int inLayer = end - start;
            float[][] coords = LAYER_LAYOUT[inLayer - 1];
            boolean cross = (layer & 1) == 1;
            float tallest = 0.0f;

            pose.pushPose();
            pose.translate(0.0, y, 0.0);
            if (cross) {
                pose.mulPose(Axis.YP.rotationDegrees(90.0f));
            }
            for (int k = 0; k < inLayer; k++) {
                int idx = start + k;
                ItemStack stack = ingots.get(idx);
                if (stack.isEmpty()) {
                    continue;
                }
                Item item = stack.getItem();
                float temp = ForgeMetalLogic.readStackTemperature(stack, now);
                int itemLight = ForgePixels.heatLight(blockLight, temp);
                float h = barH * ForgeShapes.barHeightRatio(item);
                if (h > tallest) {
                    tallest = h;
                }

                pose.pushPose();
                pose.translate(coords[k][0], 0.0, coords[k][1]);
                pose.mulPose(Axis.YP.rotationDegrees(YAW_JITTER[idx % YAW_JITTER.length]));
                ForgeShapes.drawBar(pose, buffers, item, barL, barW, barH, temp, itemLight, 1.0f, 0xFFFFFF);
                pose.popPose();
            }
            pose.popPose();

            y += (tallest > 0.0f ? tallest : barH) + 0.001f;
        }

        pose.popPose();
    }

    private static int maxLight(int a, int b) {
        return LightTexture.pack(
            Math.max(LightTexture.block(a), LightTexture.block(b)),
            Math.max(LightTexture.sky(a), LightTexture.sky(b))
        );
    }
}
