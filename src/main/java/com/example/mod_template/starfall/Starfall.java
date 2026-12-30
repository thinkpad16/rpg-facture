package com.example.mod_template.starfall;

import com.example.mod_template.compat.Claims;
import com.example.mod_template.ModTemplate;
import com.example.mod_template.royal.MastersConfig;
import com.example.mod_template.royal.RoyalContent;
import com.example.mod_template.starfall.StarfallState.Stage;
import com.mojang.brigadier.CommandDispatcher;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

/**
 * A star falls once a real day (20:00 by the server's clock) far from anybody's land, and for an hour its zone is open to
 * all and fighting there cannot be switched off. Safety first:
 * <ul>
 *   <li>the whole zone with a margin holds no claim and no player when the place is chosen;</li>
 *   <li>it breaks nothing: its blocks stand only in air or grass on natural ground, and each is taken back afterwards with
 *       what stood there before;</li>
 *   <li>players hurt each other only when both are inside, for half the damage; party mates stay safe;</li>
 *   <li>the edge is announced in chat, on the way in, and by a bar as long as one is inside.</li>
 * </ul>
 */
public final class Starfall {

    /** Keeps the place loaded from the announcement on, so the fall does not have to make chunks in one tick. */
    private static final TicketType<ChunkPos> TICKET = TicketType.create("mod_template_starfall", Comparator.comparingLong(ChunkPos::toLong));
    private static final int TICKET_RADIUS = 5;
    /** Ores lie no further from the heart than this: inside the loaded chunks and close enough to be fought over. */
    private static final int SPREAD = 48;
    /** A chunk somebody has lived in for this long (ticks) is left alone even without a claim. */
    private static final long LIVED_IN = 20L * 60 * 60 * 2;
    /** How late after its hour the star may still fall (the server was down). */
    private static final int LATE_MINUTES = 30;
    private static final long MINUTE = 60_000L;

    private static ServerBossEvent bar;
    private static final Set<UUID> INSIDE = new HashSet<>();
    private static final Set<UUID> WARNED = new HashSet<>();
    @Nullable
    private static ServerLevel zoneLevel;
    private static BlockPos zoneCenter = BlockPos.ZERO;
    private static long zoneRadiusSq;
    private static long nextSearch;

    private Starfall() {
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(StarfallZone.TYPE, StarfallZone.CODEC);
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            StarfallState s = StarfallState.get(server);
            ServerLevel level = level(server);
            if (s.stage != Stage.NONE && level != null) {
                ticket(level, s, true);
                if (s.stage == Stage.FALLEN) {
                    openZone(level, s);
                }
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            closeZone();
            nextSearch = 0;
            Claims.reset();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 == 0) {
                second(server);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayNetworking.send(handler.getPlayer(), view(server));
            // whoever comes in late still learns where the star is and that there is PvP around it
            StarfallState s = StarfallState.get(server);
            long minutes = Math.max(1, (s.at - System.currentTimeMillis() + MINUTE / 2) / MINUTE);
            if (s.stage != Stage.NONE) {
                handler.getPlayer().sendSystemMessage(Component.translatable(s.stage == Stage.ANNOUNCED
                    ? "message.mod_template.starfall.join_soon" : "message.mod_template.starfall.join_now",
                    s.center.getX(), s.center.getZ(), minutes).withStyle(ChatFormatting.AQUA));
                handler.getPlayer().sendSystemMessage(Component.translatable("message.mod_template.starfall.warning", s.radius,
                    Math.round(rules().pvpDamage * 100)).withStyle(ChatFormatting.RED));
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            INSIDE.remove(handler.getPlayer().getUUID());
            WARNED.remove(handler.getPlayer().getUUID());
            if (bar != null) {
                bar.removePlayer(handler.getPlayer());
            }
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, entity) -> {
            if (level instanceof ServerLevel sl && state.is(RoyalContent.METEOR_STAR_ORE)) {
                taken(sl, pos, player.getDisplayName());
                if (player instanceof ServerPlayer miner) {
                    com.example.mod_template.profession.Deed.STARS.done(miner);
                }
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> commands(dispatcher));
    }

    // ---------------------------------------------------------------- the hour

    private static MastersConfig.Starfall rules() {
        return MastersConfig.get().starfall;
    }

    @Nullable
    private static ServerLevel level(MinecraftServer server) {
        ResourceLocation id = ResourceLocation.tryParse(rules().dimension);
        return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    private static void second(MinecraftServer server) {
        StarfallState s = StarfallState.get(server);
        ServerLevel level = level(server);
        if (level == null) {
            return;
        }
        long now = System.currentTimeMillis();
        switch (s.stage) {
            case NONE -> {
                if (rules().enabled && due(s) && now >= nextSearch && server.getPlayerCount() >= Math.max(1, rules().minPlayers)) {
                    long hour = hourOf(MastersConfig.today());
                    if (!announce(level, s, Math.max(hour, now + 2 * MINUTE))) {
                        nextSearch = now + 30_000;
                    }
                }
            }
            case ANNOUNCED -> {
                if (now >= s.at) {
                    fall(level, s);
                }
            }
            case FALLEN -> {
                if (now >= s.at) {
                    clear(level, s, true);
                } else {
                    watch(level, s, now);
                }
            }
        }
    }

    /** The star's hour on a real day, in milliseconds. */
    private static long hourOf(long day) {
        return ZonedDateTime.of(LocalDate.ofEpochDay(day), LocalTime.of(rules().hour, rules().minute), MastersConfig.get().zone())
            .toInstant().toEpochMilli();
    }

    private static boolean due(StarfallState s) {
        long today = MastersConfig.today();
        long hour = hourOf(today);
        long now = System.currentTimeMillis();
        return s.lastDay != today && now >= hour - rules().announceMinutes * MINUTE && now < hour + LATE_MINUTES * MINUTE;
    }

    private static long next(StarfallState s) {
        if (!rules().enabled) {
            return -1;
        }
        long today = MastersConfig.today();
        long hour = hourOf(today);
        return s.lastDay == today || System.currentTimeMillis() >= hour ? hourOf(today + 1) : hour;
    }

    // ---------------------------------------------------------------- the place

    private static boolean announce(ServerLevel level, StarfallState s, long at) {
        BlockPos center = place(level);
        if (center == null) {
            ModTemplate.LOGGER.warn("Starfall: no free land without claims and players was found, trying again soon");
            return false;
        }
        s.stage = Stage.ANNOUNCED;
        s.lastDay = MastersConfig.today();
        s.center = center;
        s.radius = rules().radius;
        s.at = at;
        s.heart = null;
        s.placed.clear();
        s.setDirty();
        ticket(level, s, true);
        long minutes = Math.max(1, (at - System.currentTimeMillis() + MINUTE / 2) / MINUTE);
        BlockPos from = level.getSharedSpawnPos();
        int far = (int) (Math.round(Math.hypot(center.getX() - from.getX(), center.getZ() - from.getZ()) / 50) * 50);
        var all = level.getServer().getPlayerList();
        all.broadcastSystemMessage(Component.translatable("message.mod_template.starfall.soon", minutes).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), false);
        all.broadcastSystemMessage(Component.translatable("message.mod_template.starfall.where", center.getX(), center.getZ(), far,
            Component.translatable("message.mod_template.starfall.side." + side(center.getX() - from.getX(), center.getZ() - from.getZ())))
            .withStyle(ChatFormatting.AQUA), false);
        all.broadcastSystemMessage(Component.translatable("message.mod_template.starfall.warning", s.radius,
            Math.round(rules().pvpDamage * 100)).withStyle(ChatFormatting.RED), false);
        ModTemplate.LOGGER.info("Starfall announced at {} {}", center.getX(), center.getZ());
        sendAll(level.getServer());
        return true;
    }

    /** 0 north, then every 45 degrees clockwise. */
    static int side(int dx, int dz) {
        double turn = Math.toDegrees(Math.atan2(dx, -dz));
        return Math.floorMod((int) Math.round(turn / 45), 8);
    }

    /** Land in the open, away from every claim and player, inside the border; null when nothing was found this time. */
    @Nullable
    private static BlockPos place(ServerLevel level) {
        MastersConfig.Starfall r = rules();
        RandomSource random = level.getRandom();
        BlockPos spawn = level.getSharedSpawnPos();
        int reach = r.radius + r.claimMargin;
        for (int i = 0; i < 120; i++) {
            double turn = random.nextDouble() * Math.PI * 2;
            double far = r.minDistance + random.nextDouble() * (r.maxDistance - r.minDistance);
            BlockPos c = new BlockPos(spawn.getX() + (int) (Math.cos(turn) * far), 0, spawn.getZ() + (int) (Math.sin(turn) * far));
            if (level.getWorldBorder().getDistanceToBorder(c.getX(), c.getZ()) > reach && dry(level, c) && free(level, c, reach)
                && nobody(level, c, r.radius + 64)) {
                return c;
            }
        }
        return null;
    }

    /** Asked of the world's noise, so no chunk is loaded for a place that will not do. */
    private static boolean dry(ServerLevel level, BlockPos c) {
        for (int[] d : new int[][]{{0, 0}, {24, 0}, {-24, 0}, {0, 24}, {0, -24}}) {
            Holder<Biome> b = level.getUncachedNoiseBiome((c.getX() + d[0]) >> 2, level.getSeaLevel() >> 2, (c.getZ() + d[1]) >> 2);
            if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_DEEP_OCEAN) || b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_BEACH)) {
                return false;
            }
        }
        return true;
    }

    private static boolean free(ServerLevel level, BlockPos c, int reach) {
        ResourceLocation dimension = level.dimension().location();
        for (int x = (c.getX() - reach) >> 4; x <= (c.getX() + reach) >> 4; x++) {
            for (int z = (c.getZ() - reach) >> 4; z <= (c.getZ() + reach) >> 4; z++) {
                if (Claims.claimed(level.getServer(), dimension, new ChunkPos(x, z))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean nobody(ServerLevel level, BlockPos c, int reach) {
        for (ServerPlayer p : level.players()) {
            if (flat(p.getX(), p.getZ(), c) < (double) reach * reach) {
                return false;
            }
            // a bed out in the wild is somebody's home too
            BlockPos bed = p.getRespawnPosition();
            if (bed != null && p.getRespawnDimension() == level.dimension() && flat(bed.getX(), bed.getZ(), c) < (double) reach * reach) {
                return false;
            }
        }
        return true;
    }

    private static double flat(double x, double z, BlockPos c) {
        double dx = x - c.getX();
        double dz = z - c.getZ();
        return dx * dx + dz * dz;
    }

    private static void ticket(ServerLevel level, StarfallState s, boolean on) {
        ChunkPos chunk = new ChunkPos(s.center);
        if (on) {
            level.getChunkSource().addRegionTicket(TICKET, chunk, TICKET_RADIUS, chunk);
        } else {
            level.getChunkSource().removeRegionTicket(TICKET, chunk, TICKET_RADIUS, chunk);
        }
    }

    // ---------------------------------------------------------------- the fall

    private static void fall(ServerLevel level, StarfallState s) {
        if (!free(level, s.center, s.radius)) {
            // somebody claimed land here while the star was on its way: it does not fall on them
            level.getServer().getPlayerList().broadcastSystemMessage(
                Component.translatable("message.mod_template.starfall.missed").withStyle(ChatFormatting.GRAY), false);
            clear(level, s, false);
            return;
        }
        RandomSource random = level.getRandom();
        BlockPos heart = null;
        for (int i = 0; i < 200 && heart == null; i++) {
            heart = ground(level, s.center.getX() + random.nextInt(2 * i / 5 + 1) - i / 5, s.center.getZ() + random.nextInt(2 * i / 5 + 1) - i / 5);
        }
        if (heart == null) {
            ModTemplate.LOGGER.warn("Starfall: no open ground at {}, the star burned up", s.center);
            level.getServer().getPlayerList().broadcastSystemMessage(
                Component.translatable("message.mod_template.starfall.missed").withStyle(ChatFormatting.GRAY), false);
            clear(level, s, false);
            return;
        }
        s.center = new BlockPos(s.center.getX(), heart.getY(), s.center.getZ());
        // a mound of black stone with the heart on top
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                int d = x * x + z * z;
                BlockPos foot = d == 0 ? heart : d > 5 ? null : ground(level, heart.getX() + x, heart.getZ() + z);
                if (foot != null && Math.abs(foot.getY() - heart.getY()) <= 2) {
                    put(level, s, foot, RoyalContent.METEOR_ROCK);
                    if (d == 1 || d == 0) {
                        put(level, s, foot.above(), RoyalContent.METEOR_ROCK);
                    }
                }
            }
        }
        s.heart = heart.above(2);
        put(level, s, s.heart, RoyalContent.METEOR_STAR_ORE);
        int ores = 1;
        for (int i = 0; i < 400 && ores < rules().ores; i++) {
            double turn = random.nextDouble() * Math.PI * 2;
            double far = 8 + random.nextDouble() * (Math.min(SPREAD, s.radius - 8) - 8);
            BlockPos at = ground(level, heart.getX() + (int) (Math.cos(turn) * far), heart.getZ() + (int) (Math.sin(turn) * far));
            if (at != null && put(level, s, at, RoyalContent.METEOR_STAR_ORE)) {
                ores++;
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    BlockPos beside = random.nextInt(3) == 0 ? ground(level, at.getX() + d[0], at.getZ() + d[1]) : null;
                    if (beside != null && Math.abs(beside.getY() - at.getY()) <= 1) {
                        put(level, s, beside, RoyalContent.METEOR_ROCK);
                    }
                }
            }
        }
        if (!s.placed.containsKey(s.heart)) {
            s.heart = null;
        }
        s.stage = Stage.FALLEN;
        s.at = System.currentTimeMillis() + rules().lastsMinutes * MINUTE;
        s.setDirty();
        openZone(level, s);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, heart.getX() + 0.5, heart.getY() + 2, heart.getZ() + 0.5, 3, 1, 1, 1, 0);
        level.sendParticles(ParticleTypes.END_ROD, heart.getX() + 0.5, heart.getY() + 3, heart.getZ() + 0.5, 120, 2, 2, 2, 0.3);
        level.playSound(null, heart, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.AMBIENT, 12f, 0.6f);
        level.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("message.mod_template.starfall.fallen",
            heart.getX(), heart.getY(), heart.getZ(), rules().lastsMinutes).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), false);
        com.example.mod_template.alchemy.ether.EtherWorld.starFell(level.getServer());
        ModTemplate.LOGGER.info("Starfall: {} blocks at {}", s.placed.size(), heart);
        sendAll(level.getServer());
    }

    /** The free block above natural open ground in this column, or null: never on water, a tree, a building or lived-in land. */
    @Nullable
    private static BlockPos ground(ServerLevel level, int x, int z) {
        BlockPos chunk = new BlockPos(x, 0, z);
        if (level.getChunk(x >> 4, z >> 4).getInhabitedTime() > LIVED_IN
            || Claims.claimed(level.getServer(), level.dimension().location(), new ChunkPos(chunk))) {
            return null;
        }
        BlockPos at = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
        BlockState below = level.getBlockState(at.below());
        boolean natural = below.is(BlockTags.DIRT) || below.is(BlockTags.SAND) || below.is(BlockTags.BASE_STONE_OVERWORLD)
            || below.is(BlockTags.TERRACOTTA) || below.is(Blocks.GRAVEL) || below.is(Blocks.SNOW_BLOCK) || below.is(Blocks.POWDER_SNOW);
        return natural && room(level, at) ? at : null;
    }

    private static boolean room(ServerLevel level, BlockPos pos) {
        BlockState there = level.getBlockState(pos);
        return level.isInWorldBounds(pos) && there.getFluidState().isEmpty() && !there.hasBlockEntity()
            && (there.isAir() || there.canBeReplaced() && !(there.getBlock() instanceof DoublePlantBlock));
    }

    private static boolean put(ServerLevel level, StarfallState s, BlockPos pos, Block block) {
        if (s.placed.containsKey(pos) || !room(level, pos)) {
            return false;
        }
        s.placed.put(pos.immutable(), level.getBlockState(pos));
        level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
        return true;
    }

    private static void taken(ServerLevel level, BlockPos pos, Component who) {
        StarfallState s = StarfallState.get(level.getServer());
        if (s.stage != Stage.FALLEN || level != level(level.getServer()) || !pos.equals(s.heart)) {
            return;
        }
        s.heart = null;
        s.setDirty();
        Block.popResource(level, pos, new ItemStack(RoyalContent.METEOR_HEART));
        level.getServer().getPlayerList().broadcastSystemMessage(
            Component.translatable("message.mod_template.starfall.heart", who).withStyle(ChatFormatting.AQUA), false);
    }

    /** Takes back every block of the star that still stands and puts back what was there. */
    private static void clear(ServerLevel level, StarfallState s, boolean say) {
        for (Map.Entry<BlockPos, BlockState> e : s.placed.entrySet()) {
            BlockState now = level.getBlockState(e.getKey());
            if (now.is(RoyalContent.METEOR_ROCK) || now.is(RoyalContent.METEOR_STAR_ORE)) {
                level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_ALL);
            }
        }
        ticket(level, s, false);
        s.placed.clear();
        s.heart = null;
        s.stage = Stage.NONE;
        s.setDirty();
        closeZone();
        if (say) {
            level.getServer().getPlayerList().broadcastSystemMessage(
                Component.translatable("message.mod_template.starfall.over").withStyle(ChatFormatting.GRAY), false);
        }
        sendAll(level.getServer());
    }

    /** Whether a fallen star lies there now and this chunk is a part of its field. */
    public static boolean liesIn(MinecraftServer server, ResourceLocation dimension, int chunkX, int chunkZ) {
        if (!rules().dimension.equals(dimension.toString())) {
            return false;
        }
        StarfallState s = StarfallState.get(server);
        return s.stage == Stage.FALLEN && flat(Math.clamp(s.center.getX(), chunkX << 4, (chunkX << 4) + 15),
            Math.clamp(s.center.getZ(), chunkZ << 4, (chunkZ << 4) + 15), s.center) <= (double) s.radius * s.radius;
    }

    /** Where the star falls or lies, null when there is none now. */
    @Nullable
    public static BlockPos center(MinecraftServer server) {
        StarfallState s = StarfallState.get(server);
        return s.stage == Stage.NONE ? null : s.center;
    }

    /** What stood in the place of each block the star brought. */
    public static Map<BlockPos, BlockState> placed(MinecraftServer server) {
        return Map.copyOf(StarfallState.get(server).placed);
    }

    // ---------------------------------------------------------------- the zone

    private static void openZone(ServerLevel level, StarfallState s) {
        zoneLevel = level;
        zoneCenter = s.center;
        zoneRadiusSq = (long) s.radius * s.radius;
        bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
    }

    private static void closeZone() {
        zoneLevel = null;
        INSIDE.clear();
        WARNED.clear();
        if (bar != null) {
            bar.removeAllPlayers();
            bar = null;
        }
    }

    /** Whether somebody stands in the open zone right now. */
    public static boolean inside(@Nullable Entity e) {
        return e != null && zoneLevel != null && e.level() == zoneLevel && flat(e.getX(), e.getZ(), zoneCenter) <= zoneRadiusSq;
    }

    /** Whether these two may fight whatever their switches say: both inside, so nobody shoots in from the safe side. */
    public static boolean fight(@Nullable Entity one, @Nullable Entity other) {
        return one != other && inside(one) && inside(other);
    }

    public static boolean fight(MinecraftServer server, UUID one, UUID other) {
        return zoneLevel != null && fight(server.getPlayerList().getPlayer(one), server.getPlayerList().getPlayer(other));
    }

    /** What is left of a player's hit on another in the zone. */
    public static float damage(float amount) {
        return amount * rules().pvpDamage;
    }

    private static void watch(ServerLevel level, StarfallState s, long now) {
        if (bar == null) {
            return;
        }
        long left = s.at - now;
        bar.setName(Component.translatable("message.mod_template.starfall.bar", (left + MINUTE - 1) / MINUTE));
        bar.setProgress(Math.max(0f, Math.min(1f, left / (float) (rules().lastsMinutes * MINUTE))));
        double near = (s.radius + 24.0) * (s.radius + 24.0);
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            UUID id = p.getUUID();
            boolean in = inside(p);
            if (in && INSIDE.add(id)) {
                bar.addPlayer(p);
                p.connection.send(new ClientboundSetTitlesAnimationPacket(8, 50, 12));
                p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("message.mod_template.starfall.enter.pvp",
                    Math.round(rules().pvpDamage * 100)).withStyle(ChatFormatting.RED)));
                p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("message.mod_template.starfall.enter").withStyle(ChatFormatting.AQUA)));
            } else if (!in && INSIDE.remove(id)) {
                bar.removePlayer(p);
                p.displayClientMessage(Component.translatable("message.mod_template.starfall.leave").withStyle(ChatFormatting.GREEN), true);
            } else if (!in && p.level() == level && flat(p.getX(), p.getZ(), s.center) <= near) {
                if (WARNED.add(id)) {
                    p.displayClientMessage(Component.translatable("message.mod_template.starfall.near").withStyle(ChatFormatting.RED), true);
                }
            } else {
                WARNED.remove(id);
            }
        }
    }

    // ---------------------------------------------------------------- telling the clients, and the admin

    private static StarfallZone view(MinecraftServer server) {
        StarfallState s = StarfallState.get(server);
        long next = next(s);
        long at = s.stage == Stage.NONE ? next : s.at;
        ResourceLocation dimension = ResourceLocation.tryParse(rules().dimension);
        return new StarfallZone(s.stage.ordinal(), dimension == null ? Level.OVERWORLD.location() : dimension, s.center, s.radius,
            at < 0 ? -1 : Math.max(0, at - System.currentTimeMillis()));
    }

    private static void sendAll(MinecraftServer server) {
        StarfallZone view = view(server);
        server.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, view));
    }

    private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("starfall").requires(src -> src.hasPermission(2))
            .then(Commands.literal("start").executes(ctx -> {
                MinecraftServer server = ctx.getSource().getServer();
                StarfallState s = StarfallState.get(server);
                ServerLevel level = level(server);
                long day = s.lastDay;
                if (level == null || s.stage != Stage.NONE || !announce(level, s, System.currentTimeMillis() + 30_000)) {
                    ctx.getSource().sendFailure(Component.translatable("message.mod_template.starfall.cannot"));
                    return 0;
                }
                s.lastDay = day; // a star called by hand does not take the place of tonight's
                return 1;
            }))
            .then(Commands.literal("stop").executes(ctx -> {
                MinecraftServer server = ctx.getSource().getServer();
                StarfallState s = StarfallState.get(server);
                ServerLevel level = level(server);
                if (level == null || s.stage == Stage.NONE) {
                    ctx.getSource().sendFailure(Component.translatable("message.mod_template.starfall.cannot"));
                    return 0;
                }
                clear(level, s, true);
                return 1;
            })));
    }
}
