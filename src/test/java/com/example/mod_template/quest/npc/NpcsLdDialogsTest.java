package com.example.mod_template.quest.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.quest.Quest;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.ledok.npcsld.NpcsLd;
import net.ledok.npcsld.dialog.DialogGraph;
import net.ledok.npcsld.dialog.GraphValidator;
import net.ledok.npcsld.dialog.action.Action;
import net.ledok.npcsld.dialog.action.GiveItemAction;
import net.ledok.npcsld.npc.NpcPreset;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** NPCs_LD itself reads and checks the mentors' dialogs and presets; the mod finds the tasks and rewards in them. */
class NpcsLdDialogsTest {

    private static RegistryOps<JsonElement> ops;
    private static final Map<String, DialogGraph> DIALOGS = new HashMap<>();

    @BeforeAll
    static void read() throws IOException {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        NpcsLd.bootstrapTypes();
        new NpcsLdMentors().register();
        ops = RegistryOps.create(JsonOps.INSTANCE, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        for (Path p : files("npc_dialogs")) {
            // the mod's own items are not registered in a test; QuestStoriesTest looks after their names
            String text = Files.readString(p).replaceAll("\"item\": \"mod_template:[a-z0-9_]+\"", "\"item\": \"minecraft:stone\"");
            DIALOGS.put(p.getFileName().toString().replace(".json", ""), DialogGraph.CODEC.parse(ops, JsonParser.parseString(text)).getOrThrow());
        }
    }

    @Test
    void npcsLdFindsNoFaults() throws IOException {
        List<String> faults = new ArrayList<>();
        DIALOGS.forEach((name, graph) -> GraphValidator.validate(graph).forEach(f -> faults.add(name + " " + f)));
        for (Path p : files("npc_presets")) {
            NpcPreset preset = NpcPreset.CODEC.parse(ops, JsonParser.parseString(Files.readString(p))).getOrThrow();
            assertTrue(preset.npc().dialog().isPresent(), p + " has a dialog");
        }
        assertEquals(List.of(), faults.subList(0, Math.min(12, faults.size())), faults.size() + " faults");
    }

    @Test
    void everyQuestIsRewardedInItsDialog() throws IOException {
        int quests = 0;
        for (Path dir : files("profession_quest")) {
            for (Path p : list(dir)) {
                Quest q = Quest.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(p))).getOrThrow();
                List<Action> accept = NpcsLdDialogs.after(DIALOGS.get(q.mentor()), q.id(), "accept", 0);
                assertNotNull(accept, q.id() + " can be taken");
                assertTrue(accept.stream().allMatch(NpcsLdMentors.QuestTask.class::isInstance), q.id() + ": only tasks follow accept");
                int last = q.parts().size();
                for (int part = 1; part <= last; part++) {
                    List<Action> then = NpcsLdDialogs.after(DIALOGS.get(q.mentorOf(part - 1)), q.id(), "hand_in", part);
                    assertNotNull(then, q.id() + " part " + part + " can be handed in");
                    boolean gift = then.stream().anyMatch(a -> a instanceof GiveItemAction || a instanceof NpcsLdMentors.CoinsGift);
                    assertEquals(part == last, gift, q.id() + " part " + part + ": the reward comes at the end, and only there");
                    for (Action a : then) {
                        if (a instanceof NpcsLdMentors.QuestTask t) {
                            assertTrue(t.quest().equals(q.id()) && t.task() <= q.parts().get(part).tasks().size(), q.id() + " " + t);
                        }
                    }
                }
                quests++;
            }
        }
        assertEquals(98, quests);
    }

    /** What «Save as» in the editor writes is read back the same: nothing of the quests is lost in the owner's copy. */
    @Test
    void anEditedCopyKeepsTheQuests() {
        DIALOGS.forEach((name, graph) -> {
            JsonElement saved = DialogGraph.CODEC.encodeStart(ops, graph).getOrThrow();
            DialogGraph copy = DialogGraph.CODEC.parse(ops, saved).getOrThrow();
            assertEquals(saved, DialogGraph.CODEC.encodeStart(ops, copy).getOrThrow(), name);
        });
    }

    private static List<Path> files(String folder) throws IOException {
        return list(Path.of("src/main/resources/data/mod_template", folder));
    }

    private static List<Path> list(Path dir) throws IOException {
        try (Stream<Path> all = Files.list(dir)) {
            return all.toList();
        }
    }
}
