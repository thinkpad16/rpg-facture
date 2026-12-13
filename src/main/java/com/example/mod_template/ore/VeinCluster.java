package com.example.mod_template.ore;

import com.example.mod_template.config.OreSettingsManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

/**
 * Discovers a connected 3D surface vein of {@link SurfaceNode} faces of the same {@link RpgOreTier}.
 * <p>
 * Two ore faces connect seamlessly across any of the 3 possible 3D edge continuations:
 * <ol>
 *   <li><b>Coplanar flat edge</b>: adjacent block along a tangent edge sharing the same facing.</li>
 *   <li><b>90° Inside corner</b> (same air block!): e.g. a wall face meeting a floor face directly
 *       underneath it inside the same block space.</li>
 *   <li><b>90° Outside rock edge wrap</b>: wrapping over the corner of a supporting rock ledge onto
 *       its perpendicular side face.</li>
 * </ol>
 * Every surface face in the connected vein (up to {@link #MAX_CLUSTER_SIZE} faces) resolves to the
 * exact same canonical controller {@link SurfaceNode} on both client and server.
 */
public final class VeinCluster {

    public static final int MAX_CLUSTER_SIZE = 64;
    private static final int CANONICAL_SCAN_CAP = 256;

    /** One ore-coated block face in 3D space (multiple faces may coexist inside the same BlockPos). */
    public record SurfaceNode(BlockPos pos, Direction facing) implements Comparable<SurfaceNode> {
        private static final Comparator<SurfaceNode> ORDER = Comparator
            .<SurfaceNode>comparingInt(n -> n.pos().getX())
            .thenComparingInt(n -> n.pos().getY())
            .thenComparingInt(n -> n.pos().getZ())
            .thenComparingInt(n -> n.facing().ordinal());

        @Override
        public int compareTo(SurfaceNode o) {
            return ORDER.compare(this, o);
        }
    }

    /** A directed edge from one SurfaceNode across tangent direction {@code exitDir} into neighbor {@code target}. */
    public record SurfaceEdge(Direction exitDir, SurfaceNode target) { }

    private final SurfaceNode controller;
    private final RpgOreTier tier;
    private final List<SurfaceNode> nodes;

    private VeinCluster(SurfaceNode controller, RpgOreTier tier, List<SurfaceNode> nodes) {
        this.controller = controller;
        this.tier = tier;
        this.nodes = List.copyOf(nodes);
    }

    public SurfaceNode controller() { return controller; }
    public BlockPos controllerPos() { return controller.pos(); }
    public Direction controllerFacing() { return controller.facing(); }
    public RpgOreTier tier() { return tier; }
    public List<SurfaceNode> nodes() { return nodes; }
    public int size() { return nodes.size(); }
    public boolean isMultiFace() { return nodes.size() > 1; }

    public int totalStrikesRequired() {
        return computeStrikesRequired(tier, nodes.size());
    }

    public static int computeStrikesRequired(RpgOreTier tier, int faceCount) {
        int maxCluster = OreSettingsManager.global().maxClusterSize();
        int clamped = Math.max(1, Math.min(maxCluster, faceCount));
        if (clamped == 1) {
            return tier.strikesRequired();
        }
        // Linear proportional scaling (~1.75 strikes per extra block) so large veins play as a longer,
        // full-length minigame at a calm pace with evenly spaced ~6-8px checkpoints instead of speeding up!
        int extra = (int) Math.round((clamped - 1) * 1.75);
        int extraCap = OreSettingsManager.tier(tier).extraStrikesMax();
        return tier.strikesRequired() + Math.min(extraCap, extra);
    }

    /**
     * Enumerates all 3 geometric neighbor candidates across one tangent edge {@code edgeDir} of {@code node}:
     * inside 90° crease (same block), flat coplanar neighbor, and outside 90° ledge wrap.
     */
    public static SurfaceNode[] candidateNeighborsAcrossEdge(SurfaceNode node, Direction edgeDir) {
        BlockPos p = node.pos();
        Direction f = node.facing();
        return new SurfaceNode[] {
            // 1. Inside 90° corner (same air block, e.g. wall face -> floor face directly underneath!)
            new SurfaceNode(p, edgeDir.getOpposite()),
            // 2. Coplanar flat continuation
            new SurfaceNode(p.relative(edgeDir), f),
            // 3. Outside 90° corner wrap over the supporting rock block
            new SurfaceNode(p.relative(edgeDir).relative(f.getOpposite()), edgeDir)
        };
    }

    /** Returns all existing neighbor edges connected to {@code node} in the world. */
    public static List<SurfaceEdge> connectedEdges(BlockGetter level, SurfaceNode node, RpgOreTier tier) {
        return connectedEdges(level, node, tier, false);
    }

    /** Returns all existing neighbor edges connected to {@code node} matching both tier and regenerating mode. */
    public static List<SurfaceEdge> connectedEdges(BlockGetter level, SurfaceNode node, RpgOreTier tier, boolean regenerating) {
        OreFaceBasis basis = OreFaceBasis.of(node.facing());
        Direction[] edges = new Direction[] {
            basis.dirPosU(), basis.dirNegU(), basis.dirPosV(), basis.dirNegV()
        };
        List<SurfaceEdge> out = new ArrayList<>(4);
        for (Direction edgeDir : edges) {
            for (SurfaceNode cand : candidateNeighborsAcrossEdge(node, edgeDir)) {
                if (hasOreFace(level, cand.pos(), tier, regenerating, cand.facing())) {
                    out.add(new SurfaceEdge(edgeDir, cand));
                    break; // Priority: inside crease > coplanar > outside wrap across each edge
                }
            }
        }
        return out;
    }

    /**
     * Order-independent 3D surface flood-fill: finds the canonical minimum {@link SurfaceNode}
     * across the connected surface graph and returns up to {@link #MAX_CLUSTER_SIZE} faces.
     */
    public static VeinCluster discover(BlockGetter level, SurfaceNode start, RpgOreTier tier) {
        return discover(level, start, tier, false);
    }

    public static VeinCluster discover(BlockGetter level, SurfaceNode start, RpgOreTier tier, boolean regenerating) {
        SurfaceNode startImm = new SurfaceNode(start.pos().immutable(), start.facing());
        if (level.getBlockState(startImm.pos()).getBlock() instanceof RpgOreBlock ob && ob.isSingleNode()) {
            return new VeinCluster(startImm, tier, List.of(startImm));
        }
        List<SurfaceNode> full = bfs(level, startImm, tier, regenerating, CANONICAL_SCAN_CAP);
        full.sort(SurfaceNode::compareTo);
        SurfaceNode ctrl = full.getFirst();

        int maxCluster = OreSettingsManager.global().maxClusterSize();
        List<SurfaceNode> selected;
        if (full.size() <= maxCluster) {
            selected = full;
        } else {
            selected = bfs(level, ctrl, tier, regenerating, maxCluster);
            selected.sort(SurfaceNode::compareTo);
            if (!selected.contains(startImm)) {
                selected = List.of(startImm);
                ctrl = startImm;
            }
        }
        return new VeinCluster(ctrl, tier, selected);
    }

    private static List<SurfaceNode> bfs(BlockGetter level, SurfaceNode seed, RpgOreTier tier, boolean regenerating, int limit) {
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

    public static boolean hasOreFace(BlockGetter level, BlockPos pos, RpgOreTier tier, Direction facing) {
        return hasOreFace(level, pos, tier, false, facing);
    }

    public static boolean hasOreFace(BlockGetter level, BlockPos pos, RpgOreTier tier, boolean regenerating, Direction facing) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof RpgOreBlock oreBlock)) {
            return false;
        }
        return !oreBlock.isSingleNode()
            && oreBlock.getTier() == tier
            && oreBlock.isRegenerating() == regenerating
            && oreBlock.hasFace(state, facing);
    }
}
