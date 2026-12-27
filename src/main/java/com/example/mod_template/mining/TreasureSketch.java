package com.example.mod_template.mining;

import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * The shores drawn on a treasure map before anybody walked there. The game draws them at once and holds the server for
 * half a second; here the biomes are read by the threads that make the world, and only the paint goes on the server's.
 */
final class TreasureSketch {

    private static final int SIZE = 128;
    /** Blocks in one dot of the map: its scale is 2. A biome cell is just as wide. */
    private static final int DOT = 4;

    private TreasureSketch() {
    }

    static void draw(ServerLevel level, ItemStack map) {
        MapItemSavedData data = MapItem.getSavedData(map, level);
        if (data != null) {
            water(level, data.centerX, data.centerZ).thenAcceptAsync(water -> paint(data, water), level.getServer());
        }
    }

    /** Which dots of the map are water. */
    static CompletableFuture<boolean[]> water(ServerLevel level, int centerX, int centerZ) {
        var biomes = level.getChunkSource().getGenerator().getBiomeSource();
        var climate = level.getChunkSource().randomState().sampler();
        int x0 = centerX / DOT - SIZE / 2;
        int z0 = centerZ / DOT - SIZE / 2;
        return CompletableFuture.supplyAsync(() -> {
            boolean[] water = new boolean[SIZE * SIZE];
            for (int z = 0; z < SIZE; z++) {
                for (int x = 0; x < SIZE; x++) {
                    water[z * SIZE + x] = biomes.getNoiseBiome(x0 + x, 0, z0 + z, climate).is(BiomeTags.WATER_ON_MAP_OUTLINES);
                }
            }
            return water;
        }, Util.backgroundExecutor());
    }

    /** A brown shore, orange water by it and waves further out. What a player has already walked over is left as it is. */
    static void paint(MapItemSavedData data, boolean[] water) {
        for (int z = 1; z < SIZE - 1; z++) {
            for (int x = 1; x < SIZE - 1; x++) {
                int near = 0;
                for (int d = 0; d < 9; d++) {
                    near += d != 4 && water[(z + d / 3 - 1) * SIZE + x + d % 3 - 1] ? 1 : 0;
                }
                MapColor color = MapColor.NONE;
                MapColor.Brightness tone = MapColor.Brightness.LOWEST;
                if (!water[z * SIZE + x]) {
                    if (near > 0) {
                        color = MapColor.COLOR_BROWN;
                        tone = near > 3 ? MapColor.Brightness.NORMAL : MapColor.Brightness.LOWEST;
                    }
                } else if (near < 8) {
                    color = MapColor.COLOR_ORANGE;
                    tone = near > 5 ? MapColor.Brightness.NORMAL : MapColor.Brightness.LOW;
                } else if (z % 4 == 0 && (x + z) % 8 < 5) {
                    color = MapColor.COLOR_ORANGE;
                    tone = MapColor.Brightness.LOW;
                }
                if (color != MapColor.NONE && data.colors[z * SIZE + x] == 0) {
                    data.setColor(x, z, color.getPackedId(tone));
                }
            }
        }
    }
}
