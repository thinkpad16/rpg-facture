package com.example.mod_template.alchemy;

import com.example.mod_template.alchemy.brew.BrewParts;
import com.mojang.serialization.MapCodec;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** The alchemist's three blocks: the mortar, the alembic and the transmutation circle. */
public final class AlchemyStationBlock extends BaseEntityBlock {

    public enum Kind {
        MORTAR(Block.box(4, 0, 4, 12, 6, 12)),
        /** The flask under its beak stands out on one side. */
        ALEMBIC(Shapes.or(Block.box(2, 0, 2, 14, 3, 14), Block.box(4, 3, 4, 12, 14, 12)), Block.box(12.2, 0, 5.8, 16, 8.6, 10.2)),
        CIRCLE(Block.box(0, 0, 0, 16, 1, 16));

        private final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);

        Kind(VoxelShape shape) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                shapes.put(d, shape);
            }
        }

        /** With a part that is not the same from every side, as it stands facing north. */
        Kind(VoxelShape shape, VoxelShape side) {
            AABB b = side.bounds();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                AABB turned = new AABB(BrewParts.toWorld(b.minX * 16, b.minY * 16, b.minZ * 16, BlockPos.ZERO, d),
                    BrewParts.toWorld(b.maxX * 16, b.maxY * 16, b.maxZ * 16, BlockPos.ZERO, d));
                shapes.put(d, Shapes.or(shape, Shapes.create(turned)));
            }
        }
    }

    public static final MapCodec<AlchemyStationBlock> CODEC = simpleCodec(p -> new AlchemyStationBlock(Kind.MORTAR, p));

    private final Kind kind;

    public AlchemyStationBlock(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
    }

    public Kind kind() {
        return kind;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HorizontalDirectionalBlock.FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return kind.shapes.get(state.getValue(HorizontalDirectionalBlock.FACING));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return switch (kind) {
            case MORTAR -> new MortarBlockEntity(pos, state);
            case ALEMBIC -> new AlembicBlockEntity(pos, state);
            case CIRCLE -> new CircleBlockEntity(pos, state);
        };
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? (l, p, s, be) -> {
            if (be instanceof StationBlockEntity station) {
                station.clientTick();
            }
        } : (l, p, s, be) -> {
            if (be instanceof StationBlockEntity station) {
                station.serverTick();
            }
        };
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof StationBlockEntity station && station.use(player, hand, stack, hit.getLocation())) {
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof StationBlockEntity station
            && station.use(player, InteractionHand.MAIN_HAND, ItemStack.EMPTY, hit.getLocation())) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof StationBlockEntity station) {
            station.dropAll();
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
