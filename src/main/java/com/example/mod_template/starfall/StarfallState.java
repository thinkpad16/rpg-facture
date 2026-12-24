package com.example.mod_template.starfall;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/** Today's star: where, until when, and every block it brought, with what stood there before. Survives a restart. */
final class StarfallState extends SavedData {

    enum Stage {
        NONE, ANNOUNCED, FALLEN
    }

    private static final Factory<StarfallState> FACTORY = new Factory<>(StarfallState::new, StarfallState::load, null);

    Stage stage = Stage.NONE;
    /** The real day the star last fell (or was announced), so it falls once a day whatever the restarts. */
    long lastDay = Long.MIN_VALUE;
    BlockPos center = BlockPos.ZERO;
    int radius;
    /** Real time: when it falls ({@link Stage#ANNOUNCED}) or when the zone closes ({@link Stage#FALLEN}). */
    long at;
    @Nullable
    BlockPos heart;
    final Map<BlockPos, BlockState> placed = new LinkedHashMap<>();

    static StarfallState get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "mod_template_starfall");
    }

    private static StarfallState load(CompoundTag tag, HolderLookup.Provider registries) {
        StarfallState s = new StarfallState();
        try {
            s.stage = Stage.valueOf(tag.getString("stage"));
        } catch (IllegalArgumentException e) {
            s.stage = Stage.NONE;
        }
        s.lastDay = tag.getLong("day");
        s.center = BlockPos.of(tag.getLong("center"));
        s.radius = tag.getInt("radius");
        s.at = tag.getLong("at");
        s.heart = tag.contains("heart") ? BlockPos.of(tag.getLong("heart")) : null;
        var blocks = registries.lookupOrThrow(Registries.BLOCK);
        for (Tag t : tag.getList("placed", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) t;
            s.placed.put(BlockPos.of(one.getLong("pos")), NbtUtils.readBlockState(blocks, one.getCompound("was")));
        }
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putString("stage", stage.name());
        tag.putLong("day", lastDay);
        tag.putLong("center", center.asLong());
        tag.putInt("radius", radius);
        tag.putLong("at", at);
        if (heart != null) {
            tag.putLong("heart", heart.asLong());
        }
        ListTag list = new ListTag();
        placed.forEach((pos, was) -> {
            CompoundTag one = new CompoundTag();
            one.putLong("pos", pos.asLong());
            one.put("was", NbtUtils.writeBlockState(was));
            list.add(one);
        });
        tag.put("placed", list);
        return tag;
    }
}
