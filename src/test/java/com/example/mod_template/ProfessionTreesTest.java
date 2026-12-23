package com.example.mod_template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.profession.PerkBranch;
import com.example.mod_template.profession.PerkSide;
import com.example.mod_template.profession.ProfessionPerk;
import com.example.mod_template.profession.ProfessionTree;
import com.example.mod_template.profession.ProfessionTrees;
import com.example.mod_template.profession.TalentRules;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ProfessionTreesTest {

    @Test
    void perkIdsAndCellsAreUnique() {
        for (ProfessionTree tree : ProfessionTrees.all()) {
            Set<String> ids = new HashSet<>();
            Set<String> cells = new HashSet<>();
            for (ProfessionPerk perk : tree.perks()) {
                assertTrue(ids.add(perk.id()), tree.profession() + " duplicate id " + perk.id());
                assertTrue(cells.add(perk.unlockLevel() + ":" + perk.column()),
                    tree.profession() + " two perks in one cell: " + perk.id());
            }
        }
    }

    @Test
    void oneSideOfAFloorHoldsOnePerk() {
        // no either/or forks inside a wing: a floor has at most one perk on the left, one in the middle, one on the right
        for (ProfessionTree tree : ProfessionTrees.all()) {
            java.util.Set<String> spots = new java.util.HashSet<>();
            for (ProfessionPerk perk : tree.perks()) {
                assertTrue(spots.add(perk.unlockLevel() + ":" + TalentRules.side(perk)),
                    tree.profession() + " two perks on one side of floor " + perk.unlockLevel() + ": " + perk.id());
            }
        }
    }

    @Test
    void aPlannedPathFitsItsOwnPool() {
        assertEquals(30, TalentRules.pointsForLevel(100));
        for (ProfessionTree tree : ProfessionTrees.all()) {
            for (PerkBranch branch : new PerkBranch[] {PerkBranch.CLASS_A, PerkBranch.CLASS_B}) {
                PerkSide own = TalentRules.classSide(branch);
                // lighting the class side on every floor keeps the whole path in one pool, and it fits there
                assertEquals(0, demand(tree, branch, own.opposite()), tree.profession() + " " + branch);
                assertTrue(TalentRules.mainPathCost(tree, branch) <= TalentRules.POOL_CAP, tree.profession() + " " + branch);
            }
        }
    }

    /** Points a full main path of this profession needs from one pool when the class is {@code branch}. */
    private static int demand(ProfessionTree tree, PerkBranch branch, PerkSide pool) {
        int total = 0;
        for (ProfessionPerk perk : tree.perks()) {
            if (TalentRules.onMainPath(tree, perk, branch) && !perk.classChoice()
                && TalentRules.payingSide(perk, branch) == pool) {
                total += perk.maxRank();
            }
        }
        return total;
    }

    @Test
    void sideChoiceFloorsHaveRivalsBothWays() {
        for (ProfessionTree tree : ProfessionTrees.all()) {
            for (ProfessionPerk perk : tree.perks()) {
                for (ProfessionPerk rival : tree.sideRivals(perk)) {
                    assertTrue(tree.sideRivals(rival).contains(perk), perk.id() + " <-> " + rival.id());
                    assertEquals(perk.unlockLevel(), rival.unlockLevel());
                }
                assertEquals(!tree.sideRivals(perk).isEmpty(),
                    TalentRules.side(perk) != PerkSide.CENTER && tree.hasSideChoice(perk.unlockLevel()), perk.id());
            }
        }
    }

    @Test
    void poolsAreSharedAndCappedForTwoProfessions() {
        assertEquals(TalentRules.POOL_CAP, TalentRules.leftShare(100) * 2);
        assertEquals(TalentRules.POOL_CAP, TalentRules.rightShare(100) * 2);
        for (int level = 0; level <= 100; level++) {
            assertEquals(TalentRules.pointsForLevel(level), TalentRules.leftShare(level) + TalentRules.rightShare(level));
        }
    }

    @Test
    void twoClassesOnOneSideStarveThatPool() {
        for (ProfessionTree a : ProfessionTrees.all()) {
            for (ProfessionTree b : ProfessionTrees.all()) {
                if (a == b) {
                    continue;
                }
                int bothLeft = demand(a, PerkBranch.CLASS_A, PerkSide.LEFT) + demand(b, PerkBranch.CLASS_A, PerkSide.LEFT);
                int bothRight = demand(a, PerkBranch.CLASS_B, PerkSide.RIGHT) + demand(b, PerkBranch.CLASS_B, PerkSide.RIGHT);
                assertTrue(bothLeft > TalentRules.POOL_CAP, a.profession() + "+" + b.profession() + " left " + bothLeft);
                assertTrue(bothRight > TalentRules.POOL_CAP, a.profession() + "+" + b.profession() + " right " + bothRight);
                // different sides spread the load: the busier pool is clearly less overloaded
                int mixedLeft = demand(a, PerkBranch.CLASS_A, PerkSide.LEFT) + demand(b, PerkBranch.CLASS_B, PerkSide.LEFT);
                int mixedRight = demand(a, PerkBranch.CLASS_A, PerkSide.RIGHT) + demand(b, PerkBranch.CLASS_B, PerkSide.RIGHT);
                assertTrue(Math.max(mixedLeft, mixedRight) < bothLeft, a.profession() + "+" + b.profession());
            }
        }
    }
}
