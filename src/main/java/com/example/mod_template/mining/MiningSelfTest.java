package com.example.mod_template.mining;

import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.mining.crucible.CrucibleRecipes;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** In-game checks of the miner: vein levels, ore grades, the furnace, the pan, polishing, perks. */
public final class MiningSelfTest {

    private MiningSelfTest() {
    }

    public static String run(ServerLevel level, ServerPlayer player) {
        PlayerProfessions data = ProfessionService.get(player);
        for (Profession p : data.chosenProfessions()) {
            if (p != Profession.MINER) {
                data.abandon(p);
            }
        }
        data.choose(Profession.MINER);
        var mode = player.gameMode.getGameModeForPlayer();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.getInventory().clearContent();
        List<String> out = new ArrayList<>();
        boolean ok = true;

        data.setLevel(Profession.MINER, 5);
        boolean levels = Mining.level(RpgOreTier.GLACITE, false) == 10 && Mining.level(RpgOreTier.SUNBRASS, true) == 5
            && Mining.openingAt(10) == 1 && Mining.openingAt(5) == 1 && Mining.open(player, RpgOreTier.SUNBRASS, true)
            && !Mining.open(player, RpgOreTier.GLACITE, false);
        ok &= levels;
        out.add("levels " + levels);
        data.setLevel(Profession.MINER, 100);

        boolean grades = OreQuality.fromSplit(0, 4, 6) == OreQuality.PURE && OreQuality.fromSplit(1, 0, 6) == OreQuality.SELECT
            && OreQuality.fromSplit(3, 0, 6) == OreQuality.STANDARD && OreQuality.fromSplit(5, 0, 6) == OreQuality.FRACTURED;
        ItemStack raw = new ItemStack(ModItems.rawFor(RpgOreTier.SUNBRASS));
        OreQuality.write(raw, OreQuality.SELECT);
        ItemStack ingot = OreQuality.carry(raw, new ItemStack(ModItems.ingotFor(RpgOreTier.SUNBRASS)));
        ItemStack plainFurnaceOut = OreQuality.carryVanillaFurnace(raw, new ItemStack(ModItems.ingotFor(RpgOreTier.SUNBRASS)));
        ItemStack stdIngot = new ItemStack(ModItems.ingotFor(RpgOreTier.SUNBRASS));
        OreQuality.write(stdIngot, OreQuality.STANDARD);
        boolean furnace = OreQuality.read(ingot) == OreQuality.SELECT
            && OreQuality.read(plainFurnaceOut) == OreQuality.STANDARD
            && OreQuality.has(stdIngot)
            && Math.abs(com.example.mod_template.smith.Alloys.starsOf(stdIngot) - 2f) < 1e-4f
            && Math.abs(com.example.mod_template.smith.Alloys.starsOf(new ItemStack(Items.IRON_INGOT)) - 1f) < 1e-4f;
        ok &= grades && furnace;
        out.add("grades " + grades + ", stars/furnace cap " + furnace);

        var routes = CrucibleRecipes.all();
        boolean smelting = routes.size() == 16 && routes.stream().map(e -> e.result().getItem()).distinct().count() == 9
            && routes.stream().allMatch(e -> java.util.Arrays.stream(e.input().ingredient().getItems())
                .allMatch(ore -> CrucibleRecipes.forRaw(ore) == e));
        ok &= smelting;
        out.add("crucible ore routes " + (smelting ? "ok" : "FAIL"));

        // Strict anti-legendary-on-miss + «Серце Гори»:
        // 1) 10 sloppy veins (misses >= 1) must NEVER grant ★★★★ PURE ore or gem, even with allowPure=true & heart_of_mountain!
        // 2) 10 flawless veins (misses == 0, allowPure=true) guarantee the 10th-vein bonus ★★★★ PURE gem core!
        data.forceRank(Profession.MINER, "heart_of_mountain", 1);
        int pureOnMiss = 0;
        int pureOnClean = 0;
        Mining.begin(player);
        try {
            for (int i = 0; i < 10; i++) {
                var bad = Mining.drops(4, 1, 1, 5, 6, level.random, true);
                if (bad.ore() == OreQuality.PURE || bad.gem() == OreQuality.PURE) {
                    pureOnMiss++;
                }
            }
            int beforeCount = MinerData.of(player).veinsSplit();
            for (int i = 0; i < 10; i++) {
                var clean = Mining.drops(4, 0, 0, 6, 6, level.random, true);
                if (clean.gem() == OreQuality.PURE && clean.cores() >= 1) {
                    pureOnClean++;
                }
            }
            ok &= MinerData.of(player).veinsSplit() == beforeCount + 10;
        } finally {
            Mining.end();
        }
        boolean heartOk = pureOnMiss == 0 && pureOnClean >= 1;
        ok &= heartOk;
        out.add("heart/antiMiss " + pureOnMiss + "miss/" + pureOnClean + "clean");

        // gold pan: cancel (grade 0) must consume 0 gravel; a full 12-wave wash consumes SCOOPS (6) gravel cleanly
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MiningContent.GOLD_PAN));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.GRAVEL, 20));
        GoldPan.wash(player, InteractionHand.OFF_HAND, 0);
        boolean panCancelSafe = player.getOffhandItem().getCount() == 20;
        GoldPan.wash(player, InteractionHand.OFF_HAND, 3);
        int leftAfterOne = player.getOffhandItem().getCount();
        // Run 2 more washes to confirm low-odds prospecting still drops finds cleanly across multiple pans
        GoldPan.wash(player, InteractionHand.OFF_HAND, 3);
        GoldPan.wash(player, InteractionHand.OFF_HAND, 3);
        int found = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (!s.is(Items.GRAVEL) && !s.is(MiningContent.GOLD_PAN)) {
                found += s.getCount();
            }
        }
        boolean pan = panCancelSafe && leftAfterOne == (20 - GoldPan.SCOOPS) && found > 0;
        ok &= pan;
        out.add("pan: cancelSafe " + panCancelSafe + ", left " + leftAfterOne + ", finds(3x) " + found + (pan ? " ok" : " FAIL"));
        player.getInventory().clearContent();

        // the river's own things: all of them wash out, the coin is spent, the letter gives a map or stays whole
        java.util.Set<net.minecraft.world.item.Item> washed = new java.util.HashSet<>();
        com.example.mod_template.station.StationRecipes.of(com.example.mod_template.station.StationRecipe.Kind.PANNING)
            .forEach(h -> washed.add(h.value().result().getItem()));
        boolean allWash = washed.containsAll(PanFinds.all())
            && PanFinds.all().stream().filter(i -> new ItemStack(i).is(GoldPan.PAN_GRADED)).count() == 2;
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(PanFinds.OLD_COIN, 5));
        PanFinds.OLD_COIN.use(level, player, InteractionHand.MAIN_HAND);
        boolean coin = player.getMainHandItem().getCount() == 4
            && (com.example.mod_template.royal.Coins.exist() || player.getInventory().countItem(Items.GOLD_NUGGET) == 3);
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(PanFinds.BOTTLED_NOTE, 2));
        long slowest = 0;
        int steps = 0;
        for (long t = System.nanoTime(); steps == 0 || TreasureHunt.running(player); t = System.nanoTime()) {
            if (steps++ == 0) {
                PanFinds.BOTTLED_NOTE.use(level, player, InteractionHand.MAIN_HAND);
            } else {
                TreasureHunt.tick(player.server);
            }
            slowest = Math.max(slowest, (System.nanoTime() - t) / 1_000_000);
        }
        int maps = player.getInventory().countItem(Items.FILLED_MAP);
        boolean sketch = maps == 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var data1 = net.minecraft.world.item.MapItem.getSavedData(player.getInventory().getItem(i), level);
            if (data1 != null) {
                boolean[] water = TreasureSketch.water(level, data1.centerX, data1.centerZ).join();
                long t = System.nanoTime();
                TreasureSketch.paint(data1, water);
                slowest = Math.max(slowest, (System.nanoTime() - t) / 1_000_000);
                for (byte c : data1.colors) {
                    sketch |= c != 0;
                }
            }
        }
        boolean note = maps == 1 ? player.getMainHandItem().getCount() == 1 && player.getInventory().countItem(Items.GLASS_BOTTLE) == 1
            : maps == 0 && player.getMainHandItem().getCount() == 2;
        boolean river = allWash && coin && note && sketch;
        ok &= river;
        out.add("river finds: recipes " + allWash + ", coin " + coin + ", letter " + note + " (maps " + maps + ", sketch " + sketch + ", " + steps + " ticks, the slowest " + slowest + " ms)" + (river ? " ok" : " FAIL"));
        player.getInventory().clearContent();

        // polishing: rough attempt (grade 1) leaves gem unlocked for retry; perfect polish lifts ordinary gem to select
        ItemStack retryGem = new ItemStack(ModItems.coreFor(RpgOreTier.SUNBRASS), 1);
        player.getInventory().setItem(0, retryGem);
        data.setLevel(Profession.MINER, 50);
        long polishXp = data.get(Profession.MINER).xp();
        Polishing.finish(player, retryGem, 1);
        boolean retrySafe = data.get(Profession.MINER).xp() == polishXp && !Polishing.polished(retryGem) && OreQuality.read(retryGem) == OreQuality.STANDARD;
        player.getInventory().clearContent();
        ItemStack gems = new ItemStack(ModItems.coreFor(RpgOreTier.SUNBRASS), 2);
        player.getInventory().setItem(0, gems);
        Polishing.finish(player, gems, 3);
        boolean polish = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            polish |= Polishing.polished(s) && OreQuality.read(s) == OreQuality.SELECT;
        }
        polish &= retrySafe && gems.getCount() == 1;
        ok &= polish;
        out.add("polish " + polish + " (retrySafe=" + retrySafe + ")");
        player.getInventory().clearContent();

        // Crucible Smelter: batch load (rejects mixed quality), stoke + melt, grade 0 safe cancel, flawless pour keeps ★★★★!
        net.minecraft.core.BlockPos crucPos = player.blockPosition().relative(net.minecraft.core.Direction.SOUTH, 3);
        net.minecraft.world.level.block.state.BlockState prevCruc = level.getBlockState(crucPos);
        boolean crucibleOk = false;
        try {
            level.setBlock(crucPos, com.example.mod_template.registry.ModBlocks.CRUCIBLE_SMELTER.defaultBlockState(), 3);
            if (level.getBlockEntity(crucPos) instanceof com.example.mod_template.mining.crucible.CrucibleSmelterBlockEntity cbe) {
                boolean fueled = cbe.addFuel(500);
                ItemStack pureBatch = new ItemStack(ModItems.rawFor(RpgOreTier.DRACONITE), 4);
                OreQuality.write(pureBatch, OreQuality.PURE);
                ItemStack mixedBatch = new ItemStack(ModItems.rawFor(RpgOreTier.DRACONITE), 2);
                OreQuality.write(mixedBatch, OreQuality.SELECT);
                int added = cbe.addOre(pureBatch, 8, Mining.smeltSpeedMultiplier(player));
                int rejected = cbe.addOre(mixedBatch, 8, Mining.smeltSpeedMultiplier(player));
                for (int t = 0; t < 260 && !cbe.isMolten(); t++) {
                    com.example.mod_template.mining.crucible.CrucibleSmelterBlockEntity.serverTick(
                        level, crucPos, level.getBlockState(crucPos), cbe);
                }
                boolean becameMolten = cbe.isMolten();
                boolean locked = cbe.tryLockPour(player, level.getGameTime());
                ItemStack cancelled = cbe.finishPour(player, 0);
                boolean cancelKeptMolten = cancelled.isEmpty() && cbe.finishPour(player, 3).isEmpty()
                    && cbe.isMolten() && cbe.oreStack().getCount() == 4;
                cbe.tryLockPour(player, level.getGameTime());
                int batchesBefore = MinerData.of(player).smeltedBatches();
                ItemStack poured = cbe.finishPour(player, 3);
                crucibleOk = fueled && added == 4 && rejected == 0 && becameMolten && locked && cancelKeptMolten
                    && poured.is(ModItems.ingotFor(RpgOreTier.DRACONITE))
                    && poured.getCount() >= 4 && poured.getCount() <= 5
                    && OreQuality.read(poured) == OreQuality.PURE
                    && !cbe.isMolten() && cbe.oreStack().isEmpty()
                    && MinerData.of(player).smeltedBatches() == batchesBefore + 1;
            }
        } finally {
            level.setBlock(crucPos, prevCruc, 3);
        }
        ok &= crucibleOk;
        out.add("crucible " + (crucibleOk ? "ok" : "FAIL"));

        // Wild Cave Crystal (embedded 3D fracture minigame) + Disguised Crystal Spider + Miss-Click Echo Ambush test
        net.minecraft.core.BlockPos crysPos = player.blockPosition().relative(net.minecraft.core.Direction.NORTH, 3);
        net.minecraft.world.level.block.state.BlockState prevCrys = level.getBlockState(crysPos);
        boolean crystalSpiderOk = false;
        com.example.mod_template.mining.crystal.CrystalSpiderEntity spider = null;
        try {
            level.setBlock(crysPos, com.example.mod_template.registry.ModBlocks.ASTRALITE_CRYSTAL.defaultBlockState(), 3);
            spider = com.example.mod_template.registry.ModEntities.CRYSTAL_SPIDER.create(level);
            if (spider != null) {
                spider.setOreTier(RpgOreTier.ASTRALITE);
                spider.setDisguised(true);
                spider.moveTo(crysPos.getX() + 1.5, crysPos.getY(), crysPos.getZ() + 0.5, 0f, 0f);
                level.addFreshEntity(spider);
            }
            boolean wasDisguised = spider != null && spider.isDisguised();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
            com.example.mod_template.mining.crystal.CrystalCaveMobs.clearPlayer(player.getUUID());
            boolean missRegistered = false;
            boolean crystalNoPureAfterMiss = true;
            if (level.getBlockEntity(crysPos) instanceof com.example.mod_template.mining.crystal.RpgCrystalBlockEntity cbe) {
                // 1) First pickaxe tap gently awakens the crystal (zero unfair surprise miss on click #1!)
                cbe.handleCrystalStrike(player, 0.5f, 0.5f, 0.5f);
                boolean awakenedClean = cbe.isActive() && cbe.misses() == 0;
                // Tick past cooldown while ring is still far below the 0.50 target -> intentional miss!
                for (int t = 0; t < 7; t++) {
                    com.example.mod_template.mining.crystal.RpgCrystalBlockEntity.serverTick(level, crysPos, level.getBlockState(crysPos), cbe);
                }
                cbe.handleCrystalStrike(player, 0.5f, 0.5f, 0.5f);
                missRegistered = awakenedClean && cbe.misses() == 1;
                // 2) Wait until gliding ring aligns with each target mark on the central spire and strike cleanly!
                for (int s = 0; s < cbe.totalStrikesRequired() && level.getBlockState(crysPos).getBlock() instanceof com.example.mod_template.mining.crystal.RpgCrystalBlock; s++) {
                    for (int t = 0; t < 160; t++) {
                        com.example.mod_template.mining.crystal.RpgCrystalBlockEntity.serverTick(level, crysPos, level.getBlockState(crysPos), cbe);
                        if (t >= 7 && Math.abs(cbe.currentCursor() - cbe.targetPos()) <= cbe.perfectHalfWindow()) {
                            break;
                        }
                    }
                    cbe.handleCrystalStrike(player, 0.5f, 0.5f, 0.5f);
                }
            }
            boolean crystalBroken = level.getBlockState(crysPos).isAir();
            var dropBox = new net.minecraft.world.phys.AABB(crysPos).inflate(2.5);
            int droppedItems = 0;
            for (var it : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, dropBox)) {
                droppedItems++;
                if (OreQuality.read(it.getItem()) == OreQuality.PURE) {
                    crystalNoPureAfterMiss = false;
                }
                it.discard();
            }
            crystalNoPureAfterMiss &= droppedItems >= 1;
            boolean spiderWokeFromCrystal = spider != null && !spider.isDisguised();
            float hp0 = spider != null ? spider.getHealth() : 0f;
            if (spider != null) {
                spider.hurt(level.damageSources().playerAttack(player), 10.0f);
            }
            float pickDealt = spider != null ? (hp0 - spider.getHealth()) : 0f;
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            if (spider != null) {
                spider.invulnerableTime = 0;
            }
            float hp1 = spider != null ? spider.getHealth() : 0f;
            if (spider != null) {
                spider.hurt(level.damageSources().playerAttack(player), 10.0f);
            }
            float plainDealt = spider != null ? (hp1 - spider.getHealth()) : 0f;
            boolean pickBonusHit = pickDealt > plainDealt * 1.25f && pickDealt > 0f;
            boolean spiderStrong = spider != null && spider.getMaxHealth() >= 120f;
            // Verify ALL 3 crystal mobs scale strictly monotonically across ALL 5 ore tiers (Sunbrass -> Draconite)!
            var czTest = com.example.mod_template.registry.ModEntities.CRYSTAL_ZOMBIE.create(level);
            var csTest = com.example.mod_template.registry.ModEntities.CRYSTAL_SKELETON.create(level);
            var spTest = com.example.mod_template.registry.ModEntities.CRYSTAL_SPIDER.create(level);
            boolean mobTierScale = czTest != null && csTest != null && spTest != null;
            if (mobTierScale) {
                float prevZ = 0f, prevS = 0f, prevSp = 0f;
                for (RpgOreTier t : RpgOreTier.values()) {
                    czTest.setOreTier(t);
                    csTest.setOreTier(t);
                    spTest.setOreTier(t);
                    mobTierScale &= czTest.getMaxHealth() > prevZ && csTest.getMaxHealth() > prevS && spTest.getMaxHealth() > prevSp;
                    prevZ = czTest.getMaxHealth();
                    prevS = csTest.getMaxHealth();
                    prevSp = spTest.getMaxHealth();
                }
                mobTierScale &= prevZ >= 195f && prevS >= 155f && prevSp >= 170f
                    && !czTest.shouldDropLoot() && !csTest.shouldDropLoot() && !spTest.shouldDropLoot();
            }
            // Clean any noise mobs spawned by the crystal miss above first, then verify 1st-miss trigger & cooldown directly
            var echoBox = new net.minecraft.world.phys.AABB(crysPos).inflate(22.0);
            int fromCrystalMiss = 0;
            for (var z : level.getEntitiesOfClass(com.example.mod_template.mining.crystal.CrystalZombieEntity.class, echoBox)) {
                if (z.isNoiseSpawned()) { fromCrystalMiss++; z.discard(); }
            }
            for (var s : level.getEntitiesOfClass(com.example.mod_template.mining.crystal.CrystalSkeletonEntity.class, echoBox)) {
                if (s.isNoiseSpawned()) { fromCrystalMiss++; s.discard(); }
            }
            com.example.mod_template.mining.crystal.CrystalCaveMobs.clearPlayer(player.getUUID());
            // With four already spawned, even a guaranteed double wave must stop at five.
            VeinMobBudget echoBudget = new VeinMobBudget();
            for (int i = 0; i < 4; i++) echoBudget.spawned();
            int echoSpawned = com.example.mod_template.mining.crystal.CrystalCaveMobs.triggerMissEcho(
                level, crysPos, RpgOreTier.DRACONITE, player, 2, echoBudget);
            int echoCooldownBlocked = com.example.mod_template.mining.crystal.CrystalCaveMobs.triggerMissEcho(
                level, crysPos, RpgOreTier.DRACONITE, player, 2, new VeinMobBudget());
            boolean echoFarEnough = true;
            for (var z : level.getEntitiesOfClass(com.example.mod_template.mining.crystal.CrystalZombieEntity.class, echoBox)) {
                if (z.isNoiseSpawned()) {
                    echoFarEnough &= z.distanceToSqr(player) >= 25.0 && z.getOreTier() == RpgOreTier.DRACONITE;
                    z.discard();
                }
            }
            for (var s : level.getEntitiesOfClass(com.example.mod_template.mining.crystal.CrystalSkeletonEntity.class, echoBox)) {
                if (s.isNoiseSpawned()) {
                    echoFarEnough &= s.distanceToSqr(player) >= 25.0 && s.getOreTier() == RpgOreTier.DRACONITE;
                    s.discard();
                }
            }
            boolean peaceful = level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL;
            com.example.mod_template.mining.crystal.CrystalCaveMobs.clearPlayer(player.getUUID());
            int sixth = com.example.mod_template.mining.crystal.CrystalCaveMobs.triggerMissEcho(
                level, crysPos, RpgOreTier.DRACONITE, player, 2, echoBudget);
            boolean echoOk = sixth == 0 && (peaceful || (fromCrystalMiss >= 1 && echoSpawned == 1))
                && echoCooldownBlocked == 0 && echoFarEnough
                && echoBudget.remaining() == 1 - echoSpawned;
            crystalSpiderOk = wasDisguised && missRegistered && crystalBroken && crystalNoPureAfterMiss
                && spiderWokeFromCrystal && pickBonusHit && spiderStrong && mobTierScale && echoOk;
            if (!crystalSpiderOk) {
                out.add("crystalDebug(disg=" + wasDisguised + ",miss=" + missRegistered + ",brk=" + crystalBroken
                    + ",noPure=" + crystalNoPureAfterMiss + ",woke=" + spiderWokeFromCrystal
                    + ",pick=" + pickDealt + "/" + plainDealt + ",str=" + spiderStrong + ",tier=" + mobTierScale
                    + ",echo=" + fromCrystalMiss + "/" + echoSpawned + "/" + echoCooldownBlocked + "/" + echoFarEnough + ")");
            }
        } finally {
            level.setBlock(crysPos, prevCrys, 3);
            if (spider != null) {
                spider.discard();
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        ok &= crystalSpiderOk;
        out.add("crystal+spider " + (crystalSpiderOk ? "ok" : "FAIL"));

        // perks
        data.forceRank(Profession.MINER, "miners_sense", 5);
        data.forceRank(Profession.MINER, "eternal_veins", 2);
        data.forceRank(Profession.MINER, "diggers_luck", 1);
        data.forceRank(Profession.MINER, "dowsing_rod", 2);
        double radius = Mining.hitRadius(player, 4.0);
        int regrow;
        int fortune;
        Mining.begin(player);
        try {
            regrow = Mining.regrow(1000);
            fortune = Mining.fortune(2);
        } finally {
            Mining.end();
        }
        boolean perks = Math.abs(radius - 5.0) < 1e-6 && regrow == 600 && fortune == 3
            && Math.abs(Mining.smeltSpeedMultiplier(player) - 1.4f) < 1e-4f
            && Math.abs(Mining.smeltBonusIngotChance(player) - 0.30f) < 1e-4f
            && Mining.legendTriggerChance(0.80f, player) > 0.35f;
        ok &= perks;
        out.add("perks: hit radius " + radius + ", regrow " + regrow + ", fortune " + fortune
            + (perks ? " ok" : " FAIL"));

        player.setGameMode(mode);
        return String.join("; ", out) + (ok ? " (ok)" : " (FAIL)");
    }
}
