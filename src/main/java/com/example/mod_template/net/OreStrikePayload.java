package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -> Server payload reporting a pickaxe strike on a specific ore face (pos, facing) at local pixel (u, v).
 */
public record OreStrikePayload(BlockPos pos, Direction facing, float u, float v) implements CustomPacketPayload {

    public static final Type<OreStrikePayload> TYPE = new Type<>(ModTemplate.id("ore_strike"));

    public static final StreamCodec<FriendlyByteBuf, OreStrikePayload> CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, OreStrikePayload::pos,
        Direction.STREAM_CODEC, OreStrikePayload::facing,
        ByteBufCodecs.FLOAT, OreStrikePayload::u,
        ByteBufCodecs.FLOAT, OreStrikePayload::v,
        OreStrikePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
