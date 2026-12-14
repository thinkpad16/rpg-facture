package com.example.mod_template.forge;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 3D handheld Blacksmith's Forge Tongs ({@code mod_template:forge_tongs}) used for safely gripping,
 * carrying, reheating, and water-quenching red-hot metal workpieces from the {@link ForgeHearthBlock}.
 */
public final class ForgeTongsItem extends Item {

    private static final String TAG_HELD_ITEM = "tongs_held_item";
    private static final String TAG_TEMP_C = "tongs_temp_c";
    private static final String TAG_LAST_TICK = "tongs_last_tick";

    public ForgeTongsItem(Properties properties) {
        super(properties);
    }

    public static boolean hasHeldMetal(ItemStack tongsStack) {
        CustomData data = tongsStack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.contains(TAG_HELD_ITEM);
    }

    public static ItemStack getHeldMetal(ItemStack tongsStack, HolderLookup.Provider registries) {
        CustomData data = tongsStack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(TAG_HELD_ITEM)) {
            return ItemStack.EMPTY;
        }
        CompoundTag root = data.copyTag();
        if (!root.contains(TAG_HELD_ITEM, Tag.TAG_COMPOUND)) {
            return ItemStack.EMPTY;
        }
        return ItemStack.parseOptional(registries, root.getCompound(TAG_HELD_ITEM));
    }

    public static float getHeldTemperature(ItemStack tongsStack, long gameTime) {
        CustomData data = tongsStack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(TAG_HELD_ITEM)) {
            return ForgeMetalLogic.AMBIENT_TEMP_C;
        }
        CompoundTag root = data.copyTag();
        float stored = root.getFloat(TAG_TEMP_C);
        long lastTick = root.getLong(TAG_LAST_TICK);
        if (gameTime > 0L && lastTick > 0L && gameTime > lastTick) {
            return ForgeMetalLogic.coolInAir(stored, gameTime - lastTick);
        }
        return Math.max(ForgeMetalLogic.AMBIENT_TEMP_C, stored);
    }

    /** Clamps a single metal workpiece and its live temperature into the tongs' jaws. */
    public static void clampMetal(ItemStack tongsStack, ItemStack metal, float tempC, long gameTime, HolderLookup.Provider registries) {
        if (metal.isEmpty() || !canHold(metal)) {
            clearHeldMetal(tongsStack);
            return;
        }
        ItemStack single = metal.copyWithCount(1);
        ForgeMetalLogic.clearStackTemperature(single);
        Tag saved = single.save(registries);
        if (!(saved instanceof CompoundTag itemTag)) {
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, tongsStack, tag -> {
            tag.put(TAG_HELD_ITEM, itemTag);
            tag.putFloat(TAG_TEMP_C, Mth.clamp(tempC, ForgeMetalLogic.AMBIENT_TEMP_C, ForgeMetalLogic.MAX_BLAST_TEMP_C));
            tag.putLong(TAG_LAST_TICK, gameTime);
        });
    }

    /** Updates live temperature on already-clamped metal (e.g., cooling or water quenching). */
    public static void updateHeldTemperature(ItemStack tongsStack, float tempC, long gameTime) {
        if (!hasHeldMetal(tongsStack)) {
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, tongsStack, tag -> {
            tag.putFloat(TAG_TEMP_C, Mth.clamp(tempC, ForgeMetalLogic.AMBIENT_TEMP_C, ForgeMetalLogic.MAX_BLAST_TEMP_C));
            tag.putLong(TAG_LAST_TICK, gameTime);
        });
    }

    /**
     * What the tongs may grip: metal while it is being worked (bars, a blank, a forged blade), never a finished weapon
     * or tool: a sword with its grip in the jaws is not how a smith works.
     */
    public static boolean canHold(ItemStack stack) {
        return com.example.mod_template.smith.ForgeWork.isBlank(stack)
            || com.example.mod_template.smith.ForgeWork.isUnsettled(stack) // a piece forged before blades stayed blades
            || (ForgeMetalLogic.isHeatableMetal(stack) && !stack.isDamageableItem());
    }

    /** Removes the held workpiece from the tongs and returns it (without temperature tag if cold). */
    public static ItemStack releaseMetal(ItemStack tongsStack, long gameTime, HolderLookup.Provider registries) {
        ItemStack held = getHeldMetal(tongsStack, registries);
        float liveTemp = getHeldTemperature(tongsStack, gameTime);
        clearHeldMetal(tongsStack);
        if (!held.isEmpty()) {
            if (com.example.mod_template.smith.ForgeWork.isForged(held)) {
                // a forged blade let go of without a quench cools in the air: the piece, a star short
                return com.example.mod_template.smith.ForgeWork.finish(held, false, registries);
            }
            ForgeMetalLogic.writeStackTemperature(held, liveTemp, gameTime);
            com.example.mod_template.smith.ForgeWork.settle(held);
        }
        return held;
    }

    /**
     * The held metal goes into water at this heat. A forged blade comes out of it as the finished piece (quenched if it
     * was hot enough) and leaves the tongs: that piece is returned, for the water's side to keep or hand over. Any other
     * metal just cools in the jaws, and nothing is returned.
     */
    public static ItemStack quenchHeld(ItemStack tongsStack, float tempBefore, long gameTime, HolderLookup.Provider registries) {
        ItemStack held = getHeldMetal(tongsStack, registries);
        if (com.example.mod_template.smith.ForgeWork.isForged(held)) {
            clearHeldMetal(tongsStack);
            return com.example.mod_template.smith.ForgeWork.finish(held,
                tempBefore >= com.example.mod_template.smith.ForgeWork.QUENCH_MIN_C, registries);
        }
        if (com.example.mod_template.smith.ForgeWork.isUnsettled(held)) {
            com.example.mod_template.smith.ForgeWork.quenched(held, tempBefore);
            clampMetal(tongsStack, held, tempBefore, gameTime, registries);
        }
        updateHeldTemperature(tongsStack, ForgeMetalLogic.AMBIENT_TEMP_C, gameTime);
        return ItemStack.EMPTY;
    }

    public static void clearHeldMetal(ItemStack tongsStack) {
        CustomData existing = tongsStack.get(DataComponents.CUSTOM_DATA);
        if (existing == null || !existing.contains(TAG_HELD_ITEM)) {
            return;
        }
        CompoundTag copy = existing.copyTag();
        copy.remove(TAG_HELD_ITEM);
        copy.remove(TAG_TEMP_C);
        copy.remove(TAG_LAST_TICK);
        if (copy.isEmpty()) {
            tongsStack.remove(DataComponents.CUSTOM_DATA);
        } else {
            tongsStack.set(DataComponents.CUSTOM_DATA, CustomData.of(copy));
        }
    }

    /**
     * The held piece's temperature is written into the tongs as it cools: that must not make the hand dip and raise
     * the tongs again every half second, hiding what they hold.
     */
    @Override
    public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack oldStack, ItemStack newStack) {
        return hasHeldMetal(oldStack) != hasHeldMetal(newStack);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (!hasHeldMetal(stack)) {
            return;
        }
        long now = level.getGameTime();
        if (!level.isClientSide && (now % 10L == 0L)) {
            float liveTemp = getHeldTemperature(stack, now);
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            if (data != null && Math.abs(data.copyTag().getFloat(TAG_TEMP_C) - liveTemp) >= 2.0f) {
                updateHeldTemperature(stack, liveTemp, now);
            }
        } else if (level.isClientSide && isSelected && (now % 8L == 0L)) {
            float liveTemp = getHeldTemperature(stack, now);
            if (liveTemp >= 480.0f && entity instanceof Player player) {
                // a wisp off the glowing piece, out by the jaws: not a flame in the holder's face
                Vec3 look = player.getLookAngle();
                // the jaws are out to the right of the holding hand and below the eye
                Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
                right = right.lengthSqr() < 1.0E-4 ? Vec3.ZERO : right.normalize();
                Vec3 p = player.getEyePosition().add(look.scale(1.0)).add(right.scale(0.28)).add(0.0, -0.38, 0.0);
                level.addParticle(
                    liveTemp >= 850.0f ? ParticleTypes.SMALL_FLAME : ParticleTypes.SMOKE,
                    p.x + (level.random.nextDouble() - 0.5) * 0.14,
                    p.y + (level.random.nextDouble() - 0.5) * 0.08,
                    p.z + (level.random.nextDouble() - 0.5) * 0.14,
                    0.0, 0.018, 0.0
                );
            }
        }
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        ItemStack stack = context.getItemInHand();
        if (!hasHeldMetal(stack)) {
            return InteractionResult.PASS;
        }
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        // Quench red-hot metal in a Water Cauldron or directly against a water-logged/water block!
        boolean isWaterCauldron = state.is(Blocks.WATER_CAULDRON);
        boolean isWater = level.getFluidState(pos).is(FluidTags.WATER)
            || level.getFluidState(pos.relative(context.getClickedFace())).is(FluidTags.WATER);
        if (isWaterCauldron || isWater) {
            return performQuench(level, pos, state, isWaterCauldron, stack, context.getPlayer());
        }
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!hasHeldMetal(stack)) {
            return InteractionResultHolder.pass(stack);
        }

        // 1. Check if aiming at a water source block to quench!
        BlockHitResult waterHit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (waterHit.getType() == HitResult.Type.BLOCK) {
            BlockPos waterPos = waterHit.getBlockPos();
            if (level.getFluidState(waterPos).is(FluidTags.WATER)) {
                performQuench(level, waterPos, level.getBlockState(waterPos), false, stack, player);
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
            }
        }

        // 2. Shift + Right-click releases the held metal back into the player's inventory
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                long now = level.getGameTime();
                float temp = getHeldTemperature(stack, now);
                ItemStack released = releaseMetal(stack, now, level.registryAccess());
                if (!released.isEmpty()) {
                    if (temp >= ForgeMetalLogic.BURN_HAZARD_TEMP_C) {
                        player.hurt(level.damageSources().onFire(), 1.5f);
                        level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.55f, 1.35f);
                    } else {
                        level.playSound(null, player.blockPosition(), SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.PLAYERS, 0.45f, 1.3f);
                    }
                    if (!player.getInventory().add(released)) {
                        player.drop(released, false);
                    }
                }
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        return InteractionResultHolder.pass(stack);
    }

    private InteractionResult performQuench(
        Level level,
        BlockPos pos,
        BlockState state,
        boolean isWaterCauldron,
        ItemStack stack,
        Player player
    ) {
        long now = level.getGameTime();
        float temp = getHeldTemperature(stack, now);
        if (temp <= ForgeMetalLogic.AMBIENT_TEMP_C + 40.0f) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            ItemStack finished = quenchHeld(stack, temp, now, level.registryAccess());
            if (!finished.isEmpty() && player != null && !player.getInventory().add(finished)) {
                player.drop(finished, false);
            }
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.9f, 0.95f + level.random.nextFloat() * 0.25f);
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5, 14, 0.22, 0.16, 0.22, 0.03);
                sl.sendParticles(ParticleTypes.BUBBLE_POP, pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5, 8, 0.20, 0.05, 0.20, 0.02);
            }
            if (isWaterCauldron && temp >= 700.0f && level.random.nextFloat() < 0.35f) {
                LayeredCauldronBlock.lowerFillLevel(state, level, pos);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return hasHeldMetal(stack);
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        if (!hasHeldMetal(stack)) {
            return 0;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        float temp = data != null ? data.copyTag().getFloat(TAG_TEMP_C) : ForgeMetalLogic.AMBIENT_TEMP_C;
        float frac = Mth.clamp((temp - ForgeMetalLogic.AMBIENT_TEMP_C) / (ForgeMetalLogic.MAX_BLAST_TEMP_C - ForgeMetalLogic.AMBIENT_TEMP_C), 0.0f, 1.0f);
        return Math.max(1, Math.round(frac * 13.0f));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        float temp = data != null ? data.copyTag().getFloat(TAG_TEMP_C) : ForgeMetalLogic.AMBIENT_TEMP_C;
        return ForgeMetalLogic.blackbodyRgb(0x7A8490, temp);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.forge_tongs").withStyle(ChatFormatting.GRAY));
        if (hasHeldMetal(stack) && context.registries() != null) {
            ItemStack held = getHeldMetal(stack, context.registries());
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            float temp = data != null ? Math.max(ForgeMetalLogic.AMBIENT_TEMP_C, data.copyTag().getFloat(TAG_TEMP_C)) : ForgeMetalLogic.AMBIENT_TEMP_C;
            if (!held.isEmpty()) {
                ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(held);
                ForgeMetalLogic.HeatBand band = ForgeMetalLogic.classifyHeat(temp, profile);
                tooltip.add(Component.translatable(
                    "tooltip.mod_template.tongs_holding",
                    held.getHoverName(),
                    Math.round(temp),
                    Component.translatable(band.translationKey()).withStyle(ChatFormatting.GRAY)
                ).withStyle(ChatFormatting.GRAY));
                tooltip.add(Component.translatable("tooltip.mod_template.tongs_release_hint").withStyle(ChatFormatting.GRAY));
            }
        }
    }
}
