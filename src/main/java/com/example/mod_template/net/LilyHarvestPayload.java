package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C2S payload sent when a player clicks a floating {@code RpgLilyBlock} water lily blossom.
 */
public record LilyHarvestPayload(BlockPos pos, float relX, float relY, float relZ)
    implements CustomPacketPayload {

    public static final Type<LilyHarvestPayload> TYPE = new Type<>(ModTemplate.id("lily_harvest"));

    public static final StreamCodec<FriendlyByteBuf, LilyHarvestPayload> CODEC = StreamCodec.of(
        (buf, payload) -> {
            buf.writeBlockPos(payload.pos);
            buf.writeFloat(payload.relX);
            buf.writeFloat(payload.relY);
            buf.writeFloat(payload.relZ);
        },
        buf -> new LilyHarvestPayload(
            buf.readBlockPos(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat()
        )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
