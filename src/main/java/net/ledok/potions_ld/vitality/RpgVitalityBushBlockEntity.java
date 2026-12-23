package net.ledok.potions_ld.vitality;

import com.example.mod_template.herb.HerbQuality;
import net.ledok.potions_ld.blocks.entity.BlockEntityTypeRegistry;
import net.ledok.potions_ld.registry.ItemRegistry;
import net.ledok.potions_ld.vitality.VitalityMinigameLogic.CutOutcome;
import net.ledok.potions_ld.vitality.VitalityMinigameLogic.VitalityDropResult;
import net.minecraft.core.BlockPos;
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
 * Block entity driving the diegetic 3D Vitality Bush berry-harvesting minigame,
 * synchronized animations, idle return-to-rest, quality-graded vitality herb drops,
 * rare seed drops, and infinite staged visual regrowth for creative regenerating bushes.
 * <p>
 * Pure visual & audio feedback only — zero chat or actionbar text spam!
 */
public class RpgVitalityBushBlockEntity extends BlockEntity {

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
    private long serverAnimTicks;
    private long clientAnimTicks;

    public RpgVitalityBushBlockEntity(BlockPos pos, BlockState state) {
        super(BlockEntityTypeRegistry.RPG_VITALITY_BUSH, pos, state);
    }

    public RpgVitalityTier getTier() {
        if (getBlockState().getBlock() instanceof RpgVitalityBushBlock bush) {
            return bush.getTier();
        }
        return RpgVitalityTier.TIER_1;
    }

    public boolean isRegenerating() {
        return getBlockState().getBlock() instanceof RpgVitalityBushBlock bush && bush.isRegenerating();
    }

    public boolean isMature() {
        return getBlockState().getBlock() instanceof RpgVitalityBushBlock
            && getBlockState().getValue(RpgVitalityBushBlock.STAGE) == 2;
    }

    public long bushSeed() {
        long h = worldPosition.asLong() * 0x9E3779B97F4A7C15L;
        h ^= (h >>> 33);
        return h;
    }

    public boolean isActive() { return active; }
    public int cutsLanded() { return cutsLanded; }
    public int misses() { return misses; }
    public int flashTicks() { return flashTicks; }
    public int missFlashTicks() { return missFlashTicks; }
    public boolean isRegrowing() { return respawnTicks > 0 || !isMature(); }

    public float regrowthProgress() {
        if (respawnTicks <= 0 || respawnDuration <= 0) {
            if (isMature()) {
                return 1.0f;
            }
            return getBlockState().getBlock() instanceof RpgVitalityBushBlock
                ? getBlockState().getValue(RpgVitalityBushBlock.STAGE) / 2.0f
                : 0.0f;
        }
        return Math.max(0.0f, Math.min(1.0f, 1.0f - (float) respawnTicks / (float) respawnDuration));
    }

    public float interpolatedAnimTicks(float partialTick) {
        if (level != null) {
            long phaseOffset = Math.floorMod(worldPosition.asLong(), 256);
            return ((level.getGameTime() + phaseOffset) & 0xFFFFFL) + partialTick;
        }
        return serverAnimTicks + partialTick;
    }

    public float currentServerAnimTicks() {
        if (level != null) {
            long phaseOffset = Math.floorMod(worldPosition.asLong(), 256);
            return (float) ((level.getGameTime() + phaseOffset) & 0xFFFFFL);
        }
        return (float) serverAnimTicks;
    }

    public boolean isNightOrRain() {
        return level != null && (level.isNight() || level.isRaining());
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, RpgVitalityBushBlockEntity be) {
        be.clientAnimTicks++;
        if (be.flashTicks > 0) be.flashTicks--;
        if (be.missFlashTicks > 0) be.missFlashTicks--;
        if (be.respawnTicks > 0) be.respawnTicks--;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, RpgVitalityBushBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        RpgVitalityTier tier = be.getTier();
        be.serverAnimTicks++;

        if (be.hitCooldownTicks > 0) be.hitCooldownTicks--;
        if (be.flashTicks > 0) be.flashTicks--;
        if (be.missFlashTicks > 0) be.missFlashTicks--;

        // 1. Staged visual regrowth for creative regenerating vitality bushes (stage 0 -> 1 at 50% -> 2 at 100%)
        if (be.isRegenerating() && (be.respawnTicks > 0 || state.getValue(RpgVitalityBushBlock.STAGE) < 2)) {
            if (be.respawnTicks > 0) {
                be.respawnTicks -= 1 + com.example.mod_template.gather.Gathering.groveBonus(level, pos);
            }
            float prog = be.regrowthProgress();
            int curStage = state.getValue(RpgVitalityBushBlock.STAGE);
            if (be.respawnTicks <= 0) {
                be.respawnDuration = 0;
                if (curStage < 2) {
                    serverLevel.setBlock(pos, state.setValue(RpgVitalityBushBlock.STAGE, 2), Block.UPDATE_ALL);
                }
                DustParticleOptions dust = new DustParticleOptions(
                    new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()), 0.95f);
                serverLevel.sendParticles(dust, pos.getX() + 0.5, pos.getY() + 0.60, pos.getZ() + 0.5, 12, 0.25, 0.24, 0.25, 0.02);
                serverLevel.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.55f, 1.32f);
                be.setChanged();
                be.syncToClients();
            } else if (prog >= 0.5f && curStage == 0) {
                serverLevel.setBlock(pos, state.setValue(RpgVitalityBushBlock.STAGE, 1), Block.UPDATE_ALL);
                serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.45, pos.getZ() + 0.5, 5, 0.20, 0.18, 0.20, 0.02);
                be.setChanged();
                be.syncToClients();
            }
            return;
        }

        // Non-mature wild seed sprouts simply wait for natural growth / bone meal
        if (!be.isMature()) {
            return;
        }

        // 2. Gentle idle return-to-rest when the player stops harvesting or walks away
        if (be.active) {
            boolean playerNear = serverLevel.getNearestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 10.0, false) != null;
            be.idleTicks += playerNear ? 1 : 2;
            if (be.idleTicks >= tier.idleTimeoutTicks()) {
                be.resetToResting();
                DustParticleOptions dust = new DustParticleOptions(
                    new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()), 0.72f);
                serverLevel.sendParticles(dust, pos.getX() + 0.5, pos.getY() + 0.60, pos.getZ() + 0.5, 6, 0.20, 0.18, 0.20, 0.02);
                be.setChanged();
                be.syncToClients();
            }
        }

        // 3. Subtle ambient vitality berry sparkle on mature bushes
        if ((be.serverAnimTicks & 31L) == (Math.floorMod(pos.asLong(), 32)) && serverLevel.random.nextFloat() < 0.38f) {
            Vec3 target = VitalityMinigameLogic.activeTargetLocal(tier, be.cutsLanded, be.bushSeed());
            DustParticleOptions dust = new DustParticleOptions(
                new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()), 0.70f);
            serverLevel.sendParticles(
                dust,
                pos.getX() + target.x,
                pos.getY() + target.y + 0.06,
                pos.getZ() + target.z,
                1, 0.08, 0.08, 0.08, 0.01
            );
        }
    }

    /** Processes a 3D berry-plucking click sent from the client handler. */
    public void handleCutAttempt(ServerPlayer player, float hitX, float hitY, float hitZ) {
        if (!com.example.mod_template.gather.Gathering.begin(player, com.example.mod_template.gather.GatherKind.VITALITY, getTier().ordinal(), worldPosition)) {
            return;
        }
        try {
            handleCutAttempt0(player, hitX, hitY, hitZ);
        } finally {
            com.example.mod_template.gather.Gathering.end();
        }
    }

    private void handleCutAttempt0(ServerPlayer player, float hitX, float hitY, float hitZ) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (hitCooldownTicks > 0 || isRegrowing()) {
            return;
        }
        Vec3 blockCenter = Vec3.atCenterOf(worldPosition);
        if (player.getEyePosition().distanceToSqr(blockCenter) > 64.0) {
            return;
        }

        RpgVitalityTier tier = getTier();
        boolean nightOrRain = isNightOrRain();
        Vec3 hitLocal = new Vec3(hitX, hitY, hitZ);

        float nowTicks = currentServerAnimTicks();
        CutOutcome outcome = VitalityMinigameLogic.evaluateCutCompensated(tier, cutsLanded, bushSeed(), nowTicks, nightOrRain, hitLocal);

        Vec3 fxWorld = new Vec3(
            worldPosition.getX() + hitLocal.x,
            worldPosition.getY() + hitLocal.y,
            worldPosition.getZ() + hitLocal.z
        );

        if (outcome == CutOutcome.PERFECT || outcome == CutOutcome.GOOD) {
            boolean perfect = (outcome == CutOutcome.PERFECT);
            active = true;
            idleTicks = 0;
            hitCooldownTicks = 5;
            flashTicks = 7;
            cutsLanded++;
            combo++;
            if (perfect) {
                perfectCuts++;
            }

            spawnCutParticles(serverLevel, fxWorld, tier, perfect);
            float pitch = Math.min(1.9f, 0.90f + combo * 0.10f + (perfect ? 0.14f : 0.0f));
            serverLevel.playSound(null, worldPosition, tier.cutSound(), SoundSource.BLOCKS, 0.80f, pitch);
            if (perfect) {
                serverLevel.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.70f, pitch + 0.18f);
            }

            if (cutsLanded >= tier.cutsRequired()) {
                com.example.mod_template.gather.Gathering.harvested(player, com.example.mod_template.profession.ProfessionXp.gathering(tier.ordinal(), 1, misses));
                completeHarvest(serverLevel, player, tier, nightOrRain);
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
            if (!com.example.mod_template.gather.Gathering.forgive()) {
                misses++;
            }
            serverLevel.sendParticles(ParticleTypes.SMOKE, fxWorld.x, fxWorld.y, fxWorld.z, 7, 0.08, 0.08, 0.08, 0.02);
            if (outcome == CutOutcome.BRAMBLE_THORN) {
                serverLevel.sendParticles(
                    new DustParticleOptions(new Vector3f(0.92f, 0.16f, 0.18f), 1.0f),
                    fxWorld.x, fxWorld.y, fxWorld.z, 10, 0.10, 0.10, 0.10, 0.03
                );
                serverLevel.playSound(null, worldPosition, SoundEvents.SWEET_BERRY_BUSH_BREAK, SoundSource.BLOCKS, 0.85f, 0.65f);
            } else {
                serverLevel.playSound(null, worldPosition, SoundEvents.AZALEA_LEAVES_BREAK, SoundSource.BLOCKS, 0.72f, 0.74f);
            }

            setChanged();
            syncToClients();
        }
    }

    private void completeHarvest(ServerLevel serverLevel, ServerPlayer player, RpgVitalityTier tier, boolean nightOrRain) {
        double pristineRoll = serverLevel.random.nextDouble();
        VitalityDropResult drops = VitalityMinigameLogic.computeDrops(
            tier,
            tier.cutsRequired(),
            perfectCuts,
            misses,
            nightOrRain,
            serverLevel.random.nextFloat(),
            pristineRoll
        );
        double rhythm = misses == 0 ? 1.0 : Math.max(0.4, 1.0 - misses * 0.2);
        com.example.mod_template.gather.GatherBalance.sendSummary(player,
            com.example.mod_template.gather.GatherBalance.resolveFromCuts(
                tier.ordinal(), tier.cutsRequired(), perfectCuts, misses, rhythm, pristineRoll));

        Vec3 popPos = new Vec3(worldPosition.getX() + 0.5, worldPosition.getY() + 0.60, worldPosition.getZ() + 0.5);
        DustParticleOptions dust = new DustParticleOptions(
            new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()), 1.15f);
        serverLevel.sendParticles(dust, popPos.x, popPos.y, popPos.z, 20, 0.28, 0.26, 0.28, 0.04);
        serverLevel.sendParticles(
            new BlockParticleOption(ParticleTypes.BLOCK, getBlockState()),
            popPos.x, popPos.y, popPos.z, 10, 0.22, 0.20, 0.22, 0.08
        );
        if (drops.quality() == HerbQuality.PRISTINE) {
            serverLevel.sendParticles(ParticleTypes.END_ROD, popPos.x, popPos.y + 0.15, popPos.z, 10, 0.22, 0.22, 0.22, 0.05);
        }

        // Spawn quality-tagged Vitality Fruits/Herbs + rare Vitality Seed + XP
        Item herbItem = ItemRegistry.herbFor(tier);
        if (drops.herbCount() > 0 && herbItem != null) {
            ItemStack herbStack = new ItemStack(herbItem, drops.herbCount());
            HerbQuality.writeToStack(herbStack, drops.quality());
            spawnDrop(serverLevel, popPos, herbStack);
        }
        Item seedItem = ItemRegistry.seedFor(tier);
        if (drops.seedCount() > 0 && seedItem != null) {
            spawnDrop(serverLevel, popPos.add(0.0, 0.12, 0.0), new ItemStack(seedItem, drops.seedCount()));
        }
        if (drops.xp() > 0) {
            ExperienceOrb.award(serverLevel, popPos, drops.xp());
        }

        serverLevel.playSound(null, worldPosition, tier.completeSound(), SoundSource.BLOCKS, 0.95f, 1.05f);
        if (drops.quality() == HerbQuality.PRISTINE) {
            serverLevel.playSound(null, worldPosition, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.50f, 1.55f);
        }

        if (isRegenerating()) {
            resetToResting();
            respawnDuration = com.example.mod_template.gather.Gathering.regrow(tier.regenCooldownTicks());
            respawnTicks = respawnDuration;
            serverLevel.setBlock(worldPosition, getBlockState().setValue(RpgVitalityBushBlock.STAGE, 0), Block.UPDATE_ALL);
            setChanged();
            syncToClients();
        } else {
            serverLevel.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private void spawnCutParticles(ServerLevel level, Vec3 at, RpgVitalityTier tier, boolean perfect) {
        DustParticleOptions dust = new DustParticleOptions(
            new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()),
            perfect ? 1.05f : 0.78f
        );
        level.sendParticles(dust, at.x, at.y, at.z, perfect ? 12 : 7, 0.08, 0.08, 0.08, 0.03);
        if (perfect) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x, at.y, at.z, 4, 0.08, 0.08, 0.08, 0.02);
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
        tag.putLong("Anim", serverAnimTicks);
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
        long syncedAnim = tag.getLong("Anim");
        serverAnimTicks = syncedAnim;
        if (level != null && level.isClientSide) {
            if (Math.abs(clientAnimTicks - syncedAnim) > 6) {
                clientAnimTicks = syncedAnim;
            }
        } else {
            clientAnimTicks = syncedAnim;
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
