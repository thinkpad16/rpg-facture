package com.example.mod_template.client.profession;

import com.example.mod_template.ModTemplate;
import java.nio.file.Files;
import java.util.Arrays;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.opengl.GL11;

/**
 * Dev-only render benchmark of the profession chart. Active only in a development run when the file
 * {@code profession_bench.flag} exists in the game directory: opens the chart over the title screen, times
 * frames (including the GPU, via glFinish) at the top and in the middle of the tower, logs the result and quits.
 */
final class ProfessionBench {

    private static final int WARMUP = 120;
    private static final int MEASURE = 400;

    static boolean active;
    private static boolean started;
    private static int frame;
    private static final long[] top = new long[MEASURE];
    private static final long[] middle = new long[MEASURE];
    private static long frameStart;
    private static long lapAt;
    private static final String[] LAP_NAMES = {"bg", "shell", "floors", "glow", "particles", "nodes", "overlays",
        "top", "info", "panels", "rest"};
    private static final long[] laps = new long[LAP_NAMES.length];

    /** Adds the time since the previous lap to a section (bench runs only). */
    static void lap(int section) {
        if (active) {
            long now = System.nanoTime();
            laps[section] += now - lapAt;
            lapAt = now;
        }
    }

    private ProfessionBench() {
    }

    static void register() {
        if (!FabricLoader.getInstance().isDevelopmentEnvironment()) {
            return;
        }
        if (Files.exists(FabricLoader.getInstance().getGameDir().resolve("profession_shot.flag"))) {
            shotMode = true;
            registerWorld();
            return;
        }
        if (Files.exists(FabricLoader.getInstance().getGameDir().resolve("profession_bench_world.flag"))) {
            registerWorld();
            return;
        }
        if (!Files.exists(FabricLoader.getInstance().getGameDir().resolve("profession_bench.flag"))) {
            return;
        }
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof TitleScreen && !started) {
                started = true;
                active = true;
                // through the public API, like another mod would
                client.setScreen(com.example.mod_template.api.client.ProfessionScreens.create(
                    com.example.mod_template.profession.Profession.BLACKSMITH, screen, "heavy_plate"));
            }
        });
    }

    // ------------------------------------------------------------------ in-world mode: whole frames

    private static boolean worldMode;
    private static int worldTicks;
    private static long lastFrame;
    private static boolean oldVsync;
    private static int oldFpsLimit;
    private static final long[] live = new long[MEASURE];
    private static final long[] still = new long[MEASURE];

    /**
     * {@code profession_bench_world.flag}: run with {@code -PquickPlay="New World"}. Five seconds in the world the
     * chart opens; whole frame times are measured with the world rendered live behind it, then with the still.
     */
    private static void registerWorld() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (started || client.level == null || client.player == null) {
                return;
            }
            if (++worldTicks == 40 && shotMode && client.getSingleplayerServer() != null) {
                // shots: a smith and a jeweler partway up, so the unlock lists show open and closed items
                var server = client.getSingleplayerServer();
                String name = client.player.getGameProfile().getName();
                server.execute(() -> {
                    for (String cmd : new String[] {"profession choose " + name + " blacksmith",
                        "profession setlevel " + name + " blacksmith 35", "profession choose " + name + " jeweler",
                        "profession setlevel " + name + " jeweler 20"}) {
                        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), cmd);
                    }
                });
            }
            if (worldTicks < 100) {
                return;
            }
            started = true;
            active = true;
            worldMode = true;
            oldVsync = client.options.enableVsync().get();
            oldFpsLimit = client.options.framerateLimit().get();
            client.options.enableVsync().set(false);
            client.options.framerateLimit().set(260);
            WorldBackdrop.enabled = false;
            client.setScreen(com.example.mod_template.api.client.ProfessionScreens.create(
                com.example.mod_template.profession.Profession.BLACKSMITH));
        });
    }

    // ------------------------------------------------------------------ screenshot mode (visual checks)

    private static boolean shotMode;

    private static void shotFrame(ProfessionScreen screen) {
        int i = frame++;
        Minecraft mc = Minecraft.getInstance();
        if (i == 60) {
            screen.benchHoverFirstChoice(false);
        } else if (i == 90) {
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, "chart_plain.png", mc.getMainRenderTarget(), c -> { });
            screen.benchHoverFirstChoice(true);
        } else if (i == 130) {
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, "chart_hover.png", mc.getMainRenderTarget(), c -> { });
            screen.benchHoverFirstChoice(false);
            screen.benchUnlockCard(40);
        } else if (i == 170) {
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, "chart_unlock_card.png", mc.getMainRenderTarget(), c -> { });
            screen.benchOpenUnlocks(40);
        } else if (i == 220) {
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, "chart_unlocks.png", mc.getMainRenderTarget(), c -> { });
            screen.benchProfession(com.example.mod_template.profession.Profession.JEWELER);
            screen.benchUnlockCard(25);
        } else if (i == 260) {
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, "chart_unlock_card_jeweler.png", mc.getMainRenderTarget(), c -> { });
            screen.benchOpenUnlocks(25);
        } else if (i == 310) {
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, "chart_unlocks_jeweler.png", mc.getMainRenderTarget(), c -> { });
            screen.benchProfession(com.example.mod_template.profession.Profession.MINER);
            screen.benchOpenUnlocks(1);
        } else if (i == 350) {
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, "chart_unlocks_miner.png", mc.getMainRenderTarget(), c -> { });
        } else if (i == 380) {
            active = false;
            mc.options.enableVsync().set(oldVsync);
            mc.options.framerateLimit().set(oldFpsLimit);
            mc.stop();
        }
    }

    private static void worldFrame() {
        long now = System.nanoTime();
        long interval = lastFrame == 0 ? 0 : now - lastFrame;
        lastFrame = now;
        int i = frame++;
        int m0 = WARMUP;
        int m1 = m0 + MEASURE;
        int m2 = m1 + WARMUP;
        int m3 = m2 + MEASURE;
        if (i >= m0 && i < m1) {
            live[i - m0] = interval;
        } else if (i == m1) {
            WorldBackdrop.enabled = true;
        } else if (i >= m2 && i < m3) {
            still[i - m2] = interval;
        } else if (i == m3) {
            active = false;
            ModTemplate.LOGGER.info("PROFBENCH world, whole frames — live world: {} | still: {}", stats(live), stats(still));
            Minecraft mc = Minecraft.getInstance();
            mc.options.enableVsync().set(oldVsync);
            mc.options.framerateLimit().set(oldFpsLimit);
            mc.stop();
        }
    }

    static void begin() {
        if (worldMode) {
            return;
        }
        GL11.glFinish();
        frameStart = System.nanoTime();
        lapAt = frameStart;
    }

    static void end(ProfessionScreen screen) {
        if (worldMode) {
            if (shotMode) {
                shotFrame(screen);
            } else {
                worldFrame();
            }
            return;
        }
        long cpuEnd = System.nanoTime();
        laps[laps.length - 1] += cpuEnd - lapAt;
        GL11.glFinish();
        long nanos = System.nanoTime() - frameStart;
        int i = frame++;
        int m0 = WARMUP;
        int m1 = m0 + MEASURE;
        int m2 = m1 + WARMUP;
        int m3 = m2 + MEASURE;
        if (i == m1) {
            screen.benchScrollToRow(8);
        }
        if (i >= m0 && i < m1) {
            top[i - m0] = nanos;
        } else if (i >= m2 && i < m3) {
            middle[i - m2] = nanos;
        } else if (i == m3) {
            active = false;
            ModTemplate.LOGGER.info("PROFBENCH top: {} | middle: {}", stats(top), stats(middle));
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < laps.length; k++) {
                sb.append(LAP_NAMES[k]).append(String.format(" %.3f  ", laps[k] / 1e6 / frame));
            }
            ModTemplate.LOGGER.info("PROFBENCH sections (ms/frame, cpu): {}", sb);
            Minecraft.getInstance().stop();
        }
    }

    private static String stats(long[] samples) {
        long[] s = samples.clone();
        Arrays.sort(s);
        double avg = Arrays.stream(s).average().orElse(0) / 1e6;
        return String.format("avg %.2f ms, p50 %.2f ms, p95 %.2f ms", avg, s[s.length / 2] / 1e6, s[s.length * 95 / 100] / 1e6);
    }
}
