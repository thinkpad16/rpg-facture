package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.lily.LilyMinigameLogic;
import com.example.mod_template.lily.RpgLilyBlockEntity;
import com.example.mod_template.lily.RpgLilyTier;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Calm Mojang-authentic diegetic 3D renderer for the 4 floating water lily (кувшинки) tiers:
 * - Biome grass/foliage tint calculation for Meadow Water Lily pads (blends into every pond & swamp).
 * - Proximity-fading harvest rings (< 6.5 blocks) so ponds stay pure serene vanilla Minecraft from afar.
 * - Tier visuals: gentle golden bloom swell (T1), expanding translucent pond water ripples (T2),
 *   skittering dark pond-beetle on the pad rim (T3), and warm drifting moon-dew pearl orb (T4).
 */
public class RpgLilyBlockEntityRenderer implements BlockEntityRenderer<RpgLilyBlockEntity> {

    private static final ResourceLocation WHITE_TEX = ModTemplate.id("textures/misc/white.png");
    private static final double AMBIENT_ORB_DIST_SQR = 18.0 * 18.0;

    public RpgLilyBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    /** Natural biome tint blend for Meadow Water Lily pads (72% biome grass + 28% classic lily-pad emerald). */
    public static int computeMeadowLilyTint(@Nullable BlockAndTintGetter level, @Nullable BlockPos pos) {
        if (level == null || pos == null) {
            return 0x5B9E44;
        }
        int grass = BiomeColors.getAverageGrassColor(level, pos);
        int gr = (grass >>> 16) & 0xFF;
        int gg = (grass >>> 8) & 0xFF;
        int gb = grass & 0xFF;
        int r = Math.round(gr * 0.72f + 76 * 0.28f);
        int g = Math.round(gg * 0.72f + 140 * 0.28f);
        int b = Math.round(gb * 0.72f + 56 * 0.28f);
        return (r << 16) | (g << 8) | b;
    }

    @Override
    public int getViewDistance() {
        return 32;
    }

    @Override
    public void render(
        RpgLilyBlockEntity be,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        int packedOverlay
    ) {
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        BlockPos pos = be.getBlockPos();
        RpgLilyTier tier = be.getTier();
        Vec3 center = new Vec3(pos.getX() + 0.5, pos.getY() + 0.35, pos.getZ() + 0.5);
        double distSqr = camera.getPosition().distanceToSqr(center);
        if (distSqr > AMBIENT_ORB_DIST_SQR) {
            return;
        }

        boolean active = be.isActive();
        boolean onCooldown = be.isOnCooldown();
        int cuts = be.cutsLanded();
        Direction facing = be.getFacing();
        int variant = be.getVariant();
        float animTicks = be.interpolatedAnimTicks(partialTick);
        boolean nightOrRain = be.isNightOrRain();

        double dist = Math.sqrt(distSqr);
        float uiVis = (active || cuts > 0 || onCooldown)
            ? 1.0f
            : Mth.clamp((float) ((6.5 - dist) / 2.2), 0.0f, 1.0f);

        boolean drawAmbientOrb = !onCooldown && tier == RpgLilyTier.MOONDEW;
        if (uiVis <= 0.03f && !drawAmbientOrb) {
            return;
        }

        Quaternionf camRot = camera.rotation();
        Vector3f camRight = new Vector3f(1.0f, 0.0f, 0.0f).rotate(camRot);
        Vector3f camUp = new Vector3f(0.0f, 1.0f, 0.0f).rotate(camRot);

        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        // 1. Creative regenerating closed-bud regrowth ring
        if (onCooldown) {
            if (uiVis > 0.03f) {
                float progress = be.regrowthProgress();
                drawHorizontalRing(vc, mat, 0.5f, 0.12f, 0.5f, 0.24f, 0.018f, 16, 1.0f, 0.28f, 0.42f, 0.32f, 0.35f * uiVis, packedLight);
                drawHorizontalRing(vc, mat, 0.5f, 0.13f, 0.5f, 0.24f, 0.022f, 16, progress, 0.72f, 0.90f, 0.62f, 0.82f * uiVis, LightTexture.FULL_BRIGHT);
            }
            poseStack.popPose();
            return;
        }

        Vec3 flowerWorld = LilyMinigameLogic.flowerCenterWorld(tier, pos, facing, variant, cuts);
        float fx = (float) (flowerWorld.x - pos.getX());
        float fy = (float) (flowerWorld.y - pos.getY());
        float fz = (float) (flowerWorld.z - pos.getZ());

        float pr = ((tier.primaryRgb() >> 16) & 0xFF) / 255.0f;
        float pg = ((tier.primaryRgb() >> 8) & 0xFF) / 255.0f;
        float pb = (tier.primaryRgb() & 0xFF) / 255.0f;
        float hr = ((tier.highlightRgb() >> 16) & 0xFF) / 255.0f;
        float hg = ((tier.highlightRgb() >> 8) & 0xFF) / 255.0f;
        float hb = (tier.highlightRgb() & 0xFF) / 255.0f;

        if (be.missFlashTicks() > 0) {
            pr = 0.85f; pg = 0.28f; pb = 0.24f;
        } else if (be.flashTicks() > 0) {
            pr = hr; pg = hg; pb = hb;
        }

        // 2. Serene warm moonlit pearl mote hovering gently over Tier IV Moondew Lily (soft up to 18 blocks)
        if (drawAmbientOrb) {
            Vec3 orbWorld = LilyMinigameLogic.moondewOrbWorld(pos, facing, variant, cuts, animTicks, nightOrRain);
            float ox = (float) (orbWorld.x - pos.getX());
            float oy = (float) (orbWorld.y - pos.getY());
            float oz = (float) (orbWorld.z - pos.getZ());
            float align = LilyMinigameLogic.moondewAlignment(pos, facing, variant, cuts, animTicks, nightOrRain);
            float orbFade = Mth.clamp((float) ((18.0 - dist) / 4.0), 0.0f, 1.0f);
            float sz = 0.036f + 0.015f * align;
            drawBillboardQuad(vc, mat, ox, oy, oz, camRight, camUp, sz * 1.9f, 0.78f, 0.86f, 0.96f, 0.34f * orbFade, LightTexture.FULL_BRIGHT);
            drawBillboardQuad(vc, mat, ox, oy, oz, camRight, camUp, sz, 1.0f, 0.97f, 0.82f, 0.94f * orbFade, LightTexture.FULL_BRIGHT);
            Vec3 trailWorld = LilyMinigameLogic.moondewOrbWorld(pos, facing, variant, cuts, animTicks - 3.5f, nightOrRain);
            drawBillboardQuad(
                vc, mat,
                (float) (trailWorld.x - pos.getX()),
                (float) (trailWorld.y - pos.getY()),
                (float) (trailWorld.z - pos.getZ()),
                camRight, camUp, sz * 0.52f,
                0.80f, 0.88f, 0.98f, 0.42f * orbFade, LightTexture.FULL_BRIGHT
            );
        }

        // 3. Calm proximity-fading pond-surface harvesting visuals
        if (uiVis > 0.03f) {
            switch (tier.mechanic()) {
                case PETAL_BLOOM -> {
                    float bloom = LilyMinigameLogic.meadowPetalBloom(animTicks, cuts);
                    boolean ripe = bloom >= 0.45f;
                    float ringR = 0.17f + bloom * 0.07f;
                    drawHorizontalRing(
                        vc, mat, fx, fy + 0.04f, fz, ringR, 0.016f, 16, 1.0f,
                        ripe ? hr : pr, ripe ? hg : pg, ripe ? hb : pb,
                        (ripe ? 0.82f : 0.44f) * uiVis, LightTexture.FULL_BRIGHT
                    );
                    drawBillboardQuad(vc, mat, fx, fy + 0.06f, fz, camRight, camUp, 0.028f + bloom * 0.016f, hr, hg, hb, 0.80f * uiVis, LightTexture.FULL_BRIGHT);
                }
                case RIPPLE_SYNC -> {
                    // Expanding translucent pond ripple ring floating just above water surface (y = 0.06) + catch ring!
                    float phase = LilyMinigameLogic.lotusRipplePhase(animTicks, cuts);
                    float align = LilyMinigameLogic.lotusRippleAlignment(animTicks, cuts);
                    boolean synced = align >= 0.72f;
                    float targetR = 0.12f + 0.64f * 0.36f;
                    float waveR = 0.12f + phase * 0.36f;
                    // Stationary delicate blush catch ring on the water
                    drawHorizontalRing(
                        vc, mat, 0.5f, 0.055f, 0.5f, targetR, synced ? 0.020f : 0.014f, 20, 1.0f,
                        synced ? hr : pr, synced ? hg : pg, synced ? hb : pb,
                        (synced ? 0.90f : 0.45f) * uiVis, LightTexture.FULL_BRIGHT
                    );
                    // Moving water-white ripple wave expanding outward across the pond surface
                    float waveAlpha = (1.0f - phase) * 0.78f * uiVis;
                    drawHorizontalRing(
                        vc, mat, 0.5f, 0.062f, 0.5f, waveR, 0.015f, 20, 1.0f,
                        0.88f, 0.96f, 1.0f, waveAlpha, LightTexture.FULL_BRIGHT
                    );
                    // Subtle blush petal highlight at the elevated lotus crown
                    drawBillboardQuad(vc, mat, fx, fy + 0.08f, fz, camRight, camUp, synced ? 0.042f : 0.026f, hr, hg, hb, 0.80f * uiVis, LightTexture.FULL_BRIGHT);
                }
                case WATER_STRIDER_DODGE -> {
                    // Active golden goblet ring
                    drawHorizontalRing(vc, mat, fx, fy + 0.03f, fz, 0.14f, 0.016f, 16, 1.0f, hr, hg, hb, 0.84f * uiVis, LightTexture.FULL_BRIGHT);
                    drawBillboardQuad(vc, mat, fx, fy + 0.05f, fz, camRight, camUp, 0.030f, hr, hg, hb, 0.85f * uiVis, LightTexture.FULL_BRIGHT);
                    // Skittering dark pond-beetle hazard gliding on the pad rim with subtle tiny water ripple underneath
                    Vec3 beetle = LilyMinigameLogic.spatterdockBeetleWorld(pos, facing, variant, cuts, animTicks);
                    float bx = (float) (beetle.x - pos.getX());
                    float by = (float) (beetle.y - pos.getY());
                    float bz = (float) (beetle.z - pos.getZ());
                    drawHorizontalRing(vc, mat, bx, 0.045f, bz, 0.065f, 0.010f, 12, 1.0f, 0.85f, 0.94f, 0.98f, 0.45f * uiVis, LightTexture.FULL_BRIGHT);
                    drawBillboardQuad(vc, mat, bx, by, bz, camRight, camUp, 0.046f, 0.18f, 0.12f, 0.07f, 0.92f * uiVis, packedLight);
                    drawBillboardQuad(vc, mat, bx, by + 0.008f, bz, camRight, camUp, 0.022f, 0.72f, 0.32f, 0.16f, 0.90f * uiVis, LightTexture.FULL_BRIGHT);
                }
                case MOONDEW_DRIFT -> {
                    float align = LilyMinigameLogic.moondewAlignment(pos, facing, variant, cuts, animTicks, nightOrRain);
                    boolean synced = align >= (nightOrRain ? 0.66f : 0.76f);
                    drawHorizontalRing(
                        vc, mat, fx, fy + 0.03f, fz, 0.16f + (1.0f - align) * 0.05f, synced ? 0.022f : 0.015f, 18, 1.0f,
                        synced ? hr : pr, synced ? hg : pg, synced ? hb : pb,
                        (synced ? 0.92f : 0.45f) * uiVis, LightTexture.FULL_BRIGHT
                    );
                }
            }

            // 4. Minimal progress pips floating gently above blossom during active harvesting
            if (active || cuts > 0) {
                int req = tier.requiredCuts();
                float spacing = 0.070f;
                float start = -0.5f * (req - 1) * spacing;
                float pipY = tier == RpgLilyTier.LOTUS ? 0.78f : 0.56f;
                for (int i = 0; i < req; i++) {
                    float off = start + i * spacing;
                    float px = 0.5f + camRight.x * off;
                    float py = pipY + camRight.y * off;
                    float pz = 0.5f + camRight.z * off;
                    boolean done = i < cuts;
                    drawBillboardQuad(
                        vc, mat, px, py, pz, camRight, camUp, done ? 0.024f : 0.017f,
                        done ? hr : 0.35f, done ? hg : 0.35f, done ? hb : 0.35f,
                        done ? 0.95f : 0.50f, LightTexture.FULL_BRIGHT
                    );
                }
            }
        }

        poseStack.popPose();
    }

    private static void drawHorizontalRing(
        VertexConsumer vc, Matrix4f mat,
        float cx, float cy, float cz,
        float radius, float halfW, int segs, float fraction,
        float r, float g, float b, float a, int light
    ) {
        int drawSegs = Math.max(1, Math.round(segs * Mth.clamp(fraction, 0.0f, 1.0f)));
        float inner = Math.max(0.01f, radius - halfW);
        float outer = radius + halfW;
        for (int i = 0; i < drawSegs; i++) {
            double a0 = (Math.PI * 2.0 * i) / segs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            vc.addVertex(mat, cx + c0 * inner, cy, cz + s0 * inner).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, 1f, 0f);
            vc.addVertex(mat, cx + c1 * inner, cy, cz + s1 * inner).setColor(r, g, b, a).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, 1f, 0f);
            vc.addVertex(mat, cx + c1 * outer, cy, cz + s1 * outer).setColor(r, g, b, a).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, 1f, 0f);
            vc.addVertex(mat, cx + c0 * outer, cy, cz + s0 * outer).setColor(r, g, b, a).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, 1f, 0f);
        }
    }

    private static void drawBillboardQuad(
        VertexConsumer vc, Matrix4f mat,
        float cx, float cy, float cz,
        Vector3f right, Vector3f up, float size,
        float r, float g, float b, float a, int light
    ) {
        float rx = right.x * size, ry = right.y * size, rz = right.z * size;
        float ux = up.x * size, uy = up.y * size, uz = up.z * size;
        vc.addVertex(mat, cx - rx - ux, cy - ry - uy, cz - rz - uz).setColor(r, g, b, a).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, 1f, 0f);
        vc.addVertex(mat, cx + rx - ux, cy + ry - uy, cz + rz - uz).setColor(r, g, b, a).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, 1f, 0f);
        vc.addVertex(mat, cx + rx + ux, cy + ry + uy, cz + rz + uz).setColor(r, g, b, a).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, 1f, 0f);
        vc.addVertex(mat, cx - rx + ux, cy - ry + uy, cz - rz + uz).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, 1f, 0f);
    }
}
