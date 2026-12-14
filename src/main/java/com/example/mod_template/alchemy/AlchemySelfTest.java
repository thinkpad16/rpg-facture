package com.example.mod_template.alchemy;

import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.ledok.potions_ld.blocks.AlchemyTableBlock;
import net.ledok.potions_ld.blocks.entity.AlchemyTableBlockEntity;
import net.ledok.potions_ld.registry.BlockRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/** In-game checks of the alchemist: levels, the mortar, a stirred batch at the table, the alembic, the circle, perks. */
public final class AlchemySelfTest {

    private AlchemySelfTest() {
    }

    public static String run(ServerLevel level, ServerPlayer player, BlockPos pos) {
        PlayerProfessions data = ProfessionService.get(player);
        for (Profession p : data.chosenProfessions()) {
            if (p != Profession.ALCHEMIST) {
                data.abandon(p);
            }
        }
        data.choose(Profession.ALCHEMIST);
        data.setLevel(Profession.ALCHEMIST, 100);
        player.getInventory().clearContent();
        var mode = player.gameMode.getGameModeForPlayer();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(8, 2, 2))) {
            level.setBlock(p, p.getY() == pos.getY() - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        List<String> out = new ArrayList<>();
        boolean ok = true;

        boolean levels = Alchemy.recipeLevel(net.minecraft.resources.ResourceLocation.parse("mod_template:alchemy/swiftness")) == 5
            && Alchemy.openingAt(5) == 1 + lne("apple_juice") && Alchemy.openingAt(50) == 2 + lne("enchanted_ale") + lne("inferno_chilli_oil");
        ok &= levels;
        out.add("levels " + levels);

        // mortar: 8 choice browncaps, a great grind → 4 pristine mushroom powders
        level.setBlock(pos, AlchemyContent.MORTAR.defaultBlockState(), Block.UPDATE_ALL);
        MortarBlockEntity mortar = (MortarBlockEntity) level.getBlockEntity(pos);
        ItemStack herbs = new ItemStack(GatherKind.HERB.drop(0), 8);
        HerbQuality.writeToStack(herbs, HerbQuality.CHOICE);
        mortar.use(player, InteractionHand.MAIN_HAND, herbs);
        mortar.use(player, InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        boolean started = mortar.inGame();
        mortar.played(player, 3);
        ItemStack powder = find(player, AlchemyContent.powder(GatherKind.HERB));
        boolean mortarOk = started && powder.getCount() == 4 && HerbQuality.readFromStack(powder) == HerbQuality.PRISTINE
            && mortar.item(0).isEmpty();
        ok &= mortarOk;
        out.add("mortar: game " + started + ", powder " + powder.getCount() + " " + HerbQuality.readFromStack(powder).id()
            + (mortarOk ? " ok" : " FAIL"));

        // table: 2 choice reed powders + wart + bottles; a stirred batch of swiftness comes out perfect and longer
        BlockPos tp = pos.offset(3, 0, 0);
        BlockState left = BlockRegistry.ALCHEMY_TABLE.defaultBlockState().setValue(AlchemyTableBlock.FACING, Direction.NORTH)
            .setValue(AlchemyTableBlock.CHEST_TYPE, ChestType.LEFT);
        level.setBlock(tp, left, Block.UPDATE_ALL);
        level.setBlock(tp.relative(Direction.NORTH.getClockWise()), left.setValue(AlchemyTableBlock.CHEST_TYPE, ChestType.RIGHT),
            Block.UPDATE_ALL);
        AlchemyTableBlockEntity table = (AlchemyTableBlockEntity) level.getBlockEntity(tp);
        ItemStack reeds = new ItemStack(AlchemyContent.powder(GatherKind.REED), 2);
        HerbQuality.writeToStack(reeds, HerbQuality.CHOICE);
        table.setItem(0, reeds);
        table.setItem(1, new ItemStack(Items.NETHER_WART));
        table.setItem(2, new ItemStack(Items.GLASS_BOTTLE, 3));
        data.forceRank(Profession.ALCHEMIST, "brewer_seal", 1);
        table.createMenu(0, player.getInventory(), player);
        AlchemyTableBlockEntity.tick(level, tp, level.getBlockState(tp), table);
        boolean stir = table.tryStir(player);
        table.played(player, 3);
        for (int i = 0; i < 600 && table.getItem(4).isEmpty(); i++) {
            AlchemyTableBlockEntity.tick(level, tp, level.getBlockState(tp), table);
        }
        ItemStack brewed = table.getItem(4).copy();
        PotionContents pc = brewed.get(DataComponents.POTION_CONTENTS);
        int duration = pc == null || !pc.hasEffects() ? 0 : pc.getAllEffects().iterator().next().getDuration();
        boolean tableOk = stir && brewed.getCount() >= 3 && PotionGrade.read(brewed) == PotionGrade.PERFECT
            && duration > 3600 * 1.6f && brewed.getMaxStackSize() == 16;
        ok &= tableOk;
        out.add("table: stirred " + stir + ", " + brewed.getCount() + " × " + PotionGrade.read(brewed).name().toLowerCase()
            + " for " + duration + " ticks" + (tableOk ? " ok" : " FAIL"));

        // unstirred batch: plain at best
        boolean plain = Alchemy.batchGrade(3, -1, Alchemy.Brewer.NONE, level.random) == PotionGrade.PLAIN;
        ok &= plain;
        out.add("unstirred plain " + plain);

        // alembic: two of those potions → a concentrate a level stronger
        BlockPos ap = pos.offset(6, 0, 0);
        level.setBlock(ap, AlchemyContent.ALEMBIC.defaultBlockState(), Block.UPDATE_ALL);
        AlembicBlockEntity alembic = (AlembicBlockEntity) level.getBlockEntity(ap);
        data.forceRank(Profession.ALCHEMIST, "distillation", 1);
        alembic.use(player, InteractionHand.MAIN_HAND, brewed.copyWithCount(1));
        alembic.use(player, InteractionHand.MAIN_HAND, brewed.copyWithCount(1));
        alembic.use(player, InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        boolean distilling = alembic.inGame();
        alembic.played(player, 2);
        ItemStack conc = ItemStack.EMPTY;
        for (ItemStack s : player.getInventory().items) {
            if (PotionGrade.has(s, PotionGrade.CONCENTRATE)) {
                conc = s;
            }
        }
        PotionContents cc = conc.get(DataComponents.POTION_CONTENTS);
        int amp = cc == null || !cc.hasEffects() ? -1 : cc.getAllEffects().iterator().next().getAmplifier();
        boolean alembicOk = distilling && amp >= 1;
        ok &= alembicOk;
        out.add("alembic: game " + distilling + ", concentrate level " + (amp + 1) + (alembicOk ? " ok" : " FAIL"));

        // circle: 4 raw sunbrass → 6 ingots with «Руда в метал» III
        BlockPos cp = pos.offset(0, 0, 2);
        level.setBlock(cp, AlchemyContent.CIRCLE.defaultBlockState(), Block.UPDATE_ALL);
        CircleBlockEntity circle = (CircleBlockEntity) level.getBlockEntity(cp);
        data.forceRank(Profession.ALCHEMIST, "transmuter_seal", 1);
        data.forceRank(Profession.ALCHEMIST, "ore_to_metal", 3);
        circle.use(player, InteractionHand.MAIN_HAND, new ItemStack(ModItems.rawFor(RpgOreTier.SUNBRASS), 4));
        circle.use(player, InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        boolean tracing = circle.inGame();
        circle.played(player, 2);
        int ingots = find(player, ModItems.ingotFor(RpgOreTier.SUNBRASS)).getCount();
        boolean circleOk = tracing && ingots == 6 && circle.item(0).isEmpty();
        ok &= circleOk;
        out.add("circle: game " + tracing + ", ingots " + ingots + (circleOk ? " ok" : " FAIL"));

        // perks: hardy body shortens poison, the belt speeds drinking, oil coats a sword
        data.forceRank(Profession.ALCHEMIST, "hardy_body", 3);
        data.forceRank(Profession.ALCHEMIST, "quick_belt", 2);
        player.addEffect(new MobEffectInstance(MobEffects.POISON, 100));
        MobEffectInstance poison = player.getEffect(MobEffects.POISON);
        int poisonTicks = poison == null ? 0 : poison.getDuration();
        player.removeEffect(MobEffects.POISON);
        int drink = Alchemy.quickUse(player, 32);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AlchemyContent.POISON_OIL));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_SWORD));
        AlchemyContent.POISON_OIL.use(level, player, InteractionHand.MAIN_HAND);
        var coat = WeaponOil.coat(player.getOffhandItem());
        boolean perksOk = poisonTicks == 70 && drink == 8 && coat != null && coat.getInt("hits") == 8;
        ok &= perksOk;
        out.add("perks: poison " + poisonTicks + " ticks, drink " + drink + " ticks, oil " + (coat == null ? 0 : coat.getInt("hits"))
            + " blows" + (perksOk ? " ok" : " FAIL"));

        player.getInventory().clearContent();
        // every brewing stand mix is a table recipe too: 3 water bottles + nether wart → 3 awkward potions
        var brews = VanillaBrews.all(level);
        var awkward = VanillaBrews.byId(level, com.example.mod_template.ModTemplate.id("brewing/potion/water/nether_wart"));
        ItemStack water = PotionContents.createItemStack(Items.POTION, net.minecraft.world.item.alchemy.Potions.WATER);
        boolean stand = brews.size() > 40 && awkward != null
            && awkward.value().ingredients().get(0).ingredient().test(water)
            && awkward.value().output().getCount() == 3
            && awkward.value().output().getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY)
                .is(net.minecraft.world.item.alchemy.Potions.AWKWARD);
        ok &= stand;
        out.add("brewing stand mixes " + brews.size() + (stand ? " ok" : " FAIL"));

        // a Loot n Explore drink (RPG Series), when that mod is there: its recipe loads, and a perfect brew lasts 1.6×
        var juice = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(
            net.minecraft.resources.ResourceLocation.parse("loot_n_explore:apple_juice"));
        if (juice.isPresent()) {
            boolean recipe = level.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.parse("mod_template:alchemy/lne/apple_juice"))
                .isPresent();
            player.removeAllEffects();
            new ItemStack(juice.get()).finishUsingItem(level, player);
            int lnePlain = player.getActiveEffects().stream().mapToInt(net.minecraft.world.effect.MobEffectInstance::getDuration).max().orElse(0);
            player.removeAllEffects();
            ItemStack lneBrewed = new ItemStack(juice.get());
            Alchemy.bake(lneBrewed, PotionGrade.PERFECT, Alchemy.Brewer.NONE, level.getRandom());
            BrewedDrinks.begin(lneBrewed);
            lneBrewed.finishUsingItem(level, player);
            BrewedDrinks.end();
            int strong = player.getActiveEffects().stream().mapToInt(net.minecraft.world.effect.MobEffectInstance::getDuration).max().orElse(0);
            player.removeAllEffects();
            boolean lneDrink = recipe && lnePlain > 0 && Math.abs(strong - lnePlain * 1.6) <= 2 && Alchemy.recipeLevel(
                net.minecraft.resources.ResourceLocation.parse("mod_template:alchemy/lne/apple_juice")) == 5;
            ok &= lneDrink;
            out.add("lne drink: recipe " + recipe + ", " + lnePlain + " -> " + strong + (lneDrink ? " ok" : " FAIL"));
        } else {
            out.add("lne drink: no loot_n_explore");
        }

        player.setGameMode(mode);
        return String.join("; ", out) + (ok ? " (ok)" : " (FAIL)");
    }

    private static ItemStack find(ServerPlayer player, net.minecraft.world.item.Item item) {
        int n = 0;
        ItemStack first = ItemStack.EMPTY;
        for (ItemStack s : player.getInventory().items) {
            if (s.is(item)) {
                n += s.getCount();
                if (first.isEmpty()) {
                    first = s;
                }
            }
        }
        return first.isEmpty() ? ItemStack.EMPTY : first.copyWithCount(n);
    }

    private static int lne(String drink) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("loot_n_explore", drink)) ? 1 : 0;
    }
}
