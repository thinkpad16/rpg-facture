package com.example.mod_template.profession;

/**
 * Talent point economy, shared by the client chart and (later) the server.
 *
 * <p>The player picks a main class at {@link ProfessionTree#CLASS_CHOICE_LEVEL}. Perks of the main class
 * and of the profession core cost 1 point per rank. Perks of the other class ("чужий клас") can still be
 * learned, but they are expensive and capped: so both classes can be developed, never both to the end.
 *
 * <p>Points are scarce on purpose ({@link #pointsForLevel}), and some classes fork: two perks on one floor
 * of which only one can ever be learned ({@link ProfessionPerk#fork()}).
 *
 * <p>On every floor that has perks on both sides the player lights one side only: learning a perk on
 * the left closes the right side of that floor for good and the other way round ({@link
 * ProfessionTree#sideRivals}). The middle column is never part of it.
 *
 * <p>Points live in two pools shared by <b>all</b> professions ({@link PerkSide}): every level of any
 * profession adds to the left and the right pool, and each pool stops growing at {@link #POOL_CAP} — enough
 * for two professions. The left wing of every chart is paid with left points, the right wing with right
 * points, the middle column with the points of the profession's class side. So two professions fit only
 * when their classes sit on different sides; two "left" classes starve the left pool.
 */
public final class TalentRules {

    /** Points per rank of a perk from the other class. */
    public static final int OFF_CLASS_COST = 3;
    /** A perk of the other class stops this many ranks short of its maximum (but always allows rank I). */
    public static final int OFF_CLASS_RANKS_SHORT = 1;
    /** Perks of the other class that unlock later than this (the capstones) stay closed. */
    public static final int OFF_CLASS_MAX_LEVEL = 60;

    private TalentRules() {
    }

    /**
     * Total talent points earned at a profession level: 3 per 10 levels, rounded up (30 at level 100).
     * A path that lights its class side on every floor costs 28-30 and fits one pool; what the player gives
     * up are the other sides, the other fork perks and — with two classes on one side — that pool.
     */
    public static int pointsForLevel(int level) {
        return (Math.max(0, level) * 3 + 9) / 10;
    }

    /** A player practises at most this many professions; the others stay closed until one is dropped. */
    public static final int MAX_PROFESSIONS = 2;

    /** Left/right pools stop growing here: two professions at level 100 (each gives half to every pool). */
    public static final int POOL_CAP = pointsForLevel(100);

    /** Left points a profession at this level has earned (the odd point goes left). */
    public static int leftShare(int level) {
        return (pointsForLevel(level) + 1) / 2;
    }

    /** Right points a profession at this level has earned. */
    public static int rightShare(int level) {
        return pointsForLevel(level) / 2;
    }

    public static int share(PerkSide side, int level) {
        return side == PerkSide.LEFT ? leftShare(level) : side == PerkSide.RIGHT ? rightShare(level) : 0;
    }

    /** Where the perk stands on the chart: left columns, right columns or the middle one. */
    public static PerkSide side(ProfessionPerk perk) {
        return perk.column() < 2 ? PerkSide.LEFT : perk.column() > 2 ? PerkSide.RIGHT : PerkSide.CENTER;
    }

    /** Side of a class wing (class A is the left wing, class B the right one). */
    public static PerkSide classSide(PerkBranch branch) {
        return branch == PerkBranch.CLASS_A ? PerkSide.LEFT : branch == PerkBranch.CLASS_B ? PerkSide.RIGHT : PerkSide.CENTER;
    }

    /**
     * Pool that pays for this perk: its own side, or for the middle column the side of the chosen class.
     * Returns {@link PerkSide#CENTER} for a middle perk while no class is chosen — the client then pays from
     * whichever pool has more points.
     */
    public static PerkSide payingSide(ProfessionPerk perk, PerkBranch chosen) {
        PerkSide side = side(perk);
        if (side != PerkSide.CENTER || chosen == null) {
            return side;
        }
        return classSide(chosen);
    }

    /**
     * Whether the perk belongs to the "natural" path of a class: core or own class, the first side of
     * every fork, and on floors with a left-or-right choice the side of the class.
     */
    public static boolean onMainPath(ProfessionTree tree, ProfessionPerk perk, PerkBranch branch) {
        boolean mine = perk.branch() == PerkBranch.CORE || perk.branch() == branch;
        boolean rival = perk.isFork() && !perk.fork().equals(perk.id());
        PerkSide side = side(perk);
        boolean otherSide = side != PerkSide.CENTER && side != classSide(branch) && tree.hasSideChoice(perk.unlockLevel());
        return mine && !rival && !otherSide;
    }

    /** Points a full main path (see {@link #onMainPath}) would need. */
    public static int mainPathCost(ProfessionTree tree, PerkBranch branch) {
        int total = 0;
        for (ProfessionPerk perk : tree.perks()) {
            if (onMainPath(tree, perk, branch) && !perk.classChoice()) {
                total += perk.maxRank();
            }
        }
        return total;
    }

    /** True when the perk belongs to a class other than the chosen one. {@code chosen} may be null. */
    public static boolean isOffClass(ProfessionPerk perk, PerkBranch chosen) {
        return perk.branch() != PerkBranch.CORE && chosen != null && perk.branch() != chosen;
    }

    /** Whether a perk of the other class can be learned at all (not the class banner, not a capstone). */
    public static boolean offClassAllowed(ProfessionPerk perk) {
        return !perk.classChoice() && perk.unlockLevel() <= OFF_CLASS_MAX_LEVEL;
    }

    /** Highest rank this perk can reach for a player with the given class (0 = closed). */
    public static int maxRank(ProfessionPerk perk, PerkBranch chosen) {
        if (!isOffClass(perk, chosen)) {
            return perk.maxRank();
        }
        return offClassAllowed(perk) ? Math.max(1, perk.maxRank() - OFF_CLASS_RANKS_SHORT) : 0;
    }

    /** Points one rank of this perk costs. Choosing the class itself is free. */
    public static int cost(ProfessionPerk perk, PerkBranch chosen) {
        if (isOffClass(perk, chosen)) {
            return OFF_CLASS_COST;
        }
        return perk.classChoice() ? 0 : 1;
    }
}
