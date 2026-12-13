package com.example.mod_template.gather;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.SimpleContainer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.ChatFormatting;

/**
 * The gatherer's satchel: a bag only for what plants give (herbs, moss, resin, reeds, lilies, bamboo, essences,
 * seeds). Right-click opens it; a finished harvest goes straight into it while there is room. One row, and one row
 * more for each rank of «Торба збирача».
 */
public final class Satchel extends Item {

    public static final int MAX_ROWS = 4;
    public static final int SIZE = MAX_ROWS * 9;

    private static Set<Item> gathered;

    public Satchel(Properties properties) {
        super(properties);
    }

    /** Whether an item is something plants give. */
    public static boolean fits(ItemStack stack) {
        if (stack.isEmpty() || stack.getItem() instanceof Satchel) {
            return false;
        }
        if (gathered == null) {
            Set<Item> set = new HashSet<>();
            for (GatherKind kind : GatherKind.values()) {
                for (int t = 0; t < kind.tiers(); t++) {
                    if (kind.drop(t) != null) {
                        set.add(kind.drop(t));
                    }
                    if (kind.extra(t) != null) {
                        set.add(kind.extra(t));
                    }
                }
            }
            gathered = set;
        }
        return gathered.contains(stack.getItem());
    }

    public static int rows(Player player) {
        return player instanceof ServerPlayer sp ? 1 + Math.min(3, Gathering.rank(sp, "satchel")) : 1;
    }

    static NonNullList<ItemStack> read(ItemStack satchel) {
        NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        satchel.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        return items;
    }

    static void write(ItemStack satchel, NonNullList<ItemStack> items) {
        satchel.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
    }

    /** Puts a harvested stack into the first satchel the player carries; returns what did not fit. */
    public static ItemStack collect(ServerPlayer player, ItemStack stack) {
        if (!fits(stack) || player.containerMenu instanceof Menu) {
            return stack;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack bag = inv.getItem(i);
            if (bag.getItem() instanceof Satchel) {
                int before = stack.getCount();
                NonNullList<ItemStack> items = read(bag);
                int slots = rows(player) * 9;
                for (int s = 0; s < slots && !stack.isEmpty(); s++) {
                    ItemStack in = items.get(s);
                    if (!in.isEmpty() && ItemStack.isSameItemSameComponents(in, stack) && in.getCount() < in.getMaxStackSize()) {
                        int move = Math.min(stack.getCount(), in.getMaxStackSize() - in.getCount());
                        in.grow(move);
                        stack.shrink(move);
                    }
                }
                for (int s = 0; s < slots && !stack.isEmpty(); s++) {
                    if (items.get(s).isEmpty()) {
                        items.set(s, stack.copy());
                        stack.setCount(0);
                    }
                }
                if (stack.getCount() != before) {
                    write(bag, items);
                    player.level().playSound(null, player.blockPosition(), SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 0.6f, 1.1f);
                }
                if (stack.isEmpty()) {
                    return ItemStack.EMPTY;
                }
            }
        }
        return stack;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack bag = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            int rows = rows(sp);
            int slot = hand == InteractionHand.MAIN_HAND ? sp.getInventory().selected : Inventory.SLOT_OFFHAND;
            sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new Menu(id, inv, bag, slot, rows), bag.getHoverName()));
            level.playSound(null, sp.blockPosition(), SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, 0.5f, 1.2f);
        }
        return InteractionResultHolder.sidedSuccess(bag, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines, TooltipFlag flag) {
        int n = 0;
        for (ItemStack s : read(stack)) {
            n += s.isEmpty() ? 0 : 1;
        }
        lines.add(Component.translatable("tooltip.mod_template.satchel", n).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.mod_template.satchel.hint").withStyle(ChatFormatting.DARK_GRAY));
    }

    /** The satchel open: a chest of 1–4 rows that takes only what plants give; the satchel itself cannot move. */
    public static final class Menu extends ChestMenu {

        private final ItemStack bag;
        private final int bagSlot;
        private final SimpleContainer box;

        Menu(int id, Inventory inv, ItemStack bag, int bagSlot, int rows) {
            this(id, inv, bag, bagSlot, rows, new SimpleContainer(SIZE));
        }

        private Menu(int id, Inventory inv, ItemStack bag, int bagSlot, int rows, SimpleContainer box) {
            super(type(rows), id, inv, box, rows);
            this.bag = bag;
            this.bagSlot = bagSlot;
            this.box = box;
            NonNullList<ItemStack> items = read(bag);
            for (int i = 0; i < SIZE; i++) {
                box.setItem(i, items.get(i));
            }
            for (int i = 0; i < slots.size(); i++) {
                Slot old = slots.get(i);
                Slot slot;
                if (i < rows * 9) {
                    slot = new Slot(box, old.getContainerSlot(), old.x, old.y) {
                        @Override
                        public boolean mayPlace(ItemStack stack) {
                            return fits(stack);
                        }
                    };
                } else if (old.container == inv && old.getContainerSlot() == bagSlot) {
                    slot = new Slot(inv, old.getContainerSlot(), old.x, old.y) {
                        @Override
                        public boolean mayPickup(Player player) {
                            return false;
                        }

                        @Override
                        public boolean mayPlace(ItemStack stack) {
                            return false;
                        }
                    };
                } else {
                    continue;
                }
                slot.index = i;
                slots.set(i, slot);
            }
        }

        private static MenuType<ChestMenu> type(int rows) {
            return switch (rows) {
                case 1 -> MenuType.GENERIC_9x1;
                case 2 -> MenuType.GENERIC_9x2;
                case 3 -> MenuType.GENERIC_9x3;
                default -> MenuType.GENERIC_9x4;
            };
        }

        @Override
        public void clicked(int slot, int button, ClickType type, Player player) {
            if (type == ClickType.SWAP && button == bagSlot) {
                return;
            }
            super.clicked(slot, button, type, player);
        }

        @Override
        public boolean stillValid(Player player) {
            return player.getInventory().getItem(bagSlot) == bag && !bag.isEmpty();
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
            for (int i = 0; i < SIZE; i++) {
                items.set(i, box.getItem(i));
            }
            write(bag, items);
        }
    }
}
