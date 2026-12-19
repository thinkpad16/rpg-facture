package com.example.mod_template.jeweler;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.ore.RpgOreTier;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;

/**
 * The pieces gems go into: rings and necklaces (any Trinkets item, as the Jewelry mod's), armour and weapons. The gems
 * and sockets themselves are the Jewelry mod's ({@link GemLink}); a piece has one socket, a ★★★★ piece (or ★★★ with
 * «Друге гніздо») two. Pieces that still carry this mod's old gems are moved over by {@link #convertLegacy}.
 */
public final class Jewel {

    /** Old gem settings (before the Jewelry sockets): read only to move them over. */
    public static final String GEMS = "mod_template_gems";
    public static final String SOCKETS = "mod_template_sockets";
    public static final String SOCKET_GRADES = "mod_template_socket_grades";
    public static final String RESONANCE = "mod_template_resonance";
    public static final String REGALIA = "mod_template_regalia";
    public static final String BOUND = "mod_template_bound";
    /** A piece the jeweler made at the table (its stars, 1..4). */
    public static final String JEWELCRAFT = "mod_template_jewelcraft";
    /** Who set the piece's sockets (for «Жива оправа»). */
    public static final String SOCKETED_BY = "mod_template_socketed_by";

    private Jewel() {
    }

    private static boolean trinkets() {
        return FabricLoader.getInstance().isModLoaded("trinkets");
    }

    /** A ring, necklace or other trinket. */
    public static boolean trinket(ItemStack stack) {
        return trinkets() && TrinketBridge.isTrinket(stack);
    }

    /** What the jeweler makes and sockets as jewelry: trinkets (the old crown is no longer one). */
    public static boolean jewelry(ItemStack stack) {
        return trinket(stack);
    }

    /** Armour or a weapon with its own stats (not a shield, not jewelry, not a gem). */
    public static boolean gear(ItemStack stack) {
        if (stack.isEmpty() || jewelry(stack) || stack.getItem() instanceof ShieldItem || stack.getItem() instanceof CutGemItem
            || stack.getItem() instanceof GemSocketItem || stack.getItem() instanceof RoyalCrownItem) {
            return false;
        }
        return stack.isDamageableItem() && (armor(stack)
            || !com.example.mod_template.smith.SmithPerks.modifiers(stack).modifiers().isEmpty());
    }

    public static boolean armor(ItemStack stack) {
        Equipable eq = Equipable.get(stack);
        return eq != null && eq.getEquipmentSlot().isArmor();
    }

    /** Something the jeweler can fit a socket in. */
    public static boolean socketable(ItemStack stack) {
        return jewelry(stack) || gear(stack);
    }

    /** The piece's stars: a smith's or a jeweler's, 0 for none. */
    public static int stars(ItemStack stack) {
        int own = jewelcraftStars(stack);
        return own > 0 ? own : CropQuality.readFromStack(stack).level();
    }

    /**
     * THE socket rule, for everyone (smith, jeweler, damascus): 1 socket, 2 at ★★★★, 2 at ★★★ when the jeweler has
     * «Друге гніздо» (rank 1 for armour and weapons, rank 2 for rings and necklaces) or the piece is damascus (gear only).
     * The smith prepares at most the first socket; only the jeweler opens the second, and only where this allows it.
     */
    public static int socketCap(int stars, int secondRank, boolean gear, boolean damascus) {
        boolean second = stars >= 4 || stars == 3 && (gear && damascus || (gear ? secondRank >= 1 : secondRank >= 2));
        return second ? 2 : 1;
    }

    /** Most sockets this piece may have for a jeweler of «Друге гніздо» rank {@code secondRank}. */
    public static int maxSockets(ItemStack stack, int secondRank) {
        boolean gear = gear(stack);
        return socketCap(stars(stack), secondRank, gear, gear && damascus(stack));
    }

    /** A blade the smith pattern-welded («Дамаська сталь»). */
    public static boolean damascus(ItemStack stack) {
        return tag(stack).getCompound(com.example.mod_template.smith.SmithPerks.MARK).getBoolean("damascus");
    }

    /** At least {@code n} sockets, never past the piece's own cap for a jeweler without «Друге гніздо» (callers pass a rule-checked n). */
    public static void setSockets(ItemStack stack, int n) {
        int have = GemLink.sockets(stack);
        if (have < n) {
            GemLink.addSockets(stack, n - have);
        }
    }

    /** A ring's or necklace's stars on its own stats: ★ ×0.9, ★★ ×1, ★★★ ×1.08, ★★★★ ×1.2. */
    public static double ringMultiplier(int stars) {
        return switch (stars) {
            case 1 -> 0.9;
            case 3 -> 1.08;
            case 4 -> 1.2;
            default -> 1.0;
        };
    }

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

    public static int bound(ItemStack stack) {
        return tag(stack).getInt(BOUND);
    }

    public static void flag(ItemStack stack, String key, int value) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putInt(key, Math.max(t.getInt(key), value)));
    }

    public static int flag(ItemStack stack, String key) {
        return tag(stack).getInt(key);
    }

    // ------------------------------------------------------------------ the old gems

    /**
     * Moves a piece's old gems into Jewelry sockets: as many sockets as it had (at most two), each gem as the first cut of
     * its stone at its grade, and drops the old modifiers. True when the piece changed.
     */
    public static boolean convertLegacy(Level level, ItemStack stack) {
        CompoundTag t = tag(stack);
        if (!t.contains(GEMS) && !t.contains(SOCKETS) && !t.contains(SOCKET_GRADES)) {
            return false;
        }
        if (!GemLink.on()) {
            return false;
        }
        ListTag list = t.getList(GEMS, Tag.TAG_COMPOUND);
        int had = Math.max(list.size(), t.getInt(SOCKETS));
        setSockets(stack, Math.min(2, Math.max(1, had)));
        for (int i = 0; i < list.size(); i++) {
            CompoundTag g = list.getCompound(i);
            GemKind kind = g.contains("kind") ? GemKind.byId(g.getString("kind"))
                : GemKind.of(RpgOreTier.values()[Math.max(0, Math.min(RpgOreTier.values().length - 1, g.getInt("tier")))]);
            if (kind == null) {
                continue;
            }
            List<GemCatalog.Cut> cuts = GemLink.available(level, kind.id());
            if (cuts.isEmpty()) {
                continue;
            }
            ItemStack gem = GemLink.cutGem(level, cuts.get(0), OreQuality.of(g.getInt("q")).level(), false);
            if (!gem.isEmpty()) {
                GemLink.insert(stack, gem);
            }
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, c -> {
            c.remove(GEMS);
            c.remove(SOCKETS);
            c.remove(SOCKET_GRADES);
            c.remove(RESONANCE);
            c.remove(REGALIA);
        });
        stripOldModifiers(stack);
        return true;
    }

    /** Drops the modifiers the old gems put on a piece (ids {@code mod_template:gem_*}). */
    static void stripOldModifiers(ItemStack stack) {
        if (trinket(stack)) {
            TrinketBridge.apply(stack, List.of());
            return;
        }
        ItemAttributeModifiers had = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (had == null) {
            return;
        }
        ItemAttributeModifiers.Builder b = ItemAttributeModifiers.builder();
        boolean changed = false;
        for (ItemAttributeModifiers.Entry e : had.modifiers()) {
            if (ours(e.modifier().id())) {
                changed = true;
            } else {
                b.add(e.attribute(), e.modifier(), e.slot());
            }
        }
        if (changed) {
            stack.set(DataComponents.ATTRIBUTE_MODIFIERS, b.build().withTooltip(had.showInTooltip()));
        }
    }

    static EquipmentSlotGroup slot(ItemStack stack) {
        Equipable eq = Equipable.get(stack);
        return eq != null ? EquipmentSlotGroup.bySlot(eq.getEquipmentSlot()) : EquipmentSlotGroup.MAINHAND;
    }

    public static void init() {
        if (trinkets()) {
            TrinketBridge.init();
        }
    }
}
