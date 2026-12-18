package com.example.mod_template.alchemy;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

/**
 * A weapon oil brewed at the alchemy table. Use it with the weapon in the other hand: the blade is coated for a number
 * of blows (8, two more a grade above plain, and «Бойові масла» two or four more). Poison oil poisons what it strikes
 * («Отруйник»: longer), fire oil sets it alight.
 */
public final class WeaponOil extends Item {

    public static final int POISON = 0;
    public static final int FIRE = 1;
    public static final String KEY = "mod_template_oil";

    private final int kind;

    public WeaponOil(int kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack oil = player.getItemInHand(hand);
        ItemStack weapon = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (weapon.isEmpty() || !weapon.isDamageableItem() || weapon.getItem() instanceof WeaponOil) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.mod_template.oil.no_weapon"), true);
            }
            return InteractionResultHolder.fail(oil);
        }
        if (!level.isClientSide) {
            int hits = 8 + 2 * Math.max(0, PotionGrade.read(oil).level() - 1) + 2 * Alchemy.rank(player, "battle_oils")
                + 3 * com.example.mod_template.smith.SmithPerks.mark(weapon, "poison_groove");
            CompoundTag tag = new CompoundTag();
            tag.putInt("kind", kind);
            tag.putInt("hits", hits);
            tag.putInt("poisoner", Alchemy.rank(player, "poisoner"));
            CustomData.update(DataComponents.CUSTOM_DATA, weapon, t -> t.put(KEY, tag));
            level.playSound(null, player.blockPosition(), SoundEvents.HONEY_BLOCK_PLACE, SoundSource.PLAYERS, 0.8f, 1.2f);
            player.displayClientMessage(Component.translatable("message.mod_template.oil.coated", weapon.getHoverName(), hits)
                .withStyle(kind == POISON ? ChatFormatting.DARK_GREEN : ChatFormatting.GOLD), true);
            if (!player.getAbilities().instabuild) {
                oil.shrink(1);
            }
        }
        return InteractionResultHolder.sidedSuccess(oil, level.isClientSide);
    }

    /** The oil on a weapon: {kind, hits}, or null. */
    public static CompoundTag coat(ItemStack weapon) {
        CustomData data = weapon.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty()) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        if (!tag.contains(KEY)) {
            return null;
        }
        CompoundTag c = tag.getCompound(KEY);
        return c.contains("hits") && c.getInt("hits") > 0 ? c : null;
    }

    /** A blow with an oiled weapon. */
    static void struck(Player player, Entity target) {
        ItemStack weapon = player.getMainHandItem();
        CompoundTag coat = coat(weapon);
        if (coat == null || !(target instanceof LivingEntity living) || !(player instanceof ServerPlayer)) {
            return;
        }
        if (coat.getInt("kind") == POISON) {
            int ticks = Math.round(100 * (1f + 0.15f * coat.getInt("poisoner")));
            living.addEffect(new MobEffectInstance(MobEffects.POISON, ticks, 1), player);
        } else {
            living.igniteForSeconds(5);
        }
        int left = coat.getInt("hits") - 1;
        CustomData.update(DataComponents.CUSTOM_DATA, weapon, t -> {
            if (left <= 0) {
                t.remove(KEY);
            } else {
                t.getCompound(KEY).putInt("hits", left);
            }
        });
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.mod_template.oil." + (kind == POISON ? "poison" : "fire")).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.mod_template.oil.how").withStyle(ChatFormatting.DARK_GRAY));
    }
}
