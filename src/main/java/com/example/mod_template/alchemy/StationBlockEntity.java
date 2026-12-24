package com.example.mod_template.alchemy;

import com.example.mod_template.craft.CraftGame;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** What the alchemist's blocks share: a few items laid on them, one game at a time, and the client kept in step. */
public abstract class StationBlockEntity extends BlockEntity implements CraftGame.Host {

    /** A game left unanswered this long frees the block for someone else. */
    private static final int BUSY_TICKS = 20 * 30;

    protected final NonNullList<ItemStack> items;
    protected int token;
    @Nullable
    protected UUID player;
    protected long gameAt = -BUSY_TICKS;

    protected StationBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int size) {
        super(type, pos, state);
        this.items = NonNullList.withSize(size, ItemStack.EMPTY);
    }

    public ItemStack item(int slot) {
        return items.get(slot);
    }

    public int size() {
        return items.size();
    }

    /** True while a game is played here (the client sees it too: the block shows it). */
    public boolean inGame() {
        return level != null && token != 0 && (level.isClientSide ? level.getGameTime() - gameAt < BUSY_TICKS
            : CraftGame.pending(token, level.getGameTime()));
    }

    /** A click on the block, with what is in the hand (empty for a bare hand). Both sides; true when handled. */
    public final boolean use(Player p, InteractionHand hand, ItemStack held) {
        if (level == null) {
            return false;
        }
        if (level.isClientSide) {
            return held.isEmpty() || accepts(held);
        }
        ServerPlayer sp = (ServerPlayer) p;
        if (inGame() && !sp.getUUID().equals(player)) {
            sp.displayClientMessage(Component.translatable("message.mod_template.alchemy.busy"), true);
            return true;
        }
        return serverUse(sp, hand, held);
    }

    /** Whether an item in the hand is one this block takes (the client's guess). */
    protected abstract boolean accepts(ItemStack held);

    protected abstract boolean serverUse(ServerPlayer player, InteractionHand hand, ItemStack held);

    /** Starts a game here for the player. */
    protected void startGame(ServerPlayer p, int kind, int size, float ease, int color) {
        token = CraftGame.start(p, worldPosition, kind, size, ease, color, this);
        player = p.getUUID();
        gameAt = level.getGameTime();
        sync();
    }

    @Override
    public boolean waiting(int t) {
        return t == token;
    }

    @Override
    public void cancelled(ServerPlayer p, int t) {
        if (t == token) {
            token = 0;
            player = null;
            sync();
        }
    }

    @Override
    public final void played(ServerPlayer p, int grade) {
        token = 0;
        player = null;
        finish(p, grade);
        sync();
    }

    protected abstract void finish(ServerPlayer player, int grade);

    public void clientTick() {
    }

    protected static void give(ServerPlayer player, ItemStack stack) {
        if (!stack.isEmpty() && !player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    /** Puts the hand's stack (or what fits of it) into a slot. */
    protected boolean putInto(int slot, Player p, InteractionHand hand, ItemStack held, int max) {
        ItemStack in = items.get(slot);
        if (in.isEmpty()) {
            int n = Math.min(max, held.getCount());
            items.set(slot, held.copyWithCount(n));
            if (!p.getAbilities().instabuild) {
                held.shrink(n);
            }
            sync();
            return true;
        }
        if (ItemStack.isSameItemSameComponents(in, held) && in.getCount() < Math.min(max, in.getMaxStackSize())) {
            int n = Math.min(Math.min(max, in.getMaxStackSize()) - in.getCount(), held.getCount());
            in.grow(n);
            if (!p.getAbilities().instabuild) {
                held.shrink(n);
            }
            sync();
            return true;
        }
        return false;
    }

    public void dropAll() {
        if (level != null) {
            for (int i = 0; i < items.size(); i++) {
                Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
                    items.get(i));
                items.set(i, ItemStack.EMPTY);
            }
        }
    }

    protected void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, true, registries);
        tag.putInt("token", token);
        tag.putLong("game_at", gameAt);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        for (int i = 0; i < items.size(); i++) {
            items.set(i, ItemStack.EMPTY);
        }
        ContainerHelper.loadAllItems(tag, items, registries);
        token = tag.getInt("token");
        gameAt = tag.getLong("game_at");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
