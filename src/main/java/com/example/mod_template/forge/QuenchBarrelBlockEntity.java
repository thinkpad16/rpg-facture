package com.example.mod_template.forge;

import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * BlockEntity for {@link QuenchBarrelBlock} managing a submerged metal workpiece cooling dynamically
 * in water, boiling steam animation ticks, and cumulative heat evaporation of barrel water.
 */
public final class QuenchBarrelBlockEntity extends BlockEntity {

    private ItemStack storedItem = ItemStack.EMPTY;
    private float itemTempC = ForgeMetalLogic.AMBIENT_TEMP_C;
    private int steamTicks;
    private float evapHeatAccum;
    private int syncTicker;
    private int dipFlashTicks;
    private boolean lastDipPerfect;
    private long lastDipGameTime;
    private int dipPulseTier = 2;
    private int dipPulseComplex = 2;
    private float dipPulseMatDiff;
    /** What was poured in instead of water for a special quench; null: an ordinary barrel. */
    @Nullable
    private com.example.mod_template.smith.Tempering.Kind infusion;

    public record RetrievedMetal(ItemStack item, float tempC) { }

    public QuenchBarrelBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.QUENCH_BARREL, pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, QuenchBarrelBlockEntity be) {
        int waterLevel = state.getValue(QuenchBarrelBlock.WATER_LEVEL);
        boolean dirty = false;

        if (be.steamTicks > 0) {
            be.steamTicks--;
            if (be.steamTicks == 0) {
                dirty = true;
            }
        }
        if (be.dipFlashTicks > 0) {
            be.dipFlashTicks--;
        }

        if (!be.storedItem.isEmpty() && be.itemTempC > ForgeMetalLogic.AMBIENT_TEMP_C) {
            float prevTemp = be.itemTempC;
            if (waterLevel > 0) {
                be.itemTempC = ForgeMetalLogic.coolInWaterStep(be.itemTempC);
                float delta = prevTemp - be.itemTempC;
                if (delta > 0.0f) {
                    be.steamTicks = Math.max(be.steamTicks, 24);
                    be.consumeEvaporationHeat(level, pos, state, delta);
                    dirty = true;

                    // Continuous boiling steam bubbles & hiss while hot metal cools underwater!
                    if (level instanceof ServerLevel sl && (level.getGameTime() % 3L == 0L)) {
                        double waterY = pos.getY() + QuenchBarrelBlock.waterSurfacePx(waterLevel) / 16.0;
                        sl.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, waterY + 0.06, pos.getZ() + 0.5, 2, 0.16, 0.06, 0.16, 0.025);
                        sl.sendParticles(ParticleTypes.BUBBLE_POP, pos.getX() + 0.5, waterY, pos.getZ() + 0.5, 3, 0.18, 0.02, 0.18, 0.015);
                    }
                    if (level.getGameTime() % 14L == 0L && be.itemTempC > 140.0f) {
                        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.35f, 1.15f + level.random.nextFloat() * 0.25f);
                    }
                    // Final satisfying tempered-steel chime + water settle when reaching ambient temperature!
                    if (be.itemTempC <= ForgeMetalLogic.AMBIENT_TEMP_C + 0.5f && prevTemp > ForgeMetalLogic.AMBIENT_TEMP_C + 0.5f) {
                        be.itemTempC = ForgeMetalLogic.AMBIENT_TEMP_C;
                        level.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.30f, 1.15f);
                        level.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 0.24f, 1.60f);
                        if (level instanceof ServerLevel sl) {
                            double waterY = pos.getY() + QuenchBarrelBlock.waterSurfacePx(waterLevel) / 16.0;
                            sl.sendParticles(ParticleTypes.BUBBLE_POP, pos.getX() + 0.5, waterY + 0.04, pos.getZ() + 0.5, 8, 0.18, 0.04, 0.18, 0.02);
                        }
                    }
                }
            } else {
                // Dry barrel: metal cools slowly in open air
                be.itemTempC = ForgeMetalLogic.coolInAir(be.itemTempC, 1L);
                if (Math.abs(prevTemp - be.itemTempC) > 0.05f) {
                    dirty = true;
                }
            }
        }

        if (dirty) {
            be.setChanged();
        }

        be.syncTicker++;
        if (be.syncTicker >= 5) {
            be.syncTicker = 0;
            if (be.steamTicks > 0 || (!be.storedItem.isEmpty() && be.itemTempC > ForgeMetalLogic.AMBIENT_TEMP_C)) {
                be.syncToClients();
            }
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, QuenchBarrelBlockEntity be) {
        if (be.steamTicks > 0) {
            be.steamTicks--;
        }
        if (be.dipFlashTicks > 0) {
            be.dipFlashTicks--;
        }
    }

    /** Records an instant dip-quench from Forge Tongs: boils water briefly and accumulates evaporation heat. */
    public void recordDirectQuench(Level level, BlockPos pos, BlockState state, float quenchedTempC) {
        recordDirectQuench(level, pos, state, quenchedTempC, false, 2, 2, 0f);
    }

    /** Records a rhythmic dip-quench with synced client plunge flash &amp; timing-ring parameters. */
    public void recordDirectQuench(Level level, BlockPos pos, BlockState state, float quenchedTempC,
                                   boolean perfectBeat, int tier, int complexity, float matDiff) {
        float released = Math.max(0.0f, quenchedTempC - ForgeMetalLogic.AMBIENT_TEMP_C);
        if (released <= 20.0f) {
            return;
        }
        steamTicks = Math.max(steamTicks, 64);
        dipFlashTicks = 18;
        lastDipPerfect = perfectBeat;
        lastDipGameTime = level.getGameTime();
        dipPulseTier = tier;
        dipPulseComplex = complexity;
        dipPulseMatDiff = matDiff;
        consumeEvaporationHeat(level, pos, state, released);
        setChanged();
        syncToClients();
    }

    private void consumeEvaporationHeat(Level level, BlockPos pos, BlockState state, float heatDeltaC) {
        int wl = state.getValue(QuenchBarrelBlock.WATER_LEVEL);
        if (wl <= 0) {
            return;
        }
        evapHeatAccum += heatDeltaC;
        if (evapHeatAccum >= ForgeMetalLogic.QUENCH_EVAPORATION_THRESHOLD_C) {
            evapHeatAccum -= ForgeMetalLogic.QUENCH_EVAPORATION_THRESHOLD_C;
            level.setBlock(pos, state.setValue(QuenchBarrelBlock.WATER_LEVEL, Math.max(0, wl - 1)), Block.UPDATE_ALL);
        }
    }

    /** Places one metal bar inside the quenching barrel, preserving its live temperature. */
    public boolean insertMetal(ItemStack single, float tempC) {
        if (!storedItem.isEmpty() || single.isEmpty() || infusion != null) {
            return false;
        }
        if (ForgeWork.legendPending(single) || ((ForgeWork.isForged(single) || ForgeWork.needsMidQuench(single))
            && (tempC < ForgeWork.QUENCH_MIN_C || getBlockState().getValue(QuenchBarrelBlock.WATER_LEVEL) <= 0))) {
            return false;
        }
        ItemStack copy = single.copyWithCount(1);
        ForgeMetalLogic.clearStackTemperature(copy);
        storedItem = copy;
        itemTempC = Mth.clamp(tempC, ForgeMetalLogic.AMBIENT_TEMP_C, ForgeMetalLogic.MAX_BLAST_TEMP_C);
        if (getBlockState().getValue(QuenchBarrelBlock.WATER_LEVEL) > 0) {
            if (com.example.mod_template.smith.ForgeWork.isForged(copy) && level != null) {
                // a forged blade let into the water becomes the piece, quenched if it went in hot
                storedItem = com.example.mod_template.smith.ForgeWork.finish(copy,
                    itemTempC >= com.example.mod_template.smith.ForgeWork.QUENCH_MIN_C, level.registryAccess());
            } else if (com.example.mod_template.smith.ForgeWork.needsMidQuench(copy)
                && itemTempC >= com.example.mod_template.smith.ForgeWork.QUENCH_MIN_C) {
                // soaking a hot mid-forge blank underwater also resolves its mid-quench cleanly (no rhythm bonus)
                com.example.mod_template.smith.ForgeWork.setNeedsMidQuench(copy, false);
                com.example.mod_template.smith.ForgeWork.setNeedsReheat(copy, true);
            } else {
                com.example.mod_template.smith.ForgeWork.quenched(copy, itemTempC); // a forged piece soaked hot is quenched
            }
        }
        if (itemTempC >= 120.0f && getBlockState().getValue(QuenchBarrelBlock.WATER_LEVEL) > 0) {
            steamTicks = Math.max(steamTicks, 40);
        }
        setChanged();
        syncToClients();
        return true;
    }

    @Nullable
    public RetrievedMetal extractMetal() {
        if (storedItem.isEmpty()) {
            return null;
        }
        ItemStack out = storedItem;
        float temp = itemTempC;
        storedItem = ItemStack.EMPTY;
        itemTempC = ForgeMetalLogic.AMBIENT_TEMP_C;
        setChanged();
        syncToClients();
        return new RetrievedMetal(out, temp);
    }

    @Nullable
    public com.example.mod_template.smith.Tempering.Kind infusion() {
        return infusion;
    }

    public void setInfusion(@Nullable com.example.mod_template.smith.Tempering.Kind infusion) {
        this.infusion = infusion;
        setChanged();
        syncToClients();
    }

    public void dropContents(Level level, BlockPos pos) {
        if (infusion != null) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, com.example.mod_template.smith.Tempering.infusion(infusion));
            infusion = null;
        }
        if (!storedItem.isEmpty()) {
            ItemStack drop = storedItem.copy();
            ForgeMetalLogic.writeStackTemperature(drop, itemTempC, level.getGameTime());
            com.example.mod_template.smith.ForgeWork.settle(drop);
            if (com.example.mod_template.smith.ForgeWork.isForged(drop)) {
                drop = com.example.mod_template.smith.ForgeWork.finish(drop, false, level.registryAccess());
            }
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, drop);
            storedItem = ItemStack.EMPTY;
            itemTempC = ForgeMetalLogic.AMBIENT_TEMP_C;
        }
    }

    public boolean hasItem() {
        return !storedItem.isEmpty();
    }

    public ItemStack storedItem() {
        return storedItem;
    }

    public float itemTempC() {
        return itemTempC;
    }

    public boolean isSteaming() {
        return steamTicks > 0;
    }

    public float steamIntensity() {
        return Mth.clamp(steamTicks / 60.0f, 0.0f, 1.0f);
    }

    public float dipFlashProgress() {
        return Mth.clamp(dipFlashTicks / 18.0f, 0.0f, 1.0f);
    }

    public boolean lastDipPerfect() {
        return lastDipPerfect;
    }

    public long lastDipGameTime() {
        return lastDipGameTime;
    }

    public int dipPulseTier() {
        return dipPulseTier;
    }

    public int dipPulseComplex() {
        return dipPulseComplex;
    }

    public float dipPulseMatDiff() {
        return dipPulseMatDiff;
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
        tag.putFloat("ItemTempC", itemTempC);
        tag.putInt("SteamTicks", steamTicks);
        tag.putFloat("EvapHeat", evapHeatAccum);
        tag.putInt("DipFlash", dipFlashTicks);
        tag.putBoolean("DipPerfect", lastDipPerfect);
        tag.putLong("LastDipTime", lastDipGameTime);
        tag.putInt("DipTier", dipPulseTier);
        tag.putInt("DipComplex", dipPulseComplex);
        tag.putFloat("DipMatDiff", dipPulseMatDiff);
        if (infusion != null) {
            tag.putString("Infusion", infusion.id());
        }
        if (!storedItem.isEmpty()) {
            Tag saved = storedItem.save(registries);
            if (saved instanceof CompoundTag itemTag) {
                tag.put("StoredItem", itemTag);
            }
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        itemTempC = Mth.clamp(tag.getFloat("ItemTempC"), ForgeMetalLogic.AMBIENT_TEMP_C, ForgeMetalLogic.MAX_BLAST_TEMP_C);
        steamTicks = Math.max(0, tag.getInt("SteamTicks"));
        evapHeatAccum = Math.max(0.0f, tag.getFloat("EvapHeat"));
        dipFlashTicks = Math.max(0, tag.getInt("DipFlash"));
        lastDipPerfect = tag.getBoolean("DipPerfect");
        lastDipGameTime = tag.getLong("LastDipTime");
        dipPulseTier = tag.contains("DipTier") ? tag.getInt("DipTier") : 2;
        dipPulseComplex = tag.contains("DipComplex") ? tag.getInt("DipComplex") : 2;
        dipPulseMatDiff = tag.getFloat("DipMatDiff");
        infusion = com.example.mod_template.smith.Tempering.Kind.byId(tag.getString("Infusion"));
        storedItem = tag.contains("StoredItem", Tag.TAG_COMPOUND)
            ? ItemStack.parseOptional(registries, tag.getCompound("StoredItem"))
            : ItemStack.EMPTY;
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
