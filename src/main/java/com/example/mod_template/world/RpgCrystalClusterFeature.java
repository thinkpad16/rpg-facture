package com.example.mod_template.world;

import com.example.mod_template.mining.crystal.CrystalSpiderEntity;
import com.example.mod_template.mining.crystal.RpgCrystalBlock;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

/**
 * Generates wild 3D Blockbench cave crystal clusters ({@link RpgCrystalBlock}) in natural dry caves — either
 * iconic solo crystal spires or clustered pockets of 2–4 crystals — with a 28% chance to hide 1–2 disguised
 * {@link CrystalSpiderEntity} ambushers (solo or mingled right beside real crystals!).
 */
public final class RpgCrystalClusterFeature extends Feature<RpgOreClusterConfig> {

    private static final Direction[] PREFERRED = {
        Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN
    };

    public RpgCrystalClusterFeature() {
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

        RpgCrystalBlock crystalBlock = ModBlocks.crystalFor(tier);
        BlockPos origin = context.origin();
        int radius = config.searchRadius();
        int minSpots = Math.max(1, config.minDeposits());
        int maxSpots = Math.max(minSpots, config.maxDeposits());
        int target = minSpots + random.nextInt(maxSpots - minSpots + 1);

        // 28% chance this crystal pocket hides disguised Crystal Spiders (solo ambush or 1-2 spiders in a group!)
        boolean hasAmbush = random.nextFloat() < 0.28f;
        int desiredSpiders = !hasAmbush ? 0 : (target >= 3 && random.nextFloat() < 0.45f ? 2 : 1);

        int placed = 0;
        int spidersSpawned = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int probe = 0; probe < 52 && placed < target; probe++) {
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
            BlockPos placePos = cursor.immutable();

            // Place a disguised Crystal Spider on a dry cave floor with headroom when ambush slot is due!
            if (spidersSpawned < desiredSpiders && face == Direction.UP
                && level.getBlockState(placePos.above()).isAir()) {
                CrystalSpiderEntity spider = ModEntities.CRYSTAL_SPIDER.create(level.getLevel());
                if (spider != null) {
                    spider.setOreTier(tier);
                    spider.setDisguised(true);
                    int dSz = (target == 1) ? (random.nextFloat() < 0.55f ? 1 : 2) : (1 + random.nextInt(3));
                    spider.setDisguiseSize(dSz);
                    spider.moveTo(placePos.getX() + 0.5, placePos.getY(), placePos.getZ() + 0.5,
                        random.nextFloat() * 360.0f, 0.0f);
                    if (level.addFreshEntity(spider)) {
                        spidersSpawned++;
                        placed++;
                        continue;
                    }
                }
            }

            // Otherwise place a real 3D Blockbench Crystal Cluster (solo=1, twin=2, grand=3)
            int sz = (target == 1) ? (random.nextFloat() < 0.55f ? 1 : 2)
                : (placed == 0 ? 3 : (1 + random.nextInt(3)));
            BlockState state = crystalBlock.defaultBlockState()
                .setValue(RpgCrystalBlock.FACING, face)
                .setValue(RpgCrystalBlock.SIZE, sz);
            level.setBlock(placePos, state, Block.UPDATE_CLIENTS);
            placed++;
        }
        return placed > 0;
    }

    private static Direction pickFace(WorldGenLevel level, BlockPos pos, RpgOreClusterConfig config, RandomSource random) {
        // 65% floor bias so both crystals & floor-sitting disguised spiders blend seamlessly!
        if (random.nextFloat() < 0.65f && RpgOreClusterFeature.isValidCaveSurface(level, pos, Direction.UP, config.hostBlocks())) {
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
