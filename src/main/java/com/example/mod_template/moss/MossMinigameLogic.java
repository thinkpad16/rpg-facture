package com.example.mod_template.moss;

import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.ore.OreFaceBasis;
import com.example.mod_template.ore.VeinCluster.SurfaceNode;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure deterministic 3D harvesting math for connected multi-face moss carpets across all 4 tiers.
 * Works identically on horizontal floors, vertical walls, ceilings, and 90° folded carpets!
 */
public final class MossMinigameLogic {

    /** Height above the supporting surface (in blocks) where active moss nodes hover (~2.1px). */
    public static final double NODE_HOVER_HEIGHT = 2.1 / 16.0;
    public static final int MAX_CLUSTER_CLUMP_DROPS = 6;

    public enum CutOutcome {
        PERFECT,
        GOOD,
        THORN_OR_BLIGHT,
        MISS
    }

    public record MossDropResult(int clumpCount, HerbQuality quality, int essenceCount, int xp) { }

    private MossMinigameLogic() { }

    /** Deterministically picks the active moss face in the connected cluster for cut {@code cutIndex}. */
    public static SurfaceNode activeNode(MossCluster cluster, int cutIndex, long seed) {
        List<SurfaceNode> nodes = cluster.nodes();
        if (nodes.isEmpty()) {
            return cluster.controller();
        }
        if (nodes.size() == 1) {
            return nodes.getFirst();
        }
        int start = Math.floorMod((int) (seed ^ (seed >>> 17)), nodes.size());
        // Walk with a coprime stride so cuts sweep cleanly across the whole connected carpet
        int stride = nodes.size() <= 2 ? 1 : ((nodes.size() % 2 == 0) ? 3 : 2);
        while (gcd(stride, nodes.size()) != 1) {
            stride++;
        }
        int idx = Math.floorMod(start + cutIndex * stride, nodes.size());
        return nodes.get(idx);
    }

    /** Exact pixel (uPx, vPx) in [4.0..12.0] on the active face where the glowing node sits. */
    public static float[] activeNodeUV(int cutIndex, long seed) {
        long h = seed * 31L + cutIndex * 0x9E3779B97F4A7C15L;
        h ^= (h >>> 30);
        h *= 0xBF58476D1CE4E5B9L;
        h ^= (h >>> 27);
        int uBucket = Math.floorMod(h, 5);
        int vBucket = Math.floorMod(h >>> 8, 5);
        float u = 4.4f + uBucket * 1.8f;
        float v = 4.4f + vBucket * 1.8f;
        return new float[] { u, v };
    }

    /** World-space center of the active harvesting node on the connected moss carpet. */
    public static Vec3 activeTargetWorld(MossCluster cluster, int cutIndex, long seed) {
        SurfaceNode node = activeNode(cluster, cutIndex, seed);
        float[] uv = activeNodeUV(cutIndex, seed);
        return OreFaceBasis.of(node.facing()).toWorld(node.pos(), uv[0], uv[1], NODE_HOVER_HEIGHT);
    }

    /** Mist Moss (Tier II): smooth breathing mist openness in [0..1]. */
    public static float bloomOpenness(RpgMossTier tier, float animTicks, int cutIndex) {
        float speed = 0.088f + cutIndex * 0.008f;
        return 0.5f + 0.5f * (float) Math.sin(animTicks * speed);
    }

    /** Amber Moss (Tier III): crimson dry-blight cross rotating tangent to the active moss face. */
    public static List<Vec3> blightTrapWorlds(MossCluster cluster, int cutIndex, long seed, float animTicks) {
        if (cluster.tier().mechanic() != RpgMossTier.MossMechanic.THORN_DODGE) {
            return List.of();
        }
        SurfaceNode node = activeNode(cluster, cutIndex, seed);
        OreFaceBasis basis = OreFaceBasis.of(node.facing());
        float[] uv = activeNodeUV(cutIndex, seed);
        double ang = animTicks * 0.045 + cutIndex * 2.1 + (seed & 7);
        double orbitPx = 4.2;
        double tu = Math.max(2.0, Math.min(14.0, uv[0] + Math.cos(ang) * orbitPx));
        double tv = Math.max(2.0, Math.min(14.0, uv[1] + Math.sin(ang) * orbitPx));
        List<Vec3> out = new ArrayList<>(1);
        out.add(basis.toWorld(node.pos(), tu, tv, NODE_HOVER_HEIGHT + 0.02));
        return out;
    }

    /** Starlight Moss (Tier IV): orbiting starlight wisp sweeping tangent to the active moss face. */
    public static Vec3 orbitWispWorld(MossCluster cluster, int cutIndex, long seed, float animTicks, boolean nightOrRain) {
        SurfaceNode node = activeNode(cluster, cutIndex, seed);
        OreFaceBasis basis = OreFaceBasis.of(node.facing());
        float[] uv = activeNodeUV(cutIndex, seed);
        float speed = (nightOrRain ? 0.062f : 0.078f) + cutIndex * 0.005f;
        double angle = animTicks * speed + cutIndex * 1.45;
        // Loops directly through the target node (uv[0], uv[1]) whenever sin(angle) == 0 & cos(angle) == 1!
        double du = (Math.cos(angle) - 1.0) * 3.1;
        double dv = Math.sin(angle) * 3.1;
        double lift = NODE_HOVER_HEIGHT + 0.03 + 0.04 * (1.0 - Math.cos(angle)) * 0.5;
        return basis.toWorld(node.pos(), uv[0] + du, uv[1] + dv, lift);
    }

    /** Starlight alignment in [0..1] (1.0 when wisp passes directly through the target ring). */
    public static float orbitAlignment(RpgMossTier tier, float animTicks, int cutIndex, boolean nightOrRain) {
        float speed = (nightOrRain ? 0.062f : 0.078f) + cutIndex * 0.005f;
        double angle = animTicks * speed + cutIndex * 1.45;
        return (float) (0.5 + 0.5 * Math.cos(angle));
    }

    /** Evaluates a 3D world-space click against the active moss mechanic. */
    public static CutOutcome evaluateCut(
        MossCluster cluster,
        int cutIndex,
        long seed,
        float animTicks,
        boolean nightOrRain,
        Vec3 hitWorld
    ) {
        RpgMossTier tier = cluster.tier();
        // 1. Check blight traps first (Amber Moss)
        for (Vec3 trap : blightTrapWorlds(cluster, cutIndex, seed, animTicks)) {
            if (hitWorld.distanceTo(trap) <= 0.165) {
                return CutOutcome.THORN_OR_BLIGHT;
            }
        }

        Vec3 target = activeTargetWorld(cluster, cutIndex, seed);
        double dist = hitWorld.distanceTo(target);
        float scale = com.example.mod_template.gather.GatherBalance.windowScale(tier.ordinal());
        boolean inGood = dist <= tier.hitRadiusBlocks() * scale * com.example.mod_template.gather.GatherBalance.AIM_FORGIVENESS;
        boolean inPerfect = dist <= tier.perfectRadiusBlocks() * scale;

        return switch (tier.mechanic()) {
            case NODE_SEQUENCE, THORN_DODGE -> {
                if (inPerfect) yield CutOutcome.PERFECT;
                if (inGood) yield CutOutcome.GOOD;
                yield CutOutcome.MISS;
            }
            case BREATHING_BLOOM -> {
                if (!inGood) yield CutOutcome.MISS;
                float open = bloomOpenness(tier, animTicks, cutIndex);
                if (open < 0.44f) yield CutOutcome.MISS;
                if (open >= 0.78f && inPerfect) yield CutOutcome.PERFECT;
                yield CutOutcome.GOOD;
            }
            case ORBIT_POLLEN -> {
                Vec3 wisp = orbitWispWorld(cluster, cutIndex, seed, animTicks, nightOrRain);
                boolean nearEither = inGood || hitWorld.distanceTo(wisp) <= 0.20 * scale * com.example.mod_template.gather.GatherBalance.AIM_FORGIVENESS;
                if (!nearEither) yield CutOutcome.MISS;
                float align = orbitAlignment(tier, animTicks, cutIndex, nightOrRain);
                float minGood = nightOrRain ? 0.42f : 0.52f;
                float minPerfect = nightOrRain ? 0.76f : 0.84f;
                if (align < minGood) yield CutOutcome.MISS;
                if (align >= minPerfect && inPerfect) yield CutOutcome.PERFECT;
                yield CutOutcome.GOOD;
            }
        };
    }

    /** Server-side bounded lag-compensated evaluation (up to 3 ticks lookback; never trusts client timestamps). */
    public static CutOutcome evaluateCutCompensated(
        MossCluster cluster, int cutIndex, long seed, float serverAnimTicks, boolean nightOrRain, Vec3 hitWorld
    ) {
        CutOutcome now = evaluateCut(cluster, cutIndex, seed, serverAnimTicks, nightOrRain, hitWorld);
        if (now == CutOutcome.PERFECT || now == CutOutcome.THORN_OR_BLIGHT
            || cluster.tier().mechanic() == RpgMossTier.MossMechanic.NODE_SEQUENCE) {
            return now;
        }
        CutOutcome best = now;
        for (float back = 0.5f; back <= com.example.mod_template.gather.GatherBalance.SERVER_LAG_LOOKBACK_TICKS; back += 0.5f) {
            CutOutcome c = evaluateCut(cluster, cutIndex, seed, Math.max(0.0f, serverAnimTicks - back), nightOrRain, hitWorld);
            if (c == CutOutcome.PERFECT) return CutOutcome.PERFECT;
            if (c == CutOutcome.GOOD && best == CutOutcome.MISS) best = CutOutcome.GOOD;
        }
        return best;
    }

    /** Closest point on the look ray (within {@code [0, maxDist]}) to {@code center} if within {@code radius}, else null. */
    public static Vec3 raySphereHit(Vec3 rayOrigin, Vec3 rayDir, Vec3 center, double radius, double maxDist) {
        double dirLenSqr = rayDir.lengthSqr();
        if (dirLenSqr < 1.0e-12) {
            return null;
        }
        Vec3 dir = Math.abs(dirLenSqr - 1.0) > 1.0e-6 ? rayDir.scale(1.0 / Math.sqrt(dirLenSqr)) : rayDir;
        Vec3 toCenter = center.subtract(rayOrigin);
        double t = toCenter.dot(dir);
        if (t < 0.0) {
            return toCenter.lengthSqr() <= radius * radius ? rayOrigin : null;
        }
        if (t > maxDist + radius) {
            return null;
        }
        Vec3 closest = rayOrigin.add(dir.scale(Math.min(t, maxDist)));
        return closest.distanceToSqr(center) <= radius * radius ? closest : null;
    }

    /** Computes quality-tagged moss drops + rare essence + XP scaling with cluster size, speed timer & mastery. */
    public static MossDropResult computeDrops(
        RpgMossTier tier,
        int clusterFaces,
        int totalCuts,
        int perfectCuts,
        int misses,
        boolean nightOrRain,
        float essenceRoll
    ) {
        return computeDrops(tier, clusterFaces, totalCuts, perfectCuts, misses, nightOrRain, essenceRoll, 0L, essenceRoll);
    }

    public static MossDropResult computeDrops(
        RpgMossTier tier,
        int clusterFaces,
        int totalCuts,
        int perfectCuts,
        int misses,
        boolean nightOrRain,
        float essenceRoll,
        long elapsedTicks,
        double pristineRoll
    ) {
        int faces = Math.max(1, Math.min(MossCluster.MAX_CLUSTER_SIZE, clusterFaces));
        double rhythm = elapsedTicks > 0
            ? Math.min(com.example.mod_template.gather.GatherBalance.mossRhythmScore(tier.ordinal(), totalCuts, elapsedTicks),
                com.example.mod_template.gather.GatherBalance.rhythmFromMisses(misses))
            : com.example.mod_template.gather.GatherBalance.rhythmFromMisses(misses);
        var resolved = com.example.mod_template.gather.GatherBalance.resolveFromCuts(
            tier.ordinal(), totalCuts, perfectCuts, misses, rhythm, pristineRoll);
        HerbQuality quality = resolved.quality();

        // Larger connected moss blankets give more clumps (1..6 max), scaled by harvest quality
        int sizeBonus = Math.min(3, (faces - 1) / 3);
        int qualityBase = switch (quality) {
            case PRISTINE -> 3;
            case CHOICE -> 2;
            case STANDARD -> 1;
            case CRUSHED -> 1;
        };
        int clumpCount = Math.max(1, Math.min(MAX_CLUSTER_CLUMP_DROPS, qualityBase + sizeBonus - (misses >= 4 ? 1 : 0)));

        int essenceCount = 0;
        if (quality == HerbQuality.PRISTINE) {
            essenceCount = 1;
        } else if (quality == HerbQuality.CHOICE) {
            float chance = 0.22f + (faces >= 6 ? 0.12f : 0.0f) + (nightOrRain && tier == RpgMossTier.STARLIGHT ? 0.18f : 0.0f);
            if (essenceRoll < chance) {
                essenceCount = 1;
            }
        }

        int xp = (tier.tierLevel() * 3) + (quality.level() * 2) + Math.min(6, faces / 2) + essenceCount * 4;
        return new MossDropResult(clumpCount, quality, essenceCount, xp);
    }

    private static int gcd(int a, int b) {
        while (b != 0) {
            int t = a % b;
            a = b;
            b = t;
        }
        return Math.abs(a);
    }
}
