package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import io.netty.buffer.ByteBuf;
import java.util.Map;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;


/** Public cultivar names in bounded batches. Empty labels revoke a moderated name. */
public record CultivarLabels(Map<String, String> labels) implements CustomPacketPayload {

    public static final Type<CultivarLabels> TYPE = new Type<>(ModTemplate.id("cultivar_labels"));

    public static final StreamCodec<ByteBuf, CultivarLabels> CODEC = ByteBufCodecs
        .<ByteBuf, String, String, Map<String, String>>map(
            java.util.HashMap::new, ByteBufCodecs.stringUtf8(1024), ByteBufCodecs.stringUtf8(128), 128)
        .map(CultivarLabels::new, CultivarLabels::labels);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
