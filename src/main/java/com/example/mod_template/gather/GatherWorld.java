package com.example.mod_template.gather;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.bamboo.RpgBambooBlockEntity;
import com.example.mod_template.herb.RpgHerbBlockEntity;
import com.example.mod_template.lily.RpgLilyBlockEntity;
import com.example.mod_template.moss.RpgMossBlockEntity;
import com.example.mod_template.reed.RpgReedBlockEntity;
import com.example.mod_template.resin.RpgResinBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.ledok.potions_ld.vitality.RpgVitalityBushBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/** The gatherer's perks that work in the world around them, every second or so. */
final class GatherWorld {

    private static final ResourceLocation BEAST_TRAIL = ModTemplate.id("beast_trail");
    private static final double[] BEAST_TRAIL_SPEED = {0, 0.05, 0.10};
    private static final int[] LAND_LORE_RADIUS = {0, 64, 128};
    private static final TagKey<Biome> SWAMPS = TagKey.create(Registries.BIOME, ResourceLocation.parse("c:is_swamp"));

    private record Keeper(Level level, double x, double y, double z, int percent) {
    }

    private static final List<Keeper> KEEPERS = new ArrayList<>();

    private GatherWorld() {
    }

    static void init() {
        ServerTickEvents.END_SERVER_TICK.register(GatherWorld::tick);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> KEEPERS.clear());
    }

    // Minimum horizontal distance to a block in this chunk. Ignore height to keep the bound conservative.
    static int chunkDistanceSquared(int x, int z, int cx, int cz) {
        int dx = x - (cx << 4);
        int dz = z - (cz << 4);
        dx -= Math.clamp(dx, 0, 15);
        dz -= Math.clamp(dz, 0, 15);
        return dx * dx + dz * dz;
    }

    private static void tick(MinecraftServer server) {
        int t = server.getTickCount();
        if (t % 20 == 0) {
            everySecond(server);
        }
        if (t % 10 == 0 && !Gathering.INSTINCT.isEmpty()) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                wildInstinct(p, p.level().getGameTime());
            }
        }
        if (t % 40 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                landLore(p);
            }
        }
    }

    static void everySecond(MinecraftServer server) {
        KEEPERS.clear();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            int grove = Gathering.at(Gathering.GROVE_KEEPER, Gathering.rank(p, "grove_keeper"));
            if (Gathering.rank(p, "child_of_forest") > 0) {
                grove += 20; // Owner A4: +20% nearby plant regrowth at Lv 100
            }
            if (grove > 0) {
                KEEPERS.add(new Keeper(p.level(), p.getX(), p.getY(), p.getZ(), grove));
            }
            beastTrail(p);
            calmBeasts(p);
        }
    }

    /** «Стежкою звіра»: faster only with a gatherer's tool in hand and out of a fight (5 s since any blow given or taken). */
    private static void beastTrail(ServerPlayer p) {
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        int rank = Math.min(2, Gathering.rank(p, "beast_trail"));
        double bonus = 0;
        if (rank > 0 && holdsGatheringTool(p) && !inCombat(p)) {
            bonus = BEAST_TRAIL_SPEED[rank];
        }
        AttributeModifier have = speed.getModifier(BEAST_TRAIL);
        if (bonus <= 0) {
            if (have != null) {
                speed.removeModifier(BEAST_TRAIL);
            }
        } else if (have == null || have.amount() != bonus) {
            speed.removeModifier(BEAST_TRAIL);
            speed.addTransientModifier(new AttributeModifier(BEAST_TRAIL, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    static boolean holdsGatheringTool(ServerPlayer p) {
        for (GatherKind.Tool tool : GatherKind.Tool.values()) {
            if (tool.matches(p.getMainHandItem())) {
                return true;
            }
        }
        return false;
    }

    /** Hurt or hurting something in the last 5 seconds. */
    static boolean inCombat(ServerPlayer p) {
        return recent(p.tickCount, p.getLastHurtByMobTimestamp()) || recent(p.tickCount, p.getLastHurtMobTimestamp())
            || p.hurtTime > 0;
    }

    /**
     * Whether a fight noted at tick {@code at} (0 — never) was within the last 5 seconds. The game saves the note with the player
     * but counts ticks from 0 again after a rejoin, so a note from the future belongs to an earlier visit.
     */
    static boolean recent(int now, int at) {
        return at != 0 && at <= now && now - at < 100;
    }

    /** «Дикий інстинкт»: for 5 s after a harvest rare plants (tier III+) within 24 blocks give a particle ping. */
    private static void wildInstinct(ServerPlayer p, long now) {
        Long until = Gathering.INSTINCT.get(p.getUUID());
        if (until == null) {
            return;
        }
        if (until < now || Gathering.rank(p, "wild_instinct") <= 0) {
            Gathering.INSTINCT.remove(p.getUUID());
            return;
        }
        ServerLevel level = p.serverLevel();
        BlockPos at = p.blockPosition();
        int radius = 24;
        int x = at.getX(), z = at.getZ();
        for (int cx = (x - radius) >> 4; cx <= (x + radius) >> 4; cx++) {
            for (int cz = (z - radius) >> 4; cz <= (z + radius) >> 4; cz++) {
                if (chunkDistanceSquared(x, z, cx, cz) > radius * radius) continue;
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    BlockPos b = be.getBlockPos();
                    if (b.distSqr(at) > (double) radius * radius || readyTier(be) < 2) {
                        continue;
                    }
                    level.sendParticles(p, ParticleTypes.END_ROD, false, b.getX() + 0.5, b.getY() + 1.1, b.getZ() + 0.5,
                        4, 0.25, 0.4, 0.25, 0.02);
                }
            }
        }
    }

    /** The tier (0-based) of a plant ready to gather, or -1 when it is not one or is regrowing. */
    static int readyTier(@Nullable BlockEntity be) {
        if (be instanceof RpgHerbBlockEntity h) {
            return h.isRegrowing() ? -1 : h.getTier().ordinal();
        }
        if (be instanceof RpgVitalityBushBlockEntity v) {
            return v.isRegrowing() ? -1 : v.getTier().ordinal();
        }
        if (be instanceof RpgMossBlockEntity m) {
            return m.getTier().ordinal();
        }
        if (be instanceof RpgLilyBlockEntity l) {
            return l.isOnCooldown() ? -1 : l.getTier().ordinal();
        }
        if (be instanceof RpgReedBlockEntity r) {
            return r.isOnCooldown() ? -1 : r.getTier().ordinal();
        }
        if (be instanceof RpgResinBlockEntity s) {
            return s.isOnCooldown() ? -1 : s.getTier().ordinal();
        }
        if (be instanceof RpgBambooBlockEntity b) {
            return b.isBaseController() && !b.isOnCooldown() ? b.getTier().ordinal() : -1;
        }
        return -1;
    }

    /** «Дитя Лісу»: wild animals do not go for the gatherer unless the gatherer struck first. */
    private static void calmBeasts(ServerPlayer p) {
        if (Gathering.rank(p, "child_of_forest") <= 0) {
            return;
        }
        for (Mob mob : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24),
            m -> !(m instanceof Enemy) && m.getTarget() == p && m.getLastHurtByMob() != p)) {
            mob.setTarget(null);
        }
    }

    /** «Знавець угідь»: with a map in hand, the nearest eternal plant is shown above the hotbar. */
    private static void landLore(ServerPlayer p) {
        int radius = Gathering.at(LAND_LORE_RADIUS, Gathering.rank(p, "land_lore"));
        if (radius <= 0 || !(holds(p, Items.MAP) || holds(p, Items.FILLED_MAP))) {
            return;
        }
        BlockPos at = p.blockPosition();
        BlockEntity best = nearestEternal(p.serverLevel(), at, radius);
        if (best == null) {
            p.displayClientMessage(Component.translatable("message.mod_template.gather.land_lore.none", radius)
                .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        BlockPos b = best.getBlockPos();
        double ang = Math.toDegrees(Math.atan2(b.getX() - at.getX(), -(b.getZ() - at.getZ())));
        int sector = (int) Math.round(((ang + 360) % 360) / 45.0) % 8;
        p.displayClientMessage(Component.translatable("message.mod_template.gather.land_lore",
            best.getBlockState().getBlock().getName(), (int) Math.sqrt(b.distSqr(at)),
            Component.translatable("gather.mod_template.direction." + sector)).withStyle(ChatFormatting.DARK_GREEN), true);
    }

    /** The nearest eternal plant within the radius, or null. */
    @Nullable
    static BlockEntity nearestEternal(ServerLevel level, BlockPos at, int radius) {
        BlockEntity best = null;
        double bestD = (double) radius * radius;
        int x = at.getX(), z = at.getZ();
        for (int cx = (x - radius) >> 4; cx <= (x + radius) >> 4; cx++) {
            for (int cz = (z - radius) >> 4; cz <= (z + radius) >> 4; cz++) {
                if (chunkDistanceSquared(x, z, cx, cz) > bestD) continue;
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!eternal(be)) {
                        continue;
                    }
                    double d = be.getBlockPos().distSqr(at);
                    if (d < bestD || (best == null && d == bestD)) {
                        bestD = d;
                        best = be;
                    }
                }
            }
        }
        return best;
    }

    private static boolean holds(ServerPlayer p, net.minecraft.world.item.Item item) {
        return p.getMainHandItem().is(item) || p.getOffhandItem().is(item);
    }

    /** An eternal (regrowing) gatherer plant. */
    static boolean eternal(@Nullable BlockEntity be) {
        return be instanceof RpgHerbBlockEntity h && h.isRegenerating()
            || be instanceof RpgMossBlockEntity m && m.isRegenerating()
            || be instanceof RpgLilyBlockEntity l && l.isRegenerating()
            || be instanceof RpgReedBlockEntity r && r.isRegenerating()
            || be instanceof RpgResinBlockEntity s && s.isRegenerating()
            || be instanceof RpgBambooBlockEntity b && b.isRegenerating() && b.isBaseController()
            || be instanceof RpgVitalityBushBlockEntity v && v.isRegenerating();
    }

    static int groveBonus(Level level, BlockPos pos) {
        int best = 0; // two keepers over one plant do not add up: the better one counts
        for (Keeper k : KEEPERS) {
            if (k.percent() > best && k.level() == level && pos.distToCenterSqr(k.x(), k.y(), k.z()) <= 16 * 16) {
                best = k.percent();
            }
        }
        return best > 0 && level.random.nextInt(100) < best ? 1 : 0;
    }

    /** «Вовк-одинак»: no other player within 32 blocks. */
    static boolean alone(ServerPlayer p) {
        for (ServerPlayer other : p.serverLevel().players()) {
            if (other != p && !other.isSpectator() && other.distanceToSqr(p) <= 32 * 32) {
                return false;
            }
        }
        return true;
    }

    static ItemStack none() {
        return ItemStack.EMPTY;
    }
}
