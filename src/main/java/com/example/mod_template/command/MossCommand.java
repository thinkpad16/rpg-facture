package com.example.mod_template.command;

import com.example.mod_template.moss.RpgMossBlock;
import com.example.mod_template.moss.RpgMossTier;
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
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;

/**
 * Helper command {@code /moss} for inspecting the 4 seamless 3D moss tiers:
 * <ul>
 *   <li>{@code /moss showcase}: builds 4 miniature 3D terrain dioramas (floor + 90° wall + 90° outer ledge
 *       with hanging fringes!) for all 4 moss tiers — wild in front, creative regenerating behind.</li>
 *   <li>{@code /moss place <moss> [regenerating]}: places a connected 2x2 moss patch ahead of the player.</li>
 * </ul>
 */
public final class MossCommand {

    private static final SuggestionProvider<CommandSourceStack> MOSS_SUGGESTIONS = (ctx, builder) ->
        SharedSuggestionProvider.suggest(Arrays.stream(RpgMossTier.values()).map(RpgMossTier::id), builder);

    private MossCommand() { }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("moss")
            .requires(src -> src.hasPermission(2) || Boolean.getBoolean("mod_template.demo"))
            .then(Commands.literal("showcase")
                .executes(ctx -> spawnShowcase(ctx.getSource())))
            .then(Commands.literal("place")
                .then(Commands.argument("moss", StringArgumentType.word())
                    .suggests(MOSS_SUGGESTIONS)
                    .executes(ctx -> placePatch(ctx.getSource(), StringArgumentType.getString(ctx, "moss"), false))
                    .then(Commands.literal("regenerating")
                        .executes(ctx -> placePatch(ctx.getSource(), StringArgumentType.getString(ctx, "moss"), true))))));
    }

    private static int spawnShowcase(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Player required."));
            return 0;
        }
        ServerLevel level = player.serverLevel();
        Direction forward = player.getDirection();
        Direction back = forward.getOpposite();
        Direction right = forward.getClockWise();
        BlockPos origin = player.blockPosition().relative(forward, 4);

        RpgMossTier[] tiers = RpgMossTier.values();
        for (int i = 0; i < tiers.length; i++) {
            int offset = (i - 1) * 4 - 2;
            RpgMossTier tier = tiers[i];
            BlockPos frontAnchor = origin.relative(right, offset);
            buildDiorama(level, frontAnchor, forward, back, right, tier, false);

            BlockPos regenAnchor = frontAnchor.relative(forward, 5);
            buildDiorama(level, regenAnchor, forward, back, right, tier, true);
        }

        source.sendSuccess(
            () -> Component.translatable("message.mod_template.moss_showcase_created").withStyle(ChatFormatting.GREEN),
            false
        );
        return tiers.length * 2;
    }

    /**
     * Builds a raised 2x2 stone/bark/deepslate boulder ledge with a 2-high back wall, then drapes
     * connected 3D moss across the 2x2 floor -> up the 90° inside wall corner -> AND over the top
     * 90° outer wall edge, leaving an exposed front drop-off so hanging moss fringes shine!
     */
    private static void buildDiorama(
        ServerLevel level,
        BlockPos anchor,
        Direction forward,
        Direction back,
        Direction right,
        RpgMossTier tier,
        boolean regenerating
    ) {
        Block host = nativeHostFor(tier);
        RpgMossBlock moss = regenerating ? ModBlocks.regeneratingMossFor(tier) : ModBlocks.mossFor(tier);

        // Clear diorama air envelope cleanly
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = -1; dz <= 2; dz++) {
                for (int dy = 0; dy <= 3; dy++) {
                    BlockPos p = anchor.relative(right, dx).relative(forward, dz).above(dy);
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }

        // Raised 2x2 boulder plinth (y = anchor.y) so front edge (-forward) drops into air -> hanging moss fringes!
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                BlockPos base = anchor.relative(right, dx).relative(forward, dz);
                level.setBlock(base, host.defaultBlockState(), Block.UPDATE_ALL);
            }
            // 2-block-tall back wall behind row dz=1 (at dz=2, y=+1 and y=+2)
            BlockPos wallBase = anchor.relative(right, dx).relative(forward, 2);
            level.setBlock(wallBase, host.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(wallBase.above(1), host.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(wallBase.above(2), host.defaultBlockState(), Block.UPDATE_ALL);
        }

        // Drape connected 3D moss:
        // 1) Front row (dz=0, y=+1): UP floor moss (front edge hangs over boulder drop-off!)
        // 2) Back floor row (dz=1, y=+1): BOTH UP floor + `back`-facing wall moss inside same air block (90° inside corner!)
        // 3) Upper wall row (dz=1, y=+2): `back`-facing wall moss climbing vertically up!
        // 4) Top of wall (dz=2, y=+3): UP moss wrapping 90° OUTSIDE over the top ledge of the wall!
        for (int dx = 0; dx <= 1; dx++) {
            BlockPos frontFloor = anchor.relative(right, dx).above(1);
            level.setBlock(frontFloor, moss.singleFaceState(Direction.UP), Block.UPDATE_ALL);

            BlockPos creaseCell = anchor.relative(right, dx).relative(forward, 1).above(1);
            BlockState creaseState = moss.defaultBlockState()
                .setValue(RpgMossBlock.faceProp(Direction.UP), true)
                .setValue(RpgMossBlock.faceProp(back), true);
            level.setBlock(creaseCell, creaseState, Block.UPDATE_ALL);

            BlockPos upperWall = creaseCell.above(1);
            level.setBlock(upperWall, moss.singleFaceState(back), Block.UPDATE_ALL);

            BlockPos topLedge = anchor.relative(right, dx).relative(forward, 2).above(3);
            level.setBlock(topLedge, moss.singleFaceState(Direction.UP), Block.UPDATE_ALL);
        }
    }

    private static int placePatch(CommandSourceStack source, String mossId, boolean regenerating) {
        ServerPlayer player = source.getPlayer();
        RpgMossTier tier = RpgMossTier.byId(mossId);
        if (player == null || tier == null) {
            source.sendFailure(Component.literal("Unknown moss: " + mossId));
            return 0;
        }
        ServerLevel level = player.serverLevel();
        Direction forward = player.getDirection();
        Direction right = forward.getClockWise();
        BlockPos start = player.blockPosition().relative(forward, 2);
        Block host = nativeHostFor(tier);
        RpgMossBlock moss = regenerating ? ModBlocks.regeneratingMossFor(tier) : ModBlocks.mossFor(tier);

        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                BlockPos p = start.relative(right, dx).relative(forward, dz);
                if (!RpgMossBlock.canFaceSurvive(level, p, Direction.UP)) {
                    level.setBlock(p.below(), host.defaultBlockState(), Block.UPDATE_ALL);
                }
                level.setBlock(p, moss.singleFaceState(Direction.UP), Block.UPDATE_ALL);
            }
        }
        source.sendSuccess(
            () -> Component.literal("Placed 2x2 " + (regenerating ? tier.regeneratingBlockId() : tier.blockId())
                + " at " + start.toShortString()).withStyle(tier.chatColor()),
            false
        );
        return 4;
    }

    private static Block nativeHostFor(RpgMossTier tier) {
        return switch (tier) {
            case SYLVAN -> Blocks.MOSSY_COBBLESTONE;
            case MIST -> Blocks.COBBLESTONE;
            case AMBER -> Blocks.SPRUCE_LOG;
            case STARLIGHT -> Blocks.DEEPSLATE;
        };
    }
}
