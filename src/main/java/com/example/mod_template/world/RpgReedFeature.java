package com.example.mod_template.world;

import com.example.mod_template.reed.RpgReedBlock;
import com.example.mod_template.reed.RpgReedTier;
import com.example.mod_template.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.material.Fluids;

/**
 * Places natural shoreline clusters of 2-block-tall RPG cattails & reeds right along rivers,
 * swamps, lakeshores, and 1-block-deep shallow water margins!
 */
public class RpgReedFeature extends Feature<RpgReedConfig> {

    public RpgReedFeature() {
        super(RpgReedConfig.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<RpgReedConfig> context) {
        RpgReedConfig config = context.config();
        RpgReedTier tier = RpgReedTier.byId(config.tierId());
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();

        if (random.nextFloat() > tier.defaultSpawnChance()) {
            return false;
        }

        RpgReedBlock reedBlock = ModBlocks.reedFor(tier);
        int targetCount = config.minCount() + random.nextInt(Math.max(1, config.maxCount() - config.minCount() + 1));
        int radius = config.searchRadius();
        int placed = 0;

        for (int attempt = 0; attempt < targetCount * 8 && placed < targetCount; attempt++) {
            int dx = random.nextInt(radius * 2 + 1) - radius;
            int dz = random.nextInt(radius * 2 + 1) - radius;
            BlockPos col = origin.offset(dx, 0, dz);

            // Scan vertically +-3 blocks to catch both shallow riverbed & damp shoreline bank
            for (int dy = 2; dy >= -3; dy--) {
                BlockPos lowerPos = col.offset(0, dy, 0);
                BlockPos upperPos = lowerPos.above();
                BlockPos soilPos = lowerPos.below();

                if (!RpgReedBlock.isValidSoil(level.getBlockState(soilPos))) {
                    continue;
                }
                if (!level.getBlockState(upperPos).isAir() || !level.getFluidState(upperPos).isEmpty()) {
                    continue;
                }

                BlockState lowerState = level.getBlockState(lowerPos);
                boolean inShallowWater = lowerState.is(Blocks.WATER)
                    && level.getFluidState(lowerPos).getType() == Fluids.WATER
                    && level.getFluidState(lowerPos).isSource();
                boolean onDampBank = lowerState.isAir()
                    && level.getFluidState(lowerPos).isEmpty()
                    && RpgReedBlock.isNearWater(level, lowerPos);

                if (!inShallowWater && !onDampBank) {
                    continue;
                }

                // Make sure water-edge reeds stay right along shorelines (not deep ocean open water)
                if (inShallowWater && !hasNearbyDryLand(level, lowerPos)) {
                    continue;
                }

                int variant = random.nextInt(2);
                BlockState base = reedBlock.defaultBlockState()
                    .setValue(RpgReedBlock.HALF, DoubleBlockHalf.LOWER)
                    .setValue(RpgReedBlock.WATERLOGGED, inShallowWater)
                    .setValue(RpgReedBlock.VARIANT, variant)
                    .setValue(RpgReedBlock.DEPLETED, false);
                BlockState top = reedBlock.defaultBlockState()
                    .setValue(RpgReedBlock.HALF, DoubleBlockHalf.UPPER)
                    .setValue(RpgReedBlock.WATERLOGGED, false)
                    .setValue(RpgReedBlock.VARIANT, variant)
                    .setValue(RpgReedBlock.DEPLETED, false);

                level.setBlock(lowerPos, base, Block.UPDATE_CLIENTS);
                level.setBlock(upperPos, top, Block.UPDATE_CLIENTS);
                placed++;
                break;
            }
        }

        return placed > 0;
    }

    private static boolean hasNearbyDryLand(WorldGenLevel level, BlockPos waterPos) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                BlockPos p = waterPos.offset(dx, 0, dz);
                if (level.getFluidState(p).isEmpty() && !level.getFluidState(p).is(FluidTags.WATER)
                    && RpgReedBlock.isValidSoil(level.getBlockState(p))) {
                    return true;
                }
            }
        }
        return false;
    }
}
