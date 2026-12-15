package com.example.mod_template.smith;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

/**
 * The miner's ore in the smith's metal: a piece of plain metal (iron, gold, copper, netherite) takes, with its metal, an
 * ingot of the miner's ore smelted in the furnace, one to every {@link #BASE_PER_ORE} of metal, and they are beaten
 * together in the fire. A better piece wants a better ore, by its blacksmith level: sunbrass, glacite, verdantite,
 * astralite, draconite (a better ore than wanted does too). A piece beaten from a miner's metal itself needs none.
 */
public final class Alloys {

    /** How much plain metal one ore ingot goes with. */
    public static final int BASE_PER_ORE = 4;
    /** The ladder of ores, by the blacksmith level from which a piece takes each. */
    private static final RpgOreTier[] LADDER = {RpgOreTier.SUNBRASS, RpgOreTier.GLACITE, RpgOreTier.VERDANTITE,
        RpgOreTier.ASTRALITE, RpgOreTier.DRACONITE};
    private static final int[] FROM_LEVEL = {0, 15, 40, 60, 75};

    private Alloys() {
    }

    /** The miner's ingot of this rank (0 sunbrass .. 4 draconite). */
    public static Item ore(int rank) {
        return ModItems.ingotFor(LADDER[Math.max(0, Math.min(LADDER.length - 1, rank))]);
    }

    /** Where an ingot stands on the ladder, or -1 when it is not the miner's. */
    public static int rank(@Nullable Item ore) {
        for (int i = 0; i < LADDER.length; i++) {
            if (ore != null && ore == ModItems.ingotFor(LADDER[i])) {
                return i;
            }
        }
        return -1;
    }

    /** The ore a piece of this kind and level beaten from {@code metal} needs with it, or null for none. */
    @Nullable
    public static Item required(String kind, int level, Item metal) {
        if (!(kind.equals("weapon") || kind.equals("armor") || kind.equals("shield")) || !plain(metal)) {
            return null;
        }
        int r = 0;
        for (int i = 0; i < FROM_LEVEL.length; i++) {
            if (level >= FROM_LEVEL[i]) {
                r = i;
            }
        }
        return ore(r);
    }

    /** A plain metal, that takes the miner's ore: iron, gold, copper, netherite (not chain, scrap or the miner's own). */
    public static boolean plain(Item metal) {
        return metal == Items.IRON_INGOT || metal == Items.GOLD_INGOT || metal == Items.COPPER_INGOT || metal == Items.NETHERITE_INGOT;
    }

    /** How many ore ingots go with this much metal. */
    public static int orePer(int metalCount) {
        return Math.max(1, (metalCount + BASE_PER_ORE - 1) / BASE_PER_ORE);
    }

    /** This ore or any better one, for the recipe's part. */
    public static Ingredient atLeast(Item ore) {
        List<Item> ok = new ArrayList<>();
        for (int i = Math.max(0, rank(ore)); i < LADDER.length; i++) {
            ok.add(ore(i));
        }
        return Ingredient.of(ok.toArray(new Item[0]));
    }

    /** An ingot's stars as the forge counts them: plain is ★★. */
    public static float starsOf(ItemStack stack) {
        int l = CropQuality.readFromStack(stack).level();
        return l == 0 ? 2f : l;
    }

    /** The stars of the metal of a blank: the ore weighs more than the plain metal it goes with. */
    public static float blend(float metalStars, float oreStars) {
        return 0.4f * metalStars + 0.6f * oreStars;
    }
}
