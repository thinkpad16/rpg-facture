package net.ledok.potions_ld.vitality;

import com.example.mod_template.herb.HerbQuality;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Deterministic 3D Vitality Bush harvesting minigame math shared identically by the server validator,
 * the client diegetic 3D renderer, and headless JUnit 5 tests across all 5 Vitality Bush tiers.
 */
public final class VitalityMinigameLogic {

    public record VitalityDropResult(int herbCount, int seedCount, HerbQuality quality, int xp) { }

    public enum CutOutcome {
        PERFECT,
        GOOD,
        MISS,
        BRAMBLE_THORN
    }

    // 3D berry-cluster harvest anchors aligned directly to the protruding 3D berry clusters on the canopy
    private static final Vec3[] CANOPY_BERRIES = new Vec3[] {
        px(4.2, 9.8, 4.8),
        px(11.8, 10.6, 5.4),
        px(5.2, 11.4, 11.6),
        px(11.6, 8.2, 11.4)
    };

    private static final Vec3 CROWN_CENTER = px(8.0, 12.6, 8.0);

    private VitalityMinigameLogic() { }

    private static Vec3 px(double x, double y, double z) {
        return new Vec3(x / 16.0, y / 16.0, z / 16.0);
    }

    /** Returns the block-local 3D position of the currently active vitality berry harvest node. */
    public static Vec3 activeTargetLocal(RpgVitalityTier tier, int stepIndex, long seed) {
        int s = Math.max(0, stepIndex);
        int rot = Math.floorMod(seed, CANOPY_BERRIES.length);
        return switch (tier.mechanic()) {
            case BERRY_SEQUENCE, BREATHING_PULSE, BRAMBLE_DODGE -> CANOPY_BERRIES[(s + rot) % CANOPY_BERRIES.length];
            case ORBIT_BLOOM, STARBURST_GUARD -> CROWN_CENTER;
        };
    }

    /**
     * Returns shifting crimson bramble-thorn positions for {@code BRAMBLE_DODGE} (Tier III)
     * and {@code STARBURST_GUARD} (Tier V). Never overlaps the active harvest target!
     */
    public static List<Vec3> brambleTrapLocals(RpgVitalityTier tier, int stepIndex, long seed, float animTicks) {
        RpgVitalityTier.VitalityMechanic mech = tier.mechanic();
        if (mech != RpgVitalityTier.VitalityMechanic.BRAMBLE_DODGE
            && mech != RpgVitalityTier.VitalityMechanic.STARBURST_GUARD) {
            return List.of();
        }
        int rot = Math.floorMod(seed, CANOPY_BERRIES.length);
        if (mech == RpgVitalityTier.VitalityMechanic.BRAMBLE_DODGE) {
            int activeSlot = (Math.max(0, stepIndex) + rot) % CANOPY_BERRIES.length;
            int phase = ((int) Math.floor(animTicks / 28.0f) + rot) % CANOPY_BERRIES.length;
            int trapSlot = (phase == activeSlot) ? (phase + 1) % CANOPY_BERRIES.length : phase;
            return List.of(CANOPY_BERRIES[trapSlot]);
        }
        // Tier V STARBURST_GUARD: rotating void-bramble orbits the lower-flank perimeter clear of CROWN_CENTER
        int flankSlot = ((int) Math.floor(animTicks / 24.0f) + rot) % CANOPY_BERRIES.length;
        return List.of(CANOPY_BERRIES[flankSlot]);
    }

    /** Rhythmic breathing bloom openness {@code [0.0 .. 1.0]} for Tier II {@code BREATHING_PULSE}. */
    public static float pulseOpenness(RpgVitalityTier tier, float animTicks, int cutsLanded) {
        if (tier.mechanic() != RpgVitalityTier.VitalityMechanic.BREATHING_PULSE) {
            return 1.0f;
        }
        float speed = 0.092f + Math.min(4, cutsLanded) * 0.010f;
        return 0.5f + 0.5f * (float) Math.sin(animTicks * speed);
    }

    /** Smooth 3D figure-8 wisp trajectory around the bush crown for Tier IV & Tier V. */
    public static Vec3 orbitWispLocal(RpgVitalityTier tier, float animTicks, int cutsLanded, boolean nightOrRain) {
        boolean tier5 = tier.mechanic() == RpgVitalityTier.VitalityMechanic.STARBURST_GUARD;
        float baseSpeed = tier5
            ? (nightOrRain ? 0.072f : 0.088f)
            : (nightOrRain ? 0.064f : 0.078f);
        float speed = baseSpeed + Math.min(6, cutsLanded) * 0.007f;
        double t = animTicks * speed;

        double radiusXZ = tier5 ? 0.36 : 0.33;
        double radiusY = 0.10;
        double dx = Math.sin(t) * radiusXZ;
        double dz = Math.sin(t) * Math.cos(t) * radiusXZ * 1.15;
        double dy = Math.sin(t * 2.0) * radiusY;
        return CROWN_CENTER.add(dx, dy, dz);
    }

    /** Orbit alignment {@code [0.0 .. 1.0]} ({@code 1.0} = dead-center crossing through crown). */
    public static float orbitAlignment(RpgVitalityTier tier, float animTicks, int cutsLanded, boolean nightOrRain) {
        RpgVitalityTier.VitalityMechanic mech = tier.mechanic();
        if (mech != RpgVitalityTier.VitalityMechanic.ORBIT_BLOOM
            && mech != RpgVitalityTier.VitalityMechanic.STARBURST_GUARD) {
            return 1.0f;
        }
        Vec3 wisp = orbitWispLocal(tier, animTicks, cutsLanded, nightOrRain);
        double d = wisp.distanceTo(CROWN_CENTER);
        return (float) Math.max(0.0, Math.min(1.0, 1.0 - d / 0.38));
    }

    public static CutOutcome evaluateCut(
        RpgVitalityTier tier,
        int stepIndex,
        long seed,
        float animTicks,
        boolean nightOrRain,
        Vec3 hitLocal
    ) {
        for (Vec3 thorn : brambleTrapLocals(tier, stepIndex, seed, animTicks)) {
            if (hitLocal.distanceTo(thorn) <= 0.17) {
                return CutOutcome.BRAMBLE_THORN;
            }
        }

        Vec3 target = activeTargetLocal(tier, stepIndex, seed);
        double dist = hitLocal.distanceTo(target);

        RpgVitalityTier.VitalityMechanic mech = tier.mechanic();
        if (mech == RpgVitalityTier.VitalityMechanic.ORBIT_BLOOM
            || mech == RpgVitalityTier.VitalityMechanic.STARBURST_GUARD) {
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

        return switch (mech) {
            case BERRY_SEQUENCE -> spatialPerfect ? CutOutcome.PERFECT : CutOutcome.GOOD;
            case BRAMBLE_DODGE -> {
                float pulse = 0.5f + 0.5f * (float) Math.sin(animTicks * (0.11f + Math.min(5, stepIndex) * 0.01f) + stepIndex * 1.4f);
                yield (spatialPerfect && pulse >= 0.72f) ? CutOutcome.PERFECT : CutOutcome.GOOD;
            }
            case BREATHING_PULSE -> {
                float open = pulseOpenness(tier, animTicks, stepIndex);
                if (open < 0.44f) {
                    yield CutOutcome.MISS;
                }
                yield (open >= 0.78f && spatialPerfect) ? CutOutcome.PERFECT : CutOutcome.GOOD;
            }
            case ORBIT_BLOOM, STARBURST_GUARD -> {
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
        RpgVitalityTier tier, int stepIndex, long seed, float serverAnimTicks, boolean nightOrRain, Vec3 hitLocal
    ) {
        CutOutcome now = evaluateCut(tier, stepIndex, seed, serverAnimTicks, nightOrRain, hitLocal);
        if (now == CutOutcome.PERFECT || now == CutOutcome.BRAMBLE_THORN
            || tier.mechanic() == RpgVitalityTier.VitalityMechanic.BERRY_SEQUENCE) {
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

    public static VitalityDropResult computeDrops(
        RpgVitalityTier tier,
        int cutsRequired,
        int perfectCuts,
        int misses,
        boolean nightOrRainBonus,
        float seedRoll
    ) {
        return computeDrops(tier, cutsRequired, perfectCuts, misses, nightOrRainBonus, seedRoll, seedRoll);
    }

    public static VitalityDropResult computeDrops(
        RpgVitalityTier tier,
        int cutsRequired,
        int perfectCuts,
        int misses,
        boolean nightOrRainBonus,
        float seedRoll,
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
        // Exact 1% Vitality Seed drop per completed harvest (independent of quality, fruit count, luck, or satchel)
        int seedCount = com.example.mod_template.gather.GatherBalance.rollVitalitySeed(seedRoll);

        float xpMult = switch (quality) {
            case PRISTINE -> 1.5f;
            case CHOICE -> 1.15f;
            case STANDARD -> 0.75f;
            case CRUSHED -> 0.35f;
        };
        int xp = Math.max(1, Math.round((tier.baseXp() + perfectCuts * 2) * xpMult));
        return new VitalityDropResult(herbCount, seedCount, quality, xp);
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
}
