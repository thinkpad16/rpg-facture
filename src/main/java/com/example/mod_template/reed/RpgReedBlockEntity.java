package com.example.mod_template.reed;

import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.reed.ReedMinigameLogic.CutOutcome;
import com.example.mod_template.reed.ReedMinigameLogic.ReedDropResult;
import com.example.mod_template.registry.ModBlockEntities;
import com.example.mod_template.registry.ModItems;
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
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Block entity hosted on the {@code LOWER} half of each 2-block tall {@link RpgReedBlock} cattail clump.
 * Handles all 4 wetland harvesting minigames, soft ambient pollen/firefly particles,
 * creative regenerating regrowth, and zero chat/actionbar gameplay spam!
 */
public class RpgReedBlockEntity extends BlockEntity {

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

    public RpgReedBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RPG_REED, pos, state);
    }

    public RpgReedTier getTier() {
        if (getBlockState().getBlock() instanceof RpgReedBlock r) {
            return r.getTier();
        }
        return RpgReedTier.RIVER_CATTAIL;
    }

    public int getVariant() {
        return getBlockState().hasProperty(RpgReedBlock.VARIANT) ? getBlockState().getValue(RpgReedBlock.VARIANT) : 0;
    }

    public boolean isWaterlogged() {
        return getBlockState().hasProperty(RpgReedBlock.WATERLOGGED) && getBlockState().getValue(RpgReedBlock.WATERLOGGED);
    }

    public boolean isRegenerating() {
        return getBlockState().getBlock() instanceof RpgReedBlock r && r.isRegenerating();
    }

    public boolean isOnCooldown() {
        return respawnTicks > 0 || (isRegenerating() && getBlockState().getValue(RpgReedBlock.DEPLETED));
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

    public static void clientTick(Level level, BlockPos pos, BlockState state, RpgReedBlockEntity be) {
        if (be.flashTicks > 0) be.flashTicks--;
        if (be.missFlashTicks > 0) be.missFlashTicks--;
        if (be.respawnTicks > 0) be.respawnTicks--;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, RpgReedBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        RpgReedTier tier = be.getTier();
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

        // 1. Creative regenerating reed cooldown -> regrows both halves cleanly
        if (be.respawnTicks > 0) {
            be.respawnTicks -= 1 + com.example.mod_template.gather.Gathering.groveBonus(level, pos);
            if (be.respawnTicks == 0) {
                be.setDepletedBothHalves(serverLevel, false);
                serverLevel.playSound(null, pos, SoundEvents.GRASS_PLACE, SoundSource.BLOCKS, 0.55f, 1.15f);
                spawnColorDust(serverLevel, new Vec3(pos.getX() + 0.5, pos.getY() + 1.4, pos.getZ() + 0.5), tier.highlightRgb(), 8, 0.25);
            }
            changed = true;
        } else if (be.active) {
            be.idleTicks++;
            if (be.idleTicks >= 240) {
                be.resetSession();
                changed = true;
            }
        }

        // 2. Subtle ambient particles (cattail fluff wisps / golden breeze pollen / warm marsh fireflies)
        if (!be.isOnCooldown() && ((level.getGameTime() + Math.floorMod(pos.asLong(), 40)) % 22 == 0)) {
            if (tier == RpgReedTier.LANTERN_REED) {
                Vec3 fly = ReedMinigameLogic.lanternFireflyWorld(pos, be.getVariant(), be.cutsLanded, be.currentServerAnimTicks(), be.isNightOrRain());
                spawnColorDust(serverLevel, fly, 0xFFE89E, 1, 0.04);
            } else if (tier == RpgReedTier.GOLDEN_SEDGE && serverLevel.random.nextFloat() < 0.45f) {
                spawnColorDust(serverLevel, new Vec3(pos.getX() + 0.5, pos.getY() + 1.65, pos.getZ() + 0.5), 0xF5DD8A, 1, 0.22);
            }
        }

        if (changed) {
            be.syncToClients();
        }
    }

    public void handleHarvestClick(ServerPlayer player, double hitX, double hitY, double hitZ) {
        if (!com.example.mod_template.gather.Gathering.begin(player, com.example.mod_template.gather.GatherKind.REED, getTier().ordinal(), worldPosition)) {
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
        if (player.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5) > 49.0) {
            return;
        }

        RpgReedTier tier = getTier();
        int variant = getVariant();
        float animTicks = currentServerAnimTicks();
        Vec3 hitWorld = new Vec3(hitX, hitY, hitZ);

        active = true;
        idleTicks = 0;
        hitCooldownTicks = 5;

        CutOutcome outcome = ReedMinigameLogic.evaluateCutCompensated(
            tier, worldPosition, variant, cutsLanded, animTicks, isNightOrRain(), hitWorld
        );

        Vec3 nodePos = ReedMinigameLogic.nodeWorldPos(tier, worldPosition, variant, cutsLanded, animTicks);

        switch (outcome) {
            case PERFECT -> {
                cutsLanded++;
                com.example.mod_template.gather.GameWords.hit(player, true, cutsLanded, tier.requiredCuts());
                perfectCuts++;
                combo++;
                flashTicks = 8;
                float pitch = 1.02f + Math.min(0.45f, combo * 0.08f);
                serverLevel.playSound(null, worldPosition, tier.cutSound(), SoundSource.BLOCKS, 0.80f, pitch);
                serverLevel.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.30f, 1.32f + combo * 0.06f);
                spawnColorDust(serverLevel, nodePos, tier.highlightRgb(), 10, 0.14);
                serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER, nodePos.x, nodePos.y, nodePos.z, 2, 0.08, 0.08, 0.08, 0.01);
            }
            case GOOD -> {
                cutsLanded++;
                com.example.mod_template.gather.GameWords.hit(player, false, cutsLanded, tier.requiredCuts());
                combo = 0;
                flashTicks = 6;
                serverLevel.playSound(null, worldPosition, tier.cutSound(), SoundSource.BLOCKS, 0.72f, 0.94f);
                spawnColorDust(serverLevel, nodePos, tier.primaryRgb(), 7, 0.14);
            }
            case THORN_TRAP -> {
                com.example.mod_template.gather.GameWords.say(player, "thorn_trap", cutsLanded, tier.requiredCuts());
                misses += 2;
                combo = 0;
                missFlashTicks = 12;
                serverLevel.playSound(null, worldPosition, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 0.85f, 0.65f);
                serverLevel.playSound(null, worldPosition, SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, SoundSource.BLOCKS, 0.45f, 1.10f);
                spawnColorDust(serverLevel, hitWorld, 0x8A2B24, 12, 0.18);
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
                serverLevel.playSound(null, worldPosition, SoundEvents.GRASS_STEP, SoundSource.BLOCKS, 0.60f, 0.72f);
                serverLevel.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, getBlockState()),
                    hitWorld.x, hitWorld.y, hitWorld.z, 5, 0.10, 0.10, 0.10, 0.02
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

    private void completeHarvest(ServerLevel serverLevel, ServerPlayer player, RpgReedTier tier) {
        double pristineRoll = serverLevel.random.nextDouble();
        ReedDropResult res = ReedMinigameLogic.computeDrops(
            tier,
            isWaterlogged(),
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

        Vec3 dropAt = new Vec3(worldPosition.getX() + 0.5, worldPosition.getY() + 1.35, worldPosition.getZ() + 0.5);

        Item mainDropItem = ModItems.reedDropFor(tier);
        ItemStack mainStack = new ItemStack(mainDropItem, res.dropCount());
        HerbQuality.writeToStack(mainStack, res.quality());
        serverLevel.addFreshEntity(new ItemEntity(serverLevel, dropAt.x, dropAt.y, dropAt.z, mainStack));

        if (res.essenceCount() > 0 && ModItems.reedEssenceFor(tier) != null) {
            ItemStack essenceStack = new ItemStack(ModItems.reedEssenceFor(tier), res.essenceCount());
            serverLevel.addFreshEntity(new ItemEntity(serverLevel, dropAt.x, dropAt.y + 0.15, dropAt.z, essenceStack));
        }

        if (res.xp() > 0) {
            ExperienceOrb.award(serverLevel, dropAt, res.xp());
        }

        serverLevel.playSound(null, worldPosition, tier.harvestSound(), SoundSource.BLOCKS, 0.90f, 1.05f);
        if (res.quality() == HerbQuality.PRISTINE) {
            serverLevel.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.65f, 1.28f);
            serverLevel.sendParticles(ParticleTypes.WAX_ON, dropAt.x, dropAt.y, dropAt.z, 10, 0.25, 0.30, 0.25, 0.02);
        }
        spawnColorDust(serverLevel, dropAt, tier.highlightRgb(), 14, 0.28);

        resetSession();
        if (isRegenerating()) {
            respawnDuration = com.example.mod_template.gather.Gathering.regrow(Math.max(100, tier.regenCooldownTicks()));
            respawnTicks = respawnDuration;
            setDepletedBothHalves(serverLevel, true);
            syncToClients();
        } else {
            boolean water = isWaterlogged();
            BlockPos topPos = worldPosition.above();
            if (serverLevel.getBlockState(topPos).getBlock() instanceof RpgReedBlock) {
                serverLevel.setBlock(topPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            serverLevel.setBlock(
                worldPosition,
                water ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(),
                Block.UPDATE_ALL
            );
        }
    }

    private void setDepletedBothHalves(ServerLevel serverLevel, boolean depleted) {
        BlockState lower = getBlockState();
        if (lower.hasProperty(RpgReedBlock.DEPLETED)) {
            serverLevel.setBlock(worldPosition, lower.setValue(RpgReedBlock.DEPLETED, depleted), Block.UPDATE_ALL);
        }
        BlockPos topPos = worldPosition.above();
        BlockState upper = serverLevel.getBlockState(topPos);
        if (upper.is(lower.getBlock()) && upper.getValue(RpgReedBlock.HALF) == DoubleBlockHalf.UPPER) {
            serverLevel.setBlock(topPos, upper.setValue(RpgReedBlock.DEPLETED, depleted), Block.UPDATE_ALL);
        }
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
            new DustParticleOptions(new Vector3f(r, g, b), 0.9f),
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
