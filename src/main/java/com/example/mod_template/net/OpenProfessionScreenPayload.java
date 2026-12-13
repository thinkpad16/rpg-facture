package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> Client: open the profession chart. Empty strings mean "no preference" (the last viewed
 * profession / no perk focus).
 *
 * @param profession profession id ("miner", "cook", …) or ""
 * @param perk       perk id to select and scroll to, or ""
 */
public record OpenProfessionScreenPayload(String profession, String perk) implements CustomPacketPayload {

    public static final Type<OpenProfessionScreenPayload> TYPE = new Type<>(ModTemplate.id("open_profession_screen"));

    public static final StreamCodec<FriendlyByteBuf, OpenProfessionScreenPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, OpenProfessionScreenPayload::profession,
        ByteBufCodecs.STRING_UTF8, OpenProfessionScreenPayload::perk,
        OpenProfessionScreenPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
