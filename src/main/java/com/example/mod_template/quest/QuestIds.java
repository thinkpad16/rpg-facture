package com.example.mod_template.quest;

import com.example.mod_template.ModTemplate;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server → client, only to whoever may change quests: all quests there are, for the picker in the dialog editor. */
public record QuestIds(List<String> ids) implements CustomPacketPayload {

    public static final Type<QuestIds> TYPE = new Type<>(ModTemplate.id("quest_ids"));
    public static final StreamCodec<RegistryFriendlyByteBuf, QuestIds> CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), QuestIds::ids, QuestIds::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
