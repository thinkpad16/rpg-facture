package com.example.mod_template.gather;

import com.example.mod_template.ModTemplate;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * The word a move in a game played in the world earns (gathering a plant, striking a vein): perfect, good, missed and
 * the like, with how far the work is (3/8). The client pops it by the crosshair, so every hit says why it counted.
 */
public final class GameWords {

    public record Word(String key, int done, int total) implements CustomPacketPayload {
        public static final Type<Word> TYPE = new Type<>(ModTemplate.id("game_word"));
        public static final StreamCodec<ByteBuf, Word> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64), Word::key, ByteBufCodecs.VAR_INT, Word::done, ByteBufCodecs.VAR_INT, Word::total, Word::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private GameWords() {
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(Word.TYPE, Word.CODEC);
    }

    public static void say(ServerPlayer player, String key, int done, int total) {
        if (player != null && ServerPlayNetworking.canSend(player, Word.TYPE)) {
            ServerPlayNetworking.send(player, new Word(key, done, total));
        }
    }

    public static void hit(ServerPlayer player, boolean perfect, int done, int total) {
        say(player, perfect ? "perfect" : "good", done, total);
    }
}
