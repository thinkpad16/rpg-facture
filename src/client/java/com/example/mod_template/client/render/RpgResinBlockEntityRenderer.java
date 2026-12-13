package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.resin.ResinMinigameLogic;
import com.example.mod_template.resin.RpgResinBlockEntity;
import com.example.mod_template.resin.RpgResinTier;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.Map;

/**
 * Dual-layer renderer for all 4 dripping RPG Tree Resin tiers:
 * <ol>
 *   <li><b>Living Animated 3D Dripping Stream & Ground Puddle</b> (always visible up to 48 blocks):
 *       renders textured glossy 3D resin droplets swelling at the bark lip, stretching, falling down
 *       the vertical tree trunk (1..6 blocks!), and splashing into a glistening multi-layered 3D resin
 *       puddle with expanding ripples directly on the ground underneath!</li>
 *   <li><b>Diegetic 3D Harvesting Minigame Layer</b> (calmly hidden beyond 6.8 blocks when idle):
 *       swelling Pine catch aura, Birch mid-trunk intercept ring, Crimson puddle ripple & charred-crust trap,
 *       Aether converging dual-stream wisp, progress pips, and aim-lock brackets.</li>
 * </ol>
 */
public class RpgResinBlockEntityRenderer implements BlockEntityRenderer<RpgResinBlockEntity> {

    private static final ResourceLocation WHITE_TEX = ModTemplate.id("textures/misc/white.png");
    private static final Map<RpgResinTier, ResourceLocation> GLOB_TEXTURES = new EnumMap<>(RpgResinTier.class);
    private static final double RENDER_DIST_SQR = 48.0 * 48.0;

    static {
        for (RpgResinTier t : RpgResinTier.values()) {
            GLOB_TEXTURES.put(t, ModTemplate.id("textures/block/" + t.id() + "_glob.png"));
        }
    }

    public RpgResinBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public boolean shouldRenderOffScreen(RpgResinBlockEntity be) {
        // Keep rendering falling droplets & ground puddle even when looking down at the tree base!
        return true;
    }

    @Override
    public int getViewDistance() {
        return 48;
    }

    @Override
    public void render(
        RpgResinBlockEntity be,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        int packedOverlay
    ) {
        Level level = be.getLevel();
        if (level == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        BlockPos pos = be.getBlockPos();
        if (camera.getPosition().distanceToSqr(Vec3.atCenterOf(pos)) > RENDER_DIST_SQR) {
            return;
        }

        RpgResinTier tier = be.getTier();
        Direction facing = be.getFacing();
        boolean onCooldown = be.isOnCooldown();
        float animTicks = be.interpolatedAnimTicks(partialTick);
        double dropHeight = be.findDropHeightBlocks();

        // Layer 1: Living textured 3D falling resin droplets + glistening ground puddle!
        if (!onCooldown && dropHeight >= 0.0) {
            renderDrippingStreamAndPuddle(level, pos, tier, facing, dropHeight, animTicks, poseStack, bufferSource);
        }

        // Layer 2: Diegetic 3D minigame indicators (calmly faded out beyond 6.8 blocks when idle!)
        renderMinigameVisuals(be, pos, tier, facing, Math.max(0.0, dropHeight), onCooldown, animTicks, partialTick, camera, poseStack, bufferSource);
    }

    private void renderDrippingStreamAndPuddle(
        Level level,
        BlockPos pos,
        RpgResinTier tier,
        Direction facing,
        double dropHeight,
        float animTicks,
        PoseStack poseStack,
        MultiBufferSource bufferSource
    ) {
        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityCutout(GLOB_TEXTURES.get(tier)));
        boolean emissive = (tier == RpgResinTier.ANCIENT);

        int slots = dropHeight >= 2.6 ? 4 : (dropHeight >= 1.4 ? 3 : 2);
        float cycleTicks = switch (tier) {
            case RAW_SAP -> 48.0f;
            case AMBER -> 54.0f;
            case BLOOD -> 64.0f;
            case ANCIENT -> 58.0f;
        };

        float strongestSplash = 0.0f;
        for (int s = 0; s < slots; s++) {
            float phase = ResinMinigameLogic.dropletCycle(animTicks, s, slots, cycleTicks);
            Vec3 worldPt = ResinMinigameLogic.dropletWorldPos(pos, facing, dropHeight, phase);
            float scale = ResinMinigameLogic.dropletScale(phase);

            if (phase > 0.92f) {
                strongestSplash = Math.max(strongestSplash, (phase - 0.92f) / 0.08f);
            } else if (phase < 0.10f) {
                strongestSplash = Math.max(strongestSplash, 1.0f - phase / 0.10f);
            }

            float lx = (float) (worldPt.x - pos.getX());
            float ly = (float) (worldPt.y - pos.getY());
            float lz = (float) (worldPt.z - pos.getZ());
            int dropLight = emissive ? LightTexture.FULL_BRIGHT : LevelRenderer.getLightColor(level, BlockPos.containing(worldPt));

            // Sleek, realistic Minecraft pixel-scale bark-hugging droplets (varied silhouette per oak tier!)
            float baseW = switch (tier) {
                case RAW_SAP -> 0.023f;  // slender runny oak sap droplet
                case AMBER -> 0.029f;    // plump classic resin tear
                case BLOOD -> 0.034f;    // thick heavy burgundy wax drop
                case ANCIENT -> 0.028f;  // faceted golden-amber teardrop
            };
            float hw = baseW * scale;
            float hh = (baseW * 1.65f) * scale;
            drawAxisBox(vc, mat, lx - hw, ly - hh, lz - hw, lx + hw, ly + hh * 0.65f, lz + hw, dropLight, 0.25f, 0.25f, 0.65f, 0.75f);
            if (phase >= 0.30f) {
                float nw = hw * 0.50f;
                drawAxisBox(vc, mat, lx - nw, ly + hh * 0.65f, lz - nw, lx + nw, ly + hh * 1.40f, lz + nw, dropLight, 0.35f, 0.10f, 0.55f, 0.40f);
            }
        }

        // Sleek, flat, organic liquid oak resin puddle pooling naturally on the ground at the roots (zero boxy cake!)
        Vec3 puddleWorld = ResinMinigameLogic.puddleCenterWorld(pos, facing, dropHeight);
        float px = (float) (puddleWorld.x - pos.getX());
        float py = (float) (puddleWorld.y - pos.getY());
        float pz = (float) (puddleWorld.z - pos.getZ());
        int puddleLight = emissive ? LightTexture.FULL_BRIGHT : LevelRenderer.getLightColor(level, BlockPos.containing(puddleWorld.add(0, 0.15, 0)));

        float tierRadius = switch (tier) {
            case RAW_SAP -> 0.155f;
            case AMBER -> 0.185f;
            case BLOOD -> 0.205f;
            case ANCIENT -> 0.190f;
        };
        float breathe = 0.009f * Mth.sin(animTicks * 0.08f) + strongestSplash * 0.016f;
        float rOuter = tierRadius + breathe;
        float rInner = rOuter * 0.58f;
        // Ultra-thin organic 2-lobe liquid coat (0.14..0.28px thin — blends seamlessly with grass & roots!)
        drawAxisBox(vc, mat, px - rOuter, py, pz - rOuter * 0.68f, px + rOuter, py + 0.010f, pz + rOuter * 0.68f, puddleLight, 0.08f, 0.18f, 0.92f, 0.82f);
        drawAxisBox(vc, mat, px - rOuter * 0.68f, py + 0.002f, pz - rOuter, px + rOuter * 0.68f, py + 0.012f, pz + rOuter, puddleLight, 0.18f, 0.08f, 0.82f, 0.92f);
        drawAxisBox(vc, mat, px - rInner, py + 0.012f, pz - rInner, px + rInner, py + 0.020f, pz + rInner, puddleLight, 0.25f, 0.25f, 0.75f, 0.75f);

        poseStack.popPose();

        // Subtle translucent splash ripple ring expanding across the ground puddle whenever a droplet lands!
        if (strongestSplash > 0.05f) {
            poseStack.pushPose();
            Matrix4f rMat = poseStack.last().pose();
            VertexConsumer tVc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
            float rippleR = rInner + (1.0f - strongestSplash) * 0.13f;
            int alpha = Math.round(strongestSplash * 135.0f);
            drawHorizontalGroundRing(tVc, rMat, px, py + 0.024f, pz, rippleR, 0.018f, withAlpha(tier.coreGlowColor(), alpha));
            poseStack.popPose();
        }
    }

    private void renderMinigameVisuals(
        RpgResinBlockEntity be,
        BlockPos pos,
        RpgResinTier tier,
        Direction facing,
        double dropHeight,
        boolean onCooldown,
        float animTicks,
        float partialTick,
        Camera camera,
        PoseStack poseStack,
        MultiBufferSource bufferSource
    ) {
        Vec3 pocketWorld = ResinMinigameLogic.pocketCenterWorld(pos, facing);
        Vec3 lipWorld = ResinMinigameLogic.dripLipWorld(pos, facing);
        Vec3 puddleWorld = ResinMinigameLogic.puddleCenterWorld(pos, facing, dropHeight);
        int cuts = be.cutsLanded();

        // Hide idle minigame rings cleanly beyond 6.8 blocks so wild forest trees look 100% natural!
        float vis = 1.0f;
        if (!be.isActive() && cuts == 0 && !onCooldown) {
            double dist = Math.min(camera.getPosition().distanceTo(pocketWorld), camera.getPosition().distanceTo(puddleWorld));
            if (dist >= 6.8) {
                return;
            }
            vis = Mth.clamp((float) ((6.8 - dist) / 2.2), 0.0f, 1.0f);
            if (vis <= 0.03f) {
                return;
            }
        }

        boolean nightOrRain = be.isNightOrRain();
        Quaternionf camRot = camera.rotation();
        Vector3f camRight = new Vector3f(1.0f, 0.0f, 0.0f).rotate(camRot);
        Vector3f camUp = new Vector3f(0.0f, 1.0f, 0.0f).rotate(camRot);

        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        // Cooldown: gentle ascending sap beads refilling the dried bark scar
        if (onCooldown) {
            float prog = be.regrowthProgress();
            int motes = Math.max(1, Math.round(prog * 4.0f));
            float cx = (float) (pocketWorld.x - pos.getX());
            float cy = (float) (pocketWorld.y - pos.getY());
            float cz = (float) (pocketWorld.z - pos.getZ());
            for (int i = 0; i < motes; i++) {
                double ang = animTicks * 0.07 + i * (Math.PI * 2.0 / Math.max(1, motes));
                float r = 0.14f * (1.0f - prog * 0.35f);
                drawDiamond(vc, mat, camRight, camUp,
                    cx + camRight.x * (float) Math.cos(ang) * r,
                    cy + (float) Math.sin(ang) * r,
                    cz + camRight.z * (float) Math.cos(ang) * r,
                    0.028f, withAlpha(tier.primaryGlowColor(), 185));
            }
            poseStack.popPose();
            return;
        }

        float flash = be.flashTicks() > 0 ? Math.min(1.0f, be.flashTicks() / 7.0f) : 0.0f;
        float missFlash = be.missFlashTicks() > 0 ? Math.min(1.0f, be.missFlashTicks() / 10.0f) : 0.0f;

        float px = (float) (pocketWorld.x - pos.getX());
        float py = (float) (pocketWorld.y - pos.getY());
        float pz = (float) (pocketWorld.z - pos.getZ());
        float lx = (float) (lipWorld.x - pos.getX());
        float ly = (float) (lipWorld.y - pos.getY());
        float lz = (float) (lipWorld.z - pos.getZ());

        // Progress pips arranged neatly above the resin pocket once active
        if (be.isActive() || cuts > 0) {
            int total = tier.cutsRequired();
            float tx = -facing.getStepZ();
            float tz = facing.getStepX();
            for (int i = 0; i < total; i++) {
                float off = (i - (total - 1) * 0.5f) * 0.10f;
                boolean lit = i < cuts;
                int col = lit ? tier.coreGlowColor() : withAlpha(tier.primaryGlowColor(), 80);
                drawDiamond(vc, mat, camRight, camUp, px + tx * off, py + 0.34f, pz + tz * off, lit ? 0.032f : 0.022f, col);
            }
        }

        boolean readyToCut = true;
        boolean perfectTiming = true;
        Vec3 aimTargetWorld = pocketWorld;

        switch (tier.mechanic()) {
            case SWELL_CATCH -> {
                float ripe = ResinMinigameLogic.pineSwellRipeness(animTicks, cuts);
                readyToCut = ripe >= 0.42f;
                perfectTiming = ripe >= 0.74f;
                aimTargetWorld = lipWorld;

                float radius = 0.042f + ripe * 0.092f + flash * 0.025f;
                int ringCol = missFlash > 0 ? withAlpha(0xFFDC2626, 160)
                    : (perfectTiming ? withAlpha(0xFFFFF59D, 210) : (readyToCut ? withAlpha(tier.primaryGlowColor(), 135) : withAlpha(0xFF6B4212, 85)));
                int coreCol = missFlash > 0 ? 0xFFFF6666 : (perfectTiming ? 0xFFFFFFFF : tier.coreGlowColor());
                drawBillboardRing(vc, mat, camRight, camUp, lx, ly, lz, radius, 0.016f, fade(ringCol, vis));
                drawDiamond(vc, mat, camRight, camUp, lx, ly, lz, 0.024f + ripe * 0.034f, fade(coreCol, vis));
            }
            case DRIP_INTERCEPT -> {
                float align = ResinMinigameLogic.birchInterceptAlignment(pos, facing, dropHeight, animTicks, cuts);
                readyToCut = align >= 0.38f;
                perfectTiming = align >= 0.72f;
                double catchY = ResinMinigameLogic.birchCatchY(pos, dropHeight, cuts);
                float cy = (float) (catchY - pos.getY());
                Vec3 dropW = ResinMinigameLogic.birchFallingDropWorld(pos, facing, dropHeight, animTicks, cuts);
                aimTargetWorld = new Vec3(lipWorld.x, catchY, lipWorld.z);

                int catchCol = perfectTiming ? withAlpha(0xFFFFF59D, 225)
                    : (readyToCut ? withAlpha(tier.coreGlowColor(), 180) : withAlpha(tier.primaryGlowColor(), 95));
                drawHorizontalGroundRing(vc, mat, lx, cy, lz, 0.145f, perfectTiming ? 0.026f : 0.016f, fade(catchCol, vis));
                drawDiamond(vc, mat, camRight, camUp,
                    (float) (dropW.x - pos.getX()), (float) (dropW.y - pos.getY()), (float) (dropW.z - pos.getZ()),
                    perfectTiming ? 0.056f : 0.042f, fade(perfectTiming ? 0xFFFFFFFF : tier.coreGlowColor(), vis));
            }
            case PUDDLE_RIPPLE -> {
                float pulse = ResinMinigameLogic.crimsonSplashPulse(animTicks, cuts);
                readyToCut = pulse >= 0.42f;
                perfectTiming = pulse >= 0.74f;

                int haloCol = missFlash > 0 ? withAlpha(0xFFE53935, 165)
                    : (perfectTiming ? withAlpha(0xFFFFD8A8, 200) : (readyToCut ? withAlpha(tier.primaryGlowColor(), 145) : withAlpha(0xFF4A0E16, 80)));
                drawBillboardRing(vc, mat, camRight, camUp, px, py, pz, 0.055f + pulse * 0.075f, 0.016f, fade(haloCol, vis));
                // Synced glowing pulse ring right across the crimson puddle on the ground!
                drawHorizontalGroundRing(vc, mat,
                    (float) (puddleWorld.x - pos.getX()),
                    (float) (puddleWorld.y - pos.getY()) + 0.052f,
                    (float) (puddleWorld.z - pos.getZ()),
                    0.15f + pulse * 0.14f, 0.022f, fade(haloCol, vis));

                // Orbiting charred-bark crust splinter trap on the bark face!
                Vec3 trap = ResinMinigameLogic.crimsonCrustTrapWorld(pos, facing, animTicks, cuts);
                drawCrimsonCross(vc, mat, camRight, camUp,
                    (float) (trap.x - pos.getX()), (float) (trap.y - pos.getY()), (float) (trap.z - pos.getZ()),
                    0.072f, fade(0xF0C61D2C, vis), fade(0xFF3A060C, vis));
            }
            case DUAL_STREAM_HARMONY -> {
                float align = ResinMinigameLogic.aetherConvergenceAlignment(animTicks, cuts, nightOrRain);
                float minGood = nightOrRain ? 0.34f : 0.44f;
                float minPerfect = nightOrRain ? 0.66f : 0.76f;
                readyToCut = align >= minGood;
                perfectTiming = align >= minPerfect;

                int haloCol = perfectTiming ? withAlpha(0xFFFFF59D, 230)
                    : (readyToCut ? withAlpha(tier.primaryGlowColor(), 185) : withAlpha(tier.primaryGlowColor(), 85));
                drawBillboardRing(vc, mat, camRight, camUp, px, py, pz, 0.105f, perfectTiming ? 0.020f : 0.013f, fade(haloCol, vis));

                for (int trail = 5; trail >= 1; trail--) {
                    Vec3 tp = ResinMinigameLogic.aetherRisingWispWorld(pos, facing, dropHeight, animTicks - trail * 1.15f, cuts, nightOrRain);
                    float frac = 1.0f - trail / 6.0f;
                    drawDiamond(vc, mat, camRight, camUp,
                        (float) (tp.x - pos.getX()), (float) (tp.y - pos.getY()), (float) (tp.z - pos.getZ()),
                        0.018f + frac * 0.022f, fade(withAlpha(tier.primaryGlowColor(), (int) (45 + frac * 130)), vis));
                }
                Vec3 wisp = ResinMinigameLogic.aetherRisingWispWorld(pos, facing, dropHeight, animTicks, cuts, nightOrRain);
                float wx = (float) (wisp.x - pos.getX());
                float wy = (float) (wisp.y - pos.getY());
                float wz = (float) (wisp.z - pos.getZ());
                drawDiamond(vc, mat, camRight, camUp, wx, wy, wz, 0.068f, fade(withAlpha(tier.primaryGlowColor(), 135), vis));
                drawDiamond(vc, mat, camRight, camUp, wx, wy, wz, 0.040f, fade(perfectTiming ? 0xFFFFFFFF : tier.coreGlowColor(), vis));
            }
        }

        // Crosshair aim-lock brackets when aiming cleanly at the resin pocket / catch target
        LocalPlayer player = Minecraft.getInstance().player;
        if (readyToCut && player != null && !player.isShiftKeyDown()) {
            Vec3 eye = player.getEyePosition(partialTick);
            Vec3 look = player.getViewVector(partialTick);
            Vec3 hit = ResinMinigameLogic.raySphereHit(eye, look, pocketWorld, 0.36, 7.0);
            if (hit == null && tier.mechanic() == RpgResinTier.ResinMechanic.DRIP_INTERCEPT) {
                hit = ResinMinigameLogic.raySphereHit(eye, look, aimTargetWorld, 0.34, 7.0);
            }
            if (hit != null) {
                int bracketCol = perfectTiming ? 0xFFFFF59D : 0xDDFFFFFF;
                drawCornerBrackets(vc, mat, camRight, camUp,
                    (float) (aimTargetWorld.x - pos.getX()),
                    (float) (aimTargetWorld.y - pos.getY()),
                    (float) (aimTargetWorld.z - pos.getZ()),
                    perfectTiming ? 0.115f : 0.145f, 0.032f, bracketCol);
            }
        }

        poseStack.popPose();
    }

    /** Renders an axis-aligned outward-CCW textured 3D resin voxel box (droplet or puddle layer). */
    private static void drawAxisBox(
        VertexConsumer vc, Matrix4f mat,
        float x0, float y0, float z0, float x1, float y1, float z1,
        int light, float u0, float v0, float u1, float v1
    ) {
        // +Y Top (shade 1.00)
        putTexQuad(vc, mat, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, u0, v0, u1, v1, 255, light);
        // -Y Bottom (shade 0.55)
        putTexQuad(vc, mat, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, u0, v0, u1, v1, 142, light);
        // +Z South (shade 0.80)
        putTexQuad(vc, mat, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, u0, v0, u1, v1, 204, light);
        // -Z North (shade 0.80)
        putTexQuad(vc, mat, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, u0, v0, u1, v1, 204, light);
        // +X East (shade 0.65)
        putTexQuad(vc, mat, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, u0, v0, u1, v1, 166, light);
        // -X West (shade 0.65)
        putTexQuad(vc, mat, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, u0, v0, u1, v1, 166, light);
    }

    private static void putTexQuad(
        VertexConsumer vc, Matrix4f mat,
        float ax, float ay, float az, float bx, float by, float bz,
        float cx, float cy, float cz, float dx, float dy, float dz,
        float u0, float v0, float u1, float v1, int shade, int light
    ) {
        vc.addVertex(mat, ax, ay, az).setColor(shade, shade, shade, 255).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0);
        vc.addVertex(mat, bx, by, bz).setColor(shade, shade, shade, 255).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0);
        vc.addVertex(mat, cx, cy, cz).setColor(shade, shade, shade, 255).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0);
        vc.addVertex(mat, dx, dy, dz).setColor(shade, shade, shade, 255).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0);
    }

    private static void drawHorizontalGroundRing(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz, float radius, float thickness, int argb) {
        int a = (argb >>> 24) & 0xFF, r = (argb >>> 16) & 0xFF, g = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        if (a <= 2) return;
        int segs = 16;
        float inner = Math.max(0.01f, radius - thickness);
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            // Double-sided flat XZ ring (visible from above & below!)
            vc.addVertex(mat, cx + c0 * inner, cy, cz + s0 * inner).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            vc.addVertex(mat, cx + c1 * inner, cy, cz + s1 * inner).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            vc.addVertex(mat, cx + c1 * radius, cy, cz + s1 * radius).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            vc.addVertex(mat, cx + c0 * radius, cy, cz + s0 * radius).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);

            vc.addVertex(mat, cx + c0 * radius, cy, cz + s0 * radius).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            vc.addVertex(mat, cx + c1 * radius, cy, cz + s1 * radius).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            vc.addVertex(mat, cx + c1 * inner, cy, cz + s1 * inner).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            vc.addVertex(mat, cx + c0 * inner, cy, cz + s0 * inner).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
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

    private static void drawBillboardRing(VertexConsumer vc, Matrix4f mat, Vector3f right, Vector3f up, float cx, float cy, float cz, float radius, float thickness, int argb) {
        int segs = 12;
        float inner = Math.max(0.005f, radius - thickness);
        int a = (argb >>> 24) & 0xFF, r = (argb >>> 16) & 0xFF, g = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            putBillboardPt(vc, mat, right, up, cx, cy, cz, c0 * inner, s0 * inner, r, g, b, a);
            putBillboardPt(vc, mat, right, up, cx, cy, cz, c0 * radius, s0 * radius, r, g, b, a);
            putBillboardPt(vc, mat, right, up, cx, cy, cz, c1 * radius, s1 * radius, r, g, b, a);
            putBillboardPt(vc, mat, right, up, cx, cy, cz, c1 * inner, s1 * inner, r, g, b, a);
        }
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
