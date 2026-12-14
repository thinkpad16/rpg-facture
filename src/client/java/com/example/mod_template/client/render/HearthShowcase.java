package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.forge.ForgeCoalPile;
import com.example.mod_template.forge.ForgeHearthBlock;
import com.example.mod_template.forge.ForgeHearthBlockEntity;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/**
 * Dev only ({@code -PhearthShow}): on the test ground, stands the player in front of the smith's hearth and films the
 * fuel in its lower opening: empty, a few coal, half a stack, lit, blown with the bellows, burnt down. Screenshots go to
 * {@code run/screenshots}.
 */
public final class HearthShowcase {

    private static int ticks;
    private static BlockPos origin;
    private static int pumps;

    private HearthShowcase() {
    }

    public static void register() {
        if (!Boolean.getBoolean("mod_template.hearthShow")) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(HearthShowcase::tick);
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null || ticks < 0) {
            return;
        }
        int t = ++ticks;
        MinecraftServer server = mc.getSingleplayerServer();
        if (t == 160) {
            server.execute(() -> setUp(server));
        } else if (t == 200) {
            mc.options.hideGui = true;
            shot(mc, "hearth_1_empty.png");
            server.execute(() -> withHearth(server, be -> be.addFuel(ForgeCoalPile.TICKS_PER_LUMP, 8)));
        } else if (t == 230) {
            shot(mc, "hearth_2_eight_coal.png");
            server.execute(() -> withHearth(server, be -> be.addFuel(ForgeCoalPile.TICKS_PER_LUMP, 64)));
        } else if (t == 260) {
            shot(mc, "hearth_3_full.png");
            server.execute(() -> withHearth(server, ForgeHearthBlockEntity::ignite));
        } else if (t == 380) {
            shot(mc, "hearth_4_lit.png");
        } else if (t > 380 && t < 470 && t % 6 == 0) {
            server.execute(() -> withHearth(server, be -> be.pumpBellows(1.5f)));
            pumps++;
        } else if (t == 470) {
            shot(mc, "hearth_5_bellows.png");
            server.execute(() -> withHearth(server, be -> be.setFuelTicks(ForgeCoalPile.TICKS_PER_LUMP * 6 + 800)));
        } else if (t == 520) {
            shot(mc, "hearth_6_burnt_down.png");
            mc.options.hideGui = false;
            ModTemplate.LOGGER.info("Hearth showcase done ({} bellows pumps), hearth at {}", pumps, origin);
            ticks = -1;
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), c -> { });
    }

    private interface HearthAction {
        void run(ForgeHearthBlockEntity be);
    }

    private static void withHearth(MinecraftServer server, HearthAction action) {
        if (origin != null && server.overworld().getBlockEntity(origin) instanceof ForgeHearthBlockEntity be) {
            action.run(be);
        }
    }

    /** Finds the test ground's hearth, empties it, and puts the player (a spectator) in front of its firepot at dusk. */
    private static void setUp(MinecraftServer server) {
        ServerLevel level = server.overworld();
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        int x0 = 10554;
        int z0 = 9640;
        try {
            String[] xz = java.nio.file.Files.readString(server.getWorldPath(
                net.minecraft.world.level.storage.LevelResource.ROOT).resolve("mod_template_testground.txt")).trim().split("\\s+");
            x0 = Integer.parseInt(xz[0]);
            z0 = Integer.parseInt(xz[1]);
        } catch (Exception ignored) {
        }
        BlockPos near = new BlockPos(x0 + 72 + 1, 121, z0 + 5);
        for (BlockPos p : BlockPos.betweenClosed(near.offset(-5, -2, -5), near.offset(5, 3, 5))) {
            if (level.getBlockEntity(p) instanceof ForgeHearthBlockEntity be
                && be.getBlockState().getValue(ForgeHearthBlock.PART).isController()) {
                origin = p.immutable();
                break;
            }
        }
        if (origin == null) {
            ModTemplate.LOGGER.warn("Hearth showcase: no hearth near {}", near);
            ticks = -1;
            return;
        }
        ForgeHearthBlockEntity be = (ForgeHearthBlockEntity) level.getBlockEntity(origin);
        be.extinguish();
        be.setFuelTicks(0);
        level.setDayTime(13200);
        player.setGameMode(GameType.SPECTATOR);
        Direction facing = be.getBlockState().getValue(ForgeHearthBlock.FACING);
        double[] pit = ForgeHearthBlockEntity.localGlobalToWorld(origin, facing, 16.0, 13.0, 13.0);
        double ex = pit[0] + facing.getStepX() * 2.7;
        double ez = pit[2] + facing.getStepZ() * 2.7;
        double ey = pit[1] + 0.35;
        double dx = pit[0] - ex;
        double dz = pit[2] - ez;
        double dy = pit[1] - ey;
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        player.teleportTo(level, ex, ey - player.getEyeHeight(), ez, yaw, pitch);
    }
}
