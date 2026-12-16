package com.example.mod_template.client.render;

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

        // 2. The fuel in the lower opening: a lump for every piece of coal in the hearth, glowing while it burns
        float now = level != null ? level.getGameTime() + partialTick : 0.0f;
        int pitLight = level != null
            ? LevelRenderer.getLightColor(level, ForgeHearthBlock.partPos(origin, facing, ForgeHearthBlock.HearthPart.X0_Y0_Z1).relative(facing))
            : packedLight;
        int heatStage = state.getValue(ForgeHearthBlock.HEAT_STAGE);
        renderCoalBed(be, poseStack, bufferSource, now, heatStage, pitLight);

        // 2b. Infused elemental firepot bed (Soul Sand, Amethyst, Magma, Crying Obsidian) + animated voxel flame tongues
        renderElementalFirepot(be, poseStack, bufferSource, now, heatStage, fireLight);

        // 3. Large Sculpted 3D Heated Metal Bars inside the cavernous coal firepot (slots 0..2)
        float timeSec = now * 0.05f;
        float bedLift = be.flame() != ForgeFlame.COAL ? 0.22f : 0.0f;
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
        // 1. Pleated 3-rib saddle-leather accordion chamber compressing from 5.8px open down to 1.8px squeezed (LEATHER_TEX)
        float leatherTopY = Mth.lerp(comp, 23.0f, 19.0f);
        float y0 = 17.22f; // +0.02px clearance above static oak base board at 17.20 -> zero coplanar Z-fighting!
        float y1 = Mth.lerp(0.34f, y0, leatherTopY);
        float y2 = Mth.lerp(0.68f, y0, leatherTopY);
        VertexConsumer leatherVc = bufferSource.getBuffer(RenderType.entitySolid(LEATHER_TEX));
        drawTexturedBox(poseStack, leatherVc, 35.3f, y0, 8.7f, 46.6f, y1, 21.3f, 1.0f, 1.0f, 1.0f, bellowsLight);
        drawTexturedBox(poseStack, leatherVc, 35.6f, y1 + 0.01f, 9.2f, 46.2f, y2, 20.8f, 0.90f, 0.90f, 0.90f, bellowsLight);
        drawTexturedBox(poseStack, leatherVc, 35.4f, y2 + 0.01f, 8.9f, 46.4f, leatherTopY, 21.1f, 0.96f, 0.96f, 0.96f, bellowsLight);

        // Precompute mechanical kinematics for upper oak paddle, overhead rocker beam, iron link rod & hanging pull handle
        float paddleTiltDeg = Mth.lerp(comp, 15.0f, 2.0f);
        float leverTiltDeg = Mth.lerp(comp, 7.0f, -14.0f);
        float paddlePivotY = leatherTopY - 2.1f;
        float leverTipY = 33.4f + (float) Math.sin(Math.toRadians(leverTiltDeg)) * 7.8f;
        float paddleTopAtLink = paddlePivotY + (float) Math.sin(Math.toRadians(paddleTiltDeg)) * 7.8f + 1.5f;
        float rodBottom = Math.min(paddleTopAtLink, leverTipY - 0.6f);
        float handleTopY = 33.4f + (float) Math.sin(Math.toRadians(leverTiltDeg)) * 11.4f;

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
        boolean lit = be.isLit() && heat > 0;
        ForgeFlame fl = be.flame();
        boolean infused = fl != ForgeFlame.COAL;
        ResourceLocation tex = infused ? flameTexture(fl) : COAL_TEX[lit ? (heat >= 3 ? 2 : 1) : 0];
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entitySolid(tex));
        float r;
        float g;
        float b;
        int light;
        float v0 = 0.0f;
        float vScale = 1.0f;
        if (fl == ForgeFlame.BLAZE) {
            vScale = 1.0f / 3.0f;
            v0 = (((int) (now * 0.14f)) % 3) * vScale;
        }
        if (infused && lit) {
            float flicker = 0.5f + 0.5f * Mth.sin(now * 0.21f) * Mth.sin(now * 0.067f + 1.3f);
            float k = Mth.clamp(0.68f + 0.06f * heat + 0.14f * flicker + 0.12f * be.airflow(), 0.0f, 1.0f);
            float fr = ((fl.primaryRgb() >>> 16) & 0xFF) / 255.0f;
            float fg = ((fl.primaryRgb() >>> 8) & 0xFF) / 255.0f;
            float fb = (fl.primaryRgb() & 0xFF) / 255.0f;
            float mix = fl == ForgeFlame.BLAZE ? 0.25f : 0.58f;
            r = Mth.lerp(mix, 1.0f, fr) * k;
            g = Mth.lerp(mix, 1.0f, fg) * k;
            b = Mth.lerp(mix, 1.0f, fb) * k;
            light = LightTexture.FULL_BRIGHT;
        } else if (lit) {
            float flicker = 0.5f + 0.5f * Mth.sin(now * 0.21f) * Mth.sin(now * 0.067f + 1.3f);
            float k = Mth.clamp(0.62f + 0.06f * heat + 0.14f * flicker + 0.18f * be.airflow(), 0.0f, 1.0f);
            r = k;
            g = k * 0.95f;
            b = k * 0.9f;
            light = LightTexture.FULL_BRIGHT;
        } else {
            r = g = b = 1.0f;
            light = worldLight;
        }
        for (float[] m : ForgeCoalPile.MOUND) {
            if (top <= m[1]) {
                break;
            }
            if (infused) {
                drawBedBox(poseStack, vc, m[0], m[1], m[2], m[3], Math.min(m[4], top), m[5], v0, vScale, r, g, b, light);
            } else {
                drawTexturedBox(poseStack, vc, m[0], m[1], m[2], m[3], Math.min(m[4], top), m[5], r, g, b, light);
            }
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
        boolean lit = be.isLit();
        if (flame == ForgeFlame.COAL && (!lit || heat < 2)) {
            return;
        }
        float fr = ((flame.primaryRgb() >>> 16) & 0xFF) / 255.0f;
        float fg = ((flame.primaryRgb() >>> 8) & 0xFF) / 255.0f;
        float fb = (flame.primaryRgb() & 0xFF) / 255.0f;
        float cr = ((flame.coreRgb() >>> 16) & 0xFF) / 255.0f;
        float cg = ((flame.coreRgb() >>> 8) & 0xFF) / 255.0f;
        float cb = (flame.coreRgb() & 0xFF) / 255.0f;

        if (flame == ForgeFlame.COAL) {
            return;
        }
        ResourceLocation tex = flameTexture(flame);
        float v0 = 0.0f;
        float vScale = 1.0f;
        if (flame == ForgeFlame.BLAZE) {
            int frame = ((int) (now * 0.14f)) % 3;
            vScale = 1.0f / 3.0f;
            v0 = frame * vScale;
        }
        float pulse = lit ? (0.86f + 0.14f * Mth.sin(now * 0.22f) * Mth.sin(now * 0.09f + 0.8f)) : 1.0f;
        float tintMix = lit ? (flame == ForgeFlame.BLAZE ? 0.28f : 0.56f) : 0.12f;
        float br = Mth.lerp(tintMix, 1.0f, fr) * pulse;
        float bg = Mth.lerp(tintMix, 1.0f, fg) * pulse;
        float bb = Mth.lerp(tintMix, 1.0f, fb) * pulse;
        int bedLight = lit ? LightTexture.FULL_BRIGHT : fireLight;
        VertexConsumer bedVc = bufferSource.getBuffer(RenderType.entitySolid(tex));
        // Exact 3-tier stepped filler bed matching forge_hearth_x0_y1_z0/z1 (+0.08px clearance, seals the front Z=24 seam)
        drawBedBox(poseStack, bedVc, 4.96f, 17.52f, 3.96f, 27.04f, 18.92f, 24.06f, v0, vScale, br * 0.90f, bg * 0.90f, bb * 0.90f, bedLight);
        drawBedBox(poseStack, bedVc, 6.92f, 18.88f, 5.92f, 25.08f, 19.88f, 21.08f, v0, vScale, br, bg, bb, bedLight);
        drawBedBox(poseStack, bedVc, 9.92f, 19.88f, 7.92f, 22.08f, 20.58f, 18.08f, v0, vScale, br * 1.08f, bg * 1.08f, bb * 1.08f, bedLight);

        if (lit) {
            // Subtle breathing elemental glow sheet directly across the filler surface (no protruding spikes or pillars)
            VertexConsumer glowVc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
            float glowA = 0.20f + 0.10f * Mth.sin(now * 0.19f) + 0.08f * be.airflow();
            drawSolidBox(poseStack, glowVc, 5.00f, 18.93f, 4.00f, 27.00f, 18.97f, 24.02f,
                fr, fg, fb, glowA * 0.78f, LightTexture.FULL_BRIGHT);
            drawSolidBox(poseStack, glowVc, 6.96f, 19.89f, 5.96f, 25.04f, 19.93f, 21.04f,
                fr, fg, fb, glowA * 0.92f, LightTexture.FULL_BRIGHT);
            drawSolidBox(poseStack, glowVc, 9.96f, 20.59f, 7.96f, 22.04f, 20.63f, 18.04f,
                cr, cg, cb, glowA, LightTexture.FULL_BRIGHT);
        }
    }

    private static void drawBedBox(
        PoseStack poseStack, VertexConsumer vc,
        float x0, float y0, float z0, float x1, float y1, float z1,
        float v0, float vScale,
        float r, float g, float b, int light
    ) {
        PoseStack.Pose pose = poseStack.last();
        float fx0 = x0 / 16.0f, fy0 = y0 / 16.0f, fz0 = z0 / 16.0f;
        float fx1 = x1 / 16.0f, fy1 = y1 / 16.0f, fz1 = z1 / 16.0f;
        float uX = Math.min(1.0f, Math.max(0.0625f, (x1 - x0) / 16.0f));
        float uY = Math.min(1.0f, Math.max(0.0625f, (y1 - y0) / 16.0f));
        float uZ = Math.min(1.0f, Math.max(0.0625f, (z1 - z0) / 16.0f));
        float vZ = v0 + uZ * vScale;
        float vY = v0 + uY * vScale;
        float cr = Mth.clamp(r, 0f, 1f), cg = Mth.clamp(g, 0f, 1f), cb = Mth.clamp(b, 0f, 1f);
        quad(pose, vc, fx0, fy1, fz0, fx0, fy1, fz1, fx1, fy1, fz1, fx1, fy1, fz0, 0, v0, uX, vZ, cr, cg, cb, 1f, light, 0, 1, 0);
        quad(pose, vc, fx0, fy1, fz1, fx0, fy0, fz1, fx1, fy0, fz1, fx1, fy1, fz1, 0, v0, uX, vY, cr * 0.9f, cg * 0.9f, cb * 0.9f, 1f, light, 0, 0, 1);
        quad(pose, vc, fx1, fy1, fz0, fx1, fy0, fz0, fx0, fy0, fz0, fx0, fy1, fz0, 0, v0, uX, vY, cr * 0.85f, cg * 0.85f, cb * 0.85f, 1f, light, 0, 0, -1);
        quad(pose, vc, fx1, fy1, fz1, fx1, fy0, fz1, fx1, fy0, fz0, fx1, fy1, fz0, 0, v0, uZ, vY, cr * 0.82f, cg * 0.82f, cb * 0.82f, 1f, light, 1, 0, 0);
        quad(pose, vc, fx0, fy1, fz0, fx0, fy0, fz0, fx0, fy0, fz1, fx0, fy1, fz1, 0, v0, uZ, vY, cr * 0.82f, cg * 0.82f, cb * 0.82f, 1f, light, -1, 0, 0);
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

        quad(pose, vc, fx0, fy1, fz0, fx0, fy1, fz1, fx1, fy1, fz1, fx1, fy1, fz0, 0, 0, 1, 1, r, g, b, a, light, 0, 1, 0);
        quad(pose, vc, fx0, fy0, fz1, fx0, fy0, fz0, fx1, fy0, fz0, fx1, fy0, fz1, 0, 0, 1, 1, r * 0.72f, g * 0.72f, b * 0.72f, a, light, 0, -1, 0);
        quad(pose, vc, fx0, fy1, fz1, fx0, fy0, fz1, fx1, fy0, fz1, fx1, fy1, fz1, 0, 0, 1, 1, r * sideShade, g * sideShade, b * sideShade, a, light, 0, 0, 1);
        quad(pose, vc, fx1, fy1, fz0, fx1, fy0, fz0, fx0, fy0, fz0, fx0, fy1, fz0, 0, 0, 1, 1, r * sideShade, g * sideShade, b * sideShade, a, light, 0, 0, -1);
        quad(pose, vc, fx1, fy1, fz1, fx1, fy0, fz1, fx1, fy0, fz0, fx1, fy1, fz0, 0, 0, 1, 1, r * sideShade, g * sideShade, b * sideShade, a, light, 1, 0, 0);
        quad(pose, vc, fx0, fy1, fz0, fx0, fy0, fz0, fx0, fy0, fz1, fx0, fy1, fz1, 0, 0, 1, 1, r * sideShade, g * sideShade, b * sideShade, a, light, -1, 0, 0);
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
