package com.example.mod_template.farmer;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.example.mod_template.farmer.SeedGenome.*;
import static org.junit.jupiter.api.Assertions.*;

final class SeedGenomeTest {
    private static final String SEED = "minecraft:carrot";
    private static final List<String> CROPS = List.of(SEED, "minecraft:beetroot", "test:root", "test:radish");

    private static SeedGenome start(int count, int traits) {
        return new SeedGenome(SEED, CROPS.subList(0, count), traits, 0);
    }

    @Test void highestRequirementWins() {
        assertEquals(10, start(1, FINE).level());
        assertEquals(25, start(2, FINE).level());
        assertEquals(40, start(1, FINE | YIELD).level());
        assertEquals(55, start(2, FINE | NEIGHBOUR).level());
        assertEquals(70, start(3, HARDY).level());
        assertEquals(85, start(3, FINE | YIELD | HARDY).level());
        assertEquals(95, start(4, YIELD).level());
        assertEquals(100, start(4, FINE | YIELD | NEIGHBOUR | SOIL).level());
    }

    @Test void stabilizationTakesWholeGenerationsAndStopsAtTarget() {
        SeedGenome g = start(4, FINE | YIELD | NEIGHBOUR | SOIL);
        assertTrue(g.target() >= 8 && g.target() <= 12);
        assertTrue(start(2, FINE | NEIGHBOUR).target() > start(2, FINE | YIELD).target());
        for (int generation = 0; generation < g.target(); generation++) {
            assertFalse(g.stable());
            assertEquals(generation, g.generation());
            assertEquals(g, SeedGenome.decode(g.encode()).orElseThrow());
            g = g.next();
        }
        assertTrue(g.stable());
        assertEquals(g, g.next());
        assertEquals(g, g.previous());
        SeedGenome initial = start(2, FINE | HARDY);
        assertEquals(initial, initial.previous());
        assertEquals(initial, initial.next().previous());
    }

    @Test void onlyTraitsAndUnorderedCropsIdentifyDiscovery() {
        var crops = new ArrayList<>(CROPS.subList(0, 2));
        var g = new SeedGenome(SEED, crops, HARDY, 0);
        crops.clear();
        assertEquals(2, g.crops().size());
        var reversed = new SeedGenome("minecraft:beetroot_seeds", List.of(CROPS.get(1), SEED), HARDY, 1);
        assertEquals(g.key(), reversed.key());
        assertNotEquals(g.key(), start(2, FINE).key());
        assertNotEquals(g.key(), start(3, HARDY).key());
        assertEquals(reversed, SeedGenome.decode(reversed.encode()).orElseThrow());
    }

    @Test void graftRetainsParentAndGenesButResetsProgress() {
        var parent = start(1, HARDY).next();
        assertTrue(parent.stable());
        var child = parent.graft(CROPS.get(1));
        assertEquals(start(2, HARDY), child);
        assertTrue(child.has(HARDY));
        assertFalse(child.has(YIELD));
        assertThrows(IllegalArgumentException.class, () -> child.graft(SEED));
        assertThrows(IllegalArgumentException.class, () -> start(4, YIELD).graft("test:fifth"));
    }

    @Test void promotionConsumesOnlyDistinctStableVarietiesOfEqualRank() {
        var a = start(1, FINE).next();
        var b = start(1, YIELD).next();
        assertTrue(a.canCrossForGrade(b, 2, 2));
        assertFalse(a.canCrossForGrade(a, 2, 2));
        assertFalse(a.canCrossForGrade(b, 2, 1));
        assertFalse(a.canCrossForGrade(b, 4, 4));
        assertFalse(a.canCrossForGrade(start(1, HARDY), 2, 2));
        assertFalse(a.canCrossForGrade(b.forOneHarvest(), 2, 2));
        assertFalse(a.canCrossForGrade(new SeedGenome("minecraft:potato", List.of("minecraft:potato"), YIELD, 1), 2, 2));
        assertEquals(15, a.upgrade(2).level());
        assertEquals(35, a.upgrade(3).level());
        assertEquals(70, a.upgrade(4).level());
        assertEquals(7, a.upgrade(4).target());
    }

    @Test void rareTrialsAndGuestPlantsSurviveSavingWithoutChangingDiscoveryIdentity() {
        var stable = start(1, FINE).next();
        var trial = stable.upgrade(3);
        assertTrue(trial.rareTrial());
        assertEquals(trial, SeedGenome.decode(trial.encode()).orElseThrow());
        assertEquals(stable, SeedGenome.decode("minecraft:carrot;minecraft:carrot;1;1").orElseThrow());
        for (int i = 0; i < trial.target(); i++) trial = trial.next();
        assertTrue(trial.stable());
        assertFalse(trial.rareTrial());
        assertEquals(stable.key(),trial.key());
        assertTrue(SeedGenome.decode(trial.forOneHarvest().encode()).orElseThrow().singleUse());
    }

    @Test void malformedDataCannotCreateLines() {
        for (String invalid : List.of("", "x".repeat(1025), "bad;test:a;1;0", "test:s;test:a;1;0;",
                "test:s;test:a,test:a;1;0", "test:s;test:a,;1;0", "test:s;test:a;0;0",
                "test:s;test:a;8;0", "test:s;test:a;-1;0", "test:s;test:a;65;0", "test:s;test:a;17;0", "test:s;test:a;47;0", "test:s;test:a;1;-1",
                "test:s;test:a;1;99", "test:s;test:a;NaN;0", "test:s;test:a;1;99999999999")) {
            assertTrue(SeedGenome.decode(invalid).isEmpty(), invalid);
        }
    }
}
