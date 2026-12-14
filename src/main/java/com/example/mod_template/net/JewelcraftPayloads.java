package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The jeweler's work at the table: the recipe book for the client, opening the list, and the piece chosen. */
public final class JewelcraftPayloads {

    private JewelcraftPayloads() {
    }

    /** Server → client: every jewelcraft recipe, as its JSON. */
    public record Book(List<String> recipes) implements CustomPacketPayload {
        public static final Type<Book> TYPE = new Type<>(ModTemplate.id("jewelcraft_book"));
        public static final StreamCodec<ByteBuf, Book> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(1 << 15).apply(ByteBufCodecs.list(4096)), Book::recipes, Book::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server → client: open the list of pieces at this table. */
    public record Open(BlockPos pos) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(ModTemplate.id("jewelcraft_open"));
        public static final StreamCodec<ByteBuf, Open> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Open::pos, Open::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client → server: make this piece (its recipe id). */
    public record Pick(BlockPos pos, String recipe) implements CustomPacketPayload {
        public static final Type<Pick> TYPE = new Type<>(ModTemplate.id("jewelcraft_pick"));
        public static final StreamCodec<ByteBuf, Pick> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, Pick::pos, ByteBufCodecs.stringUtf8(256), Pick::recipe, Pick::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
