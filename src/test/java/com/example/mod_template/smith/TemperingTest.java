package com.example.mod_template.smith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TemperingTest {

    @BeforeAll
    static void registries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aWeaponKeepsOneProperty() {
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        assertNull(Tempering.of(sword));
        assertTrue(Tempering.takes(sword));
        for (Tempering.Kind kind : Tempering.Kind.values()) {
            Tempering.quench(sword, kind);
            assertEquals(kind, Tempering.of(sword), "the last quench is the one that stays");
        }
        assertNull(Tempering.of(new ItemStack(Items.DIAMOND_SWORD)));
        assertFalse(Tempering.takes(new ItemStack(Items.BREAD)));
        assertFalse(Tempering.takes(ItemStack.EMPTY));
        assertNull(Tempering.Kind.byId("nothing"));
    }

    @Test
    void theQuenchIsNoOil() {
        assertNotEquals(SmithOil.KEY, Tempering.KEY);
        assertNotEquals(com.example.mod_template.alchemy.WeaponOil.KEY, Tempering.KEY);
    }

    @Test
    void thePropertyRests() {
        long at = 1000L + Tempering.COOLDOWN;
        assertTrue(Tempering.ready(null, 5));
        assertFalse(Tempering.ready(at, 1000));
        assertFalse(Tempering.ready(at, at - 1));
        assertTrue(Tempering.ready(at, at));
        assertTrue(Tempering.ready(900_000L, 40), "a clock set back does not lock it");
    }

    @Test
    void everyInfusionIsWhole() throws Exception {
        Path res = Path.of("src/main/resources");
        for (Tempering.Kind kind : Tempering.Kind.values()) {
            String id = "quench_infusion_" + kind.id();
            var recipe = JsonParser.parseString(Files.readString(res.resolve("data/mod_template/recipe/masterwork/" + id + ".json")))
                .getAsJsonObject();
            assertEquals("mod_template:" + id, recipe.getAsJsonObject("result").get("id").getAsString());
            assertTrue(recipe.get("level").getAsInt() >= 30, "royal materials are spent from level 30");
            assertTrue(Files.exists(res.resolve("assets/mod_template/models/item/" + id + ".json")));
            assertTrue(Files.exists(res.resolve("assets/mod_template/textures/item/" + id + ".png")));
        }
    }
}
