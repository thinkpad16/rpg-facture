package com.example.mod_template.client.inspect;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.client.profession.ProfessionInspectHud;
import com.example.mod_template.client.smith.ForgeInspectHud;
import com.example.mod_template.smith.HudScenes;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Dev-only, on with the environment variable {@code FALLEN_EDEN_HUD_SHOTS=1}: shoots the busiest HUD card of every
 * station and logs how many lines it has (three at most), then checks that the rules card of a game waits for a click.
 */
public final class HudAuditShots {

    private static final int START = 160;
    private static final int STEP = 40;
    /** Longer than the ten seconds after which the rules card once started the game by itself. */
    private static final int READING = 240;

    private static int ticks;
    private static int scene = -1;
    private static int sceneAt;

    private HudAuditShots() {
    }

    public static void register() {
        if ("1".equals(System.getenv("FALLEN_EDEN_HUD_SHOTS"))) {
            ClientTickEvents.END_CLIENT_TICK.register(HudAuditShots::tick);
        }
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null || ++ticks < START) {
            return;
        }
        if (ticks == START) {
            mc.getWindow().setWindowed(1920, 1080);
            mc.options.guiScale().set(3);
            mc.resizeDisplay();
            mc.options.pauseOnLostFocus = false;
        }
        boolean screen = scene >= HudScenes.FIRST_SCREEN;
        int length = screen ? READING : STEP;
        if (scene >= 0 && !screen && ticks - sceneAt == length - 14) {
            var who = mc.player.getUUID();
            mc.getSingleplayerServer().execute(() -> HudScenes.aim(mc.getSingleplayerServer().getPlayerList().getPlayer(who)));
        }
        if (scene >= 0 && ticks - sceneAt == length - 4) {
            shoot(mc, screen);
        }
        if (scene >= 0 && ticks - sceneAt < length) {
            return;
        }
        if (mc.screen != null) {
            mc.screen.onClose();
        }
        if (++scene >= HudScenes.NAMES.size()) {
            if (scene == HudScenes.NAMES.size()) {
                ModTemplate.LOGGER.info("HUD SHOTS done");
            }
            if (ticks - sceneAt > READING + 20) {
                mc.stop();
            }
            return;
        }
        sceneAt = ticks;
        int now = scene;
        var id = mc.player.getUUID();
        mc.getSingleplayerServer().execute(() -> HudScenes.stage(mc.getSingleplayerServer().getPlayerList().getPlayer(id), now));
    }

    private static void shoot(Minecraft mc, boolean screen) {
        String name = HudScenes.NAMES.get(scene);
        if (screen) {
            ModTemplate.LOGGER.info("HUD SHOTS {}: {} still open after {} ticks", name,
                mc.screen == null ? "no screen (FAIL)" : mc.screen.getClass().getSimpleName(), ticks - sceneAt);
        } else {
            int rows = !(mc.hitResult instanceof BlockHitResult hit) ? 0
                : Math.max(ForgeInspectHud.rows(hit), ProfessionInspectHud.rows(hit));
            ModTemplate.LOGGER.info("HUD SHOTS {}: {} lines {}", name, rows, rows >= 1 && rows <= 3 ? "(ok)" : "(FAIL)");
        }
        Screenshot.grab(mc.gameDirectory, "hud_" + name + ".png", mc.getMainRenderTarget(), m -> { });
    }
}
