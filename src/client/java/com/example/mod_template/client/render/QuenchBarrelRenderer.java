package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.forge.QuenchBarrelBlock;
import com.example.mod_template.forge.QuenchBarrelBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Diegetic 3D renderer for {@link QuenchBarrelBlockEntity}:
 * <ol>
 *   <li>Renders any submerged metal bar leaning diagonally inside the barrel basin, shifting smoothly
 *       from glowing white-hot/orange -> cherry red -> cold forged steel as it quenches in water.</li>
 *   <li>Renders the translucent rippling quenching water surface at {@code water_level} 1..3 so the
 *       glowing submerged metal shines visibly right through the steaming water!</li>
 * </ol>
 */
public class QuenchBarrelRenderer implements BlockEntityRenderer<QuenchBarrelBlockEntity> {

    private static final ResourceLocation WATER_TEX = ModTemplate.id("textures/block/quench_barrel_water.png");
    private static final ResourceLocation WHITE_TEX = ModTemplate.id("textures/misc/white.png");

    public QuenchBarrelRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public int getViewDistance() {
        return 48;
    }

    @Override
    public void render(
        QuenchBarrelBlockEntity be,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        int packedOverlay
    ) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof QuenchBarrelBlock)) {
            return;
        }
        int wl = state.getValue(QuenchBarrelBlock.WATER_LEVEL);
        Level level = be.getLevel();
        // Wrap before converting to float so old worlds retain sub-tick precision.
        float timeSec = level != null ? ((level.getGameTime() + (Mth.getSeed(be.getBlockPos()) & 127L)) % 200L + partialTick) * 0.05f : 0.0f;
        float phase = timeSec * (Mth.TWO_PI / 10f);
        float steam = be.steamIntensity();

        // 1. Render solid submerged metal workpiece FIRST so translucent water alpha-blends cleanly over it!
        if (be.hasItem()) {
            renderSubmergedBar(poseStack, bufferSource, be.storedItem(), be.itemTempC(), wl, steam, phase, packedLight);
        }

        // 2. Render translucent gently rippling quenching water surface (brightens frothily while steaming!)
        if (wl > 0) {
            // Steam changes amplitude only. Changing frequency with each tick jumps the phase.
            float ripple = Mth.sin(phase * 4) * 0.06f + steam * Mth.sin(phase * 16) * 0.14f;
            float surfaceY = (QuenchBarrelBlock.waterSurfacePx(wl) + ripple) / 16.0f;
            float r = Mth.lerp(steam, 0.92f, 1.0f);
            float g = Mth.lerp(steam, 0.96f, 1.0f);
            float b = 1.0f;
            var infusion = be.infusion();
            if (infusion != null) { // not water: the infusion's own colour
                r = (infusion.color() >> 16 & 0xFF) / 255f;
                g = (infusion.color() >> 8 & 0xFF) / 255f;
                b = (infusion.color() & 0xFF) / 255f;
            }
            float alpha = Mth.lerp(steam, 0.78f, 0.88f);

            VertexConsumer waterVc = bufferSource.getBuffer(RenderType.entityTranslucent(WATER_TEX));
            PoseStack.Pose pose = poseStack.last();
            // Drift within the texture so non-tileable water never exposes a seam.
            float uScroll = 0.1875f + 0.14f * Mth.sin(phase);
            float x0 = 3.02f / 16.0f, x1 = 12.98f / 16.0f;
            float z0 = 3.02f / 16.0f, z1 = 12.98f / 16.0f;
            float u0 = uScroll, u1 = uScroll + 0.625f;
            float v0 = 0.1875f + 0.09f * Mth.cos(phase * 2), v1 = v0 + 0.625f;

            waterVc.addVertex(pose, x0, surfaceY, z0).setColor(r, g, b, alpha).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);
            waterVc.addVertex(pose, x0, surfaceY, z1).setColor(r, g, b, alpha).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);
            waterVc.addVertex(pose, x1, surfaceY, z1).setColor(r, g, b, alpha).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);
            waterVc.addVertex(pose, x1, surfaceY, z0).setColor(r, g, b, alpha).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);

            // Expanding frothy boil ripple ring across the water surface right after each quench plunge!
            if (steam > 0.06f) {
                VertexConsumer ringVc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
                float cyc = (timeSec * 1.9f) % 1.0f;
                float rad = Mth.lerp(cyc, 0.06f, 0.27f);
                drawWaterRing(poseStack, ringVc, surfaceY + 0.003f, rad, 0.024f, 0.008f,
                    0.88f, 0.98f, 1.0f, (1.0f - cyc) * Math.min(0.68f, steam * 0.72f));
            }

            // Dramatic plunge burst glow + rising steam halo right when hot steel hits the water!
            float flash = be.dipFlashProgress();
            if (flash > 0.02f) {
                VertexConsumer ringVc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
                boolean perf = be.lastDipPerfect();
                float fr = perf ? 1.0f : 0.65f;
                float fg = perf ? 0.90f : 0.94f;
                float fb = perf ? 0.36f : 1.0f;
                float prog = 1.0f - flash;
                float liftY = surfaceY + 0.02f + prog * 0.32f;
                float haloRad = Mth.lerp(prog, 0.10f, 0.28f);
                drawWaterRing(poseStack, ringVc, liftY, haloRad, 0.022f, 0.012f, fr, fg, fb, flash * 0.85f);
                // Luminous core reflection directly on the water surface
                float coreRad = Mth.lerp(prog, 0.21f, 0.05f);
                SmithWorldRenderer.drawBox(poseStack, ringVc, 0.5f - coreRad, surfaceY + 0.002f, 0.5f - coreRad,
                    0.5f + coreRad, surfaceY + 0.010f, 0.5f + coreRad, fr, fg, fb, flash * 0.55f, LightTexture.FULL_BRIGHT);
            }
        }
    }

    private static void drawWaterRing(PoseStack poseStack, VertexConsumer vc, float y0, float rad, float th, float h,
                                      float r, float g, float b, float a) {
        float y1 = y0 + h;
        SmithWorldRenderer.drawBox(poseStack, vc, 0.5f - rad, y0, 0.5f - rad, 0.5f + rad, y1, 0.5f - rad + th, r, g, b, a, LightTexture.FULL_BRIGHT);
        SmithWorldRenderer.drawBox(poseStack, vc, 0.5f - rad, y0, 0.5f + rad - th, 0.5f + rad, y1, 0.5f + rad, r, g, b, a, LightTexture.FULL_BRIGHT);
        SmithWorldRenderer.drawBox(poseStack, vc, 0.5f - rad, y0, 0.5f - rad + th, 0.5f - rad + th, y1, 0.5f + rad - th, r, g, b, a, LightTexture.FULL_BRIGHT);
        SmithWorldRenderer.drawBox(poseStack, vc, 0.5f + rad - th, y0, 0.5f - rad + th, 0.5f + rad, y1, 0.5f + rad - th, r, g, b, a, LightTexture.FULL_BRIGHT);
    }

    private static void renderSubmergedBar(
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        ItemStack stack,
        float tempC,
        int waterLevel,
        float steam,
        float phase,
        int worldLight
    ) {
        ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(stack);
        int coldRgb = profile != null ? profile.coldRgb() : 0xB8C0C8;
        int liveRgb = ForgeMetalLogic.blackbodyRgb(coldRgb, tempC);

        float r = ((liveRgb >>> 16) & 0xFF) / 255.0f;
        float g = ((liveRgb >>> 8) & 0xFF) / 255.0f;
        float b = (liveRgb & 0xFF) / 255.0f;
        int light = com.example.mod_template.client.smith.ForgePixels.heatLight(worldLight, tempC);

        boolean finishing = com.example.mod_template.smith.ForgeWork.isFinishing(stack);
        if (finishing || (com.example.mod_template.client.smith.ForgeVisuals.isPiece(stack)
            && !com.example.mod_template.smith.ForgeWork.isBlank(stack)
            && com.example.mod_template.smith.ForgeWork.read(stack) == null)) {
            ItemStack display = finishing ? new ItemStack(com.example.mod_template.smith.ForgeWork.targetItem(stack)) : stack;
            // a finished piece stands in the water blade down, its grip out over the rim: gently bobbing with fresh steam!
            float bob = waterLevel > 0 ? Mth.sin(phase * 4) * 0.008f + steam * Mth.sin(phase * 13) * 0.022f : 0.0f;
            poseStack.pushPose();
            poseStack.translate(0.5f, 0.62f + bob, 0.5f);
            poseStack.mulPose(Axis.YP.rotationDegrees(28.0f + bob * 110.0f));
            poseStack.mulPose(Axis.XP.rotationDegrees(-10.0f + bob * 90.0f));
            poseStack.mulPose(Axis.ZP.rotationDegrees(135.0f));
            poseStack.scale(0.9f, 0.9f, 0.9f);
            net.minecraft.client.Minecraft.getInstance().getItemRenderer().renderStatic(display,
                net.minecraft.world.item.ItemDisplayContext.FIXED, worldLight, OverlayTexture.NO_OVERLAY, poseStack, bufferSource,
                net.minecraft.client.Minecraft.getInstance().level, 0);
            poseStack.popPose();
            return;
        }
        // Rest the metal bar leaning gracefully inside the tub (visible right under the translucent water surface!)
        float bob = waterLevel > 0 ? Mth.sin(phase * 4) * 0.08f + steam * Mth.sin(phase * 12) * 0.16f : 0.0f;
        float centerY = (waterLevel >= 2 ? 7.6f : 4.2f) + bob;
        poseStack.pushPose();
        poseStack.translate(8.0f / 16.0f, centerY / 16.0f, 8.0f / 16.0f);
        poseStack.mulPose(Axis.YP.rotationDegrees(34.0f));
        poseStack.mulPose(Axis.XP.rotationDegrees((waterLevel >= 2 ? 32.0f : 12.0f) + bob * 3.5f));

        // the piece itself, dipped in the water and still glowing until the quench takes its heat
        boolean piece = com.example.mod_template.client.smith.ForgeVisuals.isPiece(stack);
        com.example.mod_template.client.smith.ForgeVisuals.drawLying(poseStack, bufferSource, stack, piece ? 0.62f : 0.42f,
            tempC, light, 0f, -1, -1);

        poseStack.popPose();
    }

    private static void drawSolidBox(
        PoseStack poseStack,
        VertexConsumer vc,
        float x0, float y0, float z0,
        float x1, float y1, float z1,
        float r, float g, float b, float a,
        int light
    ) {
        PoseStack.Pose pose = poseStack.last();
        float fx0 = x0 / 16.0f, fy0 = y0 / 16.0f, fz0 = z0 / 16.0f;
        float fx1 = x1 / 16.0f, fy1 = y1 / 16.0f, fz1 = z1 / 16.0f;
        float sideShade = light == LightTexture.FULL_BRIGHT ? 0.95f : 0.82f;

        quad(pose, vc, fx0, fy1, fz0, fx0, fy1, fz1, fx1, fy1, fz1, fx1, fy1, fz0, r, g, b, a, light, 0, 1, 0);
        quad(pose, vc, fx0, fy0, fz1, fx0, fy0, fz0, fx1, fy0, fz0, fx1, fy0, fz1, r * 0.72f, g * 0.72f, b * 0.72f, a, light, 0, -1, 0);
        quad(pose, vc, fx0, fy1, fz1, fx0, fy0, fz1, fx1, fy0, fz1, fx1, fy1, fz1, r * sideShade, g * sideShade, b * sideShade, a, light, 0, 0, 1);
        quad(pose, vc, fx1, fy1, fz0, fx1, fy0, fz0, fx0, fy0, fz0, fx0, fy1, fz0, r * sideShade, g * sideShade, b * sideShade, a, light, 0, 0, -1);
        quad(pose, vc, fx1, fy1, fz1, fx1, fy0, fz1, fx1, fy0, fz0, fx1, fy1, fz0, r * sideShade, g * sideShade, b * sideShade, a, light, 1, 0, 0);
        quad(pose, vc, fx0, fy1, fz0, fx0, fy0, fz0, fx0, fy0, fz1, fx0, fy1, fz1, r * sideShade, g * sideShade, b * sideShade, a, light, -1, 0, 0);
    }

    private static void quad(
        PoseStack.Pose pose, VertexConsumer vc,
        float x0, float y0, float z0,
        float x1, float y1, float z1,
        float x2, float y2, float z2,
        float x3, float y3, float z3,
        float r, float g, float b, float a,
        int light, float nx, float ny, float nz
    ) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }
}
