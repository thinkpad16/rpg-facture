package com.example.mod_template.gather;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.cook.CookRules;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.unlock.Unlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Wild plants of the pack in the gatherer's hands. Wild-only flora (the farmer cannot plant it) comes as a frequent drop
 * (+1 at 50%, +1 more at 25%) with stars by the gatherer's level; wild crops the farmer does grow give produce up to two
 * stars (three, rarely, from level 40) and never starred seeds, so the farmer plants them as usual. The blocks are listed
 * in the block tags {@code mod_template:gather/wild_only} and {@code gather/wild_crops}; items to star beyond food and
 * cook ingredients go in the item tag {@code mod_template:gather/rated}. Anyone but a practising gatherer gets vanilla drops.
 */
public final class WildForage {

    public static final TagKey<Block> WILD_ONLY = TagKey.create(Registries.BLOCK, ModTemplate.id("gather/wild_only"));
    public static final TagKey<Block> WILD_CROPS = TagKey.create(Registries.BLOCK, ModTemplate.id("gather/wild_crops"));
    public static final TagKey<Item> RATED = TagKey.create(Registries.ITEM, ModTemplate.id("gather/rated"));

    public static final int XP_WILD_ONLY = 16;
    public static final int XP_WILD_CROP = 10;

    private WildForage() {
    }

    /**
     * Wild plants a player put down themselves (chunk positions): breaking them gives plain drops, so a flower placed and
     * broken again is no endless source of picks and experience.
     */
    public static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<List<Long>> PLACED =
        net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry.create(ModTemplate.id("wild_placed"),
            b -> b.persistent(com.mojang.serialization.Codec.LONG.listOf()));

    public static void init() {
        // touching the class registers the attachment
    }

    /** A block was placed by a player: a wild plant remembers it was not wild. */
    public static void placed(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(WILD_ONLY) && !state.is(WILD_CROPS)
            && !state.is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags.ORES)) {
            return;
        }
        var chunk = level.getChunkAt(pos);
        List<Long> list = new ArrayList<>(chunk.getAttachedOrElse(PLACED, List.of()));
        if (!list.contains(pos.asLong())) {
            list.add(pos.asLong());
            chunk.setAttached(PLACED, list);
            chunk.setUnsaved(true);
        }
    }

    /** Whether the plant or ore here was put down by a player (and forget it: it is being broken). */
    public static boolean takePlaced(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos) {
        var chunk = level.getChunkAt(pos);
        List<Long> list = chunk.getAttached(PLACED);
        if (list == null || !list.contains(pos.asLong())) {
            return false;
        }
        List<Long> left = new ArrayList<>(list);
        left.remove(pos.asLong());
        if (left.isEmpty()) {
            chunk.removeAttached(PLACED);
        } else {
            chunk.setAttached(PLACED, left);
        }
        chunk.setUnsaved(true);
        return true;
    }

    /** Hook for {@code Block.getDrops} with a breaker. Returns the same list when nothing applies. */
    public static List<ItemStack> onDrops(List<ItemStack> drops, BlockState state, net.minecraft.server.level.ServerLevel world,
                                          net.minecraft.core.BlockPos pos, @Nullable Entity breaker) {
        if ((state.is(WILD_ONLY) || state.is(WILD_CROPS)) && takePlaced(world, pos)) {
            return drops;
        }
        if (drops.isEmpty() || !(breaker instanceof ServerPlayer sp) || sp.isCreative()) {
            return drops;
        }
        boolean wild = state.is(WILD_ONLY);
        boolean crop = !wild && state.is(WILD_CROPS);
        if (!wild && !crop || !ProfessionXp.practises(sp, Profession.GATHERER)) {
            return drops;
        }
        int level = Unlocks.effectiveLevel(sp, Profession.GATHERER);
        RandomSource rnd = sp.getRandom();
        List<ItemStack> out = new ArrayList<>(drops.size() + 2);
        boolean touched = false;
        for (ItemStack s : drops) {
            out.add(s);
            if (s.isEmpty() || isSapling(s) || isSeed(s)) {
                continue;
            }
            int extra = wild ? (rnd.nextFloat() < 0.5f ? 1 + (rnd.nextFloat() < 0.5f ? 1 : 0) : 0)
                : (rnd.nextFloat() < 0.25f ? 1 : 0);
            boolean rated = rated(s, wild);
            int stars = rated ? rollStars(rnd, level, wild) : 0;
            if (rated && !CropQuality.isGraded(s)) {
                CropQuality.writeToStack(s, CropQuality.byLevel(stars));
            }
            for (int i = 0; i < extra; i++) {
                ItemStack c = s.copyWithCount(1);
                if (rated) {
                    CropQuality.writeToStack(c, CropQuality.byLevel(rollStars(rnd, level, wild)));
                }
                out.add(c);
            }
            touched = true;
        }
        if (touched) {
            ProfessionXp.award(sp, Profession.GATHERER, wild ? XP_WILD_ONLY : XP_WILD_CROP);
        }
        return out;
    }

    /** The stars of one wild pick: wild-only caps by level (1/2/3/4), wild crops at two, three rarely from level 40. */
    public static int rollStars(RandomSource rnd, int level, boolean wildOnly) {
        int cap;
        if (wildOnly) {
            cap = level >= 60 ? 4 : level >= 30 ? 3 : level >= 1 ? 2 : 1;
            return rnd.nextFloat() < 0.7f ? cap : Math.max(1, cap - 1);
        }
        if (level >= 40 && rnd.nextFloat() < 0.10f) {
            return 3;
        }
        cap = level >= 1 ? 2 : 1;
        return rnd.nextFloat() < 0.7f ? cap : Math.max(1, cap - 1);
    }

    private static boolean rated(ItemStack s, boolean wildOnly) {
        if (s.is(RATED)) {
            return true;
        }
        if (!CookRules.isRated(s)) {
            return false;
        }
        if (!(s.getItem() instanceof BlockItem)) {
            return true;
        }
        // an edible harvest that happens to be a block item (carrot, potato, beetroot, onion, tomato) is graded; plain
        // plantable things (flowers, mushrooms, crop blocks) are not, unless listed in the RATED tag
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(s.getItem());
        return s.has(net.minecraft.core.component.DataComponents.FOOD)
            || com.example.mod_template.farmer.CropCatalog.itemTiers().containsKey(id)
            || s.is(CookRules.INGREDIENTS) && !s.is(net.minecraft.tags.ItemTags.FLOWERS) && !id.getPath().contains("mushroom");
    }

    /** Saplings are never starred: the sapling tag, or an id that says so. */
    private static boolean isSapling(ItemStack s) {
        return s.is(net.minecraft.tags.ItemTags.SAPLINGS) || BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().contains("sapling");
    }

    /**
     * Seeds are never starred: the seed tag ({@code c:seeds}), an id that says seed, or the wild plant's own block item
     * (a duplicate of the plant is not a harvest). Edible block items such as carrots and potatoes are not seeds.
     */
    private static boolean isSeed(ItemStack s) {
        if (s.is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags.SEEDS)) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(s.getItem());
        String path = id.getPath();
        if (path.contains("seed") || path.contains("spore")) {
            return true;
        }
        return s.getItem() instanceof BlockItem bi && bi.getBlock().defaultBlockState().is(WILD_CROPS);
    }

    private static int count(TagKey<Block> tag) {
        return BuiltInRegistries.BLOCK.getTag(tag).map(HolderSet::size).orElse(0);
    }

    /** One-line self check for the test harness. */
    public static String selfTest(ServerLevel level, ServerPlayer player) {
        int only = count(WILD_ONLY);
        int crops = count(WILD_CROPS);
        RandomSource rnd = RandomSource.create(7);
        boolean ok = only > 0 && crops > 0;
        for (int i = 0; i < 200; i++) {
            int a = rollStars(rnd, 60, true);
            int b = rollStars(rnd, 10, false);
            int c = rollStars(rnd, 70, false);
            ok &= a >= 3 && a <= 4 && b >= 1 && b <= 2 && c >= 1 && c <= 3;
            ok &= rollStars(rnd, 30, true) <= 3 && rollStars(rnd, 5, true) <= 2;
        }
        return "WildForage wild_only=" + only + " wild_crops=" + crops + (ok ? " ok" : " FAIL");
    }
}
