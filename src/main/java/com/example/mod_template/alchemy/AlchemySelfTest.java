package com.example.mod_template.alchemy;

import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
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

    private static void later(ServerLevel level, int ticks) {
        ((net.minecraft.world.level.storage.ServerLevelData) level.getLevelData()).setGameTime(level.getGameTime() + ticks);
    }

    private static void sneakUse(ServerPlayer player, CircleBlockEntity circle) {
        player.setShiftKeyDown(true);
        circle.use(player, InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setShiftKeyDown(false);
    }

    /** «Рівноцінний обмін»: the shown price is the charged price, a held button does not confirm, level 100 takes only its rest. */
    private static boolean exchangeCheck(ServerLevel level, ServerPlayer player, PlayerProfessions data, CircleBlockEntity circle,
                                         List<String> out) {
        level.setDayTime(level.getDayTime() + 24000L); // a day of its own: the limit of this one may be spent by earlier runs
        data.setLevel(Profession.ALCHEMIST, 90);
        data.learnAll(Profession.ALCHEMIST, List.of("transmuter_seal", "equivalent_exchange"));
        player.setExperienceLevels(0);
        player.setExperiencePoints(0);
        player.giveExperiencePoints(400);
        long before = PlayerProfessions.cumulativeXp(data.level(Profession.ALCHEMIST), data.get(Profession.ALCHEMIST).xp());
        later(level, 40);
        sneakUse(player, circle);
        boolean shownOnly = points(player) == 400;
        later(level, 4);
        sneakUse(player, circle);
        boolean heldOnly = points(player) == 400;
        later(level, 12);
        player.giveExperiencePoints(80); // more points than were shown: the agreed 400 are taken, not 480
        sneakUse(player, circle);
        long gained = PlayerProfessions.cumulativeXp(data.level(Profession.ALCHEMIST), data.get(Profession.ALCHEMIST).xp()) - before;
        boolean paid = gained == 100 && Math.abs(points(player) - 80) <= 1;

        // ten experience short of level 100
        data.setLevel(Profession.ALCHEMIST, 99);
        data.addXp(Profession.ALCHEMIST, data.get(Profession.ALCHEMIST).xpNeeded() - 10);
        player.giveExperiencePoints(320);
        later(level, 40);
        sneakUse(player, circle);
        later(level, 12);
        sneakUse(player, circle);
        boolean rest = data.level(Profession.ALCHEMIST) == 100 && Math.abs(points(player) - 360) <= 1;
        boolean ok = shownOnly && heldOnly && paid && rest;
        out.add("exchange: shown " + shownOnly + ", held " + heldOnly + ", 400 points -> " + gained + ", left " + points(player)
            + " after the last ten to 100" + (ok ? " ok" : " FAIL"));
        player.setExperienceLevels(0);
        player.setExperiencePoints(0);
        return ok;
    }

    private static int points(ServerPlayer p) {
        return CircleBlockEntity.spendableXp(p.experienceLevel, p.experienceProgress, p.getXpNeededForNextLevel());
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
            && Alchemy.openingAt(5) == 1 + lne("apple_juice") && Alchemy.openingAt(50) == 4 + lne("enchanted_ale") + lne("inferno_chilli_oil")
                + com.example.mod_template.alchemy.formula.Catalyst.present().stream().filter(c -> c.level() == 50).count()
            && oilLevel("poison_oil") == 25 && oilLevel("fire_oil") == 45 && oilLevel("weakness_oil") == 55
            && oilLevel("frost_oil") == 75 && oilLevel("blessed_oil") == 85;
        ok &= levels;
        out.add("levels " + levels);

        // mortar: 8 pristine browncaps, a great grind → 4 pristine mushroom powders (the grade is kept, never stepped up)
        level.setBlock(pos, AlchemyContent.MORTAR.defaultBlockState(), Block.UPDATE_ALL);
        MortarBlockEntity mortar = (MortarBlockEntity) level.getBlockEntity(pos);
        ItemStack herbs = new ItemStack(GatherKind.HERB.drop(0), 8);
        HerbQuality.writeToStack(herbs, HerbQuality.PRISTINE);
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

        // table: 2 pristine reed powders + wart + bottles (+ a tier IV essence); a stirred batch comes out perfect and longer
        BlockPos tp = pos.offset(3, 0, 0);
        BlockState left = BlockRegistry.ALCHEMY_TABLE.defaultBlockState().setValue(AlchemyTableBlock.FACING, Direction.NORTH)
            .setValue(AlchemyTableBlock.CHEST_TYPE, ChestType.LEFT);
        level.setBlock(tp, left, Block.UPDATE_ALL);
        level.setBlock(tp.relative(Direction.NORTH.getClockWise()), left.setValue(AlchemyTableBlock.CHEST_TYPE, ChestType.RIGHT),
            Block.UPDATE_ALL);
        AlchemyTableBlockEntity table = (AlchemyTableBlockEntity) level.getBlockEntity(tp);
        ItemStack reeds = new ItemStack(AlchemyContent.powder(GatherKind.REED), 2);
        HerbQuality.writeToStack(reeds, HerbQuality.PRISTINE);
        table.setItem(0, reeds);
        table.setItem(1, new ItemStack(Items.NETHER_WART));
        table.setItem(2, new ItemStack(Items.GLASS_BOTTLE, 3));
        // a tier IV essence of whichever plant has one (not every plant drops an essence at every tier)
        net.minecraft.world.item.Item essence = null;
        for (GatherKind k : GatherKind.values()) {
            if (k != GatherKind.VITALITY && essence == null) {
                try {
                    essence = k.extra(3);
                } catch (RuntimeException ignored) {
                    // this plant has no fourth tier
                }
            }
        }
        if (essence != null) {
            table.setItem(3, new ItemStack(essence));
        }
        data.forceRank(Profession.ALCHEMIST, "brewer_seal", 1);
        table.leaveToTable(player);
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
            && duration > 3600 * 1.6f && brewed.getMaxStackSize() == 16 && PotionGrade.graded(brewed)
            && PotionGrade.read(brewed).starText().equals("★★★★");
        ok &= tableOk;
        boolean essenceKept = table.getItem(3).isEmpty() && PotionGrade.essence(brewed) == 20;
        ItemStack boosted = brewed.copy();
        Alchemy.applyEssence(boosted, 3);
        PotionContents bpc = boosted.get(DataComponents.POTION_CONTENTS);
        int boostedTicks = bpc == null || !bpc.hasEffects() ? 0 : bpc.getAllEffects().iterator().next().getDuration();
        boolean essenceOk = essenceKept && PotionGrade.read(boosted) == PotionGrade.read(brewed)
            && Math.abs(boostedTicks - duration * 1.2) <= 2 && Alchemy.essenceTier(new ItemStack(GatherKind.HERB.extra(1))) == 1
            && Alchemy.essenceTier(new ItemStack(Items.NETHER_WART)) < 0;
        ok &= essenceOk;
        out.add("essence: +" + PotionGrade.essence(brewed) + "%, " + duration + " -> " + boostedTicks + (essenceOk ? " ok" : " FAIL"));
        out.add("table: stirred " + stir + ", " + brewed.getCount() + " × " + PotionGrade.read(brewed).name().toLowerCase()
            + " for " + duration + " ticks" + (tableOk ? " ok" : " FAIL"));

        // unstirred batch: plain at best
        boolean plain = Alchemy.batchGrade(3, -1, Alchemy.Brewer.NONE, level.random) == PotionGrade.PLAIN;
        // a real unstirred batch of ungraded powders: every potion carries ★★ (the slot star and the tooltip line read it)
        table.setItem(4, ItemStack.EMPTY);
        table.setItem(0, new ItemStack(AlchemyContent.powder(GatherKind.REED), 2));
        table.setItem(1, new ItemStack(Items.NETHER_WART));
        table.setItem(2, new ItemStack(Items.GLASS_BOTTLE, 3));
        table.setItem(3, ItemStack.EMPTY);
        table.leaveToTable(player);
        for (int i = 0; i < 600 && table.getItem(4).isEmpty(); i++) {
            AlchemyTableBlockEntity.tick(level, tp, level.getBlockState(tp), table);
        }
        ItemStack plainBrew = table.getItem(4).copy();
        table.setItem(4, ItemStack.EMPTY);
        boolean plainStars = !plainBrew.isEmpty() && PotionGrade.graded(plainBrew) && PotionGrade.brewed(plainBrew)
            && PotionGrade.read(plainBrew) == PotionGrade.PLAIN && PotionGrade.read(plainBrew).stars() == 2;
        ok &= plain && plainStars;
        out.add("unstirred plain " + plain + ", table batch " + (plainBrew.isEmpty() ? "none" : PotionGrade.read(plainBrew).starText())
            + (plainStars ? " ok" : " FAIL"));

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
        boolean alembicOk = distilling && amp >= 1 && PotionGrade.read(conc) == PotionGrade.read(brewed);
        ok &= alembicOk;
        out.add("alembic: game " + distilling + ", concentrate level " + (amp + 1) + " grade " + PotionGrade.read(conc).name().toLowerCase() + (alembicOk ? " ok" : " FAIL"));

        ok &= HandTableTest.run(level, player, table, tp, alembic, brewed, out);
        ok &= com.example.mod_template.alchemy.ether.EtherCheck.run(level, player, table, tp, out);

        // circle: no metal any more. 4 pristine reed powders → 3 pristine moss powders (the target in the other hand)
        BlockPos cp = pos.offset(0, 0, 2);
        level.setBlock(cp, AlchemyContent.CIRCLE.defaultBlockState(), Block.UPDATE_ALL);
        CircleBlockEntity circle = (CircleBlockEntity) level.getBlockEntity(cp);
        data.forceRank(Profession.ALCHEMIST, "transmuter_seal", 1);
        data.forceRank(Profession.ALCHEMIST, "ore_to_metal", 1);
        data.forceRank(Profession.ALCHEMIST, "metal_to_gem", 1);
        data.forceRank(Profession.ALCHEMIST, "solvent", 1);
        ItemStack reedIn = new ItemStack(AlchemyContent.powder(GatherKind.REED), 4);
        HerbQuality.writeToStack(reedIn, HerbQuality.PRISTINE);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(AlchemyContent.powder(GatherKind.MOSS)));
        circle.use(player, InteractionHand.MAIN_HAND, reedIn);
        circle.use(player, InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        boolean tracing = circle.inGame();
        circle.played(player, 2);
        ItemStack moss = find(player, AlchemyContent.powder(GatherKind.MOSS));
        boolean swapOk = tracing && moss.getCount() == 3 && HerbQuality.readFromStack(moss) == HerbQuality.PRISTINE
            && circle.item(0).isEmpty();
        // ether goes the same way, stars and all; storm is only caught
        var sea = com.example.mod_template.alchemy.ether.Ether.WATER;
        var storm = com.example.mod_template.alchemy.ether.Ether.STORM;
        player.setItemInHand(InteractionHand.OFF_HAND, com.example.mod_template.alchemy.ether.EtherContent.flask(storm, 1));
        ItemStack etherIn = com.example.mod_template.alchemy.ether.EtherContent.flask(sea, 3).copyWithCount(4);
        swapOk &= CircleBlockEntity.plan(player, etherIn, null) == null;
        player.setItemInHand(InteractionHand.OFF_HAND, com.example.mod_template.alchemy.ether.EtherContent.flask(com.example.mod_template.alchemy.ether.Ether.FIRE, 1));
        circle.use(player, InteractionHand.MAIN_HAND, etherIn);
        circle.use(player, InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        circle.played(player, 2);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        ItemStack fire = find(player, com.example.mod_template.alchemy.ether.EtherContent.flask(com.example.mod_template.alchemy.ether.Ether.FIRE));
        swapOk &= fire.getCount() == 3 && HerbQuality.readFromStack(fire).level() == 3 && circle.item(0).isEmpty();
        // 16 pristine herb powders → 1 essence of that plant
        ItemStack herbIn = new ItemStack(AlchemyContent.powder(GatherKind.HERB), 16);
        HerbQuality.writeToStack(herbIn, HerbQuality.PRISTINE);
        circle.use(player, InteractionHand.MAIN_HAND, herbIn);
        circle.use(player, InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        circle.played(player, 2);
        net.minecraft.world.item.Item wanted = CircleBlockEntity.essenceOf(AlchemyContent.powder(GatherKind.HERB));
        boolean essenceMade = wanted != null && find(player, wanted).getCount() == 1 && circle.item(0).isEmpty();
        // dissolve: 10 chests give back 30% of their planks (3 of each of 8)
        circle.use(player, InteractionHand.MAIN_HAND, new ItemStack(Items.CHEST, 10));
        circle.use(player, InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        circle.played(player, 2);
        int planks = 0;
        for (ItemStack st : player.getInventory().items) {
            planks += st.is(net.minecraft.tags.ItemTags.PLANKS) ? st.getCount() : 0;
        }
        boolean dissolved = planks == 24 && circle.item(0).isEmpty();
        data.forceRank(Profession.ALCHEMIST, "equivalent_exchange", 1);
        player.giveExperiencePoints(40);
        int beforeExchange = player.totalExperience;
        player.setShiftKeyDown(true);
        circle.use(player, InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setShiftKeyDown(false);
        boolean maxProtected = player.totalExperience == beforeExchange;
        player.giveExperiencePoints(-40);
        out.add("max level exchange protected " + maxProtected);
        boolean exchanged = exchangeCheck(level, player, data, circle, out);
        boolean circleOk = swapOk && essenceMade && dissolved && maxProtected && exchanged;
        ok &= circleOk;
        out.add("circle: reagent 4->3 " + swapOk + ", essence " + essenceMade + ", dissolve " + planks + (circleOk ? " ok" : " FAIL"));

        ok &= shelfCheck(level, player, tp, out);

        // potion power: strong brew never on a plain batch, never more than one level over the recipe
        Alchemy.Brewer strongBrewer = new Alchemy.Brewer(0, 0, 3, 0, 0, 0, 0, false);
        boolean plainRefused = true;
        boolean boosted1 = false;
        boolean capped = true;
        for (int i = 0; i < 300; i++) {
            ItemStack a = PotionContents.createItemStack(Items.POTION, net.minecraft.world.item.alchemy.Potions.SWIFTNESS);
            Alchemy.bake(a, PotionGrade.PLAIN, strongBrewer, level.random);
            plainRefused &= amplifier(a) == 0;
            ItemStack b = PotionContents.createItemStack(Items.POTION, net.minecraft.world.item.alchemy.Potions.SWIFTNESS);
            Alchemy.bake(b, PotionGrade.PERFECT, strongBrewer, level.random);
            boosted1 |= amplifier(b) == 1;
            AlembicBlockEntity.concentrate(b, 2, level.random);
            capped &= amplifier(b) <= 1;
        }
        boolean powerOk = plainRefused && boosted1 && capped;
        ok &= powerOk;
        out.add("power: plain refused " + plainRefused + ", strong seen " + boosted1 + ", amp <= base+1 " + capped + (powerOk ? " ok" : " FAIL"));

        // healing: tier V heals 60%, VI has sickness too, one shared 30 s cooldown
        var heal5 = (net.ledok.potions_ld.items.PercentageHealItem) net.ledok.potions_ld.registry.ItemRegistry.HEALING_POTION_5;
        var heal6 = (net.ledok.potions_ld.items.PercentageHealItem) net.ledok.potions_ld.registry.ItemRegistry.HEALING_POTION_6;
        player.setHealth(1f);
        new ItemStack(heal6).finishUsingItem(level, player);
        boolean shared = player.getCooldowns().isOnCooldown(net.ledok.potions_ld.registry.ItemRegistry.HEALING_POTION_1)
            && player.getCooldowns().isOnCooldown(heal5);
        player.getCooldowns().removeCooldown(heal5);
        player.getCooldowns().removeCooldown(net.ledok.potions_ld.registry.ItemRegistry.HEALING_POTION_1);
        player.getCooldowns().removeCooldown(heal6);
        player.removeAllEffects();
        boolean healOk = Math.abs(heal5.healPercentage() - 0.6f) < 1e-4 && heal6.givesSickness() && shared;
        // the combined potency is capped at x1.4: III 49%, IV 70%, V 84%, VI 100%; a concentrate is one tier up (V -> 75%, VI refused)
        var healTiers = new net.ledok.potions_ld.items.PercentageHealItem[]{
            (net.ledok.potions_ld.items.PercentageHealItem) net.ledok.potions_ld.registry.ItemRegistry.HEALING_POTION_3,
            (net.ledok.potions_ld.items.PercentageHealItem) net.ledok.potions_ld.registry.ItemRegistry.HEALING_POTION_4, heal5, heal6};
        int[] wantPct = {49, 70, 84, 100};
        StringBuilder healPcts = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            ItemStack hs = new ItemStack(healTiers[i]);
            Alchemy.bake(hs, PotionGrade.PERFECT, new Alchemy.Brewer(0, 0, 0, 0, 2, 0, 0, false), level.random);
            int pct = Math.round(healTiers[i].healFor(hs) * 100);
            healPcts.append(pct).append("% ");
            healOk &= pct == wantPct[i];
        }
        ItemStack conc5 = new ItemStack(heal5);
        PotionGrade.flag(conc5, PotionGrade.CONCENTRATE);
        healOk &= Math.round(heal5.healFor(conc5) * 100) == 75 && !heal6.canConcentrate() && heal5.canConcentrate();
        out.add("healing cap: " + healPcts);
        ok &= healOk;
        out.add("healing: V " + Math.round(heal5.healPercentage() * 100) + "%, VI sickness " + heal6.givesSickness() + ", shared cooldown " + shared
            + (healOk ? " ok" : " FAIL"));

        // Craftsmen's Insight: flat +20% whatever its level; +15% from a Grand Elixir
        player.removeAllEffects();
        player.addEffect(new MobEffectInstance(ProfessionEffects.CRAFTSMEN_INSIGHT, 200, 3));
        int insight = ProfessionEffects.scaleXp(player, Profession.ALCHEMIST, 100);
        player.removeAllEffects();
        player.addEffect(new MobEffectInstance(ProfessionEffects.CRAFTSMEN_INSIGHT_GRAND, 200, 1));
        int grand = ProfessionEffects.scaleXp(player, Profession.ALCHEMIST, 100);
        player.removeAllEffects();
        boolean insightOk = insight == 120 && grand == 115;
        ok &= insightOk;
        out.add("insight: " + insight + " / grand " + grand + (insightOk ? " ok" : " FAIL"));

        // vanilla mixes at the table: splash from 10, lingering from 20, plain open
        boolean splash = Alchemy.recipeLevel(com.example.mod_template.ModTemplate.id("brewing/potion/swiftness/gunpowder")) == 10
            && Alchemy.recipeLevel(com.example.mod_template.ModTemplate.id("brewing/splash_potion/swiftness/dragon_breath")) == 20
            && Alchemy.recipeLevel(com.example.mod_template.ModTemplate.id("brewing/potion/swiftness/redstone")) == 50
            && Alchemy.recipeLevel(com.example.mod_template.ModTemplate.id("brewing/potion/water/nether_wart")) == 0;
        ok &= splash;
        out.add("splash level 10 " + splash);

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
        WeaponOil.rub(player, InteractionHand.MAIN_HAND);
        var coat = WeaponOil.coat(player.getOffhandItem());
        boolean perksOk = poisonTicks == 70 && drink == 8 && coat != null && coat.getInt("hits") == 8;
        ok &= perksOk;
        out.add("perks: poison " + poisonTicks + " ticks, drink " + drink + " ticks, oil " + (coat == null ? 0 : coat.getInt("hits"))
            + " blows" + (perksOk ? " ok" : " FAIL"));

        // every oil does its own thing on a real blow (the hook is LivingEntity.hurt, so BetterCombat swings count too)
        player.removeAllEffects();
        StringBuilder oilReport = new StringBuilder();
        boolean oilsOk = AlchemyContent.oils().size() == OilKind.values().length;
        for (net.minecraft.world.item.Item oilItem : AlchemyContent.oils()) {
            int oilKind = ((WeaponOil) oilItem).kind();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(oilItem));
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_SWORD));
            WeaponOil.rub(player, InteractionHand.MAIN_HAND);
            player.setItemInHand(InteractionHand.MAIN_HAND, player.getOffhandItem());
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            var oiledCoat = WeaponOil.coat(player.getMainHandItem());
            var victimType = oilKind == WeaponOil.BLESSED ? net.minecraft.world.entity.EntityType.ZOMBIE : net.minecraft.world.entity.EntityType.PIG;
            net.minecraft.world.entity.LivingEntity victim = victimType.create(level);
            boolean struck = false;
            if (victim != null && oiledCoat != null) {
                victim.moveTo(pos.getX() + 8.5, pos.getY(), pos.getZ() + 1.5, 0, 0);
                level.addFreshEntity(victim);
                float healthBefore = victim.getHealth();
                int blowsBefore = oiledCoat.getInt("hits");
                victim.hurt(level.damageSources().playerAttack(player), 2f);
                float dealtDamage = healthBefore - victim.getHealth();
                var coatLeft = WeaponOil.coat(player.getMainHandItem());
                boolean acted = switch (oilKind) {
                    case WeaponOil.POISON -> victim.hasEffect(MobEffects.POISON);
                    case WeaponOil.FROST -> victim.hasEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    case WeaponOil.WEAKNESS -> victim.hasEffect(MobEffects.WEAKNESS);
                    case WeaponOil.BLESSED -> dealtDamage > 2.2f;
                    default -> victim.getRemainingFireTicks() <= 0; // no plain burning: the stats do the work
                };
                // and every stat of the oil stands on the weapon
                var written = player.getMainHandItem().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,
                    net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY).modifiers();
                acted &= !OilKind.of(oilKind).lines(1).isEmpty() || OilKind.of(oilKind).ether() != null;
                for (OilKind.Line line : OilKind.of(oilKind).lines(1)) {
                    acted &= written.stream().anyMatch(e -> e.attribute().equals(line.attribute())
                        && Math.abs(e.modifier().amount() - line.percent() / 100.0) < 1e-6);
                }
                struck = acted && coatLeft != null && coatLeft.getInt("hits") == blowsBefore - 1 && coatLeft.getInt("kind") == oilKind;
                victim.discard();
            }
            oilsOk &= struck;
            oilReport.append(WeaponOil.id(oilKind)).append(struck ? " ok " : " FAIL ");
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        ok &= oilsOk;
        out.add("oils: " + oilReport.toString().trim() + (oilsOk ? " (ok)" : " (FAIL)"));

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
            int lnePlain = player.getActiveEffects().stream().filter(e -> !e.getEffect().getRegisteredName().startsWith("potions_ld:")).mapToInt(net.minecraft.world.effect.MobEffectInstance::getDuration).max().orElse(0);
            player.removeAllEffects();
            ItemStack lneBrewed = new ItemStack(juice.get());
            Alchemy.bake(lneBrewed, PotionGrade.PERFECT, Alchemy.Brewer.NONE, level.getRandom());
            BrewedDrinks.begin(lneBrewed);
            lneBrewed.finishUsingItem(level, player);
            BrewedDrinks.end();
            int strong = player.getActiveEffects().stream().filter(e -> !e.getEffect().getRegisteredName().startsWith("potions_ld:")).mapToInt(net.minecraft.world.effect.MobEffectInstance::getDuration).max().orElse(0);
            player.removeAllEffects();
            // what the tooltip draws (BrewedDrinks.brewedEffects) is what the drink really gives
            int promisedPlain = BrewedDrinks.drinkEffects(new ItemStack(juice.get())).stream().mapToInt(MobEffectInstance::getDuration).max().orElse(-1);
            int promised = BrewedDrinks.brewedEffects(lneBrewed).stream().mapToInt(MobEffectInstance::getDuration).max().orElse(-1);
            boolean lneDrink = recipe && lnePlain > 0 && Math.abs(strong - lnePlain * 1.6) <= 2 && Alchemy.recipeLevel(
                net.minecraft.resources.ResourceLocation.parse("mod_template:alchemy/lne/apple_juice")) == 5
                && promisedPlain == lnePlain && promised == strong && PotionGrade.read(lneBrewed).stars() == 4;
            ok &= lneDrink;
            out.add("lne drink: recipe " + recipe + ", " + lnePlain + " -> " + strong + ", tooltip " + promisedPlain + " -> " + promised
                + (lneDrink ? " ok" : " FAIL"));
        } else {
            out.add("lne drink: no loot_n_explore");
        }

        player.setGameMode(mode);
        return String.join("; ", out) + (ok ? " (ok)" : " (FAIL)");
    }

    /** The shelf over the table: put, take, tidied, seen by the table; and the lamp set to an ether. */
    private static boolean shelfCheck(ServerLevel level, ServerPlayer player, BlockPos table, List<String> out) {
        List<ItemStack> pockets = new ArrayList<>();
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            pockets.add(player.getInventory().items.get(i));
            player.getInventory().items.set(i, ItemStack.EMPTY);
        }
        BlockPos at = table.above();
        BlockState was = level.getBlockState(at);
        boolean places = true;
        ShelfBlockEntity shelf = null;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            level.setBlock(at, AlchemyContent.SHELF.defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, d), Block.UPDATE_ALL);
            shelf = (ShelfBlockEntity) level.getBlockEntity(at);
            for (int n = 0; n < ShelfBlockEntity.NOOKS; n++) {
                places &= shelf.nookAt(shelf.inFront(n)) == n;
            }
        }
        ItemStack powder = new ItemStack(AlchemyContent.powder(GatherKind.HERB), 10);
        ItemStack ether = com.example.mod_template.alchemy.ether.EtherContent.flask(com.example.mod_template.alchemy.ether.Ether.WATER, 2);
        boolean put = shelf.put(player, powder, 5) && powder.isEmpty() && shelf.getItem(5).getCount() == 10
            && !level.getBlockState(at).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)
            && shelf.put(player, ether, 5) && shelf.getItem(0).is(com.example.mod_template.alchemy.ether.EtherContent.flask(com.example.mod_template.alchemy.ether.Ether.WATER))
            && level.getBlockState(at).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)
            && !shelf.put(player, new ItemStack(Items.IRON_SWORD), 7) && shelf.getItem(7).isEmpty();
        player.getInventory().items.set(12, new ItemStack(AlchemyContent.powder(GatherKind.HERB), 6));
        player.getInventory().items.set(13, new ItemStack(Items.COBBLESTONE, 6));
        shelf.tidy(player);
        boolean tidied = player.getInventory().items.get(12).isEmpty() && player.getInventory().items.get(13).getCount() == 6 && shelf.getItem(5).getCount() == 16;
        var seen = com.example.mod_template.alchemy.brew.BrewStores.of(player, table, level.getBlockState(table), List.of(
            new net.ledok.potions_ld.recipe.CountedIngredient(net.minecraft.world.item.crafting.Ingredient.of(AlchemyContent.powder(GatherKind.HERB)), 2))).stored();
        boolean forTable = seen.stream().mapToInt(ItemStack::getCount).sum() >= 16;
        ShelfBlockEntity again = new ShelfBlockEntity(at, level.getBlockState(at));
        again.loadWithComponents(shelf.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        boolean saved = again.getItem(5).getCount() == 16 && !again.getItem(0).isEmpty();
        player.getInventory().selected = 0;
        boolean taken = shelf.take(player, 5) && player.getMainHandItem().getCount() == 16 && shelf.getItem(5).isEmpty();
        shelf.clearContent();
        level.setBlock(at, was, Block.UPDATE_ALL);

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(com.example.mod_template.alchemy.ether.EtherContent.LAMP));
        player.setItemInHand(InteractionHand.OFF_HAND, com.example.mod_template.alchemy.ether.EtherContent.flask(com.example.mod_template.alchemy.ether.Ether.WATER, 1));
        player.setShiftKeyDown(true);
        player.getMainHandItem().use(level, player, InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        player.stopUsingItem();
        boolean tuned = com.example.mod_template.alchemy.ether.EtherLamp.tuned(player.getMainHandItem()) == com.example.mod_template.alchemy.ether.Ether.WATER;
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        for (int i = 0; i < pockets.size(); i++) {
            player.getInventory().items.set(i, pockets.get(i));
        }
        boolean fine = places && put && tidied && forTable && saved && taken && tuned;
        out.add("shelf: places " + places + ", put " + put + ", tidied " + tidied + ", the table sees it " + forTable + ", saved " + saved
            + ", taken " + taken + "; lamp set " + tuned + (fine ? " ok" : " FAIL"));
        return fine;
    }

    private static int oilLevel(String oil) {
        return Alchemy.recipeLevel(com.example.mod_template.ModTemplate.id("alchemy/" + oil));
    }

    private static int amplifier(ItemStack stack) {
        PotionContents pc = stack.get(DataComponents.POTION_CONTENTS);
        return pc == null || !pc.hasEffects() ? -1 : pc.getAllEffects().iterator().next().getAmplifier();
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
