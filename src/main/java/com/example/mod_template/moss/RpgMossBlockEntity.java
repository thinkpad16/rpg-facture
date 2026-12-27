package com.example.mod_template.moss;

import com.example.mod_template.compat.Claims;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.moss.MossMinigameLogic.CutOutcome;
import com.example.mod_template.moss.MossMinigameLogic.MossDropResult;
import com.example.mod_template.ore.OreFaceBasis;
import com.example.mod_template.ore.VeinCluster;
import com.example.mod_template.ore.VeinCluster.SurfaceNode;
import com.example.mod_template.registry.ModBlockEntities;
import com.example.mod_template.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Block entity managing seamlessly connected 3D moss clusters, their diegetic harvesting minigame,
 * synchronized client/server animations, idle reset, and creative regenerating regrowth cooldowns.
 * Purely visual & audio feedback — zero chat or actionbar messages!
 */
public class RpgMossBlockEntity extends BlockEntity {

    private static final ThreadLocal<Boolean> INTERNAL_HARVESTING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public static final class MossState {
        public boolean active;
        public int cutsLanded;
        public int perfectCuts;
        public int misses;
        public int combo;
        public int idleTicks;
        public int hitCooldownTicks;
        public int flashTicks;
        public int missFlashTicks;
        public int respawnTicks;
        public int respawnDuration;
        public long firstCutTick;

        public boolean isOnCooldown() {
            return respawnTicks > 0;
        }

        public float regrowthProgress() {
            if (respawnTicks <= 0 || respawnDuration <= 0) {
                return 1.0f;
            }
            return Math.max(0.0f, Math.min(1.0f, 1.0f - (float) respawnTicks / (float) respawnDuration));
        }

        public void resetToResting() {
            active = false;
            cutsLanded = 0;
            perfectCuts = 0;
            misses = 0;
            combo = 0;
            idleTicks = 0;
            flashTicks = 0;
            firstCutTick = 0L;
            missFlashTicks = 0;
        }

        public CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putBoolean("Active", active);
            t.putInt("Cuts", cutsLanded);
            t.putInt("Perfect", perfectCuts);
            t.putInt("Misses", misses);
            t.putInt("Combo", combo);
            t.putInt("Idle", idleTicks);
            t.putInt("Flash", flashTicks);
            t.putInt("MissFlash", missFlashTicks);
            t.putInt("Respawn", respawnTicks);
            t.putInt("RespawnDur", respawnDuration);
            return t;
        }

        public void load(CompoundTag t) {
            active = t.getBoolean("Active");
            cutsLanded = t.getInt("Cuts");
            perfectCuts = t.getInt("Perfect");
            misses = t.getInt("Misses");
            combo = t.getInt("Combo");
            idleTicks = t.getInt("Idle");
            flashTicks = t.getInt("Flash");
            missFlashTicks = t.getInt("MissFlash");
            respawnTicks = t.getInt("Respawn");
            respawnDuration = t.getInt("RespawnDur");
        }
    }

    private final Map<Direction, MossState> states = new EnumMap<>(Direction.class);
    private final Map<Direction, MossCluster> cachedClusters = new EnumMap<>(Direction.class);
    private long clusterCacheGameTime = Long.MIN_VALUE;
    private boolean disruptedWhileActive;

    public RpgMossBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RPG_MOSS, pos, state);
    }

    public static boolean isInternalHarvesting() {
        return Boolean.TRUE.equals(INTERNAL_HARVESTING.get());
    }

    public boolean wasDisruptedWhileActive() {
        return disruptedWhileActive;
    }

    public RpgMossTier getTier() {
        if (getBlockState().getBlock() instanceof RpgMossBlock moss) {
            return moss.getTier();
        }
        return RpgMossTier.SYLVAN;
    }

    public boolean isRegenerating() {
        return getBlockState().getBlock() instanceof RpgMossBlock moss && moss.isRegenerating();
    }

    public List<Direction> getActiveFaces() {
        if (getBlockState().getBlock() instanceof RpgMossBlock moss) {
            return moss.activeFaces(getBlockState());
        }
        return List.of();
    }

    public void invalidateClusterCache() {
        cachedClusters.clear();
        clusterCacheGameTime = Long.MIN_VALUE;
    }

    public MossCluster getClusterForFace(Direction facing) {
        if (level == null) {
            SurfaceNode self = new SurfaceNode(worldPosition.immutable(), facing);
            return new MossCluster(self, getTier(), isRegenerating(), List.of(self));
        }
        long now = level.getGameTime();
        if (now != clusterCacheGameTime) {
            cachedClusters.clear();
            clusterCacheGameTime = now;
        }
        return cachedClusters.computeIfAbsent(facing,
            f -> MossCluster.discover(level, new SurfaceNode(worldPosition, f), getTier(), isRegenerating()));
    }

    public boolean isControllerForFace(Direction facing) {
        MossCluster cluster = getClusterForFace(facing);
        return cluster.controllerPos().equals(worldPosition) && cluster.controllerFacing() == facing;
    }

    public boolean controlsAnyMultiFaceCluster() {
        for (Direction f : getActiveFaces()) {
            if (isControllerForFace(f) && getClusterForFace(f).isMultiFace()) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    public MossState getStateIfPresent(Direction facing) {
        return states.get(facing);
    }

    private MossState getOrCreateState(Direction facing) {
        return states.computeIfAbsent(facing, f -> new MossState());
    }

    public float interpolatedAnimTicks(float partialTick) {
        if (level != null) {
            long phaseOffset = Math.floorMod(worldPosition.asLong(), 256);
            return ((level.getGameTime() + phaseOffset) & 0xFFFFFL) + partialTick;
        }
        return partialTick;
    }

    public float currentServerAnimTicks() {
        if (level != null) {
            long phaseOffset = Math.floorMod(worldPosition.asLong(), 256);
            return (float) ((level.getGameTime() + phaseOffset) & 0xFFFFFL);
        }
        return 0.0f;
    }

    public boolean isNightOrRain() {
        return level != null && (level.isNight() || level.isRaining());
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, RpgMossBlockEntity be) {
        for (MossState ms : be.states.values()) {
            if (ms.flashTicks > 0) ms.flashTicks--;
            if (ms.missFlashTicks > 0) ms.missFlashTicks--;
            if (ms.respawnTicks > 0) ms.respawnTicks--;
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, RpgMossBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        RpgMossTier tier = be.getTier();
        boolean changed = false;

        for (Direction face : be.getActiveFaces()) {
            if (!be.isControllerForFace(face)) {
                continue;
            }
            MossState ms = be.states.get(face);
            if (ms == null) {
                continue;
            }
            if (ms.hitCooldownTicks > 0) ms.hitCooldownTicks--;
            if (ms.flashTicks > 0) {
                ms.flashTicks--;
                changed = true;
            }
            if (ms.missFlashTicks > 0) {
                ms.missFlashTicks--;
                changed = true;
            }

            // 1. Creative regenerating moss cooldown -> restore DEPLETED=false across whole cluster
            if (be.isRegenerating() && ms.respawnTicks > 0) {
                ms.respawnTicks -= 1 + com.example.mod_template.gather.Gathering.groveBonus(level, pos);
                if (ms.respawnTicks <= 0) {
                    ms.respawnDuration = 0;
                    MossCluster cluster = be.getClusterForFace(face);
                    be.setClusterDepleted(serverLevel, cluster, false);
                    Vec3 center = OreFaceBasis.of(face).toWorld(pos, 8.0, 8.0, 0.25);
                    DustParticleOptions dust = new DustParticleOptions(
                        new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()), 0.95f);
                    serverLevel.sendParticles(dust, center.x, center.y, center.z, 12, 0.35, 0.25, 0.35, 0.02);
                    serverLevel.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.50f, 1.40f);
                    changed = true;
                }
                continue;
            }

            // 2. Idle return-to-rest when player walks away
            if (ms.active) {
                boolean playerNear = serverLevel.getNearestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 11.0, false) != null;
                ms.idleTicks += playerNear ? 1 : 2;
                if (ms.idleTicks >= tier.idleTimeoutTicks()) {
                    ms.resetToResting();
                    changed = true;
                }
            }
        }

        if (changed) {
            be.setChanged();
            be.syncToClients();
        }
    }

    /** Routes a click on any face of a connected moss carpet to that carpet's canonical controller. */
    public void handleHarvestClick(ServerPlayer player, Direction clickedFace, double hitX, double hitY, double hitZ) {
        if (!com.example.mod_template.gather.Gathering.begin(player, com.example.mod_template.gather.GatherKind.MOSS, getTier().ordinal(), worldPosition)) {
            return;
        }
        try {
            handleHarvestClick0(player, clickedFace, hitX, hitY, hitZ);
        } finally {
            com.example.mod_template.gather.Gathering.end();
        }
    }

    private void handleHarvestClick0(ServerPlayer player, Direction clickedFace, double hitX, double hitY, double hitZ) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        RpgMossBlock mossBlock = (getBlockState().getBlock() instanceof RpgMossBlock m) ? m : null;
        if (mossBlock == null || !mossBlock.hasFace(getBlockState(), clickedFace)) {
            return;
        }
        MossCluster cluster = getClusterForFace(clickedFace);
        if (!Claims.orTell(player, Claims.mayChange(player, cluster.nodes().stream().map(n -> n.pos()).toList()))) {
            return;
        }
        if (!cluster.controllerPos().equals(worldPosition) || cluster.controllerFacing() != clickedFace) {
            if (serverLevel.getBlockEntity(cluster.controllerPos()) instanceof RpgMossBlockEntity ctrlBe) {
                ctrlBe.handleControllerClick(player, cluster, new Vec3(hitX, hitY, hitZ));
            }
            return;
        }
        handleControllerClick(player, cluster, new Vec3(hitX, hitY, hitZ));
    }

    private void handleControllerClick(ServerPlayer player, MossCluster cluster, Vec3 hitWorld) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        Direction ctrlFace = cluster.controllerFacing();
        MossState ms = getOrCreateState(ctrlFace);
        if (ms.hitCooldownTicks > 0 || ms.isOnCooldown()) {
            return;
        }
        if (isRegenerating() && getBlockState().getValue(RpgMossBlock.DEPLETED)) {
            return;
        }
        if (player.getEyePosition().distanceToSqr(hitWorld) > 64.0) {
            return;
        }

        RpgMossTier tier = getTier();
        long seed = cluster.clusterSeed();
        boolean nightOrRain = isNightOrRain();
        float nowTicks = currentServerAnimTicks();

        CutOutcome outcome = MossMinigameLogic.evaluateCutCompensated(cluster, ms.cutsLanded, seed, nowTicks, nightOrRain, hitWorld);

        if (outcome == CutOutcome.PERFECT || outcome == CutOutcome.GOOD) {
            boolean perfect = (outcome == CutOutcome.PERFECT);
            ms.active = true;
            if (ms.firstCutTick == 0L) {
                ms.firstCutTick = serverLevel.getGameTime();
            }
            ms.idleTicks = 0;
            ms.hitCooldownTicks = 5;
            ms.flashTicks = 7;
            ms.cutsLanded++;
            ms.combo++;
            com.example.mod_template.gather.GameWords.hit(player, perfect, ms.cutsLanded, cluster.totalCutsRequired());
            if (perfect) {
                ms.perfectCuts++;
            }

            spawnCutParticles(serverLevel, hitWorld, tier, perfect);
            float pitch = Math.min(1.9f, 0.94f + ms.combo * 0.09f + (perfect ? 0.14f : 0.0f));
            serverLevel.playSound(null, BlockPos.containing(hitWorld), tier.cutSound(), SoundSource.BLOCKS, 0.72f, pitch);
            if (perfect) {
                serverLevel.playSound(null, BlockPos.containing(hitWorld), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.65f, pitch + 0.16f);
            }

            int totalCuts = cluster.totalCutsRequired();
            if (ms.cutsLanded >= totalCuts) {
                com.example.mod_template.gather.Gathering.harvested(player, com.example.mod_template.profession.ProfessionXp.gathering(tier.ordinal(), cluster.nodes().size(), ms.misses));
                completeHarvest(serverLevel, player, cluster, ms, totalCuts, nightOrRain, hitWorld);
                return;
            }

            setChanged();
            syncToClients();
        } else {
            ms.active = true;
            ms.idleTicks = 0;
            ms.hitCooldownTicks = 7;
            ms.missFlashTicks = 10;
            ms.combo = 0;
            com.example.mod_template.gather.GameWords.say(player, "miss", ms.cutsLanded, cluster.totalCutsRequired());
            if (!com.example.mod_template.gather.Gathering.forgive()) {
                ms.misses++;
            }
            serverLevel.sendParticles(ParticleTypes.SMOKE, hitWorld.x, hitWorld.y, hitWorld.z, 7, 0.08, 0.08, 0.08, 0.02);
            if (outcome == CutOutcome.THORN_OR_BLIGHT) {
                serverLevel.sendParticles(
                    new DustParticleOptions(new Vector3f(0.92f, 0.18f, 0.20f), 1.0f),
                    hitWorld.x, hitWorld.y, hitWorld.z, 10, 0.10, 0.10, 0.10, 0.03
                );
                serverLevel.playSound(null, BlockPos.containing(hitWorld), SoundEvents.SWEET_BERRY_BUSH_BREAK, SoundSource.BLOCKS, 0.80f, 0.68f);
            } else {
                serverLevel.playSound(null, BlockPos.containing(hitWorld), SoundEvents.MOSS_BREAK, SoundSource.BLOCKS, 0.65f, 0.72f);
            }

            setChanged();
            syncToClients();
        }
    }

    private void completeHarvest(
        ServerLevel serverLevel,
        ServerPlayer player,
        MossCluster cluster,
        MossState ms,
        int totalCuts,
        boolean nightOrRain,
        Vec3 lastHitWorld
    ) {
        RpgMossTier tier = getTier();
        long elapsed = ms.firstCutTick > 0L ? Math.max(1L, serverLevel.getGameTime() - ms.firstCutTick) : 0L;
        double pristineRoll = serverLevel.random.nextDouble();
        MossDropResult drops = MossMinigameLogic.computeDrops(
            tier,
            cluster.size(),
            totalCuts,
            ms.perfectCuts,
            ms.misses,
            nightOrRain,
            serverLevel.random.nextFloat(),
            elapsed,
            pristineRoll
        );
        double rhythm = elapsed > 0
            ? com.example.mod_template.gather.GatherBalance.mossRhythmScore(tier.ordinal(), totalCuts, elapsed)
            : (ms.misses == 0 ? 1.0 : Math.max(0.4, 1.0 - ms.misses * 0.2));
        com.example.mod_template.gather.GatherBalance.sendSummary(player,
            com.example.mod_template.gather.GatherBalance.resolveFromCuts(
                tier.ordinal(), totalCuts, ms.perfectCuts, ms.misses, rhythm, pristineRoll));

        DustParticleOptions dust = new DustParticleOptions(
            new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()), 1.1f);
        BlockParticleOption blockPart = new BlockParticleOption(ParticleTypes.BLOCK, getBlockState());
        for (SurfaceNode node : cluster.nodes()) {
            Vec3 p = OreFaceBasis.of(node.facing()).toWorld(node.pos(), 8.0, 8.0, 0.18);
            serverLevel.sendParticles(dust, p.x, p.y, p.z, 4, 0.22, 0.16, 0.22, 0.03);
            serverLevel.sendParticles(blockPart, p.x, p.y, p.z, 3, 0.18, 0.12, 0.18, 0.05);
        }
        if (drops.quality() == HerbQuality.PRISTINE) {
            serverLevel.sendParticles(ParticleTypes.END_ROD, lastHitWorld.x, lastHitWorld.y + 0.15, lastHitWorld.z, 10, 0.24, 0.24, 0.24, 0.04);
        }

        Item clumpItem = ModItems.mossClumpFor(tier);
        if (drops.clumpCount() > 0 && clumpItem != null) {
            ItemStack stack = new ItemStack(clumpItem, drops.clumpCount());
            HerbQuality.writeToStack(stack, drops.quality());
            spawnDrop(serverLevel, lastHitWorld, stack);
        }
        Item essenceItem = ModItems.mossEssenceFor(tier);
        if (drops.essenceCount() > 0 && essenceItem != null) {
            spawnDrop(serverLevel, lastHitWorld.add(0.0, 0.10, 0.0), new ItemStack(essenceItem, drops.essenceCount()));
        }
        if (drops.xp() > 0) {
            ExperienceOrb.award(serverLevel, lastHitWorld, drops.xp());
        }

        serverLevel.playSound(null, BlockPos.containing(lastHitWorld), tier.completeSound(), SoundSource.BLOCKS, 0.95f, 1.05f);
        if (drops.quality() == HerbQuality.PRISTINE) {
            serverLevel.playSound(null, BlockPos.containing(lastHitWorld), SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.45f, 1.55f);
        }

        if (isRegenerating()) {
            ms.resetToResting();
            ms.respawnDuration = com.example.mod_template.gather.Gathering.regrow(tier.regenCooldownTicks());
            ms.respawnTicks = ms.respawnDuration;
            setClusterDepleted(serverLevel, cluster, true);
            setChanged();
            syncToClients();
        } else {
            removeClusterFaces(serverLevel, cluster);
        }
    }

    private void setClusterDepleted(ServerLevel serverLevel, MossCluster cluster, boolean depleted) {
        INTERNAL_HARVESTING.set(Boolean.TRUE);
        try {
            Set<BlockPos> touched = new HashSet<>();
            for (SurfaceNode node : cluster.nodes()) {
                touched.add(node.pos());
            }
            for (BlockPos p : touched) {
                BlockState st = serverLevel.getBlockState(p);
                if (st.getBlock() instanceof RpgMossBlock moss && moss.getTier() == getTier() && moss.isRegenerating()) {
                    if (st.getValue(RpgMossBlock.DEPLETED) != depleted) {
                        serverLevel.setBlock(p, st.setValue(RpgMossBlock.DEPLETED, depleted), Block.UPDATE_ALL);
                    }
                }
            }
        } finally {
            INTERNAL_HARVESTING.set(Boolean.FALSE);
        }
    }

    private void removeClusterFaces(ServerLevel serverLevel, MossCluster cluster) {
        INTERNAL_HARVESTING.set(Boolean.TRUE);
        try {
            Map<BlockPos, Set<Direction>> toStrip = new HashMap<>();
            for (SurfaceNode node : cluster.nodes()) {
                toStrip.computeIfAbsent(node.pos(), k -> new HashSet<>()).add(node.facing());
            }
            for (Map.Entry<BlockPos, Set<Direction>> entry : toStrip.entrySet()) {
                BlockPos p = entry.getKey();
                BlockState st = serverLevel.getBlockState(p);
                if (!(st.getBlock() instanceof RpgMossBlock moss)) {
                    continue;
                }
                BlockState updated = st;
                for (Direction f : entry.getValue()) {
                    updated = updated.setValue(RpgMossBlock.faceProp(f), false);
                }
                if (moss.activeFaces(updated).isEmpty()) {
                    serverLevel.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                } else {
                    serverLevel.setBlock(p, updated, Block.UPDATE_ALL);
                }
            }
        } finally {
            INTERNAL_HARVESTING.set(Boolean.FALSE);
        }
    }

    /** Handles breaking a moss block mid-minigame: resets neighboring cluster progress cleanly. */
    public static void handleClusterDisruption(
        ServerLevel level,
        BlockPos brokenPos,
        List<Direction> removedFaces,
        RpgMossTier tier,
        boolean regenerating
    ) {
        if (level.getBlockEntity(brokenPos) instanceof RpgMossBlockEntity brokenBe) {
            for (Direction f : removedFaces) {
                MossState ms = brokenBe.states.get(f);
                if (ms != null && ms.active) {
                    brokenBe.disruptedWhileActive = true;
                }
            }
        }
        Set<SurfaceNode> visitedCtrls = new HashSet<>();
        for (Direction f : removedFaces) {
            SurfaceNode removedNode = new SurfaceNode(brokenPos, f);
            OreFaceBasis basis = OreFaceBasis.of(f);
            for (Direction edge : new Direction[] { basis.dirPosU(), basis.dirNegU(), basis.dirPosV(), basis.dirNegV() }) {
                for (SurfaceNode cand : VeinCluster.candidateNeighborsAcrossEdge(removedNode, edge)) {
                    if (MossCluster.hasMossFace(level, cand.pos(), tier, regenerating, cand.facing())) {
                        MossCluster rem = MossCluster.discover(level, cand, tier, regenerating);
                        if (visitedCtrls.add(rem.controller())
                            && level.getBlockEntity(rem.controllerPos()) instanceof RpgMossBlockEntity ctrlBe) {
                            MossState ms = ctrlBe.states.get(rem.controllerFacing());
                            if (ms != null && ms.active) {
                                ms.resetToResting();
                                ctrlBe.setChanged();
                                ctrlBe.syncToClients();
                            }
                        }
                    }
                }
            }
        }
    }

    private static void spawnCutParticles(ServerLevel level, Vec3 at, RpgMossTier tier, boolean perfect) {
        DustParticleOptions dust = new DustParticleOptions(
            new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()),
            perfect ? 1.02f : 0.78f
        );
        level.sendParticles(dust, at.x, at.y, at.z, perfect ? 11 : 6, 0.08, 0.08, 0.08, 0.03);
        if (perfect) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x, at.y, at.z, 3, 0.08, 0.08, 0.08, 0.02);
        }
    }

    private static void spawnDrop(ServerLevel level, Vec3 pos, ItemStack stack) {
        ItemEntity entity = new ItemEntity(level, pos.x, pos.y, pos.z, stack);
        entity.setDeltaMovement(
            (level.random.nextDouble() - 0.5) * 0.12,
            0.16 + level.random.nextDouble() * 0.06,
            (level.random.nextDouble() - 0.5) * 0.12
        );
        entity.setDefaultPickUpDelay();
        level.addFreshEntity(entity);
    }

    private void syncToClients() {
        if (level != null && !level.isClientSide) {
            BlockState st = getBlockState();
            level.sendBlockUpdated(worldPosition, st, st, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        CompoundTag facesTag = new CompoundTag();
        for (Map.Entry<Direction, MossState> e : states.entrySet()) {
            facesTag.put(e.getKey().getName(), e.getValue().save());
        }
        tag.put("Faces", facesTag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        states.clear();
        if (tag.contains("Faces")) {
            CompoundTag facesTag = tag.getCompound("Faces");
            for (Direction dir : Direction.values()) {
                if (facesTag.contains(dir.getName())) {
                    MossState ms = new MossState();
                    ms.load(facesTag.getCompound(dir.getName()));
                    states.put(dir, ms);
                }
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
