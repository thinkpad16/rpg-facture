package com.example.mod_template.resin;

import com.example.mod_template.ore.OreFaceBasis;
import com.example.mod_template.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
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
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Wall/trunk-mounted 3D oozing RPG Tree Resin block.
 * Attaches to vertical sides of tree logs (or sturdy walls) and streams animated glossy 3D droplets
 * straight down the bark into a glistening pooling puddle on the ground below!
 */
public final class RpgResinBlock extends BaseEntityBlock implements LiquidBlockContainer {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty DEPLETED = BooleanProperty.create("depleted");

    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);

    static {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            SHAPES.put(dir, OreFaceBasis.slabShape(dir, 2.0, 2.5));
        }
    }

    private final RpgResinTier tier;
    private final boolean regenerating;
    private final MapCodec<RpgResinBlock> codec;

    public RpgResinBlock(RpgResinTier tier, boolean regenerating, Properties properties) {
        super(properties);
        this.tier = tier;
        this.regenerating = regenerating;
        this.codec = simpleCodec(props -> new RpgResinBlock(tier, regenerating, props));
        registerDefaultState(stateDefinition.any()
            .setValue(FACING, Direction.NORTH)
            .setValue(DEPLETED, false));
    }

    public RpgResinTier getTier() { return tier; }
    public boolean isRegenerating() { return regenerating; }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, DEPLETED);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.getOrDefault(state.getValue(FACING), SHAPES.get(Direction.NORTH));
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (regenerating) {
            return List.of();
        }
        Entity breaker = params.getOptionalParameter(LootContextParams.THIS_ENTITY);
        if (breaker == null) {
            return List.of();
        }
        return super.getDrops(state, params);
    }

    public static boolean canAttachTo(LevelReader level, BlockPos pos, Direction facing) {
        if (!facing.getAxis().isHorizontal()) {
            return false;
        }
        BlockPos supportPos = pos.relative(facing.getOpposite());
        return level.getBlockState(supportPos).isFaceSturdy(level, supportPos, facing);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return canAttachTo(level, pos, state.getValue(FACING));
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        LevelReader level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (!level.getFluidState(pos).isEmpty()) {
            return null;
        }
        Direction clicked = context.getClickedFace();
        if (clicked.getAxis().isHorizontal() && canAttachTo(level, pos, clicked)) {
            return defaultBlockState().setValue(FACING, clicked);
        }
        for (Direction dir : context.getNearestLookingDirections()) {
            if (dir.getAxis().isHorizontal()) {
                Direction face = dir.getOpposite();
                if (canAttachTo(level, pos, face)) {
                    return defaultBlockState().setValue(FACING, face);
                }
            }
        }
        return null;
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
        if (!canSurvive(state, level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return state;
    }

    @Override
    public boolean canPlaceLiquid(@Nullable Player player, BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        return true;
    }

    @Override
    public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluidState) {
        if (!level.isClientSide()) {
            level.setBlock(pos, fluidState.createLegacyBlock(), Block.UPDATE_ALL);
            if (fluidState.is(FluidTags.LAVA)) {
                level.playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.35f, 1.35f);
            } else {
                level.playSound(null, pos, SoundEvents.HONEY_BLOCK_BREAK, SoundSource.BLOCKS, 0.45f, 1.15f);
            }
        }
        return true;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RpgResinBlockEntity(pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return createTickerHelper(type, ModBlockEntities.RPG_RESIN, RpgResinBlockEntity::clientTick);
        }
        return createTickerHelper(type, ModBlockEntities.RPG_RESIN, RpgResinBlockEntity::serverTick);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.resin_tier_badge", tier.romanNumeral())
            .withStyle(ChatFormatting.GRAY));
        if (regenerating) {
            tooltip.add(Component.translatable("tooltip.mod_template.resin_regenerating_info", tier.regenCooldownTicks() / 20)
                .withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("tooltip.mod_template.resin_mechanic." + tier.id()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.resin_drip_hint").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.resin_hint").withStyle(ChatFormatting.GRAY));
    }
}
