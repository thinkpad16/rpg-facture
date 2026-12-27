package com.example.mod_template.quest;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/** One player's quests: what is done, what is under way and what they chose in the stories. */
public final class QuestLog {

    /** A quest under way. The lists have one place for every task of the current part. */
    public static final class Active {
        private int part;
        private final List<Integer> progress = new ArrayList<>();
        /** Marks the quest items of a task: after «I lost it» the old one is worth nothing. */
        private final List<Integer> marks = new ArrayList<>();
        /** Where the hiding places of the part lie, by task. */
        private final Map<String, GlobalPos> places = new TreeMap<>();
        /** What the dialog said of the part's tasks when the player took them on, by task: later edits touch nobody halfway. */
        private final Map<String, Quest.Change> changes = new TreeMap<>();

        private static final Codec<Active> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("part", 0).forGetter(a -> a.part),
            Codec.INT.listOf().optionalFieldOf("progress", List.of()).forGetter(a -> a.progress),
            Codec.INT.listOf().optionalFieldOf("marks", List.of()).forGetter(a -> a.marks),
            Codec.unboundedMap(Codec.STRING, GlobalPos.CODEC).optionalFieldOf("places", Map.of()).forGetter(a -> a.places),
            Codec.unboundedMap(Codec.STRING, Quest.Change.CODEC).optionalFieldOf("changes", Map.of()).forGetter(a -> a.changes)
        ).apply(i, (part, progress, marks, places, changes) -> {
            Active a = new Active();
            a.part = Math.max(0, part);
            a.progress.addAll(progress);
            a.marks.addAll(marks);
            a.places.putAll(places);
            a.changes.putAll(changes);
            return a;
        }));

        public int part() {
            return part;
        }

        public int progress(int task) {
            return task < progress.size() ? progress.get(task) : 0;
        }

        public void progress(int task, int value) {
            fill(progress, task);
            progress.set(task, Math.max(0, value));
        }

        public int mark(int task) {
            return task < marks.size() ? marks.get(task) : 0;
        }

        public void newMark(int task) {
            fill(marks, task);
            marks.set(task, marks.get(task) + 1);
        }

        @Nullable
        public GlobalPos place(int task) {
            return places.get(Integer.toString(task));
        }

        public void place(int task, @Nullable GlobalPos pos) {
            if (pos == null) {
                places.remove(Integer.toString(task));
            } else {
                places.put(Integer.toString(task), pos);
            }
        }

        /** The current part's tasks as this player has them; empty when the datapack made the quest shorter. */
        public List<Quest.Task> tasks(Quest q) {
            if (part >= q.parts().size()) {
                return List.of();
            }
            List<Quest.Task> all = q.parts().get(part).tasks();
            if (changes.isEmpty()) {
                return all;
            }
            List<Quest.Task> mine = new ArrayList<>(all);
            for (int i = 0; i < mine.size(); i++) {
                Quest.Change c = changes.get(Integer.toString(i));
                if (c != null) {
                    mine.set(i, c.on(mine.get(i)));
                }
            }
            return mine;
        }

        public MutableComponent text(Quest q, int task) {
            Quest.Change c = changes.get(Integer.toString(task));
            return c == null || c.text().isBlank() ? q.taskText(part, task) : Component.translatableWithFallback(c.text(), c.text());
        }

        public void change(int task, Quest.Change change) {
            changes.put(Integer.toString(task), change);
        }

        public void part(int next) {
            part = Math.max(0, next);
            progress.clear();
            marks.clear();
            places.clear();
            changes.clear();
        }

        private static void fill(List<Integer> list, int upTo) {
            while (list.size() <= upTo) {
                list.add(0);
            }
        }
    }

    public static final Codec<QuestLog> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.unboundedMap(Codec.STRING, Codec.BOOL).optionalFieldOf("done", Map.of()).forGetter(l -> l.done),
        Codec.unboundedMap(Codec.STRING, Active.CODEC).optionalFieldOf("active", Map.of()).forGetter(l -> l.active),
        Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("choices", Map.of()).forGetter(l -> l.choices),
        Codec.STRING.listOf().optionalFieldOf("owed", List.of()).forGetter(l -> List.copyOf(l.owed))
    ).apply(i, (done, active, choices, owed) -> {
        QuestLog log = new QuestLog();
        log.done.putAll(done);
        log.active.putAll(active);
        log.choices.putAll(choices);
        log.owed.addAll(owed);
        return log;
    }));

    public static final AttachmentType<QuestLog> ATTACHMENT = AttachmentRegistry.create(ModTemplate.id("quests"),
        builder -> builder.persistent(CODEC).copyOnDeath().initializer(QuestLog::new));

    /** Quest id → whether it was rewarded (false: an admin opened the way without the quest). */
    private final Map<String, Boolean> done = new TreeMap<>();
    private final Map<String, Active> active = new TreeMap<>();
    private final Map<String, String> choices = new TreeMap<>();
    /** Quests an admin finished while the player was away: their rewards wait for the player. */
    private final Set<String> owed = new TreeSet<>();

    public static QuestLog of(ServerPlayer player) {
        return player.getAttachedOrCreate(ATTACHMENT);
    }

    public static void init() {
        // loads the class, so the attachment is known before a player comes in
    }

    public boolean done(String quest) {
        return done.containsKey(quest);
    }

    public boolean rewarded(String quest) {
        return done.getOrDefault(quest, false);
    }

    public Map<String, Boolean> allDone() {
        return Collections.unmodifiableMap(done);
    }

    public void finish(String quest, boolean rewarded) {
        active.remove(quest);
        done.put(quest, rewarded);
    }

    public void owe(String quest) {
        owed.add(quest);
    }

    public Set<String> owed() {
        return Collections.unmodifiableSet(owed);
    }

    public void paid(String quest) {
        owed.remove(quest);
    }

    public Active active(String quest) {
        return active.get(quest);
    }

    public Map<String, Active> allActive() {
        return Collections.unmodifiableMap(active);
    }

    public Active start(String quest) {
        done.remove(quest);
        Active a = new Active();
        active.put(quest, a);
        return a;
    }

    /** Forgets the quest altogether: it can be taken again from the start. */
    public boolean forget(String quest) {
        choices.remove(quest);
        owed.remove(quest);
        return active.remove(quest) != null | done.remove(quest) != null;
    }

    public void clear() {
        done.clear();
        active.clear();
        choices.clear();
        owed.clear();
    }

    public String choice(String quest) {
        return choices.getOrDefault(quest, "");
    }

    public void choose(String quest, String value) {
        choices.put(quest, value);
    }
}
