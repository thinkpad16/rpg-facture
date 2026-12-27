package com.example.mod_template.command;

import com.example.mod_template.profession.PerkSide;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /profession} — guild ledger for admins (permission level 2):
 * <pre>
 * /profession show [player]
 * /profession choose  &lt;players&gt; &lt;profession&gt;
 * /profession abandon &lt;players&gt; &lt;profession&gt;
 * /profession setlevel &lt;players&gt; &lt;profession&gt; &lt;0..100&gt;
 * /profession addxp    &lt;players&gt; &lt;profession&gt; &lt;amount&gt;
 * /profession reset    &lt;players&gt;
 * </pre>
 */
public final class ProfessionCommand {

    private interface Change {
        boolean apply(PlayerProfessions data, Profession profession, int value);
    }

    private ProfessionCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("profession")
            .requires(Perms.node("profession", 2))
            .then(Commands.literal("show")
                .executes(ctx -> show(ctx, List.of(ctx.getSource().getPlayerOrException())))
                .then(Commands.argument("players", EntityArgument.players())
                    .executes(ctx -> show(ctx, EntityArgument.getPlayers(ctx, "players")))))
            .then(Commands.literal("choose").then(players().then(profession()
                .executes(ctx -> change(ctx, 0, "вступив до цеху", (d, p, v) -> d.choose(p))))))
            .then(Commands.literal("abandon").then(players().then(profession()
                .executes(ctx -> change(ctx, 0, "покинув цех", (d, p, v) -> d.abandon(p))))))
            .then(Commands.literal("setlevel").then(players().then(profession()
                .then(Commands.argument("level", IntegerArgumentType.integer(0, Profession.MAX_LEVEL))
                    .executes(ctx -> change(ctx, IntegerArgumentType.getInteger(ctx, "level"), "отримав рівень",
                        (d, p, v) -> {
                            if (v > 0 && !d.isChosen(p) && !d.choose(p)) {
                                return false;
                            }
                            d.setLevel(p, v);
                            return true;
                        }))))))
            .then(Commands.literal("addxp").then(players().then(profession()
                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                    .executes(ctx -> change(ctx, IntegerArgumentType.getInteger(ctx, "amount"), "отримав досвід",
                        (d, p, v) -> {
                            // the admin's word: past any gate
                            d.addXp(p, v);
                            return d.isChosen(p);
                        }))))))
            .then(Commands.literal("reset").then(players()
                .executes(ctx -> reset(ctx)))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ?> players() {
        return Commands.argument("players", EntityArgument.players());
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> profession() {
        return Commands.argument("profession", StringArgumentType.word())
            .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Arrays.stream(Profession.values()).map(Profession::id), b));
    }

    private static int change(CommandContext<CommandSourceStack> ctx, int value, String verb, Change change)
        throws CommandSyntaxException {
        Profession profession = Profession.byId(StringArgumentType.getString(ctx, "profession"));
        if (profession == null) {
            ctx.getSource().sendFailure(Component.literal("Невідома професія: " + StringArgumentType.getString(ctx, "profession")));
            return 0;
        }
        int done = 0;
        for (ServerPlayer player : EntityArgument.getPlayers(ctx, "players")) {
            PlayerProfessions data = ProfessionService.get(player);
            if (change.apply(data, profession, value)) {
                ProfessionService.changed(player);
                done++;
                PlayerProfessions.Entry e = data.get(profession);
                String name = player.getGameProfile().getName();
                com.example.mod_template.ledger.PlayerLedger.event(player, verb + " " + profession.id() + " " + e.level()
                    + " [" + ctx.getSource().getTextName() + "]");
                com.example.mod_template.quest.QuestService.refresh(player);
                ctx.getSource().sendSuccess(() -> Component.literal(name + " " + verb + ": " + profession.defaultName()
                    + " · рівень " + e.level() + " (" + e.xp() + "/" + e.xpNeeded() + ")"), true);
            } else {
                String name = player.getGameProfile().getName();
                ctx.getSource().sendFailure(Component.literal(name + ": не вийшло (" + profession.defaultName()
                    + " не обрана або вже зайняті обидва місця)"));
            }
        }
        return done;
    }

    private static int reset(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "players");
        for (ServerPlayer player : players) {
            ProfessionService.get(player).resetAll();
            ProfessionService.changed(player);
        }
        int count = players.size();
        ctx.getSource().sendSuccess(() -> Component.literal("Скинуто професії гравців: " + count), true);
        return count;
    }

    private static int show(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            PlayerProfessions data = ProfessionService.get(player);
            ctx.getSource().sendSuccess(() -> Component.literal("— Цехова книга: " + player.getGameProfile().getName() + " —")
                .withStyle(ChatFormatting.GOLD), false);
            for (Profession p : Profession.values()) {
                PlayerProfessions.Entry e = data.get(p);
                if (!e.chosen() && e.level() == 0) {
                    continue;
                }
                int learned = e.ranks().values().stream().mapToInt(Integer::intValue).sum();
                MutableComponent line = Component.literal((e.chosen() ? "◆ " : "◇ ") + p.defaultName()
                    + " · рівень " + e.level() + " (" + e.xp() + "/" + e.xpNeeded() + ") · рангів перків: " + learned);
                ctx.getSource().sendSuccess(() -> line.withStyle(e.chosen() ? ChatFormatting.WHITE : ChatFormatting.GRAY), false);
                if (e.chosen()) {
                    ctx.getSource().sendSuccess(() -> Component.literal("   очки талантів: " + data.free(p) + "/"
                        + data.earned(p)).withStyle(ChatFormatting.GRAY), false);
                }
            }
        }
        return players.size();
    }
}
