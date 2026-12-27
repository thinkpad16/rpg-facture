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

    public record CutOpen(BlockPos pos, int hand, List<String> cuts, int cap, boolean recut) implements CustomPacketPayload {
        /** Server to client: choose a cut (GemCatalog ids) for the stone in this hand; cap = best grade 0..3; recut = «Переогранка». */
        public static final Type<CutOpen> TYPE = new Type<>(ModTemplate.id("jeweler_cut_open"));
        public static final StreamCodec<ByteBuf, CutOpen> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, CutOpen::pos, ByteBufCodecs.VAR_INT, CutOpen::hand,
            ByteBufCodecs.stringUtf8(128).apply(ByteBufCodecs.list(16)), CutOpen::cuts, ByteBufCodecs.VAR_INT, CutOpen::cap,
            ByteBufCodecs.BOOL, CutOpen::recut, CutOpen::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server: cut the stone in this hand (0 main, 1 off) into this cut (a GemCatalog id). */
    public record CutPick(BlockPos pos, int hand, String cut, boolean special) implements CustomPacketPayload {
        public static final Type<CutPick> TYPE = new Type<>(ModTemplate.id("jeweler_cut_pick"));
        public static final StreamCodec<ByteBuf, CutPick> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, CutPick::pos, ByteBufCodecs.VAR_INT, CutPick::hand, ByteBufCodecs.stringUtf8(128), CutPick::cut,
            ByteBufCodecs.BOOL, CutPick::special,
            CutPick::new);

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
