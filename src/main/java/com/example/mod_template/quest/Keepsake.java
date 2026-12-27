package com.example.mod_template.quest;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.profession.Profession;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

/**
 * What a high master gives at the end of their story: a mark with the player's name on it, one per profession. It has no
 * power, only the name; it may be shown, framed or given away.
 */
public class Keepsake extends Item {

    private static final String OWNER = "mod_template_keepsake";
    public static final Map<Profession, Item> ALL = new EnumMap<>(Profession.class);

    public Keepsake(Properties properties) {
        super(properties);
    }

    static void init() {
        for (Profession p : Profession.values()) {
            ALL.put(p, Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("keepsake_" + p.id()),
                new Keepsake(new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC))));
        }
    }

    /** Whoever receives it first has their name on it for good. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (holder instanceof ServerPlayer p && !p.isCreative() && (data == null || !data.contains(OWNER))) {
            CompoundTag tag = data == null ? new CompoundTag() : data.copyTag();
            tag.putString(OWNER, p.getGameProfile().getName());
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data != null && data.contains(OWNER)) {
            lines.add(Component.translatable("tooltip.mod_template.keepsake", data.copyTag().getString(OWNER)).withStyle(ChatFormatting.GOLD));
        }
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
