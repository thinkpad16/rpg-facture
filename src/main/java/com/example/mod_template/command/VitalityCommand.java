package com.example.mod_template.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.ledok.potions_ld.registry.BlockRegistry;
import net.ledok.potions_ld.vitality.RpgVitalityBushBlock;
import net.ledok.potions_ld.vitality.RpgVitalityTier;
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
 * Helper command {@code /vitality} for testing all 5 3D RPG Vitality Bush tiers (wild & infinite regenerating).
 */
public final class VitalityCommand {

    private static final SuggestionProvider<CommandSourceStack> VITALITY_SUGGESTIONS = (ctx, builder) ->
        SharedSuggestionProvider.suggest(Arrays.stream(RpgVitalityTier.values()).map(RpgVitalityTier::id), builder);

    private VitalityCommand() { }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("vitality")
            .requires(src -> src.hasPermission(2) || Boolean.getBoolean("mod_template.demo"))
            .then(Commands.literal("showcase")
                .executes(ctx -> spawnShowcase(ctx.getSource())))
            .then(Commands.literal("place")
                .then(Commands.argument("tier", StringArgumentType.word())
                    .suggests(VITALITY_SUGGESTIONS)
                    .executes(ctx -> placeSingle(ctx.getSource(), StringArgumentType.getString(ctx, "tier"), false))
                    .then(Commands.literal("regenerating")
                        .executes(ctx -> placeSingle(ctx.getSource(), StringArgumentType.getString(ctx, "tier"), true))))));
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

        RpgVitalityTier[] tiers = RpgVitalityTier.values();
        for (int i = 0; i < tiers.length; i++) {
            int offset = (i - 2) * 3;
            RpgVitalityTier tier = tiers[i];
            Block ground = nativeGroundFor(tier);

            BlockPos frontPos = base.relative(right, offset);
            level.setBlock(frontPos.below(), ground.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(frontPos, BlockRegistry.bushFor(tier).defaultBlockState().setValue(RpgVitalityBushBlock.STAGE, 2), Block.UPDATE_ALL);

            BlockPos backPos = frontPos.relative(forward, 2);
            level.setBlock(backPos.below(), ground.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(backPos, BlockRegistry.regeneratingBushFor(tier).defaultBlockState().setValue(RpgVitalityBushBlock.STAGE, 2), Block.UPDATE_ALL);
        }

        source.sendSuccess(
            () -> Component.translatable("message.potions_ld.vitality_showcase_created").withStyle(ChatFormatting.GREEN),
            false
        );
        return tiers.length * 2;
    }

    private static int placeSingle(CommandSourceStack source, String tierId, boolean regenerating) {
        ServerPlayer player = source.getPlayer();
        RpgVitalityTier tier = RpgVitalityTier.byId(tierId);
        if (player == null || tier == null) {
            source.sendFailure(Component.literal("Unknown vitality tier: " + tierId));
            return 0;
        }
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition().relative(player.getDirection(), 2);
        BlockPos below = pos.below();
        if (!RpgVitalityBushBlock.isValidGround(tier, level.getBlockState(below), level, below)) {
            level.setBlock(below, nativeGroundFor(tier).defaultBlockState(), Block.UPDATE_ALL);
        }
        RpgVitalityBushBlock block = regenerating ? BlockRegistry.regeneratingBushFor(tier) : BlockRegistry.bushFor(tier);
        level.setBlock(pos, block.defaultBlockState().setValue(RpgVitalityBushBlock.STAGE, 2), Block.UPDATE_ALL);
        source.sendSuccess(
            () -> Component.literal("Placed " + (regenerating ? tier.regeneratingBushBlockId() : tier.bushBlockId())
                + " at " + pos.toShortString()).withStyle(tier.chatColor()),
            false
        );
        return 1;
    }

    private static Block nativeGroundFor(RpgVitalityTier tier) {
        return switch (tier) {
            case TIER_1 -> Blocks.GRASS_BLOCK;
            case TIER_2 -> Blocks.PODZOL;
            case TIER_3 -> Blocks.MOSS_BLOCK;
            case TIER_4 -> Blocks.MYCELIUM;
            case TIER_5 -> Blocks.DEEPSLATE;
        };
    }
}
