package com.example.mod_template.mining;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.unlock.Unlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * «Огранка» (the Gemcutter's perk): a raw gem (a vein's core) polished on a grindstone becomes a grade better, once.
 * The game is «Шліфування»: rings close on the gem's facets, touch each as it meets its mark.
 */
public final class Polishing {

    public static final String POLISHED = "mod_template_polished";

    private Polishing() {
    }

    public static boolean gem(ItemStack stack) {
        for (RpgOreTier t : RpgOreTier.values()) {
            if (stack.is(ModItems.coreFor(t))) {
                return true;
            }
        }
        return false;
    }

    public static boolean polished(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && !data.isEmpty() && data.copyTag().getBoolean(POLISHED);
    }

    static boolean start(ServerPlayer player, InteractionHand hand, BlockPos pos) {
        ItemStack held = player.getItemInHand(hand);
        if (!gem(held)) {
            return false;
        }
        if (!player.getAbilities().instabuild && Mining.rank(player, "faceting") <= 0) {
            player.displayClientMessage(Component.translatable("message.mod_template.polish.locked"), true);
            return true;
        }
        if (polished(held) || OreQuality.read(held) == OreQuality.PURE) {
            player.displayClientMessage(Component.translatable("message.mod_template.polish.done_already"), true);
            return true;
        }
        int[] token = new int[1];
        ItemStack target = held;
        token[0] = CraftGame.start(player, pos, CraftGame.POLISH, 6, CraftGame.ease(Unlocks.effectiveLevel(player, Profession.MINER)),
            0x8FE0FF, new CraftGame.Host() {
                @Override
                public void played(ServerPlayer p, int grade) {
                    finish(p, target, grade);
                }

                @Override
                public boolean waiting(int t) {
                    return t == token[0] && !target.isEmpty() && player.getInventory().contains(target);
                }
            });
        return true;
    }

    /** One gem of the stack is polished: a step better for a good grade (a great one always, a good one half the time). */
    static void finish(ServerPlayer player, ItemStack stack, int grade) {
        ItemStack one = stack.copyWithCount(1);
        stack.shrink(1);
        int q = OreQuality.read(one).level();
        if (grade >= 3 || grade == 2 && player.getRandom().nextBoolean()) {
            q++;
        }
        OreQuality.write(one, OreQuality.of(q));
        CustomData.update(DataComponents.CUSTOM_DATA, one, t -> t.putBoolean(POLISHED, true));
        if (!player.getInventory().add(one)) {
            player.drop(one, false);
        }
        ProfessionXp.award(player, Profession.MINER, 3 + 2 * grade);
        player.level().playSound(null, player.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.8f, 1.4f);
        player.displayClientMessage(Component.translatable("message.mod_template.polish.done",
            Component.translatable(OreQuality.of(q).translationKey())).withStyle(ChatFormatting.AQUA), true);
    }
}
