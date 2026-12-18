package com.example.mod_template.command;

import com.example.mod_template.smith.ForgingRecipes;
import com.example.mod_template.smith.SmithData;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/**
 * Player-facing {@code /smith} command (permission level 0 — available to every player on the server):
 * <ul>
 *   <li>{@code /smith} / {@code /smith legend} — displays clickable toggles for Legendary (★★★★) chat broadcasts;</li>
 *   <li>{@code /smith legend broadcast [on|off]} — toggle announcing your own ★★★★ crafts to server chat;</li>
 *   <li>{@code /smith legend chat [on|off]} — toggle receiving other players' ★★★★ announcements in chat;</li>
 *   <li>{@code /smith mastery} — view unique blueprints mastered and first-craft ×2 XP progress.</li>
 * </ul>
 */
public final class SmithCommand {

    private SmithCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("smith")
            .executes(SmithCommand::showOverview)
            .then(Commands.literal("legend")
                .executes(SmithCommand::showLegendSettings)
                .then(Commands.literal("broadcast")
                    .executes(ctx -> setBroadcast(ctx, null))
                    .then(Commands.literal("on").executes(ctx -> setBroadcast(ctx, Boolean.TRUE)))
                    .then(Commands.literal("off").executes(ctx -> setBroadcast(ctx, Boolean.FALSE))))
                .then(Commands.literal("chat")
                    .executes(ctx -> setReceiveChat(ctx, null))
                    .then(Commands.literal("on").executes(ctx -> setReceiveChat(ctx, Boolean.TRUE)))
                    .then(Commands.literal("off").executes(ctx -> setReceiveChat(ctx, Boolean.FALSE)))))
            .then(Commands.literal("mastery")
                .executes(SmithCommand::showMastery)));
    }

    private static int showOverview(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        sendLegendStatus(player);
        sendMasteryStatus(player);
        return 1;
    }

    private static int showLegendSettings(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        sendLegendStatus(player);
        return 1;
    }

    private static int showMastery(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        sendMasteryStatus(player);
        return 1;
    }

    private static int setBroadcast(CommandContext<CommandSourceStack> ctx, Boolean explicit) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        SmithData data = SmithData.of(player);
        boolean next = explicit != null ? explicit : !data.announceOwn();
        data.setAnnounceOwn(next);
        player.sendSystemMessage(Component.translatable(
            next ? "command.mod_template.smith.broadcast_on" : "command.mod_template.smith.broadcast_off")
            .withStyle(next ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        return 1;
    }

    private static int setReceiveChat(CommandContext<CommandSourceStack> ctx, Boolean explicit) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        SmithData data = SmithData.of(player);
        boolean next = explicit != null ? explicit : !data.receiveLegendChat();
        data.setReceiveLegendChat(next);
        player.sendSystemMessage(Component.translatable(
            next ? "command.mod_template.smith.chat_on" : "command.mod_template.smith.chat_off")
            .withStyle(next ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        return 1;
    }

    private static void sendLegendStatus(ServerPlayer player) {
        SmithData data = SmithData.of(player);
        player.sendSystemMessage(Component.translatable("command.mod_template.smith.header")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        player.sendSystemMessage(toggleLine(
            "command.mod_template.smith.broadcast_label",
            data.announceOwn(),
            "/smith legend broadcast " + (data.announceOwn() ? "off" : "on")));
        player.sendSystemMessage(toggleLine(
            "command.mod_template.smith.chat_label",
            data.receiveLegendChat(),
            "/smith legend chat " + (data.receiveLegendChat() ? "off" : "on")));
    }

    private static void sendMasteryStatus(ServerPlayer player) {
        SmithData data = SmithData.of(player);
        int done = data.uniqueForgedCount();
        int total = Math.max(done, ForgingRecipes.SERVER.all().size());
        player.sendSystemMessage(Component.translatable("command.mod_template.smith.mastery_line", done, total)
            .withStyle(ChatFormatting.AQUA));
        player.sendSystemMessage(Component.translatable("command.mod_template.smith.mastery_hint")
            .withStyle(ChatFormatting.GRAY));
    }

    private static MutableComponent toggleLine(String labelKey, boolean enabled, String cmd) {
        Component stateBadge = Component.translatable(
            enabled ? "command.mod_template.smith.state_on" : "command.mod_template.smith.state_off")
            .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED);
        Component button = Component.translatable(
            enabled ? "command.mod_template.smith.btn_disable" : "command.mod_template.smith.btn_enable")
            .withStyle(s -> s.withColor(enabled ? ChatFormatting.YELLOW : ChatFormatting.GREEN)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(cmd))));
        return Component.literal("  ")
            .append(Component.translatable(labelKey).withStyle(ChatFormatting.WHITE))
            .append(Component.literal(": ").withStyle(ChatFormatting.DARK_GRAY))
            .append(stateBadge)
            .append(Component.literal(" "))
            .append(button);
    }
}
