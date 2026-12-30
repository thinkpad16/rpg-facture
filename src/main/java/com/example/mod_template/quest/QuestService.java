package com.example.mod_template.quest;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.ether.Ether;
import com.example.mod_template.alchemy.formula.Atlas;
import com.example.mod_template.command.Perms;
import com.example.mod_template.ledger.PlayerLedger;
import com.example.mod_template.profession.Deed;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.profession.TalentRules;
import com.example.mod_template.quest.npc.MentorNpcs;
import com.example.mod_template.royal.Coins;
import com.example.mod_template.royal.MastersConfig;
import com.example.mod_template.research.Research;
import com.example.mod_template.smith.ForgingRecipes;
import com.example.mod_template.smith.SmithData;
import com.example.mod_template.unlock.Unlocks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The mentors' quests on the server: what is offered to whom, what counts, what is taken and given. The dialogs
 * ({@code quest/npc}) and the commands only ask here, so both follow the same rules.
 */
public final class QuestService {

    public enum State {
        /** Switched off, not this player's profession, or its time is past. */
        HIDDEN,
        /** The player is not that far yet. */
        LATER,
        /** Both places for professions are taken (only the entry trial). */
        FULL,
        OFFER, ACTIVE,
        /** Everything of this part is there: talk to the mentor. */
        READY,
        DONE
    }

    /** Who has been told about a finished part or a full bank since they came in. */
    private static final Map<UUID, Set<String>> TOLD = new HashMap<>();
    private static final Map<UUID, QuestView> SENT = new HashMap<>();
    private static final Map<UUID, String> HANDED_IN = new HashMap<>();

    private QuestService() {
    }

    public static void init() {
        QuestLog.init();
        Quests.init();
        QuestConfig.load();
        PayloadTypeRegistry.playS2C().register(QuestView.TYPE, QuestView.CODEC);
        PayloadTypeRegistry.playS2C().register(QuestIds.TYPE, QuestIds.CODEC);
        ServerLifecycleEvents.SERVER_STARTING.register(server -> QuestConfig.load());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            TOLD.clear();
            SENT.clear();
            HANDED_IN.clear();
            Hiding.clear();
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            refreshAll(server);
            server.getPlayerList().getPlayers().forEach(QuestService::sendIds);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer p = handler.getPlayer();
            payOwed(p);
            sendIds(p);
            releaseAll(p);
            refresh(p);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.getPlayer().getUUID();
            TOLD.remove(id);
            SENT.remove(id);
            HANDED_IN.remove(id);
            MentorNpcs.left(id);
            Hiding.leave(id);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((dead, source) -> {
            if (source.getEntity() instanceof ServerPlayer p && dead != p && !ProfessionXp.isMachine(p)) {
                killed(p, dead);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int now = server.getTickCount();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if ((now + p.getId()) % 20 == 0) {
                    second(p);
                }
            }
        });
    }

    // ------------------------------------------------------------------ rules

    private static boolean kindOn(Quest.Kind kind) {
        QuestConfig c = QuestConfig.get();
        return switch (kind) {
            case ENTRY -> c.entry != QuestConfig.Entry.OFF;
            case GATE -> true;
            case RANK -> c.ranks;
            case MASTER -> c.masters;
        };
    }

    /** The chapter whose quest holds the level now, 0 when none does. A chapter nobody wrote holds nobody. */
    public static int blockedBy(PlayerProfessions data, QuestLog log, Profession profession) {
        PlayerProfessions.Entry e = data.get(profession);
        if (!e.chosen() || !QuestConfig.get().covers(profession)) {
            return 0;
        }
        return Gates.blockedBy(e.level(), QuestConfig.get().gates, n -> passed(log, profession, n));
    }

    private static boolean passed(QuestLog log, Profession profession, int chapter) {
        return log.done(Quest.id(profession, Quest.Kind.GATE, chapter))
            || Quests.get(profession, Quest.Kind.GATE, chapter) == null;
    }

    public static int ceiling(ServerPlayer p, Profession profession) {
        QuestConfig c = QuestConfig.get();
        return c.covers(profession) ? Gates.ceiling(ProfessionService.get(p).level(profession), c.gates,
            n -> passed(QuestLog.of(p), profession, n)) : Profession.MAX_LEVEL;
    }

    /** The bank's size where the player's level would stop. */
    public static long bankCap(ServerPlayer p, Profession profession) {
        return Gates.bankCap(ceiling(p, profession), QuestConfig.get().bankLevels);
    }

    /** How much more experience still counts before the next gate and its bank are full. */
    public static long room(ServerPlayer p, Profession profession) {
        int top = ceiling(p, profession);
        long most = top >= Profession.MAX_LEVEL ? PlayerProfessions.cumulativeXp(Profession.MAX_LEVEL, 0)
            : PlayerProfessions.cumulativeXp(top, PlayerProfessions.xpNeededFor(top)) + bankCap(p, profession);
        return Math.max(0, most - ProfessionService.get(p).totalXp(profession));
    }

    /**
     * Whether a trial stands before this profession. Never for one the player already practised: a forgotten profession
     * can be taken up again as before.
     */
    public static boolean entryNeeded(PlayerProfessions data, QuestLog log, Profession profession) {
        QuestConfig c = QuestConfig.get();
        if (!c.covers(profession) || c.entry == QuestConfig.Entry.OFF || data.isChosen(profession)
            || data.get(profession).kept() > 0 || Quests.get(profession, Quest.Kind.ENTRY, 0) == null) {
            return false;
        }
        return (c.entry == QuestConfig.Entry.ALL || !data.chosenProfessions().isEmpty())
            && !log.done(Quest.id(profession, Quest.Kind.ENTRY, 0));
    }

    /** Whether the rank may be taken at the royal table; false while its quest is not done. */
    public static boolean rankOpen(ServerPlayer p, Profession profession, int rank) {
        return !QuestConfig.get().covers(profession) || !QuestConfig.get().ranks
            || Quests.get(profession, Quest.Kind.RANK, rank) == null
            || QuestLog.of(p).done(Quest.id(profession, Quest.Kind.RANK, rank));
    }

    public static State state(ServerPlayer p, Quest q) {
        return state(p, ProfessionService.get(p), QuestLog.of(p), q);
    }

    private static State state(ServerPlayer p, PlayerProfessions data, QuestLog log, Quest q) {
        if (!QuestConfig.get().covers(q.profession()) || !kindOn(q.kind())) {
            return State.HIDDEN;
        }
        PlayerProfessions.Entry e = data.get(q.profession());
        boolean entry = q.kind() == Quest.Kind.ENTRY;
        QuestLog.Active a = log.active(q.id());
        if (a != null) {
            if (entry == e.chosen()) {
                return State.HIDDEN; // took it up another way, or gave it up in the middle: the quest waits
            }
            return ready(p, q, a) ? State.READY : State.ACTIVE;
        }
        if (log.done(q.id())) {
            return State.DONE;
        }
        if (entry) {
            return !entryNeeded(data, log, q.profession()) ? State.HIDDEN
                : data.chosenProfessions().size() >= TalentRules.MAX_PROFESSIONS ? State.FULL : State.OFFER;
        }
        if (!e.chosen()) {
            return State.HIDDEN;
        }
        return switch (q.kind()) {
            case GATE -> {
                int held = blockedBy(data, log, q.profession());
                yield held == q.number() ? State.OFFER
                    : q.number() > Gates.lastAt(e.level(), QuestConfig.get().gates) ? State.LATER : State.HIDDEN;
            }
            case RANK -> e.level() < Profession.MAX_LEVEL || e.mastery() + 1 < q.number() ? State.LATER
                : e.mastery() + 1 == q.number() ? State.OFFER : State.HIDDEN;
            case MASTER -> e.level() < Profession.MAX_LEVEL || q.number() > 1
                && !log.done(Quest.id(q.profession(), Quest.Kind.MASTER, q.number() - 1)) ? State.LATER : State.OFFER;
            case ENTRY -> State.HIDDEN;
        };
    }

    // ------------------------------------------------------------------ tasks

    /** What a task shows: things in the bag for BRING, the counter for the rest. */
    public static int progress(ServerPlayer p, Quest q, QuestLog.Active a, int task) {
        Quest.Task t = a.tasks(q).get(task);
        if (t.type() == Quest.TaskType.BRING) {
            if (waived(t)) {
                return t.count();
            }
            int have = 0;
            for (ItemStack s : p.getInventory().items) {
                have += t.accepts(s) ? s.getCount() : 0;
            }
            for (ItemStack s : p.getInventory().offhand) {
                have += t.accepts(s) ? s.getCount() : 0;
            }
            return Math.min(t.count(), have);
        }
        int made = Math.min(t.count(), a.progress(task));
        return t.type() == Quest.TaskType.FIND && made >= t.count() && !QuestItem.has(p, q, a, task) ? 0 : made;
    }

    private static boolean ready(ServerPlayer p, Quest q, QuestLog.Active a) {
        if (a.part() >= q.parts().size()) {
            return true; // the datapack made the quest shorter
        }
        List<Quest.Task> tasks = a.tasks(q);
        for (int i = 0; i < tasks.size(); i++) {
            if (progress(p, q, a, i) < tasks.get(i).count()) {
                return false;
            }
        }
        return take(p, q, a, true);
    }

    /** The found thing is gone from the bag: the mentor can help. */
    public static boolean lost(ServerPlayer p, Quest q) {
        QuestLog.Active a = QuestLog.of(p).active(q.id());
        if (a == null || a.part() >= q.parts().size()) {
            return false;
        }
        List<Quest.Task> tasks = a.tasks(q);
        for (int i = 0; i < tasks.size(); i++) {
            if (gone(p, q, a, tasks.get(i), i)) {
                return true;
            }
        }
        return false;
    }

    private static boolean gone(ServerPlayer p, Quest q, QuestLog.Active a, Quest.Task t, int i) {
        return t.type() == Quest.TaskType.FIND && a.progress(i) >= t.count() && !QuestItem.has(p, q, a, i);
    }

    /** Takes everything the part asks for, or (dry) only says whether it is all there. */
    private static boolean take(ServerPlayer p, Quest q, QuestLog.Active a, boolean dry) {
        Inventory bag = p.getInventory();
        List<ItemStack> slots = new ArrayList<>(bag.items);
        slots.addAll(bag.offhand);
        int[] left = slots.stream().mapToInt(ItemStack::getCount).toArray();
        List<Quest.Task> tasks = a.tasks(q);
        for (int i = 0; i < tasks.size(); i++) {
            Quest.Task t = tasks.get(i);
            BiPredicate<Quest.Task, ItemStack> fits;
            int need;
            if (t.type() == Quest.TaskType.BRING) {
                fits = Quest.Task::accepts;
                need = waived(t) ? 0 : t.count();
            } else if (t.type() == Quest.TaskType.FIND) {
                int task = i;
                fits = (x, s) -> QuestItem.is(s, p.getUUID(), q, a, task);
                need = 1;
            } else {
                continue;
            }
            for (int s = 0; s < left.length && need > 0; s++) {
                if (left[s] > 0 && fits.test(t, slots.get(s))) {
                    int n = Math.min(need, left[s]);
                    left[s] -= n;
                    need -= n;
                }
            }
            if (need > 0) {
                return false;
            }
        }
        if (!dry) {
            for (int s = 0; s < left.length; s++) {
                slots.get(s).setCount(left[s]);
            }
            bag.setChanged();
            p.inventoryMenu.broadcastChanges();
        }
        return true;
    }

    private interface Match {
        boolean test(Quest.Task task);
    }

    /** Counts what the player did for every task it fits. */
    private static void count(ServerPlayer p, int times, Match match) {
        QuestLog log = QuestLog.of(p);
        if (log.allActive().isEmpty()) {
            return;
        }
        for (Map.Entry<String, QuestLog.Active> one : List.copyOf(log.allActive().entrySet())) {
            Quest q = Quests.get(one.getKey());
            QuestLog.Active a = one.getValue();
            if (q == null || a.part() >= q.parts().size()) {
                continue;
            }
            State state = state(p, q);
            if (state != State.ACTIVE) {
                continue;
            }
            List<Quest.Task> tasks = a.tasks(q);
            for (int i = 0; i < tasks.size(); i++) {
                Quest.Task t = tasks.get(i);
                int before = a.progress(i);
                if (before >= t.count() || !match.test(t) || !t.where().matches(p.serverLevel(), p.blockPosition())) {
                    continue;
                }
                a.progress(i, Math.min(t.count(), before + times));
                if (a.progress(i) >= t.count() && t.type() == Quest.TaskType.FIND) {
                    QuestItem.give(p, q, a, i);
                }
                moved(p, q, a, i);
            }
        }
    }

    public static void deed(ServerPlayer p, Deed deed, int times) {
        count(p, times, t -> (t.type() == Quest.TaskType.DEED || t.type() == Quest.TaskType.FIND)
            && t.deed().isPresent() && t.deed().get() == deed);
    }

    private static void killed(ServerPlayer p, LivingEntity dead) {
        count(p, 1, t -> t.type() == Quest.TaskType.KILL && t.counts(dead.getType()));
    }

    /** A hiding place was opened. */
    static void found(ServerPlayer p, String quest, int task) {
        QuestLog.Active a = QuestLog.of(p).active(quest);
        Quest q = Quests.get(quest);
        if (a == null || q == null || a.part() >= q.parts().size() || task >= a.tasks(q).size()
            || a.progress(task) > 0) {
            return;
        }
        a.progress(task, a.tasks(q).get(task).count());
        a.place(task, null);
        QuestItem.give(p, q, a, task);
        moved(p, q, a, task);
        PlayerLedger.now(p);
    }

    /** Says what moved, over the hotbar; the end of a part in the chat, once. */
    private static void moved(ServerPlayer p, Quest q, QuestLog.Active a, int task) {
        Quest.Task t = a.tasks(q).get(task);
        PlayerLedger.touch(p);
        if (t.count() > 1 || a.progress(task) >= t.count()) {
            p.displayClientMessage(Component.translatable("message.mod_template.quest.progress",
                a.text(q, task), a.progress(task), t.count()).withStyle(ChatFormatting.YELLOW), true);
        }
        refresh(p);
    }

    private static boolean firstTime(ServerPlayer p, String what) {
        return TOLD.computeIfAbsent(p.getUUID(), u -> new HashSet<>()).add(what);
    }

    private static void forgetTold(ServerPlayer p, String start) {
        Set<String> told = TOLD.get(p.getUUID());
        if (told != null) {
            told.removeIf(s -> s.startsWith(start));
        }
    }

    static void second(ServerPlayer p) {
        QuestLog log = QuestLog.of(p);
        if (!log.allActive().isEmpty() && !p.isSpectator() && p.isAlive()) {
            count(p, 1, t -> t.type() == Quest.TaskType.VISIT);
            Hiding.second(p);
            nothingLeft(p);
            tellLost(p);
        }
        if ((p.server.getTickCount() + p.getId()) % 40 == 0) {
            refresh(p);
        }
    }

    /** «Discover something new» when there is nothing new any more would hold the level for ever: it counts as done. */
    private static void nothingLeft(ServerPlayer p) {
        eachActive(p, (q, a, i, t) -> {
            if (t.type() != Quest.TaskType.DEED || a.progress(i) >= t.count() || t.deed().isEmpty() || left(p, t.deed().get())) {
                return;
            }
            a.progress(i, t.count());
            p.sendSystemMessage(Component.translatable("message.mod_template.quest.nothing_left", a.text(q, i)).withStyle(ChatFormatting.YELLOW));
            moved(p, q, a, i);
        });
    }

    private static boolean left(ServerPlayer p, Deed deed) {
        return switch (deed) {
            case RESEARCHED -> Research.anyLeft(p);
            // where the server's rules let no wisps out there is no ether, and no more of what is made of it
            case ETHERS, ELIXIRS, SECRETS -> wisps();
            case SPRINGS -> wisps() && MastersConfig.get().elixirs.springs;
            case LEARNED -> wisps() && Integer.bitCount(Atlas.stones(p)) < Ether.values().length;
            case BLUEPRINTS -> {
                SmithData smith = SmithData.of(p);
                yield ForgingRecipes.SERVER.all().stream().anyMatch(r -> !smith.hasForged(r.id()) && Unlocks.canForge(p, r.result()));
            }
            default -> true;
        };
    }

    /** Nobody is held up for ether, or a drink on it, where the server lets no wisps out. */
    private static boolean waived(Quest.Task t) {
        return !t.items().isEmpty() && !wisps()
            && t.items().stream().allMatch(i -> i.startsWith("mod_template:ether_") || i.equals("#mod_template:ethers") || i.equals("mod_template:elixir"));
    }

    private static boolean wisps() {
        return MastersConfig.get().elixirs.wisps > 0;
    }

    /** Without the thing the task stands open again, but no new one hides anywhere until the mentor hears of it. */
    private static void tellLost(ServerPlayer p) {
        eachActive(p, (q, a, i, t) -> {
            if (gone(p, q, a, t, i) && firstTime(p, q.id() + " lost " + i + "@" + a.mark(i))) {
                p.sendSystemMessage(Component.translatable("message.mod_template.quest.lost",
                    QuestItem.look(q, a.part(), i).getHoverName().copy().withStyle(ChatFormatting.AQUA),
                    Quest.mentorName(q.mentorOf(a.part()))).withStyle(ChatFormatting.YELLOW));
            }
        });
    }

    private interface EachTask {
        void see(Quest q, QuestLog.Active a, int i, Quest.Task t);
    }

    private static void eachActive(ServerPlayer p, EachTask each) {
        for (Map.Entry<String, QuestLog.Active> one : List.copyOf(QuestLog.of(p).allActive().entrySet())) {
            Quest q = Quests.get(one.getKey());
            QuestLog.Active a = one.getValue();
            if (q == null || a.part() >= q.parts().size() || state(p, q) != State.ACTIVE) {
                continue;
            }
            List<Quest.Task> tasks = a.tasks(q);
            for (int i = 0; i < tasks.size(); i++) {
                each.see(q, a, i, tasks.get(i));
            }
        }
    }

    // ------------------------------------------------------------------ what a dialog or a command does

    public static boolean accept(ServerPlayer p, Quest q) {
        if (state(p, q) != State.OFFER) {
            return false;
        }
        QuestLog.of(p).start(q.id());
        changed(p, "accept " + q.id());
        p.sendSystemMessage(Component.translatable("message.mod_template.quest.taken", q.title().withStyle(ChatFormatting.GOLD))
            .withStyle(ChatFormatting.YELLOW));
        sound(p, SoundEvents.BOOK_PAGE_TURN, 1f);
        return true;
    }

    /** The talk that ends a part ({@code part} from 1, 0 for any): takes what was brought and goes on, or ends the quest. */
    public static boolean handIn(ServerPlayer p, Quest q, int part) {
        QuestLog.Active a = QuestLog.of(p).active(q.id());
        if (a == null || part > 0 && a.part() != part - 1 || state(p, q) != State.READY) {
            return false;
        }
        if (a.part() < q.parts().size() && !take(p, q, a, false)) {
            return false;
        }
        next(p, q, a);
        HANDED_IN.put(p.getUUID(), q.id() + "@" + p.server.getTickCount());
        return true;
    }

    /**
     * Whether the quest was handed in just now, in this very moment of the talk. The reward in a dialog asks this, not
     * «is it done»: whatever happens to the quest while the player looks at the page, nothing is given twice.
     */
    public static boolean handedIn(ServerPlayer p, Quest q) {
        return (q.id() + "@" + p.server.getTickCount()).equals(HANDED_IN.get(p.getUUID()));
    }

    private static void next(ServerPlayer p, Quest q, QuestLog.Active a) {
        forgetTold(p, q.id());
        Hiding.leave(p.getUUID());
        if (a.part() + 1 < q.parts().size()) {
            a.part(a.part() + 1);
            changed(p, "part " + (a.part() + 1) + " of " + q.id());
            sound(p, SoundEvents.BOOK_PAGE_TURN, 1f);
        } else {
            finish(p, q);
        }
    }

    /** The end of the story. What is given for it stands in the dialog, right after the talk that ends the quest. */
    private static void finish(ServerPlayer p, Quest q) {
        QuestLog.of(p).finish(q.id(), true);
        p.sendSystemMessage(Component.translatable("message.mod_template.quest.done", q.title().withStyle(ChatFormatting.GOLD))
            .withStyle(ChatFormatting.GREEN));
        sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.7f);
        opened(p, q);
        changed(p, "done " + q.id());
    }

    /** What the end of a quest opens, rewarded or not. */
    private static void opened(ServerPlayer p, Quest q) {
        if (q.kind() == Quest.Kind.ENTRY && ProfessionService.get(p).choose(q.profession())) {
            ProfessionService.changed(p);
            p.sendSystemMessage(Component.translatable("message.mod_template.quest.entered",
                Component.translatable(q.profession().translationKey())).withStyle(ChatFormatting.GREEN));
        }
        releaseAll(p);
    }

    /** «I lost it»: the old one is worth nothing any more and can be found again. */
    public static boolean findAgain(ServerPlayer p, Quest q) {
        QuestLog.Active a = QuestLog.of(p).active(q.id());
        if (a == null || a.part() >= q.parts().size()) {
            return false;
        }
        boolean any = false;
        List<Quest.Task> tasks = a.tasks(q);
        for (int i = 0; i < tasks.size(); i++) {
            Quest.Task t = tasks.get(i);
            if (gone(p, q, a, t, i)) {
                a.newMark(i);
                // half of the work again when it came up during work; a new hiding place otherwise
                a.progress(i, t.hidden() ? 0 : t.count() / 2);
                a.place(i, null);
                any = true;
            }
        }
        if (any) {
            forgetTold(p, q.id());
            changed(p, "lost item of " + q.id());
        }
        return any;
    }

    /** The dialog says what a task (from 1) of the part just taken on is to be. Work already begun is left alone. */
    public static void change(ServerPlayer p, Quest q, int task, Quest.Change change) {
        QuestLog.Active a = QuestLog.of(p).active(q.id());
        if (a != null && task >= 1 && task <= a.tasks(q).size() && a.progress(task - 1) == 0 && a.place(task - 1) == null) {
            a.change(task - 1, change);
            p.setAttached(QuestLog.ATTACHMENT, QuestLog.of(p));
            PlayerLedger.now(p);
            refresh(p);
        }
    }

    public static void coins(ServerPlayer p, long amount) {
        if (amount > 0 && Coins.exist()) {
            Coins.give(p.server, p.getUUID(), p.getGameProfile().getName(), amount, "quests");
            p.sendSystemMessage(Component.translatable("message.mod_template.quest.coins", amount).withStyle(ChatFormatting.GOLD));
        }
    }

    public static void choose(ServerPlayer p, Quest q, String value) {
        QuestLog.of(p).choose(q.id(), value);
        changed(p, "chose " + value + " in " + q.id());
    }

    // ------------------------------------------------------------------ admin

    /** Starts a quest whatever the rules say (the profession must be the player's, except for the entry trial). */
    public static void forceStart(ServerPlayer p, Quest q) {
        forgetTold(p, q.id());
        Hiding.leave(p.getUUID());
        MentorNpcs.tasks(p.server, q, QuestLog.of(p).start(q.id()));
        changed(p, "admin start " + q.id());
    }

    /** Ends the current part as if everything had been brought. False when the quest is not under way. */
    public static boolean forcePart(ServerPlayer p, Quest q) {
        QuestLog.Active a = QuestLog.of(p).active(q.id());
        if (a == null) {
            return false;
        }
        boolean last = a.part() + 1 >= q.parts().size();
        next(p, q, a);
        if (last) {
            MentorNpcs.reward(p, q, false);
        } else {
            MentorNpcs.tasks(p.server, q, a);
            changed(p, "admin step " + q.id());
        }
        return true;
    }

    public static void forceDone(ServerPlayer p, Quest q, boolean reward) {
        forgetTold(p, q.id());
        Hiding.leave(p.getUUID());
        if (reward) {
            finish(p, q);
            MentorNpcs.reward(p, q, false);
        } else {
            QuestLog.of(p).finish(q.id(), false);
            opened(p, q);
            changed(p, "admin unlock " + q.id());
        }
    }

    public static void reset(ServerPlayer p, @Nullable Quest q) {
        Hiding.leave(p.getUUID());
        TOLD.remove(p.getUUID());
        if (q == null) {
            QuestLog.of(p).clear();
        } else {
            QuestLog.of(p).forget(q.id());
        }
        changed(p, "admin reset " + (q == null ? "all" : q.id()));
    }

    // ------------------------------------------------------------------ keeping everybody up to date

    /** Pays banked experience wherever nothing holds the level any more. */
    public static void releaseAll(ServerPlayer p) {
        for (Profession profession : ProfessionService.get(p).chosenProfessions()) {
            ProfessionXp.release(p, profession);
        }
    }

    /** After a setting changed: whoever is free now moves on at once. */
    public static void refreshAll(MinecraftServer server) {
        MentorNpcs.changed();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            releaseAll(p);
            refresh(p);
        }
    }

    private static void changed(ServerPlayer p, String what) {
        p.setAttached(QuestLog.ATTACHMENT, QuestLog.of(p));
        PlayerLedger.event(p, what);
        PlayerLedger.now(p);
        refresh(p);
    }

    /** Told once at the gate, and once more when nothing more fits into the bank. */
    public static void atGate(ServerPlayer p, Profession profession, boolean bankFull) {
        int chapter = blockedBy(ProfessionService.get(p), QuestLog.of(p), profession);
        Quest q = chapter == 0 ? null : Quests.get(profession, Quest.Kind.GATE, chapter);
        if (q == null || !firstTime(p, (bankFull ? "full " : "gate ") + q.id())) {
            return;
        }
        p.sendSystemMessage(Component.translatable(bankFull ? "message.mod_template.quest.bank_full"
                : "message.mod_template.quest.gate", Component.translatable(profession.translationKey()),
            Quest.mentorName(q.mentor())).withStyle(ChatFormatting.GOLD));
    }

    /** Sends the player what their profession menu shows, if it is not what they already have. */
    public static void refresh(ServerPlayer p) {
        if (p.hasDisconnected() || !ServerPlayNetworking.canSend(p, QuestView.TYPE)) {
            return;
        }
        QuestView view = view(p);
        if (!view.equals(SENT.put(p.getUUID(), view))) {
            ServerPlayNetworking.send(p, view);
        }
        MentorNpcs.journal(p, view);
        for (QuestView.Line l : view.lines()) {
            if (l.ready() && firstTime(p, l.quest() + " ready")) {
                p.sendSystemMessage(Component.translatable("message.mod_template.quest.ready", l.title(), l.mentor())
                    .withStyle(ChatFormatting.GREEN));
                sound(p, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f);
            }
        }
    }

    /** A grey line under a task: where its thing hides, or that it is lost; empty for none. */
    public static Component note(ServerPlayer p, Quest q, QuestLog.Active a, int i) {
        Quest.Task t = a.tasks(q).get(i);
        if (gone(p, q, a, t, i)) {
            return Component.translatable("ui.mod_template.quest.lost", Quest.mentorName(q.mentorOf(a.part())));
        }
        if (!t.hidden() || a.progress(i) > 0) {
            return Component.empty();
        }
        return a.place(i) != null ? Component.translatable("ui.mod_template.quest.hidden_near")
            : Component.translatable("ui.mod_template.quest.hidden", QuestConfig.get().findDistance);
    }

    private static QuestView view(ServerPlayer p) {
        PlayerProfessions data = ProfessionService.get(p);
        QuestLog log = QuestLog.of(p);
        List<QuestView.Line> lines = new ArrayList<>();
        List<String> entry = new ArrayList<>();
        List<String> held = new ArrayList<>();
        List<String> ranks = new ArrayList<>();
        for (Profession profession : Profession.values()) {
            if (entryNeeded(data, log, profession)) {
                entry.add(profession.id());
            }
            if (blockedBy(data, log, profession) > 0) {
                held.add(profession.id());
            }
            int rank = data.get(profession).mastery() + 1;
            if (data.isChosen(profession) && !rankOpen(p, profession, rank)) {
                ranks.add(profession.id());
            }
        }
        for (Quest q : Quests.all()) {
            State state = state(p, data, log, q);
            if (state != State.OFFER && state != State.ACTIVE && state != State.READY) {
                continue;
            }
            QuestLog.Active a = log.active(q.id());
            List<QuestView.Task> tasks = new ArrayList<>();
            if (a != null && a.part() < q.parts().size()) {
                List<Quest.Task> all = a.tasks(q);
                for (int i = 0; i < all.size(); i++) {
                    tasks.add(new QuestView.Task(a.text(q, i), progress(p, q, a, i), all.get(i).count(), note(p, q, a, i)));
                }
            }
            String mentor = a == null ? q.mentor() : q.mentorOf(a.part());
            lines.add(new QuestView.Line(q.id(), q.profession().id(), q.title(), Quest.mentorName(mentor),
                QuestConfig.get().tellPlaces ? Mentors.get(p.server).where(mentor) : "", a != null, state == State.READY, tasks));
        }
        return new QuestView(entry, held, ranks, lines);
    }

    /**
     * The server went down after a quest was handed in but before the player's bag was saved: the ledger knows of the
     * quest, the bag does not. Whatever the bag is missing is given again (coins are kept by the bank itself).
     */
    public static void restored(ServerPlayer p, QuestLog bagKnows) {
        QuestLog log = QuestLog.of(p);
        for (Map.Entry<String, Boolean> d : log.allDone().entrySet()) {
            Quest q = Quests.get(d.getKey());
            if (d.getValue() && q != null && !bagKnows.rewarded(d.getKey()) && !log.owed().contains(d.getKey())) {
                MentorNpcs.reward(p, q, true);
                PlayerLedger.event(p, "reward given again: " + d.getKey());
            }
        }
        log.allActive().forEach((id, a) -> {
            Quest q = Quests.get(id);
            if (q == null || a.part() >= q.parts().size()) {
                return;
            }
            QuestLog.Active old = bagKnows.active(id);
            List<Quest.Task> tasks = a.tasks(q);
            for (int i = 0; i < tasks.size(); i++) {
                boolean knew = old != null && old.part() == a.part() && old.progress(i) >= tasks.get(i).count();
                if (!knew && gone(p, q, a, tasks.get(i), i)) {
                    QuestItem.give(p, q, a, i);
                }
            }
        });
    }

    private static void sendIds(ServerPlayer p) {
        if (ServerPlayNetworking.canSend(p, QuestIds.TYPE) && Perms.has(p.createCommandSourceStack(), "profession.quests", 2)) {
            ServerPlayNetworking.send(p, new QuestIds(Quests.ids()));
        }
    }

    /** Rewards of quests an admin finished while the player was away. */
    private static void payOwed(ServerPlayer p) {
        QuestLog log = QuestLog.of(p);
        for (String id : List.copyOf(log.owed())) {
            Quest q = Quests.get(id);
            if (q == null || !MentorNpcs.PRESENT) {
                continue; // waits until the quest and the mentors are back
            }
            log.paid(id);
            changed(p, "reward while away: " + id);
            MentorNpcs.reward(p, q, false);
        }
    }

    private static void sound(ServerPlayer p, SoundEvent sound, float volume) {
        p.playNotifySound(sound, SoundSource.PLAYERS, volume, 1f);
    }
}
