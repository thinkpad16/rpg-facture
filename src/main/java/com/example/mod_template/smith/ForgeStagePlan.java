package com.example.mod_template.smith;

import com.example.mod_template.forge.ForgeMetalLogic;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The ordered stages a piece goes through from the first strike to the finished item, and which of them a given
 * blank is at now. One source for the blank's tooltip and the EMI step-by-step guide.
 */
public final class ForgeStagePlan {

    public enum Step {
        PREHEAT("preheat"), FUSE("fuse"), HEAT("heat"), FORGE("forge"), QUENCH("quench"), FIT("fit"), SHARPEN("sharpen"), OIL("oil");

        public final String key;

        Step(String key) {
            this.key = key;
        }
    }

    private ForgeStagePlan() {
    }

    /** The stages this recipe needs, in play order (a datapack can drop quench, sharpening or oil). */
    public static List<Step> stepsFor(ForgingRecipe recipe, ForgingRecipes.Book book) {
        List<Step> out = new ArrayList<>();
        out.add(Step.PREHEAT);
        out.add(Step.FUSE);
        out.add(Step.HEAT);
        out.add(Step.FORGE);
        if (ForgeWork.requiresFinalQuench(recipe)) {
            out.add(Step.QUENCH);
        }
        if (!book.fittings(recipe).isEmpty()) {
            out.add(Step.FIT);
        }
        if (ForgeWork.requiresSharpen(recipe)) {
            out.add(Step.SHARPEN);
        }
        if (ForgeWork.requiresOil(recipe)) {
            out.add(Step.OIL);
        }
        return out;
    }

    /** The stage a live blank is at given the actual station or carried temperature, or null when it is ruined or is not a blank. */
    @Nullable
    public static Step current(ItemStack blank, float temp) {
        if (!ForgeWork.isBlank(blank) || ForgeWork.isRuined(blank)) {
            return null;
        }
        if (ForgeWork.needsOil(blank)) {
            return Step.OIL;
        }
        if (ForgeWork.needsSharpen(blank)) {
            return Step.SHARPEN;
        }
        if (ForgeWork.isBare(blank)) {
            return Step.FIT;
        }
        if (ForgeWork.legendPending(blank)) return Step.FORGE;
        if (ForgeWork.needsMidQuench(blank) || ForgeWork.isForged(blank)) {
            return temp >= ForgeWork.QUENCH_MIN_C ? Step.QUENCH : Step.HEAT;
        }
        ForgeMetalLogic.MetalProfile prof = ForgeMetalLogic.profileFor(blank);
        boolean wrongFlame = ForgeWork.heatedFlame(blank) != ForgeWork.requiredFlame(blank);
        if (ForgeWork.needsReheat(blank) || wrongFlame || temp < ForgeWork.effectiveMinForgeTemp(blank, prof)) {
            return Step.HEAT;
        }
        return Step.FORGE;
    }

    /** The recipe key stored in a blank ({@code ns:result_item}), or empty. */
    public static String recipeKey(ItemStack stack) {
        ForgeWork.Work w;
        try {
            w = ForgeWork.read(stack);
        } catch (RuntimeException e) {
            return "";
        }
        return w == null ? "" : w.recipe().toString();
    }

    public static String keyOf(net.minecraft.world.item.Item result) {
        return BuiltInRegistries.ITEM.getKey(result).toString();
    }

}
