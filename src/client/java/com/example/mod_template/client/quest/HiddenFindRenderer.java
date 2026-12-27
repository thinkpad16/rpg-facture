package com.example.mod_template.client.quest;

import com.example.mod_template.quest.HiddenFind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;

/** The hidden thing itself, turning slowly just above the ground and always lit. */
public class HiddenFindRenderer extends EntityRenderer<HiddenFind> {

    private final ItemRenderer items;

    public HiddenFindRenderer(EntityRendererProvider.Context context) {
        super(context);
        items = context.getItemRenderer();
        shadowRadius = 0.2f;
    }

    @Override
    public void render(HiddenFind e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float t = e.tickCount + partial;
        pose.pushPose();
        pose.translate(0, 0.35 + Mth.sin(t * 0.08f) * 0.06, 0);
        pose.mulPose(Axis.YP.rotationDegrees(t * 2.5f));
        items.renderStatic(e.shown(), ItemDisplayContext.GROUND, 0xF000F0, OverlayTexture.NO_OVERLAY, pose, buffers, e.level(), e.getId());
        pose.popPose();
        super.render(e, yaw, partial, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(HiddenFind e) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
