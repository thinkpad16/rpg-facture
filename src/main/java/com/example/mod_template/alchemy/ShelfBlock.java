package com.example.mod_template.alchemy;

import com.example.mod_template.alchemy.brew.StationEffects;
import com.example.mod_template.alchemy.ether.Ether;
import com.example.mod_template.alchemy.ether.EtherContent;
import com.mojang.serialization.MapCodec;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * The alchemist's shelf: twelve places for flasks, jars and bottles, each seen for what it is ({@link ShelfBlockEntity}).
 * The table lays recipes out from it as from a chest. Ethers on it give a little light.
 */
public final class ShelfBlock extends BaseEntityBlock {

    public static final MapCodec<ShelfBlock> CODEC = simpleCodec(ShelfBlock::new);
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Map.of(
        Direction.NORTH, Block.box(0, 0, 8, 16, 16, 16),
        Direction.SOUTH, Block.box(0, 0, 0, 16, 16, 8),
        Direction.WEST, Block.box(8, 0, 0, 16, 16, 16),
        Direction.EAST, Block.box(0, 0, 0, 8, 16, 16)));

    public ShelfBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH)
            .setValue(BlockStateProperties.LIT, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HorizontalDirectionalBlock.FACING, BlockStateProperties.LIT);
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
        return SHAPES.get(state.getValue(HorizontalDirectionalBlock.FACING));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ShelfBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty() || !(level.getBlockEntity(pos) instanceof ShelfBlockEntity shelf)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (ShelfBlockEntity.fits(level, stack)) {
            shelf.put(player, stack, shelf.nookAt(hit.getLocation()));
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide && hand == InteractionHand.MAIN_HAND && !(stack.getItem() instanceof BlockItem)) {
            player.displayClientMessage(Component.translatable("message.mod_template.shelf.not_fit").withStyle(ChatFormatting.GRAY), true);
        }
        return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION; // a full hand takes nothing off the shelf, and a block is built against it
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof ShelfBlockEntity shelf
            && (player.isShiftKeyDown() ? shelf.tidy(player) : shelf.take(player, shelf.nookAt(hit.getLocation())))) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    /** Now and then a mote comes off one of the ethers. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(BlockStateProperties.LIT) || !(level.getBlockEntity(pos) instanceof ShelfBlockEntity shelf)) {
            return;
        }
        int nook = random.nextInt(ShelfBlockEntity.NOOKS);
        Ether ether = EtherContent.etherOf(shelf.getItem(nook));
        if (ether != null) {
            Vec3 at = shelf.inFront(nook);
            level.addParticle(StationEffects.dust(random.nextBoolean() ? ether.color() : ether.core(), 0.3f), at.x, at.y, at.z, 0, 0.012, 0);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof ShelfBlockEntity shelf) {
            net.minecraft.world.Containers.dropContents(level, pos, shelf);
            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return net.minecraft.world.inventory.AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos));
    }
}
