package com.example.mod_template.alchemy.brew;

import net.ledok.potions_ld.blocks.AlchemyTableBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The things on the alchemy table that can be touched, in the pixels of its model: x 0..32 along both blocks, y up from
 * the floor, z 0 the edge towards the brewer. A click on the table is an ordinary click on the block; where it landed
 * says which thing it was for.
 */
public enum BrewParts {
    POT(12, 16, 2.6, 24.1, 21.8, 13.4),
    GLASS(7.4, 16, 9.6, 11.8, 23.6, 14.6),
    BOOK(1.6, 16, 0, 11.2, 18, 8.4),
    /** The front edge, where the bottles are filled and the finished ones stand. */
    TRAY(11.6, 16, 0, 24.3, 20, 3),
    /** The jug with the base the brews are boiled in. */
    JUG(27.2, 16, 11.4, 31.8, 21, 15.6),
    /** The bowls with what is laid out for the brew. */
    BOWLS(24.4, 16, 1.2, 31.8, 19.4, 9.4),
    /** Under the table top, below the fire; their handle looks out from under the edge. */
    BELLOWS(15.6, 0, -7, 24.4, 11.6, 9),
    /** The table's upgrades, three medallions on its front edge. */
    UPGRADES(12.4, 12.2, -0.8, 23.6, 15.9, 0),
    TABLE(0, 0, 0, 32, 16, 16);

    /** The middle of the pot, and of the table top's height. */
    public static final double POT_X = 18;
    public static final double POT_Z = 8;

    private static final BrewParts[] VALUES = values();
    /** What stands on the table and can be aimed at past its block (the ray may never enter it). */
    public static final BrewParts[] STANDING = {POT, GLASS, BOOK, TRAY, JUG, BOWLS, BELLOWS};

    public final AABB box;

    BrewParts(double x0, double y0, double z0, double x1, double y1, double z1) {
        box = new AABB(x0, y0, z0, x1, y1, z1);
    }

    /** The middle of a medallion on the front edge, by its number 0..2. */
    public static float medal(int i) {
        return 14.2f + 3.8f * i;
    }

    /** Which medallion a point of the front edge belongs to. */
    public static int medalAt(double x) {
        return (int) Math.max(0, Math.min(2, Math.round((x - 14.2) / 3.8)));
    }

    /** The block of the table that holds its things, from either half. */
    public static BlockPos main(BlockPos pos, BlockState state) {
        return state.getValue(AlchemyTableBlock.CHEST_TYPE) == ChestType.RIGHT
            ? pos.relative(state.getValue(AlchemyTableBlock.FACING).getCounterClockWise()) : pos;
    }

    /** A point of the world in the table's pixels; {@code main}: its left block. */
    public static Vec3 toModel(Vec3 world, BlockPos main, Direction facing) {
        double dx = world.x - main.getX() - 0.5;
        double dz = world.z - main.getZ() - 0.5;
        double x = switch (facing) {
            case EAST -> dz;
            case SOUTH -> -dx;
            case WEST -> -dz;
            default -> dx;
        };
        double z = switch (facing) {
            case EAST -> -dx;
            case SOUTH -> -dz;
            case WEST -> dx;
            default -> dz;
        };
        return new Vec3((x + 0.5) * 16, (world.y - main.getY()) * 16, (z + 0.5) * 16);
    }

    public static Vec3 toWorld(double px, double py, double pz, BlockPos main, Direction facing) {
        double x = px / 16 - 0.5;
        double z = pz / 16 - 0.5;
        double dx = switch (facing) {
            case EAST -> -z;
            case SOUTH -> -x;
            case WEST -> z;
            default -> x;
        };
        double dz = switch (facing) {
            case EAST -> x;
            case SOUTH -> -z;
            case WEST -> -x;
            default -> z;
        };
        return new Vec3(main.getX() + 0.5 + dx, main.getY() + py / 16, main.getZ() + 0.5 + dz);
    }

    public AABB inWorld(BlockPos main, Direction facing) {
        return new AABB(toWorld(box.minX, box.minY, box.minZ, main, facing), toWorld(box.maxX, box.maxY, box.maxZ, main, facing));
    }

    /** The round pot is not its box: what is seen past its corners can be aimed at. */
    private static final AABB[] POT_SHAPE = {new AABB(12.6, 16, 4.2, 23.4, 21.3, 11.8), new AABB(14.2, 16, 2.7, 21.8, 21.3, 13.3)};

    /** Past the low bowls the jug behind them can be aimed at. */
    private static final AABB[] BOWLS_SHAPE = {new AABB(24.4, 16, 1.2, 31.8, 17.7, 9.4)};

    private static final AABB[] BELLOWS_SHAPE = {new AABB(16.4, 0, -6, 23.6, 8.6, 4.8)};

    /** Where a look from one point to another first meets the thing; null when it passes by. */
    @Nullable
    public Vec3 clip(Vec3 from, Vec3 to, BlockPos main, Direction facing) {
        Vec3 best = null;
        for (AABB b : this == POT ? POT_SHAPE : this == BELLOWS ? BELLOWS_SHAPE : this == BOWLS ? BOWLS_SHAPE : new AABB[] {box}) {
            Vec3 hit = new AABB(toWorld(b.minX, b.minY, b.minZ, main, facing), toWorld(b.maxX, b.maxY, b.maxZ, main, facing)).clip(from, to).orElse(null);
            if (hit != null && (best == null || hit.distanceToSqr(from) < best.distanceToSqr(from))) {
                best = hit;
            }
        }
        return best;
    }

    /** What a click at this point of the table is for. */
    public static BrewParts at(Vec3 model) {
        for (BrewParts part : VALUES) {
            if (part.box.inflate(0.05).contains(model)) {
                return part;
            }
        }
        return TABLE;
    }

    /**
     * Whether a click on the pot is on its right side as this player sees it: the crosshair passes the middle of the pot
     * on the right.
     */
    public static boolean right(Vec3 eye, Vec3 hit, BlockPos main, Direction facing) {
        Vec3 pot = toWorld(POT_X, 20, POT_Z, main, facing);
        double ax = pot.x - eye.x;
        double az = pot.z - eye.z;
        double bx = hit.x - eye.x;
        double bz = hit.z - eye.z;
        return ax * bz - az * bx > 0;
    }
}
