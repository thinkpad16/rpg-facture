package com.example.mod_template.world;

import com.example.mod_template.lily.RpgLilyBlock;
import com.example.mod_template.lily.RpgLilyTier;
import com.example.mod_template.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.material.Fluids;

/**
 * Places serene floating clusters of blooming RPG water lilies across still ponds, rivers, swamps, and cave pools.
 */
public class RpgLilyFeature extends Feature<RpgLilyConfig> {

    public RpgLilyFeature() {
        super(RpgLilyConfig.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<RpgLilyConfig> context) {
        RpgLilyConfig config = context.config();
        RpgLilyTier tier = RpgLilyTier.byId(config.tierId());
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();

        if (random.nextFloat() > tier.defaultSpawnChance()) {
            return false;
        }

        RpgLilyBlock lilyBlock = ModBlocks.lilyFor(tier);
        int targetCount = config.minCount() + random.nextInt(Math.max(1, config.maxCount() - config.minCount() + 1));
        int radius = config.searchRadius();
        int placed = 0;

        for (int attempt = 0; attempt < targetCount * 8 && placed < targetCount; attempt++) {
            int dx = random.nextInt(radius * 2 + 1) - radius;
            int dz = random.nextInt(radius * 2 + 1) - radius;
            BlockPos col = origin.offset(dx, 0, dz);

            for (int dy = 2; dy >= -3; dy--) {
                BlockPos surfacePos = col.offset(0, dy, 0);
                BlockPos waterPos = surfacePos.below();
                if (!level.getBlockState(surfacePos).isAir() || !level.getFluidState(surfacePos).isEmpty()) {
                    continue;
                }
                if (level.getFluidState(waterPos).getType() != Fluids.WATER || !level.getFluidState(waterPos).isSource()) {
                    continue;
                }
                // Keep floating water lilies near calm ponds & rivers (avoid open deep ocean > 6 blocks deep)
                if (isDeepOceanWater(level, waterPos)) {
                    continue;
                }

                Direction facing = Direction.from2DDataValue(random.nextInt(4));
                int variant = random.nextInt(2);
                BlockState state = lilyBlock.defaultBlockState()
                    .setValue(RpgLilyBlock.FACING, facing)
                    .setValue(RpgLilyBlock.VARIANT, variant)
                    .setValue(RpgLilyBlock.DEPLETED, false);
                level.setBlock(surfacePos, state, Block.UPDATE_CLIENTS);
                placed++;
                break;
            }
        }

        return placed > 0;
    }

    private static boolean isDeepOceanWater(WorldGenLevel level, BlockPos waterPos) {
        for (int depth = 1; depth <= 6; depth++) {
            if (level.getFluidState(waterPos.below(depth)).isEmpty()) {
                return false;
            }
        }
        return true;
    }
}
