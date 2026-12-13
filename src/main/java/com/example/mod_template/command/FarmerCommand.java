package com.example.mod_template.command;

import com.example.mod_template.farmer.CropCatalog;
import com.example.mod_template.farmer.CropCatalog.CropInfo;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * {@code /farmer} — the farmers' guild ledger for admins (permission level 2):
 * <pre>
 * /farmer crop [pos]   what the guild thinks of this plant (the one you look at by default)
 * /farmer crops        how many crops of the whole pack were recognised, by rank and mod; the full list goes to a file
 * </pre>
 */
public final class FarmerCommand {

    private FarmerCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("farmer")
            .requires(src -> src.hasPermission(2))
            .then(Commands.literal("crop")
                .executes(FarmerCommand::cropLookedAt)
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                    .executes(ctx -> crop(ctx, BlockPosArgument.getLoadedBlockPos(ctx, "pos")))))
            .then(Commands.literal("crops")
                .executes(FarmerCommand::crops)));
    }

    private static int cropLookedAt(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        HitResult hit = player.pick(8.0, 0.0f, false);
        if (!(hit instanceof BlockHitResult bhr) || hit.getType() != HitResult.Type.BLOCK) {
            ctx.getSource().sendFailure(Component.literal("Подивись на рослину (до 8 блоків) або вкажи координати."));
            return 0;
        }
        return crop(ctx, bhr.getBlockPos());
    }

    private static int crop(CommandContext<CommandSourceStack> ctx, BlockPos pos) {
        BlockState state = ctx.getSource().getLevel().getBlockState(pos);
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        CropInfo info = CropCatalog.identify(state);
        if (info == null) {
            String why = state.is(CropCatalog.IGNORED) ? " (у списку винятків farmer/ignored)" : "";
            ctx.getSource().sendSuccess(() -> Component.empty()
                .append(state.getBlock().getName().withStyle(ChatFormatting.GRAY))
                .append(Component.literal(" (" + id + ") — не культура" + why).withStyle(ChatFormatting.GRAY)), false);
            return 0;
        }
        boolean ripe = CropCatalog.isRipe(state);
        ctx.getSource().sendSuccess(() -> Component.empty()
            .append(state.getBlock().getName().withStyle(ChatFormatting.GOLD))
            .append(Component.literal(" (" + id + ")").withStyle(ChatFormatting.DARK_GRAY)), false);
        ctx.getSource().sendSuccess(() -> Component.literal("  ")
            .append(Component.translatable(info.tierKey()).withStyle(ChatFormatting.YELLOW))
            .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
            .append(Component.translatable(info.kind().translationKey()).withStyle(ChatFormatting.WHITE)), false);
        ctx.getSource().sendSuccess(() -> Component.literal("  Стиглість: " + CropCatalog.ageText(state)
            + (ripe ? " — готова до збору" : " — ще росте")
            + (info.automatic() ? " · визначено самостійно" : " · визначено тегом"))
            .withStyle(ripe ? ChatFormatting.GREEN : ChatFormatting.GRAY), false);
        return info.tier();
    }

    private static int crops(CommandContext<CommandSourceStack> ctx) {
        int[] byTier = new int[CropCatalog.MAX_TIER + 1];
        Map<String, int[]> byMod = new TreeMap<>();
        Map<CropCatalog.Kind, Integer> byKind = new TreeMap<>();
        int total = 0;
        for (Block block : BuiltInRegistries.BLOCK) {
            CropInfo info = CropCatalog.identify(block.defaultBlockState());
            if (info == null) {
                continue;
            }
            total++;
            byTier[info.tier()]++;
            byMod.computeIfAbsent(info.id().getNamespace(), k -> new int[CropCatalog.MAX_TIER + 1])[info.tier()]++;
            byKind.merge(info.kind(), 1, Integer::sum);
        }

        int count = total;
        ctx.getSource().sendSuccess(() -> Component.literal("— Книга полів: розпізнано культур " + count + " —")
            .withStyle(ChatFormatting.GOLD), false);
        ctx.getSource().sendSuccess(() -> Component.literal("  За розрядом: I " + byTier[1] + " · II " + byTier[2]
            + " · III " + byTier[3] + " · IV " + byTier[4]).withStyle(ChatFormatting.YELLOW), false);
        StringBuilder kinds = new StringBuilder("  За способом збору:");
        byKind.forEach((k, n) -> kinds.append(' ').append(k.id()).append(' ').append(n).append(';'));
        ctx.getSource().sendSuccess(() -> Component.literal(kinds.toString()).withStyle(ChatFormatting.GRAY), false);
        byMod.forEach((mod, t) -> ctx.getSource().sendSuccess(() -> Component.literal("  " + mod + ": "
            + (t[1] + t[2] + t[3] + t[4]) + "  (I " + t[1] + ", II " + t[2] + ", III " + t[3] + ", IV " + t[4] + ")")
            .withStyle(ChatFormatting.WHITE), false));

        Path file = CropCatalog.writeReport();
        if (file != null) {
            ctx.getSource().sendSuccess(() -> Component.literal("  Повний список і пропущені рослини: " + file.toAbsolutePath())
                .withStyle(ChatFormatting.DARK_GRAY), false);
        }
        return total;
    }
}
