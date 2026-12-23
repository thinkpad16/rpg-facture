package com.example.mod_template.cook;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Dev self-test of the cook (run from the farmer self-test): every station and the stars of the result. */
public final class CookSelfTest {

    private CookSelfTest() {
    }

    static ItemStack starred(net.minecraft.world.item.Item item, int count, int stars) {
        ItemStack s = new ItemStack(item, count);
        CropQuality.writeToStack(s, CropQuality.byLevel(stars));
        return s;
    }

    public static String run(ServerLevel level, ServerPlayer player, BlockPos pos) {
        PlayerProfessions data = ProfessionService.get(player);
        if (!data.isChosen(Profession.COOK)) {
            // the test player is a farmer and a cook: free the second slot if something else took it
            for (Profession p : data.chosenProfessions()) {
                if (p != Profession.FARMER) {
                    data.abandon(p);
                }
            }
            data.choose(Profession.COOK);
        }
        data.setLevel(Profession.COOK, 95); // every dish open: the stations are tested here, the unlocks in UnlockSelfTest
        List<String> out = new ArrayList<>();
        boolean ok = true;

        // the rules
        CropQuality allFour = CookRules.dish(player, List.of(starred(Items.WHEAT, 1, 4), starred(Items.WHEAT, 1, 4), starred(Items.WHEAT, 1, 4)),
            new ItemStack(Items.BREAD), CookRules.Station.GRID, 1).stars();
        CropQuality mixed = CookRules.dish(player, List.of(starred(Items.WHEAT, 1, 4), starred(Items.WHEAT, 1, 4), new ItemStack(Items.WHEAT)),
            new ItemStack(Items.BREAD), CookRules.Station.GRID, 1).stars();
        CropQuality half = CookRules.dish(player, List.of(starred(Items.CARROT, 1, 2), starred(Items.BAKED_POTATO, 1, 3),
            new ItemStack(Items.BOWL)), new ItemStack(Items.RABBIT_STEW), CookRules.Station.GRID, 1).stars();
        CropQuality notCook = CookRules.dish(null, List.of(starred(Items.WHEAT, 1, 4), starred(Items.WHEAT, 1, 4), starred(Items.WHEAT, 1, 4)),
            new ItemStack(Items.BREAD), CookRules.Station.GRID, 1).stars();
        CropQuality single = CookRules.dish(null, List.of(starred(Items.SUGAR_CANE, 1, 2)), new ItemStack(Items.SUGAR),
            CookRules.Station.GRID, 1).stars();
        boolean rules = allFour.level() == 4 && mixed.level() == 3 && half.level() == 2 && notCook.level() == 0 && single.level() == 2;
        ok &= rules;
        out.add("rules 4+4+4=" + allFour.level() + " 4+4+0=" + mixed.level() + " 2+3=" + half.level() + " non-cook=" + notCook.level()
            + " cane→sugar=" + single.level());

        // the crafting grid, for real
        long xp = data.get(Profession.COOK).xp() + data.get(Profession.COOK).level() * 1_000_000L;
        CraftingMenu menu = new CraftingMenu(0, player.getInventory(), ContainerLevelAccess.create(level, pos));
        for (int i = 1; i <= 3; i++) {
            menu.getSlot(i).set(starred(Items.WHEAT, 1, 3));
        }
        ItemStack bread = menu.getSlot(0).getItem().copy();
        menu.getSlot(0).onTake(player, bread.copy());
        long xpAfter = data.get(Profession.COOK).xp() + data.get(Profession.COOK).level() * 1_000_000L;
        boolean grid = bread.is(Items.BREAD) && CropQuality.readFromStack(bread).level() == 3 && xpAfter > xp;
        ok &= grid;
        out.add("grid bread " + CropQuality.readFromStack(bread).level() + "★ (+" + (xpAfter - xp) + " xp)");
        menu.removed(player);

        // a legendary dish awaits its seal: a whole stack crafted at once (shift-click) is one seal
        CraftingMenu legendMenu = new CraftingMenu(0, player.getInventory(), ContainerLevelAccess.create(level, pos));
        for (int i = 1; i <= 3; i++) {
            legendMenu.getSlot(i).set(starred(Items.WHEAT, 4, 4));
        }
        ItemStack preview = legendMenu.getSlot(0).getItem().copy();
        boolean previewPending = CookSeal.isPending(preview) && CropQuality.readFromStack(preview).level() == 3;
        legendMenu.clicked(0, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, player); // shift-click: crafts all 4
        legendMenu.removed(player);
        int pendingBread = 0;
        for (ItemStack st : player.getInventory().items) {
            if (st.is(Items.BREAD) && CookSeal.isPending(st)) {
                pendingBread += st.getCount();
            }
        }
        int won = CookSeal.settle(player, Items.BREAD, 2); // played well: half the batch
        int fourBread = 0;
        int threeBread = 0;
        for (ItemStack st : player.getInventory().items) {
            if (st.is(Items.BREAD) && !CookSeal.isPending(st)) {
                if (CropQuality.readFromStack(st).level() == 4) {
                    fourBread += st.getCount();
                } else if (CropQuality.readFromStack(st).level() == 3) {
                    threeBread += st.getCount();
                }
            }
        }
        ItemStack lostOne = new ItemStack(Items.MUSHROOM_STEW);
        CookSeal.mark(lostOne);
        player.getInventory().add(lostOne);
        CookSeal.settle(player, Items.MUSHROOM_STEW, 1);
        boolean lostOk = false;
        for (ItemStack st : player.getInventory().items) {
            if (st.is(Items.MUSHROOM_STEW)) {
                lostOk = !CookSeal.isPending(st) && CropQuality.readFromStack(st).level() == 3;
            }
        }
        boolean shares = CookSeal.share(64, 3) == 64 && CookSeal.share(64, 2) == 32 && CookSeal.share(1, 2) == 1
            && CookSeal.share(64, 1) == 0;
        // turning one product into another keeps ★★★★ without a seal
        ItemStack carriedBeef = CookRules.carry(starred(Items.BEEF, 1, 4), new ItemStack(Items.COOKED_BEEF));
        // ... but it never gets the ★★★★ buff: it counts as ★★★ (x1.75), not x2
        boolean carried = !CookSeal.isPending(carriedBeef) && FloraFareStars.isTransformed(carriedBeef)
            && FloraFareStars.power(4, 0, true) == 1.75 && Math.abs(FloraFareStars.power(4, 60, false) - 2.6) < 1e-9;
        boolean seal = previewPending && pendingBread == 4 && won == 2 && fourBread == 2 && threeBread == 2 && lostOk && carried && shares;
        ok &= seal;
        out.add("legendary bread: preview awaits seal " + previewPending + ", shift-click " + pendingBread + " awaiting, good seal → "
            + fourBread + "×4★ + " + threeBread + "×3★, shares " + shares + ", lost stew → 3★ " + lostOk + ", carried 4★ beef no seal " + carried + (seal ? " ok" : " FAIL"));
        player.getInventory().clearOrCountMatchingItems(st -> st.is(Items.BREAD) || st.is(Items.MUSHROOM_STEW), -1,
            player.inventoryMenu.getCraftSlots());

        // a furnace keeps the stars
        BlockPos f = pos.offset(2, 0, 0);
        level.setBlock(f, Blocks.FURNACE.defaultBlockState(), Block.UPDATE_ALL);
        AbstractFurnaceBlockEntity furnace = (AbstractFurnaceBlockEntity) level.getBlockEntity(f);
        furnace.setItem(0, starred(Items.BEEF, 2, 2));
        furnace.setItem(1, new ItemStack(Items.COAL));
        BlockState fs = level.getBlockState(f);
        for (int t = 0; t < 500; t++) {
            AbstractFurnaceBlockEntity.serverTick(level, f, level.getBlockState(f), furnace);
        }
        ItemStack cooked = furnace.getItem(2);
        boolean oven = cooked.is(Items.COOKED_BEEF) && cooked.getCount() == 2 && CropQuality.readFromStack(cooked).level() == 2;
        ok &= oven;
        out.add("furnace " + cooked.getCount() + "×" + CropQuality.readFromStack(cooked).level() + "★");
        furnace.clearContent();
        level.setBlock(f, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);

        // a campfire too
        BlockPos c = pos.offset(4, 0, 0);
        level.setBlock(c, Blocks.CAMPFIRE.defaultBlockState(), Block.UPDATE_ALL);
        CampfireBlockEntity fire = (CampfireBlockEntity) level.getBlockEntity(c);
        fire.placeFood(player, starred(Items.CHICKEN, 1, 3), 100);
        for (int t = 0; t < 120; t++) {
            CampfireBlockEntity.cookTick(level, c, level.getBlockState(c), fire);
        }
        int roasted = 0;
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(c).inflate(2))) {
            if (item.getItem().is(Items.COOKED_CHICKEN)) {
                roasted = CropQuality.readFromStack(item.getItem()).level();
            }
            item.discard();
        }
        ok &= roasted == 3;
        out.add("campfire " + roasted + "★");
        level.setBlock(c, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);

        // a starred cake keeps its stars on the table
        BlockPos k = pos.offset(6, 0, 0);
        level.setBlock(k.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(k, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        ItemStack cake = starred(Items.CAKE, 1, 4);
        ((BlockItem) Items.CAKE).place(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, cake,
            new BlockHitResult(Vec3.atCenterOf(k.below()), Direction.UP, k.below(), false)));
        boolean marked = DishMarks.isMarked(level, k);
        level.setBlock(k, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        ok &= marked;
        out.add("cake on the table marked " + marked);

        if (FabricLoader.getInstance().isModLoaded("florafare")) {
            String ff = CookSelfTestCompat.floraFare(player);
            ok &= ff.endsWith("ok");
            out.add("florafare " + ff);
        } else {
            out.add("florafare not loaded");
        }
        if (FabricLoader.getInstance().isModLoaded("farmersdelight")) {
            String fd = CookSelfTestCompat.farmersDelight(level, player, pos.offset(0, 0, 3));
            ok &= fd.endsWith("ok");
            out.add("farmer's delight " + fd);
        }
        String others = CookSelfTestCompat.others(level, player, pos.offset(0, 0, -3));
        if (!others.isEmpty()) {
            ok &= !others.contains("FAIL");
            out.add(others);
        }

        // a starred cake pushed away: a plain cake put in its place is plain
        level.setBlock(k.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        ((BlockItem) Items.CAKE).place(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, starred(Items.CAKE, 1, 4),
            new BlockHitResult(Vec3.atCenterOf(k.below()), Direction.UP, k.below(), false)));
        level.setBlock(k, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        ((BlockItem) Items.CAKE).place(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, new ItemStack(Items.CAKE),
            new BlockHitResult(Vec3.atCenterOf(k.below()), Direction.UP, k.below(), false)));
        boolean stale = DishMarks.isMarked(level, k);
        level.setBlock(k, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        ok &= !stale;
        out.add("plain cake where a starred one stood is marked " + stale);
        return String.join("; ", out) + (ok ? " (ok)" : " (FAIL)");
    }

    static ItemStack item(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
    }
}
