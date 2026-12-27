package com.example.mod_template.ore;

import com.example.mod_template.compat.Claims;
import com.example.mod_template.mining.VeinMobBudget;
import com.example.mod_template.config.OreGlobalSettings;
import com.example.mod_template.config.OreSettingsManager;
import com.example.mod_template.config.OreTierSettings;
import com.example.mod_template.ore.FissureLayout.SparkSample;
import com.example.mod_template.ore.VeinCluster.SurfaceNode;
import com.example.mod_template.registry.ModBlockEntities;
import com.example.mod_template.registry.ModItems;
import org.jetbrains.annotations.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Holds 3D multi-face fracture-minigame state per controlled {@link SurfaceNode}.
 * <p>
 * Features:
 * <ul>
 *   <li>Silky-smooth ease-out surges & continuous ping-pong gliding (zero teleports or client sync stutter).</li>
 *   <li>Immediate vein shattering on the final strike without jumping back to block 0.</li>
 *   <li>Tier-scaled difficulty (speed, combo ramp, rhythmic speed waves, precision hit windows, bounce penalties).</li>
 *   <li>Strict max 8 total resources per vein scaled by accuracy and PERFECT strike mastery.</li>
 *   <li>Safe, anti-exploit handling when any block in the vein is broken mid-minigame.</li>
 * </ul>
 */
public class RpgOreBlockEntity extends BlockEntity {

    public static final int MAX_VEIN_TOTAL_DROPS = 8;

    private static final int CLUSTER_RECHECK_INTERVAL = 20;
    private static final int PERIODIC_SYNC_INTERVAL = 20;

    /** Suppresses disruption hooks while {@link #completeAndShatter} intentionally removes fractured faces. */
    private static final ThreadLocal<Boolean> INTERNAL_SHATTERING = ThreadLocal.withInitial(() -> false);

    public static boolean isInternalShattering() {
        return INTERNAL_SHATTERING.get();
    }

    /** Outcome of performance-scaled vein drop calculation (strictly capped at {@link #MAX_VEIN_TOTAL_DROPS}). */
    public record DropCalculation(int rawCount, int coreCount, int performancePercent, boolean flawless) {
        public int totalDrops() {
            return rawCount + coreCount;
        }
    }

    /** Live fracture state owned by the canonical controller face of a connected 3D vein. */
    public static final class VeinState {
        public boolean active;
        public int currentBranch;
        public float cursorPos;
        public float prevCursorPos;
        public float surgeTargetPos;
        public boolean surging;
        public int direction = 1; // +1 forward, -1 backward (smooth ping-pong)
        public int activeTicks;
        public int tipBounces;
        public int branchStrikesLanded;
        public int totalStrikesLanded;
        public int combo;
        public int perfectHits;
        public int misses;
        final VeinMobBudget echoBudget = new VeinMobBudget();
        public int idleTicks;
        public int strikeCooldownTicks;
        public int flashTicks;
        public int missFlashTicks;
        public int respawnTicks;
        public int respawnDuration;
        // Rare ★★★★ Seal of Legend crystal finale right on the ore face
        public boolean legendPending;
        public int legendStrikesDone;
        public int legendStrikesTotal;
        public int legendMisses;
        @Nullable
        public java.util.UUID legendOwner;

        public float interpolatedCursor(float partialTick) {
            return prevCursorPos + (cursorPos - prevCursorPos) * partialTick;
        }

        public boolean isOnCooldown() {
            return respawnTicks > 0;
        }

        public float rechargeProgress() {
            if (respawnDuration <= 0 || respawnTicks <= 0) {
                return 1.0f;
            }
            return Math.max(0.0f, Math.min(1.0f, 1.0f - (float) respawnTicks / (float) respawnDuration));
        }

        void resetActiveProgressPreserveMisses() {
            active = false;
            currentBranch = 0;
            cursorPos = 0.0f;
            prevCursorPos = 0.0f;
            surgeTargetPos = 0.0f;
            surging = false;
            direction = 1;
            activeTicks = 0;
            tipBounces = 0;
            branchStrikesLanded = 0;
            totalStrikesLanded = 0;
            combo = 0;
            perfectHits = 0;
            idleTicks = 0;
            legendPending = false;
            legendStrikesDone = 0;
            legendStrikesTotal = 0;
            legendMisses = 0;
            legendOwner = null;
        }

        void saveTo(CompoundTag tag) {
            tag.putBoolean("Active", active);
            tag.putInt("Branch", currentBranch);
            tag.putFloat("Cursor", cursorPos);
            tag.putFloat("SurgeTarget", surgeTargetPos);
            tag.putBoolean("Surging", surging);
            tag.putInt("Dir", direction);
            tag.putInt("ActiveTicks", activeTicks);
            tag.putInt("TipBounces", tipBounces);
            tag.putInt("BranchStrikes", branchStrikesLanded);
            tag.putInt("TotalStrikes", totalStrikesLanded);
            tag.putInt("Combo", combo);
            tag.putInt("PerfectHits", perfectHits);
            tag.putInt("Misses", misses);
            echoBudget.save(tag);
            tag.putInt("IdleTicks", idleTicks);
            tag.putInt("FlashTicks", flashTicks);
            tag.putInt("MissFlashTicks", missFlashTicks);
            tag.putInt("RespawnTicks", respawnTicks);
            tag.putInt("RespawnDuration", respawnDuration);
            tag.putBoolean("LegendPending", legendPending);
            tag.putInt("LegendDone", legendStrikesDone);
            tag.putInt("LegendTotal", legendStrikesTotal);
            tag.putInt("LegendMisses", legendMisses);
            if (legendOwner != null) {
                tag.putUUID("LegendOwner", legendOwner);
            }
        }

        void loadFrom(CompoundTag tag) {
            active = tag.getBoolean("Active");
            currentBranch = tag.getInt("Branch");
            cursorPos = tag.getFloat("Cursor");
            prevCursorPos = cursorPos;
            surgeTargetPos = tag.getFloat("SurgeTarget");
            surging = tag.getBoolean("Surging");
            direction = tag.contains("Dir") ? (tag.getInt("Dir") < 0 ? -1 : 1) : 1;
            activeTicks = tag.getInt("ActiveTicks");
            tipBounces = tag.getInt("TipBounces");
            branchStrikesLanded = tag.getInt("BranchStrikes");
            totalStrikesLanded = tag.getInt("TotalStrikes");
            combo = tag.getInt("Combo");
            perfectHits = tag.getInt("PerfectHits");
            misses = tag.getInt("Misses");
            echoBudget.load(tag);
            idleTicks = tag.getInt("IdleTicks");
            flashTicks = tag.getInt("FlashTicks");
            missFlashTicks = tag.getInt("MissFlashTicks");
            respawnTicks = tag.getInt("RespawnTicks");
            respawnDuration = tag.getInt("RespawnDuration");
            legendPending = tag.getBoolean("LegendPending");
            legendStrikesDone = tag.getInt("LegendDone");
            legendStrikesTotal = tag.getInt("LegendTotal");
            legendMisses = tag.getInt("LegendMisses");
            legendOwner = tag.hasUUID("LegendOwner") ? tag.getUUID("LegendOwner") : null;
        }
    }

    private final EnumMap<Direction, VeinState> states = new EnumMap<>(Direction.class);
    private final EnumMap<Direction, VeinCluster> cachedClusters = new EnumMap<>(Direction.class);
    private final EnumMap<Direction, FissureLayout> cachedLayouts = new EnumMap<>(Direction.class);

    private int ticksSinceClusterCheck = CLUSTER_RECHECK_INTERVAL;
    private int clientAnimTicks;
    private boolean disruptedWhileActive;
    private boolean supportVerifiedOnLoad;
    private int lastConfigRevision = OreSettingsManager.revision();

    public RpgOreBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RPG_ORE, pos, state);
    }

    public boolean wasDisruptedWhileActive() {
        return disruptedWhileActive;
    }

    public RpgOreTier getTier() {
        Block block = getBlockState().getBlock();
        if (block instanceof RpgOreBlock oreBlock) {
            return oreBlock.getTier();
        }
        return RpgOreTier.SUNBRASS;
    }

    public boolean isRegenerating() {
        Block block = getBlockState().getBlock();
        return block instanceof RpgOreBlock oreBlock && oreBlock.isRegenerating();
    }

    public boolean isSingleNode() {
        return getBlockState().getBlock() instanceof RpgOreBlock ob && ob.isSingleNode();
    }

    public double getFissurePlaneHeight() {
        return getBlockState().getBlock() instanceof RpgOreBlock ob
            ? ob.fissurePlaneHeight()
            : OreFaceBasis.FISSURE_PLANE_HEIGHT;
    }

    public List<Direction> getActiveFaces() {
        BlockState state = getBlockState();
        if (state.getBlock() instanceof RpgOreBlock oreBlock) {
            return oreBlock.activeFaces(state);
        }
        return List.of();
    }

    public int getClientAnimTicks() {
        return clientAnimTicks;
    }

    public void invalidateClusterCache() {
        cachedClusters.clear();
        cachedLayouts.clear();
        ticksSinceClusterCheck = CLUSTER_RECHECK_INTERVAL;
    }

    public VeinCluster getClusterForFace(Direction facing) {
        VeinCluster cached = cachedClusters.get(facing);
        if (cached == null && level != null) {
            cached = VeinCluster.discover(level, new SurfaceNode(worldPosition, facing), getTier(), isRegenerating());
            cachedClusters.put(facing, cached);
            FissureLayout layout = FissureLayout.forSurfaceCluster(cached.controller(), cached.nodes(), getTier());
            cachedLayouts.put(facing, layout);
            VeinState vs = states.get(facing);
            if (vs != null) {
                clampCursors(vs, layout);
            }
        }
        return cached;
    }

    public FissureLayout getLayoutForFace(Direction facing) {
        getClusterForFace(facing);
        FissureLayout layout = cachedLayouts.get(facing);
        if (layout == null) {
            layout = FissureLayout.forSingleFace(worldPosition, facing, getTier());
            cachedLayouts.put(facing, layout);
        }
        return layout;
    }

    public boolean isControllerForFace(Direction facing) {
        VeinCluster cluster = getClusterForFace(facing);
        if (cluster == null) {
            return true;
        }
        SurfaceNode ctrl = cluster.controller();
        return ctrl.pos().equals(worldPosition) && ctrl.facing() == facing;
    }

    public boolean controlsAnyMultiFaceVein() {
        for (Direction face : getActiveFaces()) {
            VeinCluster cluster = getClusterForFace(face);
            if (cluster != null && cluster.isMultiFace()
                && cluster.controller().pos().equals(worldPosition)
                && cluster.controller().facing() == face) {
                return true;
            }
        }
        return false;
    }

    public VeinState getOrCreateState(Direction controllerFacing) {
        return states.computeIfAbsent(controllerFacing, d -> new VeinState());
    }

    public VeinState getStateIfPresent(Direction controllerFacing) {
        return states.get(controllerFacing);
    }

    public SparkSample getSparkForControllerFace(Direction controllerFacing, float partialTick) {
        FissureLayout layout = getLayoutForFace(controllerFacing);
        VeinState vs = states.get(controllerFacing);
        int branchIdx = vs != null ? vs.currentBranch : 0;
        float cursor = vs != null ? vs.interpolatedCursor(partialTick) : 0.0f;
        return layout.branch(branchIdx).sampleSpark(cursor);
    }

    private static void clampCursors(VeinState vs, FissureLayout layout) {
        if (vs.currentBranch >= layout.branchCount()) {
            vs.currentBranch = Math.max(0, layout.branchCount() - 1);
        }
        int maxIdx = Math.max(0, layout.branch(vs.currentBranch).length() - 1);
        vs.cursorPos = Math.max(0.0f, Math.min(maxIdx, vs.cursorPos));
        vs.prevCursorPos = Math.max(0.0f, Math.min(maxIdx, vs.prevCursorPos));
        vs.surgeTargetPos = Math.max(0.0f, Math.min(maxIdx, vs.surgeTargetPos));
    }

    /**
     * Deterministic smooth cursor advancement shared identically by server and client:
     * ease-out surges after strikes + continuous ping-pong gliding (never teleports back to 0).
     *
     * @return {@code true} if the gliding spark just bounced off the far tip ({@code maxIndex}).
     */
    private static boolean stepCursor(VeinState vs, RpgOreTier tier, FissureLayout.Branch branch) {
        int maxIndex = Math.max(0, branch.length() - 1);
        if (maxIndex <= 0) {
            vs.cursorPos = 0.0f;
            vs.surging = false;
            return false;
        }

        vs.activeTicks++;
        float baseGlide = tier.effectiveGlideSpeed(vs.totalStrikesLanded, vs.activeTicks) * (vs.legendPending ? 1.18f : 1.0f);

        if (vs.surging) {
            float remaining = vs.surgeTargetPos - vs.cursorPos;
            if (Math.abs(remaining) <= 0.10f) {
                vs.cursorPos = vs.surgeTargetPos;
                vs.surging = false;
                if (vs.cursorPos >= maxIndex - 0.1f) {
                    vs.direction = -1;
                } else if (vs.cursorPos <= 0.1f) {
                    vs.direction = 1;
                }
            } else {
                // Calm, smooth ease-out surge (never artificially sped up; big veins simply have more checkpoints!)
                float step = Math.max(Math.max(0.16f, baseGlide), Math.min(0.75f, Math.abs(remaining) * 0.26f));
                vs.cursorPos += Math.signum(remaining) * Math.min(Math.abs(remaining), step);
            }
            vs.cursorPos = Math.max(0.0f, Math.min(maxIndex, vs.cursorPos));
            return false;
        }

        if (baseGlide > 0.0f) {
            int dir = vs.direction >= 0 ? 1 : -1;
            float next = vs.cursorPos + dir * baseGlide;
            if (next >= maxIndex) {
                vs.cursorPos = maxIndex;
                vs.direction = -1;
                return true;
            }
            if (next <= 0.0f) {
                vs.cursorPos = 0.0f;
                vs.direction = 1;
                return false;
            }
            vs.cursorPos = next;
        }
        return false;
    }

    /**
     * Self-healing runtime guard: cleans up any floating ore face whose support stone was carved away
     * during worldgen without neighbor updates (e.g. cross-chunk structures or existing worlds), as well
     * as any ore block occupying a fluid tile, cleanly with 0 drops.
     */
    private static boolean pruneUnsupportedOrSubmerged(Level level, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof RpgOreBlock oreBlock)) {
            return false;
        }
        if (!level.getFluidState(pos).isEmpty()) {
            INTERNAL_SHATTERING.set(true);
            try {
                level.setBlock(pos, level.getFluidState(pos).createLegacyBlock(), Block.UPDATE_ALL);
            } finally {
                INTERNAL_SHATTERING.set(false);
            }
            return true;
        }
        BlockState cleaned = state;
        boolean changed = false;
        int remainingFaces = 0;
        for (Direction face : Direction.values()) {
            if (!oreBlock.hasFace(cleaned, face)) {
                continue;
            }
            if (!RpgOreBlock.canFaceSurvive(level, pos, face)) {
                cleaned = cleaned.setValue(RpgOreBlock.faceProp(face), false);
                changed = true;
            } else {
                remainingFaces++;
            }
        }
        if (changed) {
            INTERNAL_SHATTERING.set(true);
            try {
                level.setBlock(pos, remainingFaces == 0 ? Blocks.AIR.defaultBlockState() : cleaned, Block.UPDATE_ALL);
            } finally {
                INTERNAL_SHATTERING.set(false);
            }
            return true;
        }
        return false;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, RpgOreBlockEntity be) {
        int currentRev = OreSettingsManager.revision();
        if (be.lastConfigRevision != currentRev) {
            be.lastConfigRevision = currentRev;
            be.invalidateClusterCache();
        }
        be.ticksSinceClusterCheck++;
        if (!be.supportVerifiedOnLoad || be.ticksSinceClusterCheck >= CLUSTER_RECHECK_INTERVAL) {
            be.supportVerifiedOnLoad = true;
            if (pruneUnsupportedOrSubmerged(level, pos, state)) {
                return;
            }
            be.invalidateClusterCache();
            be.ticksSinceClusterCheck = 0;
        }

        RpgOreTier tier = be.getTier();
        boolean regenerating = be.isRegenerating();

        // Single-block boulder ore nodes have NO fracture minigame yet: only tick regen timer when depleted.
        if (be.isSingleNode()) {
            if (regenerating && state.getValue(RpgOreBlock.DEPLETED) && level instanceof ServerLevel serverLevel) {
                List<Direction> active = be.getActiveFaces();
                if (!active.isEmpty()) {
                    Direction face = active.getFirst();
                    VeinState vs = be.states.get(face);
                    if (vs == null || vs.respawnTicks <= 0) {
                        if (vs != null) {
                            vs.respawnTicks = 0;
                            vs.respawnDuration = 0;
                        }
                        INTERNAL_SHATTERING.set(true);
                        try {
                            serverLevel.setBlock(pos, state.setValue(RpgOreBlock.DEPLETED, false), Block.UPDATE_ALL);
                        } finally {
                            INTERNAL_SHATTERING.set(false);
                        }
                        Vec3 fx = OreFaceBasis.of(face).toWorld(pos, 8.0, 8.0, 0.25);
                        DustParticleOptions dust = new DustParticleOptions(
                            new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()), 0.95f);
                        serverLevel.sendParticles(dust, fx.x, fx.y, fx.z, 8, 0.20, 0.20, 0.20, 0.03);
                        serverLevel.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.65f, 1.2f);
                        be.setChanged();
                        be.syncToClients();
                    } else {
                        vs.respawnTicks--;
                        if (vs.respawnTicks % PERIODIC_SYNC_INTERVAL == 0) {
                            be.setChanged();
                            be.syncToClients();
                        }
                    }
                }
            }
            return;
        }

        boolean dirty = false;

        for (Direction face : be.getActiveFaces()) {
            if (!be.isControllerForFace(face)) {
                continue;
            }
            VeinState vs = be.states.get(face);
            if (vs == null) {
                if (regenerating && state.getValue(RpgOreBlock.DEPLETED) && level instanceof ServerLevel serverLevel) {
                    VeinCluster cluster = be.getClusterForFace(face);
                    if (cluster != null) {
                        regenerateCluster(serverLevel, tier, cluster);
                    }
                }
                continue;
            }
            if (vs.strikeCooldownTicks > 0) vs.strikeCooldownTicks--;
            if (vs.flashTicks > 0) vs.flashTicks--;
            if (vs.missFlashTicks > 0) vs.missFlashTicks--;

            // Regenerating ore cooldown countdown -> pop crystals back out cleanly at 0!
            if (vs.respawnTicks > 0) {
                vs.respawnTicks--;
                if (vs.respawnTicks <= 0) {
                    vs.respawnTicks = 0;
                    vs.respawnDuration = 0;
                    VeinCluster cluster = be.getClusterForFace(face);
                    if (cluster != null && level instanceof ServerLevel serverLevel) {
                        regenerateCluster(serverLevel, tier, cluster);
                    }
                    dirty = true;
                } else if (vs.respawnTicks % PERIODIC_SYNC_INTERVAL == 0) {
                    dirty = true;
                }
                continue;
            } else if (regenerating && state.getValue(RpgOreBlock.DEPLETED) && level instanceof ServerLevel serverLevel) {
                VeinCluster cluster = be.getClusterForFace(face);
                if (cluster != null) {
                    regenerateCluster(serverLevel, tier, cluster);
                    dirty = true;
                }
            }

            if (!vs.active) {
                continue;
            }

            FissureLayout layout = be.getLayoutForFace(face);
            FissureLayout.Branch branch = layout.branch(vs.currentBranch);

            // Inactivity timeout directly driven by configurable minigame.cooldown_ticks (resets on every click!).
            // If no player is nearby (walked away), cool down twice as fast into the calm resting state.
            int idleTimeout = tier.cooldownTicks();
            SparkSample curSpark = branch.sampleSpark(vs.cursorPos);
            Vec3 sparkCenter = curSpark.worldPos(be.getFissurePlaneHeight() + 0.04);
            boolean playerNearby = level.hasNearbyAlivePlayer(sparkCenter.x, sparkCenter.y, sparkCenter.z, 10.0);
            vs.idleTicks += playerNearby ? 1 : 2;

            if (vs.idleTicks >= idleTimeout) {
                Player idler = vs.legendPending || vs.branchStrikesLanded > 0 || vs.currentBranch > 0
                    ? level.getNearestPlayer(sparkCenter.x, sparkCenter.y, sparkCenter.z, 12.0, false) : null;
                if (idler != null) {
                    idler.displayClientMessage(Component.translatable("message.mod_template.mining.faded")
                        .withStyle(ChatFormatting.YELLOW), true);
                }
                if (vs.legendPending) {
                    vs.misses = Math.max(vs.misses, 1);
                }
                // Return cleanly to calm resting/idle state (preserving any prior miss yield penalty)
                vs.resetActiveProgressPreserveMisses();
                if (level instanceof ServerLevel serverLevel) {
                    serverLevel.sendParticles(ParticleTypes.SMOKE, sparkCenter.x, sparkCenter.y, sparkCenter.z, 6, 0.08, 0.08, 0.08, 0.01);
                }
                level.playSound(null, BlockPos.containing(sparkCenter), SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.3f, 1.1f);
                dirty = true;
                continue;
            }

            vs.prevCursorPos = vs.cursorPos;
            boolean bouncedTip = stepCursor(vs, tier, branch);

            if (bouncedTip && vs.branchStrikesLanded < branch.strikesAllocated()) {
                vs.tipBounces++;
                vs.combo = 0;
                int interval = tier.bounceMissInterval();
                // Don't rack up phantom miss penalties if the player stopped interacting and walked away
                boolean activelyInteracting = playerNearby && vs.idleTicks < Math.max(40, idleTimeout / 2);
                if (activelyInteracting && interval > 0 && vs.tipBounces % interval == 0) {
                    vs.misses++;
                    vs.missFlashTicks = 8;
                    level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5f, 1.25f);
                } else {
                    level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_STEP, SoundSource.BLOCKS, 0.35f, 0.9f);
                }
                dirty = true;
            } else if (vs.idleTicks % PERIODIC_SYNC_INTERVAL == 0) {
                dirty = true;
            }
        }

        if (dirty) {
            be.setChanged();
            be.syncToClients();
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, RpgOreBlockEntity be) {
        if (be.isSingleNode()) {
            return;
        }
        be.clientAnimTicks++;
        int currentRev = OreSettingsManager.revision();
        if (be.lastConfigRevision != currentRev) {
            be.lastConfigRevision = currentRev;
            be.invalidateClusterCache();
        }
        be.ticksSinceClusterCheck++;
        if (be.ticksSinceClusterCheck >= CLUSTER_RECHECK_INTERVAL) {
            be.invalidateClusterCache();
            be.ticksSinceClusterCheck = 0;
        }

        RpgOreTier tier = be.getTier();
        for (Direction face : be.getActiveFaces()) {
            if (!be.isControllerForFace(face)) {
                continue;
            }
            VeinState vs = be.states.get(face);
            if (vs != null) {
                vs.prevCursorPos = vs.cursorPos;
                if (vs.flashTicks > 0) vs.flashTicks--;
                if (vs.missFlashTicks > 0) vs.missFlashTicks--;
                if (vs.respawnTicks > 0) {
                    vs.respawnTicks--;
                    if ((be.clientAnimTicks + pos.hashCode() + face.ordinal() * 7) % 16 == 0
                        && level.random.nextFloat() < 0.45f) {
                        OreFaceBasis basis = OreFaceBasis.of(face);
                        double u = 3.0 + level.random.nextDouble() * 10.0;
                        double v = 3.0 + level.random.nextDouble() * 10.0;
                        Vec3 p = basis.toWorld(pos, u, v, be.getFissurePlaneHeight() + 0.05);
                        Vec3 vel = basis.normalN().scale(0.012);
                        level.addParticle(
                            new DustParticleOptions(new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()), 0.45f),
                            p.x, p.y, p.z, vel.x, vel.y, vel.z
                        );
                    }
                    continue;
                }

                if (vs.active) {
                    FissureLayout.Branch branch = be.getLayoutForFace(face).branch(vs.currentBranch);
                    stepCursor(vs, tier, branch);
                }
            }

            if (be.isRegenerating() && state.getValue(RpgOreBlock.DEPLETED)) {
                continue;
            }

            boolean isActive = vs != null && vs.active;
            int period = isActive ? 5 : 24;
            if ((be.clientAnimTicks + pos.hashCode() + face.ordinal() * 7) % period == 0
                && level.random.nextFloat() < (isActive ? 0.85f : 0.40f)) {
                SparkSample sp = be.getSparkForControllerFace(face, 1.0f);
                OreFaceBasis spBasis = OreFaceBasis.of(sp.facing());
                double u = isActive ? sp.u() + (level.random.nextDouble() - 0.5) * 2.0 : 3.0 + level.random.nextDouble() * 10.0;
                double v = isActive ? sp.v() + (level.random.nextDouble() - 0.5) * 2.0 : 3.0 + level.random.nextDouble() * 10.0;
                Vec3 p = spBasis.toWorld(sp.pos(), u, v, be.getFissurePlaneHeight() + 0.06);
                Vec3 vel = spBasis.normalN().scale(0.015);
                DustParticleOptions dust = new DustParticleOptions(
                    new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()),
                    isActive ? 0.78f : 0.52f
                );
                level.addParticle(dust, p.x, p.y, p.z, vel.x, vel.y, vel.z);
            }
        }
    }

    /**
     * Safely handles ANY ore block or ore face removal (Shift-mining, support stone broken underneath,
     * explosions, pistons, water/lava wash-away) while keeping the entire surviving vein consistent:
     * <ul>
     *   <li>Immediately invalidates cluster caches on every surviving block of the vein (zero floating cracks).</li>
     *   <li>If a minigame was active, cleanly resets progress, adds +1 disruption damage (no exploit resets!),
     *       suppresses broken-block drops, and warns nearby player(s).</li>
     *   <li>If damage ({@code misses > 0}) existed while inactive, transfers it to the new controller(s) so
     *       breaking the controller block cannot cheese yield quality back to 100%.</li>
     * </ul>
     */
    public static void handleVeinDisruption(
        ServerLevel level,
        BlockPos brokenPos,
        List<Direction> removedFaces,
        RpgOreTier tier,
        boolean regenerating
    ) {
        if (removedFaces.isEmpty() || INTERNAL_SHATTERING.get()) {
            return;
        }

        boolean wasActive = false;
        int inheritedMisses = 0;
        int echoSlots = VeinMobBudget.LIMIT;
        int inheritedRespawnTicks = 0;
        int inheritedRespawnDuration = 0;

        // 1. Inspect pre-removal state stored on the block entity being modified/removed (still alive here!)
        RpgOreBlockEntity brokenBe = (level.getBlockEntity(brokenPos) instanceof RpgOreBlockEntity b) ? b : null;
        if (brokenBe != null) {
            for (Direction removedFace : removedFaces) {
                VeinState oldState = brokenBe.states.remove(removedFace);
                if (oldState != null) {
                    if (oldState.active) {
                        wasActive = true;
                    }
                    inheritedMisses = Math.max(inheritedMisses, oldState.misses);
                    echoSlots = Math.min(echoSlots, oldState.echoBudget.remaining());
                    if (oldState.respawnTicks > inheritedRespawnTicks) {
                        inheritedRespawnTicks = oldState.respawnTicks;
                        inheritedRespawnDuration = oldState.respawnDuration;
                    }
                }
            }
            brokenBe.invalidateClusterCache();
        }

        // 2. Discover every surviving connected sub-vein touching any removed face (post-removal world state!)
        Map<SurfaceNode, VeinCluster> survivingByController = new java.util.TreeMap<>();
        for (Direction removedFace : removedFaces) {
            SurfaceNode removedNode = new SurfaceNode(brokenPos, removedFace);
            OreFaceBasis basis = OreFaceBasis.of(removedFace);
            Direction[] edges = new Direction[] {
                basis.dirPosU(), basis.dirNegU(), basis.dirPosV(), basis.dirNegV()
            };
            for (Direction edgeDir : edges) {
                for (SurfaceNode cand : VeinCluster.candidateNeighborsAcrossEdge(removedNode, edgeDir)) {
                    if (VeinCluster.hasOreFace(level, cand.pos(), tier, regenerating, cand.facing())) {
                        VeinCluster sub = VeinCluster.discover(level, cand, tier, regenerating);
                        survivingByController.putIfAbsent(sub.controller(), sub);
                    }
                }
            }
        }

        // 3. Gather any active/damaged/cooldown state held by surviving nodes & invalidate ALL their cluster caches now
        Set<BlockPos> touchedPositions = new HashSet<>();
        for (VeinCluster sub : survivingByController.values()) {
            for (SurfaceNode node : sub.nodes()) {
                touchedPositions.add(node.pos());
                if (level.getBlockEntity(node.pos()) instanceof RpgOreBlockEntity be) {
                    VeinState st = be.states.get(node.facing());
                    if (st != null) {
                        if (st.active) {
                            wasActive = true;
                        }
                        inheritedMisses = Math.max(inheritedMisses, st.misses);
                        echoSlots = Math.min(echoSlots, st.echoBudget.remaining());
                        if (st.respawnTicks > inheritedRespawnTicks) {
                            inheritedRespawnTicks = st.respawnTicks;
                            inheritedRespawnDuration = st.respawnDuration;
                        }
                    }
                    be.invalidateClusterCache();
                }
            }
        }

        if (wasActive && brokenBe != null) {
            brokenBe.disruptedWhileActive = true;
        }
        if (wasActive) {
            // whoever broke the block and whoever was splitting the vein both learn why the blows are gone
            Component why = Component.translatable(survivingByController.isEmpty() ? "message.mod_template.vein_disrupted_destroyed"
                : "message.mod_template.vein_disrupted").withStyle(ChatFormatting.YELLOW);
            for (Player near : level.players()) {
                if (near.distanceToSqr(brokenPos.getX() + 0.5, brokenPos.getY() + 0.5, brokenPos.getZ() + 0.5) <= 12 * 12) {
                    near.displayClientMessage(why, true);
                }
            }
        }

        // 4. Clean stale states from non-controllers and propagate disruption/damage/cooldown to surviving controllers
        int penalty = OreSettingsManager.global().midgameBreakPenaltyMisses();
        int nextMisses = wasActive ? inheritedMisses + penalty : inheritedMisses;
        int fragment = 0;
        for (VeinCluster sub : survivingByController.values()) {
            SurfaceNode ctrl = sub.controller();
            for (SurfaceNode node : sub.nodes()) {
                if (!node.equals(ctrl) && level.getBlockEntity(node.pos()) instanceof RpgOreBlockEntity be) {
                    be.states.remove(node.facing());
                }
            }
            if (level.getBlockEntity(ctrl.pos()) instanceof RpgOreBlockEntity ctrlBe) {
                if (echoSlots < VeinMobBudget.LIMIT || survivingByController.size() > 1) {
                    ctrlBe.getOrCreateState(ctrl.facing()).echoBudget.inherit(echoSlots, survivingByController.size(), fragment++);
                }
                if (wasActive) {
                    VeinState vs = ctrlBe.getOrCreateState(ctrl.facing());
                    vs.resetActiveProgressPreserveMisses();
                    vs.misses = Math.max(vs.misses, nextMisses);
                    vs.missFlashTicks = 14;
                } else if (nextMisses > 0) {
                    VeinState vs = ctrlBe.getOrCreateState(ctrl.facing());
                    vs.misses = Math.max(vs.misses, nextMisses);
                }
                if (regenerating && inheritedRespawnTicks > 0) {
                    VeinState vs = ctrlBe.getOrCreateState(ctrl.facing());
                    vs.respawnTicks = Math.max(vs.respawnTicks, inheritedRespawnTicks);
                    vs.respawnDuration = Math.max(vs.respawnDuration, inheritedRespawnDuration);
                }
                ctrlBe.setChanged();
                ctrlBe.syncToClients();
            }
        }

        // Sync every surviving BE so clients drop old cached layouts immediately with zero ghost cracks
        for (BlockPos p : touchedPositions) {
            if (level.getBlockEntity(p) instanceof RpgOreBlockEntity be) {
                be.syncToClients();
            }
        }

        if (wasActive) {
            Vec3 fx = Vec3.atCenterOf(brokenPos);
            level.sendParticles(ParticleTypes.SMOKE, fx.x, fx.y, fx.z, 14, 0.25, 0.25, 0.25, 0.03);
            level.sendParticles(
                new DustParticleOptions(new Vector3f(0.95f, 0.20f, 0.16f), 1.0f),
                fx.x, fx.y, fx.z, 10, 0.25, 0.25, 0.25, 0.03
            );
            level.playSound(null, brokenPos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.65f, 0.85f);
            level.playSound(null, brokenPos, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 0.75f, 0.70f);
        }
    }

    /**
     * Entry point called by {@link com.example.mod_template.net.ModNetworking} with the exact struck
     * face & local pixel on this block. Resolves the 3D {@link VeinCluster} controller and evaluates
     * exact 3D Euclidean pixel distance to the live glowing spark!
     */
    public void handleSurfaceStrike(ServerPlayer player, Direction hitFacing, float hitU, float hitV) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        BlockState blockState = getBlockState();
        if (!(blockState.getBlock() instanceof RpgOreBlock oreBlock) || oreBlock.isSingleNode() || !oreBlock.hasFace(blockState, hitFacing)) {
            return;
        }

        VeinCluster cluster = getClusterForFace(hitFacing);
        if (cluster == null) {
            return;
        }
        SurfaceNode ctrlNode = cluster.controller();
        if (!(serverLevel.getBlockEntity(ctrlNode.pos()) instanceof RpgOreBlockEntity ctrlBe)
            || !Claims.orTell(player, Claims.mayChange(player, cluster.nodes().stream().map(SurfaceNode::pos).toList()))) {
            return;
        }

        Vec3 hitWorld = OreFaceBasis.of(hitFacing).toWorld(worldPosition, hitU, hitV, getFissurePlaneHeight() + 0.02);
        ctrlBe.processControllerStrike(serverLevel, player, ctrlNode.facing(), hitWorld, hitFacing);
    }

    private void processControllerStrike(
        ServerLevel serverLevel,
        ServerPlayer player,
        Direction ctrlFacing,
        Vec3 hitWorld,
        Direction hitFacing
    ) {
        VeinState vs = getOrCreateState(ctrlFacing);
        if (vs.strikeCooldownTicks > 0) {
            return;
        }
        if (player.getEyePosition().distanceToSqr(hitWorld) > 81.0) {
            return;
        }
        BlockPos soundPos = BlockPos.containing(hitWorld);

        ItemStack held = player.getMainHandItem();
        if (!held.is(ItemTags.PICKAXES)) {
            return;
        }

        RpgOreTier tier = getTier();
        int pickaxeLevel = getPickaxeLevel(held);
        if (!player.isCreative() && pickaxeLevel < tier.requiredPickaxeLevel()) {
            vs.strikeCooldownTicks = 8;
            serverLevel.playSound(null, soundPos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.4f, 0.55f);
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                "message.mod_template.pickaxe_too_weak",
                net.minecraft.network.chat.Component.translatable("hud.mod_template.inspect.ore.pick_" + tier.requiredPickaxeLevel()),
                getBlockState().getBlock().getName())
                .withStyle(net.minecraft.ChatFormatting.RED), true);
            return;
        }
        if (!player.isCreative() && !com.example.mod_template.mining.Mining.check(player, tier, isRegenerating())) {
            vs.strikeCooldownTicks = 12;
            serverLevel.playSound(null, soundPos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.4f, 0.55f);
            return;
        }

        VeinCluster cluster = getClusterForFace(ctrlFacing);
        if (cluster == null) {
            return;
        }

        // If this is a regenerating ore currently on cooldown, wait until it recharges visually
        if (isRegenerating() && (vs.respawnTicks > 0 || getBlockState().getValue(RpgOreBlock.DEPLETED))) {
            if (vs.respawnTicks <= 0) {
                regenerateCluster(serverLevel, tier, cluster);
                setChanged();
                syncToClients();
            } else {
                vs.strikeCooldownTicks = 8;
                serverLevel.playSound(null, soundPos, SoundEvents.DEEPSLATE_STEP, SoundSource.BLOCKS, 0.5f, 0.7f);
                return;
            }
        }

        FissureLayout layout = getLayoutForFace(ctrlFacing);
        FissureLayout.Branch branch = layout.branch(vs.currentBranch);

        // Wait until an in-flight post-strike surge has nearly arrived at its next checkpoint so
        // rapid clicks can NEVER burn through strikes early and cut off the rest of the vein!
        if (vs.active && vs.surging && Math.abs(vs.surgeTargetPos - vs.cursorPos) > 1.75f) {
            return;
        }

        SparkSample spark = branch.sampleSpark(vs.cursorPos);
        double planeH = getFissurePlaneHeight();
        Vec3 sparkWorld = spark.worldPos(planeH + 0.02);

        // Exact 3D pixel distance with gentle network-latency grace window along travel direction
        double distPx = hitWorld.distanceTo(sparkWorld) * 16.0;
        if (vs.active) {
            float lagOffset = vs.direction >= 0 ? -1.4f : 1.4f;
            float lagCursor = Math.max(0.0f, Math.min(branch.length() - 1, vs.cursorPos + lagOffset));
            Vec3 lagWorld = branch.sampleSpark(lagCursor).worldPos(planeH + 0.02);
            distPx = Math.min(distPx, hitWorld.distanceTo(lagWorld) * 16.0);
        }

        double effectiveRadius = com.example.mod_template.mining.Mining.hitRadius(player, tier.hitRadiusPixels()
            + (pickaxeLevel > tier.requiredPickaxeLevel() ? 0.25 : 0.0)
            + (cluster.isMultiFace() ? 0.25 : 0.0));
        int strikesRequired = layout.totalStrikes();

        // =====================================================================
        // RARE ★★★★ SEAL OF LEGEND FINALE ON THE ORE FACE
        // =====================================================================
        if (vs.legendPending) {
            if (vs.legendOwner != null && !vs.legendOwner.equals(player.getUUID()) && vs.idleTicks < 100) {
                return;
            }
            vs.idleTicks = 0;
            double sealRadius = effectiveRadius * 0.88;
            if (distPx <= sealRadius) {
                vs.legendStrikesDone++;
                vs.strikeCooldownTicks = 4;
                vs.flashTicks = 8;
                com.example.mod_template.gather.GameWords.hit(player, true, vs.legendStrikesDone, Math.max(1, vs.legendStrikesTotal));
                serverLevel.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, sparkWorld.x, sparkWorld.y, sparkWorld.z,
                    12, 0.14, 0.14, 0.14, 0.12);
                serverLevel.playSound(null, soundPos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS,
                    0.70f, 1.35f + 0.10f * vs.legendStrikesDone);
                if (vs.legendStrikesDone >= Math.max(1, vs.legendStrikesTotal)) {
                    com.example.mod_template.mining.Mining.begin(player);
                    try {
                        int baseXp = com.example.mod_template.profession.ProfessionXp.mining(tier.ordinal(), cluster.nodes().size(), 0);
                        com.example.mod_template.profession.ProfessionXp.awardMining(player,
                            tier, isRegenerating(), Math.round(baseXp * 1.35f));
                        completeAndShatter(serverLevel, held, tier, cluster, layout, vs, soundPos, hitFacing, true, player);
                    } finally {
                        com.example.mod_template.mining.Mining.end();
                    }
                    serverLevel.playSound(null, soundPos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 0.85f, 1.25f);
                    return;
                }
                int maxIdx = Math.max(0, branch.length() - 1);
                float nextTarget = maxIdx > 0 ? ((vs.cursorPos < maxIdx * 0.5f) ? maxIdx * 0.82f : maxIdx * 0.18f) : 0f;
                vs.surgeTargetPos = nextTarget;
                vs.direction = nextTarget >= vs.cursorPos ? 1 : -1;
                vs.surging = maxIdx > 0;
                setChanged();
                syncToClients();
            } else {
                // Any miss during the golden Seal of Legend immediately shatters it — NEVER drops ★★★★ after a miss!
                vs.legendMisses++;
                vs.misses++;
                vs.strikeCooldownTicks = 6;
                vs.missFlashTicks = 9;
                com.example.mod_template.gather.GameWords.say(player, "miss_spark", vs.legendStrikesDone, Math.max(1, vs.legendStrikesTotal));
                serverLevel.playSound(null, soundPos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.75f, 0.9f);
                com.example.mod_template.mining.crystal.CrystalCaveMobs.triggerMissEcho(serverLevel, soundPos, tier, player, vs.misses, vs.echoBudget);
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mod_template.mining.legend_lost")
                    .withStyle(net.minecraft.ChatFormatting.YELLOW), true);
                com.example.mod_template.mining.Mining.begin(player);
                try {
                    com.example.mod_template.profession.ProfessionXp.awardMining(player, tier, isRegenerating(),
                        com.example.mod_template.profession.ProfessionXp.mining(tier.ordinal(), cluster.nodes().size(), vs.misses));
                    completeAndShatter(serverLevel, held, tier, cluster, layout, vs, soundPos, hitFacing, false, player);
                } finally {
                    com.example.mod_template.mining.Mining.end();
                }
                return;
            }
            return;
        }

        if (distPx <= effectiveRadius) {
            // =================================================================
            // SUCCESSFUL STRIKE ON THE GLOWING SPARK
            // =================================================================
            boolean perfect = distPx <= tier.perfectRadiusPixels();
            vs.active = true;
            vs.idleTicks = 0;
            vs.strikeCooldownTicks = 4;
            vs.flashTicks = 7;
            vs.totalStrikesLanded++;
            vs.branchStrikesLanded++;
            vs.combo++;
            if (perfect) {
                vs.perfectHits++;
            }
            com.example.mod_template.gather.GameWords.hit(player, perfect, vs.totalStrikesLanded, strikesRequired);

            int strikeDurability = OreSettingsManager.global().strikePickaxeDurabilityCost();
            if (!player.isCreative() && strikeDurability > 0 && !com.example.mod_template.mining.Mining.spareTool(player)) {
                held.hurtAndBreak(strikeDurability, player, EquipmentSlot.MAINHAND);
            }

            spawnStrikeParticles(serverLevel, sparkWorld, tier, perfect);

            float pitch = Math.min(1.95f, 0.85f + vs.combo * 0.10f + (perfect ? 0.12f : 0.0f));
            serverLevel.playSound(null, soundPos, tier.strikeSound(), SoundSource.BLOCKS, 0.9f, pitch);
            serverLevel.playSound(
                null,
                soundPos,
                perfect ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.STONE_BREAK,
                SoundSource.BLOCKS,
                perfect ? 0.85f : 0.45f,
                pitch + 0.15f
            );

            // «Розкол по тріщині»: a lucky hit splits the vein at once AND credits remaining strikes as perfect so it NEVER lowers quality!
            if (vs.totalStrikesLanded < strikesRequired && com.example.mod_template.mining.Mining.splitAtOnce(player)) {
                int remaining = strikesRequired - vs.totalStrikesLanded;
                vs.perfectHits += remaining;
                vs.totalStrikesLanded = strikesRequired;
                serverLevel.playSound(null, soundPos, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 0.9f, 0.8f);
            }
            // Final strike -> check rare ★★★★ Seal of Legend ignition (ONLY on 0 misses!) or shatter cleanly!
            if (vs.totalStrikesLanded >= strikesRequired) {
                var prelim = com.example.mod_template.mining.OreQuality.fromSplit(vs.misses, vs.perfectHits, strikesRequired);
                if (vs.misses == 0 && prelim == com.example.mod_template.mining.OreQuality.PURE) {
                    float perfRatio = vs.perfectHits / (float) Math.max(1, strikesRequired);
                    float chance = com.example.mod_template.mining.Mining.legendTriggerChance(perfRatio, player);
                    boolean tenthHeart = com.example.mod_template.mining.Mining.rank(player, "heart_of_mountain") > 0
                        && (com.example.mod_template.mining.MinerData.of(player).veinsSplit() + 1) % 10 == 0;
                    if (chance > 0f && (tenthHeart || serverLevel.random.nextFloat() < chance)) {
                        vs.legendPending = true;
                        vs.legendStrikesDone = 0;
                        vs.legendStrikesTotal = tier.ordinal() >= 3 ? 5 : 4;
                        vs.legendMisses = 0;
                        vs.legendOwner = player.getUUID();
                        vs.idleTicks = 0;
                        vs.strikeCooldownTicks = 6;
                        int maxIdx = Math.max(0, branch.length() - 1);
                        vs.surgeTargetPos = maxIdx * 0.5f;
                        vs.surging = maxIdx > 0;
                        serverLevel.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, sparkWorld.x, sparkWorld.y, sparkWorld.z,
                            22, 0.22, 0.22, 0.22, 0.18);
                        serverLevel.playSound(null, soundPos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.85f, 1.4f);
                        player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                            "message.mod_template.mining.legend_seal", vs.legendStrikesTotal)
                            .withStyle(net.minecraft.ChatFormatting.GOLD), true);
                        setChanged();
                        syncToClients();
                        return;
                    }
                }
                com.example.mod_template.mining.Mining.begin(player);
                try {
                    com.example.mod_template.profession.ProfessionXp.awardMining(player, tier, isRegenerating(),
                        com.example.mod_template.profession.ProfessionXp.mining(tier.ordinal(), cluster.nodes().size(), vs.misses));
                    completeAndShatter(serverLevel, held, tier, cluster, layout, vs, soundPos, hitFacing, false, player);
                } finally {
                    com.example.mod_template.mining.Mining.end();
                }
                return;
            }

            // Advance smoothly along this branch or transition to the next real geometric fork
            if (vs.branchStrikesLanded >= branch.strikesAllocated() && vs.currentBranch + 1 < layout.branchCount()) {
                vs.currentBranch++;
                vs.branchStrikesLanded = 0;
                vs.tipBounces = 0;
                vs.direction = 1;
                FissureLayout.Branch nextBranch = layout.branch(vs.currentBranch);
                int nextMax = Math.max(0, nextBranch.length() - 1);
                vs.cursorPos = 0.0f;
                vs.prevCursorPos = 0.0f;
                vs.surgeTargetPos = Math.min(nextMax, Math.max(1.5f, checkpointFor(nextBranch, 0)));
                vs.surging = nextMax > 0;
                serverLevel.playSound(null, soundPos, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 0.45f, 1.5f);
            } else {
                int maxIdx = Math.max(0, branch.length() - 1);
                float nextCheckpoint = checkpointFor(branch, vs.branchStrikesLanded);
                float target;
                if (vs.cursorPos >= maxIdx - 1.5f && nextCheckpoint < vs.cursorPos - 1.5f) {
                    target = nextCheckpoint;
                    vs.direction = -1;
                } else {
                    target = Math.min(maxIdx, Math.max(nextCheckpoint, vs.cursorPos + 2.2f));
                    vs.direction = 1;
                }
                vs.surgeTargetPos = target;
                vs.surging = true;
            }

            setChanged();
            syncToClients();
        } else {
            // =================================================================
            // MISSED STRIKE -> NON-DESTRUCTIVE YIELD PENALTY (vein stays intact!)
            // =================================================================
            vs.active = true;
            vs.idleTicks = 0; // Never time out mid-attempt right after a miss while chasing the spark!
            vs.strikeCooldownTicks = 6;
            vs.missFlashTicks = 9;
            vs.combo = 0;
            vs.misses++;
            com.example.mod_template.gather.GameWords.say(player, "miss_spark", vs.totalStrikesLanded, strikesRequired);

            int missDurability = OreSettingsManager.global().missPickaxeDurabilityPenalty();
            if (!player.isCreative() && missDurability > 0 && !com.example.mod_template.mining.Mining.spareTool(player)) {
                held.hurtAndBreak(missDurability, player, EquipmentSlot.MAINHAND);
            }

            serverLevel.sendParticles(ParticleTypes.SMOKE, hitWorld.x, hitWorld.y, hitWorld.z, 8, 0.07, 0.07, 0.07, 0.02);
            serverLevel.sendParticles(
                new DustParticleOptions(new Vector3f(0.95f, 0.18f, 0.15f), 0.95f),
                hitWorld.x, hitWorld.y, hitWorld.z, 6, 0.07, 0.07, 0.07, 0.02
            );
            serverLevel.playSound(null, soundPos, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 0.75f, 0.65f);
            com.example.mod_template.mining.crystal.CrystalCaveMobs.triggerMissEcho(serverLevel, soundPos, tier, player, vs.misses, vs.echoBudget);

            setChanged();
            syncToClients();
        }
    }

    /**
     * Completes fracturing across ALL connected 3D faces of the vein, dropping performance-scaled
     * resources strictly capped at {@link #MAX_VEIN_TOTAL_DROPS} (8 total resources per vein).
     */
    private void completeAndShatter(
        ServerLevel serverLevel,
        ItemStack tool,
        RpgOreTier tier,
        VeinCluster cluster,
        FissureLayout layout,
        VeinState vs,
        BlockPos dropAnchor,
        Direction dropFacing,
        boolean allowPure,
        @Nullable ServerPlayer miner
    ) {
        com.example.mod_template.profession.Deed.MINED.done(miner);
        int fortuneLevel = com.example.mod_template.mining.Mining.fortune(getFortuneLevel(serverLevel, tool));
        int faceCount = cluster.size();
        int strikesRequired = Math.max(1, layout.totalStrikes());
        OreTierSettings tierSettings = OreSettingsManager.tier(tier);
        OreGlobalSettings globalSettings = OreSettingsManager.global();

        DropCalculation drops = calculateVeinDrops(
            tierSettings,
            globalSettings,
            faceCount,
            strikesRequired,
            vs.perfectHits,
            vs.misses,
            fortuneLevel,
            serverLevel.random.nextFloat()
        );
        var graded = com.example.mod_template.mining.Mining.drops(drops.rawCount(), drops.coreCount(),
            vs.misses, vs.perfectHits, strikesRequired, serverLevel.random, allowPure);
        int totalRaw = graded.raw();
        int totalCores = graded.cores();
        int perfPct = drops.performancePercent();
        boolean flawless = drops.flawless();

        int xpVeinScale = Math.min(Math.max(1, tierSettings.maxTotalDrops()), faceCount);
        int totalXp = Math.max(0, Math.round((xpVeinScale * tierSettings.baseXp() * 0.65f + vs.perfectHits * 3) * (perfPct / 100.0f)));

        // Remove ONLY the fractured faces in this cluster without triggering disruption hooks!
        Map<BlockPos, BlockState> updatedStates = new HashMap<>();
        DustParticleOptions dust = new DustParticleOptions(
            new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()), 1.15f);

        for (SurfaceNode node : cluster.nodes()) {
            BlockPos p = node.pos();
            BlockState current = updatedStates.getOrDefault(p, serverLevel.getBlockState(p));
            if (!(current.getBlock() instanceof RpgOreBlock oreBlock) || !oreBlock.hasFace(current, node.facing())) {
                continue;
            }
            Vec3 popPos = OreFaceBasis.of(node.facing()).toWorld(p, 8.0, 8.0, 0.22);
            serverLevel.sendParticles(dust, popPos.x, popPos.y, popPos.z, 14, 0.24, 0.24, 0.24, 0.05);
            serverLevel.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, current),
                popPos.x, popPos.y, popPos.z, 12, 0.22, 0.22, 0.22, 0.10
            );
            if (flawless) {
                serverLevel.sendParticles(ParticleTypes.END_ROD, popPos.x, popPos.y, popPos.z, 6, 0.18, 0.18, 0.18, 0.07);
            }

            if (isRegenerating()) {
                updatedStates.put(p, current.setValue(RpgOreBlock.DEPLETED, true));
            } else {
                BlockState stripped = current.setValue(RpgOreBlock.faceProp(node.facing()), false);
                if (oreBlock.activeFaces(stripped).isEmpty()) {
                    updatedStates.put(p, Blocks.AIR.defaultBlockState());
                } else {
                    updatedStates.put(p, stripped);
                }
            }
        }

        if (isRegenerating()) {
            vs.resetActiveProgressPreserveMisses();
            vs.misses = 0;
            vs.respawnDuration = com.example.mod_template.mining.Mining.regrow(tierSettings.regenCooldownForVein(faceCount));
            vs.respawnTicks = vs.respawnDuration;
        } else {
            states.remove(cluster.controllerFacing());
        }
        INTERNAL_SHATTERING.set(true);
        try {
            for (Map.Entry<BlockPos, BlockState> entry : updatedStates.entrySet()) {
                serverLevel.setBlock(entry.getKey(), entry.getValue(), Block.UPDATE_ALL);
            }
        } finally {
            INTERNAL_SHATTERING.set(false);
        }
        if (isRegenerating()) {
            setChanged();
            syncToClients();
        }

        OreFaceBasis dropBasis = OreFaceBasis.of(dropFacing);
        Vec3 dropPos = dropBasis.toWorld(dropAnchor, 8.0, 8.0, 0.30);
        Vec3 dropVel = dropBasis.normalN().scale(0.16).add(0.0, 0.09, 0.0);

        Item rawItem = resolveConfiguredItem(tierSettings.rawItemId(), ModItems.rawFor(tier));
        Item coreItem = resolveConfiguredItem(tierSettings.coreItemId(), ModItems.coreFor(tier));

        ItemStack droppedRaw = ItemStack.EMPTY;
        ItemStack droppedCore = ItemStack.EMPTY;
        if (totalRaw > 0 && rawItem != Items.AIR) {
            droppedRaw = graded.rawStack(rawItem);
            spawnDrop(serverLevel, dropPos, dropVel, droppedRaw);
        }
        if (totalCores > 0 && coreItem != Items.AIR) {
            droppedCore = graded.coreStack(coreItem);
            spawnDrop(serverLevel, dropPos, dropVel.add(0.0, 0.06, 0.0), droppedCore);
        }
        if (miner != null && allowPure
            && (graded.ore() == com.example.mod_template.mining.OreQuality.PURE || graded.gem() == com.example.mod_template.mining.OreQuality.PURE)) {
            ItemStack showcase = (!droppedCore.isEmpty() && graded.gem() == com.example.mod_template.mining.OreQuality.PURE)
                ? droppedCore : droppedRaw;
            com.example.mod_template.mining.Mining.broadcastLegendary(miner, tier, showcase);
        }
        if (totalXp > 0) {
            ExperienceOrb.award(serverLevel, dropPos, totalXp);
        }

        serverLevel.playSound(null, dropAnchor, tier.shatterSound(), SoundSource.BLOCKS, 1.1f, 0.95f);
        serverLevel.playSound(null, dropAnchor, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 0.85f, 1.15f);
        if (flawless) {
            serverLevel.playSound(null, dropAnchor, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.55f, 1.45f);
        }
    }

    /**
     * Transitions a regenerating single-block boulder ore node into its hollowed crater state
     * on normal survival pickaxe mining (no fracture minigame) and schedules automatic regrowth.
     */
    public void harvestRegeneratingSingleNode(ServerLevel serverLevel, BlockPos pos, BlockState oldState, ItemStack tool,
                                              @Nullable ServerPlayer miner) {
        if (!(oldState.getBlock() instanceof RpgOreBlock oreBlock) || !oreBlock.isSingleNode() || !oreBlock.isRegenerating()) {
            return;
        }
        List<Direction> faces = oreBlock.activeFaces(oldState);
        Direction face = faces.isEmpty() ? Direction.UP : faces.getFirst();
        RpgOreTier tier = oreBlock.getTier();
        OreTierSettings tierSettings = OreSettingsManager.tier(tier);

        if (miner != null) {
            com.example.mod_template.mining.Mining.begin(miner);
        }
        try {
            VeinState vs = getOrCreateState(face);
            vs.resetActiveProgressPreserveMisses();
            vs.misses = 0;
            vs.respawnDuration = com.example.mod_template.mining.Mining.regrow(tierSettings.regenCooldownForVein(1));
            vs.respawnTicks = vs.respawnDuration;

            int fortune = com.example.mod_template.mining.Mining.fortune(getFortuneLevel(serverLevel, tool));
            int rawCount = 1 + (fortune > 0 ? serverLevel.random.nextInt(fortune + 1) : 0);
            Item rawItem = resolveConfiguredItem(tierSettings.rawItemId(), ModItems.rawFor(tier));

            OreFaceBasis basis = OreFaceBasis.of(face);
            Vec3 dropPos = basis.toWorld(pos, 8.0, 8.0, 0.28);
            Vec3 dropVel = basis.normalN().scale(0.14).add(0.0, 0.08, 0.0);
            if (rawItem != Items.AIR && rawCount > 0) {
                ItemStack out = new ItemStack(rawItem, rawCount);
                com.example.mod_template.mining.OreQuality.write(out, com.example.mod_template.mining.OreQuality.STANDARD);
                spawnDrop(serverLevel, dropPos, dropVel, out);
            }
            if (miner != null) {
                com.example.mod_template.profession.ProfessionXp.awardMining(miner, tier, true,
                    com.example.mod_template.profession.ProfessionXp.singleNodeMining(tier.ordinal()));
                com.example.mod_template.profession.Deed.MINED.done(miner);
            }
            int xp = Math.max(0, Math.round(tierSettings.baseXp() * 0.5f));
            if (xp > 0) {
                ExperienceOrb.award(serverLevel, dropPos, xp);
            }
            serverLevel.playSound(null, pos, tier.shatterSound(), SoundSource.BLOCKS, 0.9f, 1.0f);
            setChanged();
            syncToClients();
        } finally {
            if (miner != null) {
                com.example.mod_template.mining.Mining.end();
            }
        }
    }

    private static Item resolveConfiguredItem(String itemId, Item fallback) {
        if (itemId == null || itemId.isBlank()) {
            return fallback;
        }
        ResourceLocation parsed = ResourceLocation.tryParse(itemId);
        if (parsed == null) {
            return fallback;
        }
        if (!BuiltInRegistries.ITEM.containsKey(parsed)) {
            return fallback;
        }
        return BuiltInRegistries.ITEM.get(parsed);
    }

    /** Restores crystals across every block of a regenerating vein once its cooldown reaches 0. */
    private static void regenerateCluster(ServerLevel level, RpgOreTier tier, VeinCluster cluster) {
        Set<BlockPos> visited = new HashSet<>();
        DustParticleOptions dust = new DustParticleOptions(
            new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()), 0.95f);

        INTERNAL_SHATTERING.set(true);
        try {
            for (SurfaceNode node : cluster.nodes()) {
                BlockPos p = node.pos();
                if (visited.add(p)) {
                    BlockState cur = level.getBlockState(p);
                    if (cur.getBlock() instanceof RpgOreBlock ore && ore.isRegenerating() && cur.getValue(RpgOreBlock.DEPLETED)) {
                        level.setBlock(p, cur.setValue(RpgOreBlock.DEPLETED, false), Block.UPDATE_ALL);
                    }
                }
                Vec3 fx = OreFaceBasis.of(node.facing()).toWorld(p, 8.0, 8.0, 0.22);
                level.sendParticles(dust, fx.x, fx.y, fx.z, 8, 0.20, 0.20, 0.20, 0.03);
                level.sendParticles(ParticleTypes.END_ROD, fx.x, fx.y, fx.z, 2, 0.16, 0.16, 0.16, 0.02);
            }
        } finally {
            INTERNAL_SHATTERING.set(false);
        }
        level.playSound(null, cluster.controllerPos(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.7f, 1.2f);
        level.playSound(null, cluster.controllerPos(), tier.strikeSound(), SoundSource.BLOCKS, 0.55f, 1.15f);
    }

    /**
     * Smoothly scales drop potential with vein size from 1 block (1.0) up to 12+ blocks (8.0 max)
     * using default tier drop parameters.
     */
    public static double maxPotentialDropsForVeinSize(int faceCount) {
        return OreTierSettings.defaultsFor(RpgOreTier.SUNBRASS).potentialForVeinSize(faceCount);
    }

    /** Convenience overload using default tier settings (used by unit tests and standard checks). */
    public static DropCalculation calculateVeinDrops(
        int faceCount,
        int strikesRequired,
        int perfectHits,
        int misses,
        int fortuneLevel,
        float coreRoll
    ) {
        return calculateVeinDrops(
            OreTierSettings.defaultsFor(RpgOreTier.SUNBRASS),
            OreSettingsManager.global(),
            faceCount,
            strikesRequired,
            perfectHits,
            misses,
            fortuneLevel,
            coreRoll
        );
    }

    /**
     * Computes exact vein rewards driven by live datapack/config {@link OreTierSettings} and
     * {@link OreGlobalSettings}: scales with vein size up to {@code maxTotalDrops} and with
     * minigame performance (miss count + PERFECT accuracy).
     */
    public static DropCalculation calculateVeinDrops(
        OreTierSettings ts,
        OreGlobalSettings gs,
        int faceCount,
        int strikesRequired,
        int perfectHits,
        int misses,
        int fortuneLevel,
        float coreRoll
    ) {
        int cap = Math.max(0, ts.maxTotalDrops());
        if (cap == 0) {
            return new DropCalculation(0, 0, 0, false);
        }

        int safeStrikes = Math.max(1, strikesRequired);
        float perfectRatio = Math.max(0.0f, Math.min(1.0f, (float) perfectHits / (float) safeStrikes));
        float missFactor = gs.yieldQualityPercent(misses) / 100.0f;

        float perfWeight = gs.perfectScoreWeight();
        float performance = Math.max(0.0f, Math.min(1.0f, missFactor * ((1.0f - perfWeight) + perfWeight * perfectRatio)));
        int perfPct = Math.round(performance * 100.0f);
        boolean flawless = misses == 0 && perfectRatio >= gs.flawlessMinPerfectRatio();

        double basePotential = ts.potentialForVeinSize(faceCount);
        double fortuneBonus = (fortuneLevel > 0 && misses <= 2)
            ? Math.min(ts.fortuneMaxBonus(), fortuneLevel * ts.fortuneBonusPerLevel() * performance)
            : 0.0;
        double sizeCeiling = Math.min(cap, Math.ceil(basePotential) + (fortuneLevel > 0 ? Math.ceil(ts.fortuneMaxBonus()) : 0.0));
        double scaled = Math.min(sizeCeiling, Math.min(cap, basePotential * performance + fortuneBonus));
        int totalDrops = Math.max(0, Math.min(cap, (int) Math.round(scaled)));

        if (totalDrops == 0 && (misses <= 3 || faceCount >= 3)) {
            totalDrops = 1;
        }

        int cores = 0;
        if (ts.allowRareCore() && ts.maxCoresPerVein() > 0) {
            if (totalDrops >= 3 && misses == 0) {
                if (flawless) {
                    int bigThreshold = Math.max(3, ts.fullPotentialVeinSize() - 1);
                    cores = (faceCount >= bigThreshold && perfectRatio >= 0.75f && totalDrops >= 6) ? 2 : 1;
                } else if (coreRoll < (ts.coreChanceClean() + fortuneLevel * 0.08f)) {
                    cores = 1;
                }
            } else if (totalDrops == 2 && flawless && coreRoll < 0.50f) {
                cores = 1;
            } else if (totalDrops >= 4 && misses == 1 && perfectRatio >= 0.50f && coreRoll < ts.coreChanceOneMiss()) {
                cores = 1;
            }
            cores = Math.min(cores, ts.maxCoresPerVein());
            cores = Math.min(cores, Math.max(0, totalDrops - 1));
        }
        int raw = totalDrops - cores;

        return new DropCalculation(raw, cores, perfPct, flawless);
    }

    /** Progressive non-destructive yield quality curve by accumulated miss count (configurable!). */
    public static int computeYieldQualityPercent(int misses) {
        return OreSettingsManager.global().yieldQualityPercent(misses);
    }

    private void spawnDrop(ServerLevel level, Vec3 pos, Vec3 vel, ItemStack stack) {
        ItemEntity entity = new ItemEntity(level, pos.x, pos.y, pos.z, stack);
        entity.setDeltaMovement(
            vel.x + (level.random.nextDouble() - 0.5) * 0.08,
            vel.y + level.random.nextDouble() * 0.06,
            vel.z + (level.random.nextDouble() - 0.5) * 0.08
        );
        entity.setDefaultPickUpDelay();
        level.addFreshEntity(entity);
    }

    private void spawnStrikeParticles(ServerLevel level, Vec3 at, RpgOreTier tier, boolean perfect) {
        DustParticleOptions dust = new DustParticleOptions(
            new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()),
            perfect ? 1.10f : 0.80f
        );
        level.sendParticles(dust, at.x, at.y, at.z, perfect ? 14 : 8, 0.09, 0.09, 0.09, 0.04);
        level.sendParticles(
            new BlockParticleOption(ParticleTypes.BLOCK, getBlockState()),
            at.x, at.y, at.z, 6, 0.08, 0.08, 0.08, 0.06
        );
        if (perfect) {
            level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 6, 0.07, 0.07, 0.07, 0.08);
        }
    }

    /**
     * Maps {@code strikesOnBranch in [0 .. alloc-1]} cleanly across {@code [0% .. 95%]} of the branch
     * so every single branch is traversed all the way to its end before switching or shattering!
     */
    private static float checkpointFor(FissureLayout.Branch branch, int strikesOnBranch) {
        int alloc = Math.max(1, branch.strikesAllocated());
        int maxIdx = Math.max(0, branch.length() - 1);
        if (alloc == 1) {
            return maxIdx * 0.72f;
        }
        float frac = Math.min(1.0f, (float) strikesOnBranch / (float) (alloc - 1));
        return frac * maxIdx * 0.95f;
    }

    public static int getPickaxeLevel(ItemStack stack) {
        if (!stack.is(ItemTags.PICKAXES)) {
            return -1;
        }
        if (stack.getItem() instanceof TieredItem tiered) {
            Tier t = tiered.getTier();
            if (t == Tiers.NETHERITE) return 4;
            if (t == Tiers.DIAMOND) return 3;
            if (t == Tiers.IRON) return 2;
            if (t == Tiers.STONE) return 1;
            if (t == Tiers.WOOD || t == Tiers.GOLD) return 0;
            if (stack.isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState())) {
                return t.getSpeed() >= 9.0f ? 4 : 3;
            }
            if (stack.isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState())) return 2;
            if (stack.isCorrectToolForDrops(Blocks.IRON_ORE.defaultBlockState())) return 1;
        }
        return 0;
    }

    private static int getFortuneLevel(ServerLevel level, ItemStack tool) {
        Holder<Enchantment> fortune = level.registryAccess()
            .lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.FORTUNE);
        return EnchantmentHelper.getItemEnchantmentLevel(fortune, tool);
    }

    private void syncToClients() {
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        CompoundTag facesTag = new CompoundTag();
        for (Map.Entry<Direction, VeinState> entry : states.entrySet()) {
            CompoundTag sub = new CompoundTag();
            entry.getValue().saveTo(sub);
            facesTag.put(entry.getKey().getName(), sub);
        }
        tag.put("Faces", facesTag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        EnumMap<Direction, VeinState> previous = (level != null && level.isClientSide)
            ? new EnumMap<>(states)
            : null;
        states.clear();
        if (tag.contains("Faces")) {
            CompoundTag facesTag = tag.getCompound("Faces");
            for (Direction dir : Direction.values()) {
                if (facesTag.contains(dir.getName())) {
                    VeinState vs = new VeinState();
                    vs.loadFrom(facesTag.getCompound(dir.getName()));
                    // Smooth client reconciliation: never freeze prevCursorPos or snap backward mid-motion!
                    if (previous != null) {
                        VeinState old = previous.get(dir);
                        if (old != null
                            && old.active == vs.active
                            && old.currentBranch == vs.currentBranch
                            && old.direction == vs.direction
                            && old.totalStrikesLanded == vs.totalStrikesLanded
                            && Math.abs(old.cursorPos - vs.cursorPos) < 3.0f) {
                            vs.prevCursorPos = old.prevCursorPos;
                            vs.cursorPos = old.cursorPos + (vs.cursorPos - old.cursorPos) * 0.25f;
                        }
                    }
                    states.put(dir, vs);
                }
            }
        }
        if (level != null && level.isClientSide) {
            invalidateClusterCache();
        }
    }

    /** «Король-під-Горою»: an eternal vein that waits to come back comes back on the next tick. */
    public boolean wakeUp() {
        if (!isRegenerating()) {
            return false;
        }
        boolean woke = false;
        for (VeinState vs : states.values()) {
            if (vs.respawnTicks > 1) {
                vs.respawnTicks = 1;
                woke = true;
            }
        }
        if (woke) {
            setChanged();
            syncToClients();
        }
        return woke;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
