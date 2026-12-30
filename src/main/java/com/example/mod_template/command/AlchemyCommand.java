package com.example.mod_template.command;

import com.example.mod_template.alchemy.brew.BrewNet;
import com.example.mod_template.alchemy.ether.Ether;
import com.example.mod_template.alchemy.ether.EtherWorld;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.royal.MastersConfig;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Arrays;
import java.util.function.BiConsumer;
import java.util.function.IntFunction;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /alchemy}: how strong elixirs are on this server and how often wisps come out (permission level 2). What is set
 * here is written to {@code config/mod_template_masters.json} and works at once, without a restart.
 * <pre>
 * /alchemy [show]
 * /alchemy strength &lt;10..300&gt; | minutes &lt;1..60&gt; | wisps &lt;0..400&gt;
 * /alchemy springs on|off | secret_sheets on|off
 * /alchemy call &lt;ether&gt; [elder]
 * /alchemy reload
 * </pre>
 */
public final class AlchemyCommand {

    private AlchemyCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("alchemy")
            .requires(Perms.node("alchemy", 2))
            .executes(AlchemyCommand::show)
            .then(Commands.literal("show").executes(AlchemyCommand::show))
            .then(number("strength", 10, 300, (e, n) -> e.strength = n, n -> "Сила еліксирів: " + n + "% від звичайної"))
            .then(number("minutes", 1, 60, (e, n) -> e.minutes = n, n -> "Нові еліксири діють " + n + " хв"))
            .then(number("wisps", 0, 400, (e, n) -> e.wisps = n,
                n -> n == 0 ? "Вогники більше не виходять" : "Вогники виходять: " + n + "% від звичайної частоти"))
            .then(onOff("springs", (e, on) -> e.springs = on, "Джерела ефіру"))
            .then(onOff("secret_sheets", (e, on) -> e.secretSheets = on, "Запис знайдених таємних формул для інших"))
            .then(Commands.literal("call").then(Commands.argument("ether", StringArgumentType.word())
                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(Arrays.stream(Ether.values()).map(Ether::id), builder))
                .executes(ctx -> call(ctx, false))
                .then(Commands.literal("elder").executes(ctx -> call(ctx, true)))))
            .then(Commands.literal("reload").executes(ctx -> {
                if (!MastersConfig.load()) {
                    ctx.getSource().sendFailure(Component.literal("config/mod_template_masters.json має помилку, діють попередні налаштування"));
                    return 0;
                }
                tell(ctx);
                return say(ctx, "Налаштування майстрів перечитано");
            })));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> number(String name, int least, int most,
                                                                     BiConsumer<MastersConfig.Elixirs, Integer> setting, IntFunction<String> said) {
        return Commands.literal(name).then(Commands.argument("value", IntegerArgumentType.integer(least, most)).executes(ctx -> {
            int n = IntegerArgumentType.getInteger(ctx, "value");
            setting.accept(MastersConfig.get().elixirs, n);
            return kept(ctx, said.apply(n));
        }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> onOff(String name, BiConsumer<MastersConfig.Elixirs, Boolean> setting, String what) {
        return Commands.literal(name)
            .then(Commands.literal("on").executes(ctx -> {
                setting.accept(MastersConfig.get().elixirs, true);
                return kept(ctx, what + ": увімкнено");
            }))
            .then(Commands.literal("off").executes(ctx -> {
                setting.accept(MastersConfig.get().elixirs, false);
                return kept(ctx, what + ": вимкнено");
            }));
    }

    /** What was changed is in force and written down, and every player's game knows of it. */
    private static int kept(CommandContext<CommandSourceStack> ctx, String said) {
        boolean written = MastersConfig.save();
        tell(ctx);
        say(ctx, said);
        if (!written) {
            ctx.getSource().sendFailure(Component.literal("Діє до перезапуску: config/mod_template_masters.json не вдалося записати, перевір файл"));
        }
        return 1;
    }

    private static void tell(CommandContext<CommandSourceStack> ctx) {
        ctx.getSource().getServer().getPlayerList().getPlayers().forEach(BrewNet::rules);
    }

    private static int show(CommandContext<CommandSourceStack> ctx) {
        MastersConfig.Elixirs e = MastersConfig.get().elixirs;
        ctx.getSource().sendSuccess(() -> Component.literal("— Алхімія —").withStyle(ChatFormatting.GOLD), false);
        line(ctx, "strength", e.strength + "%", "сила всіх еліксирів");
        line(ctx, "minutes", e.minutes + " хв", "скільки діє звичайний еліксир");
        line(ctx, "wisps", e.wisps + "%", "як часто виходять вогники");
        line(ctx, "springs", e.springs ? "увімкнено" : "вимкнено", "джерела ефіру");
        line(ctx, "secret_sheets", e.secretSheets ? "увімкнено" : "вимкнено", "таємні формули на сувоях");
        return 1;
    }

    private static void line(CommandContext<CommandSourceStack> ctx, String name, String value, String what) {
        ctx.getSource().sendSuccess(() -> Component.literal(name + ": ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(value).withStyle(ChatFormatting.WHITE))
            .append(Component.literal(" (" + what + ")").withStyle(ChatFormatting.DARK_GRAY)), false);
    }

    /** Wisps come out in front of the one who calls: for an event, or to see that all is well. */
    private static int call(CommandContext<CommandSourceStack> ctx, boolean elder) throws CommandSyntaxException {
        Ether ether = Ether.byId(StringArgumentType.getString(ctx, "ether"));
        if (ether == null) {
            ctx.getSource().sendFailure(Component.literal("Немає такого ефіру: " + StringArgumentType.getString(ctx, "ether")));
            return 0;
        }
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        BlockPos ahead = p.blockPosition().relative(p.getDirection(), 6);
        int many = EtherWorld.call(p.serverLevel(), p.serverLevel().isEmptyBlock(ahead) ? ahead : p.blockPosition(), ether, Profession.MAX_LEVEL, elder).size();
        ctx.getSource().sendSuccess(() -> Component.literal("Вийшло вогників: " + many + ", ").append(ether.title()), true);
        return many;
    }

    private static int say(CommandContext<CommandSourceStack> ctx, String said) {
        ctx.getSource().sendSuccess(() -> Component.literal(said), true);
        return 1;
    }
}
