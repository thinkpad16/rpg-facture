package com.example.mod_template.resin;

import com.example.mod_template.herb.HerbQuality;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Pure deterministic 3D physics & timing math for dripping tree resin:
 * swelling droplets on bark lips, viscous falling droplet streams, ground puddle splashes,
 * and all 4 tier-specific resin harvesting mechanics.
 */
public final class ResinMinigameLogic {

    public static final int MAX_DROP_SCAN_BLOCKS = 6;
    public static final int MAX_RESIN_DROPS = 5;

    public enum CutOutcome {
        PERFECT,
        GOOD,
        CRUST_TRAP,
        MISS
    }

    public record ResinDropResult(int dropCount, HerbQuality quality, int essenceCount, int xp) { }

    private ResinMinigameLogic() { }

    /** Exact 3D world point of the resin pocket's bottom drip-lip hugging closely against the oak bark. */
    public static Vec3 dripLipWorld(BlockPos pos, Direction facing) {
        // Wall face is flush against pos.relative(facing.opposite()); droplets hug closely ~0.85px off the oak bark!
        double cx = pos.getX() + 0.5 - facing.getStepX() * 0.445;
        double cy = pos.getY() + 0.22;
        double cz = pos.getZ() + 0.5 - facing.getStepZ() * 0.445;
        return new Vec3(cx, cy, cz);
    }

    /** Exact 3D world center of the oozing resin pocket on the oak bark. */
    public static Vec3 pocketCenterWorld(BlockPos pos, Direction facing) {
        double cx = pos.getX() + 0.5 - facing.getStepX() * 0.43;
        double cy = pos.getY() + 0.56;
        double cz = pos.getZ() + 0.5 - facing.getStepZ() * 0.43;
        return new Vec3(cx, cy, cz);
    }

    /** Exact 3D world center of the flat organic ground puddle right at the oak tree roots. */
    public static Vec3 puddleCenterWorld(BlockPos pos, Direction facing, double dropHeight) {
        double groundY = pos.getY() - Math.max(0.0, dropHeight);
        double cx = pos.getX() + 0.5 - facing.getStepX() * 0.38;
        double cz = pos.getZ() + 0.5 - facing.getStepZ() * 0.38;
        return new Vec3(cx, groundY + 0.014, cz);
    }

    /**
     * Normalized droplet cycle phase in [0..1) for droplet stream slot {@code slot}/{@code totalSlots}.
     * [0.00..0.32): swelling on the bark lip; [0.32..1.00): falling smoothly down into the ground puddle.
     */
    public static float dropletCycle(float animTicks, int slot, int totalSlots, float cycleTicks) {
        float offset = (float) slot / (float) Math.max(1, totalSlots);
        float raw = (animTicks / Math.max(10.0f, cycleTicks)) + offset;
        return raw - (float) Math.floor(raw);
    }

    /** Computes the 3D world position & scale [0.25..1.15] of one animated droplet along the bark stream. */
    public static Vec3 dropletWorldPos(BlockPos pos, Direction facing, double dropHeight, float cyclePhase) {
        Vec3 lip = dripLipWorld(pos, facing);
        Vec3 puddle = puddleCenterWorld(pos, facing, dropHeight);
        if (cyclePhase < 0.32f) {
            float swellT = cyclePhase / 0.32f;
            return new Vec3(lip.x, lip.y - swellT * 0.06, lip.z);
        }
        float fallU = (cyclePhase - 0.32f) / 0.68f;
        // Viscous sticky gravity acceleration down the trunk
        double frac = fallU * (0.40 + 0.60 * fallU);
        double y = lip.y - 0.06 + (puddle.y - (lip.y - 0.06)) * frac;
        return new Vec3(lip.x, y, lip.z);
    }

    public static float dropletScale(float cyclePhase) {
        if (cyclePhase < 0.32f) {
            float swellT = cyclePhase / 0.32f;
            return 0.35f + swellT * 0.75f;
        }
        return 0.95f;
    }

    // -------------------------------------------------------------------------
    // Tier-Specific Dripping Minigame Math
    // -------------------------------------------------------------------------

    /** Tier I (Pine Resin): swelling ripeness [0..1] of the plump golden droplet hanging on the bark lip. */
    public static float pineSwellRipeness(float animTicks, int cutIndex) {
        float speed = 0.072f + cutIndex * 0.009f;
        return 0.5f + 0.5f * (float) Math.sin(animTicks * speed + cutIndex * 1.3f);
    }

    /** Tier II (Birch Sap): height of the stationary catch-ring along the drip stream. */
    public static double birchCatchY(BlockPos pos, double dropHeight, int cutIndex) {
        double lipY = pos.getY() + 0.18;
        double groundY = pos.getY() - Math.max(0.0, dropHeight) + 0.14;
        if (dropHeight < 0.6) {
            return pos.getY() + 0.42;
        }
        double frac = 0.35 + ((cutIndex % 3) * 0.18);
        return lipY + (groundY - lipY) * frac;
    }

    /** Tier II (Birch Sap): world position of the primary falling silver sap droplet. */
    public static Vec3 birchFallingDropWorld(BlockPos pos, Direction facing, double dropHeight, float animTicks, int cutIndex) {
        float cycleTicks = Math.max(36.0f, 52.0f - cutIndex * 4.0f);
        float phase = dropletCycle(animTicks, 0, 1, cycleTicks);
        if (dropHeight < 0.6) {
            // Compact vertical drip bobbing across the resin pocket when placed near ground
            Vec3 lip = dripLipWorld(pos, facing);
            double y = pos.getY() + 0.72 - phase * 0.62;
            return new Vec3(lip.x, y, lip.z);
        }
        return dropletWorldPos(pos, facing, dropHeight, phase);
    }

    /** Tier II (Birch Sap): alignment [0..1] between falling droplet and catch-ring Y. */
    public static float birchInterceptAlignment(BlockPos pos, Direction facing, double dropHeight, float animTicks, int cutIndex) {
        double targetY = birchCatchY(pos, dropHeight, cutIndex);
        double dropY = birchFallingDropWorld(pos, facing, dropHeight, animTicks, cutIndex).y;
        double window = Math.max(0.28, 0.24 + dropHeight * 0.06);
        return (float) Math.max(0.0, 1.0 - Math.abs(dropY - targetY) / window);
    }

    /** Tier III (Crimson Gum): expanding ruby puddle splash pulse [0..1] syncing with crimson drips. */
    public static float crimsonSplashPulse(float animTicks, int cutIndex) {
        float speed = 0.082f + cutIndex * 0.008f;
        return 0.5f + 0.5f * (float) Math.sin(animTicks * speed + cutIndex * 1.7f);
    }

    /** Tier III (Crimson Gum): charred bark-crust splinter orbiting tangent to the resin pocket. */
    public static Vec3 crimsonCrustTrapWorld(BlockPos pos, Direction facing, float animTicks, int cutIndex) {
        Vec3 center = pocketCenterWorld(pos, facing);
        double ang = animTicks * (0.048 + cutIndex * 0.005) + cutIndex * 2.1;
        // Tangent right axis along the bark face
        double tx = -facing.getStepZ();
        double tz = facing.getStepX();
        double r = 0.24;
        return new Vec3(
            center.x + tx * Math.cos(ang) * r + facing.getStepX() * 0.03,
            center.y + Math.sin(ang) * r,
            center.z + tz * Math.cos(ang) * r + facing.getStepZ() * 0.03
        );
    }

    /** Tier IV (Aether Sap): convergence alignment [0..1] when falling astral drop meets rising spirit bead. */
    public static float aetherConvergenceAlignment(float animTicks, int cutIndex, boolean nightOrRain) {
        float speed = (nightOrRain ? 0.062f : 0.080f) + cutIndex * 0.006f;
        return (float) (0.5 + 0.5 * Math.cos(animTicks * speed + cutIndex * 1.45));
    }

    /** Tier IV (Aether Sap): world position of the rising spirit-wisp ascending from the astral puddle. */
    public static Vec3 aetherRisingWispWorld(BlockPos pos, Direction facing, double dropHeight, float animTicks, int cutIndex, boolean nightOrRain) {
        Vec3 center = pocketCenterWorld(pos, facing);
        float speed = (nightOrRain ? 0.062f : 0.080f) + cutIndex * 0.006f;
        double phase = animTicks * speed + cutIndex * 1.45;
        double tx = -facing.getStepZ();
        double tz = facing.getStepX();
        double yOff = -Math.sin(phase) * (0.34 + Math.min(0.45, dropHeight * 0.14));
        double sway = Math.sin(phase * 2.0) * 0.16;
        return new Vec3(
            center.x + tx * sway + facing.getStepX() * 0.04,
            center.y + yOff,
            center.z + tz * sway + facing.getStepZ() * 0.04
        );
    }

    /** Evaluates a 3D click anywhere along the resin seep, falling drip stream, or ground puddle. */
    public static CutOutcome evaluateCut(
        RpgResinTier tier,
        BlockPos pos,
        Direction facing,
        double dropHeight,
        int cutIndex,
        float animTicks,
        boolean nightOrRain,
        Vec3 hitWorld
    ) {
        Vec3 pocket = pocketCenterWorld(pos, facing);
        Vec3 lip = dripLipWorld(pos, facing);
        Vec3 puddle = puddleCenterWorld(pos, facing, dropHeight);

        // Check charred crust trap first on Crimson Gum
        if (tier.mechanic() == RpgResinTier.ResinMechanic.PUDDLE_RIPPLE) {
            Vec3 trap = crimsonCrustTrapWorld(pos, facing, animTicks, cutIndex);
            if (hitWorld.distanceTo(trap) <= 0.165) {
                return CutOutcome.CRUST_TRAP;
            }
        }

        float scale = com.example.mod_template.gather.GatherBalance.windowScale(tier.ordinal());
        double forgive = com.example.mod_template.gather.GatherBalance.AIM_FORGIVENESS;
        boolean nearPocket = hitWorld.distanceTo(pocket) <= 0.42 * scale * forgive || hitWorld.distanceTo(lip) <= 0.36 * scale * forgive;
        boolean nearPuddle = hitWorld.distanceTo(puddle) <= 0.45 * scale * forgive;

        return switch (tier.mechanic()) {
            case SWELL_CATCH -> {
                if (!nearPocket && !nearPuddle) yield CutOutcome.MISS;
                float ripe = pineSwellRipeness(animTicks, cutIndex);
                if (ripe < 0.44f) yield CutOutcome.MISS;
                if (ripe >= 0.76f) yield CutOutcome.PERFECT;
                yield CutOutcome.GOOD;
            }
            case DRIP_INTERCEPT -> {
                double catchY = birchCatchY(pos, dropHeight, cutIndex);
                Vec3 catchPt = new Vec3(lip.x, catchY, lip.z);
                Vec3 dropPt = birchFallingDropWorld(pos, facing, dropHeight, animTicks, cutIndex);
                boolean nearStream = nearPocket || hitWorld.distanceTo(catchPt) <= 0.40 * forgive || hitWorld.distanceTo(dropPt) <= 0.36 * forgive;
                if (!nearStream) yield CutOutcome.MISS;
                float align = birchInterceptAlignment(pos, facing, dropHeight, animTicks, cutIndex);
                if (align < 0.42f) yield CutOutcome.MISS;
                if (align >= 0.76f) yield CutOutcome.PERFECT;
                yield CutOutcome.GOOD;
            }
            case PUDDLE_RIPPLE -> {
                if (!nearPocket && !nearPuddle) yield CutOutcome.MISS;
                float pulse = crimsonSplashPulse(animTicks, cutIndex);
                if (pulse < 0.46f) yield CutOutcome.MISS;
                if (pulse >= 0.78f) yield CutOutcome.PERFECT;
                yield CutOutcome.GOOD;
            }
            case DUAL_STREAM_HARMONY -> {
                Vec3 wisp = aetherRisingWispWorld(pos, facing, dropHeight, animTicks, cutIndex, nightOrRain);
                if (!nearPocket && !nearPuddle && hitWorld.distanceTo(wisp) > 0.36 * forgive) yield CutOutcome.MISS;
                float align = aetherConvergenceAlignment(animTicks, cutIndex, nightOrRain);
                float minGood = nightOrRain ? 0.42f : 0.52f;
                float minPerfect = nightOrRain ? 0.76f : 0.84f;
                if (align < minGood) yield CutOutcome.MISS;
                if (align >= minPerfect) yield CutOutcome.PERFECT;
                yield CutOutcome.GOOD;
            }
        };
    }

    /** Server-side bounded lag-compensated evaluation (up to 3 ticks lookback; fixes client/server drip desync!). */
    public static CutOutcome evaluateCutCompensated(
        RpgResinTier tier, BlockPos pos, Direction facing, double dropHeight, int cutIndex,
        float serverAnimTicks, boolean nightOrRain, Vec3 hitWorld
    ) {
        CutOutcome now = evaluateCut(tier, pos, facing, dropHeight, cutIndex, serverAnimTicks, nightOrRain, hitWorld);
        if (now == CutOutcome.PERFECT || now == CutOutcome.CRUST_TRAP) {
            return now;
        }
        CutOutcome best = now;
        for (float back = 0.5f; back <= com.example.mod_template.gather.GatherBalance.SERVER_LAG_LOOKBACK_TICKS; back += 0.5f) {
            CutOutcome c = evaluateCut(tier, pos, facing, dropHeight, cutIndex, Math.max(0.0f, serverAnimTicks - back), nightOrRain, hitWorld);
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

    public static ResinDropResult computeDrops(
        RpgResinTier tier,
        double dropHeight,
        int totalCuts,
        int perfectCuts,
        int misses,
        boolean nightOrRain,
        float essenceRoll
    ) {
        return computeDrops(tier, dropHeight, totalCuts, perfectCuts, misses, nightOrRain, essenceRoll, essenceRoll);
    }

    public static ResinDropResult computeDrops(
        RpgResinTier tier,
        double dropHeight,
        int totalCuts,
        int perfectCuts,
        int misses,
        boolean nightOrRain,
        float essenceRoll,
        double pristineRoll
    ) {
        double rhythm = com.example.mod_template.gather.GatherBalance.rhythmFromMisses(misses);
        var resolved = com.example.mod_template.gather.GatherBalance.resolveFromCuts(
            tier.ordinal(), totalCuts, perfectCuts, misses, rhythm, pristineRoll);
        HerbQuality quality = resolved.quality();

        // Tall tree drips that feed a ground puddle reward +1 extra resin drop!
        int streamBonus = dropHeight >= 1.5 ? 1 : 0;
        int qualityBase = switch (quality) {
            case PRISTINE -> 3;
            case CHOICE -> 2;
            case STANDARD -> 1;
            case CRUSHED -> 1;
        };
        int count = Math.max(1, Math.min(MAX_RESIN_DROPS, qualityBase + streamBonus - (misses >= 4 ? 1 : 0)));

        int essenceCount = 0;
        if (quality == HerbQuality.PRISTINE) {
            essenceCount = 1;
        } else if (quality == HerbQuality.CHOICE) {
            float chance = 0.24f + (dropHeight >= 2.0 ? 0.10f : 0.0f) + (nightOrRain && tier == RpgResinTier.ANCIENT ? 0.20f : 0.0f);
            if (essenceRoll < chance) {
                essenceCount = 1;
            }
        }

        int xp = (tier.tierLevel() * 3) + (quality.level() * 2) + streamBonus * 2 + essenceCount * 4;
        return new ResinDropResult(count, quality, essenceCount, xp);
    }
}
