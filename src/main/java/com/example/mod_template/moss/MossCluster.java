package com.example.mod_template.moss;

import com.example.mod_template.ore.OreFaceBasis;
import com.example.mod_template.ore.VeinCluster;
import com.example.mod_template.ore.VeinCluster.SurfaceEdge;
import com.example.mod_template.ore.VeinCluster.SurfaceNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

/**
 * Discovers a seamlessly connected 3D carpet of {@link RpgMossBlock} faces of the same {@link RpgMossTier}
 * across coplanar edges, 90° inside wall-floor creases, and 90° outside boulder/log ledges.
 */
public final class MossCluster {

    public static final int MAX_CLUSTER_SIZE = 24;
    private static final int CANONICAL_SCAN_CAP = 128;

    private final SurfaceNode controller;
    private final RpgMossTier tier;
    private final boolean regenerating;
    private final List<SurfaceNode> nodes;

    public MossCluster(SurfaceNode controller, RpgMossTier tier, boolean regenerating, List<SurfaceNode> nodes) {
        this.controller = controller;
        this.tier = tier;
        this.regenerating = regenerating;
        this.nodes = List.copyOf(nodes);
    }

    public SurfaceNode controller() { return controller; }
    public BlockPos controllerPos() { return controller.pos(); }
    public Direction controllerFacing() { return controller.facing(); }
    public RpgMossTier tier() { return tier; }
    public boolean isRegenerating() { return regenerating; }
    public List<SurfaceNode> nodes() { return nodes; }
    public int size() { return nodes.size(); }
    public boolean isMultiFace() { return nodes.size() > 1; }

    public int totalCutsRequired() {
        return computeCutsRequired(tier, nodes.size());
    }

    public static int computeCutsRequired(RpgMossTier tier, int faceCount) {
        int clamped = Math.max(1, Math.min(MAX_CLUSTER_SIZE, faceCount));
        int extra = Math.min(4, (clamped - 1) / 3);
        return tier.baseCutsRequired() + extra;
    }

    public long clusterSeed() {
        long h = controller.pos().asLong() * 0x9E3779B97F4A7C15L ^ (controller.facing().ordinal() * 0xBF58476D1CE4E5B9L);
        h ^= (h >>> 33);
        return h;
    }

    public static List<SurfaceEdge> connectedEdges(BlockGetter level, SurfaceNode node, RpgMossTier tier, boolean regenerating) {
        OreFaceBasis basis = OreFaceBasis.of(node.facing());
        Direction[] edges = new Direction[] {
            basis.dirPosU(), basis.dirNegU(), basis.dirPosV(), basis.dirNegV()
        };
        List<SurfaceEdge> out = new ArrayList<>(4);
        for (Direction edgeDir : edges) {
            for (SurfaceNode cand : VeinCluster.candidateNeighborsAcrossEdge(node, edgeDir)) {
                if (hasMossFace(level, cand.pos(), tier, regenerating, cand.facing())) {
                    out.add(new SurfaceEdge(edgeDir, cand));
                    break;
                }
            }
        }
        return out;
    }

    public static MossCluster discover(BlockGetter level, SurfaceNode start, RpgMossTier tier, boolean regenerating) {
        SurfaceNode startImm = new SurfaceNode(start.pos().immutable(), start.facing());
        List<SurfaceNode> full = bfs(level, startImm, tier, regenerating, CANONICAL_SCAN_CAP);
        full.sort(SurfaceNode::compareTo);
        SurfaceNode ctrl = full.getFirst();

        List<SurfaceNode> selected;
        if (full.size() <= MAX_CLUSTER_SIZE) {
            selected = full;
        } else {
            selected = bfs(level, ctrl, tier, regenerating, MAX_CLUSTER_SIZE);
            selected.sort(SurfaceNode::compareTo);
            if (!selected.contains(startImm)) {
                selected = List.of(startImm);
                ctrl = startImm;
            }
        }
        return new MossCluster(ctrl, tier, regenerating, selected);
    }

    private static List<SurfaceNode> bfs(BlockGetter level, SurfaceNode seed, RpgMossTier tier, boolean regenerating, int limit) {
        List<SurfaceNode> found = new ArrayList<>();
        Set<SurfaceNode> visited = new HashSet<>();
        Queue<SurfaceNode> queue = new ArrayDeque<>();

        visited.add(seed);
        queue.add(seed);

        while (!queue.isEmpty() && found.size() < limit) {
            SurfaceNode cur = queue.poll();
            found.add(cur);
            if (found.size() >= limit) {
                break;
            }
            for (SurfaceEdge edge : connectedEdges(level, cur, tier, regenerating)) {
                SurfaceNode nb = new SurfaceNode(edge.target().pos().immutable(), edge.target().facing());
                if (visited.add(nb)) {
                    queue.add(nb);
                }
            }
        }
        return found;
    }

    public static boolean hasMossFace(BlockGetter level, BlockPos pos, RpgMossTier tier, boolean regenerating, Direction facing) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof RpgMossBlock mossBlock)) {
            return false;
        }
        return mossBlock.getTier() == tier
            && mossBlock.isRegenerating() == regenerating
            && mossBlock.hasFace(state, facing);
    }
}
