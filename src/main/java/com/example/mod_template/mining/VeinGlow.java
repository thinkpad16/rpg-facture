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
 * Ore the miner can sense through stone for a moment: «Відлуння кайла» (a subtle glowing wisp on the nearest vein),
 * «Драконяче чуття» (astralite and draconite veins), «Серце Гори» (every rare vein).
 */
public final class VeinGlow {

    /** Small soft glowing spark/wisp («вогник») used for «Відлуння кайла» instead of an X-ray wireframe box. */
    public static final int STYLE_WISP = 0;
    /** Full vein outline + subtle spark for rare high-tier senses, blessings, and Seismoprobe scans. */
    public static final int STYLE_VEIN = 1;

    private static final int ECHO_COOLDOWN_TICKS = 300; // 15 seconds between echo pings
    private static final int ECHO_DURATION_TICKS = 50;  // 2.5 seconds soft wisp linger
    private static final int ECHO_MAX_WISPS = 2;

    static final Map<UUID, Long> ECHO_AT = new HashMap<>();

    private VeinGlow() {
    }

    public record Show(List<BlockPos> blocks, List<Integer> colors, int ticks, int style) implements CustomPacketPayload {
        public static final Type<Show> TYPE = new Type<>(ModTemplate.id("vein_glow"));
        public static final StreamCodec<ByteBuf, Show> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(512)), Show::blocks,
            ByteBufCodecs.INT.apply(ByteBufCodecs.list(512)), Show::colors,
            ByteBufCodecs.VAR_INT, Show::ticks,
            ByteBufCodecs.VAR_INT, Show::style, Show::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    static void init() {
        PayloadTypeRegistry.playS2C().register(Show.TYPE, Show.CODEC);
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register(
            (handler, server) -> ECHO_AT.remove(handler.getPlayer().getUUID()));
    }

    static int color(RpgOreBlockEntity be) {
        var t = be.getTier();
        return (Math.round(t.particleR() * 255) << 16) | (Math.round(t.particleG() * 255) << 8) | Math.round(t.particleB() * 255);
    }

    static void send(ServerPlayer player, List<BlockPos> blocks, List<Integer> colors, int ticks) {
        send(player, blocks, colors, ticks, STYLE_VEIN);
    }

    static void send(ServerPlayer player, List<BlockPos> blocks, List<Integer> colors, int ticks, int style) {
        if (!blocks.isEmpty() && ServerPlayNetworking.canSend(player, Show.TYPE)) {
            int n = Math.min(512, blocks.size());
            ServerPlayNetworking.send(player, new Show(blocks.subList(0, n), colors.subList(0, n), ticks, style));
        }
    }

    private record EchoCandidate(BlockPos pos, int color, int priority, double distSqr) {
    }

    /**
     * «Відлуння кайла»: breaking stone rings a subtle wisp («вогник») on up to 2 distinct nearby veins within 5 blocks
     * for 2.5 seconds, then rests for 15 seconds so tunneling stone-by-stone never becomes an infinite X-ray radar.
     */
    static void echo(ServerPlayer player, BlockPos at) {
        long now = player.level().getGameTime();
        int dowse = Mining.rank(player, "dowsing_rod");
        long cooldown = dowse >= 2 ? 140L : dowse == 1 ? 220L : ECHO_COOLDOWN_TICKS; // Owner A2: 15s -> 11s -> 7s
        int radius = dowse >= 2 ? 20 : dowse == 1 ? 12 : 5; // Owner A2: 5 -> 12 -> 20 blocks
        Long last = ECHO_AT.get(player.getUUID());
        if (last != null && now - last < cooldown) {
            return;
        }
        List<EchoCandidate> candidates = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-radius, -radius, -radius), at.offset(radius, radius, radius))) {
            if (!player.level().isLoaded(p)) {
                continue;
            }
            BlockState s = player.level().getBlockState(p);
            double d2 = p.distSqr(at);
            if (player.level().getBlockEntity(p) instanceof RpgOreBlockEntity ore) {
                candidates.add(new EchoCandidate(p.immutable(), color(ore), 3, d2));
            } else if (s.getBlock() instanceof com.example.mod_template.mining.crystal.RpgCrystalBlock cb) {
                candidates.add(new EchoCandidate(p.immutable(),
                    com.example.mod_template.mining.crystal.RpgCrystalBlock.tierColorRgb(cb.getTier()), 3, d2));
            } else if (s.is(ConventionalBlockTags.ORES)) {
                int prio = vanillaOrePriority(s);
                candidates.add(new EchoCandidate(p.immutable(), vanillaOreColor(s, player.level(), p), prio, d2));
            }
        }
        var box = new net.minecraft.world.phys.AABB(at).inflate(6);
        for (var sp : player.level().getEntitiesOfClass(
            com.example.mod_template.mining.crystal.CrystalSpiderEntity.class, box)) {
            if (sp.isDisguised()) {
                BlockPos spPos = sp.blockPosition();
                candidates.add(new EchoCandidate(spPos, 0xFF3850, 4, spPos.distSqr(at)));
            }
        }
        if (candidates.isEmpty()) {
            return;
        }
        candidates.sort((a, b) -> {
            int pCmp = Integer.compare(b.priority(), a.priority());
            return pCmp != 0 ? pCmp : Double.compare(a.distSqr(), b.distSqr());
        });

        List<BlockPos> blocks = new ArrayList<>(ECHO_MAX_WISPS);
        List<Integer> colors = new ArrayList<>(ECHO_MAX_WISPS);
        for (EchoCandidate c : candidates) {
            boolean sameCluster = false;
            for (int i = 0; i < blocks.size(); i++) {
                if (colors.get(i) == c.color() && blocks.get(i).distManhattan(c.pos()) <= 3) {
                    sameCluster = true;
                    break;
                }
            }
            if (sameCluster) {
                continue;
            }
            blocks.add(c.pos());
            colors.add(c.color());
            if (blocks.size() >= ECHO_MAX_WISPS) {
                break;
            }
        }
        if (!blocks.isEmpty()) {
            ECHO_AT.put(player.getUUID(), now);
            send(player, blocks, colors, ECHO_DURATION_TICKS, STYLE_WISP);
        }
    }

    private static int vanillaOrePriority(BlockState state) {
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (id.contains("debris") || id.contains("netherite") || id.contains("diamond") || id.contains("emerald")) return 2;
        if (id.contains("gold") || id.contains("redstone") || id.contains("lapis")) return 1;
        return 0;
    }

    /** Vivid distinct highlight colors for vanilla &amp; modded block ores instead of flat stone gray. */
    private static int vanillaOreColor(BlockState state, net.minecraft.world.level.Level level, BlockPos pos) {
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (id.contains("diamond")) return 0x4CF0FF;
        if (id.contains("emerald")) return 0x38E868;
        if (id.contains("gold")) return 0xFFD840;
        if (id.contains("redstone")) return 0xFF3838;
        if (id.contains("lapis")) return 0x3878FF;
        if (id.contains("copper")) return 0xE87A38;
        if (id.contains("iron")) return 0xDFC4A8;
        if (id.contains("coal")) return 0x6A6E78;
        if (id.contains("quartz")) return 0xF0E8DC;
        if (id.contains("debris") || id.contains("netherite")) return 0xB86A48;
        int map = state.getMapColor(level, pos).col;
        return map != 0 ? map : 0xD8D0C0;
    }

    /** «Король-під-Горою» blessing: reveals all RPG ore veins &amp; disguised Crystal Spiders within 40 blocks. */
    static void blessing(ServerPlayer player) {
        List<BlockPos> blocks = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        for (RpgOreBlockEntity be : MiningContent.veinsNear(player.level(), player.blockPosition(), 40)) {
            blocks.add(be.getBlockPos());
            colors.add(color(be));
        }
        addDisguisedSpiders(player, player.blockPosition(), 24, blocks, colors);
        send(player, blocks, colors, 50);
    }

    /** Highlights nearby disguised Crystal Spiders in warning crimson when scanned by Seismoprobe / echo / blessing. */
    static void scanSpiders(ServerPlayer player, int radius) {
        List<BlockPos> blocks = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        addDisguisedSpiders(player, player.blockPosition(), Math.min(28, radius), blocks, colors);
        send(player, blocks, colors, 70);
    }

    private static void addDisguisedSpiders(ServerPlayer player, BlockPos center, int radius,
                                            List<BlockPos> blocks, List<Integer> colors) {
        var box = new net.minecraft.world.phys.AABB(center).inflate(radius);
        for (var sp : player.level().getEntitiesOfClass(
            com.example.mod_template.mining.crystal.CrystalSpiderEntity.class, box)) {
            if (sp.isDisguised()) {
                blocks.add(sp.blockPosition());
                colors.add(0xFF3850);
            }
        }
    }

    /** «Шепіт каменю» (the jeweler's): every vein within the radius. */
    public static int whisper(ServerPlayer player, int radius) {
        List<BlockPos> blocks = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        for (RpgOreBlockEntity be : MiningContent.veinsNear(player.level(), player.blockPosition(), radius)) {
            blocks.add(be.getBlockPos());
            colors.add(color(be));
        }
        send(player, blocks, colors, 50);
        return blocks.size();
    }

    /** Every two seconds: the rare veins near a miner with «Драконяче чуття» or «Серце Гори». */
    static void sense(ServerPlayer player) {
        List<RpgOreBlockEntity> veins = rareVeins(player);
        send(player, veins.stream().map(be -> be.getBlockPos()).toList(), veins.stream().map(VeinGlow::color).toList(), 50);
    }

    static List<RpgOreBlockEntity> rareVeins(ServerPlayer player) {
        int dragon = Mining.rank(player, "dragon_sense");
        boolean heart = Mining.rank(player, "heart_of_mountain") > 0;
        int radius = Math.max(dragon >= 2 ? 32 : dragon == 1 ? 16 : 0, heart ? 24 : 0);
        if (radius == 0) {
            return List.of();
        }
        List<RpgOreBlockEntity> out = new ArrayList<>();
        for (RpgOreBlockEntity be : MiningContent.veinsNear(player.level(), player.blockPosition(), radius)) {
            int tier = be.getTier().ordinal();
            double d = Math.sqrt(be.getBlockPos().distSqr(player.blockPosition()));
            boolean byDragon = dragon > 0 && tier >= 3 && d <= (dragon >= 2 ? 32 : 16);
            boolean byHeart = heart && tier >= 2 && d <= 24;
            if (byDragon || byHeart) {
                out.add(be);
            }
        }
        return out;
    }
}
