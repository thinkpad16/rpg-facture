package com.example.mod_template.resin;

import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.registry.ModBlockEntities;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.resin.ResinMinigameLogic.CutOutcome;
import com.example.mod_template.resin.ResinMinigameLogic.ResinDropResult;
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

/**
 * Block entity powering living dripping tree resin:
 * scans downward to locate the ground puddle surface, emits subtle splash particles when drops land,
 * runs synchronized 3D dripping minigames, and handles creative regenerating cooldowns.
 * Zero chat or actionbar gameplay text!
 */
public class RpgResinBlockEntity extends BlockEntity {

    private boolean active;
    private int cutsLanded;
    private int perfectCuts;
    private int misses;
    private int combo;
    private int idleTicks;
    private int hitCooldownTicks;
    private int flashTicks;
    private int missFlashTicks;
    private int respawnTicks;
    private int respawnDuration;

    public RpgResinBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RPG_RESIN, pos, state);
    }

    public RpgResinTier getTier() {
        if (getBlockState().getBlock() instanceof RpgResinBlock r) {
            return r.getTier();
        }
        return RpgResinTier.RAW_SAP;
    }

    public Direction getFacing() {
        if (getBlockState().hasProperty(RpgResinBlock.FACING)) {
            return getBlockState().getValue(RpgResinBlock.FACING);
        }
        return Direction.NORTH;
    }

    public boolean isRegenerating() {
        return getBlockState().getBlock() instanceof RpgResinBlock r && r.isRegenerating();
    }

    public boolean isOnCooldown() {
        return respawnTicks > 0 || (isRegenerating() && getBlockState().getValue(RpgResinBlock.DEPLETED));
    }

    public boolean isActive() { return active; }
    public int cutsLanded() { return cutsLanded; }
    public int flashTicks() { return flashTicks; }
    public int missFlashTicks() { return missFlashTicks; }

    public float regrowthProgress() {
        if (respawnTicks <= 0 || respawnDuration <= 0) {
            return isOnCooldown() ? 0.0f : 1.0f;
        }
        return Math.max(0.0f, Math.min(1.0f, 1.0f - (float) respawnTicks / (float) respawnDuration));
    }

    /**
     * Scans downward 1..6 blocks directly underneath the resin pocket to find the ground block
     * where the glistening resin puddle pools! Returns {@code -1.0} if open void/drop > 6 blocks.
     */
    public double findDropHeightBlocks() {
        if (level == null) {
            return 1.0;
        }
        for (int dy = 1; dy <= ResinMinigameLogic.MAX_DROP_SCAN_BLOCKS; dy++) {
            BlockPos check = worldPosition.below(dy);
            if (!level.getFluidState(check).isEmpty()) {
                return -1.0;
            }
            BlockState st = level.getBlockState(check);
            if (st.isFaceSturdy(level, check, Direction.UP)) {
                return dy - 1.0; // e.g. ground directly below pos (dy=1) -> dropHeight = 0.0; 1 air block between (dy=2) -> dropHeight = 1.0!
            }
            if (!st.isAir() && !st.canBeReplaced()) {
                return dy - 1.0;
            }
        }
        return -1.0;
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

    public static void clientTick(Level level, BlockPos pos, BlockState state, RpgResinBlockEntity be) {
        if (be.flashTicks > 0) be.flashTicks--;
        if (be.missFlashTicks > 0) be.missFlashTicks--;
        if (be.respawnTicks > 0) be.respawnTicks--;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, RpgResinBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        RpgResinTier tier = be.getTier();
        boolean changed = false;

        if (be.hitCooldownTicks > 0) be.hitCooldownTicks--;
        if (be.flashTicks > 0) {
            be.flashTicks--;
            changed = true;
        }
        if (be.missFlashTicks > 0) {
            be.missFlashTicks--;
            changed = true;
        }

        // 1. Creative regenerating resin cooldown -> refills sap pocket smoothly
        if (be.isRegenerating() && be.respawnTicks > 0) {
            be.respawnTicks -= 1 + com.example.mod_template.gather.Gathering.groveBonus(level, pos);
            if (be.respawnTicks <= 0) {
                be.respawnDuration = 0;
                serverLevel.setBlock(pos, state.setValue(RpgResinBlock.DEPLETED, false), Block.UPDATE_ALL);
                Vec3 p = ResinMinigameLogic.pocketCenterWorld(pos, be.getFacing());
                DustParticleOptions dust = new DustParticleOptions(
                    new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()), 0.9f);
                serverLevel.sendParticles(dust, p.x, p.y, p.z, 10, 0.14, 0.16, 0.14, 0.02);
                serverLevel.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.50f, 1.35f);
                changed = true;
            }
        } else if (be.active) {
            // 2. Idle return-to-rest when player walks away
            boolean near = serverLevel.getNearestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 11.0, false) != null;
            be.idleTicks += near ? 1 : 2;
            if (be.idleTicks >= tier.idleTimeoutTicks()) {
                be.resetToResting();
                changed = true;
            }
        }

        // 3. Subtle living ambient resin droplet splash particle on the ground puddle!
        if (!be.isOnCooldown() && (serverLevel.getGameTime() + Math.floorMod(pos.asLong(), 24)) % 24 == 0) {
            double dropH = be.findDropHeightBlocks();
            if (dropH >= 0.0 && serverLevel.random.nextFloat() < 0.55f) {
                Vec3 puddle = ResinMinigameLogic.puddleCenterWorld(pos, be.getFacing(), dropH);
                DustParticleOptions splash = new DustParticleOptions(
                    new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()), 0.65f);
                serverLevel.sendParticles(splash, puddle.x, puddle.y + 0.05, puddle.z, 2, 0.07, 0.02, 0.07, 0.01);
            }
        }

        if (changed) {
            be.setChanged();
            be.syncToClients();
        }
    }

    public void handleHarvestClick(ServerPlayer player, double hitX, double hitY, double hitZ) {
        if (!com.example.mod_template.gather.Gathering.begin(player, com.example.mod_template.gather.GatherKind.RESIN, getTier().ordinal(), worldPosition)) {
            return;
        }
        try {
            handleHarvestClick0(player, hitX, hitY, hitZ);
        } finally {
            com.example.mod_template.gather.Gathering.end();
        }
    }

    private void handleHarvestClick0(ServerPlayer player, double hitX, double hitY, double hitZ) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (hitCooldownTicks > 0 || isOnCooldown()) {
            return;
        }
        Vec3 hitWorld = new Vec3(hitX, hitY, hitZ);
        if (player.getEyePosition().distanceToSqr(hitWorld) > 64.0) {
            return;
        }

        RpgResinTier tier = getTier();
        Direction facing = getFacing();
        double dropH = Math.max(0.0, findDropHeightBlocks());
        boolean nightOrRain = isNightOrRain();
        float nowTicks = currentServerAnimTicks();

        CutOutcome outcome = ResinMinigameLogic.evaluateCutCompensated(tier, worldPosition, facing, dropH, cutsLanded, nowTicks, nightOrRain, hitWorld);

        if (outcome == CutOutcome.PERFECT || outcome == CutOutcome.GOOD) {
            boolean perfect = (outcome == CutOutcome.PERFECT);
            active = true;
            idleTicks = 0;
            hitCooldownTicks = 5;
            flashTicks = 7;
            cutsLanded++;
            combo++;
            com.example.mod_template.gather.GameWords.hit(player, perfect, cutsLanded, tier.cutsRequired());
            if (perfect) {
                perfectCuts++;
            }

            spawnHitParticles(serverLevel, hitWorld, tier, perfect);
            float pitch = Math.min(1.9f, 0.92f + combo * 0.11f + (perfect ? 0.14f : 0.0f));
            serverLevel.playSound(null, worldPosition, tier.cutSound(), SoundSource.BLOCKS, 0.80f, pitch);
            if (perfect) {
                serverLevel.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.65f, pitch + 0.18f);
            }

            if (cutsLanded >= tier.cutsRequired()) {
                com.example.mod_template.gather.Gathering.harvested(player, com.example.mod_template.profession.ProfessionXp.gathering(tier.ordinal(), 1, misses));
                completeHarvest(serverLevel, player, tier, facing, dropH, nightOrRain);
                return;
            }

            setChanged();
            syncToClients();
        } else {
            active = true;
            idleTicks = 0;
            hitCooldownTicks = 7;
            missFlashTicks = 10;
            combo = 0;
            com.example.mod_template.gather.GameWords.say(player, "miss", cutsLanded, tier.cutsRequired());
            if (!com.example.mod_template.gather.Gathering.forgive()) {
                misses++;
            }
            serverLevel.sendParticles(ParticleTypes.SMOKE, hitWorld.x, hitWorld.y, hitWorld.z, 7, 0.08, 0.08, 0.08, 0.02);
            if (outcome == CutOutcome.CRUST_TRAP) {
                serverLevel.sendParticles(
                    new DustParticleOptions(new Vector3f(0.92f, 0.18f, 0.20f), 1.0f),
                    hitWorld.x, hitWorld.y, hitWorld.z, 10, 0.10, 0.10, 0.10, 0.03
                );
                serverLevel.playSound(null, worldPosition, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 0.80f, 0.65f);
            } else {
                serverLevel.playSound(null, worldPosition, SoundEvents.HONEY_BLOCK_STEP, SoundSource.BLOCKS, 0.65f, 0.72f);
            }

            setChanged();
            syncToClients();
        }
    }

    private void completeHarvest(ServerLevel serverLevel, ServerPlayer player, RpgResinTier tier, Direction facing, double dropH, boolean nightOrRain) {
        double pristineRoll = serverLevel.random.nextDouble();
        ResinDropResult drops = ResinMinigameLogic.computeDrops(
            tier, dropH, tier.cutsRequired(), perfectCuts, misses, nightOrRain, serverLevel.random.nextFloat(), pristineRoll
        );
        double rhythm = misses == 0 ? 1.0 : Math.max(0.4, 1.0 - misses * 0.2);
        com.example.mod_template.gather.GatherBalance.sendSummary(player,
            com.example.mod_template.gather.GatherBalance.resolveFromCuts(
                tier.ordinal(), tier.cutsRequired(), perfectCuts, misses, rhythm, pristineRoll));

        Vec3 pocket = ResinMinigameLogic.pocketCenterWorld(worldPosition, facing);
        Vec3 puddle = ResinMinigameLogic.puddleCenterWorld(worldPosition, facing, dropH);
        DustParticleOptions dust = new DustParticleOptions(
            new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()), 1.15f);
        serverLevel.sendParticles(dust, pocket.x, pocket.y, pocket.z, 14, 0.18, 0.22, 0.18, 0.04);
        serverLevel.sendParticles(dust, puddle.x, puddle.y + 0.06, puddle.z, 10, 0.20, 0.05, 0.20, 0.03);
        serverLevel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, getBlockState()),
            pocket.x, pocket.y, pocket.z, 8, 0.14, 0.16, 0.14, 0.06);
        if (drops.quality() == HerbQuality.PRISTINE) {
            serverLevel.sendParticles(ParticleTypes.END_ROD, pocket.x, pocket.y + 0.12, pocket.z, 10, 0.20, 0.20, 0.20, 0.04);
        }

        Item dropItem = ModItems.resinDropFor(tier);
        if (drops.dropCount() > 0 && dropItem != null) {
            ItemStack stack = new ItemStack(dropItem, drops.dropCount());
            HerbQuality.writeToStack(stack, drops.quality());
            spawnDrop(serverLevel, pocket, stack);
        }
        Item essenceItem = ModItems.resinEssenceFor(tier);
        if (drops.essenceCount() > 0 && essenceItem != null) {
            spawnDrop(serverLevel, pocket.add(0.0, 0.10, 0.0), new ItemStack(essenceItem, drops.essenceCount()));
        }
        if (drops.xp() > 0) {
            ExperienceOrb.award(serverLevel, pocket, drops.xp());
        }

        serverLevel.playSound(null, worldPosition, tier.completeSound(), SoundSource.BLOCKS, 0.95f, 1.05f);
        if (drops.quality() == HerbQuality.PRISTINE) {
            serverLevel.playSound(null, worldPosition, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.45f, 1.55f);
        }

        if (isRegenerating()) {
            resetToResting();
            respawnDuration = com.example.mod_template.gather.Gathering.regrow(tier.regenCooldownTicks());
            respawnTicks = respawnDuration;
            serverLevel.setBlock(worldPosition, getBlockState().setValue(RpgResinBlock.DEPLETED, true), Block.UPDATE_ALL);
            setChanged();
            syncToClients();
        } else {
            serverLevel.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private static void spawnHitParticles(ServerLevel level, Vec3 at, RpgResinTier tier, boolean perfect) {
        DustParticleOptions dust = new DustParticleOptions(
            new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()),
            perfect ? 1.05f : 0.80f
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
            0.16 + level.random.nextDouble() * 0.05,
            (level.random.nextDouble() - 0.5) * 0.12
        );
        entity.setDefaultPickUpDelay();
        level.addFreshEntity(entity);
    }

    private void resetToResting() {
        active = false;
        cutsLanded = 0;
        perfectCuts = 0;
        misses = 0;
        combo = 0;
        idleTicks = 0;
        flashTicks = 0;
        missFlashTicks = 0;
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
        tag.putBoolean("Active", active);
        tag.putInt("Cuts", cutsLanded);
        tag.putInt("Perfect", perfectCuts);
        tag.putInt("Misses", misses);
        tag.putInt("Combo", combo);
        tag.putInt("Idle", idleTicks);
        tag.putInt("Flash", flashTicks);
        tag.putInt("MissFlash", missFlashTicks);
        tag.putInt("Respawn", respawnTicks);
        tag.putInt("RespawnDur", respawnDuration);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        active = tag.getBoolean("Active");
        cutsLanded = tag.getInt("Cuts");
        perfectCuts = tag.getInt("Perfect");
        misses = tag.getInt("Misses");
        combo = tag.getInt("Combo");
        idleTicks = tag.getInt("Idle");
        flashTicks = tag.getInt("Flash");
        missFlashTicks = tag.getInt("MissFlash");
        respawnTicks = tag.getInt("Respawn");
        respawnDuration = tag.getInt("RespawnDur");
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
