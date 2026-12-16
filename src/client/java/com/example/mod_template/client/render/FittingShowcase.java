package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.forge.ForgeAnvilBlock;
import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.smith.AnvilWork;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/**
 * Dev only ({@code -PfitShow}): on the test ground's anvil, lays one bare blade after another, fresh from the quench,
 * and puts its fittings on one by one as a player would (right-click with each), filming it: bare, a fitting running
 * on, half done, the last one and the whole piece shining. Screenshots go to {@code run/screenshots/fit_*.png}.
 */
public final class FittingShowcase {

    private static final String[] PIECES = {
        "paladins:iron_claymore", "archers:iron_spear", "paladins:diamond_claymore", "rogues:golden_glaive",
        "archers_expansion:war_archer_chest", "berserker_rpg:wildling_chest", "loot_n_explore:elder_guardian_sword",
        "rogues:diamond_sickle", "paladins:crusader_armor_chest", "lne_rogues:wither_glaive", "paladins:paladin_armor_chest",
        "paladins:paladin_armor_head",
    };
    private static int ticks;
    private static BlockPos anvilPos;
    private static int piece = -1;
    private static int phase;
    private static int wait;
    private static int fitted;
    /** Fittings still to go after the last one put on (worked out on the server thread). */
    private static volatile int left;

    private FittingShowcase() {
    }

    public static void register() {
        if (!Boolean.getBoolean("mod_template.fitShow")) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(FittingShowcase::tick);
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null || ticks < 0) {
            return;
        }
        int t = ++ticks;
        MinecraftServer server = mc.getSingleplayerServer();
        if (t == 160) {
            server.execute(() -> setUp(server));
            return;
        }
        if (t < 200 || anvilPos == null) {
            return;
        }
        mc.options.hideGui = true;
        if (wait > 0) {
            wait--;
            return;
        }
        switch (phase) {
            case 0 -> {
                // the next piece's bare blade on the anvil
                piece++;
                if (piece >= PIECES.length) {
                    phase = 20; // last, the oiling game on its parchment
                    oilTicks = 0;
                    return;
                }
                String id = PIECES[piece];
                server.execute(() -> layBare(server, id));
                fitted = 0;
                phase = 1;
                wait = 12;
            }
            case 1 -> {
                shot(mc, "bare");
                phase = 2;
            }
            case 2 -> {
                // one fitting from the hand; a moment later the shot catches it running on
                server.execute(() -> left = fitOne(server));
                fitted++;
                phase = 3;
                wait = 6;
            }
            case 3 -> {
                if (fitted == 1) {
                    shot(mc, "fitting");
                }
                phase = 6;
                wait = 19;
            }
            case 6 -> {
                // «Насадка»: the gold square on the frame, then the blow that drives the fitting home
                if (fitted == 1) {
                    shot(mc, "seat");
                }
                server.execute(() -> {
                    ServerPlayer p = server.getPlayerList().getPlayers().get(0);
                    AnvilWork.strike(p, anvilPos, 1f, AnvilWork.SEAT);
                });
                phase = 4;
                wait = 12;
            }
            case 4 -> {
                if (left > 0) {
                    if (left == 1) {
                        shot(mc, "last");
                    }
                    phase = 2;
                } else {
                    // whole: the shine, then the piece at rest
                    shot(mc, "whole");
                    phase = 5;
                    wait = 30;
                }
            }
            case 5 -> {
                shot(mc, "done");
                phase = 0;
            }
            case 20 -> {
                if (oilGame(mc)) {
                    mc.options.hideGui = false;
                    ModTemplate.LOGGER.info("Fitting showcase done, anvil at {}", anvilPos);
                    ticks = -1;
                }
            }
            default -> {
            }
        }
    }

    private static int oilTicks;

    /** Plays the oiling game by itself: rubs the piece row by row, dips the rag once, films it. True when over. */
    private static boolean oilGame(Minecraft mc) {
        int t = ++oilTicks;
        if (t == 1) {
            net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse("paladins:diamond_claymore"));
            mc.setScreen(new com.example.mod_template.client.craft.CraftGameScreen(new com.example.mod_template.craft.CraftGame.Start(
                com.example.mod_template.craft.CraftGame.OIL, 0, BlockPos.ZERO, 7L, 6, 0f, BuiltInRegistries.ITEM.getId(item))));
            return false;
        }
        if (!(mc.screen instanceof com.example.mod_template.client.craft.CraftGameScreen game)) {
            return t > 3;
        }
        int w = game.width;
        int h = game.height;
        double cx = w / 2.0 - 18;
        double cy = h / 2.0 + 4;
        if (t == 4) {
            shot(mc, "oil_rules");
            game.mouseClicked(cx, cy, 0); // past the rules card
            return false;
        }
        if (t == 6) {
            game.mouseClicked(cx, cy, 0);
        }
        if (t >= 6 && t < 200) {
            // a zigzag over the piece: across and back, a little lower each pass
            int k = t - 6;
            double row = (k / 14) % 11;
            double across = (k % 14) / 13.0;
            if (((int) (k / 14)) % 2 == 1) {
                across = 1 - across;
            }
            double x = cx - 72 + across * 144;
            double y = cy - 72 + row * 14.4;
            game.mouseMoved(x, y);
            if (t == 70) {
                game.mouseReleased(x, y, 0);
                game.mouseClicked(w / 2.0 + 98, h / 2.0 + 6 + 30, 0); // the rag in the bottle
                game.mouseClicked(x, y, 0);
            }
        }
        if (t == 40) {
            shot(mc, "oil_mid");
        }
        if (t == 120) {
            shot(mc, "oil_late");
        }
        if (t == 260) {
            shot(mc, "oil_done");
        }
        if (t > 300) {
            game.onClose();
            return true;
        }
        return false;
    }

    private static void shot(Minecraft mc, String what) {
        String id = piece < PIECES.length ? PIECES[piece].substring(PIECES[piece].indexOf(':') + 1) : "game";
        Screenshot.grab(mc.gameDirectory, String.format("fit_%02d_%s_%s.png", piece, id, what), mc.getMainRenderTarget(), c -> { });
    }

    private static ItemStack anvilWork(MinecraftServer server) {
        return server.overworld().getBlockEntity(anvilPos) instanceof ForgeAnvilBlockEntity be ? be.work() : ItemStack.EMPTY;
    }

    /** A blank of the piece, forged through and quenched: the bare blade lies on the anvil. */
    private static void layBare(MinecraftServer server, String id) {
        if (!(server.overworld().getBlockEntity(anvilPos) instanceof ForgeAnvilBlockEntity anvil)) {
            return;
        }
        ForgingRecipe r = ForgingRecipes.SERVER.forResult(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
        anvil.materials().clear();
        if (r == null) {
            anvil.setWork(ItemStack.EMPTY);
            return;
        }
        ItemStack blank = ForgeWork.makeBlank(r, List.of(new ItemStack(r.metal(), r.metalCount())), true,
            server.registryAccess());
        for (int i = 0; i < r.strikes(); i++) {
            blank = ForgeWork.strike(blank, 1f, ForgingRecipes.SERVER, server.registryAccess(), 0);
        }
        ForgeWork.roll(blank, 20, "Smith", server.overworld().random);
        ItemStack bare = ForgeWork.finish(blank, true, server.registryAccess());
        anvil.setWork(bare);
    }

    /** Puts one fitting on, from the hand, as a player does; returns how many are still to go. */
    private static int fitOne(MinecraftServer server) {
        ServerLevel level = server.overworld();
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        if (!(level.getBlockEntity(anvilPos) instanceof ForgeAnvilBlockEntity anvil)) {
            return 0;
        }
        List<ForgingRecipe.Part> missing = new ArrayList<>(ForgeWork.missingFittings(anvil.work(), ForgingRecipes.SERVER));
        if (missing.isEmpty()) {
            return 0;
        }
        ItemStack hand = missing.get(0).picture().copyWithCount(1);
        player.setItemInHand(InteractionHand.MAIN_HAND, hand);
        AnvilWork.use(hand, level, anvilPos, player, InteractionHand.MAIN_HAND, anvil);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        int still = 0;
        if (ForgeWork.isBare(anvil.work())) {
            for (ForgingRecipe.Part p : ForgeWork.missingFittings(anvil.work(), ForgingRecipes.SERVER)) {
                still += p.count();
            }
        }
        return still;
    }

    /** Finds the test ground's anvil and puts the player (creative, so nothing is used up) beside it, looking down. */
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
        BlockPos near = new BlockPos(x0 + 72 + 7, 121, z0 + 4);
        for (BlockPos p : BlockPos.betweenClosed(near.offset(-8, -2, -8), near.offset(8, 3, 8))) {
            if (level.getBlockEntity(p) instanceof ForgeAnvilBlockEntity) {
                anvilPos = p.immutable();
                break;
            }
        }
        if (anvilPos == null) {
            ModTemplate.LOGGER.warn("Fitting showcase: no anvil near {}", near);
            ticks = -1;
            return;
        }
        level.setDayTime(6000);
        player.setGameMode(GameType.CREATIVE);
        Direction horn = level.getBlockState(anvilPos).getValue(ForgeAnvilBlock.FACING);
        double cx = anvilPos.getX() + 0.5 + horn.getStepX() * 0.42;
        double cz = anvilPos.getZ() + 0.5 + horn.getStepZ() * 0.42;
        double cy = anvilPos.getY() + 1.05;
        Direction side = horn.getClockWise();
        double ex = cx + side.getStepX() * 1.05;
        double ez = cz + side.getStepZ() * 1.05;
        double ey = cy + 1.0;
        double dx = cx - ex;
        double dz = cz - ez;
        double dy = cy - ey;
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo(level, ex, ey - player.getEyeHeight(), ez, yaw, pitch);
    }
}
