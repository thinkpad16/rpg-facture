package com.example.mod_template.alchemy;

import com.example.mod_template.alchemy.brew.BrewSeals;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrewSealsTest {

    @Test
    void sealsGrowWithFlawlessBrews() {
        assertEquals(0, BrewSeals.of(0));
        assertEquals(1, BrewSeals.of(1));
        assertEquals(BrewSeals.GOLDEN, BrewSeals.of(1000));
        for (int n = 0; n < 40; n++) {
            int left = BrewSeals.toNext(n);
            assertTrue(BrewSeals.of(n + 1) >= BrewSeals.of(n));
            assertEquals(BrewSeals.of(n) == BrewSeals.GOLDEN, left == 0);
            if (left > 0) { // the promise in the book is kept to the brew
                assertEquals(BrewSeals.of(n), BrewSeals.of(n + left - 1));
                assertEquals(BrewSeals.of(n) + 1, BrewSeals.of(n + left));
            }
        }
    }

    @Test
    void tableIsAdornedStepByStep() {
        assertEquals(0, BrewSeals.adorned(0));
        int last = 0;
        for (int n = 0; n < 200; n++) {
            int now = BrewSeals.adorned(n);
            assertTrue(now == last || now == last + 1);
            int next = BrewSeals.nextAdorned(n);
            assertEquals(now == BrewSeals.RICHEST, next == 0);
            assertTrue(next == 0 || next > n && BrewSeals.adorned(next) == now + 1);
            last = now;
        }
        assertEquals(BrewSeals.RICHEST, last);
    }

    /** Every seal of the book has its picture. */
    @Test
    void everySealIsDrawn() {
        for (int i = 1; i <= BrewSeals.GOLDEN; i++) {
            assertTrue(Files.exists(Path.of("src/main/resources/assets/mod_template/textures/gui/brew/seal_" + i + ".png")));
        }
    }

    /** What was saved before the seals is read as it was, and the seals are saved. */
    @Test
    void oldRecordsAreKept() {
        JsonElement old = JsonParser.parseString("{\"journal\":[\"a:b\"],\"elixir_day\":7,\"transmutes\":3}");
        AlchemistData data = AlchemistData.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
        assertTrue(data.knows("a:b"));
        assertTrue(data.flawless().isEmpty());
        assertEquals(1, data.brewedFlawless("a:b"));
        assertEquals(2, data.brewedFlawless("a:b"));
        AlchemistData again = AlchemistData.CODEC.parse(JsonOps.INSTANCE, AlchemistData.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow()).getOrThrow();
        assertEquals(2, again.flawless().get("a:b"));
        assertEquals(3, again.brewedFlawless("a:b"));
    }
}
