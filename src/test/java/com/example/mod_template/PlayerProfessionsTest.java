package com.example.mod_template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.cook.CookRules;
import com.example.mod_template.farmer.CropCatalog;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.profession.PerkSide;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionPerk;
import com.example.mod_template.profession.ProfessionTree;
import com.example.mod_template.profession.ProfessionTrees;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.profession.TalentRules;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlayerProfessionsTest {

    @Test
    void tinyTasksReceiveProportionalXpBonuses() {
        long total = 0;
        for (int roll = 0; roll < 10_000; roll++) {
            total += ProfessionXp.boostedXp(1, 10, 20, roll);
        }
        assertEquals(13_200L, total);
        assertEquals(132L, ProfessionXp.boostedXp(100, 10, 20, 9999));
        assertEquals(115L, ProfessionXp.boostedXp(100, 0, 15, 0));
        assertEquals(0, ProfessionXp.gathering(3, 0, 0));
        assertEquals(0, ProfessionXp.mining(4, -1, 0));
    }

    @Test
    void cookingPerksCannotChainIntoPremiumGrades() {
        assertEquals(CropQuality.NONE, CookRules.perkQuality(CropQuality.NONE));
        assertEquals(CropQuality.TWO_STARS, CookRules.perkQuality(CropQuality.ONE_STAR));
        assertEquals(CropQuality.TWO_STARS, CookRules.perkQuality(CropQuality.TWO_STARS));
        assertEquals(CropQuality.THREE_STARS, CookRules.perkQuality(CropQuality.THREE_STARS));
        assertEquals(CropQuality.FOUR_STARS, CookRules.perkQuality(CropQuality.FOUR_STARS));
    }

    @Test
    void forgettingCostsAQuarterOfTheLevelAndKeepsTheRest() {
        PlayerProfessions data = new PlayerProfessions();
        assertTrue(data.choose(Profession.ALCHEMIST));
        data.setLevel(Profession.ALCHEMIST, 41);
        assertTrue(data.forget(Profession.ALCHEMIST));
        assertFalse(data.isChosen(Profession.ALCHEMIST));
        assertEquals(0, data.level(Profession.ALCHEMIST), "a forgotten profession gives no level and no talent points");
        assertEquals(30, data.get(Profession.ALCHEMIST).kept(), "41 → 30 (25 % lost, rounded down)");
        JsonElement saved = PlayerProfessions.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow();
        PlayerProfessions loaded = PlayerProfessions.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        assertEquals(30, loaded.get(Profession.ALCHEMIST).kept(), "the kept level survives saving");
        assertTrue(loaded.choose(Profession.ALCHEMIST));
        assertEquals(30, loaded.level(Profession.ALCHEMIST), "taking it up again starts from the kept level");
        assertEquals(0, loaded.get(Profession.ALCHEMIST).kept());
        assertFalse(data.forget(Profession.MINER), "a profession not taken cannot be forgotten");
    }

    @Test
    void atMostTwoProfessions() {
        PlayerProfessions data = new PlayerProfessions();
        assertTrue(data.choose(Profession.GATHERER));
        assertTrue(data.choose(Profession.MINER));
        assertFalse(data.choose(Profession.FARMER), "third profession must be refused");
        assertEquals(1, data.level(Profession.MINER));
        assertTrue(data.abandon(Profession.MINER));
        assertEquals(0, data.level(Profession.MINER));
        assertTrue(data.choose(Profession.FARMER), "a dropped profession frees its slot");
    }

    @Test
    void experienceRaisesLevels() {
        PlayerProfessions data = new PlayerProfessions();
        assertEquals(0, data.addXp(Profession.COOK, 10_000), "no experience for a profession not taken");
        data.choose(Profession.COOK);
        long need = PlayerProfessions.xpNeededFor(1) + PlayerProfessions.xpNeededFor(2);
        assertEquals(2, data.addXp(Profession.COOK, need + 5));
        assertEquals(3, data.level(Profession.COOK));
        assertEquals(5, data.get(Profession.COOK).xp());
        data.addXp(Profession.COOK, Long.MAX_VALUE / 4);
        assertEquals(Profession.MAX_LEVEL, data.level(Profession.COOK));
    }

    @Test
    void learningIsCheckedAndAllOrNothing() {
        ProfessionTree tree = ProfessionTrees.get(Profession.MINER);
        ProfessionPerk first = tree.perks().stream()
            .filter(p -> !p.classChoice())
            .min(Comparator.comparingInt(ProfessionPerk::unlockLevel))
            .orElseThrow();
        ProfessionPerk late = tree.perks().stream()
            .max(Comparator.comparingInt(ProfessionPerk::unlockLevel))
            .orElseThrow();

        PlayerProfessions data = new PlayerProfessions();
        assertNotNull(data.learnAll(Profession.MINER, List.of(first.id())), "profession not taken");
        data.choose(Profession.MINER);
        data.setLevel(Profession.MINER, Math.max(first.unlockLevel(), 10));

        assertNotNull(data.learnAll(Profession.MINER, List.of(first.id(), late.id())), "capstone is above the level");
        assertEquals(0, data.get(Profession.MINER).rank(first.id()), "a refused plan learns nothing");

        assertNull(data.learnAll(Profession.MINER, List.of(first.id())));
        assertEquals(1, data.get(Profession.MINER).rank(first.id()));
        int spent = data.used(Profession.MINER);
        assertEquals(TalentRules.cost(first, null), spent);

        assertNotNull(data.learnAll(Profession.MINER, List.of("no_such_perk")));
    }

    @Test
    void loweringTheLevelReturnsThePoints() {
        ProfessionTree tree = ProfessionTrees.get(Profession.FARMER);
        ProfessionPerk first = tree.perks().stream()
            .filter(p -> !p.classChoice())
            .min(Comparator.comparingInt(ProfessionPerk::unlockLevel))
            .orElseThrow();
        PlayerProfessions data = new PlayerProfessions();
        data.choose(Profession.FARMER);
        data.setLevel(Profession.FARMER, 30);
        assertNull(data.learnAll(Profession.FARMER, List.of(first.id())));
        data.setLevel(Profession.FARMER, 5);
        assertEquals(0, data.get(Profession.FARMER).rank(first.id()));
        assertEquals(0, data.used(Profession.FARMER));
    }

    @Test
    void survivesSaving() {
        PlayerProfessions data = new PlayerProfessions();
        data.choose(Profession.BLACKSMITH);
        data.setLevel(Profession.BLACKSMITH, 40);
        data.addXp(Profession.BLACKSMITH, 17);
        ProfessionTree tree = ProfessionTrees.get(Profession.BLACKSMITH);
        ProfessionPerk first = tree.perks().stream()
            .filter(p -> !p.classChoice())
            .min(Comparator.comparingInt(ProfessionPerk::unlockLevel))
            .orElseThrow();
        assertNull(data.learnAll(Profession.BLACKSMITH, List.of(first.id())));

        JsonElement json = PlayerProfessions.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow();
        PlayerProfessions back = PlayerProfessions.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertTrue(back.isChosen(Profession.BLACKSMITH));
        assertEquals(40, back.level(Profession.BLACKSMITH));
        assertEquals(17, back.get(Profession.BLACKSMITH).xp());
        assertEquals(1, back.get(Profession.BLACKSMITH).rank(first.id()));
        assertEquals(data.free(Profession.BLACKSMITH), back.free(Profession.BLACKSMITH));
        assertEquals(data.used(Profession.BLACKSMITH), back.used(Profession.BLACKSMITH));
        assertFalse(back.isChosen(Profession.GATHERER));
    }

    @Test
    void rewardsGrowWithTierSizeAndSkill() {
        assertTrue(ProfessionXp.gathering(3, 1, 2) > ProfessionXp.gathering(0, 1, 2), "rarer plants pay more");
        assertTrue(ProfessionXp.gathering(0, 1, 0) > ProfessionXp.gathering(0, 1, 3), "a clean run pays more");
        assertEquals(ProfessionXp.mining(4, 8, 1), ProfessionXp.mining(4, 50, 1), "huge veins are capped");
        assertTrue(ProfessionXp.mining(1, 4, 1) > ProfessionXp.mining(1, 1, 1));
        assertEquals(12, ProfessionXp.crop(1, 0), "field crop, plain harvest");
        assertEquals(18, ProfessionXp.crop(1, 1), "field crop, one star");
        assertEquals(288, ProfessionXp.crop(4, 4), "rare crop, four stars");
        assertEquals(84, ProfessionXp.crop(3, 2), "orchard crop, two stars");
        assertTrue(ProfessionXp.crop(2, 4) > ProfessionXp.crop(2, 3));
        assertEquals(ProfessionXp.crop(4, 4), ProfessionXp.crop(99, 99), "out-of-range ranks and stars are clamped");
    }

    @Test
    void cropRanksAreGuessedFromTheMod() {
        assertEquals(1, CropCatalog.autoTier("minecraft", CropCatalog.Kind.BED));
        assertEquals(1, CropCatalog.autoTier("minecraft", CropCatalog.Kind.BUSH), "vanilla berries stay a field crop");
        assertEquals(2, CropCatalog.autoTier("croptopia", CropCatalog.Kind.BED));
        assertEquals(3, CropCatalog.autoTier("croptopia", CropCatalog.Kind.ORCHARD));
        assertEquals(3, CropCatalog.autoTier("farmersdelight", CropCatalog.Kind.BUSH));
        assertEquals(3, CropCatalog.autoTier("herbalbrews", CropCatalog.Kind.BED));
        assertEquals(3, CropCatalog.autoTier("vinery", CropCatalog.Kind.BED));
    }

    @Test
    void harvestDiaryTiresOfOneCropAndRewardsAVariedGarden() {
        com.example.mod_template.farmer.HarvestDiary diary = new com.example.mod_template.farmer.HarvestDiary();
        for (int n = 0; n < 32; n++) {
            assertEquals(100, diary.record(5, "minecraft:wheat"), "the first 32 wheat of the day pay in full");
        }
        assertEquals(90, diary.record(5, "minecraft:wheat"));
        assertEquals(50, com.example.mod_template.farmer.HarvestDiary.tiredPercent(160));
        assertEquals(50, com.example.mod_template.farmer.HarvestDiary.tiredPercent(10000));
        assertEquals(100, diary.record(5, "minecraft:carrots"), "another crop is fresh");
        assertEquals(2, diary.cropsToday(5));
        assertEquals(100, diary.record(6, "minecraft:wheat"), "a new day starts a clean page");
        assertEquals(1, diary.cropsToday(6));

        assertEquals(0, com.example.mod_template.farmer.HarvestDiary.diversityPercent(1));
        assertEquals(30, com.example.mod_template.farmer.HarvestDiary.diversityPercent(4));
        assertEquals(100, com.example.mod_template.farmer.HarvestDiary.diversityPercent(40), "diversity caps at +100%");

        assertEquals(14, com.example.mod_template.farmer.HarvestDiary.apply(14, 100, 0, false));
        assertEquals(28, com.example.mod_template.farmer.HarvestDiary.apply(14, 100, 100, false));
        assertEquals(3, com.example.mod_template.farmer.HarvestDiary.apply(14, 20, 0, false));
        assertEquals(4, com.example.mod_template.farmer.HarvestDiary.apply(14, 100, 0, true), "bone meal pays a quarter");
        assertEquals(1, com.example.mod_template.farmer.HarvestDiary.apply(2, 20, 0, true), "never below 1");
    }

    @Test
    void farmerStarsDependOnSoilPerksAndBoneMeal() {
        net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(42);
        com.example.mod_template.farmer.FarmerRules.StarOdds none = com.example.mod_template.farmer.FarmerRules.StarOdds.NONE;
        var royal = new com.example.mod_template.farmer.FarmerRules.StarOdds(34, 4, true);
        int n = 500_000, rare = 0, legendary = 0, normal = 0;
        for (int i = 0; i < n; i++) {
            var grade = com.example.mod_template.farmer.FarmerRules.roll(random, 3, false, royal, 4);
            if (grade.level() == 4) legendary++;
            if (grade.level() == 3) rare++;
            if (com.example.mod_template.farmer.FarmerRules.roll(random, 3, false, none, 4).level() == 4) normal++;
            assertTrue(com.example.mod_template.farmer.FarmerRules.roll(random, 3, false, royal, 0).level() <= 2);
            assertTrue(com.example.mod_template.farmer.FarmerRules.roll(random, 3, true, royal, 4).level() <= 3);
            assertTrue(com.example.mod_template.farmer.FarmerRules.roll(random, 2, false, royal, 4).level() <= 3);
        }
        assertTrue(normal > 380 && normal < 620);
        assertTrue(legendary > 1750 && legendary < 2250);
        assertTrue(rare > 15500 && rare < 18000);
    }

    @Test
    void rancherStarsDependOnPedigree() {
        net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(7);
        int n = 200000;
        int[][] byPedigree = new int[3][5];
        int[] pampered = new int[5];
        for (int i = 0; i < n; i++) {
            pampered[com.example.mod_template.farmer.Pedigree.roll(random, 2, 5).level()]++;
            for (int p = 0; p <= 2; p++) {
                byPedigree[p][com.example.mod_template.farmer.Pedigree.roll(random, p).level()]++;
            }
        }
        assertEquals(0, byPedigree[0][4], "an animal nobody raised never gives four stars");
        assertEquals(0, byPedigree[0][3]);
        for (int p = 1; p <= 2; p++) {
            assertEquals(0, byPedigree[p][3] + byPedigree[p][4]);
            for (int care = 1; care <= 4; care++) {
                int best = 0;
                for (int i = 0; i < 10_000; i++) {
                    best = Math.max(best, com.example.mod_template.farmer.Pedigree.roll(random, p, care).level());
                }
                assertEquals(care == 4 ? 3 : 2, best);
            }
        }
        assertEquals(n * 0.005, pampered[4], n * 0.001);
        assertEquals(n * 0.04, pampered[3], n * 0.003);
        assertTrue(byPedigree[2][0] < byPedigree[1][0] && byPedigree[1][0] < byPedigree[0][0], "better blood, fewer plain products");
        assertEquals(18, ProfessionXp.tend(0));
        assertEquals(72, ProfessionXp.tend(4));
        assertEquals(12, ProfessionXp.slaughter(0));
        assertEquals(48, ProfessionXp.slaughter(4));
    }

    @Test
    void cookAveragesStarsRoundingHalfDown() {
        java.util.function.BiFunction<Integer, Integer, Integer> avg = (sum, n) ->
            com.example.mod_template.cook.CookRules.average(new com.example.mod_template.cook.CookRules.Mix(n, sum, 0, 4));
        assertEquals(4, avg.apply(12, 3), "4+4+4");
        assertEquals(3, avg.apply(8, 3), "4+4+0 = 2.67");
        assertEquals(2, avg.apply(5, 2), "2+3 = 2.5, a half goes down");
        assertEquals(2, avg.apply(7, 3), "2+2+3 = 2.33");
        assertEquals(0, avg.apply(1, 3), "1+0+0 = 0.33");
        assertEquals(0, avg.apply(0, 0), "nothing that can have stars");
        assertEquals(2, com.example.mod_template.cook.CookRules.maxStars(1));
        assertEquals(3, com.example.mod_template.cook.CookRules.maxStars(15));
        assertEquals(4, com.example.mod_template.cook.CookRules.maxStars(35));
        assertEquals(24, ProfessionXp.dish(3, 0), "3 products, plain");
        assertEquals(96, ProfessionXp.dish(3, 4), "3 products, four stars");
        assertEquals(6, ProfessionXp.dish(0, 0), "one product turned into another");
    }

    // ------------------------------------------------------------------ one talent budget per profession

    private static PlayerProfessions smithAt5(boolean withAlchemist, boolean alchemistFirst) {
        var p = new PlayerProfessions();
        if (withAlchemist && alchemistFirst) {
            p.choose(Profession.ALCHEMIST);
            p.addXp(Profession.ALCHEMIST, 760);
        }
        p.choose(Profession.BLACKSMITH);
        p.addXp(Profession.BLACKSMITH, 760);
        if (withAlchemist && !alchemistFirst) {
            p.choose(Profession.ALCHEMIST);
            p.addXp(Profession.ALCHEMIST, 760);
        }
        return p;
    }

    @Test
    void blacksmithOutcomeIsTheSameWithAndWithoutAlchemist() {
        for (int mode = 0; mode < 3; mode++) {
            PlayerProfessions p = smithAt5(mode > 0, mode == 2);
            assertEquals(5, p.level(Profession.BLACKSMITH));
            assertEquals(2, p.free(Profession.BLACKSMITH), "mode " + mode);
            assertNull(p.learnAll(Profession.BLACKSMITH, List.of("eye_for_heat")), "mode " + mode);
            assertEquals(1, p.free(Profession.BLACKSMITH));
            assertNull(p.learnAll(Profession.BLACKSMITH, List.of("steady_hand")), "mode " + mode);
            assertEquals(0, p.free(Profession.BLACKSMITH));
            assertNotNull(p.learnAll(Profession.BLACKSMITH, List.of("hard_wearing", "steady_hand")), "no points left");
            assertEquals(0, p.free(Profession.BLACKSMITH));
        }
    }

    @Test
    void forgettingAnotherProfessionNeverTouchesTheBlacksmith() {
        PlayerProfessions p = smithAt5(true, false);
        assertNull(p.learnAll(Profession.BLACKSMITH, List.of("eye_for_heat", "steady_hand")));
        var ranks = new java.util.HashMap<>(p.get(Profession.BLACKSMITH).ranks());
        int free = p.free(Profession.BLACKSMITH);
        assertNull(p.learnAll(Profession.ALCHEMIST, List.of(
            ProfessionTrees.get(Profession.ALCHEMIST).perks().stream().filter(x -> !x.classChoice()
                && x.unlockLevel() <= 5).findFirst().orElseThrow().id())));
        assertEquals(free, p.free(Profession.BLACKSMITH), "spending in Alchemist");
        p.setLevel(Profession.ALCHEMIST, 1);
        p.addXp(Profession.ALCHEMIST, 5000);
        assertTrue(p.forget(Profession.ALCHEMIST));
        assertEquals(ranks, p.get(Profession.BLACKSMITH).ranks());
        assertEquals(free, p.free(Profession.BLACKSMITH));
        assertTrue(p.free(Profession.BLACKSMITH) >= 0 && p.free(Profession.ALCHEMIST) >= 0);
        assertTrue(p.choose(Profession.ALCHEMIST));
        assertEquals(free, p.free(Profession.BLACKSMITH), "relearning leaves Blacksmith alone");
    }

    @Test
    void rejectedBatchLeavesStateUnchangedAndBalanceNeverNegative() {
        PlayerProfessions p = smithAt5(true, false);
        String before = PlayerProfessions.CODEC.encodeStart(JsonOps.INSTANCE, p).getOrThrow().toString();
        assertNotNull(p.learnAll(Profession.BLACKSMITH, List.of("eye_for_heat", "steady_hand", "steady_hand", "steady_hand")));
        assertEquals(before, PlayerProfessions.CODEC.encodeStart(JsonOps.INSTANCE, p).getOrThrow().toString());
        for (Profession pr : Profession.values()) {
            assertTrue(p.free(pr) >= 0);
        }
    }

    @Test
    void loweringTheLevelRefundsOnlyThatProfession() {
        PlayerProfessions p = smithAt5(true, false);
        assertNull(p.learnAll(Profession.BLACKSMITH, List.of("eye_for_heat")));
        assertNull(p.learnAll(Profession.ALCHEMIST, List.of(
            ProfessionTrees.get(Profession.ALCHEMIST).perks().stream().filter(x -> !x.classChoice()
                && x.unlockLevel() <= 5).findFirst().orElseThrow().id())));
        int alchemistUsed = p.used(Profession.ALCHEMIST);
        p.setLevel(Profession.BLACKSMITH, 1);
        assertEquals(0, p.used(Profession.BLACKSMITH));
        assertEquals(alchemistUsed, p.used(Profession.ALCHEMIST));
        assertTrue(p.free(Profession.BLACKSMITH) >= 0);
    }

    @Test
    void savedProfessionsKeepTheirOwnBudget() {
        PlayerProfessions p = smithAt5(true, true);
        assertNull(p.learnAll(Profession.BLACKSMITH, List.of("eye_for_heat")));
        PlayerProfessions back = PlayerProfessions.CODEC.parse(JsonOps.INSTANCE,
            PlayerProfessions.CODEC.encodeStart(JsonOps.INSTANCE, p).getOrThrow()).getOrThrow();
        for (Profession pr : Profession.values()) {
            assertEquals(p.free(pr), back.free(pr));
            assertEquals(p.used(pr), back.used(pr));
        }
        assertTrue(back.resetOverspent().isEmpty(), "a valid save is not reset");
    }

    @Test
    void overspentOldSaveIsRefundedKeepingLevelAndXp() {
        // the doc's old state: Blacksmith bought two ranks with Alchemist's points (2 > 2 is fine, so overspend 3 at level 5)
        PlayerProfessions p = smithAt5(true, false);
        p.forceRank(Profession.BLACKSMITH, "eye_for_heat", 1);
        p.forceRank(Profession.BLACKSMITH, "steady_hand", 1);
        p.forceRank(Profession.BLACKSMITH, "hard_wearing", 1);
        // simulate saved spending via the codec: three points spent at level 5 (earned 2)
        var json = PlayerProfessions.CODEC.encodeStart(JsonOps.INSTANCE, p).getOrThrow().getAsJsonArray();
        for (JsonElement el : json) {
            var o = el.getAsJsonObject();
            if (o.get("profession").getAsString().equals("blacksmith")) {
                o.addProperty("spent_left", 3);
            }
        }
        PlayerProfessions old = PlayerProfessions.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(-1, old.free(Profession.BLACKSMITH));
        assertEquals(List.of(Profession.BLACKSMITH), old.resetOverspent());
        assertEquals(5, old.level(Profession.BLACKSMITH));
        assertEquals(2, old.free(Profession.BLACKSMITH));
        assertTrue(old.get(Profession.BLACKSMITH).ranks().isEmpty());
        assertEquals(5, old.level(Profession.ALCHEMIST));
        assertTrue(old.resetOverspent().isEmpty());
    }

    @Test
    void levelHundredSmithAffordsFullCoreAndOneClassPath() {
        for (Profession prof : Profession.values()) {
            ProfessionTree tree = ProfessionTrees.get(prof);
            if (tree == null) {
                continue;
            }
            for (var branch : new com.example.mod_template.profession.PerkBranch[] {
                com.example.mod_template.profession.PerkBranch.CLASS_A, com.example.mod_template.profession.PerkBranch.CLASS_B}) {
                PlayerProfessions p = new PlayerProfessions();
                p.choose(prof);
                p.setLevel(prof, Profession.MAX_LEVEL);
                List<String> plan = new java.util.ArrayList<>();
                tree.perks().stream().sorted(Comparator.comparingInt(tree::opensAt).thenComparingInt(x -> -x.unlockLevel()))
                    .filter(x -> TalentRules.onMainPath(tree, x, branch))
                    .forEach(x -> {
                        for (int r = 0; r < x.maxRank(); r++) {
                            plan.add(x.id());
                        }
                    });
                assertNull(p.learnAll(prof, plan), prof + " " + branch);
                assertEquals(TalentRules.mainPathCost(tree, branch), p.used(prof));
                assertTrue(p.free(prof) >= 0);
                System.out.println("PATHCOST " + prof + " " + branch + " = " + p.used(prof) + " of " + p.earned(prof));
            }
        }
    }

    @Test
    void forgetKeepsThreeQuartersOfTheLevelButFewerOfTheExperience() {
        assertEquals(3_950_100L, PlayerProfessions.cumulativeXp(100, 0));
        assertEquals(1_661_300L, PlayerProfessions.cumulativeXp(75, 0));
        assertEquals(75, PlayerProfessions.keptAfterForget(100));
    }
}
