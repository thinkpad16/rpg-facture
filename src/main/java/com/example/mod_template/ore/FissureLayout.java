package com.example.mod_template.ore;

import com.example.mod_template.ore.VeinCluster.SurfaceNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

/**
 * Deterministic 3D surface-hugging orthogonal pixel-art fracture topology.
 * <p>
 * Supports both single faces and arbitrarily connected 3D multi-face veins (flat strips, walls,
 * 2x2 squares, rings, 90° wall-to-floor inside creases, and 90° outside ledge wraps).
 * Each pixel carries its own {@link BlockPos}, {@link Direction} facing, and local {@code (u, v) in [0..15]},
 * allowing cracks, glowing trails, and the 3x3 spark to bend smoothly around 3D rock corners!
 */
public final class FissureLayout {

    /** One pixel on a specific block face in 3D space. */
    public record SurfacePixel(BlockPos pos, Direction facing, int u, int v) {
        public Vec3 worldCenter(double heightBlocks) {
            return OreFaceBasis.of(facing).toWorld(pos, u + 0.5, v + 0.5, heightBlocks);
        }
    }

    /** Interpolated live spark position on a specific block face in 3D space. */
    public record SparkSample(BlockPos pos, Direction facing, float u, float v) {
        public Vec3 worldPos(double heightBlocks) {
            return OreFaceBasis.of(facing).toWorld(pos, u, v, heightBlocks);
        }
    }

    public record Branch(List<SurfacePixel> pixels, int strikesAllocated) {
        public int length() { return pixels.size(); }

        /**
         * Smoothly interpolates the spark along this branch with continuous velocity across BOTH
         * same-face pixels AND block/90°-corner transitions (zero freezing or mid-seam teleporting!).
         */
        public SparkSample sampleSpark(float cursor) {
            if (pixels.isEmpty()) {
                return new SparkSample(BlockPos.ZERO, Direction.UP, 8.0f, 8.0f);
            }
            float clamped = Math.max(0.0f, Math.min(pixels.size() - 1, cursor));
            int idx = (int) Math.floor(clamped);
            int next = Math.min(pixels.size() - 1, idx + 1);
            float frac = clamped - idx;
            SurfacePixel a = pixels.get(idx);
            SurfacePixel b = pixels.get(next);

            if (a.pos().equals(b.pos()) && a.facing() == b.facing()) {
                return new SparkSample(
                    a.pos(),
                    a.facing(),
                    (a.u() + 0.5f) + (b.u() - a.u()) * frac,
                    (a.v() + 0.5f) + (b.v() - a.v()) * frac
                );
            }

            // Crossing a block border or 90° corner:
            //   frac in [0.0, 0.5): glide smoothly from a's center (e.g. 15.5) right to the exact seam edge (16.0)
            //   frac in [0.5, 1.0]: glide smoothly from b's exact entry edge (0.0) into b's center (0.5)
            // At frac == 0.5 both faces meet at the exact same 3D world point on the shared edge!
            if (frac < 0.5f) {
                Direction exitDir = findExitDir(
                    new SurfaceNode(a.pos(), a.facing()),
                    new SurfaceNode(b.pos(), b.facing())
                );
                float[] step = edgeStepUV(a.facing(), exitDir);
                return new SparkSample(
                    a.pos(),
                    a.facing(),
                    (a.u() + 0.5f) + step[0] * frac,
                    (a.v() + 0.5f) + step[1] * frac
                );
            } else {
                Direction backDir = findExitDir(
                    new SurfaceNode(b.pos(), b.facing()),
                    new SurfaceNode(a.pos(), a.facing())
                );
                float[] stepBack = edgeStepUV(b.facing(), backDir);
                float remain = 1.0f - frac; // 0.5 at edge -> 0.0 at b's center
                return new SparkSample(
                    b.pos(),
                    b.facing(),
                    (b.u() + 0.5f) + stepBack[0] * remain,
                    (b.v() + 0.5f) + stepBack[1] * remain
                );
            }
        }

        private static float[] edgeStepUV(Direction facing, Direction dir) {
            if (dir == null) {
                return new float[] { 0.0f, 0.0f };
            }
            OreFaceBasis basis = OreFaceBasis.of(facing);
            if (dir == basis.dirPosU()) return new float[] { 1.0f, 0.0f };
            if (dir == basis.dirNegU()) return new float[] { -1.0f, 0.0f };
            if (dir == basis.dirPosV()) return new float[] { 0.0f, 1.0f };
            if (dir == basis.dirNegV()) return new float[] { 0.0f, -1.0f };
            return new float[] { 0.0f, 0.0f };
        }
    }

    private final List<Branch> branches;
    private final int totalStrikes;

    private FissureLayout(List<Branch> branches, int totalStrikes) {
        this.branches = List.copyOf(branches);
        this.totalStrikes = totalStrikes;
    }

    public List<Branch> branches() { return branches; }
    public int branchCount() { return branches.size(); }
    public int totalStrikes() { return totalStrikes; }

    public Branch branch(int index) {
        int safe = Math.max(0, Math.min(branches.size() - 1, index));
        return branches.get(safe);
    }

    /**
     * Guaranteed-clear single-face zone: 6px cross corridor (u in [5..10] OR v in [5..10]) inside [3..12],
     * leaving all four 5x5 corner pockets [0..4]/[11..15] completely free for stepped zero-zfight 3D ore clusters!
     */
    public static boolean isInSingleClearZone(int u, int v) {
        if (u < 3 || u > 12 || v < 3 || v > 12) {
            return false;
        }
        return (u >= 5 && u <= 10) || (v >= 5 && v <= 10);
    }

    /**
     * Guaranteed-clear zone on ANY face (single OR multi-face): keeps every fissure pixel strictly
     * inside the 6px cross corridor (u in [5..10] OR v in [5..10]), completely outside the four
     * 5x5 corner pockets [0..4]x[0..4], [11..15]x[0..4], [0..4]x[11..15], [11..15]x[11..15].
     */
    public static boolean isOutsideCornerPockets(int u, int v) {
        if (u < 0 || u > 15 || v < 0 || v > 15) {
            return false;
        }
        return (u >= 5 && u <= 10) || (v >= 5 && v <= 10);
    }

    /** Single-face layout convenience factory. */
    public static FissureLayout forSingleFace(BlockPos pos, Direction facing, RpgOreTier tier) {
        return buildSingleFace(new SurfaceNode(pos.immutable(), facing), tier);
    }

    /**
     * Builds a unified 3D multi-face fracture layout covering EVERY {@link SurfaceNode} in {@code nodes},
     * crossing flat edges, 90° inside wall-floor creases, and 90° outside ledge wraps cleanly.
     */
    public static FissureLayout forSurfaceCluster(SurfaceNode controller, List<SurfaceNode> rawNodes, RpgOreTier tier) {
        if (rawNodes == null || rawNodes.size() <= 1) {
            return buildSingleFace(controller, tier);
        }
        return buildMultiFace(controller, rawNodes, tier);
    }

    private static FissureLayout buildSingleFace(SurfaceNode node, RpgOreTier tier) {
        long h = mixHash(node.pos().asLong() ^ (node.facing().ordinal() * 0x9E3779B97F4A7C15L));
        int symmetry = Math.floorMod(h, 8);
        int variant = Math.floorMod(h >>> 4, 3);

        List<List<int[]>> rawPaths = buildRawSinglePaths(tier, variant);
        int totalStrikes = tier.strikesRequired();
        int[] alloc = allocateStrikesByLength(rawPaths, totalStrikes);

        List<Branch> branches = new ArrayList<>(rawPaths.size());
        for (int i = 0; i < rawPaths.size(); i++) {
            List<int[]> orig = rawPaths.get(i);
            List<SurfacePixel> mapped = new ArrayList<>(orig.size());
            for (int[] p : orig) {
                int[] m = applySymmetry(p[0], p[1], symmetry);
                mapped.add(new SurfacePixel(node.pos(), node.facing(), m[0], m[1]));
            }
            branches.add(new Branch(mapped, alloc[i]));
        }
        return new FissureLayout(branches, totalStrikes);
    }

    private static FissureLayout buildMultiFace(SurfaceNode controller, List<SurfaceNode> rawNodes, RpgOreTier tier) {
        long seed = mixHash(controller.pos().asLong() ^ (controller.facing().ordinal() * 31L) ^ (rawNodes.size() * 0x9E3779B97F4A7C15L));
        List<SurfaceNode> sorted = new ArrayList<>(rawNodes);
        Collections.sort(sorted);
        Set<SurfaceNode> nodeSet = new HashSet<>(sorted);

        // 1. Build 3D surface adjacency graph & deterministic spanning tree across ALL 3 edge types
        Map<SurfaceNode, Map<SurfaceNode, Direction>> exitDirMap = new HashMap<>();
        Map<SurfaceNode, List<SurfaceNode>> treeAdj = new HashMap<>();
        for (SurfaceNode n : sorted) {
            exitDirMap.put(n, new HashMap<>());
            treeAdj.put(n, new ArrayList<>());
        }

        Set<SurfaceNode> visited = new HashSet<>();
        Queue<SurfaceNode> queue = new ArrayDeque<>();
        SurfaceNode root = sorted.getFirst();
        visited.add(root);
        queue.add(root);

        while (!queue.isEmpty()) {
            SurfaceNode cur = queue.poll();
            OreFaceBasis basis = OreFaceBasis.of(cur.facing());
            Direction[] dirs = new Direction[] {
                basis.dirPosU(), basis.dirNegU(), basis.dirPosV(), basis.dirNegV()
            };
            int rot = Math.floorMod(mixHash(seed ^ cur.pos().asLong() ^ cur.facing().ordinal()), 4);
            for (int k = 0; k < 4; k++) {
                Direction edgeDir = dirs[(rot + k) & 3];
                for (SurfaceNode cand : VeinCluster.candidateNeighborsAcrossEdge(cur, edgeDir)) {
                    if (nodeSet.contains(cand)) {
                        exitDirMap.get(cur).putIfAbsent(cand, edgeDir);
                        if (visited.add(cand)) {
                            treeAdj.get(cur).add(cand);
                            treeAdj.get(cand).add(cur);
                            Direction revDir = findExitDir(cand, cur);
                            if (revDir != null) {
                                exitDirMap.get(cand).putIfAbsent(cur, revDir);
                            }
                            queue.add(cand);
                        }
                        break;
                    }
                }
            }
        }

        // 2. Tree diameter -> Branch 0 (Main 3D Fissure)
        SurfaceNode endA = farthestNode(root, treeAdj);
        List<SurfaceNode> mainChain = longestPathFrom(endA, treeAdj);

        // 3. Per-face tier-shaped anchor strictly inside local [5..10]x[5..10]
        Map<SurfaceNode, int[]> anchors = new HashMap<>();
        for (SurfaceNode n : sorted) {
            long nh = mixHash(seed ^ n.pos().asLong() ^ (n.facing().ordinal() * 0x517CC1B727220A95L));
            anchors.put(n, tierAnchor(tier, nh));
        }

        // 4. Convert main chain + real off-diameter subtrees into tier-signature 3D pixel polylines.
        // Traverse junctions in REVERSE order along mainChain so after finishing the tip of the main
        // vein, any real side-branch starts near where the player already is (NEVER jumping back to block 0!).
        Map<SurfaceNode, Set<Integer>> occupiedByNode = new HashMap<>();
        List<List<SurfacePixel>> rawBranches = new ArrayList<>();
        rawBranches.add(buildNodeChainPixels(mainChain, anchors, exitDirMap, seed, tier, occupiedByNode, true, true));

        Set<SurfaceNode> covered = new HashSet<>(mainChain);
        int subIdx = 1;
        for (int m = mainChain.size() - 1; m >= 0; m--) {
            SurfaceNode junction = mainChain.get(m);
            for (SurfaceNode child : treeAdj.get(junction)) {
                if (covered.contains(child)) {
                    continue;
                }
                List<List<SurfaceNode>> subChains = decomposeSubtree(junction, child, treeAdj, covered);
                for (List<SurfaceNode> sub : subChains) {
                    rawBranches.add(buildNodeChainPixels(
                        sub, anchors, exitDirMap, seed ^ (subIdx++ * 0x9E3779B9L), tier, occupiedByNode, false, true
                    ));
                }
            }
        }

        int totalStrikes = Math.max(rawBranches.size(), VeinCluster.computeStrikesRequired(tier, sorted.size()));
        int[] alloc = allocateStrikesByPixelLength(rawBranches, totalStrikes);

        List<Branch> branches = new ArrayList<>(rawBranches.size());
        int sumStrikes = 0;
        for (int i = 0; i < rawBranches.size(); i++) {
            branches.add(new Branch(rawBranches.get(i), alloc[i]));
            sumStrikes += alloc[i];
        }
        return new FissureLayout(branches, sumStrikes);
    }

    /** Computes the exact tangent edge direction on {@code from} that borders {@code to}. */
    public static Direction findExitDir(SurfaceNode from, SurfaceNode to) {
        OreFaceBasis basis = OreFaceBasis.of(from.facing());
        Direction[] dirs = new Direction[] {
            basis.dirPosU(), basis.dirNegU(), basis.dirPosV(), basis.dirNegV()
        };
        for (Direction d : dirs) {
            for (SurfaceNode cand : VeinCluster.candidateNeighborsAcrossEdge(from, d)) {
                if (cand.equals(to)) {
                    return d;
                }
            }
        }
        return null;
    }

    /**
     * Projects an exit border pixel {@code (exitU, exitV)} on {@code from} across the 3D seam
     * into the exact matching entry pixel {@code (entryU, entryV)} on {@code to} (works for coplanar
     * edges, 90° inside wall-to-floor creases, AND 90° outside ledge wraps!).
     */
    public static int[] projectSeamPixel(SurfaceNode from, int exitU, int exitV, SurfaceNode to) {
        OreFaceBasis bFrom = OreFaceBasis.of(from.facing());
        OreFaceBasis bTo = OreFaceBasis.of(to.facing());
        Vec3 seamWorld = bFrom.toWorld(from.pos(), exitU + 0.5, exitV + 0.5, 0.0);
        Vec3 originTo = bTo.toWorld(to.pos(), 0.0, 0.0, 0.0);
        Vec3 rel = seamWorld.subtract(originTo);
        int entryU = Math.max(0, Math.min(15, (int) Math.floor(rel.dot(bTo.rightU()) * 16.0)));
        int entryV = Math.max(0, Math.min(15, (int) Math.floor(rel.dot(bTo.downV()) * 16.0)));
        return new int[] { entryU, entryV };
    }

    private static int[] tierAnchor(RpgOreTier tier, long nh) {
        return switch (tier) {
            // Tier I (Sunbrass): centered clean forged seam alignment [7..8]
            case SUNBRASS -> new int[] { 7 + Math.floorMod(nh, 2), 7 + Math.floorMod(nh >>> 4, 2) };
            // Tier II (Glacite): sharp alternating diagonal corners of [6..9]
            case GLACITE -> {
                int q = Math.floorMod(nh, 4);
                yield switch (q) {
                    case 0 -> new int[] { 6, 6 };
                    case 1 -> new int[] { 9, 9 };
                    case 2 -> new int[] { 6, 9 };
                    default -> new int[] { 9, 6 };
                };
            }
            // Tier III (Verdantite): flowing organic center-band anchor [6..9]
            case VERDANTITE -> new int[] { 6 + Math.floorMod(nh, 4), 6 + Math.floorMod(nh >>> 4, 4) };
            // Tier IV (Astralite): crisp geometric 3px rune grid {6, 9}
            case ASTRALITE -> new int[] {
                (nh & 1L) == 0 ? 6 : 9,
                ((nh >>> 2) & 1L) == 0 ? 6 : 9
            };
            // Tier V (Draconite): aggressive high-amplitude corridor swings {5, 6, 9, 10}
            case DRACONITE -> {
                int[] extreme = new int[] { 5, 6, 9, 10 };
                yield new int[] {
                    extreme[Math.floorMod(nh, 4)],
                    extreme[Math.floorMod(nh >>> 4, 4)]
                };
            }
        };
    }

    private static List<SurfacePixel> buildNodeChainPixels(
        List<SurfaceNode> chain,
        Map<SurfaceNode, int[]> anchors,
        Map<SurfaceNode, Map<SurfaceNode, Direction>> exitDirMap,
        long seed,
        RpgOreTier tier,
        Map<SurfaceNode, Set<Integer>> occupiedByNode,
        boolean extendStart,
        boolean extendEnd
    ) {
        List<SurfacePixel> out = new ArrayList<>();
        if (chain.isEmpty()) {
            return out;
        }

        // Lead-in tip on the first face inside safe [5..10] away from exit edge
        if (extendStart && chain.size() >= 2) {
            SurfaceNode first = chain.getFirst();
            SurfaceNode second = chain.get(1);
            int[] a0 = anchors.get(first);
            Direction outDir = exitDirMap.get(first).getOrDefault(second, findExitDir(first, second));
            int[] tip = oppositeSafeTip(first.facing(), a0, outDir, seed ^ 17L, tier);
            appendAndRecord(out, connectOnFace(first, tip[0], tip[1], a0[0], a0[1], seed ^ 19L, tier,
                occupiedByNode.computeIfAbsent(first, k -> new HashSet<>())), occupiedByNode);
        }

        int[] curEntry = anchors.get(chain.getFirst());
        if (out.isEmpty()) {
            SurfaceNode first = chain.getFirst();
            SurfacePixel p = new SurfacePixel(first.pos(), first.facing(), curEntry[0], curEntry[1]);
            out.add(p);
            occupiedByNode.computeIfAbsent(first, k -> new HashSet<>()).add(curEntry[0] * 16 + curEntry[1]);
        }

        for (int i = 0; i < chain.size() - 1; i++) {
            SurfaceNode a = chain.get(i);
            SurfaceNode b = chain.get(i + 1);
            Direction exitDir = exitDirMap.get(a).getOrDefault(b, findExitDir(a, b));
            if (exitDir == null) {
                continue;
            }
            int[] anchorA = anchors.get(a);
            int[] exitPx = exitPixelForEdge(a.facing(), anchorA, exitDir, seed ^ (i * 131L), tier);

            Set<Integer> occA = occupiedByNode.computeIfAbsent(a, k -> new HashSet<>());
            appendAndRecord(out, connectOnFace(a, curEntry[0], curEntry[1], anchorA[0], anchorA[1], seed ^ (i * 31L), tier, occA), occupiedByNode);
            appendAndRecord(out, connectOnFace(a, anchorA[0], anchorA[1], exitPx[0], exitPx[1], seed ^ (i * 59L), tier, occA), occupiedByNode);

            int[] entryB = projectSeamPixel(a, exitPx[0], exitPx[1], b);
            int[] anchorB = anchors.get(b);
            Set<Integer> occB = occupiedByNode.computeIfAbsent(b, k -> new HashSet<>());
            appendAndRecord(out, connectOnFace(b, entryB[0], entryB[1], anchorB[0], anchorB[1], seed ^ (i * 97L), tier, occB), occupiedByNode);
            curEntry = anchorB;
        }

        if (extendEnd && chain.size() >= 2) {
            SurfaceNode last = chain.getLast();
            SurfaceNode prev = chain.get(chain.size() - 2);
            int[] al = anchors.get(last);
            Direction inEdge = exitDirMap.get(last).getOrDefault(prev, findExitDir(last, prev));
            int[] tip = oppositeSafeTip(last.facing(), al, inEdge, seed ^ 211L, tier);
            Set<Integer> occL = occupiedByNode.computeIfAbsent(last, k -> new HashSet<>());
            appendAndRecord(out, connectOnFace(last, al[0], al[1], tip[0], tip[1], seed ^ 223L, tier, occL), occupiedByNode);
        }

        return out;
    }

    private static void appendAndRecord(
        List<SurfacePixel> target,
        List<SurfacePixel> seg,
        Map<SurfaceNode, Set<Integer>> occupiedByNode
    ) {
        for (SurfacePixel p : seg) {
            if (target.isEmpty() || !target.getLast().equals(p)) {
                target.add(p);
            }
            occupiedByNode.computeIfAbsent(new SurfaceNode(p.pos(), p.facing()), k -> new HashSet<>())
                .add(p.u() * 16 + p.v());
        }
    }

    private static int[] exitPixelForEdge(Direction facing, int[] anchor, Direction exitDir, long seed, RpgOreTier tier) {
        OreFaceBasis basis = OreFaceBasis.of(facing);
        // Clamp seam coordinates cleanly to [6..9] so every 3D seam aligns directly onto the crust seam neck
        // and reflects cleanly across any 90° fold (15 - [6..9] == [6..9]).
        int[] safe = switch (tier) {
            case SUNBRASS -> new int[] { clamp(anchor[0], 6, 9), clamp(anchor[1], 6, 9) };
            case GLACITE -> new int[] { anchor[0] <= 7 ? 9 : 6, anchor[1] <= 7 ? 9 : 6 };
            case VERDANTITE -> {
                int jog = ((seed & 1L) == 0) ? 1 : -1;
                yield new int[] { clamp(anchor[0] + jog, 6, 9), clamp(anchor[1] + jog, 6, 9) };
            }
            case ASTRALITE -> new int[] { ((seed & 1L) == 0) ? 6 : 9, ((seed & 2L) == 0) ? 6 : 9 };
            case DRACONITE -> new int[] { anchor[0] <= 7 ? 9 : 6, anchor[1] <= 7 ? 9 : 6 };
        };
        int safeU = safe[0];
        int safeV = safe[1];
        if (exitDir == basis.dirPosU()) return new int[] { 15, safeV };
        if (exitDir == basis.dirNegU()) return new int[] { 0, safeV };
        if (exitDir == basis.dirPosV()) return new int[] { safeU, 15 };
        return new int[] { safeU, 0 };
    }

    private static int[] oppositeSafeTip(Direction facing, int[] anchor, Direction edgeDir, long seed, RpgOreTier tier) {
        OreFaceBasis basis = OreFaceBasis.of(facing);
        int jog = switch (tier) {
            case SUNBRASS -> 0;
            case GLACITE, DRACONITE -> ((seed & 1L) == 0) ? 2 : -2;
            default -> ((seed & 1L) == 0) ? 1 : -1;
        };
        int du = 0;
        int dv = 0;
        if (edgeDir == basis.dirPosU()) { du = -3; dv = jog; }
        else if (edgeDir == basis.dirNegU()) { du = 3; dv = jog; }
        else if (edgeDir == basis.dirPosV()) { dv = -3; du = jog; }
        else { dv = 3; du = jog; }
        return new int[] {
            clamp(anchor[0] + du, 5, 10),
            clamp(anchor[1] + dv, 5, 10)
        };
    }

    /**
     * Connects two pixels on the same face with a tier-signature 4-connected orthogonal fracture
     * strictly inside the 6px cross corridor (u in [5..10] OR v in [5..10]), avoiding self-overlap.
     */
    private static List<SurfacePixel> connectOnFace(
        SurfaceNode node,
        int u0, int v0,
        int u1, int v1,
        long seed,
        RpgOreTier tier,
        Set<Integer> occupied
    ) {
        if (u0 == u1 && v0 == v1) {
            return List.of(new SurfacePixel(node.pos(), node.facing(), u0, v0));
        }

        List<SurfacePixel> styled = buildStyledSegment(node, u0, v0, u1, v1, seed, tier);
        if (isCleanSegment(styled, occupied)) {
            return styled;
        }
        return buildMonotonicSegment(node, u0, v0, u1, v1, seed);
    }

    private static List<SurfacePixel> buildStyledSegment(
        SurfaceNode node,
        int u0, int v0,
        int u1, int v1,
        long seed,
        RpgOreTier tier
    ) {
        boolean horizontalEdge = (u0 <= 4 || u0 >= 11 || u1 <= 4 || u1 >= 11);
        boolean verticalEdge = (v0 <= 4 || v0 >= 11 || v1 <= 4 || v1 >= 11);

        if (horizontalEdge && !verticalEdge) {
            return buildAxisEdgeStyled(node, u0, v0, u1, v1, seed, tier, true);
        }
        if (verticalEdge && !horizontalEdge) {
            return buildAxisEdgeStyled(node, u0, v0, u1, v1, seed, tier, false);
        }
        return buildInteriorStyled(node, u0, v0, u1, v1, seed, tier);
    }

    /**
     * Builds a tier-distinct orthogonal segment along a primary axis (horizontal if {@code alongU}, vertical otherwise)
     * transitioning laterally ONLY while the primary coordinate is inside the safe [5..10] core.
     */
    private static List<SurfacePixel> buildAxisEdgeStyled(
        SurfaceNode node,
        int u0, int v0,
        int u1, int v1,
        long seed,
        RpgOreTier tier,
        boolean alongU
    ) {
        int p0 = alongU ? u0 : v0;
        int l0 = alongU ? v0 : u0;
        int p1 = alongU ? u1 : v1;
        int l1 = alongU ? v1 : u1;

        int enterP = clamp(p0, 5, 10);
        int leaveP = clamp(p1, 5, 10);
        int dirP = Integer.compare(leaveP, enterP);
        int span = Math.abs(leaveP - enterP);

        List<SurfacePixel> seg = new ArrayList<>();
        int cp = p0;
        int cl = l0;
        addAxisPixel(seg, node, cp, cl, alongU);

        // 1. Walk straight into the safe [5..10] interior corridor
        while (cp != enterP) {
            cp += Integer.compare(enterP, cp);
            addAxisPixel(seg, node, cp, cl, alongU);
        }

        // 2. Sculpt the tier's signature crack pattern strictly inside [5..10]x[5..10]
        switch (tier) {
            case SUNBRASS -> {
                // Clean straight forged seam with a single crisp right-angle bend at the midpoint
                int midP = (enterP + leaveP) / 2;
                while (cp != midP) {
                    cp += Integer.compare(midP, cp);
                    addAxisPixel(seg, node, cp, cl, alongU);
                }
                while (cl != l1) {
                    cl += Integer.compare(l1, cl);
                    addAxisPixel(seg, node, cp, cl, alongU);
                }
                while (cp != leaveP) {
                    cp += Integer.compare(leaveP, cp);
                    addAxisPixel(seg, node, cp, cl, alongU);
                }
            }
            case GLACITE -> {
                // Crisp 45° glacial cleavage stair-step alternating 1px primary / 1px lateral
                boolean stepPrimary = true;
                while (cp != leaveP || cl != l1) {
                    if (stepPrimary && cp != leaveP) {
                        cp += Integer.compare(leaveP, cp);
                    } else if (!stepPrimary && cl != l1) {
                        cl += Integer.compare(l1, cl);
                    } else if (cp != leaveP) {
                        cp += Integer.compare(leaveP, cp);
                    } else {
                        cl += Integer.compare(l1, cl);
                    }
                    stepPrimary = !stepPrimary;
                    addAxisPixel(seg, node, cp, cl, alongU);
                }
            }
            case VERDANTITE -> {
                // Flowing organic S-curve wave gently bowing across [6..9]
                if (span >= 2 && dirP != 0) {
                    int bend1 = enterP + dirP;
                    int sway = ((seed & 1L) == 0) ? 1 : -1;
                    int bowL = clamp((l0 + l1) / 2 + sway * 2, 5, 10);
                    while (cp != bend1) {
                        cp += dirP;
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cl != bowL) {
                        cl += Integer.compare(bowL, cl);
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cp != leaveP) {
                        cp += dirP;
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cl != l1) {
                        cl += Integer.compare(l1, cl);
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                } else {
                    while (cl != l1) {
                        cl += Integer.compare(l1, cl);
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cp != leaveP) {
                        cp += Integer.compare(leaveP, cp);
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                }
            }
            case ASTRALITE -> {
                // Architectural 90° square-wave arcane rune detent cleanly framed on lanes {5, 6, 9, 10}
                if (span >= 2 && dirP != 0) {
                    int runeLane = (l0 <= 7) ? 9 : 6;
                    if (runeLane == l0) {
                        runeLane = (l0 <= 7) ? 10 : 5;
                    }
                    int bend1 = enterP + dirP;
                    while (cp != bend1) {
                        cp += dirP;
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cl != runeLane) {
                        cl += Integer.compare(runeLane, cl);
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cp != leaveP) {
                        cp += dirP;
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cl != l1) {
                        cl += Integer.compare(l1, cl);
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                } else {
                    while (cl != l1) {
                        cl += Integer.compare(l1, cl);
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cp != leaveP) {
                        cp += Integer.compare(leaveP, cp);
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                }
            }
            case DRACONITE -> {
                // Aggressive high-amplitude dragon-lightning zig-zag snapping across the full [5..10] width!
                if (span >= 3 && dirP != 0) {
                    int peak1 = (l0 <= 7) ? 10 : 5;
                    int peak2 = (peak1 == 10) ? 5 : 10;
                    int pStep1 = enterP + dirP;
                    int pStep2 = enterP + dirP * 2;
                    while (cp != pStep1) {
                        cp += dirP;
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cl != peak1) {
                        cl += Integer.compare(peak1, cl);
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cp != pStep2) {
                        cp += dirP;
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cl != peak2) {
                        cl += Integer.compare(peak2, cl);
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cp != leaveP) {
                        cp += dirP;
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cl != l1) {
                        cl += Integer.compare(l1, cl);
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                } else if (span >= 2 && dirP != 0) {
                    int peak = (l0 <= 7) ? 10 : 5;
                    int pStep1 = enterP + dirP;
                    while (cp != pStep1) {
                        cp += dirP;
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cl != peak) {
                        cl += Integer.compare(peak, cl);
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cp != leaveP) {
                        cp += dirP;
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cl != l1) {
                        cl += Integer.compare(l1, cl);
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                } else {
                    while (cl != l1) {
                        cl += Integer.compare(l1, cl);
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                    while (cp != leaveP) {
                        cp += Integer.compare(leaveP, cp);
                        addAxisPixel(seg, node, cp, cl, alongU);
                    }
                }
            }
        }

        // 3. Exit straight along the seam neck [6..9] to edge p1
        while (cp != p1) {
            cp += Integer.compare(p1, cp);
            addAxisPixel(seg, node, cp, cl, alongU);
        }
        return seg;
    }

    private static List<SurfacePixel> buildInteriorStyled(
        SurfaceNode node,
        int u0, int v0,
        int u1, int v1,
        long seed,
        RpgOreTier tier
    ) {
        List<SurfacePixel> seg = new ArrayList<>();
        int cu = u0;
        int cv = v0;
        seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));

        switch (tier) {
            case SUNBRASS -> {
                // Crisp single-bend forged L-step
                while (cu != u1) {
                    cu += Integer.compare(u1, cu);
                    seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
                }
                while (cv != v1) {
                    cv += Integer.compare(v1, cv);
                    seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
                }
            }
            case GLACITE -> {
                // Tight 45° diagonal ice stair-step
                boolean uFirst = (seed & 1L) == 0;
                while (cu != u1 || cv != v1) {
                    if (uFirst && cu != u1) cu += Integer.compare(u1, cu);
                    else if (!uFirst && cv != v1) cv += Integer.compare(v1, cv);
                    else if (cu != u1) cu += Integer.compare(u1, cu);
                    else cv += Integer.compare(v1, cv);
                    uFirst = !uFirst;
                    seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
                }
            }
            case VERDANTITE -> {
                // Smooth organic S-split midpoint bend
                int midU = (u0 + u1) / 2;
                while (cu != midU) {
                    cu += Integer.compare(midU, cu);
                    seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
                }
                while (cv != v1) {
                    cv += Integer.compare(v1, cv);
                    seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
                }
                while (cu != u1) {
                    cu += Integer.compare(u1, cu);
                    seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
                }
            }
            case ASTRALITE -> {
                // Geometric V-then-U right-angle rune arm
                while (cv != v1) {
                    cv += Integer.compare(v1, cv);
                    seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
                }
                while (cu != u1) {
                    cu += Integer.compare(u1, cu);
                    seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
                }
            }
            case DRACONITE -> {
                // Jagged dragon-fang kink inside [5..10]
                int midV = (v0 <= 7) ? 10 : 5;
                int midU = clamp((u0 + u1) / 2, 5, 10);
                if (Math.abs(u1 - u0) >= 2 && midV != v0 && midV != v1) {
                    while (cu != midU) {
                        cu += Integer.compare(midU, cu);
                        seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
                    }
                    while (cv != midV) {
                        cv += Integer.compare(midV, cv);
                        seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
                    }
                    while (cu != u1) {
                        cu += Integer.compare(u1, cu);
                        seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
                    }
                    while (cv != v1) {
                        cv += Integer.compare(v1, cv);
                        seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
                    }
                } else {
                    boolean uFirst = (seed & 1L) == 0;
                    while (cu != u1 || cv != v1) {
                        if (uFirst && cu != u1) cu += Integer.compare(u1, cu);
                        else if (!uFirst && cv != v1) cv += Integer.compare(v1, cv);
                        else if (cu != u1) cu += Integer.compare(u1, cu);
                        else cv += Integer.compare(v1, cv);
                        uFirst = !uFirst;
                        seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
                    }
                }
            }
        }
        return seg;
    }

    private static List<SurfacePixel> buildMonotonicSegment(
        SurfaceNode node,
        int u0, int v0,
        int u1, int v1,
        long seed
    ) {
        List<SurfacePixel> seg = new ArrayList<>();
        int cu = u0;
        int cv = v0;
        seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
        if (cu == u1 && cv == v1) {
            return seg;
        }

        boolean horizontalEdge = (u0 <= 4 || u0 >= 11 || u1 <= 4 || u1 >= 11);
        boolean verticalEdge = (v0 <= 4 || v0 >= 11 || v1 <= 4 || v1 >= 11);

        if (horizontalEdge && !verticalEdge) {
            int midU = clamp((cu + u1) / 2, 5, 10);
            while (cu != midU) {
                cu += Integer.compare(midU, cu);
                seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
            }
            while (cv != v1) {
                cv += Integer.compare(v1, cv);
                seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
            }
            while (cu != u1) {
                cu += Integer.compare(u1, cu);
                seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
            }
            return seg;
        }
        if (verticalEdge && !horizontalEdge) {
            int midV = clamp((cv + v1) / 2, 5, 10);
            while (cv != midV) {
                cv += Integer.compare(midV, cv);
                seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
            }
            while (cu != u1) {
                cu += Integer.compare(u1, cu);
                seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
            }
            while (cv != v1) {
                cv += Integer.compare(v1, cv);
                seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
            }
            return seg;
        }

        boolean uFirst = (seed & 1L) == 0;
        while (cu != u1 || cv != v1) {
            if (uFirst && cu != u1) cu += Integer.compare(u1, cu);
            else if (!uFirst && cv != v1) cv += Integer.compare(v1, cv);
            else if (cu != u1) cu += Integer.compare(u1, cu);
            else cv += Integer.compare(v1, cv);
            uFirst = !uFirst;
            seg.add(new SurfacePixel(node.pos(), node.facing(), cu, cv));
        }
        return seg;
    }

    private static boolean isCleanSegment(List<SurfacePixel> seg, Set<Integer> occupied) {
        if (seg.size() <= 1) {
            return true;
        }
        Set<Integer> localSeen = new HashSet<>();
        SurfacePixel first = seg.getFirst();
        localSeen.add(first.u() * 16 + first.v());
        for (int i = 1; i < seg.size(); i++) {
            SurfacePixel prev = seg.get(i - 1);
            SurfacePixel cur = seg.get(i);
            if (!isOutsideCornerPockets(cur.u(), cur.v())) {
                return false;
            }
            if (Math.abs(cur.u() - prev.u()) + Math.abs(cur.v() - prev.v()) != 1) {
                return false;
            }
            int key = cur.u() * 16 + cur.v();
            if (!localSeen.add(key)) {
                return false;
            }
            if (occupied.contains(key)) {
                return false;
            }
        }
        return true;
    }

    private static void addAxisPixel(List<SurfacePixel> seg, SurfaceNode node, int p, int l, boolean alongU) {
        int u = alongU ? p : l;
        int v = alongU ? l : p;
        SurfacePixel px = new SurfacePixel(node.pos(), node.facing(), u, v);
        if (seg.isEmpty() || !seg.getLast().equals(px)) {
            seg.add(px);
        }
    }

    private static int clamp(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }

    private static SurfaceNode farthestNode(SurfaceNode start, Map<SurfaceNode, List<SurfaceNode>> adj) {
        Set<SurfaceNode> seen = new HashSet<>();
        Queue<SurfaceNode> q = new ArrayDeque<>();
        seen.add(start);
        q.add(start);
        SurfaceNode last = start;
        while (!q.isEmpty()) {
            last = q.poll();
            for (SurfaceNode nb : adj.get(last)) {
                if (seen.add(nb)) {
                    q.add(nb);
                }
            }
        }
        return last;
    }

    private static List<SurfaceNode> longestPathFrom(SurfaceNode start, Map<SurfaceNode, List<SurfaceNode>> adj) {
        Map<SurfaceNode, SurfaceNode> parent = new HashMap<>();
        Queue<SurfaceNode> q = new ArrayDeque<>();
        parent.put(start, null);
        q.add(start);
        SurfaceNode farthest = start;
        while (!q.isEmpty()) {
            farthest = q.poll();
            for (SurfaceNode nb : adj.get(farthest)) {
                if (!parent.containsKey(nb)) {
                    parent.put(nb, farthest);
                    q.add(nb);
                }
            }
        }
        List<SurfaceNode> path = new ArrayList<>();
        for (SurfaceNode cur = farthest; cur != null; cur = parent.get(cur)) {
            path.add(cur);
        }
        Collections.reverse(path);
        return path;
    }

    private static List<List<SurfaceNode>> decomposeSubtree(
        SurfaceNode junction,
        SurfaceNode firstChild,
        Map<SurfaceNode, List<SurfaceNode>> adj,
        Set<SurfaceNode> covered
    ) {
        List<List<SurfaceNode>> chains = new ArrayList<>();
        List<SurfaceNode> current = new ArrayList<>();
        current.add(junction);

        SurfaceNode cur = firstChild;
        covered.add(cur);
        current.add(cur);

        while (true) {
            List<SurfaceNode> nextUncovered = new ArrayList<>();
            for (SurfaceNode nb : adj.get(cur)) {
                if (!covered.contains(nb)) {
                    nextUncovered.add(nb);
                }
            }
            if (nextUncovered.isEmpty()) {
                break;
            }
            SurfaceNode mainNext = nextUncovered.getFirst();
            covered.add(mainNext);
            current.add(mainNext);
            cur = mainNext;
        }
        chains.add(current);

        for (int i = 1; i < current.size(); i++) {
            SurfaceNode node = current.get(i);
            for (SurfaceNode nb : adj.get(node)) {
                if (!covered.contains(nb)) {
                    chains.addAll(decomposeSubtree(node, nb, adj, covered));
                }
            }
        }
        return chains;
    }

    private static int[] allocateStrikesByLength(List<List<int[]>> paths, int totalStrikes) {
        int[] lengths = new int[paths.size()];
        for (int i = 0; i < paths.size(); i++) lengths[i] = paths.get(i).size();
        return allocateStrikes(lengths, totalStrikes);
    }

    private static int[] allocateStrikesByPixelLength(List<List<SurfacePixel>> paths, int totalStrikes) {
        int[] lengths = new int[paths.size()];
        for (int i = 0; i < paths.size(); i++) lengths[i] = paths.get(i).size();
        return allocateStrikes(lengths, totalStrikes);
    }

    private static int[] allocateStrikes(int[] lengths, int totalStrikes) {
        int n = lengths.length;
        int[] alloc = new int[n];
        if (n == 1) {
            alloc[0] = Math.max(1, totalStrikes);
            return alloc;
        }
        int remaining = Math.max(0, totalStrikes - n);
        int totalLen = 0;
        for (int i = 0; i < n; i++) {
            alloc[i] = 1;
            totalLen += Math.max(1, lengths[i]);
        }
        int assigned = 0;
        for (int i = 1; i < n; i++) {
            int extra = (int) Math.floor((double) remaining * lengths[i] / totalLen);
            alloc[i] += extra;
            assigned += extra;
        }
        alloc[0] += Math.max(0, remaining - assigned);
        return alloc;
    }

    /**
     * Five unmistakably distinct single-face fracture patterns (every pixel strictly inside
     * {@link #isInSingleClearZone(int, int)}, strictly 4-connected orthogonal):
     * <ul>
     *   <li>{@code SUNBRASS}: crisp straight forged seam with a single square anvil step</li>
     *   <li>{@code GLACITE}: sharp 45° diagonal crystal-cleavage stair-step + diagonal frost splinter</li>
     *   <li>{@code VERDANTITE}: smooth flowing organic S-curve cave root + curving side root</li>
     *   <li>{@code ASTRALITE}: architectural 90° geometric arcane rune bracket + symmetrical circuit arms</li>
     *   <li>{@code DRACONITE}: aggressive full-corridor jagged dragon-lightning bolt + triple lightning forks</li>
     * </ul>
     */
    private static List<List<int[]>> buildRawSinglePaths(RpgOreTier tier, int variant) {
        int extra = tier.extraBranches();
        List<List<int[]>> paths = new ArrayList<>(1 + extra);

        switch (tier) {
            case SUNBRASS -> {
                paths.add(switch (variant) {
                    case 0 -> polyline(7, 3, 7, 12);
                    case 1 -> polyline(8, 3, 8, 7, 7, 7, 7, 12);
                    default -> polyline(7, 3, 7, 8, 9, 8, 9, 12);
                });
            }
            case GLACITE -> {
                paths.add(switch (variant) {
                    case 0 -> polyline(5, 3, 5, 5, 6, 5, 6, 6, 7, 6, 7, 7, 8, 7, 8, 8, 9, 8, 9, 9, 10, 9, 10, 12);
                    case 1 -> polyline(10, 3, 10, 5, 9, 5, 9, 6, 8, 6, 8, 7, 7, 7, 7, 8, 6, 8, 6, 9, 5, 9, 5, 12);
                    default -> polyline(6, 3, 6, 5, 7, 5, 7, 6, 8, 6, 8, 7, 9, 7, 9, 8, 10, 8, 10, 10, 9, 10, 9, 12);
                });
                if (extra >= 1) {
                    paths.add(switch (variant) {
                        case 0 -> polyline(8, 7, 10, 7, 10, 6, 11, 6, 11, 5, 12, 5);
                        case 1 -> polyline(7, 7, 5, 7, 5, 6, 4, 6, 4, 5, 3, 5);
                        default -> polyline(8, 6, 10, 6, 10, 5, 12, 5);
                    });
                }
            }
            case VERDANTITE -> {
                paths.add(switch (variant) {
                    case 0 -> polyline(8, 3, 8, 5, 6, 5, 6, 7, 7, 7, 7, 8, 9, 8, 9, 10, 7, 10, 7, 12);
                    case 1 -> polyline(7, 3, 7, 5, 9, 5, 9, 8, 6, 8, 6, 10, 8, 10, 8, 12);
                    default -> polyline(9, 3, 9, 6, 6, 6, 6, 9, 9, 9, 9, 12);
                });
                if (extra >= 1) {
                    paths.add(switch (variant) {
                        case 0 -> polyline(6, 7, 4, 7, 4, 9, 3, 9);
                        case 1 -> polyline(9, 7, 11, 7, 11, 9, 12, 9);
                        default -> polyline(6, 8, 4, 8, 4, 10, 3, 10);
                    });
                }
            }
            case ASTRALITE -> {
                paths.add(switch (variant) {
                    case 0 -> polyline(6, 3, 6, 6, 9, 6, 9, 9, 6, 9, 6, 12);
                    case 1 -> polyline(9, 3, 9, 5, 6, 5, 6, 8, 9, 8, 9, 10, 6, 10, 6, 12);
                    default -> polyline(7, 3, 7, 5, 10, 5, 10, 10, 7, 10, 7, 12);
                });
                if (extra >= 1) {
                    paths.add(switch (variant) {
                        case 0 -> polyline(9, 6, 11, 6, 11, 8, 12, 8);
                        case 1 -> polyline(9, 8, 12, 8, 12, 6);
                        default -> polyline(10, 7, 12, 7, 12, 9);
                    });
                }
                if (extra >= 2) {
                    paths.add(switch (variant) {
                        case 0 -> polyline(6, 9, 4, 9, 4, 7, 3, 7);
                        case 1 -> polyline(6, 6, 3, 6, 3, 8);
                        default -> polyline(7, 5, 5, 5, 5, 8, 3, 8);
                    });
                }
            }
            case DRACONITE -> {
                paths.add(switch (variant) {
                    case 0 -> polyline(9, 3, 9, 5, 5, 5, 5, 7, 10, 7, 10, 9, 6, 9, 6, 12);
                    case 1 -> polyline(6, 3, 6, 5, 10, 5, 10, 7, 5, 7, 5, 10, 9, 10, 9, 12);
                    default -> polyline(10, 3, 10, 5, 6, 5, 6, 6, 10, 6, 10, 8, 5, 8, 5, 10, 8, 10, 8, 12);
                });
                if (extra >= 1) {
                    paths.add(switch (variant) {
                        case 0 -> polyline(10, 7, 11, 7, 11, 5, 12, 5);
                        case 1 -> polyline(10, 6, 12, 6, 12, 5);
                        default -> polyline(10, 8, 11, 8, 11, 10, 12, 10);
                    });
                }
                if (extra >= 2) {
                    paths.add(switch (variant) {
                        case 0 -> polyline(5, 7, 4, 7, 4, 9, 3, 9);
                        case 1 -> polyline(5, 8, 4, 8, 4, 6, 3, 6);
                        default -> polyline(5, 8, 4, 8, 4, 10, 3, 10);
                    });
                }
                if (extra >= 3) {
                    paths.add(switch (variant) {
                        case 0 -> polyline(5, 5, 4, 5, 4, 6, 3, 6);
                        case 1 -> polyline(9, 10, 11, 10, 11, 9, 12, 9);
                        default -> polyline(6, 5, 4, 5, 4, 6, 3, 6);
                    });
                }
            }
        }
        return paths;
    }

    private static List<int[]> polyline(int... coords) {
        List<int[]> out = new ArrayList<>();
        int cx = coords[0];
        int cy = coords[1];
        out.add(new int[] { cx, cy });
        for (int i = 2; i < coords.length; i += 2) {
            int tx = coords[i];
            int ty = coords[i + 1];
            while (cx != tx || cy != ty) {
                if (cx != tx) cx += Integer.compare(tx, cx);
                else cy += Integer.compare(ty, cy);
                out.add(new int[] { cx, cy });
            }
        }
        return out;
    }

    private static int[] applySymmetry(int u, int v, int symmetry) {
        if ((symmetry & 1) != 0) u = 15 - u;
        int rot = (symmetry >>> 1) & 3;
        return switch (rot) {
            case 1 -> new int[] { 15 - v, u };
            case 2 -> new int[] { 15 - u, 15 - v };
            case 3 -> new int[] { v, 15 - u };
            default -> new int[] { u, v };
        };
    }

    private static long mixHash(long h) {
        h ^= (h >>> 33);
        h *= 0xff51afd7ed558ccdL;
        h ^= (h >>> 33);
        h *= 0xc4ceb9fe1a85ec53L;
        h ^= (h >>> 33);
        return h;
    }
}
