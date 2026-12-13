package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C2S payload sent when a player clicks a 2-block tall {@code RpgReedBlock} cattail clump.
 * {@code pos} always refers to the {@code LOWER} root block hosting the {@code RpgReedBlockEntity}.
 */
public record ReedHarvestPayload(BlockPos pos, float relX, float relY, float relZ)
    implements CustomPacketPayload {

    public static final Type<ReedHarvestPayload> TYPE = new Type<>(ModTemplate.id("reed_harvest"));

    public static final StreamCodec<FriendlyByteBuf, ReedHarvestPayload> CODEC = StreamCodec.of(
        (buf, payload) -> {
            buf.writeBlockPos(payload.pos);
            buf.writeFloat(payload.relX);
            buf.writeFloat(payload.relY);
            buf.writeFloat(payload.relZ);
        },
        buf -> new ReedHarvestPayload(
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
