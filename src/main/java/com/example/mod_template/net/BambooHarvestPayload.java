package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C2S payload sent when a player clicks a vertical joint slice ring on an {@code RpgBambooBlock} stalk.
 * Coordinates {@code (relX, relY, relZ)} are relative to {@code pos}.
 */
public record BambooHarvestPayload(BlockPos pos, float relX, float relY, float relZ)
    implements CustomPacketPayload {

    public static final Type<BambooHarvestPayload> TYPE = new Type<>(ModTemplate.id("bamboo_harvest"));

    public static final StreamCodec<FriendlyByteBuf, BambooHarvestPayload> CODEC = StreamCodec.of(
        (buf, payload) -> {
            buf.writeBlockPos(payload.pos);
            buf.writeFloat(payload.relX);
            buf.writeFloat(payload.relY);
            buf.writeFloat(payload.relZ);
        },
        buf -> new BambooHarvestPayload(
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
