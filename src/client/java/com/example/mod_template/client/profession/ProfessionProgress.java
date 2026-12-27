package com.example.mod_template.client.profession;

import com.example.mod_template.net.ProfessionActionPayload;
import com.example.mod_template.profession.PerkBranch;
import com.example.mod_template.profession.PerkSide;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionPerk;
import com.example.mod_template.profession.ProfessionTree;
import com.example.mod_template.profession.ProfessionTrees;
import com.example.mod_template.profession.TalentRules;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.jetbrains.annotations.Nullable;

/**
 * Client-side view of a player's progress in one profession.
 *
 * <p>Every profession has its own talent budget ({@link TalentRules#pointsForLevel} of its level); {@link #free()}
 * counts only this profession, the same rule the server applies.
 *
 * <p>Learning works in "planning mode": {@link #learn} only queues a rank, the chart shows it as
 * pending, and nothing is final until {@link #commit}. {@link #undo} / {@link #unlearn} / {@link #discard}
 * take planned ranks back. {@link #commit}, {@link #choose} and {@link #abandon} go to the server, which checks
 * them and sends the player's real progress back ({@link #applySync}).
 */
public final class ProfessionProgress {

    private static final Map<Profession, ProfessionProgress> SESSION = new EnumMap<>(Profession.class);

    /** One planned rank and the pool it will be paid from. */
    private record Pending(ProfessionPerk perk, PerkSide side) {
    }

    /** Mastery after level 100: the rank that counts now and the experience towards the next one. */
    public record Mastered(int rank, long xp) {
        public static final Mastered NONE = new Mastered(0, 0);
    }

    public static Mastered mastery(@Nullable Profession profession) {
        ProfessionProgress p = profession == null ? null : SESSION.get(profession);
        return p == null ? Mastered.NONE : p.mastered;
    }

    private final Profession profession;
    /** Whether the player took up this profession (at most {@link TalentRules#MAX_PROFESSIONS}). */
    private boolean chosen;
    private int level;
    private long xp;
    private long xpNeeded;
    private final Map<String, Integer> ranks = new HashMap<>();
    private final List<Pending> pending = new ArrayList<>();
    private int spentLeft;
    private int spentRight;
    /** Level kept from an earlier time this profession was forgotten (comes back when taken up again). */
    private int kept;
    private Mastered mastered = Mastered.NONE;
    /** False until the server's first word: that one is the player's old progress, not a reward. */
    private boolean synced;
    private long lastGain;
    private long lastGainAt;

    public ProfessionProgress(Profession profession, boolean chosen, int level, long xp, long xpNeeded) {
        this.profession = profession;
        this.chosen = chosen;
        this.level = level;
        this.xp = xp;
        this.xpNeeded = xpNeeded;
    }

    /** The player's progress as the server last sent it, plus whatever is planned. */
    public static ProfessionProgress of(ProfessionTree tree) {
        if (SESSION.isEmpty()) {
            emptySession();
        }
        return SESSION.get(tree.profession());
    }

    private static Iterable<ProfessionProgress> all() {
        if (SESSION.isEmpty()) {
            emptySession();
        }
        return SESSION.values();
    }

    public Profession profession() {
        return profession;
    }

    // ------------------------------------------------------------------ chosen professions

    public boolean isChosen() {
        return chosen;
    }

    /** Professions the player has taken up, in tab order. */
    public static List<Profession> chosenProfessions() {
        List<Profession> out = new ArrayList<>();
        for (ProfessionProgress p : all()) {
            if (p.chosen) {
                out.add(p.profession);
            }
        }
        return out;
    }

    /** The player's level in a profession, or -1 when they have not taken it up. */
    public static int levelIn(Profession profession) {
        for (ProfessionProgress p : all()) {
            if (p.profession == profession) {
                return p.chosen ? p.level : -1;
            }
        }
        return -1;
    }

    /** A confirmed (learned on the server) perk rank, 0 when not learned or the profession is not taken. */
    public static int learnedRank(Profession profession, String perk) {
        ProfessionProgress p = SESSION.get(profession);
        return p == null || !p.chosen ? 0 : p.ranks.getOrDefault(perk, 0);
    }

    /** Free profession slots left (0..{@link TalentRules#MAX_PROFESSIONS}). */
    public static int freeSlots() {
        return Math.max(0, TalentRules.MAX_PROFESSIONS - chosenProfessions().size());
    }

    /** Takes up this profession: it starts from level 1. Returns false when no slot is free. */
    public boolean choose() {
        if (chosen || freeSlots() <= 0) {
            return false;
        }
        chosen = true;
        level = Math.max(1, Math.max(level, kept));
        kept = 0;
        xp = 0;
        xpNeeded = xpNeededFor(level);
        send(ProfessionActionPayload.CHOOSE, List.of());
        return true;
    }

    /** Forgets this profession: 25 % of the level is lost (the rest is kept for later), class and talents are reset and the spent points return to the pools. */
    public void abandon() {
        long seen = totalXp();
        kept = PlayerProfessions.keptAfterForget(level);
        chosen = false;
        level = 0;
        xp = 0;
        xpNeeded = xpNeededFor(0);
        ranks.clear();
        pending.clear();
        spentLeft = 0;
        spentRight = 0;
        send(ProfessionActionPayload.ABANDON, List.of(), seen);
    }

    /** All experience of this profession: what a confirmed price is tied to. */
    public long totalXp() {
        return PlayerProfessions.cumulativeXp(level, xp);
    }

    /** The price of resetting the talents right now, by the server's own formula. */
    public PlayerProfessions.RespecQuote respecQuote() {
        return PlayerProfessions.respecQuote(level, xp);
    }

    /** Whether any talent is learned (the free oath too). */
    public boolean hasTalents() {
        return !ranks.isEmpty();
    }

    /** The same rule as {@link PlayerProfessions#canRespec}. */
    public boolean canRespec() {
        return chosen && level >= PlayerProfessions.RESPEC_MIN_LEVEL && hasTalents();
    }

    /**
     * Asks the server to reset the talents at the price worked out from {@code seenXp}. Nothing changes here until the
     * server's answer: a refusal must not look like a loss.
     */
    public void requestRespec(long seenXp) {
        pending.clear();
        send(ProfessionActionPayload.RESPEC, List.of(), seenXp);
    }

    private static long xpNeededFor(int level) {
        return PlayerProfessions.xpNeededFor(level);
    }

    public int level() {
        return level;
    }

    /** Level this forgotten profession keeps for the player (0 = none). */
    public int kept() {
        return kept;
    }

    public long xp() {
        return xp;
    }

    /** Experience waiting behind a mentor's quest. */
    public long bank() {
        return bank;
    }

    private long bank;

    public long xpNeeded() {
        return xpNeeded;
    }

    // ------------------------------------------------------------------ shared pools

    /** Points this profession has earned (its own level only; nothing is shared with other professions). */
    public int earned() {
        return chosen ? TalentRules.pointsForLevel(level) : 0;
    }

    /** Points this profession has spent or planned. */
    public int used() {
        return committedSpent() + pendingCost();
    }

    /** Free points of this profession after everything planned in it. */
    public int free() {
        return earned() - used();
    }

    /** True when any profession has planned (not yet confirmed) ranks. */
    public static boolean anyPending() {
        for (ProfessionProgress p : all()) {
            if (!p.pending.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ ranks

    public int committedRank(ProfessionPerk perk) {
        return ranks.getOrDefault(perk.id(), 0);
    }

    public int pendingRank(ProfessionPerk perk) {
        int count = 0;
        for (Pending p : pending) {
            if (p.perk().id().equals(perk.id())) {
                count++;
            }
        }
        return count;
    }

    /** Rank including planned (not yet confirmed) ranks. */
    public int rank(ProfessionPerk perk) {
        return committedRank(perk) + pendingRank(perk);
    }

    /** Always null: both classes are open (see {@link #chosenClass()}). */
    @Nullable
    public PerkBranch committedClass() {
        return null;
    }

    /**
     * Both classes of a profession are open at once: there is no exclusive class any more, the player picks the
     * left or the right side floor by floor instead. Always null; kept so the rules read the same everywhere.
     */
    @Nullable
    public PerkBranch chosenClass() {
        return null;
    }

    /** Points this profession has spent from a pool (confirmed ranks only). */
    public int committedSpent(PerkSide side) {
        return side == PerkSide.LEFT ? spentLeft : side == PerkSide.RIGHT ? spentRight : 0;
    }

    /** Points this profession has spent in total (confirmed ranks only). */
    public int committedSpent() {
        return spentLeft + spentRight;
    }

    /** Points the planned ranks of this profession will take from its budget. */
    public int pendingCost() {
        PerkBranch chosen = chosenClass();
        int spent = 0;
        for (Pending p : pending) {
            spent += TalentRules.cost(p.perk(), chosen);
        }
        return spent;
    }

    /** Points one more rank of this perk would cost now. */
    public int costOf(ProfessionPerk perk) {
        return TalentRules.cost(perk, chosenClass());
    }

    /** Side the next rank of this perk is recorded under (bookkeeping: all ranks are paid from the one budget). */
    public PerkSide payingSide(ProfessionPerk perk) {
        return PlayerProfessions.recordSide(perk);
    }

    /** Free points of this profession's budget (what would pay for this perk). */
    public int freeFor(ProfessionPerk perk) {
        return free();
    }

    public boolean canAfford(ProfessionPerk perk) {
        return freeFor(perk) >= costOf(perk);
    }

    /** Rank cap of this perk for the current (or planned) class. */
    public int maxRank(ProfessionPerk perk) {
        return TalentRules.maxRank(perk, chosenClass());
    }

    /**
     * Whether one more rank of this perk could be planned right now (level, class, side and points), without
     * any UI. Used for badges on other professions' tabs.
     */
    public boolean canLearnNow(ProfessionTree tree, ProfessionPerk perk) {
        if (!this.chosen) {
            return false;
        }
        if (level < perk.unlockLevel()) {
            return false;
        }
        if (sideClosed(tree, perk) || requiresMissing(tree, perk)) {
            return false;
        }
        int r = rank(perk);
        return r < maxRank(perk) && perk.levelForRank(r) <= level && canAfford(perk);
    }

    /** True when this perk has a prerequisite perk that has not yet been learned (or planned). */
    public boolean requiresMissing(ProfessionTree tree, ProfessionPerk perk) {
        return !perk.requirementMet(id -> {
            ProfessionPerk req = PlayerProfessions.findPerk(tree, id);
            return req == null ? 0 : rank(req);
        });
    }

    /** True when the other side of this perk's floor is lit (learned or planned): this side has gone dark. */
    public boolean sideClosed(ProfessionTree tree, ProfessionPerk perk) {
        for (ProfessionPerk other : tree.sideRivals(perk)) {
            if (rank(other) > 0) {
                return true;
            }
        }
        return false;
    }

    /** True when the other side of the floor is lit only by planned ranks, so the player may still switch. */
    public boolean sideSwappable(ProfessionTree tree, ProfessionPerk perk) {
        boolean any = false;
        for (ProfessionPerk other : tree.sideRivals(perk)) {
            if (committedRank(other) > 0) {
                return false;
            }
            any |= pendingRank(other) > 0;
        }
        return any;
    }

    // ------------------------------------------------------------------ planning

    public int pendingCount() {
        return pending.size();
    }

    public List<ProfessionPerk> pending() {
        List<ProfessionPerk> out = new ArrayList<>(pending.size());
        for (Pending p : pending) {
            out.add(p.perk());
        }
        return Collections.unmodifiableList(out);
    }

    /** Pool the last planned rank of this perk will be paid from, or null when none is planned. */
    @Nullable
    public PerkSide pendingSide(ProfessionPerk perk) {
        for (int i = pending.size() - 1; i >= 0; i--) {
            if (pending.get(i).perk().id().equals(perk.id())) {
                return pending.get(i).side();
            }
        }
        return null;
    }

    /** Queues one rank; returns the pool it will be paid from. */
    public PerkSide learn(ProfessionPerk perk) {
        PerkSide side = perk.classChoice() ? TalentRules.classSide(perk.branch()) : payingSide(perk);
        pending.add(new Pending(perk, side));
        return side;
    }

    /**
     * Takes back the last planned rank of this perk, and every planned rank that is no longer possible without it (the
     * server takes a plan whole or not at all, so one orphan would make it refuse everything).
     */
    public boolean unlearn(ProfessionPerk perk) {
        for (int i = pending.size() - 1; i >= 0; i--) {
            if (pending.get(i).perk().id().equals(perk.id())) {
                pending.remove(i);
                replan();
                return true;
            }
        }
        return false;
    }

    /** Plans the same ranks again from the confirmed ones, in an order the server accepts; drops what no longer fits. */
    private void replan() {
        ProfessionTree tree = ProfessionTrees.get(profession);
        if (tree == null || pending.isEmpty()) {
            return;
        }
        List<Pending> left = new ArrayList<>(pending);
        pending.clear();
        boolean moved = true;
        while (moved) {
            moved = false;
            for (var it = left.iterator(); it.hasNext(); ) {
                Pending p = it.next();
                if (canLearnNow(tree, p.perk())) {
                    pending.add(p);
                    it.remove();
                    moved = true;
                }
            }
        }
    }

    /** Puts a plan back exactly as {@link #pending()} gave it. */
    public void restorePlan(List<ProfessionPerk> plan) {
        pending.clear();
        plan.forEach(this::learn);
    }

    /** Drops every planned rank of this perk; returns how many were dropped. */
    public int dropPending(ProfessionPerk perk) {
        int count = 0;
        while (pendingRank(perk) > 0 && unlearn(perk)) {
            count++;
        }
        return count;
    }

    @Nullable
    public ProfessionPerk undo() {
        if (pending.isEmpty()) {
            return null;
        }
        ProfessionPerk last = pending.get(pending.size() - 1).perk();
        unlearn(last);
        return last;
    }

    /**
     * Sends the planned ranks to the server and shows them as learned right away. The server checks them again
     * and answers with the truth, so a refused plan simply disappears from the chart.
     */
    public void commit() {
        if (pending.isEmpty()) {
            return;
        }
        List<String> ids = new ArrayList<>(pending.size());
        for (Pending p : pending) {
            ids.add(p.perk().id());
        }
        send(ProfessionActionPayload.LEARN, ids);
        PerkBranch chosen = chosenClass();
        for (Pending p : pending) {
            spend(p.side(), TalentRules.cost(p.perk(), chosen));
            ranks.merge(p.perk().id(), 1, Integer::sum);
        }
        pending.clear();
    }

    public void discard() {
        pending.clear();
    }

    private void spend(PerkSide side, int cost) {
        if (side == PerkSide.LEFT) {
            spentLeft += cost;
        } else if (side == PerkSide.RIGHT) {
            spentRight += cost;
        }
    }

    // ------------------------------------------------------------------ server sync

    /**
     * Takes the progress the server sent. Planned (not yet confirmed) ranks stay, so experience gained while the
     * chart is open does not wipe the player's plan; a profession that is no longer taken loses its plan.
     */
    public static void applySync(PlayerProfessions data) {
        for (Profession profession : Profession.values()) {
            if (ProfessionTrees.get(profession) == null) {
                continue;
            }
            PlayerProfessions.Entry e = data.get(profession);
            ProfessionProgress p = SESSION.computeIfAbsent(profession, k -> new ProfessionProgress(k, false, 0, 0, 0));
            long before = p.totalXp();
            boolean counted = p.synced && p.chosen && e.chosen();
            p.synced = true;
            p.chosen = e.chosen();
            p.level = e.level();
            p.kept = e.kept();
            p.xp = e.xp();
            p.xpNeeded = e.xpNeeded();
            p.bank = e.bank();
            p.mastered = new Mastered(e.mastery(), e.masteryXp());
            p.ranks.clear();
            p.ranks.putAll(e.ranks());
            p.spentLeft = e.spent(PerkSide.LEFT);
            p.spentRight = e.spent(PerkSide.RIGHT);
            if (counted) {
                p.noteGain(p.totalXp() - before);
            } else {
                p.lastGain = 0;
            }
            if (!p.chosen) {
                p.pending.clear();
            } else {
                p.replan();
            }
        }
    }

    /** Rewards that come within this time of each other are one sum: a run of quick harvests reads as one reward. */
    private static final long GAIN_WINDOW_MS = 5_000L;

    private void noteGain(long delta) {
        if (delta < 0) {
            lastGain = 0; // a respec or an admin command: the old reward says nothing any more
        } else if (delta > 0) {
            long now = net.minecraft.Util.getMillis();
            lastGain = now - lastGainAt <= GAIN_WINDOW_MS ? lastGain + delta : delta;
            lastGainAt = now;
        }
    }

    /**
     * Experience the last reward really added, by what the server says the player has before and after (bonuses and the
     * level cap included); 0 when there was none this session. Shown only on the chart, never while playing.
     */
    public long lastGain() {
        return lastGain;
    }

    /** Forgets everything (on leaving a world): the next world sends its own progress. */
    public static void clear() {
        SESSION.clear();
    }

    /** Empty progress until the server's first sync (or on a server without this mod). */
    private static void emptySession() {
        applySync(new PlayerProfessions());
    }

    private void send(int action, List<String> perks) {
        send(action, perks, ProfessionActionPayload.ANY_XP);
    }

    private void send(int action, List<String> perks, long seenXp) {
        ProfessionActionPayload payload = new ProfessionActionPayload(action, profession.id(), perks, seenXp);
        if (ClientPlayNetworking.canSend(ProfessionActionPayload.TYPE)) {
            ClientPlayNetworking.send(payload);
        }
    }
}
