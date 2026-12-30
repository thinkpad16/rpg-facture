package com.example.mod_template.alchemy.brew;

import com.example.mod_template.craft.CraftGame;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Which part of a small station a click is on. As with {@link BrewParts} everything is measured in the block's pixels as
 * it stands facing north, its front (the alchemist's side) at z = 0.
 */
public final class StationParts {

    /** The flask under the alembic's beak. */
    public static final AABB FLASK = new AABB(12.2, 0, 5.8, 16, 8.6, 10.2);
    public static final double FLASK_X = 14.2;
    public static final double FLASK_Z = 8;

    /** The candles at the circle's corners, clear of its outer ring; they burn down in this order: the farther ones first. */
    public static final float[][] CANDLES = {{14.95f, 14.95f}, {1.05f, 14.95f}, {1.05f, 1.05f}, {14.95f, 1.05f}};

    /** How much of a candle is left when so much of the time ({@code sand}) is gone. */
    public static float candle(int i, float sand) {
        return Math.max(0f, Math.min(1f, i + 1 - sand * CANDLES.length));
    }

    /** The middles of the runes lie on this ring, and a touch this near is on one. */
    public static final float RUNE_RING = 5f;
    private static final float RUNE_REACH = 2.7f;

    private StationParts() {
    }

    /** The part of a station at a point of the world; {@code size}: how many runes the circle has now. */
    public static int at(int kind, int size, Vec3 hit, BlockPos pos, Direction facing) {
        Vec3 at = BrewParts.toModel(hit, pos, facing);
        return switch (kind) {
            case CraftGame.DISTILL -> FLASK.inflate(0.1).contains(at) ? HandDistill.FLASK : HandDistill.FIRE;
            case CraftGame.RUNES -> rune(size, at.x, at.z);
            default -> 0;
        };
    }

    private static int rune(int size, double x, double z) {
        for (int i = 0; i < size; i++) {
            double dx = x - runeX(i, size);
            double dz = z - runeZ(i, size);
            if (dx * dx + dz * dz <= RUNE_REACH * RUNE_REACH) {
                return i;
            }
        }
        return -1;
    }

    /** The first rune lies farthest from the alchemist, the others follow clockwise as seen from above; all on half pixels, as they are drawn. */
    public static double runeX(int i, int size) {
        return 8 - Math.rint(2 * RUNE_RING * Math.sin(i * 2 * Math.PI / size)) / 2;
    }

    public static double runeZ(int i, int size) {
        return 8 + Math.rint(2 * RUNE_RING * Math.cos(i * 2 * Math.PI / size)) / 2;
    }
}
