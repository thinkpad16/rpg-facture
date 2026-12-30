package com.example.mod_template.alchemy.brew;

import com.example.mod_template.alchemy.MortarBlockEntity;
import com.example.mod_template.alchemy.StationBlockEntity;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** What flies, drips and smokes at the alchemist's small blocks, on a client. Only looked at; it changes nothing. */
public final class StationEffects {

    private StationEffects() {
    }

    private static Vec3 at(StationBlockEntity be, double x, double y, double z) {
        return BrewParts.toWorld(x, y, z, be.getBlockPos(), be.getBlockState().getValue(HorizontalDirectionalBlock.FACING));
    }

    /** A push of the model's own directions (x, z) in the world. */
    private static Vec3 way(StationBlockEntity be, double x, double y, double z) {
        return at(be, 8 + x * 16, y * 16, 8 + z * 16).subtract(at(be, 8, 0, 8));
    }

    /** Fine bright motes for a thing done just right: the game's own sparks are as large as the bowl and hide the work. */
    static final ParticleOptions GLEAM = dust(0xFFE08A, 0.4f);

    public static ParticleOptions dust(int rgb, float size) {
        return new DustParticleOptions(new Vector3f((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f), size);
    }

    private static void crumbs(Level level, StationBlockEntity be, ItemStack what, int n, double y, double spread, double up) {
        if (what.isEmpty()) {
            return;
        }
        RandomSource r = level.random;
        for (int i = 0; i < n * 2; i++) {
            Vec3 p = at(be, 8 + (r.nextDouble() - 0.5) * spread, y + r.nextDouble(), 8 + (r.nextDouble() - 0.5) * spread);
            int rgb = MortarBlockEntity.color(what);
            level.addParticle(dust(i % 2 == 0 ? rgb : rgb >> 1 & 0x7F7F7F | 0x181008, 0.35f + 0.25f * r.nextFloat()), p.x, p.y, p.z,
                (r.nextDouble() - 0.5) * 0.6, up * 4 * (0.7 + 0.6 * r.nextDouble()), (r.nextDouble() - 0.5) * 0.6);
        }
    }

    // ------------------------------------------------------------------------------------------------- the mortar

    public static void mortar(StationBlockEntity be) {
        Level level = be.getLevel();
        if (level == null) {
            return;
        }
        RandomSource r = level.random;
        if (!(be.work() instanceof HandGrind g)) {
            be.seen[0] = be.seen[1] = -100;
            float since = be.sinceDone(0f);
            if (since < 9 && !be.doneWith().isEmpty()) { // the powder runs out over the lip, into the alchemist's hand
                int rgb = MortarBlockEntity.color(be.doneWith());
                for (int i = 0; i < 5; i++) {
                    Vec3 p = at(be, 8 + (r.nextDouble() - 0.5) * 2.4, 5.2 + r.nextDouble(), 4.2 - r.nextDouble());
                    Vec3 v = way(be, (r.nextDouble() - 0.5) * 0.02, 0.02, -0.06);
                    level.addParticle(dust(rgb, 0.7f + 0.4f * r.nextFloat()), p.x, p.y, p.z, v.x, v.y, v.z);
                }
            }
            return;
        }
        ItemStack in = be.item(0);
        int rgb = MortarBlockEntity.color(in);
        if (g.holding() && g.prep != null) {
            float v = g.value(0f);
            if (g.prep == HandGrind.Prep.MELT) {
                if (r.nextFloat() < v * 0.5f) {
                    Vec3 p = at(be, 8 + (r.nextDouble() - 0.5) * 3, 8, 8);
                    level.addParticle(ParticleTypes.FALLING_HONEY, p.x, p.y, p.z, 0, 0, 0);
                }
                if (v > 0.95f || r.nextInt(5) == 0) {
                    Vec3 p = at(be, 8 + (r.nextDouble() - 0.5) * 3, 13, 8);
                    level.addParticle(v > 0.95f ? ParticleTypes.SMOKE : ParticleTypes.WHITE_SMOKE, p.x, p.y, p.z, 0, 0.02, 0);
                }
            } else if (g.prep == HandGrind.Prep.SNAP && r.nextInt(4) == 0) {
                crumbs(level, be, in, 1, 10, 1, 0.03);
            }
        }
        if (g.word() != null && g.wordAt() != be.seen[1]) {
            if (g.time() - g.wordAt() < 5) {
                boolean good = g.word().tone >= 2;
                if (g.struck() == 0 && g.prep != null) { // a plant made ready
                    crumbs(level, be, in, good ? 4 : 2, g.prep == HandGrind.Prep.MELT ? 7 : 9, 3, 0.05);
                    if (g.word() == HandWord.OVERDONE) {
                        smoke(level, be, 8, 9);
                    }
                } else {
                    float fine = g.struck() / (float) g.strikes();
                    crumbs(level, be, in, Math.round((good ? 4 : 2) * (1.2f - fine)), 5, 3.4, good ? 0.13 : 0.06);
                    for (int i = 0; i < Math.round(3 + 8 * fine); i++) {
                        double a = r.nextDouble() * Mth.TWO_PI;
                        Vec3 p = at(be, 8 + Math.cos(a) * 2.2, 4.6, 8 + Math.sin(a) * 2.2);
                        level.addParticle(dust(rgb, 0.5f + 0.5f * r.nextFloat()), p.x, p.y, p.z, Math.cos(a) * 0.03, 0.04, Math.sin(a) * 0.03);
                    }
                }
                if (g.word() == HandWord.PERFECT) {
                    for (int i = 0; i < 6; i++) { // from the rim, all round
                        double a = i * Mth.TWO_PI / 6 + r.nextDouble() * 0.6;
                        Vec3 p = at(be, 8 + Math.cos(a) * 3.8, 5.3, 8 + Math.sin(a) * 3.8);
                        level.addParticle(GLEAM, p.x, p.y, p.z, 0, 0.03 + 0.03 * r.nextDouble(), 0);
                    }
                }
            }
            be.seen[1] = g.wordAt();
        }
    }

    private static void smoke(Level level, StationBlockEntity be, int n, double y) {
        RandomSource r = level.random;
        for (int i = 0; i < n; i++) {
            Vec3 p = at(be, 8 + (r.nextDouble() - 0.5) * 4, y, 8 + (r.nextDouble() - 0.5) * 4);
            level.addParticle(ParticleTypes.SMOKE, p.x, p.y, p.z, 0, 0.03, 0);
        }
    }

    // ------------------------------------------------------------------------------------------------ the alembic

    public static void alembic(StationBlockEntity be) {
        Level level = be.getLevel();
        if (level == null || !(be.work() instanceof HandDistill d)) {
            be.seen[0] = be.seen[1] = -100;
            return;
        }
        RandomSource r = level.random;
        if (d.blowAt() != be.seen[0]) {
            if (d.time() - d.blowAt() < 5) {
                for (int i = 0; i < 7; i++) {
                    Vec3 p = at(be, 8 + (r.nextDouble() - 0.5) * 4, 3 + r.nextDouble() * 1.5, 4.6);
                    Vec3 v = way(be, (r.nextDouble() - 0.5) * 0.03, 0.01 + 0.02 * r.nextDouble(), -0.02);
                    level.addParticle(i < 3 ? ParticleTypes.SMALL_FLAME : dust(i % 2 == 0 ? 0xFF8A2A : 0xFFD070, 0.35f), p.x, p.y, p.z, v.x, v.y, v.z);
                }
            }
            be.seen[0] = d.blowAt();
        }
        if (d.word() != null && d.wordAt() != be.seen[1]) {
            if (d.time() - d.wordAt() < 5 && d.word().tone == 3) {
                Vec3 p = at(be, StationParts.FLASK_X, 7, StationParts.FLASK_Z);
                for (int i = 0; i < 5; i++) {
                    level.addParticle(GLEAM, p.x + (r.nextDouble() - 0.5) * 0.2, p.y, p.z + (r.nextDouble() - 0.5) * 0.2, 0, 0.03, 0);
                }
            }
            be.seen[1] = d.wordAt();
        }
        if (d.heat() > HandDistill.HIGH) { // it spits
            Vec3 p = at(be, 8, 15.6, 8);
            level.addParticle(ParticleTypes.CLOUD, p.x, p.y, p.z, (r.nextDouble() - 0.5) * 0.08, 0.08, (r.nextDouble() - 0.5) * 0.08);
            Vec3 b = at(be, 14.6, 10.8, 8);
            level.addParticle(dust(0xE8F4FF, 0.3f), b.x, b.y, b.z, (r.nextDouble() - 0.5) * 0.5, 0.2, (r.nextDouble() - 0.5) * 0.5);
        } else if (r.nextFloat() < 0.08f + 0.18f * d.heat()) {
            Vec3 p = at(be, 8 + (r.nextDouble() - 0.5) * 2, 15.8, 8 + (r.nextDouble() - 0.5) * 2);
            level.addParticle(ParticleTypes.WHITE_SMOKE, p.x, p.y, p.z, 0, 0.02, 0);
        }
    }

    // ------------------------------------------------------------------------------------------------- the circle

    public static void circle(StationBlockEntity be) {
        Level level = be.getLevel();
        if (level == null) {
            return;
        }
        RandomSource r = level.random;
        if (!(be.work() instanceof HandRunes u)) {
            be.seen[0] = be.seen[1] = -100;
            be.seen[2] = 0;
            if (r.nextInt(12) == 0) {
                double a = r.nextDouble() * Math.PI * 2;
                Vec3 p = at(be, 8 + Math.cos(a) * 6.7, 1.3, 8 + Math.sin(a) * 6.7);
                level.addParticle(ParticleTypes.ENCHANT, p.x, p.y, p.z, 0, 0, 0);
            }
            return;
        }
        if (u.touchedCount() > be.seen[2]) {
            int rune = u.touchedAs(u.touchedCount() - 1);
            Vec3 p = at(be, StationParts.runeX(rune, u.size), 1, StationParts.runeZ(rune, u.size));
            int rgb = HandRunes.colour(rune);
            for (int i = 0; i < 8; i++) {
                level.addParticle(dust(rgb, 0.4f), p.x + (r.nextDouble() - 0.5) * 0.2, p.y,
                    p.z + (r.nextDouble() - 0.5) * 0.2, (r.nextDouble() - 0.5) * 0.03, 0.04 + 0.03 * r.nextDouble(), (r.nextDouble() - 0.5) * 0.03);
            }
        }
        be.seen[2] = u.touchedCount();
        be.seen[3] = u.size;
        for (int i = 0; i < StationParts.CANDLES.length; i++) { // a candle has burnt down
            if (StationParts.candle(i, u.sand(0f)) <= 0f && StationParts.candle(i, u.sand(-1f)) > 0f) {
                Vec3 p = at(be, StationParts.CANDLES[i][0], 1.4, StationParts.CANDLES[i][1]);
                for (int k = 0; k < 4; k++) {
                    level.addParticle(ParticleTypes.WHITE_SMOKE, p.x, p.y, p.z, (r.nextDouble() - 0.5) * 0.01, 0.02 + 0.01 * k, (r.nextDouble() - 0.5) * 0.01);
                }
            }
        }
        if (u.word() != null && u.wordAt() != be.seen[1]) {
            if (u.word() == HandWord.WRONG_RUNE && u.time() - u.wordAt() < 5) {
                smoke(level, be, 6, 1.5);
            }
            be.seen[1] = u.wordAt();
        }
    }
}
