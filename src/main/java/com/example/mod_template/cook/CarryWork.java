package com.example.mod_template.cook;

import com.example.mod_template.farmer.CropQuality;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * One product turned into others by a station that spawns its results (cutting board, skillet) or a dish served from
 * the table (a slice of pie, a bowl from a feast): while it runs, every product that comes out gets the stars.
 */
public final class CarryWork {

    private static final class Work {
        final CropQuality stars;
        final CookBonus bonus;
        @Nullable final Player player;
        final int extraPortionPercent;
        final int upgradePercent;
        int produced;
        String cook = "";

        Work(CropQuality stars, CookBonus bonus, @Nullable Player player, int extraPortionPercent, int upgradePercent) {
            this.stars = stars;
            this.bonus = bonus;
            this.player = player;
            this.extraPortionPercent = extraPortionPercent;
            this.upgradePercent = upgradePercent;
        }
    }

    @Nullable
    private static Work current;

    private CarryWork() {
    }

    public static boolean active() {
        return current != null;
    }

    public static boolean isWorker(Player player) {
        return current != null && current.player == player;
    }

    /**
     * Starts carrying these stars onto what comes out. {@code extraPortionPercent}: chance of one more of each product;
     * {@code upgradePercent}: chance of one star more. Returns whether it started (then call {@link #end}).
     */
    public static boolean begin(CropQuality stars, CookBonus bonus, @Nullable Player player, int extraPortionPercent,
                                int upgradePercent) {
        if (current != null) {
            return false;
        }
        current = new Work(stars, bonus, player, extraPortionPercent, upgradePercent);
        return true;
    }

    /** Who cooked what is being shared out, for the meal synergies ({@link MealSynergy}). */
    public static void signed(String cook) {
        if (current != null) {
            current.cook = cook;
        }
    }

    public static int end() {
        Work w = current;
        current = null;
        return w == null ? 0 : w.produced;
    }

    public static void produced(ItemStack stack) {
        Work w = current;
        if (w == null || stack.isEmpty() || !CookRules.isRatedResult(stack) || CropQuality.isGraded(stack)) {
            return;
        }
        net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create();
        if (w.extraPortionPercent > 0 && stack.getMaxStackSize() > stack.getCount() && random.nextInt(100) < w.extraPortionPercent) {
            stack.grow(1);
        }
        if (w.stars != CropQuality.NONE) {
            CropQuality stars = w.upgradePercent > 0 && random.nextInt(100) < w.upgradePercent ? CookRules.perkQuality(w.stars) : w.stars;
            CropQuality.writeToStack(stack, stars);
            CookBonus.write(stack, w.bonus);
            if (!w.cook.isEmpty()) {
                net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, stack,
                    t -> t.putString(MealSynergy.KEY, w.cook));
            }
        }
        w.produced += stack.getCount();
    }
}
