package com.example.mod_template.mining;

import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * The Jewelry mod's gem veins: what a practising miner breaks out of them comes graded — ★★, ★★★ more often the higher the
 * miner (5% + 0.4% a level, at most 35%) — and his polishing («Огранювання» perk) lifts it one grade more, so ★★★★ ruby or
 * topaz takes a miner's hand as the ore cores do. Soft: by block id, no dependency on the mod; anyone else gets plain stones.
 */
public final class GemVeins {

    private GemVeins() {
    }

    private static boolean vein(BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id.getNamespace().equals("jewelry") && id.getPath().endsWith("gem_vein");
    }

    public static List<ItemStack> grade(List<ItemStack> drops, BlockState state, @Nullable Entity breaker) {
        if (!(breaker instanceof ServerPlayer player) || player.isCreative() || drops.isEmpty() || !vein(state)
            || !ProfessionXp.practises(player, Profession.MINER)) {
            return drops;
        }
        float select = Math.min(0.35f, 0.05f + 0.004f * com.example.mod_template.unlock.Unlocks.effectiveLevel(player, Profession.MINER));
        for (ItemStack s : drops) {
            // only the raw stones: a silk-touched vein (the block item itself) is never graded
            if (s.isEmpty() || s.getItem() instanceof net.minecraft.world.item.BlockItem) {
                continue;
            }
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(s.getItem());
            if (id.getNamespace().equals("jewelry") && !id.getPath().endsWith("gem_vein") && !OreQuality.has(s)) {
                OreQuality.write(s, player.getRandom().nextFloat() < select ? OreQuality.SELECT : OreQuality.STANDARD);
            }
        }
        return drops;
    }
}
