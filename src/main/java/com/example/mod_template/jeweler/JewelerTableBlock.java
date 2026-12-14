package com.example.mod_template.jeweler;

import com.example.mod_template.registry.ModItems;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 2-block wide Jeweler's Workbench ({@code PART = LEFT | RIGHT}) supporting 3 slottable upgrades
 * ({@code HAS_MAGNIFIER}, {@code HAS_SCALE}, {@code HAS_VISE}) modeled after {@code AlchemyTableBlock}.
 */
public final class JewelerTableBlock extends HorizontalDirectionalBlock {

    public enum JewelerPart implements StringRepresentable {
        LEFT("left"),
        RIGHT("right");

        private final String serializedName;

        JewelerPart(String serializedName) {
            this.serializedName = serializedName;
        }

        @Override
        public String getSerializedName() {
            return serializedName;
        }
    }

    public static final MapCodec<JewelerTableBlock> CODEC = simpleCodec(JewelerTableBlock::new);
    public static final EnumProperty<JewelerPart> PART = EnumProperty.create("part", JewelerPart.class);
    public static final BooleanProperty HAS_MAGNIFIER = BooleanProperty.create("has_magnifier");
    public static final BooleanProperty HAS_SCALE = BooleanProperty.create("has_scale");
    public static final BooleanProperty HAS_VISE = BooleanProperty.create("has_vise");

    private static final Map<Direction, VoxelShape> LEFT_SHAPES = new EnumMap<>(Direction.class);
    private static final Map<Direction, VoxelShape> RIGHT_SHAPES = new EnumMap<>(Direction.class);

    static {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            LEFT_SHAPES.put(dir, Shapes.or(
                rotBox(dir, 1.0, 0.0, 1.0, 5.0, 14.0, 15.0),
                rotBox(dir, 4.5, 10.2, 2.0, 16.0, 14.0, 14.0),
                rotBox(dir, 0.5, 14.0, 1.0, 16.0, 16.0, 15.0),
                rotBox(dir, 1.5, 16.0, 1.2, 16.0, 26.0, 5.8)
            ));
            RIGHT_SHAPES.put(dir, Shapes.or(
                rotBox(dir, 11.0, 0.0, 1.0, 15.0, 14.0, 15.0),
                rotBox(dir, 0.0, 10.2, 2.0, 11.5, 14.0, 14.0),
                rotBox(dir, 0.0, 14.0, 1.0, 15.5, 16.0, 15.0),
                rotBox(dir, 0.0, 16.0, 1.2, 14.5, 26.0, 5.8)
            ));
        }
    }

    public JewelerTableBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
            .setValue(FACING, Direction.SOUTH)
            .setValue(PART, JewelerPart.LEFT)
            .setValue(HAS_MAGNIFIER, false)
            .setValue(HAS_SCALE, false)
            .setValue(HAS_VISE, false));
    }

    private static VoxelShape rotBox(Direction facing, double x0, double y0, double z0, double x1, double y1, double z1) {
        return switch (facing) {
            case WEST  -> Shapes.box((16.0 - z1) / 16.0, y0 / 16.0, x0 / 16.0, (16.0 - z0) / 16.0, y1 / 16.0, x1 / 16.0);
            case NORTH -> Shapes.box((16.0 - x1) / 16.0, y0 / 16.0, (16.0 - z1) / 16.0, (16.0 - x0) / 16.0, y1 / 16.0, (16.0 - z0) / 16.0);
            case EAST  -> Shapes.box(z0 / 16.0, y0 / 16.0, (16.0 - x1) / 16.0, z1 / 16.0, y1 / 16.0, (16.0 - x0) / 16.0);
            default    -> Shapes.box(x0 / 16.0, y0 / 16.0, z0 / 16.0, x1 / 16.0, y1 / 16.0, z1 / 16.0);
        };
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART, HAS_MAGNIFIER, HAS_SCALE, HAS_VISE);
    }

    public static BlockPos pairedPos(BlockPos pos, BlockState state) {
        Direction facing = state.getValue(FACING);
        return state.getValue(PART) == JewelerPart.LEFT
            ? pos.relative(facing.getCounterClockWise())
            : pos.relative(facing.getClockWise());
    }

    public static BlockPos leftPos(BlockPos pos, BlockState state) {
        return state.getValue(PART) == JewelerPart.LEFT ? pos : pairedPos(pos, state);
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Direction facing = context.getHorizontalDirection().getOpposite();
        BlockPos rightPos = pos.relative(facing.getCounterClockWise());
        if (level.getWorldBorder().isWithinBounds(rightPos) && level.getBlockState(rightPos).canBeReplaced(context)) {
            return defaultBlockState().setValue(FACING, facing).setValue(PART, JewelerPart.LEFT);
        }
        return null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && state.getValue(PART) == JewelerPart.LEFT) {
            BlockPos rightPos = pos.relative(state.getValue(FACING).getCounterClockWise());
            level.setBlock(rightPos, state.setValue(PART, JewelerPart.RIGHT), Block.UPDATE_ALL);
        }
    }

    @Override
    protected BlockState updateShape(
        BlockState state,
        Direction direction,
        BlockState neighborState,
        LevelAccessor level,
        BlockPos pos,
        BlockPos neighborPos
    ) {
        Direction expected = state.getValue(PART) == JewelerPart.LEFT
            ? state.getValue(FACING).getCounterClockWise()
            : state.getValue(FACING).getClockWise();
        if (direction == expected) {
            if (!neighborState.is(this)
                || neighborState.getValue(PART) == state.getValue(PART)
                || neighborState.getValue(FACING) != state.getValue(FACING)) {
                return Blocks.AIR.defaultBlockState();
            }
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    protected ItemInteractionResult useItemOn(
        ItemStack stack,
        BlockState state,
        Level level,
        BlockPos pos,
        Player player,
        InteractionHand hand,
        BlockHitResult hit
    ) {
        if (stack.getItem() instanceof JewelerUpgradeItem upgradeItem) {
            BlockPos controllerPos = leftPos(pos, state);
            BlockState controllerState = level.getBlockState(controllerPos);
            if (!controllerState.is(this)) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            BooleanProperty prop = propertyFor(upgradeItem.getKind());
            if (!controllerState.getValue(prop)) {
                if (!level.isClientSide) {
                    level.setBlock(controllerPos, controllerState.setValue(prop, true), Block.UPDATE_ALL);
                    if (!player.isCreative()) {
                        stack.shrink(1);
                    }
                    level.playSound(null, controllerPos, SoundEvents.AMETHYST_BLOCK_PLACE, SoundSource.BLOCKS, 0.9f, 1.15f);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            return ItemInteractionResult.CONSUME;
        }
        if (!stack.isEmpty() && JewelerContent.claims(player, stack)) {
            BlockPos controllerPos = leftPos(pos, state);
            BlockState controllerState = level.getBlockState(controllerPos);
            if (controllerState.is(this) && !level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp) {
                JewelerWork.use(sp, hand, stack, controllerPos, controllerState);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) {
            // an empty hand opens the list of pieces the jeweler makes here
            BlockPos controller = leftPos(pos, state);
            if (!level.getBlockState(controller).is(this)) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp) {
                Jewelcraft.open(sp, controller);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        BlockPos controllerPos = leftPos(pos, state);
        BlockState controllerState = level.getBlockState(controllerPos);
        if (!controllerState.is(this)) {
            return InteractionResult.PASS;
        }
        for (JewelerUpgradeKind kind : new JewelerUpgradeKind[] { JewelerUpgradeKind.VISE, JewelerUpgradeKind.SCALE, JewelerUpgradeKind.MAGNIFIER }) {
            BooleanProperty prop = propertyFor(kind);
            if (controllerState.getValue(prop)) {
                if (!level.isClientSide) {
                    level.setBlock(controllerPos, controllerState.setValue(prop, false), Block.UPDATE_ALL);
                    if (!player.isCreative()) {
                        ItemStack drop = new ItemStack(itemFor(kind));
                        if (!player.getInventory().add(drop)) {
                            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, drop);
                        }
                    }
                    level.playSound(null, controllerPos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8f, 1.1f);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return InteractionResult.PASS;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos otherPos = pairedPos(pos, state);
        BlockState otherState = level.getBlockState(otherPos);
        BlockPos controllerPos = leftPos(pos, state);
        BlockState controllerState = level.getBlockState(controllerPos);

        if (!level.isClientSide && !player.isCreative() && controllerState.is(this)) {
            for (JewelerUpgradeKind kind : JewelerUpgradeKind.values()) {
                if (controllerState.getValue(propertyFor(kind))) {
                    Containers.dropItemStack(
                        level,
                        controllerPos.getX() + 0.5,
                        controllerPos.getY() + 1.05,
                        controllerPos.getZ() + 0.5,
                        new ItemStack(itemFor(kind))
                    );
                }
            }
        }

        if (otherState.is(this) && otherState.getValue(PART) != state.getValue(PART)) {
            if (!level.isClientSide) {
                if (state.getValue(PART) == JewelerPart.RIGHT && !player.isCreative() && player.hasCorrectToolForDrops(otherState)) {
                    Block.dropResources(otherState, level, otherPos, null, player, player.getMainHandItem());
                }
                level.setBlock(
                    otherPos,
                    Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS
                );
                level.levelEvent(player, 2001, otherPos, Block.getId(otherState));
            } else {
                level.setBlock(
                    otherPos,
                    Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS
                );
                level.addDestroyBlockEffect(otherPos, otherState);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Direction facing = state.getValue(FACING);
        return state.getValue(PART) == JewelerPart.RIGHT
            ? RIGHT_SHAPES.getOrDefault(facing, RIGHT_SHAPES.get(Direction.SOUTH))
            : LEFT_SHAPES.getOrDefault(facing, LEFT_SHAPES.get(Direction.SOUTH));
    }

    private static BooleanProperty propertyFor(JewelerUpgradeKind kind) {
        return switch (kind) {
            case MAGNIFIER -> HAS_MAGNIFIER;
            case SCALE -> HAS_SCALE;
            case VISE -> HAS_VISE;
        };
    }

    private static Item itemFor(JewelerUpgradeKind kind) {
        return switch (kind) {
            case MAGNIFIER -> ModItems.JEWELER_MAGNIFIER_UPGRADE;
            case SCALE -> ModItems.JEWELER_SCALE_UPGRADE;
            case VISE -> ModItems.JEWELER_VISE_UPGRADE;
        };
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.jeweler_table").withStyle(ChatFormatting.GRAY));
    }
}
