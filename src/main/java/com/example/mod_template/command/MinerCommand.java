package com.example.mod_template.command;

import com.example.mod_template.mining.MinerData;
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
 * Player-facing {@code /miner} command (permission level 0 — available to every player on the server):
 * <ul>
 *   <li>{@code /miner} / {@code /miner legend} — clickable dual opt-out toggles for ★★★★ vein chat broadcasts;</li>
 *   <li>{@code /miner legend broadcast [on|off]} — toggle announcing your own ★★★★ veins;</li>
 *   <li>{@code /miner legend chat [on|off]} — toggle receiving server ★★★★ vein announcements;</li>
 *   <li>{@code /miner stats} — view veins split &amp; crucible batches smelted.</li>
 * </ul>
 */
public final class MinerCommand {

    private MinerCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("miner")
            .executes(MinerCommand::showOverview)
            .then(Commands.literal("legend")
                .executes(MinerCommand::showLegendSettings)
                .then(Commands.literal("broadcast")
                    .executes(ctx -> setBroadcast(ctx, null))
                    .then(Commands.literal("on").executes(ctx -> setBroadcast(ctx, Boolean.TRUE)))
                    .then(Commands.literal("off").executes(ctx -> setBroadcast(ctx, Boolean.FALSE))))
                .then(Commands.literal("chat")
                    .executes(ctx -> setReceiveChat(ctx, null))
                    .then(Commands.literal("on").executes(ctx -> setReceiveChat(ctx, Boolean.TRUE)))
                    .then(Commands.literal("off").executes(ctx -> setReceiveChat(ctx, Boolean.FALSE)))))
            .then(Commands.literal("stats")
                .executes(MinerCommand::showStats)));
    }

    private static int showOverview(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        sendLegendStatus(player);
        sendStats(player);
        return 1;
    }

    private static int showLegendSettings(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        sendLegendStatus(player);
        return 1;
    }

    private static int showStats(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        sendStats(player);
        return 1;
    }

    private static int setBroadcast(CommandContext<CommandSourceStack> ctx, Boolean explicit) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        MinerData data = MinerData.of(player);
        boolean next = explicit != null ? explicit : !data.announceOwn();
        data.setAnnounceOwn(next);
        player.sendSystemMessage(Component.translatable(
            next ? "command.mod_template.miner.broadcast_on" : "command.mod_template.miner.broadcast_off")
            .withStyle(next ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        return 1;
    }

    private static int setReceiveChat(CommandContext<CommandSourceStack> ctx, Boolean explicit) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        MinerData data = MinerData.of(player);
        boolean next = explicit != null ? explicit : !data.receiveLegendChat();
        data.setReceiveLegendChat(next);
        player.sendSystemMessage(Component.translatable(
            next ? "command.mod_template.miner.chat_on" : "command.mod_template.miner.chat_off")
            .withStyle(next ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        return 1;
    }

    private static void sendLegendStatus(ServerPlayer player) {
        MinerData data = MinerData.of(player);
        player.sendSystemMessage(Component.translatable("command.mod_template.miner.header")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        player.sendSystemMessage(toggleLine(
            "command.mod_template.miner.broadcast_label",
            data.announceOwn(),
            "/miner legend broadcast " + (data.announceOwn() ? "off" : "on")));
        player.sendSystemMessage(toggleLine(
            "command.mod_template.miner.chat_label",
            data.receiveLegendChat(),
            "/miner legend chat " + (data.receiveLegendChat() ? "off" : "on")));
    }

    private static void sendStats(ServerPlayer player) {
        MinerData data = MinerData.of(player);
        player.sendSystemMessage(Component.translatable("command.mod_template.miner.stats_line",
            data.veinsSplit(), data.smeltedBatches()).withStyle(ChatFormatting.AQUA));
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
