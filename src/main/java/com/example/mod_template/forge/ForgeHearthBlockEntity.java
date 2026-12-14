package com.example.mod_template.forge;

import com.example.mod_template.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Controller BlockEntity (anchored at {@link ForgeHearthBlock.HearthPart#X0_Y0_Z0}) driving real-life
 * blacksmith forge thermodynamics for the monumental 3x3x2 Forge Hearth: coal fuel burn, leather bellows
 * airflow blast, 5 dynamic coal heat stages across the 4 firepot cells, and up to 3 visible heated metal bars.
 */
public final class ForgeHearthBlockEntity extends BlockEntity {

    public static final int SLOT_COUNT = 3;
    public static final int BELLOWS_ANIM_DURATION = 16;

    private int fuelTicks;
    /** How much coal was laid in since the hearth was last empty: the heap keeps that size while it burns. */
    private int heapTicks;
    private boolean lit;
    private float hearthTempC = ForgeMetalLogic.AMBIENT_TEMP_C;
    private float airflow;

    private final ItemStack[] workpieces = new ItemStack[] {
        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY
    };
    private final float[] workpieceTempsC = new float[] {
        ForgeMetalLogic.AMBIENT_TEMP_C, ForgeMetalLogic.AMBIENT_TEMP_C, ForgeMetalLogic.AMBIENT_TEMP_C
    };

    private int bellowsAnimTicks;
    private float prevBellowsAnim;
    private int syncTicker;

    public record ExtractedMetal(ItemStack item, float tempC) { }

    public ForgeHearthBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FORGE_HEARTH, pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ForgeHearthBlockEntity be) {
        if (!state.getValue(ForgeHearthBlock.PART).isController()) {
            return;
        }
        boolean dirty = false;

        if (be.bellowsAnimTicks > 0) {
            be.bellowsAnimTicks--;
        }

        if (be.lit) {
            int burn = ForgeMetalLogic.fuelBurnPerTick(be.airflow);
            be.fuelTicks = Math.max(0, be.fuelTicks - burn);
            if (be.fuelTicks <= 0) {
                be.lit = false;
                be.heapTicks = 0; // burnt out: the heap is gone
                dirty = true;
                be.syncToClients();
            }
        }

        float nextAirflow = ForgeMetalLogic.stepAirflow(be.airflow);
        if (Math.abs(nextAirflow - be.airflow) > 1e-4f) {
            be.airflow = nextAirflow;
        }

        float prevTemp = be.hearthTempC;
        be.hearthTempC = ForgeMetalLogic.stepHearthTemp(be.hearthTempC, be.lit, be.airflow);
        if (Math.abs(be.hearthTempC - prevTemp) > 0.05f) {
            dirty = true;
        }

        boolean hasAnyMetal = false;
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = be.workpieces[i];
            if (!stack.isEmpty()) {
                hasAnyMetal = true;
                ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(stack);
                float nextItemTemp = ForgeMetalLogic.stepWorkpieceTemp(be.workpieceTempsC[i], be.hearthTempC, profile);
                if (Math.abs(nextItemTemp - be.workpieceTempsC[i]) > 0.05f) {
                    be.workpieceTempsC[i] = nextItemTemp;
                    dirty = true;
                }
            }
        }

        // Sync visual HEAT_STAGE (0..4) across the 4 firepot cells & controller for live coal glow + light!
        int desiredStage = ForgeMetalLogic.heatStageFor(be.lit, be.hearthTempC);
        if (state.getValue(ForgeHearthBlock.HEAT_STAGE) != desiredStage) {
            be.updateFirepotHeatStage(level, pos, state, desiredStage);
            dirty = true;
        }

        if (dirty) {
            be.setChanged();
        }

        be.syncTicker++;
        if (be.syncTicker >= 8) {
            be.syncTicker = 0;
            if (be.lit || be.hearthTempC > ForgeMetalLogic.AMBIENT_TEMP_C + 1.0f || hasAnyMetal) {
                be.syncToClients();
            }
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, ForgeHearthBlockEntity be) {
        be.prevBellowsAnim = be.bellowsAnimTicks;
        if (be.bellowsAnimTicks > 0) {
            be.bellowsAnimTicks--;
        }
    }

    private void updateFirepotHeatStage(Level level, BlockPos originPos, BlockState originState, int stage) {
        Direction facing = originState.getValue(ForgeHearthBlock.FACING);
        level.setBlock(originPos, originState.setValue(ForgeHearthBlock.HEAT_STAGE, stage), Block.UPDATE_ALL);
        for (ForgeHearthBlock.HearthPart part : ForgeHearthBlock.HearthPart.values()) {
            if (part.isFirepot()) {
                BlockPos cellPos = ForgeHearthBlock.partPos(originPos, facing, part);
                BlockState cellState = level.getBlockState(cellPos);
                if (cellState.is(originState.getBlock()) && cellState.getValue(ForgeHearthBlock.PART) == part) {
                    level.setBlock(cellPos, cellState.setValue(ForgeHearthBlock.HEAT_STAGE, stage), Block.UPDATE_ALL);
                }
            }
        }
    }

    public boolean addFuel(int ticks) {
        return addFuel(ticks, 1) > 0;
    }

    /** Pours up to {@code count} pieces of fuel worth {@code ticks} each; returns how many went in. */
    public int addFuel(int ticks, int count) {
        int used = 0;
        while (used < count && ticks > 0 && fuelTicks < ForgeMetalLogic.MAX_FUEL_TICKS) {
            fuelTicks = Math.min(ForgeMetalLogic.MAX_FUEL_TICKS, fuelTicks + ticks);
            used++;
        }
        heapTicks = Math.max(heapTicks, fuelTicks);
        if (used > 0) {
            setChanged();
            syncToClients();
        }
        return used;
    }



    public boolean ignite() {
        if (lit || fuelTicks <= 0) {
            return false;
        }
        lit = true;
        hearthTempC = Math.max(hearthTempC, 340.0f);
        airflow = Math.max(airflow, 0.20f);
        if (level != null && !level.isClientSide) {
            int stage = ForgeMetalLogic.heatStageFor(lit, hearthTempC);
            updateFirepotHeatStage(level, worldPosition, getBlockState(), stage);
        }
        setChanged();
        syncToClients();
        return true;
    }

    public boolean extinguish() {
        boolean changed = lit || hearthTempC > ForgeMetalLogic.AMBIENT_TEMP_C + 5.0f;
        lit = false;
        airflow = 0.0f;
        hearthTempC = ForgeMetalLogic.AMBIENT_TEMP_C;
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (workpieceTempsC[i] > ForgeMetalLogic.AMBIENT_TEMP_C + 5.0f) {
                changed = true;
            }
            workpieceTempsC[i] = ForgeMetalLogic.AMBIENT_TEMP_C;
        }
        if (changed && level != null && !level.isClientSide) {
            updateFirepotHeatStage(level, worldPosition, getBlockState(), 0);
            setChanged();
            syncToClients();
        }
        return changed;
    }

    /** Pumps the giant side-mounted leather bellows: animates boards, injects blast airflow, and erupts sparks! */
    public void pumpBellows() {
        pumpBellows(1f);
    }

    /** {@code boost}: «Ковальські міхи» heat the hearth 15/30% more with each pump. */
    public void pumpBellows(float boost) {
        bellowsAnimTicks = BELLOWS_ANIM_DURATION;
        if (lit) {
            airflow = ForgeMetalLogic.pumpAirflow(airflow);
            hearthTempC = Math.min(ForgeMetalLogic.MAX_BLAST_TEMP_C, hearthTempC + 38.0f * boost);
            if (level instanceof ServerLevel sl) {
                Direction facing = getBlockState().getValue(ForgeHearthBlock.FACING);
                // Grand firepot heart in world coords: GX=16.0, GY=21.0, GZ=14.0
                double[] firePos = localGlobalToWorld(worldPosition, facing, 16.0, 21.0, 14.0);
                sl.sendParticles(ParticleTypes.FLAME, firePos[0], firePos[1], firePos[2], 11, 0.36, 0.12, 0.30, 0.035);
                sl.sendParticles(ParticleTypes.LAVA, firePos[0], firePos[1] + 0.08, firePos[2], 5, 0.28, 0.06, 0.24, 0.025);
                // Tall centered chimney flue plume (GX=16.0, GY=48.6, GZ=8.5)
                double[] fluePos = localGlobalToWorld(worldPosition, facing, 16.0, 48.6, 8.5);
                sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, fluePos[0], fluePos[1], fluePos[2], 4, 0.16, 0.06, 0.16, 0.05);
                if (hearthTempC >= 850.0f) {
                    sl.sendParticles(ParticleTypes.FLAME, fluePos[0], fluePos[1], fluePos[2], 3, 0.12, 0.06, 0.12, 0.035);
                }
            }
        } else if (level instanceof ServerLevel sl) {
            Direction facing = getBlockState().getValue(ForgeHearthBlock.FACING);
            double[] firePos = localGlobalToWorld(worldPosition, facing, 16.0, 20.8, 14.0);
            sl.sendParticles(ParticleTypes.SMOKE, firePos[0], firePos[1], firePos[2], 6, 0.32, 0.06, 0.24, 0.015);
        }
        setChanged();
        syncToClients();
    }

    public boolean insertMetal(ItemStack single, float tempC) {
        if (single.isEmpty()) {
            return false;
        }
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (workpieces[i].isEmpty()) {
                ItemStack copy = single.copyWithCount(1);
                ForgeMetalLogic.clearStackTemperature(copy);
                workpieces[i] = copy;
                workpieceTempsC[i] = Mth.clamp(tempC, ForgeMetalLogic.AMBIENT_TEMP_C, ForgeMetalLogic.MAX_BLAST_TEMP_C);
                setChanged();
                syncToClients();
                return true;
            }
        }
        return false;
    }

    @Nullable
    public ExtractedMetal extractHottestMetal() {
        int bestIdx = -1;
        float bestTemp = -1.0f;
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (!workpieces[i].isEmpty() && workpieceTempsC[i] > bestTemp) {
                bestTemp = workpieceTempsC[i];
                bestIdx = i;
            }
        }
        if (bestIdx < 0) {
            return null;
        }
        ItemStack extracted = workpieces[bestIdx];
        float temp = workpieceTempsC[bestIdx];
        workpieces[bestIdx] = ItemStack.EMPTY;
        workpieceTempsC[bestIdx] = ForgeMetalLogic.AMBIENT_TEMP_C;
        setChanged();
        syncToClients();
        return new ExtractedMetal(extracted, temp);
    }

    public boolean hasAnyWorkpiece() {
        for (ItemStack s : workpieces) {
            if (!s.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public void dropAllWorkpieces(Level level, BlockPos pos) {
        long now = level.getGameTime();
        Direction facing = getBlockState().getValue(ForgeHearthBlock.FACING);
        double[] drop = localGlobalToWorld(pos, facing, 16.0, 22.0, 14.0);
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (!workpieces[i].isEmpty()) {
                ItemStack stack = workpieces[i].copy();
                ForgeMetalLogic.writeStackTemperature(stack, workpieceTempsC[i], now);
                Containers.dropItemStack(level, drop[0], drop[1], drop[2], stack);
                workpieces[i] = ItemStack.EMPTY;
                workpieceTempsC[i] = ForgeMetalLogic.AMBIENT_TEMP_C;
            }
        }
    }

    public int fuelTicks() {
        return fuelTicks;
    }

    /** The coal heap's size: what was laid in, until it has burnt out. */
    public int heapTicks() {
        return fuelTicks > 0 ? Math.max(heapTicks, fuelTicks) : 0;
    }

    /** Sets the fuel outright, as if burnt down to it (tests and showcases); 0 empties the hearth. */
    public void setFuelTicks(int ticks) {
        fuelTicks = Math.max(0, Math.min(ForgeMetalLogic.MAX_FUEL_TICKS, ticks));
        heapTicks = fuelTicks == 0 ? 0 : Math.max(heapTicks, fuelTicks);
        setChanged();
        syncToClients();
    }

    public boolean isLit() {
        return lit;
    }

    public float hearthTempC() {
        return hearthTempC;
    }

    public float airflow() {
        return airflow;
    }

    public ItemStack workpiece(int slot) {
        return slot >= 0 && slot < SLOT_COUNT ? workpieces[slot] : ItemStack.EMPTY;
    }

    public float workpieceTempC(int slot) {
        return slot >= 0 && slot < SLOT_COUNT ? workpieceTempsC[slot] : ForgeMetalLogic.AMBIENT_TEMP_C;
    }

    /** Returns smooth 0..1 bellows compression curve (0 = resting open, 1 = fully squeezed down). */
    public float bellowsCompression(float partialTick) {
        if (bellowsAnimTicks <= 0 && prevBellowsAnim <= 0.01f) {
            return 0.0f;
        }
        float remaining = Mth.lerp(partialTick, prevBellowsAnim, bellowsAnimTicks);
        float progress = 1.0f - Mth.clamp(remaining / (float) BELLOWS_ANIM_DURATION, 0.0f, 1.0f);
        if (progress < 0.38f) {
            return Mth.sin((progress / 0.38f) * (Mth.PI * 0.5f));
        }
        return Mth.cos(((progress - 0.38f) / 0.62f) * (Mth.PI * 0.5f));
    }

    /** Transforms global forge pixel coords (gx in [0..48], gy in [0..48], gz in [0..32]) relative to X0_Y0_Z0 into world coords. */
    public static double[] localGlobalToWorld(BlockPos originPos, Direction facing, double gx, double gy, double gz) {
        double lx = gx / 16.0;
        double ly = gy / 16.0;
        double lz = gz / 16.0;
        return switch (facing) {
            case WEST  -> new double[] { originPos.getX() + (1.0 - lz), originPos.getY() + ly, originPos.getZ() + lx };
            case NORTH -> new double[] { originPos.getX() + (1.0 - lx), originPos.getY() + ly, originPos.getZ() + (1.0 - lz) };
            case EAST  -> new double[] { originPos.getX() + lz,         originPos.getY() + ly, originPos.getZ() + (1.0 - lx) };
            default    -> new double[] { originPos.getX() + lx,         originPos.getY() + ly, originPos.getZ() + lz };
        };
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
        tag.putInt("FuelTicks", fuelTicks);
        tag.putInt("HeapTicks", heapTicks);
        tag.putBoolean("Lit", lit);
        tag.putFloat("HearthTempC", hearthTempC);
        tag.putFloat("Airflow", airflow);
        tag.putInt("BellowsAnim", bellowsAnimTicks);

        ListTag items = new ListTag();
        for (int i = 0; i < SLOT_COUNT; i++) {
            CompoundTag slotTag = new CompoundTag();
            slotTag.putInt("Slot", i);
            slotTag.putFloat("TempC", workpieceTempsC[i]);
            if (!workpieces[i].isEmpty()) {
                Tag saved = workpieces[i].save(registries);
                if (saved instanceof CompoundTag itemCompound) {
                    slotTag.put("Item", itemCompound);
                }
            }
            items.add(slotTag);
        }
        tag.put("Workpieces", items);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fuelTicks = Math.max(0, tag.getInt("FuelTicks"));
        heapTicks = tag.contains("HeapTicks") ? Math.max(0, tag.getInt("HeapTicks")) : fuelTicks;
        lit = tag.getBoolean("Lit");
        hearthTempC = Mth.clamp(tag.getFloat("HearthTempC"), ForgeMetalLogic.AMBIENT_TEMP_C, ForgeMetalLogic.MAX_BLAST_TEMP_C);
        airflow = Mth.clamp(tag.getFloat("Airflow"), 0.0f, 1.0f);
        int incomingAnim = Math.max(0, tag.getInt("BellowsAnim"));
        if (incomingAnim > bellowsAnimTicks) {
            bellowsAnimTicks = incomingAnim;
        }

        for (int i = 0; i < SLOT_COUNT; i++) {
            workpieces[i] = ItemStack.EMPTY;
            workpieceTempsC[i] = ForgeMetalLogic.AMBIENT_TEMP_C;
        }
        ListTag items = tag.getList("Workpieces", Tag.TAG_COMPOUND);
        for (int idx = 0; idx < items.size(); idx++) {
            CompoundTag slotTag = items.getCompound(idx);
            int slot = slotTag.getInt("Slot");
            if (slot >= 0 && slot < SLOT_COUNT) {
                workpieceTempsC[slot] = Mth.clamp(slotTag.getFloat("TempC"), ForgeMetalLogic.AMBIENT_TEMP_C, ForgeMetalLogic.MAX_BLAST_TEMP_C);
                if (slotTag.contains("Item", Tag.TAG_COMPOUND)) {
                    workpieces[slot] = ItemStack.parseOptional(registries, slotTag.getCompound("Item"));
                }
            }
        }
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
