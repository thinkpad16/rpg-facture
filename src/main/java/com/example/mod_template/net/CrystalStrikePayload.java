package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** C2S payload carrying the exact 3D local hit point (0..1) of a pickaxe strike on an {@code RpgCrystalBlock}. */
public record CrystalStrikePayload(BlockPos pos, float localX, float localY, float localZ) implements CustomPacketPayload {

    public static final Type<CrystalStrikePayload> TYPE = new Type<>(ModTemplate.id("crystal_strike"));

    public static final StreamCodec<ByteBuf, CrystalStrikePayload> CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, CrystalStrikePayload::pos,
        ByteBufCodecs.FLOAT, CrystalStrikePayload::localX,
        ByteBufCodecs.FLOAT, CrystalStrikePayload::localY,
        ByteBufCodecs.FLOAT, CrystalStrikePayload::localZ,
        CrystalStrikePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
