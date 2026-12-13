package com.example.mod_template.forge;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Tall 2-Block Standing Wrought-Iron Blacksmith's Tool Rack ({@code mod_template:forge_tool_rack}, 1.75 blocks high):
 * holds the massive {@link ForgeHammerItem} on the left iron cradle hooks and {@link ForgeTongsItem} on the
 * right iron cradle hooks right at blacksmith shoulder height beside the forge anvil.
 */
public final class ForgeToolRackBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public static final MapCodec<ForgeToolRackBlock> CODEC = simpleCodec(ForgeToolRackBlock::new);
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    private static final Map<Direction, VoxelShape> LOWER_SHAPES = new EnumMap<>(Direction.class);
    private static final Map<Direction, VoxelShape> UPPER_SHAPES = new EnumMap<>(Direction.class);

    static {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            LOWER_SHAPES.put(dir, Shapes.or(
                rotBox(dir, 0.8, 0.0, 2.5, 2.8, 6.8, 13.5),
                rotBox(dir, 13.2, 0.0, 2.5, 15.2, 6.8, 13.5),
                rotBox(dir, 1.0, 6.2, 7.1, 2.8, 16.0, 8.9),
                rotBox(dir, 13.2, 6.2, 7.1, 15.0, 16.0, 8.9),
                rotBox(dir, 2.8, 6.2, 7.2, 13.2, 7.8, 8.8)
            ));
            UPPER_SHAPES.put(dir, Shapes.or(
                rotBox(dir, 1.0, 0.0, 7.1, 2.8, 11.6, 8.9),
                rotBox(dir, 13.2, 0.0, 7.1, 15.0, 11.6, 8.9),
                rotBox(dir, 2.8, 9.4, 7.1, 13.2, 11.6, 12.2)
            ));
        }
    }

    public ForgeToolRackBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
            .setValue(FACING, Direction.SOUTH)
            .setValue(HALF, DoubleBlockHalf.LOWER));
    }

    private static VoxelShape rotBox(Direction facing, double x0, double y0, double z0, double x1, double y1, double z1) {
        return switch (facing) {
            case WEST  -> Block.box(16.0 - z1, y0, x0, 16.0 - z0, y1, x1);
            case NORTH -> Block.box(16.0 - x1, y0, 16.0 - z1, 16.0 - x0, y1, 16.0 - z0);
            case EAST  -> Block.box(z0, y0, 16.0 - x1, z1, y1, 16.0 - x0);
            default    -> Block.box(x0, y0, z0, x1, y1, z1);
        };
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF);
    }

    public static BlockPos lowerPos(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockPos upper = pos.above();
        if (!level.getWorldBorder().isWithinBounds(upper)
            || !level.getBlockState(upper).canBeReplaced(context)) {
            return null;
        }
        return defaultBlockState()
            .setValue(FACING, context.getHorizontalDirection().getOpposite())
            .setValue(HALF, DoubleBlockHalf.LOWER);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && state.getValue(HALF) == DoubleBlockHalf.LOWER) {
            level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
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
        DoubleBlockHalf half = state.getValue(HALF);
        Direction expectedDir = half == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN;
        if (direction == expectedDir) {
            if (!neighborState.is(this)
                || neighborState.getValue(HALF) == half
                || neighborState.getValue(FACING) != state.getValue(FACING)) {
                return Blocks.AIR.defaultBlockState();
            }
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        DoubleBlockHalf half = state.getValue(HALF);
        BlockPos otherPos = half == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
        BlockState otherState = level.getBlockState(otherPos);
        if (otherState.is(this) && otherState.getValue(HALF) != half) {
            if (!level.isClientSide) {
                if (half == DoubleBlockHalf.UPPER && !player.isCreative() && player.hasCorrectToolForDrops(otherState)) {
                    Block.dropResources(otherState, level, otherPos, level.getBlockEntity(otherPos), player, player.getMainHandItem());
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
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide && !state.is(newState.getBlock()) && state.getValue(HALF) == DoubleBlockHalf.LOWER) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof ForgeToolRackBlockEntity rack) {
                rack.dropContents(level, pos);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Nullable
    private ForgeToolRackBlockEntity findController(Level level, BlockPos pos, BlockState state) {
        return level.getBlockEntity(lowerPos(pos, state)) instanceof ForgeToolRackBlockEntity rack ? rack : null;
    }

    /** Returns true if the player clicked the left (hammer) half of the rack relative to its facing. */
    private static boolean clickedLeftHalf(BlockPos pos, Direction facing, BlockHitResult hit) {
        Vec3 loc = hit.getLocation();
        double dx = loc.x - pos.getX();
        double dz = loc.z - pos.getZ();
        double localX = switch (facing) {
            case WEST  -> dz;
            case NORTH -> 1.0 - dx;
            case EAST  -> 1.0 - dz;
            default    -> dx;
        };
        return localX < 0.5;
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
        ForgeToolRackBlockEntity rack = findController(level, pos, state);
        if (rack == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        if (stack.getItem() instanceof ForgeHammerItem) {
            if (!rack.hasHammer()) {
                if (!level.isClientSide) {
                    if (rack.placeHammer(stack)) {
                        if (!player.isCreative()) {
                            stack.shrink(1);
                        }
                        level.playSound(null, pos, SoundEvents.ANVIL_STEP, SoundSource.BLOCKS, 0.55f, 1.2f);
                    }
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            return ItemInteractionResult.CONSUME;
        }

        if (stack.getItem() instanceof ForgeTongsItem) {
            if (!rack.hasTongs()) {
                if (!level.isClientSide) {
                    if (rack.placeTongs(stack)) {
                        if (!player.isCreative()) {
                            stack.shrink(1);
                        }
                        level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.55f, 1.35f);
                    }
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            return ItemInteractionResult.CONSUME;
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        ForgeToolRackBlockEntity rack = findController(level, pos, state);
        if (rack == null || (!rack.hasHammer() && !rack.hasTongs())) {
            return InteractionResult.PASS;
        }

        boolean left = clickedLeftHalf(pos, state.getValue(FACING), hit);
        if (!level.isClientSide) {
            ItemStack taken = ItemStack.EMPTY;
            if (left && rack.hasHammer()) {
                taken = rack.takeHammer();
            } else if (!left && rack.hasTongs()) {
                taken = rack.takeTongs();
            } else if (rack.hasHammer()) {
                taken = rack.takeHammer();
            } else if (rack.hasTongs()) {
                taken = rack.takeTongs();
            }
            if (!taken.isEmpty()) {
                level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.5f, 1.35f);
                if (!player.getInventory().add(taken)) {
                    player.drop(taken, false);
                }
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Direction facing = state.getValue(FACING);
        return state.getValue(HALF) == DoubleBlockHalf.UPPER
            ? UPPER_SHAPES.getOrDefault(facing, Shapes.block())
            : LOWER_SHAPES.getOrDefault(facing, Shapes.block());
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new ForgeToolRackBlockEntity(pos, state) : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.forge_tool_rack").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.forge_tool_rack_use").withStyle(ChatFormatting.GRAY));
    }
}
