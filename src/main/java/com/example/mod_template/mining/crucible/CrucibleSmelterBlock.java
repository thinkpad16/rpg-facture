package com.example.mod_template.mining.crucible;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.mining.Mining;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.registry.ModBlockEntities;
import com.example.mod_template.unlock.Unlocks;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Miner's 3D In-World Crucible Smelter ({@code mod_template:crucible_smelter} — «Плавильня Шахтаря»):
 * stone-and-wrought-iron foundry hearth with a recessed cast-iron crucible bowl, coal grate, and ingot pour spout.
 * Zero GUI windows: fuel with Coal/Blaze, batch-load 1–8 same-star raw ores, watch the glowing molten pool rise,
 * and RMB to skim slag &amp; pour clean {@code ★–★★★★} ingots!
 */
public final class CrucibleSmelterBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public static final MapCodec<CrucibleSmelterBlock> CODEC = simpleCodec(CrucibleSmelterBlock::new);
    public static final BooleanProperty LIT = BooleanProperty.create("lit");
    public static final BooleanProperty MOLTEN = BooleanProperty.create("molten");

    private static final VoxelShape SHAPE = Shapes.or(
        Block.box(0.0, 0.0, 0.0, 16.0, 10.0, 16.0),
        Block.box(1.5, 10.0, 1.5, 14.5, 15.0, 14.5)
    );

    public CrucibleSmelterBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
            .setValue(FACING, Direction.SOUTH)
            .setValue(LIT, false)
            .setValue(MOLTEN, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT, MOLTEN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
            .setValue(FACING, context.getHorizontalDirection().getOpposite())
            .setValue(LIT, false)
            .setValue(MOLTEN, false);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof CrucibleSmelterBlockEntity be) {
            be.dropContents(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof CrucibleSmelterBlockEntity be)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!ForgeMetalLogic.isWithinReach(player, hit, 0.45)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.mod_template.forge.too_far")
                    .withStyle(ChatFormatting.YELLOW), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        if (player instanceof ServerPlayer sp && !canOperate(sp)) {
            return ItemInteractionResult.SUCCESS;
        }
        // 1. Add Fuel (Coal, Charcoal, Blaze Rod, Coal Block, Lava Bucket)
        int fuel = CrucibleRecipes.fuelTicks(stack);
        if (fuel > 0) {
            if (!level.isClientSide) {
                if (be.addFuel(fuel)) {
                    if (stack.is(Items.LAVA_BUCKET)) {
                        player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(Items.BUCKET)));
                    } else if (!player.getAbilities().instabuild) {
                        stack.shrink(1);
                    }
                    level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.65f, 1.15f);
                    if (level instanceof ServerLevel sl) {
                        sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.38, pos.getZ() + 0.5, 6, 0.18, 0.06, 0.18, 0.02);
                    }
                } else {
                    player.displayClientMessage(Component.translatable("message.mod_template.crucible.fuel_full")
                        .withStyle(ChatFormatting.GRAY), true);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        // 2. Load Raw Ore Batch (1 or Shift+RMB up to 8 identical-star ores)
        com.example.mod_template.station.StationRecipe entry = CrucibleRecipes.forRaw(stack);
        if (entry != null) {
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                if (com.example.mod_template.unlock.Unlocks.effectiveLevel(sp, Profession.MINER) < entry.numbers().level()) {
                    com.example.mod_template.profession.Refuse.level(sp, "message.mod_template.crucible.locked", Profession.MINER,
                        entry.numbers().level());
                    level.playSound(null, pos, SoundEvents.ANVIL_STEP, SoundSource.BLOCKS, 0.5f, 0.65f);
                    return ItemInteractionResult.SUCCESS;
                }
                if (be.isMolten()) {
                    sp.displayClientMessage(Component.translatable("message.mod_template.crucible.pour_first")
                        .withStyle(ChatFormatting.GOLD), true);
                    return ItemInteractionResult.SUCCESS;
                }
                int maxAdd = sp.isShiftKeyDown() ? CrucibleSmelterBlockEntity.MAX_BATCH : 1;
                int added = be.addOre(stack, maxAdd, Mining.smeltSpeedMultiplier(sp));
                if (added > 0) {
                    if (!sp.getAbilities().instabuild) {
                        stack.shrink(added);
                    }
                    level.playSound(null, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.7f, 1.25f);
                    if (be.fuelTicks() <= 0) {
                        sp.displayClientMessage(Component.translatable("message.mod_template.crucible.need_fuel")
                            .withStyle(ChatFormatting.YELLOW), true);
                    } else {
                        sp.displayClientMessage(Component.translatable("message.mod_template.crucible.loaded",
                            be.oreStack().getCount(), CrucibleSmelterBlockEntity.MAX_BATCH)
                            .withStyle(ChatFormatting.GOLD), true);
                    }
                } else {
                    sp.displayClientMessage(Component.translatable("message.mod_template.crucible.mismatch")
                        .withStyle(ChatFormatting.RED), true);
                    level.playSound(null, pos, SoundEvents.ANVIL_STEP, SoundSource.BLOCKS, 0.5f, 0.7f);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        // 3. If molten and holding Forge Tongs (or empty hand falls through to useWithoutItem), start pour!
        if (be.isMolten() && stack.getItem() instanceof com.example.mod_template.forge.ForgeTongsItem) {
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                startPour(sp, pos, be);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof CrucibleSmelterBlockEntity be)) {
            return InteractionResult.PASS;
        }
        if (!ForgeMetalLogic.isWithinReach(player, hit, 0.45)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.mod_template.forge.too_far")
                    .withStyle(ChatFormatting.YELLOW), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer sp)) {
            return InteractionResult.PASS;
        }
        if (!canOperate(sp)) {
            return InteractionResult.SUCCESS;
        }
        if (be.isMolten()) {
            startPour(sp, pos, be);
            return InteractionResult.SUCCESS;
        }
        if (!be.oreStack().isEmpty()) {
            if (sp.isShiftKeyDown()) {
                ItemStack back = be.extractUnmelted();
                if (!back.isEmpty()) {
                    if (!sp.getInventory().add(back)) {
                        sp.drop(back, false);
                    }
                    level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6f, 1.0f);
                }
                return InteractionResult.SUCCESS;
            }
            if (be.fuelTicks() <= 0) {
                sp.displayClientMessage(Component.translatable("message.mod_template.crucible.need_fuel")
                    .withStyle(ChatFormatting.YELLOW), true);
                return InteractionResult.SUCCESS;
            }
            if (be.stoke(level.getGameTime(), Mining.smeltSpeedMultiplier(sp))) {
                level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.45f, 1.35f);
                if (level instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.98, pos.getZ() + 0.5, 5, 0.16, 0.05, 0.16, 0.02);
                }
            }
            return InteractionResult.SUCCESS;
        }
        sp.displayClientMessage(Component.translatable("message.mod_template.crucible.empty_hint")
            .withStyle(ChatFormatting.GRAY), true);
        return InteractionResult.SUCCESS;
    }

    private static boolean canOperate(ServerPlayer player) {
        if (CrucibleSmelterBlockEntity.canSmelt(player)) return true;
        player.displayClientMessage(Component.translatable("message.mod_template.crucible.not_miner")
            .withStyle(ChatFormatting.RED), true);
        return false;
    }

    private static void startPour(ServerPlayer sp, BlockPos pos, CrucibleSmelterBlockEntity be) {
        if (CraftGame.playing(sp, pos)) {
            return;
        }
        long now = sp.level().getGameTime();
        if (!be.tryLockPour(sp, now)) {
            sp.displayClientMessage(Component.translatable("message.mod_template.crucible.busy")
                .withStyle(ChatFormatting.RED), true);
            return;
        }
        int rgb = be.moltenColorRgb();
        float ease = CraftGame.ease(Unlocks.effectiveLevel(sp, Profession.MINER));
        int[] token = new int[1];
        token[0] = CraftGame.start(sp, pos, CraftGame.SMELT, 3, ease, rgb, new CraftGame.Host() {
            @Override
            public void cancelled(ServerPlayer p, int t) {
                be.releasePourLock(p);
            }

            @Override
            public void played(ServerPlayer p, int grade) {
                ItemStack ingots = be.finishPour(p, grade);
                if (!ingots.isEmpty() && !p.getInventory().add(ingots)) {
                    p.drop(ingots, false);
                }
            }

            @Override
            public boolean waiting(int t) {
                return !sp.isRemoved() && t == token[0] && be.isLockedBy(sp, sp.level().getGameTime());
            }
        });
        sp.level().playSound(null, pos, SoundEvents.LAVA_AMBIENT, SoundSource.BLOCKS, 0.65f, 1.25f);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT) || state.getValue(MOLTEN)) {
            if (random.nextFloat() < 0.45f) {
                level.addParticle(ParticleTypes.SMOKE,
                    pos.getX() + 0.35 + random.nextDouble() * 0.30,
                    pos.getY() + 1.02,
                    pos.getZ() + 0.35 + random.nextDouble() * 0.30,
                    0.0, 0.03, 0.0);
            }
            if (state.getValue(LIT) && random.nextFloat() < 0.35f) {
                Direction d = state.getValue(FACING);
                level.addParticle(ParticleTypes.FLAME,
                    pos.getX() + 0.5 + d.getStepX() * 0.52 + (random.nextDouble() - 0.5) * 0.25,
                    pos.getY() + 0.25 + random.nextDouble() * 0.14,
                    pos.getZ() + 0.5 + d.getStepZ() * 0.52 + (random.nextDouble() - 0.5) * 0.25,
                    0.0, 0.01, 0.0);
            }
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CrucibleSmelterBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlockEntities.CRUCIBLE_SMELTER || level.isClientSide) {
            return null;
        }
        @SuppressWarnings("unchecked")
        BlockEntityTicker<T> ticker = (BlockEntityTicker<T>) (BlockEntityTicker<CrucibleSmelterBlockEntity>) CrucibleSmelterBlockEntity::serverTick;
        return ticker;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.crucible_smelter").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.crucible_smelter_use").withStyle(ChatFormatting.GOLD));
    }
}
