package com.example.mod_template.unlock;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.cook.StationHand;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Self-check of the unlocks in a running world (part of {@code -PfarmerSelfTest}): the table is filled and spread over
 * the steps, and the locks hold the way a player meets them — a locked dish does not come out of the crafting grid
 * or a smoker, a locked crop is not planted, and both work once the level is reached. Writes the whole table to
 * {@code run/mod_template/unlocks.txt}.
 */
public final class UnlockSelfTest {

    private UnlockSelfTest() {
    }

    public static String run(ServerLevel level, ServerPlayer player, BlockPos pos) {
        PlayerProfessions data = ProfessionService.get(player);
        int cookBefore = data.level(Profession.COOK);
        int farmBefore = data.level(Profession.FARMER);
        GameType mode = player.gameMode.getGameModeForPlayer();
        player.setGameMode(GameType.SURVIVAL);
        List<String> out = new ArrayList<>();
        boolean ok = true;
        try {
            Unlocks.Table t = Unlocks.SERVER;
            out.add(spread("dishes", t.dishes) + "; " + spread("crops", t.crops));
            out.add("bread " + t.dishLevel(Items.BREAD) + ", wheat seeds " + t.plantLevel(Items.WHEAT_SEEDS));
            ok &= t.dishes.size() > 50 && t.dishLevel(Items.BREAD) == 0 && t.plantLevel(Items.WHEAT_SEEDS) == 0;
            writeReport(t);

            // the crafting grid
            RecipeHolder<?> shapeless = null;
            for (RecipeHolder<?> h : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
                if (h.value() instanceof ShapelessRecipe r && r.getIngredients().size() <= 9
                    && t.dishLevel(r.getResultItem(level.registryAccess()).getItem()) >= 30
                    && r.getIngredients().stream().allMatch(i -> i.getItems().length > 0)) {
                    shapeless = h;
                    break;
                }
            }
            if (shapeless != null) {
                ItemStack dish = shapeless.value().getResultItem(level.registryAccess());
                int need = t.dishLevel(dish.getItem());
                ItemStack low = craft(level, player, data, pos, (ShapelessRecipe) shapeless.value(), need - 1);
                ItemStack high = craft(level, player, data, pos, (ShapelessRecipe) shapeless.value(), need);
                boolean grid = low.isEmpty() && high.is(dish.getItem());
                ok &= grid;
                out.add("grid " + key(dish.getItem()) + " (cook " + need + "): at " + (need - 1) + " → "
                    + (low.isEmpty() ? "nothing" : key(low.getItem())) + ", at " + need + " → "
                    + (high.isEmpty() ? "nothing" : key(high.getItem())) + (grid ? " ok" : " FAIL"));
            } else {
                out.add("grid: no shapeless recipe of a locked dish to try");
            }

            // planting
            Item seed = null;
            for (Map.Entry<ResourceLocation, Integer> e : t.plants.entrySet()) {
                Item item = BuiltInRegistries.ITEM.get(e.getKey());
                if (e.getValue() >= 30 && item instanceof BlockItem bi && bi.getBlock() instanceof CropBlock) {
                    seed = item;
                    break;
                }
            }
            if (seed != null) {
                int need = t.plantLevel(seed);
                boolean lowPlanted = plant(level, player, data, pos.offset(4, 0, 0), seed, need - 1);
                boolean highPlanted = plant(level, player, data, pos.offset(5, 0, 0), seed, need);
                boolean wheat = plantAsNobody(level, player, data, pos.offset(6, 0, 0));
                boolean planting = !lowPlanted && highPlanted && wheat;
                ok &= planting;
                out.add("planting " + key(seed) + " (farmer " + need + "): at " + (need - 1) + " " + lowPlanted + ", at " + need + " "
                    + highPlanted + "; wheat by a non-farmer " + wheat + (planting ? " ok" : " FAIL"));
            } else {
                out.add("planting: no locked seed to try");
            }

            // a smoker or furnace keeps to the level of whoever last opened it
            RecipeHolder<?> smoke = null;
            for (RecipeType<?> type : List.of(RecipeType.SMOKING, RecipeType.SMELTING)) {
                for (RecipeHolder<?> h : level.getRecipeManager().getRecipes()) {
                    if (h.value().getType() == type && t.dishLevel(h.value().getResultItem(level.registryAccess()).getItem()) >= 10
                        && !h.value().getIngredients().isEmpty() && h.value().getIngredients().get(0).getItems().length > 0) {
                        smoke = h;
                        break;
                    }
                }
                if (smoke != null) {
                    break;
                }
            }
            if (smoke != null) {
                ItemStack dish = smoke.value().getResultItem(level.registryAccess());
                int need = t.dishLevel(dish.getItem());
                Block oven = smoke.value().getType() == RecipeType.SMOKING ? Blocks.SMOKER : Blocks.FURNACE;
                Ingredient in = smoke.value().getIngredients().get(0);
                int low = bake(level, pos.offset(0, 0, 3), oven, in.getItems()[0], need - 1);
                int high = bake(level, pos.offset(0, 0, 3), oven, in.getItems()[0], need);
                boolean ovenOk = low == 0 && high > 0;
                ok &= ovenOk;
                out.add(key(oven.asItem()) + " " + key(dish.getItem()) + " (cook " + need + "): opened by cook " + (need - 1) + " → "
                    + low + ", by cook " + need + " → " + high + (ovenOk ? " ok" : " FAIL"));
            }

            // what the level-up line says
            int cookOpenings = 0;
            for (int l = 1; l <= Profession.MAX_LEVEL; l++) {
                cookOpenings += t.openingAt(Profession.COOK, l);
            }
            out.add("cook levels 1–100 open " + cookOpenings + " dishes");
        } catch (RuntimeException e) {
            ModTemplate.LOGGER.warn("Unlock self-test threw", e);
            out.add("threw " + e);
            ok = false;
        } finally {
            data.setLevel(Profession.COOK, cookBefore);
            data.setLevel(Profession.FARMER, farmBefore);
            player.setGameMode(mode);
            player.getInventory().clearContent();
        }
        return String.join("; ", out) + (ok ? " (ok)" : " (FAIL)");
    }

    private static ItemStack craft(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos pos,
                                   ShapelessRecipe recipe, int cookLevel) {
        setLevel(data, Profession.COOK, cookLevel);
        CraftingMenu menu = new CraftingMenu(0, player.getInventory(), ContainerLevelAccess.create(level, pos));
        List<Ingredient> ings = recipe.getIngredients();
        for (int i = 0; i < ings.size(); i++) {
            menu.getSlot(i + 1).set(ings.get(i).getItems()[0].copyWithCount(1));
        }
        ItemStack result = menu.getSlot(0).getItem().copy();
        for (int i = 1; i <= 9; i++) {
            menu.getSlot(i).set(ItemStack.EMPTY);
        }
        menu.removed(player);
        player.getInventory().clearContent();
        return result;
    }

    private static boolean plant(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos pos, Item seed,
                                 int farmLevel) {
        setLevel(data, Profession.FARMER, farmLevel);
        return placeOnFarmland(level, player, pos, seed);
    }

    /** Wheat by a player without the farmer profession: field crops are open to everyone. */
    private static boolean plantAsNobody(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos pos) {
        boolean was = data.isChosen(Profession.FARMER);
        int lvl = data.level(Profession.FARMER);
        if (was) {
            data.abandon(Profession.FARMER);
        }
        boolean planted = placeOnFarmland(level, player, pos, Items.WHEAT_SEEDS);
        if (was) {
            data.choose(Profession.FARMER);
            data.setLevel(Profession.FARMER, lvl);
        }
        return planted;
    }

    private static boolean placeOnFarmland(ServerLevel level, ServerPlayer player, BlockPos pos, Item seed) {
        level.setBlock(pos.below(), Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        ItemStack stack = new ItemStack(seed, 4);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0, 0.5, 0), Direction.UP, pos.below(), false);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        boolean planted = !level.getBlockState(pos).isAir();
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return planted;
    }

    /** Puts the food in an oven last opened by a cook of this level, burns it a while, returns what came out. */
    private static int bake(ServerLevel level, BlockPos pos, Block oven, ItemStack raw, int cookLevel) {
        level.setBlock(pos, oven.defaultBlockState(), Block.UPDATE_ALL);
        AbstractFurnaceBlockEntity be = (AbstractFurnaceBlockEntity) level.getBlockEntity(pos);
        be.setAttached(StationHand.HAND_LEVEL, cookLevel);
        be.setItem(0, raw.copyWithCount(1));
        be.setItem(1, new ItemStack(Items.COAL));
        for (int i = 0; i < 450; i++) {
            AbstractFurnaceBlockEntity.serverTick(level, pos, level.getBlockState(pos), be);
        }
        int made = be.getItem(2).getCount();
        be.clearContent();
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        return made;
    }

    private static void setLevel(PlayerProfessions data, Profession p, int level) {
        if (!data.isChosen(p)) {
            data.choose(p);
        }
        data.setLevel(p, Math.max(0, level));
    }

    private static String spread(String what, Map<ResourceLocation, Integer> map) {
        TreeMap<Integer, Integer> by = new TreeMap<>();
        map.values().forEach(l -> by.merge(l, 1, Integer::sum));
        return what + " " + map.size() + " " + by;
    }

    private static void writeReport(Unlocks.Table t) {
        List<String> lines = new ArrayList<>();
        lines.add("# level\tdish (cook)");
        t.dishes.entrySet().stream().sorted(Map.Entry.<ResourceLocation, Integer>comparingByValue()
                .thenComparing(e -> e.getKey().toString()))
            .forEach(e -> lines.add(e.getValue() + "\t" + e.getKey()));
        lines.add("");
        lines.add("# level\tcrop block (farmer)");
        t.cropBlocks.entrySet().stream().sorted(Comparator.<Map.Entry<Block, Integer>>comparingInt(Map.Entry::getValue)
                .thenComparing(e -> BuiltInRegistries.BLOCK.getKey(e.getKey()).toString()))
            .forEach(e -> lines.add(e.getValue() + "\t" + BuiltInRegistries.BLOCK.getKey(e.getKey())));
        lines.add("");
        lines.add("# level\tplanting item (farmer)");
        t.plants.entrySet().stream().sorted(Map.Entry.<ResourceLocation, Integer>comparingByValue()
                .thenComparing(e -> e.getKey().toString()))
            .forEach(e -> lines.add(e.getValue() + "\t" + e.getKey()));
        Path file = FabricLoader.getInstance().getGameDir().resolve(ModTemplate.MOD_ID).resolve("unlocks.txt");
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, lines);
        } catch (IOException e) {
            ModTemplate.LOGGER.warn("Could not write the unlock report", e);
        }
    }

    private static String key(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }
}
