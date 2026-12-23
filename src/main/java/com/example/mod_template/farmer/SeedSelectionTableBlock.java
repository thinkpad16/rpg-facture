package com.example.mod_template.farmer;

import com.example.mod_template.profession.Profession;
import com.example.mod_template.unlock.Unlocks;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

public final class SeedSelectionTableBlock extends Block {
    public static final MapCodec<SeedSelectionTableBlock> CODEC = simpleCodec(SeedSelectionTableBlock::new);
    public static final IntegerProperty MODE = IntegerProperty.create("mode", 1, 3);

    public SeedSelectionTableBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(MODE, 1));
    }

    @Override
    public MapCodec<SeedSelectionTableBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(MODE);
    }

    public static SeedSelection.Variety variety(BlockState state) {
        return SeedSelection.Variety.values()[state.getValue(MODE)];
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player.mayBuild()) {
            BlockState next = state.cycle(MODE);
            level.setBlockAndUpdate(pos, next);
            SeedSelection.Variety choice = variety(next);
            player.displayClientMessage(Component.translatable("selection.mod_template.mode", choice.title(), choice.description())
                .withStyle(ChatFormatting.GREEN), true);
            level.playSound(null, pos, SoundEvents.COMPOSTER_FILL, SoundSource.BLOCKS, 0.6f, 1.15f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                               Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer farmer && !player.isSpectator()) {
            breed(farmer, pos, stack, variety(state));
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    public static int ceiling(int level) {
        return level >= 70 ? 4 : level >= 35 ? 3 : level >= 15 ? 2 : level > 0 ? 1 : 0;
    }

    private static void breed(ServerPlayer farmer, BlockPos pos, ItemStack stack, SeedSelection.Variety choice) {
        int cap = ceiling(Unlocks.effectiveLevel(farmer, Profession.FARMER));
        if (!farmer.mayBuild() || cap == 0 || FarmerRules.isFakePlayer(farmer) || !Unlocks.canPlant(farmer, stack.getItem())) {
            warn(farmer, "locked");
            return;
        }
        if (SeedBreeding.table(farmer, pos, stack, choice)) return;
        if (Unlocks.effectiveLevel(farmer, Profession.FARMER) < 10) {
            farmer.displayClientMessage(SeedBreeding.text("level", 10), true);
            return;
        }
        if (!SeedSelection.plantable(stack) || stack.getCount() < 3) {
            warn(farmer, "how");
            return;
        }
        Block crop = ((BlockItem) stack.getItem()).getBlock();
        ItemStack sample = farmer.getOffhandItem();
        int donor = CropQuality.readFromStack(sample).level();
        if (!sample.isEmpty() && (donor == 0 || !matches(stack, crop, sample))) {
            warn(farmer, "sample");
            return;
        }
        int current = SeedSelection.quality(stack);
        int target = Math.min(cap, Math.max(Math.min(2, current + 1), Math.max(CropQuality.readFromStack(stack).level(), donor)));
        if (current > target || (current == target && SeedSelection.variety(stack) == choice)) {
            warn(farmer, "limit");
            return;
        }
        if (!sample.isEmpty() && (donor <= Math.max(current + 1, CropQuality.readFromStack(stack).level()) || donor > cap)) {
            warn(farmer, "unused");
            return;
        }
        ItemStack result = stack.copyWithCount(1);
        SeedSelection.select(result, choice, target);
        if (!farmer.getAbilities().instabuild) {
            stack.shrink(3);
            if (!sample.isEmpty()) {
                sample.shrink(1);
            }
        }
        farmer.displayClientMessage(Component.translatable("selection.mod_template.done", result.getHoverName(),
            choice.title(), CropQuality.byLevel(target).stars()).withStyle(ChatFormatting.GREEN), true);
        if (!farmer.getInventory().add(result)) {
            farmer.drop(result, false);
        }
        farmer.level().playSound(null, pos, SoundEvents.COMPOSTER_READY, SoundSource.BLOCKS, 0.8f, 1.1f);
    }

    private static boolean matches(ItemStack seed, Block crop, ItemStack sample) {
        return sample.is(seed.getItem()) || (crop == Blocks.MELON_STEM && sample.is(net.minecraft.world.item.Items.MELON_SLICE))
            || (crop == Blocks.PUMPKIN_STEM && sample.is(net.minecraft.world.item.Items.PUMPKIN))
            || (!FarmerRules.isSeed(sample) && CropCatalog.lootItems(crop).contains(BuiltInRegistries.ITEM.getKey(sample.getItem())));
    }

    private static void warn(Player player, String key) {
        player.displayClientMessage(Component.translatable("selection.mod_template." + key).withStyle(ChatFormatting.YELLOW), true);
    }
}
