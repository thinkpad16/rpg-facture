package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import io.netty.buffer.ByteBuf;
import java.util.Map;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** The levels at which dishes and crops open ({@link com.example.mod_template.unlock.Unlocks}), server → client. */
public record UnlockTablePayload(Map<ResourceLocation, Integer> dishes, Map<ResourceLocation, Integer> plants,
                                 Map<ResourceLocation, Integer> crops, Map<ResourceLocation, Integer> forged,
                                 Map<ResourceLocation, Integer> cropBlocks)
    implements CustomPacketPayload {

    public static final Type<UnlockTablePayload> TYPE = new Type<>(ModTemplate.id("unlock_table"));

    private static final StreamCodec<ByteBuf, Map<ResourceLocation, Integer>> MAP = ByteBufCodecs
        .<ByteBuf, ResourceLocation, Integer, Map<ResourceLocation, Integer>>map(
            java.util.HashMap::new, ResourceLocation.STREAM_CODEC, ByteBufCodecs.VAR_INT, 1 << 16);

    public static final StreamCodec<ByteBuf, UnlockTablePayload> CODEC = StreamCodec.composite(
        MAP, UnlockTablePayload::dishes, MAP, UnlockTablePayload::plants, MAP, UnlockTablePayload::crops,
        MAP, UnlockTablePayload::forged, MAP, UnlockTablePayload::cropBlocks, UnlockTablePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
