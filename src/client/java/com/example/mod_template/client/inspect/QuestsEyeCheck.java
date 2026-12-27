package com.example.mod_template.client.inspect;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.quest.HidingProbe;
import java.util.ArrayDeque;
import java.util.Deque;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/**
 * Dev-only, on with {@code FALLEN_EDEN_QUESTS=5}: stands where a story sends the player ({@code FALLEN_EDEN_SPOTS}, «quest x y z;…»),
 * waits for the hiding place as a player would and takes pictures on the way to it. A disposable world only.
 */
public final class QuestsEyeCheck {

    private static final Deque<String> SPOTS = new ArrayDeque<>();
    private static String quest;
    private static int ticks;
    private static int since;
    private static int stage;
    private static BlockPos place;

    private QuestsEyeCheck() {
    }

    public static void register() {
        if (!"5".equals(System.getenv("FALLEN_EDEN_QUESTS"))) {
            return;
        }
        SPOTS.addAll(java.util.List.of(System.getenv("FALLEN_EDEN_SPOTS").split(";")));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null || mc.player == null || mc.getOverlay() != null || ++ticks < 60) {
                return;
            }
            mc.options.pauseOnLostFocus = false; // not saved
            if (mc.screen != null && stage != 4) {
                mc.setScreen(null);
            }
            step(mc);
        });
    }

    private static void step(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        since++;
        if (stage == 0) {
            if (SPOTS.isEmpty()) {
                ModTemplate.LOGGER.info("EYE end");
                Runtime.getRuntime().halt(0);
            }
            String[] s = SPOTS.poll().split(" ");
            quest = s[0];
            server.submit(() -> HidingProbe.stand(player(mc), quest, Integer.parseInt(s[1]), Integer.parseInt(s[2]), Integer.parseInt(s[3]))).join();
            go(1);
        } else if (stage == 1 && since % 10 == 0 && since > 60) {
            place = server.submit(() -> HidingProbe.place(player(mc), quest)).join();
            if (place != null) {
                ModTemplate.LOGGER.info("EYE {} turned up after {} s at {} from {}", quest, since / 20, place.toShortString(), mc.player.blockPosition().toShortString());
                look(mc);
                go(2);
            } else if (since > 20 * 60) {
                ModTemplate.LOGGER.info("EYE {} nothing in a minute: {}", quest, server.submit(() -> HidingProbe.why(player(mc), quest)).join());
                go(0);
            }
        } else if (stage == 2 && since == 30) {
            shot(mc, "far");
            mc.setScreen(new com.example.mod_template.client.profession.ProfessionScreen());
            go(4);
        } else if (stage == 4 && since == 40) {
            hover(mc);
        } else if (stage == 4 && since == 50) {
            shot(mc, "menu");
            mc.setScreen(null);
            server.submit(() -> HidingProbe.near(player(mc), place, 5)).join();
            go(3);
        } else if (stage == 3 && since == 10) {
            look(mc);
        } else if (stage == 3 && since == 40) {
            shot(mc, "near");
            go(0);
        }
    }

    /** The mouse over the bar of experience, where the quest is told. */
    private static void hover(Minecraft mc) {
        try {
            var bar = mc.screen.getClass().getDeclaredField("xpBarRect");
            bar.setAccessible(true);
            Object rect = bar.get(mc.screen);
            if (rect == null) {
                ModTemplate.LOGGER.info("EYE no bar in the menu");
                return;
            }
            double scale = mc.getWindow().getGuiScale();
            int[] at = new int[4];
            int n = 0;
            for (var c : rect.getClass().getRecordComponents()) {
                c.getAccessor().setAccessible(true);
                at[n++] = ((Number) c.getAccessor().invoke(rect)).intValue();
            }
            for (String[] f : new String[][] {{"xpos", "0"}, {"ypos", "1"}}) {
                var field = net.minecraft.client.MouseHandler.class.getDeclaredField(f[0]);
                field.setAccessible(true);
                int i = Integer.parseInt(f[1]);
                field.setDouble(mc.mouseHandler, (at[i] + at[i + 2]) / 2.0 * scale);
            }
        } catch (ReflectiveOperationException e) {
            ModTemplate.LOGGER.error("EYE no hover", e);
        }
    }

    private static void go(int to) {
        stage = to;
        since = 0;
    }

    private static ServerPlayer player(Minecraft mc) {
        return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
    }

    private static void look(Minecraft mc) {
        mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, place.getCenter());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "eye_" + quest.replace('/', '_') + "_" + name + ".png", mc.getMainRenderTarget(), m -> { });
    }
}
