package com.example.mod_template.command;

import com.example.mod_template.reed.RpgReedBlock;
import com.example.mod_template.reed.RpgReedTier;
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
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.Arrays;

/**
 * {@code /reed showcase} builds a natural riverside diorama (shallow water margin + damp grass/mud shore)
 * showcasing all 4 RPG Cattail / Wetland Reed tiers side-by-side (waterlogged + shore, wild + regenerating).
 */
public final class ReedCommand {

    private static final SuggestionProvider<CommandSourceStack> TIER_SUGGESTIONS = (ctx, builder) ->
        SharedSuggestionProvider.suggest(Arrays.stream(RpgReedTier.values()).map(RpgReedTier::id), builder);

    private ReedCommand() { }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
            Commands.literal("reed")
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

        RpgReedTier[] tiers = RpgReedTier.values();
        // Build a flush recessed natural river shoreline strip: mud/clay bed + contained shallow water + grass banks on all 4 sides
        for (int s = -1; s <= tiers.length * 3; s++) {
            for (int depth = -1; depth <= 3; depth++) {
                BlockPos col = origin.relative(right, s - (tiers.length * 3) / 2).relative(forward, depth);
                boolean sideBank = (s == -1 || s == tiers.length * 3);
                if (!sideBank && (depth == 0 || depth == 1)) {
                    // Recessed 1-deep shoreline water channel (contained by grass rim on all 4 sides)
                    level.setBlock(col.below(2), (s % 2 == 0 ? Blocks.MUD : Blocks.CLAY).defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(col.below(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
                } else {
                    // Natural damp grass riverbank
                    level.setBlock(col.below(2), Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(col.below(), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
                }
                level.setBlock(col, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(col.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(col.above(2), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }

        for (int i = 0; i < tiers.length; i++) {
            RpgReedTier tier = tiers[i];
            int sx = i * 3 - (tiers.length * 3) / 2 + 1;
            // Waterlogged wild cattail standing right in the recessed shallow water!
            BlockPos waterPos = origin.relative(right, sx).relative(forward, 1).below();
            placeReed(level, waterPos, tier, false, true, 0);
            // Companion wild cattail right on the damp bank behind it (variant 1)
            BlockPos bankPos = origin.relative(right, sx + 1).relative(forward, 2);
            placeReed(level, bankPos, tier, false, false, 1);
            // Regenerating creative specimen on the grass bank!
            BlockPos regenPos = origin.relative(right, sx).relative(forward, 2);
            placeReed(level, regenPos, tier, true, false, 0);
        }

        source.sendSuccess(() -> Component.translatable("message.mod_template.reed_showcase_created"), false);
        return 1;
    }

    private static int spawnSingle(CommandSourceStack source, String tierId, boolean regenerating) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        ServerLevel level = player.serverLevel();
        RpgReedTier tier = RpgReedTier.byId(tierId);
        BlockPos target = player.blockPosition().relative(player.getDirection(), 3);
        if (!RpgReedBlock.isValidSoil(level.getBlockState(target.below()))) {
            level.setBlock(target.below(), Blocks.MUD.defaultBlockState(), Block.UPDATE_ALL);
        }
        boolean water = level.getBlockState(target).is(Blocks.WATER);
        placeReed(level, target, tier, regenerating, water, 0);
        return 1;
    }

    private static void placeReed(ServerLevel level, BlockPos lowerPos, RpgReedTier tier, boolean regenerating, boolean waterlogged, int variant) {
        RpgReedBlock block = regenerating ? ModBlocks.regeneratingReedFor(tier) : ModBlocks.reedFor(tier);
        BlockState lower = block.defaultBlockState()
            .setValue(RpgReedBlock.HALF, DoubleBlockHalf.LOWER)
            .setValue(RpgReedBlock.WATERLOGGED, waterlogged)
            .setValue(RpgReedBlock.VARIANT, variant)
            .setValue(RpgReedBlock.DEPLETED, false);
        BlockState upper = block.defaultBlockState()
            .setValue(RpgReedBlock.HALF, DoubleBlockHalf.UPPER)
            .setValue(RpgReedBlock.WATERLOGGED, false)
            .setValue(RpgReedBlock.VARIANT, variant)
            .setValue(RpgReedBlock.DEPLETED, false);
        level.setBlock(lowerPos, lower, Block.UPDATE_ALL);
        level.setBlock(lowerPos.above(), upper, Block.UPDATE_ALL);
    }
}
