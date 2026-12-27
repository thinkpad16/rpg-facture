package com.example.mod_template.quest;

import com.example.mod_template.ModTemplate;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server → client: all the player's screens need to know of the quests.
 *
 * @param entry professions a trial stands before
 * @param held  professions a gate holds now
 * @param ranks professions whose next rank of mastery waits for a quest
 * @param lines quests offered or under way
 */
public record QuestView(List<String> entry, List<String> held, List<String> ranks, List<Line> lines) implements CustomPacketPayload {

    public static final QuestView EMPTY = new QuestView(List.of(), List.of(), List.of(), List.of());

    /** @param note a grey line under the task: where it hides, or that the thing is lost; empty for none */
    public record Task(Component text, int done, int count, Component note) {
        static final StreamCodec<RegistryFriendlyByteBuf, Task> CODEC = StreamCodec.composite(
            ComponentSerialization.STREAM_CODEC, Task::text, ByteBufCodecs.VAR_INT, Task::done,
            ByteBufCodecs.VAR_INT, Task::count, ComponentSerialization.STREAM_CODEC, Task::note, Task::new);
    }

    public record Line(String quest, String profession, Component title, Component mentor, String where, boolean taken,
                       boolean ready, List<Task> tasks) {
        static final StreamCodec<RegistryFriendlyByteBuf, Line> CODEC = StreamCodec.of((b, l) -> {
            b.writeUtf(l.quest);
            b.writeUtf(l.profession);
            ComponentSerialization.STREAM_CODEC.encode(b, l.title);
            ComponentSerialization.STREAM_CODEC.encode(b, l.mentor);
            b.writeUtf(l.where);
            b.writeBoolean(l.taken);
            b.writeBoolean(l.ready);
            Task.CODEC.apply(ByteBufCodecs.list()).encode(b, l.tasks);
        }, b -> new Line(b.readUtf(), b.readUtf(), ComponentSerialization.STREAM_CODEC.decode(b),
            ComponentSerialization.STREAM_CODEC.decode(b), b.readUtf(), b.readBoolean(), b.readBoolean(),
            Task.CODEC.apply(ByteBufCodecs.list()).decode(b)));
    }

    public static final Type<QuestView> TYPE = new Type<>(ModTemplate.id("quest_view"));
    private static final StreamCodec<io.netty.buffer.ByteBuf, List<String>> IDS = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list());

    public static final StreamCodec<RegistryFriendlyByteBuf, QuestView> CODEC = StreamCodec.composite(
        IDS, QuestView::entry, IDS, QuestView::held, IDS, QuestView::ranks,
        Line.CODEC.apply(ByteBufCodecs.list()), QuestView::lines, QuestView::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
