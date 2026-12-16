package com.example.mod_template.farmer;

import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import java.util.List;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * The farmer's rules of the harvest: "the machine brings quantity, the farmer brings quality".
 *
 * <ul>
 *   <li>Only a ripe crop gathered by a farmer's own hand gets a {@link CropQuality} grade, and the farmer earns
 *   experience for it (more for a better grade).</li>
 *   <li>Anyone else — other players, Create harvesters and deployers, trampling, water — gets a plain harvest.</li>
 *   <li>Every ripe harvest from tended farmland takes fertility from it: one step by hand, two by a machine.</li>
 * </ul>
 */
public final class FarmerRules {

    /**
     * Chance (in %) of one, two, three and four stars on each item of a farmer's harvest, by the soil: row 0 is
     * anything but tended farmland (ordinary farmland, a bush on grass, leaves), rows 1..4 tended farmland of fertility
     * 0..3. Whatever is left is a plain harvest.
     */
    static final int[][] STAR_CHANCES = {
        //★   ★★  ★★★ ★★★★
        {20,  6,  1,  0},   // ordinary soil
        {15,  3,  0,  0},   // tended, exhausted
        {25, 12,  4,  1},   // tended, good
        {25, 18,  8,  2},   // tended, rich
        {22, 22, 13,  5},   // tended, bountiful
    };

    /** Perk «Зоряний урожай»: chance (in %) per rank to add one more star. */
    static final int[] STAR_HARVEST_PERCENT = {0, 5, 10};
    /** Perk «Королівська грядка»: four-star chance on tended farmland multiplied by this, per rank. */
    static final int[] ROYAL_BED_FACTOR = {1, 2, 3};
    /** Perk «Мозолисті руки»: extra harvest experience in % per rank. */
    static final int[] CALLOUSED_HANDS_PERCENT = {0, 5, 10, 15, 20, 25};

    private FarmerRules() {
    }

    /** Whether this is a real player who joined the farmers' guild. */
    public static boolean isFarmer(ServerPlayer player) {
        return ProfessionXp.practises(player, Profession.FARMER);
    }

    /** Deployers and other block-breaking machines act through fake players; they never count as a farmer's hand. */
    public static boolean isFakePlayer(Entity entity) {
        if (entity instanceof net.fabricmc.fabric.api.entity.FakePlayer) {
            return true;
        }
        return entity.getClass().getName().contains("FakePlayer");
    }

    /**
     * Called with the drops of every broken block; grades and drains only for ripe crops that {@link CropCatalog}
     * recognises — any mod's crop, bush, fruit tree or fruit block, not only vanilla wheat.
     */
    public static List<ItemStack> onBlockDrops(List<ItemStack> drops, BlockState state, ServerLevel level, BlockPos pos,
                                               @Nullable Entity breaker) {
        CropCatalog.CropInfo crop = CropCatalog.identify(state);
        if (crop == null && isStem(state)) {
            BonemealMarks.take(level, pos); // a stem fed with bone meal: the mark goes with the stem
        }
        if (crop == null || PickHarvest.active()) {
            return drops; // during a right-click pick the dropped items are graded as they appear
        }
        boolean bonemealed = BonemealMarks.take(level, pos); // the plant is gone: its mark goes with it
        // a bush broken while it already shows produce (sweet berries one stage before full) is an early harvest
        boolean early = !CropCatalog.isRipe(state);
        if (early && !(crop.kind() == CropCatalog.Kind.BUSH && bearsProduce(drops, state))) {
            return drops;
        }
        if (crop.kind() == CropCatalog.Kind.FRUIT) {
            BlockPos stem = stemOf(level, pos);
            if (stem == null) {
                return drops; // a pumpkin carried in and placed by hand is not a harvest
            }
            bonemealed |= BonemealMarks.isMarked(level, stem); // fruit of a stem fed with bone meal
        }
        BlockPos soilPos = pos.below();
        BlockState soil = level.getBlockState(soilPos);
        boolean tended = soil.getBlock() instanceof TendedFarmlandBlock;
        int fertility = tended ? soil.getValue(TendedFarmlandBlock.FERTILITY) : -1;
        boolean byHand = breaker instanceof ServerPlayer player && !isFakePlayer(player);

        if (byHand && isFarmer((ServerPlayer) breaker)) {
            ServerPlayer farmer = (ServerPlayer) breaker;
            boolean known = knows(farmer, crop);
            StarOdds odds = oddsOf(farmer);
            // the produce is graded; when a crop gives nothing but its seed (coffee beans, grape vines), the seed is the harvest
            boolean onlySeeds = drops.stream().allMatch(st -> st.isEmpty() || isSeed(st));
            CropQuality best = null;
            for (ItemStack stack : drops) {
                if (!stack.isEmpty() && (onlySeeds || !isSeed(stack))) {
                    // a crop the farmer does not know yet always comes in plain
                    CropQuality grade = known ? roll(level.random, fertility, bonemealed, odds) : CropQuality.NONE;
                    CropQuality.writeToStack(stack, grade);
                    if (best == null || grade.ordinal() > best.ordinal()) {
                        best = grade;
                    }
                }
            }
            if (best != null) {
                payForHarvest(farmer, crop, best, known, bonemealed, early);
                drops = FarmerPerks.moreHarvest(farmer, level, pos, crop, drops);
            }
            drainAfterHarvest(level, pos, FarmerPerks.handDrain(farmer));
            return drops;
        }
        drainAfterHarvest(level, pos, byHand ? 1 : 2);
        return drops;
    }

    /**
     * Drops of an unripe bush that hold real produce: something other than seeds and the bush itself (a sweet berry
     * bush is planted with its own berries, so for it the berries count).
     */
    private static boolean bearsProduce(List<ItemStack> drops, BlockState state) {
        Item self = state.getBlock() instanceof net.minecraft.world.level.block.SweetBerryBushBlock
            ? net.minecraft.world.item.Items.AIR : state.getBlock().asItem();
        for (ItemStack stack : drops) {
            if (!stack.isEmpty() && !isSeed(stack) && stack.getItem() != self) {
                return true;
            }
        }
        return false;
    }

    /** Whether the farmer's level is high enough to grow this crop well (see {@link CropCatalog#knowledgeLevel}). */
    public static boolean knows(ServerPlayer farmer, CropCatalog.CropInfo crop) {
        int level = ProfessionService.get(farmer).level(Profession.FARMER);
        int open = com.example.mod_template.unlock.Unlocks.SERVER.cropLevel(crop.block());
        // a crop the farmer has opened (the level they may plant it from); the old ranks only while the table is empty
        return open >= 0 ? level >= open : level >= CropCatalog.knowledgeLevel(crop.tier());
    }

    /**
     * Pays the farmer for one ripe plant: rank × best quality, scaled by the harvest diary (tiredness of one crop,
     * diversity of the day) and by bone meal; or a crumb when the crop is above their knowledge.
     */
    public static void payForHarvest(ServerPlayer farmer, CropCatalog.CropInfo crop, CropQuality best, boolean known,
                                     boolean bonemealed, boolean early) {
        HarvestDiary diary = HarvestDiary.of(farmer);
        long day = HarvestDiary.gameDay(farmer.server);
        int tired = diary.record(day, crop.id().toString());
        if (known) {
            int diversity = HarvestDiary.diversityPercent(diary.cropsToday(day));
            int base = ProfessionXp.crop(crop.tier(), best.level());
            int calloused = CALLOUSED_HANDS_PERCENT[clamp(ProfessionService.get(farmer).get(Profession.FARMER)
                .rank("calloused_hands"), CALLOUSED_HANDS_PERCENT)];
            int xp = HarvestDiary.apply(base, tired, diversity, bonemealed) * (100 + calloused) / 100;
            ProfessionXp.award(farmer, Profession.FARMER, early ? Math.max(1, xp / 2) : xp);
        } else {
            ProfessionXp.award(farmer, Profession.FARMER, ProfessionXp.UNKNOWN_CROP_XP);
        }
    }

    /** A ripe harvest takes fertility from the tended farmland under the crop: one step by hand, two by a machine. */
    public static void drainAfterHarvest(ServerLevel level, BlockPos cropPos, int steps) {
        BlockPos soilPos = cropPos.below();
        BlockState soil = level.getBlockState(soilPos);
        if (!(soil.getBlock() instanceof TendedFarmlandBlock)) {
            return;
        }
        int fertility = soil.getValue(TendedFarmlandBlock.FERTILITY);
        if (fertility > 0 && steps > 0) {
            level.setBlock(soilPos, soil.setValue(TendedFarmlandBlock.FERTILITY, Math.max(0, fertility - steps)),
                Block.UPDATE_ALL);
        }
    }

    /** The ripe stem next to this fruit block that points at it (the fruit really grew here), or null. */
    @Nullable
    private static BlockPos stemOf(ServerLevel level, BlockPos pos) {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockState next = level.getBlockState(pos.relative(dir));
            if (next.getBlock() instanceof AttachedStemBlock && next.hasProperty(HorizontalDirectionalBlock.FACING)
                && next.getValue(HorizontalDirectionalBlock.FACING) == dir.getOpposite()) {
                return pos.relative(dir);
            }
        }
        return null;
    }

    /** A melon or pumpkin stem, growing or with its fruit. */
    public static boolean isStem(BlockState state) {
        return state.getBlock() instanceof net.minecraft.world.level.block.StemBlock || state.getBlock() instanceof AttachedStemBlock;
    }

    /** A farmer's odds of stars, from the perks they learned. */
    public record StarOdds(int upgradePercent, int fourStarFactor, boolean atLeastOne) {
        public static final StarOdds NONE = new StarOdds(0, 1, false);

        public StarOdds(int upgradePercent, int fourStarFactor) {
            this(upgradePercent, fourStarFactor, false);
        }
    }

    public static StarOdds oddsOf(ServerPlayer farmer) {
        PlayerProfessions.Entry e = ProfessionService.get(farmer).get(Profession.FARMER);
        int bless = com.example.mod_template.alchemy.ProfessionEffects.level(farmer,
            com.example.mod_template.alchemy.ProfessionEffects.HARVEST_BLESSING);
        int upgrade = STAR_HARVEST_PERCENT[clamp(e.rank("star_harvest"), STAR_HARVEST_PERCENT)] + 12 * bless;
        int fourFactor = ROYAL_BED_FACTOR[clamp(e.rank("royal_bed"), ROYAL_BED_FACTOR)] + (bless >= 2 ? 1 : 0);
        return new StarOdds(upgrade, fourFactor, e.rank("blessed_grain") > 0);
    }

    private static int clamp(int rank, int[] table) {
        return Math.max(0, Math.min(table.length - 1, rank));
    }

    /**
     * Rolls the stars of one harvested item: by the soil ({@link #STAR_CHANCES}), then the perks (a chance of one star
     * more; a bigger four-star chance on tended farmland). A plant ripened with bone meal gets three stars at most.
     */
    public static CropQuality roll(RandomSource random, int fertility, boolean bonemealed, StarOdds odds) {
        int row = Math.max(-1, Math.min(fertility, TendedFarmlandBlock.MAX_FERTILITY)) + 1;
        int[] chances = STAR_CHANCES[row];
        int four = row == 0 ? chances[3] : chances[3] * odds.fourStarFactor();
        int r = random.nextInt(100);
        CropQuality grade;
        if (r < four) {
            grade = CropQuality.FOUR_STARS;
        } else if ((r -= four) < chances[2]) {
            grade = CropQuality.THREE_STARS;
        } else if ((r -= chances[2]) < chances[1]) {
            grade = CropQuality.TWO_STARS;
        } else if ((r -= chances[1]) < chances[0]) {
            grade = CropQuality.ONE_STAR;
        } else {
            grade = CropQuality.NONE;
        }
        if (odds.atLeastOne() && grade == CropQuality.NONE) {
            grade = CropQuality.ONE_STAR;
        }
        if (odds.upgradePercent() > 0 && random.nextInt(100) < odds.upgradePercent()) {
            grade = grade.plusOne();
        }
        return bonemealed && grade == CropQuality.FOUR_STARS ? CropQuality.THREE_STARS : grade;
    }

    /** Seeds by tag or by name ({@code wheat_seeds}, {@code taiga_grape_seeds_red}, {@code seed_bag}…). */
    public static boolean isSeed(ItemStack stack) {
        if (stack.is(ConventionalItemTags.SEEDS)) {
            return true;
        }
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return SEED_NAME.matcher(path).find();
    }

    private static final java.util.regex.Pattern SEED_NAME = java.util.regex.Pattern.compile("(^|_)seeds?(_|$)");
}
