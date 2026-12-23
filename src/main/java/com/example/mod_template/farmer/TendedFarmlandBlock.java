package com.example.mod_template.farmer;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Farmland a farmer has dressed with humus. It keeps its moisture like ordinary farmland, but it never turns back
 * into dirt when it dries out and cannot be trampled. Its {@link #FERTILITY} speeds up the crops above it and
 * decides how good a farmer's harvest turns out; every harvest takes a little of it.
 *
 * <p>Crops accept it as farmland through {@code CropBlockMixin} / {@code StemBlockMixin}.
 */
public class TendedFarmlandBlock extends FarmBlock {

    public static final int MAX_FERTILITY = 3;
    /** 0 exhausted · 1 good · 2 rich · 3 bountiful. */
    public static final IntegerProperty FERTILITY = IntegerProperty.create("fertility", 0, MAX_FERTILITY);
    public static final MapCodec<TendedFarmlandBlock> TENDED_CODEC = simpleCodec(TendedFarmlandBlock::new);

    /** Growth speed multiplier per fertility level. */
    private static final float[] GROWTH = {0.9f, 1.1f, 1.25f, 1.4f};

    public TendedFarmlandBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(MOISTURE, 0).setValue(FERTILITY, 1));
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public MapCodec<FarmBlock> codec() {
        return (MapCodec) TENDED_CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FERTILITY);
    }

    public static float growthMultiplier(BlockState soil) {
        return GROWTH[soil.getValue(FERTILITY)];
    }

    public static Component fertilityName(int fertility) {
        return Component.translatable("fertility.mod_template." + fertility);
    }

    /** Dries and soaks like farmland, but stays tended soil even when bone dry. */
    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int moisture = state.getValue(MOISTURE);
        if (isWaterNearby(level, pos) || level.isRainingAt(pos.above())) {
            if (moisture < MAX_MOISTURE) {
                level.setBlock(pos, state.setValue(MOISTURE, MAX_MOISTURE), Block.UPDATE_CLIENTS);
            }
        } else if (moisture > 0) {
            level.setBlock(pos, state.setValue(MOISTURE, moisture - 1), Block.UPDATE_CLIENTS);
        }
    }

    private static boolean isWaterNearby(LevelReader level, BlockPos pos) {
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-4, 0, -4), pos.offset(4, 1, 4))) {
            if (level.getFluidState(p).is(FluidTags.WATER)) {
                return true;
            }
        }
        return false;
    }

    /** Cared-for soil is not trampled: a fall only hurts the one who fell. */
    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        entity.causeFallDamage(fallDistance, 1.0f, entity.damageSources().fall());
    }

    /** Never intercept items: plain right-click with seeds, humus, or tools passes straight to the item. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        return stack.isEmpty()
            ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
            : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    /** Jade and the HUD already show soil fertility; bare-handed Shift+RMB prints it without ever blocking planting. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty() || !player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            player.displayClientMessage(Component.translatable("message.mod_template.tended_farmland.look",
                fertilityName(state.getValue(FERTILITY))), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
