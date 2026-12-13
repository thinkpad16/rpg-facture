package com.example.mod_template.command;

import com.example.mod_template.herb.RpgHerbBlock;
import com.example.mod_template.herb.RpgHerbTier;
import com.example.mod_template.registry.ModBlocks;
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
 * Helper command {@code /herb} for testing the 4 3D voxel mushroom tiers:
 * <ul>
 *   <li>{@code /herb showcase} places a front row of all 4 wild mushroom tiers and a back row of
 *       all 4 regenerating mushroom tiers on their native terrain blocks.</li>
 *   <li>{@code /herb place <mushroom> [regenerating]} places a single mushroom cluster ahead of the player.</li>
 * </ul>
 */
public final class HerbCommand {

    private static final SuggestionProvider<CommandSourceStack> HERB_SUGGESTIONS = (ctx, builder) ->
        SharedSuggestionProvider.suggest(Arrays.stream(RpgHerbTier.values()).map(RpgHerbTier::id), builder);

    private HerbCommand() { }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("herb")
            .requires(src -> src.hasPermission(2) || Boolean.getBoolean("mod_template.demo"))
            .then(Commands.literal("showcase")
                .executes(ctx -> spawnShowcase(ctx.getSource())))
            .then(Commands.literal("place")
                .then(Commands.argument("mushroom", StringArgumentType.word())
                    .suggests(HERB_SUGGESTIONS)
                    .executes(ctx -> placeSingle(ctx.getSource(), StringArgumentType.getString(ctx, "mushroom"), false))
                    .then(Commands.literal("regenerating")
                        .executes(ctx -> placeSingle(ctx.getSource(), StringArgumentType.getString(ctx, "mushroom"), true))))));
    }

    private static int spawnShowcase(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Player required."));
            return 0;
        }
        ServerLevel level = player.serverLevel();
        Direction forward = player.getDirection();
        Direction right = forward.getClockWise();
        BlockPos base = player.blockPosition().relative(forward, 3);

        RpgHerbTier[] mushrooms = RpgHerbTier.values();
        for (int i = 0; i < mushrooms.length; i++) {
            int offset = (i - 1) * 3 - 1;
            RpgHerbTier tier = mushrooms[i];
            Block ground = nativeGroundFor(tier);

            BlockPos frontPos = base.relative(right, offset);
            level.setBlock(frontPos.below(), ground.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(frontPos, ModBlocks.herbFor(tier).defaultBlockState().setValue(RpgHerbBlock.STAGE, 2), Block.UPDATE_ALL);

            BlockPos backPos = frontPos.relative(forward, 2);
            level.setBlock(backPos.below(), ground.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(backPos, ModBlocks.regeneratingHerbFor(tier).defaultBlockState().setValue(RpgHerbBlock.STAGE, 2), Block.UPDATE_ALL);
        }

        source.sendSuccess(
            () -> Component.translatable("message.mod_template.herb_showcase_created").withStyle(ChatFormatting.GREEN),
            false
        );
        return mushrooms.length * 2;
    }

    private static int placeSingle(CommandSourceStack source, String mushroomId, boolean regenerating) {
        ServerPlayer player = source.getPlayer();
        RpgHerbTier tier = RpgHerbTier.byId(mushroomId);
        if (player == null || tier == null) {
            source.sendFailure(Component.literal("Unknown mushroom: " + mushroomId));
            return 0;
        }
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition().relative(player.getDirection(), 2);
        BlockPos below = pos.below();
        if (!RpgHerbBlock.isValidGround(tier, level.getBlockState(below), level, below)) {
            level.setBlock(below, nativeGroundFor(tier).defaultBlockState(), Block.UPDATE_ALL);
        }
        RpgHerbBlock block = regenerating ? ModBlocks.regeneratingHerbFor(tier) : ModBlocks.herbFor(tier);
        level.setBlock(pos, block.defaultBlockState().setValue(RpgHerbBlock.STAGE, 2), Block.UPDATE_ALL);
        source.sendSuccess(
            () -> Component.literal("Placed " + (regenerating ? tier.regeneratingBushBlockId() : tier.bushBlockId())
                + " at " + pos.toShortString()).withStyle(tier.chatColor()),
            false
        );
        return 1;
    }

    private static Block nativeGroundFor(RpgHerbTier tier) {
        return switch (tier) {
            case BROWNCAP -> Blocks.PODZOL;
            case SCARLETCAP -> Blocks.MYCELIUM;
            case AMBERMOREL -> Blocks.MOSS_BLOCK;
            case GLOOMSHROOM -> Blocks.DEEPSLATE;
        };
    }
}
