package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.herb.HerbMinigameLogic;
import com.example.mod_template.herb.RpgHerbBlockEntity;
import com.example.mod_template.herb.RpgHerbTier;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/**
 * Diegetic 3D botanical minigame renderer for all 5 RPG herb tiers:
 * renders crisp camera-facing pixel diamonds, breathing bloom halos, crimson thorn traps,
 * orbiting 3D pollen/ember wisps with trailing motes, stem progress gems, and aim-lock brackets —
 * zero GUI windows or chat/actionbar text!
 */
public class RpgHerbBlockEntityRenderer implements BlockEntityRenderer<RpgHerbBlockEntity> {

    private static final ResourceLocation WHITE_TEX = ModTemplate.id("textures/misc/white.png");
    private static final double RENDER_DIST_SQR = 48.0 * 48.0;

    public RpgHerbBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public int getViewDistance() {
        return 48;
    }

    @Override
    public void render(
        RpgHerbBlockEntity be,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        int packedOverlay
    ) {
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 blockCenter = Vec3.atCenterOf(be.getBlockPos());
        double camDistSqr = camera.getPosition().distanceToSqr(blockCenter);
        if (camDistSqr > RENDER_DIST_SQR) {
            return;
        }

        // Calm Minecraft blending: when resting/idle, fade minigame indicators OUT beyond 6.5 blocks
        // so wild herbs & mushrooms blend seamlessly into vanilla biomes instead of glowing like beacons!
        float visibility = 1.0f;
        if (!be.isActive() && be.cutsLanded() == 0 && !be.isRegrowing()) {
            double dist = Math.sqrt(camDistSqr);
            if (dist >= 6.8) {
                return;
            }
            visibility = Mth.clamp((float) ((6.8 - dist) / 2.2), 0.0f, 1.0f);
            if (visibility <= 0.03f) {
                return;
            }
        }

        RpgHerbTier tier = be.getTier();
        float animTicks = be.interpolatedAnimTicks(partialTick);
        boolean nightOrRain = be.isNightOrRain();

        // Camera-facing right & up basis vectors for crisp pixel-art billboards
        Quaternionf camRot = camera.rotation();
        Vector3f camRight = new Vector3f(1.0f, 0.0f, 0.0f).rotate(camRot);
        Vector3f camUp = new Vector3f(0.0f, 1.0f, 0.0f).rotate(camRot);

        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        // ---------------------------------------------------------------------
        // State A: Creative Regenerating Herb regrowing on cooldown (visual sap motes!)
        // ---------------------------------------------------------------------
        if (be.isRegrowing()) {
            float prog = be.regrowthProgress();
            int motes = Math.max(1, Math.round(prog * 5.0f));
            for (int i = 0; i < motes; i++) {
                double ang = animTicks * 0.06 + i * (Math.PI * 2.0 / Math.max(1, motes));
                float r = 0.22f * (1.0f - prog * 0.35f);
                float mx = 0.5f + (float) Math.cos(ang) * r;
                float mz = 0.5f + (float) Math.sin(ang) * r;
                float my = 0.14f + prog * 0.35f + 0.04f * Mth.sin(animTicks * 0.15f + i);
                drawDiamond(vc, mat, camRight, camUp, mx, my, mz, 0.032f, withAlpha(tier.primaryGlowColor(), 190));
            }
            poseStack.popPose();
            return;
        }

        int cuts = be.cutsLanded();
        long seed = be.herbSeed();
        float flash = be.flashTicks() > 0 ? Math.min(1.0f, be.flashTicks() / 7.0f) : 0.0f;
        float missFlash = be.missFlashTicks() > 0 ? Math.min(1.0f, be.missFlashTicks() / 10.0f) : 0.0f;

        Vec3 target = HerbMinigameLogic.activeTargetLocal(tier, cuts, seed);
        float tx = (float) target.x;
        float ty = (float) target.y;
        float tz = (float) target.z;

        // ---------------------------------------------------------------------
        // Layer 1: Progress gems circling near the herb's base once active
        // ---------------------------------------------------------------------
        if (be.isActive() || cuts > 0) {
            int total = tier.cutsRequired();
            for (int i = 0; i < total; i++) {
                double angle = (i * Math.PI * 2.0 / total) + animTicks * 0.025;
                float gx = 0.5f + (float) Math.cos(angle) * 0.36f;
                float gz = 0.5f + (float) Math.sin(angle) * 0.36f;
                float gy = 0.10f + 0.015f * Mth.sin(animTicks * 0.12f + i);
                boolean lit = i < cuts;
                int col = lit ? tier.coreGlowColor() : withAlpha(tier.primaryGlowColor(), 75);
                drawDiamond(vc, mat, camRight, camUp, gx, gy, gz, lit ? 0.036f : 0.024f, col);
            }
        }

        // ---------------------------------------------------------------------
        // Layer 2: Tier-Specific Diegetic 3D Mechanic Visuals (smoothly faded by proximity when idle!)
        // ---------------------------------------------------------------------
        boolean readyToCut = true;
        boolean perfectTiming = true;
        final float vis = visibility;

        switch (tier.mechanic()) {
            case NODE_SEQUENCE -> {
                float pulse = 0.5f + 0.5f * Mth.sin(animTicks * 0.16f);
                int haloCol = fade(withAlpha(missFlash > 0 ? 0xFFE53935 : tier.primaryGlowColor(), (int) (85 + pulse * 55)), vis);
                int coreCol = fade(missFlash > 0 ? 0xFFFF5252 : lerpColor(tier.primaryGlowColor(), tier.coreGlowColor(), 0.5f + pulse * 0.45f), vis);
                drawDiamond(vc, mat, camRight, camUp, tx, ty, tz, 0.095f + pulse * 0.018f + flash * 0.03f, haloCol);
                drawDiamond(vc, mat, camRight, camUp, tx, ty, tz, 0.048f + pulse * 0.01f, coreCol);
            }
            case BREATHING_BLOOM -> {
                float open = HerbMinigameLogic.bloomOpenness(tier, animTicks, cuts);
                readyToCut = open >= 0.42f;
                perfectTiming = open >= 0.76f;

                float radius = 0.040f + open * 0.105f + flash * 0.025f;
                int outerCol;
                int innerCol;
                if (missFlash > 0.0f) {
                    outerCol = withAlpha(0xFFDC2626, 150);
                    innerCol = 0xFFFF6666;
                } else if (perfectTiming) {
                    outerCol = withAlpha(0xFFFFF176, 145);
                    innerCol = 0xFFFFFFFF;
                } else if (readyToCut) {
                    outerCol = withAlpha(tier.primaryGlowColor(), 110);
                    innerCol = tier.coreGlowColor();
                } else {
                    outerCol = withAlpha(0xFF154E52, 85);
                    innerCol = withAlpha(0xFF287478, 165);
                }
                drawRing(vc, mat, camRight, camUp, tx, ty, tz, radius, 0.016f, fade(outerCol, vis));
                drawDiamond(vc, mat, camRight, camUp, tx, ty, tz, 0.028f + open * 0.032f, fade(innerCol, vis));
            }
            case THORN_DODGE -> {
                float pulse = 0.5f + 0.5f * Mth.sin(animTicks * 0.20f);
                int haloCol = fade(withAlpha(missFlash > 0 ? 0xFFE53935 : tier.primaryGlowColor(), (int) (105 + pulse * 60)), vis);
                drawRing(vc, mat, camRight, camUp, tx, ty, tz, 0.095f + pulse * 0.014f, 0.015f, haloCol);
                drawDiamond(vc, mat, camRight, camUp, tx, ty, tz, 0.050f + pulse * 0.01f, fade(tier.coreGlowColor(), vis));

                List<Vec3> thorns = HerbMinigameLogic.thornTrapLocals(tier, cuts, seed, animTicks);
                float thornPulse = 0.5f + 0.5f * Mth.sin(animTicks * 0.32f);
                for (Vec3 th : thorns) {
                    drawCrimsonCross(
                        vc, mat, camRight, camUp,
                        (float) th.x, (float) th.y, (float) th.z,
                        0.082f + thornPulse * 0.016f,
                        fade(0xF0C61D2C, vis),
                        fade(0xFF4A0810, vis)
                    );
                }
            }
            case ORBIT_POLLEN -> {
                float align = HerbMinigameLogic.orbitAlignment(tier, animTicks, cuts, nightOrRain);
                float minGood = nightOrRain ? 0.34f : 0.44f;
                float minPerfect = nightOrRain ? 0.66f : 0.76f;
                readyToCut = align >= minGood;
                perfectTiming = align >= minPerfect;

                int ringCol = perfectTiming
                    ? withAlpha(0xFFFFF59D, 220)
                    : (readyToCut ? withAlpha(tier.primaryGlowColor(), 175) : withAlpha(tier.primaryGlowColor(), 80));
                drawRing(vc, mat, camRight, camUp, tx, ty, tz, 0.105f, perfectTiming ? 0.020f : 0.013f, fade(ringCol, vis));
                if (nightOrRain) {
                    drawRing(vc, mat, camRight, camUp, tx, ty, tz, 0.145f, 0.010f, fade(withAlpha(0xFFDCE8FF, 70), vis));
                }

                for (int trail = 5; trail >= 1; trail--) {
                    Vec3 tp = HerbMinigameLogic.orbitWispLocal(tier, animTicks - trail * 1.15f, cuts, nightOrRain);
                    float frac = 1.0f - trail / 6.0f;
                    drawDiamond(vc, mat, camRight, camUp, (float) tp.x, (float) tp.y, (float) tp.z,
                        0.020f + frac * 0.024f, fade(withAlpha(tier.primaryGlowColor(), (int) (45 + frac * 125)), vis));
                }
                Vec3 wisp = HerbMinigameLogic.orbitWispLocal(tier, animTicks, cuts, nightOrRain);
                int wispCore = perfectTiming ? 0xFFFFFFFF : tier.coreGlowColor();
                drawDiamond(vc, mat, camRight, camUp, (float) wisp.x, (float) wisp.y, (float) wisp.z, 0.072f, fade(withAlpha(tier.primaryGlowColor(), 130), vis));
                drawDiamond(vc, mat, camRight, camUp, (float) wisp.x, (float) wisp.y, (float) wisp.z, 0.044f, fade(wispCore, vis));
            }
        }

        // ---------------------------------------------------------------------
        // Layer 3: Crisp camera-facing crosshair aim-lock corner brackets!
        // ---------------------------------------------------------------------
        LocalPlayer player = mc.player;
        if (readyToCut && player != null && !player.isShiftKeyDown()) {
            Vec3 eye = player.getEyePosition(partialTick);
            Vec3 look = player.getViewVector(partialTick);
            Vec3 worldTarget = Vec3.atLowerCornerOf(be.getBlockPos()).add(target);
            Vec3 hit = HerbMinigameLogic.raySphereHit(eye, look, worldTarget, tier.hitRadiusBlocks(), 7.0);
            if (hit != null) {
                boolean spatialPerfect = hit.distanceTo(worldTarget) <= tier.perfectRadiusBlocks();
                boolean isPerfect = perfectTiming && (
                    tier.mechanic() == RpgHerbTier.HerbMechanic.ORBIT_POLLEN || spatialPerfect
                );
                int bracketCol = isPerfect ? 0xFFFFF59D : 0xDDFFFFFF;
                float spread = isPerfect ? 0.115f : 0.140f;
                drawCornerBrackets(vc, mat, camRight, camUp, tx, ty, tz, spread, 0.034f, bracketCol);
            }
        }

        poseStack.popPose();
    }

    private static void drawDiamond(
        VertexConsumer vc,
        Matrix4f mat,
        Vector3f right,
        Vector3f up,
        float cx, float cy, float cz,
        float radius,
        int argb
    ) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        float rx = right.x * radius, ry = right.y * radius, rz = right.z * radius;
        float ux = up.x * radius, uy = up.y * radius, uz = up.z * radius;

        vc.addVertex(mat, cx + ux, cy + uy, cz + uz).setColor(r, g, b, a).setUv(0.5f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
        vc.addVertex(mat, cx - rx, cy - ry, cz - rz).setColor(r, g, b, a).setUv(0f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
        vc.addVertex(mat, cx - ux, cy - uy, cz - uz).setColor(r, g, b, a).setUv(0.5f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
        vc.addVertex(mat, cx + rx, cy + ry, cz + rz).setColor(r, g, b, a).setUv(1f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }

    private static void drawRing(
        VertexConsumer vc,
        Matrix4f mat,
        Vector3f right,
        Vector3f up,
        float cx, float cy, float cz,
        float radius,
        float thickness,
        int argb
    ) {
        int segs = 12;
        float inner = Math.max(0.005f, radius - thickness);
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            putBillboardPt(vc, mat, right, up, cx, cy, cz, c0 * inner, s0 * inner, r, g, b, a);
            putBillboardPt(vc, mat, right, up, cx, cy, cz, c0 * radius, s0 * radius, r, g, b, a);
            putBillboardPt(vc, mat, right, up, cx, cy, cz, c1 * radius, s1 * radius, r, g, b, a);
            putBillboardPt(vc, mat, right, up, cx, cy, cz, c1 * inner, s1 * inner, r, g, b, a);
        }
    }

    private static void drawCrimsonCross(
        VertexConsumer vc,
        Matrix4f mat,
        Vector3f right,
        Vector3f up,
        float cx, float cy, float cz,
        float size,
        int innerCol,
        int rimCol
    ) {
        drawBar(vc, mat, right, up, cx, cy, cz, size * 1.15f, size * 0.34f, 1.0f, 1.0f, rimCol);
        drawBar(vc, mat, right, up, cx, cy, cz, size * 1.15f, size * 0.34f, 1.0f, -1.0f, rimCol);
        drawBar(vc, mat, right, up, cx, cy, cz, size, size * 0.20f, 1.0f, 1.0f, innerCol);
        drawBar(vc, mat, right, up, cx, cy, cz, size, size * 0.20f, 1.0f, -1.0f, innerCol);
    }

    private static void drawBar(
        VertexConsumer vc,
        Matrix4f mat,
        Vector3f right,
        Vector3f up,
        float cx, float cy, float cz,
        float halfLen,
        float halfThick,
        float dirX,
        float dirY,
        int argb
    ) {
        float inv = 1.0f / (float) Math.hypot(dirX, dirY);
        float dx = dirX * inv, dy = dirY * inv;
        float px = -dy * halfThick, py = dx * halfThick;
        float lx = dx * halfLen, ly = dy * halfLen;

        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        // CCW winding facing the camera: (dir) x (perp) = +Z_cam
        putBillboardPt(vc, mat, right, up, cx, cy, cz, -lx - px, -ly - py, r, g, b, a);
        putBillboardPt(vc, mat, right, up, cx, cy, cz, lx - px, ly - py, r, g, b, a);
        putBillboardPt(vc, mat, right, up, cx, cy, cz, lx + px, ly + py, r, g, b, a);
        putBillboardPt(vc, mat, right, up, cx, cy, cz, -lx + px, -ly + py, r, g, b, a);
    }

    private static void drawCornerBrackets(
        VertexConsumer vc,
        Matrix4f mat,
        Vector3f right,
        Vector3f up,
        float cx, float cy, float cz,
        float spread,
        float size,
        int argb
    ) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        for (int sx : new int[] { -1, 1 }) {
            for (int sy : new int[] { -1, 1 }) {
                float ox = sx * spread;
                float oy = sy * spread;
                float x0 = sx < 0 ? ox - size : ox;
                float x1 = sx < 0 ? ox : ox + size;
                float y0 = sy < 0 ? oy - size : oy;
                float y1 = sy < 0 ? oy : oy + size;
                // CCW winding facing the camera: (+right) x (+up) = +Z_cam
                putBillboardPt(vc, mat, right, up, cx, cy, cz, x0, y0, r, g, b, a);
                putBillboardPt(vc, mat, right, up, cx, cy, cz, x1, y0, r, g, b, a);
                putBillboardPt(vc, mat, right, up, cx, cy, cz, x1, y1, r, g, b, a);
                putBillboardPt(vc, mat, right, up, cx, cy, cz, x0, y1, r, g, b, a);
            }
        }
    }

    private static void putBillboardPt(
        VertexConsumer vc,
        Matrix4f mat,
        Vector3f right,
        Vector3f up,
        float cx, float cy, float cz,
        float u, float v,
        int r, int g, int b, int a
    ) {
        float x = cx + right.x * u + up.x * v;
        float y = cy + right.y * u + up.y * v;
        float z = cz + right.z * u + up.z * v;
        vc.addVertex(mat, x, y, z)
            .setColor(r, g, b, a)
            .setUv(0f, 0f)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT)
            .setNormal(0, 1, 0);
    }

    private static int lerpColor(int argbA, int argbB, float t) {
        float k = Mth.clamp(t, 0.0f, 1.0f);
        int aA = (argbA >>> 24) & 0xFF, rA = (argbA >>> 16) & 0xFF, gA = (argbA >>> 8) & 0xFF, bA = argbA & 0xFF;
        int aB = (argbB >>> 24) & 0xFF, rB = (argbB >>> 16) & 0xFF, gB = (argbB >>> 8) & 0xFF, bB = argbB & 0xFF;
        return (((int) (aA + (aB - aA) * k)) << 24)
            | (((int) (rA + (rB - rA) * k)) << 16)
            | (((int) (gA + (gB - gA) * k)) << 8)
            | (int) (bA + (bB - bA) * k);
    }

    private static int withAlpha(int argb, int alpha) {
        return ((alpha & 0xFF) << 24) | (argb & 0x00FFFFFF);
    }

    private static int fade(int argb, float factor) {
        int a = Math.round(((argb >>> 24) & 0xFF) * Mth.clamp(factor, 0.0f, 1.0f));
        return ((a & 0xFF) << 24) | (argb & 0x00FFFFFF);
    }
}
