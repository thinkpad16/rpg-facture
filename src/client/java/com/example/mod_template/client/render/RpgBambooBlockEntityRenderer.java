package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.bamboo.BambooMinigameLogic;
import com.example.mod_template.bamboo.BambooStalk;
import com.example.mod_template.bamboo.RpgBambooBlockEntity;
import com.example.mod_template.bamboo.RpgBambooTier;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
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
 * Diegetic vertical 3D bamboo harvesting renderer:
 * wraps luminous horizontal 3D slice rings cleanly around the segmented bamboo culm,
 * renders gliding vertical Mist sap rings, orbiting crimson Amber thorn-knots,
 * helical spiraling Moon spirit wisps with trailing motes, completed joint notches, and aim-lock brackets.
 */
public class RpgBambooBlockEntityRenderer implements BlockEntityRenderer<RpgBambooBlockEntity> {

    private static final ResourceLocation WHITE_TEX = ModTemplate.id("textures/misc/white.png");
    private static final double RENDER_DIST_SQR = 48.0 * 48.0;

    public RpgBambooBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    /** Gentle 40% biome grass tint blend for Jade Valley Reed so groves harmonize naturally with their biome! */
    public static int computeJadeTint(@Nullable BlockAndTintGetter level, @Nullable BlockPos pos) {
        if (level == null || pos == null) {
            return 0xDCF2D0;
        }
        int grass = BiomeColors.getAverageGrassColor(level, pos);
        int gr = (grass >>> 16) & 0xFF;
        int gg = (grass >>> 8) & 0xFF;
        int gb = grass & 0xFF;
        int r = Math.round(255 * 0.60f + gr * 0.40f);
        int g = Math.round(255 * 0.60f + gg * 0.40f);
        int b = Math.round(255 * 0.60f + gb * 0.40f);
        return (r << 16) | (g << 8) | b;
    }

    @Override
    public boolean shouldRenderOffScreen(RpgBambooBlockEntity be) {
        return be.isBaseController();
    }

    @Override
    public int getViewDistance() {
        return 48;
    }

    @Override
    public void render(
        RpgBambooBlockEntity be,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        int packedOverlay
    ) {
        if (!be.isBaseController()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        BlockPos basePos = be.getBlockPos();
        BambooStalk stalk = be.discoverStalk();
        Vec3 midPoint = new Vec3(basePos.getX() + 0.5, basePos.getY() + stalk.height() * 0.5, basePos.getZ() + 0.5);
        if (camera.getPosition().distanceToSqr(midPoint) > RENDER_DIST_SQR) {
            return;
        }

        int cuts = be.cutsLanded();
        boolean active = be.isActive();
        boolean onCooldown = be.isOnCooldown();
        Vec3 activeJointWorld = BambooMinigameLogic.activeJointCenter(stalk, cuts);

        // Calm Minecraft blending: hide idle bamboo rings smoothly beyond 6.8 blocks!
        float vis = 1.0f;
        if (!active && cuts == 0 && !onCooldown) {
            double dist = Math.min(camera.getPosition().distanceTo(activeJointWorld), camera.getPosition().distanceTo(midPoint));
            if (dist >= 6.8) {
                return;
            }
            vis = Mth.clamp((float) ((6.8 - dist) / 2.2), 0.0f, 1.0f);
            if (vis <= 0.03f) {
                return;
            }
        }

        RpgBambooTier tier = stalk.tier();
        float animTicks = be.interpolatedAnimTicks(partialTick);
        boolean nightOrRain = be.isNightOrRain();
        Quaternionf camRot = camera.rotation();
        Vector3f camRight = new Vector3f(1.0f, 0.0f, 0.0f).rotate(camRot);
        Vector3f camUp = new Vector3f(0.0f, 1.0f, 0.0f).rotate(camRot);

        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        // State A: Creative regenerating bamboo regrowing upward from cut stub!
        if (onCooldown) {
            float prog = be.regrowthProgress();
            int motes = Math.max(1, Math.round(prog * 6.0f));
            for (int i = 0; i < motes; i++) {
                double ang = animTicks * 0.08 + i * (Math.PI * 2.0 / Math.max(1, motes));
                float r = 0.22f * (1.0f - prog * 0.25f);
                float mx = 0.5f + (float) Math.cos(ang) * r;
                float mz = 0.5f + (float) Math.sin(ang) * r;
                float my = 0.25f + (i / (float) Math.max(1, motes)) * (0.45f + prog * 1.4f);
                drawDiamond(vc, mat, camRight, camUp, mx, my, mz, 0.032f, withAlpha(tier.primaryGlowColor(), 185));
            }
            poseStack.popPose();
            return;
        }

        float flash = be.flashTicks() > 0 ? Math.min(1.0f, be.flashTicks() / 7.0f) : 0.0f;
        float missFlash = be.missFlashTicks() > 0 ? Math.min(1.0f, be.missFlashTicks() / 10.0f) : 0.0f;
        float jy = (float) (activeJointWorld.y - basePos.getY());
        // Wide clearance for twin-stalk Mist Bamboo & broad-collared Amber Cane so rings never clip into culms!
        float ringR = switch (tier) {
            case MIST -> 0.34f;
            case AMBER -> 0.30f;
            default -> (float) BambooMinigameLogic.RING_RADIUS;
        };

        // Layer 1: Faint glowing rings marking already-sliced lower joints up the stalk!
        if (cuts > 0) {
            for (int c = 0; c < cuts; c++) {
                float cy = (float) (BambooMinigameLogic.activeJointWorldY(stalk, c) - basePos.getY());
                drawHorizontalCollar3D(vc, mat, 0.5f, cy, 0.5f, ringR - 0.02f, 0.022f, withAlpha(tier.coreGlowColor(), 145));
            }
        }

        // Layer 2: Tier-Specific Vertical Bamboo Mechanics!
        boolean readyToCut = true;
        boolean perfectTiming = true;
        switch (tier.mechanic()) {
            case ASCENDING_JOINTS -> {
                float pulse = 0.5f + 0.5f * Mth.sin(animTicks * 0.18f);
                int collarCol = fade(withAlpha(missFlash > 0 ? 0xFFE53935 : tier.primaryGlowColor(), (int) (145 + pulse * 70)), vis);
                int coreCol = fade(missFlash > 0 ? 0xFFFF5252 : tier.coreGlowColor(), vis);
                drawHorizontalCollar3D(vc, mat, 0.5f, jy, 0.5f, ringR + pulse * 0.02f + flash * 0.03f, 0.036f, collarCol);
                drawHorizontalCollar3D(vc, mat, 0.5f, jy, 0.5f, ringR - 0.01f, 0.018f, coreCol);
                // Crisp directional upward sap spark orbiting the cut line
                double sparkAng = animTicks * 0.09;
                drawDiamond(vc, mat, camRight, camUp,
                    0.5f + (float) Math.cos(sparkAng) * (ringR + 0.02f), jy, 0.5f + (float) Math.sin(sparkAng) * (ringR + 0.02f),
                    0.044f, coreCol);
            }
            case SLIDING_SAP_RING -> {
                float align = BambooMinigameLogic.slidingRingAlignment(stalk, animTicks, cuts);
                readyToCut = align >= 0.36f;
                perfectTiming = align >= 0.72f;
                float slideY = (float) (BambooMinigameLogic.slidingRingWorldY(stalk, animTicks, cuts) - basePos.getY());

                // Stationary target joint notch ring
                int targetCol = perfectTiming
                    ? withAlpha(0xFFFFF59D, 225)
                    : (readyToCut ? withAlpha(tier.coreGlowColor(), 180) : withAlpha(tier.primaryGlowColor(), 95));
                drawHorizontalCollar3D(vc, mat, 0.5f, jy, 0.5f, ringR + 0.035f, perfectTiming ? 0.038f : 0.024f, fade(targetCol, vis));

                // Gliding horizontal sap ring travelling UP and DOWN the vertical bamboo culm!
                int glideCol = missFlash > 0 ? withAlpha(0xFFEF4444, 210)
                    : (perfectTiming ? 0xFFFFFFFF : withAlpha(tier.primaryGlowColor(), 215));
                drawHorizontalCollar3D(vc, mat, 0.5f, slideY, 0.5f, ringR - 0.005f, 0.032f, fade(glideCol, vis));
                // Subtle vertical motion trail motes behind the gliding sap ring
                float prevY = (float) (BambooMinigameLogic.slidingRingWorldY(stalk, animTicks - 2.2f, cuts) - basePos.getY());
                drawHorizontalCollar3D(vc, mat, 0.5f, prevY, 0.5f, ringR - 0.015f, 0.016f, fade(withAlpha(tier.primaryGlowColor(), 85), vis));
            }
            case KNOT_DODGE -> {
                float pulse = 0.5f + 0.5f * Mth.sin(animTicks * 0.20f);
                int collarCol = fade(withAlpha(missFlash > 0 ? 0xFFE53935 : tier.primaryGlowColor(), (int) (150 + pulse * 65)), vis);
                drawHorizontalCollar3D(vc, mat, 0.5f, jy, 0.5f, ringR + pulse * 0.015f, 0.034f, collarCol);
                drawHorizontalCollar3D(vc, mat, 0.5f, jy, 0.5f, ringR - 0.01f, 0.016f, fade(tier.coreGlowColor(), vis));

                // Spiky crimson thorn-knots orbiting horizontally around the bamboo joint!
                float knotPulse = 0.5f + 0.5f * Mth.sin(animTicks * 0.32f);
                for (Vec3 knot : BambooMinigameLogic.thornKnotWorlds(stalk, cuts, animTicks)) {
                    drawCrimsonCross(vc, mat, camRight, camUp,
                        (float) (knot.x - basePos.getX()),
                        (float) (knot.y - basePos.getY()),
                        (float) (knot.z - basePos.getZ()),
                        0.082f + knotPulse * 0.016f,
                        fade(0xF0C61D2C, vis),
                        fade(0xFF4A0810, vis));
                }
            }
            case SPIRAL_SPIRIT -> {
                float align = BambooMinigameLogic.spiralAlignment(stalk, cuts, animTicks, nightOrRain);
                float minGood = nightOrRain ? 0.34f : 0.44f;
                float minPerfect = nightOrRain ? 0.66f : 0.76f;
                readyToCut = align >= minGood;
                perfectTiming = align >= minPerfect;

                int moonRingCol = perfectTiming
                    ? withAlpha(0xFFFFF59D, 230)
                    : (readyToCut ? withAlpha(tier.primaryGlowColor(), 185) : withAlpha(tier.primaryGlowColor(), 90));
                drawHorizontalCollar3D(vc, mat, 0.5f, jy, 0.5f, ringR + 0.02f, perfectTiming ? 0.040f : 0.024f, fade(moonRingCol, vis));

                // 6-mote helical spirit trail spiraling gracefully around the vertical bamboo stalk!
                for (int trail = 6; trail >= 1; trail--) {
                    Vec3 tp = BambooMinigameLogic.spiralWispWorld(stalk, cuts, animTicks - trail * 1.15f, nightOrRain);
                    float frac = 1.0f - trail / 7.0f;
                    drawDiamond(vc, mat, camRight, camUp,
                        (float) (tp.x - basePos.getX()), (float) (tp.y - basePos.getY()), (float) (tp.z - basePos.getZ()),
                        0.020f + frac * 0.024f, fade(withAlpha(tier.primaryGlowColor(), (int) (45 + frac * 135)), vis));
                }
                Vec3 wisp = BambooMinigameLogic.spiralWispWorld(stalk, cuts, animTicks, nightOrRain);
                float wx = (float) (wisp.x - basePos.getX());
                float wy = (float) (wisp.y - basePos.getY());
                float wz = (float) (wisp.z - basePos.getZ());
                drawDiamond(vc, mat, camRight, camUp, wx, wy, wz, 0.072f, fade(withAlpha(tier.primaryGlowColor(), 140), vis));
                drawDiamond(vc, mat, camRight, camUp, wx, wy, wz, 0.044f, fade(perfectTiming ? 0xFFFFFFFF : tier.coreGlowColor(), vis));
            }
        }

        // Layer 3: Crosshair aim-lock brackets centered cleanly on the active bamboo joint!
        LocalPlayer player = mc.player;
        if (readyToCut && player != null && !player.isShiftKeyDown()) {
            Vec3 eye = player.getEyePosition(partialTick);
            Vec3 look = player.getViewVector(partialTick);
            Vec3 hit = BambooMinigameLogic.raySphereHit(eye, look, activeJointWorld, BambooMinigameLogic.RING_RADIUS + tier.hitRadiusBlocks() * 0.65, 7.0);
            if (hit != null) {
                boolean spatialPerfect = Math.abs(hit.y - activeJointWorld.y) <= tier.perfectRadiusBlocks();
                boolean isPerfect = perfectTiming && (
                    tier.mechanic() == RpgBambooTier.BambooMechanic.SLIDING_SAP_RING
                        || tier.mechanic() == RpgBambooTier.BambooMechanic.SPIRAL_SPIRIT
                        || spatialPerfect
                );
                int bracketCol = isPerfect ? 0xFFFFF59D : 0xDDFFFFFF;
                drawCornerBrackets(vc, mat, camRight, camUp, 0.5f, jy, 0.5f, isPerfect ? 0.20f : 0.24f, 0.040f, bracketCol);
            }
        }

        poseStack.popPose();
    }

    /**
     * Renders a sleek double-sided 3D horizontal glowing collar ring wrapping 360° around the bamboo culm!
     */
    private static void drawHorizontalCollar3D(
        VertexConsumer vc,
        Matrix4f mat,
        float cx, float cy, float cz,
        float radius,
        float height,
        int argb
    ) {
        int segs = 16;
        float halfH = height * 0.5f;
        int a = (argb >>> 24) & 0xFF, r = (argb >>> 16) & 0xFF, g = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        if (a <= 2) {
            return;
        }
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float x0 = cx + Mth.cos(a0) * radius;
            float z0 = cz + Mth.sin(a0) * radius;
            float x1 = cx + Mth.cos(a1) * radius;
            float z1 = cz + Mth.sin(a1) * radius;

            // Outward ribbon quad
            vc.addVertex(mat, x0, cy - halfH, z0).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            vc.addVertex(mat, x1, cy - halfH, z1).setColor(r, g, b, a).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            vc.addVertex(mat, x1, cy + halfH, z1).setColor(r, g, b, a).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            vc.addVertex(mat, x0, cy + halfH, z0).setColor(r, g, b, a).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);

            // Inward ribbon quad (visible from across the stalk)
            vc.addVertex(mat, x1, cy - halfH, z1).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            vc.addVertex(mat, x0, cy - halfH, z0).setColor(r, g, b, a).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            vc.addVertex(mat, x0, cy + halfH, z0).setColor(r, g, b, a).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            vc.addVertex(mat, x1, cy + halfH, z1).setColor(r, g, b, a).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
        }
    }

    private static void drawDiamond(VertexConsumer vc, Matrix4f mat, Vector3f right, Vector3f up, float cx, float cy, float cz, float radius, int argb) {
        int a = (argb >>> 24) & 0xFF, r = (argb >>> 16) & 0xFF, g = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        float rx = right.x * radius, ry = right.y * radius, rz = right.z * radius;
        float ux = up.x * radius, uy = up.y * radius, uz = up.z * radius;
        vc.addVertex(mat, cx + ux, cy + uy, cz + uz).setColor(r, g, b, a).setUv(0.5f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
        vc.addVertex(mat, cx - rx, cy - ry, cz - rz).setColor(r, g, b, a).setUv(0f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
        vc.addVertex(mat, cx - ux, cy - uy, cz - uz).setColor(r, g, b, a).setUv(0.5f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
        vc.addVertex(mat, cx + rx, cy + ry, cz + rz).setColor(r, g, b, a).setUv(1f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }

    private static void drawCrimsonCross(VertexConsumer vc, Matrix4f mat, Vector3f right, Vector3f up, float cx, float cy, float cz, float size, int innerCol, int rimCol) {
        drawBar(vc, mat, right, up, cx, cy, cz, size * 1.15f, size * 0.34f, 1.0f, 1.0f, rimCol);
        drawBar(vc, mat, right, up, cx, cy, cz, size * 1.15f, size * 0.34f, 1.0f, -1.0f, rimCol);
        drawBar(vc, mat, right, up, cx, cy, cz, size, size * 0.20f, 1.0f, 1.0f, innerCol);
        drawBar(vc, mat, right, up, cx, cy, cz, size, size * 0.20f, 1.0f, -1.0f, innerCol);
    }

    private static void drawBar(VertexConsumer vc, Matrix4f mat, Vector3f right, Vector3f up, float cx, float cy, float cz, float halfLen, float halfThick, float dirX, float dirY, int argb) {
        float inv = 1.0f / (float) Math.hypot(dirX, dirY);
        float dx = dirX * inv, dy = dirY * inv;
        float px = -dy * halfThick, py = dx * halfThick;
        float lx = dx * halfLen, ly = dy * halfLen;
        int a = (argb >>> 24) & 0xFF, r = (argb >>> 16) & 0xFF, g = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        putBillboardPt(vc, mat, right, up, cx, cy, cz, -lx - px, -ly - py, r, g, b, a);
        putBillboardPt(vc, mat, right, up, cx, cy, cz, lx - px, ly - py, r, g, b, a);
        putBillboardPt(vc, mat, right, up, cx, cy, cz, lx + px, ly + py, r, g, b, a);
        putBillboardPt(vc, mat, right, up, cx, cy, cz, -lx + px, -ly + py, r, g, b, a);
    }

    private static void drawCornerBrackets(VertexConsumer vc, Matrix4f mat, Vector3f right, Vector3f up, float cx, float cy, float cz, float spread, float size, int argb) {
        int a = (argb >>> 24) & 0xFF, r = (argb >>> 16) & 0xFF, g = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        for (int sx : new int[] { -1, 1 }) {
            for (int sy : new int[] { -1, 1 }) {
                float ox = sx * spread, oy = sy * spread;
                float x0 = sx < 0 ? ox - size : ox, x1 = sx < 0 ? ox : ox + size;
                float y0 = sy < 0 ? oy - size : oy, y1 = sy < 0 ? oy : oy + size;
                putBillboardPt(vc, mat, right, up, cx, cy, cz, x0, y0, r, g, b, a);
                putBillboardPt(vc, mat, right, up, cx, cy, cz, x1, y0, r, g, b, a);
                putBillboardPt(vc, mat, right, up, cx, cy, cz, x1, y1, r, g, b, a);
                putBillboardPt(vc, mat, right, up, cx, cy, cz, x0, y1, r, g, b, a);
            }
        }
    }

    private static void putBillboardPt(VertexConsumer vc, Matrix4f mat, Vector3f right, Vector3f up, float cx, float cy, float cz, float u, float v, int r, int g, int b, int a) {
        vc.addVertex(mat, cx + right.x * u + up.x * v, cy + right.y * u + up.y * v, cz + right.z * u + up.z * v)
            .setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }

    private static int withAlpha(int argb, int alpha) {
        return ((alpha & 0xFF) << 24) | (argb & 0x00FFFFFF);
    }

    private static int fade(int argb, float factor) {
        int a = Math.round(((argb >>> 24) & 0xFF) * Mth.clamp(factor, 0.0f, 1.0f));
        return ((a & 0xFF) << 24) | (argb & 0x00FFFFFF);
    }
}
