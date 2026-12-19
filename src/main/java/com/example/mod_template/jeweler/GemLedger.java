package com.example.mod_template.jeweler;

import com.example.mod_template.ModTemplate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.jewelry.api.bonus.AttributeBonus;
import net.jewelry.gems.GemCut;
import net.jewelry.gems.GemSockets;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * The ceilings of {@link GemCatalog.Group}: once a second it adds up what the gems a player wears give to each attribute
 * (armour and hands as Jewelry applies them, rings and necklaces in trinket slots, legendary second faces) and takes
 * what goes over the ceiling off again with one modifier of its own per attribute. A matched set (two rings and a
 * necklace of one jeweler with «Гарнітур») raises the ceilings of damage, procs and lifesteal.
 */
public final class GemLedger {

    public static final ResourceLocation CAP_ID = ModTemplate.id("gem_cap");
    /** Who made a piece with «Гарнітур» (their name): three worn pieces of one maker are a matched set. */
    public static final String SET_KEY = "mod_template_matched_set";
    /** «Великий гарнітур»: pieces whose maker had it make a set with two of them. */
    public static final String SET_SMALL_KEY = "mod_template_matched_small";

    private GemLedger() {
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 7 || !GemLink.on()) {
                return;
            }
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                apply(p);
            }
        });
    }

    /** What the gems a player wears give, by attribute (before the ceilings). */
    public static Map<ResourceLocation, Double> totals(ServerPlayer p) {
        Map<ResourceLocation, Double> sum = new HashMap<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack s = p.getItemBySlot(slot);
            if (!s.isEmpty() && GemSockets.hasSockets(s) && GemSockets.appliesTo(s, slot)) {
                add(sum, GemLink.gems(s));
            }
        }
        for (ItemStack s : worn(p)) {
            add(sum, GemLink.gems(s));
        }
        return sum;
    }

    private static List<ItemStack> worn(ServerPlayer p) {
        return FabricLoader.getInstance().isModLoaded("trinkets") ? TrinketBridge.worn(p) : List.of();
    }

    private static void add(Map<ResourceLocation, Double> sum, List<Holder<GemCut>> gems) {
        for (Holder<GemCut> cut : gems) {
            if (cut.value().bonus() instanceof AttributeBonus b) {
                sum.merge(b.attribute(), (double) b.value(), Double::sum);
            }
            GemCatalog.Entry e = GemLink.entryOf(cut);
            if (e != null && e.legendary()) {
                GemCatalog.Cut second = GemCatalog.pair(e.cut());
                sum.merge(ResourceLocation.parse(second.attribute()), second.value(GemCatalog.LEGENDARY_SECOND_GRADE), Double::sum);
            }
        }
    }

    /** True when the player wears two rings and a necklace made by one jeweler with «Гарнітур». */
    public static boolean matchedSet(ServerPlayer p) {
        Map<String, Integer> byMaker = new HashMap<>();
        for (ItemStack s : worn(p)) {
            CustomData d = s.get(DataComponents.CUSTOM_DATA);
            if (d == null) {
                continue;
            }
            var t = d.copyTag();
            String maker = t.getString(SET_KEY);
            int need = t.getBoolean(SET_SMALL_KEY) ? 2 : 3;
            if (!maker.isEmpty() && byMaker.merge(maker, 1, Integer::sum) >= need) {
                return true;
            }
        }
        return false;
    }

    /** The ceiling of an attribute for this player. */
    public static double cap(ResourceLocation attribute, boolean matched) {
        GemCatalog.Group g = GemCatalog.groupOf(attribute.toString());
        if (g == null) {
            return Double.MAX_VALUE;
        }
        boolean raised = matched && (g == GemCatalog.Group.DAMAGE || g == GemCatalog.Group.PROC || g == GemCatalog.Group.LIFESTEAL);
        return g.cap + (raised ? GemCatalog.MATCHED_SET_BONUS : 0);
    }

    static void apply(ServerPlayer p) {
        Map<ResourceLocation, Double> sum = totals(p);
        boolean matched = matchedSet(p);
        // every attribute any cut gives: set or clear its correction
        java.util.Set<ResourceLocation> seen = new java.util.HashSet<>();
        for (GemCatalog.Cut c : GemCatalog.ALL) {
            ResourceLocation a = ResourceLocation.parse(c.attribute());
            if (!seen.add(a)) {
                continue;
            }
            Holder<Attribute> holder = BuiltInRegistries.ATTRIBUTE.getHolder(a).orElse(null);
            if (holder == null) {
                continue;
            }
            AttributeInstance inst = p.getAttribute(holder);
            if (inst == null) {
                continue;
            }
            double total = sum.getOrDefault(a, 0.0);
            double cap = cap(a, matched);
            double over = Math.abs(total) > cap ? total - Math.copySign(cap, total) : 0;
            AttributeModifier had = inst.getModifier(CAP_ID);
            if (over == 0) {
                if (had != null) {
                    inst.removeModifier(CAP_ID);
                }
                continue;
            }
            double amount = GemCatalog.round(-over);
            if (had == null || Math.abs(had.amount() - amount) > 1e-6) {
                inst.addOrUpdateTransientModifier(new AttributeModifier(CAP_ID, amount, GemLink.operation(c)));
            }
        }
    }
}
