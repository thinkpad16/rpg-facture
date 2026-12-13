package com.example.mod_template.world;

import com.example.mod_template.bamboo.RpgBambooBlock;
import com.example.mod_template.bamboo.RpgBambooBlock.BambooSection;
import com.example.mod_template.bamboo.RpgBambooTier;
import com.example.mod_template.registry.ModBlocks;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.Map;

/**
 * Generates small scenic groves of multi-block segmented RPG Bamboo / Spirit Cane stalks
 * across Overworld jungles, rivers, swamps, ancient forests, and deep dry caves (fluid-free & structure-safe!).
 */
public class RpgBambooFeature extends Feature<RpgBambooConfig> {

    public RpgBambooFeature() {
        super(RpgBambooConfig.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<RpgBambooConfig> context) {
        RpgBambooConfig config = context.config();
        RpgBambooTier tier = RpgBambooTier.byId(config.tierId());
        if (tier == null) {
            return false;
        }

        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        float chance = tier.defaultSpawnChance();
        if (chance <= 0.0f || (chance < 1.0f && random.nextFloat() >= chance)) {
            return false;
        }

        RpgBambooBlock block = ModBlocks.bambooFor(tier);
        BlockPos origin = context.origin();
        int targetStalks = config.minStalks() + random.nextInt(Math.max(1, config.maxStalks() - config.minStalks() + 1));
        int placed = 0;

        for (int attempt = 0; attempt < targetStalks * 10 && placed < targetStalks; attempt++) {
            int dx = attempt == 0 ? 0 : random.nextInt(config.spreadRadius() * 2 + 1) - config.spreadRadius();
            int dz = attempt == 0 ? 0 : random.nextInt(config.spreadRadius() * 2 + 1) - config.spreadRadius();
            int x = origin.getX() + dx;
            int z = origin.getZ() + dz;
            if (!level.hasChunk(x >> 4, z >> 4)) {
                continue;
            }

            BlockPos groundAir = findFloorAir(level, x, origin.getY(), z, config.underground());
            if (groundAir == null) {
                continue;
            }
            if (!RpgBambooBlock.isValidGround(tier, level.getBlockState(groundAir.below()), level, groundAir.below())) {
                continue;
            }
            if (hasNearbyFluid(level, groundAir, config.underground() ? 2 : 1)) {
                continue;
            }
            if (config.underground() && isInsideOrNearStructure(level, groundAir)) {
                continue;
            }

            int desiredH = config.minHeight() + random.nextInt(Math.max(1, config.maxHeight() - config.minHeight() + 1));
            int availH = 0;
            for (int y = 0; y < desiredH; y++) {
                BlockPos p = groundAir.above(y);
                if (level.isOutsideBuildHeight(p.getY()) || !level.getBlockState(p).isAir() || !level.getFluidState(p).isEmpty()) {
                    break;
                }
                availH++;
            }
            if (availH < config.minHeight()) {
                continue;
            }

            placeStalk(level, block, groundAir, availH);
            placed++;
        }

        return placed > 0;
    }

    public static void placeStalk(WorldGenLevel level, RpgBambooBlock block, BlockPos basePos, int height) {
        for (int y = 0; y < height; y++) {
            BambooSection sec;
            if (height == 1) sec = BambooSection.SINGLE;
            else if (y == 0) sec = BambooSection.BASE;
            else if (y == height - 1) sec = BambooSection.CROWN;
            else sec = BambooSection.STEM;
            level.setBlock(basePos.above(y), block.defaultBlockState().setValue(RpgBambooBlock.SECTION, sec), Block.UPDATE_CLIENTS);
        }
    }

    private static BlockPos findFloorAir(WorldGenLevel level, int x, int startY, int z, boolean underground) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, startY, z);
        if (underground) {
            // Search down then up inside cavern pocket
            for (int dy = 0; dy <= 10; dy++) {
                p.set(x, startY - dy, z);
                if (!level.isOutsideBuildHeight(p.getY()) && level.getBlockState(p).isAir() && !level.getBlockState(p.below()).isAir()) {
                    return p.immutable();
                }
            }
            for (int dy = 1; dy <= 10; dy++) {
                p.set(x, startY + dy, z);
                if (!level.isOutsideBuildHeight(p.getY()) && level.getBlockState(p).isAir() && !level.getBlockState(p.below()).isAir()) {
                    return p.immutable();
                }
            }
            return null;
        }
        // Surface: scan ±5 around heightmap origin
        for (int dy = 4; dy >= -5; dy--) {
            p.set(x, startY + dy, z);
            if (!level.isOutsideBuildHeight(p.getY()) && level.getBlockState(p).isAir() && !level.getBlockState(p.below()).isAir()) {
                return p.immutable();
            }
        }
        return null;
    }

    private static boolean hasNearbyFluid(WorldGenLevel level, BlockPos center, int radius) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dy = -1; dy <= 2; dy++) {
            int y = center.getY() + dy;
            if (level.isOutsideBuildHeight(y)) continue;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    int x = center.getX() + dx;
                    int z = center.getZ() + dz;
                    if (!level.hasChunk(x >> 4, z >> 4)) continue;
                    p.set(x, y, z);
                    if (!level.getFluidState(p).isEmpty()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isInsideOrNearStructure(WorldGenLevel level, BlockPos pos) {
        ChunkAccess chunk = level.getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.STRUCTURE_REFERENCES, false);
        if (chunk == null || !chunk.hasAnyStructureReferences()) {
            return false;
        }
        for (Map.Entry<Structure, LongSet> entry : chunk.getAllReferences().entrySet()) {
            Structure structure = entry.getKey();
            for (long packed : entry.getValue()) {
                int scx = ChunkPos.getX(packed);
                int scz = ChunkPos.getZ(packed);
                if (!level.hasChunk(scx, scz)) {
                    if (pos.getY() <= 40) return true;
                    continue;
                }
                ChunkAccess startChunk = level.getChunk(scx, scz, ChunkStatus.STRUCTURE_STARTS, false);
                if (startChunk == null) continue;
                StructureStart start = startChunk.getStartForStructure(structure);
                if (start != null && start.isValid() && start.getBoundingBox().inflatedBy(5).isInside(pos)) {
                    return true;
                }
            }
        }
        return false;
    }
}
