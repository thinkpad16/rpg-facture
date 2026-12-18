package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.ore.FissureLayout;
import com.example.mod_template.ore.FissureLayout.SparkSample;
import com.example.mod_template.ore.FissureLayout.SurfacePixel;
import com.example.mod_template.ore.OreFaceBasis;
import com.example.mod_template.ore.RpgOreBlock;
import com.example.mod_template.ore.RpgOreBlockEntity;
import com.example.mod_template.ore.RpgOreBlockEntity.VeinState;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.ore.VeinCluster;
import com.example.mod_template.ore.VeinCluster.SurfaceNode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Renders 3D surface-hugging pixel-art fissures, glowing trails, pulsing 3x3 sparks,
 * and crosshair aim-lock brackets seamlessly across flat edges AND 90° wall-to-floor / ledge bends.
 */
public class RpgOreBlockEntityRenderer implements BlockEntityRenderer<RpgOreBlockEntity> {

    private static final ResourceLocation WHITE_TEX = ModTemplate.id("textures/misc/white.png");
    private static final double RENDER_DISTANCE_SQR = 64.0 * 64.0;

    public RpgOreBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public boolean shouldRenderOffScreen(RpgOreBlockEntity be) {
        if (be.isSingleNode()) {
            return false;
        }
        return be.controlsAnyMultiFaceVein();
    }

    @Override
    public int getViewDistance() {
        return 64;
    }

    @Override
    public void render(
        RpgOreBlockEntity be,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        int packedOverlay
    ) {
        if (be.isSingleNode()) {
            return;
        }
        List<Direction> activeFaces = be.getActiveFaces();
        if (activeFaces.isEmpty()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        RpgOreTier tier = be.getTier();
        BlockPos ctrlPos = be.getBlockPos();
        float animTime = be.getClientAnimTicks() + partialTick;

        for (Direction ctrlFace : activeFaces) {
            if (!be.isControllerForFace(ctrlFace)) {
                continue;
            }

            FissureLayout layout = be.getLayoutForFace(ctrlFace);
            VeinState vs = be.getStateIfPresent(ctrlFace);
            SparkSample spark = be.getSparkForControllerFace(ctrlFace, partialTick);

            if (mc.cameraEntity != null) {
                Vec3 sparkWorld = spark.worldPos(be.getFissurePlaneHeight());
                if (mc.cameraEntity.distanceToSqr(sparkWorld) > RENDER_DISTANCE_SQR) {
                    continue;
                }
            }

            renderVein(be, tier, ctrlPos, ctrlFace, layout, vs, spark, animTime, partialTick, poseStack, bufferSource, packedLight);
        }
    }

    private void renderVein(
        RpgOreBlockEntity be,
        RpgOreTier tier,
        BlockPos ctrlPos,
        Direction ctrlFace,
        FissureLayout layout,
        VeinState vs,
        SparkSample spark,
        float animTime,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight
    ) {
        boolean onCooldown = (vs != null && vs.isOnCooldown())
            || (be.isRegenerating() && be.getBlockState().getValue(RpgOreBlock.DEPLETED));
        boolean isActive = !onCooldown && vs != null && vs.active;
        boolean legend = isActive && vs.legendPending;
        int activeBranch = vs != null ? vs.currentBranch : 0;
        float interpCursor = vs != null ? vs.interpolatedCursor(partialTick) : 0.0f;
        int flashTicks = vs != null ? vs.flashTicks : 0;
        int missFlashTicks = vs != null ? vs.missFlashTicks : 0;
        int misses = vs != null ? vs.misses : 0;

        poseStack.pushPose();
        PoseStack.Pose pose = poseStack.last();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        double bleedH = 0.05 / 16.0;
        double crackH = be.getFissurePlaneHeight();
        double lipH = crackH - 0.001;
        double trailH = crackH + 0.003;
        double haloH = crackH + 0.006;
        double sparkH = crackH + 0.009;
        double reticleH = crackH + 0.014;

        // ---------------------------------------------------------------------
        // Layer 0: Neighbor stone already shows directly behind transparent-backed ore flecks
        // ---------------------------------------------------------------------
        Level level = be.getLevel();

        // ---------------------------------------------------------------------
        // Layer 1: Crisp carved rock fissure + subtle idle mineral pulse near spark
        // ---------------------------------------------------------------------
        float missRatio = missFlashTicks > 0 ? Math.min(1.0f, missFlashTicks / 9.0f) : 0.0f;
        int crackColor = misses >= 3 ? 0xF52A1114 : 0xF809090E;
        int crackLight = packedLight;
        if (missRatio > 0.0f) {
            crackColor = lerpColor(crackColor, 0xFFE52525, missRatio * 0.85f);
            crackLight = LightTexture.FULL_BRIGHT;
        }
        int rimShadow = 0x550C0C12;
        float idlePulse = 0.45f + 0.35f * Mth.sin(animTime * 0.14f);
        Vec3 sparkWorldRef = spark.worldPos(crackH);

        List<FissureLayout.Branch> branches = layout.branches();
        for (FissureLayout.Branch branch : branches) {
            List<SurfacePixel> pixels = branch.pixels();
            for (int i = 0; i < pixels.size(); i++) {
                SurfacePixel px = pixels.get(i);
                OreFaceBasis basis = OreFaceBasis.of(px.facing());
                float ox = px.pos().getX() - ctrlPos.getX();
                float oy = px.pos().getY() - ctrlPos.getY();
                float oz = px.pos().getZ() - ctrlPos.getZ();

                // Crisp pixel-tight carved edge + watertight 90° outside/inside miter bounds
                float[] lipBounds = miterPixelBounds(pixels, i, basis, lipH, 0.08f);
                float[] coreBounds = miterPixelBounds(pixels, i, basis, crackH, 0.0f);

                drawQuad(vc, pose, basis, ox, oy, oz,
                    lipBounds[0], lipBounds[1], lipBounds[2], lipBounds[3],
                    lipH, rimShadow, packedLight);

                // Subtle idle tier-colored inner vein glow on pixels right next to the pulsing spark.
                // During cooldown, ALWAYS keep the crisp carved black rock fissure 100% visible!
                int pxColor = crackColor;
                int pxLight = crackLight;
                if (!onCooldown && !isActive && missRatio <= 0.0f) {
                    double dPx = px.worldCenter(crackH).distanceTo(sparkWorldRef) * 16.0;
                    if (dPx <= 3.5) {
                        float glowT = (float) (1.0 - dPx / 3.5) * 0.48f * idlePulse;
                        pxColor = lerpColor(crackColor, tier.trailTailColor(), glowT);
                        pxLight = LightTexture.FULL_BRIGHT;
                    }
                }
                drawQuad(vc, pose, basis, ox, oy, oz,
                    coreBounds[0], coreBounds[1], coreBounds[2], coreBounds[3],
                    crackH, pxColor, pxLight);
            }
        }

        // ---------------------------------------------------------------------
        // Layer 1B: Sleek fullbright recharge filament inside the black fissure while on cooldown
        // ---------------------------------------------------------------------
        if (onCooldown) {
            float prog = vs != null ? vs.rechargeProgress() : 0.0f;
            int totalPixels = 0;
            for (FissureLayout.Branch br : branches) {
                totalPixels += br.pixels().size();
            }
            int litPixels = Math.round(totalPixels * prog);
            float pulseCd = 0.72f + 0.28f * Mth.sin(animTime * 0.12f);
            int rechargeCol = withAlpha(
                lerpColor(tier.trailTailColor(), tier.trailMidColor(), 0.65f + 0.25f * pulseCd),
                (int) (195 + 45 * pulseCd)
            );
            int drawn = 0;
            for (FissureLayout.Branch br : branches) {
                List<SurfacePixel> pixels = br.pixels();
                for (int i = 0; i < pixels.size() && drawn < litPixels; i++, drawn++) {
                    SurfacePixel px = pixels.get(i);
                    OreFaceBasis basis = OreFaceBasis.of(px.facing());
                    float ox = px.pos().getX() - ctrlPos.getX();
                    float oy = px.pos().getY() - ctrlPos.getY();
                    float oz = px.pos().getZ() - ctrlPos.getZ();
                    float[] filBounds = miterPixelBounds(pixels, i, basis, trailH, 0.0f);
                    drawQuad(vc, pose, basis, ox, oy, oz,
                        filBounds[0], filBounds[1], filBounds[2], filBounds[3],
                        trailH, rechargeCol, LightTexture.FULL_BRIGHT);
                }
            }
            poseStack.popPose();
            return;
        }

        // ---------------------------------------------------------------------
        // Layer 2: Glowing heated/crystalline trail behind the spark (fullbright)
        // ---------------------------------------------------------------------
        if (isActive) {
            float flashBoost = flashTicks > 0 ? Math.min(1.0f, flashTicks / 6.0f) * 0.55f : 0.0f;

            for (int b = 0; b <= Math.min(activeBranch, branches.size() - 1); b++) {
                List<SurfacePixel> pixels = branches.get(b).pixels();
                int litLimit = (b < activeBranch)
                    ? pixels.size() - 1
                    : Math.min(pixels.size() - 1, (int) Math.floor(interpCursor));

                for (int i = 0; i <= litLimit; i++) {
                    SurfacePixel px = pixels.get(i);
                    int color;
                    if (legend) {
                        float t = pixels.size() <= 1 ? 1.0f : (float) i / (float) (pixels.size() - 1);
                        color = lerpColor(0xFFFFA014, 0xFFFFF4A8, 0.35f + 0.65f * t);
                    } else if (b < activeBranch) {
                        float t = pixels.size() <= 1 ? 1.0f : (float) i / (float) (pixels.size() - 1);
                        color = lerpColor(tier.trailTailColor(), tier.trailMidColor(), t * 0.65f);
                    } else {
                        float distFromHead = Math.max(0.0f, interpCursor - i);
                        if (distFromHead <= 2.0f) {
                            color = lerpColor(tier.trailMidColor(), tier.trailHeadColor(), 1.0f - (distFromHead / 2.0f));
                        } else if (distFromHead <= 5.5f) {
                            color = lerpColor(tier.trailTailColor(), tier.trailMidColor(), 1.0f - ((distFromHead - 2.0f) / 3.5f));
                        } else {
                            color = tier.trailTailColor();
                        }
                    }
                    if (missRatio > 0.0f) {
                        color = lerpColor(color, 0xFFFF2424, missRatio * 0.7f);
                    } else if (flashBoost > 0.0f) {
                        color = lerpColor(color, 0xFFFFFFFF, flashBoost * 0.6f);
                    }

                    OreFaceBasis basis = OreFaceBasis.of(px.facing());
                    float ox = px.pos().getX() - ctrlPos.getX();
                    float oy = px.pos().getY() - ctrlPos.getY();
                    float oz = px.pos().getZ() - ctrlPos.getZ();

                    float[] glowBounds = miterPixelBounds(pixels, i, basis, trailH - 0.0005, 0.14f);
                    float[] trailBounds = miterPixelBounds(pixels, i, basis, trailH, 0.0f);

                    drawQuad(vc, pose, basis, ox, oy, oz,
                        glowBounds[0], glowBounds[1], glowBounds[2], glowBounds[3],
                        trailH - 0.0005, withAlpha(color, 72), LightTexture.FULL_BRIGHT);
                    drawQuad(vc, pose, basis, ox, oy, oz,
                        trailBounds[0], trailBounds[1], trailBounds[2], trailBounds[3],
                        trailH, color, LightTexture.FULL_BRIGHT);
                }
            }
        }

        // ---------------------------------------------------------------------
        // Layer 3: Iconic pulsing 3x3 Weak-Spot Spark on spark's own 3D face
        // Allows smooth overhang across coplanar neighbor block seams (zero squishing/popping!),
        // while still clamping cleanly at outer rock edges and 90° bends.
        // ---------------------------------------------------------------------
        OreFaceBasis spBasis = OreFaceBasis.of(spark.facing());
        float sox = spark.pos().getX() - ctrlPos.getX();
        float soy = spark.pos().getY() - ctrlPos.getY();
        float soz = spark.pos().getZ() - ctrlPos.getZ();

        boolean regen = be.isRegenerating();
        float minU = (level != null && VeinCluster.hasOreFace(level, spark.pos().relative(spBasis.dirNegU()), tier, regen, spark.facing())) ? -4.0f : 0.02f;
        float maxU = (level != null && VeinCluster.hasOreFace(level, spark.pos().relative(spBasis.dirPosU()), tier, regen, spark.facing())) ? 20.0f : 15.98f;
        float minV = (level != null && VeinCluster.hasOreFace(level, spark.pos().relative(spBasis.dirNegV()), tier, regen, spark.facing())) ? -4.0f : 0.02f;
        float maxV = (level != null && VeinCluster.hasOreFace(level, spark.pos().relative(spBasis.dirPosV()), tier, regen, spark.facing())) ? 20.0f : 15.98f;

        float pulse = 0.5f + 0.5f * Mth.sin(animTime * (legend ? 0.52f : isActive ? 0.34f : 0.16f));
        float su = spark.u();
        float sv = spark.v();
        float cell = (legend ? 0.96f : 0.88f) + pulse * (legend ? 0.16f : 0.10f) + (flashTicks > 0 ? 0.14f : 0.0f);

        float haloHalf = cell * (legend ? 2.25f : 1.90f);
        int haloColor = withAlpha(
            missRatio > 0.0f ? 0xFFDC2626 : legend ? 0xFFFFD83A : tier.sparkEdgeColor(),
            (int) ((legend ? 95 : 65) + pulse * (legend ? 65 : 45))
        );
        drawQuad(vc, pose, spBasis, sox, soy, soz,
            Mth.clamp(su - haloHalf, minU, maxU), Mth.clamp(sv - haloHalf, minV, maxV),
            Mth.clamp(su + haloHalf, minU, maxU), Mth.clamp(sv + haloHalf, minV, maxV),
            haloH, haloColor, LightTexture.FULL_BRIGHT);

        int baseCore = legend ? 0xFFFFFFFF : tier.sparkCoreColor();
        int baseHead = legend ? 0xFFFFE866 : tier.trailHeadColor();
        int baseEdge = legend ? 0xFFFF9814 : tier.sparkEdgeColor();

        int coreCol = missRatio > 0.0f
            ? lerpColor(baseCore, 0xFFFF3333, missRatio)
            : (flashTicks > 0 ? 0xFFFFFFFF : baseCore);
        int crossCol = missRatio > 0.0f
            ? lerpColor(baseHead, 0xFFDC2626, missRatio)
            : lerpColor(baseHead, baseCore, pulse * 0.35f);
        int cornerCol = withAlpha(
            missRatio > 0.0f ? 0xFF991B1B : baseEdge,
            (int) (200 + pulse * 50)
        );

        for (int du = -1; du <= 1; du++) {
            for (int dv = -1; dv <= 1; dv++) {
                int col = (du == 0 && dv == 0) ? coreCol : ((du == 0 || dv == 0) ? crossCol : cornerCol);
                float cx = su + du * cell;
                float cy = sv + dv * cell;
                float half = cell * 0.5f;
                drawQuad(vc, pose, spBasis, sox, soy, soz,
                    Mth.clamp(cx - half, minU, maxU), Mth.clamp(cy - half, minV, maxV),
                    Mth.clamp(cx + half, minU, maxU), Mth.clamp(cy + half, minV, maxV),
                    sparkH + (du == 0 && dv == 0 ? 0.002 : 0.0),
                    col, LightTexture.FULL_BRIGHT);
            }
        }

        // ---------------------------------------------------------------------
        // Layer 4: Crosshair aim-lock brackets matching exact 3D strike check
        // ---------------------------------------------------------------------
        boolean surgeInFlight = vs != null && vs.active && vs.surging && Math.abs(vs.surgeTargetPos - vs.cursorPos) > 1.75f;
        LocalPlayer player = Minecraft.getInstance().player;
        if (!surgeInFlight && player != null && player.getMainHandItem().is(ItemTags.PICKAXES)) {
            float[] aim = spBasis.raycastPlaneUnbounded(
                spark.pos(),
                player.getEyePosition(partialTick),
                player.getViewVector(partialTick),
                8.5
            );
            if (aim != null) {
                float dist = (float) Math.hypot(aim[0] - su, aim[1] - sv);
                boolean multi = be.getClusterForFace(ctrlFace) != null && be.getClusterForFace(ctrlFace).isMultiFace();
                int pickLvl = RpgOreBlockEntity.getPickaxeLevel(player.getMainHandItem());
                int senseRank = com.example.mod_template.client.profession.ProfessionProgress.learnedRank(
                    com.example.mod_template.profession.Profession.MINER, "miners_sense");
                int focusLvl = com.example.mod_template.alchemy.ProfessionEffects.level(player,
                    com.example.mod_template.alchemy.ProfessionEffects.MINERS_FOCUS);
                double baseR = tier.hitRadiusPixels()
                    + (pickLvl > tier.requiredPickaxeLevel() ? 0.25 : 0.0)
                    + (multi ? 0.25 : 0.0);
                float hitRadius = (float) (baseR * (1.0 + 0.05 * senseRank + 0.12 * focusLvl) * (legend ? 0.88 : 1.0));
                if (dist <= hitRadius) {
                    boolean inPerfect = dist <= tier.perfectRadiusPixels();
                    int bracketColor = legend ? 0xFFFFEA54 : (inPerfect ? 0xFFFFF59D : 0xDDFFFFFF);
                    float spread = inPerfect ? 1.50f : 1.80f;
                    drawCornerBrackets(vc, pose, spBasis, sox, soy, soz, su, sv, spread, 0.55f,
                        minU, maxU, minV, maxV, reticleH, bracketColor);
                }
            }
        }

        poseStack.popPose();
    }

    /**
     * Extends organic 1-3px Minecraft-pixel rocky mineral tendrils across outer vein borders onto
     * adjacent FLAT solid stone blocks so veins blend naturally across block boundaries without
     * ever floating off cliff ledges or clipping into perpendicular walls.
     */
    private static void renderEdgeBleedTendrils(
        VertexConsumer vc,
        PoseStack.Pose pose,
        Level level,
        BlockPos ctrlPos,
        RpgOreTier tier,
        VeinCluster cluster,
        double h
    ) {
        int rockDark = crustColorForTier(tier, false);
        int rockMid = crustColorForTier(tier, true);
        int mineralFleck = withAlpha(tier.trailTailColor(), 175);

        for (SurfaceNode node : cluster.nodes()) {
            BlockPos pos = node.pos();
            Direction facing = node.facing();
            OreFaceBasis basis = OreFaceBasis.of(facing);
            float ox = pos.getX() - ctrlPos.getX();
            float oy = pos.getY() - ctrlPos.getY();
            float oz = pos.getZ() - ctrlPos.getZ();

            Direction[] edges = new Direction[] {
                basis.dirPosU(), basis.dirNegU(), basis.dirPosV(), basis.dirNegV()
            };

            for (int e = 0; e < 4; e++) {
                Direction edgeDir = edges[e];
                BlockPos nbAir = pos.relative(edgeDir);
                // Only bleed onto plain empty air backed by a sturdy flat continuation of rock
                if (!level.getBlockState(nbAir).isAir()) {
                    continue;
                }
                BlockPos nbSupport = nbAir.relative(facing.getOpposite());
                if (!level.getBlockState(nbSupport).isFaceSturdy(level, nbSupport, facing)) {
                    continue;
                }

                int nbLight = LevelRenderer.getLightColor(level, nbAir);
                long hash = pos.asLong() * 31L + facing.ordinal() * 131L + e * 997L;
                hash ^= (hash >>> 33);
                hash *= 0xff51afd7ed558ccdL;
                hash ^= (hash >>> 33);

                // Tier-matched mineral bleed tendrils growing cleanly onto flat neighbor stone (never floating off ledges!)
                switch (tier) {
                    case SUNBRASS -> {
                        // Blocky crisp 1px rectangular masonry shoulder tabs along [6..9]
                        for (int along = 6; along <= 9; along++) {
                            int col = ((along & 1) == 0) ? rockDark : rockMid;
                            drawBleedPixel(vc, pose, basis, ox, oy, oz, e, along, 0, h, col, nbLight);
                        }
                    }
                    case GLACITE -> {
                        // Sparse long razor-thin 2-3px icicle needles shooting out onto adjacent stone
                        int[] spots = new int[] { 6 + Math.floorMod(hash, 2), 9 - Math.floorMod(hash >>> 3, 2) };
                        for (int k = 0; k < spots.length; k++) {
                            int along = spots[k];
                            int depth = 2 + Math.floorMod(hash >>> (k * 4 + 6), 2); // 2..3 px sharp spikes
                            for (int step = 0; step < depth; step++) {
                                int col = (step == depth - 1) ? mineralFleck : rockMid;
                                drawBleedPixel(vc, pose, basis, ox, oy, oz, e, along, step, h, col, nbLight);
                            }
                        }
                    }
                    case VERDANTITE -> {
                        // Broad soft rounded mossy pads (1-2px wide organic fringe across [5..10])
                        for (int along = 5; along <= 10; along++) {
                            int depth = (along >= 6 && along <= 9)
                                ? 1 + Math.floorMod(hash >>> ((along - 5) * 3), 2)
                                : (Math.floorMod(hash >>> (along * 2), 2));
                            for (int step = 0; step < depth; step++) {
                                int col = (step == depth - 1 && along == 7) ? mineralFleck
                                    : (((along + step) & 1) == 0 ? rockDark : rockMid);
                                drawBleedPixel(vc, pose, basis, ox, oy, oz, e, along, step, h, col, nbLight);
                            }
                        }
                    }
                    case ASTRALITE -> {
                        // Symmetrical twin geometric arcane rune prongs at lanes {6, 9}
                        for (int along : new int[] { 6, 9 }) {
                            drawBleedPixel(vc, pose, basis, ox, oy, oz, e, along, 0, h, rockDark, nbLight);
                            drawBleedPixel(vc, pose, basis, ox, oy, oz, e, along, 1, h, mineralFleck, nbLight);
                        }
                    }
                    case DRACONITE -> {
                        // Fierce asymmetric 1-3px jagged volcanic claw fangs with ember tips
                        int startSpan = 4 + Math.floorMod(hash, 2);
                        for (int k = 0; k < 4; k++) {
                            int along = startSpan + k * 2 + Math.floorMod(hash >>> (k * 3 + 4), 2);
                            if (along > 11) {
                                continue;
                            }
                            int depth = 1 + Math.floorMod(hash >>> (k * 5 + 8), 3);
                            for (int step = 0; step < depth; step++) {
                                int col = (step == depth - 1 && (k == 1 || k == 2)) ? mineralFleck
                                    : (((along + step) & 1) == 0 ? rockDark : rockMid);
                                drawBleedPixel(vc, pose, basis, ox, oy, oz, e, along, step, h, col, nbLight);
                            }
                        }
                    }
                }
            }
        }
    }

    private static void drawBleedPixel(
        VertexConsumer vc,
        PoseStack.Pose pose,
        OreFaceBasis basis,
        float ox, float oy, float oz,
        int edgeIdx, int along, int step,
        double h, int col, int nbLight
    ) {
        float u0, v0, u1, v1;
        if (edgeIdx == 0) { // +U (past 16)
            u0 = 16.0f + step; u1 = u0 + 1.0f; v0 = along; v1 = along + 1.0f;
        } else if (edgeIdx == 1) { // -U (before 0)
            u1 = -step; u0 = u1 - 1.0f; v0 = along; v1 = along + 1.0f;
        } else if (edgeIdx == 2) { // +V (past 16)
            v0 = 16.0f + step; v1 = v0 + 1.0f; u0 = along; u1 = along + 1.0f;
        } else { // -V (before 0)
            v1 = -step; v0 = v1 - 1.0f; u0 = along; u1 = along + 1.0f;
        }
        drawQuad(vc, pose, basis, ox, oy, oz, u0, v0, u1, v1, h, col, nbLight);
    }

    private static int crustColorForTier(RpgOreTier tier, boolean mid) {
        return switch (tier) {
            case SUNBRASS -> mid ? 0x38666460 : 0x524E4C49;
            case GLACITE -> mid ? 0x3860666B : 0x52484E53;
            case VERDANTITE -> mid ? 0x38606662 : 0x52484F4B;
            case ASTRALITE -> mid ? 0x38646269 : 0x524B4950;
            case DRACONITE -> mid ? 0x38686264 : 0x52504A4C;
        };
    }

    /**
     * Computes exact quad bounds [u0, v0, u1, v1] for pixel {@code index}, extending cleanly
     * across 90° outside corners (+h*16 miter) so perpendicular crack/trail planes intersect
     * along a watertight edge with zero gap, and trimming 90° inside corners cleanly at +h*16.
     */
    private static float[] miterPixelBounds(
        List<SurfacePixel> pixels,
        int index,
        OreFaceBasis basis,
        double hBlocks,
        float pad
    ) {
        SurfacePixel px = pixels.get(index);
        float u0 = px.u() - pad;
        float v0 = px.v() - pad;
        float u1 = px.u() + 1.0f + pad;
        float v1 = px.v() + 1.0f + pad;
        float hPx = (float) (hBlocks * 16.0);

        for (int delta : new int[] { -1, 1 }) {
            int nbIdx = index + delta;
            if (nbIdx < 0 || nbIdx >= pixels.size()) {
                continue;
            }
            SurfacePixel nb = pixels.get(nbIdx);
            if (nb.facing() == px.facing()) {
                continue;
            }
            if (!nb.pos().equals(px.pos())) {
                // 90° OUTSIDE rock corner wrap: extend by +hPx past the border so both planes form a crisp miter!
                Direction edge = nb.facing();
                float ext = hPx + 0.04f;
                if (edge == basis.dirPosU() && px.u() == 15) u1 = Math.max(u1, 16.0f + ext);
                else if (edge == basis.dirNegU() && px.u() == 0) u0 = Math.min(u0, -ext);
                else if (edge == basis.dirPosV() && px.v() == 15) v1 = Math.max(v1, 16.0f + ext);
                else if (edge == basis.dirNegV() && px.v() == 0) v0 = Math.min(v0, -ext);
            } else {
                // 90° INSIDE crease (same block): trim cleanly at the inside miter plane hPx
                Direction edge = nb.facing().getOpposite();
                if (edge == basis.dirPosU() && px.u() == 15) u1 = Math.min(u1, 16.0f - hPx);
                else if (edge == basis.dirNegU() && px.u() == 0) u0 = Math.max(u0, hPx);
                else if (edge == basis.dirPosV() && px.v() == 15) v1 = Math.min(v1, 16.0f - hPx);
                else if (edge == basis.dirNegV() && px.v() == 0) v0 = Math.max(v0, hPx);
            }
        }
        return new float[] { u0, v0, u1, v1 };
    }

    private static void drawCornerBrackets(
        VertexConsumer vc,
        PoseStack.Pose pose,
        OreFaceBasis basis,
        float ox, float oy, float oz,
        float cu, float cv,
        float spread, float size,
        float minU, float maxU, float minV, float maxV,
        double h, int argb
    ) {
        drawQuad(vc, pose, basis, ox, oy, oz, Mth.clamp(cu - spread - size, minU, maxU), Mth.clamp(cv - spread - size, minV, maxV), Mth.clamp(cu - spread, minU, maxU), Mth.clamp(cv - spread, minV, maxV), h, argb, LightTexture.FULL_BRIGHT);
        drawQuad(vc, pose, basis, ox, oy, oz, Mth.clamp(cu + spread, minU, maxU), Mth.clamp(cv - spread - size, minV, maxV), Mth.clamp(cu + spread + size, minU, maxU), Mth.clamp(cv - spread, minV, maxV), h, argb, LightTexture.FULL_BRIGHT);
        drawQuad(vc, pose, basis, ox, oy, oz, Mth.clamp(cu - spread - size, minU, maxU), Mth.clamp(cv + spread, minV, maxV), Mth.clamp(cu - spread, minU, maxU), Mth.clamp(cv + spread + size, minV, maxV), h, argb, LightTexture.FULL_BRIGHT);
        drawQuad(vc, pose, basis, ox, oy, oz, Mth.clamp(cu + spread, minU, maxU), Mth.clamp(cv + spread, minV, maxV), Mth.clamp(cu + spread + size, minU, maxU), Mth.clamp(cv + spread + size, minV, maxV), h, argb, LightTexture.FULL_BRIGHT);
    }

    private static void drawQuad(
        VertexConsumer vc,
        PoseStack.Pose pose,
        OreFaceBasis basis,
        float ox, float oy, float oz,
        float u0, float v0, float u1, float v1,
        double h, int argb, int light
    ) {
        if (u1 <= u0 || v1 <= v0) {
            return;
        }
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        Vec3 p00 = basis.toLocal(u0, v0, h);
        Vec3 p01 = basis.toLocal(u0, v1, h);
        Vec3 p11 = basis.toLocal(u1, v1, h);
        Vec3 p10 = basis.toLocal(u1, v0, h);

        float nx = (float) basis.normalN().x;
        float ny = (float) basis.normalN().y;
        float nz = (float) basis.normalN().z;

        vc.addVertex(pose, (float) p00.x + ox, (float) p00.y + oy, (float) p00.z + oz)
            .setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, (float) p01.x + ox, (float) p01.y + oy, (float) p01.z + oz)
            .setColor(r, g, b, a).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, (float) p11.x + ox, (float) p11.y + oy, (float) p11.z + oz)
            .setColor(r, g, b, a).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, (float) p10.x + ox, (float) p10.y + oy, (float) p10.z + oz)
            .setColor(r, g, b, a).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

    private static int lerpColor(int argbA, int argbB, float t) {
        float k = Mth.clamp(t, 0.0f, 1.0f);
        int aA = (argbA >>> 24) & 0xFF, rA = (argbA >>> 16) & 0xFF, gA = (argbA >>> 8) & 0xFF, bA = argbA & 0xFF;
        int aB = (argbB >>> 24) & 0xFF, rB = (argbB >>> 16) & 0xFF, gB = (argbB >>> 8) & 0xFF, bB = argbB & 0xFF;
        int a = (int) (aA + (aB - aA) * k);
        int r = (int) (rA + (rB - rA) * k);
        int g = (int) (gA + (gB - gA) * k);
        int b = (int) (bA + (bB - bA) * k);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int withAlpha(int argb, int alpha) {
        return ((alpha & 0xFF) << 24) | (argb & 0x00FFFFFF);
    }
}
