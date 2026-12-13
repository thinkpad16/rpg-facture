package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C2S payload sent when a player clicks a 3D harvesting node on a connected {@code RpgMossBlock} carpet.
 * Coordinates {@code (relX, relY, relZ)} are relative to {@code pos} for high precision at any world coordinate.
 */
public record MossHarvestPayload(BlockPos pos, Direction face, float relX, float relY, float relZ)
    implements CustomPacketPayload {

    public static final Type<MossHarvestPayload> TYPE = new Type<>(ModTemplate.id("moss_harvest"));

    public static final StreamCodec<FriendlyByteBuf, MossHarvestPayload> CODEC = StreamCodec.of(
        (buf, payload) -> {
            buf.writeBlockPos(payload.pos);
            buf.writeEnum(payload.face);
            buf.writeFloat(payload.relX);
            buf.writeFloat(payload.relY);
            buf.writeFloat(payload.relZ);
        },
        buf -> new MossHarvestPayload(
            buf.readBlockPos(),
            buf.readEnum(Direction.class),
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
