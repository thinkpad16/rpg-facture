package com.example.mod_template.bamboo;

import com.example.mod_template.bamboo.BambooMinigameLogic.BambooDropResult;
import com.example.mod_template.bamboo.BambooMinigameLogic.CutOutcome;
import com.example.mod_template.bamboo.RpgBambooBlock.BambooSection;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.registry.ModBlockEntities;
import com.example.mod_template.registry.ModBlocks;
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
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Block entity managing a whole vertical {@link BambooStalk} from its canonical bottom {@code BASE} block:
 * handles vertical joint-slicing minigames, cascading stalk felling, idle return-to-rest,
 * and full multi-block regrowth for creative regenerating bamboo stalks. Zero chat/actionbar text!
 */
public class RpgBambooBlockEntity extends BlockEntity {

    private static final ThreadLocal<Boolean> INTERNAL_HARVESTING = ThreadLocal.withInitial(() -> Boolean.FALSE);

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
    private int storedRegenHeight;
    private boolean disruptedWhileActive;

    public RpgBambooBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RPG_BAMBOO, pos, state);
    }

    public static boolean isInternalHarvesting() {
        return Boolean.TRUE.equals(INTERNAL_HARVESTING.get());
    }

    public boolean wasDisruptedWhileActive() {
        return disruptedWhileActive;
    }

    public RpgBambooTier getTier() {
        if (getBlockState().getBlock() instanceof RpgBambooBlock b) {
            return b.getTier();
        }
        return RpgBambooTier.JADE;
    }

    public boolean isRegenerating() {
        return getBlockState().getBlock() instanceof RpgBambooBlock b && b.isRegenerating();
    }

    public BambooStalk discoverStalk() {
        if (level == null) {
            return new BambooStalk(worldPosition.immutable(), 1, getTier(), isRegenerating());
        }
        return BambooStalk.discover(level, worldPosition, getTier(), isRegenerating());
    }

    public boolean isBaseController() {
        return level == null || !BambooStalk.matches(level, worldPosition.below(), getTier(), isRegenerating());
    }

    public boolean isActive() { return active; }
    public int cutsLanded() { return cutsLanded; }
    public int misses() { return misses; }
    public int flashTicks() { return flashTicks; }
    public int missFlashTicks() { return missFlashTicks; }
    public boolean isOnCooldown() { return respawnTicks > 0 || (isRegenerating() && getBlockState().getValue(RpgBambooBlock.DEPLETED)); }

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

    public static void clientTick(Level level, BlockPos pos, BlockState state, RpgBambooBlockEntity be) {
        if (be.flashTicks > 0) be.flashTicks--;
        if (be.missFlashTicks > 0) be.missFlashTicks--;
        if (be.respawnTicks > 0) be.respawnTicks--;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, RpgBambooBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel) || !be.isBaseController()) {
            return;
        }
        RpgBambooTier tier = be.getTier();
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

        // 1. Creative regenerating bamboo regrowth: smoothly restores the entire multi-block stalk height!
        if (be.isRegenerating() && be.respawnTicks > 0) {
            be.respawnTicks -= 1 + com.example.mod_template.gather.Gathering.groveBonus(level, pos);
            if (be.respawnTicks <= 0) {
                be.respawnDuration = 0;
                int restoreH = Math.max(1, Math.min(BambooStalk.MAX_HEIGHT, be.storedRegenHeight > 0 ? be.storedRegenHeight : 3));
                be.restoreRegeneratingStalk(serverLevel, restoreH);
                DustParticleOptions dust = new DustParticleOptions(
                    new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()), 0.95f);
                for (int y = 0; y < restoreH; y++) {
                    serverLevel.sendParticles(dust, pos.getX() + 0.5, pos.getY() + y + 0.5, pos.getZ() + 0.5, 5, 0.22, 0.25, 0.22, 0.02);
                }
                serverLevel.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.55f, 1.38f);
                changed = true;
            }
        } else if (be.active) {
            // 2. Idle return-to-rest when player walks away
            boolean playerNear = serverLevel.getNearestPlayer(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 11.0, false) != null;
            be.idleTicks += playerNear ? 1 : 2;
            if (be.idleTicks >= tier.idleTimeoutTicks()) {
                be.resetToResting();
                changed = true;
            }
        }

        if (changed) {
            be.setChanged();
            be.syncToClients();
        }
    }

    /** Routes a cut click from any segment of the bamboo stalk to the bottom base controller. */
    public void handleCutClick(ServerPlayer player, double hitX, double hitY, double hitZ) {
        if (!com.example.mod_template.gather.Gathering.begin(player, com.example.mod_template.gather.GatherKind.BAMBOO, getTier().ordinal(), worldPosition)) {
            return;
        }
        try {
            handleCutClick0(player, hitX, hitY, hitZ);
        } finally {
            com.example.mod_template.gather.Gathering.end();
        }
    }

    private void handleCutClick0(ServerPlayer player, double hitX, double hitY, double hitZ) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        BambooStalk stalk = discoverStalk();
        if (!stalk.basePos().equals(worldPosition)) {
            if (serverLevel.getBlockEntity(stalk.basePos()) instanceof RpgBambooBlockEntity baseBe) {
                baseBe.handleControllerCut(player, stalk, new Vec3(hitX, hitY, hitZ));
            }
            return;
        }
        handleControllerCut(player, stalk, new Vec3(hitX, hitY, hitZ));
    }

    private void handleControllerCut(ServerPlayer player, BambooStalk stalk, Vec3 hitWorld) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (hitCooldownTicks > 0 || isOnCooldown()) {
            return;
        }
        if (player.getEyePosition().distanceToSqr(hitWorld) > 64.0) {
            return;
        }

        RpgBambooTier tier = getTier();
        boolean nightOrRain = isNightOrRain();
        float nowTicks = currentServerAnimTicks();

        CutOutcome outcome = BambooMinigameLogic.evaluateCutCompensated(stalk, cutsLanded, nowTicks, nightOrRain, hitWorld);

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
            com.example.mod_template.gather.GameWords.hit(player, perfect, cutsLanded, stalk.totalCutsRequired());

            spawnCutParticles(serverLevel, hitWorld, tier, perfect);
            float pitch = Math.min(1.95f, 0.90f + combo * 0.11f + (perfect ? 0.14f : 0.0f));
            serverLevel.playSound(null, BlockPos.containing(hitWorld), tier.cutSound(), SoundSource.BLOCKS, 0.80f, pitch);
            if (perfect) {
                serverLevel.playSound(null, BlockPos.containing(hitWorld), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.65f, pitch + 0.18f);
            }

            int totalCuts = stalk.totalCutsRequired();
            if (cutsLanded >= totalCuts) {
                com.example.mod_template.gather.Gathering.harvested(player, com.example.mod_template.profession.ProfessionXp.gathering(tier.ordinal(), stalk.height(), misses));
                completeHarvest(serverLevel, player, stalk, totalCuts, nightOrRain, hitWorld);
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
            com.example.mod_template.gather.GameWords.say(player, "miss", cutsLanded, stalk.totalCutsRequired());
            if (!com.example.mod_template.gather.Gathering.forgive()) {
                misses++;
            }
            serverLevel.sendParticles(ParticleTypes.SMOKE, hitWorld.x, hitWorld.y, hitWorld.z, 7, 0.09, 0.08, 0.09, 0.02);
            if (outcome == CutOutcome.THORN_KNOT) {
                serverLevel.sendParticles(
                    new DustParticleOptions(new Vector3f(0.92f, 0.18f, 0.20f), 1.0f),
                    hitWorld.x, hitWorld.y, hitWorld.z, 10, 0.10, 0.10, 0.10, 0.03
                );
                serverLevel.playSound(null, BlockPos.containing(hitWorld), SoundEvents.SWEET_BERRY_BUSH_BREAK, SoundSource.BLOCKS, 0.82f, 0.68f);
            } else {
                serverLevel.playSound(null, BlockPos.containing(hitWorld), SoundEvents.BAMBOO_BREAK, SoundSource.BLOCKS, 0.65f, 0.68f);
            }

            setChanged();
            syncToClients();
        }
    }

    private void completeHarvest(
        ServerLevel serverLevel,
        ServerPlayer player,
        BambooStalk stalk,
        int totalCuts,
        boolean nightOrRain,
        Vec3 lastHitWorld
    ) {
        RpgBambooTier tier = getTier();
        double pristineRoll = serverLevel.random.nextDouble();
        BambooDropResult drops = BambooMinigameLogic.computeDrops(
            tier,
            stalk.height(),
            totalCuts,
            perfectCuts,
            misses,
            nightOrRain,
            serverLevel.random.nextFloat(),
            pristineRoll
        );
        double rhythm = misses == 0 ? 1.0 : Math.max(0.4, 1.0 - misses * 0.2);
        com.example.mod_template.gather.GatherBalance.sendSummary(player,
            com.example.mod_template.gather.GatherBalance.resolveFromCuts(
                tier.ordinal(), totalCuts, perfectCuts, misses, rhythm, pristineRoll));

        // Cascading visual pop all the way up the bamboo stalk!
        DustParticleOptions dust = new DustParticleOptions(
            new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()), 1.1f);
        BlockParticleOption blockPart = new BlockParticleOption(ParticleTypes.BLOCK, getBlockState());
        for (int y = 0; y < stalk.height(); y++) {
            BlockPos segPos = stalk.basePos().above(y);
            serverLevel.sendParticles(dust, segPos.getX() + 0.5, segPos.getY() + 0.5, segPos.getZ() + 0.5, 6, 0.22, 0.28, 0.22, 0.04);
            serverLevel.sendParticles(blockPart, segPos.getX() + 0.5, segPos.getY() + 0.5, segPos.getZ() + 0.5, 5, 0.16, 0.24, 0.16, 0.07);
        }
        if (drops.quality() == HerbQuality.PRISTINE) {
            serverLevel.sendParticles(ParticleTypes.END_ROD, lastHitWorld.x, lastHitWorld.y + 0.15, lastHitWorld.z, 10, 0.22, 0.28, 0.22, 0.05);
        }

        Vec3 dropAt = new Vec3(stalk.basePos().getX() + 0.5, stalk.basePos().getY() + 0.6, stalk.basePos().getZ() + 0.5);
        Item stalkItem = ModItems.bambooStalkFor(tier);
        if (drops.stalkCount() > 0 && stalkItem != null) {
            ItemStack stack = new ItemStack(stalkItem, drops.stalkCount());
            HerbQuality.writeToStack(stack, drops.quality());
            spawnDrop(serverLevel, dropAt, stack);
        }
        Item essenceItem = ModItems.bambooEssenceFor(tier);
        if (drops.essenceCount() > 0 && essenceItem != null) {
            spawnDrop(serverLevel, dropAt.add(0.0, 0.12, 0.0), new ItemStack(essenceItem, drops.essenceCount()));
        }
        if (drops.xp() > 0) {
            ExperienceOrb.award(serverLevel, dropAt, drops.xp());
        }

        serverLevel.playSound(null, stalk.basePos(), tier.completeSound(), SoundSource.BLOCKS, 0.95f, 1.08f);
        if (drops.quality() == HerbQuality.PRISTINE) {
            serverLevel.playSound(null, stalk.basePos(), SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.45f, 1.55f);
        }

        INTERNAL_HARVESTING.set(Boolean.TRUE);
        try {
            if (isRegenerating()) {
                storedRegenHeight = stalk.height();
                resetToResting();
                respawnDuration = com.example.mod_template.gather.Gathering.regrow(tier.regenCooldownTicks());
                respawnTicks = respawnDuration;
                // Trim upper segments cleanly & set bottom base stub to DEPLETED=true
                for (int y = stalk.height() - 1; y >= 1; y--) {
                    serverLevel.setBlock(stalk.basePos().above(y), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
                serverLevel.setBlock(stalk.basePos(), getBlockState()
                    .setValue(RpgBambooBlock.SECTION, BambooSection.SINGLE)
                    .setValue(RpgBambooBlock.DEPLETED, true), Block.UPDATE_ALL);
                setChanged();
                syncToClients();
            } else {
                // Fell the whole bamboo stalk from top down!
                for (int y = stalk.height() - 1; y >= 0; y--) {
                    serverLevel.setBlock(stalk.basePos().above(y), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        } finally {
            INTERNAL_HARVESTING.set(Boolean.FALSE);
        }
    }

    private void restoreRegeneratingStalk(ServerLevel serverLevel, int height) {
        INTERNAL_HARVESTING.set(Boolean.TRUE);
        try {
            RpgBambooBlock block = ModBlocks.regeneratingBambooFor(getTier());
            int actualH = 1;
            for (int y = 1; y < height; y++) {
                BlockPos p = worldPosition.above(y);
                BlockState st = serverLevel.getBlockState(p);
                if (!st.isAir() && !st.is(block)) {
                    break;
                }
                actualH++;
            }
            for (int y = 0; y < actualH; y++) {
                BambooSection sec;
                if (actualH == 1) sec = BambooSection.SINGLE;
                else if (y == 0) sec = BambooSection.BASE;
                else if (y == actualH - 1) sec = BambooSection.CROWN;
                else sec = BambooSection.STEM;
                serverLevel.setBlock(worldPosition.above(y), block.defaultBlockState()
                    .setValue(RpgBambooBlock.SECTION, sec)
                    .setValue(RpgBambooBlock.DEPLETED, false), Block.UPDATE_ALL);
            }
        } finally {
            INTERNAL_HARVESTING.set(Boolean.FALSE);
        }
    }

    public static void handleStalkDisruption(ServerLevel level, BlockPos brokenPos, RpgBambooTier tier, boolean regenerating) {
        BlockPos cur = brokenPos.below();
        int steps = 0;
        while (steps < BambooStalk.MAX_HEIGHT && BambooStalk.matches(level, cur, tier, regenerating)) {
            if (!BambooStalk.matches(level, cur.below(), tier, regenerating)) {
                if (level.getBlockEntity(cur) instanceof RpgBambooBlockEntity baseBe && baseBe.active) {
                    baseBe.resetToResting();
                    baseBe.setChanged();
                    baseBe.syncToClients();
                }
                break;
            }
            cur = cur.below();
            steps++;
        }
        if (level.getBlockEntity(brokenPos) instanceof RpgBambooBlockEntity brokenBe && brokenBe.active) {
            brokenBe.disruptedWhileActive = true;
        }
    }

    private static void spawnCutParticles(ServerLevel level, Vec3 at, RpgBambooTier tier, boolean perfect) {
        DustParticleOptions dust = new DustParticleOptions(
            new Vector3f(tier.particleR(), tier.particleG(), tier.particleB()),
            perfect ? 1.05f : 0.78f
        );
        level.sendParticles(dust, at.x, at.y, at.z, perfect ? 12 : 7, 0.10, 0.06, 0.10, 0.03);
        if (perfect) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x, at.y, at.z, 3, 0.10, 0.08, 0.10, 0.02);
        }
    }

    private static void spawnDrop(ServerLevel level, Vec3 pos, ItemStack stack) {
        ItemEntity entity = new ItemEntity(level, pos.x, pos.y, pos.z, stack);
        entity.setDeltaMovement(
            (level.random.nextDouble() - 0.5) * 0.12,
            0.18 + level.random.nextDouble() * 0.06,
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
        tag.putInt("RegenH", storedRegenHeight);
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
        storedRegenHeight = tag.getInt("RegenH");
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
