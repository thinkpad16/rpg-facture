package com.example.mod_template.mining;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

/**
 * The nearest treasure for a letter in a bottle, looked for a little at a time. The game's own search answers at once and
 * holds the whole server for as long as it takes (about two seconds); this one spends a few milliseconds a tick.
 */
final class TreasureHunt {

    private static final long BUDGET = 4_000_000L;
    private static final Map<UUID, TreasureHunt> RUNNING = new LinkedHashMap<>();

    private record Spot(ChunkPos chunk, Structure structure, StructurePlacement placement) {
    }

    private final ServerLevel level;
    private final List<Spot> spots = new ArrayList<>();
    private int next;
    private BlockPos found;

    private TreasureHunt(ServerLevel level, BlockPos from, int reach) {
        this.level = level;
        if (!level.getServer().getWorldData().worldGenOptions().generateStructures()) {
            return;
        }
        ChunkPos at = new ChunkPos(from);
        var state = level.getChunkSource().getGeneratorState();
        for (Holder<Structure> h : level.registryAccess().registryOrThrow(Registries.STRUCTURE).getTagOrEmpty(PanFinds.TREASURES)) {
            for (StructurePlacement placement : state.getPlacementsForStructure(h)) {
                if (!(placement instanceof RandomSpreadStructurePlacement)) {
                    continue;
                }
                for (int x = at.x - reach; x <= at.x + reach; x++) {
                    for (int z = at.z - reach; z <= at.z + reach; z++) {
                        if (placement.isStructureChunk(state, x, z)) {
                            spots.add(new Spot(new ChunkPos(x, z), h.value(), placement));
                        }
                    }
                }
            }
        }
        spots.sort(Comparator.comparingInt(s -> s.chunk.distanceSquared(at)));
    }

    static void init() {
        ServerTickEvents.END_SERVER_TICK.register(TreasureHunt::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> RUNNING.clear());
    }

    /** Begins a search for the player; false when one is already going. */
    static boolean start(ServerPlayer player, int reach) {
        if (RUNNING.containsKey(player.getUUID())) {
            return false;
        }
        RUNNING.put(player.getUUID(), new TreasureHunt(player.serverLevel(), player.blockPosition(), reach));
        return true;
    }

    /** One search at a time gets the tick's few milliseconds: first come, first served. */
    static void tick(MinecraftServer server) {
        var it = RUNNING.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
            if (player == null) {
                it.remove();
                continue;
            }
            if (e.getValue().step()) {
                it.remove();
                PanFinds.read(player, e.getValue().level, e.getValue().found);
            }
            return;
        }
    }

    static boolean running(ServerPlayer player) {
        return RUNNING.containsKey(player.getUUID());
    }

    /** Looks at places, nearest first, until the time is up; true when the search is over. */
    private boolean step() {
        long until = System.nanoTime() + BUDGET;
        while (next < spots.size()) {
            Spot s = spots.get(next++);
            var structures = level.structureManager();
            if (structures.checkStructurePresence(s.chunk, s.structure, s.placement, true) != StructureCheckResult.START_NOT_PRESENT) {
                ChunkAccess chunk = level.getChunk(s.chunk.x, s.chunk.z, ChunkStatus.STRUCTURE_STARTS);
                StructureStart start = structures.getStartForStructure(SectionPos.bottomOf(chunk), s.structure, chunk);
                // a treasure that another map already shows is left to its owner
                if (start != null && start.isValid() && start.canBeReferenced()) {
                    structures.addReference(start);
                    found = s.placement.getLocatePos(start.getChunkPos());
                    return true;
                }
            }
            if (System.nanoTime() > until) {
                return false;
            }
        }
        return true;
    }
}
