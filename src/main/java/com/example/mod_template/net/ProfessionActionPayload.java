package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -> Server: something the player did in the profession chart. The server re-checks it against the rules
 * and answers with a fresh {@link ProfessionSyncPayload} either way.
 *
 * @param action     {@link #CHOOSE}, {@link #ABANDON}, {@link #LEARN} or {@link #RESPEC}
 * @param profession profession id
 * @param perks      for {@link #LEARN}: perk ids, one per rank, in the order they were planned
 * @param seenXp     for {@link #ABANDON} and {@link #RESPEC}: the total experience the confirmed price was worked out
 *                   from. When it is no longer true the server takes nothing. {@link #ANY_XP} for the other actions
 */
public record ProfessionActionPayload(int action, String profession, List<String> perks, long seenXp) implements CustomPacketPayload {

    public static final int CHOOSE = 0;
    public static final int ABANDON = 1;
    public static final int LEARN = 2;
    public static final int RESPEC = 3;

    public static final long ANY_XP = -1L;

    /** No chart plan is anywhere near this long; longer lists are refused outright. */
    public static final int MAX_PERKS = 128;

    public static final Type<ProfessionActionPayload> TYPE = new Type<>(ModTemplate.id("profession_action"));

    public static final StreamCodec<FriendlyByteBuf, ProfessionActionPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, ProfessionActionPayload::action,
        ByteBufCodecs.stringUtf8(64), ProfessionActionPayload::profession,
        ByteBufCodecs.stringUtf8(64).apply(ByteBufCodecs.list(MAX_PERKS)), ProfessionActionPayload::perks,
        ByteBufCodecs.VAR_LONG, ProfessionActionPayload::seenXp,
        ProfessionActionPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
