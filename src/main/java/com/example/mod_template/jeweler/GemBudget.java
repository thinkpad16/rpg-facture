package com.example.mod_template.jeweler;

import java.util.HashMap;
import java.util.Map;

/**
 * The arithmetic of {@link GemLedger}, plain Java: what the gems a player wears give, per attribute <em>and operation</em>
 * (flat points, fractions of the base and total multipliers never mix), and what is left of it after the ceilings.
 *
 * <p>A ceiling is applied only to a sum in its own unit: a fraction against a fraction of the same attribute's group, a
 * flat value on a flat attribute against that group. A flat value on an attribute the catalog gives as a fraction (the
 * Jewelry mod's own «Solid Sapphire»: +2 max health) is a legacy cut and has its own flat ceiling ({@link #LEGACY_FLAT}),
 * never a percentage correction. Attack damage and attack speed (and the bow's pair) are also bound together: their
 * compounded multiplier may not pass {@link #OFFENSE_BUDGET}.
 */
public final class GemBudget {

    public static final String ADD = "add_value";
    public static final String BASE = "add_multiplied_base";
    public static final String TOTAL = "add_multiplied_total";

    /** What (1 + damage) × (1 + speed) from gems may reach together. */
    public static final double OFFENSE_BUDGET = 1.10;

    /** Attribute pairs whose gem percentages compound: {damage, speed}. */
    public static final String[][] OFFENSE_PAIRS = {
        {"minecraft:generic.attack_damage", "minecraft:generic.attack_speed"},
        {"ranged_weapon:damage", "ranged_weapon:haste"}};

    /** Flat ceilings of the Jewelry mod's own flat cuts on attributes the catalog gives as fractions (max health, armour). */
    public static final Map<String, Double> LEGACY_FLAT = Map.of(
        "minecraft:generic.max_health", 4.0,
        "minecraft:generic.armor", 4.0);

    public record Key(String attribute, String op) {
    }

    private GemBudget() {
    }

    private static boolean fraction(String op) {
        return !op.equals(ADD);
    }

    /** The ceiling of one sum in its own unit, {@link Double#MAX_VALUE} when no ceiling governs it. */
    public static double cap(Key k, boolean matched) {
        GemCatalog.Group g = GemCatalog.groupOf(k.attribute());
        String nativeOp = GemCatalog.operationOf(k.attribute());
        if (g != null && nativeOp != null) {
            if (fraction(nativeOp) == fraction(k.op())) {
                boolean raised = matched && (g == GemCatalog.Group.DAMAGE || g == GemCatalog.Group.PROC || g == GemCatalog.Group.LIFESTEAL);
                return g.cap + (raised ? GemCatalog.MATCHED_SET_BONUS : 0);
            }
            return k.op().equals(ADD) ? LEGACY_FLAT.getOrDefault(k.attribute(), Double.MAX_VALUE) : Double.MAX_VALUE;
        }
        return k.op().equals(ADD) ? LEGACY_FLAT.getOrDefault(k.attribute(), Double.MAX_VALUE) : Double.MAX_VALUE;
    }

    /** The {damage, speed} pair an attribute belongs to, or null. */
    public static String[] pairOf(String attribute) {
        for (String[] p : OFFENSE_PAIRS) {
            if (p[0].equals(attribute) || p[1].equals(attribute)) {
                return p;
            }
        }
        return null;
    }

    /** The budget of a damage+speed pair. */
    public static double offenseBudget(boolean matched) {
        return OFFENSE_BUDGET + (matched ? GemCatalog.MATCHED_SET_BONUS : 0);
    }

    /** What each sum comes to after the ceilings and the joint offense budget (same keys as {@code sum}). */
    public static Map<Key, Double> effective(Map<Key, Double> sum, boolean matched) {
        Map<Key, Double> out = new HashMap<>();
        for (var e : sum.entrySet()) {
            double total = e.getValue();
            double cap = cap(e.getKey(), matched);
            out.put(e.getKey(), Math.abs(total) > cap ? Math.copySign(cap, total) : total);
        }
        for (String[] pair : OFFENSE_PAIRS) {
            Key dk = new Key(pair[0], BASE);
            Key sk = new Key(pair[1], BASE);
            double d = out.getOrDefault(dk, 0.0);
            double s = out.getOrDefault(sk, 0.0);
            double budget = offenseBudget(matched);
            if (d > 0 && s > 0 && (1 + d) * (1 + s) > budget + 1e-12) {
                double k = (-(d + s) + Math.sqrt((d + s) * (d + s) + 4 * d * s * (budget - 1))) / (2 * d * s);
                out.put(dk, Math.floor(d * k * 100000) / 100000.0);
                out.put(sk, Math.floor(s * k * 100000) / 100000.0);
            }
        }
        return out;
    }

    /** Vanilla applies every total multiplier independently, including the ledger correction. */
    public static double combine(double first, double next, String op) {
        return TOTAL.equals(op) ? first + next + first * next : first + next;
    }

    public static double correction(Key key, double total, double effective) {
        if (TOTAL.equals(key.op())) {
            return total <= -1 ? 0 : (effective - total) / (1 + total);
        }
        double c = GemCatalog.round(effective - total);
        return Math.abs(c) < 1e-6 ? 0 : c;
    }
}
