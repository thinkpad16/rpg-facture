package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.reed.ReedMinigameLogic;
import com.example.mod_template.reed.RpgReedBlockEntity;
import com.example.mod_template.reed.RpgReedTier;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Calm Mojang-authentic diegetic 3D renderer for the 4 wetland cattail & reed tiers:
 * - Natural biome grass tint calculation for River Cattail stalks & leaves (blends seamlessly into every riverbank!).
 * - Subtle proximity-fading harvesting rings & progress pips (< 6.5 blocks) so landscapes remain serene vanilla Minecraft.
 * - Tier-specific visuals: cattail fluff swell (T1), wheat breeze halo (T2), orbiting saw-sedge thorn (T3),
 *   and cozy warm drifting marsh firefly mote (T4).
 */
public class RpgReedBlockEntityRenderer implements BlockEntityRenderer<RpgReedBlockEntity> {

    private static final ResourceLocation WHITE_TEX = ModTemplate.id("textures/misc/white.png");
    private static final double AMBIENT_FIREFLY_DIST_SQR = 18.0 * 18.0;

    public RpgReedBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    /** Natural biome grass tint blend for River Cattail stalks & basal leaves (78% biome grass + 22% marsh green). */
    public static int computeCattailTint(@Nullable BlockAndTintGetter level, @Nullable BlockPos pos) {
        if (level == null || pos == null) {
            return 0x79A852;
        }
        int grass = BiomeColors.getAverageGrassColor(level, pos);
        int gr = (grass >>> 16) & 0xFF;
        int gg = (grass >>> 8) & 0xFF;
        int gb = grass & 0xFF;
        int r = Math.round(gr * 0.78f + 108 * 0.22f);
        int g = Math.round(gg * 0.78f + 158 * 0.22f);
        int b = Math.round(gb * 0.78f + 68 * 0.22f);
        return (r << 16) | (g << 8) | b;
    }

    @Override
    public boolean shouldRenderOffScreen(RpgReedBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 32;
    }

    @Override
    public void render(
        RpgReedBlockEntity be,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        int packedOverlay
    ) {
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        BlockPos basePos = be.getBlockPos();
        RpgReedTier tier = be.getTier();
        Vec3 upperCenter = new Vec3(basePos.getX() + 0.5, basePos.getY() + 1.45, basePos.getZ() + 0.5);
        double distSqr = camera.getPosition().distanceToSqr(upperCenter);
        if (distSqr > AMBIENT_FIREFLY_DIST_SQR) {
            return;
        }

        boolean active = be.isActive();
        boolean onCooldown = be.isOnCooldown();
        int cuts = be.cutsLanded();
        int variant = be.getVariant();
        float animTicks = be.interpolatedAnimTicks(partialTick);
        boolean nightOrRain = be.isNightOrRain();

        double dist = Math.sqrt(distSqr);
        float uiVis = (active || cuts > 0 || onCooldown)
            ? 1.0f
            : Mth.clamp((float) ((6.5 - dist) / 2.2), 0.0f, 1.0f);

        boolean drawAmbientFirefly = !onCooldown && tier == RpgReedTier.LANTERN_REED;
        if (uiVis <= 0.03f && !drawAmbientFirefly) {
            return;
        }

        Quaternionf camRot = camera.rotation();
        Vector3f camRight = new Vector3f(1.0f, 0.0f, 0.0f).rotate(camRot);
        Vector3f camUp = new Vector3f(0.0f, 1.0f, 0.0f).rotate(camRot);

        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        // 1. Creative regenerating reed regrowth arc
        if (onCooldown) {
            if (uiVis > 0.03f) {
                float progress = be.regrowthProgress();
                drawHorizontalRing(vc, mat, 0.5f, 0.45f, 0.5f, 0.24f, 0.018f, 16, 1.0f, 0.30f, 0.38f, 0.30f, 0.35f * uiVis, packedLight);
                drawHorizontalRing(vc, mat, 0.5f, 0.46f, 0.5f, 0.24f, 0.022f, 16, progress, 0.72f, 0.88f, 0.52f, 0.80f * uiVis, LightTexture.FULL_BRIGHT);
            }
            poseStack.popPose();
            return;
        }

        Vec3 nodeWorld = ReedMinigameLogic.nodeWorldPos(tier, basePos, variant, cuts, animTicks);
        float nx = (float) (nodeWorld.x - basePos.getX());
        float ny = (float) (nodeWorld.y - basePos.getY());
        float nz = (float) (nodeWorld.z - basePos.getZ());

        float pr = ((tier.primaryRgb() >> 16) & 0xFF) / 255.0f;
        float pg = ((tier.primaryRgb() >> 8) & 0xFF) / 255.0f;
        float pb = (tier.primaryRgb() & 0xFF) / 255.0f;
        float hr = ((tier.highlightRgb() >> 16) & 0xFF) / 255.0f;
        float hg = ((tier.highlightRgb() >> 8) & 0xFF) / 255.0f;
        float hb = (tier.highlightRgb() & 0xFF) / 255.0f;

        if (be.missFlashTicks() > 0) {
            pr = 0.85f; pg = 0.25f; pb = 0.22f;
        } else if (be.flashTicks() > 0) {
            pr = hr; pg = hg; pb = hb;
        }

        // 2. Cozy warm ambient firefly mote for Tier IV Lantern Reed (visible up to 18 blocks like vanilla firefly bush!)
        if (drawAmbientFirefly) {
            Vec3 flyWorld = ReedMinigameLogic.lanternFireflyWorld(basePos, variant, cuts, animTicks, nightOrRain);
            float fx = (float) (flyWorld.x - basePos.getX());
            float fy = (float) (flyWorld.y - basePos.getY());
            float fz = (float) (flyWorld.z - basePos.getZ());
            float conv = ReedMinigameLogic.fireflyConvergence(basePos, variant, cuts, animTicks, nightOrRain);
            float fireflyFade = Mth.clamp((float) ((18.0 - dist) / 4.0), 0.0f, 1.0f);
            float pulse = 0.036f + 0.016f * conv;
            // Warm honey-gold firefly glow halo + crisp pale-candlelight core
            drawBillboardQuad(vc, mat, fx, fy, fz, camRight, camUp, pulse * 1.9f, 0.96f, 0.78f, 0.34f, 0.38f * fireflyFade, LightTexture.FULL_BRIGHT);
            drawBillboardQuad(vc, mat, fx, fy, fz, camRight, camUp, pulse, 1.0f, 0.96f, 0.76f, 0.95f * fireflyFade, LightTexture.FULL_BRIGHT);
            // Tiny trailing spark
            Vec3 trailWorld = ReedMinigameLogic.lanternFireflyWorld(basePos, variant, cuts, animTicks - 3.5f, nightOrRain);
            drawBillboardQuad(
                vc, mat,
                (float) (trailWorld.x - basePos.getX()),
                (float) (trailWorld.y - basePos.getY()),
                (float) (trailWorld.z - basePos.getZ()),
                camRight, camUp, pulse * 0.55f,
                0.95f, 0.75f, 0.32f, 0.45f * fireflyFade, LightTexture.FULL_BRIGHT
            );
        }

        // 3. Calm proximity-fading minigame rings & targets
        if (uiVis > 0.03f) {
            switch (tier.mechanic()) {
                case TUFT_BRUSH -> {
                    float swell = ReedMinigameLogic.cattailTuftSwell(animTicks, cuts);
                    float ringR = 0.14f + swell * 0.06f;
                    boolean ripe = swell >= 0.48f;
                    drawHorizontalRing(
                        vc, mat, nx, ny, nz, ringR, 0.016f, 16, 1.0f,
                        ripe ? hr : pr, ripe ? hg : pg, ripe ? hb : pb,
                        (ripe ? 0.85f : 0.48f) * uiVis, LightTexture.FULL_BRIGHT
                    );
                    drawBillboardQuad(vc, mat, nx, ny, nz, camRight, camUp, 0.028f + swell * 0.018f, hr, hg, hb, 0.82f * uiVis, LightTexture.FULL_BRIGHT);
                }
                case BREEZE_SWAY -> {
                    float crest = ReedMinigameLogic.sedgeBreezeCrest(animTicks, cuts);
                    float ringR = 0.12f + crest * 0.11f;
                    boolean peak = crest >= 0.72f;
                    drawHorizontalRing(
                        vc, mat, nx, ny, nz, ringR, peak ? 0.022f : 0.015f, 18, 1.0f,
                        peak ? 1.0f : pr, peak ? 0.94f : pg, peak ? 0.64f : pb,
                        (peak ? 0.92f : 0.46f) * uiVis, LightTexture.FULL_BRIGHT
                    );
                    drawBillboardQuad(vc, mat, nx, ny, nz, camRight, camUp, 0.026f + crest * 0.014f, hr, hg, hb, 0.78f * uiVis, LightTexture.FULL_BRIGHT);
                }
                case BRAMBLE_TRIM -> {
                    // Calm russet target halo around the active double-beaded bulrush
                    drawHorizontalRing(vc, mat, nx, ny, nz, 0.15f, 0.018f, 16, 1.0f, hr, hg, hb, 0.82f * uiVis, LightTexture.FULL_BRIGHT);
                    drawBillboardQuad(vc, mat, nx, ny, nz, camRight, camUp, 0.032f, hr, hg, hb, 0.85f * uiVis, LightTexture.FULL_BRIGHT);
                    // Orbiting dark saw-sedge thorn trap
                    Vec3 thorn = ReedMinigameLogic.bulrushThornTrapWorld(basePos, variant, cuts, animTicks);
                    float tx = (float) (thorn.x - basePos.getX());
                    float ty = (float) (thorn.y - basePos.getY());
                    float tz = (float) (thorn.z - basePos.getZ());
                    drawBillboardQuad(vc, mat, tx, ty, tz, camRight, camUp, 0.062f, 0.36f, 0.10f, 0.09f, 0.88f * uiVis, packedLight);
                    drawBillboardQuad(vc, mat, tx, ty, tz, camRight, camUp, 0.030f, 0.82f, 0.26f, 0.20f, 0.92f * uiVis, LightTexture.FULL_BRIGHT);
                }
                case FIREFLY_CONVERGENCE -> {
                    float conv = ReedMinigameLogic.fireflyConvergence(basePos, variant, cuts, animTicks, nightOrRain);
                    boolean aligned = conv >= (nightOrRain ? 0.66f : 0.76f);
                    drawHorizontalRing(
                        vc, mat, nx, ny, nz, 0.15f + (1.0f - conv) * 0.05f, aligned ? 0.022f : 0.015f, 16, 1.0f,
                        aligned ? 1.0f : pr, aligned ? 0.94f : pg, aligned ? 0.68f : pb,
                        (aligned ? 0.92f : 0.45f) * uiVis, LightTexture.FULL_BRIGHT
                    );
                }
            }

            // 4. Minimal diegetic progress pips floating gently when harvesting is underway
            if (active || cuts > 0) {
                int req = tier.requiredCuts();
                float spacing = 0.075f;
                float start = -0.5f * (req - 1) * spacing;
                for (int i = 0; i < req; i++) {
                    float off = start + i * spacing;
                    float px = 0.5f + camRight.x * off;
                    float py = 1.94f + camRight.y * off;
                    float pz = 0.5f + camRight.z * off;
                    boolean done = i < cuts;
                    drawBillboardQuad(
                        vc, mat, px, py, pz, camRight, camUp, done ? 0.026f : 0.018f,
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
            // Upward-facing CCW quad
            vc.addVertex(mat, cx + c0 * inner, cy, cz + s0 * inner).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, 1f, 0f);
            vc.addVertex(mat, cx + c1 * inner, cy, cz + s1 * inner).setColor(r, g, b, a).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, 1f, 0f);
            vc.addVertex(mat, cx + c1 * outer, cy, cz + s1 * outer).setColor(r, g, b, a).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, 1f, 0f);
            vc.addVertex(mat, cx + c0 * outer, cy, cz + s0 * outer).setColor(r, g, b, a).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, 1f, 0f);
            // Underside-facing CCW quad so visible from below waterbank angles too
            vc.addVertex(mat, cx + c0 * outer, cy, cz + s0 * outer).setColor(r, g, b, a).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, -1f, 0f);
            vc.addVertex(mat, cx + c1 * outer, cy, cz + s1 * outer).setColor(r, g, b, a).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, -1f, 0f);
            vc.addVertex(mat, cx + c1 * inner, cy, cz + s1 * inner).setColor(r, g, b, a).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, -1f, 0f);
            vc.addVertex(mat, cx + c0 * inner, cy, cz + s0 * inner).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0f, -1f, 0f);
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
