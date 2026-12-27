package com.example.mod_template.quest;

import com.example.mod_template.compat.Claims;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Hiding places. Nothing is searched for in the world (that would stall a server full of players): when the player walks
 * where the story sends them, a place is chosen near them. It is remembered, so it waits for them after a restart; walk
 * far away and another one turns up instead.
 */
final class Hiding {

    private static final int NEAR = 48;
    private static final int GIVE_UP = 160;
    /** On average so many seconds of walking about in the right country. */
    private static final int CHANCE = 18;
    /** So near and so far from the player a thing may lie; nearer than CLOSE never, nearer than FROM only in a tight cave. */
    private static final int CLOSE = 5;
    private static final int FROM = 9;
    private static final int TO = 24;
    /** The walk that looks for a spot ends after so many blocks. */
    private static final int STEPS = 6000;
    /** How far down one steps without harm, and how far one jumps from a ledge with no other way off it. */
    private static final int DOWN = 3;
    private static final int JUMP = 8;
    private static final DustParticleOptions BEAM = new DustParticleOptions(new Vector3f(1f, 0.86f, 0.35f), 1.8f);

    private static final Map<UUID, Map<String, HiddenFind>> OUT = new HashMap<>();
    private static final Map<UUID, Map<Bar, Long>> TOLD = new HashMap<>();

    private Hiding() {
    }

    static void clear() {
        OUT.clear();
        TOLD.clear();
    }

    static void leave(UUID player) {
        TOLD.remove(player);
        Map<String, HiddenFind> mine = OUT.remove(player);
        if (mine != null) {
            mine.values().forEach(HiddenFind::discard);
        }
    }

    static void second(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        for (Map.Entry<String, QuestLog.Active> one : List.copyOf(QuestLog.of(p).allActive().entrySet())) {
            Quest q = Quests.get(one.getKey());
            QuestLog.Active a = one.getValue();
            if (q == null || a.part() >= q.parts().size() || QuestService.state(p, q) != QuestService.State.ACTIVE) {
                continue;
            }
            List<Quest.Task> tasks = a.tasks(q);
            for (int i = 0; i < tasks.size(); i++) {
                if (tasks.get(i).hidden() && a.progress(i) == 0) {
                    look(p, level, q, a, i, tasks.get(i));
                }
            }
        }
    }

    private static void look(ServerPlayer p, ServerLevel level, Quest q, QuestLog.Active a, int i, Quest.Task t) {
        String key = q.id() + "|" + i;
        GlobalPos at = a.place(i);
        if (at != null) {
            double far = at.dimension() == level.dimension() ? Math.sqrt(at.pos().distSqr(p.blockPosition())) : Double.MAX_VALUE;
            if (far <= NEAR && bar(level, at.pos()) == Bar.CLAIM) {
                a.place(i, null); // somebody has claimed the land since: it is looked for anew elsewhere
                forget(p, key);
            } else if (far <= NEAR && level.isLoaded(at.pos())) {
                shine(p, level, at.pos(), out(p, level, q, a, i, key, at.pos()), far);
            } else if (far > GIVE_UP) {
                a.place(i, null);
                forget(p, key);
            }
            return;
        }
        if (p.getRandom().nextInt(CHANCE) != 0 || !t.where().matches(level, p.blockPosition())) {
            return;
        }
        Bar bar = bar(level, p.blockPosition());
        BlockPos spot = bar == Bar.NONE ? spot(level, p, t) : null;
        if (spot != null) {
            a.place(i, GlobalPos.of(level.dimension(), spot));
            com.example.mod_template.ledger.PlayerLedger.touch(p);
            p.displayClientMessage(Component.translatable("message.mod_template.quest.near").withStyle(ChatFormatting.AQUA), true);
            p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 0.8f);
        } else {
            why(p, bar);
        }
    }

    /** Why nothing is hidden where the player stands, though the story sent them to such country. */
    enum Bar { NONE, SPAWN, CLAIM }

    static Bar bar(ServerLevel level, BlockPos pos) {
        if (pos.closerThan(level.getSharedSpawnPos(), QuestConfig.get().findDistance)) {
            return Bar.SPAWN;
        }
        return Claims.claimed(level.getServer(), level.dimension().location(), new ChunkPos(pos)) && !Claims.unknown() ? Bar.CLAIM : Bar.NONE;
    }

    /** The rules said aloud where they matter, each no more than once in ten minutes. */
    private static void why(ServerPlayer p, Bar bar) {
        long now = p.serverLevel().getGameTime();
        Long last = TOLD.computeIfAbsent(p.getUUID(), u -> new EnumMap<>(Bar.class)).get(bar);
        if (last != null && now - last < 12000) {
            return;
        }
        TOLD.get(p.getUUID()).put(bar, now);
        p.sendSystemMessage((switch (bar) {
            case SPAWN -> Component.translatable("message.mod_template.quest.bar_spawn", QuestConfig.get().findDistance);
            case CLAIM -> Component.translatable("message.mod_template.quest.bar_claim");
            case NONE -> Component.translatable("message.mod_template.quest.bar_cramped");
        }).withStyle(ChatFormatting.GRAY));
    }

    private static HiddenFind out(ServerPlayer p, ServerLevel level, Quest q, QuestLog.Active a, int i, String key, BlockPos pos) {
        Map<String, HiddenFind> mine = OUT.computeIfAbsent(p.getUUID(), u -> new HashMap<>());
        HiddenFind e = mine.get(key);
        if (e == null || e.isRemoved() || e.level() != level) {
            e = new HiddenFind(QuestContent.HIDDEN_FIND, level);
            e.of(p.getUUID(), q.id(), i, QuestItem.look(q, a.part(), i));
            e.setPos(Vec3.atBottomCenterOf(pos).add(0, 0.1, 0));
            level.addFreshEntity(e);
            mine.put(key, e);
        }
        return e;
    }

    private static void forget(ServerPlayer p, String key) {
        Map<String, HiddenFind> mine = OUT.get(p.getUUID());
        HiddenFind e = mine == null ? null : mine.remove(key);
        if (e != null) {
            e.discard();
        }
    }

    /** Sparks only this player sees, thicker the nearer they are, a column of them over hills, grass and water, and a chime. */
    private static void shine(ServerPlayer p, ServerLevel level, BlockPos pos, HiddenFind e, double far) {
        Vec3 c = e.position().add(0, 0.5, 0);
        level.sendParticles(p, ParticleTypes.END_ROD, true, c.x, c.y, c.z, far < 12 ? 5 : 2, 0.2, 0.35, 0.2, 0.01);
        level.sendParticles(p, ParticleTypes.END_ROD, true, c.x, c.y + 5, c.z, 16, 0.05, 2.4, 0.05, 0.002);
        level.sendParticles(p, BEAM, true, c.x, c.y + 4.5, c.z, 16, 0.06, 2.2, 0.06, 0);
        long time = level.getGameTime();
        if (time % 60 < 20) {
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.AMETHYST_BLOCK_CHIME),
                SoundSource.AMBIENT, c.x, c.y, c.z, 2f, 1.2f, p.getRandom().nextLong()));
        }
        if (time % 300 < 20) { // the first words are gone in three seconds
            int up = pos.getY() - p.getBlockY();
            p.displayClientMessage(Component.translatable(up > 4 ? "message.mod_template.quest.near_up"
                : up < -4 ? "message.mod_template.quest.near_down" : "message.mod_template.quest.near").withStyle(ChatFormatting.AQUA), true);
        }
    }

    // ------------------------------------------------------------------ where a thing may lie

    /**
     * A spot the player can walk to from where they are: on, up a block, down three, or swimming along the top of the
     * water, with nothing to dig or build. Dry ground in the right country under the same sky before anything else; then
     * the bank beside it; then a shallow. From a ledge or a treetop it may take a jump. Null when there is no such place.
     */
    @Nullable
    static BlockPos spot(ServerLevel level, ServerPlayer p, Quest.Task t) {
        BlockPos near = spot(level, p, t, DOWN);
        return near != null ? near : spot(level, p, t, JUMP);
    }

    @Nullable
    private static BlockPos spot(ServerLevel level, ServerPlayer p, Quest.Task t, int drop) {
        BlockPos start = ground(level, p.blockPosition());
        if (start == null) {
            return null;
        }
        boolean sky = outdoors(level, start);
        RandomSource random = p.getRandom();
        Map<ChunkPos, Boolean> allowed = new HashMap<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        seen.add(start.asLong());
        next.add(start);
        BlockPos best = null;
        int bestRank = Integer.MAX_VALUE;
        int same = 0;
        while (!next.isEmpty() && seen.size() < STEPS) {
            BlockPos at = next.poll();
            int rank = rank(level, start, at, t.where(), sky);
            if (rank <= bestRank && allowed.computeIfAbsent(new ChunkPos(at), c -> bar(level, at) != Bar.CLAIM)
                && !at.closerThan(level.getSharedSpawnPos(), QuestConfig.get().findDistance)) {
                same = rank < bestRank ? 1 : same + 1;
                bestRank = rank;
                if (random.nextInt(same) == 0) {
                    best = at;
                }
            }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos to = step(level, at, at.relative(d), drop);
                if (to != null && Math.abs(to.getX() - start.getX()) <= TO && Math.abs(to.getZ() - start.getZ()) <= TO
                    && Math.abs(to.getY() - start.getY()) <= TO && seen.add(to.asLong())) {
                    next.add(to);
                }
            }
        }
        return best;
    }

    /** How good a spot is, 0 the best; MAX_VALUE for none at all. */
    private static int rank(ServerLevel level, BlockPos start, BlockPos at, Place where, boolean sky) {
        double far = Math.sqrt(Mth.square(at.getX() - start.getX()) + Mth.square(at.getZ() - start.getZ()));
        BlockPos floor = at.below();
        if (far < CLOSE || far > TO || !where.fits(at) || !level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)
            || hurts(level.getBlockState(at)) || level.getBlockState(floor).is(Blocks.MAGMA_BLOCK)) {
            return Integer.MAX_VALUE;
        }
        return (far < FROM ? 8 : 0) + (wet(level, at) ? 4 : 0) + (outdoors(level, at) != sky ? 2 : 0)
            + (where.rightBiome(level.getBiome(at)) ? 0 : 1);
    }

    /** Where one gets to going that way from here, or null. */
    @Nullable
    private static BlockPos step(ServerLevel level, BlockPos from, BlockPos to, int drop) {
        if (!level.isLoaded(to)) {
            return null;
        }
        if (!passable(level, to) || !passable(level, to.above())) {
            BlockPos up = to.above();
            return passable(level, from.above(2)) && stands(level, up) ? up : null;
        }
        for (int down = 0; down <= drop; down++, to = to.below()) {
            if (wet(level, to)) {
                return surface(level, to);
            }
            if (stands(level, to)) {
                return to;
            }
            if (!passable(level, to.below())) {
                return null;
            }
        }
        return null;
    }

    /** The ground under the player; null in mid-air, high over everything. */
    @Nullable
    private static BlockPos ground(ServerLevel level, BlockPos pos) {
        BlockPos at = passable(level, pos) ? pos : pos.above(); // on a slab or a path the feet are inside its block
        for (int down = 0; down < 10; down++, at = at.below()) {
            if (wet(level, at)) {
                return surface(level, at);
            }
            if (stands(level, at)) {
                return at;
            }
            if (!passable(level, at)) {
                return null;
            }
        }
        return null;
    }

    /** The top of this water, with air to breathe over it. */
    @Nullable
    private static BlockPos surface(ServerLevel level, BlockPos at) {
        for (int up = 0; up < 40; up++, at = at.above()) {
            if (!passable(level, at.above())) {
                return null;
            }
            if (!wet(level, at.above())) {
                return at;
            }
        }
        return null;
    }

    private static boolean stands(ServerLevel level, BlockPos at) {
        if (!passable(level, at) || !passable(level, at.above())) {
            return false;
        }
        VoxelShape floor = level.getBlockState(at.below()).getCollisionShape(level, at.below());
        return !floor.isEmpty() && floor.max(Direction.Axis.Y) <= 1; // not the top of a fence
    }

    private static boolean passable(ServerLevel level, BlockPos at) {
        BlockState s = level.getBlockState(at);
        return !s.is(Blocks.POWDER_SNOW) && !s.getFluidState().is(FluidTags.LAVA) && s.getCollisionShape(level, at).isEmpty();
    }

    private static boolean wet(ServerLevel level, BlockPos at) {
        return level.getFluidState(at).is(FluidTags.WATER);
    }

    private static boolean hurts(BlockState s) {
        return s.is(BlockTags.FIRE) || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.WITHER_ROSE);
    }

    private static boolean outdoors(ServerLevel level, BlockPos at) {
        return at.getY() >= level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()) - 1;
    }
}
