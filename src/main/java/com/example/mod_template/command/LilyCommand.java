package com.example.mod_template.command;

import com.example.mod_template.lily.RpgLilyBlock;
import com.example.mod_template.lily.RpgLilyTier;
import com.example.mod_template.registry.ModBlocks;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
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
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;

/**
 * {@code /lily showcase} creates a calm Minecraft lily pond displaying all 4 RPG Water Lily tiers
 * floating side-by-side (wild natural clusters + creative regenerating specimens).
 */
public final class LilyCommand {

    private static final SuggestionProvider<CommandSourceStack> TIER_SUGGESTIONS = (ctx, builder) ->
        SharedSuggestionProvider.suggest(Arrays.stream(RpgLilyTier.values()).map(RpgLilyTier::id), builder);

    private LilyCommand() { }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
            Commands.literal("lily")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("showcase").executes(ctx -> spawnShowcase(ctx.getSource())))
                .then(Commands.literal("spawn")
                    .then(Commands.argument("tier", StringArgumentType.word())
                        .suggests(TIER_SUGGESTIONS)
                        .executes(ctx -> spawnSingle(ctx.getSource(), StringArgumentType.getString(ctx, "tier"), false))
                        .then(Commands.argument("regenerating", BoolArgumentType.bool())
                            .executes(ctx -> spawnSingle(
                                ctx.getSource(),
                                StringArgumentType.getString(ctx, "tier"),
                                BoolArgumentType.getBool(ctx, "regenerating")
                            ))
                        )
                    )
                )
        );
    }

    private static int spawnShowcase(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        ServerLevel level = player.serverLevel();
        Direction forward = player.getDirection();
        Direction right = forward.getClockWise();
        BlockPos origin = player.blockPosition().relative(forward, 5);

        RpgLilyTier[] tiers = RpgLilyTier.values();
        int halfW = (tiers.length * 3) / 2;

        // Build a flush recessed natural Minecraft pond (grass rim + clay/mud bed + still water at col.below())
        for (int s = -halfW - 1; s <= halfW + 1; s++) {
            for (int d = -1; d <= 4; d++) {
                BlockPos col = origin.relative(right, s).relative(forward, d);
                boolean rim = (s == -halfW - 1 || s == halfW + 1 || d == -1 || d == 4);
                if (rim) {
                    level.setBlock(col.below(2), Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(col.below(), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
                } else {
                    level.setBlock(col.below(2), ((s + d) % 2 == 0 ? Blocks.CLAY : Blocks.MUD).defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(col.below(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
                }
                level.setBlock(col, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(col.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(col.above(2), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }

        // Place natural pairs (wild v0 + wild v1 + creative regenerating specimen) for all 4 water lily tiers!
        for (int i = 0; i < tiers.length; i++) {
            RpgLilyTier tier = tiers[i];
            int sx = -halfW + 1 + i * 3;
            placeLily(level, origin.relative(right, sx).relative(forward, 1), tier, false, Direction.NORTH, 0);
            placeLily(level, origin.relative(right, sx + 1).relative(forward, 2), tier, false, Direction.EAST, 1);
            placeLily(level, origin.relative(right, sx).relative(forward, 3), tier, true, Direction.SOUTH, 0);
        }

        source.sendSuccess(() -> Component.translatable("message.mod_template.lily_showcase_created"), false);
        return 1;
    }

    private static int spawnSingle(CommandSourceStack source, String tierId, boolean regenerating) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        ServerLevel level = player.serverLevel();
        RpgLilyTier tier = RpgLilyTier.byId(tierId);
        BlockPos waterPos = player.blockPosition().relative(player.getDirection(), 3).below();
        if (!level.getBlockState(waterPos).is(Blocks.WATER)) {
            level.setBlock(waterPos.below(), Blocks.CLAY.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(waterPos, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        }
        placeLily(level, waterPos.above(), tier, regenerating, Direction.NORTH, 0);
        return 1;
    }

    private static void placeLily(ServerLevel level, BlockPos pos, RpgLilyTier tier, boolean regenerating, Direction facing, int variant) {
        RpgLilyBlock block = regenerating ? ModBlocks.regeneratingLilyFor(tier) : ModBlocks.lilyFor(tier);
        BlockState state = block.defaultBlockState()
            .setValue(RpgLilyBlock.FACING, facing)
            .setValue(RpgLilyBlock.VARIANT, variant)
            .setValue(RpgLilyBlock.DEPLETED, false);
        level.setBlock(pos, state, Block.UPDATE_ALL);
    }
}
