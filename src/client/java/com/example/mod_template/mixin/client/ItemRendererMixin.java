package com.example.mod_template.mixin.client;

import com.example.mod_template.client.smith.ForgeVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The forge tongs show the piece they hold, glowing with its heat, between their jaws; a blank in the inventory, the
 * hand or on the ground shows as what it is on the anvil: the metal of its piece as far as it is beaten out, a bare
 * blade with the fittings it has. The ether lamp shines in the dark.
 */
@Mixin(ItemRenderer.class)
public class ItemRendererMixin {

    @Inject(method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V",
        at = @At("HEAD"), cancellable = true)
    private void mod_template$blankPicture(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose,
                                           MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo ci) {
        if (ForgeVisuals.drawBlankItem(stack, context, leftHand, pose, buffers, light, model)) {
            ci.cancel();
        }
    }

    @Inject(method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void mod_template$tongsHold(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose,
                                        MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo ci) {
        ForgeVisuals.drawInTongs(stack, pose, buffers, light);
        com.example.mod_template.client.alchemy.ClientEther.glow(stack, context, pose, buffers, overlay, model);
    }
}
