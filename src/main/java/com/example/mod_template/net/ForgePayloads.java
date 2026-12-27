package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** The forging packets: the recipe book for the client, and the hammer-strike game on the anvil. */
public final class ForgePayloads {

    private ForgePayloads() {
    }

    /** Server → client: every forging recipe, as its JSON. */
    public record Book(List<String> recipes) implements CustomPacketPayload {
        public static final Type<Book> TYPE = new Type<>(ModTemplate.id("forging_book"));
        public static final StreamCodec<ByteBuf, Book> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(1 << 15).apply(ByteBufCodecs.list(4096)), Book::recipes, Book::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Server → client: start (or go on with) the forging game at this anvil. {@code size} and {@code time} scale the
     * marks' windows and the tempering spots (below 1 tighter and quicker), {@code extraSpots} the hot spots added per
     * tempering pass for a high-level piece; temperatures in °C.
     */
    public record Start(BlockPos pos, ResourceLocation result, int done, int strikes, int tier, int complexity, float temp,
                        int minTemp, int maxTemp, int overheatTemp, float scorch, int flipsDone, int potionLevel,
                        int extraSpots, float size, float time, float coolPerTick,
                        int flameId, int cycle, int totalCycles, int targetForce, int targetBalance,
                        float materialStars, int maxMatStar, int temperStages) implements CustomPacketPayload {
        public static final Type<Start> TYPE = new Type<>(ModTemplate.id("forge_strike_start"));
        public static final StreamCodec<ByteBuf, Start> CODEC = new StreamCodec<>() {
            @Override
            public Start decode(ByteBuf buf) {
                return new Start(BlockPos.STREAM_CODEC.decode(buf), ResourceLocation.STREAM_CODEC.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.FLOAT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.FLOAT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.FLOAT.decode(buf), ByteBufCodecs.FLOAT.decode(buf),
                    ByteBufCodecs.FLOAT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.FLOAT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf));
            }

            @Override
            public void encode(ByteBuf buf, Start s) {
                BlockPos.STREAM_CODEC.encode(buf, s.pos());
                ResourceLocation.STREAM_CODEC.encode(buf, s.result());
                ByteBufCodecs.VAR_INT.encode(buf, s.done());
                ByteBufCodecs.VAR_INT.encode(buf, s.strikes());
                ByteBufCodecs.VAR_INT.encode(buf, s.tier());
                ByteBufCodecs.VAR_INT.encode(buf, s.complexity());
                ByteBufCodecs.FLOAT.encode(buf, s.temp());
                ByteBufCodecs.VAR_INT.encode(buf, s.minTemp());
                ByteBufCodecs.VAR_INT.encode(buf, s.maxTemp());
                ByteBufCodecs.VAR_INT.encode(buf, s.overheatTemp());
                ByteBufCodecs.FLOAT.encode(buf, s.scorch());
                ByteBufCodecs.VAR_INT.encode(buf, s.flipsDone());
                ByteBufCodecs.VAR_INT.encode(buf, s.potionLevel());
                ByteBufCodecs.VAR_INT.encode(buf, s.extraSpots());
                ByteBufCodecs.FLOAT.encode(buf, s.size());
                ByteBufCodecs.FLOAT.encode(buf, s.time());
                ByteBufCodecs.FLOAT.encode(buf, s.coolPerTick());
                ByteBufCodecs.VAR_INT.encode(buf, s.flameId());
                ByteBufCodecs.VAR_INT.encode(buf, s.cycle());
                ByteBufCodecs.VAR_INT.encode(buf, s.totalCycles());
                ByteBufCodecs.VAR_INT.encode(buf, s.targetForce());
                ByteBufCodecs.VAR_INT.encode(buf, s.targetBalance());
                ByteBufCodecs.FLOAT.encode(buf, s.materialStars());
                ByteBufCodecs.VAR_INT.encode(buf, s.maxMatStar());
                ByteBufCodecs.VAR_INT.encode(buf, s.temperStages());
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Client → server: a step of the forging game: what it was ({@code AnvilWork.BLOW}, {@code PASSED}...) and what the
     * smith did in it, in numbers ({@code ForgeReferee} reads them). There is no grade in it: the server gives it.
     */
    public record Strike(BlockPos pos, int kind, int[] moves) implements CustomPacketPayload {
        public static final Type<Strike> TYPE = new Type<>(ModTemplate.id("forge_strike"));
        public static final StreamCodec<ByteBuf, Strike> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, Strike::pos, ByteBufCodecs.VAR_INT, Strike::kind,
            com.example.mod_template.craft.CraftGame.MOVES, Strike::moves, Strike::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client → server: a left click on the anvil with the hammer, outside a strike game (forge the blank, begin). */
    public record Hammer(BlockPos pos) implements CustomPacketPayload {
        public static final Type<Hammer> TYPE = new Type<>(ModTemplate.id("forge_hammer"));
        public static final StreamCodec<ByteBuf, Hammer> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Hammer::pos, Hammer::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client → server: the smith put the hammer down (closed the game). */
    public record Stop(BlockPos pos) implements CustomPacketPayload {
        public static final Type<Stop> TYPE = new Type<>(ModTemplate.id("forge_strike_stop"));
        public static final StreamCodec<ByteBuf, Stop> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Stop::pos, Stop::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server → client: after a strike. {@code state}: 0 go on, 1 the piece is done, 2 the blank went cold, 3 stop. */
    public record State(BlockPos pos, int done, float temp, int state) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(ModTemplate.id("forge_strike_state"));
        public static final StreamCodec<ByteBuf, State> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, State::pos, ByteBufCodecs.VAR_INT, State::done, ByteBufCodecs.FLOAT, State::temp,
            ByteBufCodecs.VAR_INT, State::state, State::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
