package com.example.mod_template.forge;

import com.example.mod_template.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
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
 * BlockEntity for {@link ForgeToolRackBlock} storing one {@link ForgeHammerItem} (left hooks)
 * and one {@link ForgeTongsItem} (right hooks, preserving any clamped heated metal NBT!).
 */
public final class ForgeToolRackBlockEntity extends BlockEntity {

    private ItemStack hammerStack = ItemStack.EMPTY;
    private ItemStack tongsStack = ItemStack.EMPTY;

    public ForgeToolRackBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FORGE_TOOL_RACK, pos, state);
    }

    public boolean hasHammer() {
        return !hammerStack.isEmpty();
    }

    public boolean hasTongs() {
        return !tongsStack.isEmpty();
    }

    public ItemStack hammerStack() {
        return hammerStack;
    }

    public ItemStack tongsStack() {
        return tongsStack;
    }

    public boolean placeHammer(ItemStack stack) {
        if (!hammerStack.isEmpty() || !(stack.getItem() instanceof ForgeHammerItem)) {
            return false;
        }
        hammerStack = stack.copyWithCount(1);
        setChanged();
        syncToClients();
        return true;
    }

    public boolean placeTongs(ItemStack stack) {
        if (!tongsStack.isEmpty() || !(stack.getItem() instanceof ForgeTongsItem)) {
            return false;
        }
        tongsStack = stack.copyWithCount(1);
        setChanged();
        syncToClients();
        return true;
    }

    public ItemStack takeHammer() {
        if (hammerStack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack out = hammerStack;
        hammerStack = ItemStack.EMPTY;
        setChanged();
        syncToClients();
        return out;
    }

    public ItemStack takeTongs() {
        if (tongsStack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack out = tongsStack;
        tongsStack = ItemStack.EMPTY;
        setChanged();
        syncToClients();
        return out;
    }

    public void dropContents(Level level, BlockPos pos) {
        if (!hammerStack.isEmpty()) {
            Containers.dropItemStack(level, pos.getX() + 0.35, pos.getY() + 0.8, pos.getZ() + 0.5, hammerStack);
            hammerStack = ItemStack.EMPTY;
        }
        if (!tongsStack.isEmpty()) {
            Containers.dropItemStack(level, pos.getX() + 0.65, pos.getY() + 0.8, pos.getZ() + 0.5, tongsStack);
            tongsStack = ItemStack.EMPTY;
        }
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
        // Always write explicit slot flags so ClientboundBlockEntityDataPacket tag is NEVER empty when last tool is removed!
        tag.putBoolean("HasHammer", !hammerStack.isEmpty());
        tag.putBoolean("HasTongs", !tongsStack.isEmpty());
        if (!hammerStack.isEmpty()) {
            Tag saved = hammerStack.save(registries);
            if (saved instanceof CompoundTag ct) {
                tag.put("Hammer", ct);
            }
        }
        if (!tongsStack.isEmpty()) {
            Tag saved = tongsStack.save(registries);
            if (saved instanceof CompoundTag ct) {
                tag.put("Tongs", ct);
            }
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        hammerStack = tag.getBoolean("HasHammer") && tag.contains("Hammer", Tag.TAG_COMPOUND)
            ? ItemStack.parseOptional(registries, tag.getCompound("Hammer"))
            : ItemStack.EMPTY;
        tongsStack = tag.getBoolean("HasTongs") && tag.contains("Tongs", Tag.TAG_COMPOUND)
            ? ItemStack.parseOptional(registries, tag.getCompound("Tongs"))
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
