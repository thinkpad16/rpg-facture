package com.example.mod_template.client.quest;

import com.example.mod_template.profession.Profession;
import com.example.mod_template.quest.QuestContent;
import com.example.mod_template.quest.QuestIds;
import com.example.mod_template.quest.QuestView;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.Nullable;

/** What the server last said of the mentors' quests, for the profession menu and the royal table. */
public final class ClientQuests {

    private static QuestView view = QuestView.EMPTY;
    private static List<String> ids = List.of();

    private ClientQuests() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(QuestView.TYPE, (payload, context) -> context.client().execute(() -> {
            QuestTracker.moved(view, payload);
            view = payload;
        }));
        ClientPlayNetworking.registerGlobalReceiver(QuestIds.TYPE, (payload, context) -> context.client().execute(() -> ids = payload.ids()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            view = QuestView.EMPTY;
            ids = List.of();
            QuestTracker.clear();
        }));
        QuestTracker.register();
        EntityRendererRegistry.register(QuestContent.HIDDEN_FIND, HiddenFindRenderer::new);
    }

    static QuestView view() {
        return view;
    }

    /** Every quest of the server, known only to whoever may change them. */
    public static List<String> ids() {
        return ids;
    }

    /** A trial stands before taking up this profession. */
    public static boolean entry(Profession p) {
        return view.entry().contains(p.id());
    }

    /** A gate holds the level. */
    public static boolean held(Profession p) {
        return view.held().contains(p.id());
    }

    /** The next rank of mastery waits for a quest. */
    public static boolean rankWaits(@Nullable Profession p) {
        return p != null && view.ranks().contains(p.id());
    }

    /** The quest to show for a profession: one under way before one on offer. */
    @Nullable
    public static QuestView.Line line(Profession p) {
        QuestView.Line offered = null;
        for (QuestView.Line l : view.lines()) {
            if (l.profession().equals(p.id())) {
                if (l.taken()) {
                    return l;
                }
                offered = offered == null ? l : offered;
            }
        }
        return offered;
    }

    /** All quests of a profession in words: the title, the tasks and whom to see. */
    public static List<Component> tooltip(Profession p) {
        List<Component> out = new ArrayList<>();
        for (QuestView.Line l : view.lines()) {
            if (!l.profession().equals(p.id())) {
                continue;
            }
            if (!out.isEmpty()) {
                out.add(Component.empty());
            }
            out.add(l.title().copy().withStyle(ChatFormatting.GOLD));
            for (QuestView.Task t : l.tasks()) {
                boolean done = t.done() >= t.count();
                MutableComponent line = Component.literal(done ? "✔ " : "• ").append(t.text());
                if (t.count() > 1) {
                    line.append(" " + t.done() + "/" + t.count());
                }
                wrap(out, line, done ? ChatFormatting.GREEN : ChatFormatting.WHITE);
                if (!t.note().getString().isEmpty()) {
                    wrap(out, t.note(), ChatFormatting.GRAY);
                }
            }
            out.add(see(l));
        }
        return out;
    }

    /** A tooltip does not break its lines by itself, and these are whole sentences. */
    private static void wrap(List<Component> out, Component text, ChatFormatting color) {
        net.minecraft.client.Minecraft.getInstance().font.getSplitter().splitLines(text, 230, net.minecraft.network.chat.Style.EMPTY)
            .forEach(l -> out.add(Component.literal(l.getString()).withStyle(color)));
    }

    /** «Поговори: Гордій (120 64 -300)». */
    public static Component see(QuestView.Line l) {
        MutableComponent who = l.mentor().copy();
        if (!l.where().isEmpty()) {
            who.append(" (" + l.where() + ")");
        }
        return Component.translatable(l.ready() || !l.taken() ? "ui.mod_template.quest.see" : "ui.mod_template.quest.see_after", who)
            .withStyle(l.ready() || !l.taken() ? ChatFormatting.YELLOW : ChatFormatting.GRAY);
    }
}
