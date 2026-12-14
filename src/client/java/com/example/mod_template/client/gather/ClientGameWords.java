package com.example.mod_template.client.gather;

import com.example.mod_template.gather.GameWords;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** The words of the games played in the world (gathering, mining), popped by the crosshair with how far the work is. */
public final class ClientGameWords {

    private static String word = "";
    private static int done;
    private static int total;
    private static long at = -1000;
    private static int streak;

    private ClientGameWords() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(GameWords.Word.TYPE, (payload, context) -> {
            word = payload.key();
            done = payload.done();
            total = payload.total();
            at = context.client().level == null ? 0 : context.client().level.getGameTime();
            streak = payload.key().equals("perfect") || payload.key().equals("good") ? streak + 1 : 0;
        });
        HudRenderCallback.EVENT.register((g, counter) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.screen != null || word.isEmpty()) {
                return;
            }
            float age = mc.level.getGameTime() - at + counter.getGameTimeDeltaPartialTick(false);
            if (age > 26 || age < 0) {
                return;
            }
            int alpha = Mth.clamp(Math.round(255 * (1 - age / 26f)), 16, 255);
            int color = word.equals("perfect") ? 0xFFC83C : word.equals("good") ? 0x7AD070 : 0xE05040;
            float scale = age < 4 ? 1.35f - age * 0.09f : 1f;
            int cx = g.guiWidth() / 2;
            int cy = g.guiHeight() / 2;
            g.pose().pushPose();
            g.pose().translate(cx, cy + 12 - age * 0.35f, 0);
            g.pose().scale(scale, scale, 1);
            g.drawCenteredString(mc.font, Component.translatable("hud.mod_template.game.word." + word), 0, 0, color | alpha << 24);
            g.pose().popPose();
            if (total > 0) {
                String p = Math.min(done, total) + "/" + total + (streak >= 3 ? "  ×" + streak : "");
                g.drawCenteredString(mc.font, p, cx, cy + 24, 0xE8DCC0 | alpha << 24);
            }
        });
    }
}
