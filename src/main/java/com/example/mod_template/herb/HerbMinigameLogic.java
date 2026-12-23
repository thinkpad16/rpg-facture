package com.example.mod_template.herb;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Deterministic 3D mushroom harvesting minigame math shared identically by the server hit validator,
 * the client diegetic 3D renderer, and headless JUnit 5 tests for all 4 Mushroom Tiers.
 */
public final class HerbMinigameLogic {

    public record HerbDropResult(int herbCount, int essenceCount, HerbQuality quality, int xp) { }

    public enum CutOutcome {
        PERFECT,
        GOOD,
        MISS,
        THORN_OR_FLARE
    }

    // Voxel-aligned 3D harvest anchor spots on the 4 mushroom clusters
    private static final Vec3[] BROWNCAP_CAPS = new Vec3[] {
        px(6.4, 6.5, 6.8),
        px(11.8, 4.4, 10.4),
        px(4.2, 3.0, 11.8)
    };

    private static final Vec3[] SCARLETCAP_CAPS = new Vec3[] {
        px(8.4, 7.7, 6.8),
        px(4.0, 5.4, 10.4),
        px(11.8, 4.1, 11.2)
    };

    private static final Vec3[] AMBERMOREL_CAPS = new Vec3[] {
        px(7.6, 8.0, 7.2),
        px(11.8, 6.0, 9.8),
        px(4.2, 3.8, 10.8)
    };

    private static final Vec3 GLOOMSHROOM_CROWN = px(8.0, 11.0, 7.6);

    private HerbMinigameLogic() { }

    private static Vec3 px(double x, double y, double z) {
        return new Vec3(x / 16.0, y / 16.0, z / 16.0);
    }

    /** Returns the block-local 3D position of the current primary harvest target node. */
    public static Vec3 activeTargetLocal(RpgHerbTier tier, int stepIndex, long seed) {
        int s = Math.max(0, stepIndex);
        int rot = Math.floorMod(seed, 4);
        return switch (tier) {
            case BROWNCAP -> BROWNCAP_CAPS[(s + rot) % BROWNCAP_CAPS.length];
            case SCARLETCAP -> SCARLETCAP_CAPS[(s + rot) % SCARLETCAP_CAPS.length];
            case AMBERMOREL -> AMBERMOREL_CAPS[(s + rot) % AMBERMOREL_CAPS.length];
            case GLOOMSHROOM -> GLOOMSHROOM_CROWN;
        };
    }

    /**
     * Returns the rotating toxic-mold trap position for {@link RpgHerbTier#AMBERMOREL}
     * (never overlaps the currently active golden cap).
     */
    public static List<Vec3> thornTrapLocals(RpgHerbTier tier, int stepIndex, long seed, float animTicks) {
        if (tier.mechanic() != RpgHerbTier.HerbMechanic.THORN_DODGE) {
            return List.of();
        }
        int rot = Math.floorMod(seed, 4);
        int activeSlot = (Math.max(0, stepIndex) + rot) % AMBERMOREL_CAPS.length;
        int phase = ((int) Math.floor(animTicks / 30.0f) + rot) % AMBERMOREL_CAPS.length;
        int trapSlot = (phase == activeSlot) ? (phase + 1) % AMBERMOREL_CAPS.length : phase;
        return List.of(AMBERMOREL_CAPS[trapSlot]);
    }

    /** Breathing openness {@code [0.0 .. 1.0]} for {@link RpgHerbTier#SCARLETCAP}. */
    public static float bloomOpenness(RpgHerbTier tier, float animTicks, int cutsLanded) {
        if (tier.mechanic() != RpgHerbTier.HerbMechanic.BREATHING_BLOOM) {
            return 1.0f;
        }
        float speed = 0.095f + Math.min(4, cutsLanded) * 0.010f;
        return 0.5f + 0.5f * (float) Math.sin(animTicks * speed);
    }

    /** Smooth 3D figure-8 cavern spore wisp trajectory for {@link RpgHerbTier#GLOOMSHROOM}. */
    public static Vec3 orbitWispLocal(RpgHerbTier tier, float animTicks, int cutsLanded, boolean nightOrRain) {
        float baseSpeed = nightOrRain ? 0.066f : 0.080f;
        float speed = baseSpeed + Math.min(6, cutsLanded) * 0.007f;
        double t = animTicks * speed;

        double radiusXZ = 0.34;
        double radiusY = 0.11;
        double dx = Math.sin(t) * radiusXZ;
        double dz = Math.sin(t) * Math.cos(t) * radiusXZ * 1.15;
        double dy = Math.sin(t * 2.0) * radiusY;
        return GLOOMSHROOM_CROWN.add(dx, dy, dz);
    }

    /** Orbit alignment {@code [0.0 .. 1.0]} ({@code 1.0} = dead-center crossing through crown). */
    public static float orbitAlignment(RpgHerbTier tier, float animTicks, int cutsLanded, boolean nightOrRain) {
        if (tier.mechanic() != RpgHerbTier.HerbMechanic.ORBIT_POLLEN) {
            return 1.0f;
        }
        Vec3 wisp = orbitWispLocal(tier, animTicks, cutsLanded, nightOrRain);
        double d = wisp.distanceTo(GLOOMSHROOM_CROWN);
        return (float) Math.max(0.0, Math.min(1.0, 1.0 - d / 0.36));
    }

    public static CutOutcome evaluateCut(
        RpgHerbTier tier,
        int stepIndex,
        long seed,
        float animTicks,
        boolean nightOrRain,
        Vec3 hitLocal
    ) {
        for (Vec3 thorn : thornTrapLocals(tier, stepIndex, seed, animTicks)) {
            if (hitLocal.distanceTo(thorn) <= 0.17) {
                return CutOutcome.THORN_OR_FLARE;
            }
        }

        Vec3 target = activeTargetLocal(tier, stepIndex, seed);
        double dist = hitLocal.distanceTo(target);

        if (tier.mechanic() == RpgHerbTier.HerbMechanic.ORBIT_POLLEN) {
            Vec3 wisp = orbitWispLocal(tier, animTicks, stepIndex, nightOrRain);
            dist = Math.min(dist, hitLocal.distanceTo(wisp));
        }

        float scale = com.example.mod_template.gather.GatherBalance.windowScale(tier.ordinal());
        double hitR = tier.hitRadiusBlocks() * scale * com.example.mod_template.gather.GatherBalance.AIM_FORGIVENESS;
        double perfR = tier.perfectRadiusBlocks() * scale;
        if (dist > hitR) {
            return CutOutcome.MISS;
        }

        boolean spatialPerfect = dist <= perfR;

        return switch (tier.mechanic()) {
            case NODE_SEQUENCE -> spatialPerfect ? CutOutcome.PERFECT : CutOutcome.GOOD;
            case THORN_DODGE -> {
                // Ambermorel (Tier III) requires BOTH avoiding the rotating mold trap AND catching the spore pulse peak
                float pulse = 0.5f + 0.5f * (float) Math.sin(animTicks * (0.115f + Math.min(5, stepIndex) * 0.010f) + stepIndex * 1.4f);
                if (pulse < 0.35f) {
                    yield CutOutcome.GOOD;
                }
                yield (spatialPerfect && pulse >= 0.72f) ? CutOutcome.PERFECT : CutOutcome.GOOD;
            }
            case BREATHING_BLOOM -> {
                float open = bloomOpenness(tier, animTicks, stepIndex);
                if (open < 0.44f) {
                    yield CutOutcome.MISS;
                }
                yield (open >= 0.78f && spatialPerfect) ? CutOutcome.PERFECT : CutOutcome.GOOD;
            }
            case ORBIT_POLLEN -> {
                float align = orbitAlignment(tier, animTicks, stepIndex, nightOrRain);
                float minGood = nightOrRain ? 0.42f : 0.52f;
                float minPerfect = nightOrRain ? 0.76f : 0.84f;
                if (align < minGood) {
                    yield CutOutcome.MISS;
                }
                yield (align >= minPerfect && spatialPerfect) ? CutOutcome.PERFECT : CutOutcome.GOOD;
            }
        };
    }

    /** Server-side bounded lag-compensated evaluation (up to 3 ticks lookback; never trusts client timestamps). */
    public static CutOutcome evaluateCutCompensated(
        RpgHerbTier tier, int stepIndex, long seed, float serverAnimTicks, boolean nightOrRain, Vec3 hitLocal
    ) {
        CutOutcome now = evaluateCut(tier, stepIndex, seed, serverAnimTicks, nightOrRain, hitLocal);
        if (now == CutOutcome.PERFECT || now == CutOutcome.THORN_OR_FLARE
            || tier.mechanic() == RpgHerbTier.HerbMechanic.NODE_SEQUENCE) {
            return now;
        }
        CutOutcome best = now;
        for (float back = 0.5f; back <= com.example.mod_template.gather.GatherBalance.SERVER_LAG_LOOKBACK_TICKS; back += 0.5f) {
            CutOutcome c = evaluateCut(tier, stepIndex, seed, Math.max(0.0f, serverAnimTicks - back), nightOrRain, hitLocal);
            if (c == CutOutcome.PERFECT) return CutOutcome.PERFECT;
            if (c == CutOutcome.GOOD && best == CutOutcome.MISS) best = CutOutcome.GOOD;
        }
        return best;
    }

    public static HerbDropResult computeDrops(
        RpgHerbTier tier,
        int cutsRequired,
        int perfectCuts,
        int misses,
        boolean nightOrRainBonus,
        float essenceRoll
    ) {
        return computeDrops(tier, cutsRequired, perfectCuts, misses, nightOrRainBonus, essenceRoll, essenceRoll);
    }

    public static HerbDropResult computeDrops(
        RpgHerbTier tier,
        int cutsRequired,
        int perfectCuts,
        int misses,
        boolean nightOrRainBonus,
        float essenceRoll,
        double pristineRoll
    ) {
        int safeCuts = Math.max(1, cutsRequired);
        float perfectRatio = Math.max(0.0f, Math.min(1.0f, (float) perfectCuts / (float) safeCuts));
        double rhythm = com.example.mod_template.gather.GatherBalance.rhythmFromMisses(misses);
        var resolved = com.example.mod_template.gather.GatherBalance.resolveFromCuts(
            tier.ordinal(), safeCuts, perfectCuts, misses, rhythm, pristineRoll);
        HerbQuality quality = resolved.quality();

        int herbCount = switch (quality) {
            case PRISTINE -> 3 + (perfectRatio >= 0.90f ? 1 : 0);
            case CHOICE -> 2 + (perfectRatio >= 0.60f ? 1 : 0);
            case STANDARD -> misses <= 1 ? 2 : 1;
            case CRUSHED -> 1;
        };
        int essenceCount = 0;
        if (quality == HerbQuality.PRISTINE) {
            essenceCount = 1;
        } else if (quality == HerbQuality.CHOICE && essenceRoll < (nightOrRainBonus ? 0.55f : 0.40f)) {
            essenceCount = 1;
        } else if (quality == HerbQuality.STANDARD && misses <= 1 && essenceRoll < 0.18f) {
            essenceCount = 1;
        }

        float xpMult = switch (quality) {
            case PRISTINE -> 1.5f;
            case CHOICE -> 1.15f;
            case STANDARD -> 0.75f;
            case CRUSHED -> 0.35f;
        };
        int xp = Math.max(1, Math.round((tier.baseXp() + perfectCuts * 2) * xpMult));
        return new HerbDropResult(herbCount, essenceCount, quality, xp);
    }

    /**
     * Returns the closest point on the look ray (within {@code [0, maxDist]}) to {@code center}
     * when the ray passes within {@code radius} of {@code center}, or {@code null} otherwise.
     */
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
}
