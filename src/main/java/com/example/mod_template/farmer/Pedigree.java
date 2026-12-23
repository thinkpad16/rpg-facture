package com.example.mod_template.farmer;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;

/**
 * Who raised an animal. A wild or bought animal has no pedigree; one born from breeding by a farmer is
 * {@link #RAISED}; with the perk «Породиста кров» it may be born {@link #PURE}. Stars on everything the animal gives
 * depend on its pedigree, the way stars on a crop depend on the soil. Kept on the animal, so it survives a restart.
 */
public final class Pedigree {

    public static final int NONE = 0;
    public static final int RAISED = 1;
    public static final int PURE = 2;

    /** Per 10,000 products. Feeding improves the odds without ever guaranteeing a rare product. */
    static final int[][] STAR_CHANCES = {
        //★   ★★  ★★★ ★★★★
        {2000,  600,   0,  0},
        {2500, 1500,  80,  5},
        {2600, 2100, 200, 15},
    };

    public static final AttachmentType<Integer> ATTACHMENT = AttachmentRegistry.create(
        ModTemplate.id("pedigree"), builder -> builder.persistent(Codec.INT));

    private Pedigree() {
    }

    public static void init() {
        HerdCare.init();
    }

    public static int of(Entity animal) {
        return Math.max(NONE, Math.min(PURE, animal.getAttachedOrElse(ATTACHMENT, NONE)));
    }

    public static void set(Entity animal, int pedigree) {
        if (pedigree <= NONE) {
            animal.removeAttached(ATTACHMENT);
        } else {
            animal.setAttached(ATTACHMENT, Math.min(PURE, pedigree));
        }
    }

    /** Rolls the stars of one product of an animal with this pedigree. */
    public static CropQuality roll(RandomSource random, int pedigree) {
        return roll(random, pedigree, 0);
    }

    /** Care is 0 for unfed, 1 for ordinary feed and 2–5 for starred feed. */
    public static CropQuality roll(RandomSource random, int pedigree, int care) {
        int blood = Math.max(NONE, Math.min(PURE, pedigree));
        int[] c = STAR_CHANCES[blood];
        int fed = Math.max(0, Math.min(5, care));
        // Ordinary care can increase the odds, but cannot supply rare materials.
        int four = fed >= 5 ? c[3] + (blood == PURE ? 7 : blood == RAISED ? 2 : 0) * fed : 0;
        int three = fed >= 4 ? c[2] + (blood == PURE ? 40 : blood == RAISED ? 20 : 0) * fed : 0;
        int two = c[1] + 150 * fed;
        int r = random.nextInt(10_000);
        if (r < four) {
            return CropQuality.FOUR_STARS;
        }
        if ((r -= four) < three) {
            return CropQuality.THREE_STARS;
        }
        if ((r -= three) < two) {
            return CropQuality.TWO_STARS;
        }
        return r - two < c[0] ? CropQuality.ONE_STAR : CropQuality.NONE;
    }
}
