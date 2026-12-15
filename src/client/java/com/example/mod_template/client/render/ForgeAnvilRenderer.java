package com.example.mod_template.client.render;

import com.example.mod_template.client.smith.ForgePixels;
import com.example.mod_template.client.smith.ForgeSession;
import com.example.mod_template.client.smith.ForgeVisuals;
import com.example.mod_template.forge.ForgeAnvilBlock;
import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import com.example.mod_template.unlock.Unlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Draws what lies on the forge anvil, with no words at all:
 * <ul>
 *   <li>the work, a blank of bare metal, lying along the anvil, tip toward the horn, rough where it is not yet beaten
 *       out and glowing with its heat; during the forging game its marks and the tempering line show on the metal;</li>
 *   <li>the laid-out materials on the heel;</li>
 *   <li>while the materials make something, a pale ghost of that piece where it will lie (reddish while the smith's
 *       level is too low); while something is still missing, pale ghosts of the missing materials beside the rest;</li>
 *   <li>on a bare blade, pale ghosts of the fittings it still needs on the heel; each fitting put on runs onto the
 *       blade from the grip end in a quick bright flash.</li>
 * </ul>
 */
public class ForgeAnvilRenderer implements BlockEntityRenderer<ForgeAnvilBlockEntity> {

    private static final int GHOST_OK = 0xBFE6FF;
    private static final int GHOST_LOCKED = 0xFF5A40;

    /** How long a fitting takes to run onto the blade, in seconds. */
    private static final float FIT_SECONDS = 0.7f;

    /** What each anvil's bare blade showed last, to see a fitting go on: the pixels shown, the ones before, since when. */
    private static final java.util.Map<net.minecraft.core.BlockPos, int[]> FIT_SEEN = new java.util.HashMap<>();
    private static final java.util.Map<net.minecraft.core.BlockPos, int[]> FIT_FROM = new java.util.HashMap<>();
    private static final java.util.Map<net.minecraft.core.BlockPos, Float> FIT_SINCE = new java.util.HashMap<>();
    /** When the last fitting made an anvil's blade whole: the piece shines for a moment. */
    private static final java.util.Map<net.minecraft.core.BlockPos, Float> WHOLE_SINCE = new java.util.HashMap<>();

    public ForgeAnvilRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public boolean shouldRenderOffScreen(ForgeAnvilBlockEntity be) {
        return true; // the work reaches over the horn into the next block
    }

    @Override
    public void render(ForgeAnvilBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof ForgeAnvilBlock) || be.getLevel() == null) {
            return;
        }
        Direction facing = state.getValue(ForgeAnvilBlock.FACING);
        long now = be.getLevel().getGameTime();
        float time = (now + partial) / 20f;

        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));

        ItemStack work = be.work();
        if (!work.isEmpty()) {
            float temp = ForgeMetalLogic.readStackTemperature(work, now);
            int done = -1;
            ForgePixels.Overlay game = null;
            ForgeSession session = ForgeSession.at(be.getBlockPos());
            if (session != null && ForgeWork.isBlank(work)) {
                ForgeWork.Work w = ForgeWork.read(work);
                ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(work);
                done = Math.max(session.done(), w.done());
                if (profile == null || temp >= profile.minForgeTempC() || session.inLegend()) {
                    game = session.overlay(partial);
                }
            }
            pose.pushPose();
            pose.translate(0, ForgeVisuals.ANVIL_TOP + 0.002f, ForgeVisuals.ANVIL_ALONG);
            ForgeVisuals.Shown shown = ForgeWork.isBare(work) ? ForgeVisuals.shown(work) : null;
            if (shown != null && shown.fit() != null) {
                // a fitting just went on: it runs onto the blade from where the blade showed before
                net.minecraft.core.BlockPos at = be.getBlockPos().immutable();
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
                    com.example.mod_template.client.smith.SeatSession.overlayAt(at, partial), -1, null, FIT_FROM.get(at), progress);
            } else {
                if (FIT_SEEN.remove(be.getBlockPos()) != null && !ForgeWork.isBlank(work)) {
                    WHOLE_SINCE.put(be.getBlockPos().immutable(), time);
                }
                ForgeVisuals.drawLying(pose, buffers, work, ForgeVisuals.ANVIL_SIZE, temp, light, time, -1, game, done);
                Float whole = WHOLE_SINCE.get(be.getBlockPos());
                if (whole != null) {
                    float k = (time - whole) / 0.9f;
                    if (k >= 1f || k < 0f) {
                        WHOLE_SINCE.remove(be.getBlockPos());
                    } else {
                        // the whole piece shines once, a pale light over it that fades away
                        pose.translate(0, 0.004f + 0.02f * k, 0);
                        ForgeVisuals.drawGhost(pose, buffers, work.getItem(), ForgeVisuals.ANVIL_SIZE * (1f + 0.04f * k),
                            0.55f * (1f - k), 0xFFF4D8);
                    }
                }
            }
            pose.popPose();
        }

        List<ItemStack> materials = be.materials();
        ItemRenderer items = Minecraft.getInstance().getItemRenderer();
        for (int i = 0; i < materials.size(); i++) {
            placeMaterial(pose, i);
            items.renderStatic(materials.get(i), ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers,
                be.getLevel(), i + 1);
            pose.popPose();
        }

        if (work.isEmpty() && !materials.isEmpty()) {
            drawPlan(be, materials, pose, buffers, time);
        } else if (ForgeWork.isBare(work)) {
            drawFittings(work, materials, pose, buffers, time);
        }
        pose.popPose();
    }

    /** Materials lie in a row on the heel, then a second row toward the horn. */
    private static void placeMaterial(PoseStack pose, int i) {
        int row = i / 4;
        int col = i % 4;
        pose.pushPose();
        pose.translate(-0.2 + col * 0.135, 1.012 + i * 0.002, row == 0 ? -0.22 : 0.98);
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.mulPose(Axis.ZP.rotationDegrees(i * 37 % 40 - 20));
        pose.scale(0.27f, 0.27f, 0.27f);
    }

    /** The ghost of what the materials make, or the ghosts of what they still lack. */
    private static void drawPlan(ForgeAnvilBlockEntity be, List<ItemStack> materials, PoseStack pose, MultiBufferSource buffers, float time) {
        Minecraft mc = Minecraft.getInstance();
        List<ForgingRecipe> ready = ForgingRecipes.CLIENT.readyToForge(materials);
        float breathe = 0.5f + 0.5f * Mth.sin(time * 2.4f);
        if (!ready.isEmpty()) {
            ForgingRecipe r = ready.get(Math.floorMod(be.choice(), ready.size()));
            boolean open = mc.player == null || Unlocks.canForge(mc.player, r.result());
            pose.pushPose();
            pose.translate(0, ForgeVisuals.ANVIL_TOP + 0.03f + 0.012f * breathe, ForgeVisuals.ANVIL_ALONG);
            ForgeVisuals.drawGhost(pose, buffers, r.result(), ForgeVisuals.ANVIL_SIZE, 0.28f + 0.14f * breathe,
                open ? GHOST_OK : GHOST_LOCKED);
            pose.popPose();
            return;
        }
        List<ForgingRecipe> started = ForgingRecipes.CLIENT.startedToForge(materials);
        if (started.isEmpty()) {
            return;
        }
        drawMissing(ForgingRecipes.missingToForge(started.get(0), materials), materials.size(), pose, buffers, breathe);
    }

    /**
     * The fittings a bare blade still needs, as pale ghosts on the heel beside what lies there (those of them laid out
     * already go on with the hammer, one a blow).
     */
    private static void drawFittings(ItemStack work, List<ItemStack> materials, PoseStack pose, MultiBufferSource buffers, float time) {
        float breathe = 0.5f + 0.5f * Mth.sin(time * 2.4f);
        List<ForgingRecipe.Part> missing = new java.util.ArrayList<>();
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
        drawMissing(missing, materials.size(), pose, buffers, breathe);
    }

    private static void drawMissing(List<ForgingRecipe.Part> missing, int first, PoseStack pose, MultiBufferSource buffers,
                                    float breathe) {
        int slot = first;
        for (ForgingRecipe.Part part : missing) {
            ItemStack pic = part.picture();
            if (pic.isEmpty()) {
                continue;
            }
            Item item = pic.getItem();
            for (int n = 0; n < part.count() && slot < 8; n++, slot++) {
                int row = slot / 4;
                int col = slot % 4;
                pose.pushPose();
                pose.translate(-0.2 + col * 0.135, 1.03 + 0.01 * breathe, row == 0 ? -0.22 : 0.98);
                ForgeVisuals.drawGhost(pose, buffers, item, 0.26f, 0.25f + 0.2f * breathe, GHOST_OK);
                pose.popPose();
            }
        }
    }
}
