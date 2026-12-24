package com.example.mod_template.farmer;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.cook.CookRules;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** In-game check of the farmer perks that need the world: animals, bees, villagers, growth around the farmer. */
final class FarmerPerksSelfTest {

    private FarmerPerksSelfTest() {
    }

    private static final String[] PERKS = {"generous_earth", "sowing_calendar", "warm_beds", "beekeeper", "fair_trade",
        "sheepdog", "herd_master", "horse_whisperer", "drover", "animal_healer", "good_soil", "harvest_lord", "seed_stock",
        "vintner", "crop_rotation", "blessed_grain", "plough_oath"};

    static String run(ServerLevel level, ServerPlayer player, PlayerProfessions data) {
        GameType mode = player.gameMode.getGameModeForPlayer();
        player.setGameMode(GameType.SURVIVAL);
        player.setInvulnerable(true);
        List<String> out = new ArrayList<>();
        boolean ok = true;
        BlockPos me = player.blockPosition();
        try {
            ok &= check(out, "generous earth", () -> generousEarth(level, player, data, me.offset(-6, 0, 6)));
            ok &= check(out, "growth", () -> growth(level, player, data, me));
            ok &= check(out, "hive", () -> hive(level, player, data, me.offset(6, 0, -6)));
            ok &= check(out, "fair trade", () -> fairTrade(level, player, data, me.offset(-4, 0, -4)));
            ok &= check(out, "herd", () -> herd(level, player, data, me.offset(4, 0, 4)));
            ok &= check(out, "bees", () -> bees(level, player, data, me.offset(2, 1, -2)));
            ok &= check(out, "horses", () -> horses(level, player, data, me.offset(-3, 0, 3)));
            ok &= check(out, "drover", () -> drover(level, player, data, me));
            ok &= check(out, "healer", () -> healer(level, player, data, me.offset(2, 0, 2)));
            ok &= check(out, "harvest", () -> harvest(level, player, data));
        } finally {
            for (String perk : PERKS) {
                data.forceRank(Profession.FARMER, perk, 0);
            }
            player.setGameMode(mode);
            player.setInvulnerable(false);
            player.getInventory().clearContent();
        }
        return String.join("; ", out) + (ok ? " (ok)" : " (FAIL)");
    }

    private interface Check {
        String run() throws Exception;
    }

    private static boolean check(List<String> out, String name, Check check) {
        try {
            String r = check.run();
            out.add(name + ": " + r);
            return !r.contains("FAIL");
        } catch (Exception | Error ex) {
            out.add(name + ": " + ex + " FAIL");
            com.example.mod_template.ModTemplate.LOGGER.error("Farmer perks self-test: {} failed", name, ex);
            return false;
        }
    }

    private static String verdict(boolean ok) {
        return ok ? " ok" : " FAIL";
    }

    private static void clear(ServerLevel level, BlockPos from, BlockPos to) {
        for (BlockPos p : BlockPos.betweenClosed(from, to)) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new AABB(Vec3.atLowerCornerOf(from), Vec3.atLowerCornerOf(to)).inflate(2),
            e -> !(e instanceof ServerPlayer))) {
            e.discard();
        }
    }

    private static <T extends net.minecraft.world.entity.Mob> T mob(EntityType<T> type, ServerLevel level, BlockPos pos) {
        T m = type.create(level);
        m.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        m.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.COMMAND, null);
        m.setNoAi(false);
        level.addFreshEntity(m);
        return m;
    }

    private static void floor(ServerLevel level, BlockPos center, int r) {
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-r, -1, -r), center.offset(r, -1, r))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    // ---------------------------------------------------------------- crops

    private static String generousEarth(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos pos) {
        data.forceRank(Profession.FARMER, "generous_earth", 1);
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) {
            level.setBlock(p.below(), Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(p, Blocks.WHEAT.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BONE_MEAL, 8));
        Items.BONE_MEAL.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
        int grown = 0;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) {
            BlockState s = level.getBlockState(p);
            grown += !p.equals(pos) && s.is(Blocks.WHEAT) && s.getValue(CropBlock.AGE) > 0 ? 1 : 0;
        }
        // without the perk the neighbours stay
        data.forceRank(Profession.FARMER, "generous_earth", 0);
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) {
            level.setBlock(p, Blocks.WHEAT.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        Items.BONE_MEAL.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
        int plain = 0;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) {
            plain += !p.equals(pos) && level.getBlockState(p).getValue(CropBlock.AGE) > 0 ? 1 : 0;
        }
        clear(level, pos.offset(-1, -1, -1), pos.offset(1, 0, 1));
        return "neighbours grown " + grown + "/8, without the perk " + plain + "/8" + verdict(grown == 8 && plain == 0);
    }

    /** Light is counted on a thread of its own: waits until it knows about the blocks placed a moment ago. */
    private static void settleLight(ServerLevel level, BlockPos pos) {
        var engine = level.getChunkSource().getLightEngine();
        var done = engine.waitForPendingTasks(pos.getX() >> 4, pos.getZ() >> 4);
        engine.tryScheduleUpdate();
        try {
            done.get(5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            ModTemplate.LOGGER.warn("Self-test: light was not ready in time", e);
        }
    }

    /** «Календар сівби» on lit crops and «Теплі грядки» on crops in a sealed dark room, both near the farmer. */
    private static String growth(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos me) {
        BlockPos lit = me.offset(-4, 0, -4);
        BlockPos dark = me.offset(4, -3, -4);
        for (BlockPos p : BlockPos.betweenClosed(lit.offset(-1, 0, -1), lit.offset(1, 3, 1))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        for (BlockPos p : BlockPos.betweenClosed(lit.offset(-1, -1, -1), lit.offset(1, -1, 1))) {
            level.setBlock(p, Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7), Block.UPDATE_ALL);
            level.setBlock(p.above(), Blocks.WHEAT.defaultBlockState(), Block.UPDATE_ALL);
        }
        for (BlockPos p : BlockPos.betweenClosed(dark.offset(-2, -2, -2), dark.offset(2, 2, 2))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        for (BlockPos p : BlockPos.betweenClosed(dark.offset(-1, -1, -1), dark.offset(1, -1, 1))) {
            level.setBlock(p, Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7), Block.UPDATE_CLIENTS);
            level.setBlock(p.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        settleLight(level, dark);
        settleLight(level, lit);
        // planting seeds by hand in the dark: vanilla refuses, warm beds allow
        FarmerPerks.forgetWarmSpots(level, dark.offset(-1, 0, -1), dark.offset(1, 0, 1));
        int plantedPlain = plant(level, player, dark);
        data.forceRank(Profession.FARMER, "warm_beds", 2);
        int plantedWarm = plant(level, player, dark);
        data.forceRank(Profession.FARMER, "warm_beds", 0);
        int darkLight = level.getRawBrightness(dark, 0);
        int litLight = level.getRawBrightness(lit, 0);

        data.forceRank(Profession.FARMER, "sowing_calendar", 3);
        int touchedCalendar = 0;
        for (int i = 0; i < 3000; i++) { // long enough that no growth at all is not mere bad luck
            touchedCalendar += FarmerPerks.growAround(level, player, FarmerPerks.at(FarmerPerks.SOWING_CALENDAR_PERCENT, 3), 0);
        }
        int litAges = ages(level, lit);
        int darkAfterCalendar = ages(level, dark);
        data.forceRank(Profession.FARMER, "sowing_calendar", 0);
        data.forceRank(Profession.FARMER, "warm_beds", 2);
        int touchedWarm = 0;
        for (int i = 0; i < 600; i++) {
            touchedWarm += FarmerPerks.growAround(level, player, 0, FarmerPerks.at(FarmerPerks.WARM_BEDS_PERCENT, 2));
        }
        int darkAges = ages(level, dark);
        data.forceRank(Profession.FARMER, "warm_beds", 0);
        // the farmer is gone: a neighbour update must not kill the warmed crops
        level.setBlock(dark.offset(1, 1, 1), Blocks.GLOWSTONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(dark.offset(1, 1, 1), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        int alive = 0;
        for (BlockPos p : BlockPos.betweenClosed(dark.offset(-1, 0, -1), dark.offset(1, 0, 1))) {
            alive += level.getBlockState(p).is(Blocks.WHEAT) ? 1 : 0;
        }
        clear(level, lit.offset(-1, -1, -1), lit.offset(1, 0, 1));
        for (BlockPos p : BlockPos.betweenClosed(dark.offset(-1, -1, -1), dark.offset(1, 0, 1))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        return "player " + player.blockPosition().subtract(me).toShortString() + ", crops touched " + touchedCalendar + "/" + touchedWarm + ", light " + litLight + "/" + darkLight + "; 50 min with the calendar: lit wheat +" + litAges + " stages, dark +"
            + darkAfterCalendar + "; seeds planted in the dark: plain " + plantedPlain + "/9, warm beds " + plantedWarm
            + "/9; 10 min with warm beds: dark +" + darkAges + ", still alive " + alive + "/9"
            + verdict(litAges > 0 && darkAfterCalendar == 0 && darkAges > 3 && darkLight < 8 && litLight >= 9
                && plantedPlain == 0 && plantedWarm == 9 && alive == 9);
    }

    private static int plant(ServerLevel level, ServerPlayer player, BlockPos center) {
        int planted = 0;
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, -1, 1))) {
            if (!level.getBlockState(p.above()).isAir()) {
                continue;
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT_SEEDS, 4));
            Items.WHEAT_SEEDS.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(p).add(0, 0.5, 0), Direction.UP, p.immutable(), false)));
            planted += level.getBlockState(p.above()).is(Blocks.WHEAT) ? 1 : 0;
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return planted;
    }

    private static int ages(ServerLevel level, BlockPos center) {
        int sum = 0;
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1))) {
            BlockState s = level.getBlockState(p);
            sum += s.is(Blocks.WHEAT) ? s.getValue(CropBlock.AGE) : 0;
        }
        return sum;
    }

    // ---------------------------------------------------------------- bees and the hive

    private static String hive(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos pos) {
        floor(level, pos, 1);
        int[] bottles = new int[3];
        int[] starredBottles = new int[3];
        int[] combs = new int[3];
        int[] starredCombs = new int[3];
        for (int rank = 0; rank <= 2; rank++) {
            data.forceRank(Profession.FARMER, "beekeeper", rank);
            for (int round = 0; round < 40; round++) {
                // a stack of bottles: the honey goes into the inventory
                level.setBlock(pos, Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL, 5), Block.UPDATE_ALL);
                player.getInventory().clearContent();
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE, round % 2 == 0 ? 3 : 1));
                use(level, player, pos);
                for (ItemStack s : player.getInventory().items) {
                    if (s.is(Items.HONEY_BOTTLE)) {
                        bottles[rank] += s.getCount();
                        starredBottles[rank] += CropQuality.isGraded(s) ? s.getCount() : 0;
                    }
                }
                // shears: the combs fall out
                level.setBlock(pos, Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL, 5), Block.UPDATE_ALL);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
                use(level, player, pos);
                for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2))) {
                    if (item.getItem().is(Items.HONEYCOMB)) {
                        combs[rank] += item.getItem().getCount();
                        starredCombs[rank] += CropQuality.isGraded(item.getItem()) ? item.getItem().getCount() : 0;
                    }
                    item.discard();
                }
            }
        }
        data.forceRank(Profession.FARMER, "beekeeper", 0);
        clear(level, pos.offset(-1, -1, -1), pos.offset(1, 1, 1));
        player.getInventory().clearContent();
        boolean ok = true;
        for (int r = 0; r <= 2; r++) {
            ok &= bottles[r] >= 40 && combs[r] >= 120 && starredBottles[r] + starredCombs[r] > 0;
        }
        ok &= starredBottles[2] + starredCombs[2] >= starredBottles[0] + starredCombs[0];
        // the rare stars by rank, on a sample the hives above are too few for
        int[][] rare = new int[3][2];
        for (int rank = 0; rank <= 2; rank++) {
            for (int i = 0; i < 20_000; i++) {
                int stars = Pedigree.roll(level.random, rank, RanchWork.hiveCare(rank)).level();
                rare[rank][0] += stars == 3 ? 1 : 0;
                rare[rank][1] += stars == 4 ? 1 : 0;
            }
        }
        ok &= rare[0][0] == 0 && rare[0][1] == 0 && rare[1][0] > 0 && rare[1][1] == 0 && rare[2][0] > rare[1][0] && rare[2][1] > 0;
        return "of 20000 hives ★★★/★★★★ by rank " + java.util.Arrays.deepToString(rare) + ", honey with stars by keeper rank 0/1/2: " + starredBottles[0] + "/" + bottles[0] + ", " + starredBottles[1] + "/"
            + bottles[1] + ", " + starredBottles[2] + "/" + bottles[2] + "; combs " + starredCombs[0] + "/" + combs[0] + ", "
            + starredCombs[1] + "/" + combs[1] + ", " + starredCombs[2] + "/" + combs[2] + verdict(ok);
    }

    private static void use(ServerLevel level, ServerPlayer player, BlockPos pos) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }

    private static String bees(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos pos) {
        Bee bee = mob(EntityType.BEE, level, pos);
        bee.setTarget(player);
        boolean angryPlain = bee.getTarget() == player;
        bee.setTarget(null);
        data.forceRank(Profession.FARMER, "beekeeper", 1);
        bee.setTarget(player);
        boolean angryKeeper = bee.getTarget() == player;
        data.forceRank(Profession.FARMER, "beekeeper", 0);
        bee.discard();
        return "bee targets a farmer " + angryPlain + ", a beekeeper " + angryKeeper + verdict(angryPlain && !angryKeeper);
    }

    // ---------------------------------------------------------------- villagers

    private static String fairTrade(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos pos) throws Exception {
        floor(level, pos, 1);
        Villager villager = mob(EntityType.VILLAGER, level, pos);
        villager.setVillagerData(villager.getVillagerData().setType(VillagerType.PLAINS).setProfession(VillagerProfession.FARMER).setLevel(1));
        villager.setVillagerXp(1);
        Method update = Villager.class.getDeclaredMethod("updateSpecialPrices", net.minecraft.world.entity.player.Player.class);
        update.setAccessible(true);
        StringBuilder sb = new StringBuilder();
        boolean ok = false;
        boolean any = false;
        for (MerchantOffer offer : villager.getOffers()) {
            if (!CookRules.isRated(offer.getBaseCostA()) || offer.getBaseCostA().getCount() < 2) {
                continue;
            }
            any = true;
            data.forceRank(Profession.FARMER, "fair_trade", 0);
            update.invoke(villager, player);
            int plain = offer.getCostA().getCount();
            offer.resetSpecialPriceDiff();
            data.forceRank(Profession.FARMER, "fair_trade", 2);
            update.invoke(villager, player);
            int cheap = offer.getCostA().getCount();
            offer.resetSpecialPriceDiff();
            sb.append(BuiltInRegistries.ITEM.getKey(offer.getBaseCostA().getItem()).getPath()).append(' ').append(plain).append("→")
                .append(cheap).append(' ');
            ok = cheap < plain;
            break;
        }
        data.forceRank(Profession.FARMER, "fair_trade", 0);
        villager.discard();
        clear(level, pos.offset(-1, -1, -1), pos.offset(1, 1, 1));
        return (any ? sb.toString().trim() : "no farm product among the offers") + verdict(ok);
    }

    // ---------------------------------------------------------------- the herd

    private static String herd(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos pos) {
        floor(level, pos, 2);
        Zombie zombie = mob(EntityType.ZOMBIE, level, pos.offset(2, 0, 0));
        zombie.setNoAi(true);
        var bite = level.damageSources().mobAttack(zombie);

        Cow plain = mob(EntityType.COW, level, pos);
        Pedigree.set(plain, Pedigree.RAISED);
        plain.hurt(bite, 4);
        float plainLost = plain.getMaxHealth() - plain.getHealth();

        data.forceRank(Profession.FARMER, "sheepdog", 1);
        Cow guarded = mob(EntityType.COW, level, pos.offset(0, 0, 1));
        Pedigree.set(guarded, Pedigree.RAISED);
        guarded.hurt(bite, 4);
        float guardedLost = guarded.getMaxHealth() - guarded.getHealth();
        Cow wild = mob(EntityType.COW, level, pos.offset(1, 0, 1));
        wild.hurt(bite, 4);
        float wildLost = wild.getMaxHealth() - wild.getHealth();
        data.forceRank(Profession.FARMER, "sheepdog", 0);

        data.forceRank(Profession.FARMER, "herd_master", 1);
        Cow master = mob(EntityType.COW, level, pos.offset(1, 0, 0));
        Pedigree.set(master, Pedigree.RAISED);
        master.hurt(bite, 100);
        boolean survived = master.isAlive() && master.getHealth() >= 1;
        data.forceRank(Profession.FARMER, "herd_master", 0);

        for (Animal a : List.of(plain, guarded, wild, master)) {
            a.discard();
        }
        zombie.discard();
        clear(level, pos.offset(-2, -1, -2), pos.offset(2, 1, 2));
        boolean ok = plainLost == 4 && guardedLost == 2 && wildLost == 4 && survived;
        return "zombie bite 4: raised cow −" + plainLost + ", with sheepdog −" + guardedLost + ", wild cow with sheepdog −" + wildLost
            + "; herd master: a raised cow survives 100 damage " + survived + verdict(ok);
    }

    private static String horses(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos pos) {
        floor(level, pos, 2);
        double[] best = new double[2];
        for (int rank = 0; rank <= 2; rank += 2) {
            data.forceRank(Profession.FARMER, "horse_whisperer", rank);
            for (int i = 0; i < 4; i++) {
                Horse a = mob(EntityType.HORSE, level, pos);
                Horse b = mob(EntityType.HORSE, level, pos.offset(1, 0, 0));
                for (Horse h : List.of(a, b)) {
                    h.setTamed(true);
                    h.getAttribute(Attributes.MAX_HEALTH).setBaseValue(30);
                    h.setHealth(30);
                }
                a.setInLove(player);
                a.spawnChildFromBreeding(level, b);
                for (Horse baby : level.getEntitiesOfClass(Horse.class, new AABB(pos).inflate(4), Horse::isBaby)) {
                    best[rank / 2] = Math.max(best[rank / 2], baby.getAttributeBaseValue(Attributes.MAX_HEALTH));
                    baby.discard();
                }
                a.discard();
                b.discard();
            }
        }
        data.forceRank(Profession.FARMER, "horse_whisperer", 0);
        clear(level, pos.offset(-2, -1, -2), pos.offset(2, 1, 2));
        return "foals of two 30-hp horses, best health: plain " + Math.round(best[0] * 10) / 10.0 + ", whisperer " + Math.round(best[1] * 10) / 10.0
            + verdict(best[0] > 0 && best[0] <= 30 && best[1] > 30);
    }

    private static String drover(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos me) {
        BlockPos far = me.offset(15, 0, 0);
        for (BlockPos p : BlockPos.betweenClosed(me.offset(1, 0, -1), far.offset(1, 2, 1))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (BlockPos p : BlockPos.betweenClosed(me.offset(1, -1, -1), far.offset(1, -1, 1))) {
            level.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        Cow cow = mob(EntityType.COW, level, far);
        cow.setOnGround(true); // a fresh cow has not landed yet, and a cow in the air plans no path
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT));
        FarmerPerks.drove(level, player);
        boolean plain = cow.getNavigation().isInProgress();
        cow.getNavigation().stop();
        data.forceRank(Profession.FARMER, "drover", 1);
        FarmerPerks.drove(level, player);
        boolean led = cow.getNavigation().isInProgress();
        data.forceRank(Profession.FARMER, "drover", 0);
        cow.discard();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return "cow 15 blocks away walks to wheat: plain " + plain + ", drover " + led + verdict(led);
    }

    private static String healer(ServerLevel level, ServerPlayer player, PlayerProfessions data, BlockPos pos) {
        floor(level, pos, 1);
        Cow cow = mob(EntityType.COW, level, pos);
        cow.setHealth(4);
        data.forceRank(Profession.FARMER, "animal_healer", 1);
        FarmerPerks.healAround(level, player);
        data.forceRank(Profession.FARMER, "animal_healer", 0);
        float health = cow.getHealth();
        cow.discard();
        return "hurt cow 4 → " + health + verdict(health == 5);
    }

    // ---------------------------------------------------------------- harvest perks

    private static String harvest(ServerLevel level, ServerPlayer player, PlayerProfessions data) {
        List<String> out = new ArrayList<>();
        boolean ok = true;
        data.forceRank(Profession.FARMER, "good_soil", 3);
        int kept = 0;
        for (int i = 0; i < 200; i++) {
            kept += FarmerPerks.handDrain(player) == 0 ? 1 : 0;
        }
        data.forceRank(Profession.FARMER, "good_soil", 0);
        ok &= kept > 90 && kept < 150;
        out.add("good soil III keeps fertility " + kept + "/200");

        data.forceRank(Profession.FARMER, "harvest_lord", 1);
        int lordKept = 0;
        int doubles = 0;
        for (int i = 0; i < 200; i++) {
            lordKept += FarmerPerks.handDrain(player) == 0 ? 1 : 0;
            doubles += FarmerPerks.rollsDouble(player) ? 1 : 0;
        }
        data.forceRank(Profession.FARMER, "harvest_lord", 0);
        ok &= lordKept == 200 && doubles > 20 && doubles < 65;
        out.add("harvest lord keeps " + lordKept + "/200, doubles " + doubles + "/200");

        data.forceRank(Profession.FARMER, "seed_stock", 2);
        int extraSeeds = 0;
        for (int i = 0; i < 200; i++) {
            List<ItemStack> drops = new ArrayList<>(List.of(new ItemStack(Items.WHEAT), new ItemStack(Items.WHEAT_SEEDS)));
            extraSeeds += FarmerPerks.moreHarvest(player, level, player.blockPosition().offset(0, 40, 0),
                CropCatalog.identify(Blocks.WHEAT.defaultBlockState()), drops).size() - 2;
        }
        data.forceRank(Profession.FARMER, "seed_stock", 0);
        ok &= extraSeeds > 30 && extraSeeds < 95;
        out.add("seed stock II extra seed " + extraSeeds + "/200");

        data.forceRank(Profession.FARMER, "plough_oath", 1);
        ItemStack full = new ItemStack(Items.WHEAT, 64);
        CropQuality.writeToStack(full, CropQuality.TWO_STARS);
        List<ItemStack> split = FarmerPerks.moreHarvest(player, level, player.blockPosition(),
            CropCatalog.identify(Blocks.WHEAT.defaultBlockState()), List.of(full));
        boolean stackSafe = split.stream().mapToInt(ItemStack::getCount).sum() == 65
            && split.stream().allMatch(s -> s.getCount() <= s.getMaxStackSize()
                && CropQuality.readFromStack(s) == CropQuality.TWO_STARS);
        ok &= stackSafe;
        out.add("full stack bonus preserved " + stackSafe);
        data.forceRank(Profession.FARMER, "plough_oath", 0);

        data.forceRank(Profession.FARMER, "crop_rotation", 1);
        CropCatalog.CropInfo carrot = CropCatalog.identify(Blocks.CARROTS.defaultBlockState());
        CropCatalog.CropInfo wheat = CropCatalog.identify(Blocks.WHEAT.defaultBlockState());
        int same = 0;
        int rotated = 0;
        for (int i = 0; i < 100; i++) {
            BlockPos p = player.blockPosition().offset(i % 10, 41, i / 10);
            FarmerPerks.moreHarvest(player, level, p, wheat, new ArrayList<>(List.of(new ItemStack(Items.WHEAT, 4))));
            same += FarmerPerks.moreHarvest(player, level, p, wheat, new ArrayList<>(List.of(new ItemStack(Items.WHEAT, 4)))).get(0).getCount() - 4;
            FarmerPerks.moreHarvest(player, level, p, carrot, new ArrayList<>(List.of(new ItemStack(Items.CARROT, 4))));
            rotated += FarmerPerks.moreHarvest(player, level, p, wheat, new ArrayList<>(List.of(new ItemStack(Items.WHEAT, 4)))).get(0).getCount() - 4;
        }
        data.forceRank(Profession.FARMER, "crop_rotation", 0);
        ok &= same == 0 && rotated == 100;
        out.add("rotation: 100 × 4 wheat after wheat +" + same + ", after carrots +" + rotated);

        ItemStack grapes = null;
        for (var item : BuiltInRegistries.ITEM) {
            String id = BuiltInRegistries.ITEM.getKey(item).getPath();
            if (id.contains("grape") && !id.contains("seed") && !id.contains("juice") && !id.contains("wine")) {
                grapes = new ItemStack(item);
                break;
            }
        }
        if (grapes != null) {
            data.forceRank(Profession.FARMER, "vintner", 2);
            FarmerPerks.morePicked(player, grapes, false, false);
            data.forceRank(Profession.FARMER, "vintner", 0);
            ok &= grapes.getCount() == 3;
            out.add("vintner II: 1 " + BuiltInRegistries.ITEM.getKey(grapes.getItem()) + " → " + grapes.getCount());
        }

        data.forceRank(Profession.FARMER, "blessed_grain", 1);
        int none = 0;
        int all = 0;
        BlockPos field = player.blockPosition().offset(-12, 30, 12);
        BlockState ripe = CropCatalog.ripeState(Blocks.WHEAT.defaultBlockState());
        for (int i = 0; i < 20; i++) {
            BlockPos p = field.offset(i % 5, 0, i / 5);
            level.setBlock(p.below(), Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(p, ripe, Block.UPDATE_CLIENTS);
            player.gameMode.destroyBlock(p);
        }
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(field).inflate(8))) {
            if (item.getItem().is(Items.WHEAT)) {
                all += item.getItem().getCount();
                none += CropQuality.isGraded(item.getItem()) ? 0 : item.getItem().getCount();
            }
            item.discard();
        }
        for (BlockPos p : BlockPos.betweenClosed(field.offset(0, -1, 0), field.offset(4, 0, 3))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        data.forceRank(Profession.FARMER, "blessed_grain", 0);
        ok &= all > 0 && none == 0;
        out.add("blessed grain: wheat without stars " + none + "/" + all);
        return String.join(", ", out) + verdict(ok);
    }
}
