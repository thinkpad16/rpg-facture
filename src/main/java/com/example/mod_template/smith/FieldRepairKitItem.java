package com.example.mod_template.smith;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Consumable field repair kit in three tiers (30% / 50% / 70% maximum durability cap). Patches a damaged weapon,
 * armour piece, shield or tool up to the kit's ceiling while away from the forge — full restoration still belongs to
 * the smith's station. Use by right-clicking with the gear in the other hand, or right-clicking the kit directly onto
 * the piece inside the inventory.
 */
public class FieldRepairKitItem extends Item {

    private final int tier;
    private final int maxPercent;

    public FieldRepairKitItem(int tier, int maxPercent, Properties properties) {
        super(properties);
        this.tier = tier;
        this.maxPercent = maxPercent;
    }

    public int tier() {
        return tier;
    }

    public int maxPercent() {
        return maxPercent;
    }

    /** Lowest damage value (highest remaining durability) a kit with {@code maxPercent} may restore an item to. */
    public static int minDamageFor(int maxDamage, int maxPercent) {
        if (maxDamage <= 0) {
            return 0;
        }
        int clampedPct = Math.max(0, Math.min(100, maxPercent));
        int targetRemaining = clampedPct == 0 ? 0 : Math.min(maxDamage, Math.max(1, Math.round(maxDamage * (clampedPct / 100.0f))));
        return Math.max(0, maxDamage - targetRemaining);
    }

    /** How many durability points a single use restores (0 when already at or above the kit's cap). */
    public static int repairAmount(int maxDamage, int currentDamage, int maxPercent) {
        if (maxDamage <= 0 || currentDamage <= 0) {
            return 0;
        }
        return Math.max(0, currentDamage - minDamageFor(maxDamage, maxPercent));
    }

    /** Anything that wears (weapon, armour, shield, tool), excluding forging blanks and repair kits themselves. */
    public static boolean repairable(ItemStack stack) {
        return !stack.isEmpty()
            && stack.isDamageableItem()
            && stack.getMaxDamage() > 0
            && !ForgeWork.isBlank(stack)
            && !(stack.getItem() instanceof FieldRepairKitItem)
            && !(stack.getItem() instanceof ForgeOilItem);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack kit = player.getItemInHand(hand);
        InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack target = player.getItemInHand(other);
        if (!repairable(target)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.mod_template.repair_kit.what")
                    .withStyle(ChatFormatting.GRAY), true);
            }
            return InteractionResultHolder.fail(kit);
        }
        if (tryRepair(level, player, kit, target, true)) {
            return InteractionResultHolder.sidedSuccess(kit, level.isClientSide);
        }
        return InteractionResultHolder.fail(kit);
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack kit, Slot slot, ClickAction action, Player player) {
        if (action != ClickAction.SECONDARY || !slot.allowModification(player) || kit.isEmpty()) {
            return false;
        }
        ItemStack target = slot.getItem();
        if (!repairable(target)) {
            return false;
        }
        if (tryRepair(player.level(), player, kit, target, false)) {
            slot.setChanged();
        }
        return true;
    }

    private boolean tryRepair(Level level, Player player, ItemStack kit, ItemStack target, boolean sparks) {
        int max = target.getMaxDamage();
        int damage = target.getDamageValue();
        int gain = repairAmount(max, damage, maxPercent);
        if (gain <= 0) {
            if (!level.isClientSide) {
                if (damage <= 0) {
                    player.displayClientMessage(Component.translatable("message.mod_template.repair_kit.full")
                        .withStyle(ChatFormatting.GRAY), true);
                } else {
                    player.displayClientMessage(Component.translatable("message.mod_template.repair_kit.cap", maxPercent)
                        .withStyle(ChatFormatting.YELLOW), true);
                }
            }
            return false;
        }
        target.setDamageValue(damage - gain);
        if (!player.getAbilities().instabuild) {
            kit.shrink(1);
        }
        if (!level.isClientSide) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.52f, 1.35f + 0.12f * tier);
            if (sparks && level instanceof ServerLevel sl) {
                Vec3 p = player.getEyePosition().add(player.getLookAngle().scale(0.85)).add(0.0, -0.25, 0.0);
                sl.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 6 + tier * 2, 0.16, 0.10, 0.16, 0.08);
            }
            ChatFormatting accent = tier >= 3 ? ChatFormatting.AQUA : tier == 2 ? ChatFormatting.YELLOW : ChatFormatting.GREEN;
            player.displayClientMessage(Component.translatable("message.mod_template.repair_kit.done",
                target.getHoverName(), maxPercent).withStyle(accent), true);
        }
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ChatFormatting accent = tier >= 3 ? ChatFormatting.AQUA : tier == 2 ? ChatFormatting.YELLOW : ChatFormatting.GREEN;
        tooltip.add(Component.translatable("tooltip.mod_template.field_repair_kit.cap", maxPercent).withStyle(accent));
        tooltip.add(Component.translatable("tooltip.mod_template.field_repair_kit.how").withStyle(ChatFormatting.GRAY));
    }
}
