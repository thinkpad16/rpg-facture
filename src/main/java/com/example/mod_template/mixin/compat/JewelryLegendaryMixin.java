package com.example.mod_template.mixin.compat;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.jeweler.GemLink;
import java.util.List;
import java.util.function.BiConsumer;
import net.jewelry.gems.GemCut;
import net.jewelry.gems.GemSockets;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A legendary gem in armour or a weapon gives its second face too (Jewelry's cut holds only one bonus). */
@Pseudo
@Mixin(targets = "net.jewelry.gems.GemSockets", remap = false)
abstract class JewelryLegendaryMixin {

    @Inject(method = "applyModifiers", at = @At("TAIL"), remap = false)
    private static void mod_template$legendary(ItemStack stack, EquipmentSlot slot,
                                               BiConsumer<Holder<Attribute>, AttributeModifier> out, CallbackInfo ci) {
        if (!GemSockets.appliesTo(stack, slot)) {
            return;
        }
        List<Holder<GemCut>> gems = GemLink.gems(stack);
        for (int i = 0; i < gems.size(); i++) {
            GemLink.legendarySecond(gems.get(i), ModTemplate.id("gem/" + slot.getName()), i, out);
        }
    }
}
