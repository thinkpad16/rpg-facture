package com.example.mod_template.client.quest;

import com.example.mod_template.client.profession.ProfessionUiPrefs;
import com.example.mod_template.quest.QuestView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;

/**
 * The tasks of a mentor's quest at the edge of the screen: they come when a quest is taken, when something in it moves
 * and while the player talks to a mentor, and go by themselves. A click on the quest in the profession menu keeps them.
 * Only for an NPCs_LD without a journal: a newer one lists the quests on the screen itself ({@link QuestJournal}).
 */
public final class QuestTracker {

    private static final int WIDTH = 172;
    private static final int TOP = 34;
    private static final int TAKEN = 14 * 20;
    private static final int MOVED = 7 * 20;
    private static final String TALK = "net.ledok.npcsld.client.DialogScreen";

    /** Ticks each quest still stays. */
    private static final Map<String, Integer> LEFT = new LinkedHashMap<>();
    private static float shown;
    private static float before;

    private QuestTracker() {
    }

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(QuestTracker::tick);
        HudRenderCallback.EVENT.register((g, counter) -> draw(g, counter.getGameTimeDeltaPartialTick(false)));
    }

    static void clear() {
        LEFT.clear();
        shown = before = 0;
    }

    /** What the server says now against what it said last. */
    static void moved(QuestView was, QuestView now) {
        for (QuestView.Line l : now.lines()) {
            if (!l.taken()) {
                continue;
            }
            QuestView.Line old = was.lines().stream().filter(o -> o.quest().equals(l.quest())).findFirst().orElse(null);
            if (old == null || !old.taken() || old.tasks().size() != l.tasks().size() || !texts(old).equals(texts(l))) {
                LEFT.merge(l.quest(), TAKEN, Math::max);
            } else if (l.ready() != old.ready() || further(old, l)) {
                LEFT.merge(l.quest(), MOVED, Math::max);
            }
        }
        LEFT.keySet().removeIf(q -> now.lines().stream().noneMatch(l -> l.taken() && l.quest().equals(q)));
    }

    private static List<String> texts(QuestView.Line l) {
        return l.tasks().stream().map(t -> t.text().getString()).toList();
    }

    private static boolean further(QuestView.Line old, QuestView.Line now) {
        for (int i = 0; i < now.tasks().size(); i++) {
            if (now.tasks().get(i).done() > old.tasks().get(i).done()) {
                return true;
            }
        }
        return false;
    }

    private static boolean talks(Minecraft mc) {
        return mc.screen != null && mc.screen.getClass().getName().equals(TALK);
    }

    private static void tick(Minecraft mc) {
        before = shown;
        if (mc.level == null) {
            clear();
            return;
        }
        Screen s = mc.screen;
        if (s == null || s instanceof ChatScreen) { // time stands while the player reads something else
            LEFT.replaceAll((q, t) -> t - 1);
            LEFT.values().removeIf(t -> t <= 0);
        }
        boolean want = !QuestJournal.shown() && !lines(mc).isEmpty() && (s == null || s instanceof ChatScreen || talks(mc));
        float step = ProfessionUiPrefs.calm() ? 1 : 0.14f;
        shown = Mth.clamp(shown + (want ? step : -step), 0, 1);
        if (shown > 0 && want) {
            last = lines(mc);
        }
    }

    private static List<QuestView.Line> last = List.of();

    private static List<QuestView.Line> lines(Minecraft mc) {
        boolean all = ProfessionUiPrefs.questsPinned() || talks(mc);
        return ClientQuests.view().lines().stream().filter(l -> l.taken() && (all || LEFT.containsKey(l.quest()))).limit(2).toList();
    }

    private static void draw(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        float in = Mth.lerp(partial, before, shown);
        if (in <= 0.02f || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) {
            return;
        }
        in = in * in * (3 - 2 * in);
        int width = Math.min(WIDTH, g.guiWidth() * 2 / 5);
        int alpha = Mth.clamp((int) (in * 255), 8, 255);
        g.pose().pushPose();
        g.pose().translate(-(1 - in) * 24, 0, 0);
        int y = TOP;
        for (QuestView.Line l : last) {
            y += card(g, mc.font, l, 5, y, width, alpha) + 4;
        }
        g.pose().popPose();
    }

    private record Row(String text, int x, int color, String end) {
    }

    private static int card(GuiGraphics g, Font font, QuestView.Line l, int x, int y, int width, int alpha) {
        List<Row> rows = new ArrayList<>();
        for (QuestView.Task t : l.tasks()) {
            boolean done = t.done() >= t.count();
            String end = done ? "" : t.count() > 1 ? t.done() + "/" + t.count() : "";
            int ink = done ? 0x8FBF76 : 0xF1E6CE;
            List<String> words = split(font, t.text(), width - 22 - (end.isEmpty() ? 0 : font.width(end) + 4));
            for (int i = 0; i < words.size(); i++) {
                rows.add(new Row(words.get(i), i == 0 ? (done ? -2 : -1) : 0, ink, i == 0 ? end : ""));
            }
            if (!done && !t.note().getString().isEmpty()) {
                for (String w : split(font, t.note(), width - 22)) {
                    rows.add(new Row(w, 0, 0xA99C84, ""));
                }
            }
        }
        if (l.ready()) {
            for (String w : split(font, ClientQuests.see(l), width - 14)) {
                rows.add(new Row(w, 1, 0xF4CE62, ""));
            }
        }
        List<String> title = split(font, l.title(), width - 14);
        int height = 8 + title.size() * 10 + 2 + rows.size() * 10;
        g.fill(x, y, x + width, y + height, tint(0x1C130C, alpha * 200 / 255));
        g.fill(x, y, x + 2, y + height, tint(l.ready() ? 0x7FB65A : 0xD9A441, alpha));
        g.fill(x + 2, y, x + width, y + 1, tint(0x5A4228, alpha));
        g.fill(x + 2, y + height - 1, x + width, y + height, tint(0x0E0906, alpha));
        int at = y + 5;
        for (String t : title) {
            g.drawString(font, t, x + 8, at, tint(0xF4CE62, alpha), true);
            at += 10;
        }
        at += 2;
        for (Row r : rows) {
            if (r.x < 0) {
                g.drawString(font, r.x == -2 ? "✔" : "•", x + 7, at, tint(r.color, alpha), false);
            }
            g.drawString(font, r.text, x + (r.x == 1 ? 8 : 16), at, tint(r.color, alpha), false);
            if (!r.end.isEmpty()) {
                g.drawString(font, r.end, x + width - 5 - font.width(r.end), at, tint(0xF4CE62, alpha), false);
            }
            at += 10;
        }
        return height;
    }

    private static List<String> split(Font font, Component text, int width) {
        return font.getSplitter().splitLines(text, Math.max(40, width), Style.EMPTY).stream().map(net.minecraft.network.chat.FormattedText::getString).toList();
    }

    private static int tint(int rgb, int alpha) {
        return Mth.clamp(alpha, 0, 255) << 24 | rgb;
    }
}
