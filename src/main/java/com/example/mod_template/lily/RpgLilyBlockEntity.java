package com.example.mod_template.lily;

import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.lily.LilyMinigameLogic.CutOutcome;
import com.example.mod_template.lily.LilyMinigameLogic.LilyDropResult;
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
 * Block entity powering floating RPG water lilies:
 * manages all 4 pond-surface harvesting minigames, gentle pollen/water-ripple particles,
 * closed-bud creative regrowth, and pond-cluster drop bonus. Zero chat/actionbar gameplay text!
 */
public class RpgLilyBlockEntity extends BlockEntity {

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

    public RpgLilyBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RPG_LILY, pos, state);
    }

    public RpgLilyTier getTier() {
        if (getBlockState().getBlock() instanceof RpgLilyBlock l) {
            return l.getTier();
        }
        return RpgLilyTier.MEADOW;
    }

    public Direction getFacing() {
        return getBlockState().hasProperty(RpgLilyBlock.FACING) ? getBlockState().getValue(RpgLilyBlock.FACING) : Direction.NORTH;
    }

    public int getVariant() {
        return getBlockState().hasProperty(RpgLilyBlock.VARIANT) ? getBlockState().getValue(RpgLilyBlock.VARIANT) : 0;
    }

    public boolean isRegenerating() {
        return getBlockState().getBlock() instanceof RpgLilyBlock l && l.isRegenerating();
    }

    public boolean isOnCooldown() {
        return respawnTicks > 0 || (isRegenerating() && getBlockState().getValue(RpgLilyBlock.DEPLETED));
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

    public static void clientTick(Level level, BlockPos pos, BlockState state, RpgLilyBlockEntity be) {
        if (be.flashTicks > 0) be.flashTicks--;
        if (be.missFlashTicks > 0) be.missFlashTicks--;
        if (be.respawnTicks > 0) be.respawnTicks--;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, RpgLilyBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        RpgLilyTier tier = be.getTier();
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

        // 1. Creative regenerating lily cooldown -> bloom opens back from closed bud
        if (be.respawnTicks > 0) {
            be.respawnTicks -= 1 + com.example.mod_template.gather.Gathering.groveBonus(level, pos);
            if (be.respawnTicks == 0) {
                serverLevel.setBlock(pos, state.setValue(RpgLilyBlock.DEPLETED, false), Block.UPDATE_ALL);
                serverLevel.playSound(null, pos, SoundEvents.LILY_PAD_PLACE, SoundSource.BLOCKS, 0.55f, 1.18f);
                spawnColorDust(serverLevel, new Vec3(pos.getX() + 0.5, pos.getY() + 0.35, pos.getZ() + 0.5), tier.highlightRgb(), 8, 0.22);
            }
            changed = true;
        } else if (be.active) {
            be.idleTicks++;
            if (be.idleTicks >= 240) {
                be.resetSession();
                changed = true;
            }
        }

        // 2. Subtle pond-surface ambient particles (only gentle water sparkle on Moondew Lily)
        if (!be.isOnCooldown() && tier == RpgLilyTier.MOONDEW
            && ((level.getGameTime() + Math.floorMod(pos.asLong(), 40)) % 26 == 0)) {
            Vec3 orb = LilyMinigameLogic.moondewOrbWorld(pos, be.getFacing(), be.getVariant(), be.cutsLanded, be.currentServerAnimTicks(), be.isNightOrRain());
            spawnColorDust(serverLevel, orb, 0xFFF5C4, 1, 0.04);
        }

        if (changed) {
            be.syncToClients();
        }
    }

    public void handleHarvestClick(ServerPlayer player, double hitX, double hitY, double hitZ) {
        if (!com.example.mod_template.gather.Gathering.begin(player, com.example.mod_template.gather.GatherKind.LILY, getTier().ordinal(), worldPosition)) {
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
        if (player.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 0.3, worldPosition.getZ() + 0.5) > 49.0) {
            return;
        }

        RpgLilyTier tier = getTier();
        Direction facing = getFacing();
        int variant = getVariant();
        float animTicks = currentServerAnimTicks();
        Vec3 hitWorld = new Vec3(hitX, hitY, hitZ);

        active = true;
        idleTicks = 0;
        hitCooldownTicks = 5;

        CutOutcome outcome = LilyMinigameLogic.evaluateCutCompensated(
            tier, worldPosition, facing, variant, cutsLanded, animTicks, isNightOrRain(), hitWorld
        );
        Vec3 flowerPos = LilyMinigameLogic.flowerCenterWorld(tier, worldPosition, facing, variant, cutsLanded);

        switch (outcome) {
            case PERFECT -> {
                cutsLanded++;
                com.example.mod_template.gather.GameWords.hit(player, true, cutsLanded, tier.requiredCuts());
                perfectCuts++;
                combo++;
                flashTicks = 8;
                float pitch = 1.04f + Math.min(0.45f, combo * 0.08f);
                serverLevel.playSound(null, worldPosition, tier.cutSound(), SoundSource.BLOCKS, 0.80f, pitch);
                serverLevel.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.28f, 1.32f + combo * 0.06f);
                spawnColorDust(serverLevel, flowerPos, tier.highlightRgb(), 10, 0.14);
                serverLevel.sendParticles(ParticleTypes.SPLASH, flowerPos.x, worldPosition.getY() + 0.06, flowerPos.z, 4, 0.18, 0.02, 0.18, 0.02);
            }
            case GOOD -> {
                cutsLanded++;
                com.example.mod_template.gather.GameWords.hit(player, false, cutsLanded, tier.requiredCuts());
                combo = 0;
                flashTicks = 6;
                serverLevel.playSound(null, worldPosition, tier.cutSound(), SoundSource.BLOCKS, 0.72f, 0.94f);
                spawnColorDust(serverLevel, flowerPos, tier.primaryRgb(), 7, 0.14);
            }
            case BEETLE_TRAP -> {
                com.example.mod_template.gather.GameWords.say(player, "beetle_trap", cutsLanded, tier.requiredCuts());
                misses += 2;
                combo = 0;
                missFlashTicks = 12;
                serverLevel.playSound(null, worldPosition, SoundEvents.SILVERFISH_STEP, SoundSource.BLOCKS, 0.85f, 1.35f);
                serverLevel.playSound(null, worldPosition, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.35f, 1.45f);
                spawnColorDust(serverLevel, hitWorld, 0x5A3518, 10, 0.16);
                syncToClients();
                return;
            }
            case MISS -> {
                com.example.mod_template.gather.GameWords.say(player, "miss", cutsLanded, tier.requiredCuts());
                if (!com.example.mod_template.gather.Gathering.forgive()) {
                    misses++;
                }
                combo = 0;
                missFlashTicks = 8;
                serverLevel.playSound(null, worldPosition, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.32f, 1.15f);
                serverLevel.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, getBlockState()),
                    hitWorld.x, hitWorld.y, hitWorld.z, 5, 0.10, 0.08, 0.10, 0.02
                );
                syncToClients();
                return;
            }
        }

        if (cutsLanded >= tier.requiredCuts()) {
            com.example.mod_template.gather.Gathering.harvested(player, com.example.mod_template.profession.ProfessionXp.gathering(tier.ordinal(), 1, misses));
            completeHarvest(serverLevel, player, tier);
        } else {
            syncToClients();
        }
    }

    private void completeHarvest(ServerLevel serverLevel, ServerPlayer player, RpgLilyTier tier) {
        int nearbyLilies = countNearbyLilies(serverLevel);
        double pristineRoll = serverLevel.random.nextDouble();
        LilyDropResult res = LilyMinigameLogic.computeDrops(
            tier,
            nearbyLilies,
            cutsLanded,
            perfectCuts,
            misses,
            false,
            serverLevel.random.nextFloat(),
            pristineRoll
        );
        double rhythm = misses == 0 ? 1.0 : Math.max(0.4, 1.0 - misses * 0.2);
        com.example.mod_template.gather.GatherBalance.sendSummary(player,
            com.example.mod_template.gather.GatherBalance.resolveFromCuts(
                tier.ordinal(), cutsLanded, perfectCuts, misses, rhythm, pristineRoll));

        Vec3 dropAt = new Vec3(worldPosition.getX() + 0.5, worldPosition.getY() + 0.45, worldPosition.getZ() + 0.5);

        ItemStack mainStack = new ItemStack(ModItems.lilyDropFor(tier), res.dropCount());
        HerbQuality.writeToStack(mainStack, res.quality());
        serverLevel.addFreshEntity(new ItemEntity(serverLevel, dropAt.x, dropAt.y, dropAt.z, mainStack));

        if (res.essenceCount() > 0 && ModItems.lilyEssenceFor(tier) != null) {
            ItemStack essenceStack = new ItemStack(ModItems.lilyEssenceFor(tier), res.essenceCount());
            serverLevel.addFreshEntity(new ItemEntity(serverLevel, dropAt.x, dropAt.y + 0.12, dropAt.z, essenceStack));
        }

        if (res.xp() > 0) {
            ExperienceOrb.award(serverLevel, dropAt, res.xp());
        }

        serverLevel.playSound(null, worldPosition, tier.harvestSound(), SoundSource.BLOCKS, 0.85f, 1.06f);
        if (res.quality() == HerbQuality.PRISTINE) {
            serverLevel.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.60f, 1.30f);
            serverLevel.sendParticles(ParticleTypes.WAX_ON, dropAt.x, dropAt.y, dropAt.z, 9, 0.22, 0.18, 0.22, 0.02);
        }
        serverLevel.sendParticles(ParticleTypes.SPLASH, dropAt.x, worldPosition.getY() + 0.08, dropAt.z, 8, 0.24, 0.04, 0.24, 0.03);
        spawnColorDust(serverLevel, dropAt, tier.highlightRgb(), 12, 0.24);

        resetSession();
        if (isRegenerating()) {
            respawnDuration = com.example.mod_template.gather.Gathering.regrow(Math.max(100, tier.regenCooldownTicks()));
            respawnTicks = respawnDuration;
            serverLevel.setBlock(worldPosition, getBlockState().setValue(RpgLilyBlock.DEPLETED, true), Block.UPDATE_ALL);
            syncToClients();
        } else {
            serverLevel.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private int countNearbyLilies(ServerLevel level) {
        int count = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) continue;
                Block b = level.getBlockState(worldPosition.offset(dx, 0, dz)).getBlock();
                if (b instanceof RpgLilyBlock || b == Blocks.LILY_PAD) {
                    count++;
                }
            }
        }
        return count;
    }

    private void resetSession() {
        active = false;
        cutsLanded = 0;
        perfectCuts = 0;
        misses = 0;
        combo = 0;
        idleTicks = 0;
        flashTicks = 0;
        missFlashTicks = 0;
    }

    private static void spawnColorDust(ServerLevel level, Vec3 at, int rgb, int count, double spread) {
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;
        level.sendParticles(
            new DustParticleOptions(new Vector3f(r, g, b), 0.85f),
            at.x, at.y, at.z, count, spread, spread, spread, 0.015
        );
    }

    private void syncToClients() {
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Active", active);
        tag.putInt("CutsLanded", cutsLanded);
        tag.putInt("PerfectCuts", perfectCuts);
        tag.putInt("Misses", misses);
        tag.putInt("Combo", combo);
        tag.putInt("FlashTicks", flashTicks);
        tag.putInt("MissFlashTicks", missFlashTicks);
        tag.putInt("RespawnTicks", respawnTicks);
        tag.putInt("RespawnDuration", respawnDuration);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        active = tag.getBoolean("Active");
        cutsLanded = tag.getInt("CutsLanded");
        perfectCuts = tag.getInt("PerfectCuts");
        misses = tag.getInt("Misses");
        combo = tag.getInt("Combo");
        flashTicks = tag.getInt("FlashTicks");
        missFlashTicks = tag.getInt("MissFlashTicks");
        respawnTicks = tag.getInt("RespawnTicks");
        respawnDuration = tag.getInt("RespawnDuration");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    @Nullable
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
