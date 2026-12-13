package com.example.mod_template.forge;

import com.example.mod_template.registry.ModBlockEntities;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * What lies on the forge anvil (on its {@link ForgeAnvilBlock.AnvilPart#BACK BACK} half, the working face): the cold
 * materials laid out for a piece, the design chosen among the pieces they can make, and the work itself — a blank being
 * beaten or a finished hot piece waiting for the tongs. The rules live in {@link com.example.mod_template.smith.AnvilWork}.
 */
public final class ForgeAnvilBlockEntity extends BlockEntity {

    public static final int MAX_MATERIALS = 8;

    private final List<ItemStack> materials = new ArrayList<>();
    private ItemStack work = ItemStack.EMPTY;
    private int choice;
    /** Who is striking now, so two smiths do not beat one blank at once. */
    @Nullable
    private UUID striker;
    private long lastStrike;

    public ForgeAnvilBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FORGE_ANVIL, pos, state);
    }

    public List<ItemStack> materials() {
        return materials;
    }

    public ItemStack work() {
        return work;
    }

    public void setWork(ItemStack stack) {
        work = stack;
        changed();
    }

    public int choice() {
        return choice;
    }

    public void setChoice(int choice) {
        this.choice = choice;
        changed();
    }

    @Nullable
    public UUID striker() {
        return striker;
    }

    public void setStriker(@Nullable UUID striker) {
        this.striker = striker;
    }

    public long lastStrike() {
        return lastStrike;
    }

    public void setLastStrike(long tick) {
        lastStrike = tick;
    }

    /** Lays one more material on the anvil (merging with a like stack); false when the anvil is full. */
    public boolean addMaterial(ItemStack stack) {
        for (ItemStack m : materials) {
            if (ItemStack.isSameItemSameComponents(m, stack) && m.getCount() < m.getMaxStackSize()) {
                m.grow(stack.getCount());
                changed();
                return true;
            }
        }
        if (materials.size() >= MAX_MATERIALS) {
            return false;
        }
        materials.add(stack.copy());
        changed();
        return true;
    }

    /** Takes back the last laid material, whole stack. */
    public ItemStack takeLastMaterial() {
        if (materials.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack out = materials.remove(materials.size() - 1);
        changed();
        return out;
    }

    public void changed() {
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    public void dropContents(Level level, BlockPos pos) {
        for (ItemStack m : materials) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, m);
        }
        materials.clear();
        if (!work.isEmpty()) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, work);
            work = ItemStack.EMPTY;
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (ItemStack m : materials) {
            if (!m.isEmpty()) {
                list.add(m.save(registries));
            }
        }
        tag.put("Materials", list);
        tag.putBoolean("HasWork", !work.isEmpty());
        if (!work.isEmpty()) {
            tag.put("Work", work.save(registries));
        }
        tag.putInt("Choice", choice);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        materials.clear();
        for (Tag t : tag.getList("Materials", Tag.TAG_COMPOUND)) {
            ItemStack m = ItemStack.parseOptional(registries, (CompoundTag) t);
            if (!m.isEmpty()) {
                materials.add(m);
            }
        }
        work = tag.getBoolean("HasWork") && tag.contains("Work", Tag.TAG_COMPOUND)
            ? ItemStack.parseOptional(registries, tag.getCompound("Work")) : ItemStack.EMPTY;
        choice = tag.getInt("Choice");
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
