package com.example.mod_template.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.profession.Profession;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Everything tools/quests/build_quests.py made: whole, speaking both languages, and asking for nothing that is not there. */
class QuestStoriesTest {

    private static final Path DATA = Path.of("src/main/resources/data/mod_template");
    private static final Path ASSETS = Path.of("src/main/resources/assets/mod_template");
    private static final Map<String, Quest> QUESTS = new TreeMap<>();

    @BeforeAll
    static void read() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        for (Path p : files(DATA.resolve("profession_quest"))) {
            Quest q = Quest.CODEC.parse(JsonOps.INSTANCE, json(p)).getOrThrow();
            QUESTS.put(q.id(), q);
            assertTrue(p.toString().replace('\\', '/').endsWith(q.id() + ".json"), p + " is " + q.id());
        }
    }

    private static List<Path> files(Path dir) {
        try (Stream<Path> all = Files.walk(dir)) {
            return all.filter(p -> p.toString().endsWith(".json")).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static JsonObject json(Path p) {
        try {
            return JsonParser.parseString(Files.readString(p)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Sleeping through the night ends the rain, so rain at dawn hardly ever comes on a server. */
    @Test
    void nothingWaitsForRainAtAnHour() {
        for (Quest q : QUESTS.values()) {
            for (Quest.Part part : q.parts()) {
                for (Quest.Task t : part.tasks()) {
                    Place w = t.where();
                    assertTrue(w.time().isEmpty() || w.weather().isEmpty() || w.weather().equals("clear"), q.id());
                }
            }
        }
    }

    @Test
    void everyProfessionHasItsWholeStory() {
        for (Profession p : Profession.values()) {
            List<String> want = new ArrayList<>(List.of("entry"));
            for (int i = 1; i <= 5; i++) {
                want.add("gate_" + i);
                want.add("rank_" + i);
            }
            for (int i = 1; i <= 3; i++) {
                want.add("master_" + i);
            }
            for (String name : want) {
                assertTrue(QUESTS.containsKey(p.id() + "/" + name), p.id() + "/" + name);
            }
        }
    }

    @Test
    void everythingHasWordsAndCanBeDone() {
        JsonObject uk = json(ASSETS.resolve("lang/uk_ua.json"));
        JsonObject en = json(ASSETS.resolve("lang/en_us.json"));
        List<String> faults = new ArrayList<>();
        for (Quest q : QUESTS.values()) {
            String key = "quest.mod_template." + q.id().replace('/', '.');
            List<String> keys = new ArrayList<>(List.of(key, "npc.mod_template." + q.mentor()));
            Set<String> seen = new HashSet<>();
            for (int p = 0; p < q.parts().size(); p++) {
                if (!seen.add("part" + p) || q.parts().get(p).tasks().isEmpty()) {
                    faults.add(q.id() + " has an empty part");
                }
                for (int i = 0; i < q.parts().get(p).tasks().size(); i++) {
                    Quest.Task t = q.parts().get(p).tasks().get(i);
                    keys.add(key + "." + (p + 1) + "." + (i + 1));
                    if (t.type() == Quest.TaskType.FIND) {
                        keys.add("item.mod_template.quest." + t.find());
                        keys.add("item.mod_template.quest." + t.find() + ".desc");
                        if (t.look() <= 0) {
                            faults.add(q.id() + ": " + t.find() + " has no picture");
                        }
                    }
                    if (q.kind() == Quest.Kind.ENTRY && t.deed().isPresent()) {
                        faults.add(q.id() + " asks a stranger for the craft itself");
                    }
                    if (t.type() == Quest.TaskType.DEED && t.deed().orElseThrow().name().matches("DISTILLED|TRANSMUTED|POLISHED")) {
                        faults.add(q.id() + " needs a talent the player may not have");
                    }
                    for (String s : t.items()) {
                        if (!s.startsWith("#") && !there(s)) {
                            faults.add(q.id() + " asks for unknown " + s);
                        }
                    }
                }
            }
            for (String k : keys) {
                if (!uk.has(k) || !en.has(k)) {
                    faults.add("no words for " + k);
                }
            }
        }
        assertEquals(List.of(), faults);
    }

    /** The alchemist's story goes through the whole craft: brewing, the lamp, elixirs, the spring, the secrets, the atlas. */
    @Test
    void theAlchemistLearnsTheWholeCraft() {
        Set<String> asked = new HashSet<>();
        for (Quest q : QUESTS.values()) {
            if (q.profession() == Profession.ALCHEMIST) {
                for (Quest.Part part : q.parts()) {
                    part.tasks().forEach(t -> t.deed().ifPresent(d -> asked.add(d.name())));
                }
            }
        }
        for (String deed : List.of("BREWED", "ETHERS", "ELIXIRS", "SPRINGS", "SECRETS", "LEARNED", "RESEARCHED", "PERFECT")) {
            assertTrue(asked.contains(deed), deed + " is asked by nobody");
        }
    }

    private static boolean there(String item) {
        ResourceLocation id = ResourceLocation.parse(item);
        return id.getNamespace().equals("minecraft") ? BuiltInRegistries.ITEM.containsKey(id)
            : Files.exists(ASSETS.resolve("models/item/" + id.getPath() + ".json"));
    }

    @Test
    void dialogsSpeakOnlyOfWhatIsThere() throws IOException {
        JsonObject uk = json(DATA.resolve("npc_lang/uk_ua.json"));
        JsonObject en = json(DATA.resolve("npc_lang/en_us.json"));
        assertEquals(uk.keySet(), en.keySet());
        Pattern word = Pattern.compile("\\{t:([A-Za-z0-9_.\\-]+)}");
        List<String> faults = new ArrayList<>();
        Set<String> accepted = new HashSet<>();
        Set<String> handed = new HashSet<>();
        for (Path p : files(DATA.resolve("npc_dialogs"))) {
            String text = Files.readString(p);
            for (Matcher m = word.matcher(text); m.find();) {
                if (!uk.has(m.group(1))) {
                    faults.add(p.getFileName() + ": no words " + m.group(1));
                }
            }
            for (JsonObject node : nodes(json(p))) {
                List<JsonObject> asks = new ArrayList<>();
                if (node.has("condition")) {
                    asks.add(node.getAsJsonObject("condition"));
                }
                if (node.has("actions")) {
                    JsonArray all = node.getAsJsonArray("actions");
                    all.forEach(a -> asks.add(a.getAsJsonObject().getAsJsonObject("action")));
                }
                for (JsonObject a : asks) {
                    if (a.get("type").getAsString().equals("npcs_ld:give_item") && !there(a.get("item").getAsString())) {
                        faults.add(p.getFileName() + " gives unknown " + a.get("item"));
                    }
                    if (!a.has("quest")) {
                        continue;
                    }
                    Quest q = QUESTS.get(a.get("quest").getAsString());
                    if (q == null || a.has("part") && a.get("part").getAsInt() > q.parts().size()) {
                        faults.add(p.getFileName() + " asks for " + a);
                    } else if (a.has("do") && a.get("do").getAsString().equals("accept")) {
                        accepted.add(q.id());
                    } else if (a.has("state") && a.get("state").getAsString().equals("ready")) {
                        handed.add(q.id() + " " + a.get("part").getAsInt());
                    }
                }
            }
        }
        for (Quest q : QUESTS.values()) {
            if (!accepted.contains(q.id())) {
                faults.add(q.id() + " cannot be taken");
            }
            for (int i = 1; i <= q.parts().size(); i++) {
                if (!handed.contains(q.id() + " " + i)) {
                    faults.add(q.id() + " part " + i + " cannot be handed in");
                }
            }
            if (!Files.exists(DATA.resolve("npc_presets/" + q.mentor() + ".json"))) {
                faults.add("no preset for " + q.mentor());
            }
        }
        assertEquals(List.of(), faults);
    }

    /** The nodes of a dialog with those inside its groups. */
    private static List<JsonObject> nodes(JsonObject graph) {
        List<JsonObject> all = new ArrayList<>();
        for (JsonElement n : graph.getAsJsonArray("nodes")) {
            all.add(n.getAsJsonObject());
            if (n.getAsJsonObject().has("graph")) {
                all.addAll(nodes(n.getAsJsonObject().getAsJsonObject("graph")));
            }
        }
        return all;
    }
}
