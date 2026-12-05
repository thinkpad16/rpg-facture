package com.example.mod_template.command;

import com.example.mod_template.config.OreSettingsManager;
import com.example.mod_template.config.OreTierSettings;
import com.example.mod_template.ore.RpgOreBlock;
import com.example.mod_template.ore.RpgOreTier;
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
 * Helper command {@code /orevein} for RPG server admins and testing:
 * <ul>
 *   <li>{@code /orevein showcase} spawns connected multi-face veins of all 5 tiers (including
 *       90° wall-to-floor bends, 2x2 patches, and ceiling veins) ahead of the player.</li>
 *   <li>{@code /orevein place <tier>} places a single ore outcrop ahead of the player.</li>
 * </ul>
 */
public final class OreVeinCommand {

    private static final SuggestionProvider<CommandSourceStack> TIER_SUGGESTIONS = (ctx, builder) ->
        SharedSuggestionProvider.suggest(Arrays.stream(RpgOreTier.values()).map(RpgOreTier::id), builder);

    private OreVeinCommand() { }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("orevein")
            .requires(src -> src.hasPermission(2) || Boolean.getBoolean("mod_template.demo"))
            .then(Commands.literal("showcase")
                .executes(ctx -> spawnShowcase(ctx.getSource())))
            .then(Commands.literal("reload")
                .executes(ctx -> reloadConfig(ctx.getSource())))
            .then(Commands.literal("info")
                .then(Commands.argument("tier", StringArgumentType.word())
                    .suggests(TIER_SUGGESTIONS)
                    .executes(ctx -> showTierInfo(ctx.getSource(), StringArgumentType.getString(ctx, "tier")))))
            .then(Commands.literal("place")
                .then(Commands.argument("tier", StringArgumentType.word())
                    .suggests(TIER_SUGGESTIONS)
                    .executes(ctx -> placeSingle(ctx.getSource(), StringArgumentType.getString(ctx, "tier"), false))
                    .then(Commands.literal("regenerating")
                        .executes(ctx -> placeSingle(ctx.getSource(), StringArgumentType.getString(ctx, "tier"), true))))));
    }

    private static int reloadConfig(CommandSourceStack source) {
        OreSettingsManager.reloadAndSync(source.getServer());
        source.sendSuccess(
            () -> Component.translatable("message.mod_template.config_reloaded", OreSettingsManager.revision())
                .withStyle(ChatFormatting.GREEN),
            true
        );
        return 1;
    }

    private static int showTierInfo(CommandSourceStack source, String tierId) {
        RpgOreTier tier = RpgOreTier.byId(tierId);
        if (tier == null) {
            source.sendFailure(Component.literal("Unknown tier: " + tierId));
            return 0;
        }
        OreTierSettings s = OreSettingsManager.tier(tier);
        source.sendSuccess(() -> Component.literal(
            String.format(
                "[%s] pickaxe=%d | strikes=%d (+max %d) | glide=%.3f (ramp=%.2f, wave=%.2f) | radius=%.2f / perfect=%.2f | drops=1..%d (raw=%s, core=%s, maxCores=%d) | regenCD=%ds (%dt) | spawn=%.0f%%",
                tier.id(),
                s.requiredPickaxeLevel(),
                s.strikesRequired(),
                s.extraStrikesMax(),
                s.glideSpeedPerTick(),
                s.comboSpeedRamp(),
                s.speedWaveAmp(),
                s.hitRadiusPixels(),
                s.perfectRadiusPixels(),
                s.maxTotalDrops(),
                s.rawItemId(),
                s.allowRareCore() ? s.coreItemId() : "disabled",
                s.maxCoresPerVein(),
                Math.round(s.regenCooldownTicks() / 20.0f),
                s.regenCooldownTicks(),
                s.spawnChance() * 100.0f
            )
        ).withStyle(tier.chatColor()), false);
        return 1;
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
        Direction back = forward.getOpposite();
        BlockPos base = player.blockPosition().relative(forward, 3);

        RpgOreTier[] tiers = RpgOreTier.values();
        for (int i = 0; i < tiers.length; i++) {
            int offset = (i - 2) * 4;
            RpgOreTier tier = tiers[i];
            Block host = switch (tier) {
                case SUNBRASS -> Blocks.STONE;
                case GLACITE -> Blocks.PACKED_ICE;
                case VERDANTITE -> Blocks.DEEPSLATE;
                case ASTRALITE -> Blocks.OBSIDIAN;
                case DRACONITE -> Blocks.SMOOTH_BASALT;
            };
            RpgOreBlock ore = ModBlocks.oreFor(tier);
            BlockPos col = base.relative(right, offset);

            // Connected 6-face L-bend vein: 2x2 floor flowing straight up a 2x2 wall via 90° inside crease!
            for (int r = 0; r <= 1; r++) {
                // Front floor row (UP)
                BlockPos f1 = col.relative(right, r);
                level.setBlock(f1.below(), host.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(f1, ore.singleFaceState(Direction.UP), Block.UPDATE_ALL);

                // Inside 90° corner block (BOTH UP floor AND back-facing wall in the same block!)
                BlockPos corner = f1.relative(forward);
                level.setBlock(corner.below(), host.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(corner.relative(forward), host.defaultBlockState(), Block.UPDATE_ALL);
                BlockState both = ore.defaultBlockState()
                    .setValue(RpgOreBlock.faceProp(Direction.UP), true)
                    .setValue(RpgOreBlock.faceProp(back), true);
                level.setBlock(corner, both, Block.UPDATE_ALL);

                // Upper wall row (back-facing wall)
                BlockPos upperWall = corner.above();
                level.setBlock(upperWall.relative(forward), host.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(upperWall, ore.singleFaceState(back), Block.UPDATE_ALL);
            }
        }

        source.sendSuccess(
            () -> Component.translatable("message.mod_template.showcase_created").withStyle(ChatFormatting.GREEN),
            false
        );
        return tiers.length;
    }

    private static int placeSingle(CommandSourceStack source, String tierId, boolean regenerating) {
        ServerPlayer player = source.getPlayer();
        RpgOreTier tier = RpgOreTier.byId(tierId);
        if (player == null || tier == null) {
            source.sendFailure(Component.literal("Unknown tier: " + tierId));
            return 0;
        }
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition().relative(player.getDirection(), 2);
        BlockPos below = pos.below();
        if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
            level.setBlock(below, Blocks.DEEPSLATE.defaultBlockState(), Block.UPDATE_ALL);
        }
        RpgOreBlock block = regenerating ? ModBlocks.regeneratingOreFor(tier) : ModBlocks.oreFor(tier);
        level.setBlock(pos, block.singleFaceState(Direction.UP), Block.UPDATE_ALL);
        source.sendSuccess(
            () -> Component.literal("Placed " + tier.depositBlockId() + " at " + pos.toShortString()).withStyle(tier.chatColor()),
            false
        );
        return 1;
    }
}
