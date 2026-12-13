package com.example.mod_template.mixin.client;

import com.example.mod_template.client.quality.SlotQuality;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A starred item shows its quality in every slot it is drawn in: see {@link SlotQuality}. */
@Mixin(GuiGraphics.class)
public abstract class SlotQualityMixin {

    @Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
        at = @At("TAIL"))
    private void mod_template$quality(Font font, ItemStack stack, int x, int y, @Nullable String text, CallbackInfo ci) {
        SlotQuality.draw((GuiGraphics) (Object) this, stack, x, y);
    }
}
