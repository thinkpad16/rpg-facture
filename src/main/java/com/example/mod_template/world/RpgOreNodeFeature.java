package com.example.mod_template.world;

import com.example.mod_template.ore.RpgOreBlock;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

/**
 * Generates protruding single-block 3D RPG ore boulder nodes ({@code mod_template:*_node}) naturally
 * on dry Overworld cave floors, walls, and ledges using the same anti-fluid and anti-structure guards as
 * {@link RpgOreClusterFeature}. Places 1 (occasionally 2) boulders per cave pocket so caves feel alive
 * with both sprawling multi-face veins and chunky protruding ore boulders!
 */
public final class RpgOreNodeFeature extends Feature<RpgOreClusterConfig> {

    // Prefer cave floors (UP) and walls over ceilings so chunky boulders sit naturally on rock!
    private static final Direction[] PREFERRED = {
        Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN
    };

    public RpgOreNodeFeature() {
        super(RpgOreClusterConfig.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<RpgOreClusterConfig> context) {
        RpgOreClusterConfig config = context.config();
        RpgOreTier tier = RpgOreTier.byId(config.tierId());
        if (tier == null) {
            return false;
        }
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        float spawnChance = tier.spawnChance();
        if (spawnChance <= 0.0f || (spawnChance < 1.0f && random.nextFloat() >= spawnChance)) {
            return false;
        }

        RpgOreBlock nodeBlock = ModBlocks.oreNodeFor(tier);
        BlockPos origin = context.origin();
        int radius = config.searchRadius();
        int minCount = Math.max(1, config.minDeposits());
        int maxCount = Math.max(minCount, config.maxDeposits());
        int target = minCount + random.nextInt(maxCount - minCount + 1);

        int placed = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int probe = 0; probe < 48 && placed < target; probe++) {
            int dx = probe == 0 ? 0 : random.nextInt(radius * 2 + 1) - radius;
            int dy = probe == 0 ? 0 : random.nextInt(radius * 2 + 1) - radius;
            int dz = probe == 0 ? 0 : random.nextInt(radius * 2 + 1) - radius;
            cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
            if (level.isOutsideBuildHeight(cursor.getY()) || !level.hasChunk(cursor.getX() >> 4, cursor.getZ() >> 4)) {
                continue;
            }
            Direction face = pickFace(level, cursor, config, random);
            if (face == null) {
                continue;
            }
            BlockState state = nodeBlock.defaultBlockState().setValue(RpgOreBlock.faceProp(face), true);
            level.setBlock(cursor.immutable(), state, Block.UPDATE_CLIENTS);
            placed++;
        }
        return placed > 0;
    }

    private static Direction pickFace(WorldGenLevel level, BlockPos pos, RpgOreClusterConfig config, RandomSource random) {
        // 60% bias toward cave floor (UP) when available; otherwise pick a random valid cave wall/ceiling
        if (random.nextFloat() < 0.60f && RpgOreClusterFeature.isValidCaveSurface(level, pos, Direction.UP, config.hostBlocks())) {
            return Direction.UP;
        }
        int start = random.nextInt(PREFERRED.length);
        for (int i = 0; i < PREFERRED.length; i++) {
            Direction d = PREFERRED[(start + i) % PREFERRED.length];
            if (RpgOreClusterFeature.isValidCaveSurface(level, pos, d, config.hostBlocks())) {
                return d;
            }
        }
        return null;
    }
}
