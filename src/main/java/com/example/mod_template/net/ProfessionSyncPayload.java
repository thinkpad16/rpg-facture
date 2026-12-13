package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.profession.PlayerProfessions;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> Client: the player's whole profession progress (levels, experience, learned perks). */
public record ProfessionSyncPayload(PlayerProfessions data) implements CustomPacketPayload {

    public static final Type<ProfessionSyncPayload> TYPE = new Type<>(ModTemplate.id("profession_sync"));

    public static final StreamCodec<ByteBuf, ProfessionSyncPayload> CODEC =
        ByteBufCodecs.fromCodec(PlayerProfessions.CODEC).map(ProfessionSyncPayload::new, ProfessionSyncPayload::data);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
