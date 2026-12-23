package com.example.mod_template.lily;

import com.example.mod_template.herb.HerbQuality;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Pure deterministic 3D geometry & timing math for all 4 floating water lily tiers.
 * Runs identically on client (3D renderer + targeting) and server (validation + drops)
 * with zero Minecraft registry side-effects so JUnit 5 can test every tier cleanly.
 */
public final class LilyMinigameLogic {

    public static final int MAX_LILY_DROPS = 5;

    public enum CutOutcome {
        PERFECT,
        GOOD,
        BEETLE_TRAP,
        MISS
    }

    public record LilyDropResult(int dropCount, HerbQuality quality, int essenceCount, int xp) { }

    private LilyMinigameLogic() { }

    /**
     * Rotates block-local pixel coordinates {@code (px, pz)} in {@code [0..16]} around block center {@code (8, 8)}
     * to match Minecraft blockstate Y-rotation ({@code NORTH=0, EAST=90, SOUTH=180, WEST=270} clockwise from above).
     */
    public static Vec3 rotatedLocalPoint(BlockPos pos, Direction facing, double px, double py, double pz) {
        double dx = (px - 8.0) / 16.0;
        double dz = (pz - 8.0) / 16.0;
        double rx, rz;
        switch (facing) {
            case EAST -> { rx = -dz; rz = dx; }
            case SOUTH -> { rx = -dx; rz = -dz; }
            case WEST -> { rx = dz; rz = -dx; }
            default -> { rx = dx; rz = dz; }
        }
        return new Vec3(pos.getX() + 0.5 + rx, pos.getY() + py / 16.0, pos.getZ() + 0.5 + rz);
    }

    /** Exact 3D world center of the active flower blossom for the current harvest step. */
    public static Vec3 flowerCenterWorld(RpgLilyTier tier, BlockPos pos, Direction facing, int variant, int cutIndex) {
        return switch (tier.mechanic()) {
            case PETAL_BLOOM -> {
                double fx = variant == 0 ? 7.4 : 8.4;
                double fz = variant == 0 ? 7.2 : 7.4;
                yield rotatedLocalPoint(pos, facing, fx, 2.6, fz);
            }
            case RIPPLE_SYNC -> {
                double fx = variant == 0 ? 8.0 : 7.6;
                double fz = variant == 0 ? 7.6 : 8.4;
                double fy = variant == 0 ? 7.4 : 6.8;
                yield rotatedLocalPoint(pos, facing, fx, fy, fz);
            }
            case WATER_STRIDER_DODGE -> {
                boolean first = (cutIndex % 2) == 0;
                double fx, fz, fy;
                if (variant == 0) {
                    fx = first ? 5.6 : 11.0;
                    fz = first ? 5.8 : 10.6;
                    fy = first ? 4.3 : 3.4;
                } else {
                    fx = first ? 10.8 : 5.6;
                    fz = first ? 10.4 : 5.6;
                    fy = first ? 4.4 : 3.4;
                }
                yield rotatedLocalPoint(pos, facing, fx, fy, fz);
            }
            case MOONDEW_DRIFT -> {
                double fx = variant == 0 ? 8.0 : 7.8;
                double fz = variant == 0 ? 8.0 : 8.2;
                yield rotatedLocalPoint(pos, facing, fx, 4.4, fz);
            }
        };
    }

    /** Tier I (Meadow Water Lily): soft petal bloom swell [0..1]; calm generous peak. */
    public static float meadowPetalBloom(float animTicks, int cutIndex) {
        float speed = 0.056f + cutIndex * 0.006f;
        return 0.5f + 0.5f * (float) Math.sin(animTicks * speed + cutIndex * 1.1f);
    }

    /** Tier II (Pond Lotus): expanding pond ripple radius fraction [0..1) cycling smoothly outward. */
    public static float lotusRipplePhase(float animTicks, int cutIndex) {
        float cycle = Math.max(36.0f, 52.0f - cutIndex * 4.0f);
        float raw = animTicks / cycle + cutIndex * 0.27f;
        return raw - (float) Math.floor(raw);
    }

    /** Tier II (Pond Lotus): alignment [0..1] when expanding water ripple crosses the target catch ring (0.64). */
    public static float lotusRippleAlignment(float animTicks, int cutIndex) {
        float phase = lotusRipplePhase(animTicks, cutIndex);
        float target = 0.64f;
        float window = 0.22f;
        return Math.max(0.0f, 1.0f - Math.abs(phase - target) / window);
    }

    /** Tier III (Golden Spatterdock): skittering dark pond-beetle orbiting along the lily pad rim. */
    public static Vec3 spatterdockBeetleWorld(BlockPos pos, Direction facing, int variant, int cutIndex, float animTicks) {
        Vec3 center = flowerCenterWorld(RpgLilyTier.SPATTERDOCK, pos, facing, variant, cutIndex);
        double ang = animTicks * (0.064 + cutIndex * 0.007) + cutIndex * 2.2;
        double radius = 0.24;
        return new Vec3(
            center.x + Math.cos(ang) * radius,
            pos.getY() + 0.14 + Math.abs(Math.sin(ang * 2.0)) * 0.05,
            center.z + Math.sin(ang) * radius
        );
    }

    /** Tier IV (Moondew Water Lily): glowing pearl moon-dew mote drifting serenely over the chalice. */
    public static Vec3 moondewOrbWorld(BlockPos pos, Direction facing, int variant, int cutIndex, float animTicks, boolean nightOrRain) {
        Vec3 chalice = flowerCenterWorld(RpgLilyTier.MOONDEW, pos, facing, variant, cutIndex);
        double speed = (nightOrRain ? 0.054 : 0.072) + cutIndex * 0.005;
        double phase = animTicks * speed + cutIndex * 1.6;
        // Graceful figure-8 that descends gently straight into the chalice whenever sin(phase) == 0!
        double ox = Math.sin(phase) * 0.28;
        double oz = Math.sin(phase * 2.0) * 0.16;
        double oy = Math.abs(Math.sin(phase)) * 0.22;
        return new Vec3(chalice.x + ox, chalice.y + oy, chalice.z + oz);
    }

    /** Tier IV (Moondew Water Lily): proximity alignment [0..1] between moon-dew mote and pearl chalice. */
    public static float moondewAlignment(BlockPos pos, Direction facing, int variant, int cutIndex, float animTicks, boolean nightOrRain) {
        Vec3 chalice = flowerCenterWorld(RpgLilyTier.MOONDEW, pos, facing, variant, cutIndex);
        Vec3 orb = moondewOrbWorld(pos, facing, variant, cutIndex, animTicks, nightOrRain);
        double dist = orb.distanceTo(chalice);
        return (float) Math.max(0.0, 1.0 - dist / 0.36);
    }

    /** Evaluates a 3D click on a floating RPG water lily. */
    public static CutOutcome evaluateCut(
        RpgLilyTier tier,
        BlockPos pos,
        Direction facing,
        int variant,
        int cutIndex,
        float animTicks,
        boolean nightOrRain,
        Vec3 hitWorld
    ) {
        Vec3 flower = flowerCenterWorld(tier, pos, facing, variant, cutIndex);

        if (tier.mechanic() == RpgLilyTier.LilyMechanic.WATER_STRIDER_DODGE) {
            Vec3 beetle = spatterdockBeetleWorld(pos, facing, variant, cutIndex, animTicks);
            if (hitWorld.distanceTo(beetle) <= 0.165) {
                return CutOutcome.BEETLE_TRAP;
            }
        }

        double dist = hitWorld.distanceTo(flower);
        float scale = com.example.mod_template.gather.GatherBalance.windowScale(tier.ordinal());
        double forgive = com.example.mod_template.gather.GatherBalance.AIM_FORGIVENESS;
        return switch (tier.mechanic()) {
            case PETAL_BLOOM -> {
                if (dist > 0.36 * scale * forgive) yield CutOutcome.MISS;
                float bloom = meadowPetalBloom(animTicks, cutIndex);
                if (dist <= 0.24 * scale && bloom >= 0.50f) yield CutOutcome.PERFECT;
                yield CutOutcome.GOOD;
            }
            case RIPPLE_SYNC -> {
                if (dist > 0.44 * scale * forgive) yield CutOutcome.MISS;
                float align = lotusRippleAlignment(animTicks, cutIndex);
                if (align < 0.36f) yield CutOutcome.MISS;
                yield (align >= 0.76f && dist <= 0.28 * scale) ? CutOutcome.PERFECT : CutOutcome.GOOD;
            }
            case WATER_STRIDER_DODGE -> {
                if (dist > 0.34 * scale * forgive) yield CutOutcome.MISS;
                yield dist <= 0.21 * scale ? CutOutcome.PERFECT : CutOutcome.GOOD;
            }
            case MOONDEW_DRIFT -> {
                Vec3 orb = moondewOrbWorld(pos, facing, variant, cutIndex, animTicks, nightOrRain);
                if (dist > 0.38 * scale * forgive && hitWorld.distanceTo(orb) > 0.26 * scale * forgive) yield CutOutcome.MISS;
                float align = moondewAlignment(pos, facing, variant, cutIndex, animTicks, nightOrRain);
                float minGood = nightOrRain ? 0.42f : 0.52f;
                float minPerfect = nightOrRain ? 0.76f : 0.84f;
                if (align < minGood) yield CutOutcome.MISS;
                yield align >= minPerfect ? CutOutcome.PERFECT : CutOutcome.GOOD;
            }
        };
    }

    /** Server-side bounded lag-compensated evaluation (up to 3 ticks lookback; never trusts client timestamps). */
    public static CutOutcome evaluateCutCompensated(
        RpgLilyTier tier, BlockPos pos, Direction facing, int variant, int cutIndex,
        float serverAnimTicks, boolean nightOrRain, Vec3 hitWorld
    ) {
        CutOutcome now = evaluateCut(tier, pos, facing, variant, cutIndex, serverAnimTicks, nightOrRain, hitWorld);
        if (now == CutOutcome.PERFECT || now == CutOutcome.BEETLE_TRAP) {
            return now;
        }
        CutOutcome best = now;
        for (float back = 0.5f; back <= com.example.mod_template.gather.GatherBalance.SERVER_LAG_LOOKBACK_TICKS; back += 0.5f) {
            CutOutcome c = evaluateCut(tier, pos, facing, variant, cutIndex, Math.max(0.0f, serverAnimTicks - back), nightOrRain, hitWorld);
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

    /**
     * Computes harvested water lily drops, HerbQuality grade, rare essence bonus, and XP.
     * Lilies blooming inside a natural cluster ({@code nearbyLilies >= 2}) yield +1 lush pond bonus!
     */
    public static LilyDropResult computeDrops(
        RpgLilyTier tier,
        int nearbyLilies,
        int totalCuts,
        int perfectCuts,
        int misses,
        boolean bypassCrushed,
        float essenceRoll
    ) {
        return computeDrops(tier, nearbyLilies, totalCuts, perfectCuts, misses, bypassCrushed, essenceRoll, essenceRoll);
    }

    public static LilyDropResult computeDrops(
        RpgLilyTier tier,
        int nearbyLilies,
        int totalCuts,
        int perfectCuts,
        int misses,
        boolean bypassCrushed,
        float essenceRoll,
        double pristineRoll
    ) {
        if (bypassCrushed) {
            return new LilyDropResult(1, HerbQuality.CRUSHED, 0, Math.max(1, tier.tierLevel()));
        }

        double rhythm = com.example.mod_template.gather.GatherBalance.rhythmFromMisses(misses);
        var resolved = com.example.mod_template.gather.GatherBalance.resolveFromCuts(
            tier.ordinal(), totalCuts, perfectCuts, misses, rhythm, pristineRoll);
        HerbQuality quality = resolved.quality();

        int baseDrops = switch (quality) {
            case PRISTINE -> 3;
            case CHOICE -> 2;
            case STANDARD -> 2;
            case CRUSHED -> 1;
        };
        int clusterBonus = (nearbyLilies >= 2 && quality != HerbQuality.CRUSHED) ? 1 : 0;
        int totalDrops = Math.min(MAX_LILY_DROPS, baseDrops + clusterBonus + (perfectCuts == totalCuts && totalCuts >= 4 ? 1 : 0));

        int essence = 0;
        if (quality == HerbQuality.PRISTINE) {
            essence = 1;
        } else if (quality == HerbQuality.CHOICE && essenceRoll < (0.30f + tier.tierLevel() * 0.05f)) {
            essence = 1;
        }

        int xp = tier.tierLevel() * 3 + perfectCuts * 2 + (quality == HerbQuality.PRISTINE ? 5 : 0);
        return new LilyDropResult(totalDrops, quality, essence, xp);
    }
}
