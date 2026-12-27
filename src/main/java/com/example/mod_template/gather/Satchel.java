package com.example.mod_template.gather;

import com.example.mod_template.compat.Claims;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.core.Direction;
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
    /** Stage 8 / Owner A1: SeedBag holds up to 32 distinct seed variants (slots 0..31); legacy slots 32..35 are take-only. */
    public static final int SEED_BAG_MAX = 32;

    /** Dynamic compact row count for the SeedBag (1..4 rows): shows occupied slots + 1 empty, or 4 if legacy 32..35 are occupied. */
    public static int seedBagRows(NonNullList<ItemStack> items) {
        int occupied = 0;
        boolean hasLegacyOverflow = false;
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).isEmpty()) {
                occupied++;
                if (i >= SEED_BAG_MAX) {
                    hasLegacyOverflow = true;
                }
            }
        }
        if (hasLegacyOverflow) {
            return MAX_ROWS;
        }
        int visible = Math.min(SEED_BAG_MAX, occupied + 1);
        return Math.max(1, Math.min(MAX_ROWS, (visible + 8) / 9));
    }

    /** True if {@code candidate} can merge into an existing identical variant or fit into slots 0..31 without exceeding 32 variants. */
    public static boolean canInsertSeedVariant(NonNullList<ItemStack> items, ItemStack candidate) {
        if (candidate.isEmpty()) {
            return false;
        }
        int limit = Math.min(SEED_BAG_MAX, items.size());
        for (int i = 0; i < limit; i++) {
            ItemStack in = items.get(i);
            if (!in.isEmpty() && ItemStack.isSameItemSameComponents(in, candidate) && in.getCount() < in.getMaxStackSize()) {
                return true;
            }
        }
        for (int i = 0; i < limit; i++) {
            if (items.get(i).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static Set<Item> gathered;

    private final boolean harvest;
    private final boolean seeds;

    public Satchel(Properties properties) {
        this(properties, false);
    }

    public Satchel(Properties properties, boolean harvest) {
        this(properties, harvest, false);
    }

    public Satchel(Properties properties, boolean harvest, boolean seeds) {
        super(properties);
        this.harvest = harvest;
        this.seeds = seeds;
    }

    private boolean accepts(ItemStack stack) {
        if (seeds) return com.example.mod_template.farmer.SeedStorage.accepts(stack);
        if (!harvest) return fits(stack);
        if (stack.isEmpty() || stack.getItem() instanceof Satchel || stack.has(DataComponents.CONTAINER)
            || !stack.getItem().canFitInsideContainerItems()) return false;
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        var table = com.example.mod_template.unlock.Unlocks.SERVER;
        return table.plants.containsKey(id) || table.crops.containsKey(id)
            || com.example.mod_template.farmer.FarmerRules.isSeed(stack)
            || stack.is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags.CROPS)
            || (com.example.mod_template.farmer.CropQuality.isGraded(stack) && stack.has(DataComponents.FOOD));
    }

    @Override
    public boolean canFitInsideContainerItems() {
        return false;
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
        return collect(player, stack, false);
    }

    public static ItemStack collect(ServerPlayer player, ItemStack stack, boolean harvest) {
        return collect(player, stack, harvest, false);
    }

    public static ItemStack collectSeeds(ServerPlayer player, ItemStack stack) {
        return collect(player, stack, true, true);
    }

    private static ItemStack collect(ServerPlayer player, ItemStack stack, boolean harvest, boolean seeds) {
        if (stack.isEmpty() || player.containerMenu instanceof Menu) {
            return stack;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack bag = inv.getItem(i);
            if (bag.getItem() instanceof Satchel satchel && satchel.harvest == harvest && satchel.seeds == seeds && satchel.accepts(stack)) {
                int before = stack.getCount();
                NonNullList<ItemStack> items = read(bag);
                int slots = seeds ? SEED_BAG_MAX : (harvest ? SIZE : rows(player) * 9);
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
                        items.set(s, stack.split(Math.min(stack.getCount(), stack.getMaxStackSize())));
                    }
                }
                if (stack.getCount() != before) {
                    write(bag, items);
                    inv.setChanged();
                    if (!harvest) player.level().playSound(null, player.blockPosition(), SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 0.6f, 1.1f);
                }
                if (stack.isEmpty()) {
                    return ItemStack.EMPTY;
                }
            }
        }
        return stack;
    }

    /** Only slot one is ever planted. Never silently switch crops when it runs out. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        Level world = context.getLevel();
        var soil = context.getClickedPos();
        if (!seeds || player == null || !player.isShiftKeyDown() || context.getClickedFace() != Direction.UP
                || !(world.getBlockState(soil).getBlock() instanceof FarmBlock)) return InteractionResult.PASS;
        if (world.isClientSide) return InteractionResult.SUCCESS;
        ItemStack bag = context.getItemInHand();
        var contents = read(bag);
        ItemStack seed = contents.getFirst();
        if (!(seed.getItem() instanceof BlockItem plant) || !com.example.mod_template.farmer.SeedSelection.plantable(seed)) {
            player.displayClientMessage(Component.translatable("breeding.mod_template.firstSlot"),true);
            return InteractionResult.FAIL;
        }
        if (!player.mayBuild() || player.isSpectator() || !world.isEmptyBlock(soil.above())
                || !Claims.mayChange(player, soil.above()) || !player.mayUseItemAt(soil.above(),Direction.UP,seed)
                || com.example.mod_template.farmer.FarmerRules.isFakePlayer(player)) return InteractionResult.FAIL;
        // Placement uses the actual seed stack so level checks, lineage and normal item costs still apply.
        var hit = new net.minecraft.world.phys.BlockHitResult(context.getClickLocation(),Direction.UP,soil,false);
        var place = new UseOnContext(world,player,context.getHand(),seed,hit) {};
        InteractionResult result = plant.place(new BlockPlaceContext(place));
        if (result.consumesAction()) {
            write(bag,contents);
            player.getInventory().setChanged();
            player.displayClientMessage(Component.translatable("breeding.mod_template.remaining",seed.getCount()),true);
        }
        return result;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack bag = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            int rows = seeds ? seedBagRows(read(bag)) : (harvest ? MAX_ROWS : rows(sp));
            int slot = hand == InteractionHand.MAIN_HAND ? sp.getInventory().selected : Inventory.SLOT_OFFHAND;
            sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new Menu(id, inv, bag, slot, rows), bag.getHoverName()));
            level.playSound(null, sp.blockPosition(), SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, 0.5f, 1.2f);
        }
        return InteractionResultHolder.sidedSuccess(bag, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines, TooltipFlag flag) {
        int n = 0;
        var items = read(stack);
        for (ItemStack s : items) {
            n += s.isEmpty() ? 0 : 1;
        }
        if (seeds) {
            lines.add(Component.translatable("tooltip.mod_template.seed_bag", n, SEED_BAG_MAX).withStyle(ChatFormatting.GREEN));
            ItemStack selected = items.getFirst();
            lines.add(Component.translatable("breeding.mod_template.quickSow").withStyle(ChatFormatting.GOLD));
            if (!selected.isEmpty()) lines.add(Component.literal("1 · ").append(selected.getHoverName()).append(" ×" + selected.getCount()));
            lines.add(Component.translatable("tooltip.mod_template.seed_bag.controls").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (harvest) {
            lines.add(Component.translatable("tooltip.mod_template.harvest_satchel", n, SIZE).withStyle(ChatFormatting.GREEN));
            return;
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
                    final int containerIdx = old.getContainerSlot();
                    final boolean seedBag = ((Satchel) bag.getItem()).seeds;
                    slot = new Slot(box, containerIdx, old.x, old.y) {
                        @Override
                        public boolean mayPlace(ItemStack stack) {
                            if (seedBag && containerIdx >= SEED_BAG_MAX) {
                                return false; // Legacy slots 32..35 are take-only; max 32 distinct variants.
                            }
                            return ((Satchel) bag.getItem()).accepts(stack);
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
            // Persist each edit as well as closing, including when death drops an open bag.
            box.addListener(ignored -> saveContents());
        }

        private void saveContents() {
            if (bag.isEmpty()) return;
            NonNullList<ItemStack> contents = NonNullList.withSize(SIZE, ItemStack.EMPTY);
            for (int i = 0; i < SIZE; i++) contents.set(i, box.getItem(i));
            write(bag, contents);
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
            saveContents();
        }
    }
}
