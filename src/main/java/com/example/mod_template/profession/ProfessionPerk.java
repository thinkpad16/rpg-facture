package com.example.mod_template.profession;

import java.util.List;
import java.util.function.ToIntFunction;

/**
 * A single node of the perk chart.
 *
 * @param id           id unique inside its profession (lang keys + optional texture name)
 * @param profession   owning profession
 * @param branch       core column or one of the two classes
 * @param column       0..4 column on the chart (0-1 class A wing, 2 core, 3-4 class B wing)
 * @param rankLevels   profession level required for each rank; the first one is the unlock level
 * @param icon         placeholder item id, used when no texture exists
 * @param name         default (Ukrainian) name
 * @param description  default (Ukrainian) description, values per rank written as "5/10/15%"
 * @param classChoice  true for the perk that picks the class itself
 * @param requiresAny  prerequisite perk ids: at least one must be learned (rank >= 1) before buying this perk (empty: none).
 *                     A perk that only improves other perks names all of them, so it can never be bought to do nothing
 */
public record ProfessionPerk(
    String id,
    Profession profession,
    PerkBranch branch,
    int column,
    int[] rankLevels,
    String icon,
    String name,
    String description,
    boolean classChoice,
    List<String> requiresAny
) {
    public ProfessionPerk(
        String id,
        Profession profession,
        PerkBranch branch,
        int column,
        int[] rankLevels,
        String icon,
        String name,
        String description,
        boolean classChoice
    ) {
        this(id, profession, branch, column, rankLevels, icon, name, description, classChoice, List.of());
    }

    public int unlockLevel() {
        return rankLevels[0];
    }

    /** Whether one of the prerequisites is learned, by the given ranks (true when there is none). */
    public boolean requirementMet(ToIntFunction<String> rankOf) {
        if (requiresAny.isEmpty()) {
            return true;
        }
        for (String id : requiresAny) {
            if (rankOf.applyAsInt(id) > 0) {
                return true;
            }
        }
        return false;
    }

    public int maxRank() {
        return rankLevels.length;
    }

    /** Level needed to own {@code rank + 1} ranks. */
    public int levelForRank(int rank) {
        return rankLevels[Math.min(rank, rankLevels.length - 1)];
    }

    public String nameKey() {
        return "perk.mod_template." + profession.id() + "." + id;
    }

    public String descKey() {
        return nameKey() + ".desc";
    }
}
