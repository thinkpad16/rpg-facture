package com.example.mod_template.ore;

import com.example.mod_template.mining.VeinMobBudget;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class VeinMobBudgetTest {
    @Test void timeoutAndReloadCannotRefillAnExhaustedVein() {
        var state = new RpgOreBlockEntity.VeinState();
        assertEquals(5, state.echoBudget.remaining());
        for (int i = 0; i < 4; i++) state.echoBudget.spawned();
        state.resetActiveProgressPreserveMisses();
        var tag = new CompoundTag();
        state.saveTo(tag);
        var loaded = new RpgOreBlockEntity.VeinState();
        loaded.loadFrom(tag);
        assertEquals(1, loaded.echoBudget.remaining());
        loaded.echoBudget.spawned();
        loaded.saveTo(tag);
        state.loadFrom(tag);
        assertEquals(0, state.echoBudget.remaining());
        assertEquals(5, new RpgOreBlockEntity.VeinState().echoBudget.remaining());
    }

    @Test void splittingNeverMultipliesTheUnusedAllowance() {
        for (int remaining = 0; remaining <= 5; remaining++) {
            for (int parts = 1; parts <= 12; parts++) {
                int total = 0;
                for (int child = 0; child < parts; child++) {
                    var budget = new VeinMobBudget();
                    budget.inherit(remaining, parts, child);
                    total += budget.remaining();
                }
                assertEquals(remaining,total);
            }
        }
    }

    @Test void oldSavesAndOutOfRangeCountsStayBounded() {
        var tag = new CompoundTag();
        var budget = new VeinMobBudget();
        budget.load(tag);
        assertEquals(5, budget.remaining());
        tag.putInt("EchoMobsSpent", 900);
        budget.load(tag);
        assertEquals(0, budget.remaining());
        tag.putInt("EchoMobsSpent", -100);
        budget.load(tag);
        assertEquals(5, budget.remaining());
    }
}
