package com.example.mod_template;

import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionPerk;
import com.example.mod_template.profession.ProfessionTree;
import com.example.mod_template.profession.ProfessionTrees;
import com.example.mod_template.profession.ProfessionXp;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Automated progression & 181-talent integrity suite (Stages A–E of PROGRESSION_FIX_PROMPT_UK.md).
 */
final class ProgressionAuditTest {

    @Test
    void allSevenTreesHaveValidPerksAndZeroLevelShift() {
        int totalPerks = 0;
        for (Profession prof : Profession.values()) {
            ProfessionTree tree = ProfessionTrees.get(prof);
            assertNotNull(tree, "Missing tree for " + prof);
            Set<String> ids = new HashSet<>();
            for (ProfessionPerk perk : tree.perks()) {
                assertTrue(ids.add(perk.id()), "Duplicate perk id " + perk.id() + " in " + prof);
                assertTrue(perk.unlockLevel() >= 1 && perk.unlockLevel() <= Profession.MAX_LEVEL,
                    "Invalid unlock level for " + prof + "." + perk.id());
                assertTrue(perk.maxRank() >= 1, "Invalid rank count for " + prof + "." + perk.id());
                for (int r = 1; r < perk.rankLevels().length; r++) {
                    assertTrue(perk.rankLevels()[r] > perk.rankLevels()[r - 1],
                        "Non-monotonic rank levels for " + prof + "." + perk.id());
                }
                if (perk.requiresPerk() != null) {
                    assertNotNull(PlayerProfessions.findPerk(tree, perk.requiresPerk()),
                        "Missing prerequisite " + perk.requiresPerk() + " for " + prof + "." + perk.id());
                }
                totalPerks++;
            }
        }
        assertEquals(181, totalPerks, "All 7 professions must expose the audited 181 talents");

        // Verify Gatherer left-wing levels did NOT shift after removing herbarium!
        ProfessionTree gatherer = ProfessionTrees.get(Profession.GATHERER);
        assertEquals(40, PlayerProfessions.findPerk(gatherer, "flower_tongue").unlockLevel());
        assertEquals(50, PlayerProfessions.findPerk(gatherer, "night_harvest").unlockLevel());
        assertEquals(60, PlayerProfessions.findPerk(gatherer, "dew_freshness").unlockLevel());
        assertEquals(75, PlayerProfessions.findPerk(gatherer, "rare_find").unlockLevel());
        assertEquals(90, PlayerProfessions.findPerk(gatherer, "sap_of_life").unlockLevel());
        assertEquals(100, PlayerProfessions.findPerk(gatherer, "heart_of_grove").unlockLevel());
    }

    @Test
    void alchemistPrerequisitePreventsUnusableDeadPurchases() {
        PlayerProfessions data = new PlayerProfessions();
        data.choose(Profession.ALCHEMIST);
        data.setLevel(Profession.ALCHEMIST, 100);

        // Picking Brewer's Seal (left side) must refuse Circle talents that require Transmuter's Seal!
        assertNull(data.learnAll(Profession.ALCHEMIST, List.of("brewer_seal")));
        String refusedExchange = data.learnAll(Profession.ALCHEMIST, List.of("equivalent_exchange"));
        assertNotNull(refusedExchange, "Must refuse equivalent_exchange without transmuter_seal");
        assertTrue(refusedExchange.contains("requires transmuter_seal"));

        String refusedSolvent = data.learnAll(Profession.ALCHEMIST, List.of("solvent"));
        assertNotNull(refusedSolvent, "Must refuse solvent without transmuter_seal");
        assertTrue(refusedSolvent.contains("requires transmuter_seal"));

        String refusedElixir = data.learnAll(Profession.ALCHEMIST, List.of("elixir_of_eternity"));
        assertNotNull(refusedElixir, "Must refuse elixir_of_eternity without distillation");
        assertTrue(refusedElixir.contains("requires distillation"));

        // Learning distillation unlocks elixir_of_eternity cleanly
        assertNull(data.learnAll(Profession.ALCHEMIST, List.of("distillation", "elixir_of_eternity")));
    }

    @Test
    void legacyInvalidPrerequisiteRefundsCleanlyWithoutLosingLevel() {
        PlayerProfessions data = new PlayerProfessions();
        data.choose(Profession.ALCHEMIST);
        data.setLevel(Profession.ALCHEMIST, 100);
        // Simulate a legacy save that bought equivalent_exchange without transmuter_seal
        data.forceRank(Profession.ALCHEMIST, "equivalent_exchange", 1);

        assertTrue(data.invalidTalents(Profession.ALCHEMIST));
        List<Profession> reset = data.resetOverspent();
        assertEquals(List.of(Profession.ALCHEMIST), reset);
        assertEquals(100, data.level(Profession.ALCHEMIST), "Migration must preserve profession level");
        assertEquals(0, data.get(Profession.ALCHEMIST).rank("equivalent_exchange"));
        assertFalse(data.invalidTalents(Profession.ALCHEMIST), "Second load is clean and idempotent");
    }

    @Test
    void respecTalentsCostsExactlyOneLevelAndKeepsProfession() {
        PlayerProfessions data = new PlayerProfessions();
        data.choose(Profession.BLACKSMITH);
        data.setLevel(Profession.BLACKSMITH, 50);
        assertNull(data.learnAll(Profession.BLACKSMITH, List.of("eye_for_heat", "tempering")));
        assertEquals(2, data.used(Profession.BLACKSMITH));

        assertTrue(data.respecTalents(Profession.BLACKSMITH));
        assertTrue(data.isChosen(Profession.BLACKSMITH), "Profession stays chosen after respec");
        assertEquals(49, data.level(Profession.BLACKSMITH), "Respec costs exactly -1 level (Owner A3)");
        assertEquals(0, data.used(Profession.BLACKSMITH), "All spent talent points refunded");
        assertFalse(data.respecTalents(Profession.BLACKSMITH), "Cannot respec when no talents are spent");
    }

    @Test
    void gathererTierFiveHasDedicatedXpRate() {
        int tier4 = ProfessionXp.gathering(3, 1, 0);
        int tier5 = ProfessionXp.gathering(4, 1, 0);
        assertTrue(tier5 > tier4, "Tier V bushes must award more XP than Tier IV (was clamped before)");
    }
}
