package com.example.mod_template.profession;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * Everything a player has achieved in the crafting professions: which ones they took up (at most
 * {@link TalentRules#MAX_PROFESSIONS}), the level and experience of each, and the learned perk ranks.
 *
 * <p>The server owns this (a player attachment, see {@code ProfessionService}); the client receives a copy to draw
 * the chart. Both sides use the same rules, so the client can plan and the server re-checks every step.
 */
public final class PlayerProfessions {

    /** One profession of one player. */
    public static final class Entry {
        private boolean chosen;
        private int level;
        private long xp;
        private final Map<String, Integer> ranks = new HashMap<>();
        private int spentLeft;
        private int spentRight;
        /** Level kept after the player forgot this profession (75 % of what it was); restored when taken up again. */
        private int kept;

        public boolean chosen() {
            return chosen;
        }

        public int level() {
            return level;
        }

        public long xp() {
            return xp;
        }

        /** Level waiting for the player if they take this forgotten profession up again (0 = none). */
        public int kept() {
            return kept;
        }

        public long xpNeeded() {
            return xpNeededFor(level);
        }

        public int rank(String perkId) {
            return ranks.getOrDefault(perkId, 0);
        }

        /** Learned ranks by perk id (read-only view). */
        public Map<String, Integer> ranks() {
            return java.util.Collections.unmodifiableMap(ranks);
        }

        public int spent(PerkSide side) {
            return side == PerkSide.LEFT ? spentLeft : side == PerkSide.RIGHT ? spentRight : 0;
        }

        /** Points this profession has spent in total (left, right and middle perks share one budget). */
        public int spentTotal() {
            return spentLeft + spentRight;
        }

        private void spend(PerkSide side, int cost) {
            if (side == PerkSide.LEFT) {
                spentLeft += cost;
            } else if (side == PerkSide.RIGHT) {
                spentRight += cost;
            }
        }

        private void clearTalents() {
            ranks.clear();
            spentLeft = 0;
            spentRight = 0;
        }

        private Entry copy() {
            Entry e = new Entry();
            e.chosen = chosen;
            e.level = level;
            e.xp = xp;
            e.ranks.putAll(ranks);
            e.spentLeft = spentLeft;
            e.spentRight = spentRight;
            e.kept = kept;
            return e;
        }
    }

    /** Saved form of one entry. */
    private record EntryData(String profession, boolean chosen, int level, long xp, Map<String, Integer> ranks,
                             int spentLeft, int spentRight, int kept) {
        static final Codec<EntryData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("profession").forGetter(EntryData::profession),
            Codec.BOOL.optionalFieldOf("chosen", false).forGetter(EntryData::chosen),
            Codec.INT.optionalFieldOf("level", 0).forGetter(EntryData::level),
            Codec.LONG.optionalFieldOf("xp", 0L).forGetter(EntryData::xp),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("ranks", Map.of()).forGetter(EntryData::ranks),
            Codec.INT.optionalFieldOf("spent_left", 0).forGetter(EntryData::spentLeft),
            Codec.INT.optionalFieldOf("spent_right", 0).forGetter(EntryData::spentRight),
            Codec.INT.optionalFieldOf("kept", 0).forGetter(EntryData::kept)
        ).apply(i, EntryData::new));
    }

    public static final Codec<PlayerProfessions> CODEC = EntryData.CODEC.listOf().xmap(
        PlayerProfessions::fromData, PlayerProfessions::toData);

    private final EnumMap<Profession, Entry> entries = new EnumMap<>(Profession.class);

    public PlayerProfessions() {
        for (Profession p : Profession.values()) {
            entries.put(p, new Entry());
        }
    }

    private static PlayerProfessions fromData(List<EntryData> list) {
        PlayerProfessions out = new PlayerProfessions();
        for (EntryData d : list) {
            Profession p = Profession.byId(d.profession());
            if (p == null) {
                continue; // a profession that no longer exists
            }
            Entry e = out.entries.get(p);
            e.chosen = d.chosen();
            e.level = clampLevel(d.level());
            e.xp = Math.max(0, d.xp());
            e.ranks.putAll(d.ranks());
            e.spentLeft = Math.max(0, d.spentLeft());
            e.spentRight = Math.max(0, d.spentRight());
            e.kept = clampLevel(d.kept());
        }
        return out;
    }

    private List<EntryData> toData() {
        List<EntryData> list = new ArrayList<>();
        for (Map.Entry<Profession, Entry> me : entries.entrySet()) {
            Entry e = me.getValue();
            if (!e.chosen && e.level == 0 && e.ranks.isEmpty() && e.kept == 0) {
                continue;
            }
            list.add(new EntryData(me.getKey().id(), e.chosen, e.level, e.xp, Map.copyOf(e.ranks), e.spentLeft, e.spentRight,
                e.kept));
        }
        return list;
    }

    public PlayerProfessions copy() {
        PlayerProfessions out = new PlayerProfessions();
        for (Profession p : Profession.values()) {
            out.entries.put(p, entries.get(p).copy());
        }
        return out;
    }

    public Entry get(Profession profession) {
        return entries.get(profession);
    }

    // ------------------------------------------------------------------ levels and experience

    /** Experience needed to go from this level to the next. */
    public static long xpNeededFor(int level) {
        return 100L + (long) level * level * 12L;
    }

    /** Total experience behind a level: the cost of every level below it, plus the partial progress {@code xp}. */
    public static long cumulativeXp(int level, long xp) {
        long sum = Math.max(0, xp);
        for (int l = 1; l < level; l++) {
            sum += xpNeededFor(l);
        }
        return sum;
    }

    private static int clampLevel(int level) {
        return Math.max(0, Math.min(Profession.MAX_LEVEL, level));
    }

    public List<Profession> chosenProfessions() {
        List<Profession> out = new ArrayList<>();
        for (Map.Entry<Profession, Entry> me : entries.entrySet()) {
            if (me.getValue().chosen) {
                out.add(me.getKey());
            }
        }
        return out;
    }

    public boolean isChosen(Profession profession) {
        return entries.get(profession).chosen;
    }

    public int level(Profession profession) {
        return entries.get(profession).level;
    }

    /** Takes up a profession at level 1. False when it is already taken or both slots are used. */
    public boolean choose(Profession profession) {
        Entry e = entries.get(profession);
        if (e.chosen || chosenProfessions().size() >= TalentRules.MAX_PROFESSIONS) {
            return false;
        }
        e.chosen = true;
        e.level = Math.max(1, Math.max(e.level, e.kept));
        e.kept = 0;
        e.xp = 0;
        return true;
    }

    /** Share of the level a forgotten profession keeps (the rest, 25 %, is lost). */
    public static final float FORGET_KEEPS = 0.75f;

    /** The level a profession at this level keeps when forgotten. */
    public static int keptAfterForget(int level) {
        return (int) Math.floor(level * FORGET_KEEPS);
    }

    /**
     * The player forgets a profession to free its slot: 25 % of the level is lost, class and talents are reset (their
     * points return to the pools). The rest is kept and comes back if the profession is ever taken up again.
     * False when it was not taken.
     */
    public boolean forget(Profession profession) {
        Entry e = entries.get(profession);
        if (!e.chosen) {
            return false;
        }
        e.kept = keptAfterForget(e.level);
        e.chosen = false;
        e.level = 0;
        e.xp = 0;
        e.clearTalents();
        return true;
    }

    /** Resets all learned talents of a chosen profession at the cost of -1 profession level (Owner A3). */
    public boolean respecTalents(Profession profession) {
        Entry e = entries.get(profession);
        if (!e.chosen || e.level < 2 || e.spentTotal() <= 0) {
            return false;
        }
        e.level = Math.max(1, e.level - 1);
        e.xp = 0;
        e.clearTalents();
        return true;
    }

    /** Leaves a profession: its level, experience and talents are lost. False when it was not taken. */
    public boolean abandon(Profession profession) {
        Entry e = entries.get(profession);
        if (!e.chosen) {
            return false;
        }
        e.chosen = false;
        e.level = 0;
        e.kept = 0;
        e.xp = 0;
        e.clearTalents();
        return true;
    }

    /**
     * Sets the level (admin tool). Lowering it resets the talents of that profession, so no point is ever
     * spent that the new level has not earned.
     */
    public void setLevel(Profession profession, int level) {
        Entry e = entries.get(profession);
        int clamped = clampLevel(level);
        if (clamped < e.level) {
            e.clearTalents();
        }
        e.level = clamped;
        e.xp = 0;
    }

    /** Adds experience to a taken profession; returns how many levels were gained. */
    public int addXp(Profession profession, long amount) {
        Entry e = entries.get(profession);
        if (!e.chosen || amount <= 0) {
            return 0;
        }
        int before = e.level;
        e.xp += amount;
        while (e.level < Profession.MAX_LEVEL && e.xp >= xpNeededFor(e.level)) {
            e.xp -= xpNeededFor(e.level);
            e.level++;
        }
        if (e.level >= Profession.MAX_LEVEL) {
            e.xp = 0;
        }
        return e.level - before;
    }

    public void resetAll() {
        for (Entry e : entries.values()) {
            e.chosen = false;
            e.kept = 0;
            e.level = 0;
            e.xp = 0;
            e.clearTalents();
        }
    }

    // ------------------------------------------------------------------ talent budget (one per profession)

    /** Talent points this profession has earned: {@link TalentRules#pointsForLevel} of its own level. */
    public int earned(Profession profession) {
        return TalentRules.pointsForLevel(entries.get(profession).level);
    }

    /** Talent points this profession has spent. */
    public int used(Profession profession) {
        return entries.get(profession).spentTotal();
    }

    /** Talent points this profession can still spend (never negative after {@link #resetOverspent}). */
    public int free(Profession profession) {
        return earned(profession) - used(profession);
    }

    /**
     * Whether the saved talents of this profession break today's rules: more points spent than earned, or ranks a fresh
     * validation would refuse (unknown perk, rank cap, level or side rival).
     */
    public boolean invalidTalents(Profession profession) {
        Entry e = entries.get(profession);
        if (e.ranks.isEmpty() && e.spentTotal() == 0) {
            return false;
        }
        if (e.spentTotal() > TalentRules.pointsForLevel(e.level)) {
            return true;
        }
        ProfessionTree tree = ProfessionTrees.get(profession);
        if (tree == null) {
            return !e.ranks.isEmpty();
        }
        int cost = 0;
        for (Map.Entry<String, Integer> me : e.ranks.entrySet()) {
            ProfessionPerk perk = findPerk(tree, me.getKey());
            int rank = me.getValue();
            if (perk == null || rank <= 0 || rank > TalentRules.maxRank(perk, null) || e.level < perk.unlockLevel()
                || perk.levelForRank(rank - 1) > e.level) {
                return true;
            }
            for (ProfessionPerk other : tree.sideRivals(perk)) {
                if (e.rank(other.id()) > 0) {
                    return true;
                }
            }
            if (perk.requiresPerk() != null && e.rank(perk.requiresPerk()) <= 0) {
                return true;
            }
            cost += rank * TalentRules.cost(perk, null);
        }
        return cost > TalentRules.pointsForLevel(e.level);
    }

    /**
     * Refunds the talents of every profession that {@link #invalidTalents} rejects (old saves from the shared-pool
     * days). Level and experience stay. Returns the professions that were reset.
     */
    public List<Profession> resetOverspent() {
        List<Profession> out = new ArrayList<>();
        for (Profession p : Profession.values()) {
            if (invalidTalents(p)) {
                entries.get(p).clearTalents();
                out.add(p);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ learning

    /**
     * Learns the given ranks in order, exactly as the chart planned them. All or nothing: if any step breaks the
     * rules (level, closed side, rank cap, points) nothing is learned and the reason is returned.
     *
     * @return null on success, otherwise a short reason for the log
     */
    @Nullable
    /** Dev and self-test only: sets a perk rank without paying for it (0 forgets it). */
    public void forceRank(Profession profession, String perkId, int rank) {
        Entry e = entries.get(profession);
        if (rank <= 0) {
            e.ranks.remove(perkId);
        } else {
            e.ranks.put(perkId, rank);
        }
    }

    public String learnAll(Profession profession, List<String> perkIds) {
        ProfessionTree tree = ProfessionTrees.get(profession);
        if (tree == null) {
            return "no tree";
        }
        PlayerProfessions trial = copy();
        Entry e = trial.entries.get(profession);
        if (!e.chosen) {
            return "profession not taken";
        }
        for (String id : perkIds) {
            ProfessionPerk perk = findPerk(tree, id);
            if (perk == null) {
                return "unknown perk " + id;
            }
            String why = trial.learnOne(tree, e, perk);
            if (why != null) {
                return id + ": " + why;
            }
        }
        entries.put(profession, e);
        return null;
    }

    @Nullable
    private String learnOne(ProfessionTree tree, Entry e, ProfessionPerk perk) {
        if (e.level < perk.unlockLevel()) {
            return "level too low";
        }
        if (perk.requiresPerk() != null && e.rank(perk.requiresPerk()) <= 0) {
            return "requires " + perk.requiresPerk();
        }
        for (ProfessionPerk other : tree.sideRivals(perk)) {
            if (e.rank(other.id()) > 0) {
                return "side closed";
            }
        }
        int r = e.rank(perk.id());
        if (r >= TalentRules.maxRank(perk, null) || perk.levelForRank(r) > e.level) {
            return "rank cap";
        }
        int cost = TalentRules.cost(perk, null);
        if (TalentRules.pointsForLevel(e.level) - e.spentTotal() < cost) {
            return "not enough points";
        }
        e.spend(recordSide(perk), cost);
        e.ranks.merge(perk.id(), 1, Integer::sum);
        return null;
    }

    /** Side a purchase is recorded under (bookkeeping only: every perk is paid from the one budget). */
    public static PerkSide recordSide(ProfessionPerk perk) {
        PerkSide side = perk.classChoice() ? TalentRules.classSide(perk.branch()) : TalentRules.payingSide(perk, null);
        return side == PerkSide.CENTER ? PerkSide.LEFT : side;
    }

    @Nullable
    public static ProfessionPerk findPerk(ProfessionTree tree, String id) {
        for (ProfessionPerk perk : tree.perks()) {
            if (perk.id().equals(id)) {
                return perk;
            }
        }
        return null;
    }
}
