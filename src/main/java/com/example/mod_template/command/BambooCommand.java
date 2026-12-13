package com.example.mod_template.command;

import com.example.mod_template.bamboo.RpgBambooBlock;
import com.example.mod_template.bamboo.RpgBambooBlock.BambooSection;
import com.example.mod_template.bamboo.RpgBambooTier;
import com.example.mod_template.registry.ModBlocks;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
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
 * Helper command {@code /bamboo} for inspecting the 4 segmented 3D RPG bamboo tiers:
 * <ul>
 *   <li>{@code /bamboo showcase} spawns a scenic grove of all 4 wild bamboo tiers (3–4 blocks tall)
 *       in front and all 4 creative regenerating bamboo tiers behind.</li>
 *   <li>{@code /bamboo place <bamboo> [height] [regenerating]} places a custom-height bamboo stalk.</li>
 * </ul>
 */
public final class BambooCommand {

    private static final SuggestionProvider<CommandSourceStack> BAMBOO_SUGGESTIONS = (ctx, builder) ->
        SharedSuggestionProvider.suggest(Arrays.stream(RpgBambooTier.values()).map(RpgBambooTier::id), builder);

    private BambooCommand() { }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("bamboo")
            .requires(src -> src.hasPermission(2) || Boolean.getBoolean("mod_template.demo"))
            .then(Commands.literal("showcase")
                .executes(ctx -> spawnShowcase(ctx.getSource())))
            .then(Commands.literal("place")
                .then(Commands.argument("bamboo", StringArgumentType.word())
                    .suggests(BAMBOO_SUGGESTIONS)
                    .executes(ctx -> placeStalkCmd(ctx.getSource(), StringArgumentType.getString(ctx, "bamboo"), 4, false))
                    .then(Commands.argument("height", IntegerArgumentType.integer(1, 6))
                        .executes(ctx -> placeStalkCmd(ctx.getSource(), StringArgumentType.getString(ctx, "bamboo"),
                            IntegerArgumentType.getInteger(ctx, "height"), false))
                        .then(Commands.literal("regenerating")
                            .executes(ctx -> placeStalkCmd(ctx.getSource(), StringArgumentType.getString(ctx, "bamboo"),
                                IntegerArgumentType.getInteger(ctx, "height"), true))))
                    .then(Commands.literal("regenerating")
                        .executes(ctx -> placeStalkCmd(ctx.getSource(), StringArgumentType.getString(ctx, "bamboo"), 4, true))))));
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
        BlockPos origin = player.blockPosition().relative(forward, 4);

        RpgBambooTier[] tiers = RpgBambooTier.values();
        for (int i = 0; i < tiers.length; i++) {
            int offset = (i - 1) * 3 - 1;
            RpgBambooTier tier = tiers[i];
            Block ground = nativeGroundFor(tier);
            int h = 3 + (i % 2); // 3 and 4 blocks tall for scenic grove variety!

            BlockPos frontPos = origin.relative(right, offset);
            level.setBlock(frontPos.below(), ground.defaultBlockState(), Block.UPDATE_ALL);
            placeColumn(level, ModBlocks.bambooFor(tier), frontPos, h);

            BlockPos backPos = frontPos.relative(forward, 3);
            level.setBlock(backPos.below(), ground.defaultBlockState(), Block.UPDATE_ALL);
            placeColumn(level, ModBlocks.regeneratingBambooFor(tier), backPos, h);
        }

        source.sendSuccess(
            () -> Component.translatable("message.mod_template.bamboo_showcase_created").withStyle(ChatFormatting.GREEN),
            false
        );
        return tiers.length * 2;
    }

    private static int placeStalkCmd(CommandSourceStack source, String bambooId, int height, boolean regenerating) {
        ServerPlayer player = source.getPlayer();
        RpgBambooTier tier = RpgBambooTier.byId(bambooId);
        if (player == null || tier == null) {
            source.sendFailure(Component.literal("Unknown bamboo: " + bambooId));
            return 0;
        }
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition().relative(player.getDirection(), 2);
        if (!RpgBambooBlock.isValidGround(tier, level.getBlockState(pos.below()), level, pos.below())) {
            level.setBlock(pos.below(), nativeGroundFor(tier).defaultBlockState(), Block.UPDATE_ALL);
        }
        RpgBambooBlock block = regenerating ? ModBlocks.regeneratingBambooFor(tier) : ModBlocks.bambooFor(tier);
        placeColumn(level, block, pos, height);
        source.sendSuccess(
            () -> Component.literal("Placed " + height + "-tall " + (regenerating ? tier.regeneratingBlockId() : tier.blockId())
                + " at " + pos.toShortString()).withStyle(tier.chatColor()),
            false
        );
        return height;
    }

    private static void placeColumn(ServerLevel level, RpgBambooBlock block, BlockPos basePos, int height) {
        for (int y = 0; y < height; y++) {
            BambooSection sec;
            if (height == 1) sec = BambooSection.SINGLE;
            else if (y == 0) sec = BambooSection.BASE;
            else if (y == height - 1) sec = BambooSection.CROWN;
            else sec = BambooSection.STEM;
            level.setBlock(basePos.above(y), block.defaultBlockState()
                .setValue(RpgBambooBlock.SECTION, sec)
                .setValue(RpgBambooBlock.DEPLETED, false), Block.UPDATE_ALL);
        }
    }

    private static Block nativeGroundFor(RpgBambooTier tier) {
        return switch (tier) {
            case JADE -> Blocks.GRASS_BLOCK;
            case MIST -> Blocks.MOSS_BLOCK;
            case AMBER -> Blocks.PODZOL;
            case MOON -> Blocks.DEEPSLATE;
        };
    }
}
