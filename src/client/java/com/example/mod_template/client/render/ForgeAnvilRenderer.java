package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.client.smith.ForgePixels;
import com.example.mod_template.client.smith.AnvilPlan;
import com.example.mod_template.client.smith.ForgeSession;
import com.example.mod_template.client.smith.ForgeShapes;
import com.example.mod_template.client.smith.ForgeVisuals;
import com.example.mod_template.client.smith.SeatSession;
import com.example.mod_template.client.smith.SmithWorldSession;
import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.forge.ForgeAnvilBlock;
import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import com.example.mod_template.unlock.Unlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Draws what lies on the forge anvil, with no words at all:
 * <ul>
 *   <li>the work, a blank of bare metal, lying along the anvil, tip toward the horn, rough where it is not yet beaten
 *       out and glowing with its heat; during the forging game its marks and the tempering line show on the metal;</li>
 *   <li>the laid-out materials arranged neatly along the sides (flanking the hardy hole on the heel pads, on the horn
 *       base, and along the outer edges of the face) so the central working strip stays open for the forging blank,
 *       upgrade base gear, or recipe preview: ingots as the same bevelled 3D bars as the hearth, stacked by count;
 *       raw ores, crystals, gems, scrap, nuggets and chain as matching 3D shapes; fittings as crisp extruded slabs;</li>
 *   <li>while the materials make something, a pale ghost of that piece lying flat along the open centre (or just above
 *       upgrade base gear; reddish while the smith's level is too low); while something is still missing, pale 3D ghosts
 *       completing the matching side stacks or occupying their own side slots;</li>
 *   <li>on a bare blade, pale ghosts of the fittings it still needs on the heel; each fitting put on runs onto the
 *       blade from the grip end in a quick bright flash.</li>
 * </ul>
 */
public class ForgeAnvilRenderer implements BlockEntityRenderer<ForgeAnvilBlockEntity> {

    private static final ResourceLocation WHITE_TEX = ModTemplate.id("textures/misc/white.png");
    private static final int GHOST_OK = 0xBFE6FF;
    private static final int GHOST_LOCKED = 0xFF5A40;

    /** How long a fitting takes to run onto the blade, in seconds. */
    private static final float FIT_SECONDS = 0.7f;

    /** Base ingot bar size on the open anvil face (matches the hearth's 0.42f bar closely). */
    private static final float BAR_SIZE = 0.38f;

    /** What each anvil's bare blade showed last, to see a fitting go on: the pixels shown, the ones before, since when. */
    private static final Map<BlockPos, int[]> FIT_SEEN = new HashMap<>();
    private static final Map<BlockPos, int[]> FIT_FROM = new HashMap<>();
    private static final Map<BlockPos, Float> FIT_SINCE = new HashMap<>();
    /** When the last fitting made an anvil's blade whole: the piece shines for a moment. */
    private static final Map<BlockPos, Float> WHOLE_SINCE = new HashMap<>();
    /** Client-side welding impact feedback: detects each hammer weld blow so laid ingots visibly jolt & flash. */
    private static final Map<BlockPos, Integer> WELD_SEEN = new HashMap<>();
    private static final Map<BlockPos, Float> WELD_SINCE = new HashMap<>();

    /** One material stack (real items plus any matching missing-recipe ghosts completing the same pile). */
    private static final class Pile {
        final ItemStack sample;
        final int realCount;
        int ghostCount;
        @Nullable Item ghostItem;

        Pile(ItemStack sample, int realCount, int ghostCount, @Nullable Item ghostItem) {
            this.sample = sample;
            this.realCount = realCount;
            this.ghostCount = ghostCount;
            this.ghostItem = ghostItem;
        }
    }

    /** A verified safe spot on the anvil top ({@code +Z} toward horn, {@code -X} toward the smith). */
    private record Slot(float x, float z, float scale, float barYaw, boolean compact) { }

    // Left-side clustered layout: materials sit neatly side-by-side starting on the heel (left end) flanking the hardy
    // hole and stepping snugly along the left edges of the main face, keeping the entire central working strip (0, 0.42)
    // open for the forging blank, upgrade base gear, or recipe preview — and never stranding ingots out on the horn.
    // Every coordinate stays strictly inside the model top: heel x in [-0.275, +0.275], z in [-0.344, -0.031];
    // main face x in [-0.3125, +0.3125], z in [-0.031, +0.8125]; hardy hole x in [-0.0625, +0.0625], z in [-0.25, -0.125].
    private static final Slot[] SIDE_SLOTS = {
        new Slot(-0.172f, -0.190f, 0.72f, 0.0f, true),  // heel near-left pad (flanking hardy hole)
        new Slot(0.172f, -0.190f, 0.72f, 0.0f, true),   // heel far-left pad (flanking hardy hole)
        new Slot(-0.205f, 0.055f, 0.72f, 0.0f, true),   // left-face near (snug beside heel near)
        new Slot(0.205f, 0.055f, 0.72f, 0.0f, true),    // left-face far (snug beside heel far)
        new Slot(-0.212f, 0.275f, 0.70f, 0.0f, true),   // mid-left near (snug beside slot 2)
        new Slot(0.212f, 0.275f, 0.70f, 0.0f, true),    // mid-left far (snug beside slot 3)
        new Slot(-0.215f, 0.490f, 0.68f, 0.0f, true),   // mid-face near (overflow)
        new Slot(0.215f, 0.490f, 0.68f, 0.0f, true),    // mid-face far (overflow)
        new Slot(-0.215f, 0.690f, 0.66f, 0.0f, true),   // front-face near (overflow)
        new Slot(0.215f, 0.690f, 0.66f, 0.0f, true)     // front-face far (overflow)
    };

    private static final float[] SLOT_JITTER = {2.0f, -2.0f, -1.8f, 1.8f, 2.2f, -2.2f, -1.5f, 1.5f, 2.0f, -2.0f};

    public ForgeAnvilRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public boolean shouldRenderOffScreen(ForgeAnvilBlockEntity be) {
        return true; // the work reaches over the horn into the next block
    }

    @Override
    public void render(ForgeAnvilBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        Level level = be.getLevel();
        if (!(state.getBlock() instanceof ForgeAnvilBlock) || level == null) {
            return;
        }
        Direction facing = state.getValue(ForgeAnvilBlock.FACING);
        long now = level.getGameTime();
        float time = (now + partial) / 20f;
        float breathe = 0.5f + 0.5f * Mth.sin(time * 2.4f);

        BlockPos pos = be.getBlockPos();
        int backLight = maxLight(light, LevelRenderer.getLightColor(level, pos.above()));
        int frontLight = maxLight(light, LevelRenderer.getLightColor(level, pos.relative(facing).above()));

        // Detect weld-blow increments so laid ingots visibly jolt & emit a warm forge-weld flash on each of the 3 hits.
        int wHits = be.weldHits();
        Integer prevWeld = WELD_SEEN.get(pos);
        if (wHits > 0 && (prevWeld == null || wHits > prevWeld)) {
            WELD_SINCE.put(pos.immutable(), time);
        }
        if (wHits <= 0) {
            WELD_SEEN.remove(pos);
        } else {
            WELD_SEEN.put(pos.immutable(), wHits);
        }
        float weldAge = time - WELD_SINCE.getOrDefault(pos, -99f);
        float weldPulse = (weldAge >= 0f && weldAge < 0.32f) ? Mth.sin((weldAge / 0.32f) * Mth.PI) : 0f;

        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));

        ItemStack work = be.work();
        if (!work.isEmpty()) {
            renderWork(be, work, now, time, partial, pose, buffers, light);
        }

        List<ItemStack> materials = be.materials();
        ForgingRecipe planned = null;
        List<ForgingRecipe.Part> missing = List.of();
        if (work.isEmpty() && !materials.isEmpty()) {
            AnvilPlan plan = AnvilPlan.of(be);
            List<ForgingRecipe> ready = plan.ready();
            if (!ready.isEmpty()) {
                planned = ready.get(Math.floorMod(be.choice(), ready.size()));
            } else {
                ForgingRecipe suggestion = plan.suggestion();
                if (suggestion != null) {
                    missing = ForgingRecipes.missingToForge(suggestion, materials);
                }
            }
        } else if (ForgeWork.isBare(work)) {
            missing = computeMissingFittings(work, materials);
        }

        // Lay a single upgrade base weapon/armour/shield along the centre of the face when the anvil has no work yet.
        int centerIdx = -1;
        ItemStack centerGear = ItemStack.EMPTY;
        Item centerGhostGear = null;
        if (work.isEmpty()) {
            for (int i = 0; i < materials.size(); i++) {
                ItemStack m = materials.get(i);
                if (m.getCount() == 1 && ForgeVisuals.isGear(m)) {
                    centerIdx = i;
                    centerGear = m;
                    break;
                }
            }
        }

        List<Pile> piles = new ArrayList<>();
        for (int i = 0; i < materials.size(); i++) {
            if (i == centerIdx) {
                continue;
            }
            ItemStack m = materials.get(i);
            if (!m.isEmpty()) {
                piles.add(new Pile(m, m.getCount(), 0, null));
            }
        }
        for (ForgingRecipe.Part part : missing) {
            ItemStack pic = part.picture();
            if (pic.isEmpty() || part.count() <= 0) {
                continue;
            }
            int remaining = part.count();
            if (work.isEmpty() && centerGear.isEmpty() && centerGhostGear == null && ForgeVisuals.isGear(pic)) {
                centerGhostGear = pic.getItem();
                remaining--;
            }
            if (remaining <= 0) {
                continue;
            }
            Pile target = null;
            for (Pile p : piles) {
                if (p.realCount > 0 && part.test(p.sample)) {
                    target = p;
                    break;
                }
            }
            if (target != null) {
                target.ghostCount += remaining;
                if (target.ghostItem == null) {
                    target.ghostItem = pic.getItem();
                }
            } else {
                piles.add(new Pile(pic, 0, remaining, pic.getItem()));
            }
        }

        int drawnPiles = Math.min(piles.size(), SIDE_SLOTS.length);
        float ghostAlpha = 0.28f + 0.14f * breathe;
        float centerTopY = ForgeVisuals.ANVIL_TOP;

        // Pass 1: solid base gear & all solid material items first for clean translucency ordering.
        if (!centerGear.isEmpty()) {
            float temp = ForgeMetalLogic.readStackTemperature(centerGear, now);
            int gearLight = ForgePixels.heatLight(frontLight, temp);
            pose.pushPose();
            pose.translate(0, ForgeVisuals.ANVIL_TOP + 0.002f, ForgeVisuals.ANVIL_ALONG);
            ForgeVisuals.drawLying(pose, buffers, centerGear, ForgeVisuals.ANVIL_SIZE, temp, gearLight, time, -1, -1);
            pose.popPose();
            centerTopY = ForgeVisuals.ANVIL_TOP + 0.055f;
        }
        for (int i = 0; i < drawnPiles; i++) {
            Slot slot = SIDE_SLOTS[i];
            int slotLight = slot.z > 0.5f ? frontLight : backLight;
            pose.pushPose();
            // On weld blows 1..2, laid metal subtly draws inward toward the forging center and jolts upward on impact!
            float pull = wHits > 0 ? Math.min(0.24f, wHits * 0.11f) : 0f;
            if (pull > 0f || weldPulse > 0.005f) {
                pose.translate(-slot.x * pull, 0.022f * weldPulse, (ForgeVisuals.ANVIL_ALONG - slot.z) * pull * 0.45f);
            }
            drawPile(piles.get(i), slot, i, now, weldPulse > 0.1f ? LightTexture.FULL_BRIGHT : slotLight,
                ghostAlpha, false, pose, buffers);
            pose.popPose();
        }
        // Expanding orange-gold forge-weld impact ring across the working face on each weld blow
        if (weldPulse > 0.02f) {
            renderWeldShockwave(pose, buffers, weldAge / 0.32f, weldPulse);
        }

        // Pass 2: translucent ghosts (missing base gear, missing materials, then the planned result along the centre).
        if (centerGhostGear != null) {
            pose.pushPose();
            pose.translate(0, ForgeVisuals.ANVIL_TOP + 0.015f + 0.008f * breathe, ForgeVisuals.ANVIL_ALONG);
            ForgeVisuals.drawGhost(pose, buffers, centerGhostGear, ForgeVisuals.ANVIL_SIZE, 0.24f + 0.14f * breathe, GHOST_OK);
            pose.popPose();
        }
        for (int i = 0; i < drawnPiles; i++) {
            Pile p = piles.get(i);
            if (p.ghostCount > 0) {
                Slot slot = SIDE_SLOTS[i];
                int slotLight = slot.z > 0.5f ? frontLight : backLight;
                drawPile(p, slot, i, now, slotLight, ghostAlpha, true, pose, buffers);
            }
        }
        if (planned != null) {
            Minecraft mc = Minecraft.getInstance();
            boolean open = mc.player == null || Unlocks.canForge(mc.player, planned.result());
            float clearY = centerGear.isEmpty()
                ? ForgeVisuals.ANVIL_TOP + 0.020f
                : centerTopY + 0.025f;
            pose.pushPose();
            pose.translate(0, clearY + 0.008f * breathe, ForgeVisuals.ANVIL_ALONG);
            ForgeVisuals.drawGhost(pose, buffers, planned.result(), ForgeVisuals.ANVIL_SIZE, 0.28f + 0.14f * breathe,
                open ? GHOST_OK : GHOST_LOCKED);
            pose.popPose();
        }

        // Pass 3: live diegetic in-world animations for active Oiling (pixel-exact sheen + cloth) & Gem Inlay (hovering gem + closing prongs)
        SmithWorldSession worldGame = SmithWorldSession.at(pos);
        if (worldGame != null) {
            if (worldGame.kind() == CraftGame.OIL && !work.isEmpty()) {
                renderOilingOverlay(pose, buffers, work, worldGame, partial, time, backLight);
            } else if (worldGame.kind() == CraftGame.SET) {
                renderInlayOverlay(pose, buffers, level, worldGame, work.isEmpty(), partial, time, backLight);
            }
        }

        pose.popPose();
    }

    private static void renderWeldShockwave(PoseStack pose, MultiBufferSource buffers, float frac, float pulse) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        float r = 0.10f + 0.32f * Mth.clamp(frac, 0f, 1f);
        float thick = 0.032f;
        float y0 = ForgeVisuals.ANVIL_TOP + 0.004f;
        float y1 = y0 + 0.014f;
        float zc = ForgeVisuals.ANVIL_ALONG;
        float a = 0.62f * pulse;
        SmithWorldRenderer.drawBox(pose, vc, -r, y0, zc - r, r, y1, zc - r + thick, 1.0f, 0.68f, 0.22f, a, LightTexture.FULL_BRIGHT);
        SmithWorldRenderer.drawBox(pose, vc, -r, y0, zc + r - thick, r, y1, zc + r, 1.0f, 0.68f, 0.22f, a, LightTexture.FULL_BRIGHT);
        SmithWorldRenderer.drawBox(pose, vc, -r, y0, zc - r + thick, -r + thick, y1, zc + r - thick, 1.0f, 0.68f, 0.22f, a, LightTexture.FULL_BRIGHT);
        SmithWorldRenderer.drawBox(pose, vc, r - thick, y0, zc - r + thick, r, y1, zc + r - thick, 1.0f, 0.68f, 0.22f, a, LightTexture.FULL_BRIGHT);
    }

    /**
     * Draws pixel-exact wet/golden oil sheen strictly onto the item's own sprite pixels (zero spillover around the
     * silhouette!) plus a compact voxel oiled-linen cloth pad gliding right along the item's pixel centerline!
     */
    private static void renderOilingOverlay(PoseStack pose, MultiBufferSource buffers, ItemStack work,
                                            SmithWorldSession session, float partial, float time, int light) {
        int zones = session.totalZones();
        float[] fills = new float[zones];
        for (int i = 0; i < zones; i++) {
            fills[i] = session.oilZoneFill(i);
        }
        float cursor = session.oilCursor(partial);

        // 1. Pixel-exact glossy oil coat mapped directly over the weapon/armor's opaque pixels
        pose.pushPose();
        pose.translate(0, ForgeVisuals.ANVIL_TOP + 0.002f, ForgeVisuals.ANVIL_ALONG);
        float[] span = ForgeVisuals.drawOilSheen(pose, buffers, work, ForgeVisuals.ANVIL_SIZE, fills, cursor, time, light);
        pose.popPose();

        // 2. Compact 3D Minecraft-styled folded oiled-linen rag tracking the exact pixel centerline
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        boolean rub = SmithWorldSession.isOiling();
        float dip = SmithWorldSession.oilDip(partial);
        float clothZ = ForgeVisuals.ANVIL_ALONG + Mth.lerp(cursor, span[0], span[1]);
        float centerX = span[2];
        float scrubX = rub ? Mth.sin(time * 28.0f) * 0.036f : Mth.sin(time * 3.5f) * 0.010f;
        float scrubZ = rub ? Mth.cos(time * 28.0f) * 0.020f : 0f;
        float clothY = ForgeVisuals.ANVIL_TOP + (rub ? 0.040f : 0.115f) + dip * 0.10f;

        pose.pushPose();
        pose.translate(centerX + scrubX, clothY, clothZ + scrubZ);
        pose.mulPose(Axis.YP.rotationDegrees(rub ? Mth.sin(time * 20.0f) * 14.0f : 6.0f));
        pose.mulPose(Axis.XP.rotationDegrees(rub ? 8.0f : -6.0f - dip * 22.0f));
        // Oil-soaked amber underside of the rag
        SmithWorldRenderer.drawBox(pose, vc, -0.056f, 0.0f, -0.048f, 0.056f, 0.014f, 0.048f,
            0.84f, 0.62f, 0.22f, 0.96f, light);
        // Folded cream linen top layer
        SmithWorldRenderer.drawBox(pose, vc, -0.050f, 0.014f, -0.042f, 0.050f, 0.030f, 0.042f,
            0.93f, 0.88f, 0.74f, 0.98f, light);
        // Crisp corner fold accent
        SmithWorldRenderer.drawBox(pose, vc, -0.018f, 0.030f, -0.026f, 0.044f, 0.038f, 0.032f,
            0.86f, 0.79f, 0.62f, 0.96f, light);
        // Golden splash halo when re-dipping on RMB
        if (dip > 0.05f) {
            float halo = 0.072f + (1.0f - dip) * 0.065f;
            SmithWorldRenderer.drawBox(pose, vc, -halo, 0.008f, -halo, halo, 0.020f, halo,
                1.0f, 0.84f, 0.28f, 0.55f * dip, LightTexture.FULL_BRIGHT);
        }
        pose.popPose();
    }

    /**
     * Draws the real 3D gear piece (if anvil is empty), hovering cut gem dropping notch-by-notch on each locked prong,
     * and 4 closing golden setting brackets directly above the anvil face during Gem Inlay.
     */
    private static void renderInlayOverlay(PoseStack pose, MultiBufferSource buffers, Level level,
                                           SmithWorldSession session, boolean anvilEmpty,
                                           float partial, float time, int light) {
        if (anvilEmpty && !session.inlayGearIcon().isEmpty()) {
            pose.pushPose();
            pose.translate(0, ForgeVisuals.ANVIL_TOP + 0.002f, ForgeVisuals.ANVIL_ALONG);
            ForgeVisuals.drawLying(pose, buffers, session.inlayGearIcon(), ForgeVisuals.ANVIL_SIZE,
                ForgeMetalLogic.AMBIENT_TEMP_C, light, time, -1, -1);
            pose.popPose();
        }
        ItemStack gem = session.inlayGemIcon();
        float tap = SmithWorldSession.inlayTapPulse(partial);
        float drop = session.lockedProngs() * 0.048f;
        float bob = Mth.sin(time * 4.5f) * 0.015f;
        float gemY = ForgeVisuals.ANVIL_TOP + 0.25f - drop + bob - tap * 0.045f;

        if (!gem.isEmpty()) {
            pose.pushPose();
            pose.translate(0, gemY, ForgeVisuals.ANVIL_ALONG);
            pose.mulPose(Axis.YP.rotationDegrees(time * 65.0f));
            float sc = 0.44f + tap * 0.06f;
            pose.scale(sc, sc, sc);
            Minecraft.getInstance().getItemRenderer().renderStatic(gem, ItemDisplayContext.FIXED,
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, level, 0);
            pose.popPose();
        }

        // 4 golden setting prongs converging inward toward the gem as the timing needle approaches center (0.5)
        float sh = session.inlayProgress(partial);
        if (sh >= 0f) {
            VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
            float dist = Mth.clamp(Math.abs(sh - 0.5f) * 2.0f, 0f, 1f);
            float rad = 0.065f + 0.165f * dist;
            boolean inCore = Math.abs(sh - 0.5f) <= session.inlayCoreWidth() * 0.5f;
            boolean inZone = Math.abs(sh - 0.5f) <= session.inlayZoneWidth() * 0.5f;
            int col = inCore ? session.accentColor() : (inZone ? 0xFF7AD878 : 0xFFFFD058);
            float r = ((col >>> 16) & 0xFF) / 255f;
            float g = ((col >>> 8) & 0xFF) / 255f;
            float b = (col & 0xFF) / 255f;
            float py0 = gemY - 0.035f;
            float py1 = gemY + 0.035f;
            float zc = ForgeVisuals.ANVIL_ALONG;
            float t = 0.018f;
            SmithWorldRenderer.drawBox(pose, vc, -rad - t, py0, zc - t, -rad + t, py1, zc + t, r, g, b, 0.90f, LightTexture.FULL_BRIGHT);
            SmithWorldRenderer.drawBox(pose, vc, rad - t, py0, zc - t, rad + t, py1, zc + t, r, g, b, 0.90f, LightTexture.FULL_BRIGHT);
            SmithWorldRenderer.drawBox(pose, vc, -t, py0, zc - rad - t, t, py1, zc - rad + t, r, g, b, 0.90f, LightTexture.FULL_BRIGHT);
            SmithWorldRenderer.drawBox(pose, vc, -t, py0, zc + rad - t, t, py1, zc + rad + t, r, g, b, 0.90f, LightTexture.FULL_BRIGHT);
        }
    }

    private static void renderWork(ForgeAnvilBlockEntity be, ItemStack work, long now, float time, float partial,
                                   PoseStack pose, MultiBufferSource buffers, int light) {
        float temp = ForgeMetalLogic.readStackTemperature(work, now);
        int done = -1;
        ForgePixels.Overlay game = null;
        ForgeSession session = ForgeSession.at(be.getBlockPos());
        float flipP = 0f;
        boolean flipped = ForgeWork.isBlank(work) && !ForgeWork.isBare(work) && !ForgeWork.isFinishing(work) && ForgeWork.flipped(work);
        if (session != null && ForgeWork.isBlank(work)) {
            ForgeWork.Work w = ForgeWork.read(work);
            ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(work);
            done = Math.max(session.done(), w.done());
            temp = session.temp();
            flipP = session.flipProgress(partial);
            flipped = session.flipped();
            if (flipP <= 0f && (profile == null || temp >= ForgeWork.effectiveMinForgeTemp(work, profile) || session.inLegend())) {
                game = session.overlay(partial);
            }
        }
        pose.pushPose();
        pose.translate(0, ForgeVisuals.ANVIL_TOP + 0.002f, ForgeVisuals.ANVIL_ALONG);
        if (flipP > 0f && flipP < 1f) {
            float lift = Mth.sin(flipP * Mth.PI) * 0.16f;
            float ease = flipP * flipP * (3f - 2f * flipP);
            float startDeg = flipped ? 0f : 180f;
            pose.translate(0, lift + 0.023f, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(startDeg + 180f * ease));
            pose.translate(0, -0.023f, 0);
        } else if (flipped) {
            pose.scale(-1f, 1f, 1f);
        }
        ForgeVisuals.Shown shown = ForgeWork.isBare(work) ? ForgeVisuals.shown(work) : null;
        if (shown != null && shown.fit() != null) {
            // a fitting just went on: it runs onto the blade from where the blade showed before
            BlockPos at = be.getBlockPos().immutable();
            int[] now2 = shown.revealed();
            int[] seen = FIT_SEEN.get(at);
            if (seen == null) {
                FIT_FROM.put(at, now2.clone());
                FIT_SINCE.put(at, -99f);
            } else if (seen[0] != now2[0] || seen[1] != now2[1]) {
                FIT_FROM.put(at, new int[] {Math.min(seen[0], now2[0]), Math.min(seen[1], now2[1])});
                FIT_SINCE.put(at, time);
            }
            FIT_SEEN.put(at, now2.clone());
            float progress = Mth.clamp((time - FIT_SINCE.getOrDefault(at, -99f)) / FIT_SECONDS, 0f, 1f);
            ForgeVisuals.drawLying(pose, buffers, work, ForgeVisuals.ANVIL_SIZE, temp, light, time, -1,
                SeatSession.overlayAt(at, partial), -1, null, FIT_FROM.get(at), progress);
        } else {
            if (FIT_SEEN.remove(be.getBlockPos()) != null && (!ForgeWork.isBlank(work) || ForgeWork.isFinishing(work))) {
                WHOLE_SINCE.put(be.getBlockPos().immutable(), time);
            }
            ForgeVisuals.drawLying(pose, buffers, work, ForgeVisuals.ANVIL_SIZE, temp, light, time, -1, game, done);
            // Diegetic 3D stage halos when waiting between cycles (aqua quench pulse vs next flame pulse) or Seal of Legend!
            if (session == null && ForgeWork.isBlank(work)) {
                ForgeWork.Work wk = ForgeWork.read(work);
                if (wk != null) {
                    if (ForgeWork.legendPending(work)) {
                        float pulse = 0.5f + 0.5f * Mth.sin(time * 4.2f);
                        pose.translate(0, 0.008f + 0.008f * pulse, 0);
                        ForgeVisuals.drawGhost(pose, buffers, net.minecraft.core.registries.BuiltInRegistries.ITEM.get(wk.recipe()),
                            ForgeVisuals.ANVIL_SIZE * (1.01f + 0.02f * pulse), 0.24f + 0.22f * pulse, 0xFFD966);
                    } else if (ForgeWork.needsMidQuench(work)) {
                        float pulse = 0.5f + 0.5f * Mth.sin(time * 5.2f);
                        pose.translate(0, 0.006f + 0.009f * pulse, 0);
                        ForgeVisuals.drawGhost(pose, buffers, net.minecraft.core.registries.BuiltInRegistries.ITEM.get(wk.recipe()),
                            ForgeVisuals.ANVIL_SIZE * (1.02f + 0.03f * pulse), 0.22f + 0.24f * pulse, 0x4CE2FF);
                    } else if (!ForgeWork.isForged(work) && !ForgeWork.isFinishing(work) && !ForgeWork.isBare(work)
                        && (ForgeWork.needsReheat(work) || ForgeWork.heatedFlame(work) != ForgeWork.requiredFlame(work))) {
                        float pulse = 0.5f + 0.5f * Mth.sin(time * 3.8f);
                        int flRgb = ForgeWork.requiredFlame(work).primaryRgb();
                        pose.translate(0, 0.005f + 0.006f * pulse, 0);
                        ForgeVisuals.drawGhost(pose, buffers, net.minecraft.core.registries.BuiltInRegistries.ITEM.get(wk.recipe()),
                            ForgeVisuals.ANVIL_SIZE * (1.01f + 0.02f * pulse), 0.16f + 0.16f * pulse, flRgb);
                    }
                }
            }
            Float whole = WHOLE_SINCE.get(be.getBlockPos());
            if (whole != null) {
                float k = (time - whole) / 0.9f;
                if (k >= 1f || k < 0f) {
                    WHOLE_SINCE.remove(be.getBlockPos());
                } else {
                    // the whole piece shines once, a pale light over it that fades away
                    pose.translate(0, 0.004f + 0.02f * k, 0);
                    ForgeVisuals.drawGhost(pose, buffers, ForgeWork.targetItem(work), ForgeVisuals.ANVIL_SIZE * (1f + 0.04f * k),
                        0.55f * (1f - k), 0xFFF4D8);
                }
            }
        }
        pose.popPose();
    }

    private static List<ForgingRecipe.Part> computeMissingFittings(ItemStack work, List<ItemStack> materials) {
        List<ForgingRecipe.Part> missing = new ArrayList<>();
        for (ForgingRecipe.Part p : ForgeWork.missingFittings(work, ForgingRecipes.CLIENT)) {
            int laid = 0;
            for (ItemStack m : materials) {
                if (p.test(m)) {
                    laid += m.getCount();
                }
            }
            if (p.count() > laid) {
                missing.add(new ForgingRecipe.Part(p.ingredient(), p.count() - laid, p.key()));
            }
        }
        return missing;
    }

    /**
     * Draws either the solid ({@code ghostPass == false}) or ghost ({@code ghostPass == true}) members of one pile.
     */
    private static void drawPile(Pile pile, Slot slot, int index, long now, int light, float ghostAlpha,
                                 boolean ghostPass, PoseStack pose, MultiBufferSource buffers) {
        ForgeShapes.Kind kind = ForgeShapes.kindOf(pile.sample);
        int cap = switch (kind) {
            case BAR -> 8;
            case GEM, NUGGET -> 6;
            case RAW_ORE, CHAIN -> 5;
            case CRYSTAL, SCRAP, NONE -> 4;
        };
        int total = Math.min(cap, pile.realCount + pile.ghostCount);
        if (total <= 0) {
            return;
        }
        int shownReal = Math.min(total, pile.realCount);
        int from = ghostPass ? shownReal : 0;
        int to = ghostPass ? total : shownReal;

        float itemSize = itemSizeFor(kind, total, slot);
        float layerH = switch (kind) {
            case BAR -> itemSize * 0.15f * ForgeShapes.barHeightRatio(pile.sample.getItem());
            case NONE -> ForgeVisuals.materialLayerHeight(pile.sample.getItem(), itemSize);
            default -> ForgeShapes.heightOf(kind, itemSize);
        };

        if (from >= to) {
            return;
        }

        boolean diagonal = kind == ForgeShapes.Kind.NONE && ForgeVisuals.isDiagonalItem(pile.sample.getItem());
        ItemStack ghostStack = pile.realCount > 0 ? pile.sample
            : new ItemStack(pile.ghostItem != null ? pile.ghostItem : pile.sample.getItem());
        float temp = ghostPass ? ForgeMetalLogic.AMBIENT_TEMP_C
            : (ForgeWork.requiresWeldHeat(pile.sample) ? ForgeWork.weldTempOf(pile.sample, now)
                : ForgeMetalLogic.readStackTemperature(pile.sample, now));
        int itemLight = ghostPass ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);
        float alpha = ghostPass ? ghostAlpha : 1f;
        float baseYaw = kind == ForgeShapes.Kind.BAR ? slot.barYaw
            : (kind == ForgeShapes.Kind.CHAIN ? (slot.compact ? 0f : 90f)
                : (kind == ForgeShapes.Kind.NONE ? 0f : SLOT_JITTER[index % SLOT_JITTER.length] * 3f));
        float jitter = SLOT_JITTER[index % SLOT_JITTER.length];

        pose.pushPose();
        pose.translate(slot.x, ForgeVisuals.ANVIL_TOP + 0.001f, slot.z);
        if (kind == ForgeShapes.Kind.BAR) {
            pose.mulPose(Axis.YP.rotationDegrees(baseYaw + (total == 1 ? jitter : jitter * 0.4f)));
        } else if (baseYaw != 0f) {
            pose.mulPose(Axis.YP.rotationDegrees(baseYaw));
        }

        float[] off = new float[4]; // {dx, dy, dz, yawDeg}
        for (int k = from; k < to; k++) {
            offsetFor(kind, k, total, itemSize, layerH, diagonal, off);
            pose.pushPose();
            pose.translate(off[0], off[1], off[2]);
            if (off[3] != 0f) {
                pose.mulPose(Axis.YP.rotationDegrees(off[3]));
            }
            ForgeVisuals.drawMaterial(pose, buffers, ghostPass ? ghostStack : pile.sample,
                itemSize, temp, itemLight, alpha, GHOST_OK);
            pose.popPose();
        }
        pose.popPose();
    }

    private static float itemSizeFor(ForgeShapes.Kind kind, int total, Slot slot) {
        return switch (kind) {
            case BAR -> BAR_SIZE * slot.scale;
            case RAW_ORE -> (total == 1 ? 0.41f : 0.30f) * slot.scale;
            case CRYSTAL -> (total == 1 ? 0.39f : 0.28f) * slot.scale;
            case GEM -> (total == 1 ? 0.34f : total <= 3 ? 0.27f : 0.23f) * slot.scale;
            case SCRAP -> (total == 1 ? 0.36f : 0.31f) * slot.scale;
            case NUGGET -> 0.36f * slot.scale;
            case CHAIN -> (total == 1 ? 0.36f : 0.30f) * slot.scale;
            case NONE -> slot.compact ? 0.19f : 0.24f * slot.scale;
        };
    }

    /** Writes {@code {dx, dy, dz, yawDeg}} for member {@code k} of a {@code total}-item pile. */
    private static void offsetFor(ForgeShapes.Kind kind, int k, int total, float s, float layerH,
                                  boolean diagonal, float[] out) {
        out[0] = 0f;
        out[1] = 0f;
        out[2] = 0f;
        out[3] = 0f;
        if (total <= 1 && kind != ForgeShapes.Kind.NONE) {
            return;
        }
        switch (kind) {
            case BAR -> {
                float sx = s * 0.30f * 0.59f;
                float dy = layerH + 0.0005f;
                if (total == 2) {
                    out[0] = k == 0 ? -sx : sx;
                    out[3] = k == 0 ? 2.0f : -2.0f;
                } else if (total == 3) {
                    if (k < 2) {
                        out[0] = k == 0 ? -sx : sx;
                        out[3] = k == 0 ? 2.0f : -2.0f;
                    } else {
                        out[1] = dy; // classic 2-on-bottom, 1-on-top pyramid
                    }
                } else {
                    int layer = k / 2;
                    int inLayer = k & 1;
                    boolean cross = (layer & 1) == 1;
                    boolean soloTop = k == total - 1 && inLayer == 0;
                    float pos = soloTop ? 0f : (inLayer == 0 ? -sx : sx);
                    float jit = soloTop ? 0f : (inLayer == 0 ? 1.5f : -1.5f);
                    out[1] = layer * dy;
                    if (cross) {
                        out[2] = pos;
                        out[3] = 90f + jit;
                    } else {
                        out[0] = pos;
                        out[3] = jit;
                    }
                }
            }
            case RAW_ORE -> {
                if (total == 2) {
                    out[0] = k == 0 ? -0.18f * s : 0.18f * s;
                    out[2] = k == 0 ? 0.05f * s : -0.05f * s;
                    out[3] = k == 0 ? 14f : -26f;
                } else {
                    int base = total <= 3 ? total : total - 1;
                    if (k < base) {
                        float ang = k * ((float) Math.PI * 2f / base) + 0.4f;
                        float rad = (base == 3 ? 0.16f : 0.19f) * s;
                        out[0] = Mth.cos(ang) * rad;
                        out[2] = Mth.sin(ang) * rad;
                        out[3] = k * 53f - 20f;
                    } else {
                        out[1] = 0.145f * s;
                        out[3] = -18f;
                    }
                }
            }
            case CRYSTAL -> {
                float ang = k * ((float) Math.PI * 2f / total) + 0.35f;
                float rad = (total == 2 ? 0.16f : 0.19f) * s;
                out[0] = Mth.cos(ang) * rad;
                out[2] = Mth.sin(ang) * rad;
                out[3] = k * 71f - 30f;
            }
            case GEM -> {
                if (total == 2) {
                    out[0] = k == 0 ? -0.18f * s : 0.18f * s;
                    out[2] = k == 0 ? 0.04f * s : -0.04f * s;
                    out[3] = k == 0 ? 12f : -18f;
                } else if (total == 3) {
                    float ang = k * ((float) Math.PI * 2f / 3f) + 0.5f;
                    out[0] = Mth.cos(ang) * 0.19f * s;
                    out[2] = Mth.sin(ang) * 0.19f * s;
                    out[3] = k * 45f;
                } else {
                    int ring = total - 1;
                    if (k < ring) {
                        float ang = k * ((float) Math.PI * 2f / ring) + 0.3f;
                        float rad = (ring == 3 ? 0.19f : ring == 4 ? 0.22f : 0.24f) * s;
                        out[0] = Mth.cos(ang) * rad;
                        out[2] = Mth.sin(ang) * rad;
                        out[3] = k * 37f;
                    } else {
                        out[1] = 0.165f * s;
                        out[3] = 22f;
                    }
                }
            }
            case NUGGET -> {
                float ang = k * 2.39996f; // golden angle for an organic scatter
                float rad = k == 0 ? 0f : (0.105f + 0.025f * k) * s;
                out[0] = Mth.cos(ang) * rad;
                out[2] = Mth.sin(ang) * rad;
                out[3] = k * 63f;
            }
            case SCRAP -> {
                out[0] = ((k & 1) == 0 ? -0.025f : 0.025f) * s;
                out[1] = k * (0.095f * s);
                out[2] = (k == 2 ? 0.025f : -0.015f) * s;
                out[3] = k * 29f - 14f;
            }
            case CHAIN -> {
                out[0] = ((k & 1) == 0 ? -0.04f : 0.04f) * s;
                out[1] = k * (0.052f * s);
                out[2] = (k - (total - 1) * 0.5f) * 0.02f * s;
                out[3] = (k & 1) == 0 ? 24f + k * 7f : -28f - k * 5f;
            }
            case NONE -> {
                if (total == 1) {
                    return;
                }
                if (diagonal) {
                    // Fan rods/sticks/bones slightly side by side so each shaft is countable.
                    float mid = k - (total - 1) * 0.5f;
                    out[0] = mid * 0.036f;
                    out[1] = k * 0.0025f;
                    out[3] = mid * 7.5f;
                } else {
                    // Stack leather, fur, templates and trophies neatly with subtle hand-laid rotation.
                    out[0] = ((k & 1) == 0 ? -0.007f : 0.007f);
                    out[1] = k * (layerH + 0.0015f);
                    out[2] = ((k % 3) - 1) * 0.005f;
                    out[3] = ((k * 19) % 26) - 13f;
                }
            }
        }
    }

    private static int maxLight(int a, int b) {
        return LightTexture.pack(
            Math.max(LightTexture.block(a), LightTexture.block(b)),
            Math.max(LightTexture.sky(a), LightTexture.sky(b))
        );
    }
}
