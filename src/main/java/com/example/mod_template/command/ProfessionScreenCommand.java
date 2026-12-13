package com.example.mod_template.command;

import com.example.mod_template.api.ProfessionScreensApi;
import com.example.mod_template.profession.Profession;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Arrays;
import java.util.Collection;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * {@code /professionscreen <targets> [profession] [perk]} — opens the profession chart for players. Meant for
 * other mods without a code dependency, datapacks, command blocks and NPC dialogs. Needs permission level 2.
 */
public final class ProfessionScreenCommand {

    private ProfessionScreenCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("professionscreen")
            .requires(src -> src.hasPermission(2))
            .then(Commands.argument("targets", EntityArgument.players())
                .executes(ctx -> open(ctx, null, null))
                .then(Commands.argument("profession", StringArgumentType.word())
                    .suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                        Arrays.stream(Profession.values()).map(Profession::id), b))
                    .executes(ctx -> open(ctx, StringArgumentType.getString(ctx, "profession"), null))
                    .then(Commands.argument("perk", StringArgumentType.word())
                        .executes(ctx -> open(ctx, StringArgumentType.getString(ctx, "profession"),
                            StringArgumentType.getString(ctx, "perk")))))));
    }

    private static int open(CommandContext<CommandSourceStack> ctx, @Nullable String professionId, @Nullable String perk)
        throws CommandSyntaxException {
        Profession profession = null;
        if (professionId != null) {
            profession = Profession.byId(professionId);
            if (profession == null) {
                ctx.getSource().sendFailure(Component.literal("Невідома професія: " + professionId));
                return 0;
            }
        }
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
        int opened = 0;
        for (ServerPlayer player : targets) {
            if (ProfessionScreensApi.open(player, profession, perk)) {
                opened++;
            }
        }
        int count = opened;
        ctx.getSource().sendSuccess(() -> Component.literal("Схему професій відкрито для гравців: " + count), false);
        return count;
    }
}
