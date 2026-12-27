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

    // Exclusive probabilities out of 10,000, from wild soil to fully tended beds.
    private static final int[][] STAR_CHANCES = {
        {1800, 400,  65,  2},
        {1400, 250,   0,  0},
        {2200, 650,  80,  0},
        {2600, 950, 150,  0},
        {3000, 1300, 250, 10}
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
        if (PickHarvest.active()) return drops;
        if (crop == null && (isStem(state) || CropCatalog.isNursery(state))) {
            SeedSelection.clear(level, pos);
            BonemealMarks.take(level, pos); // a stem fed with bone meal: the mark goes with the stem
        }
        if (crop == null) return drops;
        try {
            return harvest(drops, state, level, pos, breaker, crop);
        } finally {
            if (!level.getBlockState(pos).is(state.getBlock())) SeedSelection.clear(level, pos);
        }
    }

    private static List<ItemStack> harvest(List<ItemStack> drops, BlockState state, ServerLevel level, BlockPos pos,
                                           @Nullable Entity breaker, CropCatalog.CropInfo crop) {
        BlockPos root = CropCatalog.plantRoot(level, pos, state);
        boolean bonemealed = BonemealMarks.take(level, pos);
        if (!pos.equals(root)) bonemealed |= BonemealMarks.take(level, root); // the plant is gone: its mark goes with it
        // a bush broken while it already shows produce (sweet berries one stage before full) is an early harvest
        boolean early = !CropCatalog.isRipe(state);
        if (early && !(crop.kind() == CropCatalog.Kind.BUSH && bearsProduce(drops, state))) {
            if (breaker instanceof ServerPlayer farmer && !isFakePlayer(farmer)) {
                SeedHarvest interrupted = SeedHarvest.start(farmer, root, 0, true, SeedSelection.quality(level, root));
                if (interrupted != null) return interrupted.interrupted(drops);
            }
            return drops;
        }
        if (crop.kind() == CropCatalog.Kind.FRUIT) {
            BlockPos stem = stemOf(level, pos);
            if (stem == null) {
                return drops; // a pumpkin carried in and placed by hand is not a harvest
            }
            root = stem;
            bonemealed |= BonemealMarks.isMarked(level, stem); // fruit of a stem fed with bone meal
        }
        BlockPos soilPos = root.below();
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
            int seedQuality = SeedSelection.quality(level, root);
            CropQuality harvestGrade = known ? roll(level.random, fertility, bonemealed || early, odds, seedQuality) : CropQuality.NONE;
            if (known && !early && harvestGrade == CropQuality.NONE) {
                harvestGrade = CropQuality.ONE_STAR;
            }
            CropQuality best = null;
            for (ItemStack stack : drops) {
                if (!stack.isEmpty() && !isNonProduceDrop(stack) && !hasHerbQuality(stack) && (onlySeeds || !isSeed(stack))) {
                    // a crop the farmer does not know yet always comes in plain
                    CropQuality grade = harvestGrade;
                    if (known) grade = SeedSelection.harvest(level, root, stack, grade, bonemealed, early);
                    CropQuality.writeToStack(stack, grade);
                    if (best == null || grade.ordinal() > best.ordinal()) {
                        best = grade;
                    }
                }
            }
            if (best != null) {
                payForHarvest(farmer, crop, best, known, bonemealed, early);
                if (known && !early) drops = FarmerPerks.moreHarvest(farmer, level, root, crop, drops);
                if (known && seedQuality > 0) {
                    for (ItemStack drop : drops) SeedSelection.inherit(level, root, drop);
                }
            }
            SeedHarvest breeding = SeedHarvest.start(farmer,root,fertility,bonemealed || early,seedQuality);
            if (breeding != null) drops = early ? breeding.interrupted(drops) : breeding.broken(drops);
            int cost = FarmerPerks.handDrain(farmer);
            drainAfterHarvest(level, root, breeding == null ? cost : breeding.drain(cost));
            return drops;
        }
        if (byHand && !early) {
            SeedHarvest guest = SeedHarvest.start((ServerPlayer) breaker,root,fertility,bonemealed,0);
            if (guest != null) drops = guest.broken(drops);
        }
        drainAfterHarvest(level, root, byHand ? 1 : 2);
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
        com.example.mod_template.profession.Deed.HARVESTED.done(farmer);
        if (known) {
            int diversity = HarvestDiary.diversityPercent(diary.cropsToday(day));
            int base = ProfessionXp.crop(crop.tier(), best.level());
            int calloused = CALLOUSED_HANDS_PERCENT[clamp(ProfessionService.get(farmer).get(Profession.FARMER)
                .rank("calloused_hands"), CALLOUSED_HANDS_PERCENT)];
            int xp = withPercent(HarvestDiary.apply(base, tired, diversity, bonemealed), calloused, farmer.getRandom().nextInt(100));
            ProfessionXp.award(farmer, Profession.FARMER, early ? Math.max(1, xp / 2) : xp);
        } else {
            ProfessionXp.award(farmer, Profession.FARMER, ProfessionXp.UNKNOWN_CROP_XP);
        }
    }

    /** {@code value} plus {@code percent}; what is left of the whole point comes as its chance ({@code roll} 0..99), so it is never lost. */
    public static int withPercent(int value, int percent, int roll) {
        int hundredths = value * (100 + percent);
        return hundredths / 100 + (roll < hundredths % 100 ? 1 : 0);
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
    public static BlockPos stemOf(net.minecraft.world.level.Level level, BlockPos pos) {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            if (!level.hasChunkAt(pos.relative(dir))) continue;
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

    /** Non-field crops can grow on natural substrates without requiring farmland. */
    public static int materialCap(int fertility, boolean bonemealed, int seedQuality) {
        int soilCap = fertility < 0 || fertility >= 3 ? 4 : fertility == 0 ? 2 : 3;
        return Math.min(Math.max(2, seedQuality), Math.min(soilCap, bonemealed ? 3 : 4));
    }

    public static CropQuality roll(RandomSource random, int fertility, boolean bonemealed, StarOdds odds) {
        return roll(random, fertility, bonemealed, odds, 0);
    }

    public static CropQuality roll(RandomSource random, int fertility, boolean bonemealed, StarOdds odds, int seedQuality) {
        int[] chances = STAR_CHANCES[Math.max(-1, Math.min(3, fertility)) + 1];
        int cap = materialCap(fertility, bonemealed, seedQuality);
        int four = cap >= 4 ? chances[3] * Math.clamp(odds.fourStarFactor(), 1, 4) : 0;
        int three = cap >= 3 ? chances[2] * (100 + Math.clamp(odds.upgradePercent(), 0, 40)) / 100 : 0;
        int r = random.nextInt(10_000);
        if (r < four) return CropQuality.FOUR_STARS;
        if ((r -= four) < three) return CropQuality.THREE_STARS;
        int grade = (r -= three) < chances[1] ? 2 : r < chances[1] + chances[0] ? 1 : 0;
        if (odds.atLeastOne()) {
            grade = Math.max(1, grade);
            if (grade == 1 && random.nextInt(100) < 15) grade = 2;
        }
        // Upgrades improve staple produce without bypassing the rare yield budget.
        if (grade < 2 && odds.upgradePercent() > 0 && random.nextInt(100) < odds.upgradePercent()) grade++;
        return CropQuality.byLevel(grade);
    }

    /** Decorative leaf blocks, saplings, and sticks are never graded as farm produce. */
    public static boolean isNonProduceDrop(ItemStack stack) {
        if (stack.is(net.minecraft.world.item.Items.STICK)) {
            return true;
        }
        if (stack.getItem() instanceof net.minecraft.world.item.BlockItem bi) {
            Block b = bi.getBlock();
            return b instanceof net.minecraft.world.level.block.LeavesBlock
                || b instanceof net.minecraft.world.level.block.SaplingBlock;
        }
        return false;
    }

    /** Never write CropQuality onto an item that already carries Gatherer HerbQuality. */
    public static boolean hasHerbQuality(ItemStack stack) {
        var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().contains(com.example.mod_template.herb.HerbQuality.NBT_KEY);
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
