package com.example.mod_template.forge;

import com.example.mod_template.registry.ModSounds;
import com.example.mod_template.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Medieval Blacksmith's Quenching Barrel / Slack Tub ({@code mod_template:quench_barrel}):
 * coopered dark-oak tub bound with riveted wrought-iron hoops and side ring-handles.
 *
 * <p>Fill with a Water Bucket (or rainwater), then either:
 * <ul>
 *   <li>Right-click with {@link ForgeTongsItem} gripping red-hot metal to instantly plunge-quench it with steam,</li>
 *   <li>Or place/drop a glowing ingot directly into the barrel to watch it visibly hiss, bubble, and cool underwater!</li>
 * </ul>
 */
public final class QuenchBarrelBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public static final MapCodec<QuenchBarrelBlock> CODEC = simpleCodec(QuenchBarrelBlock::new);
    public static final IntegerProperty WATER_LEVEL = IntegerProperty.create("water_level", 0, 3);

    private static final VoxelShape BARREL_SHAPE = Shapes.join(
        Block.box(0.5, 0.0, 0.5, 15.5, 16.0, 15.5),
        Block.box(3.0, 2.0, 3.0, 13.0, 16.0, 13.0),
        BooleanOp.ONLY_FIRST
    );

    public QuenchBarrelBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
            .setValue(FACING, Direction.SOUTH)
            .setValue(WATER_LEVEL, 0));
    }

    /** Pixel height of the water surface inside the barrel for {@code waterLevel} 0..3. */
    public static float waterSurfacePx(int waterLevel) {
        return switch (waterLevel) {
            case 1 -> 6.0f;
            case 2 -> 9.8f;
            case 3 -> 13.4f;
            default -> 2.0f;
        };
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WATER_LEVEL);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
            .setValue(FACING, context.getHorizontalDirection().getOpposite())
            .setValue(WATER_LEVEL, 0);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof QuenchBarrelBlockEntity barrel) {
                barrel.dropContents(level, pos);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public void handlePrecipitation(BlockState state, Level level, BlockPos pos, Biome.Precipitation precipitation) {
        if (precipitation == Biome.Precipitation.RAIN && level.random.nextFloat() < 0.12f) {
            int wl = state.getValue(WATER_LEVEL);
            if (wl < 3) {
                level.setBlock(pos, state.setValue(WATER_LEVEL, wl + 1), Block.UPDATE_ALL);
            }
        }
    }

    /**
     * Intercepts {@code Shift+RMB} with {@link ForgeTongsItem} on {@link QuenchBarrelBlock} before vanilla skips
     * {@link #useItemOn} (prevents {@code ForgeTongsItem.use} from dropping hot metal into bare hands!).
     */
    public static InteractionResult handleSneakUse(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!player.isSecondaryUseActive() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof QuenchBarrelBlock barrelBlock)) {
            return InteractionResult.PASS;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof ForgeTongsItem)) {
            return InteractionResult.PASS;
        }
        ItemInteractionResult res = barrelBlock.useItemOn(stack, state, level, pos, player, hand, hit);
        return res.consumesAction() ? InteractionResult.sidedSuccess(level.isClientSide) : InteractionResult.PASS;
    }

    @Override
    protected ItemInteractionResult useItemOn(
        ItemStack stack,
        BlockState state,
        Level level,
        BlockPos pos,
        Player player,
        InteractionHand hand,
        BlockHitResult hit
    ) {
        if (!(level.getBlockEntity(pos) instanceof QuenchBarrelBlockEntity barrel)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!ForgeMetalLogic.isWithinReach(player, hit, 0.45)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.mod_template.forge.too_far").withStyle(ChatFormatting.YELLOW), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (ForgeTongsItem.tongsBehindHammer(stack, hand, player)) {
            return useItemOn(player.getOffhandItem(), state, level, pos, player, InteractionHand.OFF_HAND, hit);
        }
        if (com.example.mod_template.smith.Tempering.use(barrel, state, level, pos, player, hand, stack)) {
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        int wl = state.getValue(WATER_LEVEL);
        long now = level.getGameTime();

        // 1. Water Bucket -> fills barrel to full brim (level 3)
        if (stack.is(Items.WATER_BUCKET) && wl < 3) {
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(WATER_LEVEL, 3), Block.UPDATE_ALL);
                player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(Items.BUCKET)));
                level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.9f, 1.0f);
                if (level instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 10, 0.22, 0.06, 0.22, 0.05);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        // 2. Water Bottle -> adds +1 water level
        if (stack.is(Items.POTION) && wl < 3) {
            PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
            if (contents != null && contents.is(Potions.WATER)) {
                if (!level.isClientSide) {
                    level.setBlock(pos, state.setValue(WATER_LEVEL, wl + 1), Block.UPDATE_ALL);
                    player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(Items.GLASS_BOTTLE)));
                    level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.85f, 1.0f);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }

        // 3. Empty Bucket -> scoops water from a full empty-slot barrel
        if (stack.is(Items.BUCKET) && wl == 3 && !barrel.hasItem()) {
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(WATER_LEVEL, 0), Block.UPDATE_ALL);
                player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(Items.WATER_BUCKET)));
                level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.9f, 1.0f);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        // 4. Forge Tongs interaction:
        //    - Holding hot metal + RMB -> instant plunge-quench in tongs with boiling steam!
        //    - Holding metal + Shift+RMB -> drop metal inside the barrel to soak & cool visibly underwater!
        //    - Empty tongs + item in barrel -> safely clamp metal back out into tongs!
        if (stack.getItem() instanceof ForgeTongsItem) {
            if (ForgeTongsItem.hasHeldMetal(stack)) {
                float temp = ForgeTongsItem.getHeldTemperature(stack, now);
                ItemStack held = ForgeTongsItem.getHeldMetal(stack, level.registryAccess());
                boolean isForgedBlade = com.example.mod_template.smith.ForgeWork.isForged(held);
                boolean isMidQuench = com.example.mod_template.smith.ForgeWork.needsMidQuench(held);
                if (ForgeTongsItem.blockedQuench(held, temp, true, wl > 0, level, pos, player)) {
                    return ItemInteractionResult.sidedSuccess(level.isClientSide);
                }
                if (player.isShiftKeyDown() && !barrel.hasItem()) {
                    if (!level.isClientSide && !held.isEmpty() && barrel.insertMetal(held, temp)) {
                        ForgeTongsItem.clearHeldMetal(stack);
                        playDropSplash(level, pos, wl, temp);
                        if (isMidQuench) {
                            reportMidQuench(player, barrel.storedItem());
                        } else if (isForgedBlade) {
                            ForgeTongsItem.reportQuench(player, barrel.storedItem());
                        }
                    }
                    return ItemInteractionResult.sidedSuccess(level.isClientSide);
                }
                if (wl > 0 && temp > ForgeMetalLogic.AMBIENT_TEMP_C + 35.0f) {
                    if (!level.isClientSide) {
                        int qTier = Math.max(2, com.example.mod_template.smith.ForgeWork.tier(held));
                        int qComp = com.example.mod_template.smith.ForgeWork.complexityLevel(held);
                        ForgeFlame heldFlame = com.example.mod_template.smith.ForgeWork.heatedFlame(held);
                        if (heldFlame == ForgeFlame.COAL) {
                            heldFlame = ForgeMetalLogic.readStackFlame(held);
                        }

                        // 4A. Mid-Forge Quench between forging stages: 1 crisp dramatic plunge -> stays in Tongs ready for Hearth!
                        if (isMidQuench) {
                            com.example.mod_template.smith.ForgeWork.setNeedsMidQuench(held, false);
                            com.example.mod_template.smith.ForgeWork.setNeedsReheat(held, true);
                            ForgeTongsItem.clampMetal(stack, held, 95.0f, now, level.registryAccess());
                            barrel.recordDirectQuench(level, pos, state, temp, false, qTier, qComp, 0f);
                            playDramaticQuench(level, pos, wl, heldFlame);
                            playPerfectQuenchBurst(level, pos, wl, 1);
                            if (player instanceof net.minecraft.server.level.ServerPlayer sp
                                && com.example.mod_template.smith.SmithWorld.practises(sp)) {
                                com.example.mod_template.profession.ProfessionXp.award(sp,
                                    com.example.mod_template.profession.Profession.BLACKSMITH, 120 * qTier);
                            }
                            reportMidQuench(player, held);
                            return ItemInteractionResult.SUCCESS;
                        }

                        // 4B. Final Quench plunge: 1 crisp plunge hardens the forged blade and places it in the barrel to lift out!
                        ItemStack finished = ForgeTongsItem.quenchHeld(stack, temp, now, level.registryAccess());
                        barrel.recordDirectQuench(level, pos, state, temp, isForgedBlade, qTier, qComp, 0f);
                        playDramaticQuench(level, pos, wl, heldFlame);
                        if (isForgedBlade) {
                            playPerfectQuenchBurst(level, pos, wl, 3);
                            if (player instanceof net.minecraft.server.level.ServerPlayer sp
                                && com.example.mod_template.smith.SmithWorld.practises(sp)) {
                                com.example.mod_template.profession.ProfessionXp.award(sp,
                                    com.example.mod_template.profession.Profession.BLACKSMITH, 220 * qTier);
                            }
                            ForgeTongsItem.reportQuench(player, finished);
                        }
                        if (!finished.isEmpty() && !barrel.insertMetal(finished, ForgeMetalLogic.AMBIENT_TEMP_C)
                            && !player.getInventory().add(finished)) {
                            player.drop(finished, false);
                        }
                    }
                    return ItemInteractionResult.sidedSuccess(level.isClientSide);
                }
                // If already cold or barrel empty, drop into barrel if empty slot
                if (!barrel.hasItem()) {
                    if (!level.isClientSide && !held.isEmpty() && barrel.insertMetal(held, temp)) {
                        ForgeTongsItem.clearHeldMetal(stack);
                        playDropSplash(level, pos, wl, temp);
                    }
                    return ItemInteractionResult.sidedSuccess(level.isClientSide);
                }
                return ItemInteractionResult.CONSUME;
            } else if (barrel.hasItem()) {
                if (!barrel.storedItem().isEmpty() && !ForgeTongsItem.canHold(barrel.storedItem())) {
                    // a finished piece is lifted out by its grip, by hand
                    return useWithoutItem(state, level, pos, player, hit) == InteractionResult.PASS
                        ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION : ItemInteractionResult.sidedSuccess(level.isClientSide);
                }
                if (!level.isClientSide) {
                    QuenchBarrelBlockEntity.RetrievedMetal out = barrel.extractMetal();
                    if (out != null) {
                        if (ForgeTongsItem.clampMetal(stack, out.item(), out.tempC(), now, level.registryAccess())) {
                            level.playSound(null, pos, wl > 0 ? SoundEvents.GENERIC_SPLASH : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.55f, 1.3f);
                        } else {
                            ItemStack fallback = out.item();
                            ForgeMetalLogic.writeStackTemperature(fallback, out.tempC(), now);
                            if (!player.getInventory().add(fallback)) {
                                player.drop(fallback, false);
                            }
                        }
                    }
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        // 5. Place any heatable metal directly into the quenching barrel to cool underwater!
        if (ForgeMetalLogic.isHeatableMetal(stack) && !barrel.hasItem()) {
            if (!level.isClientSide) {
                float temp = ForgeMetalLogic.readStackTemperature(stack, now);
                if (ForgeTongsItem.blockedQuench(stack, temp, true, wl > 0, level, pos, player)) {
                    return ItemInteractionResult.SUCCESS;
                }
                if (barrel.insertMetal(stack, temp)) {
                    if (com.example.mod_template.smith.ForgeWork.needsMidQuench(stack)) {
                        reportMidQuench(player, barrel.storedItem());
                    } else if (com.example.mod_template.smith.ForgeWork.isForged(stack)) {
                        ForgeTongsItem.reportQuench(player, barrel.storedItem());
                    }
                    if (!player.isCreative()) {
                        stack.shrink(1);
                    }
                    playDropSplash(level, pos, wl, temp);
                    return ItemInteractionResult.SUCCESS;
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    private static void reportMidQuench(Player player, ItemStack held) {
        ForgeFlame nextFl = com.example.mod_template.smith.ForgeWork.requiredFlame(held);
        player.displayClientMessage(Component.translatable("message.mod_template.quench.mid_done",
            Component.translatable(nextFl.nameKey()).withStyle(nextFl.chatColor()),
            Component.translatable(nextFl.sourceKey()).withStyle(ChatFormatting.WHITE))
            .withStyle(ChatFormatting.AQUA), true);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof QuenchBarrelBlockEntity barrel) || !barrel.hasItem()) {
            return InteractionResult.PASS;
        }
        if (!ForgeMetalLogic.isWithinReach(player, hit, 0.45)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.mod_template.forge.too_far").withStyle(ChatFormatting.YELLOW), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        int wl = state.getValue(WATER_LEVEL);
        if (!level.isClientSide) {
            QuenchBarrelBlockEntity.RetrievedMetal out = barrel.extractMetal();
            if (out != null) {
                ItemStack stack = out.item();
                if (com.example.mod_template.smith.ForgeWork.isForged(stack)) {
                    // a forged blade lying in a dry barrel, lifted out by hand: it has cooled in the air
                    stack = com.example.mod_template.smith.ForgeWork.finish(stack, false, level.registryAccess());
                }
                ForgeMetalLogic.writeStackTemperature(stack, out.tempC(), level.getGameTime());
                if (out.tempC() >= ForgeMetalLogic.BURN_HAZARD_TEMP_C) {
                    ForgeMetalLogic.burnBareHand(player, level, pos, out.tempC());
                } else {
                    level.playSound(null, pos, wl > 0 ? SoundEvents.GENERIC_SPLASH : SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.45f, 1.25f);
                }
                if (!player.getInventory().add(stack)) {
                    player.drop(stack, false);
                }
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void playDramaticQuench(Level level, BlockPos pos, int waterLevel, ForgeFlame flame) {
        double waterY = pos.getY() + waterSurfacePx(waterLevel) / 16.0;
        level.playSound(null, pos, ModSounds.FORGE_QUENCH, SoundSource.BLOCKS, 1.0f, 0.9f + level.random.nextFloat() * 0.25f);
        level.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.65f, 1.1f);
        if (level instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, waterY + 0.08, pos.getZ() + 0.5, 18, 0.22, 0.16, 0.22, 0.035);
            sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, pos.getX() + 0.5, waterY + 0.12, pos.getZ() + 0.5, 5, 0.14, 0.08, 0.14, 0.04);
            sl.sendParticles(ParticleTypes.BUBBLE_POP, pos.getX() + 0.5, waterY, pos.getZ() + 0.5, 12, 0.20, 0.04, 0.20, 0.02);
            if (flame != null && flame != ForgeFlame.COAL) {
                sl.sendParticles(flame.primaryParticle(), pos.getX() + 0.5, waterY + 0.14, pos.getZ() + 0.5, 12, 0.24, 0.18, 0.24, 0.045);
                sl.sendParticles(flame.emberParticle(), pos.getX() + 0.5, waterY + 0.12, pos.getZ() + 0.5, 8, 0.20, 0.12, 0.20, 0.03);
            }
        }
    }

    private static void playPerfectQuenchBurst(Level level, BlockPos pos, int waterLevel, int step) {
        double waterY = pos.getY() + waterSurfacePx(waterLevel) / 16.0;
        float pitch = Math.min(1.92f, 1.32f + 0.11f * Math.max(0, step));
        level.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 0.36f, pitch);
        level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.18f, Math.min(2.0f, pitch + 0.18f));
        if (level instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, waterY + 0.14, pos.getZ() + 0.5, 10, 0.20, 0.16, 0.20, 0.045);
            sl.sendParticles(ParticleTypes.CRIT, pos.getX() + 0.5, waterY + 0.12, pos.getZ() + 0.5, 8, 0.18, 0.12, 0.18, 0.07);
            sl.sendParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, waterY + 0.06, pos.getZ() + 0.5, 14, 0.22, 0.08, 0.22, 0.06);
        }
    }

    private static void playDropSplash(Level level, BlockPos pos, int waterLevel, float tempC) {
        if (waterLevel > 0) {
            double waterY = pos.getY() + waterSurfacePx(waterLevel) / 16.0;
            level.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.65f, 1.05f);
            if (tempC >= 120.0f) {
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.85f, 1.0f);
                if (level instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, waterY + 0.06, pos.getZ() + 0.5, 12, 0.20, 0.12, 0.20, 0.03);
                    sl.sendParticles(ParticleTypes.BUBBLE_POP, pos.getX() + 0.5, waterY, pos.getZ() + 0.5, 8, 0.18, 0.03, 0.18, 0.02);
                }
            } else if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, waterY + 0.04, pos.getZ() + 0.5, 8, 0.16, 0.04, 0.16, 0.04);
            }
        } else {
            level.playSound(null, pos, SoundEvents.ANVIL_STEP, SoundSource.BLOCKS, 0.5f, 1.2f);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        int wl = state.getValue(WATER_LEVEL);
        if (wl <= 0) {
            return;
        }
        if (level.getBlockEntity(pos) instanceof QuenchBarrelBlockEntity barrel && barrel.isSteaming()) {
            double waterY = pos.getY() + waterSurfacePx(wl) / 16.0;
            if (random.nextFloat() < 0.35f + barrel.steamIntensity() * 0.45f) {
                level.addParticle(
                    ParticleTypes.CLOUD,
                    pos.getX() + 0.32 + random.nextDouble() * 0.36,
                    waterY + 0.05,
                    pos.getZ() + 0.32 + random.nextDouble() * 0.36,
                    0.0, 0.035, 0.0
                );
            }
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return BARREL_SHAPE;
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new QuenchBarrelBlockEntity(pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlockEntities.QUENCH_BARREL) {
            return null;
        }
        @SuppressWarnings("unchecked")
        BlockEntityTicker<T> ticker = level.isClientSide
            ? (BlockEntityTicker<T>) (BlockEntityTicker<QuenchBarrelBlockEntity>) QuenchBarrelBlockEntity::clientTick
            : (BlockEntityTicker<T>) (BlockEntityTicker<QuenchBarrelBlockEntity>) QuenchBarrelBlockEntity::serverTick;
        return ticker;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.quench_barrel").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.quench_barrel_use").withStyle(ChatFormatting.GRAY));
    }
}
