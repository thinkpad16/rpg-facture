package com.example.mod_template.farmer;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Development check, off unless the game runs with {@code -Dmod_template.farmerSelfTest=true}
 * ({@code ./gradlew runClient -PquickPlay="New World" -PfarmerSelfTest}).
 *
 * <p>A moment after the player joins, every crop the {@link CropCatalog} knows is grown ripe high in the air and
 * harvested three ways: picked with a right click, broken by the player's hand, and broken by "a machine" (no player).
 * The player is made a farmer first. The report says for every crop whether the hand harvest paid experience and
 * whether the machine paid none; a crop that paid nothing by hand is a failure. It goes to
 * {@code run/mod_template/farmer_selftest.txt} and a summary to the log.
 *
 * <p>It changes the test world: the player's inventory is emptied, they become a level-50 farmer.
 */
public final class FarmerSelfTest {

    private static final boolean ENABLED = Boolean.getBoolean("mod_template.farmerSelfTest");
    private static final int DELAY_TICKS = 60;
    private static final int ROW = 12;

    private static ServerPlayer pending;
    private static int countdown;
    private static boolean joined;

    private FarmerSelfTest() {
    }

    public static void init() {
        if (!ENABLED) {
            return;
        }
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (joined) {
                return; // the checks' own second player
            }
            joined = true;
            pending = handler.getPlayer();
            countdown = DELAY_TICKS;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (pending != null && --countdown <= 0) {
                ServerPlayer player = pending;
                pending = null;
                run(player);
            }
        });
    }

    private static void run(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        PlayerProfessions data = ProfessionService.get(player);
        if (!data.isChosen(Profession.FARMER)) {
            for (Profession p : data.chosenProfessions()) {
                data.abandon(p);
            }
            data.choose(Profession.FARMER);
        }
        data.setLevel(Profession.FARMER, 50);
        ProfessionService.changed(player);
        player.getInventory().clearContent();
        HarvestDiary.of(player).clear();

        List<CropCatalog.CropInfo> crops = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            CropCatalog.CropInfo info = CropCatalog.identify(block.defaultBlockState());
            if (info != null && info.kind() != CropCatalog.Kind.FRUIT) {
                crops.add(info);
            }
        }
        BlockPos origin = player.blockPosition().offset(3, 25, 3);
        List<String> lines = new ArrayList<>();
        lines.add("# block\tkind\trank\tripe-state\tpick: xp/items\thand-break: xp/items\tmachine-break: xp\tverdict");
        List<String> failed = new ArrayList<>();
        List<String> earlyUnpaid = new ArrayList<>();
        int pickOk = 0;
        int breakOk = 0;
        int machineLeaks = 0;
        for (int i = 0; i < crops.size(); i++) {
            CropCatalog.CropInfo crop = crops.get(i);
            BlockPos pos = origin.offset((i % ROW) * 3, 0, (i / ROW) * 3);
            BlockState ripe = CropCatalog.ripeState(crop.block().defaultBlockState());

            // 1. pick with a right click
            plant(level, pos, ripe);
            long xp0 = totalXp(data);
            player.getInventory().clearContent();
            try {
                // the way the game does it: the click with the (empty) hand first, then the plain click
                BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
                ItemInteractionResult withItem = ripe.useItemOn(ItemStack.EMPTY, level, player, InteractionHand.MAIN_HAND, hit);
                if (withItem == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
                    ripe.useWithoutItem(level, player, hit);
                }
            } catch (RuntimeException e) {
                ModTemplate.LOGGER.warn("Self-test pick of {} threw", crop.id(), e);
            }
            int pickItems = collect(level, pos) + countInventory(player);
            long pickXp = totalXp(data) - xp0;

            // 2. break by hand
            plant(level, pos, ripe);
            long xp1 = totalXp(data);
            level.destroyBlock(pos, true, player);
            int breakItems = collect(level, pos);
            long breakXp = totalXp(data) - xp1;

            // 3. break by a machine
            plant(level, pos, ripe);
            long xp2 = totalXp(data);
            level.destroyBlock(pos, true, null);
            collect(level, pos);
            long machineXp = totalXp(data) - xp2;

            // 4. a bush or bough picked at every earlier stage: whatever it gives must pay
            String early = "";
            if (crop.kind() == CropCatalog.Kind.BUSH || crop.kind() == CropCatalog.Kind.ORCHARD) {
                early = earlyUnpaid(level, player, data, pos, ripe);
                if (!early.isEmpty()) {
                    earlyUnpaid.add(crop.id() + " " + early);
                }
            }

            clear(level, pos);
            boolean handOk = pickXp > 0 || breakXp > 0;
            pickOk += pickXp > 0 ? 1 : 0;
            breakOk += breakXp > 0 ? 1 : 0;
            machineLeaks += machineXp > 0 ? 1 : 0;
            String verdict = !handOk ? "FAIL: no experience by hand" : machineXp > 0 ? "FAIL: machine paid"
                : !early.isEmpty() ? "FAIL: picked early, unpaid (" + early + ")" : "ok";
            if (!verdict.equals("ok")) {
                failed.add(crop.id().toString());
            }
            lines.add(crop.id() + "\t" + crop.kind().id() + "\t" + crop.tier() + "\t" + CropCatalog.isRipe(ripe)
                + "\t" + pickXp + "/" + pickItems + "\t" + breakXp + "/" + breakItems + "\t" + machineXp + "\t" + verdict);
        }
        player.getInventory().clearContent();

        // 4. knowledge: a level-1 farmer breaking a crop not open to them yet gets only plain produce and a crumb
        String knowledge = "no locked crop to try";
        CropCatalog.CropInfo hard = crops.stream()
            .filter(c -> com.example.mod_template.unlock.Unlocks.SERVER.cropLevel(c.block()) > 1).findFirst().orElse(null);
        if (hard != null) {
            data.setLevel(Profession.FARMER, 1);
            BlockPos pos = origin.offset(0, 0, -3);
            BlockState ripe = CropCatalog.ripeState(hard.block().defaultBlockState());
            int graded = 0;
            long xp = totalXp(data);
            for (int n = 0; n < 20; n++) {
                plant(level, pos, ripe);
                level.destroyBlock(pos, true, player);
                for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2))) {
                    if (CropQuality.readFromStack(item.getItem()) != CropQuality.NONE) {
                        graded++;
                    }
                }
                clear(level, pos);
            }
            long paid = totalXp(data) - xp;
            knowledge = hard.id() + " at level 1: " + graded + " graded items, " + paid + " xp for 20 harvests"
                + (graded == 0 && paid <= 20 ? " (ok)" : " (FAIL)");
            data.setLevel(Profession.FARMER, 50);
        }
        lines.add("# seed breeding: " + breedingCheck(level, player, origin.offset(8, 0, -7)));
        lines.add("# field work: " + fieldCheck(level, player, origin.offset(8, 0, -7)));
        String bonemeal = bonemealCheck(level, player, origin.offset(3, 0, -3));
        String diary = diaryCheck(level, player, data, origin.offset(6, 0, -3));
        String berries = berryCheck(level, player, data, origin.offset(9, 0, -3));
        // Entity queries can be empty in a neighbouring chunk that has blocks but is not
        // entity-ticking yet. Keep the enclosure above the centre of the joined player's chunk.
        BlockPos enclosure = new BlockPos((player.getBlockX() & ~15) + 8, origin.getY() + 8, (player.getBlockZ() & ~15) + 8);
        String ranch = ranchCheck(level, player, data, enclosure);
        String perks = perksCheck(level, player, data, origin.offset(12, 0, -12));
        String morePerks = FarmerPerksSelfTest.run(level, player, data);
        BlockPos kitchen = player.blockPosition().offset(-8, 2, -8);
        for (BlockPos p : BlockPos.betweenClosed(kitchen.offset(-1, -1, -1), kitchen.offset(8, 3, 6))) {
            level.setBlock(p, p.getY() == kitchen.getY() - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        String cook = com.example.mod_template.cook.CookSelfTest.run(level, player, kitchen);
        String unlocks = com.example.mod_template.unlock.UnlockSelfTest.run(level, player, player.blockPosition().offset(6, 0, 6));
        String smith = com.example.mod_template.smith.SmithSelfTest.run(level, player, player.blockPosition().offset(-3, 0, 2));
        String gather = com.example.mod_template.gather.GatherSelfTest.run(level, player, player.blockPosition().offset(4, 0, -6))
            + "; " + com.example.mod_template.gather.WildForage.selfTest(level, player);
        String alchemy = com.example.mod_template.alchemy.AlchemySelfTest.run(level, player, player.blockPosition().offset(-6, 0, 8));
        String miner = com.example.mod_template.mining.MiningSelfTest.run(level, player);
        String jeweler = com.example.mod_template.jeweler.JewelerSelfTest.run(level, player);
        String smithPerks = com.example.mod_template.smith.SmithPerksSelfTest.run(level, player);
        List<String> talents = talentChecks(level, player);
        ProfessionService.changed(player);
        if ("1".equals(System.getenv("FALLEN_EDEN_FARM_SHOTS"))) {
            var testFarmer = ProfessionService.get(player);
            if (!testFarmer.isChosen(Profession.FARMER)) {
                for (Profession p : testFarmer.chosenProfessions()) testFarmer.abandon(p);
                testFarmer.choose(Profession.FARMER);
            }
            testFarmer.setLevel(Profession.FARMER,100);
            ProfessionService.changed(player);
            lines.add("# farmer unlock QA: " + testFarmer.isChosen(Profession.FARMER) + " level " + testFarmer.level(Profession.FARMER));
        }
        lines.add("# knowledge: " + knowledge);
        lines.add("# bone meal: " + bonemeal);
        lines.add("# diary: " + diary);
        lines.add("# berries: " + berries + "; early picks of every bush and bough unpaid: " + earlyUnpaid
            + (earlyUnpaid.isEmpty() ? " (ok)" : " (FAIL)"));
        lines.add("# ranch: " + ranch);
        lines.add("# farmer perks: " + perks);
        lines.add("# farmer perks in the world: " + morePerks);
        lines.add("# cook: " + cook);
        lines.add("# unlocks: " + unlocks);
        lines.add("# smith: " + smith);
        lines.add("# gatherer: " + gather);
        lines.add("# alchemist: " + alchemy);
        lines.add("# miner: " + miner);
        lines.add("# jeweler: " + jeweler);
        lines.add("# smith perks: " + smithPerks);
        lines.addAll(talents);
        lines.add("# items with a crop rank (for tooltips): " + CropCatalog.itemTiers().size());

        ModTemplate.LOGGER.info("Farmer self-test: {} crops; paid by hand pick {}, by hand break {}; machine paid {}; failed {}: {}; "
                + "knowledge: {}; bone meal: {}; diary: {}; berries: {}; ranch: {}; perks: {}; world perks: {}; cook: {}; unlocks: {}; smith: {}; items with a rank: {}",
            crops.size(), pickOk, breakOk, machineLeaks, failed.size(), failed, knowledge, bonemeal, diary, berries, ranch, perks, morePerks, cook, unlocks, smith,
            CropCatalog.itemTiers().size());
        Path file = FabricLoader.getInstance().getGameDir().resolve(ModTemplate.MOD_ID).resolve("farmer_selftest.txt");
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            ModTemplate.LOGGER.warn("Could not write the self-test report", e);
        }
    }

    /** Every talent's effect without and with it, a second player of the server standing by. */
    private static List<String> talentChecks(ServerLevel level, ServerPlayer player) {
        List<String> out = new ArrayList<>();
        ServerPlayer second = null;
        try {
            second = com.example.mod_template.profession.TalentProbe.join(level, player);
            boolean known = level.getServer().getPlayerList().getPlayers().contains(second);
            out.add("# second player: joined " + known + (known ? " (ok)" : " (FAIL)"));
        } catch (Exception | LinkageError e) {
            ModTemplate.LOGGER.error("Talent checks: the second player could not join", e);
            out.add("# second player: " + e + " (FAIL)");
        }
        ServerPlayer friend = second;
        GameType mode = player.gameMode.getGameModeForPlayer();
        java.util.Map<String, java.util.function.Supplier<String>> all = new java.util.LinkedHashMap<>();
        all.put("gatherer", () -> com.example.mod_template.gather.GatherTalentTest.run(level, player, friend));
        all.put("farmer", () -> FarmerTalentTest.run(level, player));
        all.put("miner", () -> com.example.mod_template.mining.MinerTalentTest.run(level, player));
        all.put("jeweler", () -> com.example.mod_template.jeweler.JewelerTalentTest.run(level, player, friend));
        all.put("cook", () -> com.example.mod_template.cook.CookTalentTest.run(level, player));
        all.put("smith", () -> com.example.mod_template.smith.SmithTalentTest.run(level, player, friend));
        all.put("alchemist", () -> com.example.mod_template.alchemy.AlchemyTalentTest.run(level, player));
        all.forEach((name, test) -> {
            long start = System.currentTimeMillis();
            String line;
            try {
                line = test.get();
            } catch (RuntimeException | LinkageError e) {
                ModTemplate.LOGGER.error("Talent checks: {}", name, e);
                line = e + " (FAIL)";
            }
            out.add("# talents of the " + name + ", " + (System.currentTimeMillis() - start) + " ms: " + line);
        });
        if (second != null) {
            com.example.mod_template.profession.TalentProbe.leave(second);
        }
        player.setGameMode(mode);
        return out;
    }

    /**
     * 40 wheat ripened with bone meal on the richest tended farmland, harvested by hand: each must be marked while it
     * grows, lose the mark when broken, and never come royal (unfed wheat there is royal 12% of the time).
     */
    private static String bonemealCheck(ServerLevel level, ServerPlayer player, BlockPos pos) {
        int notMarked = 0;
        int stillMarked = 0;
        int royal = 0;
        for (int n = 0; n < 40; n++) {
            plant(level, pos, Blocks.WHEAT.defaultBlockState());
            level.setBlock(pos.below(), FarmerContent.TENDED_FARMLAND.defaultBlockState()
                .setValue(TendedFarmlandBlock.FERTILITY, TendedFarmlandBlock.MAX_FERTILITY), Block.UPDATE_CLIENTS);
            for (int i = 0; i < 30 && !CropCatalog.isRipe(level.getBlockState(pos)); i++) {
                BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), level, pos);
            }
            notMarked += BonemealMarks.isMarked(level, pos) ? 0 : 1;
            level.destroyBlock(pos, true, player);
            stillMarked += BonemealMarks.isMarked(level, pos) ? 1 : 0;
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2))) {
                royal += CropQuality.readFromStack(item.getItem()) == CropQuality.FOUR_STARS ? 1 : 0;
            }
            clear(level, pos);
        }
        // a pumpkin stem fed with bone meal passes the mark to its fruit
        plant(level, pos, Blocks.PUMPKIN_STEM.defaultBlockState());
        for (int i = 0; i < 30 && level.getBlockState(pos).is(Blocks.PUMPKIN_STEM); i++) {
            BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), level, pos);
        }
        boolean stemMarked = BonemealMarks.isMarked(level, pos);
        level.destroyBlock(pos, true, player);
        boolean stemCleared = !BonemealMarks.isMarked(level, pos);
        clear(level, pos);
        boolean ok = notMarked == 0 && stillMarked == 0 && royal == 0 && stemMarked && stemCleared;
        return "40 wheat: unmarked " + notMarked + ", mark left after harvest " + stillMarked + ", royal " + royal
            + "; pumpkin stem marked " + stemMarked + ", cleared " + stemCleared + (ok ? " (ok)" : " (FAIL)");
    }

    /** Reuse the field test plot just before it is tilled. Optional crop packs need not be installed. */
    private static String breedingCheck(ServerLevel level, ServerPlayer player, BlockPos center) {
        List<String> ids = GraftCrops.registered();
        boolean mappings = ids.containsAll(List.of("minecraft:wheat", "minecraft:carrot", "minecraft:beetroot", "minecraft:potato"))
            && GraftCrops.compatible("minecraft:carrot", "minecraft:beetroot")
            && !GraftCrops.compatible("minecraft:carrot", "minecraft:wheat")
            && !GraftCrops.compatible("minecraft:carrot", "absent:root")
            && GraftCrops.seed("absent:root").isEmpty() && GraftCrops.fruit("absent:root").isEmpty();
        int pairs = 0;
        for (String id : ids) {
            mappings &= GraftCrops.matchesSeed(id, GraftCrops.seed(id)) && GraftCrops.isFruit(id, GraftCrops.fruit(id))
                && !GraftCrops.compatible(id, id);
            for (String other : ids) {
                if (id.compareTo(other) >= 0) continue;
                boolean compatible = GraftCrops.compatible(id, other);
                mappings &= compatible == GraftCrops.compatible(other, id);
                if (compatible) pairs++;
            }
        }

        int usable = 0, usablePairs = 0;
        for (String id : ids) {
            if (!SeedSelection.plantable(GraftCrops.seed(id)) || GraftCrops.crop(id) == null) continue;
            usable++;
            for (String other : ids) {
                if (id.compareTo(other) < 0 && GraftCrops.compatible(id,other)
                    && SeedSelection.plantable(GraftCrops.seed(other)) && GraftCrops.crop(other) != null) usablePairs++;
            }
        }
        SeedGenome g = new SeedGenome("minecraft:carrot", List.of("minecraft:carrot", "minecraft:beetroot"),
            SeedGenome.FINE | SeedGenome.HARDY, 1);
        ItemStack seed = new ItemStack(Items.CARROT);
        boolean fresh = SeedBreeding.read(seed) == null;
        SeedBreeding.attach(seed, g, 3);
        boolean roundTrip = fresh && g.equals(SeedBreeding.read(seed.copy())) && SeedSelection.quality(seed) == 3;
        ItemStack wrong = new ItemStack(Items.POTATO);
        wrong.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
            seed.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA));
        roundTrip &= SeedBreeding.read(wrong) == null;
        level.setBlockAndUpdate(center.below(), FarmerContent.TENDED_FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(center, Blocks.CARROTS.defaultBlockState());
        boolean planted;
        try {
            SeedSelection.planted(level, center, seed);
            planted = g.equals(SeedBreeding.at(level, center)) && SeedSelection.quality(level, center) == 3;
            SeedHarvest harvest = SeedHarvest.start(player, center, 3, false, 3);
            SeedHarvest failure = SeedHarvest.start(player, center, 3, true, 3);
            if (harvest == null || failure == null) planted = false;
            else {
                var out = harvest.broken(List.of(new ItemStack(Items.CARROT, 5)));
                planted &= g.next().equals(SeedBreeding.read(out.getFirst()))
                    && out.stream().mapToInt(ItemStack::getCount).sum() == 5
                    && out.stream().anyMatch(x -> x.is(Items.BEETROOT))
                    && out.stream().filter(x -> SeedBreeding.read(x) != null).count() == 1;
                var singles = SeedHarvest.start(player, center, 3, false, 3).broken(List.of(
                    new ItemStack(Items.CARROT), new ItemStack(Items.CARROT), new ItemStack(Items.CARROT)));
                planted &= singles.size() == 3 && singles.stream().anyMatch(x -> x.is(Items.BEETROOT));
                var bad = failure.broken(List.of(new ItemStack(Items.CARROT, 4)));
                planted &= g.previous().equals(SeedBreeding.read(bad.getFirst()));
            }
            var rare = new SeedGenome("minecraft:carrot", List.of("minecraft:carrot"), SeedGenome.FINE,1).upgrade(3);
            while (rare.generation() + 1 < rare.target()) rare = rare.next();
            var trial = new ItemStack(Items.CARROT);
            SeedBreeding.attach(trial,rare,2);
            SeedSelection.planted(level,center,trial);
            var unripe = SeedHarvest.start(player,center,2,false,2).broken(List.of(new ItemStack(Items.CARROT,4)));
            planted &= SeedSelection.quality(unripe.getFirst()) == 2 && rare.previous().equals(SeedBreeding.read(unripe.getFirst()));
            var firstRare = SeedHarvest.start(player,center,3,false,2).broken(List.of(new ItemStack(Items.CARROT,4)));
            planted &= SeedSelection.quality(firstRare.getFirst()) == 3 && firstRare.getFirst().getCount() == 1;
            SeedSelection.planted(level,center,firstRare.getFirst(),true);
            var guest = SeedHarvest.start(player,center,3,false,0).broken(List.of(new ItemStack(Items.CARROT,4)));
            planted &= guest.stream().noneMatch(drop -> SeedBreeding.read(drop) != null);
            SeedSelection.planted(level, center, new ItemStack(Items.CARROT));
            planted &= SeedBreeding.at(level, center) == null && SeedSelection.quality(level, center) == 0;
            SeedSelection.planted(level, center, seed);
        } finally {
            SeedSelection.clear(level, center);
        }
        boolean cleared = SeedBreeding.at(level, center) == null && SeedSelection.quality(level, center) == 0;
        boolean preview = false;
        var mainHand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var offHand = net.minecraft.world.InteractionHand.OFF_HAND;
        ItemStack before = player.getOffhandItem(), mainBefore = player.getMainHandItem();
        BlockPos table = player.blockPosition().above(2);
        var original = level.getBlockState(table);
        var previousMode = player.gameMode.getGameModeForPlayer();
        try {
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            level.setBlock(table, SeedSelection.TABLE.defaultBlockState(), 3);
            player.setItemInHand(offHand, ItemStack.EMPTY);
            ItemStack plain = new ItemStack(Items.CARROT,3);
            player.setItemInHand(mainHand,plain);
            boolean offered = SeedBreeding.table(player,table,plain,SeedSelection.Variety.FINE);
            preview = offered && plain.getCount() == 3 && SeedBreeding.read(plain) == null;
            int first = SeedBreeding.ticket(player);
            player.setItemInHand(offHand,new ItemStack(Items.DIRT));
            preview &= !SeedBreeding.confirm(player,first,false) && plain.getCount() == 3;
            player.setItemInHand(offHand,ItemStack.EMPTY);
            SeedBreeding.table(player,table,plain,SeedSelection.Variety.FINE);
            int next = SeedBreeding.ticket(player);
            preview &= SeedBreeding.confirm(player,next,false) && !SeedBreeding.confirm(player,next,false);
            var result = player.getInventory().items.stream().filter(s -> SeedBreeding.read(s) != null).findFirst();
            preview &= result.isPresent() && (player.isCreative() || plain.isEmpty());
            result.ifPresent(s -> s.shrink(1));
            // Exercise the real two-parent transaction, not just the genome arithmetic.
            ItemStack a = new ItemStack(Items.CARROT);
            ItemStack b = new ItemStack(Items.CARROT);
            var fine = new SeedGenome("minecraft:carrot",List.of("minecraft:carrot"),SeedGenome.FINE,1);
            var hardy = new SeedGenome("minecraft:carrot",List.of("minecraft:carrot"),SeedGenome.HARDY,1);
            SeedBreeding.attach(a,fine,2);
            SeedBreeding.attach(b,hardy,2);
            player.setItemInHand(mainHand,a);
            player.setItemInHand(offHand,b);
            SeedBreeding.table(player,table,a,SeedSelection.Variety.FINE);
            int promotion = SeedBreeding.ticket(player);
            preview &= a.getCount() == 1 && b.getCount() == 1 && SeedBreeding.confirm(player,promotion,true);
            preview &= a.isEmpty() && b.isEmpty() && player.getMainHandItem().getCount() == 1
                && fine.upgrade(3).equals(SeedBreeding.read(player.getMainHandItem()))
                && SeedSelection.quality(player.getMainHandItem()) == 2 && !SeedBreeding.confirm(player,promotion,true);
        } finally {
            player.setGameMode(previousMode);
            level.setBlock(table,original,3);
            player.setItemInHand(offHand,before);
            player.setItemInHand(mainHand,mainBefore);
        }
        return "usable=" + usable + " usablePairs=" + usablePairs + " preview=" + preview + " registered=" + ids.size() + " pairs=" + pairs + " mappings=" + mappings
            + " seed=" + roundTrip + " planted=" + planted + " cleared=" + cleared
            + (preview && mappings && pairs > 0 && roundTrip && planted && cleared ? " (ok)" : " (FAIL)");
    }

    private static String fieldCheck(ServerLevel level, ServerPlayer player, BlockPos center) {
        var old = player.position();
        var mode = player.gameMode.getGameModeForPlayer();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(center.getX() + 0.5, center.getY(), center.getZ() + 2.2);
        try {
            for (BlockPos p : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1))) {
                level.setBlockAndUpdate(p.below(), FarmerContent.TENDED_FARMLAND.defaultBlockState()
                    .setValue(TendedFarmlandBlock.FERTILITY, 3));
                level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            }
            ItemStack seeds = new ItemStack(Items.WHEAT_SEEDS, 9);
            SeedSelection.select(seeds, SeedSelection.Variety.FINE, 3);
            var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
            player.setItemInHand(hand, seeds);
            player.setShiftKeyDown(true);
            var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atBottomCenterOf(center),
                net.minecraft.core.Direction.UP, center.below(), false);
            net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(player, level, hand, hit);
            player.setShiftKeyDown(false);
            int sown = 0;
            for (BlockPos p : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1))) {
                if (level.getBlockState(p).is(Blocks.WHEAT) && SeedSelection.quality(level, p) == 3) sown++;
                level.setBlockAndUpdate(p, CropCatalog.ripeState((p.equals(center.east()) ? Blocks.CARROTS : Blocks.WHEAT).defaultBlockState()));
            }
            player.setItemInHand(hand, new ItemStack(FarmerSupplies.SICKLE));
            player.getInventory().add(new ItemStack(Items.WHEAT_SEEDS, 9));
            FarmerPerks.harvestClick(player, level, center, level.getBlockState(center));
            int replanted = 0;
            for (BlockPos p : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1))) {
                BlockState state = level.getBlockState(p);
                if (state.is(p.equals(center.east()) ? Blocks.CARROTS : Blocks.WHEAT) && !CropCatalog.isRipe(state)) replanted++;
            }
            ItemStack bag = new ItemStack(FarmerSupplies.SATCHEL);
            player.setItemInHand(hand, bag);
            ItemStack sample = new ItemStack(Items.WHEAT, 5);
            CropQuality.writeToStack(sample, CropQuality.THREE_STARS);
            ItemEntity pickup = new ItemEntity(level, player.getX(), player.getY(), player.getZ(), sample);
            pickup.setNoPickUpDelay();
            pickup.playerTouch(player);
            boolean packed = pickup.isRemoved() && bag.getOrDefault(net.minecraft.core.component.DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.EMPTY).stream()
                .anyMatch(stack -> stack.getCount() == 5 && CropQuality.readFromStack(stack).level() == 3);
            level.setBlockAndUpdate(center, Blocks.AIR.defaultBlockState());
            SeedSelection.clear(level, center);
            var sowBag = new ItemStack(SeedStorage.BAG);
            player.setItemInHand(hand,sowBag);
            var line = new SeedGenome("minecraft:carrot",List.of("minecraft:carrot"),SeedGenome.FINE,1);
            var carrots = new ItemStack(Items.CARROT,2);
            SeedBreeding.attach(carrots,line,1);
            var picked = new ItemEntity(level,player.getX(),player.getY(),player.getZ(),carrots);
            picked.setNoPickUpDelay();
            picked.playerTouch(player);
            player.setShiftKeyDown(true);
            var used = sowBag.useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit));
            boolean fromBag = used.consumesAction() && level.getBlockState(center).is(Blocks.CARROTS)
                && line.equals(SeedBreeding.at(level,center))
                && sowBag.getOrDefault(net.minecraft.core.component.DataComponents.CONTAINER,
                    net.minecraft.world.item.component.ItemContainerContents.EMPTY).stream()
                    .anyMatch(stack -> stack.getCount() == 1 && line.equals(SeedBreeding.read(stack)));
            boolean success = sown == 9 && seeds.isEmpty() && replanted == 9 && packed && fromBag;
            return "sown=" + sown + " mixed replant=" + replanted + " packed=" + packed + " bagSow=" + fromBag + (success ? " (ok)" : " (FAIL)");
        } finally {
            player.setShiftKeyDown(false);
            player.setPos(old.x, old.y, old.z);
            player.setGameMode(mode);
            player.getInventory().clearContent();
        }
    }

    /** Verify the daily diary and stepped diminishing returns independently of random crop quality. */
    private static String diaryCheck(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos pos) {
        HarvestDiary diary = HarvestDiary.of(player);
        diary.clear();
        BlockState ripe = CropCatalog.ripeState(Blocks.CARROTS.defaultBlockState());
        long first = 0;
        long tired = 0;
        for (int n = 0; n < 34; n++) {
            plant(level, pos, ripe);
            long xp = totalXp(data);
            level.destroyBlock(pos, true, player);
            long paid = totalXp(data) - xp;
            if (n < 10) {
                first += paid;
            } else if (n >= 32) {
                tired += paid;
            }
            clear(level, pos);
        }
        long day = HarvestDiary.gameDay(level.getServer());
        int count = diary.harvestsToday(day, "minecraft:carrots");
        boolean ok = count == 34 && tired > 0 && first > 0 && HarvestDiary.tiredPercent(32) == 90 && HarvestDiary.tiredPercent(160) == 50;
        return "carrots today " + count + ", first ten paid " + first + ", 33rd+34th paid " + tired + (ok ? " (ok)" : " (FAIL)");
    }

    /**
     * Sweet berries the way a player gets them: a right click with an empty hand on a bush at every stage, and a bush
     * broken while it shows berries. Berries show one stage before the bush is full; that early pick pays too (half).
     */
    private static String berryCheck(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos pos) {
        StringBuilder out = new StringBuilder();
        boolean ok = true;
        // age → [xp, berries, starred]
        for (int age = 1; age <= 3; age++) {
            HarvestDiary.of(player).clear();
            long xp = 0;
            int items = 0;
            int starred = 0;
            for (int n = 0; n < 10; n++) {
                plant(level, pos, Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, age));
                level.setBlock(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                player.getInventory().clearContent();
                long before = totalXp(data);
                player.gameMode.useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
                xp += totalXp(data) - before;
                for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2))) {
                    items += item.getItem().getCount();
                    starred += CropQuality.readFromStack(item.getItem()) != CropQuality.NONE ? item.getItem().getCount() : 0;
                }
                clear(level, pos);
            }
            out.append("pick at stage ").append(age).append("/3: ").append(xp).append(" xp, ")
                .append(items).append(" berries (").append(starred).append(" starred); ");
            ok &= age == 1 ? xp == 0 && items == 0 : xp >= 10 && items > 0;
        }
        HarvestDiary.of(player).clear();
        long before = totalXp(data);
        int items = 0;
        for (int n = 0; n < 10; n++) {
            plant(level, pos, Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 2));
            level.setBlock(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.destroyBlock(pos, true, player);
            items += collect(level, pos);
            clear(level, pos);
        }
        long broken = totalXp(data) - before;
        out.append("broken at stage 2/3: ").append(broken).append(" xp, ").append(items).append(" berries");
        ok &= broken >= 10;
        HarvestDiary.of(player).clear();
        return out + (ok ? " (ok)" : " (FAIL)");
    }

    /**
     * The rancher: a calf bred by the farmer is raised; pure-blooded sheep, cows and chickens give starred wool, milk,
     * meat and eggs to the farmer's hand; a sheep sheared by a machine gives plain wool.
     */
    private static String ranchCheck(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos pos) {
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-3, -1, -3), pos.offset(3, -1, 3))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        ItemStack held = player.getMainHandItem().copy();
        boolean ok = true;

        // breeding
        long xp = totalXp(data);
        net.minecraft.world.entity.animal.Cow a = spawn(level, net.minecraft.world.entity.EntityType.COW, pos, Pedigree.NONE);
        net.minecraft.world.entity.animal.Cow b = spawn(level, net.minecraft.world.entity.EntityType.COW, pos, Pedigree.NONE);
        a.setInLove(player);
        b.setInLove(player);
        a.spawnChildFromBreeding(level, b);
        int babyPedigree = -1;
        for (net.minecraft.world.entity.animal.Cow c : level.getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class,
            new AABB(pos).inflate(3), net.minecraft.world.entity.animal.Cow::isBaby)) {
            babyPedigree = Pedigree.of(c);
        }
        long breedXp = totalXp(data) - xp;
        ok &= babyPedigree >= Pedigree.RAISED && breedXp > 0;
        discardAnimals(level, pos);

        // shearing by hand and by a machine
        int[] wool = new int[2];
        xp = totalXp(data);
        for (int n = 0; n < 30; n++) {
            net.minecraft.world.entity.animal.Sheep sheep = spawn(level, net.minecraft.world.entity.EntityType.SHEEP, pos, Pedigree.PURE);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
            sheep.interact(player, InteractionHand.MAIN_HAND);
            countGraded(level, pos, wool);
            sheep.discard();
        }
        long shearXp = totalXp(data) - xp;
        int[] machineWool = new int[2];
        for (int n = 0; n < 10; n++) {
            net.minecraft.world.entity.animal.Sheep sheep = spawn(level, net.minecraft.world.entity.EntityType.SHEEP, pos, Pedigree.PURE);
            sheep.shear(net.minecraft.sounds.SoundSource.BLOCKS);
            countGraded(level, pos, machineWool);
            sheep.discard();
        }
        ok &= wool[1] > 0 && wool[0] > wool[1] && shearXp > 0 && machineWool[0] > 0 && machineWool[1] == 0;

        // milking
        int[] milk = new int[2];
        for (int n = 0; n < 30; n++) {
            net.minecraft.world.entity.animal.Cow cow = spawn(level, net.minecraft.world.entity.EntityType.COW, pos, Pedigree.PURE);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            cow.interact(player, InteractionHand.MAIN_HAND);
            countMilk(player.getMainHandItem(), milk);
            for (int slot = 0; slot < player.getInventory().items.size(); slot++) {
                ItemStack st = player.getInventory().items.get(slot);
                if (st.is(Items.MILK_BUCKET) && slot != player.getInventory().selected) {
                    countMilk(st, milk);
                    player.getInventory().items.set(slot, ItemStack.EMPTY);
                }
            }
            cow.discard();
        }
        ok &= milk[0] >= 30 && milk[1] > 0;

        // slaughter
        int[] meat = new int[2];
        for (int n = 0; n < 20; n++) {
            net.minecraft.world.entity.animal.Cow cow = spawn(level, net.minecraft.world.entity.EntityType.COW, pos, Pedigree.PURE);
            cow.hurt(level.damageSources().playerAttack(player), 1000f);
            countGraded(level, pos, meat);
            cow.discard();
        }
        ok &= meat[1] > 0;

        // eggs
        int[] eggs = new int[2];
        for (int n = 0; n < 30; n++) {
            net.minecraft.world.entity.animal.Chicken hen = spawn(level, net.minecraft.world.entity.EntityType.CHICKEN, pos, Pedigree.PURE);
            hen.eggTime = 1;
            hen.aiStep();
            countGraded(level, pos, eggs);
            hen.discard();
        }
        ok &= eggs[0] > 0 && eggs[1] > 0;

        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        discardAnimals(level, pos);
        return "calf pedigree " + babyPedigree + " (+" + breedXp + " xp); wool starred " + wool[1] + "/" + wool[0]
            + " (+" + shearXp + " xp), by machine " + machineWool[1] + "/" + machineWool[0] + "; milk starred " + milk[1] + "/" + milk[0]
            + "; meat starred " + meat[1] + "/" + meat[0] + "; eggs starred " + eggs[1] + "/" + eggs[0] + (ok ? " (ok)" : " (FAIL)");
    }

    /** The farmer's own perks: plough, deep tilling, reaper's sickle, harvest festival, scarecrow. */
    private static String perksCheck(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos pos) {
        ItemStack held = player.getMainHandItem().copy();
        for (String perk : new String[] {"plough_oath", "deep_tilling", "reapers_sickle", "father_of_fields", "scarecrow"}) {
            data.forceRank(Profession.FARMER, perk, 2);
        }
        boolean ok = true;
        // deep tilling 3×3
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-3, -1, -3), pos.offset(3, 1, 3))) {
            level.setBlock(p, p.getY() == pos.getY() - 1 ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_HOE));
        Items.IRON_HOE.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND,
            new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos.below()), net.minecraft.core.Direction.UP,
                pos.below(), false)));
        int tilled = 0;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, -1, 2))) {
            tilled += level.getBlockState(p).is(Blocks.FARMLAND) ? 1 : 0;
        }
        ok &= tilled == 9;
        // plough oath: +1 wheat; reaper's sickle: ripe wheat around is cut and replanted
        BlockState ripe = CropCatalog.ripeState(Blocks.WHEAT.defaultBlockState());
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) {
            level.setBlock(p, ripe, Block.UPDATE_CLIENTS);
        }
        collect(level, pos);
        var oldMode = player.gameMode.getGameModeForPlayer();
        var oldPosition = player.position();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.2);
        player.setShiftKeyDown(false);
        player.gameMode.destroyBlock(pos.offset(1, 0, 1));
        player.setPos(oldPosition.x, oldPosition.y, oldPosition.z);
        player.setGameMode(oldMode);
        int wheat = 0;
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3))) {
            wheat += item.getItem().is(Items.WHEAT) ? item.getItem().getCount() : 0;
        }
        int replanted = 0;
        int stillRipe = 0;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) {
            BlockState st = level.getBlockState(p);
            replanted += st.is(Blocks.WHEAT) && !CropCatalog.isRipe(st) ? 1 : 0;
            stillRipe += st.is(Blocks.WHEAT) && CropCatalog.isRipe(st) ? 1 : 0;
        }
        ok &= stillRipe == 0 && replanted >= 7 && wheat >= 16;
        collect(level, pos);
        // harvest festival: everything ripens
        player.removeAttached(FarmerPerks.COOLDOWNS);
        FarmerPerks.harvestFeast(player, level, pos);
        int ripened = 0;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) {
            BlockState state = level.getBlockState(p);
            ripened += state.is(Blocks.WHEAT) && CropCatalog.isRipe(state) ? 1 : 0;
        }
        ok &= ripened == replanted;
        // scarecrow: a heavy fall does not trample
        BlockPos soil = player.blockPosition().offset(0, 5, 4); // the scarecrow works within 12 blocks of the farmer
        level.setBlock(soil, Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.getBlockState(soil).getBlock().fallOn(level, level.getBlockState(soil), soil, player, 10f);
        boolean kept = level.getBlockState(soil).is(Blocks.FARMLAND);
        level.setBlock(soil, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        ok &= kept;
        for (String perk : new String[] {"plough_oath", "deep_tilling", "reapers_sickle", "father_of_fields", "scarecrow"}) {
            data.forceRank(Profession.FARMER, perk, 0);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-3, -1, -3), pos.offset(3, 1, 3))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        collect(level, pos);
        return "tilled " + tilled + "/9; reaped 9 wheat → " + wheat + " wheat, replanted " + replanted + ", ripe left " + stillRipe
            + "; harvest festival ripened " + ripened + "; scarecrow kept farmland " + kept + (ok ? " (ok)" : " (FAIL)");
    }

    private static <T extends net.minecraft.world.entity.animal.Animal> T spawn(ServerLevel level,
                                                                                net.minecraft.world.entity.EntityType<T> type,
                                                                                BlockPos pos, int pedigree) {
        T animal = type.create(level);
        animal.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        animal.setNoAi(true);
        level.addFreshEntity(animal);
        Pedigree.set(animal, pedigree);
        return animal;
    }

    private static void discardAnimals(ServerLevel level, BlockPos pos) {
        for (net.minecraft.world.entity.animal.Animal animal : level.getEntitiesOfClass(
            net.minecraft.world.entity.animal.Animal.class, new AABB(pos).inflate(4))) {
            animal.discard();
        }
        collect(level, pos);
    }

    /** Counts (all, starred) items lying around and removes them. */
    private static void countGraded(ServerLevel level, BlockPos pos, int[] counts) {
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4))) {
            counts[0] += item.getItem().getCount();
            counts[1] += CropQuality.isGraded(item.getItem()) ? item.getItem().getCount() : 0;
            item.discard();
        }
    }

    private static void countMilk(ItemStack stack, int[] counts) {
        if (stack.is(Items.MILK_BUCKET)) {
            counts[0] += stack.getCount();
            counts[1] += CropQuality.isGraded(stack) ? stack.getCount() : 0;
        }
    }

    /** Puts the crop on farmland in the air, without waking its neighbours (so it stays even where it could not grow). */
    private static void plant(ServerLevel level, BlockPos pos, BlockState state) {
        clear(level, pos);
        level.setBlock(pos.below(), Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static void clear(ServerLevel level, BlockPos pos) {
        for (int dy = -1; dy <= 1; dy++) {
            level.setBlock(pos.above(dy), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        collect(level, pos);
    }

    /** Removes the items lying around the crop and returns how many there were. */
    private static int collect(ServerLevel level, BlockPos pos) {
        int count = 0;
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2))) {
            count += item.getItem().getCount();
            item.discard();
        }
        return count;
    }

    private static int countInventory(ServerPlayer player) {
        int count = 0;
        for (ItemStack stack : player.getInventory().items) {
            count += stack.getCount();
        }
        return count;
    }

    /** Picks the crop at every stage before ripe; returns the stages that gave produce but no experience ("2/3 4/5"). */
    private static String earlyUnpaid(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos pos,
                                      BlockState ripe) {
        net.minecraft.world.level.block.state.properties.IntegerProperty age = null;
        for (net.minecraft.world.level.block.state.properties.Property<?> p : ripe.getProperties()) {
            if (p instanceof net.minecraft.world.level.block.state.properties.IntegerProperty ip && "age".equals(p.getName())) {
                age = ip;
            }
        }
        if (age == null) {
            return "";
        }
        int max = ripe.getValue(age);
        StringBuilder bad = new StringBuilder();
        for (int a : age.getPossibleValues()) {
            if (a >= max) {
                continue;
            }
            BlockState state = ripe.setValue(age, a);
            HarvestDiary.of(player).clear();
            plant(level, pos, state);
            player.getInventory().clearContent();
            long xp = totalXp(data);
            try {
                player.gameMode.useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
            } catch (RuntimeException e) {
                continue;
            }
            int produce = 0;
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2))) {
                produce += FarmerRules.isSeed(item.getItem()) || item.getItem().is(state.getBlock().asItem()) ? 0 : item.getItem().getCount();
            }
            for (ItemStack stack : player.getInventory().items) {
                produce += stack.isEmpty() || FarmerRules.isSeed(stack) ? 0 : stack.getCount();
            }
            if (produce > 0 && totalXp(data) == xp) {
                bad.append(bad.isEmpty() ? "" : " ").append(a).append("/").append(max);
            }
            clear(level, pos);
        }
        player.getInventory().clearContent();
        HarvestDiary.of(player).clear();
        return bad.toString();
    }

    /** All farmer experience ever earned: the levels' worth plus the progress in the current one. */
    private static long totalXp(PlayerProfessions data) {
        PlayerProfessions.Entry e = data.get(Profession.FARMER);
        long total = e.xp();
        for (int l = 0; l < e.level(); l++) {
            total += PlayerProfessions.xpNeededFor(l);
        }
        return total;
    }
}
