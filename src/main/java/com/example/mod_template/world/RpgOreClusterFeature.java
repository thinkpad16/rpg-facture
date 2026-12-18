package com.example.mod_template.world;

import com.example.mod_template.ore.OreFaceBasis;
import com.example.mod_template.ore.RpgOreBlock;
import com.example.mod_template.ore.RpgOreTier;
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
 * Generates rare, rich 4..15-face connected 3D RPG ore veins strictly on natural dry Overworld cave
 * floors, walls, ceilings, 90° inside creases, and 90° outside rock ledges.
 * <p>
 * Strict safety guards prevent spawning:
 * <ul>
 *   <li>inside or adjacent to ANY dungeon/structure (Trial Chambers, Monster Rooms, Mineshafts,
 *       Strongholds, Ancient Cities, Geodes, etc.);</li>
 *   <li>inside, touching, or overhanging any water or lava (5x5x5 fluid-free zone);</li>
 *   <li>floating without sturdy host rock directly behind every single face.</li>
 * </ul>
 */
public class RpgOreClusterFeature extends Feature<RpgOreClusterConfig> {

    private static final Direction[] DIRECTIONS = Direction.values();

    public RpgOreClusterFeature() {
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
        BlockPos origin = context.origin();
        RpgOreBlock oreBlock = ModBlocks.oreFor(tier);
        int radius = config.searchRadius();
        int minCount = config.minDeposits();
        int maxCount = Math.max(minCount, config.maxDeposits());

        // Try up to 4 distinct dry natural cave surface anchors until a full min..max vein fits cleanly
        int anchorsTried = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int probe = 0; probe < 56 && anchorsTried < 4; probe++) {
            int dx = probe == 0 ? 0 : random.nextInt(radius * 2 + 1) - radius;
            int dy = probe == 0 ? 0 : random.nextInt(radius * 2 + 1) - radius;
            int dz = probe == 0 ? 0 : random.nextInt(radius * 2 + 1) - radius;
            cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
            if (level.isOutsideBuildHeight(cursor.getY())) {
                continue;
            }
            if (!level.hasChunk(cursor.getX() >> 4, cursor.getZ() >> 4)) {
                continue;
            }
            Direction anchorFace = findValidFace(level, cursor, config, random);
            if (anchorFace == null) {
                continue;
            }
            anchorsTried++;

            int targetSize = minCount + random.nextInt(maxCount - minCount + 1);
            List<SurfaceNode> planned = growConnectedVein(level, tier, new SurfaceNode(cursor.immutable(), anchorFace), targetSize, config, random);
            if (planned.size() < minCount) {
                continue;
            }

            commitVein(level, oreBlock, planned);
            return true;
        }

        return false;
    }

    /**
     * Grows a connected 3D cave vein with a distinct silhouette pattern per ore tier:
     * <ul>
     *   <li>{@code SUNBRASS}: compact blocky forged pockets hugging flat cave floors/walls</li>
     *   <li>{@code GLACITE}: long slender crystalline frost lances streaking straight across stone</li>
     *   <li>{@code VERDANTITE}: sprawling branching moss-root webs climbing 90° wall-floor creases</li>
     *   <li>{@code ASTRALITE}: crisp geometric L/T/cross-shaped arcane rifts with right-angle arms</li>
     *   <li>{@code DRACONITE}: aggressive forked multi-tendril dragon-claws wrapping over 3D rock ledges</li>
     * </ul>
     */
    private static List<SurfaceNode> growConnectedVein(
        WorldGenLevel level,
        RpgOreTier tier,
        SurfaceNode anchor,
        int targetSize,
        RpgOreClusterConfig config,
        RandomSource random
    ) {
        List<SurfaceNode> vein = new ArrayList<>(targetSize);
        Set<SurfaceNode> plannedSet = new HashSet<>();
        vein.add(anchor);
        plannedSet.add(anchor);

        // Track active growth heading index (0..3) and arm length for directional tier silhouettes
        int headingIdx = random.nextInt(4);
        int runLength = 0;
        // For Draconite forked dragon-claws: keep up to 3 independent growing claw tips
        List<Integer> clawTipIndices = new ArrayList<>();
        clawTipIndices.add(0);

        for (int attempt = 0; attempt < targetSize * 14 && vein.size() < targetSize; attempt++) {
            SurfaceNode base = anchor;
            int chosenEdgeIdx = 0;
            float coplanarBias = 0.65f;

            switch (tier) {
                case SUNBRASS -> {
                    // Compact blocky pocket: mostly expand near the anchor core along flat planes
                    int coreSpan = Math.max(1, (vein.size() + 1) / 2);
                    base = vein.get(random.nextFloat() < 0.72f ? random.nextInt(coreSpan) : random.nextInt(vein.size()));
                    chosenEdgeIdx = random.nextInt(4);
                    coplanarBias = 0.85f;
                }
                case GLACITE -> {
                    // Long sleek glacial lance: extend primarily from the newest tip in the same heading!
                    base = random.nextFloat() < 0.80f ? vein.getLast() : vein.get(random.nextInt(vein.size()));
                    chosenEdgeIdx = random.nextFloat() < 0.72f ? headingIdx : ((headingIdx + (random.nextBoolean() ? 1 : 3)) & 3);
                    coplanarBias = 0.76f;
                }
                case VERDANTITE -> {
                    // Organic climbing root-web: fork organically from mid-vein & climb 90° cave walls
                    base = vein.get(random.nextInt(vein.size()));
                    chosenEdgeIdx = random.nextFloat() < 0.55f ? headingIdx : random.nextInt(4);
                    coplanarBias = 0.50f;
                }
                case ASTRALITE -> {
                    // Architectural L/T/Cross arcane rift: straight 2-3 block arms with deliberate 90° turns!
                    if (vein.size() >= 3 && random.nextFloat() < 0.25f) {
                        // Occasionally sprout a clean perpendicular cross/T-arm right off the anchor
                        base = anchor;
                        chosenEdgeIdx = (headingIdx + (random.nextBoolean() ? 1 : 3)) & 3;
                    } else {
                        base = random.nextFloat() < 0.78f ? vein.getLast() : vein.get(random.nextInt(vein.size()));
                        if (runLength >= 2 + (attempt & 1)) {
                            // Crisp 90° perpendicular turn (never reversing 180°!)
                            headingIdx = (headingIdx + (random.nextBoolean() ? 1 : 3)) & 3;
                            runLength = 0;
                        }
                        chosenEdgeIdx = headingIdx;
                    }
                    coplanarBias = 0.68f;
                }
                case DRACONITE -> {
                    // Fierce forked multi-tendril dragon-claw wrapping boldly across 3D corners & ledges!
                    if (clawTipIndices.size() < 3 && vein.size() >= clawTipIndices.size() * 2 + 1) {
                        base = anchor;
                        chosenEdgeIdx = (headingIdx + clawTipIndices.size()) & 3;
                    } else {
                        int tipSlot = random.nextInt(clawTipIndices.size());
                        base = vein.get(clawTipIndices.get(tipSlot));
                        chosenEdgeIdx = random.nextFloat() < 0.62f
                            ? ((headingIdx + tipSlot) & 3)
                            : random.nextInt(4);
                    }
                    coplanarBias = 0.48f;
                }
            }

            OreFaceBasis basis = OreFaceBasis.of(base.facing());
            Direction[] edges = new Direction[] {
                basis.dirPosU(), basis.dirPosV(), basis.dirNegU(), basis.dirNegV()
            };
            Direction edgeDir = edges[chosenEdgeIdx & 3];

            SurfaceNode[] cands = VeinCluster.candidateNeighborsAcrossEdge(base, edgeDir);
            SurfaceNode[] ordered = random.nextFloat() < coplanarBias
                ? new SurfaceNode[] { cands[1], cands[0], cands[2] }  // coplanar -> inside 90° -> outside 90°
                : new SurfaceNode[] { cands[0], cands[2], cands[1] }; // inside 90° -> outside 90° -> coplanar

            boolean placed = false;
            for (SurfaceNode cand : ordered) {
                if (plannedSet.contains(cand)) {
                    continue;
                }
                if (level.isOutsideBuildHeight(cand.pos().getY())) {
                    continue;
                }
                if (!level.hasChunk(cand.pos().getX() >> 4, cand.pos().getZ() >> 4)) {
                    continue;
                }
                if (isValidSurface(level, cand.pos(), cand.facing(), config)) {
                    SurfaceNode imm = new SurfaceNode(cand.pos().immutable(), cand.facing());
                    int newIdx = vein.size();
                    vein.add(imm);
                    plannedSet.add(imm);
                    runLength++;
                    if (tier == RpgOreTier.DRACONITE) {
                        if (base.equals(anchor) && clawTipIndices.size() < 3) {
                            clawTipIndices.add(newIdx);
                        } else {
                            int slot = clawTipIndices.indexOf(vein.indexOf(base));
                            if (slot >= 0) {
                                clawTipIndices.set(slot, newIdx);
                            }
                        }
                    }
                    placed = true;
                    break;
                }
            }
            if (!placed && (tier == RpgOreTier.GLACITE || tier == RpgOreTier.ASTRALITE)) {
                // Smoothly rotate heading if a straight lance hits a cave wall or corner
                headingIdx = (headingIdx + 1) & 3;
                runLength = 0;
            }
        }
        return vein;
    }

    private static void commitVein(WorldGenLevel level, RpgOreBlock oreBlock, List<SurfaceNode> planned) {
        Map<BlockPos, List<Direction>> facesByPos = new HashMap<>();
        for (SurfaceNode node : planned) {
            facesByPos.computeIfAbsent(node.pos(), p -> new ArrayList<>(2)).add(node.facing());
        }
        for (Map.Entry<BlockPos, List<Direction>> entry : facesByPos.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState existing = level.getBlockState(pos);
            BlockState state = existing.is(oreBlock) ? existing : oreBlock.defaultBlockState();
            for (Direction face : entry.getValue()) {
                state = state.setValue(RpgOreBlock.faceProp(face), true);
            }
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        }
    }

    private static Direction findValidFace(
        WorldGenLevel level,
        BlockPos pos,
        RpgOreClusterConfig config,
        RandomSource random
    ) {
        int start = random.nextInt(DIRECTIONS.length);
        for (int i = 0; i < DIRECTIONS.length; i++) {
            Direction facing = DIRECTIONS[(start + i) % DIRECTIONS.length];
            if (isValidSurface(level, pos, facing, config)) {
                return facing;
            }
        }
        return null;
    }

    static boolean isValidCaveSurface(
        WorldGenLevel level,
        BlockPos pos,
        Direction facing,
        net.minecraft.core.HolderSet<Block> hostBlocks
    ) {
        BlockState existing = level.getBlockState(pos);
        if (!existing.isAir()) {
            return false;
        }
        BlockPos supportPos = pos.relative(facing.getOpposite());
        if (!level.hasChunk(supportPos.getX() >> 4, supportPos.getZ() >> 4)) {
            return false;
        }
        BlockState supportState = level.getBlockState(supportPos);
        if (!hostBlocks.contains(supportState.getBlockHolder())) {
            return false;
        }
        if (!supportState.isFaceSturdy(level, supportPos, facing)) {
            return false;
        }
        if (hasNearbyFluid(level, pos, 2)) {
            return false;
        }
        if (isInsideOrNearStructure(level, pos)) {
            return false;
        }
        return !hasNonNaturalCaveBlocksNearby(level, pos, 3);
    }

    private static boolean isValidSurface(
        WorldGenLevel level,
        BlockPos pos,
        Direction facing,
        RpgOreClusterConfig config
    ) {
        return isValidCaveSurface(level, pos, facing, config.hostBlocks());
    }

    /** Rejects any position that has water, lava, or any other fluid within {@code radius} blocks in 3D. */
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

    /**
     * Deadlock-free 3D check against chunk structure references inside the active WorldGenRegion.
     * Checks exact inflated 3D bounding boxes whenever the start chunk is loaded inside the region.
     */
    private static boolean isInsideOrNearStructure(WorldGenLevel level, BlockPos pos) {
        ChunkAccess chunk = level.getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.STRUCTURE_REFERENCES, false);
        if (chunk == null || !chunk.hasAnyStructureReferences()) {
            return false;
        }
        for (Map.Entry<Structure, LongSet> entry : chunk.getAllReferences().entrySet()) {
            Structure structure = entry.getKey();
            for (long packedChunk : entry.getValue()) {
                int scx = ChunkPos.getX(packedChunk);
                int scz = ChunkPos.getZ(packedChunk);
                if (!level.hasChunk(scx, scz)) {
                    // Only reject deep caves when a distant mega-structure starts outside the 3x3 worldgen region;
                    // regular nearby surface/mineshaft blocks are already filtered precisely by hasNonNaturalCaveBlocksNearby!
                    String sid = String.valueOf(structure.type());
                    if (pos.getY() <= -24 && (sid.contains("ancient_city") || sid.contains("trial_chambers") || sid.contains("stronghold"))) {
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

    /**
     * Rejects any spot within {@code radius} blocks of manufactured/dungeon/structure/geode blocks
     * (Trial Chamber tuff bricks & copper, Monster Room cobblestone & spawners, Mineshaft planks & rails,
     * Stronghold stone bricks, Ancient City deepslate bricks, Amethyst geodes, etc.).
     */
    private static boolean hasNonNaturalCaveBlocksNearby(WorldGenLevel level, BlockPos center, int radius) {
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
                    BlockState st = level.getBlockState(p);
                    if (!isPureNaturalCaveBlock(st)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isPureNaturalCaveBlock(BlockState state) {
        if (state.isAir()) {
            return true;
        }
        if (state.getBlock() instanceof RpgOreBlock) {
            return true;
        }
        if (state.is(BlockTags.BASE_STONE_OVERWORLD)
            || state.is(BlockTags.DIRT)
            || state.is(BlockTags.TERRACOTTA)
            || state.is(BlockTags.COAL_ORES)
            || state.is(BlockTags.IRON_ORES)
            || state.is(BlockTags.COPPER_ORES)
            || state.is(BlockTags.GOLD_ORES)
            || state.is(BlockTags.REDSTONE_ORES)
            || state.is(BlockTags.LAPIS_ORES)
            || state.is(BlockTags.DIAMOND_ORES)
            || state.is(BlockTags.EMERALD_ORES)) {
            return true;
        }
        Block b = state.getBlock();
        return b == Blocks.BEDROCK
            || b == Blocks.GRAVEL
            || b == Blocks.CLAY
            || b == Blocks.SAND
            || b == Blocks.RED_SAND
            || b == Blocks.SANDSTONE
            || b == Blocks.RED_SANDSTONE
            || b == Blocks.DRIPSTONE_BLOCK
            || b == Blocks.POINTED_DRIPSTONE
            || b == Blocks.GLOW_LICHEN
            || b == Blocks.MOSS_BLOCK
            || b == Blocks.MOSS_CARPET
            || b == Blocks.CAVE_VINES
            || b == Blocks.CAVE_VINES_PLANT
            || b == Blocks.HANGING_ROOTS
            || b == Blocks.SPORE_BLOSSOM
            || b == Blocks.BIG_DRIPLEAF
            || b == Blocks.BIG_DRIPLEAF_STEM
            || b == Blocks.SMALL_DRIPLEAF
            || b == Blocks.AZALEA
            || b == Blocks.FLOWERING_AZALEA
            || b == Blocks.RAW_IRON_BLOCK
            || b == Blocks.RAW_COPPER_BLOCK
            || b == Blocks.OBSIDIAN;
    }
}
