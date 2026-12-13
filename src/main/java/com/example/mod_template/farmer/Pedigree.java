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

    /** Chance (in %) of ★, ★★, ★★★ and ★★★★ on each product, by pedigree. Whatever is left is a plain product. */
    static final int[][] STAR_CHANCES = {
        //★   ★★  ★★★ ★★★★
        {20,  6,  1,  0},   // no pedigree
        {25, 15,  6,  2},   // raised by a farmer
        {22, 22, 13,  5},   // pure-blooded
    };

    public static final AttachmentType<Integer> ATTACHMENT = AttachmentRegistry.create(
        ModTemplate.id("pedigree"), builder -> builder.persistent(Codec.INT));

    private Pedigree() {
    }

    public static void init() {
        // touching the class registers the attachment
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
        int[] c = STAR_CHANCES[Math.max(NONE, Math.min(PURE, pedigree))];
        int r = random.nextInt(100);
        if (r < c[3]) {
            return CropQuality.FOUR_STARS;
        }
        if ((r -= c[3]) < c[2]) {
            return CropQuality.THREE_STARS;
        }
        if ((r -= c[2]) < c[1]) {
            return CropQuality.TWO_STARS;
        }
        return r - c[1] < c[0] ? CropQuality.ONE_STAR : CropQuality.NONE;
    }
}
