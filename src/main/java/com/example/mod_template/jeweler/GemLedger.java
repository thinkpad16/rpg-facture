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
import net.minecraft.world.entity.player.Player;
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
        // a new life or a new session starts from the baseline: the corrections are recomputed, never carried over
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> apply(handler.getPlayer()));
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.register((old, p, alive) -> apply(p));
    }

    static String opName(AttributeModifier.Operation op) {
        return switch (op) {
            case ADD_VALUE -> GemBudget.ADD;
            case ADD_MULTIPLIED_BASE -> GemBudget.BASE;
            case ADD_MULTIPLIED_TOTAL -> GemBudget.TOTAL;
        };
    }

    static AttributeModifier.Operation operation(String op) {
        return switch (op) {
            case GemBudget.ADD -> AttributeModifier.Operation.ADD_VALUE;
            case GemBudget.TOTAL -> AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
            default -> AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
        };
    }

    /** What the gems a player wears give, by attribute and operation (before the ceilings). */
    public static Map<GemBudget.Key, Double> totals(Player p) {
        Map<GemBudget.Key, Double> sum = new HashMap<>();
        if (!GemLink.on()) { // GemSockets is Jewelry's own class: without that mod it may not be touched
            return sum;
        }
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

    /** What the gems of the player's worn pieces really give once the ceilings are applied. */
    public static Map<GemBudget.Key, Double> effective(Player p) {
        return GemBudget.effective(totals(p), matchedSet(p));
    }

    private static List<ItemStack> worn(Player p) {
        return FabricLoader.getInstance().isModLoaded("trinkets") ? TrinketBridge.worn(p) : List.of();
    }

    private static void merge(Map<GemBudget.Key, Double> sum, String attribute, String op, double amount) {
        sum.merge(new GemBudget.Key(attribute, op), amount, (a, b) -> GemBudget.combine(a, b, op));
    }

    private static void add(Map<GemBudget.Key, Double> sum, List<Holder<GemCut>> gems) {
        for (Holder<GemCut> cut : gems) {
            if (cut.value().bonus() instanceof AttributeBonus b) {
                merge(sum, b.attribute().toString(), opName(b.operation()), b.value());
            }
            GemCatalog.Entry e = GemLink.entryOf(cut);
            if (e != null && e.legendary()) {
                GemCatalog.Cut second = GemCatalog.pair(e.cut());
                merge(sum, second.attribute(), second.operation(), second.value(GemCatalog.LEGENDARY_SECOND_GRADE));
            }
        }
    }

    /** True when the player wears two rings and a necklace made by one jeweler with «Гарнітур». */
    public static boolean matchedSet(Player p) {
        return matchedSet(worn(p));
    }

    static boolean matchedSet(List<ItemStack> worn) {
        Map<String, Integer> byMaker = new HashMap<>();
        for (ItemStack s : worn) {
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

    /** The ceiling of an attribute's catalog sum (its own unit) for this player. */
    public static double cap(ResourceLocation attribute, boolean matched) {
        String op = GemCatalog.operationOf(attribute.toString());
        return op == null ? Double.MAX_VALUE : GemBudget.cap(new GemBudget.Key(attribute.toString(), op), matched);
    }

    private static ResourceLocation modifierId(String op) {
        return CAP_ID.withSuffix("/" + op);
    }

    private static final String[] OPS = {GemBudget.ADD, GemBudget.BASE, GemBudget.TOTAL};

    /** Sets or clears, for every attribute the gems can touch, one correction per operation (each in its own unit). */
    static void apply(ServerPlayer p) {
        Map<GemBudget.Key, Double> sum = totals(p);
        Map<GemBudget.Key, Double> eff = GemBudget.effective(sum, matchedSet(p));
        java.util.Set<String> attrs = new java.util.LinkedHashSet<>();
        for (GemCatalog.Cut c : GemCatalog.ALL) {
            attrs.add(c.attribute());
        }
        attrs.addAll(GemBudget.LEGACY_FLAT.keySet());
        for (GemBudget.Key k : sum.keySet()) {
            attrs.add(k.attribute());
        }
        for (String attr : attrs) {
            ResourceLocation a = ResourceLocation.tryParse(attr);
            Holder<Attribute> holder = a == null ? null : BuiltInRegistries.ATTRIBUTE.getHolder(a).orElse(null);
            AttributeInstance inst = holder == null ? null : p.getAttribute(holder);
            if (inst == null) {
                continue;
            }
            if (inst.getModifier(CAP_ID) != null) {
                inst.removeModifier(CAP_ID);
            }
            for (String op : OPS) {
                GemBudget.Key k = new GemBudget.Key(attr, op);
                double amount = sum.containsKey(k) ? GemBudget.correction(k, sum.get(k), eff.get(k)) : 0;
                ResourceLocation id = modifierId(op);
                AttributeModifier had = inst.getModifier(id);
                if (amount == 0) {
                    if (had != null) {
                        inst.removeModifier(id);
                    }
                } else if (had == null || Math.abs(had.amount() - amount) > 1e-6) {
                    inst.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation(op)));
                }
            }
        }
    }
}
