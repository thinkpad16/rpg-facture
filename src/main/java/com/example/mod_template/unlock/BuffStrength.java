package com.example.mod_template.unlock;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.tend1tnuy.florafare.food.FoodBuffData;

/**
 * How strong FloraFare's food buff of an item is, as one number to sort dishes by. Touched only when FloraFare is
 * loaded.
 *
 * <p>The pack mixes attribute units (+2 armour, +5% fire spell power), so each attribute is measured against its own
 * usual amount across all the dishes: a dish giving twice the usual armour counts 2 for it. Effects are measured the
 * same way (level × time against the usual), health bonus against 4 hearts. The sum is scaled by how long the buff
 * lasts (the square root of its time against 8 minutes, so a long weak buff does not beat a short strong one).
 */
final class BuffStrength {

    private BuffStrength() {
    }

    /** Strength of each item's buff; 0 for an item without one. */
    static Map<Item, Double> of(Collection<Item> items) {
        Map<Item, FoodBuffData> configs = new HashMap<>();
        for (Item item : items) {
            FoodBuffData data;
            try {
                // FloraFare's own buff: a plain stack is given none (effects start at ★), but the ranking needs the buff
                data = com.example.mod_template.cook.FloraFareStars.unscaled(new ItemStack(item));
            } catch (RuntimeException e) {
                continue;
            }
            if (data != null && data.duration() > 0) {
                configs.put(item, data);
            }
        }
        Map<String, List<Double>> amounts = new HashMap<>();
        List<Double> effects = new ArrayList<>();
        for (FoodBuffData d : configs.values()) {
            for (FoodBuffData.AttributeData a : d.attributes()) {
                amounts.computeIfAbsent(a.attributeId() + "|" + a.operation(), k -> new ArrayList<>()).add(Math.abs(a.amount()));
            }
            for (FoodBuffData.EffectData e : d.effects()) {
                effects.add((double) (e.amplifier() + 1) * Math.max(0, e.duration()));
            }
        }
        Map<String, Double> usual = new HashMap<>();
        amounts.forEach((k, v) -> usual.put(k, median(v)));
        double usualEffect = Math.max(1, median(effects));

        Map<Item, Double> out = new HashMap<>();
        for (Item item : items) {
            FoodBuffData d = configs.get(item);
            if (d == null) {
                out.put(item, 0.0);
                continue;
            }
            double s = 0;
            for (FoodBuffData.AttributeData a : d.attributes()) {
                double u = usual.getOrDefault(a.attributeId() + "|" + a.operation(), 0.0);
                s += u > 0 ? Math.abs(a.amount()) / u : 1;
            }
            s += Math.max(0, d.healthBonus()) / 8.0;
            for (FoodBuffData.EffectData e : d.effects()) {
                s += (e.amplifier() + 1) * Math.max(0, e.duration()) / usualEffect;
            }
            out.put(item, s * Math.sqrt(d.duration() / 9600.0));
        }
        return out;
    }

    private static double median(List<Double> values) {
        if (values.isEmpty()) {
            return 0;
        }
        List<Double> v = new ArrayList<>(values);
        v.sort(Double::compare);
        return v.get(v.size() / 2);
    }
}
