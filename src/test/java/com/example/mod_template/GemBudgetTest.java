package com.example.mod_template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.jeweler.GemBudget;
import com.example.mod_template.jeweler.GemBudget.Key;
import com.example.mod_template.jeweler.Jewel;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The ledger's arithmetic: units never mix, legacy flat cuts are not given percentage corrections, offense is budgeted. */
class GemBudgetTest {

    private static final String HP = "minecraft:generic.max_health";
    private static final String DMG = "minecraft:generic.attack_damage";
    private static final String SPD = "minecraft:generic.attack_speed";

    private static double correction(Map<Key, Double> sum, Key k, boolean matched) {
        return GemBudget.correction(k, sum.get(k), GemBudget.effective(sum, matched).get(k));
    }

    @Test
    void originalSapphireAloneNeverLowersMaxHealth() {
        Key flat = new Key(HP, GemBudget.ADD);
        Map<Key, Double> sum = new HashMap<>(Map.of(flat, 2.0));
        assertEquals(0.0, correction(sum, flat, false), 1e-9, "+2 flat is under its flat ceiling: no correction at all");
        // a stack of originals is cut back in flat points, never as a fraction
        sum.put(flat, 10.0);
        assertEquals(-6.0, correction(sum, flat, false), 1e-9);
        assertTrue(GemBudget.effective(sum, false).keySet().stream().noneMatch(k -> k.op().equals(GemBudget.TOTAL)));
    }

    @Test
    void newCutsAreCorrectedInTheirOwnUnit() {
        Key total = new Key(HP, GemBudget.TOTAL);
        Map<Key, Double> sum = new HashMap<>(Map.of(total, 0.09));
        assertEquals(1.06, 1.09 * (1 + correction(sum, total, false)), 1e-9);
        sum.put(total, 0.0075);
        assertEquals(0.0, correction(sum, total, false), 1e-9);
    }

    @Test
    void healthMultipliersCompoundAndRestoreTheActualCeiling() {
        Key total = new Key(HP, GemBudget.TOTAL);
        double bonus = 0;
        for (int i = 0; i < 8; i++) {
            bonus = GemBudget.combine(bonus, 0.0075, total.op());
        }
        assertTrue(bonus > 0.06);
        double factor = 1 + correction(Map.of(total, bonus), total, false);
        assertEquals(22 * 1.06, (20 + 2) * Math.pow(1.0075, 8) * factor, 1e-9);
        assertEquals(0.06, GemBudget.combine(0.03, 0.03, GemBudget.BASE), 1e-9);
    }

    @Test
    void mixedOldAndNewStaySeparate() {
        Key flat = new Key(HP, GemBudget.ADD);
        Key total = new Key(HP, GemBudget.TOTAL);
        Map<Key, Double> sum = new HashMap<>(Map.of(flat, 2.0, total, 0.09));
        Map<Key, Double> eff = GemBudget.effective(sum, false);
        assertEquals(2.0, eff.get(flat), 1e-9);
        assertEquals(0.06, eff.get(total), 1e-9);
    }

    @Test
    void legacyFlatArmourIsCappedFlat() {
        Key armor = new Key("minecraft:generic.armor", GemBudget.ADD);
        Map<Key, Double> sum = new HashMap<>(Map.of(armor, 6.0));
        assertEquals(-2.0, correction(sum, armor, false), 1e-9);
    }

    @Test
    void offenseIsBudgetedJointly() {
        Key d = new Key(DMG, GemBudget.BASE);
        Key s = new Key(SPD, GemBudget.BASE);
        Map<Key, Double> sum = new HashMap<>(Map.of(d, 0.08, s, 0.05));
        Map<Key, Double> eff = GemBudget.effective(sum, false);
        double combined = (1 + eff.get(d)) * (1 + eff.get(s));
        assertTrue(combined <= 1.1000001 && combined > 1.099, "combined " + combined);
        assertTrue(eff.get(d) < 0.08 && eff.get(s) < 0.05);
        // under the budget nothing changes
        sum = new HashMap<>(Map.of(d, 0.04, s, 0.03));
        assertEquals(0.04, GemBudget.effective(sum, false).get(d), 1e-9);
        // damage alone is not touched below its own ceiling, and above it only by the ceiling
        sum = new HashMap<>(Map.of(d, 0.15));
        assertEquals(0.08, GemBudget.effective(sum, false).get(d), 1e-9);
    }

    @Test
    void oneSocketRule() {
        assertEquals(1, Jewel.socketCap(2, 2, true, true));
        assertEquals(1, Jewel.socketCap(3, 0, true, false));
        assertEquals(2, Jewel.socketCap(3, 1, true, false));
        assertEquals(2, Jewel.socketCap(3, 0, true, true), "damascus gear at three stars");
        assertEquals(1, Jewel.socketCap(3, 1, false, true), "jewelry needs rank 2");
        assertEquals(2, Jewel.socketCap(3, 2, false, false));
        assertEquals(2, Jewel.socketCap(4, 0, false, false));
        assertEquals(1, Jewel.socketCap(0, 2, true, true));
    }
}
