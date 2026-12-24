package com.example.mod_template.starfall;

import com.example.mod_template.ModTemplate;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * What a client knows of the star: for the zone's edge, the star's light and the compass.
 *
 * @param stage 0 none, 1 announced, 2 fallen
 * @param left  milliseconds until it falls (announced), the zone closes (fallen) or the next one (none; -1 never)
 */
public record StarfallZone(int stage, ResourceLocation dimension, BlockPos center, int radius, long left) implements CustomPacketPayload {
    public static final Type<StarfallZone> TYPE = new Type<>(ModTemplate.id("starfall_zone"));
    public static final StreamCodec<ByteBuf, StarfallZone> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, StarfallZone::stage,
        ResourceLocation.STREAM_CODEC, StarfallZone::dimension, BlockPos.STREAM_CODEC, StarfallZone::center,
        ByteBufCodecs.VAR_INT, StarfallZone::radius, ByteBufCodecs.VAR_LONG, StarfallZone::left, StarfallZone::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
