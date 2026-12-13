package com.example.mod_template.lily;

import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.registry.ModBlockEntities;
import com.example.mod_template.registry.ModItems;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Floating 3D blooming RPG Water Lily (кувшинка) block that rests naturally on still water surfaces.
 * Walkable just like vanilla {@code minecraft:lily_pad} while framing crisp 3D flowers above the pad.
 */
public final class RpgLilyBlock extends BaseEntityBlock {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty VARIANT = IntegerProperty.create("variant", 0, 1);
    public static final BooleanProperty DEPLETED = BooleanProperty.create("depleted");

    private static final VoxelShape WALKABLE_COLLISION = Block.box(1.0, 0.0, 1.0, 15.0, 1.5, 15.0);
    private static final VoxelShape OUTLINE_LOW = Block.box(1.0, 0.0, 1.0, 15.0, 5.2, 15.0);
    private static final VoxelShape OUTLINE_LOTUS = Block.box(1.0, 0.0, 1.0, 15.0, 8.8, 15.0);
    private static final VoxelShape OUTLINE_DEPLETED = Block.box(1.0, 0.0, 1.0, 15.0, 3.2, 15.0);

    private final RpgLilyTier tier;
    private final boolean regenerating;
    private final MapCodec<RpgLilyBlock> codec;

    public RpgLilyBlock(RpgLilyTier tier, boolean regenerating, Properties properties) {
        super(properties);
        this.tier = tier;
        this.regenerating = regenerating;
        this.codec = simpleCodec(props -> new RpgLilyBlock(tier, regenerating, props));
        registerDefaultState(stateDefinition.any()
            .setValue(FACING, Direction.NORTH)
            .setValue(VARIANT, 0)
            .setValue(DEPLETED, false));
    }

    public RpgLilyTier getTier() { return tier; }
    public boolean isRegenerating() { return regenerating; }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, VARIANT, DEPLETED);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return WALKABLE_COLLISION;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (state.getValue(DEPLETED)) {
            return OUTLINE_DEPLETED;
        }
        return tier == RpgLilyTier.LOTUS ? OUTLINE_LOTUS : OUTLINE_LOW;
    }

    public static boolean canFloatOn(LevelReader level, BlockPos pos) {
        FluidState fluidHere = level.getFluidState(pos);
        if (!fluidHere.isEmpty()) {
            return false;
        }
        BlockPos belowPos = pos.below();
        FluidState fluidBelow = level.getFluidState(belowPos);
        BlockState stateBelow = level.getBlockState(belowPos);
        return (fluidBelow.getType() == Fluids.WATER && fluidBelow.isSource())
            || stateBelow.is(Blocks.ICE)
            || stateBelow.is(Blocks.FROSTED_ICE);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return canFloatOn(level, pos);
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        LevelReader level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (!canFloatOn(level, pos)) {
            return null;
        }
        Direction facing = Direction.from2DDataValue(Math.floorMod(pos.asLong(), 4));
        int variant = Math.floorMod(pos.getX() * 31 + pos.getZ() * 17, 2);
        return defaultBlockState()
            .setValue(FACING, facing)
            .setValue(VARIANT, variant)
            .setValue(DEPLETED, false);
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
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of();
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && level instanceof ServerLevel serverLevel
            && !player.isCreative() && !regenerating && !state.getValue(DEPLETED)) {
            ItemStack drop = new ItemStack(ModItems.lilyDropFor(tier), 1);
            HerbQuality.writeToStack(drop, HerbQuality.CRUSHED);
            serverLevel.addFreshEntity(new ItemEntity(
                serverLevel,
                pos.getX() + 0.5,
                pos.getY() + 0.35,
                pos.getZ() + 0.5,
                drop
            ));
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RpgLilyBlockEntity(pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(
            type,
            ModBlockEntities.RPG_LILY,
            level.isClientSide ? RpgLilyBlockEntity::clientTick : RpgLilyBlockEntity::serverTick
        );
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.lily_tier_badge", tier.romanNumeral())
            .withStyle(ChatFormatting.GRAY));
        if (regenerating) {
            int sec = Math.max(1, tier.regenCooldownTicks() / 20);
            tooltip.add(Component.translatable("tooltip.mod_template.lily_regenerating_info", sec)
                .withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("tooltip.mod_template.lily_water_hint").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.lily_mechanic." + tier.id()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.lily_hint").withStyle(ChatFormatting.GRAY));
    }
}
