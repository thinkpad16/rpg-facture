package com.example.mod_template.cook;

import com.example.mod_template.farmer.CropQuality;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.tend1tnuy.florafare.api.FlorafareAPI;
import net.tend1tnuy.florafare.food.FoodBuffData;
import vectorwing.farmersdelight.common.block.entity.CookingPotBlockEntity;
import vectorwing.farmersdelight.common.block.entity.CuttingBoardBlockEntity;
import vectorwing.farmersdelight.common.crafting.CookingPotRecipe;

/** The parts of the cook self-test that need FloraFare and Farmer's Delight; called only when they are loaded. */
final class CookSelfTestCompat {

    private CookSelfTestCompat() {
    }

    static String floraFare(ServerPlayer player) {
        // FloraFare's own buff, then what a plain stack gives (10% of the strength, 20% of the time) and ★★★★ (all of it)
        FoodBuffData plain = FloraFareStars.unscaled(new ItemStack(Items.COOKED_BEEF));
        FoodBuffData given = FlorafareAPI.getBuffData(new ItemStack(Items.COOKED_BEEF));
        FoodBuffData four = FlorafareAPI.getBuffData(CookSelfTest.starred(Items.COOKED_BEEF, 1, 4));
        if (plain == null || given == null || four == null) {
            return "no buff for cooked beef (FAIL)";
        }
        boolean small = Math.abs(given.duration() - plain.duration() * 0.2) <= 1 && given.healthBonus() < plain.healthBonus() * 0.25 + 0.01;
        boolean ok = small && four.duration() == plain.duration() && Math.abs(four.healthBonus() - plain.healthBonus()) < 0.01;
        String line = "cooked beef buff " + plain.duration() + "t/" + plain.healthBonus() + "hp, plain "
            + given.duration() + "t/" + given.healthBonus() + "hp" + (small ? "" : " (FAIL)") + " → ★★★★ " + four.duration() + "t/" + four.healthBonus() + "hp";
        // a drink from the pack's own food data (falleneden_food), when the world has it
        ItemStack beer = CookSelfTest.item("brewinandchewin:beer");
        FoodBuffData beerPlain = beer.isEmpty() ? null : FloraFareStars.unscaled(beer);
        if (beerPlain != null) {
            ItemStack two = beer.copy();
            CropQuality.writeToStack(two, CropQuality.TWO_STARS);
            FoodBuffData beerTwo = FlorafareAPI.getBuffData(two);
            double a0 = beerPlain.attributes().isEmpty() ? 0 : beerPlain.attributes().get(0).amount();
            double a2 = beerPlain.attributes().isEmpty() ? 0 : beerTwo.attributes().get(0).amount();
            boolean beerOk = Math.abs(beerTwo.duration() - beerPlain.duration() * 0.65) <= 1 && Math.abs(a2 - a0 * 0.5) < 1e-6;
            ok &= beerOk;
            line += "; pack beer " + beerPlain.duration() + "t, " + beerPlain.attributes().size() + " attributes (first "
                + a0 + ") → ★★ " + beerTwo.duration() + "t (first " + a2 + ")";
        } else {
            line += "; pack food data not loaded";
        }
        String bread = breadEaten(player);
        ok &= bread.endsWith("ok");
        line += "; " + bread;
        return line + " " + (ok ? "ok" : "FAIL");
    }

    /** The player eats bread of plain wheat (a fifth of the time) and then ★ bread (two fifths). */
    private static String breadEaten(ServerPlayer player) {
        FoodBuffData base = FloraFareStars.unscaled(new ItemStack(Items.BREAD));
        if (base == null || !FloraFareStars.givesBuff(base)) {
            return "bread has no buff in FloraFare's data, skipped ok";
        }
        if (!(player instanceof net.tend1tnuy.florafare.component.IFoodComponentProvider p)) {
            return "bread: no FloraFare food component (FAIL)";
        }
        var food = p.florafare$getFoodComponent();
        food.clearAllBuffs();
        ItemStack plain = new ItemStack(Items.BREAD);
        player.eat(player.level(), plain, plain.get(net.minecraft.core.component.DataComponents.FOOD));
        int afterPlain = food.getActiveBuffs().size();
        int plainDuration = afterPlain == 0 ? 0 : food.getActiveBuffs().get(0).getInitialDuration();
        food.clearAllBuffs();
        ItemStack one = CookSelfTest.starred(Items.BREAD, 1, 1);
        player.eat(player.level(), one, one.get(net.minecraft.core.component.DataComponents.FOOD));
        int afterOne = food.getActiveBuffs().size();
        int oneDuration = afterOne == 0 ? 0 : food.getActiveBuffs().get(0).getInitialDuration();
        food.clearAllBuffs();
        boolean ok = afterPlain == 1 && Math.abs(plainDuration - base.duration() * 0.2) <= 1 && afterOne == 1 && Math.abs(oneDuration - base.duration() * 0.4) <= 1;
        return "eaten: plain bread " + afterPlain + " buff " + plainDuration + "t, ★ bread " + afterOne + " buff " + oneDuration + "t (base "
            + base.duration() + "t) " + (ok ? "ok" : "FAIL");
    }

    /** «Гострий ніж», «Чистий казан», «Похідна кухня», «Великий казан» at a real pot and board. */
    static void potTalents(com.example.mod_template.profession.TalentProbe t, ServerLevel level, ServerPlayer p, BlockPos at) {
        t.chance("sharp_blade", 3, 0, 30, 2000, () -> {
            ItemStack piece = new ItemStack(Items.COOKED_BEEF);
            PotCooking.cut(CookSelfTest.starred(Items.BEEF, 1, 2), p, () -> {
                CarryWork.produced(piece);
                return true;
            });
            return piece.getCount() == 2;
        });
        level.setBlock(at, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("farmersdelight:cooking_pot")).defaultBlockState(),
            Block.UPDATE_CLIENTS);
        CookingPotBlockEntity pot = (CookingPotBlockEntity) level.getBlockEntity(at);
        StationHand.own(pot, p);
        t.chance("clean_cauldron", 2, 0, 20, 4000, () -> PotCooking.extraCookTicks(pot) == 1);
        t.chance("field_kitchen", 2, 0, 30, 4000, () -> PotCooking.extraCookTicks(pot) == 1);
        t.chance("big_pot", 3, 0, 45, 600, () -> {
            pot.getInventory().setStackInSlot(0, CookSelfTest.starred(Items.CARROT, 1, 2));
            pot.getInventory().setStackInSlot(1, CookSelfTest.starred(Items.POTATO, 1, 2));
            pot.getInventory().setStackInSlot(PotCooking.MEAL_SLOT, PotCooking.meal(pot, new ItemStack(Items.COOKED_BEEF)));
            PotCooking.cooked(pot);
            return pot.getInventory().getStackInSlot(PotCooking.MEAL_SLOT).getCount() == 2;
        });
        pot.getInventory().setStackInSlot(PotCooking.MEAL_SLOT, ItemStack.EMPTY);
        pot.getInventory().setStackInSlot(0, ItemStack.EMPTY);
        pot.getInventory().setStackInSlot(1, ItemStack.EMPTY);
        level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** «Бенкет лицарів» and «Пісня столу»: a whole meal of this cook, by any synergy the pack's foods can make. */
    /** Seasoning: one plant for four portions, more time by the plant's stars, once; and dishes of two makers in one stack. */
    static void spices(com.example.mod_template.profession.TalentProbe t, ServerPlayer p) {
        List<ItemStack> kept = new ArrayList<>();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            kept.add(p.getInventory().getItem(i).copy());
        }
        ItemStack dish = CookSelfTest.starred(Items.COOKED_BEEF, 6, 3);
        int before = FlorafareAPI.getBuffData(dish).duration();
        for (int stars = 1; stars <= 4; stars++) {
            ItemStack plant = new ItemStack(com.example.mod_template.gather.GatherKind.HERB.drop(0), 3);
            com.example.mod_template.herb.HerbQuality.writeToStack(plant, com.example.mod_template.herb.HerbQuality.byLevel(stars - 1));
            ItemStack six = dish.copy();
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, six);
            int n = Seasoning.season(p, six, plant);
            ItemStack done = p.getMainHandItem();
            t.is("spices ★" + stars, FlorafareAPI.getBuffData(done).duration(), before * (1 + Seasoning.PERCENT[stars - 1] / 100.0), 1.5);
            t.ok("spices", "6 portions took 2 plants", n == 6 && done.getCount() == 6 && plant.getCount() == 1);
            t.ok("spices", "not twice", Seasoning.season(p, done, plant) == 0 && plant.getCount() == 1);
        }
        ItemStack mine = CookSelfTest.starred(Items.COOKED_BEEF, 1, 4);
        ItemStack theirs = mine.copy();
        ItemStack weaker = CookSelfTest.starred(Items.COOKED_BEEF, 1, 3);
        com.example.mod_template.craft.MadeBy.sign(mine, "A");
        com.example.mod_template.craft.MadeBy.sign(theirs, "B");
        com.example.mod_template.craft.MadeBy.sign(weaker, "A");
        p.getInventory().clearContent();
        p.getInventory().add(mine.copy());
        p.getInventory().add(theirs.copy());
        t.ok("maker", "two makers' dishes make one stack", p.getInventory().getItem(0).getCount() == 2);
        t.ok("maker", "another quality does not", !ItemStack.isSameItemSameComponents(mine, weaker));
        var ops = p.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        ItemStack read = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, theirs).getOrThrow()).getOrThrow();
        t.ok("maker", "the name is saved", com.example.mod_template.craft.MadeBy.nameOf(read).equals("B"));
        for (int i = 0; i < kept.size(); i++) {
            p.getInventory().setItem(i, kept.get(i));
        }
    }

    static void synergyTalents(com.example.mod_template.profession.TalentProbe t, ServerPlayer p) {
        var food = ((net.tend1tnuy.florafare.component.IFoodComponentProvider) p).florafare$getFoodComponent();
        for (var synergy : net.tend1tnuy.florafare.food.FoodSynergyManager.getAllSynergies()) {
            if (synergy.requirements().isEmpty()
                || synergy.requirements().size() > net.tend1tnuy.florafare.component.PlayerFoodComponent.getMaxBuffSlots()) {
                continue;
            }
            List<ItemStack> meal = new ArrayList<>();
            for (String need : synergy.requirements()) {
                for (var item : BuiltInRegistries.ITEM) {
                    ItemStack dish = CookSelfTest.starred(item, 1, 3);
                    FoodBuffData buff = dish.has(net.minecraft.core.component.DataComponents.FOOD) ? FlorafareAPI.getBuffData(dish) : null;
                    if (buff != null && meal.stream().noneMatch(m -> m.is(item)) && net.tend1tnuy.florafare.component.PlayerFoodComponent
                        .satisfiesRequirement(new net.tend1tnuy.florafare.component.ActiveFoodBuff(buff.target(),
                            BuiltInRegistries.ITEM.getKey(item).toString(), 200, 0), need)) {
                        meal.add(dish);
                        break;
                    }
                }
            }
            if (meal.size() < synergy.requirements().size()) {
                continue;
            }
            int[][] got = new int[3][2];
            for (int k = 0; k < 3; k++) { // no talent, both talents, both with one ★★ dish in the meal
                t.rank(MealSynergy.KNIGHTS_BANQUET, k > 0 ? 1 : 0);
                t.rank(MealSynergy.TABLE_SONG, k > 0 ? 1 : 0);
                food.clearAllBuffs();
                for (ItemStack dish : meal) {
                    ItemStack eaten = dish.copy();
                    if (k == 2 && dish == meal.get(0)) {
                        CropQuality.writeToStack(eaten, CropQuality.TWO_STARS);
                    }
                    MealSynergy.markCook(eaten, p);
                    p.eat(p.level(), eaten, eaten.get(net.minecraft.core.component.DataComponents.FOOD));
                }
                var active = net.tend1tnuy.florafare.component.ActiveFoodBuff.synergy(synergy.id(), "", 200, 0);
                got[k][0] = MealSynergy.attributePercent(p, active);
                got[k][1] = MealSynergy.durationPercent(p, synergy);
            }
            food.clearAllBuffs();
            t.rank(MealSynergy.KNIGHTS_BANQUET, 0);
            t.rank(MealSynergy.TABLE_SONG, 0);
            t.ok(MealSynergy.KNIGHTS_BANQUET, synergy.id() + " +" + got[0][0] + "→+" + got[1][0] + "%, with a ★★ dish +" + got[2][0],
                got[0][0] == 0 && got[1][0] == 25 && got[2][0] == 0);
            t.ok(MealSynergy.TABLE_SONG, "+" + got[0][1] + "→+" + got[1][1] + "%, with a ★★ dish +" + got[2][1],
                got[0][1] == 0 && got[1][1] == 25 && got[2][1] == 25);
            return;
        }
        t.ok(MealSynergy.KNIGHTS_BANQUET, "no synergy can be made of the pack's foods", false);
    }

    static String farmersDelight(ServerLevel level, ServerPlayer player, BlockPos pos) {
        List<String> out = new ArrayList<>();
        boolean ok = true;

        // the cooking pot over a campfire
        level.setBlock(pos.below(), Blocks.CAMPFIRE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(pos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("farmersdelight:cooking_pot")).defaultBlockState(),
            Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof CookingPotBlockEntity pot) {
            CookingPotRecipe recipe = null;
            for (RecipeHolder<?> h : level.getRecipeManager().getRecipes()) {
                if (h.value() instanceof CookingPotRecipe r && r.getIngredients().size() >= 3
                    && r.getIngredients().stream().allMatch(i -> i.getItems().length > 0 && CookRules.isRated(i.getItems()[0]))) {
                    recipe = r;
                    break;
                }
            }
            if (recipe == null) {
                out.add("no pot recipe (FAIL)");
                ok = false;
            } else {
                int n = 0;
                for (Ingredient ing : recipe.getIngredients()) {
                    ItemStack in = ing.getItems()[0].copyWithCount(1);
                    CropQuality.writeToStack(in, CropQuality.THREE_STARS);
                    pot.getInventory().setStackInSlot(n++, in);
                }
                pot.getInventory().setStackInSlot(7, recipe.getOutputContainer().copyWithCount(8));
                StationHand.used(pot, player);
        // the player puts the ingredients in (the click that makes them the station's cook)
        StationHand.own(pot, player);
                BlockState ps = level.getBlockState(pos);
                for (int t = 0; t < recipe.getCookTime() + 40; t++) {
                    CookingPotBlockEntity.cookingTick(level, pos, level.getBlockState(pos), pot);
                }
                ItemStack meal = pot.getInventory().getStackInSlot(PotCooking.MEAL_SLOT);
                ItemStack served = pot.getInventory().getStackInSlot(8);
                ItemStack done = served.isEmpty() ? meal : served;
                int stars = CropQuality.readFromStack(done).level();
                ok &= !done.isEmpty() && stars == 3;
                out.add("pot " + BuiltInRegistries.ITEM.getKey(done.getItem()) + " " + stars + "★");
            }
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);

        // the cutting board
        BlockPos b = pos.offset(2, 0, 0);
        level.setBlock(b.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(b, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("farmersdelight:cutting_board")).defaultBlockState(),
            Block.UPDATE_ALL);
        ItemStack knife = CookSelfTest.item("farmersdelight:iron_knife");
        if (level.getBlockEntity(b) instanceof CuttingBoardBlockEntity board) {
            String cut = "nothing";
            for (String id : new String[] {"farmersdelight:cabbage", "minecraft:beef", "minecraft:chicken", "minecraft:pumpkin"}) {
                ItemStack in = CookSelfTest.item(id);
                if (in.isEmpty()) {
                    continue;
                }
                CropQuality.writeToStack(in, CropQuality.TWO_STARS);
                for (ItemEntity old : level.getEntitiesOfClass(ItemEntity.class, new AABB(b).inflate(4))) {
                    old.discard(); // the pot's bowls and leftovers
                }
                board.addItem(in);
                player.setItemInHand(InteractionHand.MAIN_HAND, knife.copy());
                if (board.processStoredItemUsingTool(knife.copy(), player)) {
                    int graded = 0;
                    int all = 0;
                    for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(b).inflate(2))) {
                        all += CookRules.isRatedResult(item.getItem()) ? item.getItem().getCount() : 0;
                        graded += CropQuality.readFromStack(item.getItem()).level() == 2 ? item.getItem().getCount() : 0;
                        item.discard();
                    }
                    for (int s = 0; s < player.getInventory().items.size(); s++) {
                        ItemStack st = player.getInventory().items.get(s);
                        if (CropQuality.readFromStack(st).level() == 2 && s != player.getInventory().selected) {
                            all += st.getCount();
                            graded += st.getCount();
                            player.getInventory().items.set(s, ItemStack.EMPTY);
                        }
                    }
                    cut = id + " → " + graded + "/" + all + " at 2★";
                    ok &= all > 0 && graded == all;
                    break;
                }
                board.removeItem();
            }
            out.add("board " + cut);
        }
        level.setBlock(b, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);

        // a pie on the table, sliced with a knife
        BlockPos p = pos.offset(4, 0, 0);
        level.setBlock(p.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        ItemStack pie = CookSelfTest.item("farmersdelight:apple_pie");
        if (pie.getItem() instanceof BlockItem bi) {
            CropQuality.writeToStack(pie, CropQuality.FOUR_STARS);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            bi.place(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, pie,
                new BlockHitResult(Vec3.atCenterOf(p.below()), Direction.UP, p.below(), false)));
            player.setItemInHand(InteractionHand.MAIN_HAND, knife.copy());
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(p), Direction.UP, p, false);
            level.getBlockState(p).useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND, hit);
            int slices = 0;
            int starred = 0;
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(p).inflate(2))) {
                slices += item.getItem().getCount();
                starred += CropQuality.readFromStack(item.getItem()).level() == 4 ? item.getItem().getCount() : 0;
                item.discard();
            }
            for (int s = 0; s < player.getInventory().items.size(); s++) {
                ItemStack st = player.getInventory().items.get(s);
                if (CropQuality.readFromStack(st).level() == 4 && s != player.getInventory().selected) {
                    slices += st.getCount();
                    starred += st.getCount();
                    player.getInventory().items.set(s, ItemStack.EMPTY);
                }
            }
            ok &= slices > 0 && starred == slices;
            out.add("pie slices " + starred + "/" + slices + " at 4★");
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return String.join(", ", out) + (ok ? " ok" : " FAIL");
    }

    static String others(ServerLevel level, ServerPlayer player, BlockPos pos) {
        List<String> out = new ArrayList<>();
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("herbalbrews")) {
            try {
                out.add("kettle " + teaKettle(level, player, pos));
            } catch (Exception | Error ex) {
                out.add("kettle " + ex + " FAIL");
            }
        }
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("brewinandchewin")) {
            try {
                out.add("keg " + keg(level, player, pos.offset(2, 0, 0)));
            } catch (Exception | Error ex) {
                out.add("keg " + ex + " FAIL");
                com.example.mod_template.ModTemplate.LOGGER.error("Cook self-test: keg", ex);
            }
        }
        return String.join(", ", out);
    }

    // ---------------------------------------------------------------- Herbal Brews and Brewin' and Chewin'

    private static Object call(Object target, String method, Object... args) throws Exception {
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
                if (m.getName().equals(method) && m.getParameterCount() == args.length) {
                    m.setAccessible(true);
                    return m.invoke(target, args);
                }
            }
        }
        throw new NoSuchMethodException(method);
    }

    private static void setField(Object target, String field, Object value) throws Exception {
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField(field);
                f.setAccessible(true);
                f.set(target, value);
                return;
            } catch (NoSuchFieldException ignored) {
                // up the hierarchy
            }
        }
        throw new NoSuchFieldException(field);
    }

    /** A kettle of tea from starred leaves, by a cook; then one more of other stars must wait. */
    static String teaKettle(ServerLevel level, ServerPlayer player, BlockPos pos) throws Exception {
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(pos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("herbalbrews:tea_kettle")).defaultBlockState(), Block.UPDATE_ALL);
        if (!(level.getBlockEntity(pos) instanceof net.satisfy.herbalbrews.core.blocks.entity.TeaKettleBlockEntity kettle)) {
            return "no kettle FAIL";
        }
        net.satisfy.herbalbrews.core.recipe.TeaKettleRecipe recipe = null;
        for (RecipeHolder<?> h : level.getRecipeManager().getRecipes()) {
            if (h.value() instanceof net.satisfy.herbalbrews.core.recipe.TeaKettleRecipe r && !r.getIngredients().isEmpty()
                && r.getIngredients().stream().allMatch(i -> i.getItems().length > 0 && CookRules.isRated(i.getItems()[0]))) {
                recipe = r;
                break;
            }
        }
        if (recipe == null) {
            return "no tea recipe FAIL";
        }
        StationHand.used(kettle, player);
        // the player puts the ingredients in (the click that makes them the station's cook)
        StationHand.own(kettle, player);
        setField(kettle, "waterLevel", 8);
        setField(kettle, "heatLevel", 100);
        int[] stars = new int[2];
        boolean waited = false;
        for (int round = 0; round < 2; round++) {
            int n = 1;
            for (Ingredient ing : recipe.getIngredients()) {
                ItemStack in = ing.getItems()[0].copyWithCount(1);
                CropQuality.writeToStack(in, round == 0 ? CropQuality.THREE_STARS : CropQuality.ONE_STAR);
                kettle.setItem(n++, in);
            }
            boolean can = (boolean) call(kettle, "canCraft", recipe);
            if (round == 1) {
                waited = !can;
                break;
            }
            call(kettle, "craft", recipe);
            stars[round] = CropQuality.readFromStack(kettle.getItem(0)).level();
        }
        String tea = BuiltInRegistries.ITEM.getKey(kettle.getItem(0).getItem()).toString();
        kettle.clearContent();
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        return tea + " from ★★★ leaves " + stars[0] + "★, a ★ batch waits for it to be taken " + waited
            + (stars[0] == 3 && waited ? " ok" : " FAIL");
    }

    /** A keg brew from starred ingredients: every mug poured keeps the stars; an emptied keg forgets them. */
    static String keg(ServerLevel level, ServerPlayer player, BlockPos pos) throws Exception {
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(pos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("brewinandchewin:keg")).defaultBlockState(), Block.UPDATE_ALL);
        if (!(level.getBlockEntity(pos) instanceof umpaz.brewinandchewin.common.block.entity.KegBlockEntity keg)) {
            return "no keg FAIL";
        }
        umpaz.brewinandchewin.common.crafting.KegFermentingRecipe recipe = null;
        for (RecipeHolder<?> h : level.getRecipeManager().getRecipes()) {
            if (h.value() instanceof umpaz.brewinandchewin.common.crafting.KegFermentingRecipe r && r.getResult().left().isPresent()
                && r.getIngredients().size() >= 2
                && r.getIngredients().stream().allMatch(i -> i.getItems().length > 0 && CookRules.isRated(i.getItems()[0]))) {
                recipe = r;
                break;
            }
        }
        if (recipe == null) {
            return "no keg recipe FAIL";
        }
        StationHand.used(keg, player);
        // the player puts the ingredients in (the click that makes them the station's cook)
        StationHand.own(keg, player);
        int n = 0;
        for (Ingredient ing : recipe.getIngredients()) {
            ItemStack in = ing.getItems()[0].copyWithCount(1);
            CropQuality.writeToStack(in, CropQuality.TWO_STARS);
            keg.getInventory().setStackInSlot(n++, in);
        }
        if (recipe.getFluidIngredient().isPresent()) {
            var need = recipe.getFluidIngredient().get();
            net.minecraft.world.level.material.Fluid fluid = need.ingredient().displayStacks().isEmpty() ? null
                : need.ingredient().displayStacks().get(0).fluid();
            if (fluid != null) {
                keg.getFluidTank().fill(new umpaz.brewinandchewin.common.utility.AbstractedFluidStack(fluid, need.amount(),
                    net.minecraft.core.component.DataComponentMap.EMPTY, recipe.getUnit()), false);
            }
        }
        boolean done = false;
        for (int t = 0; t < recipe.getFermentTime() + 5 && !done; t++) {
            done = (boolean) call(keg, "processFermenting", recipe, keg);
        }
        var brewFluid = keg.getFluidTank().getAbstractedFluid();
        umpaz.brewinandchewin.common.crafting.KegPouringRecipe pour = null;
        for (RecipeHolder<?> h : level.getRecipeManager().getRecipes()) {
            if (h.value() instanceof umpaz.brewinandchewin.common.crafting.KegPouringRecipe r && r.getRawFluid().fluid() == brewFluid.fluid()) {
                pour = r;
                break;
            }
        }
        if (!done || pour == null) {
            return "brew done " + done + ", pour recipe " + (pour != null) + " FAIL";
        }
        int mugs = 0;
        int starred = 0;
        List<Integer> kegStars = new ArrayList<>();
        // pour mug after mug until the keg is empty (the keg pours from the tick after the brew)
        setField(keg, "deferFluidExtraction", false);
        for (int i = 0; i < 16 && !keg.getFluidTank().isEmpty(); i++) {
            for (ItemStack out : keg.extractInWorld(pour.getContainer().copyWithCount(1), 1, false)) {
                if (CookRules.isRatedResult(out)) {
                    mugs += out.getCount();
                    starred += CropQuality.readFromStack(out).level() >= 2 ? out.getCount() : 0; // tavern perks may add one
                    kegStars.add(CropQuality.readFromStack(out).level());
                }
            }
        }
        boolean forgot = keg.getFluidTank().isEmpty() && KegCooking.brew(keg) == null;
        keg.getInventory().setStackInSlot(0, ItemStack.EMPTY);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3))) {
            item.discard();
        }
        return BuiltInRegistries.FLUID.getKey(brewFluid.fluid()) + " from ★★ → " + starred + "/" + mugs + " mugs at 2★+ " + kegStars + ", empty keg forgot "
            + forgot + (mugs > 0 && starred == mugs && forgot ? " ok" : " FAIL");
    }
}
