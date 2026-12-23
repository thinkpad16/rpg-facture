package com.example.mod_template.bamboo;

import com.example.mod_template.herb.HerbQuality;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure deterministic vertical 3D harvesting math for all 4 segmented RPG Bamboo tiers:
 * <ol>
 *   <li>{@code JADE} ({@code ASCENDING_JOINTS}): crisp joint-by-joint cut climbing upward along the culm.</li>
 *   <li>{@code MIST} ({@code SLIDING_SAP_RING}): horizontal mist ring glides smoothly up & down the stalk —
 *       slice right as it crosses the target joint notch!</li>
 *   <li>{@code AMBER} ({@code KNOT_DODGE}): crimson thorn-knots orbit horizontally around the stalk —
 *       cut the clean golden joint without clipping a thorn-knot!</li>
 *   <li>{@code MOON} ({@code SPIRAL_SPIRIT}): luminous 3D spirit wisp spirals helically up & around the stalk —
 *       intercept as it passes through the moon-ring!</li>
 * </ol>
 */
public final class BambooMinigameLogic {

    public static final int MAX_STALK_DROPS = 6;
    /** Radius of horizontal slice rings & orbiting knots around the bamboo center axis (in blocks). */
    public static final double RING_RADIUS = 0.25;

    public enum CutOutcome {
        PERFECT,
        GOOD,
        THORN_KNOT,
        MISS
    }

    public record BambooDropResult(int stalkCount, HerbQuality quality, int essenceCount, int xp) { }

    private BambooMinigameLogic() { }

    /**
     * Exact world-space Y height of the active bamboo joint for {@code cutIndex}:
     * smoothly ascends bottom-to-top up the vertical stalk!
     */
    public static double activeJointWorldY(BambooStalk stalk, int cutIndex) {
        int total = Math.max(1, stalk.totalCutsRequired());
        int clamped = Math.max(0, Math.min(total - 1, cutIndex));
        double minY = stalk.basePos().getY() + 0.34;
        double maxY = stalk.basePos().getY() + Math.max(0.76, stalk.height() - 0.34);
        if (total == 1) {
            return (minY + maxY) * 0.5;
        }
        double frac = (double) clamped / (double) (total - 1);
        return minY + (maxY - minY) * frac;
    }

    /** World-space center of the active horizontal slice ring on the bamboo culm. */
    public static Vec3 activeJointCenter(BambooStalk stalk, int cutIndex) {
        return new Vec3(
            stalk.basePos().getX() + 0.5,
            activeJointWorldY(stalk, cutIndex),
            stalk.basePos().getZ() + 0.5
        );
    }

    /** Mist Bamboo (Tier II): smooth vertical Y position of the gliding mist-sap ring along the stalk. */
    public static double slidingRingWorldY(BambooStalk stalk, float animTicks, int cutIndex) {
        double minY = stalk.basePos().getY() + 0.22;
        double maxY = stalk.basePos().getY() + Math.max(0.84, stalk.height() - 0.22);
        float speed = (0.068f + cutIndex * 0.008f) / Math.max(1.0f, (float) Math.sqrt(stalk.height()));
        double wave = 0.5 + 0.5 * Math.sin(animTicks * speed + cutIndex * 1.15);
        return minY + (maxY - minY) * wave;
    }

    /** Mist Bamboo (Tier II): alignment score in [0..1] (1.0 when gliding sap ring matches active joint Y). */
    public static float slidingRingAlignment(BambooStalk stalk, float animTicks, int cutIndex) {
        double targetY = activeJointWorldY(stalk, cutIndex);
        double ringY = slidingRingWorldY(stalk, animTicks, cutIndex);
        double span = Math.max(0.32, 0.28 + stalk.height() * 0.055);
        double diff = Math.abs(ringY - targetY);
        return (float) Math.max(0.0, 1.0 - diff / span);
    }

    /** Amber Cane (Tier III): crimson spiky thorn-knots orbiting horizontally around the active joint circumference. */
    public static List<Vec3> thornKnotWorlds(BambooStalk stalk, int cutIndex, float animTicks) {
        if (stalk.tier().mechanic() != RpgBambooTier.BambooMechanic.KNOT_DODGE) {
            return List.of();
        }
        Vec3 center = activeJointCenter(stalk, cutIndex);
        double speed = 0.048 + cutIndex * 0.005;
        double baseAng = animTicks * speed + cutIndex * 1.9 + (stalk.stalkSeed() & 7);
        int count = (cutIndex >= 2) ? 2 : 1;
        List<Vec3> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            double ang = baseAng + i * Math.PI;
            out.add(new Vec3(
                center.x + Math.cos(ang) * (RING_RADIUS + 0.03),
                center.y,
                center.z + Math.sin(ang) * (RING_RADIUS + 0.03)
            ));
        }
        return out;
    }

    /** Moon Bamboo (Tier IV): luminous 3D spirit wisp spiraling helically around the vertical stalk. */
    public static Vec3 spiralWispWorld(BambooStalk stalk, int cutIndex, float animTicks, boolean nightOrRain) {
        Vec3 center = activeJointCenter(stalk, cutIndex);
        float speed = (nightOrRain ? 0.060f : 0.078f) + cutIndex * 0.005f;
        double phase = animTicks * speed + cutIndex * 1.4;
        // Helical oscillation centered around active joint: crosses Y=center.y with smallest radius when cos(phase)==1!
        double yOff = Math.sin(phase) * 0.42;
        double radius = RING_RADIUS + 0.07 + 0.08 * (1.0 - Math.cos(phase)) * 0.5;
        double swirl = phase * 2.0;
        return new Vec3(
            center.x + Math.cos(swirl) * radius,
            center.y + yOff,
            center.z + Math.sin(swirl) * radius
        );
    }

    /** Moon Bamboo (Tier IV): alignment score in [0..1] (1.0 when spiral wisp passes right through the moon-ring). */
    public static float spiralAlignment(BambooStalk stalk, int cutIndex, float animTicks, boolean nightOrRain) {
        float speed = (nightOrRain ? 0.060f : 0.078f) + cutIndex * 0.005f;
        double phase = animTicks * speed + cutIndex * 1.4;
        return (float) (0.5 + 0.5 * Math.cos(phase));
    }

    /** Evaluates a 3D world-space cut click against the active bamboo joint & tier mechanic. */
    public static CutOutcome evaluateCut(
        BambooStalk stalk,
        int cutIndex,
        float animTicks,
        boolean nightOrRain,
        Vec3 hitWorld
    ) {
        RpgBambooTier tier = stalk.tier();

        // 1. Check orbiting crimson thorn-knots first (Amber Cane)
        for (Vec3 knot : thornKnotWorlds(stalk, cutIndex, animTicks)) {
            if (hitWorld.distanceTo(knot) <= 0.175) {
                return CutOutcome.THORN_KNOT;
            }
        }

        Vec3 center = activeJointCenter(stalk, cutIndex);
        double horizDist = Math.hypot(hitWorld.x - center.x, hitWorld.z - center.z);
        double vertDist = Math.abs(hitWorld.y - center.y);
        float scale = com.example.mod_template.gather.GatherBalance.windowScale(tier.ordinal());
        double hitR = tier.hitRadiusBlocks() * scale * com.example.mod_template.gather.GatherBalance.AIM_FORGIVENESS;
        double perfR = tier.perfectRadiusBlocks() * scale;
        // Cylindrical horizontal ring check matching the real 3D slice ring wrapped around the culm!
        boolean inGood = horizDist <= (RING_RADIUS + hitR) && vertDist <= hitR;
        boolean inPerfect = horizDist <= (RING_RADIUS + perfR) && vertDist <= perfR;

        return switch (tier.mechanic()) {
            case ASCENDING_JOINTS, KNOT_DODGE -> {
                if (inPerfect) yield CutOutcome.PERFECT;
                if (inGood) yield CutOutcome.GOOD;
                yield CutOutcome.MISS;
            }
            case SLIDING_SAP_RING -> {
                double ringY = slidingRingWorldY(stalk, animTicks, cutIndex);
                boolean nearEither = inGood || (horizDist <= (RING_RADIUS + 0.28 * scale) && Math.abs(hitWorld.y - ringY) <= 0.26 * scale);
                if (!nearEither) yield CutOutcome.MISS;
                float align = slidingRingAlignment(stalk, animTicks, cutIndex);
                if (align < 0.42f) yield CutOutcome.MISS;
                if (align >= 0.78f && inPerfect) yield CutOutcome.PERFECT;
                yield CutOutcome.GOOD;
            }
            case SPIRAL_SPIRIT -> {
                // Moon Bamboo (Tier IV): tightened spiral rhythm + spatial ring accuracy (no more effortless PERFECT!)
                Vec3 wisp = spiralWispWorld(stalk, cutIndex, animTicks, nightOrRain);
                boolean nearEither = inGood || hitWorld.distanceTo(wisp) <= 0.22 * scale * com.example.mod_template.gather.GatherBalance.AIM_FORGIVENESS;
                if (!nearEither) yield CutOutcome.MISS;
                float align = spiralAlignment(stalk, cutIndex, animTicks, nightOrRain);
                float minGood = nightOrRain ? 0.46f : 0.56f;
                float minPerfect = nightOrRain ? 0.80f : 0.86f;
                if (align < minGood) yield CutOutcome.MISS;
                if (align >= minPerfect && inPerfect) yield CutOutcome.PERFECT;
                yield CutOutcome.GOOD;
            }
        };
    }

    /** Server-side bounded lag-compensated evaluation (up to 3 ticks lookback; never trusts client timestamps). */
    public static CutOutcome evaluateCutCompensated(
        BambooStalk stalk, int cutIndex, float serverAnimTicks, boolean nightOrRain, Vec3 hitWorld
    ) {
        CutOutcome now = evaluateCut(stalk, cutIndex, serverAnimTicks, nightOrRain, hitWorld);
        if (now == CutOutcome.PERFECT || now == CutOutcome.THORN_KNOT
            || stalk.tier().mechanic() == RpgBambooTier.BambooMechanic.ASCENDING_JOINTS) {
            return now;
        }
        CutOutcome best = now;
        for (float back = 0.5f; back <= com.example.mod_template.gather.GatherBalance.SERVER_LAG_LOOKBACK_TICKS; back += 0.5f) {
            CutOutcome c = evaluateCut(stalk, cutIndex, Math.max(0.0f, serverAnimTicks - back), nightOrRain, hitWorld);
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

    /** Computes quality-graded harvested bamboo stalks + rare essence + XP scaling with height & mastery. */
    public static BambooDropResult computeDrops(
        RpgBambooTier tier,
        int stalkHeight,
        int totalCuts,
        int perfectCuts,
        int misses,
        boolean nightOrRain,
        float essenceRoll
    ) {
        return computeDrops(tier, stalkHeight, totalCuts, perfectCuts, misses, nightOrRain, essenceRoll, essenceRoll);
    }

    public static BambooDropResult computeDrops(
        RpgBambooTier tier,
        int stalkHeight,
        int totalCuts,
        int perfectCuts,
        int misses,
        boolean nightOrRain,
        float essenceRoll,
        double pristineRoll
    ) {
        int h = Math.max(1, Math.min(BambooStalk.MAX_HEIGHT, stalkHeight));
        double rhythm = com.example.mod_template.gather.GatherBalance.rhythmFromMisses(misses);
        var resolved = com.example.mod_template.gather.GatherBalance.resolveFromCuts(
            tier.ordinal(), totalCuts, perfectCuts, misses, rhythm, pristineRoll);
        HerbQuality quality = resolved.quality();

        int heightBonus = Math.min(3, Math.max(0, h - 1));
        int qualityBase = switch (quality) {
            case PRISTINE -> 3;
            case CHOICE -> 2;
            case STANDARD -> 1;
            case CRUSHED -> 1;
        };
        int stalkCount = Math.max(1, Math.min(MAX_STALK_DROPS, qualityBase + heightBonus - (misses >= 4 ? 1 : 0)));

        int essenceCount = 0;
        if (quality == HerbQuality.PRISTINE) {
            essenceCount = 1;
        } else if (quality == HerbQuality.CHOICE) {
            float chance = 0.22f + (h >= 4 ? 0.12f : 0.0f) + (nightOrRain && tier == RpgBambooTier.MOON ? 0.20f : 0.0f);
            if (essenceRoll < chance) {
                essenceCount = 1;
            }
        }

        int xp = (tier.tierLevel() * 3) + (quality.level() * 2) + h + essenceCount * 4;
        return new BambooDropResult(stalkCount, quality, essenceCount, xp);
    }
}
