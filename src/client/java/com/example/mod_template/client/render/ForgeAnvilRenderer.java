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
 *       level is too low); while something is still missing, pale ghosts of the missing materials beside the rest.</li>
 * </ul>
 */
public class ForgeAnvilRenderer implements BlockEntityRenderer<ForgeAnvilBlockEntity> {

    private static final int GHOST_OK = 0xBFE6FF;
    private static final int GHOST_LOCKED = 0xFF5A40;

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
            ForgeVisuals.drawLying(pose, buffers, work, ForgeVisuals.ANVIL_SIZE, temp, light, time, -1, game, done);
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
        List<ForgingRecipe> ready = ForgingRecipes.CLIENT.ready(materials);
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
        List<ForgingRecipe> started = ForgingRecipes.CLIENT.started(materials);
        if (started.isEmpty()) {
            return;
        }
        int slot = materials.size();
        for (ForgingRecipe.Part part : ForgingRecipes.missing(started.get(0), materials)) {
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
