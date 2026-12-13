package com.example.mod_template.world;

import com.example.mod_template.moss.RpgMossBlock;
import com.example.mod_template.moss.RpgMossTier;
import com.example.mod_template.ore.OreFaceBasis;
import com.example.mod_template.ore.VeinCluster;
import com.example.mod_template.ore.VeinCluster.SurfaceNode;
import com.example.mod_template.registry.ModBlocks;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Generates lush, organically creeping 4..14-face connected 3D RPG Moss carpets on natural
 * rocks, boulders, mossy logs, forest floors, riverbanks, and deep dry caves (fluid-free & structure-safe!).
 */
public class RpgMossFeature extends Feature<RpgMossConfig> {

    private static final Direction[] DIRECTIONS = Direction.values();

    public RpgMossFeature() {
        super(RpgMossConfig.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<RpgMossConfig> context) {
        RpgMossConfig config = context.config();
        RpgMossTier tier = RpgMossTier.byId(config.tierId());
        if (tier == null) {
            return false;
        }

        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        float spawnChance = tier.defaultSpawnChance();
        if (spawnChance <= 0.0f || (spawnChance < 1.0f && random.nextFloat() >= spawnChance)) {
            return false;
        }

        BlockPos origin = context.origin();
        RpgMossBlock mossBlock = ModBlocks.mossFor(tier);
        int radius = config.searchRadius();
        int minFaces = config.minFaces();
        int maxFaces = Math.max(minFaces, config.maxFaces());

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int anchorsTried = 0;
        for (int probe = 0; probe < 48 && anchorsTried < 4; probe++) {
            int dx = probe == 0 ? 0 : random.nextInt(radius * 2 + 1) - radius;
            int dy = probe == 0 ? 0 : (config.underground() ? (random.nextInt(radius * 2 + 1) - radius) : (random.nextInt(7) - 3));
            int dz = probe == 0 ? 0 : random.nextInt(radius * 2 + 1) - radius;
            cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);

            if (level.isOutsideBuildHeight(cursor.getY()) || !level.hasChunk(cursor.getX() >> 4, cursor.getZ() >> 4)) {
                continue;
            }
            Direction anchorFace = findValidFace(level, cursor, config, random);
            if (anchorFace == null) {
                continue;
            }
            anchorsTried++;

            int targetFaces = minFaces + random.nextInt(maxFaces - minFaces + 1);
            List<SurfaceNode> planned = growMossCarpet(level, new SurfaceNode(cursor.immutable(), anchorFace), targetFaces, config, random);
            if (planned.size() < minFaces) {
                continue;
            }

            commitMoss(level, mossBlock, planned);
            return true;
        }
        return false;
    }

    private static List<SurfaceNode> growMossCarpet(
        WorldGenLevel level,
        SurfaceNode anchor,
        int targetSize,
        RpgMossConfig config,
        RandomSource random
    ) {
        List<SurfaceNode> patch = new ArrayList<>(targetSize);
        Set<SurfaceNode> planned = new HashSet<>();
        patch.add(anchor);
        planned.add(anchor);

        for (int attempt = 0; attempt < targetSize * 12 && patch.size() < targetSize; attempt++) {
            // Bias slightly toward compact organic spreading pillows that naturally hug 90° boulders & logs!
            int coreWindow = Math.max(1, (patch.size() * 2 + 2) / 3);
            SurfaceNode base = patch.get(random.nextFloat() < 0.65f ? random.nextInt(coreWindow) : random.nextInt(patch.size()));
            OreFaceBasis basis = OreFaceBasis.of(base.facing());
            Direction[] edges = new Direction[] {
                basis.dirPosU(), basis.dirPosV(), basis.dirNegU(), basis.dirNegV()
            };
            Direction edgeDir = edges[random.nextInt(4)];

            SurfaceNode[] cands = VeinCluster.candidateNeighborsAcrossEdge(base, edgeDir);
            // Organic creeping order: coplanar flat -> 90° inside wall-floor -> 90° outside log/boulder wrap!
            SurfaceNode[] ordered = random.nextFloat() < 0.70f
                ? new SurfaceNode[] { cands[1], cands[0], cands[2] }
                : new SurfaceNode[] { cands[0], cands[2], cands[1] };

            for (SurfaceNode cand : ordered) {
                if (planned.contains(cand)) {
                    continue;
                }
                if (level.isOutsideBuildHeight(cand.pos().getY()) || !level.hasChunk(cand.pos().getX() >> 4, cand.pos().getZ() >> 4)) {
                    continue;
                }
                if (isValidSurface(level, cand.pos(), cand.facing(), config)) {
                    SurfaceNode imm = new SurfaceNode(cand.pos().immutable(), cand.facing());
                    patch.add(imm);
                    planned.add(imm);
                    break;
                }
            }
        }
        return patch;
    }

    private static void commitMoss(WorldGenLevel level, RpgMossBlock mossBlock, List<SurfaceNode> planned) {
        Map<BlockPos, List<Direction>> facesByPos = new HashMap<>();
        for (SurfaceNode node : planned) {
            facesByPos.computeIfAbsent(node.pos(), p -> new ArrayList<>(2)).add(node.facing());
        }
        for (Map.Entry<BlockPos, List<Direction>> entry : facesByPos.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState existing = level.getBlockState(pos);
            BlockState state = existing.is(mossBlock) ? existing : mossBlock.defaultBlockState();
            for (Direction face : entry.getValue()) {
                state = state.setValue(RpgMossBlock.faceProp(face), true);
            }
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        }
    }

    private static Direction findValidFace(WorldGenLevel level, BlockPos pos, RpgMossConfig config, RandomSource random) {
        // Surface moss prefers UP & horizontal trunk/boulder sides over DOWN
        if (!config.underground() && isValidSurface(level, pos, Direction.UP, config) && random.nextFloat() < 0.60f) {
            return Direction.UP;
        }
        int start = random.nextInt(DIRECTIONS.length);
        for (int i = 0; i < DIRECTIONS.length; i++) {
            Direction dir = DIRECTIONS[(start + i) % DIRECTIONS.length];
            if (!config.underground() && dir == Direction.DOWN) {
                continue;
            }
            if (isValidSurface(level, pos, dir, config)) {
                return dir;
            }
        }
        return null;
    }

    private static boolean isValidSurface(WorldGenLevel level, BlockPos pos, Direction facing, RpgMossConfig config) {
        BlockState existing = level.getBlockState(pos);
        if (!existing.isAir()) {
            return false;
        }
        BlockPos supportPos = pos.relative(facing.getOpposite());
        if (!level.hasChunk(supportPos.getX() >> 4, supportPos.getZ() >> 4)) {
            return false;
        }
        BlockState support = level.getBlockState(supportPos);
        if (!support.isFaceSturdy(level, supportPos, facing)) {
            return false;
        }
        if (!isNaturalMossHost(support, config.underground())) {
            return false;
        }
        if (hasNearbyFluid(level, pos, config.underground() ? 2 : 1)) {
            return false;
        }
        if (config.underground() && isInsideOrNearStructure(level, pos)) {
            return false;
        }
        return true;
    }

    private static boolean isNaturalMossHost(BlockState state, boolean underground) {
        if (state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.MOSS_REPLACEABLE)) {
            return true;
        }
        Block b = state.getBlock();
        if (b == Blocks.MOSS_BLOCK || b == Blocks.MOSSY_COBBLESTONE || b == Blocks.COBBLESTONE || b == Blocks.CLAY || b == Blocks.MUD) {
            return true;
        }
        if (!underground) {
            return state.is(BlockTags.LOGS) || state.is(BlockTags.DIRT) || b == Blocks.GRASS_BLOCK || b == Blocks.PODZOL;
        }
        return b == Blocks.DRIPSTONE_BLOCK || b == Blocks.CALCITE;
    }

    private static boolean hasNearbyFluid(WorldGenLevel level, BlockPos center, int radius) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dy = -radius; dy <= radius; dy++) {
            int y = center.getY() + dy;
            if (level.isOutsideBuildHeight(y)) {
                continue;
            }
            for (int dx = -radius; dx <= radius; dx++) {
                int x = center.getX() + dx;
                for (int dz = -radius; dz <= radius; dz++) {
                    int z = center.getZ() + dz;
                    if (!level.hasChunk(x >> 4, z >> 4)) {
                        continue;
                    }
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
                    if (pos.getY() <= 40) {
                        return true;
                    }
                    continue;
                }
                ChunkAccess startChunk = level.getChunk(scx, scz, ChunkStatus.STRUCTURE_STARTS, false);
                if (startChunk == null) {
                    continue;
                }
                StructureStart start = startChunk.getStartForStructure(structure);
                if (start != null && start.isValid() && start.getBoundingBox().inflatedBy(5).isInside(pos)) {
                    return true;
                }
            }
        }
        return false;
    }
}
