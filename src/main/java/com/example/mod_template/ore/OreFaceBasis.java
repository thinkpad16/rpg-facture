package com.example.mod_template.ore;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Orthonormal local coordinate frame for an ore deposit attached to any of the 6 block faces,
 * aligned 1:1 with Minecraft's blockstate model rotations ({@code x=0/90/180, y=0/90/180/270}).
 * <p>
 * For every {@link Direction} (pointing outward from the supporting block into air):
 * <ul>
 *   <li>{@code origin} is model corner (0, 0, 0) flush against the supporting block face.</li>
 *   <li>{@code rightU} matches rotated model {@code +X} ({@link #dirPosU()}).</li>
 *   <li>{@code downV} matches rotated model {@code +Z} ({@link #dirPosV()}).</li>
 *   <li>{@code normalN} matches rotated model {@code +Y} ({@code facing}), satisfying
 *       {@code downV.cross(rightU) == normalN} for CCW front-face quad rendering.</li>
 * </ul>
 * Multi-block connected veins share this exact 2D grid ({@code dirPosU/NegU/PosV/NegV}) so
 * fissures, sparks, multipart crust bridges, and raycasts align across block borders on floors,
 * walls, and ceilings with zero parallax or seam offset.
 */
public final class OreFaceBasis {

    /** Height (in blocks) of the rendered fissure plane above the rock face (~0.14 px, razor-flush above 0.04px crust). */
    public static final double FISSURE_PLANE_HEIGHT = 0.14 / 16.0;

    /** Height (in blocks) of the fissure plane above a protruding single-block boulder ore node (~8.55 px, above boulder crown). */
    public static final double BOULDER_FISSURE_PLANE_HEIGHT = 8.55 / 16.0;

    private final Direction facing;
    private final Direction dirPosU;
    private final Direction dirPosV;
    private final Vec3 origin;
    private final Vec3 rightU;
    private final Vec3 downV;
    private final Vec3 normalN;

    // Aligned exactly to Minecraft's R_y(-y) * R_x(-x) blockstate rotations:
    //   UP    (x=0,   y=0  ): +X=EAST,  +Z=SOUTH, +Y=UP
    //   DOWN  (x=180, y=0  ): +X=EAST,  +Z=NORTH, +Y=DOWN
    //   NORTH (x=90,  y=0  ): +X=EAST,  +Z=UP,    +Y=NORTH
    //   SOUTH (x=90,  y=180): +X=WEST,  +Z=UP,    +Y=SOUTH
    //   EAST  (x=90,  y=90 ): +X=SOUTH, +Z=UP,    +Y=EAST
    //   WEST  (x=90,  y=270): +X=NORTH, +Z=UP,    +Y=WEST
    private static final OreFaceBasis UP = new OreFaceBasis(
        Direction.UP, Direction.EAST, Direction.SOUTH, new Vec3(0, 0, 0));
    private static final OreFaceBasis DOWN = new OreFaceBasis(
        Direction.DOWN, Direction.EAST, Direction.NORTH, new Vec3(0, 1, 1));
    private static final OreFaceBasis NORTH = new OreFaceBasis(
        Direction.NORTH, Direction.EAST, Direction.UP, new Vec3(0, 0, 1));
    private static final OreFaceBasis SOUTH = new OreFaceBasis(
        Direction.SOUTH, Direction.WEST, Direction.UP, new Vec3(1, 0, 0));
    private static final OreFaceBasis EAST = new OreFaceBasis(
        Direction.EAST, Direction.SOUTH, Direction.UP, new Vec3(0, 0, 0));
    private static final OreFaceBasis WEST = new OreFaceBasis(
        Direction.WEST, Direction.NORTH, Direction.UP, new Vec3(1, 0, 1));

    private OreFaceBasis(Direction facing, Direction dirPosU, Direction dirPosV, Vec3 origin) {
        this.facing = facing;
        this.dirPosU = dirPosU;
        this.dirPosV = dirPosV;
        this.origin = origin;
        this.rightU = Vec3.atLowerCornerOf(dirPosU.getNormal());
        this.downV = Vec3.atLowerCornerOf(dirPosV.getNormal());
        this.normalN = Vec3.atLowerCornerOf(facing.getNormal());
    }

    public static OreFaceBasis of(Direction facing) {
        return switch (facing) {
            case UP -> UP;
            case DOWN -> DOWN;
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
        };
    }

    public Direction facing() { return facing; }
    public Direction dirPosU() { return dirPosU; }
    public Direction dirNegU() { return dirPosU.getOpposite(); }
    public Direction dirPosV() { return dirPosV; }
    public Direction dirNegV() { return dirPosV.getOpposite(); }

    public Vec3 origin() { return origin; }
    public Vec3 rightU() { return rightU; }
    public Vec3 downV() { return downV; }
    public Vec3 normalN() { return normalN; }

    /** Integer grid U offset of {@code member} relative to {@code controllerPos} along {@link #dirPosU()}. */
    public int gridU(BlockPos controllerPos, BlockPos member) {
        int dx = member.getX() - controllerPos.getX();
        int dy = member.getY() - controllerPos.getY();
        int dz = member.getZ() - controllerPos.getZ();
        return dx * dirPosU.getStepX() + dy * dirPosU.getStepY() + dz * dirPosU.getStepZ();
    }

    /** Integer grid V offset of {@code member} relative to {@code controllerPos} along {@link #dirPosV()}. */
    public int gridV(BlockPos controllerPos, BlockPos member) {
        int dx = member.getX() - controllerPos.getX();
        int dy = member.getY() - controllerPos.getY();
        int dz = member.getZ() - controllerPos.getZ();
        return dx * dirPosV.getStepX() + dy * dirPosV.getStepY() + dz * dirPosV.getStepZ();
    }

    /** Moves from {@code controllerPos} by integer grid offsets {@code (gx, gy)} in the tangent plane. */
    public BlockPos offsetGrid(BlockPos controllerPos, int gx, int gy) {
        return controllerPos.relative(dirPosU, gx).relative(dirPosV, gy);
    }

    /**
     * Converts pixel coordinates (uPx, vPx; may exceed [0..16] for multi-block clusters)
     * and height (hBlocks above support face) into controller-local coordinates.
     */
    public Vec3 toLocal(double uPx, double vPx, double hBlocks) {
        double u = uPx / 16.0;
        double v = vPx / 16.0;
        return new Vec3(
            origin.x + rightU.x * u + downV.x * v + normalN.x * hBlocks,
            origin.y + rightU.y * u + downV.y * v + normalN.y * hBlocks,
            origin.z + rightU.z * u + downV.z * v + normalN.z * hBlocks
        );
    }

    /** Converts pixel coordinates into world-space coordinates relative to {@code originPos}. */
    public Vec3 toWorld(BlockPos originPos, double uPx, double vPx, double hBlocks) {
        Vec3 local = toLocal(uPx, vPx, hBlocks);
        return new Vec3(originPos.getX() + local.x, originPos.getY() + local.y, originPos.getZ() + local.z);
    }

    /**
     * Analytically intersects an eye ray with a single block's fissure plane (zero parallax error).
     * Returns {@code float[]{uPx, vPx}} in [0..16]x[0..16] if hit within {@code maxDistance}, else {@code null}.
     */
    public float[] raycastPixel(BlockPos pos, Vec3 eyePos, Vec3 lookDir, double maxDistance) {
        return raycastPixel(pos, eyePos, lookDir, maxDistance, FISSURE_PLANE_HEIGHT);
    }

    public float[] raycastPixel(BlockPos pos, Vec3 eyePos, Vec3 lookDir, double maxDistance, double planeHeight) {
        float[] raw = raycastPlaneUnbounded(pos, eyePos, lookDir, maxDistance, planeHeight);
        if (raw == null) {
            return null;
        }
        if (raw[0] < -0.5f || raw[0] > 16.5f || raw[1] < -0.5f || raw[1] > 16.5f) {
            return null;
        }
        return new float[] {
            Math.max(0.0f, Math.min(16.0f, raw[0])),
            Math.max(0.0f, Math.min(16.0f, raw[1]))
        };
    }

    /**
     * Analytically intersects an eye ray with the infinite tangent fissure plane passing through
     * {@code controllerPos}, returning unbounded cluster pixel coordinates {@code (U, V)}.
     */
    public float[] raycastPlaneUnbounded(BlockPos controllerPos, Vec3 eyePos, Vec3 lookDir, double maxDistance) {
        return raycastPlaneUnbounded(controllerPos, eyePos, lookDir, maxDistance, FISSURE_PLANE_HEIGHT);
    }

    public float[] raycastPlaneUnbounded(BlockPos controllerPos, Vec3 eyePos, Vec3 lookDir, double maxDistance, double planeHeight) {
        double denom = lookDir.dot(normalN);
        if (denom >= -1.0e-5) {
            return null;
        }
        Vec3 planeOrigin = toWorld(controllerPos, 0.0, 0.0, planeHeight);
        double t = planeOrigin.subtract(eyePos).dot(normalN) / denom;
        if (t < 0.0 || t > maxDistance) {
            return null;
        }
        Vec3 hit = eyePos.add(lookDir.scale(t));
        Vec3 rel = hit.subtract(planeOrigin);
        return new float[] {
            (float) (rel.dot(rightU) * 16.0),
            (float) (rel.dot(downV) * 16.0)
        };
    }

    /**
     * Builds an axis-aligned {@link VoxelShape} slab of thickness {@code thicknessPx} (out of 16)
     * with optional inset {@code insetPx} flush against the supporting block face.
     */
    public static VoxelShape slabShape(Direction facing, double insetPx, double thicknessPx) {
        double lo = insetPx / 16.0;
        double hi = (16.0 - insetPx) / 16.0;
        double t = thicknessPx / 16.0;
        return switch (facing) {
            case UP -> Shapes.box(lo, 0.0, lo, hi, t, hi);
            case DOWN -> Shapes.box(lo, 1.0 - t, lo, hi, 1.0, hi);
            case NORTH -> Shapes.box(lo, lo, 1.0 - t, hi, hi, 1.0);
            case SOUTH -> Shapes.box(lo, lo, 0.0, hi, hi, t);
            case EAST -> Shapes.box(0.0, lo, lo, t, hi, hi);
            case WEST -> Shapes.box(1.0 - t, lo, lo, 1.0, hi, hi);
        };
    }
}
