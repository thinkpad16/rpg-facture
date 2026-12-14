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

    /** Sockets the jeweler fitted, with each one's grade (it weighs the gem set in it). */
    public static final String SOCKET_GRADES = "mod_template_socket_grades";
    /** A piece the jeweler made at the table (its stars, 1..4): one socket of its own, as good as the piece. */
    public static final String JEWELCRAFT = "mod_template_jewelcraft";
    /** Most sockets a piece of armour (or another piece) can carry. */
    public static final int MAX_ARMOR_SOCKETS = 3;
    public static final int MAX_OTHER_SOCKETS = 2;

    /** A gem set in a piece: its kind and grade, and its strength (in the first of its kind's bonuses). */
    public record Setting(GemKind kind, OreQuality quality, double strength) {

        public Setting(RpgOreTier tier, OreQuality quality, double strength) {
            this(GemKind.of(tier), quality, strength);
        }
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

    /** Armour, a weapon, a shield: a piece with its own stats that is not jewelry (the RPG Series' armour as well). */
    public static boolean gear(ItemStack stack) {
        if (stack.isEmpty() || jewelry(stack) || stack.getItem() instanceof CutGemItem || stack.getItem() instanceof GemSocketItem) {
            return false;
        }
        return stack.isDamageableItem() && (armor(stack)
            || !com.example.mod_template.smith.SmithPerks.modifiers(stack).modifiers().isEmpty());
    }

    /** Worn on the head, chest, legs or feet. */
    public static boolean armor(ItemStack stack) {
        Equipable eq = Equipable.get(stack);
        return eq != null && eq.getEquipmentSlot().isArmor();
    }

    /** Something a gem can be set in right now: jewelry, or gear with a socket. */
    public static boolean settable(ItemStack stack) {
        return jewelry(stack) || gear(stack) && sockets(stack) > 0;
    }

    public static int maxSockets(ItemStack stack) {
        return armor(stack) ? MAX_ARMOR_SOCKETS : MAX_OTHER_SOCKETS;
    }

    /** The grades of the sockets the jeweler fitted (after the piece's own ones). */
    public static int[] socketGrades(ItemStack stack) {
        return tag(stack).getIntArray(SOCKET_GRADES);
    }

    /** Fits one more socket, of this grade. */
    public static void addSocket(ItemStack stack, OreQuality grade) {
        int total = sockets(stack) + 1;
        int[] had = socketGrades(stack);
        int[] now = java.util.Arrays.copyOf(had, had.length + 1);
        now[had.length] = grade.level();
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> {
            t.putInt(SOCKETS, total);
            t.putIntArray(SOCKET_GRADES, now);
        });
    }

    /** What a socket's grade does to the gem set in it: 0.85 / 1 / 1.1 / 1.25. */
    public static double socketWeight(int grade) {
        return grade <= 0 ? 0.85 : grade == 1 ? 1.0 : grade == 2 ? 1.1 : 1.25;
    }

    /** The weight of the socket the next gem goes into (the piece's own sockets weigh 1). */
    public static double nextSocketWeight(ItemStack stack) {
        int[] grades = socketGrades(stack);
        int own = sockets(stack) - grades.length;
        int i = gems(stack).size() - own;
        if (i < 0 && tag(stack).contains(JEWELCRAFT)) {
            // the socket of a piece the jeweler made weighs as the piece's stars: ★ 0.85 .. ★★★★ 1.25
            return socketWeight(tag(stack).getInt(JEWELCRAFT) - 1);
        }
        return i >= 0 && i < grades.length ? socketWeight(grades[i]) : 1.0;
    }

    /** The stars a jeweler made the piece with at the table, 0 for one not made there. */
    public static int jewelcraftStars(ItemStack stack) {
        return tag(stack).getInt(JEWELCRAFT);
    }

    public static boolean ours(ResourceLocation id) {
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
        if (stack.getItem() instanceof RoyalCrownItem) {
            return 5;
        }
        // rings and necklaces have one; forged gear has one of its own; other gear only what the jeweler fits
        return trinket(stack) || t.contains(com.example.mod_template.smith.SmithPerks.MARK) || t.contains(JEWELCRAFT) ? 1 : 0;
    }

    public static void setSockets(ItemStack stack, int n) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putInt(SOCKETS, n));
    }

    public static List<Setting> gems(ItemStack stack) {
        List<Setting> out = new ArrayList<>();
        ListTag list = tag(stack).getList(GEMS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag g = list.getCompound(i);
            GemKind kind = g.contains("kind") ? GemKind.byId(g.getString("kind")) : null;
            if (kind == null) {
                int tier = Math.max(0, Math.min(RpgOreTier.values().length - 1, g.getInt("tier")));
                kind = GemKind.of(RpgOreTier.values()[tier]);
            }
            out.add(new Setting(kind, OreQuality.of(g.getInt("q")), g.getDouble("v")));
        }
        return out;
    }

    private static void store(ItemStack stack, List<Setting> gems) {
        ListTag list = new ListTag();
        for (Setting s : gems) {
            CompoundTag g = new CompoundTag();
            g.putString("kind", s.kind().id());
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
                same += o.kind() == s.kind() ? 1 : 0;
            }
            double v = s.strength() * (resonance ? 1 + 0.15 * (same - 1) : 1);
            List<GemKind.Bonus> bonuses = s.kind().bonuses();
            int q = s.quality().level();
            double base = bonuses.get(0).byGrade()[q];
            double ratio = base == 0 ? 1 : v / base;
            for (int j = 0; j < bonuses.size(); j++) {
                GemKind.Bonus b = bonuses.get(j);
                double value = j == 0 ? v : b.byGrade()[q] * ratio;
                String id = j == 0 ? "gem_" + i : "gem_" + i + "_" + j;
                b.holder().ifPresent(h -> out.add(new Mod(h, new AttributeModifier(ModTemplate.id(id), value, b.operation()))));
            }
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
        ItemAttributeModifiers had = com.example.mod_template.smith.SmithPerks.modifiers(stack);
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
