package net.ledok.potions_ld.blocks;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Placeable 3D floor block for Alchemy Table upgrades (Mini Cauldron, Mortar & Pestle,
 * and Copper Burner Stand). Can be placed decoratively on any solid floor/tabletop or
 * slotted into an {@link AlchemyTableBlock} as a functional upgrade.
 */
public final class StationUpgradeBlock extends HorizontalDirectionalBlock {

    public enum Kind implements StringRepresentable {
        SPEED("speed"),
        EFFICIENCY("efficiency"),
        FORTUNE("fortune");

        public static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);
        private final String serializedName;

        Kind(String serializedName) {
            this.serializedName = serializedName;
        }

        @Override
        public String getSerializedName() {
            return serializedName;
        }
    }

    public static final MapCodec<StationUpgradeBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        Kind.CODEC.fieldOf("kind").forGetter(b -> b.kind),
        propertiesCodec()
    ).apply(instance, StationUpgradeBlock::new));

    private static final VoxelShape SPEED_NS = Block.box(3.0, 0.0, 4.0, 13.0, 8.0, 12.0);
    private static final VoxelShape SPEED_EW = Block.box(4.0, 0.0, 3.0, 12.0, 8.0, 13.0);
    private static final VoxelShape EFFICIENCY_SHAPE = Block.box(5.0, 0.0, 5.0, 11.0, 8.8, 11.0);

    private static final VoxelShape FORTUNE_NORTH = Block.box(4.5, 0.0, 5.0, 11.5, 15.0, 11.5);
    private static final VoxelShape FORTUNE_EAST = Block.box(4.5, 0.0, 4.5, 11.0, 15.0, 11.5);
    private static final VoxelShape FORTUNE_SOUTH = Block.box(4.5, 0.0, 4.5, 11.5, 15.0, 11.0);
    private static final VoxelShape FORTUNE_WEST = Block.box(5.0, 0.0, 4.5, 11.5, 15.0, 11.5);

    private final Kind kind;

    public StationUpgradeBlock(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public Kind getKind() {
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
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Direction facing = state.getValue(FACING);
        return switch (kind) {
            case SPEED -> (facing == Direction.EAST || facing == Direction.WEST) ? SPEED_EW : SPEED_NS;
            case EFFICIENCY -> EFFICIENCY_SHAPE;
            case FORTUNE -> switch (facing) {
                case EAST -> FORTUNE_EAST;
                case SOUTH -> FORTUNE_SOUTH;
                case WEST -> FORTUNE_WEST;
                default -> FORTUNE_NORTH;
            };
        };
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return Block.canSupportCenter(level, pos.below(), Direction.UP);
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
        if (direction == Direction.DOWN && !state.canSurvive(level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (kind == Kind.FORTUNE && random.nextInt(4) == 0) {
            // Subtle burner flame flicker rotated cleanly with FACING
            double[] flame = rotateLocal(7.625 / 16.0, 10.0 / 16.0, state.getValue(FACING));
            double fx = pos.getX() + flame[0];
            double fy = pos.getY() + (4.8 / 16.0);
            double fz = pos.getZ() + flame[1];
            level.addParticle(ParticleTypes.FLAME, fx, fy, fz, 0.0, 0.004, 0.0);
            if (random.nextInt(3) == 0) {
                level.addParticle(ParticleTypes.SMOKE, fx, fy + 0.05, fz, 0.0, 0.008, 0.0);
            }
        } else if (kind == Kind.SPEED && random.nextInt(12) == 0) {
            double x = pos.getX() + 0.38 + random.nextDouble() * 0.24;
            double y = pos.getY() + (6.8 / 16.0);
            double z = pos.getZ() + 0.38 + random.nextDouble() * 0.24;
            level.addParticle(ParticleTypes.BUBBLE_POP, x, y, z, 0.0, 0.01, 0.0);
        }
    }

    private static double[] rotateLocal(double lx, double lz, Direction facing) {
        return switch (facing) {
            case EAST -> new double[] { 1.0 - lz, lx };
            case SOUTH -> new double[] { 1.0 - lx, 1.0 - lz };
            case WEST -> new double[] { lz, 1.0 - lx };
            default -> new double[] { lx, lz };
        };
    }
}
