package com.example.mod_template.forge;

import com.example.mod_template.compat.Claims;
import com.example.mod_template.registry.ModBlocks;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Placeable 3D floor ingot stack ({@code mod_template:ingot_pile}). Players place any cast ingot (vanilla, miner, or
 * modded) onto any flat solid surface via {@code Shift + Right-Click} (or directly from {@link ForgeTongsItem}), stack
 * up to {@value IngotPileBlockEntity#MAX_INGOTS} ingots in cross-stacked 3×2 layers matching the forge anvil's ingot
 * scale, and pick them back up cleanly via Right-Click (or safely with tongs when red-hot).
 */
public final class IngotPileBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public static final MapCodec<IngotPileBlock> CODEC = simpleCodec(IngotPileBlock::new);
    public static final IntegerProperty LAYERS = IntegerProperty.create("layers", 1, IngotPileBlockEntity.MAX_LAYERS);

    private static final VoxelShape[] SHAPES = {
        Block.box(3.0, 0.0, 3.0, 13.0, 1.8, 13.0),
        Block.box(3.0, 0.0, 3.0, 13.0, 3.2, 13.0),
        Block.box(3.0, 0.0, 3.0, 13.0, 4.6, 13.0),
        Block.box(3.0, 0.0, 3.0, 13.0, 6.0, 13.0)
    };

    public IngotPileBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
            .setValue(FACING, Direction.NORTH)
            .setValue(LAYERS, 1));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LAYERS);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[Math.max(0, Math.min(SHAPES.length - 1, state.getValue(LAYERS) - 1))];
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction == Direction.DOWN && !canSurvive(state, level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof IngotPileBlockEntity pile) {
            pile.dropAll(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        if (level.getBlockEntity(pos) instanceof IngotPileBlockEntity pile && !pile.isEmpty()) {
            ItemStack copy = pile.peekTop().copyWithCount(1);
            ForgeMetalLogic.clearStackTemperature(copy);
            return copy;
        }
        return ItemStack.EMPTY;
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new IngotPileBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof IngotPileBlockEntity pile)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        long now = level.getGameTime();
        if (ForgeTongsItem.tongsBehindHammer(stack, hand, player)) {
            return useItemOn(player.getOffhandItem(), state, level, pos, player, InteractionHand.OFF_HAND, hit);
        }

        // 1. Forge Tongs: place a held ingot safely onto the pile, or lift the hottest/top ingot without burns!
        if (stack.getItem() instanceof ForgeTongsItem) {
            if (ForgeTongsItem.hasHeldMetal(stack)) {
                ItemStack held = ForgeTongsItem.getHeldMetal(stack, level.registryAccess());
                if (pile.isFull()) {
                    return tellFull(level, player);
                }
                if (!ForgeMetalLogic.isPlaceableIngot(held)) {
                    // the hands are on the tongs: a bar must not be lifted bare-handed instead
                    if (!level.isClientSide) {
                        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mod_template.pile.ingots_only")
                            .withStyle(net.minecraft.ChatFormatting.YELLOW), true);
                    }
                    return ItemInteractionResult.sidedSuccess(level.isClientSide);
                }
                if (!level.isClientSide) {
                    float temp = ForgeTongsItem.getHeldTemperature(stack, now);
                    if (pile.addIngot(held, temp, now)) {
                        ForgeTongsItem.clearHeldMetal(stack);
                        playPlaceSound(level, pos, pile.count());
                    }
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (!pile.isEmpty()) {
                if (!level.isClientSide) {
                    ItemStack top = pile.takeHottest(now);
                    if (!top.isEmpty()) {
                        float temp = ForgeMetalLogic.readStackTemperature(top, now);
                        ForgeMetalLogic.clearStackTemperature(top);
                        if (ForgeTongsItem.clampMetal(stack, top, temp, now, level.registryAccess())) {
                            level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.5f, 1.45f);
                        } else {
                            ForgeMetalLogic.writeStackTemperature(top, temp, now);
                            if (!player.getInventory().add(top)) {
                                player.drop(top, false);
                            }
                        }
                        if (pile.isEmpty()) {
                            level.removeBlock(pos, false);
                        }
                    }
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        // 2. Any placeable ingot in hand: add 1 bar (or up to 1 full layer = 6 bars when sneaking)
        if (ForgeMetalLogic.isPlaceableIngot(stack)) {
            if (pile.isFull()) {
                return tellFull(level, player);
            }
            if (!level.isClientSide) {
                int want = player.isShiftKeyDown() ? Math.min(IngotPileBlockEntity.PER_LAYER, stack.getCount()) : 1;
                float temp = ForgeMetalLogic.readStackTemperature(stack, now);
                int added = 0;
                for (int i = 0; i < want && !pile.isFull(); i++) {
                    if (pile.addIngot(stack, temp, now)) {
                        added++;
                    }
                }
                if (added > 0) {
                    if (!player.getAbilities().instabuild) {
                        stack.shrink(added);
                    }
                    playPlaceSound(level, pos, pile.count());
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    private static ItemInteractionResult tellFull(Level level, Player player) {
        if (!level.isClientSide) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mod_template.pile.full")
                .withStyle(net.minecraft.ChatFormatting.YELLOW), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof IngotPileBlockEntity pile) || pile.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            long now = level.getGameTime();
            boolean creative = player.getAbilities().instabuild;
            ItemStack taken = creative ? pile.takeTop(now) : pile.takeLastCold(now);
            if (taken.isEmpty()) {
                taken = pile.takeTop(now);
            }
            if (!taken.isEmpty()) {
                float temp = ForgeMetalLogic.readStackTemperature(taken, now);
                boolean hot = temp >= ForgeMetalLogic.BURN_HAZARD_TEMP_C;
                if (hot && !creative) {
                    ForgeMetalLogic.burnBareHand(player, level, pos, temp);
                } else {
                    level.playSound(null, pos, SoundEvents.ANVIL_STEP, SoundSource.BLOCKS, 0.45f, 1.35f);
                }
                if (!player.getInventory().add(taken)) {
                    player.drop(taken, false);
                }
                if (pile.isEmpty()) {
                    level.removeBlock(pos, false);
                }
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof IngotPileBlockEntity pile) || pile.isEmpty()) {
            return;
        }
        float temp = pile.hottestTemp(level.getGameTime());
        if (temp < 460.0f) {
            return;
        }
        double px = pos.getX() + 0.30 + random.nextDouble() * 0.40;
        double py = pos.getY() + 0.08 + state.getValue(LAYERS) * 0.075;
        double pz = pos.getZ() + 0.30 + random.nextDouble() * 0.40;
        if (random.nextFloat() < 0.45f) {
            level.addParticle(ParticleTypes.SMOKE, px, py, pz, 0.0, 0.014, 0.0);
        }
        if (temp >= 820.0f && random.nextFloat() < 0.22f) {
            level.addParticle(ParticleTypes.SMALL_FLAME, px, py + 0.02, pz, 0.0, 0.010, 0.0);
        }
    }

    /**
     * Handles {@code Shift + Right-Click} on the top face of any solid block to start a new 3D floor ingot pile
     * (from either a bare ingot in hand or a placeable ingot clamped in {@link ForgeTongsItem}).
     */
    public static InteractionResult tryPlaceOnFloor(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!player.isShiftKeyDown() || hit.getDirection() != Direction.UP || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        BlockPos clickedPos = hit.getBlockPos();
        BlockState clickedState = level.getBlockState(clickedPos);
        if (clickedState.is(ModBlocks.FORGE_ANVIL) || clickedState.is(ModBlocks.FORGE_HEARTH)
            || clickedState.is(ModBlocks.QUENCH_BARREL) || clickedState.is(ModBlocks.INGOT_PILE)
            || clickedState.is(ModBlocks.FORGE_TOOL_RACK) || clickedState.is(Blocks.GRINDSTONE)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        boolean fromTongs = held.getItem() instanceof ForgeTongsItem && ForgeTongsItem.hasHeldMetal(held);
        ItemStack ingot;
        if (fromTongs) {
            ingot = ForgeTongsItem.getHeldMetal(held, level.registryAccess());
            if (!ForgeMetalLogic.isPlaceableIngot(ingot)) {
                return InteractionResult.PASS;
            }
        } else if (ForgeMetalLogic.isPlaceableIngot(held)) {
            ingot = held;
        } else {
            return InteractionResult.PASS;
        }

        BlockPos placePos = clickedPos.above();
        if (!clickedState.isFaceSturdy(level, clickedPos, Direction.UP)
            || !level.getBlockState(placePos).canBeReplaced()
            || !Claims.mayChange(player, placePos)) {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide) {
            long now = level.getGameTime();
            float temp = fromTongs
                ? ForgeTongsItem.getHeldTemperature(held, now)
                : ForgeMetalLogic.readStackTemperature(held, now);
            BlockState pileState = ModBlocks.INGOT_PILE.defaultBlockState()
                .setValue(FACING, player.getDirection().getOpposite())
                .setValue(LAYERS, 1);
            if (!level.setBlock(placePos, pileState, Block.UPDATE_ALL)) {
                return InteractionResult.PASS;
            }
            if (level.getBlockEntity(placePos) instanceof IngotPileBlockEntity pile) {
                pile.addIngot(ingot, temp, now);
                if (fromTongs) {
                    ForgeTongsItem.clearHeldMetal(held);
                } else if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                }
                playPlaceSound(level, placePos, 1);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void playPlaceSound(Level level, BlockPos pos, int count) {
        float pitch = 1.05f + Math.min(0.45f, count * 0.018f);
        level.playSound(null, pos, SoundEvents.ANVIL_STEP, SoundSource.BLOCKS, 0.55f, pitch);
    }
}
