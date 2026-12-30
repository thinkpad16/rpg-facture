package com.example.mod_template.alchemy;

import com.example.mod_template.alchemy.brew.BrewBase;
import com.example.mod_template.alchemy.brew.BrewSteps;
import com.example.mod_template.alchemy.ether.EtherContent;
import com.example.mod_template.alchemy.formula.Catalyst;
import java.util.HashMap;
import java.util.Map;
import net.ledok.potions_ld.items.PercentageHealItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * What stands on the alchemist's shelf: a stack in each of twelve places, three boards of four. Only what an alchemist
 * works with goes on it. No window: a place is looked at and clicked, and a sneaking click with an empty hand puts away
 * everything from the pockets that already has its place here.
 */
public final class ShelfBlockEntity extends BlockEntity implements Container {

    public static final int COLUMNS = 4;
    public static final int ROWS = 3;
    public static final int NOOKS = COLUMNS * ROWS;

    private static final float SETTLES = 6f;

    private NonNullList<ItemStack> items = NonNullList.withSize(NOOKS, ItemStack.EMPTY);
    /** On the client: when something was put in a place. */
    private final long[] put = new long[NOOKS];

    public ShelfBlockEntity(BlockPos pos, BlockState state) {
        super(AlchemyContent.SHELF_BE, pos, state);
    }

    /** What an alchemist works with: everything that is brewed, and everything it is brewed of. */
    public static boolean fits(@Nullable Level level, ItemStack stack) {
        Item item = stack.getItem();
        return !stack.isEmpty() && (item instanceof PotionItem || item instanceof PercentageHealItem || item instanceof WeaponOil
            || RecipeSheet.recipe(stack) != null || stack.is(Items.GLASS_BOTTLE) || BrewBase.of(stack) != null || Alchemy.qualityIngredient(stack) || Catalyst.of(stack) != null
            || level != null && brewed(level, item));
    }

    /** Whether some brew needs the thing: asked often (the card under the crosshair, hoppers), so the answers are kept a while. */
    private static boolean brewed(Level level, Item item) {
        Asked asked = level.isClientSide ? CLIENT : SERVER;
        long now = level.getGameTime();
        if (now < asked.since || now - asked.since > KEPT) {
            asked.answers.clear();
            asked.since = now;
        }
        return asked.answers.computeIfAbsent(item, i -> BrewSteps.ingredient(level, new ItemStack(i), Integer.MAX_VALUE));
    }

    private static final class Asked {
        private final Map<Item, Boolean> answers = new HashMap<>();
        private long since;
    }

    private static final int KEPT = 1200;
    private static final Asked CLIENT = new Asked();
    private static final Asked SERVER = new Asked();

    // ------------------------------------------------------------------------------------------------ where things stand

    /** The middle of a place across the shelf, in the model's pixels (it looks north, so the first one is at the far end). */
    public static float across(int nook) {
        return 15f - 3.5f * (nook % COLUMNS + 0.5f);
    }

    /** The board a place stands on. */
    public static float board(int nook) {
        return 11f - 5f * (nook / COLUMNS);
    }

    /** How far what was just put has come to its place: 0 still before the shelf, 1 stands. */
    public float settled(int nook, float partial) {
        return level == null || put[nook] == 0 ? 1f : Math.max(0f, Math.min(1f, (level.getGameTime() - put[nook] + partial) / SETTLES));
    }

    /** Which place a click points at. */
    public int nookAt(Vec3 hit) {
        double dx = hit.x - worldPosition.getX();
        double dz = hit.z - worldPosition.getZ();
        double x = 16 * switch (getBlockState().getValue(HorizontalDirectionalBlock.FACING)) {
            case EAST -> dz;
            case SOUTH -> 1 - dx;
            case WEST -> 1 - dz;
            default -> dx;
        };
        int column = Math.max(0, Math.min(COLUMNS - 1, (int) Math.floor((15 - x) / 3.5)));
        int row = Math.max(0, Math.min(ROWS - 1, (int) Math.floor((15.5 - 16 * (hit.y - worldPosition.getY())) / 5)));
        return row * COLUMNS + column;
    }

    /** A point just before a place, in the world. */
    Vec3 inFront(int nook) {
        double x = across(nook) / 16;
        double z = 0.62;
        double y = worldPosition.getY() + (board(nook) + 3) / 16;
        return switch (getBlockState().getValue(HorizontalDirectionalBlock.FACING)) {
            case EAST -> new Vec3(worldPosition.getX() + 1 - z, y, worldPosition.getZ() + x);
            case SOUTH -> new Vec3(worldPosition.getX() + 1 - x, y, worldPosition.getZ() + 1 - z);
            case WEST -> new Vec3(worldPosition.getX() + z, y, worldPosition.getZ() + 1 - x);
            default -> new Vec3(worldPosition.getX() + x, y, worldPosition.getZ() + z);
        };
    }

    // ------------------------------------------------------------------------------------------------------- the hand

    /** Puts what is held on the shelf: in the place looked at, or with its like, or in the first free place. */
    boolean put(Player player, ItemStack held, int nook) {
        if (level == null || !fits(level, held)) {
            return false;
        }
        if (level.isClientSide) {
            return true;
        }
        int before = held.getCount();
        ItemStack at = items.get(nook);
        if (at.isEmpty() || ItemStack.isSameItemSameComponents(at, held)) {
            add(nook, held);
        }
        for (int pass = 0; pass < 2; pass++) { // first to its like, then to an empty place
            for (int i = 0; i < NOOKS && !held.isEmpty(); i++) {
                if (pass == 0 ? !items.get(i).isEmpty() && ItemStack.isSameItemSameComponents(items.get(i), held) : items.get(i).isEmpty()) {
                    add(i, held);
                }
            }
        }
        if (held.getCount() == before) {
            player.displayClientMessage(Component.translatable("message.mod_template.shelf.full").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        sound(SoundEvents.CHISELED_BOOKSHELF_INSERT, 1.3f);
        setChanged();
        return true;
    }

    private void add(int nook, ItemStack from) {
        ItemStack at = items.get(nook);
        int n = Math.min(from.getCount(), from.getMaxStackSize() - at.getCount());
        if (n <= 0) {
            return;
        }
        if (at.isEmpty()) {
            items.set(nook, from.copyWithCount(n));
        } else {
            at.grow(n);
        }
        from.shrink(n);
    }

    /** Takes what stands in this place into the empty hand. */
    boolean take(Player player, int nook) {
        if (level == null || items.get(nook).isEmpty()) {
            return false;
        }
        if (!level.isClientSide) {
            ItemStack out = items.get(nook);
            items.set(nook, ItemStack.EMPTY);
            if (player.getMainHandItem().isEmpty()) {
                player.setItemInHand(InteractionHand.MAIN_HAND, out);
            } else if (!player.getInventory().add(out)) {
                player.drop(out, false);
            }
            sound(SoundEvents.CHISELED_BOOKSHELF_PICKUP, 1.3f);
            setChanged();
        }
        return true;
    }

    /** Everything from the bag that has its like on the shelf goes to it; what is on the hotbar is kept at hand. */
    boolean tidy(Player player) {
        if (level == null) {
            return false;
        }
        if (level.isClientSide) {
            return true;
        }
        int moved = 0;
        for (int slot = Inventory.getSelectionSize(); slot < player.getInventory().items.size(); slot++) {
            ItemStack s = player.getInventory().items.get(slot);
            boolean known = false;
            for (ItemStack on : items) {
                known |= !s.isEmpty() && ItemStack.isSameItemSameComponents(on, s);
            }
            if (!known) {
                continue;
            }
            int before = s.getCount();
            for (int pass = 0; pass < 2; pass++) {
                for (int i = 0; i < NOOKS && !s.isEmpty(); i++) {
                    if (pass == 0 ? !items.get(i).isEmpty() && ItemStack.isSameItemSameComponents(items.get(i), s) : items.get(i).isEmpty()) {
                        add(i, s);
                    }
                }
            }
            moved += before - s.getCount();
        }
        player.displayClientMessage(moved > 0 ? Component.translatable("message.mod_template.shelf.tidied", moved).withStyle(ChatFormatting.GREEN)
            : Component.translatable("message.mod_template.shelf.nothing").withStyle(ChatFormatting.GRAY), true);
        if (moved > 0) {
            sound(SoundEvents.CHISELED_BOOKSHELF_INSERT, 1f);
            setChanged();
        }
        return true;
    }

    private void sound(SoundEvent sound, float pitch) {
        level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, 0.8f, pitch);
    }

    // --------------------------------------------------------------------------------------------- a store like any other

    @Override
    public int getContainerSize() {
        return NOOKS;
    }

    @Override
    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack out = ContainerHelper.removeItem(items, slot, amount);
        if (!out.isEmpty()) {
            setChanged();
        }
        return out;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        setChanged();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return fits(level, stack);
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override
    public void clearContent() {
        items.clear();
        setChanged();
    }

    /** Every change is seen by those around, and the ethers light the shelf. */
    @Override
    public void setChanged() {
        super.setChanged();
        if (level == null || level.isClientSide || isRemoved()) {
            return;
        }
        BlockState state = getBlockState();
        boolean lit = items.stream().anyMatch(s -> EtherContent.etherOf(s) != null);
        if (level.getBlockState(worldPosition) == state && state.getValue(BlockStateProperties.LIT) != lit) {
            level.setBlock(worldPosition, state.setValue(BlockStateProperties.LIT, lit), Block.UPDATE_ALL);
        }
        level.sendBlockUpdated(worldPosition, state, getBlockState(), Block.UPDATE_CLIENTS);
    }

    // -------------------------------------------------------------------------------------------------- saved and sent

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, true, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        NonNullList<ItemStack> before = items;
        items = NonNullList.withSize(NOOKS, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        if (level != null && level.isClientSide) {
            for (int i = 0; i < NOOKS; i++) {
                if (items.get(i).getCount() > before.get(i).getCount() || !items.get(i).isEmpty() && !ItemStack.isSameItem(items.get(i), before.get(i))) {
                    put[i] = level.getGameTime();
                }
            }
        }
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
