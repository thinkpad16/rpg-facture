package com.example.mod_template.reed;

import com.example.mod_template.herb.HerbQuality;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * Pure deterministic 3D geometry & timing math for all 4 wetland cattail & reed tiers.
 * Runs identically on client (3D diegetic renderer + targeting) and server (validation + drops)
 * with zero Minecraft registry side-effects so JUnit 5 can test every tier cleanly.
 */
public final class ReedMinigameLogic {

    public static final int MAX_REED_DROPS = 5;

    public enum CutOutcome {
        PERFECT,
        GOOD,
        THORN_TRAP,
        MISS
    }

    public record ReedDropResult(int dropCount, HerbQuality quality, int essenceCount, int xp) { }

    private ReedMinigameLogic() { }

    /**
     * Exact 3D world position of the active cattail/plume/bulrush/lantern harvest target node
     * across the upper half of the 2-block reed clump rooted at {@code basePos}.
     */
    public static Vec3 nodeWorldPos(RpgReedTier tier, BlockPos basePos, int variant, int cutIndex, float animTicks) {
        double flip = variant == 1 ? -1.0 : 1.0;
        double cx = basePos.getX() + 0.5;
        double cy = basePos.getY() + 1.0;
        double cz = basePos.getZ() + 0.5;

        return switch (tier.mechanic()) {
            case TUFT_BRUSH -> {
                // Alternates gently between the two classic brown cattail spikes, gliding smoothly along the spike
                boolean first = (cutIndex % 2) == 0;
                double sx = cx + (first ? -2.4 : 2.5) * flip / 16.0;
                double sz = cz + (first ? -1.6 : 1.8) * (variant == 0 ? 1.0 : -0.85) / 16.0;
                double baseTop = first
                    ? (variant == 0 ? 13.8 : 12.6)
                    : (variant == 0 ? 11.2 : 13.6);
                double glide = 0.5 + 0.5 * Math.sin(animTicks * (0.055 + cutIndex * 0.006) + cutIndex * 1.4);
                double sy = cy + (baseTop - 5.2 + glide * 4.0) / 16.0;
                yield new Vec3(sx, sy, sz);
            }
            case BREEZE_SWAY -> {
                // Cycles around the 4 airy golden-wheat sedge plumes swaying gently in the river breeze
                int slot = cutIndex % 4;
                double dx, dz, topY;
                switch (slot) {
                    case 0 -> { dx = -3.4 * flip; dz = -2.3 * (variant == 0 ? 1.0 : -0.85); topY = variant == 0 ? 14.4 : 12.4; }
                    case 1 -> { dx = 3.5 * flip; dz = 2.1 * (variant == 0 ? 1.0 : -0.85); topY = variant == 0 ? 12.6 : 14.2; }
                    case 2 -> { dx = 2.5 * flip; dz = -3.2 * (variant == 0 ? 1.0 : -0.85); topY = variant == 0 ? 11.2 : 10.2; }
                    default -> { dx = -2.5 * flip; dz = 3.3 * (variant == 0 ? 1.0 : -0.85); topY = variant == 0 ? 10.0 : 11.5; }
                }
                double sway = Math.sin(animTicks * 0.065 + slot * 0.9) * 0.045;
                yield new Vec3(cx + dx / 16.0 + sway, cy + (topY - 2.4) / 16.0, cz + dz / 16.0);
            }
            case BRAMBLE_TRIM -> {
                // Alternates between the 3 double-beaded russet-mahogany bulrush heads
                int slot = cutIndex % 3;
                double dx, dz, topY;
                switch (slot) {
                    case 0 -> { dx = -2.2 * flip; dz = -1.5 * (variant == 0 ? 1.0 : -0.85); topY = variant == 0 ? 14.5 : 13.0; }
                    case 1 -> { dx = 2.4 * flip; dz = 1.5 * (variant == 0 ? 1.0 : -0.85); topY = variant == 0 ? 12.4 : 14.4; }
                    default -> { dx = 0.2 * flip; dz = 2.6 * (variant == 0 ? 1.0 : -0.85); topY = variant == 0 ? 9.8 : 10.6; }
                }
                yield new Vec3(cx + dx / 16.0, cy + (topY - 3.6) / 16.0, cz + dz / 16.0);
            }
            case FIREFLY_CONVERGENCE -> {
                // Targets the 3 hanging parchment lantern seed-husks cradling warm firefly cores
                int slot = cutIndex % 3;
                double dx, dz, topY;
                switch (slot) {
                    case 0 -> { dx = (-2.2 - 1.7) * flip; dz = (-1.6 * (variant == 0 ? 1.0 : -0.85)) - 0.8; topY = variant == 0 ? 13.6 : 12.2; }
                    case 1 -> { dx = (2.4 + 1.7) * flip; dz = (1.4 * (variant == 0 ? 1.0 : -0.85)) + 0.7; topY = variant == 0 ? 11.4 : 13.4; }
                    default -> { dx = (-0.2 * flip) + 0.2; dz = (2.5 * (variant == 0 ? 1.0 : -0.85)) + 1.6; topY = variant == 0 ? 9.6 : 10.6; }
                }
                yield new Vec3(cx + dx / 16.0, cy + (topY - 4.9) / 16.0, cz + dz / 16.0);
            }
        };
    }

    /** Tier I (River Cattail): gentle fluff swell phase [0..1]; wide generous peak window. */
    public static float cattailTuftSwell(float animTicks, int cutIndex) {
        float speed = 0.058f + cutIndex * 0.006f;
        return 0.5f + 0.5f * (float) Math.sin(animTicks * speed + cutIndex * 1.15f);
    }

    /** Tier II (Golden Sedge): river breeze crest [0..1] pulsing across the golden plumes. */
    public static float sedgeBreezeCrest(float animTicks, int cutIndex) {
        float speed = 0.072f + cutIndex * 0.008f;
        return 0.5f + 0.5f * (float) Math.sin(animTicks * speed + cutIndex * 1.55f);
    }

    /** Tier III (Russet Bulrush): sharp saw-sedge thorn blade orbiting around the active bulrush head. */
    public static Vec3 bulrushThornTrapWorld(BlockPos basePos, int variant, int cutIndex, float animTicks) {
        Vec3 node = nodeWorldPos(RpgReedTier.RUSSET_BULRUSH, basePos, variant, cutIndex, animTicks);
        double ang = animTicks * (0.056 + cutIndex * 0.006) + cutIndex * 2.15;
        double radius = 0.25;
        return new Vec3(
            node.x + Math.cos(ang) * radius,
            node.y + Math.sin(ang * 2.0) * 0.07,
            node.z + Math.sin(ang) * radius
        );
    }

    /** Tier IV (Lantern Reed): warm 3D firefly mote orbiting lazily in a figure-8 around the lantern husk. */
    public static Vec3 lanternFireflyWorld(BlockPos basePos, int variant, int cutIndex, float animTicks, boolean nightOrRain) {
        Vec3 husk = nodeWorldPos(RpgReedTier.LANTERN_REED, basePos, variant, cutIndex, animTicks);
        double speed = (nightOrRain ? 0.058 : 0.074) + cutIndex * 0.005;
        double phase = animTicks * speed + cutIndex * 1.7;
        // Lissajous figure-8 that settles directly onto the lantern husk whenever sin(phase) == 0!
        double ox = Math.sin(phase) * 0.30;
        double oz = Math.sin(phase * 2.0) * 0.16;
        double oy = Math.sin(phase) * 0.12;
        return new Vec3(husk.x + ox, husk.y + oy, husk.z + oz);
    }

    /** Tier IV (Lantern Reed): normalized proximity [0..1] of the firefly to the active lantern husk. */
    public static float fireflyConvergence(BlockPos basePos, int variant, int cutIndex, float animTicks, boolean nightOrRain) {
        Vec3 husk = nodeWorldPos(RpgReedTier.LANTERN_REED, basePos, variant, cutIndex, animTicks);
        Vec3 fly = lanternFireflyWorld(basePos, variant, cutIndex, animTicks, nightOrRain);
        double dist = fly.distanceTo(husk);
        double maxDist = 0.34;
        return (float) Math.max(0.0, 1.0 - dist / maxDist);
    }

    /** Evaluates a 3D click on a 2-block tall RPG wetland reed clump. */
    public static CutOutcome evaluateCut(
        RpgReedTier tier,
        BlockPos basePos,
        int variant,
        int cutIndex,
        float animTicks,
        boolean nightOrRain,
        Vec3 hitWorld
    ) {
        Vec3 node = nodeWorldPos(tier, basePos, variant, cutIndex, animTicks);

        // Check sharp saw-sedge thorn trap first on Russet Bulrush
        if (tier.mechanic() == RpgReedTier.ReedMechanic.BRAMBLE_TRIM) {
            Vec3 thorn = bulrushThornTrapWorld(basePos, variant, cutIndex, animTicks);
            if (hitWorld.distanceTo(thorn) <= 0.165) {
                return CutOutcome.THORN_TRAP;
            }
        }

        double distToNode = hitWorld.distanceTo(node);
        float scale = com.example.mod_template.gather.GatherBalance.windowScale(tier.ordinal());
        double forgive = com.example.mod_template.gather.GatherBalance.AIM_FORGIVENESS;
        return switch (tier.mechanic()) {
            case TUFT_BRUSH -> {
                if (distToNode > 0.34 * scale * forgive) {
                    yield CutOutcome.MISS;
                }
                float swell = cattailTuftSwell(animTicks, cutIndex);
                if (distToNode <= 0.24 * scale && swell >= 0.50f) {
                    yield CutOutcome.PERFECT;
                }
                yield CutOutcome.GOOD;
            }
            case BREEZE_SWAY -> {
                if (distToNode > 0.36 * scale * forgive) {
                    yield CutOutcome.MISS;
                }
                float crest = sedgeBreezeCrest(animTicks, cutIndex);
                if (crest < 0.42f) {
                    yield CutOutcome.MISS;
                }
                yield (crest >= 0.76f && distToNode <= 0.26 * scale) ? CutOutcome.PERFECT : CutOutcome.GOOD;
            }
            case BRAMBLE_TRIM -> {
                if (distToNode > 0.32 * scale * forgive) {
                    yield CutOutcome.MISS;
                }
                yield distToNode <= 0.20 * scale ? CutOutcome.PERFECT : CutOutcome.GOOD;
            }
            case FIREFLY_CONVERGENCE -> {
                Vec3 fly = lanternFireflyWorld(basePos, variant, cutIndex, animTicks, nightOrRain);
                boolean aimed = distToNode <= 0.34 * scale * forgive || hitWorld.distanceTo(fly) <= 0.26 * scale * forgive;
                if (!aimed) {
                    yield CutOutcome.MISS;
                }
                float conv = fireflyConvergence(basePos, variant, cutIndex, animTicks, nightOrRain);
                float minGood = nightOrRain ? 0.42f : 0.52f;
                float minPerfect = nightOrRain ? 0.76f : 0.84f;
                if (conv < minGood) {
                    yield CutOutcome.MISS;
                }
                yield conv >= minPerfect ? CutOutcome.PERFECT : CutOutcome.GOOD;
            }
        };
    }

    /** Server-side bounded lag-compensated evaluation (up to 3 ticks lookback; never trusts client timestamps). */
    public static CutOutcome evaluateCutCompensated(
        RpgReedTier tier, BlockPos basePos, int variant, int cutIndex,
        float serverAnimTicks, boolean nightOrRain, Vec3 hitWorld
    ) {
        CutOutcome now = evaluateCut(tier, basePos, variant, cutIndex, serverAnimTicks, nightOrRain, hitWorld);
        if (now == CutOutcome.PERFECT || now == CutOutcome.THORN_TRAP) {
            return now;
        }
        CutOutcome best = now;
        for (float back = 0.5f; back <= com.example.mod_template.gather.GatherBalance.SERVER_LAG_LOOKBACK_TICKS; back += 0.5f) {
            CutOutcome c = evaluateCut(tier, basePos, variant, cutIndex, Math.max(0.0f, serverAnimTicks - back), nightOrRain, hitWorld);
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
     * Computes harvested reed yield, HerbQuality grade, rare essence bonus, and XP.
     * Reeds rooted directly in shallow water ({@code waterlogged == true}) grant +1 fertile shoreline drop!
     */
    public static ReedDropResult computeDrops(
        RpgReedTier tier,
        boolean waterlogged,
        int totalCuts,
        int perfectCuts,
        int misses,
        boolean bypassCrushed,
        float essenceRoll
    ) {
        return computeDrops(tier, waterlogged, totalCuts, perfectCuts, misses, bypassCrushed, essenceRoll, essenceRoll);
    }

    public static ReedDropResult computeDrops(
        RpgReedTier tier,
        boolean waterlogged,
        int totalCuts,
        int perfectCuts,
        int misses,
        boolean bypassCrushed,
        float essenceRoll,
        double pristineRoll
    ) {
        if (bypassCrushed) {
            return new ReedDropResult(1, HerbQuality.CRUSHED, 0, Math.max(1, tier.tierLevel()));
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
        int waterBonus = (waterlogged && quality != HerbQuality.CRUSHED) ? 1 : 0;
        int totalDrops = Math.min(MAX_REED_DROPS, baseDrops + waterBonus + (perfectCuts == totalCuts && totalCuts >= 4 ? 1 : 0));

        int essence = 0;
        if (quality == HerbQuality.PRISTINE) {
            essence = 1;
        } else if (quality == HerbQuality.CHOICE && essenceRoll < (0.30f + tier.tierLevel() * 0.05f)) {
            essence = 1;
        }

        int xp = tier.tierLevel() * 3 + perfectCuts * 2 + (quality == HerbQuality.PRISTINE ? 5 : 0);
        return new ReedDropResult(totalDrops, quality, essence, xp);
    }
}
