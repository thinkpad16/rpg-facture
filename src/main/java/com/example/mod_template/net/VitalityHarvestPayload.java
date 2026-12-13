package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -> Server payload reporting a 3D harvesting click on an {@code RpgVitalityBushBlock}
 * at block-local coordinates {@code (hitX, hitY, hitZ) in [0..1]}.
 */
public record VitalityHarvestPayload(BlockPos pos, float hitX, float hitY, float hitZ) implements CustomPacketPayload {

    public static final Type<VitalityHarvestPayload> TYPE = new Type<>(ModTemplate.id("vitality_harvest"));

    public static final StreamCodec<FriendlyByteBuf, VitalityHarvestPayload> CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, VitalityHarvestPayload::pos,
        ByteBufCodecs.FLOAT, VitalityHarvestPayload::hitX,
        ByteBufCodecs.FLOAT, VitalityHarvestPayload::hitY,
        ByteBufCodecs.FLOAT, VitalityHarvestPayload::hitZ,
        VitalityHarvestPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
