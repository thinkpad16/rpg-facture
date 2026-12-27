package com.example.mod_template.command;

import com.example.mod_template.ledger.PlayerLedger;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.quest.Gates;
import com.example.mod_template.quest.Mentors;
import com.example.mod_template.quest.Quest;
import com.example.mod_template.quest.QuestCheck;
import com.example.mod_template.quest.QuestConfig;
import com.example.mod_template.quest.QuestLog;
import com.example.mod_template.quest.QuestService;
import com.example.mod_template.quest.Quests;
import com.example.mod_template.quest.npc.MentorNpcs;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The owner's tools for the mentors' quests, under {@code /profession}: {@code quests} (switches and numbers),
 * {@code quest} (one player's quests), {@code bank}, {@code npc}, {@code offline} and {@code data}. Players who are away
 * can be changed too: the change waits for them in the ledger. The whole list is in {@code docs/QUESTS_UK.md}.
 */
public final class QuestCommand {

    /** What a command does to a player: here, or in the record of one who is away. False: it did not fit. */
    private interface Here {
        boolean apply(ServerPlayer player);
    }

    private interface Away {
        boolean apply(UUID id, String name, PlayerLedger.Record record);
    }

    private QuestCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("profession").requires(Perms.node("profession", 2))
            .then(quests()).then(quest()).then(bank()).then(npc()).then(offline()).then(data()));
    }

    // ------------------------------------------------------------------ quests: switches and numbers

    private static LiteralArgumentBuilder<CommandSourceStack> quests() {
        return literal("quests")
            .executes(QuestCommand::status)
            .then(Commands.literal("status").executes(QuestCommand::status))
            .then(Commands.literal("on").executes(ctx -> {
                if (!MentorNpcs.PRESENT) {
                    bad(ctx, "Мод NPCs_LD не встановлено: гравцям не буде з ким говорити, тому квести не ввімкнено");
                    return 0;
                }
                List<String> missing = missingMentors(ctx.getSource().getServer());
                int done = set(ctx, c -> c.enabled = true, "Квести наставників увімкнено");
                if (!missing.isEmpty()) {
                    bad(ctx, "Ще не поставлено: " + String.join(", ", missing) + ". Команда: /profession npc spawn <наставник>");
                }
                return done;
            }))
            .then(Commands.literal("off").executes(ctx -> set(ctx, c -> c.enabled = false,
                "Квести вимкнено: пороги не діють, запаси досвіду виплачено, хід квестів збережено")))
            .then(Commands.literal("gates").executes(ctx -> say(ctx, "Пороги: " + gates()))
                .then(Commands.literal("default").executes(ctx -> set(ctx, c -> c.gates = new ArrayList<>(QuestConfig.DEFAULT_GATES),
                    "Пороги повернуто до звичайних")))
                .then(Commands.literal("set").then(Commands.argument("levels", StringArgumentType.greedyString())
                    .suggests((ctx, b) -> SharedSuggestionProvider.suggest(List.of("5 20 40 60 80", "20 40 60 80", "5 25 45 65 85"), b))
                    .executes(QuestCommand::setGates))))
            .then(Commands.literal("entry").executes(ctx -> say(ctx, "Вступний квест: " + entryWord(QuestConfig.get().entry)))
                .then(Commands.literal("off").executes(ctx -> set(ctx, c -> c.entry = QuestConfig.Entry.OFF, "Професію беруть без квесту")))
                .then(Commands.literal("second").executes(ctx -> set(ctx, c -> c.entry = QuestConfig.Entry.SECOND, "Квест потрібен лише для другої професії")))
                .then(Commands.literal("all").executes(ctx -> set(ctx, c -> c.entry = QuestConfig.Entry.ALL, "Квест потрібен для обох професій"))))
            .then(Commands.literal("bank").then(Commands.argument("levels", IntegerArgumentType.integer(0, 20))
                .executes(ctx -> {
                    int n = IntegerArgumentType.getInteger(ctx, "levels");
                    return set(ctx, c -> c.bankLevels = n, "Запас досвіду на порозі: до " + n + " рівнів уперед");
                })))
            .then(onOff("ranks", on -> QuestConfig.get().ranks = on, "Квести перед рангами майстерності"))
            .then(onOff("masters", on -> QuestConfig.get().masters = on, "Історії вищих майстрів після 100 рівня"))
            .then(onOff("places", on -> QuestConfig.get().tellPlaces = on, "Координати наставників у меню професій"))
            .then(Commands.literal("profession").then(profession().then(Commands.argument("on", BoolArgumentType.bool())
                .executes(ctx -> {
                    Profession p = profession(ctx);
                    if (p == null) {
                        return 0;
                    }
                    boolean on = BoolArgumentType.getBool(ctx, "on");
                    return set(ctx, c -> {
                        c.without.remove(p.id());
                        if (!on) {
                            c.without.add(p.id());
                        }
                    }, p.defaultName() + ": квести " + (on ? "увімкнено" : "вимкнено"));
                }))))
            .then(Commands.literal("distance").then(Commands.argument("blocks", IntegerArgumentType.integer(0, 5000))
                .executes(ctx -> {
                    int n = IntegerArgumentType.getInteger(ctx, "blocks");
                    return set(ctx, c -> c.findDistance = n, "Схованки з'являються не ближче " + n + " блоків від спавну");
                })))
            .then(Commands.literal("backups").then(Commands.argument("keep", IntegerArgumentType.integer(1, 365))
                .then(Commands.argument("hours", IntegerArgumentType.integer(1, 168)).executes(ctx -> {
                    int keep = IntegerArgumentType.getInteger(ctx, "keep");
                    int hours = IntegerArgumentType.getInteger(ctx, "hours");
                    return set(ctx, c -> {
                        c.backupsKept = keep;
                        c.backupEveryHours = hours;
                    }, "Копія кожні " + hours + " год., зберігається останніх: " + keep);
                }))))
            .then(Commands.literal("reload").executes(ctx -> {
                if (!QuestConfig.load()) {
                    bad(ctx, "config/mod_template_quests.json має помилку, діють попередні налаштування");
                    return 0;
                }
                QuestService.refreshAll(ctx.getSource().getServer());
                return say(ctx, "Налаштування перечитано. Самі квести перечитує /reload");
            }))
            .then(Commands.literal("check").executes(QuestCommand::check))
            .then(Commands.literal("stuck").executes(QuestCommand::stuck))
            .then(Commands.literal("list").executes(ctx -> list(ctx, null))
                .then(profession().executes(ctx -> list(ctx, profession(ctx)))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> onOff(String name, Consumer<Boolean> setting, String what) {
        return Commands.literal(name)
            .then(Commands.literal("on").executes(ctx -> set(ctx, c -> setting.accept(true), what + ": увімкнено")))
            .then(Commands.literal("off").executes(ctx -> set(ctx, c -> setting.accept(false), what + ": вимкнено")));
    }

    private static int set(CommandContext<CommandSourceStack> ctx, Consumer<QuestConfig> change, String said) {
        change.accept(QuestConfig.get());
        QuestConfig.save();
        PlayerLedger.event("[" + ctx.getSource().getTextName() + "]", said);
        QuestService.refreshAll(ctx.getSource().getServer());
        ctx.getSource().sendSuccess(() -> Component.literal(said).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setGates(CommandContext<CommandSourceStack> ctx) {
        List<Integer> levels = new ArrayList<>();
        for (String s : StringArgumentType.getString(ctx, "levels").trim().split("[\\s,;]+")) {
            try {
                levels.add(Integer.parseInt(s));
            } catch (NumberFormatException e) {
                bad(ctx, "«" + s + "» не є рівнем. Приклад: /profession quests gates set 5 20 40 60 80");
                return 0;
            }
        }
        List<Integer> clean = QuestConfig.cleanGates(levels);
        if (clean.isEmpty()) {
            bad(ctx, "Пороги мають бути від 1 до 99. Щоб прибрати їх зовсім: /profession quests off");
            return 0;
        }
        int done = set(ctx, c -> c.gates = clean, "Пороги: " + clean);
        for (Profession p : Profession.values()) {
            for (int n = 1; n <= clean.size(); n++) {
                if (Quests.get(p, Quest.Kind.GATE, n) == null) {
                    bad(ctx, p.defaultName() + ": для " + n + "-го порога (рівень " + clean.get(n - 1) + ") квесту немає, цей поріг не тримає");
                }
            }
        }
        return done;
    }

    private static int status(CommandContext<CommandSourceStack> ctx) {
        QuestConfig c = QuestConfig.get();
        head(ctx, "Квести наставників: " + (c.paused() ? "на паузі, бо немає мода NPCs_LD (пороги відкриті)" : c.enabled ? "увімкнено" : "вимкнено"));
        say(ctx, "Пороги: " + gates() + " · запас досвіду: " + c.bankLevels + " рівн.");
        say(ctx, "Вступ: " + entryWord(c.entry) + " · ранги: " + yes(c.ranks) + " · вищі майстри: " + yes(c.masters));
        say(ctx, "Без квестів: " + (c.without.isEmpty() ? "немає таких професій" : String.join(", ", c.without)));
        say(ctx, "Схованки: від " + c.findDistance + " блоків від спавну · координати в меню: " + yes(c.tellPlaces));
        say(ctx, "Копії: кожні " + c.backupEveryHours + " год., останніх " + c.backupsKept + ", зараз є " + PlayerLedger.backups().size());
        say(ctx, "Завантажено квестів: " + Quests.all().size() + " · NPCs_LD: " + (MentorNpcs.PRESENT ? "є" : "немає"));
        List<String> missing = missingMentors(ctx.getSource().getServer());
        say(ctx, missing.isEmpty() ? "Усіх наставників поставлено" : "Не поставлено: " + String.join(", ", missing));
        return 1;
    }

    private static List<String> missingMentors(MinecraftServer server) {
        return Quests.mentors().stream().filter(m -> !Mentors.get(server).all().containsKey(m)).toList();
    }

    private static int check(CommandContext<CommandSourceStack> ctx) {
        List<String> faults = QuestCheck.faults(ctx.getSource().getServer());
        if (faults.isEmpty()) {
            return say(ctx, "Перевірено квестів: " + Quests.all().size() + ". Помилок немає");
        }
        faults.forEach(f -> bad(ctx, f));
        return 0;
    }

    private static int list(CommandContext<CommandSourceStack> ctx, Profession only) {
        int n = 0;
        for (Quest q : Quests.all()) {
            if (only == null || q.profession() == only) {
                MutableComponent line = Component.literal(q.id() + " · ").append(q.title()).append(" · ").append(Quest.mentorName(q.mentor()));
                ctx.getSource().sendSuccess(() -> line, false);
                n++;
            }
        }
        return n;
    }

    /** Everybody who stands at a gate, here or away, with how full their bank is. */
    private static int stuck(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer server = ctx.getSource().getServer();
        int n = 0;
        for (Map.Entry<UUID, String> one : PlayerLedger.known().entrySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(one.getKey());
            PlayerLedger.Record r = p != null ? new PlayerLedger.Record(ProfessionService.get(p), QuestLog.of(p)) : PlayerLedger.peek(one.getKey());
            if (r == null) {
                continue;
            }
            for (Profession profession : r.professions().chosenProfessions()) {
                int chapter = QuestService.blockedBy(r.professions(), r.quests(), profession);
                if (chapter > 0) {
                    String id = Quest.id(profession, Quest.Kind.GATE, chapter);
                    say(ctx, one.getValue() + (p != null ? "" : " (не в грі)") + ": " + profession.defaultName() + " "
                        + r.professions().level(profession) + " · " + (r.quests().active(id) != null ? "виконує " : "ще не взяв ") + id
                        + " · запас " + r.professions().get(profession).bank());
                    n++;
                }
            }
        }
        return n == 0 ? say(ctx, "На порогах нікого немає") : n;
    }

    // ------------------------------------------------------------------ quest: one player

    private static LiteralArgumentBuilder<CommandSourceStack> quest() {
        return literal("quest")
            .then(Commands.literal("show").then(players().executes(QuestCommand::showQuests)))
            .then(Commands.literal("start").then(players().then(questArg().executes(ctx -> onQuest(ctx, "почато квест",
                (p, q) -> {
                    if ((q.kind() == Quest.Kind.ENTRY) == ProfessionService.get(p).isChosen(q.profession())) {
                        return false;
                    }
                    QuestService.forceStart(p, q);
                    return true;
                }, (id, r, q) -> {
                    if ((q.kind() == Quest.Kind.ENTRY) == r.professions().isChosen(q.profession())) {
                        return false;
                    }
                    MentorNpcs.tasks(ctx.getSource().getServer(), q, r.quests().start(q.id()));
                    return true;
                })))))
            .then(Commands.literal("step").then(players().then(questArg().executes(ctx -> onQuest(ctx, "зараховано частину квесту",
                QuestService::forcePart, (id, r, q) -> {
                    QuestLog.Active a = r.quests().active(q.id());
                    if (a == null) {
                        return false;
                    }
                    if (a.part() + 1 < q.parts().size()) {
                        a.part(a.part() + 1);
                        MentorNpcs.tasks(ctx.getSource().getServer(), q, a);
                    } else {
                        awayDone(r, q, true);
                    }
                    return true;
                })))))
            .then(Commands.literal("complete").then(players().then(questArg().executes(ctx -> onQuest(ctx, "завершено квест (з нагородою)",
                (p, q) -> {
                    QuestService.forceDone(p, q, true);
                    return true;
                }, (id, r, q) -> {
                    awayDone(r, q, true);
                    return true;
                })))))
            .then(Commands.literal("unlock").then(players().then(questArg().executes(ctx -> onQuest(ctx, "відкрито без нагороди",
                (p, q) -> {
                    QuestService.forceDone(p, q, false);
                    return true;
                }, (id, r, q) -> {
                    awayDone(r, q, false);
                    return true;
                })))))
            .then(Commands.literal("found").then(players().then(questArg().executes(ctx -> onQuest(ctx, "дозволено шукати річ знову",
                QuestService::findAgain, (id, r, q) -> false)))))
            .then(Commands.literal("reset").then(players().then(Commands.literal("all").executes(ctx -> each(ctx, "скинуто всі квести",
                p -> {
                    QuestService.reset(p, null);
                    return true;
                }, (id, name, r) -> {
                    r.quests().clear();
                    return true;
                }))).then(questArg().executes(ctx -> onQuest(ctx, "скинуто квест",
                (p, q) -> {
                    QuestService.reset(p, q);
                    return true;
                }, (id, r, q) -> r.quests().forget(q.id()))))));
    }

    private interface HereQuest {
        boolean apply(ServerPlayer p, Quest q);
    }

    private interface AwayQuest {
        boolean apply(UUID id, PlayerLedger.Record r, Quest q);
    }

    private static int onQuest(CommandContext<CommandSourceStack> ctx, String what, HereQuest here, AwayQuest away) throws CommandSyntaxException {
        String id = ResourceLocationArgument.getId(ctx, "quest").getPath();
        Quest q = Quests.get(id);
        if (q == null) {
            bad(ctx, "Квесту «" + id + "» немає. Список: /profession quests list");
            return 0;
        }
        return each(ctx, what + " " + id, p -> here.apply(p, q), (uuid, name, r) -> away.apply(uuid, r, q));
    }

    /** The reward comes when the player does. */
    private static void awayDone(PlayerLedger.Record r, Quest q, boolean reward) {
        r.quests().finish(q.id(), reward);
        if (q.kind() == Quest.Kind.ENTRY) {
            r.professions().choose(q.profession());
        }
        if (reward) {
            r.quests().owe(q.id());
        }
    }

    private static int showQuests(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        int n = 0;
        for (GameProfile who : GameProfileArgument.getGameProfiles(ctx, "players")) {
            ServerPlayer p = ctx.getSource().getServer().getPlayerList().getPlayer(who.getId());
            PlayerLedger.Record r = p != null ? new PlayerLedger.Record(ProfessionService.get(p), QuestLog.of(p)) : PlayerLedger.peek(who.getId());
            if (r == null) {
                bad(ctx, who.getName() + ": запису ще немає");
                continue;
            }
            head(ctx, who.getName() + (p != null ? "" : " (не в грі)"));
            for (Profession profession : r.professions().chosenProfessions()) {
                PlayerProfessions.Entry e = r.professions().get(profession);
                int chapter = QuestService.blockedBy(r.professions(), r.quests(), profession);
                say(ctx, profession.defaultName() + " " + e.level() + " · " + e.xp() + "/" + e.xpNeeded() + " · запас " + e.bank()
                    + (chapter > 0 ? " · тримає " + Quest.id(profession, Quest.Kind.GATE, chapter) : ""));
            }
            r.quests().allActive().forEach((id, a) -> {
                Quest q = Quests.get(id);
                say(ctx, "▶ " + id + " · частина " + (a.part() + 1) + (q == null ? " (такого квесту вже немає)" : "/" + q.parts().size()));
                if (q != null && a.part() < q.parts().size()) {
                    List<Quest.Task> tasks = a.tasks(q);
                    for (int i = 0; i < tasks.size(); i++) {
                        int have = p != null ? QuestService.progress(p, q, a, i) : a.progress(i);
                        GlobalPos place = a.place(i);
                        MutableComponent line = Component.literal("    ").append(a.text(q, i)).append(" — " + have + "/" + tasks.get(i).count()
                            + (place == null ? "" : " · схованка " + place.pos().toShortString()));
                        ctx.getSource().sendSuccess(() -> line.withStyle(ChatFormatting.GRAY), false);
                    }
                }
            });
            say(ctx, "Виконано: " + (r.quests().allDone().isEmpty() ? "—" : String.join(", ", r.quests().allDone().keySet())));
            n++;
        }
        return n;
    }

    // ------------------------------------------------------------------ bank

    private static LiteralArgumentBuilder<CommandSourceStack> bank() {
        return literal("bank")
            .then(Commands.literal("set").then(players().then(profession().then(Commands.argument("amount", LongArgumentType.longArg(0))
                .executes(ctx -> {
                    long n = LongArgumentType.getLong(ctx, "amount");
                    return onProfession(ctx, "запас досвіду: " + n, (d, p) -> {
                        d.setBank(p, n);
                        return d.isChosen(p);
                    });
                })))))
            .then(Commands.literal("clear").then(players().then(profession().executes(ctx -> onProfession(ctx, "запас досвіду очищено", (d, p) -> {
                d.setBank(p, 0);
                return d.isChosen(p);
            })))))
            .then(Commands.literal("pay").then(players().then(profession().executes(ctx -> onProfession(ctx, "запас виплачено повз поріг", (d, p) -> {
                d.addXp(p, 0);
                return d.isChosen(p);
            })))));
    }

    private interface Change {
        boolean apply(PlayerProfessions data, Profession profession);
    }

    private static int onProfession(CommandContext<CommandSourceStack> ctx, String what, Change change) throws CommandSyntaxException {
        Profession profession = profession(ctx);
        if (profession == null) {
            return 0;
        }
        return each(ctx, profession.defaultName() + ", " + what, p -> {
            boolean done = change.apply(ProfessionService.get(p), profession);
            ProfessionService.changed(p);
            QuestService.releaseAll(p);
            QuestService.refresh(p);
            return done;
        }, (id, name, r) -> change.apply(r.professions(), profession));
    }

    // ------------------------------------------------------------------ offline: the old commands for anybody

    private static LiteralArgumentBuilder<CommandSourceStack> offline() {
        return literal("offline")
            .then(Commands.literal("setlevel").then(players().then(profession().then(
                Commands.argument("level", IntegerArgumentType.integer(0, Profession.MAX_LEVEL)).executes(ctx -> {
                    int level = IntegerArgumentType.getInteger(ctx, "level");
                    return onProfession(ctx, "рівень " + level, (d, p) -> {
                        if (level > 0 && !d.isChosen(p) && !d.choose(p)) {
                            return false;
                        }
                        d.setLevel(p, level);
                        return true;
                    });
                })))))
            .then(Commands.literal("addxp").then(players().then(profession().then(
                Commands.argument("amount", IntegerArgumentType.integer(1)).executes(ctx -> {
                    int n = IntegerArgumentType.getInteger(ctx, "amount");
                    return onProfession(ctx, "додано досвіду " + n, (d, p) -> {
                        d.addXp(p, n);
                        return d.isChosen(p);
                    });
                })))))
            .then(Commands.literal("choose").then(players().then(profession().executes(ctx -> onProfession(ctx, "професію дано", PlayerProfessions::choose)))))
            .then(Commands.literal("abandon").then(players().then(profession().executes(ctx -> onProfession(ctx, "професію забрано", PlayerProfessions::abandon)))))
            .then(Commands.literal("mastery").then(players().then(profession().then(
                Commands.argument("rank", IntegerArgumentType.integer(0, PlayerProfessions.MAX_MASTERY)).executes(ctx -> {
                    int rank = IntegerArgumentType.getInteger(ctx, "rank");
                    return onProfession(ctx, "ранг майстерності " + rank, (d, p) -> d.setMastery(p, rank));
                })))));
    }

    // ------------------------------------------------------------------ npc

    private static LiteralArgumentBuilder<CommandSourceStack> npc() {
        return literal("npc")
            .then(Commands.literal("list").executes(ctx -> {
                Map<String, Mentors.Seen> seen = Mentors.get(ctx.getSource().getServer()).all();
                for (String m : Quests.mentors()) {
                    Mentors.Seen s = seen.get(m);
                    MutableComponent line = Component.literal(m + " · ").append(Quest.mentorName(m)).append(s == null ? " · не поставлено"
                        : " · " + s.pos().pos().toShortString() + " · " + s.pos().dimension().location());
                    ctx.getSource().sendSuccess(() -> line, false);
                }
                return Quests.mentors().size();
            }))
            .then(Commands.literal("spawn").then(mentor().executes(ctx -> spawn(ctx, ctx.getSource().getPosition()))
                .then(Commands.argument("pos", Vec3Argument.vec3()).executes(ctx -> spawn(ctx, Vec3Argument.getVec3(ctx, "pos"))))))
            .then(Commands.literal("tp").then(mentor().executes(ctx -> {
                Mentors.Seen s = Mentors.get(ctx.getSource().getServer()).all().get(StringArgumentType.getString(ctx, "mentor"));
                ServerLevel level = s == null ? null : ctx.getSource().getServer().getLevel(s.pos().dimension());
                if (level == null) {
                    bad(ctx, "Цього наставника ще не поставлено");
                    return 0;
                }
                Vec3 at = Vec3.atBottomCenterOf(s.pos().pos());
                ServerPlayer p = ctx.getSource().getPlayerOrException();
                p.teleportTo(level, at.x, at.y, at.z, p.getYRot(), p.getXRot());
                return 1;
            })))
            .then(Commands.literal("remove").then(mentor().executes(ctx -> {
                String m = StringArgumentType.getString(ctx, "mentor");
                MinecraftServer server = ctx.getSource().getServer();
                Mentors.Seen s = Mentors.get(server).all().get(m);
                ServerLevel level = s == null ? null : server.getLevel(s.pos().dimension());
                if (level == null) {
                    bad(ctx, "Цього наставника не поставлено");
                    return 0;
                }
                level.getChunk(s.pos().pos()); // loads it, so the mentor is there to be removed
                Entity e = MentorNpcs.find(server, m);
                if (e == null) {
                    bad(ctx, "Наставника не видно. Підійди до нього (" + s.pos().pos().toShortString() + ") і повтори");
                    return 0;
                }
                e.discard();
                Mentors.get(server).forget(m);
                QuestService.refreshAll(server);
                return say(ctx, "Наставника прибрано: " + m);
            })));
    }

    private static int spawn(CommandContext<CommandSourceStack> ctx, Vec3 pos) {
        String mentor = StringArgumentType.getString(ctx, "mentor");
        if (!MentorNpcs.PRESENT) {
            bad(ctx, "Мод NPCs_LD не встановлено");
            return 0;
        }
        if (MentorNpcs.find(ctx.getSource().getServer(), mentor) != null) {
            bad(ctx, "Цей наставник уже стоїть. Спершу: /profession npc remove " + mentor);
            return 0;
        }
        Entity e = MentorNpcs.spawn(ctx.getSource().getLevel(), mentor, pos, ctx.getSource().getRotation().y);
        if (e == null) {
            bad(ctx, "Немає такого наставника: " + mentor);
            return 0;
        }
        QuestService.refreshAll(ctx.getSource().getServer());
        ctx.getSource().sendSuccess(() -> Component.literal("Поставлено: ").append(e.getName())
            .append(". Присядь і натисни на нього ПКМ, щоб змінити вигляд чи слова"), true);
        return 1;
    }

    // ------------------------------------------------------------------ data

    private static LiteralArgumentBuilder<CommandSourceStack> data() {
        return Commands.literal("data").requires(Perms.node("profession.data", 3))
            .then(Commands.literal("save").executes(ctx -> {
                PlayerLedger.saveAll(ctx.getSource().getServer());
                return say(ctx, "Прогрес усіх гравців записано на диск");
            }))
            .then(Commands.literal("backup").executes(ctx -> {
                MinecraftServer server = ctx.getSource().getServer();
                PlayerLedger.saveAll(server);
                PlayerLedger.backup(name -> server.execute(() -> {
                    if (name == null) {
                        bad(ctx, "Копію не зроблено, причина в журналі сервера");
                    } else {
                        say(ctx, "Копію зроблено: " + name);
                    }
                }));
                return 1;
            }))
            .then(Commands.literal("backups").executes(ctx -> {
                List<String> all = PlayerLedger.backups();
                say(ctx, all.isEmpty() ? "Копій ще немає" : "Копії, новіші зверху:");
                all.forEach(n -> say(ctx, "  " + n));
                return all.size();
            }))
            .then(Commands.literal("restore").then(Commands.argument("backup", StringArgumentType.word())
                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(PlayerLedger.backups(), b))
                .then(players().executes(ctx -> {
                    String backup = StringArgumentType.getString(ctx, "backup");
                    int n = 0;
                    for (GameProfile who : GameProfileArgument.getGameProfiles(ctx, "players")) {
                        if (PlayerLedger.restore(ctx.getSource().getServer(), who.getId(), backup)) {
                            ctx.getSource().sendSuccess(() -> Component.literal(who.getName() + ": професії й квести повернуто з копії " + backup), true);
                            n++;
                        } else {
                            bad(ctx, who.getName() + ": у цій копії його немає");
                        }
                    }
                    return n;
                }))))
            .then(Commands.literal("log").then(players().executes(ctx -> log(ctx, 20))
                .then(Commands.argument("lines", IntegerArgumentType.integer(1, 200)).executes(ctx -> log(ctx, IntegerArgumentType.getInteger(ctx, "lines"))))));
    }

    private static int log(CommandContext<CommandSourceStack> ctx, int lines) throws CommandSyntaxException {
        int n = 0;
        for (GameProfile who : GameProfileArgument.getGameProfiles(ctx, "players")) {
            for (String line : PlayerLedger.log(who.getName(), lines)) {
                say(ctx, line);
                n++;
            }
        }
        return n == 0 ? say(ctx, "Записів немає") : n;
    }

    // ------------------------------------------------------------------ shared

    private static int each(CommandContext<CommandSourceStack> ctx, String what, Here here, Away away) throws CommandSyntaxException {
        int done = 0;
        String admin = ctx.getSource().getTextName();
        for (GameProfile who : GameProfileArgument.getGameProfiles(ctx, "players")) {
            ServerPlayer p = ctx.getSource().getServer().getPlayerList().getPlayer(who.getId());
            boolean[] ok = new boolean[1];
            boolean known = true;
            if (p != null) {
                ok[0] = here.apply(p);
                PlayerLedger.now(p);
            } else {
                known = PlayerLedger.edit(who.getId(), r -> ok[0] = away.apply(who.getId(), who.getName(), r));
            }
            if (ok[0]) {
                done++;
                PlayerLedger.event(who.getName(), what + " [" + admin + "]");
                ctx.getSource().sendSuccess(() -> Component.literal(who.getName() + ": " + what
                    + (p == null ? " (не в грі, діятиме після входу)" : "")), true);
            } else {
                bad(ctx, who.getName() + (known ? ": не вийшло (" + what + ")" : ": запису ще немає, гравець не заходив після оновлення"));
            }
        }
        return done;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> literal(String name) {
        return Commands.literal(name).requires(Perms.node("profession." + name, 2));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ?> players() {
        return Commands.argument("players", GameProfileArgument.gameProfile()).suggests((ctx, b) -> {
            List<String> names = new ArrayList<>(PlayerLedger.known().values());
            names.addAll(Arrays.asList(ctx.getSource().getServer().getPlayerNames()));
            return SharedSuggestionProvider.suggest(names.stream().distinct(), b);
        });
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> profession() {
        return Commands.argument("profession", StringArgumentType.word())
            .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Arrays.stream(Profession.values()).map(Profession::id), b));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ?> questArg() {
        return Commands.argument("quest", ResourceLocationArgument.id())
            .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Quests.ids(), b));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> mentor() {
        return Commands.argument("mentor", StringArgumentType.word())
            .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Quests.mentors(), b));
    }

    private static Profession profession(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "profession");
        Profession p = Profession.byId(id);
        if (p == null) {
            bad(ctx, "Невідома професія: " + id);
        }
        return p;
    }

    private static String gates() {
        StringBuilder s = new StringBuilder();
        for (int level : QuestConfig.get().gates) {
            s.append(s.isEmpty() ? "" : ", ").append(level);
        }
        return s.toString();
    }

    private static String entryWord(QuestConfig.Entry e) {
        return switch (e) {
            case OFF -> "без квесту";
            case SECOND -> "лише для другої професії";
            case ALL -> "для обох професій";
        };
    }

    private static String yes(boolean on) {
        return on ? "так" : "ні";
    }

    private static void head(CommandContext<CommandSourceStack> ctx, String text) {
        ctx.getSource().sendSuccess(() -> Component.literal("— " + text + " —").withStyle(ChatFormatting.GOLD), false);
    }

    private static int say(CommandContext<CommandSourceStack> ctx, String text) {
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static void bad(CommandContext<CommandSourceStack> ctx, String text) {
        ctx.getSource().sendFailure(Component.literal(text));
    }
}
