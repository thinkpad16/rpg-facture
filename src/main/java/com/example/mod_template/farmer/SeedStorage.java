package com.example.mod_template.farmer;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.gather.Satchel;
import java.util.List;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;

public final class SeedStorage {
    private SeedStorage() {}

    public static final Satchel BAG = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("seed_bag"),
        new Satchel(new Item.Properties().stacksTo(1), true, true));
    public static final Block CABINET = Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id("seed_cabinet"), new Cabinet());
    public static final BlockItem CABINET_ITEM = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("seed_cabinet"),
        new BlockItem(CABINET, new Item.Properties()) {
            @Override
            public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                lines.add(Component.translatable("tooltip.mod_template.seed_cabinet").withStyle(ChatFormatting.GREEN));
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
            if (!world.mayInteract(player, hit.getBlockPos())) return InteractionResult.FAIL;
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

        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof Drawers drawers) player.openMenu(drawers);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
            if (!replacement.is(this) && !level.isClientSide && level.getBlockEntity(pos) instanceof Drawers drawers) {
                Containers.dropContents(level, pos, drawers);
            }
            super.onRemove(state, level, pos, replacement, moving);
        }
    }

    public static final class Drawers extends BaseContainerBlockEntity {
        private NonNullList<ItemStack> contents = NonNullList.withSize(54, ItemStack.EMPTY);

        Drawers(BlockPos pos, BlockState state) {
            super(DRAWERS, pos, state);
        }

        @Override public int getContainerSize() { return 54; }
        @Override protected NonNullList<ItemStack> getItems() { return contents; }
        @Override protected void setItems(NonNullList<ItemStack> items) { contents = items; }
        @Override protected Component getDefaultName() { return CABINET.getName(); }
        @Override public boolean canPlaceItem(int slot, ItemStack stack) { return accepts(stack); }

        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            contents.clear();
            ContainerHelper.loadAllItems(tag, contents, registries);
        }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            ContainerHelper.saveAllItems(tag, contents, registries);
        }

        @Override protected ChestMenu createMenu(int id, Inventory inventory) {
            return new ChestMenu(MenuType.GENERIC_9x6, id, inventory, this, 6) {
                {
                    for (int i = 0; i < Drawers.this.getContainerSize(); i++) {
                        Slot old = slots.get(i);
                        Slot slot = new Slot(Drawers.this, i, old.x, old.y) {
                            @Override public boolean mayPlace(ItemStack stack) { return accepts(stack); }
                        };
                        slot.index = i;
                        slots.set(i, slot);
                    }
                }
            };
        }
    }
}
