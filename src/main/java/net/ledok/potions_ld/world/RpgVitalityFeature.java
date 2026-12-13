package net.ledok.potions_ld.world;

import net.ledok.potions_ld.registry.BlockRegistry;
import net.ledok.potions_ld.vitality.RpgVitalityBushBlock;
import net.ledok.potions_ld.vitality.RpgVitalityTier;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

/**
 * Spawns mature wild 3D RPG Vitality Bush patches across their native Overworld habitats,
 * strictly scaled by tier rarity and keeping clear of water/lava.
 */
public class RpgVitalityFeature extends Feature<RpgVitalityConfig> {

    public RpgVitalityFeature() {
        super(RpgVitalityConfig.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<RpgVitalityConfig> context) {
        RpgVitalityConfig config = context.config();
        RpgVitalityTier tier = RpgVitalityTier.byId(config.tierId());
        if (tier == null) {
            return false;
        }

        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        float spawnChance = tier.defaultSpawnChance();
        if (spawnChance <= 0.0f || (spawnChance < 1.0f && random.nextFloat() >= spawnChance)) {
            return false;
        }

        RpgVitalityBushBlock bushBlock = BlockRegistry.bushFor(tier);
        BlockState mature = bushBlock.defaultBlockState().setValue(RpgVitalityBushBlock.STAGE, 2);
        BlockPos origin = context.origin();

        int target = config.minCount() + random.nextInt(Math.max(1, config.maxCount() - config.minCount() + 1));
        int placed = 0;
        int spread = config.spreadRadius();

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int tries = config.underground() ? 48 : target * 8 + 8;

        for (int attempt = 0; attempt < tries && placed < target; attempt++) {
            int dx = attempt == 0 ? 0 : random.nextInt(spread * 2 + 1) - spread;
            int dz = attempt == 0 ? 0 : random.nextInt(spread * 2 + 1) - spread;
            int x = origin.getX() + dx;
            int z = origin.getZ() + dz;
            if (!level.hasChunk(x >> 4, z >> 4)) {
                continue;
            }

            int y;
            if (config.underground()) {
                int dy = attempt == 0 ? 0 : random.nextInt(spread * 2 + 1) - spread;
                y = origin.getY() + dy;
                if (level.isOutsideBuildHeight(y) || level.canSeeSky(cursor.set(x, y, z))) {
                    continue;
                }
            } else {
                y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (level.isOutsideBuildHeight(y)) {
                    continue;
                }
            }

            cursor.set(x, y, z);
            if (!canPlaceBushAt(level, cursor, tier)) {
                continue;
            }

            level.setBlock(cursor, mature, Block.UPDATE_CLIENTS);
            placed++;
        }

        return placed > 0;
    }

    private static boolean canPlaceBushAt(WorldGenLevel level, BlockPos pos, RpgVitalityTier tier) {
        if (!level.getBlockState(pos).isAir()) {
            return false;
        }
        if (!level.getFluidState(pos).isEmpty()) {
            return false;
        }
        BlockPos below = pos.below();
        if (!RpgVitalityBushBlock.isValidGround(tier, level.getBlockState(below), level, below)) {
            return false;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    int nx = pos.getX() + dx;
                    int ny = pos.getY() + dy;
                    int nz = pos.getZ() + dz;
                    if (level.isOutsideBuildHeight(ny) || !level.hasChunk(nx >> 4, nz >> 4)) continue;
                    p.set(nx, ny, nz);
                    if (tier == RpgVitalityTier.TIER_5 && !level.getFluidState(p).isEmpty()) {
                        return false;
                    }
                    if (dy >= 0 && !level.getFluidState(p).isEmpty()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
