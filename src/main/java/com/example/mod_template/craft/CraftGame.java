package com.example.mod_template.craft;

import com.example.mod_template.ModTemplate;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * The professions' little craft games, all played on the client and answered with a grade 0–3 (as the cook's seal):
 * the alchemist's stirring, grinding, distilling and runes, the miner's panning, the jeweler's cutting and setting, the
 * smith's sharpening. The server remembers who plays what where, and hands the grade to whatever started it.
 */
public final class CraftGame {

    public static final int STIR = 0;
    public static final int GRIND = 1;
    public static final int DISTILL = 2;
    public static final int RUNES = 3;
    public static final int PAN = 4;
    public static final int POLISH = 5;
    public static final int CUT = 6;
    public static final int SET = 7;
    public static final int SHARPEN = 8;
    /** The jeweler's engraving: a rune traced along its line, keeping pace with the guide. */
    public static final int ENGRAVE = 9;
    /** The smith's oiling: a piece rubbed glossy with an oiled rag ({@code color} carries the piece's item id). */
    public static final int OIL = 10;
    /** The miner's crucible smelter: skimming slag &amp; pouring molten ore cleanly into an ingot mold. */
    public static final int SMELT = 11;
    /** The miner's wild cave crystal: harmonic chisel strikes harvesting {@code ★–★★★★} crystal cores. */
    public static final int CRYSTAL = 12;

    /** How long an answer is waited for: the rules card has no timer of its own, so there is time to read it. */
    public static final int ANSWER_TICKS = 20 * 60 * 5;

    /** What started a game (a block, an item in hand), told its grade. */
    public interface Host {
        void played(ServerPlayer player, int grade);

        /** Whether a game started here is still waited for (the batch is still there, nothing changed). */
        boolean waiting(int token);

        /** The game was closed on its rules card or can no longer be answered: nothing is played, nothing is spent. */
        default void cancelled(ServerPlayer player, int token) {
        }
    }

    /** A list of whole numbers, small ones (below nought too) in a byte. */
    public static final StreamCodec<ByteBuf, int[]> MOVES = new StreamCodec<>() {
        @Override
        public int[] decode(ByteBuf buf) {
            int n = ByteBufCodecs.VAR_INT.decode(buf);
            if (n < 0 || n > com.example.mod_template.craft.play.Play.MAX_LOG) {
                throw new io.netty.handler.codec.DecoderException("moves: " + n);
            }
            int[] out = new int[n];
            for (int i = 0; i < n; i++) {
                int z = ByteBufCodecs.VAR_INT.decode(buf);
                out[i] = (z >>> 1) ^ -(z & 1);
            }
            return out;
        }

        @Override
        public void encode(ByteBuf buf, int[] moves) {
            ByteBufCodecs.VAR_INT.encode(buf, moves.length);
            for (int v : moves) {
                ByteBufCodecs.VAR_INT.encode(buf, (v << 1) ^ (v >> 31));
            }
        }
    };

    /**
     * Starts a game: {@code size} is the game's own measure (strokes, pulses, runes), {@code ease} 0–0.5 widens it,
     * {@code color} tints the liquid or the powder.
     */
    public record Start(int kind, int token, BlockPos pos, long seed, int size, float ease, int color) implements CustomPacketPayload {
        public static final Type<Start> TYPE = new Type<>(ModTemplate.id("craft_game_start"));
        public static final StreamCodec<ByteBuf, Start> CODEC = new StreamCodec<>() {
            @Override
            public Start decode(ByteBuf buf) {
                return new Start(ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                    BlockPos.STREAM_CODEC.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.FLOAT.decode(buf), ByteBufCodecs.INT.decode(buf));
            }

            @Override
            public void encode(ByteBuf buf, Start s) {
                ByteBufCodecs.VAR_INT.encode(buf, s.kind());
                ByteBufCodecs.VAR_INT.encode(buf, s.token());
                BlockPos.STREAM_CODEC.encode(buf, s.pos());
                ByteBufCodecs.VAR_LONG.encode(buf, s.seed());
                ByteBufCodecs.VAR_INT.encode(buf, s.size());
                ByteBufCodecs.FLOAT.encode(buf, s.ease());
                ByteBufCodecs.INT.encode(buf, s.color());
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * What the player did in the game: {@code how} it ended ({@link #CLOSED}, {@link #LEFT}, {@link #ENDED}), how many
     * ticks it ran and the moves. There is no grade in it: the server plays the moves over and grades them itself.
     */
    public record Result(int token, int how, int ticks, int[] moves) implements CustomPacketPayload {
        public static final Type<Result> TYPE = new Type<>(ModTemplate.id("craft_game_result"));
        public static final StreamCodec<ByteBuf, Result> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Result::token, ByteBufCodecs.VAR_INT, Result::how, ByteBufCodecs.VAR_INT, Result::ticks,
            MOVES, Result::moves, Result::new);

        /** The game as it stands on the client, over or left half-way. */
        public static Result of(int token, com.example.mod_template.craft.play.Play play) {
            return new Result(token, play.over() ? ENDED : LEFT, play.ticks, play.over() ? play.log() : new int[0]);
        }

        public static Result closed(int token) {
            return new Result(token, CLOSED, 0, new int[0]);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** How a game ended: closed before it began (nothing is spent), left half-way (the worst grade), played to the end. */
    public static final int CLOSED = 0;
    public static final int LEFT = 1;
    public static final int ENDED = 2;

    private record Active(int token, int kind, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim,
                          BlockPos pos, long started, Host host, int size, float ease,
                          com.example.mod_template.craft.play.Play play, long sentNanos) {
    }

    private static final Map<UUID, Active> ACTIVE = new HashMap<>();
    private static int nextToken = 1;

    private CraftGame() {
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(Start.TYPE, Start.CODEC);
        PayloadTypeRegistry.playC2S().register(Result.TYPE, Result.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Result.TYPE, (payload, context) ->
            context.server().execute(() -> answered(context.player(), payload)));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ACTIVE.remove(handler.getPlayer().getUUID()));
    }

    /** Starts a game for the player at a block; returns its token. */
    public static int start(ServerPlayer player, BlockPos pos, int kind, int size, float ease, int color, Host host) {
        int token = nextToken++;
        float totalEase = Math.max(-0.25f, Math.min(0.72f,
            ease + com.example.mod_template.alchemy.ProfessionEffects.craftEaseBonus(player, kind)));
        long seed = player.getRandom().nextLong();
        boolean anvil = player.level().getBlockState(pos).getBlock() instanceof com.example.mod_template.forge.ForgeAnvilBlock;
        ACTIVE.put(player.getUUID(), new Active(token, kind, player.level().dimension(), pos.immutable(),
            player.level().getGameTime(), host, size, ease,
            com.example.mod_template.craft.play.Play.of(kind, anvil, seed, size, totalEase), System.nanoTime()));
        ServerPlayNetworking.send(player, new Start(kind, token, pos.immutable(), seed, size, totalEase, color));
        MasterAtWork.show(player, WorkPose.of(kind), ANSWER_TICKS);
        return token;
    }

    /** Whether this player plays a game at that block right now. */
    public static boolean playing(ServerPlayer player, BlockPos pos) {
        Active a = ACTIVE.get(player.getUUID());
        return a != null && a.dim().equals(player.level().dimension()) && a.pos().equals(pos)
            && player.level().getGameTime() - a.started() < ANSWER_TICKS;
    }

    /** Whether the game of this token is still being read or played, so its place stays taken. */
    public static boolean pending(int token, long now) {
        for (Active a : ACTIVE.values()) {
            if (a.token() == token && now - a.started() < ANSWER_TICKS) {
                return true;
            }
        }
        return false;
    }

    /** For tests: how long the running game at that block is and how easy it was asked to be; null when there is none. */
    @org.jetbrains.annotations.Nullable
    public static float[] running(ServerPlayer player, BlockPos pos) {
        Active a = ACTIVE.get(player.getUUID());
        return a != null && a.pos().equals(pos) ? new float[] {a.size(), a.ease()} : null;
    }

    /** For tests: forgets the player's running game. */
    public static void forget(ServerPlayer player) {
        ACTIVE.remove(player.getUUID());
        MasterAtWork.stop(player);
    }

    /** Whether this player is currently inside any active craft game (e.g. to guard against accidental block breaking). */
    public static boolean playingAny(ServerPlayer player) {
        Active a = ACTIVE.get(player.getUUID());
        return a != null && a.dim().equals(player.level().dimension())
            && player.level().getGameTime() - a.started() < ANSWER_TICKS;
    }

    /** The ease of a game by the alchemist's level: from level 35 up, up to half again as wide or slow. */
    public static float ease(int level) {
        return Math.max(0f, Math.min(0.5f, (Math.min(level, 100) - 35) / 130f));
    }

    private static void answered(ServerPlayer player, Result result) {
        Active a = ACTIVE.get(player.getUUID());
        if (a == null || a.token() != result.token()) {
            return; // a late word on an earlier game must not end the one running now
        }
        ACTIVE.remove(player.getUUID());
        MasterAtWork.stop(player);
        double maxDistSqr = (a.kind() == SHARPEN || a.kind() == SET || a.kind() == SMELT || a.kind() == POLISH || a.kind() == CRYSTAL) ? 16.0 : 64.0;
        if (a.kind() == OIL && player.level().getBlockState(a.pos()).getBlock() instanceof com.example.mod_template.forge.ForgeAnvilBlock) {
            maxDistSqr = 16.0;
        }
        long elapsed = player.level().getGameTime() - a.started();
        if (result.how() == CLOSED
            || !a.dim().equals(player.level().dimension())
            || elapsed > ANSWER_TICKS
            || player.getEyePosition().distanceToSqr(a.pos().getCenter()) > maxDistSqr) {
            a.host().cancelled(player, a.token());
            return;
        }
        if (a.host().waiting(a.token())) {
            int grade = grade(player, a, result);
            a.host().played(player, grade);
            if (grade >= 3) {
                com.example.mod_template.profession.Deed.PERFECT.done(player);
            }
        }
    }

    /** The server's own grade of the game: the player's moves played over by the same rules. */
    private static int grade(ServerPlayer player, Active a, Result result) {
        if (result.how() != ENDED) {
            return 0;
        }
        if (!com.example.mod_template.craft.play.Play.fits(result.ticks(), a.sentNanos())) {
            ModTemplate.LOGGER.warn("{} ended a craft game (kind {}) of {} ticks sooner than it can be played",
                player.getScoreboardName(), a.kind(), result.ticks());
            return 0;
        }
        return com.example.mod_template.craft.play.Play.replay(a.play(), result.moves(), result.ticks());
    }
}
