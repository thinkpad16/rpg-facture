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
        assertEquals(2, ProfessionXp.crop(1, 0), "field crop, plain harvest");
        assertEquals(3, ProfessionXp.crop(1, 1), "field crop, one star");
        assertEquals(48, ProfessionXp.crop(4, 4), "rare crop, four stars");
        assertEquals(14, ProfessionXp.crop(3, 2), "orchard crop, two stars");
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
        assertEquals(20, diary.record(5, "minecraft:wheat"), "the 33rd wheat pays 20%");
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
        int[] plainSoil = new int[5];
        int[] richSoil = new int[5];
        int[] richSoilRoyalBed = new int[5];
        int[] bonemealed = new int[5];
        int[] starHarvest = new int[5];
        int n = 20000;
        for (int i = 0; i < n; i++) {
            plainSoil[com.example.mod_template.farmer.FarmerRules.roll(random, -1, false, none).level()]++;
            richSoil[com.example.mod_template.farmer.FarmerRules.roll(random, 3, false, none).level()]++;
            richSoilRoyalBed[com.example.mod_template.farmer.FarmerRules.roll(random, 3, false,
                new com.example.mod_template.farmer.FarmerRules.StarOdds(0, 3)).level()]++;
            bonemealed[com.example.mod_template.farmer.FarmerRules.roll(random, 3, true, none).level()]++;
            starHarvest[com.example.mod_template.farmer.FarmerRules.roll(random, -1, false,
                new com.example.mod_template.farmer.FarmerRules.StarOdds(10, 1)).level()]++;
        }
        assertEquals(0, plainSoil[4], "four stars need tended farmland (or a perk)");
        assertTrue(plainSoil[0] > n * 0.65, "on ordinary soil most of the harvest is plain");
        assertTrue(richSoil[4] > n * 0.03 && richSoil[4] < n * 0.07, "bountiful soil: about 5% four stars, got " + richSoil[4]);
        assertTrue(richSoilRoyalBed[4] > n * 0.12, "royal bed ×3: about 15% four stars, got " + richSoilRoyalBed[4]);
        assertEquals(0, bonemealed[4], "bone meal caps the harvest at three stars");
        assertTrue(starHarvest[4] > 0 && starHarvest[0] < plainSoil[0], "star harvest lifts every grade by one sometimes");
    }

    @Test
    void rancherStarsDependOnPedigree() {
        net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(7);
        int n = 20000;
        int[][] byPedigree = new int[3][5];
        for (int i = 0; i < n; i++) {
            for (int p = 0; p <= 2; p++) {
                byPedigree[p][com.example.mod_template.farmer.Pedigree.roll(random, p).level()]++;
            }
        }
        assertEquals(0, byPedigree[0][4], "an animal nobody raised never gives four stars");
        assertTrue(byPedigree[1][4] > n * 0.01 && byPedigree[1][4] < n * 0.03, "raised: about 2% four stars");
        assertTrue(byPedigree[2][4] > n * 0.035 && byPedigree[2][4] < n * 0.065, "pure-blooded: about 5% four stars");
        assertTrue(byPedigree[2][0] < byPedigree[1][0] && byPedigree[1][0] < byPedigree[0][0], "better blood, fewer plain products");
        assertEquals(3, ProfessionXp.tend(0));
        assertEquals(12, ProfessionXp.tend(4));
        assertEquals(2, ProfessionXp.slaughter(0));
        assertEquals(8, ProfessionXp.slaughter(4));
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
        assertEquals(4, ProfessionXp.dish(3, 0), "3 products, plain");
        assertEquals(16, ProfessionXp.dish(3, 4), "3 products, four stars");
        assertEquals(1, ProfessionXp.dish(0, 0), "one product turned into another");
    }
}
