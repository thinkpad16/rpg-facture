package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.moss.MossCluster;
import com.example.mod_template.moss.MossMinigameLogic;
import com.example.mod_template.moss.RpgMossBlock;
import com.example.mod_template.moss.RpgMossBlockEntity;
import com.example.mod_template.moss.RpgMossBlockEntity.MossState;
import com.example.mod_template.moss.RpgMossTier;
import com.example.mod_template.ore.OreFaceBasis;
import com.example.mod_template.ore.VeinCluster;
import com.example.mod_template.ore.VeinCluster.SurfaceNode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BiomeColors;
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
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Dual-layer renderer for all 4 RPG Moss tiers:
 * <ol>
 *   <li><b>Zero-Z-Fight Patterned Seamless Connection Layer</b> (always visible up to 48 blocks):
 *       strictly spatially partitioned from block-model tufts ({@code [2.6..13.4]}) so zero faces ever overlap!
 *       Renders tier-unique curved organic runner tendrils across flat seams, delicate 4-way corner rosettes,
 *       staggered creeping tufts on 90° wall-floor creases, draped ribbons over 90° outer ledges,
 *       tapering wispy moss creep onto flat neighboring blocks, and hanging moss threads over open cliff/log drop-offs.</li>
 *   <li><b>Diegetic 3D Minigame Layer</b> (calmly hidden beyond 6.8 blocks when idle):
 *       crisp camera-facing nodes, Mist breathing rings, Amber blight crosses, Starlight orbiting wisps,
 *       progress motes, and aim-lock brackets — zero GUI or chat text!</li>
 * </ol>
 */
public class RpgMossBlockEntityRenderer implements BlockEntityRenderer<RpgMossBlockEntity> {

    private static final ResourceLocation WHITE_TEX = ModTemplate.id("textures/misc/white.png");
    private static final Map<RpgMossTier, ResourceLocation> TUFT_TEXTURES = new EnumMap<>(RpgMossTier.class);
    private static final double RENDER_DIST_SQR = 48.0 * 48.0;

    static {
        for (RpgMossTier t : RpgMossTier.values()) {
            TUFT_TEXTURES.put(t, ModTemplate.id("textures/block/" + t.id() + "_tuft.png"));
        }
    }

    public RpgMossBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    /**
     * Natural 58% biome-grass tint blend shared 1:1 between {@code ColorProviderRegistry}
     * and seamless BER moss runners for {@code SYLVAN} moss so it harmonizes naturally with every biome!
     */
    public static int computeSylvanTint(@Nullable BlockAndTintGetter level, @Nullable BlockPos pos) {
        if (level == null || pos == null) {
            return 0xC6E4B4;
        }
        int grass = BiomeColors.getAverageGrassColor(level, pos);
        int gr = (grass >>> 16) & 0xFF;
        int gg = (grass >>> 8) & 0xFF;
        int gb = grass & 0xFF;
        int r = Math.round(255 * 0.42f + gr * 0.58f);
        int g = Math.round(255 * 0.42f + gg * 0.58f);
        int b = Math.round(255 * 0.42f + gb * 0.58f);
        return (r << 16) | (g << 8) | b;
    }

    @Override
    public boolean shouldRenderOffScreen(RpgMossBlockEntity be) {
        return be.controlsAnyMultiFaceCluster();
    }

    @Override
    public int getViewDistance() {
        return 48;
    }

    @Override
    public void render(
        RpgMossBlockEntity be,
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
        List<Direction> activeFaces = be.getActiveFaces();
        if (activeFaces.isEmpty()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        BlockPos ctrlPos = be.getBlockPos();
        RpgMossTier tier = be.getTier();
        boolean regen = be.isRegenerating();
        boolean depleted = regen && be.getBlockState().getValue(RpgMossBlock.DEPLETED);

        for (Direction ctrlFace : activeFaces) {
            if (!be.isControllerForFace(ctrlFace)) {
                continue;
            }
            MossCluster cluster = be.getClusterForFace(ctrlFace);
            if (camera.getPosition().distanceToSqr(Vec3.atCenterOf(ctrlPos)) > RENDER_DIST_SQR) {
                continue;
            }

            if (!depleted) {
                renderSeamlessConnections(level, ctrlPos, tier, regen, cluster, poseStack, bufferSource);
            }

            MossState ms = be.getStateIfPresent(ctrlFace);
            renderMinigameVisuals(be, ctrlPos, tier, cluster, ms, depleted, partialTick, camera, poseStack, bufferSource);
        }
    }

    private void renderSeamlessConnections(
        Level level,
        BlockPos ctrlPos,
        RpgMossTier tier,
        boolean regen,
        MossCluster cluster,
        PoseStack poseStack,
        MultiBufferSource bufferSource
    ) {
        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();
        // Backface-culled cutout + strictly outward CCW box winding prevents touching internal side faces from Z-fighting!
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityCutout(TUFT_TEXTURES.get(tier)));

        for (SurfaceNode node : cluster.nodes()) {
            BlockPos pos = node.pos();
            Direction facing = node.facing();
            OreFaceBasis basis = OreFaceBasis.of(facing);
            float ox = pos.getX() - ctrlPos.getX();
            float oy = pos.getY() - ctrlPos.getY();
            float oz = pos.getZ() - ctrlPos.getZ();

            int tintRgb = tier.isBiomeTinted() ? computeSylvanTint(level, pos) : 0xFFFFFF;
            int nodeLight = LevelRenderer.getLightColor(level, pos);

            Direction[] edges = new Direction[] {
                basis.dirPosU(), basis.dirNegU(), basis.dirPosV(), basis.dirNegV()
            };

            for (int e = 0; e < 4; e++) {
                Direction edgeDir = edges[e];
                SurfaceNode[] cands = VeinCluster.candidateNeighborsAcrossEdge(node, edgeDir);
                SurfaceNode insideCand = cands[0];
                SurfaceNode flatCand = cands[1];
                SurfaceNode outsideCand = cands[2];
                long hash = hashEdge(pos, facing, e);

                if (MossCluster.hasMossFace(level, insideCand.pos(), tier, regen, insideCand.facing())) {
                    // 1. 90° Inside wall-floor crease: staggered organic climbing moss tufts (strictly outside [2.6..13.4] interior!)
                    if (node.compareTo(insideCand) < 0) {
                        drawInsideCornerTufts(vc, mat, basis, ox, oy, oz, e, hash, tintRgb, nodeLight);
                    }
                } else if (MossCluster.hasMossFace(level, flatCand.pos(), tier, regen, flatCand.facing())) {
                    // 2. Coplanar flat block seam: graceful tier-patterned S-curve moss runners (zero-overlap!)
                    if (node.compareTo(flatCand) < 0) {
                        drawPatternedSeamRunners(vc, mat, basis, tier, ox, oy, oz, e, hash, tintRgb, nodeLight);
                    }
                } else if (MossCluster.hasMossFace(level, outsideCand.pos(), tier, regen, outsideCand.facing())) {
                    // 3. 90° Outside boulder/log ledge wrap: organic draped moss ribbons over the edge!
                    if (node.compareTo(outsideCand) < 0) {
                        drawOutsideLedgeDrapes(vc, mat, basis, ox, oy, oz, e, hash, tintRgb, nodeLight);
                    }
                } else {
                    BlockPos nbAir = pos.relative(edgeDir);
                    if (!level.getBlockState(nbAir).isAir()) {
                        continue;
                    }
                    BlockPos nbSupport = nbAir.relative(facing.getOpposite());
                    if (level.getBlockState(nbSupport).isFaceSturdy(level, nbSupport, facing)) {
                        // 4. Flat neighboring stone/wood/grass -> delicate tapering wispy moss creep!
                        int nbLight = LevelRenderer.getLightColor(level, nbAir);
                        int nbTint = tier.isBiomeTinted() ? computeSylvanTint(level, nbAir) : 0xFFFFFF;
                        drawTaperingFlatCreep(vc, mat, basis, ox, oy, oz, e, hash, nbTint, nbLight);
                    } else if (facing == Direction.UP && level.getBlockState(nbSupport).isAir()) {
                        // 5. Open cliff / fallen log / boulder drop-off -> delicate wispy hanging moss threads!
                        int nbLight = LevelRenderer.getLightColor(level, nbAir);
                        drawWispyHangingFringe(vc, mat, basis, ox, oy, oz, e, hash, tintRgb, nbLight);
                    }
                }
            }

            // 6. Delicate 4-way corner rosette strictly inside [14.1..17.9] (disjoint from all edge runners!)
            BlockPos posU = pos.relative(basis.dirPosU());
            BlockPos posV = pos.relative(basis.dirPosV());
            BlockPos posUV = posU.relative(basis.dirPosV());
            if (MossCluster.hasMossFace(level, posU, tier, regen, facing)
                && MossCluster.hasMossFace(level, posV, tier, regen, facing)
                && MossCluster.hasMossFace(level, posUV, tier, regen, facing)) {
                drawCornerRosette(vc, mat, basis, tier, ox, oy, oz, hashEdge(pos, facing, 7), tintRgb, nodeLight);
            }
        }

        poseStack.popPose();
    }

    /**
     * Draws graceful, flowing, NON-OVERLAPPING botanical runner patterns across a shared flat seam!
     * Strictly stays inside {@code across in [-2.05 .. +2.05]} and {@code along in [2.6 .. 13.4]} with
     * {@code h0 >= 0.065px} (strictly above the 0.04px flush carpet and disjoint from [2.6..13.4] model tufts -> 0% Z-fighting!).
     */
    private static void drawPatternedSeamRunners(
        VertexConsumer vc, Matrix4f mat, OreFaceBasis basis, RpgMossTier tier,
        float ox, float oy, float oz, int edge, long hash, int tintRgb, int light
    ) {
        // Two flowing runner anchors positioned near along=5.0 and along=10.5 (meeting our carpet edge tips!)
        float[] anchors = new float[] {
            4.8f + (((hash >>> 3) & 3) - 1.5f) * 0.40f,
            10.8f + (((hash >>> 7) & 3) - 1.5f) * 0.40f
        };

        for (int r = 0; r < anchors.length; r++) {
            long h = hash ^ (r * 0x9E3779B97F4A7C15L);
            float center = anchors[r];
            float curveDir = (((h >>> 2) & 1) == 0) ? 1.0f : -1.0f;

            switch (tier) {
                case SYLVAN -> {
                    // Flowing 3-segment curved woodland clover-moss bridge + soft raised center leaf puff!
                    float w = 1.65f;
                    drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                        center - w * 0.5f - curveDir * 0.55f, center + w * 0.5f - curveDir * 0.55f,
                        -2.05f, -0.70f, 0.065f, 0.28f, tintRgb, light, h + 1);
                    drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                        center - w * 0.62f, center + w * 0.62f,
                        -0.70f, 0.70f, 0.065f, 0.48f, tintRgb, light, h + 2);
                    drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                        center - w * 0.5f + curveDir * 0.55f, center + w * 0.5f + curveDir * 0.55f,
                        0.70f, 2.05f, 0.065f, 0.28f, tintRgb, light, h + 3);
                }
                case MIST -> {
                    // Delicate Y-forking Nordic frost-lichen filigree bridge (thin & lacy, zero bulk!)
                    drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                        center - 0.55f, center + 0.55f,
                        -2.00f, -0.45f, 0.065f, 0.24f, tintRgb, light, h + 1);
                    drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                        center - 0.65f, center + 0.65f,
                        -0.45f, 0.45f, 0.065f, 0.34f, tintRgb, light, h + 2);
                    // Clean Y-fork splitting into 2 tiny disjoint lichen tips across the seam!
                    drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                        center - 1.55f, center - 0.55f,
                        0.45f, 1.85f, 0.065f, 0.24f, tintRgb, light, h + 3);
                    drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                        center + 0.55f, center + 1.55f,
                        0.45f, 1.85f, 0.065f, 0.24f, tintRgb, light, h + 4);
                }
                case AMBER -> {
                    // Sinuous braided autumn-bark bryophyte runner with soft organic crest!
                    float w = 1.55f;
                    drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                        center - w * 0.5f + curveDir * 0.65f, center + w * 0.5f + curveDir * 0.65f,
                        -2.05f, -0.65f, 0.065f, 0.30f, tintRgb, light, h + 1);
                    drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                        center - w * 0.55f, center + w * 0.55f,
                        -0.65f, 0.65f, 0.065f, 0.46f, tintRgb, light, h + 2);
                    drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                        center - w * 0.5f - curveDir * 0.65f, center + w * 0.5f - curveDir * 0.65f,
                        0.65f, 2.05f, 0.065f, 0.30f, tintRgb, light, h + 3);
                }
                case STARLIGHT -> {
                    // Sleek curved nocturnal crescent-ribbon linking cave-moss patches gracefully!
                    float w = 1.25f;
                    drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                        center - w * 0.5f - curveDir * 0.80f, center + w * 0.5f - curveDir * 0.80f,
                        -2.05f, -0.68f, 0.065f, 0.26f, tintRgb, light, h + 1);
                    drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                        center - w * 0.55f, center + w * 0.55f,
                        -0.68f, 0.68f, 0.065f, 0.40f, tintRgb, light, h + 2);
                    drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                        center - w * 0.5f + curveDir * 0.80f, center + w * 0.5f + curveDir * 0.80f,
                        0.68f, 2.05f, 0.065f, 0.26f, tintRgb, light, h + 3);
                }
            }
        }
    }

    /** Delicate non-overlapping organic moss rosette linking 4 converging flat blocks at (+U, +V). */
    private static void drawCornerRosette(
        VertexConsumer vc, Matrix4f mat, OreFaceBasis basis, RpgMossTier tier,
        float ox, float oy, float oz, long hash, int tintRgb, int light
    ) {
        float h = (tier == RpgMossTier.MIST) ? 0.30f : 0.42f;
        // Central clover knot strictly inside [15.1..16.9] + 2 diagonal tendrils strictly disjoint from center!
        drawTexturedBasisBox(vc, mat, basis, ox, oy, oz, 15.1f, 15.1f, 0.065f, 16.9f, 16.9f, h, tintRgb, light, hash + 1);
        if ((hash & 1) == 0) {
            drawTexturedBasisBox(vc, mat, basis, ox, oy, oz, 14.1f, 14.1f, 0.065f, 15.1f, 15.1f, h * 0.65f, tintRgb, light, hash + 2);
            drawTexturedBasisBox(vc, mat, basis, ox, oy, oz, 16.9f, 16.9f, 0.065f, 17.9f, 17.9f, h * 0.65f, tintRgb, light, hash + 3);
        } else {
            drawTexturedBasisBox(vc, mat, basis, ox, oy, oz, 14.1f, 16.9f, 0.065f, 15.1f, 17.9f, h * 0.65f, tintRgb, light, hash + 2);
            drawTexturedBasisBox(vc, mat, basis, ox, oy, oz, 16.9f, 14.1f, 0.065f, 17.9f, 15.1f, h * 0.65f, tintRgb, light, hash + 3);
        }
    }

    /** Staggered organic climbing moss tufts nestled softly into a 90° inside wall-floor crease (zero clunky curb!). */
    private static void drawInsideCornerTufts(
        VertexConsumer vc, Matrix4f mat, OreFaceBasis basis,
        float ox, float oy, float oz, int edge, long hash, int tintRgb, int light
    ) {
        // 3 spaced organic corner tufts strictly inside along=[2.6..13.4], across=[-1.45..-0.05] (zero overlap!)
        float[] slots = new float[] { 3.6f, 7.6f, 11.4f };
        for (int i = 0; i < slots.length; i++) {
            long h = hash ^ (i * 0xBF58476D1CE4E5B9L);
            float a0 = slots[i] + (((h >>> 3) & 3) - 1.5f) * 0.25f;
            float width = 1.9f + (((h >>> 6) & 3) * 0.22f);
            float depth = 1.05f + (((h >>> 9) & 1) * 0.35f);
            float height = 0.85f + (((h >>> 11) & 1) * 0.30f);
            drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                a0, Math.min(13.4f, a0 + width),
                -depth, -0.05f, 0.065f, height, tintRgb, light, h + 11);
        }
    }

    /** Organic spaced moss drapes spilling gracefully around a 90° outside boulder/log ridge. */
    private static void drawOutsideLedgeDrapes(
        VertexConsumer vc, Matrix4f mat, OreFaceBasis basis,
        float ox, float oy, float oz, int edge, long hash, int tintRgb, int light
    ) {
        float[] slots = new float[] { 3.4f, 7.4f, 11.2f };
        for (int i = 0; i < slots.length; i++) {
            long h = hash ^ (i * 0x94D049BB133111EBL);
            float a0 = slots[i] + (((h >>> 4) & 3) - 1.5f) * 0.25f;
            float width = 1.85f + (((h >>> 8) & 3) * 0.25f);
            float drop = 0.70f + (((h >>> 11) & 3) * 0.16f);
            drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                a0, Math.min(13.5f, a0 + width),
                -0.85f, 0.72f, -drop, 0.36f, tintRgb, light, h + 17);
        }
    }

    /** Delicate tapering 1–2.2px moss creep tips melting softly onto neighboring flat grass, stone, or bark. */
    private static void drawTaperingFlatCreep(
        VertexConsumer vc, Matrix4f mat, OreFaceBasis basis,
        float ox, float oy, float oz, int edge, long hash, int tintRgb, int light
    ) {
        // Strictly outside current block (across >= 0.04) so it NEVER touches current block's carpet or tufts!
        float[] slots = new float[] { 4.2f, 9.6f };
        for (int i = 0; i < slots.length; i++) {
            long h = hash ^ (i * 0x517CC1B727220A95L);
            if (((h >>> 2) & 3) == 0) {
                continue;
            }
            float center = slots[i] + (((h >>> 5) & 3) - 1.5f) * 0.45f;
            float baseW = 1.45f + (((h >>> 9) & 1) * 0.35f);
            float reach1 = 0.95f + (((h >>> 11) & 1) * 0.25f);
            float reach2 = reach1 + 0.65f + (((h >>> 13) & 1) * 0.30f);
            // Tapered 2-step organic wisp (base segment -> narrower tip segment, strictly disjoint!)
            drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                center - baseW * 0.5f, center + baseW * 0.5f,
                0.04f, reach1, 0.06f, 0.22f, tintRgb, light, h + 1);
            drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                center - baseW * 0.26f, center + baseW * 0.26f,
                reach1, reach2, 0.06f, 0.16f, tintRgb, light, h + 2);
        }
    }

    /** Delicate wispy staggered 1–3.4px hanging moss threads draping down exposed cliffs, boulders, and fallen logs! */
    private static void drawWispyHangingFringe(
        VertexConsumer vc, Matrix4f mat, OreFaceBasis basis,
        float ox, float oy, float oz, int edge, long hash, int tintRgb, int light
    ) {
        // Strictly outside edge (across in [0.04..0.38]) with organic alternating lengths & airy gaps!
        for (int seg = 0; seg < 5; seg++) {
            long h = hash ^ (seg * 0x9E3779B97F4A7C15L);
            if (((h >>> 2) & 3) == 0) {
                continue;
            }
            float a0 = 1.6f + seg * 2.75f + (((h >>> 5) & 3) * 0.18f);
            float width = 1.15f + (((h >>> 8) & 1) * 0.45f);
            float drop = 1.10f + (((h >>> 10) & 7) * 0.32f);
            drawEdgeSpanBox(vc, mat, basis, ox, oy, oz, edge,
                a0, Math.min(14.6f, a0 + width),
                0.04f, 0.36f,
                -drop, 0.08f,
                tintRgb, light, h);
        }
    }

    private static void drawEdgeSpanBox(
        VertexConsumer vc, Matrix4f mat, OreFaceBasis basis,
        float ox, float oy, float oz, int edge,
        float along0, float along1, float across0, float across1, float h0, float h1,
        int tintRgb, int light, long uvHash
    ) {
        float u0, u1, v0, v1;
        switch (edge) {
            case 0 -> { u0 = 16.0f + across0; u1 = 16.0f + across1; v0 = along0; v1 = along1; }
            case 1 -> { u0 = -across1; u1 = -across0; v0 = along0; v1 = along1; }
            case 2 -> { u0 = along0; u1 = along1; v0 = 16.0f + across0; v1 = 16.0f + across1; }
            default -> { u0 = along0; u1 = along1; v0 = -across1; v1 = -across0; }
        }
        drawTexturedBasisBox(vc, mat, basis, ox, oy, oz, u0, v0, h0, u1, v1, h1, tintRgb, light, uvHash);
    }

    private static void drawTexturedBasisBox(
        VertexConsumer vc, Matrix4f mat, OreFaceBasis basis,
        float ox, float oy, float oz,
        float u0, float v0, float h0, float u1, float v1, float h1,
        int tintRgb, int light, long uvHash
    ) {
        float tr = ((tintRgb >>> 16) & 0xFF) / 255.0f;
        float tg = ((tintRgb >>> 8) & 0xFF) / 255.0f;
        float tb = (tintRgb & 0xFF) / 255.0f;

        Vec3 p000 = basis.toLocal(u0, v0, h0 / 16.0).add(ox, oy, oz);
        Vec3 p100 = basis.toLocal(u1, v0, h0 / 16.0).add(ox, oy, oz);
        Vec3 p110 = basis.toLocal(u1, v1, h0 / 16.0).add(ox, oy, oz);
        Vec3 p010 = basis.toLocal(u0, v1, h0 / 16.0).add(ox, oy, oz);

        Vec3 p001 = basis.toLocal(u0, v0, h1 / 16.0).add(ox, oy, oz);
        Vec3 p101 = basis.toLocal(u1, v0, h1 / 16.0).add(ox, oy, oz);
        Vec3 p111 = basis.toLocal(u1, v1, h1 / 16.0).add(ox, oy, oz);
        Vec3 p011 = basis.toLocal(u0, v1, h1 / 16.0).add(ox, oy, oz);

        float du = Math.max(1.0f, Math.min(16.0f, Math.abs(u1 - u0)));
        float dv = Math.max(1.0f, Math.min(16.0f, Math.abs(v1 - v0)));
        float dh = Math.max(1.0f, Math.min(16.0f, Math.abs(h1 - h0)));

        float su0 = (Math.floorMod((int) (uvHash & 15), Math.max(1, 17 - (int) Math.ceil(du)))) / 16.0f;
        float sv0 = (Math.floorMod((int) ((uvHash >>> 4) & 15), Math.max(1, 17 - (int) Math.ceil(dv)))) / 16.0f;
        float sh0 = (Math.floorMod((int) ((uvHash >>> 8) & 15), Math.max(1, 17 - (int) Math.ceil(dh)))) / 16.0f;
        float su1 = Math.min(1.0f, su0 + du / 16.0f);
        float sv1 = Math.min(1.0f, sv0 + dv / 16.0f);
        float sh1 = Math.min(1.0f, sh0 + dh / 16.0f);

        // +N (Top)
        putTexturedQuad(vc, mat, p001, p011, p111, p101, su0, sv0, su1, sv1, tr, tg, tb, shadeForNormal(basis.normalN()), light);
        // -N (Bottom, for hanging fringes & outside ledge drapes)
        if (h0 < -0.05f) {
            putTexturedQuad(vc, mat, p000, p100, p110, p010, su0, sv0, su1, sv1, tr, tg, tb, shadeForNormal(basis.normalN().scale(-1.0)), light);
        }
        // Sides
        putTexturedQuad(vc, mat, p101, p111, p110, p100, sv0, sh0, sv1, sh1, tr, tg, tb, shadeForNormal(basis.rightU()), light);
        putTexturedQuad(vc, mat, p011, p001, p000, p010, sv0, sh0, sv1, sh1, tr, tg, tb, shadeForNormal(basis.rightU().scale(-1.0)), light);
        putTexturedQuad(vc, mat, p111, p011, p010, p110, su0, sh0, su1, sh1, tr, tg, tb, shadeForNormal(basis.downV()), light);
        putTexturedQuad(vc, mat, p001, p101, p100, p000, su0, sh0, su1, sh1, tr, tg, tb, shadeForNormal(basis.downV().scale(-1.0)), light);
    }

    private static float shadeForNormal(Vec3 n) {
        if (n.y > 0.5) return 1.00f;
        if (n.y < -0.5) return 0.52f;
        if (Math.abs(n.z) > 0.5) return 0.80f;
        return 0.64f;
    }

    private static void putTexturedQuad(
        VertexConsumer vc, Matrix4f mat,
        Vec3 a, Vec3 b, Vec3 c, Vec3 d,
        float u0, float v0, float u1, float v1,
        float tr, float tg, float tb, float shade, int light
    ) {
        int r = Mth.clamp(Math.round(tr * shade * 255.0f), 0, 255);
        int g = Mth.clamp(Math.round(tg * shade * 255.0f), 0, 255);
        int bl = Mth.clamp(Math.round(tb * shade * 255.0f), 0, 255);
        vc.addVertex(mat, (float) a.x, (float) a.y, (float) a.z).setColor(r, g, bl, 255).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0);
        vc.addVertex(mat, (float) b.x, (float) b.y, (float) b.z).setColor(r, g, bl, 255).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0);
        vc.addVertex(mat, (float) c.x, (float) c.y, (float) c.z).setColor(r, g, bl, 255).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0);
        vc.addVertex(mat, (float) d.x, (float) d.y, (float) d.z).setColor(r, g, bl, 255).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0);
    }

    private void renderMinigameVisuals(
        RpgMossBlockEntity be,
        BlockPos ctrlPos,
        RpgMossTier tier,
        MossCluster cluster,
        @Nullable MossState ms,
        boolean depleted,
        float partialTick,
        Camera camera,
        PoseStack poseStack,
        MultiBufferSource bufferSource
    ) {
        boolean isActive = ms != null && ms.active;
        int cuts = ms != null ? ms.cutsLanded : 0;
        boolean onCooldown = depleted || (ms != null && ms.isOnCooldown());
        long seed = cluster.clusterSeed();
        Vec3 targetWorld = MossMinigameLogic.activeTargetWorld(cluster, cuts, seed);

        float vis = 1.0f;
        if (!isActive && cuts == 0 && !onCooldown) {
            double dist = camera.getPosition().distanceTo(targetWorld);
            if (dist >= 6.8) {
                return;
            }
            vis = Mth.clamp((float) ((6.8 - dist) / 2.2), 0.0f, 1.0f);
            if (vis <= 0.03f) {
                return;
            }
        }

        float animTicks = be.interpolatedAnimTicks(partialTick);
        boolean nightOrRain = be.isNightOrRain();
        Quaternionf camRot = camera.rotation();
        Vector3f camRight = new Vector3f(1.0f, 0.0f, 0.0f).rotate(camRot);
        Vector3f camUp = new Vector3f(0.0f, 1.0f, 0.0f).rotate(camRot);

        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        if (onCooldown) {
            float prog = ms != null ? ms.regrowthProgress() : 0.0f;
            int motes = Math.max(1, Math.round(prog * 5.0f));
            OreFaceBasis cb = OreFaceBasis.of(cluster.controllerFacing());
            for (int i = 0; i < motes; i++) {
                double ang = animTicks * 0.06 + i * (Math.PI * 2.0 / Math.max(1, motes));
                double u = 8.0 + Math.cos(ang) * 4.0 * (1.0 - prog * 0.3);
                double v = 8.0 + Math.sin(ang) * 4.0 * (1.0 - prog * 0.3);
                Vec3 local = cb.toLocal(u, v, 0.14 + prog * 0.22);
                drawDiamond(vc, mat, camRight, camUp, (float) local.x, (float) local.y, (float) local.z, 0.030f, withAlpha(tier.primaryGlowColor(), 185));
            }
            poseStack.popPose();
            return;
        }

        float tx = (float) (targetWorld.x - ctrlPos.getX());
        float ty = (float) (targetWorld.y - ctrlPos.getY());
        float tz = (float) (targetWorld.z - ctrlPos.getZ());
        float flash = (ms != null && ms.flashTicks > 0) ? Math.min(1.0f, ms.flashTicks / 7.0f) : 0.0f;
        float missFlash = (ms != null && ms.missFlashTicks > 0) ? Math.min(1.0f, ms.missFlashTicks / 10.0f) : 0.0f;

        if (isActive || cuts > 0) {
            int total = cluster.totalCutsRequired();
            SurfaceNode activeNode = MossMinigameLogic.activeNode(cluster, cuts, seed);
            OreFaceBasis nb = OreFaceBasis.of(activeNode.facing());
            float nox = activeNode.pos().getX() - ctrlPos.getX();
            float noy = activeNode.pos().getY() - ctrlPos.getY();
            float noz = activeNode.pos().getZ() - ctrlPos.getZ();
            for (int i = 0; i < total; i++) {
                double ang = (i * Math.PI * 2.0 / total) + animTicks * 0.025;
                Vec3 p = nb.toLocal(8.0 + Math.cos(ang) * 5.2, 8.0 + Math.sin(ang) * 5.2, 0.10).add(nox, noy, noz);
                boolean lit = i < cuts;
                int col = lit ? tier.coreGlowColor() : withAlpha(tier.primaryGlowColor(), 80);
                drawDiamond(vc, mat, camRight, camUp, (float) p.x, (float) p.y, (float) p.z, lit ? 0.032f : 0.022f, col);
            }
        }

        boolean readyToCut = true;
        boolean perfectTiming = true;
        switch (tier.mechanic()) {
            case NODE_SEQUENCE -> {
                float pulse = 0.5f + 0.5f * Mth.sin(animTicks * 0.16f);
                int haloCol = fade(withAlpha(missFlash > 0 ? 0xFFE53935 : tier.primaryGlowColor(), (int) (85 + pulse * 55)), vis);
                int coreCol = fade(missFlash > 0 ? 0xFFFF5252 : lerpColor(tier.primaryGlowColor(), tier.coreGlowColor(), 0.5f + pulse * 0.45f), vis);
                drawDiamond(vc, mat, camRight, camUp, tx, ty, tz, 0.088f + pulse * 0.016f + flash * 0.028f, haloCol);
                drawDiamond(vc, mat, camRight, camUp, tx, ty, tz, 0.044f + pulse * 0.009f, coreCol);
            }
            case BREATHING_BLOOM -> {
                float open = MossMinigameLogic.bloomOpenness(tier, animTicks, cuts);
                readyToCut = open >= 0.40f;
                perfectTiming = open >= 0.74f;
                float radius = 0.038f + open * 0.098f + flash * 0.024f;
                int outerCol = missFlash > 0 ? withAlpha(0xFFDC2626, 150)
                    : (perfectTiming ? withAlpha(0xFFFFF176, 145) : (readyToCut ? withAlpha(tier.primaryGlowColor(), 115) : withAlpha(0xFF1D4E4A, 85)));
                int innerCol = missFlash > 0 ? 0xFFFF6666
                    : (perfectTiming ? 0xFFFFFFFF : (readyToCut ? tier.coreGlowColor() : withAlpha(0xFF3E7872, 165)));
                drawRing(vc, mat, camRight, camUp, tx, ty, tz, radius, 0.015f, fade(outerCol, vis));
                drawDiamond(vc, mat, camRight, camUp, tx, ty, tz, 0.026f + open * 0.030f, fade(innerCol, vis));
            }
            case THORN_DODGE -> {
                float pulse = 0.5f + 0.5f * Mth.sin(animTicks * 0.20f);
                int haloCol = fade(withAlpha(missFlash > 0 ? 0xFFE53935 : tier.primaryGlowColor(), (int) (105 + pulse * 60)), vis);
                drawRing(vc, mat, camRight, camUp, tx, ty, tz, 0.088f + pulse * 0.014f, 0.015f, haloCol);
                drawDiamond(vc, mat, camRight, camUp, tx, ty, tz, 0.046f + pulse * 0.01f, fade(tier.coreGlowColor(), vis));

                float trapPulse = 0.5f + 0.5f * Mth.sin(animTicks * 0.30f);
                for (Vec3 trap : MossMinigameLogic.blightTrapWorlds(cluster, cuts, seed, animTicks)) {
                    drawCrimsonCross(vc, mat, camRight, camUp,
                        (float) (trap.x - ctrlPos.getX()),
                        (float) (trap.y - ctrlPos.getY()),
                        (float) (trap.z - ctrlPos.getZ()),
                        0.076f + trapPulse * 0.015f,
                        fade(0xF0C61D2C, vis),
                        fade(0xFF4A0810, vis));
                }
            }
            case ORBIT_POLLEN -> {
                float align = MossMinigameLogic.orbitAlignment(tier, animTicks, cuts, nightOrRain);
                float minGood = nightOrRain ? 0.34f : 0.44f;
                float minPerfect = nightOrRain ? 0.66f : 0.76f;
                readyToCut = align >= minGood;
                perfectTiming = align >= minPerfect;
                int ringCol = perfectTiming ? withAlpha(0xFFFFF59D, 220)
                    : (readyToCut ? withAlpha(tier.primaryGlowColor(), 175) : withAlpha(tier.primaryGlowColor(), 80));
                drawRing(vc, mat, camRight, camUp, tx, ty, tz, 0.098f, perfectTiming ? 0.019f : 0.013f, fade(ringCol, vis));

                for (int trail = 5; trail >= 1; trail--) {
                    Vec3 tp = MossMinigameLogic.orbitWispWorld(cluster, cuts, seed, animTicks - trail * 1.15f, nightOrRain);
                    float frac = 1.0f - trail / 6.0f;
                    drawDiamond(vc, mat, camRight, camUp,
                        (float) (tp.x - ctrlPos.getX()), (float) (tp.y - ctrlPos.getY()), (float) (tp.z - ctrlPos.getZ()),
                        0.019f + frac * 0.022f, fade(withAlpha(tier.primaryGlowColor(), (int) (45 + frac * 125)), vis));
                }
                Vec3 wisp = MossMinigameLogic.orbitWispWorld(cluster, cuts, seed, animTicks, nightOrRain);
                float wx = (float) (wisp.x - ctrlPos.getX());
                float wy = (float) (wisp.y - ctrlPos.getY());
                float wz = (float) (wisp.z - ctrlPos.getZ());
                drawDiamond(vc, mat, camRight, camUp, wx, wy, wz, 0.066f, fade(withAlpha(tier.primaryGlowColor(), 130), vis));
                drawDiamond(vc, mat, camRight, camUp, wx, wy, wz, 0.040f, fade(perfectTiming ? 0xFFFFFFFF : tier.coreGlowColor(), vis));
            }
        }

        LocalPlayer player = Minecraft.getInstance().player;
        if (readyToCut && player != null && !player.isShiftKeyDown()) {
            Vec3 eye = player.getEyePosition(partialTick);
            Vec3 look = player.getViewVector(partialTick);
            Vec3 hit = MossMinigameLogic.raySphereHit(eye, look, targetWorld, tier.hitRadiusBlocks(), 7.0);
            if (hit != null) {
                boolean spatialPerfect = hit.distanceTo(targetWorld) <= tier.perfectRadiusBlocks();
                boolean isPerfect = perfectTiming && (tier.mechanic() == RpgMossTier.MossMechanic.ORBIT_POLLEN || spatialPerfect);
                int bracketCol = isPerfect ? 0xFFFFF59D : 0xDDFFFFFF;
                drawCornerBrackets(vc, mat, camRight, camUp, tx, ty, tz, isPerfect ? 0.105f : 0.130f, 0.032f, bracketCol);
            }
        }

        poseStack.popPose();
    }

    private static long hashEdge(BlockPos pos, Direction facing, int edge) {
        long h = pos.asLong() * 0x9E3779B97F4A7C15L ^ (facing.ordinal() * 131L) ^ (edge * 997L);
        h ^= (h >>> 33);
        h *= 0xFF51AFD7ED558CCDL;
        h ^= (h >>> 33);
        return h;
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

    private static void drawRing(VertexConsumer vc, Matrix4f mat, Vector3f right, Vector3f up, float cx, float cy, float cz, float radius, float thickness, int argb) {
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

    private static int lerpColor(int argbA, int argbB, float t) {
        float k = Mth.clamp(t, 0.0f, 1.0f);
        int aA = (argbA >>> 24) & 0xFF, rA = (argbA >>> 16) & 0xFF, gA = (argbA >>> 8) & 0xFF, bA = argbA & 0xFF;
        int aB = (argbB >>> 24) & 0xFF, rB = (argbB >>> 16) & 0xFF, gB = (argbB >>> 8) & 0xFF, bB = argbB & 0xFF;
        return (((int) (aA + (aB - aA) * k)) << 24) | (((int) (rA + (rB - rA) * k)) << 16)
            | (((int) (gA + (gB - gA) * k)) << 8) | (int) (bA + (bB - bA) * k);
    }

    private static int withAlpha(int argb, int alpha) {
        return ((alpha & 0xFF) << 24) | (argb & 0x00FFFFFF);
    }

    private static int fade(int argb, float factor) {
        int a = Math.round(((argb >>> 24) & 0xFF) * Mth.clamp(factor, 0.0f, 1.0f));
        return ((a & 0xFF) << 24) | (argb & 0x00FFFFFF);
    }
}
