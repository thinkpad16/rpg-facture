package com.example.mod_template.profession;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Complete perk chart of one profession. */
public record ProfessionTree(
    Profession profession,
    String description,
    ProfessionClass classA,
    ProfessionClass classB,
    List<ProfessionPerk> perks
) {
    /** Level at which the player picks one of the two classes. */
    public static final int CLASS_CHOICE_LEVEL = 20;

    public ProfessionClass classFor(PerkBranch branch) {
        return branch == PerkBranch.CLASS_B ? classB : classA;
    }

    /** The other side of a fork, or null when the perk is not part of one. */
    public ProfessionPerk forkRival(ProfessionPerk perk) {
        if (!perk.isFork()) {
            return null;
        }
        for (ProfessionPerk other : perks) {
            if (other.fork().equals(perk.fork()) && !other.id().equals(perk.id())) {
                return other;
            }
        }
        return null;
    }

    /**
     * Perks on the other side of the same floor (left columns vs right columns). On a floor that has perks on
     * both sides the player lights one side: learning there closes the other side of that floor for good.
     * The middle column never takes part. Empty when the floor has no choice.
     */
    public List<ProfessionPerk> sideRivals(ProfessionPerk perk) {
        PerkSide side = TalentRules.side(perk);
        if (side == PerkSide.CENTER) {
            return List.of();
        }
        List<ProfessionPerk> out = new ArrayList<>();
        for (ProfessionPerk other : perks) {
            if (other.unlockLevel() == perk.unlockLevel() && TalentRules.side(other) == side.opposite()) {
                out.add(other);
            }
        }
        return out;
    }

    /** Whether the floor at this unlock level has perks on both sides (a left-or-right choice). */
    public boolean hasSideChoice(int level) {
        boolean left = false;
        boolean right = false;
        for (ProfessionPerk perk : perks) {
            if (perk.unlockLevel() == level) {
                PerkSide side = TalentRules.side(perk);
                left |= side == PerkSide.LEFT;
                right |= side == PerkSide.RIGHT;
            }
        }
        return left && right;
    }

    public String descKey() {
        return profession.translationKey() + ".desc";
    }

    /** Floors of the chart from top to bottom: 0 is the "hall of crests", then every unlock level. */
    public List<Integer> floorLevels() {
        TreeSet<Integer> levels = new TreeSet<>();
        for (ProfessionPerk perk : perks) {
            levels.add(perk.unlockLevel());
        }
        List<Integer> floors = new ArrayList<>(levels.size() + 1);
        floors.add(0);
        floors.addAll(levels);
        return floors;
    }
}
