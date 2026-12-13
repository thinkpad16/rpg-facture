package com.example.mod_template.world;

import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.resin.RpgResinBlock;
import com.example.mod_template.resin.RpgResinTier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

/**
 * Runs after tree generation ({@code TOP_LAYER_MODIFICATION}) to attach dripping 3D RPG Tree Resin
 * onto real vertical tree trunks (1..3 blocks above sturdy ground) so droplets stream down into a ground puddle!
 */
public class RpgResinFeature extends Feature<RpgResinConfig> {

    private static final Direction[] HORIZONTALS = new Direction[] {
        Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST
    };

    public RpgResinFeature() {
        super(RpgResinConfig.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<RpgResinConfig> context) {
        RpgResinConfig config = context.config();
        RpgResinTier tier = RpgResinTier.byId(config.tierId());
        if (tier == null) {
            return false;
        }

        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        float chance = tier.defaultSpawnChance();
        if (chance <= 0.0f || (chance < 1.0f && random.nextFloat() >= chance)) {
            return false;
        }

        RpgResinBlock resinBlock = ModBlocks.resinFor(tier);
        BlockPos origin = context.origin();
        int target = config.minCount() + random.nextInt(Math.max(1, config.maxCount() - config.minCount() + 1));
        int radius = config.searchRadius();
        int placed = 0;

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int attempt = 0; attempt < 96 && placed < target; attempt++) {
            int dx = random.nextInt(radius * 2 + 1) - radius;
            int dy = random.nextInt(7) - 2;
            int dz = random.nextInt(radius * 2 + 1) - radius;
            cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);

            if (level.isOutsideBuildHeight(cursor.getY()) || !level.hasChunk(cursor.getX() >> 4, cursor.getZ() >> 4)) {
                continue;
            }
            BlockState logState = level.getBlockState(cursor);
            if (!isPreferredTreeLog(tier, logState)) {
                continue;
            }
            // Ensure this is a real vertical trunk (another log directly below or above)
            if (!level.getBlockState(cursor.below()).is(BlockTags.LOGS) && !level.getBlockState(cursor.above()).is(BlockTags.LOGS)) {
                continue;
            }

            int startDir = random.nextInt(4);
            for (int d = 0; d < 4; d++) {
                Direction facing = HORIZONTALS[(startDir + d) & 3];
                BlockPos attachPos = cursor.relative(facing);
                if (!level.hasChunk(attachPos.getX() >> 4, attachPos.getZ() >> 4)) {
                    continue;
                }
                if (!level.getBlockState(attachPos).isAir() || !level.getFluidState(attachPos).isEmpty()) {
                    continue;
                }
                if (!logState.isFaceSturdy(level, cursor, facing)) {
                    continue;
                }
                // Check clean drip drop of 1..4 blocks down onto dry sturdy ground so the puddle forms nicely!
                if (!hasCleanDripToGround(level, attachPos)) {
                    continue;
                }

                level.setBlock(attachPos, resinBlock.defaultBlockState().setValue(RpgResinBlock.FACING, facing), Block.UPDATE_CLIENTS);
                placed++;
                break;
            }
        }
        return placed > 0;
    }

    private static boolean isPreferredTreeLog(RpgResinTier tier, BlockState state) {
        // All 4 oak resin tiers grow natively on natural Oak tree trunks!
        return state.is(Blocks.OAK_LOG);
    }

    private static boolean hasCleanDripToGround(WorldGenLevel level, BlockPos attachPos) {
        for (int dy = 1; dy <= 4; dy++) {
            BlockPos p = attachPos.below(dy);
            if (level.isOutsideBuildHeight(p.getY()) || !level.getFluidState(p).isEmpty()) {
                return false;
            }
            BlockState st = level.getBlockState(p);
            if (st.isFaceSturdy(level, p, Direction.UP)) {
                return dy >= 2; // At least 1 block of visible falling drip stream before splashing into ground puddle!
            }
            if (!st.isAir()) {
                return false;
            }
        }
        return false;
    }
}
