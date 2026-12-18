package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.ProfessionEffects;
import com.example.mod_template.client.profession.ProfessionProgress;
import com.example.mod_template.mining.crystal.RpgCrystalBlock;
import com.example.mod_template.mining.crystal.RpgCrystalBlockEntity;
import com.example.mod_template.mining.crystal.RpgCrystalGeometry;
import com.example.mod_template.mining.crystal.RpgCrystalGeometry.Spire;
import com.example.mod_template.ore.RpgOreBlockEntity;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Diegetic 3D in-crystal harmonic minigame renderer for {@link RpgCrystalBlockEntity}.
 * <p>
 * Renders <b>100% flush on the tall 360°-visible central crystal spire</b> with unmistakable high contrast on ALL 5
 * ore colors (zero hidden back spires, zero 2D popup bars!):
 * <ul>
 *   <li>A dark-bordered target fracture band marks the exact sweet-spot zone directly on the crystal surface;</li>
 *   <li>A crisp dark-rimmed luminous white-gold ring glides smoothly up &amp; down the spire;</li>
 *   <li>The instant the gliding ring aligns inside the zone, the entire band flares radiant gold/emerald-white and
 *       crisp lock brackets snap around the spire — giving instant zero-guesswork feedback on WHEN to click!</li>
 *   <li>Side spires light up with glowing progress fractures as each strike lands!</li>
 * </ul>
 */
public final class RpgCrystalBlockEntityRenderer implements BlockEntityRenderer<RpgCrystalBlockEntity> {

    private static final ResourceLocation WHITE_TEX = ModTemplate.id("textures/misc/white.png");
    private static final double RENDER_DIST_SQR = 48.0 * 48.0;

    public RpgCrystalBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public int getViewDistance() {
        return 48;
    }

    @Override
    public void render(RpgCrystalBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 blockCenter = Vec3.atCenterOf(be.getBlockPos());
        double camDistSqr = camera.getPosition().distanceToSqr(blockCenter);
        if (camDistSqr > RENDER_DIST_SQR) {
            return;
        }

        // Untouched wild crystals stay calm from afar (and 1:1 indistinguishable from disguised Crystal Spiders!)
        float vis = 1.0f;
        if (!be.isActive() && be.strikesDone() == 0) {
            double dist = Math.sqrt(camDistSqr);
            if (dist >= 6.8) {
                return;
            }
            vis = Mth.clamp((float) ((6.8 - dist) / 2.2), 0.0f, 1.0f);
            if (vis <= 0.03f) {
                return;
            }
        }

        RpgOreTier tier = be.getTier();
        Direction facing = be.getFacing();
        int size = be.getClusterSize();
        boolean active = be.isActive();
        boolean legend = be.isLegendPending();
        int strikesDone = be.strikesDone();
        float animTime = be.clientAnimTicks() + partialTick;
        float cursor = be.interpolatedCursor(partialTick);
        float target = be.targetPos();
        float flash = be.flashTicks() > 0 ? Math.min(1f, be.flashTicks() / 8f) : 0f;
        float missRatio = be.missFlashTicks() > 0 ? Math.min(1f, be.missFlashTicks() / 10f) : 0f;

        // Compute effective live alignment window matching server evaluation!
        float goodHalf = be.goodHalfWindow();
        LocalPlayer player = mc.player;
        if (player != null) {
            int pickLvl = RpgOreBlockEntity.getPickaxeLevel(
                player.getMainHandItem().is(ItemTags.PICKAXES) ? player.getMainHandItem() : player.getOffhandItem());
            int senseRank = ProfessionProgress.learnedRank(Profession.MINER, "miners_sense");
            int focusLvl = ProfessionEffects.level(player, ProfessionEffects.MINERS_FOCUS);
            goodHalf = (float) Math.min(0.32, (goodHalf + (pickLvl > tier.requiredPickaxeLevel() ? 0.015 : 0.0))
                * (1.0 + 0.05 * senseRank + 0.12 * focusLvl));
        }
        float perfHalf = be.perfectHalfWindow();
        float delta = Math.abs(cursor - target);
        boolean inGood = active && delta <= goodHalf;
        boolean inPerfect = active && delta <= perfHalf;

        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(-RpgCrystalGeometry.blockstateYDeg(facing)));
        poseStack.mulPose(Axis.XP.rotationDegrees(-RpgCrystalGeometry.blockstateXDeg(facing)));
        poseStack.translate(-0.5, -0.5, -0.5);

        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        // ------------------------------------------------------------------
        // Layer 1: Progress cracks illuminating side spires for each landed strike!
        // ------------------------------------------------------------------
        if (strikesDone > 0) {
            Spire[] all = RpgCrystalGeometry.allSpires(size);
            int progCol = missRatio > 0f
                ? 0xE8FF3030
                : legend ? 0xF0FFE666 : 0xE0FFF4C8;
            for (int i = 1; i < all.length && i <= strikesDone; i++) {
                drawProgressCrack(poseStack, vc, all[i], fade(progCol, vis));
            }
        }

        // ------------------------------------------------------------------
        // Layer 2: High-contrast harmonic target zone + gliding luminous ring on MAIN spire!
        // ------------------------------------------------------------------
        Spire main = RpgCrystalGeometry.MAIN;
        float x0 = main.x0() / 16f, x1 = main.x1() / 16f;
        float z0 = main.z0() / 16f, z1 = main.z1() / 16f;
        float cx = (x0 + x1) * 0.5f, cz = (z0 + z1) * 0.5f;
        float yMin = main.minY() + 0.02f;
        float yMax = main.maxY() - 0.02f;
        float pulse = 0.5f + 0.5f * Mth.sin(animTime * (legend ? 0.45f : 0.25f));

        Matrix4f mat = poseStack.last().pose();

        // A) Crisp dark vertical guide channel etched down center of all 4 faces (high contrast on EVERY ore color!)
        int trackCol = missRatio > 0f
            ? lerpColor(0xD0120B1C, 0xFFE62828, missRatio * 0.85f)
            : 0xCC120B1C;
        trackCol = fade(trackCol, active ? 1.0f : vis * 0.80f);
        float trackHw = 0.028f;
        wrapBandCenter(vc, mat, cx, cz, x0, x1, z0, z1, trackHw, yMin, yMax, 0.005f, trackCol, LightTexture.FULL_BRIGHT);

        // B) Marked Target Fracture Zone (framed by crisp dark obsidian upper/lower borders so it NEVER blends into the crystal!)
        float zoneLo = main.yForCursor(Math.max(0.02f, target - goodHalf));
        float zoneHi = main.yForCursor(Math.min(0.98f, target + goodHalf));
        float perfLo = main.yForCursor(Math.max(0.02f, target - perfHalf));
        float perfHi = main.yForCursor(Math.min(0.98f, target + perfHalf));

        int zoneFill;
        if (missRatio > 0f) {
            zoneFill = withAlpha(0xFFDD2424, 175);
        } else if (inPerfect) {
            zoneFill = withAlpha(0xFFFFE854, 210);
        } else if (inGood) {
            zoneFill = withAlpha(0xFF56F090, 180);
        } else if (legend) {
            zoneFill = withAlpha(0xFFD99818, 125);
        } else {
            zoneFill = withAlpha(0xFF1A1424, active ? 135 : 95);
        }
        zoneFill = fade(zoneFill, vis);

        int perfCoreCol = missRatio > 0f
            ? 0xFFFF4444
            : inPerfect ? 0xFFFFFFFF
            : inGood ? 0xFFCCFFE0
            : legend ? 0xFFFFE866 : 0xFFE8C858;
        perfCoreCol = fade(withAlpha(perfCoreCol, active ? 215 : 145), vis);

        int rimCol = fade(missRatio > 0f ? 0xFFAA1010 : 0xF0100A18, vis);

        float pad = 0.004f;
        // Zone translucent body + crisp dark upper & lower boundary lines
        wrapFullBand(vc, mat, x0 + pad, x1 - pad, z0 + pad, z1 - pad, zoneLo, zoneHi, 0.0068f, zoneFill);
        wrapFullBand(vc, mat, x0, x1, z0, z1, zoneLo - 0.012f, zoneLo, 0.0076f, rimCol);
        wrapFullBand(vc, mat, x0, x1, z0, z1, zoneHi, zoneHi + 0.012f, 0.0076f, rimCol);
        // Bright golden center core strip inside the target zone
        wrapFullBand(vc, mat, x0 + 0.018f, x1 - 0.018f, z0 + 0.018f, z1 - 0.018f, perfLo, perfHi, 0.0078f, perfCoreCol);

        // C) Gliding Harmonic Ring (crisp dark-rimmed pure white-gold band sliding smoothly along MAIN!)
        float ringY = main.yForCursor(cursor);
        float ringH = (inPerfect ? 0.032f : 0.024f) + pulse * 0.004f + flash * 0.010f;
        float rLo = Math.max(yMin, ringY - ringH);
        float rHi = Math.min(yMax, ringY + ringH);
        int ringRim = fade(0xF0100A18, vis);
        int ringCol = fade(
            missRatio > 0f ? 0xFFFF4040
                : inPerfect ? 0xFFFFFFFF
                : inGood ? 0xFFD8FFE6
                : legend ? 0xFFFFF08A : 0xFFFFF8DC,
            vis);
        // Dark contrast edge around the slider ring so it pops starkly even against pale Glacite / Sunbrass!
        wrapFullBand(vc, mat, x0 - 0.004f, x1 + 0.004f, z0 - 0.004f, z1 + 0.004f, rLo - 0.011f, rHi + 0.011f, 0.0092f, ringRim);
        wrapFullBand(vc, mat, x0 - 0.002f, x1 + 0.002f, z0 - 0.002f, z1 + 0.002f, rLo, rHi, 0.0106f, ringCol);

        // D) Unmistakable Alignment Flash Brackets: snap right onto the crystal the instant it's time to click!
        if (inGood) {
            int brCol = inPerfect ? 0xFFFFF275 : 0xEEFFFFFF;
            float brEps = 0.0125f;
            float brT = 0.022f;
            float bTop = Math.min(yMax + 0.015f, zoneHi + 0.028f);
            float bBot = Math.max(yMin - 0.015f, zoneLo - 0.028f);
            wrapFullBand(vc, mat, x0 - 0.008f, x1 + 0.008f, z0 - 0.008f, z1 + 0.008f, bTop - brT, bTop, brEps, brCol);
            wrapFullBand(vc, mat, x0 - 0.008f, x1 + 0.008f, z0 - 0.008f, z1 + 0.008f, bBot, bBot + brT, brEps, brCol);
        }

        poseStack.popPose();
    }

    private static void drawProgressCrack(PoseStack poseStack, VertexConsumer vc, Spire s, int col) {
        poseStack.pushPose();
        if (s.rotAxis() != 'n' && Math.abs(s.rotDeg()) > 0.001f) {
            float px = s.pivX() / 16f, py = s.pivY() / 16f, pz = s.pivZ() / 16f;
            poseStack.translate(px, py, pz);
            if (s.rotAxis() == 'x') poseStack.mulPose(Axis.XP.rotationDegrees(s.rotDeg()));
            else if (s.rotAxis() == 'z') poseStack.mulPose(Axis.ZP.rotationDegrees(s.rotDeg()));
            poseStack.translate(-px, -py, -pz);
        }
        Matrix4f mat = poseStack.last().pose();
        float x0 = s.x0() / 16f, x1 = s.x1() / 16f, z0 = s.z0() / 16f, z1 = s.z1() / 16f;
        float cx = (x0 + x1) * 0.5f, cz = (z0 + z1) * 0.5f;
        wrapBandCenter(vc, mat, cx, cz, x0, x1, z0, z1, 0.024f, s.minY() + 0.03f, s.maxY() - 0.03f, 0.006f, col, LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }

    private static void wrapBandCenter(VertexConsumer vc, Matrix4f mat, float cx, float cz,
                                       float x0, float x1, float z0, float z1,
                                       float hw, float y0, float y1, float eps, int argb, int light) {
        quadZ(vc, mat, cx - hw, cx + hw, y0, y1, z0 - eps, false, argb, light);
        quadZ(vc, mat, cx - hw, cx + hw, y0, y1, z1 + eps, true,  argb, light);
        quadX(vc, mat, cz - hw, cz + hw, y0, y1, x0 - eps, false, argb, light);
        quadX(vc, mat, cz - hw, cz + hw, y0, y1, x1 + eps, true,  argb, light);
    }

    private static void wrapFullBand(VertexConsumer vc, Matrix4f mat,
                                     float x0, float x1, float z0, float z1,
                                     float y0, float y1, float eps, int argb) {
        quadZ(vc, mat, x0, x1, y0, y1, z0 - eps, false, argb, LightTexture.FULL_BRIGHT);
        quadZ(vc, mat, x0, x1, y0, y1, z1 + eps, true,  argb, LightTexture.FULL_BRIGHT);
        quadX(vc, mat, z0, z1, y0, y1, x0 - eps, false, argb, LightTexture.FULL_BRIGHT);
        quadX(vc, mat, z0, z1, y0, y1, x1 + eps, true,  argb, LightTexture.FULL_BRIGHT);
    }

    private static void quadZ(VertexConsumer vc, Matrix4f mat, float x0, float x1, float y0, float y1,
                              float z, boolean posNormal, int argb, int light) {
        if (x1 <= x0 || y1 <= y0) return;
        int a = (argb >>> 24) & 0xFF, r = (argb >>> 16) & 0xFF, g = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        float nz = posNormal ? 1f : -1f;
        if (posNormal) {
            putV(vc, mat, x0, y0, z, r, g, b, a, light, 0f, 0f, nz);
            putV(vc, mat, x1, y0, z, r, g, b, a, light, 0f, 0f, nz);
            putV(vc, mat, x1, y1, z, r, g, b, a, light, 0f, 0f, nz);
            putV(vc, mat, x0, y1, z, r, g, b, a, light, 0f, 0f, nz);
        } else {
            putV(vc, mat, x1, y0, z, r, g, b, a, light, 0f, 0f, nz);
            putV(vc, mat, x0, y0, z, r, g, b, a, light, 0f, 0f, nz);
            putV(vc, mat, x0, y1, z, r, g, b, a, light, 0f, 0f, nz);
            putV(vc, mat, x1, y1, z, r, g, b, a, light, 0f, 0f, nz);
        }
    }

    private static void quadX(VertexConsumer vc, Matrix4f mat, float z0, float z1, float y0, float y1,
                              float x, boolean posNormal, int argb, int light) {
        if (z1 <= z0 || y1 <= y0) return;
        int a = (argb >>> 24) & 0xFF, r = (argb >>> 16) & 0xFF, g = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        float nx = posNormal ? 1f : -1f;
        if (posNormal) {
            putV(vc, mat, x, y0, z1, r, g, b, a, light, nx, 0f, 0f);
            putV(vc, mat, x, y0, z0, r, g, b, a, light, nx, 0f, 0f);
            putV(vc, mat, x, y1, z0, r, g, b, a, light, nx, 0f, 0f);
            putV(vc, mat, x, y1, z1, r, g, b, a, light, nx, 0f, 0f);
        } else {
            putV(vc, mat, x, y0, z0, r, g, b, a, light, nx, 0f, 0f);
            putV(vc, mat, x, y0, z1, r, g, b, a, light, nx, 0f, 0f);
            putV(vc, mat, x, y1, z1, r, g, b, a, light, nx, 0f, 0f);
            putV(vc, mat, x, y1, z0, r, g, b, a, light, nx, 0f, 0f);
        }
    }

    private static void putV(VertexConsumer vc, Matrix4f mat, float x, float y, float z,
                             int r, int g, int b, int a, int light, float nx, float ny, float nz) {
        vc.addVertex(mat, x, y, z)
            .setColor(r, g, b, a)
            .setUv(0f, 0f)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(light)
            .setNormal(nx, ny, nz);
    }

    private static int lerpColor(int a, int b, float t) {
        float k = Mth.clamp(t, 0f, 1f);
        int aa = (a >>> 24) & 0xFF, ar = (a >>> 16) & 0xFF, ag = (a >>> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >>> 16) & 0xFF, bg = (b >>> 8) & 0xFF, bb = b & 0xFF;
        return (((int) (aa + (ba - aa) * k)) << 24)
            | (((int) (ar + (br - ar) * k)) << 16)
            | (((int) (ag + (bg - ag) * k)) << 8)
            | (int) (ab + (bb - ab) * k);
    }

    private static int withAlpha(int argb, int alpha) {
        return ((Mth.clamp(alpha, 0, 255)) << 24) | (argb & 0x00FFFFFF);
    }

    private static int fade(int argb, float factor) {
        int a = Math.round(((argb >>> 24) & 0xFF) * Mth.clamp(factor, 0f, 1f));
        return (a << 24) | (argb & 0x00FFFFFF);
    }
}
