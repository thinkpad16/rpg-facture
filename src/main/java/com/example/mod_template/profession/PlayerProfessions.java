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

    /** Ranks of mastery after level 100. */
    public static final int MAX_MASTERY = 5;

    /** Experience earned at level 100 goes towards mastery; it never shows and opens no power. */
    public void addMasteryXp(Profession profession, long amount) {
        Entry e = entries.get(profession);
        if (e.chosen && e.level >= Profession.MAX_LEVEL && e.mastery < MAX_MASTERY && amount > 0) {
            e.masteryXp += amount;
        }
    }

    /** The next mastery rank for this much gathered experience; false when it is not there yet. */
    public boolean raiseMastery(Profession profession, long needed) {
        Entry e = entries.get(profession);
        if (!e.chosen || e.level < Profession.MAX_LEVEL || e.mastery >= MAX_MASTERY || e.masteryXp < needed) {
            return false;
        }
        e.masteryXp -= Math.max(0, needed);
        e.mastery++;
        return true;
    }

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
        /** Mastery after level 100: the rank (0..{@link #MAX_MASTERY}) and the experience gathered towards the next one. */
        private int mastery;
        private long masteryXp;
        /** Experience earned while a mentor's quest holds the level; it is paid out when the quest is done. */
        private long bank;

        public long bank() {
            return bank;
        }

        /** The mastery rank that counts now: only while the profession is at level 100. */
        public int mastery() {
            return chosen && level >= Profession.MAX_LEVEL ? mastery : 0;
        }

        public long masteryXp() {
            return masteryXp;
        }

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
            e.mastery = mastery;
            e.masteryXp = masteryXp;
            e.bank = bank;
            return e;
        }
    }

    /** Saved form of one entry. */
    private record EntryData(String profession, boolean chosen, int level, long xp, Map<String, Integer> ranks,
                             int spentLeft, int spentRight, int kept, int mastery, long masteryXp, long bank) {
        static final Codec<EntryData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("profession").forGetter(EntryData::profession),
            Codec.BOOL.optionalFieldOf("chosen", false).forGetter(EntryData::chosen),
            Codec.INT.optionalFieldOf("level", 0).forGetter(EntryData::level),
            Codec.LONG.optionalFieldOf("xp", 0L).forGetter(EntryData::xp),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("ranks", Map.of()).forGetter(EntryData::ranks),
            Codec.INT.optionalFieldOf("spent_left", 0).forGetter(EntryData::spentLeft),
            Codec.INT.optionalFieldOf("spent_right", 0).forGetter(EntryData::spentRight),
            Codec.INT.optionalFieldOf("kept", 0).forGetter(EntryData::kept),
            Codec.INT.optionalFieldOf("mastery", 0).forGetter(EntryData::mastery),
            Codec.LONG.optionalFieldOf("mastery_xp", 0L).forGetter(EntryData::masteryXp),
            Codec.LONG.optionalFieldOf("bank", 0L).forGetter(EntryData::bank)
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
            e.mastery = Math.max(0, Math.min(MAX_MASTERY, d.mastery()));
            e.masteryXp = Math.max(0, d.masteryXp());
            e.bank = Math.max(0, d.bank());
        }
        return out;
    }

    private List<EntryData> toData() {
        List<EntryData> list = new ArrayList<>();
        for (Map.Entry<Profession, Entry> me : entries.entrySet()) {
            Entry e = me.getValue();
            if (!e.chosen && e.level == 0 && e.ranks.isEmpty() && e.kept == 0 && e.mastery == 0 && e.masteryXp == 0 && e.bank == 0) {
                continue;
            }
            list.add(new EntryData(me.getKey().id(), e.chosen, e.level, e.xp, Map.copyOf(e.ranks), e.spentLeft, e.spentRight,
                e.kept, e.mastery, e.masteryXp, e.bank));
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
        e.bank = 0;
        e.clearTalents();
        return true;
    }

    /** The lowest level that can pay for a respec (it costs one level, and a profession never drops below 1). */
    public static final int RESPEC_MIN_LEVEL = 2;

    /**
     * What resetting the talents would do to a profession at this level with this partial experience. The one formula
     * both sides use: the chart shows it, the server charges it.
     *
     * <p>The price is the level alone: the partial progress of the current level is kept. (Only when it is more than the
     * level below holds is it cut to one point short of it, or the level would come straight back.)
     *
     * @param newXp  partial progress kept on the new level
     * @param lostXp the whole price in experience
     * @param points talent points free afterwards
     */
    public record RespecQuote(int level, int newLevel, long newXp, long lostXp, int points) {
    }

    public static RespecQuote respecQuote(int level, long xp) {
        int to = Math.max(1, level - 1);
        long kept = to < level ? Math.min(xp, xpNeededFor(to) - 1) : xp;
        return new RespecQuote(level, to, kept, cumulativeXp(level, xp) - cumulativeXp(to, kept), TalentRules.pointsForLevel(to));
    }

    /**
     * Whether the talents can be reset for a level: taken, level 2 and up, and at least one talent learned. The free
     * oath counts too: it costs no points, but it closes the other oath, and forgetting the whole profession must not
     * be the only way to change it.
     */
    public boolean canRespec(Profession profession) {
        Entry e = entries.get(profession);
        return e.chosen && e.level >= RESPEC_MIN_LEVEL && !e.ranks.isEmpty();
    }

    /** Resets all learned talents of a chosen profession at the cost of -1 profession level (Owner A3). */
    public boolean respecTalents(Profession profession) {
        if (!canRespec(profession)) {
            return false;
        }
        Entry e = entries.get(profession);
        RespecQuote quote = respecQuote(e.level, e.xp);
        e.level = quote.newLevel();
        e.xp = quote.newXp();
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
        e.bank = 0;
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
        e.bank = 0;
    }

    /** Adds experience to a taken profession; returns how many levels were gained. */
    public int addXp(Profession profession, long amount) {
        return addXp(profession, amount, Profession.MAX_LEVEL, 0L);
    }

    /**
     * The same, but the level cannot pass {@code ceiling}: there the bar fills up, and what comes on top waits in the
     * bank (at most {@code bankCap}). What was banked before is counted in first, so it is paid as soon as it may be.
     */
    public int addXp(Profession profession, long amount, int ceiling, long bankCap) {
        Entry e = entries.get(profession);
        if (!e.chosen || amount < 0 || amount == 0 && e.bank == 0 && e.xp < xpNeededFor(e.level)) {
            return 0;
        }
        int before = e.level;
        // a bank the owner has made smaller since keeps what is already in it
        long limit = Math.max(Math.max(0, bankCap), e.bank);
        e.xp += amount + e.bank;
        e.bank = 0;
        while (e.level < Math.min(ceiling, Profession.MAX_LEVEL) && e.xp >= xpNeededFor(e.level)) {
            e.xp -= xpNeededFor(e.level);
            e.level++;
        }
        if (e.level >= Profession.MAX_LEVEL) {
            e.xp = 0;
        } else if (e.xp > xpNeededFor(e.level)) {
            e.bank = Math.min(limit, e.xp - xpNeededFor(e.level));
            e.xp = xpNeededFor(e.level);
        }
        return e.level - before;
    }

    /** Admin tool: sets the rank of mastery; only at level 100. */
    public boolean setMastery(Profession profession, int rank) {
        Entry e = entries.get(profession);
        if (!e.chosen || e.level < Profession.MAX_LEVEL) {
            return false;
        }
        e.mastery = Math.max(0, Math.min(MAX_MASTERY, rank));
        e.masteryXp = 0;
        return true;
    }

    /** Admin tool: sets the banked experience of a taken profession. */
    public void setBank(Profession profession, long amount) {
        entries.get(profession).bank = Math.max(0, amount);
    }

    /** Everything earned in this profession so far: the levels, the bar and the bank. */
    public long totalXp(Profession profession) {
        Entry e = entries.get(profession);
        return cumulativeXp(e.level, e.xp) + e.bank;
    }

    public void resetAll() {
        for (Entry e : entries.values()) {
            e.chosen = false;
            e.kept = 0;
            e.level = 0;
            e.xp = 0;
            e.bank = 0;
            e.mastery = 0;
            e.masteryXp = 0;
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

    /** Why saved talents no longer fit the rules. */
    public enum TalentFault {
        POINTS, UNKNOWN, LEVEL, SIDE, REQUIRES;

        public String langKey() {
            return "message.mod_template.profession.reset_reason." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** One profession whose talents were given back: why, over which perk ("" for the whole budget), how many points. */
    public record TalentReset(Profession profession, TalentFault fault, String perkId, int points) {
    }

    /** Whether the saved talents of this profession break today's rules (see {@link #talentFault}). */
    public boolean invalidTalents(Profession profession) {
        return talentFault(profession) != null;
    }

    /**
     * What is wrong with the saved talents: more points spent than earned, or ranks a fresh validation would refuse
     * (unknown perk, rank cap, level, side rival or a missing prerequisite). Null when they are fine.
     */
    @Nullable
    private TalentReset talentFault(Profession profession) {
        Entry e = entries.get(profession);
        int spent = e.spentTotal();
        if (e.ranks.isEmpty() && spent == 0) {
            return null;
        }
        if (spent > TalentRules.pointsForLevel(e.level)) {
            return new TalentReset(profession, TalentFault.POINTS, "", spent);
        }
        ProfessionTree tree = ProfessionTrees.get(profession);
        if (tree == null) {
            return e.ranks.isEmpty() ? null : new TalentReset(profession, TalentFault.UNKNOWN, "", spent);
        }
        int cost = 0;
        for (Map.Entry<String, Integer> me : e.ranks.entrySet()) {
            ProfessionPerk perk = findPerk(tree, me.getKey());
            int rank = me.getValue();
            if (perk == null || rank <= 0 || rank > TalentRules.maxRank(perk, null)) {
                return new TalentReset(profession, TalentFault.UNKNOWN, me.getKey(), spent);
            }
            if (e.level < perk.unlockLevel() || perk.levelForRank(rank - 1) > e.level) {
                return new TalentReset(profession, TalentFault.LEVEL, me.getKey(), spent);
            }
            for (ProfessionPerk other : tree.sideRivals(perk)) {
                if (e.rank(other.id()) > 0) {
                    return new TalentReset(profession, TalentFault.SIDE, me.getKey(), spent);
                }
            }
            if (!perk.requirementMet(e::rank)) {
                return new TalentReset(profession, TalentFault.REQUIRES, me.getKey(), spent);
            }
            cost += rank * TalentRules.cost(perk, null);
        }
        return cost > TalentRules.pointsForLevel(e.level)
            ? new TalentReset(profession, TalentFault.POINTS, "", spent) : null;
    }

    /**
     * Refunds the talents of every profession that {@link #invalidTalents} rejects (old saves from the shared-pool
     * days). Level and experience stay. Returns the professions that were reset.
     */
    public List<Profession> resetOverspent() {
        return resetInvalid().stream().map(TalentReset::profession).toList();
    }

    /** {@link #resetOverspent} with the reason and the points given back, to tell the player. Never costs a level. */
    public List<TalentReset> resetInvalid() {
        List<TalentReset> out = new ArrayList<>();
        for (Profession p : Profession.values()) {
            TalentReset fault = talentFault(p);
            if (fault != null) {
                entries.get(p).clearTalents();
                out.add(fault);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ learning

    /** Dev and self-test only: sets a perk rank without paying for it (0 forgets it). */
    public void forceRank(Profession profession, String perkId, int rank) {
        Entry e = entries.get(profession);
        if (rank <= 0) {
            e.ranks.remove(perkId);
        } else {
            e.ranks.put(perkId, rank);
        }
    }

    /**
     * Learns the given ranks in order, exactly as the chart planned them. All or nothing: if any step breaks the
     * rules (level, closed side, rank cap, points) nothing is learned and the reason is returned.
     *
     * @return null on success, otherwise a short reason for the log
     */
    @Nullable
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
        if (!perk.requirementMet(e::rank)) {
            return "requires " + String.join(" or ", perk.requiresAny());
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
