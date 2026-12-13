package com.example.mod_template.reed;

import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.registry.ModBlockEntities;
import com.example.mod_template.registry.ModItems;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Natural 2-block-tall Mojang-authentic wetland cattail & reed block.
 * Roots along riverbanks or directly inside 1-block-deep shallow water ({@code WATERLOGGED} on {@code LOWER}).
 * Both halves always lock {@code y=0} and share the exact same {@code VARIANT} for seamless vertical stalk continuity.
 */
public final class RpgReedBlock extends BaseEntityBlock implements SimpleWaterloggedBlock {

    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final IntegerProperty VARIANT = IntegerProperty.create("variant", 0, 1);
    public static final BooleanProperty DEPLETED = BooleanProperty.create("depleted");

    private static final VoxelShape LOWER_SHAPE = Block.box(2.0, 0.0, 2.0, 14.0, 16.0, 14.0);
    private static final VoxelShape UPPER_SHAPE = Block.box(2.0, 0.0, 2.0, 14.0, 15.0, 14.0);
    private static final VoxelShape DEPLETED_SHAPE = Block.box(3.0, 0.0, 3.0, 13.0, 7.0, 13.0);

    private final RpgReedTier tier;
    private final boolean regenerating;
    private final MapCodec<RpgReedBlock> codec;

    public RpgReedBlock(RpgReedTier tier, boolean regenerating, Properties properties) {
        super(properties);
        this.tier = tier;
        this.regenerating = regenerating;
        this.codec = simpleCodec(props -> new RpgReedBlock(tier, regenerating, props));
        registerDefaultState(stateDefinition.any()
            .setValue(HALF, DoubleBlockHalf.LOWER)
            .setValue(WATERLOGGED, false)
            .setValue(VARIANT, 0)
            .setValue(DEPLETED, false));
    }

    public RpgReedTier getTier() { return tier; }
    public boolean isRegenerating() { return regenerating; }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HALF, WATERLOGGED, VARIANT, DEPLETED);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (state.getValue(DEPLETED)) {
            return DEPLETED_SHAPE;
        }
        return state.getValue(HALF) == DoubleBlockHalf.UPPER ? UPPER_SHAPE : LOWER_SHAPE;
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    public static boolean isValidSoil(BlockState below) {
        return below.is(BlockTags.DIRT)
            || below.is(BlockTags.SAND)
            || below.is(Blocks.CLAY)
            || below.is(Blocks.MUD)
            || below.is(Blocks.MUDDY_MANGROVE_ROOTS)
            || below.is(Blocks.GRAVEL)
            || below.is(Blocks.MOSS_BLOCK);
    }

    public static boolean isNearWater(LevelReader level, BlockPos lowerPos) {
        if (level.getFluidState(lowerPos).is(FluidTags.WATER)) {
            return true;
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                if (level.getFluidState(lowerPos.offset(dx, 0, dz)).is(FluidTags.WATER)
                    || level.getFluidState(lowerPos.offset(dx, -1, dz)).is(FluidTags.WATER)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Resolves either half of a 2-block cattail to its {@code LOWER} root BlockPos. */
    public static BlockPos basePos(BlockPos pos, BlockState state) {
        if (state.hasProperty(HALF) && state.getValue(HALF) == DoubleBlockHalf.UPPER) {
            return pos.below();
        }
        return pos;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (state.getValue(HALF) == DoubleBlockHalf.UPPER) {
            BlockState below = level.getBlockState(pos.below());
            return below.is(this) && below.getValue(HALF) == DoubleBlockHalf.LOWER;
        }
        return isValidSoil(level.getBlockState(pos.below()));
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (pos.getY() >= level.getMaxBuildHeight() - 1) {
            return null;
        }
        BlockState above = level.getBlockState(pos.above());
        if (!above.canBeReplaced(context) || !level.getFluidState(pos.above()).isEmpty()) {
            return null;
        }
        if (!isValidSoil(level.getBlockState(pos.below()))) {
            return null;
        }
        FluidState fluid = level.getFluidState(pos);
        boolean waterlogged = fluid.getType() == Fluids.WATER && fluid.isSource();
        int variant = Math.floorMod(pos.asLong(), 2);
        return defaultBlockState()
            .setValue(HALF, DoubleBlockHalf.LOWER)
            .setValue(WATERLOGGED, waterlogged)
            .setValue(VARIANT, variant)
            .setValue(DEPLETED, false);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        BlockPos above = pos.above();
        level.setBlock(
            above,
            defaultBlockState()
                .setValue(HALF, DoubleBlockHalf.UPPER)
                .setValue(WATERLOGGED, false)
                .setValue(VARIANT, state.getValue(VARIANT))
                .setValue(DEPLETED, state.getValue(DEPLETED)),
            Block.UPDATE_ALL
        );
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
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        DoubleBlockHalf half = state.getValue(HALF);
        if (direction.getAxis() == Direction.Axis.Y
            && half == DoubleBlockHalf.LOWER == (direction == Direction.UP)) {
            if (!neighborState.is(this) || neighborState.getValue(HALF) == half) {
                return state.getValue(WATERLOGGED) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
            }
            return state
                .setValue(VARIANT, neighborState.getValue(VARIANT))
                .setValue(DEPLETED, neighborState.getValue(DEPLETED));
        }
        if (half == DoubleBlockHalf.LOWER && direction == Direction.DOWN && !state.canSurvive(level, pos)) {
            return state.getValue(WATERLOGGED) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of();
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos rootPos = basePos(pos, state);
        BlockPos topPos = rootPos.above();
        BlockState rootState = level.getBlockState(rootPos);
        boolean rootWater = rootState.is(this) && rootState.getValue(WATERLOGGED);

        if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
            if (!player.isCreative() && !regenerating && !state.getValue(DEPLETED)) {
                ItemStack drop = new ItemStack(ModItems.reedDropFor(tier), 1);
                HerbQuality.writeToStack(drop, HerbQuality.CRUSHED);
                ItemEntity entity = new ItemEntity(
                    serverLevel,
                    rootPos.getX() + 0.5,
                    rootPos.getY() + 1.0,
                    rootPos.getZ() + 0.5,
                    drop
                );
                serverLevel.addFreshEntity(entity);
            }
        }

        // Cleanly remove the paired half on both server & client so no ghost hitbox blocks particles,
        // and emit break particles from both halves simultaneously.
        if (state.getValue(HALF) == DoubleBlockHalf.UPPER) {
            if (rootState.is(this)) {
                level.setBlock(
                    rootPos,
                    rootWater ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS
                );
                if (!level.isClientSide) {
                    level.levelEvent(player, 2001, rootPos, Block.getId(rootState));
                } else {
                    level.addDestroyBlockEffect(rootPos, rootState);
                }
            }
        } else {
            BlockState topState = level.getBlockState(topPos);
            if (topState.is(this)) {
                level.setBlock(
                    topPos,
                    Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS
                );
                if (!level.isClientSide) {
                    level.levelEvent(player, 2001, topPos, Block.getId(topState));
                } else {
                    level.addDestroyBlockEffect(topPos, topState);
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        // Host a single BlockEntity strictly on the LOWER half for lightweight rendering & minigame state
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new RpgReedBlockEntity(pos, state) : null;
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (state.getValue(HALF) != DoubleBlockHalf.LOWER) {
            return null;
        }
        return createTickerHelper(
            type,
            ModBlockEntities.RPG_REED,
            level.isClientSide ? RpgReedBlockEntity::clientTick : RpgReedBlockEntity::serverTick
        );
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.reed_tier_badge", tier.romanNumeral())
            .withStyle(ChatFormatting.GRAY));
        if (regenerating) {
            int sec = Math.max(1, tier.regenCooldownTicks() / 20);
            tooltip.add(Component.translatable("tooltip.mod_template.reed_regenerating_info", sec)
                .withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("tooltip.mod_template.reed_water_hint").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.reed_mechanic." + tier.id()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.reed_hint").withStyle(ChatFormatting.GRAY));
    }
}
