package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -> Server payload reporting a 3D harvesting click on an {@code RpgHerbBlock}
 * at block-local coordinates {@code (hitX, hitY, hitZ) in [0..1]}.
 */
public record HerbHarvestPayload(BlockPos pos, float hitX, float hitY, float hitZ) implements CustomPacketPayload {

    public static final Type<HerbHarvestPayload> TYPE = new Type<>(ModTemplate.id("herb_harvest"));

    public static final StreamCodec<FriendlyByteBuf, HerbHarvestPayload> CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, HerbHarvestPayload::pos,
        ByteBufCodecs.FLOAT, HerbHarvestPayload::hitX,
        ByteBufCodecs.FLOAT, HerbHarvestPayload::hitY,
        ByteBufCodecs.FLOAT, HerbHarvestPayload::hitZ,
        HerbHarvestPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
