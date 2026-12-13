package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import io.netty.buffer.ByteBuf;
import java.util.Map;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> Client: the rank (I..IV) of every item planted or harvested from a crop. The server knows it from the
 * crops' loot tables, which the client never sees; the client uses it for tooltips.
 */
public record CropTiersPayload(Map<ResourceLocation, Integer> tiers) implements CustomPacketPayload {

    public static final Type<CropTiersPayload> TYPE = new Type<>(ModTemplate.id("crop_tiers"));

    public static final StreamCodec<ByteBuf, CropTiersPayload> CODEC = ByteBufCodecs
        .<ByteBuf, ResourceLocation, Integer, Map<ResourceLocation, Integer>>map(
            java.util.HashMap::new, ResourceLocation.STREAM_CODEC, ByteBufCodecs.VAR_INT, 4096)
        .map(CropTiersPayload::new, CropTiersPayload::tiers);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
