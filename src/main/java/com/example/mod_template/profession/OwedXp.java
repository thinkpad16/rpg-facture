package com.example.mod_template.profession;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Experience earned by work that finished while its owner was away (a bunch dried on the rack). It is kept with the
 * world, not with the block, so breaking the block or somebody else taking the goods does not lose it, and it is paid
 * once, when the owner next joins. A profession given up in the meantime is paid nothing, like any other work in it.
 */
public final class OwedXp extends SavedData {

    private static final Factory<OwedXp> FACTORY = new Factory<>(OwedXp::new, OwedXp::load, null);

    private final Map<UUID, Map<String, Integer>> owed = new HashMap<>();

    public static OwedXp get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "mod_template_owed_xp");
    }

    /** Pays now when the owner is here, otherwise keeps the reward until they come. */
    public static void award(MinecraftServer server, UUID owner, Profession profession, int xp) {
        ServerPlayer here = server.getPlayerList().getPlayer(owner);
        if (here != null) {
            ProfessionXp.award(here, profession, xp);
        } else {
            get(server).owe(owner, profession, xp);
        }
    }

    static void joined(ServerPlayer player) {
        get(player.server).take(player.getUUID()).forEach((id, xp) -> {
            Profession profession = Profession.byId(id);
            if (profession != null) {
                ProfessionXp.award(player, profession, xp);
            }
        });
    }

    public void owe(UUID owner, Profession profession, int xp) {
        if (xp > 0) {
            owed.computeIfAbsent(owner, k -> new HashMap<>()).merge(profession.id(), xp, Integer::sum);
            setDirty();
        }
    }

    /** What the owner is owed, by profession id; asked again it is empty. */
    public Map<String, Integer> take(UUID owner) {
        Map<String, Integer> mine = owed.remove(owner);
        if (mine == null) {
            return Map.of();
        }
        setDirty();
        return mine;
    }

    public static OwedXp load(CompoundTag tag, HolderLookup.Provider registries) {
        OwedXp data = new OwedXp();
        for (String owner : tag.getAllKeys()) {
            CompoundTag row = tag.getCompound(owner);
            Map<String, Integer> mine = new HashMap<>();
            for (String profession : row.getAllKeys()) {
                mine.put(profession, row.getInt(profession));
            }
            data.owed.put(UUID.fromString(owner), mine);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        owed.forEach((owner, mine) -> {
            CompoundTag row = new CompoundTag();
            mine.forEach(row::putInt);
            tag.put(owner.toString(), row);
        });
        return tag;
    }
}
