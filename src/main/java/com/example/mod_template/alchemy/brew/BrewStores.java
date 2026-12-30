package com.example.mod_template.alchemy.brew;

import com.example.mod_template.alchemy.Alchemy;
import com.example.mod_template.compat.Claims;
import com.example.mod_template.herb.HerbQuality;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.ledok.potions_ld.blocks.AlchemyTableBlock;
import net.ledok.potions_ld.recipe.CountedIngredient;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * Where a recipe is laid out from: the brewer's pockets first, then the chests, barrels and drawers beside the table that
 * this player may open. Everything of one kind and quality is one {@link Pile}.
 */
public final class BrewStores {

    /** So many blocks from either half of the table a store may stand. */
    private static final int REACH = 2;
    /** Machines and hoppers hold less than this. */
    private static final int SMALLEST = 9;
    private static final int MOST_VIEWS = 4000;

    /** One kind of thing, how much of it is at hand and how much of that is not in the pockets. */
    public static final class Pile {
        public final ItemStack one;
        private int pockets;
        private long stored;
        private int spoken;

        private Pile(ItemStack one) {
            this.one = one;
        }

        public int count() {
            return (int) Math.min(9999, pockets + stored);
        }

        private int free() {
            return count() - spoken;
        }

        private int quality() {
            return Alchemy.qualityIngredient(one) ? HerbQuality.readFromStack(one).level() : 0;
        }
    }

    /** So many things of one pile, to lie in one place on the table. */
    public record Portion(Pile pile, int count) {
    }

    /** A store and where it stands. */
    private record Store(BlockPos at, Storage<ItemVariant> holds) {
    }

    private final ServerPlayer player;
    private final List<Store> stores;
    /** The stores something was taken from. */
    private final Set<BlockPos> used = new java.util.LinkedHashSet<>();
    private final List<Pile> piles = new ArrayList<>();
    private final Set<Item> known = new java.util.HashSet<>();

    private BrewStores(ServerPlayer player, List<Store> stores) {
        this.player = player;
        this.stores = stores;
    }

    /** What is at hand for these ingredients. */
    public static BrewStores of(ServerPlayer player, BlockPos main, BlockState table, List<CountedIngredient> wanted) {
        BrewStores s = new BrewStores(player, around(player, main, table));
        for (CountedIngredient c : wanted) {
            for (ItemStack one : c.ingredient().getItems()) {
                s.known.add(one.getItem());
            }
        }
        Inventory pockets = player.getInventory();
        for (int i = 0; i < pockets.getContainerSize(); i++) {
            if (i < pockets.items.size() || i == Inventory.SLOT_OFFHAND) {
                s.add(pockets.getItem(i), pockets.getItem(i).getCount(), false, wanted);
            }
        }
        int views = 0;
        for (Store store : s.stores) {
            for (StorageView<ItemVariant> view : store.holds) {
                if (++views > MOST_VIEWS) {
                    return s;
                }
                if (!view.isResourceBlank() && view.getAmount() > 0) {
                    s.add(view.getResource().toStack(), view.getAmount(), true, wanted);
                }
            }
        }
        return s;
    }

    private void add(ItemStack stack, long count, boolean stored, List<CountedIngredient> wanted) {
        if (stack.isEmpty() || !known.contains(stack.getItem()) || wanted.stream().noneMatch(c -> c.ingredient().test(stack))) {
            return;
        }
        Pile pile = null;
        for (Pile p : piles) {
            pile = ItemStack.isSameItemSameComponents(p.one, stack) ? p : pile;
        }
        if (pile == null) {
            pile = new Pile(stack.copyWithCount(1));
            piles.add(pile);
        }
        if (stored) {
            pile.stored += count;
        } else {
            pile.pockets += (int) count;
        }
    }

    /** What only the stores have, for the book to count. */
    public List<ItemStack> stored() {
        List<ItemStack> out = new ArrayList<>();
        for (Pile p : piles) {
            if (p.stored > 0) {
                out.add(p.one.copyWithCount((int) Math.min(9999, p.stored)));
            }
        }
        return out;
    }

    /**
     * What to lay out for so many brews at once, the best quality first; null when there is not enough of something or it
     * takes more than {@code places} places. With {@code partly} it gives what there is.
     */
    public List<Portion> portions(List<CountedIngredient> recipe, java.util.function.ToIntFunction<CountedIngredient> needs, int brews, int places, boolean partly) {
        piles.forEach(p -> p.spoken = 0);
        List<Portion> out = new ArrayList<>();
        for (CountedIngredient c : recipe) {
            int left = needs.applyAsInt(c) * brews;
            List<Pile> fit = new ArrayList<>(piles.stream().filter(p -> c.ingredient().test(p.one)).toList());
            fit.sort(Comparator.comparingInt((Pile p) -> -p.quality()).thenComparingInt(p -> p.pockets > 0 ? 0 : 1));
            for (Pile p : fit) {
                while (left > 0 && p.free() > 0) {
                    if (out.size() >= places) {
                        if (partly) {
                            return out;
                        }
                        return null;
                    }
                    int n = Math.min(Math.min(left, p.free()), p.one.getMaxStackSize());
                    out.add(new Portion(p, n));
                    p.spoken += n;
                    left -= n;
                }
            }
            if (left > 0 && !partly) {
                return null;
            }
        }
        return out;
    }

    /** Takes a portion out of the pockets, and what they lack out of the stores. */
    public ItemStack take(Portion portion) {
        int left = portion.count;
        Inventory pockets = player.getInventory();
        for (int i = 0; i < pockets.getContainerSize() && left > 0; i++) {
            ItemStack s = pockets.getItem(i);
            if ((i < pockets.items.size() || i == Inventory.SLOT_OFFHAND) && ItemStack.isSameItemSameComponents(s, portion.pile.one)) {
                int n = Math.min(left, s.getCount());
                s.shrink(n);
                left -= n;
            }
        }
        ItemVariant what = ItemVariant.of(portion.pile.one);
        for (Store store : stores) {
            if (left <= 0) {
                break;
            }
            try (Transaction t = Transaction.openOuter()) {
                int got = (int) store.holds.extract(what, left, t);
                t.commit();
                left -= got;
                if (got > 0) {
                    used.add(store.at);
                }
            }
        }
        return portion.pile.one.copyWithCount(portion.count - left);
    }

    /** Where the things that were taken stood, the pockets aside. */
    public Set<BlockPos> used() {
        return used;
    }

    private static List<Store> around(ServerPlayer player, BlockPos main, BlockState table) {
        List<Store> out = new ArrayList<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<BlockPos> chests = new java.util.HashSet<>();
        Level level = player.level();
        BlockPos right = main.relative(table.getValue(AlchemyTableBlock.FACING).getClockWise());
        for (BlockPos pos : BlockPos.betweenClosed(
            new BlockPos(Math.min(main.getX(), right.getX()) - REACH, main.getY() - 1, Math.min(main.getZ(), right.getZ()) - REACH),
            new BlockPos(Math.max(main.getX(), right.getX()) + REACH, main.getY() + 2, Math.max(main.getZ(), right.getZ()) + REACH))) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be == null || be instanceof Container c && c.getContainerSize() < SMALLEST
                || be.getBlockState().getBlock() instanceof AlchemyTableBlock
                || be instanceof RandomizableContainer r && r.getLootTable() != null) {
                continue; // a chest nobody has opened yet keeps its secret
            }
            BlockState state = be.getBlockState();
            BlockPos at = pos.immutable();
            if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) == ChestType.RIGHT) {
                at = at.relative(ChestBlock.getConnectedDirection(state)); // both halves of a big chest are one
            }
            if (!chests.add(at) || !Claims.mayUse(player, at) || be instanceof BaseContainerBlockEntity b && !b.canOpen(player)) {
                continue;
            }
            Storage<ItemVariant> store = ItemStorage.SIDED.find(level, pos.immutable(), state, be, Direction.UP);
            if (store != null && store.supportsExtraction() && seen.add(store)) {
                out.add(new Store(pos.immutable(), store));
            }
        }
        return out;
    }
}
