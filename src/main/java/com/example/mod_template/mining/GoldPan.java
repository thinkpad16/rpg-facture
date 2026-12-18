package com.example.mod_template.mining;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.unlock.Unlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * The gold pan («Промивний лоток»). Stand in water with gravel or sand in the other hand and use it: «Промивання» —
 * grains slide toward the rim, catch each before it washes out. Up to eight scoops are washed at once into flint,
 * nuggets, raw sunbrass and (deeper in the miner's craft) glacite and gems.
 */
public final class GoldPan extends Item {

    public static final int GRAINS = 12;
    public static final int SCOOPS = 6;

    public GoldPan(Properties properties) {
        super(properties);
    }

    static boolean washable(ItemStack stack) {
        return stack.is(Items.GRAVEL) || stack.is(Items.SAND) || stack.is(Items.RED_SAND);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack pan = player.getItemInHand(hand);
        InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        if (level.isClientSide) {
            return InteractionResultHolder.success(pan);
        }
        ServerPlayer sp = (ServerPlayer) player;
        if (!level.getFluidState(player.blockPosition()).is(FluidTags.WATER)) {
            sp.displayClientMessage(Component.translatable("message.mod_template.pan.water"), true);
            return InteractionResultHolder.fail(pan);
        }
        if (!washable(player.getItemInHand(other))) {
            sp.displayClientMessage(Component.translatable("message.mod_template.pan.gravel"), true);
            return InteractionResultHolder.fail(pan);
        }
        if (!player.getAbilities().instabuild && !ProfessionXp.practises(sp, Profession.MINER)) {
            sp.displayClientMessage(Component.translatable("message.mod_template.pan.not_miner"), true);
            return InteractionResultHolder.fail(pan);
        }
        int level0 = Unlocks.effectiveLevel(sp, Profession.MINER);
        int[] token = new int[1];
        token[0] = CraftGame.start(sp, player.blockPosition(), CraftGame.PAN, GRAINS, CraftGame.ease(level0), 0xD8C38A,
            new CraftGame.Host() {
                @Override
                public void played(ServerPlayer p, int grade) {
                    wash(p, other, grade);
                }

                @Override
                public boolean waiting(int t) {
                    return !sp.isRemoved() && t == token[0]
                        && sp.getItemInHand(hand).getItem() instanceof GoldPan && washable(sp.getItemInHand(other));
                }
            });
        level.playSound(null, player.blockPosition(), SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 0.6f, 1.3f);
        return InteractionResultHolder.consume(pan);
    }

    /** What a washed pan gives, for each scoop and the grade (grade 0 = cancelled -> safe abort, zero exploit!). */
    static void wash(ServerPlayer player, InteractionHand other, int grade) {
        if (grade <= 0) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.45f, 0.9f);
            player.displayClientMessage(Component.translatable("message.mod_template.pan.cancelled").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        ItemStack gravel = player.getItemInHand(other);
        int scoops = Math.min(SCOOPS, gravel.getCount());
        if (scoops <= 0) {
            return;
        }
        if (!player.getAbilities().instabuild) {
            gravel.shrink(scoops);
        }
        int level = Unlocks.effectiveLevel(player, Profession.MINER);
        float k = grade >= 3 ? 1.25f : grade == 2 ? 1f : 0.65f;
        List<ItemStack> found = new ArrayList<>();
        var r = player.getRandom();
        for (int i = 0; i < scoops; i++) {
            if (r.nextFloat() < 0.16f * k) add(found, new ItemStack(Items.FLINT));
            if (r.nextFloat() < 0.08f * k) add(found, new ItemStack(Items.IRON_NUGGET));
            if (r.nextFloat() < 0.04f * k) add(found, new ItemStack(Items.GOLD_NUGGET));
            if (r.nextFloat() < 0.018f * k) add(found, graded(ModItems.rawFor(RpgOreTier.SUNBRASS), grade, r));
            if (level >= 10 && r.nextFloat() < 0.0085f * k) add(found, graded(ModItems.rawFor(RpgOreTier.GLACITE), grade, r));
            if (level >= 30 && r.nextFloat() < 0.0028f * k) add(found, graded(ModItems.coreFor(RpgOreTier.SUNBRASS), grade, r));
            if (level >= 30 && r.nextFloat() < 0.0022f * k) add(found, new ItemStack(Items.EMERALD));
            if (level >= 30 && r.nextFloat() < 0.0012f * k) add(found, new ItemStack(Items.DIAMOND));
        }
        ItemStack pan = player.getItemInHand(other == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!player.getAbilities().instabuild && !Mining.spareTool(player)) {
            pan.hurtAndBreak(1, player, other == InteractionHand.MAIN_HAND ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND);
        }
        for (ItemStack s : found) {
            if (!player.getInventory().add(s)) {
                player.drop(s, false);
            }
        }
        MiningContent.panned(player, scoops, grade);
        player.level().playSound(null, player.blockPosition(), grade >= 2 ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.GRAVEL_BREAK,
            SoundSource.PLAYERS, 0.8f, 1.2f);
        int n = found.stream().mapToInt(ItemStack::getCount).sum();
        player.displayClientMessage(Component.translatable("message.mod_template.pan.done", scoops, n)
            .withStyle(grade >= 2 ? ChatFormatting.GOLD : ChatFormatting.GRAY), true);
    }

    private static ItemStack graded(Item item, int grade, net.minecraft.util.RandomSource rnd) {
        ItemStack s = new ItemStack(item);
        OreQuality q = grade >= 3
            ? (rnd.nextFloat() < 0.12f ? OreQuality.SELECT : OreQuality.STANDARD)
            : grade == 2 ? OreQuality.STANDARD : OreQuality.FRACTURED;
        OreQuality.write(s, q);
        return s;
    }

    private static void add(List<ItemStack> list, ItemStack s) {
        for (ItemStack o : list) {
            if (ItemStack.isSameItemSameComponents(o, s) && o.getCount() < o.getMaxStackSize()) {
                o.grow(1);
                return;
            }
        }
        list.add(s);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.mod_template.gold_pan").withStyle(ChatFormatting.GRAY));
    }
}
