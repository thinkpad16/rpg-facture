package com.example.mod_template.jeweler;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Floor-placeable 3D Jeweler's Table upgrade (Brass Magnifier Lamp, Brass Balance Scale, or Brass Bench Vise).
 * Can also be mounted directly onto {@link JewelerTableBlock}.
 */
public final class JewelerUpgradeBlock extends HorizontalDirectionalBlock {

    public static final MapCodec<JewelerUpgradeBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        JewelerUpgradeKind.CODEC.fieldOf("kind").forGetter(b -> b.kind),
        propertiesCodec()
    ).apply(instance, JewelerUpgradeBlock::new));

    private static final VoxelShape MAGNIFIER_SHAPE = Block.box(4.6, 0.0, 3.8, 11.4, 8.7, 12.2);
    private static final VoxelShape SCALE_NS = Block.box(3.4, 0.0, 6.6, 12.6, 9.6, 9.4);
    private static final VoxelShape SCALE_EW = Block.box(6.6, 0.0, 3.4, 9.4, 9.6, 12.6);
    private static final VoxelShape VISE_SHAPE = Block.box(5.9, 0.0, 6.1, 10.1, 5.8, 9.9);

    private final JewelerUpgradeKind kind;

    public JewelerUpgradeBlock(JewelerUpgradeKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH));
    }

    public JewelerUpgradeKind getKind() {
        return kind;
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Direction facing = state.getValue(FACING);
        return switch (kind) {
            case MAGNIFIER -> MAGNIFIER_SHAPE;
            case SCALE -> (facing == Direction.EAST || facing == Direction.WEST) ? SCALE_EW : SCALE_NS;
            case VISE -> VISE_SHAPE;
        };
    }
}
