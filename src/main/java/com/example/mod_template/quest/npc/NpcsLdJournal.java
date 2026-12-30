package com.example.mod_template.quest.npc;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.quest.Mentors;
import com.example.mod_template.quest.Quest;
import com.example.mod_template.quest.QuestConfig;
import com.example.mod_template.quest.QuestLog;
import com.example.mod_template.quest.QuestService;
import com.example.mod_template.quest.QuestView;
import com.example.mod_template.quest.Quests;
import com.example.mod_template.quest.npc.NpcsLdMentors.CoinsGift;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.ledok.npcsld.dialog.DialogGraph;
import net.ledok.npcsld.dialog.ServerLang;
import net.ledok.npcsld.dialog.action.Action;
import net.ledok.npcsld.dialog.action.GiveItemAction;
import net.ledok.npcsld.dialog.action.XpAction;
import net.ledok.npcsld.quest.JournalEntry;
import net.ledok.npcsld.quest.JournalEntry.Status;
import net.ledok.npcsld.quest.QuestJournal;
import net.ledok.npcsld.util.Placeholders;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The mentors' quests in NPCs_LD's journal, its list on the screen and its marks over the mentors. Loaded only when the
 * NPCs_LD at hand has a journal ({@link MentorNpcs#JOURNAL}); with an older one the mod shows its own card.
 */
final class NpcsLdJournal {

    private static final ResourceLocation SOURCE = ModTemplate.id("quests");

    /** What the last list was built from; an equal one would build the same. */
    private record Key(QuestView view, String language, Map<String, Mentors.Seen> mentors, int rules) {
    }

    /** What a dialog gives at the end of a quest: looked up once for each version of the dialog. */
    private record Reward(DialogGraph dialog, List<Action> given) {
    }

    private static final Map<UUID, Key> LAST = new HashMap<>();
    private static final Map<String, Reward> REWARDS = new HashMap<>();
    private static int rules;

    private NpcsLdJournal() {
    }

    static void send(ServerPlayer p, QuestView view) {
        Key key = new Key(view, p.clientInformation().language(), Map.copyOf(Mentors.get(p.server).all()), rules);
        if (!key.equals(LAST.put(p.getUUID(), key))) {
            QuestJournal.set(p, SOURCE, entries(p));
        }
    }

    static void forget(UUID player) {
        LAST.remove(player);
    }

    /** Quests, dialogs or settings may have changed: every list is built anew. */
    static void again() {
        rules++;
        REWARDS.clear();
    }

    private static List<JournalEntry> entries(ServerPlayer p) {
        Map<Profession, List<JournalEntry>> by = new EnumMap<>(Profession.class);
        Map<Profession, Quest> later = new EnumMap<>(Profession.class);
        for (Quest q : Quests.all()) {
            Status status = switch (QuestService.state(p, q)) {
                case HIDDEN, FULL -> null;
                case LATER -> Status.LOCKED;
                case OFFER -> Status.AVAILABLE;
                case ACTIVE -> Status.ACTIVE;
                case READY -> Status.READY;
                case DONE -> Status.COMPLETED;
            };
            if (status == Status.LOCKED) {
                later.merge(q.profession(), q, (a, b) -> SOONER.compare(a, b) <= 0 ? a : b);
            } else if (status != null) {
                by.computeIfAbsent(q.profession(), k -> new ArrayList<>()).add(entry(p, q, status));
            }
        }
        // Of all that is still ahead only the next one is told, and only when there is nothing to do right now.
        later.forEach((profession, q) -> {
            List<JournalEntry> own = by.computeIfAbsent(profession, k -> new ArrayList<>());
            if (own.stream().allMatch(e -> e.status() == Status.COMPLETED)) {
                own.add(entry(p, q, Status.LOCKED));
            }
        });
        PlayerProfessions data = ProfessionService.get(p);
        List<Profession> order = new ArrayList<>(by.keySet());
        order.sort(Comparator.comparing(x -> !data.isChosen(x)));
        List<JournalEntry> out = new ArrayList<>();
        order.forEach(x -> out.addAll(by.get(x)));
        return out;
    }

    private static final Comparator<Quest> SOONER = Comparator.comparingInt(NpcsLdJournal::level)
        .thenComparing(Quest::kind).thenComparingInt(Quest::number);

    /** The level a quest waits for. */
    private static int level(Quest q) {
        List<Integer> gates = QuestConfig.get().gates;
        return q.kind() == Quest.Kind.GATE && q.number() <= gates.size() ? gates.get(q.number() - 1) : Profession.MAX_LEVEL;
    }

    private static JournalEntry entry(ServerPlayer p, Quest q, Status status) {
        Profession of = q.profession();
        Component craft = Component.translatable(of.translationKey());
        QuestLog.Active a = QuestLog.of(p).active(q.id());
        boolean taken = status.taken() && a != null;
        String mentor = taken ? q.mentorOf(a.part()) : status == Status.COMPLETED ? q.mentorOf(q.parts().size() - 1) : q.mentor();
        JournalEntry.Place at = place(p.server, mentor);
        JournalEntry.Builder e = JournalEntry.of(ModTemplate.id(q.id()), new JournalEntry.Category(of.id(), craft,
                new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(of.icon())))), q.title(), status)
            .giver(Quest.mentorName(mentor), at).target(status == Status.READY ? at : null);
        if (taken && a.part() < q.parts().size()) {
            List<Quest.Task> tasks = a.tasks(q);
            for (int i = 0; i < tasks.size(); i++) {
                e.objective(a.text(q, i), QuestService.progress(p, q, a, i), tasks.get(i).count(), QuestService.note(p, q, a, i));
            }
        } else if (status == Status.AVAILABLE) {
            e.objective(Component.translatable("ui.mod_template.quest.see", Quest.mentorName(mentor)), 0, 1);
        }
        e.description(switch (status) {
            case READY, ACTIVE -> taken ? story(p, q, a.part(), true) : Component.empty();
            case COMPLETED -> story(p, q, q.parts().size(), false);
            case AVAILABLE -> Component.translatable("ui.mod_template.journal.offer." + q.kind().name().toLowerCase(java.util.Locale.ROOT), craft);
            case LOCKED -> Component.translatable("ui.mod_template.journal.later", level(q), craft);
        });
        for (Action one : reward(p.server, q)) {
            if (one instanceof GiveItemAction gift) {
                ItemStack stack = new ItemStack(gift.item(), gift.count());
                gift.data().ifPresent(stack::applyComponents);
                e.reward(stack);
            } else if (one instanceof CoinsGift coins) {
                e.note(Component.translatable("ui.mod_template.journal.coins", coins.amount()));
            } else if (one instanceof XpAction xp) {
                e.note(Component.translatable("ui.mod_template.journal.experience", xp.amount()));
            }
        }
        Component opens = opens(q, craft);
        if (opens != null) {
            e.note(opens);
        }
        return e.build();
    }

    /** What the end of a quest opens besides the gifts. */
    @Nullable
    private static Component opens(Quest q, Component craft) {
        List<Integer> gates = QuestConfig.get().gates;
        return switch (q.kind()) {
            case ENTRY -> Component.translatable("ui.mod_template.journal.opens.entry", craft);
            case GATE -> Component.translatable("ui.mod_template.journal.opens.gate",
                q.number() < gates.size() ? gates.get(q.number()) : Profession.MAX_LEVEL);
            case RANK -> Component.translatable("ui.mod_template.journal.opens.rank", q.number());
            case MASTER -> null;
        };
    }

    /** The owner may keep the places to himself: the mark over the mentor's head stays, the way to them is not told. */
    @Nullable
    private static JournalEntry.Place place(MinecraftServer server, String mentor) {
        Mentors.Seen s = Mentors.get(server).all().get(mentor);
        return s == null ? null : new JournalEntry.Place(QuestConfig.get().tellPlaces ? Optional.of(s.pos()) : Optional.empty(),
            Optional.of(s.entity()));
    }

    private static List<Action> reward(MinecraftServer server, Quest q) {
        DialogGraph dialog = NpcsLdDialogs.of(server, q.mentorOf(q.parts().size() - 1));
        Reward known = REWARDS.get(q.id());
        if (known == null || known.dialog != dialog) {
            List<Action> given = NpcsLdDialogs.after(dialog, q.id(), "hand_in", q.parts().size());
            known = new Reward(dialog, given == null ? List.of() : given);
            REWARDS.put(q.id(), known);
        }
        return known.given;
    }

    /** What was said so far, in the player's language: the mentor's hint for this part first, then the story from its start. */
    private static Component story(ServerPlayer p, Quest q, int part, boolean hint) {
        String key = "mod_template." + q.profession().id() + "." + Quest.name(q.kind(), q.number()) + ".";
        List<Component> said = new ArrayList<>();
        if (hint) {
            say(p, key + (part + 1) + ".remind", said);
        }
        pages(p, key + "offer.", said);
        for (int i = 1; i <= part; i++) {
            pages(p, key + i + ".done.", said);
        }
        MutableComponent all = Component.empty();
        for (int i = 0; i < said.size(); i++) {
            all.append(i == 0 ? "" : "\n\n").append(said.get(i));
        }
        return all;
    }

    private static void pages(ServerPlayer p, String key, List<Component> said) {
        for (int i = 1; say(p, key + i, said); i++) {
            // the next page
        }
    }

    private static boolean say(ServerPlayer p, String key, List<Component> said) {
        if (ServerLang.get().lookup(p, key).isEmpty()) {
            return false;
        }
        said.add(Placeholders.apply(Component.literal("{t:" + key + "}"), p, null));
        return true;
    }
}
