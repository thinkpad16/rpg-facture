package com.example.mod_template.mining.crystal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Exact shared 3D geometry &amp; ray-intersection math for {@link RpgCrystalBlock}, matching the 1:1 Blockbench
 * {@code <tier>_crystal_{1,2,3}.json} models and all 6 {@link Direction} blockstate rotations identically on
 * both client (rendering + crosshair aim-lock + click raycasting) and server (authoritative strike verification).
 */
public final class RpgCrystalGeometry {

    public record Spire(
        String id,
        float x0, float y0, float z0,
        float x1, float y1, float z1,
        char rotAxis,
        float rotDeg,
        float pivX, float pivY, float pivZ
    ) {
        public float centerX() { return (x0 + x1) * 0.5f / 16f; }
        public float centerZ() { return (z0 + z1) * 0.5f / 16f; }
        public float minY() { return y0 / 16f; }
        public float maxY() { return y1 / 16f; }
        public float heightBlocks() { return (y1 - y0) / 16f; }
        public float halfWidthBlocks() { return Math.max(x1 - x0, z1 - z0) * 0.5f / 16f; }

        /** Y coordinate (in block units 0..1 inside the spire's local frame) for normalized rail cursor {@code t in [0..1]}. */
        public float yForCursor(float t) {
            float margin = Math.min(0.08f, (y1 - y0) / 16f * 0.16f);
            float lo = minY() + margin;
            float hi = maxY() - margin;
            return lo + Mth.clamp(t, 0f, 1f) * Math.max(0.02f, hi - lo);
        }
    }

    // Exact 1:1 pixel-unit coordinates mirrored from rebuild_crystals_and_mobs_v4.py / *_crystal_{1,2,3}.json
    public static final Spire MAIN  = new Spire("main",  6.0f, 2.6f, 6.0f, 10.0f, 12.2f, 10.0f, 'n',  0.0f,  8.0f, 3.0f, 8.0f);
    public static final Spire BUD   = new Spire("bud",   4.6f, 2.6f, 7.0f,  6.4f,  7.4f,  9.0f, 'z',  22.5f, 6.4f, 3.0f, 8.0f);
    public static final Spire EAST  = new Spire("east",  9.2f, 2.6f, 6.6f, 11.6f, 10.2f,  9.4f, 'z', -22.5f, 9.2f, 3.0f, 8.0f);
    public static final Spire NORTH = new Spire("north", 6.6f, 2.6f, 4.4f,  9.4f, 10.2f,  6.8f, 'x', -22.5f, 8.0f, 3.0f, 6.8f);
    public static final Spire SOUTH = new Spire("south", 6.6f, 2.6f, 9.2f,  9.4f,  9.8f, 11.6f, 'x',  22.5f, 8.0f, 3.0f, 9.2f);
    public static final Spire WEST  = new Spire("west",  4.4f, 2.6f, 6.6f,  6.8f,  9.4f,  9.4f, 'z',  22.5f, 6.8f, 3.0f, 8.0f);

    private static final Spire[] SEQ_SIZE_1 = { MAIN, BUD, MAIN };
    private static final Spire[] SEQ_SIZE_2 = { MAIN, EAST, NORTH, MAIN };
    private static final Spire[] SEQ_SIZE_3 = { MAIN, EAST, NORTH, SOUTH, WEST };

    private static final Spire[] ALL_SIZE_1 = { MAIN, BUD };
    private static final Spire[] ALL_SIZE_2 = { MAIN, BUD, EAST, NORTH };
    private static final Spire[] ALL_SIZE_3 = { MAIN, EAST, NORTH, SOUTH, WEST };

    private RpgCrystalGeometry() {
    }

    /** Strike sequence of crystal spires for this cluster size (3 for solo, 4 for twin, 5 for grand geode). */
    public static Spire[] strikeSequence(int size) {
        return switch (Mth.clamp(size, 1, 3)) {
            case 1 -> SEQ_SIZE_1;
            case 2 -> SEQ_SIZE_2;
            default -> SEQ_SIZE_3;
        };
    }

    public static Spire[] allSpires(int size) {
        return switch (Mth.clamp(size, 1, 3)) {
            case 1 -> ALL_SIZE_1;
            case 2 -> ALL_SIZE_2;
            default -> ALL_SIZE_3;
        };
    }

    public static Spire activeSpire(int size, int strikesDone, boolean legendPending) {
        if (legendPending) {
            return MAIN;
        }
        Spire[] seq = strikeSequence(size);
        return seq[Mth.clamp(strikesDone, 0, seq.length - 1)];
    }

    /** Blockstate X rotation in degrees matching {@code assets/mod_template/blockstates/*_crystal.json}. */
    public static float blockstateXDeg(Direction facing) {
        return switch (facing) {
            case UP -> 0f;
            case DOWN -> 180f;
            default -> 90f;
        };
    }

    /** Blockstate Y rotation in degrees matching {@code assets/mod_template/blockstates/*_crystal.json}. */
    public static float blockstateYDeg(Direction facing) {
        return switch (facing) {
            case SOUTH -> 180f;
            case EAST -> 90f;
            case WEST -> 270f;
            default -> 0f;
        };
    }

    /** Converts a point in a spire's local unrotated block frame (0..1) into block-local space (0..1) after spire tilt &amp; FACING. */
    public static Vec3 spireLocalToBlockLocal(Spire spire, Direction facing, double lx, double ly, double lz) {
        double x = lx;
        double y = ly;
        double z = lz;
        if (spire.rotAxis() != 'n' && Math.abs(spire.rotDeg()) > 0.001f) {
            double px = spire.pivX() / 16.0;
            double py = spire.pivY() / 16.0;
            double pz = spire.pivZ() / 16.0;
            double[] r = rotateAxis(x - px, y - py, z - pz, spire.rotAxis(), spire.rotDeg());
            x = r[0] + px;
            y = r[1] + py;
            z = r[2] + pz;
        }
        return applyFacingRotation(x, y, z, facing);
    }

    /** Exact center of the gliding resonance fracture band on {@code spire} in block-local coordinates (0..1). */
    public static Vec3 resonanceCenterBlockLocal(Spire spire, Direction facing, float cursor01) {
        return spireLocalToBlockLocal(spire, facing, spire.centerX(), spire.yForCursor(cursor01), spire.centerZ());
    }

    /** Exact world center of the gliding resonance band on {@code spire}. */
    public static Vec3 resonanceCenterWorld(BlockPos pos, Spire spire, Direction facing, float cursor01) {
        return Vec3.atLowerCornerOf(pos).add(resonanceCenterBlockLocal(spire, facing, cursor01));
    }

    /** Inverse transform from block-local (0..1) into a spire's unrotated local frame (0..1). */
    public static Vec3 blockLocalToSpireLocal(Spire spire, Direction facing, Vec3 blockLocal) {
        Vec3 unrotated = applyInverseFacingRotation(blockLocal.x, blockLocal.y, blockLocal.z, facing);
        if (spire.rotAxis() == 'n' || Math.abs(spire.rotDeg()) <= 0.001f) {
            return unrotated;
        }
        double px = spire.pivX() / 16.0;
        double py = spire.pivY() / 16.0;
        double pz = spire.pivZ() / 16.0;
        double[] r = rotateAxis(unrotated.x - px, unrotated.y - py, unrotated.z - pz, spire.rotAxis(), -spire.rotDeg());
        return new Vec3(r[0] + px, r[1] + py, r[2] + pz);
    }

    /** Inverse direction vector (no translation) from world/block space into a spire's unrotated local frame. */
    private static Vec3 worldDirToSpireDir(Spire spire, Direction facing, Vec3 dir) {
        double[] d1 = rotateAxis(dir.x, dir.y, dir.z, 'y', blockstateYDeg(facing));
        double[] d2 = rotateAxis(d1[0], d1[1], d1[2], 'x', blockstateXDeg(facing));
        if (spire.rotAxis() == 'n' || Math.abs(spire.rotDeg()) <= 0.001f) {
            return new Vec3(d2[0], d2[1], d2[2]);
        }
        double[] d3 = rotateAxis(d2[0], d2[1], d2[2], spire.rotAxis(), -spire.rotDeg());
        return new Vec3(d3[0], d3[1], d3[2]);
    }

    /**
     * Exact 3D ray-vs-spire-AABB intersection in block-local space (0..1).
     * Returns the hit point in block-local coordinates, or {@code null} if the ray misses the spire.
     */
    @Nullable
    public static Vec3 raycastSpire(BlockPos pos, Spire spire, Direction facing, Vec3 eye, Vec3 look,
                                    double expandBlocks, double maxDist) {
        Vec3 relEye = eye.subtract(pos.getX(), pos.getY(), pos.getZ());
        Vec3 o = blockLocalToSpireLocal(spire, facing, relEye);
        Vec3 d = worldDirToSpireDir(spire, facing, look);

        double minX = spire.x0() / 16.0 - expandBlocks;
        double minY = spire.y0() / 16.0 - expandBlocks;
        double minZ = spire.z0() / 16.0 - expandBlocks;
        double maxX = spire.x1() / 16.0 + expandBlocks;
        double maxY = spire.y1() / 16.0 + expandBlocks;
        double maxZ = spire.z1() / 16.0 + expandBlocks;

        double tMin = 0.0;
        double tMax = maxDist;

        double[] slabX = slab(o.x, d.x, minX, maxX, tMin, tMax);
        if (slabX == null) return null;
        tMin = slabX[0]; tMax = slabX[1];

        double[] slabY = slab(o.y, d.y, minY, maxY, tMin, tMax);
        if (slabY == null) return null;
        tMin = slabY[0]; tMax = slabY[1];

        double[] slabZ = slab(o.z, d.z, minZ, maxZ, tMin, tMax);
        if (slabZ == null) return null;
        tMin = slabZ[0]; tMax = slabZ[1];

        double tEnter = Math.max(0.0, tMin);
        double tExit = Math.min(maxDist, tMax);
        if (tExit < tEnter || tEnter > maxDist) {
            return null;
        }
        // Sample the midpoint of the ray chord inside the spire so aiming cleanly at the glowing band from
        // oblique angles (wall/ceiling/top-down crystals) never gets snagged prematurely on the outer tip cap!
        double tHit = (tEnter + tExit) * 0.5;
        return relEye.add(look.scale(tHit));
    }

    /**
     * Exact distance (in blocks) from a hit point in block-local coordinates to the active spire's fracture band.
     * Evaluates distance to the surface of the active spire along Y and radially around the shaft so hitting ANY
     * of the 4 visible prism faces at the glowing band's height registers cleanly as a PERFECT or GOOD hit!
     */
    public static double distanceToResonanceBand(Spire spire, Direction facing, float cursor01, Vec3 hitBlockLocal) {
        Vec3 sPt = blockLocalToSpireLocal(spire, facing, hitBlockLocal);
        double targetY = spire.yForCursor(cursor01);
        double dy = sPt.y - targetY;
        double dx = Math.max(0.0, Math.abs(sPt.x - spire.centerX()) - (spire.x1() - spire.x0()) * 0.5 / 16.0);
        double dz = Math.max(0.0, Math.abs(sPt.z - spire.centerZ()) - (spire.z1() - spire.z0()) * 0.5 / 16.0);
        return Math.sqrt(dy * dy + dx * dx + dz * dz);
    }

    private static Vec3 applyFacingRotation(double x, double y, double z, Direction facing) {
        double cx = x - 0.5, cy = y - 0.5, cz = z - 0.5;
        double[] r1 = rotateAxis(cx, cy, cz, 'x', -blockstateXDeg(facing));
        double[] r2 = rotateAxis(r1[0], r1[1], r1[2], 'y', -blockstateYDeg(facing));
        return new Vec3(r2[0] + 0.5, r2[1] + 0.5, r2[2] + 0.5);
    }

    private static Vec3 applyInverseFacingRotation(double x, double y, double z, Direction facing) {
        double cx = x - 0.5, cy = y - 0.5, cz = z - 0.5;
        double[] r1 = rotateAxis(cx, cy, cz, 'y', blockstateYDeg(facing));
        double[] r2 = rotateAxis(r1[0], r1[1], r1[2], 'x', blockstateXDeg(facing));
        return new Vec3(r2[0] + 0.5, r2[1] + 0.5, r2[2] + 0.5);
    }

    private static double[] rotateAxis(double x, double y, double z, char axis, double deg) {
        if (Math.abs(deg) < 1e-4) {
            return new double[] { x, y, z };
        }
        double rad = Math.toRadians(deg);
        double c = Math.cos(rad);
        double s = Math.sin(rad);
        return switch (axis) {
            case 'x' -> new double[] { x, y * c - z * s, y * s + z * c };
            case 'y' -> new double[] { x * c + z * s, y, -x * s + z * c };
            case 'z' -> new double[] { x * c - y * s, x * s + y * c, z };
            default -> new double[] { x, y, z };
        };
    }

    @Nullable
    private static double[] slab(double o, double d, double min, double max, double tMin, double tMax) {
        if (Math.abs(d) < 1e-8) {
            return (o >= min && o <= max) ? new double[] { tMin, tMax } : null;
        }
        double inv = 1.0 / d;
        double t0 = (min - o) * inv;
        double t1 = (max - o) * inv;
        if (t0 > t1) {
            double tmp = t0;
            t0 = t1;
            t1 = tmp;
        }
        double nMin = Math.max(tMin, t0);
        double nMax = Math.min(tMax, t1);
        return nMax >= nMin ? new double[] { nMin, nMax } : null;
    }
}
