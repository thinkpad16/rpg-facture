package com.example.mod_template.command;

import com.example.mod_template.ore.RpgOreBlock;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModBlocks;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Opt-in demonstration builder activated ONLY when launched with {@code -Dmod_template.demo=true}.
 * Builds an illuminated showcase featuring 6-face 3D connected veins wrapping from floor up a 90°
 * inside corner onto the vertical wall for all 5 tiers!
 */
public final class OreDemoShowcase {

    private static final AtomicBoolean BUILT_THIS_SESSION = new AtomicBoolean(false);

    private OreDemoShowcase() { }

    public static void init() {
        if (!Boolean.getBoolean("mod_template.demo")) {
            return;
        }
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            server.execute(() -> {
                if (!BUILT_THIS_SESSION.compareAndSet(false, true)) {
                    return;
                }
                buildDemoGallery(player);
            });
        });
    }

    private static void buildDemoGallery(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        level.setDayTime(6000L);
        level.setWeatherParameters(12000, 0, false, false);

        player.setGameMode(GameType.CREATIVE);

        BlockPos origin = player.blockPosition();
        int groundY = Math.max(64, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, origin.getX(), origin.getZ()));
        BlockPos center = new BlockPos(origin.getX(), groundY, origin.getZ());

        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -9; dz <= 4; dz++) {
                for (int dy = -3; dy <= -1; dy++) {
                    level.setBlock(center.offset(dx, dy, dz), Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_ALL);
                }
                for (int dy = 0; dy <= 7; dy++) {
                    level.setBlock(center.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }

        // Back deepslate wall at dz = -6
        for (int dx = -9; dx <= 9; dx++) {
            for (int dy = 0; dy <= 4; dy++) {
                level.setBlock(center.offset(dx, dy, -6), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        level.setBlock(center.offset(-9, 0, -2), Blocks.LANTERN.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(center.offset(9, 0, -2), Blocks.LANTERN.defaultBlockState(), Block.UPDATE_ALL);

        RpgOreTier[] tiers = RpgOreTier.values();
        for (int i = 0; i < tiers.length; i++) {
            int dx = (i - 2) * 4;
            RpgOreTier tier = tiers[i];
            RpgOreBlock ore = ModBlocks.oreFor(tier);
            Block host = switch (tier) {
                case SUNBRASS -> Blocks.STONE;
                case GLACITE -> Blocks.PACKED_ICE;
                case VERDANTITE -> Blocks.DEEPSLATE;
                case ASTRALITE -> Blocks.OBSIDIAN;
                case DRACONITE -> Blocks.SMOOTH_BASALT;
            };

            // 6-face 3D connected vein: 2x1 front floor -> 2x1 90° wall+floor inside crease -> 2x1 upper wall!
            for (int ox = 0; ox <= 1; ox++) {
                BlockPos floorFront = center.offset(dx + ox, 0, -4);
                level.setBlock(floorFront.below(), host.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(floorFront, ore.singleFaceState(Direction.UP), Block.UPDATE_ALL);

                BlockPos corner = center.offset(dx + ox, 0, -5);
                level.setBlock(corner.below(), host.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(corner.north(), host.defaultBlockState(), Block.UPDATE_ALL);
                BlockState both = ore.defaultBlockState()
                    .setValue(RpgOreBlock.UP, true)
                    .setValue(RpgOreBlock.SOUTH, true);
                level.setBlock(corner, both, Block.UPDATE_ALL);

                BlockPos upperWall = center.offset(dx + ox, 1, -5);
                level.setBlock(upperWall.north(), host.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(upperWall, ore.singleFaceState(Direction.SOUTH), Block.UPDATE_ALL);
            }
        }

        player.getInventory().setItem(0, new ItemStack(Items.NETHERITE_PICKAXE));
        player.getInventory().setItem(1, new ItemStack(Items.DIAMOND_PICKAXE));
        player.getInventory().setItem(2, new ItemStack(Items.IRON_PICKAXE));
        player.getInventory().setItem(3, new ItemStack(Items.STONE_PICKAXE));
        player.getInventory().setItem(4, new ItemStack(Items.WOODEN_PICKAXE));
        player.getInventory().selected = 0;

        player.teleportTo(level, center.getX() + 0.5, center.getY() + 0.1, center.getZ() + 1.5, 180.0f, 14.0f);
    }
}
