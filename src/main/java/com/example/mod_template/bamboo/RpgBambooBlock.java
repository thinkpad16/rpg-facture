package com.example.mod_template.bamboo;

import com.example.mod_template.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Vertically stacking 3D segmented RPG Bamboo / Spirit Cane block.
 * Automatically snaps into {@code SINGLE / BASE / STEM / CROWN} sections as blocks are stacked,
 * forming one unified vertical stalk controlled by its bottom {@code BASE} block entity.
 */
public final class RpgBambooBlock extends BaseEntityBlock {

    public enum BambooSection implements StringRepresentable {
        SINGLE("single"),
        BASE("base"),
        STEM("stem"),
        CROWN("crown");

        private final String serialized;

        BambooSection(String serialized) {
            this.serialized = serialized;
        }

        @Override
        public String getSerializedName() {
            return serialized;
        }
    }

    public static final EnumProperty<BambooSection> SECTION = EnumProperty.create("section", BambooSection.class);
    public static final BooleanProperty DEPLETED = BooleanProperty.create("depleted");

    private static final VoxelShape STALK_SHAPE = Block.box(4.5, 0.0, 4.5, 11.5, 16.0, 11.5);
    private static final VoxelShape DEPLETED_SHAPE = Block.box(5.0, 0.0, 5.0, 11.0, 6.0, 11.0);

    private final RpgBambooTier tier;
    private final boolean regenerating;
    private final MapCodec<RpgBambooBlock> codec;

    public RpgBambooBlock(RpgBambooTier tier, boolean regenerating, Properties properties) {
        super(properties);
        this.tier = tier;
        this.regenerating = regenerating;
        this.codec = simpleCodec(props -> new RpgBambooBlock(tier, regenerating, props));
        registerDefaultState(stateDefinition.any()
            .setValue(SECTION, BambooSection.SINGLE)
            .setValue(DEPLETED, false));
    }

    public RpgBambooTier getTier() { return tier; }
    public boolean isRegenerating() { return regenerating; }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SECTION, DEPLETED);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(DEPLETED) ? DEPLETED_SHAPE : STALK_SHAPE;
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
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof RpgBambooBlockEntity be
            && be.wasDisruptedWhileActive()) {
            return List.of();
        }
        return super.getDrops(state, params);
    }

    public static boolean isValidGround(RpgBambooTier tier, BlockState below, LevelReader level, BlockPos belowPos) {
        if (below.is(BlockTags.DIRT) || below.is(BlockTags.SAND) || below.is(BlockTags.BASE_STONE_OVERWORLD)) {
            return true;
        }
        Block b = below.getBlock();
        if (b == Blocks.GRASS_BLOCK || b == Blocks.PODZOL || b == Blocks.MOSS_BLOCK
            || b == Blocks.MYCELIUM || b == Blocks.MUD || b == Blocks.CLAY || b == Blocks.GRAVEL
            || b == Blocks.MOSSY_COBBLESTONE) {
            return true;
        }
        return tier == RpgBambooTier.MOON && below.isFaceSturdy(level, belowPos, Direction.UP);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos belowPos = pos.below();
        BlockState below = level.getBlockState(belowPos);
        if (below.is(this)) {
            return !below.getValue(DEPLETED);
        }
        return isValidGround(tier, below, level, belowPos);
    }

    private BambooSection resolveSection(LevelReader level, BlockPos pos) {
        boolean hasBelow = level.getBlockState(pos.below()).is(this);
        boolean hasAbove = level.getBlockState(pos.above()).is(this);
        if (!hasBelow && !hasAbove) return BambooSection.SINGLE;
        if (!hasBelow) return BambooSection.BASE;
        if (!hasAbove) return BambooSection.CROWN;
        return BambooSection.STEM;
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        LevelReader level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (!canSurvive(defaultBlockState(), level, pos)) {
            return null;
        }
        return defaultBlockState().setValue(SECTION, resolveSection(level, pos));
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
        if (direction == Direction.UP || direction == Direction.DOWN) {
            return state.setValue(SECTION, resolveSection(level, pos));
        }
        return state;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!newState.is(this) && level instanceof ServerLevel serverLevel && !RpgBambooBlockEntity.isInternalHarvesting()) {
            RpgBambooBlockEntity.handleStalkDisruption(serverLevel, pos, tier, regenerating);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RpgBambooBlockEntity(pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return createTickerHelper(type, ModBlockEntities.RPG_BAMBOO, RpgBambooBlockEntity::clientTick);
        }
        return createTickerHelper(type, ModBlockEntities.RPG_BAMBOO, RpgBambooBlockEntity::serverTick);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.bamboo_tier_badge", tier.romanNumeral())
            .withStyle(ChatFormatting.GRAY));
        if (regenerating) {
            tooltip.add(Component.translatable("tooltip.mod_template.bamboo_regenerating_info", tier.regenCooldownTicks() / 20)
                .withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("tooltip.mod_template.bamboo_mechanic." + tier.id()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.bamboo_stack_hint").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.bamboo_hint").withStyle(ChatFormatting.GRAY));
    }
}
