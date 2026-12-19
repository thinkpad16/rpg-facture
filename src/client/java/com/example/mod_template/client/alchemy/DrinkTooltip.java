package com.example.mod_template.client.alchemy;

import com.example.mod_template.alchemy.BrewedDrinks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * The effect lines of another mod's drink, drawn again as drinking it really gives them, so the tooltip and the effect
 * agree. Loot n Explore reads its ticks as seconds (its 4-minute drinks show 1:20:00), never shows the Absorption its best
 * drinks give, and knows nothing of the alchemist's brew (longer, a level stronger: its «When drunk» values grow too); a
 * food or drink of another mod that draws its effects right is redrawn only when it was brewed.
 */
final class DrinkTooltip {

    private DrinkTooltip() {
    }

    static void fix(ItemStack stack, Item.TooltipContext context, List<Component> lines) {
        List<MobEffectInstance> base = BrewedDrinks.drinkEffects(stack);
        if (base.isEmpty()) {
            return;
        }
        boolean lne = BrewedDrinks.lneEffects(stack.getItem()) != null;
        if (!lne && !BrewedDrinks.brewed(stack)) {
            return;
        }
        List<MobEffectInstance> real = BrewedDrinks.brewedEffects(stack);
        float tickRate = context.tickRate();
        int last = -1;
        for (int i = 0; i < base.size() && i < real.size(); i++) {
            // the line as the item drew it: Loot n Explore with its ticks as seconds, anything else as vanilla does
            String drawn = line(base.get(i), lne ? 1f : tickRate).getString();
            int found = find(lines, drawn);
            Component fixed = line(real.get(i), tickRate);
            if (found >= 0) {
                lines.set(found, fixed);
                last = found;
                if (real.get(i).getAmplifier() != base.get(i).getAmplifier()) {
                    // a level stronger: what it does to attributes grows with it
                    List<MutableComponent> was = modifiers(base.get(i));
                    List<MutableComponent> now = modifiers(real.get(i));
                    for (int m = 0; m < was.size() && m < now.size(); m++) {
                        int at = find(lines, was.get(m).getString());
                        if (at >= 0) {
                            lines.set(at, now.get(m));
                        }
                    }
                }
            } else if (lne && last >= 0) {
                // what Loot n Explore gives without saying (Absorption IV with its best drinks): told under its own line
                lines.add(++last, fixed);
            }
        }
    }

    /** An effect line as vanilla draws a potion's: «Name II (04:36)», in the colour of its kind. */
    static MutableComponent line(MobEffectInstance e, float ticksPerSecond) {
        MutableComponent text = Component.translatable(e.getDescriptionId());
        if (e.getAmplifier() > 0) {
            text = Component.translatable("potion.withAmplifier", text, Component.translatable("potion.potency." + e.getAmplifier()));
        }
        if (!e.endsWithin(20)) {
            text = Component.translatable("potion.withDuration", text, MobEffectUtil.formatDuration(e, 1f, ticksPerSecond));
        }
        return text.withStyle(e.getEffect().value().getCategory().getTooltipFormatting());
    }

    /** The «When drunk» lines of an effect at its level, as vanilla draws them: «+10% Attack Speed». */
    static List<MutableComponent> modifiers(MobEffectInstance e) {
        List<MutableComponent> out = new ArrayList<>();
        e.getEffect().value().createModifiers(e.getAmplifier(), (attribute, modifier) -> {
            double amount = modifier.amount();
            double shown = modifier.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE
                || modifier.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL ? amount * 100.0 : amount;
            if (amount > 0) {
                out.add(Component.translatable("attribute.modifier.plus." + modifier.operation().id(),
                    ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(shown),
                    Component.translatable(attribute.value().getDescriptionId())).withStyle(ChatFormatting.BLUE));
            } else if (amount < 0) {
                out.add(Component.translatable("attribute.modifier.take." + modifier.operation().id(),
                    ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(-shown),
                    Component.translatable(attribute.value().getDescriptionId())).withStyle(ChatFormatting.RED));
            }
        });
        return out;
    }

    private static int find(List<Component> lines, String text) {
        for (int i = 1; i < lines.size(); i++) {
            if (lines.get(i).getString().equals(text)) {
                return i;
            }
        }
        return -1;
    }
}
