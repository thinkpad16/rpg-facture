package com.example.mod_template.royal;

import com.mojang.serialization.MapCodec;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A turned block of the masters: the royal table, the order board, the research stand and the golden scarecrow. It keeps
 * nothing itself (orders and discoveries lie with the world); a right click opens its window.
 */
public final class MasterBlock extends HorizontalDirectionalBlock {

    private final VoxelShape alongX;
    private final VoxelShape alongZ;
    @Nullable
    private final BiConsumer<ServerPlayer, BlockPos> open;

    /** {@code shape} is the block facing north or south, {@code turned} facing east or west. */
    public MasterBlock(Properties properties, VoxelShape shape, VoxelShape turned, @Nullable BiConsumer<ServerPlayer, BlockPos> open) {
        super(properties);
        this.alongX = shape;
        this.alongZ = turned;
        this.open = open;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(p -> new MasterBlock(p, alongX, alongZ, open));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? alongX : alongZ;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (open == null) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer sp) {
            open.accept(sp, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.Item.TooltipContext context,
                                java.util.List<net.minecraft.network.chat.Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        if (this == RoyalContent.GOLDEN_SCARECROW) {
            tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.mod_template.golden_scarecrow")
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
}
