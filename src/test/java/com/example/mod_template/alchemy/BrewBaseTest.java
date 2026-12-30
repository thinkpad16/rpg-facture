package com.example.mod_template.alchemy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.alchemy.brew.BrewBase;
import com.example.mod_template.alchemy.brew.BrewSeals;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The bases brews are made on instead of water. */
class BrewBaseTest {

    private static final Path RES = Path.of("src/main/resources");

    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aBetterBaseNeverDoesLess() {
        for (BrewBase b : BrewBase.values()) {
            for (int g = 1; g <= 3; g++) {
                assertTrue(b.worth(g) >= b.worth(g - 1), b + " " + g);
            }
            assertTrue(b.worth(3) > b.worth(0), b.toString());
        }
    }

    @Test
    void whatIsInTheJugIsSavedAsItWas() {
        for (BrewBase b : BrewBase.values()) {
            for (int g = 0; g <= 3; g++) {
                BrewBase.Poured in = new BrewBase.Poured(b, g);
                assertTrue(in.pack() != 0);
                assertEquals(in, BrewBase.Poured.unpack(in.pack()));
            }
        }
        assertEquals(null, BrewBase.Poured.unpack(0));
    }

    @Test
    void anotherDrinkOnResinNeverGivesMoreThanTwo() {
        assertEquals(3600, BrewBase.steeped(3600, 0, 100));
        assertEquals(3600 + 1000, BrewBase.steeped(3600, 1000, 100));
        assertEquals(3600 + 400, BrewBase.steeped(3600, 1000, 40));
        assertEquals(7200, BrewBase.steeped(3600, 7200, 100));
    }

    @Test
    void onlyResinHoldsOilOnTheBlade() {
        assertEquals(20, BrewBase.coats(20, null));
        assertEquals(20, BrewBase.coats(20, new BrewBase.Poured(BrewBase.WINE, 3)));
        assertEquals(30, BrewBase.coats(20, new BrewBase.Poured(BrewBase.RESIN, 3)));
    }

    /** The promises of the table's growth: a bigger jug and more golden bubbles. */
    @Test
    void aRicherTableIsWorthIt() {
        assertEquals(BrewBase.JUG, BrewBase.room(0));
        for (int i = 1; i <= BrewSeals.RICHEST; i++) {
            assertTrue(BrewBase.room(i) > BrewBase.room(i - 1));
        }
        for (int i = 1; i <= BrewSeals.GOLDEN; i++) {
            assertTrue(BrewSeals.goldenPercent(i) > BrewSeals.goldenPercent(i - 1));
        }
        assertTrue(BrewSeals.goldenPercent(BrewSeals.GOLDEN) <= 50);
    }

    /** Every base has its recipe with a gathered powder (so the quality ceiling holds), its level, picture and model. */
    @Test
    void everyBaseCanBeBrewed() throws Exception {
        int last = 0;
        for (BrewBase b : BrewBase.values()) {
            JsonObject r = JsonParser.parseString(Files.readString(RES.resolve("data/mod_template/recipe/alchemy/" + b.id() + ".json"))).getAsJsonObject();
            assertEquals("mod_template:" + b.id(), r.getAsJsonObject("result").get("item").getAsString());
            assertTrue(r.getAsJsonArray("ingredients").size() <= 4, b.id());
            assertTrue(r.getAsJsonArray("ingredients").toString().contains("_powder"), b.id());
            assertTrue(r.getAsJsonArray("ingredients").toString().contains("mod_template:"), b.id());
            Integer level = Alchemy.LEVELS.get("mod_template:alchemy/" + b.id());
            assertNotNull(level, b.id());
            assertTrue(level > last, b.id());
            last = level;
            assertTrue(Files.exists(RES.resolve("assets/mod_template/models/item/" + b.id() + ".json")));
            assertTrue(Files.exists(RES.resolve("assets/mod_template/textures/item/" + b.id() + ".png")));
        }
    }
}
