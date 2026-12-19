package com.example.mod_template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.farmer.CropCatalog;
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
        int spent = data.used(PerkSide.LEFT) + data.used(PerkSide.RIGHT);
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
        assertEquals(0, data.used(PerkSide.LEFT) + data.used(PerkSide.RIGHT));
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
        assertEquals(data.free(PerkSide.LEFT), back.free(PerkSide.LEFT));
        assertEquals(data.free(PerkSide.RIGHT), back.free(PerkSide.RIGHT));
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
        assertEquals(n * 0.0005, byPedigree[1][4], n * 0.0003);
        assertEquals(n * 0.0015, byPedigree[2][4], n * 0.0005);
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
}
