package com.example.mod_template.quest;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.profession.Profession;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.Nullable;

/** All quests of the datapacks, by id. A broken file is named in the log and left out; the others work. */
public final class Quests {

    private static final String FOLDER = "profession_quest";
    private static volatile Map<String, Quest> all = Map.of();

    private Quests() {
    }

    public static void init() {
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return ModTemplate.id(FOLDER);
            }

            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                Map<String, Quest> read = new TreeMap<>();
                manager.listResources(FOLDER, id -> id.getPath().endsWith(".json")).forEach((id, res) -> read(id, res, read));
                all = new LinkedHashMap<>(read);
                ModTemplate.LOGGER.info("{} mentor quests", all.size());
            }
        });
    }

    private static void read(ResourceLocation file, Resource res, Map<String, Quest> into) {
        try (Reader reader = res.openAsReader()) {
            JsonElement json = JsonParser.parseReader(reader);
            Quest quest = Quest.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
            if (quest.parts().isEmpty() || quest.parts().stream().anyMatch(p -> p.tasks().isEmpty())) {
                throw new IllegalArgumentException("a part without tasks");
            }
            into.put(quest.id(), quest);
        } catch (Exception e) {
            ModTemplate.LOGGER.error("The quest {} cannot be read: {}", file, e.getMessage());
        }
    }

    @Nullable
    public static Quest get(String id) {
        return all.get(id);
    }

    @Nullable
    public static Quest get(Profession profession, Quest.Kind kind, int number) {
        return all.get(Quest.id(profession, kind, number));
    }

    public static Collection<Quest> all() {
        return all.values();
    }

    public static List<String> ids() {
        return new ArrayList<>(all.keySet());
    }

    public static List<String> mentors() {
        return all.values().stream().map(Quest::mentor).distinct().sorted().toList();
    }

    /** For tests and the quests made before a world is there. */
    static void set(Map<String, Quest> quests) {
        all = Map.copyOf(quests);
    }
}
