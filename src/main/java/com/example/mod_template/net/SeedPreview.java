package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Only an opaque ticket goes back to the server. No client-supplied result, price or level. */
public record SeedPreview(int ticket, String genome, int stars, int cost, String upgrade) implements CustomPacketPayload {
    public static final Type<SeedPreview> TYPE = new Type<>(ModTemplate.id("seed_preview"));
    public static final StreamCodec<ByteBuf,SeedPreview> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, SeedPreview::ticket, ByteBufCodecs.stringUtf8(1024), SeedPreview::genome,
        ByteBufCodecs.VAR_INT, SeedPreview::stars, ByteBufCodecs.VAR_INT, SeedPreview::cost,
        ByteBufCodecs.stringUtf8(1024), SeedPreview::upgrade, SeedPreview::new);
    @Override public Type<SeedPreview> type() { return TYPE; }

    public record Confirm(int ticket, boolean upgrade) implements CustomPacketPayload {
        public static final Type<Confirm> TYPE = new Type<>(ModTemplate.id("seed_confirm"));
        public static final StreamCodec<ByteBuf,Confirm> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Confirm::ticket, ByteBufCodecs.BOOL, Confirm::upgrade, Confirm::new);
        @Override public Type<Confirm> type() { return TYPE; }
    }
}
