package com.example.mod_template.cook;

import com.example.mod_template.farmer.CropCatalog;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.gather.DryingRackBlockEntity;
import com.example.mod_template.herb.HerbQuality;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The gatherer's dried plants as a cook's spices: the dish in the main hand, the dried plant in the other, Shift + use.
 * The dish's FloraFare buff lasts longer by the plant's stars ({@link #PERCENT}); it gets no effect of its own. One plant
 * seasons {@value #PORTIONS} portions, and a dish is seasoned once.
 */
public final class Seasoning {

    /** How much longer (percent) the buff lasts, by the plant's stars ★..★★★★. */
    public static final int[] PERCENT = {10, 15, 20, 25};
    public static final int PORTIONS = 4;

    private Seasoning() {
    }

    public static void init() {
        if (FabricLoader.getInstance().isModLoaded("florafare")) {
            UseItemCallback.EVENT.register(Seasoning::use);
        }
    }

    /** The extra time of a dish seasoned at this level (1..4 = the plant's stars; 0 none). */
    public static int percent(int level) {
        return level <= 0 ? 0 : PERCENT[Math.min(PERCENT.length, level) - 1];
    }

    /** Plants used up for this many portions. */
    public static int plantsFor(int portions) {
        return (portions + PORTIONS - 1) / PORTIONS;
    }

    /** A dish, not a raw crop, that FloraFare gives a timed buff for. */
    public static boolean isDish(ItemStack stack) {
        if (stack.isEmpty() || CropCatalog.itemTiers().containsKey(BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
            return false;
        }
        var buff = FloraFareStars.unscaled(stack);
        return buff != null && FloraFareStars.givesBuff(buff);
    }

    private static InteractionResultHolder<ItemStack> use(Player player, Level level, InteractionHand hand) {
        ItemStack dish = player.getItemInHand(hand);
        ItemStack plant = player.getOffhandItem();
        if (hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown() || player.isSpectator()
            || !DryingRackBlockEntity.isDried(plant) || !isDish(dish)) {
            return InteractionResultHolder.pass(dish);
        }
        if (player instanceof ServerPlayer sp) {
            season(sp, dish, plant);
        }
        return InteractionResultHolder.success(player.getItemInHand(hand));
    }

    /** Seasons as many of the held dishes as the held plants are enough for. Returns how many. */
    static int season(ServerPlayer p, ItemStack dish, ItemStack plant) {
        String no = !CookRules.isCook(p) ? "not_cook" : !CropQuality.isGraded(dish) ? "no_stars"
            : CookBonus.read(dish).spices() > 0 ? "already" : null;
        if (no != null) {
            p.displayClientMessage(Component.translatable("message.mod_template.season." + no).withStyle(ChatFormatting.YELLOW), true);
            return 0;
        }
        int n = Math.min(dish.getCount(), plant.getCount() * PORTIONS);
        int stars = HerbQuality.readFromStack(plant).level() + 1;
        ItemStack done = dish.copyWithCount(n);
        CookBonus.write(done, CookBonus.read(dish).withSpices(stars));
        plant.shrink(plantsFor(n));
        dish.shrink(n);
        if (dish.isEmpty()) {
            p.setItemInHand(InteractionHand.MAIN_HAND, done);
        } else if (!p.getInventory().add(done)) {
            p.drop(done, false);
        }
        p.level().playSound(null, p.blockPosition(), SoundEvents.SAND_PLACE, SoundSource.PLAYERS, 0.6f, 1.5f);
        p.displayClientMessage(Component.translatable("message.mod_template.season.done", n, percent(stars))
            .withStyle(ChatFormatting.GREEN), true);
        return n;
    }
}
