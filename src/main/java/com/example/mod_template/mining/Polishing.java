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
 * «Шліфування» (the Gemcutter's perk): a raw gem (a vein's core) polished on a grindstone becomes a grade better, once.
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
        if (PanFinds.precious(stack)) {
            return true;
        }
        // a Jewelry stone from a gem vein, graded by the miner and not cut yet
        return !(stack.getItem() instanceof net.minecraft.world.item.BlockItem) && OreQuality.has(stack) && !com.example.mod_template.jeweler.GemLink.isCut(stack)
            && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("jewelry");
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
            com.example.mod_template.profession.Refuse.talent(player, "message.mod_template.polish.locked", com.example.mod_template.profession.Profession.MINER, "faceting");
            return true;
        }
        if (polished(held) || OreQuality.read(held) == OreQuality.PURE) {
            player.displayClientMessage(Component.translatable("message.mod_template.polish.done_already"), true);
            return true;
        }
        int[] token = new int[1];
        ItemStack target = held;
        int itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(held.getItem());
        token[0] = CraftGame.start(player, pos, CraftGame.POLISH, 6, CraftGame.ease(Unlocks.effectiveLevel(player, Profession.MINER)),
            itemId, new CraftGame.Host() {
                @Override
                public void played(ServerPlayer p, int grade) {
                    finish(p, target, grade);
                }

                @Override
                public boolean waiting(int t) {
                    return !player.isRemoved() && t == token[0] && !target.isEmpty() && player.getInventory().contains(target);
                }
            });
        player.level().playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.55f, 1.25f);
        return true;
    }

    /** One gem of the stack is polished: upgrades +1 quality on grade 3 (or 50% on grade 2) without bricking failed tries! */
    static void finish(ServerPlayer player, ItemStack stack, int grade) {
        if (!stack.isEmpty() && !gem(stack)) {
            return; // not a raw stone (a vein block item, say): no grade, no XP
        }
        if (grade <= 0 || stack.isEmpty()) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.STONE_STEP, SoundSource.BLOCKS, 0.5f, 0.85f);
            return;
        }
        int cur = OreQuality.read(stack).level();
        boolean upgraded = cur < OreQuality.PURE.level() && (grade >= 3 || (grade == 2 && player.getRandom().nextBoolean()));
        if (!upgraded) {
            // the stone stays and may be tried again at once, so a failed try pays nothing
            player.level().playSound(null, player.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.65f, 0.78f);
            player.displayClientMessage(Component.translatable("message.mod_template.polish.failed")
                .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        ItemStack one = stack.copyWithCount(1);
        stack.shrink(1);
        int nextQ = Math.min(OreQuality.PURE.level(), cur + 1);
        OreQuality.write(one, OreQuality.of(nextQ));
        CustomData.update(DataComponents.CUSTOM_DATA, one, t -> t.putBoolean(POLISHED, true));
        if (!player.getInventory().add(one)) {
            player.drop(one, false);
        }
        ProfessionXp.award(player, Profession.MINER, 120 + 60 * grade);
        com.example.mod_template.profession.Deed.POLISHED.done(player);
        player.level().playSound(null, player.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.8f, 1.4f);
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.85f, 1.45f);
        player.displayClientMessage(Component.translatable("message.mod_template.polish.done",
            Component.translatable(OreQuality.of(nextQ).translationKey())).withStyle(ChatFormatting.AQUA), true);
    }
}
