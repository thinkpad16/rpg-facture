package com.example.mod_template.profession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The masters' achievements: whole files, one tree, words in both languages, conditions the triggers understand. */
class MasterAdvancementsTest {

    private static final Path RES = Path.of("src/main/resources");
    private static final Path DIR = RES.resolve("data/mod_template/advancement");

    @BeforeAll
    static void registries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static JsonObject json(Path p) throws Exception {
        return JsonParser.parseString(Files.readString(p)).getAsJsonObject();
    }

    private static Map<String, JsonObject> all() throws Exception {
        Map<String, JsonObject> out = new TreeMap<>();
        try (Stream<Path> files = Files.walk(DIR)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".json")).toList()) {
                out.put("mod_template:" + DIR.relativize(p).toString().replace('\\', '/').replace(".json", ""), json(p));
            }
        }
        return out;
    }

    @Test
    void everyAchievementIsWholeAndReachable() throws Exception {
        Map<String, JsonObject> all = all();
        JsonObject uk = json(RES.resolve("assets/mod_template/lang/uk_ua.json"));
        JsonObject en = json(RES.resolve("assets/mod_template/lang/en_us.json"));
        Set<String> titles = new HashSet<>();
        Set<Deed> deeds = new HashSet<>();
        int roots = 0;
        for (Map.Entry<String, JsonObject> e : all.entrySet()) {
            String id = e.getKey();
            JsonObject a = e.getValue();
            Set<String> seen = new HashSet<>();
            for (JsonObject up = a; up.has("parent"); up = all.get(up.get("parent").getAsString())) {
                String parent = up.get("parent").getAsString();
                assertTrue(all.containsKey(parent), id + " hangs on the missing " + parent);
                assertTrue(seen.add(parent), id + " hangs on itself");
            }
            roots += a.has("parent") ? 0 : 1;
            JsonObject display = a.getAsJsonObject("display");
            assertTrue(AdvancementType.CODEC.parse(JsonOps.INSTANCE, display.get("frame")).result().isPresent(), id);
            assertFalse(display.get("announce_to_chat").getAsBoolean(), id + " talks in the chat");
            for (String part : new String[] {"title", "description"}) {
                String key = display.getAsJsonObject(part).get("translate").getAsString();
                assertTrue(uk.has(key) && en.has(key), key);
                assertTrue(!part.equals("title") || titles.add(uk.get(key).getAsString()), "a title twice: " + key);
            }
            ResourceLocation icon = ResourceLocation.parse(display.getAsJsonObject("icon").get("id").getAsString());
            assertTrue(icon.getNamespace().equals("minecraft") ? BuiltInRegistries.ITEM.containsKey(icon)
                : Files.exists(RES.resolve("assets/mod_template/models/item/" + icon.getPath() + ".json"))
                    // a model outlives a removed item, its name does not
                    && (uk.has("item.mod_template." + icon.getPath()) || uk.has("block.mod_template." + icon.getPath())), id + ": no item " + icon);
            for (Map.Entry<String, JsonElement> c : a.getAsJsonObject("criteria").entrySet()) {
                JsonObject criterion = c.getValue().getAsJsonObject();
                JsonElement with = criterion.get("conditions");
                switch (criterion.get("trigger").getAsString()) {
                    case "mod_template:deed" ->
                        deeds.add(MasterTriggers.DeedTrigger.Instance.CODEC.parse(JsonOps.INSTANCE, with).getOrThrow().deed());
                    case "mod_template:profession_level" ->
                        MasterTriggers.LevelTrigger.Instance.CODEC.parse(JsonOps.INSTANCE, with).getOrThrow();
                    default -> throw new AssertionError(id + " waits for " + criterion);
                }
            }
        }
        assertEquals(1, roots);
        assertTrue(all.size() >= 40, "only " + all.size());
        for (Deed deed : Deed.values()) {
            assertTrue(uk.has(deed.translationKey()) && en.has(deed.translationKey()), deed.translationKey());
        }
        assertTrue(deeds.size() >= 15, "few deeds have an achievement: " + deeds);
    }

    /** Every deed is counted somewhere in the code. */
    @Test
    void everyDeedIsCounted() throws Exception {
        StringBuilder code = new StringBuilder();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                code.append(Files.readString(p));
            }
        }
        for (Deed deed : Deed.values()) {
            assertTrue(code.indexOf("Deed." + deed.name() + ".done(") >= 0, deed + " is never counted");
        }
    }

    @Test
    void levelsAreMetOnlyWhenTheyAreThere() {
        PlayerProfessions data = new PlayerProfessions();
        var any = new MasterTriggers.LevelTrigger.Instance(Optional.empty(), Optional.empty(), 0, 0, 1);
        var cook50 = new MasterTriggers.LevelTrigger.Instance(Optional.empty(), Optional.of("cook"), 50, 0, 1);
        assertFalse(any.met(data), "nothing is taken up yet");
        data.choose(Profession.COOK);
        assertTrue(any.met(data));
        assertFalse(cook50.met(data));
        data.setLevel(Profession.COOK, 50);
        assertTrue(cook50.met(data));
        assertFalse(new MasterTriggers.LevelTrigger.Instance(Optional.empty(), Optional.of("miner"), 0, 0, 1).met(data));
        assertFalse(new MasterTriggers.LevelTrigger.Instance(Optional.empty(), Optional.empty(), 0, 1, 1).met(data));
    }
}
