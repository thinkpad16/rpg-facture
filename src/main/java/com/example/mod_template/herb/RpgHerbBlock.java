package com.example.mod_template.herb;

import com.example.mod_template.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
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
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Volumetric 3D RPG herb block with 3 visual regrowth stages ({@code 0 = pruned root},
 * {@code 1 = sprout}, {@code 2 = full bloom}) and interactive 3D harvesting minigame.
 */
public final class RpgHerbBlock extends BaseEntityBlock {

    /** 0 = pruned base (cooldown), 1 = sprouting regrowth, 2 = mature full bloom (harvestable). */
    public static final IntegerProperty STAGE = IntegerProperty.create("stage", 0, 2);

    private static final VoxelShape SHAPE_BROWNCAP = Block.box(2.0, 0.0, 2.0, 14.5, 7.0, 14.5);
    private static final VoxelShape SHAPE_SCARLETCAP = Block.box(2.0, 0.0, 2.0, 14.0, 8.5, 14.0);
    private static final VoxelShape SHAPE_AMBERMOREL = Block.box(2.0, 0.0, 2.0, 14.5, 9.0, 14.5);
    private static final VoxelShape SHAPE_GLOOMSHROOM = Block.box(2.0, 0.0, 2.0, 14.0, 12.0, 14.0);
    private static final VoxelShape SHAPE_PRUNED = Block.box(4.0, 0.0, 4.0, 12.0, 4.0, 12.0);

    private final RpgHerbTier tier;
    private final boolean regenerating;
    private final MapCodec<RpgHerbBlock> codec;

    public RpgHerbBlock(RpgHerbTier tier, boolean regenerating, Properties properties) {
        super(properties);
        this.tier = tier;
        this.regenerating = regenerating;
        this.codec = simpleCodec(props -> new RpgHerbBlock(tier, regenerating, props));
        registerDefaultState(stateDefinition.any().setValue(STAGE, 2));
    }

    public RpgHerbTier getTier() {
        return tier;
    }

    public boolean isRegenerating() {
        return regenerating;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(STAGE);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (state.getValue(STAGE) == 0) {
            return SHAPE_PRUNED;
        }
        return switch (tier) {
            case BROWNCAP -> SHAPE_BROWNCAP;
            case SCARLETCAP -> SHAPE_SCARLETCAP;
            case AMBERMOREL -> SHAPE_AMBERMOREL;
            case GLOOMSHROOM -> SHAPE_GLOOMSHROOM;
        };
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return isValidGround(tier, level.getBlockState(below), level, below);
    }

    public static boolean isValidGround(RpgHerbTier tier, BlockState ground, LevelReader level, BlockPos groundPos) {
        if (!ground.isFaceSturdy(level, groundPos, Direction.UP)) {
            return false;
        }
        return switch (tier) {
            case BROWNCAP, SCARLETCAP -> ground.is(BlockTags.DIRT) || ground.is(Blocks.MYCELIUM)
                || ground.is(Blocks.MOSS_BLOCK) || ground.is(Blocks.MUD);
            case AMBERMOREL -> ground.is(BlockTags.DIRT) || ground.is(Blocks.MYCELIUM) || ground.is(Blocks.MOSS_BLOCK)
                || ground.is(Blocks.CLAY) || ground.is(BlockTags.BASE_STONE_OVERWORLD);
            case GLOOMSHROOM -> ground.is(BlockTags.BASE_STONE_OVERWORLD) || ground.is(Blocks.MYCELIUM)
                || ground.is(Blocks.MOSS_BLOCK) || ground.is(Blocks.MUD) || ground.is(Blocks.CALCITE)
                || ground.is(Blocks.SMOOTH_BASALT) || ground.is(Blocks.OBSIDIAN);
        };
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

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RpgHerbBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(
            type,
            ModBlockEntities.RPG_HERB,
            level.isClientSide ? RpgHerbBlockEntity::clientTick : RpgHerbBlockEntity::serverTick
        );
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.herb_tier_badge", tier.romanNumeral())
            .withStyle(ChatFormatting.GRAY));
        if (regenerating) {
            int secs = Math.max(1, Math.round(tier.regenCooldownTicks() / 20.0f));
            tooltip.add(Component.translatable("tooltip.mod_template.herb_regenerating_info", secs)
                .withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("tooltip.mod_template.herb_mechanic." + tier.id())
            .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.herb_hint")
            .withStyle(ChatFormatting.GRAY));
    }
}
