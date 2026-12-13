package com.example.mod_template.mining;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.ore.RpgOreBlockEntity;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ore the miner can see through stone for a moment: «Відлуння кайла» (ores near a strike), «Драконяче чуття» (astralite
 * and draconite veins), «Серце Гори» (every rare vein). The client draws a coloured outline over each block.
 */
public final class VeinGlow {

    private static final Map<UUID, Long> ECHO_AT = new HashMap<>();

    private VeinGlow() {
    }

    public record Show(List<BlockPos> blocks, List<Integer> colors, int ticks) implements CustomPacketPayload {
        public static final Type<Show> TYPE = new Type<>(ModTemplate.id("vein_glow"));
        public static final StreamCodec<ByteBuf, Show> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(512)), Show::blocks,
            ByteBufCodecs.INT.apply(ByteBufCodecs.list(512)), Show::colors,
            ByteBufCodecs.VAR_INT, Show::ticks, Show::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    static void init() {
        PayloadTypeRegistry.playS2C().register(Show.TYPE, Show.CODEC);
    }

    static int color(RpgOreBlockEntity be) {
        var t = be.getTier();
        return (Math.round(t.particleR() * 255) << 16) | (Math.round(t.particleG() * 255) << 8) | Math.round(t.particleB() * 255);
    }

    static void send(ServerPlayer player, List<BlockPos> blocks, List<Integer> colors, int ticks) {
        if (!blocks.isEmpty()) {
            int n = Math.min(512, blocks.size());
            ServerPlayNetworking.send(player, new Show(blocks.subList(0, n), colors.subList(0, n), ticks));
        }
    }

    /** «Відлуння кайла»: a strike on stone shows the ores within 5 blocks for 3 seconds (once in 3 seconds). */
    static void echo(ServerPlayer player, BlockPos at) {
        long now = player.level().getGameTime();
        Long last = ECHO_AT.get(player.getUUID());
        if (last != null && now - last < 60) {
            return;
        }
        ECHO_AT.put(player.getUUID(), now);
        List<BlockPos> blocks = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-5, -5, -5), at.offset(5, 5, 5))) {
            BlockState s = player.level().getBlockState(p);
            if (player.level().getBlockEntity(p) instanceof RpgOreBlockEntity ore) {
                blocks.add(p.immutable());
                colors.add(color(ore));
            } else if (s.is(ConventionalBlockTags.ORES)) {
                blocks.add(p.immutable());
                colors.add(s.getMapColor(player.level(), p).col);
            }
        }
        send(player, blocks, colors, 60);
    }

    /** «Шепіт каменю» (the jeweler's): every vein within the radius. */
    public static void whisper(ServerPlayer player, int radius) {
        List<BlockPos> blocks = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        for (RpgOreBlockEntity be : MiningContent.veinsNear(player.level(), player.blockPosition(), radius)) {
            blocks.add(be.getBlockPos());
            colors.add(color(be));
        }
        send(player, blocks, colors, 50);
    }

    /** Every two seconds: the rare veins near a miner with «Драконяче чуття» or «Серце Гори». */
    static void sense(ServerPlayer player) {
        int dragon = Mining.rank(player, "dragon_sense");
        boolean heart = Mining.rank(player, "heart_of_mountain") > 0;
        int radius = Math.max(dragon >= 2 ? 32 : dragon == 1 ? 16 : 0, heart ? 24 : 0);
        if (radius == 0) {
            return;
        }
        List<BlockPos> blocks = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        for (RpgOreBlockEntity be : MiningContent.veinsNear(player.level(), player.blockPosition(), radius)) {
            int tier = be.getTier().ordinal();
            double d = Math.sqrt(be.getBlockPos().distSqr(player.blockPosition()));
            boolean byDragon = dragon > 0 && tier >= 3 && d <= (dragon >= 2 ? 32 : 16);
            boolean byHeart = heart && tier >= 2 && d <= 24;
            if (byDragon || byHeart) {
                blocks.add(be.getBlockPos());
                colors.add(color(be));
            }
        }
        send(player, blocks, colors, 50);
    }
}
