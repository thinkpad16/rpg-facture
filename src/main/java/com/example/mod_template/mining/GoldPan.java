package com.example.mod_template.mining;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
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
 * nuggets, raw sunbrass, the river's own things ({@link PanFinds}) and (deeper in the miner's craft) glacite and gems.
 */
public final class GoldPan extends Item {

    /** Finds that carry stars. */
    public static final net.minecraft.tags.TagKey<Item> PAN_GRADED = net.minecraft.tags.TagKey.create(
        net.minecraft.core.registries.Registries.ITEM, com.example.mod_template.ModTemplate.id("graded_finds"));
    public static final int GRAINS = 24;
    public static final int SCOOPS = 6;

    public GoldPan(Properties properties) {
        super(properties);
    }

    static boolean washable(ItemStack stack) {
        return StationRecipes.taking(StationRecipe.Kind.PANNING, stack) != null;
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
            com.example.mod_template.profession.Refuse.profession(sp, "message.mod_template.pan.not_miner");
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
        int level = Unlocks.effectiveLevel(player, Profession.MINER);
        // everything this stuff can hold for a miner of this level; read before the scoops are taken away
        List<StationRecipe> finds = StationRecipes.of(StationRecipe.Kind.PANNING).stream().map(h -> h.value())
            .filter(f -> f.takes(gravel) && f.numbers().level() <= level).toList();
        int scoops = Math.min(SCOOPS, gravel.getCount());
        if (scoops <= 0) {
            return;
        }
        if (!player.getAbilities().instabuild) {
            gravel.shrink(scoops);
        }
        float k = grade >= 3 ? 1.25f : grade == 2 ? 1f : 0.65f;
        List<ItemStack> found = new ArrayList<>();
        var r = player.getRandom();
        for (int i = 0; i < scoops; i++) {
            for (StationRecipe find : finds) {
                if (r.nextFloat() < find.numbers().chance() * k) {
                    for (int n = find.result().getCount(); n > 0; n--) {
                        add(found, graded(find.result(), grade, r));
                    }
                }
            }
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

    /** One found thing; ores and stones that carry stars get them by the wash. */
    private static ItemStack graded(ItemStack find, int grade, net.minecraft.util.RandomSource rnd) {
        ItemStack s = find.copyWithCount(1);
        if (!s.is(PAN_GRADED)) {
            return s;
        }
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
