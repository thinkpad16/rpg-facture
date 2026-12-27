package com.example.mod_template.quest;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/** Where each mentor was last seen, so the menu can tell the way. Kept with the world, like the mentors themselves. */
public final class Mentors extends SavedData {

    /** @param dialog the NPCs_LD dialog they spoke with last (the owner may have given them another) */
    public record Seen(UUID entity, GlobalPos pos, String dialog) {
    }

    private static final Factory<Mentors> FACTORY = new Factory<>(Mentors::new, Mentors::load, null);
    private final Map<String, Seen> seen = new TreeMap<>();

    public static Mentors get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "mod_template_mentors");
    }

    public Map<String, Seen> all() {
        return Collections.unmodifiableMap(seen);
    }

    public void see(String mentor, UUID entity, GlobalPos pos, String dialog) {
        Seen now = new Seen(entity, pos, dialog);
        if (!now.equals(seen.put(mentor, now))) {
            setDirty();
        }
    }

    public boolean forget(String mentor) {
        boolean known = seen.remove(mentor) != null;
        if (known) {
            setDirty();
        }
        return known;
    }

    /** Which mentor this is, null when it is none we know. */
    @Nullable
    public String of(UUID entity) {
        for (Map.Entry<String, Seen> s : seen.entrySet()) {
            if (s.getValue().entity().equals(entity)) {
                return s.getKey();
            }
        }
        return null;
    }

    /** «120 64 -300», empty when nobody knows. */
    public String where(String mentor) {
        Seen s = seen.get(mentor);
        return s == null ? "" : s.pos().pos().getX() + " " + s.pos().pos().getY() + " " + s.pos().pos().getZ();
    }

    private static Mentors load(CompoundTag tag, HolderLookup.Provider registries) {
        Mentors m = new Mentors();
        for (String key : tag.getAllKeys()) {
            CompoundTag one = tag.getCompound(key);
            GlobalPos.CODEC.parse(NbtOps.INSTANCE, one.get("pos")).result()
                .ifPresent(pos -> m.seen.put(key, new Seen(one.getUUID("id"), pos, one.getString("dialog"))));
        }
        return m;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        seen.forEach((key, s) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("id", s.entity());
            one.putString("dialog", s.dialog());
            GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, s.pos()).result().ifPresent(pos -> one.put("pos", pos));
            tag.put(key, one);
        });
        return tag;
    }
}
