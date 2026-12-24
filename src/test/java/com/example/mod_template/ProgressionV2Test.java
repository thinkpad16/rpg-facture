package com.example.mod_template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.alchemy.ExchangeOffer;
import com.example.mod_template.alchemy.MortarBlockEntity;
import com.example.mod_template.farmer.FarmerRules;
import com.example.mod_template.farmer.HarvestDiary;
import com.example.mod_template.farmer.SeedGenome;
import com.example.mod_template.profession.OwedXp;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionPerk;
import com.example.mod_template.profession.ProfessionTree;
import com.example.mod_template.profession.ProfessionTrees;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.smith.SmithPerks;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** Rules checked for the second progression audit (docs/PROGRESSION_AUDIT_PROMPT_V2_UK.md): what a player may lose, buy and get. */
final class ProgressionV2Test {

    private static PlayerProfessions at(Profession profession, int level) {
        PlayerProfessions data = new PlayerProfessions();
        assertTrue(data.choose(profession));
        data.setLevel(profession, level);
        return data;
    }

    // ------------------------------------------------------------------ respec and forgetting

    @Test
    void respecCostsTheLevelAndKeepsThePartialProgress() {
        PlayerProfessions.RespecQuote q = PlayerProfessions.respecQuote(50, 20_000);
        assertEquals(49, q.newLevel());
        assertEquals(PlayerProfessions.xpNeededFor(49), q.lostXp(), "the level alone");
        assertEquals(20_000L, q.newXp());
        // more progress than the level below holds: the level still drops
        PlayerProfessions.RespecQuote full = PlayerProfessions.respecQuote(50, PlayerProfessions.xpNeededFor(50) - 1);
        assertEquals(PlayerProfessions.xpNeededFor(49) - 1, full.newXp());

        PlayerProfessions data = at(Profession.MINER, 50);
        data.addXp(Profession.MINER, 20_000);
        assertNull(data.learnAll(Profession.MINER, List.of("miners_sense")));
        long before = PlayerProfessions.cumulativeXp(50, 20_000);
        assertTrue(data.respecTalents(Profession.MINER));
        PlayerProfessions.Entry e = data.get(Profession.MINER);
        assertEquals(49, e.level());
        assertEquals(20_000L, e.xp());
        assertEquals(before - q.lostXp(), PlayerProfessions.cumulativeXp(e.level(), e.xp()), "exactly the quoted loss, no more");
        assertEquals(q.points(), data.free(Profession.MINER), "every point of the new level is free");
    }

    @Test
    void respecIsRefusedWithoutLossWhenThereIsNothingToTakeBack() {
        PlayerProfessions first = at(Profession.COOK, 1);
        assertFalse(first.respecTalents(Profession.COOK), "level 1 has no level to pay with");
        PlayerProfessions bare = at(Profession.COOK, 30);
        assertFalse(bare.respecTalents(Profession.COOK));
        assertEquals(30, bare.level(Profession.COOK));
        assertFalse(new PlayerProfessions().respecTalents(Profession.COOK), "not chosen");
    }

    @Test
    void anOathAloneCanBeTakenBack() {
        for (Profession profession : Profession.values()) {
            PlayerProfessions data = at(profession, 20);
            String oath = ProfessionTrees.get(profession).perks().stream().filter(ProfessionPerk::classChoice)
                .findFirst().orElseThrow().id();
            assertNull(data.learnAll(profession, List.of(oath)), oath);
            assertTrue(data.canRespec(profession), oath);
            assertTrue(data.respecTalents(profession), oath);
            assertEquals(0, data.get(profession).rank(oath));
            assertTrue(data.isChosen(profession));
            assertFalse(data.respecTalents(profession), "a repeated packet takes nothing");
            assertEquals(19, data.level(profession));
        }
    }

    @Test
    void forgettingAtEveryEdgeKeepsThreeQuartersAndTheOtherProfession() {
        int[][] kept = {{1, 0}, {2, 1}, {3, 2}, {20, 15}, {50, 37}, {99, 74}, {100, 75}};
        for (int[] c : kept) {
            PlayerProfessions data = at(Profession.FARMER, c[0]);
            assertTrue(data.choose(Profession.JEWELER));
            data.setLevel(Profession.JEWELER, 33);
            assertNull(data.learnAll(Profession.JEWELER, List.of("steady_loupe")));
            assertEquals(c[1], PlayerProfessions.keptAfterForget(c[0]), "kept from " + c[0]);
            assertTrue(data.forget(Profession.FARMER));
            assertFalse(data.forget(Profession.FARMER), "a repeated packet takes nothing");
            assertEquals(33, data.level(Profession.JEWELER));
            assertEquals(1, data.get(Profession.JEWELER).rank("steady_loupe"));
            assertTrue(data.choose(Profession.FARMER));
            assertEquals(Math.max(1, c[1]), data.level(Profession.FARMER), "returned to from " + c[0]);
        }
        assertEquals(2_288_800L, PlayerProfessions.cumulativeXp(100, 0) - PlayerProfessions.cumulativeXp(75, 0));
    }

    // ------------------------------------------------------------------ talents

    /** The prerequisites (the first way), the ranks before it and this rank, in buying order. */
    private static List<String> purchase(ProfessionTree tree, ProfessionPerk perk, int ranks) {
        List<String> order = new ArrayList<>();
        if (!perk.requiresAny().isEmpty()) {
            order.addAll(purchase(tree, PlayerProfessions.findPerk(tree, perk.requiresAny().get(0)), 1));
        }
        order.addAll(Collections.nCopies(ranks, perk.id()));
        return order;
    }

    @Test
    void everyRankOfEveryTalentOpensExactlyAtItsLevel() {
        int ranks = 0;
        for (Profession profession : Profession.values()) {
            ProfessionTree tree = ProfessionTrees.get(profession);
            for (ProfessionPerk perk : tree.perks()) {
                for (int r = 0; r < perk.maxRank(); r++) {
                    int opens = Math.max(perk.levelForRank(r), tree.opensAt(perk));
                    assertEquals(perk.levelForRank(r), opens, perk.id());
                    List<String> order = purchase(tree, perk, r + 1);
                    String what = profession.id() + "." + perk.id() + " rank " + (r + 1) + " at " + opens;
                    if (opens > 1) {
                        PlayerProfessions early = at(profession, opens - 1);
                        assertNotNull(early.learnAll(profession, order), what + ": bought a level early");
                        assertEquals(0, early.used(profession), what + ": a refused purchase spends nothing");
                    }
                    PlayerProfessions data = at(profession, opens);
                    assertNull(data.learnAll(profession, order), what);
                    assertEquals(r + 1, data.get(profession).rank(perk.id()), what);
                    assertFalse(data.invalidTalents(profession), what + ": reset on the next join");
                    if (r + 1 == perk.maxRank()) {
                        data.setLevel(profession, Profession.MAX_LEVEL);
                        assertNotNull(data.learnAll(profession, List.of(perk.id())), what + ": past the last rank");
                    }
                    ranks++;
                }
            }
        }
        assertTrue(ranks > 181, "ranks checked: " + ranks);
    }

    @Test
    void talentsThatOnlyImproveOthersCannotBeBoughtAlone() {
        record Dependent(Profession profession, String perk) {
        }
        List<Dependent> dependents = List.of(
            new Dependent(Profession.ALCHEMIST, "balance_of_elements"), new Dependent(Profession.ALCHEMIST, "fools_gold"),
            new Dependent(Profession.ALCHEMIST, "aether_crucible"), new Dependent(Profession.ALCHEMIST, "great_transmuter"),
            new Dependent(Profession.ALCHEMIST, "ore_to_metal"), new Dependent(Profession.ALCHEMIST, "metal_to_gem"),
            new Dependent(Profession.ALCHEMIST, "solvent"), new Dependent(Profession.ALCHEMIST, "equivalent_exchange"),
            new Dependent(Profession.ALCHEMIST, "elixir_of_eternity"),
            new Dependent(Profession.MINER, "dowsing_rod"), new Dependent(Profession.JEWELER, "royal_regalia"));
        for (Dependent d : dependents) {
            ProfessionTree tree = ProfessionTrees.get(d.profession());
            ProfessionPerk perk = PlayerProfessions.findPerk(tree, d.perk());
            assertNotNull(perk, d.perk());
            String why = at(d.profession(), 100).learnAll(d.profession(), List.of(d.perk()));
            assertTrue(why != null && why.contains("requires"), d.perk() + ": " + why);
            for (String way : perk.requiresAny()) {
                ProfessionPerk first = PlayerProfessions.findPerk(tree, way);
                List<String> order = new ArrayList<>(purchase(tree, first, 1));
                order.add(d.perk());
                assertNull(at(d.profession(), 100).learnAll(d.profession(), order), d.perk() + " by way of " + way);
            }
        }
    }

    @Test
    void anOldTalentWithoutItsPrerequisiteIsReturnedInFullAndExplained() {
        PlayerProfessions data = at(Profession.MINER, 60);
        assertTrue(data.choose(Profession.COOK));
        data.setLevel(Profession.COOK, 40);
        assertNull(data.learnAll(Profession.COOK, List.of("fine_taste")));
        data.forceRank(Profession.MINER, "dowsing_rod", 1);
        var resets = data.resetInvalid();
        assertEquals(1, resets.size());
        assertEquals(Profession.MINER, resets.get(0).profession());
        assertEquals(PlayerProfessions.TalentFault.REQUIRES, resets.get(0).fault());
        assertEquals("dowsing_rod", resets.get(0).perkId());
        assertEquals(60, data.level(Profession.MINER), "the repair is not a respec and costs no level");
        assertEquals(data.earned(Profession.MINER), data.free(Profession.MINER));
        assertEquals(1, data.get(Profession.COOK).rank("fine_taste"), "the other profession is untouched");
        assertTrue(data.resetInvalid().isEmpty(), "and it happens once");
    }

    // ------------------------------------------------------------------ the exchange at the circle

    @Test
    void anExchangeIsConfirmedOnlyAsItWasShown() {
        ExchangeOffer offer = new ExchangeOffer(250, 7, 1000, 1000);
        assertEquals(1000, offer.price());
        assertEquals(ExchangeOffer.Click.SHOW, ExchangeOffer.click(null, 1000, 7, 250));
        assertEquals(ExchangeOffer.Click.HELD, ExchangeOffer.click(offer, 1004, 7, 250), "a held button");
        assertEquals(ExchangeOffer.Click.HELD, ExchangeOffer.click(offer.clicked(1040), 1044, 7, 250), "still held");
        assertEquals(ExchangeOffer.Click.CONFIRM, ExchangeOffer.click(offer, 1020, 7, 250));
        assertEquals(ExchangeOffer.Click.CONFIRM, ExchangeOffer.click(offer, 1020, 7, 900), "more points: the agreed price stands");
        assertEquals(ExchangeOffer.Click.SHOW, ExchangeOffer.click(offer, 1020, 7, 249), "fewer points: a new forecast");
        assertEquals(ExchangeOffer.Click.SHOW, ExchangeOffer.click(offer, 1020, 8, 250), "a new day");
        assertEquals(ExchangeOffer.Click.SHOW, ExchangeOffer.click(offer, 1101, 7, 250), "too late");
    }

    @Test
    void anExchangeNeverTakesMoreThanItGives() {
        assertEquals(10, ExchangeOffer.gain(4000, 1000, 10), "ten experience short of level 100 costs forty points, not 4000");
        assertEquals(0, ExchangeOffer.gain(3, 1000, 5000));
        assertEquals(1, ExchangeOffer.gain(7, 1000, 5000));
        assertEquals(0, ExchangeOffer.gain(4000, 0, 5000));
        assertEquals(0, ExchangeOffer.gain(4000, 1000, 0));
        PlayerProfessions data = at(Profession.ALCHEMIST, 99);
        data.addXp(Profession.ALCHEMIST, data.get(Profession.ALCHEMIST).xpNeeded() - 10);
        data.addXp(Profession.ALCHEMIST, 10);
        assertEquals(100, data.level(Profession.ALCHEMIST));
    }

    // ------------------------------------------------------------------ rewards

    /** Works to level 100 when each is done with the best recipe open: the pace the owner chose. */
    private static double worksTo100(java.util.function.IntToDoubleFunction xpAt) {
        double n = 0;
        for (int l = 1; l < 100; l++) {
            n += PlayerProfessions.xpNeededFor(l) / xpAt.applyAsDouble(l);
        }
        return n;
    }

    @Test
    void theAlchemistNeedsAboutSixThousandBrews() {
        double brews = worksTo100(l -> com.example.mod_template.alchemy.Alchemy.brewXp(Math.min(90, l / 5 * 5), 2));
        assertTrue(brews > 5_400 && brews < 6_600, "brews to 100: " + brews);
    }

    @Test
    void theJewelerNeedsAboutTwentyEightHundredPieces() {
        double pieces = worksTo100(l -> com.example.mod_template.jeweler.JewelerWork.pieceXp(Math.min(90, l / 5 * 5), 2)
            + com.example.mod_template.jeweler.JewelerWork.cutXp(Math.min(90, l / 5 * 5), 2, false)); // each with the one stone cut for it
        assertTrue(pieces > 2_500 && pieces < 3_100, "pieces to 100: " + pieces);
    }

    @Test
    void grindingPaysTheSameHoweverTheHerbsAreSplit() {
        for (float xp : new float[]{2f, 3.5f, 8f, 16f}) for (int grade = 0; grade <= 3; grade++) {
            for (int plants : new int[]{1, 2, 3, 5, 8, 64}) {
                double whole = 0;
                double single = 0;
                for (int i = 0; i < 1000; i++) {
                    float roll = (i + 0.5f) / 1000;
                    whole += MortarBlockEntity.grindXp(plants, xp, grade, roll);
                    single += plants * MortarBlockEntity.grindXp(1, xp, grade, roll);
                }
                assertEquals(whole / 1000, single / 1000, 0.05, plants + " plants, grade " + grade);
            }
        }
    }

    @Test
    void anEternalVeinFadesAsMuchLaterAsItOpens() {
        assertEquals(1f, ProfessionXp.miningTaper(40, 10));
        assertEquals(0.98f, ProfessionXp.miningTaper(41, 10), 1e-6);
        assertEquals(1f, ProfessionXp.miningTaper(45, 15));
        assertEquals(0.98f, ProfessionXp.miningTaper(46, 15), 1e-6);
        assertEquals(0.35f, ProfessionXp.miningTaper(100, 1), 1e-6);
    }

    @Test
    void aSmallPercentIsNotRoundedAway() {
        int sum = 0;
        for (int roll = 0; roll < 100; roll++) {
            sum += FarmerRules.withPercent(18, 5, roll);
        }
        assertEquals(1890, sum, "18 × 1.05 on average");
        assertEquals(18, FarmerRules.withPercent(18, 0, 0));
    }

    @Test
    void theDiaryCountsWorkNotOnceADayTalents() {
        HarvestDiary diary = new HarvestDiary();
        diary.record(3, "minecraft:wheat");
        diary.record(3, HarvestDiary.ONCE + "cook:masterpiece");
        assertEquals(1, diary.cropsToday(3));
        assertEquals(1, diary.harvestsToday(3, HarvestDiary.ONCE + "cook:masterpiece"));
        assertEquals(0, diary.harvestsToday(4, HarvestDiary.ONCE + "cook:masterpiece"), "a new day");

        // the 32nd and the 33rd, the 64th and the 65th, the 160th and the 161st of one kind
        assertEquals(100, HarvestDiary.tiredPercent(31));
        assertEquals(90, HarvestDiary.tiredPercent(32));
        assertEquals(90, HarvestDiary.tiredPercent(63));
        assertEquals(80, HarvestDiary.tiredPercent(64));
        assertEquals(60, HarvestDiary.tiredPercent(159));
        assertEquals(50, HarvestDiary.tiredPercent(160));
        assertEquals(50, HarvestDiary.tiredPercent(10_000));
        assertEquals(100, HarvestDiary.diversityPercent(11));
        assertEquals(100, HarvestDiary.diversityPercent(12));
    }

    @Test
    void owedExperienceIsPaidOnceAndSurvivesARestart() {
        UUID owner = new UUID(1, 2);
        OwedXp owed = new OwedXp();
        owed.owe(owner, Profession.GATHERER, 6);
        owed.owe(owner, Profession.GATHERER, 4);
        owed.owe(new UUID(3, 4), Profession.GATHERER, 2);
        OwedXp loaded = OwedXp.load(owed.save(new CompoundTag(), null), null);
        assertEquals(Map.of("gatherer", 10), loaded.take(owner));
        assertTrue(loaded.take(owner).isEmpty(), "asked again it is empty");
        assertEquals(Map.of("gatherer", 2), loaded.take(new UUID(3, 4)));
    }

    @Test
    void qualitySeedsNeedTheUsualGenerationsAndMore() {
        assertEquals(1, SeedGenome.required(1, 1));
        assertEquals(3, SeedGenome.required(1, 1) + 2);
    }

    @Test
    void armourSmithTalentsAddUp() {
        assertEquals(1f, SmithPerks.scorchFactor(0, 0));
        assertEquals(0.90f, SmithPerks.scorchFactor(0, 1), 1e-6);
        assertEquals(0.85f, SmithPerks.scorchFactor(1, 0), 1e-6);
        assertEquals(0.60f, SmithPerks.scorchFactor(2, 1), 1e-6);
        assertEquals(15, SmithPerks.savedIngotPercent(1));
        assertEquals(30, SmithPerks.savedIngotPercent(2));
        assertEquals(0.30f, SmithPerks.fieldRepairShare(0));
        assertEquals(0.375f, SmithPerks.fieldRepairShare(1));
    }
}
