package com.example.mod_template.jeweler;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.ore.RpgOreTier;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * Gems set in a piece: a ring or necklace (any Trinkets item, as the Jewelry mod's), the Royal Crown, or (by the smith's
 * inlay) a weapon or armour. Each gem is remembered with its strength; the piece's attribute modifiers are rebuilt from
 * them every time one is set or taken out.
 */
public final class Jewel {

    public static final String GEMS = "mod_template_gems";
    public static final String SOCKETS = "mod_template_sockets";
    public static final String BOUND = "mod_template_bound";
    public static final String REGALIA = "mod_template_regalia";
    public static final String RESONANCE = "mod_template_resonance";

    public record Setting(RpgOreTier tier, OreQuality quality, double strength) {
    }

    public record Mod(Holder<Attribute> attribute, AttributeModifier modifier) {
    }

    private Jewel() {
    }

    private static boolean trinkets() {
        return FabricLoader.getInstance().isModLoaded("trinkets");
    }

    /** A ring, necklace or other trinket. */
    public static boolean trinket(ItemStack stack) {
        return trinkets() && TrinketBridge.isTrinket(stack);
    }

    /** What the jeweler sets gems into at the table: trinkets and the crown. */
    public static boolean jewelry(ItemStack stack) {
        return stack.getItem() instanceof RoyalCrownItem || trinket(stack);
    }

    static boolean ours(ResourceLocation id) {
        return id.getNamespace().equals(ModTemplate.MOD_ID) && id.getPath().startsWith("gem_");
    }

    private static CompoundTag tag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new CompoundTag() : data.copyTag();
    }

    public static boolean has(ItemStack stack, String key) {
        return tag(stack).contains(key);
    }

    public static int sockets(ItemStack stack) {
        CompoundTag t = tag(stack);
        if (t.contains(SOCKETS)) {
            return t.getInt(SOCKETS);
        }
        return stack.getItem() instanceof RoyalCrownItem ? 5 : 1;
    }

    public static void setSockets(ItemStack stack, int n) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putInt(SOCKETS, n));
    }

    public static List<Setting> gems(ItemStack stack) {
        List<Setting> out = new ArrayList<>();
        ListTag list = tag(stack).getList(GEMS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag g = list.getCompound(i);
            int tier = Math.max(0, Math.min(RpgOreTier.values().length - 1, g.getInt("tier")));
            out.add(new Setting(RpgOreTier.values()[tier], OreQuality.of(g.getInt("q")), g.getDouble("v")));
        }
        return out;
    }

    private static void store(ItemStack stack, List<Setting> gems) {
        ListTag list = new ListTag();
        for (Setting s : gems) {
            CompoundTag g = new CompoundTag();
            g.putInt("tier", s.tier().ordinal());
            g.putInt("q", s.quality().level());
            g.putDouble("v", s.strength());
            list.add(g);
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> {
            if (list.isEmpty()) {
                t.remove(GEMS);
            } else {
                t.put(GEMS, list);
            }
        });
        refresh(stack);
    }

    public static boolean full(ItemStack stack) {
        return gems(stack).size() >= sockets(stack);
    }

    public static void add(ItemStack stack, Setting gem) {
        List<Setting> gems = gems(stack);
        gems.add(gem);
        store(stack, gems);
    }

    /** Takes the last gem out; null when there is none. */
    public static Setting removeLast(ItemStack stack) {
        List<Setting> gems = gems(stack);
        if (gems.isEmpty()) {
            return null;
        }
        Setting s = gems.remove(gems.size() - 1);
        store(stack, gems);
        return s;
    }

    public static int bound(ItemStack stack) {
        return tag(stack).getInt(BOUND);
    }

    public static void flag(ItemStack stack, String key, int value) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putInt(key, Math.max(t.getInt(key), value)));
    }

    public static int flag(ItemStack stack, String key) {
        return tag(stack).getInt(key);
    }

    /** The modifiers the gems give: «Резонанс каменів» adds 15% for each other gem of the same ore in the piece. */
    public static List<Mod> mods(ItemStack stack) {
        List<Setting> gems = gems(stack);
        boolean resonance = flag(stack, RESONANCE) > 0;
        List<Mod> out = new ArrayList<>();
        for (int i = 0; i < gems.size(); i++) {
            Setting s = gems.get(i);
            int same = 0;
            for (Setting o : gems) {
                same += o.tier() == s.tier() ? 1 : 0;
            }
            double v = s.strength() * (resonance ? 1 + 0.15 * (same - 1) : 1);
            Gems.Bonus b = Gems.bonus(s.tier());
            out.add(new Mod(b.attribute(), new AttributeModifier(ModTemplate.id("gem_" + i), v, b.operation())));
        }
        return out;
    }

    /** Rebuilds the piece's modifiers from its gems (trinkets in their own component, the rest in the vanilla one). */
    public static void refresh(ItemStack stack) {
        List<Mod> mods = mods(stack);
        if (trinket(stack)) {
            TrinketBridge.apply(stack, mods);
            return;
        }
        ItemAttributeModifiers had = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        ItemAttributeModifiers.Builder b = ItemAttributeModifiers.builder();
        for (ItemAttributeModifiers.Entry e : had.modifiers()) {
            if (!ours(e.modifier().id())) {
                b.add(e.attribute(), e.modifier(), e.slot());
            }
        }
        EquipmentSlotGroup group = slot(stack);
        for (Mod m : mods) {
            b.add(m.attribute(), m.modifier(), group);
        }
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, b.build().withTooltip(had.showInTooltip()));
    }

    private static EquipmentSlotGroup slot(ItemStack stack) {
        Equipable eq = Equipable.get(stack);
        if (eq != null) {
            return EquipmentSlotGroup.bySlot(eq.getEquipmentSlot());
        }
        return EquipmentSlotGroup.MAINHAND;
    }

    public static void init() {
        if (trinkets()) {
            TrinketBridge.init();
        }
    }
}
