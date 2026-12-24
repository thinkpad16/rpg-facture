package com.example.mod_template.research;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Every alchemist's journal: what they discovered and what they tried. */
public final class Journals extends SavedData {

    private static final Factory<Journals> FACTORY = new Factory<>(Journals::new, Journals::load, null);
    /** Tries kept for each discovery: the oldest are forgotten. */
    static final int KEPT = 8;

    /** One player's journal. */
    static final class Journal {
        final Set<String> known = new HashSet<>();
        final Map<String, List<Mix>> tries = new HashMap<>();
    }

    private final Map<UUID, Journal> all = new HashMap<>();

    public static Journals get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "mod_template_research");
    }

    Journal of(UUID who) {
        return all.computeIfAbsent(who, u -> new Journal());
    }

    public boolean knows(UUID who, String recipe) {
        return of(who).known.contains(recipe);
    }

    /** The last tries of a discovery not made yet, the oldest first. */
    public List<Mix> triesOf(UUID who, String recipe) {
        return List.copyOf(of(who).tries.getOrDefault(recipe, List.of()));
    }

    void learn(UUID who, String recipe) {
        of(who).known.add(recipe);
        of(who).tries.remove(recipe);
        setDirty();
    }

    void note(UUID who, String recipe, Mix mix) {
        List<Mix> list = of(who).tries.computeIfAbsent(recipe, r -> new ArrayList<>());
        list.add(mix);
        while (list.size() > KEPT) {
            list.remove(0);
        }
        setDirty();
    }

    private static Journals load(CompoundTag tag, HolderLookup.Provider registries) {
        Journals j = new Journals();
        for (Tag t : tag.getList("players", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) t;
            Journal mine = j.of(one.getUUID("id"));
            one.getList("known", Tag.TAG_STRING).forEach(s -> mine.known.add(s.getAsString()));
            CompoundTag tries = one.getCompound("tries");
            for (String recipe : tries.getAllKeys()) {
                int[] flat = tries.getIntArray(recipe);
                List<Mix> list = new ArrayList<>();
                for (int i = 0; i + 4 < flat.length; i += 5) {
                    list.add(new Mix(flat[i], flat[i + 1], flat[i + 2], flat[i + 3], flat[i + 4]));
                }
                mine.tries.put(recipe, list);
            }
        }
        return j;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag players = new ListTag();
        all.forEach((id, j) -> {
            if (j.known.isEmpty() && j.tries.isEmpty()) {
                return;
            }
            CompoundTag one = new CompoundTag();
            one.putUUID("id", id);
            ListTag known = new ListTag();
            j.known.forEach(r -> known.add(StringTag.valueOf(r)));
            one.put("known", known);
            CompoundTag tries = new CompoundTag();
            j.tries.forEach((recipe, list) -> tries.putIntArray(recipe,
                list.stream().flatMapToInt(m -> java.util.stream.IntStream.of(m.a(), m.b(), m.c(), m.right(), m.near())).toArray()));
            one.put("tries", tries);
            players.add(one);
        });
        tag.put("players", players);
        return tag;
    }
}
