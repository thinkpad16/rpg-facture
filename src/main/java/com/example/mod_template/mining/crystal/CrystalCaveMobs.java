package com.example.mod_template.mining.crystal;

import com.example.mod_template.compat.Claims;
import com.example.mod_template.mining.VeinMobBudget;
import com.example.mod_template.mining.MinerData;
import com.example.mod_template.mining.Mining;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.registry.ModEntities;
import com.example.mod_template.registry.ModItems;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Coordinates ore-minigame miss-click noise ambushes and shared {@code ★–★★★★} crystalline loot drops for
 * {@link CrystalZombieEntity} and {@link CrystalSkeletonEntity}.
 * <p>
 * Multiplayer anti-exploit design:
 * <ul>
 *   <li>Miss-click ambushes spawn <b>9–16 blocks away</b> (never right in the player's face!), marching toward the
 *       vein as if drawn by the echoing clang of a miscued pickaxe;</li>
 *   <li>Strict per-player 14s cooldown and max-3 nearby noise-mob cap prevent entity flooding/lag;</li>
 *   <li>Noise-spawned mobs cap loot at {@code ★★} &amp; reduced drop chance so intentionally missing strikes is
 *       always a dangerous hazard rather than an ore/XP farm!</li>
 * </ul>
 */
public final class CrystalCaveMobs {

    private static final long NOISE_COOLDOWN_TICKS = 20L * 14L;
    private static final int MAX_NEARBY_NOISE_MOBS = 3;
    private static final Map<UUID, Long> LAST_NOISE_SPAWN = new HashMap<>();
    private static final Map<String, Integer> EGG_TIER_CYCLE = new HashMap<>();

    private CrystalCaveMobs() {
    }

    public static void clearPlayer(UUID id) {
        LAST_NOISE_SPAWN.remove(id);
    }

    /** Cycles cleanly across all 5 RPG ore tiers when using Creative Spawn Eggs so every tier is immediately testable. */
    public static RpgOreTier nextEggTier(String mobKey) {
        RpgOreTier[] vals = RpgOreTier.values();
        int idx = EGG_TIER_CYCLE.getOrDefault(mobKey, 0);
        EGG_TIER_CYCLE.put(mobKey, (idx + 1) % vals.length);
        return vals[idx];
    }

    /** Deterministic Overworld cave-depth ore tier covering all 5 mineral strata across Y = 56..-60. */
    public static RpgOreTier tierForDepth(int y) {
        if (y <= -36) return RpgOreTier.DRACONITE;
        if (y <= -16) return RpgOreTier.ASTRALITE;
        if (y <= 4) return RpgOreTier.VERDANTITE;
        if (y <= 24) return RpgOreTier.GLACITE;
        return RpgOreTier.SUNBRASS;
    }

    /** Natural cave spawn tier with gentle ~18% border blend (±1 adjacent tier) so caves feel varied across all 5 ores. */
    public static RpgOreTier tierForCaveDepth(int y, RandomSource random) {
        RpgOreTier base = tierForDepth(y);
        if (random.nextFloat() < 0.18f) {
            int ord = base.ordinal() + (random.nextBoolean() ? 1 : -1);
            RpgOreTier[] vals = RpgOreTier.values();
            return vals[Math.max(0, Math.min(vals.length - 1, ord))];
        }
        return base;
    }

    /** Tier-colored display name showing the mob's exact ore type (e.g. «Кристальний зомбі (Драконіт)»). */
    public static Component tieredName(String baseEntityKey, RpgOreTier tier) {
        ChatFormatting col = switch (tier) {
            case SUNBRASS -> ChatFormatting.GOLD;
            case GLACITE -> ChatFormatting.AQUA;
            case VERDANTITE -> ChatFormatting.GREEN;
            case ASTRALITE -> ChatFormatting.LIGHT_PURPLE;
            case DRACONITE -> ChatFormatting.RED;
        };
        return Component.translatable("entity.mod_template.crystal.tiered",
            Component.translatable(baseEntityKey),
            Component.translatable("tier.mod_template.ore." + tier.id()).withStyle(col));
    }

    /**
     * Called when a miner miss-clicks during an ore vein or crystal fracture minigame. Drawn by the echoing clang,
     * 1–2 ore-tier-matched Crystal Zombies / Crystal Skeletons spawn 9–16 blocks away (or down the connected mining
     * tunnel via BFS) and march toward the vein/crystal!
     * Returns the number of mobs spawned (0 if cooldown/cap/peaceful/spectator/no valid spot).
     */
    public static int triggerMissEcho(ServerLevel level, BlockPos orePos, RpgOreTier tier,
                                      ServerPlayer player, int missCount, VeinMobBudget budget) {
        if (budget.remaining() == 0 || player.isSpectator() || level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) {
            return 0;
        }
        long now = level.getGameTime();
        Long last = LAST_NOISE_SPAWN.get(player.getUUID());
        if (last != null && now - last < NOISE_COOLDOWN_TICKS) {
            return 0;
        }
        RandomSource rnd = level.random;
        // Server cap: at most 3 active noise-drawn mobs within 24 blocks
        AABB capBox = new AABB(orePos).inflate(24.0);
        int activeNoise = 0;
        for (CrystalZombieEntity z : level.getEntitiesOfClass(CrystalZombieEntity.class, capBox)) {
            if (z.isNoiseSpawned()) activeNoise++;
        }
        for (CrystalSkeletonEntity s : level.getEntitiesOfClass(CrystalSkeletonEntity.class, capBox)) {
            if (s.isNoiseSpawned()) activeNoise++;
        }
        if (activeNoise >= MAX_NEARBY_NOISE_MOBS) {
            return 0;
        }

        int desired = (tier.ordinal() >= 2 && (missCount >= 2 || rnd.nextFloat() < 0.40f)) ? 2 : 1;
        desired = Math.min(desired, MAX_NEARBY_NOISE_MOBS - activeNoise);

        int spawned = 0;
        for (int i = 0; i < desired && budget.remaining() > 0; i++) {
            BlockPos spot = findEchoSpot(level, orePos, player, rnd, 9, 16);
            if (spot == null) {
                // Connected cave/strip-mine tunnel BFS: guarantees spawning down the actual corridor behind/beside the miner!
                spot = findTunnelBfsSpot(level, player, orePos, rnd);
            }
            if (spot == null) {
                // Narrow chamber radial fallback (still >= 5.5 blocks from player — never right in their face!)
                spot = findEchoSpot(level, orePos, player, rnd, 6, 9);
            }
            if (spot == null) {
                continue;
            }
            Mob mob = spawnTierNoiseMob(level, spot, tier, orePos, player, rnd);
            if (mob != null) {
                budget.spawned();
                spawned++;
            }
        }
        if (spawned > 0) {
            LAST_NOISE_SPAWN.put(player.getUUID(), now);
            level.playSound(null, orePos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 0.9f, 0.55f);
            player.displayClientMessage(Component.translatable("message.mod_template.mining.miss_echo")
                .withStyle(ChatFormatting.RED), true);
        }
        return spawned;
    }

    @Nullable
    private static BlockPos findEchoSpot(ServerLevel level, BlockPos center, ServerPlayer player,
                                         RandomSource rnd, int minDist, int maxDist) {
        BlockPos playerPos = player.blockPosition();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int attempt = 0; attempt < 48; attempt++) {
            double ang = rnd.nextDouble() * Math.PI * 2.0;
            double dist = minDist + rnd.nextDouble() * (maxDist - minDist);
            int x = center.getX() + (int) Math.round(Math.cos(ang) * dist);
            int z = center.getZ() + (int) Math.round(Math.sin(ang) * dist);
            int yBase = center.getY() + rnd.nextInt(11) - 5;
            for (int dy = 0; dy <= 5; dy++) {
                int y = yBase + ((dy & 1) == 0 ? dy / 2 : -(dy + 1) / 2);
                if (level.isOutsideBuildHeight(y) || !level.isLoaded(p.set(x, y, z))) {
                    continue;
                }
                // Never pop directly next to the player (< 5.5b)
                if (p.distSqr(playerPos) < 30.25) {
                    continue;
                }
                if (isStandableCaveSpot(level, p) && Claims.mayChange(player, p)) { // never into a stranger's home
                    return p.immutable();
                }
            }
        }
        return null;
    }

    /**
     * Bounded BFS through connected open cave/tunnel air cells so narrow 1x2 or 2x3 mining corridors reliably
     * find a standable spot 8..16 blocks (fallback 6..8 blocks) away from the player without spawning inside rock.
     */
    @Nullable
    private static BlockPos findTunnelBfsSpot(ServerLevel level, ServerPlayer player, BlockPos orePos, RandomSource rnd) {
        BlockPos playerPos = player.blockPosition();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
        java.util.HashSet<BlockPos> visited = new java.util.HashSet<>();
        java.util.ArrayList<BlockPos> ideal = new java.util.ArrayList<>();
        java.util.ArrayList<BlockPos> near = new java.util.ArrayList<>();

        BlockPos start = playerPos.immutable();
        queue.add(start);
        visited.add(start);

        int budget = 420;
        while (!queue.isEmpty() && budget-- > 0) {
            BlockPos cur = queue.poll();
            double d2Player = cur.distSqr(playerPos);
            if (d2Player >= 64.0 && d2Player <= 256.0 && isStandableCaveSpot(level, cur) && Claims.mayChange(player, cur)) {
                ideal.add(cur);
            } else if (d2Player >= 33.0 && d2Player < 64.0 && isStandableCaveSpot(level, cur) && Claims.mayChange(player, cur)) {
                near.add(cur);
            }
            if (cur.distSqr(orePos) > 256.0) {
                continue;
            }
            for (Direction dir : Direction.values()) {
                BlockPos nb = cur.relative(dir);
                if (visited.contains(nb) || level.isOutsideBuildHeight(nb.getY()) || !level.isLoaded(nb)) {
                    continue;
                }
                if (Math.abs(nb.getY() - playerPos.getY()) > 6) {
                    continue;
                }
                if (level.getBlockState(nb).getCollisionShape(level, nb).isEmpty() && level.getFluidState(nb).isEmpty()) {
                    visited.add(nb);
                    queue.add(nb);
                }
            }
        }
        if (!ideal.isEmpty()) {
            return ideal.get(rnd.nextInt(ideal.size()));
        }
        if (!near.isEmpty()) {
            return near.get(rnd.nextInt(near.size()));
        }
        return null;
    }

    private static boolean isStandableCaveSpot(ServerLevel level, BlockPos pos) {
        BlockPos below = pos.below();
        if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
            return false;
        }
        if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
            return false;
        }
        if (!level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) {
            return false;
        }
        return level.getFluidState(pos).isEmpty() && level.getFluidState(pos.above()).isEmpty();
    }

    @Nullable
    private static Mob spawnTierNoiseMob(ServerLevel level, BlockPos pos, RpgOreTier tier,
                                         BlockPos orePos, ServerPlayer target, RandomSource rnd) {
        boolean zombie = rnd.nextFloat() < 0.60f;
        Monster mob;
        if (zombie) {
            CrystalZombieEntity z = ModEntities.CRYSTAL_ZOMBIE.create(level);
            if (z == null) return null;
            z.setOreTier(tier);
            z.setNoiseSpawned(true);
            z.setBaby(false);
            mob = z;
        } else {
            CrystalSkeletonEntity s = ModEntities.CRYSTAL_SKELETON.create(level);
            if (s == null) return null;
            s.setOreTier(tier);
            s.setNoiseSpawned(true);
            s.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            mob = s;
        }
        mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, rnd.nextFloat() * 360f, 0f);
        if (!level.addFreshEntity(mob)) {
            return null;
        }
        // Alerted by the echoing pickaxe clang: march immediately toward the ore vein & lock onto the noisy miner!
        mob.setTarget(target);
        mob.getNavigation().moveTo(orePos.getX() + 0.5, orePos.getY(), orePos.getZ() + 0.5, 1.15);

        int rgb = RpgCrystalBlock.tierColorRgb(tier);
        Vector3f col = new Vector3f(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f);
        level.sendParticles(new DustParticleOptions(col, 1.1f),
            pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 14, 0.35, 0.55, 0.35, 0.04);
        level.playSound(null, pos, zombie ? SoundEvents.ZOMBIE_AMBIENT : SoundEvents.SKELETON_AMBIENT,
            SoundSource.HOSTILE, 0.95f, 0.85f);
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 0.8f, 0.75f);
        return mob;
    }
}
