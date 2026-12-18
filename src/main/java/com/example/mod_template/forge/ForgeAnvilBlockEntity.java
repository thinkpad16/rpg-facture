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

    public static final int MAX_MATERIALS = 12;

    private final List<ItemStack> materials = new ArrayList<>();
    private ItemStack work = ItemStack.EMPTY;
    private int choice;
    /** Progress blows while welding laid materials into a forge blank (0 .. {@code AnvilWork.WELD_HITS - 1}). */
    private int weldHits;
    private long lastWeldTick;
    /** Who is striking now, so two smiths do not beat one blank at once. */
    @Nullable
    private UUID striker;
    private int strikerEntityId = -1;
    private long lastStrike;
    /** Active per-tick cooling rate while a striker works the blank (reduced by {@code forge_mastery}). */
    private float coolPerTick = ForgeMetalLogic.AIR_COOL_C_PER_TICK;
    /** Consecutive clean blows in the active forging session (3+ builds KCD2 rhythm heat retention). */
    private int rhythmStreak;
    /** Player-dialed anvil calibration specs (1..3): Hammer Force (face) &amp; Balance/Style (horn). */
    private int selectedForce = 2;
    private int selectedBalance = 2;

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
        weldHits = 0;
        changed();
    }

    public int choice() {
        return choice;
    }

    public void setChoice(int choice) {
        this.choice = choice;
        weldHits = 0;
        changed();
    }

    public int weldHits() {
        return weldHits;
    }

    public long lastWeldTick() {
        return lastWeldTick;
    }

    public void setWeldHits(int hits, long now) {
        this.weldHits = Math.max(0, hits);
        this.lastWeldTick = now;
        changed();
    }

    @Nullable
    public UUID striker() {
        return striker;
    }

    public void setStriker(@Nullable UUID striker) {
        strikerEntityId = -1;
        if (!java.util.Objects.equals(this.striker, striker)) {
            this.rhythmStreak = 0;
        }
        this.striker = striker;
        if (striker == null) {
            this.coolPerTick = ForgeMetalLogic.AIR_COOL_C_PER_TICK;
            this.rhythmStreak = 0;
        }
    }

    /** A reconnect creates a new entity even when the smith's UUID stays the same. */
    public void beginSession(net.minecraft.server.level.ServerPlayer smith) {
        setStriker(smith.getUUID());
        strikerEntityId = smith.getId();
    }

    public boolean sameSession(net.minecraft.server.level.ServerPlayer smith) {
        return smith.getUUID().equals(striker) && smith.getId() == strikerEntityId;
    }

    public int selectedForce() {
        return selectedForce;
    }

    public int selectedBalance() {
        return selectedBalance;
    }

    public int cycleForce() {
        selectedForce = (selectedForce % 3) + 1;
        changed();
        return selectedForce;
    }

    public int cycleBalance() {
        selectedBalance = (selectedBalance % 3) + 1;
        changed();
        return selectedBalance;
    }

    public void setCalibration(int force, int balance) {
        selectedForce = Math.max(1, Math.min(3, force));
        selectedBalance = Math.max(1, Math.min(3, balance));
        changed();
    }

    public int rhythmStreak() {
        return rhythmStreak;
    }

    public void setRhythmStreak(int streak) {
        this.rhythmStreak = Math.max(0, streak);
    }

    public float coolPerTick() {
        return coolPerTick;
    }

    public void setCoolPerTick(float coolPerTick) {
        this.coolPerTick = Math.max(0.05f, coolPerTick);
    }

    public long lastStrike() {
        return lastStrike;
    }

    public void setLastStrike(long tick) {
        lastStrike = tick;
    }

    /** Lays one more material on the anvil (merging with a like stack); false when the anvil is full. */
    public boolean addMaterial(ItemStack stack) {
        ItemStack copy = stack.copy();
        if (level != null) {
            long now = level.getGameTime();
            normalizeCooled(copy, now);
            for (ItemStack m : materials) {
                normalizeCooled(m, now);
            }
        }
        int capacity = 0;
        for (ItemStack m : materials) {
            if (canMergeOnAnvil(m, copy) && m.getCount() < m.getMaxStackSize()) {
                capacity += m.getMaxStackSize() - m.getCount();
            }
        }
        if (materials.size() < MAX_MATERIALS) {
            capacity += copy.getMaxStackSize();
        }
        if (capacity < copy.getCount()) {
            return false;
        }
        long now = level != null ? level.getGameTime() : 0L;
        for (ItemStack m : materials) {
            if (canMergeOnAnvil(m, copy) && m.getCount() < m.getMaxStackSize()) {
                int move = Math.min(m.getMaxStackSize() - m.getCount(), copy.getCount());
                mergeTemp(m, copy, move, now);
                m.grow(move);
                copy.shrink(move);
                if (copy.isEmpty()) {
                    changed();
                    return true;
                }
            }
        }
        materials.add(copy);
        weldHits = 0;
        changed();
        return true;
    }

    /** True when two stacks represent the same item &amp; quality (even if their live ForgeTemp timestamps differ). */
    private static boolean canMergeOnAnvil(ItemStack a, ItemStack b) {
        if (ItemStack.isSameItemSameComponents(a, b)) {
            return true;
        }
        if (!a.is(b.getItem())) {
            return false;
        }
        if (!ForgeMetalLogic.isHeatableMetal(a)) {
            return false;
        }
        ItemStack ca = a.copyWithCount(1);
        ItemStack cb = b.copyWithCount(1);
        ForgeMetalLogic.clearStackTemperature(ca);
        ForgeMetalLogic.clearStackTemperature(cb);
        return ItemStack.isSameItemSameComponents(ca, cb);
    }

    private static void mergeTemp(ItemStack target, ItemStack added, int move, long now) {
        if (!ForgeMetalLogic.isHeatableMetal(target) || now <= 0L) {
            return;
        }
        float tA = com.example.mod_template.smith.ForgeWork.requiresWeldHeat(target)
            ? com.example.mod_template.smith.ForgeWork.weldTempOf(target, now)
            : ForgeMetalLogic.readStackTemperature(target, now);
        float tB = com.example.mod_template.smith.ForgeWork.requiresWeldHeat(added)
            ? com.example.mod_template.smith.ForgeWork.weldTempOf(added, now)
            : ForgeMetalLogic.readStackTemperature(added, now);
        float avg = (tA * target.getCount() + tB * move) / Math.max(1, target.getCount() + move);
        if (avg > ForgeMetalLogic.AMBIENT_TEMP_C + 5.0f) {
            ForgeMetalLogic.writeStackTemperature(target, avg, now);
        } else {
            ForgeMetalLogic.clearStackTemperature(target);
        }
    }

    private static void normalizeCooled(ItemStack stack, long now) {
        if (!stack.isEmpty()) {
            float live = com.example.mod_template.smith.ForgeWork.requiresWeldHeat(stack)
                ? com.example.mod_template.smith.ForgeWork.weldTempOf(stack, now)
                : ForgeMetalLogic.readStackTemperature(stack, now);
            if (live <= ForgeMetalLogic.AMBIENT_TEMP_C + 5.0f) {
                ForgeMetalLogic.clearStackTemperature(stack);
            }
        }
    }

    /** Takes back the last laid material, whole stack. */
    public ItemStack takeLastMaterial() {
        return takeMaterialAt(materials.size() - 1);
    }

    /** Takes back the material stack at {@code index}, or empty when out of range. */
    public ItemStack takeMaterialAt(int index) {
        if (index < 0 || index >= materials.size()) {
            return ItemStack.EMPTY;
        }
        ItemStack out = materials.remove(index);
        weldHits = 0;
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
        long now = level.getGameTime();
        for (ItemStack m : materials) {
            ForgeMetalLogic.writeStackTemperature(m, ForgeMetalLogic.readStackTemperature(m, now), now);
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, m);
        }
        materials.clear();
        if (!work.isEmpty()) {
            ForgeMetalLogic.writeStackTemperature(work, ForgeMetalLogic.readStackTemperature(work, now), now);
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
        if (weldHits > 0) {
            tag.putInt("WeldHits", weldHits);
        }
        tag.putInt("SelForce", selectedForce);
        tag.putInt("SelBalance", selectedBalance);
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
        weldHits = tag.getInt("WeldHits");
        selectedForce = tag.contains("SelForce") ? Math.max(1, Math.min(3, tag.getInt("SelForce"))) : 2;
        selectedBalance = tag.contains("SelBalance") ? Math.max(1, Math.min(3, tag.getInt("SelBalance"))) : 2;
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
