package com.example.mod_template.farmer;

import com.example.mod_template.compat.Claims;
import com.example.mod_template.ModTemplate;
import com.example.mod_template.gather.Satchel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Farmer seed storage (Stage 8):
 * <ul>
 *   <li>{@link #BAG} — compact dynamic Seed Bag (max 32 distinct seed variants; legacy slots 33..36 take-only).</li>
 *   <li>{@link #CABINET} — unlimited paginated Seed Cabinet (45 slots/page, star filter, sort, safe packaged drop).</li>
 * </ul>
 */
public final class SeedStorage {
    private SeedStorage() {}

    public static final int PAGE_SIZE = 45;
    private static final String VAULT_TAG = "Vault";
    private static final String PACKAGED_TAG = "mod_template_seed_vault";

    public static final Satchel BAG = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("seed_bag"),
        new Satchel(new Item.Properties().stacksTo(1), true, true));
    public static final Block CABINET = Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id("seed_cabinet"), new Cabinet());
    public static final BlockItem CABINET_ITEM = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("seed_cabinet"),
        new BlockItem(CABINET, new Item.Properties()) {
            @Override
            public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                lines.add(Component.translatable("tooltip.mod_template.seed_cabinet").withStyle(ChatFormatting.GREEN));
                CustomData data = stack.get(DataComponents.CUSTOM_DATA);
                if (data != null && data.copyTag().contains(PACKAGED_TAG)) {
                    int n = data.copyTag().getCompound(PACKAGED_TAG).getList(VAULT_TAG, Tag.TAG_COMPOUND).size();
                    if (n > 0) {
                        lines.add(Component.translatable("tooltip.mod_template.seed_cabinet.stored", n).withStyle(ChatFormatting.GOLD));
                    }
                }
                lines.add(Component.translatable("tooltip.mod_template.seed_compost").withStyle(ChatFormatting.GRAY));
            }
        });
    public static final BlockEntityType<Drawers> DRAWERS = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
        ModTemplate.id("seed_cabinet"), BlockEntityType.Builder.of(Drawers::new, CABINET).build(null));

    public static void init() {
        ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, ModTemplate.id("rpg_farmer")))
            .register(entries -> {
                entries.accept(BAG);
                entries.accept(CABINET_ITEM);
            });
        // Only exchange the stack deliberately held by the player. Never inspect a bag or cabinet for fuel.
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown() || player.isSpectator()
                || !player.mayBuild() || !player.getOffhandItem().is(Items.DIRT)
                || !world.getBlockState(hit.getBlockPos()).is(Blocks.COMPOSTER)) return InteractionResult.PASS;
            ItemStack seeds = player.getMainHandItem();
            if (seeds.isEmpty() || !FarmerRules.isSeed(seeds)) return InteractionResult.PASS;
            if (world.isClientSide) return InteractionResult.SUCCESS;
            if (!Claims.mayChange(player, hit.getBlockPos())) return InteractionResult.FAIL;
            if (!plain(seeds) || !plain(player.getOffhandItem()) || seeds.getCount() < 32) {
                player.displayClientMessage(Component.translatable("message.mod_template.seed_compost_need"), true);
                return InteractionResult.FAIL;
            }
            if (!player.getAbilities().instabuild) {
                seeds.shrink(32);
                player.getOffhandItem().shrink(1);
            }
            player.getInventory().placeItemBackInInventory(new ItemStack(FarmerContent.HUMUS));
            world.levelEvent(1500, hit.getBlockPos(), 1);
            player.displayClientMessage(Component.translatable("message.mod_template.seed_compost_done"), true);
            return InteractionResult.SUCCESS;
        });
    }

    private static boolean plain(ItemStack stack) {
        return !stack.has(DataComponents.CUSTOM_DATA) && ItemStack.isSameItemSameComponents(stack, stack.getItem().getDefaultInstance());
    }

    public static boolean accepts(ItemStack stack) {
        return !stack.isEmpty() && !stack.has(DataComponents.CONTAINER) && !stack.has(DataComponents.BUNDLE_CONTENTS)
            && stack.getItem().canFitInsideContainerItems() && (FarmerRules.isSeed(stack) || SeedSelection.plantable(stack));
    }

    private static final class Cabinet extends Block implements EntityBlock {
        Cabinet() {
            super(BlockBehaviour.Properties.ofFullCopy(Blocks.BARREL));
            registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(BlockStateProperties.HORIZONTAL_FACING);
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Drawers(pos, state);
        }

        @Override
        public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
            super.setPlacedBy(level, pos, state, placer, stack);
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof Drawers drawers) {
                CustomData data = stack.get(DataComponents.CUSTOM_DATA);
                if (data != null && data.copyTag().contains(PACKAGED_TAG)) {
                    drawers.loadVaultTag(data.copyTag().getCompound(PACKAGED_TAG), level.registryAccess());
                }
            }
        }

        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof Drawers drawers) {
                if (drawers.takenBy(player)) {
                    // two open pages of one vault would overwrite each other
                    player.displayClientMessage(Component.translatable("message.mod_template.seed_cabinet.busy"), true);
                } else {
                    player.openMenu(drawers);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override protected List<ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder params) {
            // a cabinet that leaves packed with its seeds (onRemove) does not drop an empty one as well
            return params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY)
                instanceof Drawers drawers && drawers.vaultSize() > 54 ? List.of() : super.getDrops(state, params);
        }

        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
            if (!replacement.is(this) && !level.isClientSide && level.getBlockEntity(pos) instanceof Drawers drawers) {
                if (drawers.vaultSize() > 54) {
                    // Preserve huge seed vaults inside a single packaged cabinet drop to avoid entity-lag spikes.
                    ItemStack packaged = new ItemStack(CABINET_ITEM);
                    CompoundTag vaultTag = new CompoundTag();
                    drawers.saveVaultTag(vaultTag, level.registryAccess());
                    CustomData.update(DataComponents.CUSTOM_DATA, packaged, root -> root.put(PACKAGED_TAG, vaultTag));
                    level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, packaged));
                } else {
                    for (ItemStack stack : drawers.vault) {
                        if (!stack.isEmpty()) {
                            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack.copy());
                        }
                    }
                }
            }
            super.onRemove(state, level, pos, replacement, moving);
        }
    }

    /**
     * Unlimited paginated seed vault (Stage 8).
     * Stores an unbounded list of seed stacks with full NBT/genome/star preservation;
     * transparently migrates legacy 54-slot {@code Items} saves on first load.
     */
    public static final class Drawers extends BlockEntity implements MenuProvider {
        private final List<ItemStack> vault = new ArrayList<>();
        /** Who has the cabinet open: one player at a time. */
        @Nullable
        private Player viewer;

        boolean takenBy(Player other) {
            return viewer != null && viewer != other && !viewer.isRemoved()
                && viewer.containerMenu instanceof CabinetMenu open && open.drawers == this;
        }

        public Drawers(BlockPos pos, BlockState state) {
            super(DRAWERS, pos, state);
        }

        public int vaultSize() {
            return vault.size();
        }

        public List<ItemStack> vaultView() {
            return List.copyOf(vault);
        }

        /** Inserts a seed stack into the unlimited vault, merging identical variants first. Returns leftover (empty if accepted). */
        public ItemStack insertSeed(ItemStack stack) {
            ItemStack leftover = SeedVaultLogic.insert(vault, stack, accepts(stack));
            if (leftover.getCount() != stack.getCount()) {
                setChanged();
            }
            return leftover;
        }

        public void sortVault(boolean byStars) {
            SeedVaultLogic.sort(vault, byStars);
            setChanged();
        }

        private void compact() {
            vault.removeIf(ItemStack::isEmpty);
        }

        void loadVaultTag(CompoundTag tag, HolderLookup.Provider registries) {
            vault.clear();
            if (tag.contains(VAULT_TAG, Tag.TAG_LIST)) {
                ListTag list = tag.getList(VAULT_TAG, Tag.TAG_COMPOUND);
                for (int i = 0; i < list.size(); i++) {
                    ItemStack parsed = ItemStack.parseOptional(registries, list.getCompound(i));
                    if (!parsed.isEmpty()) {
                        vault.add(parsed);
                    }
                }
            } else if (tag.contains("Items")) {
                // Legacy 54-slot migration: preserve all existing seed stacks without loss.
                NonNullList<ItemStack> legacy = NonNullList.withSize(54, ItemStack.EMPTY);
                ContainerHelper.loadAllItems(tag, legacy, registries);
                for (ItemStack s : legacy) {
                    if (!s.isEmpty()) {
                        vault.add(s);
                    }
                }
            }
            setChanged();
        }

        void saveVaultTag(CompoundTag tag, HolderLookup.Provider registries) {
            compact();
            ListTag list = new ListTag();
            for (ItemStack s : vault) {
                if (!s.isEmpty()) {
                    list.add(s.save(registries));
                }
            }
            tag.put(VAULT_TAG, list);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            loadVaultTag(tag, registries);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            saveVaultTag(tag, registries);
        }

        @Override
        public Component getDisplayName() {
            return CABINET.getName();
        }

        @Override
        public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
            viewer = player;
            return new CabinetMenu(id, inv, this);
        }
    }

    /**
     * Paginated 9×6 Seed Cabinet menu (45 storage slots/page + 9 control buttons in row 6).
     * Supports unlimited pages, star filtering (All / ★+ / ★★+ / ★★★+ / ★★★★), and sorting.
     */
    public static final class CabinetMenu extends ChestMenu {
        private final Drawers drawers;
        private final SimpleContainer pageView;
        private int page = 0;
        private int minStars = 0; // 0 = all, 1..4 = star filter
        private boolean sortByStars = false;
        private final List<Integer> filteredIndices = new ArrayList<>();
        private boolean syncing = false;

        CabinetMenu(int id, Inventory inv, Drawers drawers) {
            this(id, inv, drawers, new SimpleContainer(54));
        }

        private CabinetMenu(int id, Inventory inv, Drawers drawers, SimpleContainer pageView) {
            super(MenuType.GENERIC_9x6, id, inv, pageView, 6);
            this.drawers = drawers;
            this.pageView = pageView;
            for (int i = 0; i < 54; i++) {
                Slot old = slots.get(i);
                final int slotIdx = i;
                Slot slot = new Slot(pageView, i, old.x, old.y) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return slotIdx < PAGE_SIZE && accepts(stack);
                    }

                    @Override
                    public boolean mayPickup(Player player) {
                        return slotIdx < PAGE_SIZE;
                    }
                };
                slot.index = i;
                slots.set(i, slot);
            }
            refreshPage();
        }

        private int totalPages() {
            // Always allow navigating to a fresh empty page when the last page is full (in unfiltered mode).
            int count = filteredIndices.size();
            int pages = Math.max(1, (count + PAGE_SIZE - 1) / PAGE_SIZE);
            if (minStars == 0 && count > 0 && count % PAGE_SIZE == 0) {
                pages++;
            }
            return pages;
        }

        private void rebuildFilter() {
            filteredIndices.clear();
            for (int i = 0; i < drawers.vault.size(); i++) {
                ItemStack s = drawers.vault.get(i);
                if (s.isEmpty()) {
                    continue;
                }
                if (minStars == 0 || CropQuality.readFromStack(s).level() >= minStars) {
                    filteredIndices.add(i);
                }
            }
        }

        private void refreshPage() {
            syncing = true;
            try {
                rebuildFilter();
                int pages = totalPages();
                if (page >= pages) {
                    page = Math.max(0, pages - 1);
                }
                int start = page * PAGE_SIZE;
                for (int i = 0; i < PAGE_SIZE; i++) {
                    int listPos = start + i;
                    if (listPos < filteredIndices.size()) {
                        pageView.setItem(i, drawers.vault.get(filteredIndices.get(listPos)).copy());
                    } else {
                        pageView.setItem(i, ItemStack.EMPTY);
                    }
                }
                // Row 6 controls (slots 45..53)
                for (int i = PAGE_SIZE; i < 54; i++) {
                    pageView.setItem(i, ItemStack.EMPTY);
                }
                ItemStack prev = new ItemStack(page > 0 ? Items.ARROW : Items.GRAY_STAINED_GLASS_PANE);
                prev.set(DataComponents.CUSTOM_NAME, Component.translatable("gui.mod_template.seed_cabinet.prev")
                    .withStyle(page > 0 ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
                pageView.setItem(45, prev);

                ItemStack filterBtn = new ItemStack(minStars > 0 ? Items.GOLD_NUGGET : Items.HOPPER);
                filterBtn.set(DataComponents.CUSTOM_NAME, Component.translatable(
                    minStars == 0 ? "gui.mod_template.seed_cabinet.filter_all" : "gui.mod_template.seed_cabinet.filter_stars",
                    minStars).withStyle(ChatFormatting.AQUA));
                pageView.setItem(47, filterBtn);

                ItemStack info = new ItemStack(Items.BOOK);
                info.set(DataComponents.CUSTOM_NAME, Component.translatable("gui.mod_template.seed_cabinet.page",
                    page + 1, pages, drawers.vault.size()).withStyle(ChatFormatting.GREEN));
                pageView.setItem(49, info);

                ItemStack sortBtn = new ItemStack(Items.COMPARATOR);
                sortBtn.set(DataComponents.CUSTOM_NAME, Component.translatable(
                    sortByStars ? "gui.mod_template.seed_cabinet.sort_stars" : "gui.mod_template.seed_cabinet.sort_name")
                    .withStyle(ChatFormatting.GOLD));
                pageView.setItem(51, sortBtn);

                ItemStack next = new ItemStack(page + 1 < pages ? Items.ARROW : Items.GRAY_STAINED_GLASS_PANE);
                next.set(DataComponents.CUSTOM_NAME, Component.translatable("gui.mod_template.seed_cabinet.next")
                    .withStyle(page + 1 < pages ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
                pageView.setItem(53, next);
            } finally {
                syncing = false;
            }
            broadcastChanges();
        }

        private void flushPageToVault() {
            if (syncing) {
                return;
            }
            int start = page * PAGE_SIZE;
            List<ItemStack> newlyAdded = new ArrayList<>();
            for (int i = 0; i < PAGE_SIZE; i++) {
                ItemStack current = pageView.getItem(i);
                int listPos = start + i;
                if (listPos < filteredIndices.size()) {
                    drawers.vault.set(filteredIndices.get(listPos), current.copy());
                } else if (!current.isEmpty()) {
                    newlyAdded.add(current.copy());
                }
            }
            drawers.compact();
            for (ItemStack added : newlyAdded) {
                drawers.insertSeed(added);
            }
            drawers.setChanged();
        }

        @Override
        public void clicked(int slotId, int button, ClickType clickType, Player player) {
            if (slotId >= PAGE_SIZE && slotId < 54) {
                if (slotId == 45 && page > 0) {
                    flushPageToVault();
                    page--;
                    refreshPage();
                } else if (slotId == 47) {
                    flushPageToVault();
                    minStars = (minStars + 1) % 5;
                    page = 0;
                    refreshPage();
                } else if (slotId == 51) {
                    flushPageToVault();
                    sortByStars = !sortByStars;
                    drawers.sortVault(sortByStars);
                    refreshPage();
                } else if (slotId == 53 && page + 1 < totalPages()) {
                    flushPageToVault();
                    page++;
                    refreshPage();
                }
                return;
            }
            super.clicked(slotId, button, clickType, player);
            if (!player.level().isClientSide) {
                flushPageToVault();
                refreshPage();
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            if (index >= PAGE_SIZE && index < 54) {
                return ItemStack.EMPTY;
            }
            if (index >= 54) {
                // Shift-click from player inventory straight into the unlimited vault!
                Slot slot = slots.get(index);
                if (!slot.hasItem()) {
                    return ItemStack.EMPTY;
                }
                ItemStack stack = slot.getItem();
                if (!accepts(stack)) {
                    return ItemStack.EMPTY;
                }
                ItemStack copy = stack.copy();
                ItemStack leftover = drawers.insertSeed(stack);
                slot.set(leftover);
                slot.setChanged();
                refreshPage();
                return copy;
            }
            ItemStack moved = super.quickMoveStack(player, index);
            if (!moved.isEmpty() && !player.level().isClientSide) {
                flushPageToVault();
                refreshPage();
            }
            return moved;
        }

        @Override
        public void removed(Player player) {
            if (!player.level().isClientSide) {
                flushPageToVault();
            }
            super.removed(player);
        }

        @Override
        public boolean stillValid(Player player) {
            return !drawers.isRemoved()
                && player.distanceToSqr(drawers.getBlockPos().getX() + 0.5, drawers.getBlockPos().getY() + 0.5, drawers.getBlockPos().getZ() + 0.5) <= 64.0;
        }
    }
}
