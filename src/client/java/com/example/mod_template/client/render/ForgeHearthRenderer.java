package com.example.mod_template.client.render;

import com.example.mod_template.forge.BellowsMotion;
import com.example.mod_template.ModTemplate;
import com.example.mod_template.forge.ForgeCoalPile;
import com.example.mod_template.forge.ForgeFlame;
import com.example.mod_template.forge.ForgeHearthBlock;
import com.example.mod_template.forge.ForgeHearthBlockEntity;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Diegetic 3D renderer for the monumental 3x3x2 {@link ForgeHearthBlockEntity}:
 * <ul>
 *   <li>Giant smoothly animated side-mounted oak & pleated-leather blacksmith bellows (3-rib compressing accordion,
 *       hinged 12x14px upper oak paddle, long overhead rocker pump beam, vertical iron link rod, and hanging pull handle).</li>
 *   <li>Up to 3 large beveled 3D forged metal bars nestled inside the cavernous coal firepot,
 *       glowing dynamically across real blackbody temperatures (cold -> cherry -> forging orange -> white-hot).</li>
 * </ul>
 */
public class ForgeHearthRenderer implements BlockEntityRenderer<ForgeHearthBlockEntity> {

    private static final ResourceLocation WOOD_TEX = ModTemplate.id("textures/block/forge_hearth_wood.png");
    private static final ResourceLocation LEATHER_TEX = ModTemplate.id("textures/block/forge_hearth_leather.png");
    private static final ResourceLocation IRON_TEX = ModTemplate.id("textures/block/forge_hearth_iron.png");
    private static final ResourceLocation WHITE_TEX = ModTemplate.id("textures/misc/white.png");
    private static final ResourceLocation SOUL_SAND_TEX = ResourceLocation.withDefaultNamespace("textures/block/soul_sand.png");
    private static final ResourceLocation AMETHYST_TEX = ResourceLocation.withDefaultNamespace("textures/block/amethyst_block.png");
    private static final ResourceLocation MAGMA_TEX = ResourceLocation.withDefaultNamespace("textures/block/magma.png");
    private static final ResourceLocation CRYING_OBS_TEX = ResourceLocation.withDefaultNamespace("textures/block/crying_obsidian.png");
    /** Coal from cold black (0) through dull red and orange to white-hot (4). */
    private static final ResourceLocation[] COAL_TEX = new ResourceLocation[] {
        ModTemplate.id("textures/block/forge_hearth_coal_0.png"),
        ModTemplate.id("textures/block/forge_hearth_coal_1.png"),
        ModTemplate.id("textures/block/forge_hearth_coal_2.png"),
        ModTemplate.id("textures/block/forge_hearth_coal_3.png"),
        ModTemplate.id("textures/block/forge_hearth_coal_4.png")
    };

    // 3 generous side-by-side workpiece positions inside the 22x20px coal firepot (centered around GX=16.0)
    private static final float[] SLOT_GX = new float[] { 10.6f, 16.0f, 21.4f };
    private static final float[] SLOT_YAW = new float[] { 8.0f, -2.5f, -9.0f };

    public ForgeHearthRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public int getViewDistance() {
        return 64;
    }

    @Override
    public boolean shouldRenderOffScreen(ForgeHearthBlockEntity be) {
        // Bellows & firepot extend cleanly across the full 3x3x2 multiblock footprint.
        return true;
    }

    @Override
    public void render(
        ForgeHearthBlockEntity be,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        int packedOverlay
    ) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof ForgeHearthBlock)
            || !state.getValue(ForgeHearthBlock.PART).isController()) {
            return;
        }
        Direction facing = state.getValue(ForgeHearthBlock.FACING);
        Level level = be.getLevel();
        BlockPos origin = be.getBlockPos();

        int fireLight = level != null
            ? LevelRenderer.getLightColor(level, ForgeHearthBlock.partPos(origin, facing, ForgeHearthBlock.HearthPart.X0_Y1_Z1))
            : packedLight;
        int bellowsLight = level != null
            ? LevelRenderer.getLightColor(level, ForgeHearthBlock.partPos(origin, facing, ForgeHearthBlock.HearthPart.X2_Y1_Z0))
            : packedLight;
        int upperRightLight = level != null
            ? LevelRenderer.getLightColor(level, ForgeHearthBlock.partPos(origin, facing, ForgeHearthBlock.HearthPart.X2_Y2_Z0))
            : packedLight;

        poseStack.pushPose();
        // Exact match to blockstate Y rotations: SOUTH=0, WEST=90 (-90 OpenGL), NORTH=180, EAST=270 (+90 OpenGL)
        poseStack.translate(0.5, 0.0, 0.5);
        float rotDeg = switch (facing) {
            case WEST  -> -90.0f;
            case NORTH -> 180.0f;
            case EAST  -> 90.0f;
            default    -> 0.0f;
        };
        poseStack.mulPose(Axis.YP.rotationDegrees(rotDeg));
        poseStack.translate(-0.5, 0.0, -0.5);

        // 1. Giant Animated Medieval Leather Bellows + Overhead Rocker Beam (GX = 35..48, GZ = 8..22)
        float comp = be.bellowsCompression(partialTick);
        renderAnimatedBellows(poseStack, bufferSource, comp, bellowsLight, upperRightLight);

        // 2. The coal pile in the lower firebox opening: always real coal, glowing red-orange when burning
        float now = level != null ? level.getGameTime() + partialTick : 0.0f;
        int pitLight = level != null
            ? LevelRenderer.getLightColor(level, ForgeHearthBlock.partPos(origin, facing, ForgeHearthBlock.HearthPart.X0_Y0_Z1).relative(facing))
            : packedLight;
        int heatStage = state.getValue(ForgeHearthBlock.HEAT_STAGE);
        renderCoalBed(be, poseStack, bufferSource, now, heatStage, pitLight);

        // 2b. Upper firepot elemental bed (Soul Sand, Amethyst, Magma, Crying Obsidian; Coal uses the block model directly)
        renderElementalFirepot(be, poseStack, bufferSource, now, heatStage, fireLight);

        // 3. Large Sculpted 3D Heated Metal Bars inside the cavernous coal firepot (slots 0..2)
        float timeSec = now * 0.05f;
        float bedLift = be.flame() != ForgeFlame.COAL ? 0.68f : 0.35f;
        for (int slot = 0; slot < ForgeHearthBlockEntity.SLOT_COUNT; slot++) {
            ItemStack item = be.workpiece(slot);
            if (!item.isEmpty()) {
                renderHeatedWorkpiece(poseStack, bufferSource, slot, item, be.workpieceTempC(slot), timeSec, fireLight, bedLift);
            }
        }

        poseStack.popPose();
    }

    private static void renderAnimatedBellows(
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        float comp,
        int bellowsLight,
        int upperRightLight
    ) {
        comp = Mth.clamp(comp, 0f, 1f);
        float paddleTiltDeg = BellowsMotion.angle(comp);
        float paddlePivotY = BellowsMotion.pivot(comp);
        float slope = BellowsMotion.slope(paddleTiltDeg);
        VertexConsumer leatherVc = bufferSource.getBuffer(RenderType.entitySolid(LEATHER_TEX));
        drawPleats(poseStack.last(), leatherVc, paddlePivotY, slope, bellowsLight);

        float leverTiltDeg = Mth.lerp(comp, 7.0f, -14.0f);
        float leverTipY = 33.4f + BellowsMotion.slope(leverTiltDeg) * 7.8f;
        float paddleTopAtLink = paddlePivotY + slope * 8f + 1.25f;
        float rodBottom = Math.min(paddleTopAtLink, leverTipY - 0.6f);
        float handleTopY = 33.4f + BellowsMotion.slope(leverTiltDeg) * 11.5f;

        // 2. All oak timber parts batched cleanly under WOOD_TEX (zero stale BufferBuilder reuse!)
        VertexConsumer woodVc = bufferSource.getBuffer(RenderType.entitySolid(WOOD_TEX));
        // Giant hinged 12x14px upper oak bellows paddle
        poseStack.pushPose();
        poseStack.translate(35.0f / 16.0f, paddlePivotY / 16.0f, 15.0f / 16.0f);
        poseStack.mulPose(Axis.ZP.rotationDegrees(paddleTiltDeg));
        drawTexturedBox(poseStack, woodVc, 0.0f, 0.0f, -7.0f, 12.0f, 1.6f, 7.0f, 1.0f, 1.0f, 1.0f, bellowsLight);
        poseStack.popPose();

        // Long overhead dark-oak rocker pump beam pivoting on the iron hood yoke (GX=35.2, GY=33.4, GZ=15.2)
        poseStack.pushPose();
        poseStack.translate(35.2f / 16.0f, 33.4f / 16.0f, 15.2f / 16.0f);
        poseStack.mulPose(Axis.ZP.rotationDegrees(leverTiltDeg));
        drawTexturedBox(poseStack, woodVc, -1.0f, -0.6f, -1.0f, 12.6f, 1.2f, 1.0f, 1.0f, 1.0f, 1.0f, upperRightLight);
        poseStack.popPose();

        // Hanging oak pull-handle right at blacksmith's shoulder height!
        drawTexturedBox(poseStack, woodVc, 45.8f, handleTopY - 6.8f, 14.3f, 47.6f, handleTopY - 4.4f, 16.1f, 1.0f, 1.0f, 1.0f, upperRightLight);

        // 3. All wrought-iron linkage rods batched cleanly under IRON_TEX
        VertexConsumer ironVc = bufferSource.getBuffer(RenderType.entitySolid(IRON_TEX));
        drawTexturedBox(poseStack, ironVc, 42.4f, rodBottom, 14.7f, 43.6f, leverTipY, 15.7f, 1.0f, 1.0f, 1.0f, upperRightLight);
        drawTexturedBox(poseStack, ironVc, 46.3f, handleTopY - 4.4f, 14.8f, 47.1f, handleTopY, 15.6f, 1.0f, 1.0f, 1.0f, upperRightLight);
    }

    /**
     * The coal in the lower opening: the hearth's stepped mound, built up as high as the coal laid in (empty at first,
     * a layer more for every piece; it keeps its size while it burns and is gone once burnt out). Lit, it is red-hot:
     * the same coal with embers glowing between the lumps, breathing brighter and darker, more with the bellows.
     */
    private static ResourceLocation flameTexture(ForgeFlame flame) {
        return switch (flame) {
            case SOUL -> SOUL_SAND_TEX;
            case AMETHYST -> AMETHYST_TEX;
            case BLAZE -> MAGMA_TEX;
            case DRAGON -> CRYING_OBS_TEX;
            default -> COAL_TEX[0];
        };
    }

    private static void renderCoalBed(ForgeHearthBlockEntity be, PoseStack poseStack, MultiBufferSource bufferSource,
                                      float now, int heat, int worldLight) {
        float top = ForgeCoalPile.top(be.heapTicks());
        if (top <= ForgeCoalPile.MOUND[0][1] + 0.01f) {
            return;
        }
        // Lower firebox always holds real coal regardless of the elemental bed loaded in the upper firepot.
        boolean lit = be.isLit() && heat > 0;
        ResourceLocation tex = COAL_TEX[lit ? (heat >= 4 ? 3 : heat >= 2 ? 2 : 1) : 0];
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entitySolid(tex));
        float r;
        float g;
        float b;
        int light;
        if (lit) {
            float flicker = 0.5f + 0.5f * Mth.sin(now * 0.21f) * Mth.sin(now * 0.067f + 1.3f);
            float k = Mth.clamp(0.70f + 0.05f * heat + 0.14f * flicker + 0.16f * be.airflow(), 0.0f, 1.0f);
            r = k;
            g = k * 0.94f;
            b = k * 0.88f;
            light = LightTexture.FULL_BRIGHT;
        } else {
            r = g = b = 1.0f;
            light = worldLight;
        }
        for (float[] m : ForgeCoalPile.MOUND) {
            if (top <= m[1]) {
                break;
            }
            drawTiledBedBox(poseStack, vc, m[0], m[1], m[2], m[3], Math.min(m[4], top), m[5], 0.0f, 1.0f, r, g, b, light, 1.0f);
        }
    }

    private static void renderElementalFirepot(
        ForgeHearthBlockEntity be,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        float now,
        int heat,
        int fireLight
    ) {
        ForgeFlame flame = be.flame();
        if (flame == ForgeFlame.COAL) {
            return;
        }
        boolean lit = be.isLit();
        ResourceLocation tex = flameTexture(flame);
        float v0 = 0.0f;
        float vScale = 1.0f;
        if (flame == ForgeFlame.BLAZE) {
            // Vanilla magma.png is 16x48 (3 vertical animation frames); always the first frame, so the bed stays still
            // like the other flame beds (cycling frames made it shimmer hard).
            vScale = 1.0f / 3.0f;
            v0 = 0.0f;
        }
        float pulse = lit && flame != ForgeFlame.BLAZE ? (0.90f + 0.10f * Mth.sin(now * 0.22f) * Mth.sin(now * 0.09f + 0.8f)) : 1.0f;
        float br;
        float bg;
        float bb;
        if (lit) {
            // Per-flame tuned base tint so dark textures (soul sand, crying obsidian) remain crisp without muddying.
            switch (flame) {
                case SOUL -> { br = 0.56f * pulse; bg = 0.90f * pulse; bb = 1.00f * pulse; }
                case AMETHYST -> { br = 0.96f * pulse; bg = 0.78f * pulse; bb = 1.00f * pulse; }
                case BLAZE -> { br = 1.00f * pulse; bg = 0.92f * pulse; bb = 0.82f * pulse; }
                case DRAGON -> { br = 0.98f * pulse; bg = 0.74f * pulse; bb = 1.00f * pulse; }
                default -> { br = bg = bb = pulse; }
            }
        } else {
            br = bg = bb = 1.0f;
        }
        int bedLight = lit ? LightTexture.FULL_BRIGHT : fireLight;
        float sideLift = lit ? 1.12f : 1.0f;
        VertexConsumer bedVc = bufferSource.getBuffer(RenderType.entitySolid(tex));
        // Exact 3-tier stepped filler bed matching forge_hearth_x0/x1_y1_z0/z1 (+0.08px clearance, seals Z=24 front seam)
        drawTiledBedBox(poseStack, bedVc, 4.96f, 17.52f, 3.96f, 27.04f, 18.92f, 24.06f, v0, vScale, br * 0.92f, bg * 0.92f, bb * 0.92f, bedLight, sideLift);
        drawTiledBedBox(poseStack, bedVc, 6.92f, 18.88f, 5.92f, 25.08f, 19.88f, 21.08f, v0, vScale, br, bg, bb, bedLight, sideLift);
        drawTiledBedBox(poseStack, bedVc, 9.92f, 19.88f, 7.92f, 22.08f, 20.58f, 18.08f, v0, vScale, br * 1.05f, bg * 1.05f, bb * 1.05f, bedLight, sideLift);

        if (lit) {
            // Saturated, low-alpha cohesive glow on each tier top so underlying vanilla pixel textures stay razor sharp.
            float gr, gg, gb;
            float tr, tg, tb;
            float baseA;
            switch (flame) {
                case SOUL -> {
                    gr = 0.05f; gg = 0.78f; gb = 1.00f;
                    tr = 0.22f; tg = 0.90f; tb = 1.00f;
                    baseA = 0.16f;
                }
                case AMETHYST -> {
                    gr = 0.74f; gg = 0.34f; gb = 1.00f;
                    tr = 0.86f; tg = 0.52f; tb = 1.00f;
                    baseA = 0.11f;
                }
                case BLAZE -> {
                    gr = 1.00f; gg = 0.36f; gb = 0.08f;
                    tr = 1.00f; tg = 0.58f; tb = 0.14f;
                    baseA = 0.10f;
                }
                case DRAGON -> {
                    gr = 0.82f; gg = 0.20f; gb = 1.00f;
                    tr = 0.94f; tg = 0.42f; tb = 1.00f;
                    baseA = 0.13f;
                }
                default -> {
                    gr = tr = 1.0f; gg = tg = 0.6f; gb = tb = 0.2f;
                    baseA = 0.10f;
                }
            }
            float breath = flame == ForgeFlame.BLAZE ? 0.86f : 0.86f + 0.14f * Mth.sin(now * 0.19f) + 0.10f * be.airflow();
            VertexConsumer glowVc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
            PoseStack.Pose pose = poseStack.last();
            drawGlowTop(pose, glowVc, 5.00f, 27.00f, 4.00f, 24.02f, 18.935f, gr, gg, gb, Mth.clamp(baseA * 0.80f * breath, 0f, 0.28f));
            drawGlowTop(pose, glowVc, 6.96f, 25.04f, 5.96f, 21.04f, 19.895f, gr, gg, gb, Mth.clamp(baseA * 1.00f * breath, 0f, 0.32f));
            drawGlowTop(pose, glowVc, 9.96f, 22.04f, 7.96f, 18.04f, 20.595f, tr, tg, tb, Mth.clamp(baseA * 1.22f * breath, 0f, 0.36f));
        }
    }

    /** Draws a single flush full-bright translucent top quad in global hearth pixel coordinates. */
    private static void drawGlowTop(
        PoseStack.Pose pose, VertexConsumer vc,
        float x0, float x1, float z0, float z1, float y,
        float r, float g, float b, float a
    ) {
        quad(pose, vc, x0 / 16f, y / 16f, z0 / 16f, x0 / 16f, y / 16f, z1 / 16f,
            x1 / 16f, y / 16f, z1 / 16f, x1 / 16f, y / 16f, z0 / 16f,
            0f, 0f, 1f, 1f, r, g, b, a, LightTexture.FULL_BRIGHT, 0f, 1f, 0f);
    }

    /**
     * Draws a stepped filler-bed box with 1:1 global-pixel-aligned 16px UV tiling strictly inside {@code [v0, v0+vScale]}
     * so stacked tiers align seamlessly with zero stretching and zero frame bleed on animated textures like {@code magma.png}.
     */
    private static void drawTiledBedBox(
        PoseStack poseStack, VertexConsumer vc,
        float x0, float y0, float z0, float x1, float y1, float z1,
        float v0, float vScale,
        float r, float g, float b, int light, float sideLift
    ) {
        PoseStack.Pose pose = poseStack.last();
        float cr = Mth.clamp(r, 0f, 1f), cg = Mth.clamp(g, 0f, 1f), cb = Mth.clamp(b, 0f, 1f);
        float sS = Mth.clamp(0.90f * sideLift, 0f, 1f);
        float sN = Mth.clamp(0.85f * sideLift, 0f, 1f);
        float sX = Mth.clamp(0.82f * sideLift, 0f, 1f);
        float fy0 = y0 / 16.0f, fy1 = y1 / 16.0f;
        float vySpan = Math.min(1.0f, Math.max(0.01f, (y1 - y0) / 16.0f));
        float vyTopFrac = Mth.clamp(1.0f - (y1 - (float) Math.floor(y1 / 16.0f) * 16.0f) / 16.0f, 0.0f, 1.0f - vySpan);
        float sideV0 = v0 + vyTopFrac * vScale;
        float sideV1 = v0 + (vyTopFrac + vySpan) * vScale;

        // Top face (UP): tile across both X and Z on the 16px grid
        for (float tx = x0; tx < x1 - 1e-4f; ) {
            float cellX = (float) Math.floor(tx / 16.0f) * 16.0f;
            float nx = Math.min(x1, cellX + 16.0f);
            float u0 = (tx - cellX) / 16.0f;
            float u1 = (nx - cellX) / 16.0f;
            for (float tz = z0; tz < z1 - 1e-4f; ) {
                float cellZ = (float) Math.floor(tz / 16.0f) * 16.0f;
                float nz = Math.min(z1, cellZ + 16.0f);
                float tv0 = v0 + ((tz - cellZ) / 16.0f) * vScale;
                float tv1 = v0 + ((nz - cellZ) / 16.0f) * vScale;
                quad(pose, vc, tx / 16f, fy1, tz / 16f, tx / 16f, fy1, nz / 16f,
                    nx / 16f, fy1, nz / 16f, nx / 16f, fy1, tz / 16f,
                    u0, tv0, u1, tv1, cr, cg, cb, 1f, light, 0, 1, 0);
                tz = nz;
            }
            tx = nx;
        }
        // South (+Z) & North (-Z): tile along X
        for (float tx = x0; tx < x1 - 1e-4f; ) {
            float cellX = (float) Math.floor(tx / 16.0f) * 16.0f;
            float nx = Math.min(x1, cellX + 16.0f);
            float u0 = (tx - cellX) / 16.0f;
            float u1 = (nx - cellX) / 16.0f;
            quad(pose, vc, tx / 16f, fy1, z1 / 16f, tx / 16f, fy0, z1 / 16f,
                nx / 16f, fy0, z1 / 16f, nx / 16f, fy1, z1 / 16f,
                u0, sideV0, u1, sideV1, cr * sS, cg * sS, cb * sS, 1f, light, 0, 0, 1);
            quad(pose, vc, nx / 16f, fy1, z0 / 16f, nx / 16f, fy0, z0 / 16f,
                tx / 16f, fy0, z0 / 16f, tx / 16f, fy1, z0 / 16f,
                u0, sideV0, u1, sideV1, cr * sN, cg * sN, cb * sN, 1f, light, 0, 0, -1);
            tx = nx;
        }
        // East (+X) & West (-X): tile along Z
        for (float tz = z0; tz < z1 - 1e-4f; ) {
            float cellZ = (float) Math.floor(tz / 16.0f) * 16.0f;
            float nz = Math.min(z1, cellZ + 16.0f);
            float u0 = (tz - cellZ) / 16.0f;
            float u1 = (nz - cellZ) / 16.0f;
            quad(pose, vc, x1 / 16f, fy1, nz / 16f, x1 / 16f, fy0, nz / 16f,
                x1 / 16f, fy0, tz / 16f, x1 / 16f, fy1, tz / 16f,
                u0, sideV0, u1, sideV1, cr * sX, cg * sX, cb * sX, 1f, light, 1, 0, 0);
            quad(pose, vc, x0 / 16f, fy1, tz / 16f, x0 / 16f, fy0, tz / 16f,
                x0 / 16f, fy0, nz / 16f, x0 / 16f, fy1, nz / 16f,
                u0, sideV0, u1, sideV1, cr * sX, cg * sX, cb * sX, 1f, light, -1, 0, 0);
            tz = nz;
        }
    }

    private static void renderHeatedWorkpiece(
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int slot,
        ItemStack stack,
        float tempC,
        float timeSec,
        int worldLight,
        float bedLift
    ) {
        // the piece itself lies in the coals, glowing with its heat (and shimmering once it can be worked)
        boolean piece = com.example.mod_template.client.smith.ForgeVisuals.isPiece(stack);
        poseStack.pushPose();
        poseStack.translate(SLOT_GX[slot] / 16.0f, (20.45f + bedLift) / 16.0f, 15.4f / 16.0f);
        poseStack.mulPose(Axis.YP.rotationDegrees(SLOT_YAW[slot]));
        poseStack.mulPose(Axis.XP.rotationDegrees(-4.0f));
        com.example.mod_template.client.smith.ForgeVisuals.drawLying(poseStack, bufferSource, stack, piece ? 0.66f : 0.42f,
            tempC, com.example.mod_template.client.smith.ForgePixels.heatLight(worldLight, tempC), timeSec, -1, -1);
        poseStack.popPose();
    }

    // Three continuous folds. Every panel shares its rim with the next, with no horizontal
    // caps that could cut through the paddle. Fixed UVs keep the leather attached as it folds.
    private static void drawPleats(PoseStack.Pose pose, VertexConsumer vc, float pivot, float slope, int light) {
        for (int i = 0; i < 6; i++) {
            float a = i / 6f, b = (i + 1) / 6f;
            float inset = (i & 1) == 0 ? 0.8f : 0.35f;
            float next = 1.15f - inset;
            float l = 35f + inset, r = 47f - inset;
            float L = 35f + next, R = 47f - next;
            float yl = BellowsMotion.edgeHeight(l, a, pivot, slope) / 16f;
            float yr = BellowsMotion.edgeHeight(r, a, pivot, slope) / 16f;
            float topL = BellowsMotion.edgeHeight(L, b, pivot, slope) / 16f;
            float topR = BellowsMotion.edgeHeight(R, b, pivot, slope) / 16f;
            l /= 16f; r /= 16f; L /= 16f; R /= 16f;
            float front = (8f + inset) / 16f, back = (22f - inset) / 16f;
            float topFront = (8f + next) / 16f, topBack = (22f - next) / 16f;
            float shade = (i & 1) == 0 ? 0.76f : 1f;
            float v = i / 16f, end = (i + 1) / 16f;
            quad(pose, vc, L,topL,topBack, l,yl,back, r,yr,back, R,topR,topBack,
                0,v,0.72f,end, shade,shade,shade,1f,light, 0,0,1);
            quad(pose, vc, R,topR,topFront, r,yr,front, l,yl,front, L,topL,topFront,
                0,v,0.72f,end, shade,shade,shade,1f,light, 0,0,-1);
            quad(pose, vc, R,topR,topBack, r,yr,back, r,yr,front, R,topR,topFront,
                0,v,0.84f,end, shade,shade,shade,1f,light, 1,0,0);
            quad(pose, vc, L,topL,topFront, l,yl,front, l,yl,back, L,topL,topBack,
                0,v,0.84f,end, shade,shade,shade,1f,light, -1,0,0);
        }
    }

    private static void drawTexturedBox(
        PoseStack poseStack,
        VertexConsumer vc,
        float x0, float y0, float z0,
        float x1, float y1, float z1,
        float r, float g, float b,
        int light
    ) {
        PoseStack.Pose pose = poseStack.last();
        float fx0 = x0 / 16.0f, fy0 = y0 / 16.0f, fz0 = z0 / 16.0f;
        float fx1 = x1 / 16.0f, fy1 = y1 / 16.0f, fz1 = z1 / 16.0f;
        float uX = Math.min(1.0f, Math.max(0.0625f, (x1 - x0) / 16.0f));
        float uY = Math.min(1.0f, Math.max(0.0625f, (y1 - y0) / 16.0f));
        float uZ = Math.min(1.0f, Math.max(0.0625f, (z1 - z0) / 16.0f));

        quad(pose, vc, fx0, fy1, fz0, fx0, fy1, fz1, fx1, fy1, fz1, fx1, fy1, fz0, 0, 0, uX, uZ, r, g, b, 1f, light, 0, 1, 0);
        quad(pose, vc, fx0, fy0, fz1, fx0, fy0, fz0, fx1, fy0, fz0, fx1, fy0, fz1, 0, 0, uX, uZ, r * 0.7f, g * 0.7f, b * 0.7f, 1f, light, 0, -1, 0);
        quad(pose, vc, fx0, fy1, fz1, fx0, fy0, fz1, fx1, fy0, fz1, fx1, fy1, fz1, 0, 0, uX, uY, r * 0.92f, g * 0.92f, b * 0.92f, 1f, light, 0, 0, 1);
        quad(pose, vc, fx1, fy1, fz0, fx1, fy0, fz0, fx0, fy0, fz0, fx0, fy1, fz0, 0, 0, uX, uY, r * 0.85f, g * 0.85f, b * 0.85f, 1f, light, 0, 0, -1);
        quad(pose, vc, fx1, fy1, fz1, fx1, fy0, fz1, fx1, fy0, fz0, fx1, fy1, fz0, 0, 0, uZ, uY, r * 0.82f, g * 0.82f, b * 0.82f, 1f, light, 1, 0, 0);
        quad(pose, vc, fx0, fy1, fz0, fx0, fy0, fz0, fx0, fy0, fz1, fx0, fy1, fz1, 0, 0, uZ, uY, r * 0.82f, g * 0.82f, b * 0.82f, 1f, light, -1, 0, 0);
    }

    private static void quad(
        PoseStack.Pose pose, VertexConsumer vc,
        float x0, float y0, float z0,
        float x1, float y1, float z1,
        float x2, float y2, float z2,
        float x3, float y3, float z3,
        float u0, float v0, float u1, float v1,
        float r, float g, float b, float a,
        int light, float nx, float ny, float nz
    ) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }
}
