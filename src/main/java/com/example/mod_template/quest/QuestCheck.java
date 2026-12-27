package com.example.mod_template.quest;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.quest.npc.MentorNpcs;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;

/** Looks through all quests for what could not be done on this server: unknown things, monsters, or missing chapters. */
public final class QuestCheck {

    private QuestCheck() {
    }

    public static List<String> faults(MinecraftServer server) {
        List<String> out = new ArrayList<>();
        for (Quest q : Quests.all()) {
            for (int p = 0; p < q.parts().size(); p++) {
                List<Quest.Task> tasks = q.parts().get(p).tasks();
                for (int i = 0; i < tasks.size(); i++) {
                    Quest.Task t = tasks.get(i);
                    String at = q.id() + ", частина " + (p + 1) + ", завдання " + (i + 1) + ": ";
                    if (t.type() == Quest.TaskType.DEED && t.deed().isEmpty()) {
                        out.add(at + "не сказано, що робити");
                    }
                    if (t.type() == Quest.TaskType.FIND && t.find().isEmpty()) {
                        out.add(at + "не сказано, що шукати");
                    }
                    if (t.type() == Quest.TaskType.BRING && t.items().stream().noneMatch(s -> known(BuiltInRegistries.ITEM, s))) {
                        out.add(at + "немає жодного з предметів " + t.items());
                    }
                    if (t.type() == Quest.TaskType.KILL && !t.mobs().isEmpty()
                        && t.mobs().stream().noneMatch(s -> known(BuiltInRegistries.ENTITY_TYPE, s))) {
                        out.add(at + "немає жодної з істот " + t.mobs());
                    }
                }
            }
            out.addAll(MentorNpcs.faults(server, q));
        }
        for (Profession p : Profession.values()) {
            for (int n = 1; n <= QuestConfig.get().gates.size(); n++) {
                if (Quests.get(p, Quest.Kind.GATE, n) == null) {
                    out.add(Quest.id(p, Quest.Kind.GATE, n) + ": квесту немає, поріг " + QuestConfig.get().gates.get(n - 1) + " не тримає");
                }
            }
        }
        return out;
    }

    private static <T> boolean known(Registry<T> registry, String s) {
        ResourceLocation id = ResourceLocation.tryParse(s.startsWith("#") ? s.substring(1) : s);
        if (id == null) {
            ModTemplate.LOGGER.warn("«{}» is not an id", s);
            return false;
        }
        return s.startsWith("#") ? registry.getTag(TagKey.create(registry.key(), id)).map(t -> t.size() > 0).orElse(false)
            : registry.containsKey(id);
    }
}
