package com.example.mod_template.command;

import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.resin.RpgResinBlock;
import com.example.mod_template.resin.RpgResinTier;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Arrays;

/**
 * Helper command {@code /resin} for inspecting all 4 dripping RPG Tree Resin tiers:
 * <ul>
 *   <li>{@code /resin showcase}: builds 4 native tree trunks (Spruce, Birch, Dark Oak, Cherry) with dripping resin
 *       streaming down into ground puddles (wild in front, creative regenerating behind!).</li>
 *   <li>{@code /resin place <resin> [regenerating]}: builds a single trunk with dripping resin ahead of the player.</li>
 * </ul>
 */
public final class ResinCommand {

    private static final SuggestionProvider<CommandSourceStack> RESIN_SUGGESTIONS = (ctx, builder) ->
        SharedSuggestionProvider.suggest(Arrays.stream(RpgResinTier.values()).map(RpgResinTier::id), builder);

    private ResinCommand() { }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("resin")
            .requires(src -> src.hasPermission(2) || Boolean.getBoolean("mod_template.demo"))
            .then(Commands.literal("showcase")
                .executes(ctx -> spawnShowcase(ctx.getSource())))
            .then(Commands.literal("place")
                .then(Commands.argument("resin", StringArgumentType.word())
                    .suggests(RESIN_SUGGESTIONS)
                    .executes(ctx -> placeSingle(ctx.getSource(), StringArgumentType.getString(ctx, "resin"), false))
                    .then(Commands.literal("regenerating")
                        .executes(ctx -> placeSingle(ctx.getSource(), StringArgumentType.getString(ctx, "resin"), true))))));
    }

    private static int spawnShowcase(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Player required."));
            return 0;
        }
        ServerLevel level = player.serverLevel();
        Direction forward = player.getDirection();
        Direction towardPlayer = forward.getOpposite();
        Direction right = forward.getClockWise();
        BlockPos origin = player.blockPosition().relative(forward, 4);

        RpgResinTier[] tiers = RpgResinTier.values();
        for (int i = 0; i < tiers.length; i++) {
            int offset = (i - 1) * 3 - 1;
            RpgResinTier tier = tiers[i];
            BlockPos frontTrunk = origin.relative(right, offset);
            buildResinTrunk(level, frontTrunk, towardPlayer, tier, false);

            BlockPos backTrunk = frontTrunk.relative(forward, 4);
            buildResinTrunk(level, backTrunk, towardPlayer, tier, true);
        }

        source.sendSuccess(
            () -> Component.translatable("message.mod_template.resin_showcase_created").withStyle(ChatFormatting.GREEN),
            false
        );
        return tiers.length * 2;
    }

    private static int placeSingle(CommandSourceStack source, String resinId, boolean regenerating) {
        ServerPlayer player = source.getPlayer();
        RpgResinTier tier = RpgResinTier.byId(resinId);
        if (player == null || tier == null) {
            source.sendFailure(Component.literal("Unknown resin: " + resinId));
            return 0;
        }
        ServerLevel level = player.serverLevel();
        Direction forward = player.getDirection();
        BlockPos trunkBase = player.blockPosition().relative(forward, 3);
        buildResinTrunk(level, trunkBase, forward.getOpposite(), tier, regenerating);
        source.sendSuccess(
            () -> Component.literal("Placed dripping " + (regenerating ? tier.regeneratingBlockId() : tier.blockId())
                + " trunk at " + trunkBase.toShortString()).withStyle(tier.chatColor()),
            false
        );
        return 1;
    }

    private static void buildResinTrunk(
        ServerLevel level,
        BlockPos trunkBase,
        Direction facing,
        RpgResinTier tier,
        boolean regenerating
    ) {
        Block log = nativeLogFor(tier);
        // Sturdy grass ground directly below trunk & drip puddle
        BlockPos puddleGround = trunkBase.relative(facing).below();
        level.setBlock(trunkBase.below(), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(puddleGround, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_ALL);

        // 4-block-tall tree trunk + clear air in front so dripping resin falls 2 blocks into the ground puddle!
        for (int y = 0; y < 4; y++) {
            level.setBlock(trunkBase.above(y), log.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(trunkBase.relative(facing).above(y), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }

        // Attach dripping resin 2 blocks up (y = +2) facing the player!
        RpgResinBlock resin = regenerating ? ModBlocks.regeneratingResinFor(tier) : ModBlocks.resinFor(tier);
        level.setBlock(trunkBase.relative(facing).above(2),
            resin.defaultBlockState().setValue(RpgResinBlock.FACING, facing), Block.UPDATE_ALL);
    }

    private static Block nativeLogFor(RpgResinTier tier) {
        // Showcase all 4 resin tiers directly on Oak logs so differences stand out cleanly!
        return Blocks.OAK_LOG;
    }
}
