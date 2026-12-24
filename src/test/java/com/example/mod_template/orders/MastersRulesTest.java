package com.example.mod_template.orders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.research.Mix;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** The masters' work: research hints, what the king asks from day to day, and the data of the four stations. */
final class MastersRulesTest {

    private static final Path RECIPES = Path.of("src/main/resources/data/mod_template/recipe");

    private static Map<String, JsonObject> recipes(String kind) throws IOException {
        Map<String, JsonObject> out = new TreeMap<>();
        try (Stream<Path> files = Files.list(RECIPES.resolve(kind))) {
            for (Path f : files.toList()) {
                out.put(f.getFileName().toString().replace(".json", ""), JsonParser.parseString(Files.readString(f)).getAsJsonObject());
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ research

    @Test
    void hintsCountEachPowderOnce() {
        Mix secret = new Mix(0, 0, 1, 3, 0);
        assertEquals(new Mix(0, 0, 1, 3, 0), Mix.tried(secret, 0, 0, 1));
        assertEquals(new Mix(0, 1, 0, 1, 2), Mix.tried(secret, 0, 1, 0));
        assertEquals(new Mix(1, 1, 1, 1, 0), Mix.tried(secret, 1, 1, 1), "one is in its place, the others belong nowhere");
        assertEquals(new Mix(2, 3, 0, 0, 1), Mix.tried(secret, 2, 3, 0));
        assertEquals(new Mix(4, 5, 3, 0, 0), Mix.tried(secret, 4, 5, 3));
    }

    @Test
    void everyAnswerIsFoundWithinTheTriesTheJournalKeeps() {
        int most = 0;
        for (int s = 0; s < 216; s++) {
            Mix secret = new Mix(s / 36, s / 6 % 6, s % 6, 3, 0);
            List<Mix> tries = new ArrayList<>();
            while (tries.isEmpty() || !tries.get(tries.size() - 1).solved()) {
                Mix next = null;
                for (int n = 0; n < 216 && next == null; n++) {
                    Mix guess = new Mix(n / 36, n / 6 % 6, n % 6, 3, 0);
                    next = tries.stream().allMatch(t -> Mix.tried(guess, t.a(), t.b(), t.c()).equals(t)) ? guess : null;
                }
                assertTrue(next != null, "the hints contradict each other for " + secret);
                tries.add(Mix.tried(secret, next.a(), next.b(), next.c()));
            }
            most = Math.max(most, tries.size());
        }
        assertTrue(most <= 8, "a careful alchemist needs " + most + " tries");
    }

    @Test
    void everyAlchemistHasTheirOwnAnswerThatStays() {
        Set<Mix> answers = new HashSet<>();
        for (int i = 0; i < 40; i++) {
            UUID who = new UUID(i * 7919L, i);
            Mix one = Mix.secret(1234L, who, "mod_template:research/moon_leap", 6);
            assertEquals(one, Mix.secret(1234L, who, "mod_template:research/moon_leap", 6));
            assertTrue(one.a() < 6 && one.b() < 6 && one.c() < 6);
            answers.add(one);
        }
        assertTrue(answers.size() > 25, "only " + answers.size() + " different answers for 40 players");
        assertNotEquals(Mix.secret(1234L, new UUID(1, 1), "a", 6), Mix.secret(1234L, new UUID(1, 1), "moon", 6));
    }

    // ------------------------------------------------------------------ the king's orders

    @Test
    void everyProfessionHasEnoughOrdersFromLevelThirty() throws IOException {
        Map<String, JsonObject> all = recipes("royal_order");
        for (Profession p : Profession.values()) {
            List<JsonObject> own = all.values().stream().filter(r -> r.get("profession").getAsString().equals(p.id())).toList();
            assertTrue(own.stream().filter(r -> r.get("level").getAsInt() <= 30).count() >= 2, p + " has nothing to do at 30");
            assertTrue(own.stream().filter(r -> r.get("level").getAsInt() >= RoyalOrders.SECOND).count() >= 3, p + " has too few rare orders");
            Set<String> rewards = new HashSet<>();
            own.forEach(r -> rewards.add(r.getAsJsonObject("result").get("id").getAsString()));
            assertEquals(2, rewards.size(), p + " gives " + rewards);
            for (JsonObject r : own) {
                boolean rare = r.get("level").getAsInt() >= RoyalOrders.SECOND;
                assertTrue(r.get("level").getAsInt() >= 30 && r.get("quality").getAsInt() <= 4 && r.get("quality").getAsInt() >= 1);
                assertEquals(rare, own.stream().filter(o -> o.get("level").getAsInt() >= RoyalOrders.SECOND)
                    .anyMatch(o -> o.getAsJsonObject("result").get("id").equals(r.getAsJsonObject("result").get("id"))));
            }
        }
    }

    @Test
    void theOrdersChangeAndEachComesWithinAMonth() throws IOException {
        List<ResourceLocation> miner = recipes("royal_order").keySet().stream().filter(k -> k.startsWith("miner"))
            .map(k -> ResourceLocation.fromNamespaceAndPath("mod_template", "royal_order/" + k)).toList();
        Set<ResourceLocation> seen = new HashSet<>();
        int same = 0;
        ResourceLocation last = null;
        for (long day = 20_000; day < 20_030; day++) {
            long d = day;
            ResourceLocation first = miner.stream().min(java.util.Comparator.comparingLong(id -> RoyalOrders.mix(d, id))).orElseThrow();
            same += first.equals(last) ? 1 : 0;
            last = first;
            seen.add(first);
        }
        assertTrue(seen.size() >= miner.size() - 2, "only " + seen.size() + " of " + miner.size() + " came first in a month");
        assertTrue(same <= 8, "the same order " + same + " days running");
    }

    // ------------------------------------------------------------------ data

    @Test
    void masteryHasFiveDearerRanksForEveryProfession() throws IOException {
        Map<String, JsonObject> all = recipes("mastery");
        for (Profession p : Profession.values()) {
            long last = 0;
            for (int rank = 1; rank <= PlayerProfessions.MAX_MASTERY; rank++) {
                JsonObject r = all.get(p.id() + "_" + rank);
                assertTrue(r != null, p + " " + rank);
                assertEquals(rank, r.get("level").getAsInt());
                assertTrue(r.get("xp").getAsLong() > last, p + " " + rank + " is no dearer than the one before");
                last = r.get("xp").getAsLong();
            }
        }
        assertEquals(Profession.values().length * PlayerProfessions.MAX_MASTERY, all.size());
    }

    @Test
    void royalWorksOpenFromThirtyAndTakeTheirOwnMaterials() throws IOException {
        for (Map.Entry<String, JsonObject> e : recipes("masterwork").entrySet()) {
            assertTrue(e.getValue().get("level").getAsInt() >= 30, e.getKey());
            boolean own = false;
            for (JsonElement part : e.getValue().getAsJsonArray("ingredients")) {
                JsonElement item = part.getAsJsonObject().getAsJsonObject("ingredient").get("item");
                own |= item != null && item.getAsString().startsWith("mod_template:");
            }
            assertTrue(own, e.getKey() + " takes nothing special");
        }
    }

    @Test
    void discoveriesSpreadOverTheLevelsAndOfferSixPowders() throws IOException {
        Map<String, JsonObject> all = recipes("research");
        assertEquals(12, all.size());
        all.forEach((name, r) -> {
            assertEquals(6, r.getAsJsonArray("ingredients").size(), name);
            assertTrue(r.getAsJsonObject("result").getAsJsonObject("components").has("minecraft:potion_contents"), name);
        });
        assertTrue(all.values().stream().map(r -> r.get("level").getAsInt()).distinct().count() == 12);
    }
}
