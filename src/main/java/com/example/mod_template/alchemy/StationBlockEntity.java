package com.example.mod_template.alchemy;

import com.example.mod_template.alchemy.brew.HandDistill;
import com.example.mod_template.alchemy.brew.HandGrind;
import com.example.mod_template.alchemy.brew.HandWork;
import com.example.mod_template.alchemy.brew.StationParts;
import com.example.mod_template.craft.MasterAtWork;
import com.example.mod_template.craft.WorkPose;
import com.example.mod_template.profession.Deed;
import com.example.mod_template.registry.ModSounds;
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
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * What the alchemist's blocks share: a few items laid on them, one {@link HandWork} at a time, done by clicking the
 * block itself, and the client kept in step.
 */
public abstract class StationBlockEntity extends BlockEntity {

    /** Farther away than this (blocks, squared) the hands have left the work. */
    private static final double REACH = 64.0;

    protected final NonNullList<ItemStack> items;
    @Nullable
    private HandWork work;
    @Nullable
    private UUID player;
    /** On a client: when it last heard that a work was over, and how it went. */
    private long doneAt = -1000;
    private ItemStack doneWith = ItemStack.EMPTY;
    /** On a client: what has been seen of the work already ({@link com.example.mod_template.alchemy.brew.StationEffects}). */
    public final int[] seen = {-100, -100, 0, 5};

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

    /** The work being done here now; a client has a copy of it that ticks along. */
    @Nullable
    public HandWork work() {
        return work;
    }

    /** Whose hands it is in. */
    @Nullable
    public UUID worker() {
        return player;
    }

    public boolean inGame() {
        return work != null;
    }

    /** How long ago a work was finished here, in ticks; on a client. */
    public float sinceDone(float partial) {
        return level == null ? 1000f : level.getGameTime() - doneAt + partial;
    }

    /** What lay here when it was finished. */
    public ItemStack doneWith() {
        return doneWith;
    }

    /** A click in the middle of the block, for tests. */
    public final boolean use(Player p, InteractionHand hand, ItemStack held) {
        return use(p, hand, held, worldPosition.getCenter());
    }

    /** A click on the block, with what is in the hand (empty for a bare hand). Both sides; true when handled. */
    public final boolean use(Player p, InteractionHand hand, ItemStack held, Vec3 at) {
        if (level == null) {
            return false;
        }
        if (level.isClientSide) {
            return work != null || held.isEmpty() || accepts(held);
        }
        ServerPlayer sp = (ServerPlayer) p;
        if (work == null) {
            return serverUse(sp, hand, held);
        }
        int part = StationParts.at(work.kind, work.size, at, worldPosition, getBlockState().getValue(HorizontalDirectionalBlock.FACING));
        if (work instanceof HandDistill && part == HandDistill.FIRE && !sp.getUUID().equals(player)) {
            work.press(part, lag(sp)); // anyone may blow up the fire for the one who watches the flask
            voice();
            MasterAtWork.show(sp, WorkPose.BELLOWS, 24);
            sync();
            return true;
        }
        if (!sp.getUUID().equals(player)) {
            sp.displayClientMessage(Component.translatable("message.mod_template.alchemy.busy"), true);
            return true;
        }
        if (sp.isShiftKeyDown() && !work.begun()) { // thought better of it
            stop();
            return true;
        }
        work.press(part, lag(sp));
        after(sp);
        return true;
    }

    /** The button that was held is up. */
    public final void release(ServerPlayer sp) {
        if (work != null && sp.getUUID().equals(player)) {
            work.release(lag(sp));
            after(sp);
        }
    }

    /** How many ticks ago the player saw what they answer; never enough to make a miss a hit. */
    private static int lag(ServerPlayer sp) {
        return sp.connection == null ? 0 : Math.min(6, Math.max(0, sp.connection.latency()) / 50);
    }

    private void after(ServerPlayer sp) {
        voice();
        MasterAtWork.show(sp, pose(), 60);
        sync();
    }

    private WorkPose pose() {
        return work instanceof HandGrind g && g.preparing() ? switch (g.prep) {
            case SLICE, SPLIT -> WorkPose.CUT;
            case WRING -> WorkPose.WRING;
            case PLUCK -> WorkPose.PLUCK;
            case MELT -> WorkPose.MELT;
            case SNAP -> WorkPose.SNAP;
        } : WorkPose.of(work.kind);
    }

    private void voice() {
        for (HandWork.Cue c : work.takeCues()) {
            level.playSound(null, worldPosition, ModSounds.get(c.sound()), SoundSource.BLOCKS, 0.8f, c.pitch());
        }
    }

    /** Whether an item in the hand is one this block takes (the client's guess). */
    protected abstract boolean accepts(ItemStack held);

    protected abstract boolean serverUse(ServerPlayer player, InteractionHand hand, ItemStack held);

    /** Puts a work before the player: {@code kind} as in {@link com.example.mod_template.craft.CraftGame}. */
    protected void begin(ServerPlayer p, int kind, int what, int size, float ease) {
        work = HandWork.of(kind, what, p.getRandom().nextLong(), size, ease + ProfessionEffects.craftEaseBonus(p, kind));
        player = p.getUUID();
        MasterAtWork.show(p, pose(), 60);
        sync();
    }

    public final void serverTick() {
        if (work == null) {
            return;
        }
        boolean changed = work.tick();
        voice();
        ServerPlayer who = player == null ? null : level.getServer().getPlayerList().getPlayer(player);
        if (who == null || work.forgotten()) {
            stop(); // nothing is spent
        } else if (work.over()) {
            played(who, work.grade());
        } else if (who.level() != level || !who.isAlive() || who.getEyePosition().distanceToSqr(worldPosition.getCenter()) > REACH) {
            if (work.begun()) {
                played(who, work.grade()); // left half-way: what was not done counts as missed
            } else {
                stop();
            }
        } else if (changed) {
            sync();
        }
    }

    /** The work is given up, everything stays where it lies. */
    public final void stop() {
        if (work != null) {
            ServerPlayer who = player == null || level.getServer() == null ? null : level.getServer().getPlayerList().getPlayer(player);
            if (who != null) {
                MasterAtWork.stop(who);
            }
            work = null;
            player = null;
            sync();
        }
    }

    public final void played(ServerPlayer p, int grade) {
        work = null;
        player = null;
        MasterAtWork.stop(p);
        finish(p, grade);
        if (grade >= 3) {
            Deed.PERFECT.done(p);
        }
        sync();
    }

    protected abstract void finish(ServerPlayer player, int grade);

    public void clientTick() {
        if (work != null) {
            work.tick();
            work.takeCues(); // the server plays them for everyone
        }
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
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ItemStack before = items.get(0);
        for (int i = 0; i < items.size(); i++) {
            items.set(i, ItemStack.EMPTY);
        }
        ContainerHelper.loadAllItems(tag, items, registries);
        // only what is sent to a client holds a work: one broken off by a restart is not taken up again
        HandWork was = work;
        work = tag.contains("work") ? HandWork.load(tag.getCompound("work")) : null;
        player = tag.hasUUID("worker") ? tag.getUUID("worker") : null;
        if (was != null && work == null && level != null) {
            doneAt = level.getGameTime();
            doneWith = before;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveWithoutMetadata(registries);
        if (work != null) {
            tag.put("work", work.save());
            if (player != null) {
                tag.putUUID("worker", player);
            }
        }
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
