package com.example.mod_template.forge;

import com.example.mod_template.registry.ModBlockEntities;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Stores up to {@value #MAX_INGOTS} individually placed metal ingots (4 cross-stacked layers of 6 bars) on the floor,
 * preserving each ingot's exact item type, star quality, and live forge temperature.
 */
public final class IngotPileBlockEntity extends BlockEntity {

    public static final int PER_LAYER = 6;
    public static final int MAX_LAYERS = 4;
    public static final int MAX_INGOTS = PER_LAYER * MAX_LAYERS;

    private final List<ItemStack> ingots = new ArrayList<>();

    public IngotPileBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.INGOT_PILE, pos, state);
    }

    public List<ItemStack> ingots() {
        return ingots;
    }

    public int count() {
        return ingots.size();
    }

    public boolean isEmpty() {
        return ingots.isEmpty();
    }

    public boolean isFull() {
        return ingots.size() >= MAX_INGOTS;
    }

    public static int layersForCount(int count) {
        if (count <= 0) {
            return 1;
        }
        return Mth.clamp((count + PER_LAYER - 1) / PER_LAYER, 1, MAX_LAYERS);
    }

    public int layers() {
        return layersForCount(ingots.size());
    }

    public ItemStack peekTop() {
        return ingots.isEmpty() ? ItemStack.EMPTY : ingots.get(ingots.size() - 1);
    }

    /** Appends a single ingot preserving components and live temperature; returns false if the pile is full. */
    public boolean addIngot(ItemStack stack, float tempC, long now) {
        if (isFull() || stack.isEmpty()) {
            return false;
        }
        ItemStack single = stack.copyWithCount(1);
        ForgeMetalLogic.writeStackTemperature(single, tempC, now);
        ingots.add(single);
        syncLayersAndClient();
        return true;
    }

    /** Removes and returns the topmost ingot (updating its live temperature for restacking). */
    public ItemStack takeTop(long now) {
        return takeAt(ingots.size() - 1, now);
    }

    /** Removes and returns the topmost cold ingot ({@code < BURN_HAZARD_TEMP_C}), or empty if all stored ingots are hot. */
    public ItemStack takeLastCold(long now) {
        for (int i = ingots.size() - 1; i >= 0; i--) {
            if (ForgeMetalLogic.readStackTemperature(ingots.get(i), now) < ForgeMetalLogic.BURN_HAZARD_TEMP_C) {
                return takeAt(i, now);
            }
        }
        return ItemStack.EMPTY;
    }

    /** Removes and returns the hottest ingot (preferring topmost on ties) for safe retrieval by Forge Tongs. */
    public ItemStack takeHottest(long now) {
        if (ingots.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int bestIdx = ingots.size() - 1;
        float bestTemp = ForgeMetalLogic.readStackTemperature(ingots.get(bestIdx), now);
        for (int i = ingots.size() - 2; i >= 0; i--) {
            float t = ForgeMetalLogic.readStackTemperature(ingots.get(i), now);
            if (t > bestTemp) {
                bestTemp = t;
                bestIdx = i;
            }
        }
        return takeAt(bestIdx, now);
    }

    public ItemStack takeAt(int index, long now) {
        if (index < 0 || index >= ingots.size()) {
            return ItemStack.EMPTY;
        }
        ItemStack out = ingots.remove(index);
        float live = ForgeMetalLogic.readStackTemperature(out, now);
        ForgeMetalLogic.writeStackTemperature(out, live, now);
        syncLayersAndClient();
        return out;
    }

    /** Highest live temperature among ingots in this pile, or {@link ForgeMetalLogic#AMBIENT_TEMP_C}. */
    public float hottestTemp(long now) {
        float best = ForgeMetalLogic.AMBIENT_TEMP_C;
        for (ItemStack s : ingots) {
            float t = ForgeMetalLogic.readStackTemperature(s, now);
            if (t > best) {
                best = t;
            }
        }
        return best;
    }

    public void dropAll(Level level, BlockPos pos) {
        long now = level.getGameTime();
        for (ItemStack s : ingots) {
            if (!s.isEmpty()) {
                ForgeMetalLogic.writeStackTemperature(s, ForgeMetalLogic.readStackTemperature(s, now), now);
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.25, pos.getZ() + 0.5, s);
            }
        }
        ingots.clear();
    }

    private void syncLayersAndClient() {
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            if (state.getBlock() instanceof IngotPileBlock && !ingots.isEmpty()) {
                int want = layers();
                if (state.getValue(IngotPileBlock.LAYERS) != want) {
                    BlockState updated = state.setValue(IngotPileBlock.LAYERS, want);
                    level.setBlock(worldPosition, updated, Block.UPDATE_ALL);
                    state = updated;
                }
            }
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (ItemStack s : ingots) {
            if (!s.isEmpty()) {
                list.add(s.save(registries));
            }
        }
        tag.put("Ingots", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ingots.clear();
        for (Tag t : tag.getList("Ingots", Tag.TAG_COMPOUND)) {
            if (ingots.size() >= MAX_INGOTS) {
                break;
            }
            ItemStack s = ItemStack.parseOptional(registries, (CompoundTag) t);
            if (!s.isEmpty()) {
                ingots.add(s);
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
