package net.ledok.potions_ld.vitality;

import com.mojang.serialization.MapCodec;
import net.ledok.potions_ld.blocks.entity.BlockEntityTypeRegistry;
import net.ledok.potions_ld.registry.ItemRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Volumetric 3D RPG Vitality Bush block with 3 visual stages ({@code 0 = pruned/sprout},
 * {@code 1 = leafy bud}, {@code 2 = mature fruiting bush}), diegetic 3D berry-harvesting minigame,
 * natural/bone-meal growth for seed-planted wild sprouts, and infinite timed visual regrowth
 * for creative regenerating variants.
 */
public final class RpgVitalityBushBlock extends BaseEntityBlock {

    /** 0 = pruned/sprout, 1 = leafy unripe bush, 2 = mature fruiting bush (harvestable). */
    public static final IntegerProperty STAGE = IntegerProperty.create("stage", 0, 2);

    private static final VoxelShape SHAPE_STAGE_0 = Block.box(3.5, 0.0, 3.5, 12.5, 7.0, 12.5);
    private static final VoxelShape SHAPE_STAGE_1 = Block.box(2.0, 0.0, 2.0, 14.0, 12.0, 14.0);
    private static final VoxelShape SHAPE_STAGE_2 = Block.box(1.5, 0.0, 1.5, 14.5, 14.5, 14.5);

    private final RpgVitalityTier tier;
    private final boolean regenerating;
    private final MapCodec<RpgVitalityBushBlock> codec;

    public RpgVitalityBushBlock(RpgVitalityTier tier, boolean regenerating, Properties properties) {
        super(properties);
        this.tier = tier;
        this.regenerating = regenerating;
        this.codec = simpleCodec(props -> new RpgVitalityBushBlock(tier, regenerating, props));
        registerDefaultState(stateDefinition.any().setValue(STAGE, 2));
    }

    public RpgVitalityTier getTier() {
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
        return switch (state.getValue(STAGE)) {
            case 0 -> SHAPE_STAGE_0;
            case 1 -> SHAPE_STAGE_1;
            default -> SHAPE_STAGE_2;
        };
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        Item item = regenerating ? ItemRegistry.regeneratingBushFor(tier) : ItemRegistry.bushFor(tier);
        return item != null ? new ItemStack(item) : super.getCloneItemStack(level, pos, state);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return !regenerating && state.getValue(STAGE) < 2;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (regenerating) {
            return;
        }
        int stage = state.getValue(STAGE);
        if (stage < 2 && level.getRawBrightness(pos.above(), 0) >= 8) {
            if (random.nextInt(tier.naturalGrowthRarity()) == 0) {
                BlockState next = state.setValue(STAGE, stage + 1);
                level.setBlock(pos, next, Block.UPDATE_ALL);
                level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(next));
            }
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(
        ItemStack stack,
        BlockState state,
        Level level,
        BlockPos pos,
        Player player,
        InteractionHand hand,
        BlockHitResult hitResult
    ) {
        // Allow bone meal on planted wild sprouts (stage 0 or 1) to accelerate growth to mature stage 2
        if (!regenerating && state.getValue(STAGE) < 2 && stack.is(Items.BONE_MEAL)) {
            if (level instanceof ServerLevel serverLevel) {
                int nextStage = Math.min(2, state.getValue(STAGE) + 1);
                BlockState nextState = state.setValue(STAGE, nextStage);
                serverLevel.setBlock(pos, nextState, Block.UPDATE_ALL);
                serverLevel.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, nextState));
                serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.45, pos.getZ() + 0.5, 6, 0.25, 0.22, 0.25, 0.02);
                serverLevel.playSound(null, pos, SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 0.85f, 1.0f);
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return isValidGround(tier, level.getBlockState(below), level, below);
    }

    public static boolean isValidGround(RpgVitalityTier tier, BlockState ground, LevelReader level, BlockPos groundPos) {
        if (!ground.isFaceSturdy(level, groundPos, Direction.UP)) {
            return false;
        }
        if (ground.is(BlockTags.DIRT) || ground.is(Blocks.MOSS_BLOCK)
            || ground.is(Blocks.MYCELIUM) || ground.is(Blocks.MUD) || ground.is(Blocks.FARMLAND)) {
            return true;
        }
        return switch (tier) {
            case TIER_1, TIER_2, TIER_3 -> false;
            case TIER_4 -> ground.is(Blocks.CLAY) || ground.is(BlockTags.BASE_STONE_OVERWORLD)
                || ground.is(Blocks.CALCITE) || ground.is(Blocks.TUFF);
            case TIER_5 -> ground.is(BlockTags.BASE_STONE_OVERWORLD) || ground.is(Blocks.SCULK)
                || ground.is(Blocks.AMETHYST_BLOCK) || ground.is(Blocks.CALCITE)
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
        return new RpgVitalityBushBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(
            type,
            BlockEntityTypeRegistry.RPG_VITALITY_BUSH,
            level.isClientSide ? RpgVitalityBushBlockEntity::clientTick : RpgVitalityBushBlockEntity::serverTick
        );
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.potions_ld.vitality_tier_badge", tier.romanNumeral())
            .withStyle(ChatFormatting.GRAY));
        if (regenerating) {
            int secs = Math.max(1, Math.round(tier.regenCooldownTicks() / 20.0f));
            tooltip.add(Component.translatable("tooltip.potions_ld.vitality_regenerating_info", secs)
                .withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("tooltip.potions_ld.vitality_mechanic." + tier.id())
            .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.potions_ld.vitality_hint")
            .withStyle(ChatFormatting.GRAY));
    }
}
