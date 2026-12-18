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
 * together in the fire. Each blacksmith tier strictly requires its own ore tier:
 * <ul>
 *   <li>0–19 (T2): {@code sunbrass_ingot}</li>
 *   <li>20–39 (T3): {@code glacite_ingot}</li>
 *   <li>40–59 (T4): {@code verdantite_ingot}</li>
 *   <li>60–79 (T5 mid): {@code astralite_ingot}</li>
 *   <li>80–100 (T5 top): {@code draconite_ingot}</li>
 * </ul>
 * A piece beaten directly from a miner's metal itself needs no separate alloy ingot.
 */
public final class Alloys {

    /** How much plain metal one ore ingot goes with. */
    public static final int BASE_PER_ORE = 4;
    /** The ladder of ores, strictly 1-to-1 with each 20-level blacksmith tier band. */
    private static final RpgOreTier[] LADDER = {RpgOreTier.SUNBRASS, RpgOreTier.GLACITE, RpgOreTier.VERDANTITE,
        RpgOreTier.ASTRALITE, RpgOreTier.DRACONITE};
    private static final int[] FROM_LEVEL = {0, 20, 40, 60, 80};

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

    /** Strictly this tier's ore ingot (never "1 of 3" higher metals) for the recipe's alloy part. */
    public static Ingredient exact(Item ore) {
        return Ingredient.of(ore);
    }

    /**
     * An ingot's or ore's stars as the forge counts them (1..4):
     * reads {@link CropQuality} (★..★★★★) first, then the miner's {@link com.example.mod_template.mining.OreQuality}
     * ({@code FRACTURED}=1★, {@code STANDARD}=2★, {@code SELECT}=3★, {@code PURE}=4★); unstarred/plain metal is ★ (1.0)
     * so plain unstarred materials never jump straight to ★★ without Master Blacksmith skill.
     */
    public static float starsOf(ItemStack stack) {
        int l = CropQuality.readFromStack(stack).level();
        if (l > 0) {
            return l;
        }
        if (com.example.mod_template.mining.OreQuality.has(stack)) {
            return com.example.mod_template.mining.OreQuality.read(stack).level() + 1;
        }
        return 1f;
    }

    /** True if the stack carries explicit quality metadata from farming/crafting or mining. */
    public static boolean isExplicitlyGraded(ItemStack stack) {
        return CropQuality.isGraded(stack) || com.example.mod_template.mining.OreQuality.has(stack);
    }

    /** The stars of the metal of a blank: the ore weighs more than the plain metal it goes with. */
    public static float blend(float metalStars, float oreStars) {
        return 0.4f * metalStars + 0.6f * oreStars;
    }
}
