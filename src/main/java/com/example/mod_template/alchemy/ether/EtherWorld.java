package com.example.mod_template.alchemy.ether;

import com.example.mod_template.alchemy.Alchemy;
import com.example.mod_template.gather.WildForage;
import com.example.mod_template.profession.Deed;
import com.example.mod_template.royal.MastersConfig;
import com.example.mod_template.starfall.Starfall;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Where ether comes out. Nobody is given a map: an alchemist who walks with a lamp calls out a few wisps somewhere ahead
 * from time to time, and which ether it is, the place, the hour and the weather say ({@link #signs}). Standing still
 * calls nothing.
 */
public final class EtherWorld {

    /** So far one walks between two swarms at least, and so long it takes at least. */
    static final double WALK = 70;
    static final int REST = 4 * 60 * 20;
    private static final int REST_MORE = 2 * 60 * 20;
    private static final int EVERY = 40;
    /** Around the middle of a swarm there is no second one. */
    private static final double ALONE = 72;
    /** One swarm in so many is led by an elder wisp, for one who can brew by pairs; by a fallen star it is one in two. */
    private static final int ELDER = 5;
    private static final int STAR_ELDER = 2;
    /** By a fallen star the lamp rests no longer than this. */
    private static final int STAR_REST = 2 * 60 * 20;
    /** So many wisps come out of a spring, so many at most with company, and so near the company is. */
    static final int SPRING = 3;
    private static final int SPRING_MOST = 6;
    private static final double COMPANY = 24;

    private static final class Walk {
        private Vec3 at;
        private double far;
        private long from;
    }

    private static final Map<ServerPlayer, Walk> WALKS = new WeakHashMap<>();

    private EtherWorld() {
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % EVERY == 0) {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    walk(p);
                }
            }
        });
    }

    private static void walk(ServerPlayer p) {
        if (p.isSpectator() || MastersConfig.get().elixirs.wisps <= 0 || !EtherLamp.carried(p) || !Alchemy.practises(p)) {
            return;
        }
        Walk w = WALKS.computeIfAbsent(p, k -> new Walk());
        long now = p.serverLevel().getGameTime();
        if (w.at != null) {
            double step = w.at.distanceTo(p.position());
            w.far += step < 60 ? step : 0; // a teleport is no walk
        }
        w.at = p.position();
        if (w.from - now > STAR_REST && star(p.serverLevel(), p.blockPosition())) {
            w.from = now + STAR_REST;
        }
        if (w.far < WALK || now < w.from && w.from - now <= rest(REST + REST_MORE)) {
            return;
        }
        if (swarm(p) != null) {
            w.far = 0;
            w.from = now + rest(REST + p.getRandom().nextInt(REST_MORE));
        } else {
            w.from = now + 200;
        }
    }

    /** So long a rest of the lamp, as often as wisps come out on this server. */
    private static long rest(int ticks) {
        return ticks * 100L / Math.max(1, MastersConfig.get().elixirs.wisps);
    }

    /** Calls a swarm out somewhere ahead of the player; its middle, or null when there is no place for one here. */
    @Nullable
    public static BlockPos swarm(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        if (!level.getEntitiesOfClass(EtherWisp.class, p.getBoundingBox().inflate(ALONE)).isEmpty()) {
            return null;
        }
        RandomSource random = p.getRandom();
        int mine = Alchemy.level(p);
        Ether tuned = EtherLamp.tuned(p);
        if (tuned == null && star(level, p.blockPosition())) {
            tuned = Ether.ARCANE; // a star calls louder than anything else about
        }
        BlockPos other = null; // where something else than the lamp is set to would come out
        Ether instead = null;
        for (int i = 0; i < 24; i++) {
            double way = Math.toRadians(p.getYRot() + 90 + (random.nextDouble() - 0.5) * 200);
            double far = 24 + random.nextInt(20);
            BlockPos at = place(level, p.blockPosition(), BlockPos.containing(p.getX() + Math.cos(way) * far, p.getY(), p.getZ() + Math.sin(way) * far));
            if (at == null) {
                continue;
            }
            List<Ether> can = signs(level, at).stream().filter(e -> EtherContent.level(e) <= mine).toList();
            if (can.isEmpty()) {
                continue;
            }
            if (tuned == null || can.contains(tuned)) {
                return comes(p, at, tuned == null ? can.get(random.nextInt(can.size())) : tuned);
            }
            if (other == null) {
                other = at;
                instead = can.get(random.nextInt(can.size()));
            }
        }
        return other == null ? null : comes(p, other, instead);
    }

    private static BlockPos comes(ServerPlayer p, BlockPos at, Ether ether) {
        int mine = Alchemy.level(p);
        boolean star = ether == Ether.ARCANE && star(p.serverLevel(), at);
        boolean elder = mine >= com.example.mod_template.alchemy.formula.Formula.PAIR_LEVEL && p.getRandom().nextInt(star ? STAR_ELDER : ELDER) == 0;
        call(p.serverLevel(), at, ether, mine, elder);
        p.displayClientMessage(Component.translatable(star ? "message.mod_template.ether.star" : "message.mod_template.ether.near", ether.title())
            .withStyle(ether.style()), true);
        p.serverLevel().playSound(null, at, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.NEUTRAL, 3f, 0.7f);
        return at;
    }

    /** Whether a star that has fallen lies about here: the wisps of mystery gather round it. */
    private static boolean star(ServerLevel level, BlockPos at) {
        return Starfall.liesIn(level.getServer(), level.dimension().location(), at.getX() >> 4, at.getZ() >> 4);
    }

    /** A star has fallen: those who walk with a lamp and may draw what gathers round it are told so. */
    public static void starFell(net.minecraft.server.MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (EtherLamp.carried(p) && Alchemy.practises(p) && Alchemy.level(p) >= EtherContent.level(Ether.ARCANE)) {
                p.sendSystemMessage(Component.translatable("message.mod_template.ether.star_fell").withStyle(Ether.ARCANE.style()));
            }
        }
    }

    /** The lamp held up with nothing near: what comes out in this place now, and whether it is ready to call again. */
    static void tell(ServerPlayer p) {
        MutableComponent here = Component.empty();
        int mine = Alchemy.level(p);
        EnumSet<Ether> about = EnumSet.noneOf(Ether.class);
        if (MastersConfig.get().elixirs.wisps > 0) {
            about.addAll(signs(p.serverLevel(), p.blockPosition()));
        }
        if (about.isEmpty()) {
            p.displayClientMessage(Component.translatable("message.mod_template.ether.here.none").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        for (Ether e : about) {
            here.append(here.getSiblings().isEmpty() ? "" : " · ").append(e.title().copy()
                .withStyle(EtherContent.level(e) <= mine ? e.style() : ChatFormatting.DARK_GRAY));
        }
        Walk w = WALKS.get(p);
        long now = p.serverLevel().getGameTime();
        String state = w != null && now < w.from && w.from - now <= rest(REST + REST_MORE) ? "rests" : w == null || w.far < WALK ? "walk" : "soon";
        p.displayClientMessage(Component.translatable("message.mod_template.ether.here", here,
            Component.translatable("message.mod_template.ether.here." + state)), true);
    }

    /** Puts the wisps out: three or four of them, each with its own stars by the alchemist's level. */
    public static List<EtherWisp> call(ServerLevel level, BlockPos at, Ether ether, int alchemist, boolean elder) {
        List<EtherWisp> out = new ArrayList<>();
        int many = 3 + level.random.nextInt(2);
        for (int i = 0; i < many; i++) {
            EtherWisp w = EtherContent.WISP.create(level);
            if (w == null) {
                continue;
            }
            double way = Math.PI * 2 * i / many + level.random.nextDouble();
            double far = i == 0 ? 0 : 2 + level.random.nextDouble() * 2.5;
            Vec3 pos = Vec3.atBottomCenterOf(at).add(Math.cos(way) * far, 1.1 + level.random.nextDouble() * 0.9, Math.sin(way) * far);
            BlockPos cell = BlockPos.containing(pos);
            if (!level.getBlockState(cell).getCollisionShape(level, cell).isEmpty()) {
                pos = Vec3.atBottomCenterOf(at).add(0, 1.3 + i * 0.3, 0);
            }
            w.setPos(pos);
            boolean old = elder && i == 0;
            w.of(ether, old ? 3 : WildForage.rollStars(level.random, alchemist, true) - 1, old);
            level.addFreshEntity(w);
            out.add(w);
        }
        return out;
    }

    /**
     * Where an elder wisp leads next: an open place some twenty steps on, much the way it has been going; under a roof
     * a nearer one, best of all in plain sight. The {@code last} one should be level. Null when there is none.
     */
    @Nullable
    static BlockPos ahead(ServerLevel level, EtherWisp elder, double way, boolean last) {
        RandomSource random = level.random;
        BlockPos from = elder.blockPosition();
        boolean roofed = roofed(level, from);
        BlockPos best = null;
        int least = Integer.MAX_VALUE;
        for (int i = 0; i < 24 && least > 0; i++) {
            double turn = way + (random.nextDouble() - 0.5) * (1.2 + 0.12 * i); // the longer it looks the wider
            double far = roofed ? 9 + random.nextInt(8) : 18 + random.nextInt(11);
            BlockPos at = place(level, from, from.offset((int) Math.round(Math.cos(turn) * far), 0, (int) Math.round(Math.sin(turn) * far)));
            if (at == null || level.getFluidState(at.below()).is(FluidTags.LAVA)) {
                continue;
            }
            int bad = level.getFluidState(at.below()).isEmpty() ? 0 : last ? 8 : 2;
            if (roofed && level.clip(new ClipContext(elder.heart(), Vec3.atBottomCenterOf(at).add(0, 1.5, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, elder)).getType() != HitResult.Type.MISS) {
                bad += 8;
            }
            for (Direction d : last ? Direction.values() : new Direction[0]) {
                if (d.getAxis().isHorizontal()) {
                    BlockPos beside = place(level, at, at.relative(d, 2));
                    bad += beside == null ? 4 : Math.min(4, Math.abs(beside.getY() - at.getY()));
                }
            }
            if (bad < least) {
                least = bad;
                best = at;
            }
        }
        return best;
    }

    /**
     * Where an elder has led to, the ether wells up: three wisps that fear nobody, and one more for every other alchemist
     * with a lamp who came along. Each is the better of two.
     */
    static List<EtherWisp> spring(ServerLevel level, ServerPlayer guest, Ether ether, Vec3 ground) {
        int many = SPRING;
        for (ServerPlayer p : level.players()) {
            if (p != guest && (p.position().distanceToSqr(ground) > COMPANY * COMPANY || !EtherLamp.carried(p) || !Alchemy.practises(p))) {
                continue;
            }
            many += p != guest && many < SPRING_MOST ? 1 : 0;
            p.displayClientMessage(Component.translatable("message.mod_template.ether.spring").withStyle(ether.style()), true);
            Deed.SPRINGS.done(p);
        }
        int mine = Alchemy.level(guest);
        List<EtherWisp> out = new ArrayList<>();
        for (int i = 0; i < many; i++) {
            EtherWisp w = EtherContent.WISP.create(level);
            if (w == null) {
                continue;
            }
            double way = Math.PI * 2 * i / many;
            w.setPos(ground.add(0, 0.9, 0));
            w.of(ether, Math.max(WildForage.rollStars(level.random, mine, true), WildForage.rollStars(level.random, mine, true)) - 1, false);
            w.circles(ground.add(Math.cos(way) * 2.4, 1.3, Math.sin(way) * 2.4));
            level.addFreshEntity(w);
            out.add(w);
        }
        level.playSound(null, BlockPos.containing(ground), SoundEvents.BEACON_POWER_SELECT, SoundSource.NEUTRAL, 1.2f, 1.4f);
        return out;
    }

    /** The ground at this column: under the sky for one who walks under it, a hollow of about his height for one who does not. */
    @Nullable
    private static BlockPos place(ServerLevel level, BlockPos from, BlockPos to) {
        if (!level.isLoaded(to)) {
            return null;
        }
        if (!roofed(level, from)) {
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, to);
            return top.getY() <= level.getMinBuildHeight() + 1 || Math.abs(top.getY() - from.getY()) > 28 ? null : top;
        }
        for (int d = 0; d <= 10; d++) {
            for (int s = -1; s <= 1; s += 2) {
                BlockPos at = to.offset(0, d * s, 0);
                if (level.isEmptyBlock(at) && level.isEmptyBlock(at.above()) && level.isEmptyBlock(at.above(2))
                    && level.getBlockState(at.below()).isSolid()) {
                    return at;
                }
            }
        }
        return null;
    }

    /** In a cave or in the Nether; the crown of a tree is no roof. */
    private static boolean roofed(ServerLevel level, BlockPos at) {
        return level.dimensionType().hasCeiling()
            || !level.canSeeSky(at) && at.getY() < level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()) - 6;
    }

    /** What ethers come out here and now. */
    public static List<Ether> signs(ServerLevel level, BlockPos at) {
        List<Ether> out = new ArrayList<>();
        Holder<Biome> biome = level.getBiome(at);
        if (level.dimension() == Level.NETHER) {
            out.add(biome.is(Biomes.SOUL_SAND_VALLEY) || biome.is(Biomes.WARPED_FOREST) ? Ether.SOUL : Ether.FIRE);
            return out;
        }
        if (level.dimension() == Level.END) {
            out.add(Ether.ARCANE);
            out.add(Ether.SOUL);
            return out;
        }
        if (!level.canSeeSky(at) && at.getY() < level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()) - 6) {
            if (biome.is(Biomes.DEEP_DARK)) {
                out.add(Ether.SOUL);
                return out;
            }
            if (biome.is(Biomes.LUSH_CAVES)) {
                out.add(Ether.LIFE);
            }
            if (at.getY() < -20) {
                out.add(Ether.FIRE);
            }
            out.add(Ether.EARTH);
            return out;
        }
        boolean cold = biome.value().getBaseTemperature() < 0.2f || biome.is(ConventionalBiomeTags.IS_SNOWY);
        boolean wet = biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH) || biome.is(ConventionalBiomeTags.IS_SWAMP);
        boolean hot = biome.value().getBaseTemperature() >= 1.5f;
        boolean night = level.isNight();
        if (level.isThundering() && biome.value().hasPrecipitation()) {
            out.add(Ether.STORM);
            out.add(Ether.STORM);
        }
        if (level.isRaining() && biome.value().hasPrecipitation()) {
            out.add(cold ? Ether.FROST : Ether.WATER);
            out.add(cold ? Ether.FROST : Ether.STORM);
        }
        if (cold) {
            out.add(Ether.FROST);
        }
        if (wet) {
            out.add(Ether.WATER);
        }
        if (at.getY() >= 105) {
            out.add(Ether.AIR);
        }
        if (hot && !night) {
            out.add(Ether.FIRE);
        }
        if (night) {
            out.add(biome.is(ConventionalBiomeTags.IS_SWAMP) ? Ether.SOUL : Ether.ARCANE);
        } else if (!cold && !hot && !wet) {
            out.add(Ether.LIFE);
        }
        if (out.isEmpty() || night && out.size() == 1) {
            out.add(cold ? Ether.FROST : hot ? Ether.EARTH : Ether.LIFE); // there is always something for a beginner
        }
        if (star(level, at)) {
            out.add(Ether.ARCANE);
        }
        return out;
    }
}
