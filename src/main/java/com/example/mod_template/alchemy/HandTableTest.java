package com.example.mod_template.alchemy;

import com.example.mod_template.alchemy.brew.BaseDrink;
import com.example.mod_template.alchemy.brew.BrewBase;
import com.example.mod_template.alchemy.brew.BrewParts;
import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.herb.HerbQuality;
import java.util.List;
import net.ledok.potions_ld.blocks.entity.AlchemyTableBlockEntity;
import net.ledok.potions_ld.registry.ItemRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Dev-only, a part of {@link AlchemySelfTest}: the table without a window, its jug, the bases and the blends. */
final class HandTableTest {

    private static final ResourceLocation SWIFT = ResourceLocation.parse("mod_template:alchemy/swiftness");

    private HandTableTest() {
    }

    static boolean run(ServerLevel level, ServerPlayer p, AlchemyTableBlockEntity table, BlockPos tp, AlembicBlockEntity alembic, ItemStack swift,
                       List<String> out) {
        boolean ok = true;
        for (int i = 0; i < 5; i++) {
            table.setItem(i, ItemStack.EMPTY);
        }
        p.getInventory().clearContent();

        // the upgrades: put on by hand, one of each kind, taken off by their medallion
        Item[] ups = {ItemRegistry.SPEED_UPGRADE, ItemRegistry.EFFICIENCY_UPGRADE, ItemRegistry.FORTUNE_UPGRADE};
        ItemStack two = new ItemStack(ups[0], 2);
        touch(p, table, BrewParts.TABLE, two, false);
        touch(p, table, BrewParts.TABLE, two, false);
        for (int i = 1; i < 3; i++) {
            touch(p, table, BrewParts.TABLE, new ItemStack(ups[i]), false);
        }
        boolean fitted = two.getCount() == 1 && table.upgraded(0) && table.upgraded(1) && table.upgraded(2);
        for (int i = 0; i < 3; i++) {
            table.touch(p, BrewParts.UPGRADES, new Vec3(BrewParts.medal(i), 14, 0), ItemStack.EMPTY, true, true);
        }
        boolean off = !table.upgraded(0) && !table.upgraded(1) && !table.upgraded(2);
        for (Item up : ups) {
            off &= p.getInventory().countItem(up) == 1;
        }
        ok &= say(out, "upgrades by hand: on " + fitted + ", off " + off, fitted && off);

        // the jug: one base at a time, of two qualities the lower, back into empty bottles
        p.getInventory().clearContent();
        touch(p, table, BrewParts.TABLE, base(BrewBase.SPIRIT, 3), false);
        touch(p, table, BrewParts.TABLE, base(BrewBase.SPIRIT, 2), false);
        ItemStack wrong = base(BrewBase.HONEY, 3);
        touch(p, table, BrewParts.TABLE, wrong, false);
        boolean poured = table.jugLeft() == 2 && table.jug() != null && table.jug().base() == BrewBase.SPIRIT && table.jug().grade() == 2
            && wrong.getCount() == 1 && p.getInventory().countItem(Items.GLASS_BOTTLE) == 2;
        touch(p, table, BrewParts.JUG, new ItemStack(Items.GLASS_BOTTLE), false);
        boolean drawn = table.jugLeft() == 1 && p.getInventory().countItem(BrewBase.SPIRIT.item()) == 1;
        ok &= say(out, "jug: poured " + poured + ", drawn back " + drawn, poured && drawn);

        // laid out from a chest beside the table, for several brews at once, and brewed by itself on what is in the jug
        p.getInventory().clearContent();
        BlockPos chest = tp.above();
        level.setBlock(chest, Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL);
        Container store = (Container) level.getBlockEntity(chest);
        ItemStack reeds = new ItemStack(AlchemyContent.powder(GatherKind.REED), 6);
        HerbQuality.writeToStack(reeds, HerbQuality.PRISTINE);
        store.setItem(0, reeds.copy());
        store.setItem(1, new ItemStack(Items.NETHER_WART, 3));
        store.setItem(2, new ItemStack(Items.GLASS_BOTTLE, 9));
        table.layOut(p, SWIFT, true);
        boolean laid = store.isEmpty() && table.getItem(0).getCount() == 6 && table.getItem(1).getCount() == 3 && table.getItem(2).getCount() == 9;
        table.leaveToTable(p);
        for (int i = 0; i < 2400 && !(table.getItem(0).isEmpty() && table.brewing() == null); i++) {
            AlchemyTableBlockEntity.tick(level, tp, level.getBlockState(tp), table);
        }
        ItemStack made = table.getItem(4).copy();
        int bottles = made.getCount();
        // the first batch took the only spirit: the others are another drink, and wait their turn
        boolean first = made.is(Items.POTION) && BrewBase.in(made) != null && BrewBase.in(made).base() == BrewBase.SPIRIT && bottles == 3
            && table.jug() == null;
        table.setItem(4, ItemStack.EMPTY);
        for (int i = 0; i < 2400 && !(table.getItem(0).isEmpty() && table.brewing() == null); i++) {
            AlchemyTableBlockEntity.tick(level, tp, level.getBlockState(tp), table);
        }
        boolean rest = table.getItem(4).getCount() == 6 && BrewBase.in(table.getItem(4)) == null && table.getItem(0).isEmpty();
        ok &= say(out, "chest: laid out " + laid + ", on spirit " + bottles + " (" + first + "), two more batches on water " + rest, laid && first && rest);
        table.setItem(4, ItemStack.EMPTY);

        // and once more with one click on the pot; everything back with another
        store.setItem(0, reeds.copyWithCount(2));
        store.setItem(1, new ItemStack(Items.NETHER_WART));
        store.setItem(2, new ItemStack(Items.GLASS_BOTTLE, 3));
        touch(p, table, BrewParts.POT, ItemStack.EMPTY, false);
        boolean again = SWIFT.equals(table.last()) && store.isEmpty() && table.getItem(2).getCount() == 3 && table.hand() == null;
        touch(p, table, BrewParts.TRAY, ItemStack.EMPTY, true);
        boolean back = table.getItem(0).isEmpty() && table.getItem(2).isEmpty() && p.getInventory().countItem(Items.GLASS_BOTTLE) == 3;
        ok &= say(out, "again: laid out " + again + " (last " + table.last() + "), all taken back " + back, again && back);

        // paper to the book: the last brew is written down, the sheet lays it out again, and two of one recipe are one pile
        p.getInventory().clearContent();
        ItemStack paper = new ItemStack(Items.PAPER, 3);
        touch(p, table, BrewParts.BOOK, paper, false);
        touch(p, table, BrewParts.BOOK, paper, false);
        ItemStack sheet = p.getInventory().getItem(0).copy();
        boolean written = paper.getCount() == 1 && sheet.getCount() == 2 && SWIFT.equals(RecipeSheet.recipe(sheet)) && ShelfBlockEntity.fits(level, sheet);
        store.setItem(0, reeds.copyWithCount(2));
        store.setItem(1, new ItemStack(Items.NETHER_WART));
        store.setItem(2, new ItemStack(Items.GLASS_BOTTLE, 3));
        touch(p, table, BrewParts.TABLE, sheet, false);
        boolean followed = store.isEmpty() && table.getItem(2).getCount() == 3 && sheet.getCount() == 2;
        ok &= say(out, "written recipe: " + sheet.getHoverName().getString() + " × " + sheet.getCount() + " " + written + ", laid out by it " + followed,
            written && followed);
        for (int i = 0; i < 5; i++) {
            table.setItem(i, ItemStack.EMPTY);
        }
        level.setBlock(chest, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);

        // what the bases do for the drinker
        p.removeAllEffects();
        ItemStack resin = on(swift, BrewBase.RESIN);
        int once = effect(resin, MobEffects.MOVEMENT_SPEED);
        BaseDrink.drink(p, resin);
        BaseDrink.drink(p, resin);
        boolean longer = Math.abs(left(p, MobEffects.MOVEMENT_SPEED) - 2 * once) < 5;
        p.removeAllEffects();
        BaseDrink.drink(p, swift);
        BaseDrink.drink(p, swift);
        longer &= Math.abs(left(p, MobEffects.MOVEMENT_SPEED) - once) < 5;
        p.addEffect(new MobEffectInstance(MobEffects.POISON, 400));
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 400));
        BaseDrink.drink(p, on(swift, BrewBase.DEW));
        boolean washed = !p.hasEffect(MobEffects.POISON) && !p.hasEffect(MobEffects.WEAKNESS) && p.hasEffect(MobEffects.MOVEMENT_SPEED);
        boolean quick = on(swift, BrewBase.HONEY).getUseDuration(p) < swift.getUseDuration(p) / 2;
        p.removeAllEffects();
        BaseDrink.drink(p, on(swift, BrewBase.SPIRIT));
        BaseDrink.die(p, p); // the same body stands for both lives: what is left of the drink is given anew
        boolean outlasts = p.hasEffect(MobEffects.MOVEMENT_SPEED);
        p.removeAllEffects();
        ok &= say(out, "bases: resin " + longer + ", dew " + washed + ", honey " + quick + ", spirit " + outlasts, longer && washed && quick && outlasts);

        // the blend
        ItemStack regen = new ItemStack(Items.POTION);
        regen.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.REGENERATION));
        PotionGrade.write(regen, PotionGrade.CLEAR);
        p.getInventory().clearContent();
        alembic.use(p, InteractionHand.MAIN_HAND, swift.copyWithCount(1));
        alembic.use(p, InteractionHand.MAIN_HAND, regen.copyWithCount(1));
        alembic.use(p, InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        boolean runs = alembic.inGame();
        alembic.played(p, 3);
        ItemStack blend = ItemStack.EMPTY;
        for (ItemStack s : p.getInventory().items) {
            blend = PotionGrade.has(s, PotionGrade.BLEND) ? s : blend;
        }
        boolean blended = runs && effect(blend, MobEffects.MOVEMENT_SPEED) == once && effect(blend, MobEffects.REGENERATION) == effect(regen, MobEffects.REGENERATION)
            && PotionGrade.read(blend) == PotionGrade.CLEAR && !AlembicBlockEntity.blends(blend, swift) && !AlembicBlockEntity.blends(swift, swift);
        ok &= say(out, "blend: " + blend.getHoverName().getString() + " " + PotionGrade.read(blend).starText() + ", swift " + once + " -> "
            + effect(blend, MobEffects.MOVEMENT_SPEED) + ", regeneration " + effect(regen, MobEffects.REGENERATION) + " -> "
            + effect(blend, MobEffects.REGENERATION), blended);
        p.getInventory().clearContent();
        return ok;
    }

    private static boolean say(List<String> out, String what, boolean ok) {
        out.add(what + (ok ? " ok" : " FAIL"));
        return ok;
    }

    private static void touch(ServerPlayer p, AlchemyTableBlockEntity table, BrewParts part, ItemStack held, boolean sneaking) {
        table.touch(p, part, Vec3.ZERO, held, true, sneaking);
    }

    private static ItemStack base(BrewBase base, int grade) {
        ItemStack s = new ItemStack(base.item());
        PotionGrade.write(s, PotionGrade.of(grade));
        return s;
    }

    private static ItemStack on(ItemStack drink, BrewBase base) {
        ItemStack s = drink.copyWithCount(1);
        BrewBase.write(s, new BrewBase.Poured(base, 3));
        return s;
    }

    private static int effect(ItemStack potion, Holder<MobEffect> effect) {
        PotionContents pc = potion.get(DataComponents.POTION_CONTENTS);
        for (MobEffectInstance e : pc == null ? List.<MobEffectInstance>of() : pc.getAllEffects()) {
            if (e.is(effect)) {
                return e.getDuration();
            }
        }
        return 0;
    }

    private static int left(ServerPlayer p, Holder<MobEffect> effect) {
        MobEffectInstance e = p.getEffect(effect);
        return e == null ? 0 : e.getDuration();
    }
}
