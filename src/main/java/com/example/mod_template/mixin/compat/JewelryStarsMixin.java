package com.example.mod_template.mixin.compat;

import com.example.mod_template.jeweler.GemLink;
import com.example.mod_template.jeweler.Jewel;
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
 * A ring or necklace of the Jewelry mod takes its own stats from that mod's config, not from the item. Here a jeweler's
 * stars are put on them (★ ×0.9 … ★★★★ ×1.2, lighter than a smith's: a ring is a light bonus), and the gems set in its
 * sockets are added, which Jewelry's own sockets only give in armour and hand slots.
 */
@Pseudo
@Mixin(targets = "net.jewelry.fabric.compat.trinkets.JewelryTrinketItem", remap = false)
abstract class JewelryStarsMixin {

    @ModifyReturnValue(method = "getModifiers", at = @At("RETURN"), remap = false)
    private Multimap<Holder<Attribute>, AttributeModifier> mod_template$stars(Multimap<Holder<Attribute>, AttributeModifier> mods,
                                                                             ItemStack stack, SlotReference slot,
                                                                             LivingEntity entity, ResourceLocation id) {
        int stars = Jewel.jewelcraftStars(stack);
        boolean gems = GemLink.filled(stack) > 0;
        if (stars <= 0 && !gems || mods == null) {
            return mods;
        }
        double k = Jewel.ringMultiplier(stars);
        Multimap<Holder<Attribute>, AttributeModifier> out = LinkedHashMultimap.create();
        for (Map.Entry<Holder<Attribute>, AttributeModifier> e : mods.entries()) {
            AttributeModifier m = e.getValue();
            boolean scale = stars > 0 && m.amount() > 0 && !Jewel.ours(m.id());
            out.put(e.getKey(), scale ? new AttributeModifier(m.id(), m.amount() * k, m.operation()) : m);
        }
        if (gems) {
            GemLink.gemModifiers(stack, id, out::put);
        }
        return out;
    }
}
