package com.example.mod_template.mixin.compat;

import com.example.mod_template.jeweler.Jewel;
import com.example.mod_template.smith.ForgeWork;
import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.emi.trinkets.api.SlotReference;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A ring or necklace of the Jewelry mod takes its own stats from that mod's config, not from the item: a jeweler's stars
 * (★ +8 % … ★★★★ +50 %, as a smith's) are put on them here. Gems set in it are not scaled again: their strength already
 * counts the game.
 */
@Pseudo
@Mixin(targets = "net.jewelry.fabric.compat.trinkets.JewelryTrinketItem", remap = false)
abstract class JewelryStarsMixin {

    @ModifyReturnValue(method = "getModifiers", at = @At("RETURN"), remap = false)
    private Multimap<Holder<Attribute>, AttributeModifier> mod_template$stars(Multimap<Holder<Attribute>, AttributeModifier> mods,
                                                                             ItemStack stack, SlotReference slot,
                                                                             LivingEntity entity, ResourceLocation id) {
        int stars = Jewel.jewelcraftStars(stack);
        if (stars <= 0 || mods == null || mods.isEmpty()) {
            return mods;
        }
        double k = ForgeWork.multiplier(stars);
        Multimap<Holder<Attribute>, AttributeModifier> out = LinkedHashMultimap.create();
        for (Map.Entry<Holder<Attribute>, AttributeModifier> e : mods.entries()) {
            AttributeModifier m = e.getValue();
            boolean scale = m.amount() > 0 && !Jewel.ours(m.id());
            out.put(e.getKey(), scale ? new AttributeModifier(m.id(), m.amount() * k, m.operation()) : m);
        }
        return out;
    }
}
