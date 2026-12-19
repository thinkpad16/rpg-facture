package com.example.mod_template.client.farmer;

import com.example.mod_template.client.profession.ProfessionProgress;
import com.example.mod_template.farmer.CropCatalog;
import com.example.mod_template.farmer.FarmerSupplies;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.unlock.Unlocks;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class FarmerOverlay {
    private static boolean enabled = true;

    private FarmerOverlay() { }

    public static boolean enabled() {
        return enabled;
    }

    public static void register() {
        KeyMapping toggle = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.mod_template.farmer_overlay",
            InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), "key.categories.mod_template"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggle.consumeClick()) {
                if (client.player != null && client.screen == null) {
                    enabled = !enabled;
                    client.player.displayClientMessage(Component.translatable(enabled
                        ? "hud.mod_template.crop.on" : "hud.mod_template.crop.off"), true);
                }
            }
        });
        WorldRenderEvents.AFTER_ENTITIES.register(FarmerOverlay::preview);
    }

    private static boolean ripeBed(BlockState state) {
        CropCatalog.CropInfo crop = CropCatalog.identify(state);
        if (crop == null || crop.kind() != CropCatalog.Kind.BED || state.hasBlockEntity() || !CropCatalog.isRipe(state)) {
            return false;
        }
        int required = Unlocks.CLIENT.cropLevel(state.getBlock());
        return ProfessionProgress.levelIn(Profession.FARMER) >= (required >= 0 ? required : CropCatalog.knowledgeLevel(crop.tier()));
    }

    private static void preview(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        if (!enabled || client.options.hideGui || client.screen != null || client.level == null || client.player == null
            || client.player.isSpectator() || client.player.isCreative() || client.player.isShiftKeyDown()
            || !(client.hitResult instanceof BlockHitResult hit)
            || hit.getType() != HitResult.Type.BLOCK || context.matrixStack() == null || context.consumers() == null) {
            return;
        }
        ItemStack tool = client.player.getMainHandItem();
        if (!(tool.getItem() instanceof HoeItem) || ProfessionProgress.levelIn(Profession.FARMER) < 0) {
            return;
        }
        int rank = ProfessionProgress.learnedRank(Profession.FARMER, "reapers_sickle");
        int radius = Math.max(tool.is(FarmerSupplies.SICKLE) ? 1 : 0, Math.min(2, rank));
        BlockPos center = hit.getBlockPos();
        if (radius == 0 || !ripeBed(client.level.getBlockState(center))) {
            return;
        }
        // Only outline the ripe beds on the selected row of soil. Keep normal depth testing.
        Vec3 camera = context.camera().getPosition();
        VertexConsumer lines = context.consumers().getBuffer(RenderType.lines());
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-radius, 0, -radius), center.offset(radius, 0, radius))) {
            if (client.level.hasChunkAt(p) && ripeBed(client.level.getBlockState(p))) {
                double x = p.getX() - camera.x;
                double y = p.getY() - camera.y;
                double z = p.getZ() - camera.z;
                LevelRenderer.renderLineBox(context.matrixStack(), lines, x + .04, y + .02, z + .04,
                    x + .96, y + .08, z + .96, 0.62f, 1f, 0.28f, 0.94f);
            }
        }
    }
}
