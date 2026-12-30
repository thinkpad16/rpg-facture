package com.example.mod_template;

import com.example.mod_template.bamboo.BambooMinigameLogic;
import com.example.mod_template.bamboo.BambooStalk;
import com.example.mod_template.bamboo.RpgBambooTier;
import com.example.mod_template.config.OreGlobalSettings;
import com.example.mod_template.config.OreSettingsManager;
import com.example.mod_template.config.OreTierSettings;
import com.example.mod_template.forge.ForgeHearthBlockEntity;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.herb.HerbMinigameLogic;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.herb.RpgHerbTier;
import com.example.mod_template.lily.LilyMinigameLogic;
import com.example.mod_template.lily.RpgLilyTier;
import com.example.mod_template.moss.MossCluster;
import com.example.mod_template.moss.MossMinigameLogic;
import com.example.mod_template.moss.RpgMossTier;
import com.example.mod_template.ore.FissureLayout;
import com.example.mod_template.ore.FissureLayout.SurfacePixel;
import com.example.mod_template.ore.OreFaceBasis;
import com.example.mod_template.ore.RpgOreBlockEntity;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.ore.VeinCluster;
import com.example.mod_template.ore.VeinCluster.SurfaceNode;
import com.example.mod_template.reed.ReedMinigameLogic;
import com.example.mod_template.reed.RpgReedTier;
import com.example.mod_template.resin.ResinMinigameLogic;
import com.example.mod_template.resin.RpgResinTier;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ModTemplateTest {

    @Test
    void modIdMatchesConvention() {
        assertEquals("mod_template", ModTemplate.MOD_ID);
    }

    @Test
    void fiveDistinctRpgTiersAreOrderedAndUnique() {
        RpgOreTier[] tiers = RpgOreTier.values();
        assertEquals(5, tiers.length);

        Set<String> ids = new HashSet<>();
        Set<String> rawIds = new HashSet<>();
        Set<String> coreIds = new HashSet<>();

        for (int i = 0; i < tiers.length; i++) {
            RpgOreTier t = tiers[i];
            assertEquals(i + 1, t.tierLevel());
            assertEquals(i, t.requiredPickaxeLevel());
            assertTrue(ids.add(t.id()));
            assertTrue(rawIds.add(t.rawItemId()));
            assertTrue(coreIds.add(t.coreItemId()));
            assertSame(t, RpgOreTier.byId(t.id()));
        }
    }

    @Test
    void oreFaceBasisAndAll72ThreeDimensionalSeamTransitionsAlign() {
        BlockPos origin = new BlockPos(10, 20, 30);
        for (Direction facing : Direction.values()) {
            OreFaceBasis basis = OreFaceBasis.of(facing);
            assertEquals(1.0, basis.rightU().length(), 1e-6);
            assertEquals(1.0, basis.downV().length(), 1e-6);
            assertEquals(1.0, basis.normalN().length(), 1e-6);

            // Right-handed CCW winding check: downV x rightU == normalN
            Vec3 cross = basis.downV().cross(basis.rightU());
            assertEquals(basis.normalN().x, cross.x, 1e-6);
            assertEquals(basis.normalN().y, cross.y, 1e-6);
            assertEquals(basis.normalN().z, cross.z, 1e-6);

            // Check all 4 tangent edges x 3 geometric continuations (inside 90°, coplanar, outside 90°)
            SurfaceNode node = new SurfaceNode(origin, facing);
            Direction[] edges = new Direction[] {
                basis.dirPosU(), basis.dirNegU(), basis.dirPosV(), basis.dirNegV()
            };
            for (Direction edge : edges) {
                int exitU = edge == basis.dirPosU() ? 15 : (edge == basis.dirNegU() ? 0 : 7);
                int exitV = edge == basis.dirPosV() ? 15 : (edge == basis.dirNegV() ? 0 : 8);
                Vec3 exitWorld = basis.toWorld(origin, exitU + 0.5, exitV + 0.5, 0.0);

                for (SurfaceNode cand : VeinCluster.candidateNeighborsAcrossEdge(node, edge)) {
                    // Bidirectional symmetry: cand must also find node as a valid edge neighbor!
                    assertNotNull(FissureLayout.findExitDir(cand, node),
                        "Missing reverse 3D edge from " + cand + " back to " + node);

                    int[] entry = FissureLayout.projectSeamPixel(node, exitU, exitV, cand);
                    assertTrue(FissureLayout.isOutsideCornerPockets(entry[0], entry[1]),
                        "Projected seam pixel entered corner pocket: " + entry[0] + "," + entry[1] + " on " + cand);

                    Vec3 entryWorld = OreFaceBasis.of(cand.facing()).toWorld(cand.pos(), entry[0] + 0.5, entry[1] + 0.5, 0.0);
                    double gapPx = exitWorld.distanceTo(entryWorld) * 16.0;
                    assertTrue(gapPx <= 1.5,
                        "3D seam gap too large (" + gapPx + " px) between " + node + " and " + cand);
                }
            }
        }
    }

    @Test
    void singleFaceFissuresStayClearAndOrthogonal() {
        for (RpgOreTier tier : RpgOreTier.values()) {
            for (Direction dir : Direction.values()) {
                BlockPos pos = new BlockPos(dir.ordinal() * 7, -15, tier.tierLevel() * 11);
                FissureLayout layout = FissureLayout.forSingleFace(pos, dir, tier);
                assertEquals(tier.strikesRequired(), layout.totalStrikes());

                int strikeSum = 0;
                for (FissureLayout.Branch branch : layout.branches()) {
                    strikeSum += branch.strikesAllocated();
                    List<SurfacePixel> pixels = branch.pixels();
                    for (int i = 0; i < pixels.size(); i++) {
                        SurfacePixel px = pixels.get(i);
                        assertTrue(FissureLayout.isInSingleClearZone(px.u(), px.v()));
                        if (i > 0) {
                            SurfacePixel prev = pixels.get(i - 1);
                            assertEquals(1, Math.abs(px.u() - prev.u()) + Math.abs(px.v() - prev.v()));
                        }
                    }
                }
                assertEquals(tier.strikesRequired(), strikeSum);
            }
        }
    }

    @Test
    void threeDimensionalFloorWallAndLedgeVeinsGenerateContinuousClearFissures() {
        // Test 1: Inside 90° wall-to-floor crease (exact Screenshot 2 scenario!) + flat extension + outside 90° wrap
        BlockPos base = new BlockPos(0, 64, 0);
        List<SurfaceNode> complex3D = List.of(
            // Floor approaching wall (UP)
            new SurfaceNode(base.south(1), Direction.UP),
            // Same air block: BOTH floor (UP) AND vertical wall (SOUTH) meeting at 90° inside crease!
            new SurfaceNode(base, Direction.UP),
            new SurfaceNode(base, Direction.SOUTH),
            // Climbing up the vertical wall (SOUTH)
            new SurfaceNode(base.above(1), Direction.SOUTH),
            new SurfaceNode(base.above(1).east(1), Direction.SOUTH),
            // Wrapping 90° outside over the top of the wall ledge onto top floor (UP)!
            new SurfaceNode(base.above(2).north(1), Direction.UP),
            new SurfaceNode(base.above(2).north(1).east(1), Direction.UP)
        );

        // Test 2: Large 15-block connected 3D cave vein (max worldgen vein size!)
        List<SurfaceNode> big15 = new ArrayList<>();
        for (int x = 0; x < 4; x++) {
            for (int z = 0; z < 3; z++) {
                big15.add(new SurfaceNode(base.offset(x, 0, z), Direction.UP));
            }
        }
        // Plus 3 vertical wall faces climbing up the north edge via 90° inside crease!
        for (int x = 0; x < 3; x++) {
            big15.add(new SurfaceNode(base.offset(x, 0, 0), Direction.SOUTH));
        }

        for (RpgOreTier tier : RpgOreTier.values()) {
            for (List<SurfaceNode> vein : List.of(complex3D, big15)) {
                SurfaceNode ctrl = vein.stream().min(SurfaceNode::compareTo).orElseThrow();
                FissureLayout layout = FissureLayout.forSurfaceCluster(ctrl, vein, tier);
                int expectedStrikes = VeinCluster.computeStrikesRequired(tier, vein.size());
                assertEquals(expectedStrikes, layout.totalStrikes());

                int strikeSum = 0;
                Set<SurfaceNode> touched = new HashSet<>();
                for (FissureLayout.Branch branch : layout.branches()) {
                    strikeSum += branch.strikesAllocated();
                    assertTrue(branch.strikesAllocated() >= 1);
                    List<SurfacePixel> pixels = branch.pixels();
                    for (int i = 0; i < pixels.size(); i++) {
                        SurfacePixel px = pixels.get(i);
                        assertTrue(FissureLayout.isOutsideCornerPockets(px.u(), px.v()),
                            "Pixel entered corner pocket: " + px);
                        touched.add(new SurfaceNode(px.pos(), px.facing()));
                        if (i > 0) {
                            SurfacePixel prev = pixels.get(i - 1);
                            if (prev.pos().equals(px.pos()) && prev.facing() == px.facing()) {
                                assertEquals(1, Math.abs(px.u() - prev.u()) + Math.abs(px.v() - prev.v()));
                            } else {
                                double gapPx = prev.worldCenter(0.0).distanceTo(px.worldCenter(0.0)) * 16.0;
                                assertTrue(gapPx <= 1.5, "Large 3D jump between " + prev + " and " + px + ": " + gapPx);
                            }
                        }
                    }
                }
                assertEquals(expectedStrikes, strikeSum);
                assertEquals(new HashSet<>(vein), touched, "Every 3D face in vein must be traversed by fissure!");
            }
        }
    }

    @Test
    void nonDestructiveYieldQualityCurveDecreasesWithoutZeroingFloor() {
        assertEquals(100, RpgOreBlockEntity.computeYieldQualityPercent(0));
        assertEquals(75, RpgOreBlockEntity.computeYieldQualityPercent(1));
        assertEquals(55, RpgOreBlockEntity.computeYieldQualityPercent(2));
        assertEquals(35, RpgOreBlockEntity.computeYieldQualityPercent(3));
        assertEquals(20, RpgOreBlockEntity.computeYieldQualityPercent(4));
        assertEquals(12, RpgOreBlockEntity.computeYieldQualityPercent(5));
        assertEquals(12, RpgOreBlockEntity.computeYieldQualityPercent(20));
    }

    @Test
    void sparkInterpolatesSmoothlyAcrossBlockSeamsAndStraightVeinsHaveSingleContinuousBranch() {
        BlockPos base = new BlockPos(0, 64, 0);
        // Straight 5-block vein must NEVER spawn a fake jump-back micro-branch at block 0!
        List<SurfaceNode> strip = List.of(
            new SurfaceNode(base, Direction.UP),
            new SurfaceNode(base.east(1), Direction.UP),
            new SurfaceNode(base.east(2), Direction.UP),
            new SurfaceNode(base.east(3), Direction.UP),
            new SurfaceNode(base.east(4), Direction.UP)
        );
        for (RpgOreTier tier : RpgOreTier.values()) {
            FissureLayout layout = FissureLayout.forSurfaceCluster(strip.getFirst(), strip, tier);
            assertEquals(1, layout.branchCount(),
                "Straight non-forked vein should have 1 continuous branch for " + tier);

            FissureLayout.Branch main = layout.branch(0);
            Vec3 prevWorld = main.sampleSpark(0.0f).worldPos(OreFaceBasis.FISSURE_PLANE_HEIGHT);
            for (int step = 1; step <= (main.length() - 1) * 4; step++) {
                float c = step / 4.0f;
                Vec3 curWorld = main.sampleSpark(c).worldPos(OreFaceBasis.FISSURE_PLANE_HEIGHT);
                double deltaPx = curWorld.distanceTo(prevWorld) * 16.0;
                assertTrue(deltaPx <= 0.45,
                    "Jerky spark jump (" + deltaPx + " px per 0.25-pixel step) at cursor=" + c);
                prevWorld = curWorld;
            }
        }
    }

    @Test
    void higherOreTiersScaleMinigameDifficultyMonotonically() {
        RpgOreTier[] tiers = RpgOreTier.values();
        for (int i = 1; i < tiers.length; i++) {
            RpgOreTier easier = tiers[i - 1];
            RpgOreTier harder = tiers[i];
            assertTrue(harder.strikesRequired() > easier.strikesRequired());
            assertTrue(harder.glideSpeedPerTick() > easier.glideSpeedPerTick());
            assertTrue(harder.hitRadiusPixels() < easier.hitRadiusPixels());
            assertTrue(harder.perfectRadiusPixels() < easier.perfectRadiusPixels());
            assertTrue(harder.cooldownTicks() < easier.cooldownTicks());
            assertTrue(harder.effectiveGlideSpeed(3, 10) > easier.effectiveGlideSpeed(3, 10));
        }
    }

    @Test
    void veinDropsNeverExceedEightTotalAndScaleWithPerformance() {
        for (int faces : new int[] { 1, 2, 4, 8, 12, 15, 32, 64 }) {
            for (int misses = 0; misses <= 8; misses++) {
                for (int perfect = 0; perfect <= 10; perfect += 2) {
                    for (int fortune = 0; fortune <= 5; fortune++) {
                        RpgOreBlockEntity.DropCalculation d =
                            RpgOreBlockEntity.calculateVeinDrops(faces, 10, perfect, misses, fortune, 0.0f);
                        assertTrue(d.rawCount() >= 0 && d.coreCount() >= 0);
                        assertTrue(d.totalDrops() <= RpgOreBlockEntity.MAX_VEIN_TOTAL_DROPS,
                            "Vein dropped more than 8 resources: " + d + " for faces=" + faces + ", fortune=" + fortune);
                    }
                }
            }
        }

        // Monotonic growth with vein size (bigger vein -> more ore, strictly capped at 8!)
        int prevTotal = 0;
        for (int faces = 1; faces <= 15; faces++) {
            int drops = RpgOreBlockEntity.calculateVeinDrops(faces, 10, 10, 0, 0, 0.5f).totalDrops();
            assertTrue(drops >= prevTotal, "Larger vein (" + faces + ") dropped less than smaller vein!");
            prevTotal = drops;
        }
        assertEquals(1, RpgOreBlockEntity.calculateVeinDrops(1, 10, 10, 0, 0, 0.5f).totalDrops());
        assertEquals(3, RpgOreBlockEntity.calculateVeinDrops(4, 10, 10, 0, 0, 0.5f).totalDrops());
        assertEquals(5, RpgOreBlockEntity.calculateVeinDrops(8, 10, 10, 0, 0, 0.5f).totalDrops());
        assertEquals(8, RpgOreBlockEntity.calculateVeinDrops(12, 10, 10, 0, 0, 0.5f).totalDrops());
        assertEquals(8, RpgOreBlockEntity.calculateVeinDrops(15, 10, 10, 0, 0, 0.5f).totalDrops());

        // On a 12-block vein: flawless mastery > clean without perfects > 2 misses > ruined
        RpgOreBlockEntity.DropCalculation flawless = RpgOreBlockEntity.calculateVeinDrops(12, 10, 10, 0, 0, 0.5f);
        RpgOreBlockEntity.DropCalculation cleanNoPerfect = RpgOreBlockEntity.calculateVeinDrops(12, 10, 0, 0, 0, 0.5f);
        RpgOreBlockEntity.DropCalculation twoMisses = RpgOreBlockEntity.calculateVeinDrops(12, 10, 2, 2, 0, 0.5f);
        RpgOreBlockEntity.DropCalculation ruined = RpgOreBlockEntity.calculateVeinDrops(12, 10, 0, 6, 0, 0.5f);

        assertEquals(8, flawless.totalDrops());
        assertTrue(flawless.coreCount() >= 1);
        assertTrue(flawless.totalDrops() > cleanNoPerfect.totalDrops());
        assertTrue(cleanNoPerfect.totalDrops() > twoMisses.totalDrops());
        assertTrue(twoMisses.totalDrops() > ruined.totalDrops());
        assertTrue(ruined.totalDrops() >= 1);
    }

    @Test
    void regeneratingOreTiersHaveUniqueIdsMonotonicCooldownsAndCleanRechargeProgress() {
        Set<String> allIds = new HashSet<>();
        int prevCooldown = 0;
        for (RpgOreTier tier : RpgOreTier.values()) {
            assertTrue(allIds.add(tier.depositBlockId()));
            assertTrue(allIds.add(tier.regeneratingDepositBlockId()));
            assertTrue(tier.regenCooldownTicks() > prevCooldown);
            prevCooldown = tier.regenCooldownTicks();
        }

        RpgOreBlockEntity.VeinState vs = new RpgOreBlockEntity.VeinState();
        vs.respawnDuration = 600;
        vs.respawnTicks = 600;
        assertTrue(vs.isOnCooldown());
        assertEquals(0.0f, vs.rechargeProgress(), 1e-5f);

        vs.respawnTicks = 300;
        assertEquals(0.5f, vs.rechargeProgress(), 1e-5f);

        vs.respawnTicks = 0;
        assertFalse(vs.isOnCooldown());
        assertEquals(1.0f, vs.rechargeProgress(), 1e-5f);
    }

    @Test
    void datapackAndConfigOverridesWorkCleanlyWithPartialJsonAndLiveDrops() {
        try {
            // 1. Round-trip default combined config JSON cleanly
            OreSettingsManager.Snapshot defaults = OreSettingsManager.Snapshot.defaults();
            JsonObject exported = OreSettingsManager.buildDefaultConfigJson(defaults);
            OreSettingsManager.Snapshot roundTripped = OreSettingsManager.parseCombinedConfigJson(defaults, exported);
            assertEquals(defaults.global().maxClusterSize(), roundTripped.global().maxClusterSize());
            for (RpgOreTier t : RpgOreTier.values()) {
                assertEquals(defaults.tier(t), roundTripped.tier(t));
            }

            // 2. Partial datapack override for Draconite (minigame speed + custom drops + cooldown_seconds)
            JsonObject dracoPatch = JsonParser.parseString("""
                {
                  "minigame": {
                    "strikes_required": 12,
                    "glide_speed_per_tick": 0.30,
                    "hit_radius_pixels": 1.5
                  },
                  "drops": {
                    "raw_item": "minecraft:diamond",
                    "max_total_drops": 14,
                    "allow_rare_core": false
                  },
                  "regenerating": {
                    "cooldown_seconds": 180,
                    "extra_cooldown_ticks_per_block": 40
                  }
                }
                """).getAsJsonObject();

            OreTierSettings mergedDraco = OreTierSettings.mergeFromJson(
                OreTierSettings.defaultsFor(RpgOreTier.DRACONITE),
                dracoPatch
            );
            assertEquals(12, mergedDraco.strikesRequired());
            assertEquals(0.30f, mergedDraco.glideSpeedPerTick(), 1e-5f);
            assertEquals(1.5f, mergedDraco.hitRadiusPixels(), 1e-5f);
            assertEquals("minecraft:diamond", mergedDraco.rawItemId());
            assertEquals(14, mergedDraco.maxTotalDrops());
            assertFalse(mergedDraco.allowRareCore());
            assertEquals(3600, mergedDraco.regenCooldownTicks());
            assertEquals(3600 + 4 * 40, mergedDraco.regenCooldownForVein(5));
            // Omitted fields cleanly preserved from defaults
            assertEquals(4, mergedDraco.requiredPickaxeLevel());

            // 3. Partial global override (custom miss yield curve)
            JsonObject globalPatch = JsonParser.parseString("""
                {
                  "miss_yield_curve": [100, 50, 25, 0],
                  "max_cluster_size": 32
                }
                """).getAsJsonObject();
            OreGlobalSettings mergedGlobal = OreGlobalSettings.mergeFromJson(OreGlobalSettings.DEFAULTS, globalPatch);
            assertEquals(32, mergedGlobal.maxClusterSize());
            assertEquals(50, mergedGlobal.yieldQualityPercent(1));
            assertEquals(0, mergedGlobal.yieldQualityPercent(5));

            // 4. Live OreSettingsManager propagation + drop calculation honors new max_total_drops & disabled cores
            EnumMap<RpgOreTier, OreTierSettings> map = new EnumMap<>(RpgOreTier.class);
            for (RpgOreTier t : RpgOreTier.values()) {
                map.put(t, t == RpgOreTier.DRACONITE ? mergedDraco : OreTierSettings.defaultsFor(t));
            }
            OreSettingsManager.installForTests(mergedGlobal, map);

            assertEquals(12, RpgOreTier.DRACONITE.strikesRequired());
            assertEquals(3600, RpgOreTier.DRACONITE.regenCooldownTicks());
            assertEquals(50, RpgOreBlockEntity.computeYieldQualityPercent(1));

            RpgOreBlockEntity.DropCalculation customDrops = RpgOreBlockEntity.calculateVeinDrops(
                mergedDraco, mergedGlobal, 12, 12, 12, 0, 0, 0.0f
            );
            assertEquals(14, customDrops.totalDrops());
            assertEquals(14, customDrops.rawCount());
            assertEquals(0, customDrops.coreCount());
        } finally {
            OreSettingsManager.resetToDefaultsForTests();
        }
    }

    @Test
    void allFiveTiersProduceDistinctSingleAndMultiFaceFissurePatterns() {
        BlockPos pos = new BlockPos(4, -20, 8);
        Set<List<SurfacePixel>> singleSignatures = new HashSet<>();
        for (RpgOreTier tier : RpgOreTier.values()) {
            FissureLayout single = FissureLayout.forSingleFace(pos, Direction.UP, tier);
            assertTrue(singleSignatures.add(single.branch(0).pixels()),
                "Single-face main fissure pattern collided for tier " + tier);
        }
        assertEquals(5, singleSignatures.size());

        List<SurfaceNode> strip = List.of(
            new SurfaceNode(pos, Direction.UP),
            new SurfaceNode(pos.east(1), Direction.UP),
            new SurfaceNode(pos.east(2), Direction.UP),
            new SurfaceNode(pos.east(3), Direction.UP)
        );
        Set<List<SurfacePixel>> multiSignatures = new HashSet<>();
        for (RpgOreTier tier : RpgOreTier.values()) {
            FissureLayout multi = FissureLayout.forSurfaceCluster(strip.getFirst(), strip, tier);
            List<SurfacePixel> pixels = multi.branch(0).pixels();
            assertTrue(multiSignatures.add(pixels),
                "Multi-face fissure pattern collided for tier " + tier);

            // Also verify zero self-revisit along a straight vein across all 5 tiers!
            assertEquals(pixels.size(), new HashSet<>(pixels).size(),
                "Self-overlapping fissure pixel detected on straight vein for tier " + tier);
        }
        assertEquals(5, multiSignatures.size());
    }

    @Test
    void higherRarityOreTiersHaveStrictlyLowerSpawnChanceAndSupportOverrides() throws Exception {
        RpgOreTier[] tiers = RpgOreTier.values();
        float prevSpawnChance = Float.MAX_VALUE;
        int prevPlacedRarity = 0;

        for (RpgOreTier tier : tiers) {
            float chance = tier.defaultSpawnChance();
            assertTrue(chance > 0.0f && chance <= 1.0f);
            assertTrue(chance < prevSpawnChance,
                "Expected higher rarity tier " + tier + " to have strictly lower spawn_chance than previous tier");
            prevSpawnChance = chance;

            // Verify placed_feature rarity_filter chance monotonically increases (rarer = higher 1-in-N denominator)
            try (var in = ModTemplateTest.class.getResourceAsStream(
                "/data/mod_template/worldgen/placed_feature/" + tier.id() + "_overworld.json"
            )) {
                assertNotNull(in, "Missing placed_feature JSON for " + tier.id());
                String jsonText = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                JsonObject obj = JsonParser.parseString(jsonText).getAsJsonObject();
                int placedChance = obj.getAsJsonArray("placement").get(0).getAsJsonObject().get("chance").getAsInt();
                assertTrue(placedChance > prevPlacedRarity,
                    "Expected higher rarity tier " + tier + " placed_feature rarity_filter (" + placedChance
                        + ") to exceed previous tier (" + prevPlacedRarity + ")");
                prevPlacedRarity = placedChance;
            }
        }

        // Verify partial datapack/config override for worldgen.spawn_chance
        JsonObject patch = JsonParser.parseString("""
            {
              "worldgen": {
                "spawn_chance": 0.12
              }
            }
            """).getAsJsonObject();
        OreTierSettings patched = OreTierSettings.mergeFromJson(
            OreTierSettings.defaultsFor(RpgOreTier.DRACONITE),
            patch
        );
        assertEquals(0.12f, patched.spawnChance(), 1e-5f);
    }

    @Test
    void fourMushroomTiersHaveUniqueMechanicsRaritySpawnsVariedModelsAndAccurateMinigame() throws Exception {
        RpgHerbTier[] mushrooms = RpgHerbTier.values();
        assertEquals(4, mushrooms.length);

        Set<RpgHerbTier.HerbMechanic> mechs = new HashSet<>();
        float prevChance = Float.MAX_VALUE;
        int prevPlacedRarity = 0;

        for (int i = 0; i < mushrooms.length; i++) {
            RpgHerbTier t = mushrooms[i];
            assertEquals(i + 1, t.tierLevel());
            assertTrue(mechs.add(t.mechanic()), "Duplicate mushroom mechanic on " + t);
            assertTrue(t.defaultSpawnChance() < prevChance, "Higher rarity mushroom must spawn less often: " + t);
            prevChance = t.defaultSpawnChance();

            try (var in = ModTemplateTest.class.getResourceAsStream(
                "/data/mod_template/worldgen/placed_feature/" + t.id() + "_herb.json"
            )) {
                assertNotNull(in, "Missing mushroom placed_feature JSON for " + t.id());
                String jsonText = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                int rarity = JsonParser.parseString(jsonText).getAsJsonObject()
                    .getAsJsonArray("placement").get(0).getAsJsonObject().get("chance").getAsInt();
                assertTrue(rarity > prevPlacedRarity, "Expected rarer placed_feature for " + t);
                prevPlacedRarity = rarity;
            }

            try (var bsIn = ModTemplateTest.class.getResourceAsStream(
                "/assets/mod_template/blockstates/" + t.bushBlockId() + ".json"
            )) {
                assertNotNull(bsIn, "Missing blockstate for " + t.bushBlockId());
                String bsText = new String(bsIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                JsonObject bs = JsonParser.parseString(bsText).getAsJsonObject();
                assertEquals(4, bs.getAsJsonObject("variants").getAsJsonArray("stage=2").size(),
                    "Expected 4 varied 3D models for " + t.id());
            }
            for (int v = 0; v < 4; v++) {
                assertNotNull(
                    ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/" + t.id() + "_v" + v + ".json"),
                    "Missing variant model " + t.id() + "_v" + v
                );
            }
        }

        // 1. Browncap: direct hit -> PERFECT, far hit -> MISS
        Vec3 brownTarget = HerbMinigameLogic.activeTargetLocal(RpgHerbTier.BROWNCAP, 0, 42L);
        assertEquals(HerbMinigameLogic.CutOutcome.PERFECT,
            HerbMinigameLogic.evaluateCut(RpgHerbTier.BROWNCAP, 0, 42L, 0f, false, brownTarget));
        assertEquals(HerbMinigameLogic.CutOutcome.MISS,
            HerbMinigameLogic.evaluateCut(RpgHerbTier.BROWNCAP, 0, 42L, 0f, false, new Vec3(0.0, 0.9, 0.0)));

        // 2. Scarletcap: breathing spores open peak -> PERFECT, closed trough -> MISS
        Vec3 scarletTarget = HerbMinigameLogic.activeTargetLocal(RpgHerbTier.SCARLETCAP, 0, 42L);
        float openTick = (float) (Math.PI / (2.0 * 0.095));
        float closedTick = (float) (3.0 * Math.PI / (2.0 * 0.095));
        assertEquals(HerbMinigameLogic.CutOutcome.PERFECT,
            HerbMinigameLogic.evaluateCut(RpgHerbTier.SCARLETCAP, 0, 42L, openTick, false, scarletTarget));
        assertEquals(HerbMinigameLogic.CutOutcome.MISS,
            HerbMinigameLogic.evaluateCut(RpgHerbTier.SCARLETCAP, 0, 42L, closedTick, false, scarletTarget));

        // 3. Ambermorel: active golden cap at peak pulse -> PERFECT, rotating mold trap -> THORN_OR_FLARE
        Vec3 amberTarget = HerbMinigameLogic.activeTargetLocal(RpgHerbTier.AMBERMOREL, 0, 42L);
        List<Vec3> amberTraps = HerbMinigameLogic.thornTrapLocals(RpgHerbTier.AMBERMOREL, 0, 42L, 0f);
        assertEquals(1, amberTraps.size());
        float amberPeakTick = (float) (Math.PI / (2.0 * 0.115));
        assertEquals(HerbMinigameLogic.CutOutcome.PERFECT,
            HerbMinigameLogic.evaluateCut(RpgHerbTier.AMBERMOREL, 0, 42L, amberPeakTick, false, amberTarget));
        assertEquals(HerbMinigameLogic.CutOutcome.THORN_OR_FLARE,
            HerbMinigameLogic.evaluateCut(RpgHerbTier.AMBERMOREL, 0, 42L, 0f, false, amberTraps.getFirst()));

        // 4. Gloomshroom: aligned spore crossing at t=0 -> PERFECT, far away -> MISS
        Vec3 gloomTarget = HerbMinigameLogic.activeTargetLocal(RpgHerbTier.GLOOMSHROOM, 0, 42L);
        assertEquals(HerbMinigameLogic.CutOutcome.PERFECT,
            HerbMinigameLogic.evaluateCut(RpgHerbTier.GLOOMSHROOM, 0, 42L, 0f, false, gloomTarget));
        float farTick = (float) (Math.PI / (2.0 * 0.080));
        assertEquals(HerbMinigameLogic.CutOutcome.MISS,
            HerbMinigameLogic.evaluateCut(RpgHerbTier.GLOOMSHROOM, 0, 42L, farTick, false, gloomTarget));

        // 5. Drop quality progression: PRISTINE (exceptional roll) > CHOICE > STANDARD > CRUSHED
        HerbMinigameLogic.HerbDropResult pristine = HerbMinigameLogic.computeDrops(RpgHerbTier.GLOOMSHROOM, 6, 6, 0, false, 0.99f, 0.005);
        HerbMinigameLogic.HerbDropResult choice = HerbMinigameLogic.computeDrops(RpgHerbTier.GLOOMSHROOM, 6, 1, 0, false, 0.99f, 0.99);
        HerbMinigameLogic.HerbDropResult standard = HerbMinigameLogic.computeDrops(RpgHerbTier.GLOOMSHROOM, 6, 1, 2, false, 0.0f, 0.99);
        HerbMinigameLogic.HerbDropResult crushed = HerbMinigameLogic.computeDrops(RpgHerbTier.GLOOMSHROOM, 6, 0, 4, false, 0.0f, 0.99);
        assertEquals(HerbQuality.PRISTINE, pristine.quality());
        assertEquals(1, pristine.essenceCount());
        assertEquals(HerbQuality.CHOICE, choice.quality());
        assertEquals(HerbQuality.STANDARD, standard.quality());
        assertEquals(HerbQuality.CRUSHED, crushed.quality());
        assertEquals(0, crushed.essenceCount());
        assertTrue(pristine.herbCount() >= choice.herbCount());
        assertTrue(choice.herbCount() >= standard.herbCount());
    }

    @Test
    void fourMossTiersHaveUniqueMechanicsRaritySpawnsSeamlessModelsAndMultiFaceMinigame() throws Exception {
        RpgMossTier[] tiers = RpgMossTier.values();
        assertEquals(4, tiers.length);

        Set<String> allIds = new HashSet<>();
        Set<RpgMossTier.MossMechanic> mechs = new HashSet<>();
        float prevChance = Float.MAX_VALUE;
        int prevPlacedRarity = 0;
        int prevCooldown = 0;

        for (int i = 0; i < tiers.length; i++) {
            RpgMossTier t = tiers[i];
            assertEquals(i + 1, t.tierLevel());
            assertSame(t, RpgMossTier.byId(t.id()));
            assertTrue(allIds.add(t.blockId()));
            assertTrue(allIds.add(t.regeneratingBlockId()));
            assertTrue(allIds.add(t.clumpItemId()));
            if (t.hasEssenceItem()) {
                assertTrue(allIds.add(t.essenceItemId()));
            }
            assertTrue(mechs.add(t.mechanic()), "Duplicate moss mechanic on " + t);
            assertTrue(t.defaultSpawnChance() < prevChance, "Higher rarity moss must spawn less often: " + t);
            prevChance = t.defaultSpawnChance();
            assertTrue(t.regenCooldownTicks() > prevCooldown, "Higher tier moss regen cooldown should increase: " + t);
            prevCooldown = t.regenCooldownTicks();

            // Verify placed_feature rarity_filter increases strictly (4 -> 9 -> 18 -> 34)
            try (var in = ModTemplateTest.class.getResourceAsStream(
                "/data/mod_template/worldgen/placed_feature/" + t.id() + ".json"
            )) {
                assertNotNull(in, "Missing moss placed_feature JSON for " + t.id());
                String jsonText = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                int rarity = JsonParser.parseString(jsonText).getAsJsonObject()
                    .getAsJsonArray("placement").get(0).getAsJsonObject().get("chance").getAsInt();
                assertTrue(rarity > prevPlacedRarity, "Expected rarer placed_feature for " + t);
                prevPlacedRarity = rarity;
            }

            // Verify 6-face multipart blockstate & 4 varied 3D face models + trimmed + item model
            try (var bsIn = ModTemplateTest.class.getResourceAsStream(
                "/assets/mod_template/blockstates/" + t.blockId() + ".json"
            )) {
                assertNotNull(bsIn, "Missing blockstate for " + t.blockId());
                String bsText = new String(bsIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                JsonObject bs = JsonParser.parseString(bsText).getAsJsonObject();
                assertEquals(6, bs.getAsJsonArray("multipart").size(), "Expected 6 face multipart entries for " + t.id());
                assertEquals(4, bs.getAsJsonArray("multipart").get(0).getAsJsonObject().getAsJsonArray("apply").size(),
                    "Expected 4 varied 3D moss face models for " + t.id());
            }
            for (int v = 0; v < 4; v++) {
                try (var mIn = ModTemplateTest.class.getResourceAsStream(
                    "/assets/mod_template/models/block/parts/" + t.id() + "_face_" + v + ".json"
                )) {
                    assertNotNull(mIn, "Missing moss face variant " + t.id() + "_face_" + v);
                    String modelText = new String(mIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                    JsonObject modelObj = JsonParser.parseString(modelText).getAsJsonObject();
                    var elements = modelObj.getAsJsonArray("elements");
                    assertTrue(elements.size() >= 3, "Expected carpet + 3D organic moss tufts in " + t.id() + "_face_" + v);
                    // Verify strict zero-Z-fight seam-apron invariant: every 3D tuft stays inside [2.5..13.5]!
                    for (int eIdx = 0; eIdx < elements.size(); eIdx++) {
                        var el = elements.get(eIdx).getAsJsonObject();
                        var from = el.getAsJsonArray("from");
                        var to = el.getAsJsonArray("to");
                        double x0 = from.get(0).getAsDouble(), y1 = to.get(1).getAsDouble(), z0 = from.get(2).getAsDouble();
                        double x1 = to.get(0).getAsDouble(), z1 = to.get(2).getAsDouble();
                        if (y1 > 0.06) {
                            assertTrue(x0 >= 2.5 && x1 <= 13.5 && z0 >= 2.5 && z1 <= 13.5,
                                "3D moss tuft entered BER seam apron in " + t.id() + "_face_" + v + " elem " + eIdx);
                            double margin = Math.min(Math.min(x0, 16.0 - x1), Math.min(z0, 16.0 - z1));
                            assertTrue(margin >= y1 + 0.05,
                                "90-degree inside-corner clearance violated in " + t.id() + "_face_" + v + " elem " + eIdx);
                        }
                    }
                }
            }
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/parts/" + t.id() + "_trimmed.json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/" + t.id() + "_item.json"));
        }

        // Test multi-face 3D folded floor + 90° inside wall + 90° outer ledge moss cluster!
        BlockPos base = new BlockPos(0, 64, 0);
        List<SurfaceNode> folded = List.of(
            new SurfaceNode(base, Direction.UP),
            new SurfaceNode(base.east(1), Direction.UP),
            new SurfaceNode(base, Direction.SOUTH),
            new SurfaceNode(base.above(1), Direction.SOUTH),
            new SurfaceNode(base.above(2).north(1), Direction.UP)
        );
        SurfaceNode ctrl = folded.stream().min(SurfaceNode::compareTo).orElseThrow();

        // 1. Sylvan Moss: direct node hit -> PERFECT, far hit -> MISS
        MossCluster sylvan = new MossCluster(ctrl, RpgMossTier.SYLVAN, false, folded);
        Vec3 sylvanTarget = MossMinigameLogic.activeTargetWorld(sylvan, 0, sylvan.clusterSeed());
        assertEquals(MossMinigameLogic.CutOutcome.PERFECT,
            MossMinigameLogic.evaluateCut(sylvan, 0, sylvan.clusterSeed(), 0f, false, sylvanTarget));
        assertEquals(MossMinigameLogic.CutOutcome.MISS,
            MossMinigameLogic.evaluateCut(sylvan, 0, sylvan.clusterSeed(), 0f, false, sylvanTarget.add(2.0, 0.0, 0.0)));

        // 2. Mist Moss: breathing ring open peak -> PERFECT, closed trough -> MISS
        MossCluster mist = new MossCluster(ctrl, RpgMossTier.MIST, false, folded);
        Vec3 mistTarget = MossMinigameLogic.activeTargetWorld(mist, 0, mist.clusterSeed());
        float openTick = (float) (Math.PI / (2.0 * 0.088));
        float closedTick = (float) (3.0 * Math.PI / (2.0 * 0.088));
        assertEquals(MossMinigameLogic.CutOutcome.PERFECT,
            MossMinigameLogic.evaluateCut(mist, 0, mist.clusterSeed(), openTick, false, mistTarget));
        assertEquals(MossMinigameLogic.CutOutcome.MISS,
            MossMinigameLogic.evaluateCut(mist, 0, mist.clusterSeed(), closedTick, false, mistTarget));

        // 3. Amber Moss: active node -> PERFECT, crimson blight trap -> THORN_OR_BLIGHT
        MossCluster amber = new MossCluster(ctrl, RpgMossTier.AMBER, false, folded);
        Vec3 amberTarget = MossMinigameLogic.activeTargetWorld(amber, 0, amber.clusterSeed());
        List<Vec3> traps = MossMinigameLogic.blightTrapWorlds(amber, 0, amber.clusterSeed(), 0f);
        assertEquals(1, traps.size());
        assertEquals(MossMinigameLogic.CutOutcome.PERFECT,
            MossMinigameLogic.evaluateCut(amber, 0, amber.clusterSeed(), 0f, false, amberTarget));
        assertEquals(MossMinigameLogic.CutOutcome.THORN_OR_BLIGHT,
            MossMinigameLogic.evaluateCut(amber, 0, amber.clusterSeed(), 0f, false, traps.getFirst()));

        // 4. Starlight Moss: aligned orbit crossing -> PERFECT, opposite phase -> MISS
        MossCluster starlight = new MossCluster(ctrl, RpgMossTier.STARLIGHT, false, folded);
        Vec3 starTarget = MossMinigameLogic.activeTargetWorld(starlight, 0, starlight.clusterSeed());
        assertEquals(MossMinigameLogic.CutOutcome.PERFECT,
            MossMinigameLogic.evaluateCut(starlight, 0, starlight.clusterSeed(), 0f, false, starTarget));
        float misalignedTick = (float) (Math.PI / 0.078);
        assertEquals(MossMinigameLogic.CutOutcome.MISS,
            MossMinigameLogic.evaluateCut(starlight, 0, starlight.clusterSeed(), misalignedTick, false, starTarget));

        // 5. Drop scaling: exceptional Pristine roll guarantees essence & larger clusters drop more clumps (capped at 6!)
        MossMinigameLogic.MossDropResult smallPristine = MossMinigameLogic.computeDrops(RpgMossTier.STARLIGHT, 1, 4, 4, 0, false, 0.99f, 40L, 0.005);
        MossMinigameLogic.MossDropResult largePristine = MossMinigameLogic.computeDrops(RpgMossTier.STARLIGHT, 12, 7, 7, 0, false, 0.99f, 60L, 0.005);
        MossMinigameLogic.MossDropResult crushed = MossMinigameLogic.computeDrops(RpgMossTier.STARLIGHT, 12, 7, 0, 5, false, 0.0f, 60L, 0.0);
        assertEquals(HerbQuality.PRISTINE, smallPristine.quality());
        assertEquals(1, smallPristine.essenceCount());
        assertEquals(HerbQuality.PRISTINE, largePristine.quality());
        assertEquals(MossMinigameLogic.MAX_CLUSTER_CLUMP_DROPS, largePristine.clumpCount());
        assertTrue(largePristine.clumpCount() > smallPristine.clumpCount());
        assertEquals(HerbQuality.CRUSHED, crushed.quality());
        assertEquals(0, crushed.essenceCount());
    }

    @Test
    void fourBambooTiersHaveUniqueVerticalMechanicsRaritySpawnsSectionModelsAndAccurateMinigame() throws Exception {
        RpgBambooTier[] tiers = RpgBambooTier.values();
        assertEquals(4, tiers.length);

        Set<String> ids = new HashSet<>();
        Set<RpgBambooTier.BambooMechanic> mechs = new HashSet<>();
        float prevChance = Float.MAX_VALUE;
        int prevPlacedRarity = 0;
        int prevCooldown = 0;

        for (int i = 0; i < tiers.length; i++) {
            RpgBambooTier t = tiers[i];
            assertEquals(i + 1, t.tierLevel());
            assertSame(t, RpgBambooTier.byId(t.id()));
            assertTrue(ids.add(t.blockId()));
            assertTrue(ids.add(t.regeneratingBlockId()));
            assertTrue(ids.add(t.stalkItemId()));
            if (t.hasEssenceItem()) {
                assertTrue(ids.add(t.essenceItemId()));
            }
            assertTrue(mechs.add(t.mechanic()), "Duplicate bamboo mechanic on " + t);
            assertTrue(t.defaultSpawnChance() < prevChance, "Higher rarity bamboo must spawn less often: " + t);
            prevChance = t.defaultSpawnChance();
            assertTrue(t.regenCooldownTicks() > prevCooldown, "Higher tier bamboo cooldown should increase: " + t);
            prevCooldown = t.regenCooldownTicks();

            try (var in = ModTemplateTest.class.getResourceAsStream(
                "/data/mod_template/worldgen/placed_feature/" + t.id() + ".json"
            )) {
                assertNotNull(in, "Missing bamboo placed_feature JSON for " + t.id());
                String text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                int rarity = JsonParser.parseString(text).getAsJsonObject()
                    .getAsJsonArray("placement").get(0).getAsJsonObject().get("chance").getAsInt();
                assertTrue(rarity > prevPlacedRarity, "Expected rarer placed_feature for " + t);
                prevPlacedRarity = rarity;
            }

            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/" + t.blockId() + ".json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/" + t.regeneratingBlockId() + ".json"));
            // Verify off-center twin-stalk Mist Bamboo never rotates Y across vertical sections (0% stalk misalignment!)
            if (t == RpgBambooTier.MIST) {
                try (var bsIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/" + t.blockId() + ".json")) {
                    String bsText = new String(bsIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                    assertFalse(bsText.contains("\"y\":"), "Off-center twin-stalk mist_bamboo must not rotate Y across sections!");
                }
            }
            for (String sec : new String[] { "single", "base", "stem", "crown", "depleted" }) {
                assertNotNull(
                    ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/" + t.id() + "_" + sec + ".json"),
                    "Missing bamboo section model " + t.id() + "_" + sec
                );
            }
        }

        BlockPos base = new BlockPos(0, 64, 0);

        // 1. Jade Reed (ASCENDING_JOINTS): joint height rises monotonically up the 4-block stalk!
        BambooStalk jade = new BambooStalk(base, 4, RpgBambooTier.JADE, false);
        double prevY = Double.NEGATIVE_INFINITY;
        for (int c = 0; c < jade.totalCutsRequired(); c++) {
            double jy = BambooMinigameLogic.activeJointWorldY(jade, c);
            assertTrue(jy > prevY, "Ascending joints must climb smoothly upward");
            prevY = jy;
        }
        Vec3 jadeTarget = BambooMinigameLogic.activeJointCenter(jade, 0);
        assertEquals(BambooMinigameLogic.CutOutcome.PERFECT,
            BambooMinigameLogic.evaluateCut(jade, 0, 0f, false, jadeTarget));
        assertEquals(BambooMinigameLogic.CutOutcome.MISS,
            BambooMinigameLogic.evaluateCut(jade, 0, 0f, false, jadeTarget.add(0.0, 2.5, 0.0)));

        // 2. Mist Bamboo (SLIDING_SAP_RING): aligned gliding sap ring -> PERFECT, far away -> MISS
        BambooStalk mist = new BambooStalk(base, 4, RpgBambooTier.MIST, false);
        Vec3 mistTarget = BambooMinigameLogic.activeJointCenter(mist, 1);
        float alignedTick = 0.0f;
        float bestAlign = -1.0f;
        float worstTick = 0.0f;
        float worstAlign = 2.0f;
        for (int t = 0; t < 200; t++) {
            float al = BambooMinigameLogic.slidingRingAlignment(mist, t, 1);
            if (al > bestAlign) { bestAlign = al; alignedTick = t; }
            if (al < worstAlign) { worstAlign = al; worstTick = t; }
        }
        assertTrue(bestAlign >= 0.85f);
        assertEquals(BambooMinigameLogic.CutOutcome.PERFECT,
            BambooMinigameLogic.evaluateCut(mist, 1, alignedTick, false, mistTarget));
        assertEquals(BambooMinigameLogic.CutOutcome.MISS,
            BambooMinigameLogic.evaluateCut(mist, 1, worstTick, false, mistTarget));

        // 3. Amber Cane (KNOT_DODGE): clean opposite side of ring -> PERFECT, crimson thorn-knot -> THORN_KNOT
        BambooStalk amber = new BambooStalk(base, 4, RpgBambooTier.AMBER, false);
        Vec3 amberCenter = BambooMinigameLogic.activeJointCenter(amber, 0);
        List<Vec3> knots = BambooMinigameLogic.thornKnotWorlds(amber, 0, 0f);
        assertEquals(1, knots.size());
        Vec3 knot = knots.getFirst();
        Vec3 safeSide = amberCenter.add(amberCenter.subtract(knot));
        assertEquals(BambooMinigameLogic.CutOutcome.THORN_KNOT,
            BambooMinigameLogic.evaluateCut(amber, 0, 0f, false, knot));
        assertEquals(BambooMinigameLogic.CutOutcome.PERFECT,
            BambooMinigameLogic.evaluateCut(amber, 0, 0f, false, safeSide));

        // 4. Moon Bamboo (SPIRAL_SPIRIT): aligned helix crossing -> PERFECT, opposite phase -> MISS
        BambooStalk moon = new BambooStalk(base, 4, RpgBambooTier.MOON, false);
        Vec3 moonTarget = BambooMinigameLogic.activeJointCenter(moon, 0);
        assertEquals(BambooMinigameLogic.CutOutcome.PERFECT,
            BambooMinigameLogic.evaluateCut(moon, 0, 0f, false, moonTarget));
        float farTick = (float) (Math.PI / 0.078);
        assertEquals(BambooMinigameLogic.CutOutcome.MISS,
            BambooMinigameLogic.evaluateCut(moon, 0, farTick, false, moonTarget));

        // 5. Drop scaling: taller stalks yield more stalks (capped at 6) & exceptional Pristine guarantees rare essence
        BambooMinigameLogic.BambooDropResult shortPristine = BambooMinigameLogic.computeDrops(RpgBambooTier.MOON, 1, 4, 4, 0, false, 0.99f, 0.005);
        BambooMinigameLogic.BambooDropResult tallPristine = BambooMinigameLogic.computeDrops(RpgBambooTier.MOON, 5, 7, 7, 0, false, 0.99f, 0.005);
        BambooMinigameLogic.BambooDropResult crushed = BambooMinigameLogic.computeDrops(RpgBambooTier.MOON, 5, 7, 0, 5, false, 0.0f, 0.0);
        assertEquals(HerbQuality.PRISTINE, shortPristine.quality());
        assertEquals(1, shortPristine.essenceCount());
        assertEquals(BambooMinigameLogic.MAX_STALK_DROPS, tallPristine.stalkCount());
        assertTrue(tallPristine.stalkCount() > shortPristine.stalkCount());
        assertEquals(HerbQuality.CRUSHED, crushed.quality());
        assertEquals(0, crushed.essenceCount());
    }

    @Test
    void fourDrippingResinTiersHaveUniqueMechanicsRaritySpawnsModelsAndPhysics() throws Exception {
        RpgResinTier[] tiers = RpgResinTier.values();
        assertEquals(4, tiers.length);

        Set<String> ids = new HashSet<>();
        Set<RpgResinTier.ResinMechanic> mechs = new HashSet<>();
        float prevChance = Float.MAX_VALUE;
        int prevPlacedRarity = 0;
        int prevCooldown = 0;

        for (int i = 0; i < tiers.length; i++) {
            RpgResinTier t = tiers[i];
            assertEquals(i + 1, t.tierLevel());
            assertSame(t, RpgResinTier.byId(t.id()));
            assertTrue(ids.add(t.blockId()));
            assertTrue(ids.add(t.regeneratingBlockId()));
            assertTrue(ids.add(t.dropItemId()));
            if (t.hasEssenceItem()) {
                assertTrue(ids.add(t.essenceItemId()));
            }
            assertTrue(mechs.add(t.mechanic()), "Duplicate resin mechanic on " + t);
            assertTrue(t.defaultSpawnChance() < prevChance, "Higher rarity resin must spawn less often: " + t);
            prevChance = t.defaultSpawnChance();
            assertTrue(t.regenCooldownTicks() > prevCooldown, "Higher tier resin cooldown should increase: " + t);
            prevCooldown = t.regenCooldownTicks();

            try (var in = ModTemplateTest.class.getResourceAsStream(
                "/data/mod_template/worldgen/placed_feature/" + t.id() + ".json"
            )) {
                assertNotNull(in, "Missing resin placed_feature JSON for " + t.id());
                String text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                int rarity = JsonParser.parseString(text).getAsJsonObject()
                    .getAsJsonArray("placement").get(0).getAsJsonObject().get("chance").getAsInt();
                assertTrue(rarity > prevPlacedRarity, "Expected rarer placed_feature for " + t);
                prevPlacedRarity = rarity;
            }

            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/" + t.blockId() + ".json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/" + t.regeneratingBlockId() + ".json"));
            for (String suffix : new String[] { "_v0", "_v1", "_depleted", "_item" }) {
                assertNotNull(
                    ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/" + t.id() + suffix + ".json"),
                    "Missing resin model " + t.id() + suffix
                );
            }
            for (String tex : new String[] { "_glob.png", "_crust.png", "_seep.png", "_depleted.png" }) {
                assertNotNull(
                    ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/block/" + t.id() + tex),
                    "Missing oak resin texture " + t.id() + tex
                );
            }
            assertNotNull(
                ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/item/" + t.dropItemId() + ".png"),
                "Missing oak resin drop icon " + t.dropItemId()
            );
            if (t.hasEssenceItem()) {
                assertNotNull(
                    ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/item/" + t.essenceItemId() + ".png"),
                    "Missing oak resin essence icon " + t.essenceItemId()
                );
            }
        }

        BlockPos pos = new BlockPos(0, 66, 0);
        Direction facing = Direction.SOUTH;
        double dropHeight = 2.0; // Dripping 2 blocks down an oak trunk into a flat organic ground puddle!

        // Droplet falls monotonically down from bark lip to ground puddle across falling phase [0.35 .. 0.95]
        Vec3 topDrop = ResinMinigameLogic.dropletWorldPos(pos, facing, dropHeight, 0.35f);
        Vec3 midDrop = ResinMinigameLogic.dropletWorldPos(pos, facing, dropHeight, 0.65f);
        Vec3 botDrop = ResinMinigameLogic.dropletWorldPos(pos, facing, dropHeight, 0.95f);
        assertTrue(topDrop.y > midDrop.y && midDrop.y > botDrop.y, "Resin droplet must fall downward along oak trunk");

        Vec3 pocket = ResinMinigameLogic.pocketCenterWorld(pos, facing);

        // 1. Raw Oak Sap (SWELL_CATCH): full ripe swell -> PERFECT, unripe trough -> MISS
        float rawRipeTick = (float) (Math.PI / (2.0 * 0.072));
        float rawLowTick = (float) (3.0 * Math.PI / (2.0 * 0.072));
        assertEquals(ResinMinigameLogic.CutOutcome.PERFECT,
            ResinMinigameLogic.evaluateCut(RpgResinTier.RAW_SAP, pos, facing, dropHeight, 0, rawRipeTick, false, pocket));
        assertEquals(ResinMinigameLogic.CutOutcome.MISS,
            ResinMinigameLogic.evaluateCut(RpgResinTier.RAW_SAP, pos, facing, dropHeight, 0, rawLowTick, false, pocket));

        // 2. Amber Oak Resin (DRIP_INTERCEPT): aligned falling drop crossing catch ring -> PERFECT, far away -> MISS
        float amberAligned = 0.0f, amberBest = -1.0f, amberWorst = 0.0f, amberMin = 2.0f;
        for (int t = 0; t < 120; t++) {
            float al = ResinMinigameLogic.birchInterceptAlignment(pos, facing, dropHeight, t, 0);
            if (al > amberBest) { amberBest = al; amberAligned = t; }
            if (al < amberMin) { amberMin = al; amberWorst = t; }
        }
        assertTrue(amberBest >= 0.85f);
        assertEquals(ResinMinigameLogic.CutOutcome.PERFECT,
            ResinMinigameLogic.evaluateCut(RpgResinTier.AMBER, pos, facing, dropHeight, 0, amberAligned, false, pocket));
        assertEquals(ResinMinigameLogic.CutOutcome.MISS,
            ResinMinigameLogic.evaluateCut(RpgResinTier.AMBER, pos, facing, dropHeight, 0, amberWorst, false, pocket));

        // 3. Blood Oak Resin (PUDDLE_RIPPLE): peak splash pulse -> PERFECT, hitting dark bark splinter -> CRUST_TRAP
        float bloodPeak = (float) (Math.PI / (2.0 * 0.082));
        Vec3 crustTrap = ResinMinigameLogic.crimsonCrustTrapWorld(pos, facing, bloodPeak, 0);
        assertEquals(ResinMinigameLogic.CutOutcome.PERFECT,
            ResinMinigameLogic.evaluateCut(RpgResinTier.BLOOD, pos, facing, dropHeight, 0, bloodPeak, false, pocket));
        assertEquals(ResinMinigameLogic.CutOutcome.CRUST_TRAP,
            ResinMinigameLogic.evaluateCut(RpgResinTier.BLOOD, pos, facing, dropHeight, 0, bloodPeak, false, crustTrap));

        // 4. Ancient Oak Amber (DUAL_STREAM_HARMONY): aligned convergence at t=0 -> PERFECT, opposite phase -> MISS
        assertEquals(ResinMinigameLogic.CutOutcome.PERFECT,
            ResinMinigameLogic.evaluateCut(RpgResinTier.ANCIENT, pos, facing, dropHeight, 0, 0f, false, pocket));
        float ancientMissTick = (float) (Math.PI / 0.080);
        assertEquals(ResinMinigameLogic.CutOutcome.MISS,
            ResinMinigameLogic.evaluateCut(RpgResinTier.ANCIENT, pos, facing, dropHeight, 0, ancientMissTick, false, pocket));

        // 5. Drop scaling: tall drip-stream bonus + exceptional Pristine guarantees rare essence
        ResinMinigameLogic.ResinDropResult shortRes = ResinMinigameLogic.computeDrops(RpgResinTier.ANCIENT, 0.0, 4, 4, 0, false, 0.99f, 0.005);
        ResinMinigameLogic.ResinDropResult tallRes = ResinMinigameLogic.computeDrops(RpgResinTier.ANCIENT, 2.5, 4, 4, 0, false, 0.99f, 0.005);
        ResinMinigameLogic.ResinDropResult crushed = ResinMinigameLogic.computeDrops(RpgResinTier.ANCIENT, 2.5, 4, 0, 5, false, 0.0f, 0.0);
        assertEquals(HerbQuality.PRISTINE, shortRes.quality());
        assertEquals(1, shortRes.essenceCount());
        assertTrue(tallRes.dropCount() > shortRes.dropCount());
        assertTrue(tallRes.dropCount() <= ResinMinigameLogic.MAX_RESIN_DROPS);
        assertEquals(HerbQuality.CRUSHED, crushed.quality());
        assertEquals(0, crushed.essenceCount());
    }

    @Test
    void allInventoryItemSpritesAreCrispSixteenBySixteenWithModels() throws Exception {
        List<String> itemIds = new ArrayList<>();
        for (RpgOreTier t : RpgOreTier.values()) {
            itemIds.add(t.rawItemId());
            itemIds.add(t.coreItemId());
        }
        for (RpgHerbTier t : RpgHerbTier.values()) {
            itemIds.add(t.herbItemId());
            itemIds.add(t.essenceItemId());
        }
        for (RpgMossTier t : RpgMossTier.values()) {
            itemIds.add(t.clumpItemId());
            if (t.hasEssenceItem()) {
                itemIds.add(t.essenceItemId());
            }
        }
        for (RpgBambooTier t : RpgBambooTier.values()) {
            itemIds.add(t.stalkItemId());
            if (t.hasEssenceItem()) {
                itemIds.add(t.essenceItemId());
            }
        }
        for (RpgResinTier t : RpgResinTier.values()) {
            itemIds.add(t.dropItemId());
            if (t.hasEssenceItem()) {
                itemIds.add(t.essenceItemId());
            }
        }
        for (RpgReedTier t : RpgReedTier.values()) {
            itemIds.add(t.dropItemId());
            if (t.hasEssenceItem()) {
                itemIds.add(t.essenceItemId());
            }
        }
        for (RpgLilyTier t : RpgLilyTier.values()) {
            itemIds.add(t.dropItemId());
            if (t.hasEssenceItem()) {
                itemIds.add(t.essenceItemId());
            }
        }

        assertEquals(38, itemIds.size(), "Expected all 38 inventory item textures across 7 resource families");
        for (String id : itemIds) {
            try (var modelIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/" + id + ".json")) {
                assertNotNull(modelIn, "Missing item model JSON for " + id);
            }
            try (var texIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/item/" + id + ".png")) {
                assertNotNull(texIn, "Missing item texture PNG for " + id);
                java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(texIn);
                assertNotNull(img, "Unreadable PNG for " + id);
                assertEquals(16, img.getWidth(), "Item texture must be 16px wide: " + id);
                assertEquals(16, img.getHeight(), "Item texture must be 16px tall: " + id);
                int opaque = 0;
                for (int y = 0; y < 16; y++) {
                    for (int x = 0; x < 16; x++) {
                        if (((img.getRGB(x, y) >>> 24) & 0xFF) > 0) {
                            opaque++;
                        }
                    }
                }
                assertTrue(opaque >= 45 && opaque <= 215, "Item sprite fill ratio out of clean Minecraft bounds for " + id + ": " + opaque);
            }
        }
    }

    @Test
    void fourCattailReedTiersHaveUniqueMechanicsRaritySpawnsAlignedModelsAndPhysics() throws Exception {
        RpgReedTier[] tiers = RpgReedTier.values();
        assertEquals(4, tiers.length);

        Set<String> ids = new HashSet<>();
        Set<RpgReedTier.ReedMechanic> mechs = new HashSet<>();
        float prevChance = Float.MAX_VALUE;
        int prevPlacedRarity = 0;
        int prevCooldown = 0;

        for (int i = 0; i < tiers.length; i++) {
            RpgReedTier t = tiers[i];
            assertEquals(i + 1, t.tierLevel());
            assertSame(t, RpgReedTier.byId(t.id()));
            assertTrue(ids.add(t.blockId()));
            assertTrue(ids.add(t.regeneratingBlockId()));
            assertTrue(ids.add(t.dropItemId()));
            if (t.hasEssenceItem()) {
                assertTrue(ids.add(t.essenceItemId()));
            }
            assertTrue(mechs.add(t.mechanic()), "Duplicate reed mechanic on " + t);
            assertTrue(t.defaultSpawnChance() < prevChance, "Higher rarity cattail must spawn less often: " + t);
            prevChance = t.defaultSpawnChance();
            assertTrue(t.regenCooldownTicks() > prevCooldown, "Higher tier cattail cooldown should increase: " + t);
            prevCooldown = t.regenCooldownTicks();

            try (var in = ModTemplateTest.class.getResourceAsStream(
                "/data/mod_template/worldgen/placed_feature/" + t.id() + ".json"
            )) {
                assertNotNull(in, "Missing cattail placed_feature JSON for " + t.id());
                String text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                int rarity = JsonParser.parseString(text).getAsJsonObject()
                    .getAsJsonArray("placement").get(0).getAsJsonObject().get("chance").getAsInt();
                assertTrue(rarity > prevPlacedRarity, "Expected rarer placed_feature for " + t);
                prevPlacedRarity = rarity;
            }

            // Blockstates MUST NOT contain random y rotations so LOWER & UPPER stalks stay 100% aligned!
            for (String bid : new String[] { t.blockId(), t.regeneratingBlockId() }) {
                try (var bsIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/" + bid + ".json")) {
                    assertNotNull(bsIn, "Missing cattail blockstate " + bid);
                    String bsText = new String(bsIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                    assertFalse(bsText.contains("\"y\""), "Cattail blockstate must lock y=0 for seamless half alignment: " + bid);
                }
            }

            for (String suffix : new String[] { "_lower_v0", "_lower_v1", "_upper_v0", "_upper_v1", "_lower_depleted", "_upper_depleted", "_item" }) {
                assertNotNull(
                    ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/" + t.id() + suffix + ".json"),
                    "Missing cattail model " + t.id() + suffix
                );
            }
            for (String tex : new String[] { "_stalk.png", "_leaf.png", "_head.png", "_accent.png" }) {
                assertNotNull(
                    ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/block/" + t.id() + tex),
                    "Missing cattail block texture " + t.id() + tex
                );
            }
        }

        BlockPos basePos = new BlockPos(12, 63, -8);

        // 1. River Cattail (TUFT_BRUSH): ripe swell on target -> PERFECT, far away -> MISS
        float ripeTick = (float) (Math.PI / (2.0 * 0.058));
        Vec3 cattailNode = ReedMinigameLogic.nodeWorldPos(RpgReedTier.RIVER_CATTAIL, basePos, 0, 0, ripeTick);
        assertEquals(ReedMinigameLogic.CutOutcome.PERFECT,
            ReedMinigameLogic.evaluateCut(RpgReedTier.RIVER_CATTAIL, basePos, 0, 0, ripeTick, false, cattailNode));
        assertEquals(ReedMinigameLogic.CutOutcome.MISS,
            ReedMinigameLogic.evaluateCut(RpgReedTier.RIVER_CATTAIL, basePos, 0, 0, ripeTick, false, cattailNode.add(1.0, 0.0, 0.0)));

        // 2. Golden Sedge (BREEZE_SWAY): breeze crest peak -> PERFECT, calm trough -> MISS
        float breezePeak = (float) (Math.PI / (2.0 * 0.072));
        float breezeLow = (float) (3.0 * Math.PI / (2.0 * 0.072));
        Vec3 sedgeNodePeak = ReedMinigameLogic.nodeWorldPos(RpgReedTier.GOLDEN_SEDGE, basePos, 0, 0, breezePeak);
        Vec3 sedgeNodeLow = ReedMinigameLogic.nodeWorldPos(RpgReedTier.GOLDEN_SEDGE, basePos, 0, 0, breezeLow);
        assertEquals(ReedMinigameLogic.CutOutcome.PERFECT,
            ReedMinigameLogic.evaluateCut(RpgReedTier.GOLDEN_SEDGE, basePos, 0, 0, breezePeak, false, sedgeNodePeak));
        assertEquals(ReedMinigameLogic.CutOutcome.MISS,
            ReedMinigameLogic.evaluateCut(RpgReedTier.GOLDEN_SEDGE, basePos, 0, 0, breezeLow, false, sedgeNodeLow));

        // 3. Russet Bulrush (BRAMBLE_TRIM): hitting bulrush -> PERFECT, hitting orbiting saw-sedge -> THORN_TRAP
        Vec3 bulrushNode = ReedMinigameLogic.nodeWorldPos(RpgReedTier.RUSSET_BULRUSH, basePos, 0, 0, 20.0f);
        Vec3 thornPos = ReedMinigameLogic.bulrushThornTrapWorld(basePos, 0, 0, 20.0f);
        assertEquals(ReedMinigameLogic.CutOutcome.PERFECT,
            ReedMinigameLogic.evaluateCut(RpgReedTier.RUSSET_BULRUSH, basePos, 0, 0, 20.0f, false, bulrushNode));
        assertEquals(ReedMinigameLogic.CutOutcome.THORN_TRAP,
            ReedMinigameLogic.evaluateCut(RpgReedTier.RUSSET_BULRUSH, basePos, 0, 0, 20.0f, false, thornPos));

        // 4. Lantern Reed (FIREFLY_CONVERGENCE): firefly settled onto husk at t=0 -> PERFECT, farthest swing -> MISS
        Vec3 husk = ReedMinigameLogic.nodeWorldPos(RpgReedTier.LANTERN_REED, basePos, 0, 0, 0.0f);
        float flyFarTick = (float) (Math.PI / (2.0 * 0.074));
        assertEquals(ReedMinigameLogic.CutOutcome.PERFECT,
            ReedMinigameLogic.evaluateCut(RpgReedTier.LANTERN_REED, basePos, 0, 0, 0.0f, false, husk));
        assertEquals(ReedMinigameLogic.CutOutcome.MISS,
            ReedMinigameLogic.evaluateCut(RpgReedTier.LANTERN_REED, basePos, 0, 0, flyFarTick, false, husk));

        // 5. Waterlogged shoreline bonus & exceptional Pristine essence guarantee
        ReedMinigameLogic.ReedDropResult dryRes = ReedMinigameLogic.computeDrops(RpgReedTier.LANTERN_REED, false, 5, 5, 0, false, 0.99f, 0.005);
        ReedMinigameLogic.ReedDropResult waterRes = ReedMinigameLogic.computeDrops(RpgReedTier.LANTERN_REED, true, 5, 5, 0, false, 0.99f, 0.005);
        ReedMinigameLogic.ReedDropResult crushed = ReedMinigameLogic.computeDrops(RpgReedTier.LANTERN_REED, true, 5, 0, 5, false, 0.0f, 0.0);
        assertEquals(HerbQuality.PRISTINE, dryRes.quality());
        assertEquals(1, dryRes.essenceCount());
        assertTrue(waterRes.dropCount() > dryRes.dropCount(), "Waterlogged shoreline cattails should grant +1 fertile drop");
        assertTrue(waterRes.dropCount() <= ReedMinigameLogic.MAX_REED_DROPS);
        assertEquals(HerbQuality.CRUSHED, crushed.quality());
        assertEquals(0, crushed.essenceCount());
    }

    @Test
    void fourWaterLilyTiersHaveUniqueMechanicsRaritySpawnsModelsRotationsAndPhysics() throws Exception {
        RpgLilyTier[] tiers = RpgLilyTier.values();
        assertEquals(4, tiers.length);

        Set<String> ids = new HashSet<>();
        Set<RpgLilyTier.LilyMechanic> mechs = new HashSet<>();
        float prevChance = Float.MAX_VALUE;
        int prevPlacedRarity = 0;
        int prevCooldown = 0;

        for (int i = 0; i < tiers.length; i++) {
            RpgLilyTier t = tiers[i];
            assertEquals(i + 1, t.tierLevel());
            assertSame(t, RpgLilyTier.byId(t.id()));
            assertTrue(ids.add(t.blockId()));
            assertTrue(ids.add(t.regeneratingBlockId()));
            assertTrue(ids.add(t.dropItemId()));
            if (t.hasEssenceItem()) {
                assertTrue(ids.add(t.essenceItemId()));
            }
            assertTrue(mechs.add(t.mechanic()), "Duplicate water lily mechanic on " + t);
            assertTrue(t.defaultSpawnChance() < prevChance, "Higher rarity water lily must spawn less often: " + t);
            prevChance = t.defaultSpawnChance();
            assertTrue(t.regenCooldownTicks() > prevCooldown, "Higher tier water lily cooldown should increase: " + t);
            prevCooldown = t.regenCooldownTicks();

            try (var in = ModTemplateTest.class.getResourceAsStream(
                "/data/mod_template/worldgen/placed_feature/" + t.id() + ".json"
            )) {
                assertNotNull(in, "Missing water lily placed_feature JSON for " + t.id());
                String text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                int rarity = JsonParser.parseString(text).getAsJsonObject()
                    .getAsJsonArray("placement").get(0).getAsJsonObject().get("chance").getAsInt();
                assertTrue(rarity > prevPlacedRarity, "Expected rarer placed_feature for " + t);
                prevPlacedRarity = rarity;
            }

            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/" + t.blockId() + ".json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/" + t.regeneratingBlockId() + ".json"));
            for (String suffix : new String[] { "_v0", "_v1", "_depleted", "_item" }) {
                try (var modelIn = ModTemplateTest.class.getResourceAsStream(
                    "/assets/mod_template/models/block/" + t.id() + suffix + ".json"
                )) {
                    assertNotNull(modelIn, "Missing water lily model " + t.id() + suffix);
                    JsonObject obj = JsonParser.parseString(
                        new String(modelIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)
                    ).getAsJsonObject();
                    assertFalse(obj.get("ambientocclusion").getAsBoolean(), "Water lily model must disable AO like vanilla lily_pad: " + t.id() + suffix);
                    for (var el : obj.getAsJsonArray("elements")) {
                        JsonObject elObj = el.getAsJsonObject();
                        var from = elObj.getAsJsonArray("from");
                        var to = elObj.getAsJsonArray("to");
                        double dx = to.get(0).getAsDouble() - from.get(0).getAsDouble();
                        double dy = to.get(1).getAsDouble() - from.get(1).getAsDouble();
                        double dz = to.get(2).getAsDouble() - from.get(2).getAsDouble();
                        JsonObject faces = elObj.getAsJsonObject("faces");
                        for (String key : faces.keySet()) {
                            JsonObject faceObj = faces.getAsJsonObject(key);
                            assertTrue(faceObj.has("uv"), "Every lily face must declare explicit UV: " + t.id() + suffix);
                            var uv = faceObj.getAsJsonArray("uv");
                            double uSpan = Math.abs(uv.get(2).getAsDouble() - uv.get(0).getAsDouble());
                            double vSpan = Math.abs(uv.get(3).getAsDouble() - uv.get(1).getAsDouble());
                            double maxDim = Math.max(Math.max(dx, dy), dz);
                            assertTrue(uSpan <= Math.max(maxDim * 1.7, 2.0) && vSpan <= Math.max(maxDim * 1.7, 2.0),
                                "Lily face must maintain 1:1 Minecraft texel density (no mixels): " + t.id() + suffix);
                        }
                    }
                }
            }
            for (String tex : new String[] { "_pad.png", "_petal.png", "_center.png", "_stem.png" }) {
                assertNotNull(
                    ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/block/" + t.id() + tex),
                    "Missing water lily texture " + t.id() + tex
                );
            }
        }

        BlockPos pos = new BlockPos(4, 63, -6);

        // Verify 90-degree clockwise facing rotation math matches Minecraft blockstate Y rotations
        Vec3 northPt = LilyMinigameLogic.rotatedLocalPoint(pos, Direction.NORTH, 12.0, 4.0, 8.0);
        Vec3 eastPt = LilyMinigameLogic.rotatedLocalPoint(pos, Direction.EAST, 12.0, 4.0, 8.0);
        Vec3 southPt = LilyMinigameLogic.rotatedLocalPoint(pos, Direction.SOUTH, 12.0, 4.0, 8.0);
        Vec3 westPt = LilyMinigameLogic.rotatedLocalPoint(pos, Direction.WEST, 12.0, 4.0, 8.0);
        assertEquals(pos.getX() + 0.75, northPt.x, 1e-6);
        assertEquals(pos.getZ() + 0.75, eastPt.z, 1e-6);
        assertEquals(pos.getX() + 0.25, southPt.x, 1e-6);
        assertEquals(pos.getZ() + 0.25, westPt.z, 1e-6);

        // 1. Meadow Water Lily (PETAL_BLOOM): ripe bloom -> PERFECT, far away -> MISS
        float meadowPeak = (float) (Math.PI / (2.0 * 0.056));
        Vec3 meadowFlower = LilyMinigameLogic.flowerCenterWorld(RpgLilyTier.MEADOW, pos, Direction.NORTH, 0, 0);
        assertEquals(LilyMinigameLogic.CutOutcome.PERFECT,
            LilyMinigameLogic.evaluateCut(RpgLilyTier.MEADOW, pos, Direction.NORTH, 0, 0, meadowPeak, false, meadowFlower));
        assertEquals(LilyMinigameLogic.CutOutcome.MISS,
            LilyMinigameLogic.evaluateCut(RpgLilyTier.MEADOW, pos, Direction.NORTH, 0, 0, meadowPeak, false, meadowFlower.add(1.0, 0.0, 0.0)));

        // 2. Pond Lotus (RIPPLE_SYNC): expanding ripple crossing target ring -> PERFECT, off-phase -> MISS
        Vec3 lotusFlower = LilyMinigameLogic.flowerCenterWorld(RpgLilyTier.LOTUS, pos, Direction.EAST, 0, 0);
        float lotusPeakTick = 0.64f * 52.0f;
        float lotusMissTick = 0.05f * 52.0f;
        assertEquals(LilyMinigameLogic.CutOutcome.PERFECT,
            LilyMinigameLogic.evaluateCut(RpgLilyTier.LOTUS, pos, Direction.EAST, 0, 0, lotusPeakTick, false, lotusFlower));
        assertEquals(LilyMinigameLogic.CutOutcome.MISS,
            LilyMinigameLogic.evaluateCut(RpgLilyTier.LOTUS, pos, Direction.EAST, 0, 0, lotusMissTick, false, lotusFlower));

        // 3. Golden Spatterdock (WATER_STRIDER_DODGE): hitting goblet -> PERFECT, hitting skittering pond-beetle -> BEETLE_TRAP
        Vec3 goblet = LilyMinigameLogic.flowerCenterWorld(RpgLilyTier.SPATTERDOCK, pos, Direction.SOUTH, 0, 0);
        Vec3 beetle = LilyMinigameLogic.spatterdockBeetleWorld(pos, Direction.SOUTH, 0, 0, 18.0f);
        assertEquals(LilyMinigameLogic.CutOutcome.PERFECT,
            LilyMinigameLogic.evaluateCut(RpgLilyTier.SPATTERDOCK, pos, Direction.SOUTH, 0, 0, 18.0f, false, goblet));
        assertEquals(LilyMinigameLogic.CutOutcome.BEETLE_TRAP,
            LilyMinigameLogic.evaluateCut(RpgLilyTier.SPATTERDOCK, pos, Direction.SOUTH, 0, 0, 18.0f, false, beetle));

        // 4. Moondew Water Lily (MOONDEW_DRIFT): moon-dew orb settled at t=0 -> PERFECT, farthest swing -> MISS
        Vec3 chalice = LilyMinigameLogic.flowerCenterWorld(RpgLilyTier.MOONDEW, pos, Direction.WEST, 0, 0);
        float farTick = (float) (Math.PI / (2.0 * 0.072));
        assertEquals(LilyMinigameLogic.CutOutcome.PERFECT,
            LilyMinigameLogic.evaluateCut(RpgLilyTier.MOONDEW, pos, Direction.WEST, 0, 0, 0.0f, false, chalice));
        assertEquals(LilyMinigameLogic.CutOutcome.MISS,
            LilyMinigameLogic.evaluateCut(RpgLilyTier.MOONDEW, pos, Direction.WEST, 0, 0, farTick, false, chalice));

        // 5. Pond-cluster drop bonus & exceptional Pristine essence guarantee
        LilyMinigameLogic.LilyDropResult solo = LilyMinigameLogic.computeDrops(RpgLilyTier.MOONDEW, 0, 5, 5, 0, false, 0.99f, 0.005);
        LilyMinigameLogic.LilyDropResult cluster = LilyMinigameLogic.computeDrops(RpgLilyTier.MOONDEW, 3, 5, 5, 0, false, 0.99f, 0.005);
        LilyMinigameLogic.LilyDropResult crushed = LilyMinigameLogic.computeDrops(RpgLilyTier.MOONDEW, 3, 5, 0, 5, false, 0.0f, 0.0);
        assertEquals(HerbQuality.PRISTINE, solo.quality());
        assertEquals(1, solo.essenceCount());
        assertTrue(cluster.dropCount() > solo.dropCount(), "Water lilies blooming in a pond cluster should grant +1 drop");
        assertTrue(cluster.dropCount() <= LilyMinigameLogic.MAX_LILY_DROPS);
        assertEquals(HerbQuality.CRUSHED, crushed.quality());
        assertEquals(0, crushed.essenceCount());
    }

    @Test
    void forgeAnvilModelHasValidOrientationBlockstateLootAndOneToOneTexels() throws Exception {
        try (var bsIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/forge_anvil.json")) {
            assertNotNull(bsIn, "Missing forge_anvil blockstate");
            JsonObject variants = JsonParser.parseString(new String(bsIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonObject("variants");
            for (String facing : new String[] { "north", "east", "south", "west" }) {
                for (String part : new String[] { "back", "front" }) {
                    String key = "facing=" + facing + ",part=" + part;
                    assertTrue(variants.has(key), "Missing 2-block anvil blockstate variant " + key);
                }
            }
        }

        assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/forge_anvil.json"));
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/forge_anvil_item.json"));
        try (var lootIn = ModTemplateTest.class.getResourceAsStream("/data/mod_template/loot_table/blocks/forge_anvil.json")) {
            assertNotNull(lootIn, "Missing forge_anvil loot table");
            String text = new String(lootIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(text.contains("mod_template:forge_anvil"));
            assertTrue(text.contains("\"part\": \"back\""));
        }

        for (String tex : new String[] { "top", "heel", "body", "base" }) {
            try (var texIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/block/forge_anvil_" + tex + ".png")) {
                assertNotNull(texIn, "Missing forge_anvil texture " + tex);
                java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(texIn);
                assertNotNull(img);
                assertEquals(16, img.getWidth());
                assertEquals(16, img.getHeight());
            }
        }

        for (String part : new String[] { "back", "front" }) {
            try (var modelIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/forge_anvil_" + part + ".json")) {
                assertNotNull(modelIn, "Missing forge_anvil block model " + part);
                JsonObject obj = JsonParser.parseString(new String(modelIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                var elements = obj.getAsJsonArray("elements");
                assertTrue(elements.size() >= 6, "Expected detailed multi-part medieval anvil half: " + part);
                for (int i = 0; i < elements.size(); i++) {
                    JsonObject elObj = elements.get(i).getAsJsonObject();
                    var from = elObj.getAsJsonArray("from");
                    var to = elObj.getAsJsonArray("to");
                    double dx = to.get(0).getAsDouble() - from.get(0).getAsDouble();
                    double dy = to.get(1).getAsDouble() - from.get(1).getAsDouble();
                    double dz = to.get(2).getAsDouble() - from.get(2).getAsDouble();
                    for (int k = 0; k < 3; k++) {
                        assertTrue(from.get(k).getAsDouble() >= 0.0 && to.get(k).getAsDouble() <= 16.0);
                    }
                    JsonObject faces = elObj.getAsJsonObject("faces");
                    for (String key : faces.keySet()) {
                        var uv = faces.getAsJsonObject(key).getAsJsonArray("uv");
                        double uSpan = Math.abs(uv.get(2).getAsDouble() - uv.get(0).getAsDouble());
                        double vSpan = Math.abs(uv.get(3).getAsDouble() - uv.get(1).getAsDouble());
                        double fw = (key.equals("north") || key.equals("south")) ? dx : ((key.equals("east") || key.equals("west")) ? dz : dx);
                        double fh = (key.equals("north") || key.equals("south") || key.equals("east") || key.equals("west")) ? dy : dz;
                        assertEquals(fw, uSpan, 0.06, "Anvil " + part + " face " + key + " must maintain 1:1 U texel density");
                        assertEquals(fh, vSpan, 0.06, "Anvil " + part + " face " + key + " must maintain 1:1 V texel density");
                    }
                    // Verify zero volumetric box overlap with any sibling element in this half
                    for (int j = i + 1; j < elements.size(); j++) {
                        JsonObject other = elements.get(j).getAsJsonObject();
                        var of = other.getAsJsonArray("from");
                        var ot = other.getAsJsonArray("to");
                        double ox = Math.min(to.get(0).getAsDouble(), ot.get(0).getAsDouble()) - Math.max(from.get(0).getAsDouble(), of.get(0).getAsDouble());
                        double oy = Math.min(to.get(1).getAsDouble(), ot.get(1).getAsDouble()) - Math.max(from.get(1).getAsDouble(), of.get(1).getAsDouble());
                        double oz = Math.min(to.get(2).getAsDouble(), ot.get(2).getAsDouble()) - Math.max(from.get(2).getAsDouble(), of.get(2).getAsDouble());
                        assertFalse(ox > 0.005 && oy > 0.005 && oz > 0.005,
                            "Anvil " + part + " boxes #" + i + " and #" + j + " must not overlap");
                    }
                }
            }
        }
    }

    @Test
    void forgeTongsHandheldModelHasValidTexturesPartsAndDisplayTransforms() throws Exception {
        for (String tex : new String[] { "iron", "wood", "hot" }) {
            try (var texIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/item/forge_tongs_" + tex + ".png")) {
                assertNotNull(texIn, "Missing forge_tongs texture " + tex);
                java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(texIn);
                assertNotNull(img);
                assertEquals(16, img.getWidth());
                assertEquals(16, img.getHeight());
            }
        }

        try (var modelIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/forge_tongs.json")) {
            assertNotNull(modelIn, "Missing forge_tongs 3D item model");
            JsonObject obj = JsonParser.parseString(new String(modelIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                .getAsJsonObject();

            JsonObject display = obj.getAsJsonObject("display");
            assertNotNull(display, "forge_tongs must define display transforms for hand & GUI rendering");
            for (String slot : new String[] {
                "firstperson_righthand", "firstperson_lefthand",
                "thirdperson_righthand", "thirdperson_lefthand",
                "gui", "ground", "fixed"
            }) {
                assertTrue(display.has(slot), "Missing forge_tongs display transform: " + slot);
            }

            var elements = obj.getAsJsonArray("elements");
            assertTrue(elements.size() >= 12, "Expected sculpted multi-part 3D forge tongs model");
            int hotTipCount = 0;
            for (var el : elements) {
                JsonObject elObj = el.getAsJsonObject();
                var from = elObj.getAsJsonArray("from");
                var to = elObj.getAsJsonArray("to");
                for (int i = 0; i < 3; i++) {
                    double lo = from.get(i).getAsDouble();
                    double hi = to.get(i).getAsDouble();
                    assertTrue(hi > lo, "Invalid tongs element dimension");
                    assertTrue(lo >= -16.0 && hi <= 32.0, "Tongs coordinate out of Minecraft [-16, 32] bounds");
                }
                JsonObject faces = elObj.getAsJsonObject("faces");
                assertTrue(faces.size() >= 1 && faces.size() <= 6, "Every tongs voxel part must have 1..6 visible faces (occluded coplanar faces culled)");
                for (String key : faces.keySet()) {
                    JsonObject face = faces.getAsJsonObject(key);
                    assertTrue(face.has("uv"), "Missing explicit UV on forge_tongs face " + key);
                    var uv = face.getAsJsonArray("uv");
                    for (int k = 0; k < 4; k++) {
                        double c = uv.get(k).getAsDouble();
                        assertTrue(c >= 0.0 && c <= 16.0, "UV out of [0, 16] bounds");
                    }
                }
                if (elObj.has("shade") && !elObj.get("shade").getAsBoolean()) {
                    hotTipCount++;
                }
            }
            assertEquals(0, hotTipCount, "Empty/cold forge_tongs must stay dark forged steel, not glow white-hot");
        }
        try (var hotIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/forge_tongs_hot.json")) {
            assertNotNull(hotIn, "Missing forge_tongs_hot.json");
            JsonObject hotModel = JsonParser.parseString(new String(hotIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                .getAsJsonObject();
            int hotTipCount = 0;
            for (var el : hotModel.getAsJsonArray("elements")) {
                JsonObject elObj = el.getAsJsonObject();
                if (elObj.has("shade") && !elObj.get("shade").getAsBoolean()) {
                    hotTipCount++;
                    JsonObject faces = elObj.getAsJsonObject("faces");
                    assertEquals(90, faces.getAsJsonObject("east").get("rotation").getAsInt());
                    assertEquals(270, faces.getAsJsonObject("west").get("rotation").getAsInt());
                    assertEquals(180, faces.getAsJsonObject("down").get("rotation").getAsInt());
                }
            }
            assertEquals(2, hotTipCount, "Expected twin glowing red-hot jaw tips on forge_tongs_hot");
        }

        for (String lang : new String[] { "uk_ua", "en_us" }) {
            try (var langIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/lang/" + lang + ".json")) {
                assertNotNull(langIn);
                JsonObject map = JsonParser.parseString(new String(langIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                assertTrue(map.has("item.mod_template.forge_tongs"), "Missing forge_tongs name in " + lang);
                assertTrue(map.has("tooltip.mod_template.forge_tongs"), "Missing forge_tongs tooltip in " + lang);
            }
        }
    }

    @Test
    void forgeHearthThermodynamicsAssetsAndMultiBlockGeometryWorkCleanly() throws Exception {
        // 1. Real-life thermodynamics: natural draft plateaus ~520 C, pumping bellows drives blast >= 1150 C!
        float draftTemp = ForgeMetalLogic.AMBIENT_TEMP_C;
        for (int t = 0; t < 400; t++) {
            draftTemp = ForgeMetalLogic.stepHearthTemp(draftTemp, true, 0.0f);
        }
        assertTrue(draftTemp >= 490.0f && draftTemp <= 530.0f,
            "Natural coal draft without bellows should settle near ~520 C, got " + draftTemp);
        assertTrue(ForgeMetalLogic.heatStageFor(true, draftTemp) <= 2);

        float airflow = 0.0f;
        airflow = ForgeMetalLogic.pumpAirflow(airflow);
        airflow = ForgeMetalLogic.pumpAirflow(airflow);
        airflow = ForgeMetalLogic.pumpAirflow(airflow);
        assertEquals(1.0f, airflow, 1e-5f);
        assertTrue(ForgeMetalLogic.fuelBurnPerTick(airflow) > ForgeMetalLogic.fuelBurnPerTick(0.0f));

        float blastTemp = draftTemp;
        for (int t = 0; t < 200; t++) {
            blastTemp = ForgeMetalLogic.stepHearthTemp(blastTemp, true, 1.0f);
        }
        assertTrue(blastTemp >= 1200.0f, "Active bellows blast should exceed 1200 C, got " + blastTemp);
        assertEquals(4, ForgeMetalLogic.heatStageFor(true, blastTemp));
        assertEquals(15, ForgeMetalLogic.lightLevelForStage(4));

        // Workpiece heating inside blazing coal bed enters Forging Heat window, then cools cleanly in air
        ForgeMetalLogic.MetalProfile steel = new ForgeMetalLogic.MetalProfile(850, 1150, 1260, 0.017f, 0xB8C0C8);
        float barTemp = ForgeMetalLogic.AMBIENT_TEMP_C;
        for (int t = 0; t < 160; t++) {
            barTemp = ForgeMetalLogic.stepWorkpieceTemp(barTemp, blastTemp, steel);
        }
        assertTrue(barTemp >= 950.0f && barTemp <= 1260.0f, "Iron bar should reach forging heat, got " + barTemp);
        assertEquals(ForgeMetalLogic.HeatBand.FORGING, ForgeMetalLogic.classifyHeat(barTemp, steel));
        assertNotEquals(steel.coldRgb(), ForgeMetalLogic.blackbodyRgb(steel.coldRgb(), barTemp));
        // Smooth blackbody ramp starts at 260 C, glows cherry red at natural draft (520 C), then orange -> white-hot
        assertEquals(steel.coldRgb(), ForgeMetalLogic.blackbodyRgb(steel.coldRgb(), 20.0f));
        assertEquals(steel.coldRgb(), ForgeMetalLogic.blackbodyRgb(steel.coldRgb(), 260.0f));
        int warmRgb = ForgeMetalLogic.blackbodyRgb(steel.coldRgb(), 340.0f);
        int draftRgb = ForgeMetalLogic.blackbodyRgb(steel.coldRgb(), 520.0f);
        int orangeRgb = ForgeMetalLogic.blackbodyRgb(steel.coldRgb(), 900.0f);
        int whiteRgb = ForgeMetalLogic.blackbodyRgb(steel.coldRgb(), 1220.0f);
        assertNotEquals(steel.coldRgb(), warmRgb);
        assertTrue(((draftRgb >>> 16) & 0xFF) > ((draftRgb >>> 8) & 0xFF) * 3, "520 C should glow strongly red: " + Integer.toHexString(draftRgb));
        assertTrue(((orangeRgb >>> 8) & 0xFF) > ((draftRgb >>> 8) & 0xFF) + 50, "900 C should shift toward orange");
        assertTrue((whiteRgb & 0xFF) > (orangeRgb & 0xFF) + 120, "1220 C should shift toward white-hot");

        // Field repair kit caps: 30% / 50% / 70% of max durability, never mending past the ceiling
        assertEquals(70, com.example.mod_template.smith.FieldRepairKitItem.minDamageFor(100, 30));
        assertEquals(50, com.example.mod_template.smith.FieldRepairKitItem.minDamageFor(100, 50));
        assertEquals(30, com.example.mod_template.smith.FieldRepairKitItem.minDamageFor(100, 70));
        assertEquals(25, com.example.mod_template.smith.FieldRepairKitItem.repairAmount(100, 95, 30));
        assertEquals(0, com.example.mod_template.smith.FieldRepairKitItem.repairAmount(100, 70, 30));
        assertEquals(0, com.example.mod_template.smith.FieldRepairKitItem.repairAmount(100, 40, 30));

        // Overheat scorch accumulation: zero below overheatTempC, positive & resist-scaled above, clamped to 1
        ForgeMetalLogic.MetalProfile ironProf = new ForgeMetalLogic.MetalProfile(850, 1130, 1210, 0.017f, 0xB8C0C8);
        assertEquals(0.0f, ForgeMetalLogic.scorchDeltaPerTick(1210.0f, ironProf, 1.0f), 1e-6f);
        float hotDelta = ForgeMetalLogic.scorchDeltaPerTick(1260.0f, ironProf, 1.0f);
        assertTrue(hotDelta > 0.0f);
        assertTrue(ForgeMetalLogic.scorchDeltaPerTick(1260.0f, ironProf, 0.65f) < hotDelta);
        float sAcc = 0.0f;
        for (int t = 0; t < 400; t++) {
            sAcc = ForgeMetalLogic.scorchStep(sAcc, 1260.0f, ironProf, 1.0f);
        }
        assertEquals(1.0f, sAcc, 1e-5f);
        assertEquals(0, com.example.mod_template.smith.ForgeWork.scorchStage(0.10f));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.scorchStage(0.20f));
        assertEquals(2, com.example.mod_template.smith.ForgeWork.scorchStage(0.50f));
        assertEquals(3, com.example.mod_template.smith.ForgeWork.scorchStage(0.90f));
        // Steeper forging mastery curve preserves endpoints and makes high stars harder
        assertEquals(1.0f, com.example.mod_template.smith.ForgeWork.effectiveForgingScore(1.0f, 0.0f), 1e-5f);
        assertEquals(0.0f, com.example.mod_template.smith.ForgeWork.effectiveForgingScore(0.0f, 0.0f), 1e-5f);
        assertTrue(com.example.mod_template.smith.ForgeWork.effectiveForgingScore(0.70f, 0.0f) < 0.65f);
        assertTrue(com.example.mod_template.smith.ForgeWork.effectiveForgingScore(0.90f, 0.50f)
            < com.example.mod_template.smith.ForgeWork.effectiveForgingScore(0.90f, 0.0f));
        assertEquals(10, com.example.mod_template.smith.ForgeWork.rollOffset(1.0f, 0.0));
        assertEquals(-5, com.example.mod_template.smith.ForgeWork.rollOffset(0.0f, 0.0));
        assertEquals(4, com.example.mod_template.smith.ForgeWork.rollStars(1.0f, 4, 0.0));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.rollStars(0.0f, 4, 0.0));
        // Flip timing: 1 flip for standard gear, 2 flips for long Epic/Legendary pieces (tier >= 4, marks >= 6)
        assertEquals(3, com.example.mod_template.smith.ForgeWork.flipAt(6));
        assertEquals(-1, com.example.mod_template.smith.ForgeWork.flipAt(2));
        assertArrayEquals(new int[] {3}, com.example.mod_template.smith.ForgeWork.flipPoints(6, 2));
        assertArrayEquals(new int[] {2, 5}, com.example.mod_template.smith.ForgeWork.flipPoints(8, 4));
        assertArrayEquals(new int[] {3, 6}, com.example.mod_template.smith.ForgeWork.flipPoints(10, 5));
        assertArrayEquals(new int[] {4, 8, 12}, com.example.mod_template.smith.ForgeWork.flipPoints(17, 5));
        assertEquals(0, com.example.mod_template.smith.ForgeWork.flipsNeededBy(1, 8, 4));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.flipsNeededBy(2, 8, 4));
        assertEquals(2, com.example.mod_template.smith.ForgeWork.flipsNeededBy(5, 8, 4));
        // Epic (tier 4) and Legendary (tier 5) quality curves are progressively stricter while keeping endpoints exact
        assertEquals(1.0f, com.example.mod_template.smith.ForgeWork.effectiveForgingScore(1.0f, 0.0f, 5), 1e-5f);
        assertEquals(0.0f, com.example.mod_template.smith.ForgeWork.effectiveForgingScore(0.0f, 0.0f, 5), 1e-5f);
        assertTrue(com.example.mod_template.smith.ForgeWork.effectiveForgingScore(0.85f, 0.0f, 5)
            < com.example.mod_template.smith.ForgeWork.effectiveForgingScore(0.85f, 0.0f, 4));
        assertTrue(com.example.mod_template.smith.ForgeWork.effectiveForgingScore(0.85f, 0.0f, 4)
            < com.example.mod_template.smith.ForgeWork.effectiveForgingScore(0.85f, 0.0f, 2));
        // Profession buff factors stay bounded and beneficial
        assertTrue(com.example.mod_template.alchemy.ProfessionEffects.anvilCoolFactor(1) < 1.0f);
        assertTrue(com.example.mod_template.alchemy.ProfessionEffects.scorchResistFactor(1) < 1.0f);
        assertTrue(com.example.mod_template.alchemy.ProfessionEffects.forgeSizeFactor(1) > 1.0f);
        assertTrue(com.example.mod_template.alchemy.ProfessionEffects.forgeTimeFactor(1) > 1.0f);
        assertEquals(12, com.example.mod_template.alchemy.ProfessionEffects.scaleXp(null,
            com.example.mod_template.profession.Profession.BLACKSMITH, 12));
        // New focused 1-buff profession potions & multi-buff Grand Elixirs never touch level 5 or 50
        assertEquals(10, com.example.mod_template.alchemy.Alchemy.LEVELS.get("mod_template:alchemy/prof_smiths_precision"));
        assertEquals(15, com.example.mod_template.alchemy.Alchemy.LEVELS.get("mod_template:alchemy/prof_thermal_hold"));
        assertEquals(15, com.example.mod_template.alchemy.Alchemy.LEVELS.get("mod_template:alchemy/prof_craftsmen_insight"));
        assertEquals(25, com.example.mod_template.alchemy.Alchemy.LEVELS.get("mod_template:alchemy/prof_scorch_ward"));
        assertEquals(35, com.example.mod_template.alchemy.Alchemy.LEVELS.get("mod_template:alchemy/prof_miners_greed"));
        assertEquals(45, com.example.mod_template.alchemy.Alchemy.LEVELS.get("mod_template:alchemy/prof_alchemists_clarity"));
        assertEquals(65, com.example.mod_template.alchemy.Alchemy.LEVELS.get("mod_template:alchemy/prof_grand_blacksmith"));
        assertEquals(70, com.example.mod_template.alchemy.Alchemy.LEVELS.get("mod_template:alchemy/prof_grand_gatherer"));
        assertEquals(75, com.example.mod_template.alchemy.Alchemy.LEVELS.get("mod_template:alchemy/prof_grand_artisan"));
        assertTrue(com.example.mod_template.alchemy.Alchemy.LEVELS.entrySet().stream()
            .filter(e -> e.getKey().startsWith("mod_template:alchemy/prof_"))
            .noneMatch(e -> e.getValue() == 5 || e.getValue() == 50));
        // Every prof_* recipe fits inside Potions_LD's 4-slot Alchemy Table and has valid JSON
        for (String key : com.example.mod_template.alchemy.Alchemy.LEVELS.keySet()) {
            if (key.startsWith("mod_template:alchemy/prof_")) {
                String path = "/data/mod_template/recipe/" + key.substring("mod_template:".length()) + ".json";
                try (var in = ModTemplateTest.class.getResourceAsStream(path)) {
                    assertNotNull(in, "Missing profession potion recipe " + path);
                    JsonObject obj = JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                        .getAsJsonObject();
                    assertTrue(obj.getAsJsonArray("ingredients").size() <= 4,
                        "Recipe exceeds 4 Alchemy Table slots: " + path);
                }
            }
        }
        // Scaled bare-hand hot metal burn damage & ignition duration
        assertEquals(0.0f, ForgeMetalLogic.bareHandBurnDamage(349.0f), 1e-5f);
        assertEquals(0, ForgeMetalLogic.bareHandIgniteSeconds(349.0f));
        assertEquals(5.0f, ForgeMetalLogic.bareHandBurnDamage(350.0f), 1e-5f);
        assertTrue(ForgeMetalLogic.bareHandBurnDamage(850.0f) >= 10.0f);
        assertEquals(14.0f, ForgeMetalLogic.bareHandBurnDamage(1200.0f), 1e-5f);
        assertTrue(ForgeMetalLogic.bareHandIgniteSeconds(1100.0f) >= 5);
        // Floor ingot pile layer calculation & assets
        assertEquals(1, com.example.mod_template.forge.IngotPileBlockEntity.layersForCount(1));
        assertEquals(1, com.example.mod_template.forge.IngotPileBlockEntity.layersForCount(6));
        assertEquals(2, com.example.mod_template.forge.IngotPileBlockEntity.layersForCount(7));
        assertEquals(4, com.example.mod_template.forge.IngotPileBlockEntity.layersForCount(24));
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/ingot_pile.json"));
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/ingot_pile.json"));
        // Deliberate blank welding blows & multi-blow seating counts
        assertEquals(3, com.example.mod_template.smith.AnvilWork.WELD_HITS);
        assertEquals(20, com.example.mod_template.smith.FieldRepairKitItem.repairAmount(100, 70, 50));
        assertEquals(20, com.example.mod_template.smith.FieldRepairKitItem.repairAmount(100, 50, 70));
        assertEquals(0, com.example.mod_template.smith.FieldRepairKitItem.repairAmount(100, 20, 70));
        assertEquals(0, com.example.mod_template.smith.FieldRepairKitItem.repairAmount(100, 0, 70));
        assertEquals(1, com.example.mod_template.smith.FieldRepairKitItem.repairAmount(2, 2, 30));
        assertEquals(0, com.example.mod_template.smith.FieldRepairKitItem.repairAmount(0, 0, 70));

        float cooled = ForgeMetalLogic.coolInAir(barTemp, 2000L);
        assertEquals(ForgeMetalLogic.AMBIENT_TEMP_C, cooled, 1e-5f);
        assertEquals(ForgeMetalLogic.HeatBand.COLD, ForgeMetalLogic.classifyHeat(cooled, steel));

        // 2. Multi-block 3x3x2 coordinate consistency & inverse round-trip across all 4 facings and all 18 cells
        BlockPos origin = new BlockPos(10, 64, -20);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            Set<BlockPos> uniqueCells = new HashSet<>();
            for (int ix = 0; ix < 3; ix++) {
                for (int iy = 0; iy < 3; iy++) {
                    for (int iz = 0; iz < 2; iz++) {
                        BlockPos p = ForgeMetalLogic.hearthPartPos(origin, facing, ix, iy, iz);
                        assertTrue(uniqueCells.add(p), "Duplicate forge cell for " + facing);
                        assertEquals(origin, ForgeMetalLogic.hearthOriginFrom(p, facing, ix, iy, iz),
                            "Inverse controller lookup failed for " + facing + " (" + ix + "," + iy + "," + iz + ")");
                    }
                }
            }
            assertEquals(18, uniqueCells.size());
            // Tall centered flue exit (GX=16, GY=48, GZ=8.5) must sit cleanly at Y + 3.0!
            double[] flue = ForgeHearthBlockEntity.localGlobalToWorld(origin, facing, 16.0, 48.0, 8.5);
            assertEquals(origin.getY() + 3.0, flue[1], 1e-6);
        }

        // 3. Verify all 10 crisp 16x16 forge hearth textures, 360 blockstate variants, loot table, and 1:1 texel models
        for (String tex : new String[] { "stone", "brick", "iron", "wood", "leather", "coal_0", "coal_1", "coal_2", "coal_3", "coal_4" }) {
            try (var texIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/block/forge_hearth_" + tex + ".png")) {
                assertNotNull(texIn, "Missing forge_hearth texture " + tex);
                java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(texIn);
                assertNotNull(img);
                assertEquals(16, img.getWidth());
                assertEquals(16, img.getHeight());
            }
        }

        try (var bsIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/forge_hearth.json")) {
            assertNotNull(bsIn, "Missing forge_hearth blockstate");
            JsonObject variants = JsonParser.parseString(new String(bsIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonObject("variants");
            assertEquals(360, variants.size(), "Expected 4 facings x 5 heat stages x 18 parts = 360 variants");
        }

        assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/forge_hearth.json"));
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/forge_hearth_item.json"));
        try (var lootIn = ModTemplateTest.class.getResourceAsStream("/data/mod_template/loot_table/blocks/forge_hearth.json")) {
            assertNotNull(lootIn, "Missing forge_hearth loot table");
            String text = new String(lootIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(text.contains("mod_template:forge_hearth"));
            assertTrue(text.contains("x0_y0_z0"));
        }

        List<String> modelNames = new ArrayList<>();
        for (int ix = 0; ix < 3; ix++) {
            for (int iy = 0; iy < 3; iy++) {
                for (int iz = 0; iz < 2; iz++) {
                    String cell = "x" + ix + "_y" + iy + "_z" + iz;
                    if (iy == 1 && ix <= 1) {
                        for (int h = 0; h < 5; h++) {
                            modelNames.add(cell + "_" + h);
                        }
                    } else {
                        modelNames.add(cell);
                    }
                }
            }
        }
        assertEquals(34, modelNames.size());
        for (String m : modelNames) {
            try (var mIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/forge_hearth_" + m + ".json")) {
                assertNotNull(mIn, "Missing forge_hearth block model " + m);
                JsonObject obj = JsonParser.parseString(new String(mIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                var elements = obj.getAsJsonArray("elements");
                assertTrue(elements.size() >= 1, "Empty geometry in forge_hearth_" + m);
                for (var el : elements) {
                    JsonObject elObj = el.getAsJsonObject();
                    var from = elObj.getAsJsonArray("from");
                    var to = elObj.getAsJsonArray("to");
                    double dx = to.get(0).getAsDouble() - from.get(0).getAsDouble();
                    double dy = to.get(1).getAsDouble() - from.get(1).getAsDouble();
                    double dz = to.get(2).getAsDouble() - from.get(2).getAsDouble();
                    for (int i = 0; i < 3; i++) {
                        assertTrue(from.get(i).getAsDouble() >= 0.0 && to.get(i).getAsDouble() <= 16.0);
                    }
                    JsonObject faces = elObj.getAsJsonObject("faces");
                    for (String key : faces.keySet()) {
                        var uv = faces.getAsJsonObject(key).getAsJsonArray("uv");
                        double uSpan = Math.abs(uv.get(2).getAsDouble() - uv.get(0).getAsDouble());
                        double vSpan = Math.abs(uv.get(3).getAsDouble() - uv.get(1).getAsDouble());
                        double fw = (key.equals("north") || key.equals("south")) ? dx : ((key.equals("east") || key.equals("west")) ? dz : dx);
                        double fh = (key.equals("north") || key.equals("south") || key.equals("east") || key.equals("west")) ? dy : dz;
                        assertEquals(fw, uSpan, 0.06, "Hearth " + m + " face " + key + " must maintain 1:1 U texel density");
                        assertEquals(fh, vSpan, 0.06, "Hearth " + m + " face " + key + " must maintain 1:1 V texel density");
                    }
                }
            }
        }

        for (String lang : new String[] { "uk_ua", "en_us" }) {
            try (var langIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/lang/" + lang + ".json")) {
                assertNotNull(langIn);
                JsonObject map = JsonParser.parseString(new String(langIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                assertTrue(map.has("block.mod_template.forge_hearth"), "Missing forge_hearth name in " + lang);
                assertTrue(map.has("tooltip.mod_template.forge_hearth"), "Missing forge_hearth tooltip in " + lang);
                assertTrue(map.has("tooltip.mod_template.tongs_holding"), "Missing tongs_holding in " + lang);
                assertTrue(map.has("heat.mod_template.forging"), "Missing forging heat state in " + lang);
            }
        }
    }

    @Test
    void quenchBarrelWaterCoolingPhysicsModelsTexturesAndTranslationsAreValid() throws Exception {
        // 1. Water quenching cools dramatically faster than open air and settles cleanly at AMBIENT_TEMP_C
        float start = 1100.0f;
        float after10Water = start;
        for (int t = 0; t < 10; t++) {
            after10Water = ForgeMetalLogic.coolInWaterStep(after10Water);
        }
        float after10Air = ForgeMetalLogic.coolInAir(start, 10L);
        assertTrue(after10Water < after10Air - 50.0f, "Water quenching must cool dramatically faster than open air");

        float cur = start;
        for (int t = 0; t < 200; t++) {
            cur = ForgeMetalLogic.coolInWaterStep(cur);
        }
        assertEquals(ForgeMetalLogic.AMBIENT_TEMP_C, cur, 1e-5f);

        // 2. Verify all 4 crisp 16x16 barrel textures (wood, inside, iron, translucent water)
        for (String tex : new String[] { "wood", "inside", "iron", "water" }) {
            try (var texIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/block/quench_barrel_" + tex + ".png")) {
                assertNotNull(texIn, "Missing quench_barrel texture " + tex);
                java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(texIn);
                assertNotNull(img);
                assertEquals(16, img.getWidth());
                assertEquals(16, img.getHeight());
            }
        }

        // 3. Verify blockstate (4 facings x 4 water levels = 16 variants), loot table, axe tag & models
        try (var bsIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/quench_barrel.json")) {
            assertNotNull(bsIn, "Missing quench_barrel blockstate");
            JsonObject variants = JsonParser.parseString(new String(bsIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonObject("variants");
            assertEquals(16, variants.size(), "Expected 4 facings x 4 water levels = 16 blockstate variants");
        }
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/quench_barrel.json"));
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/quench_barrel_item.json"));
        try (var lootIn = ModTemplateTest.class.getResourceAsStream("/data/mod_template/loot_table/blocks/quench_barrel.json")) {
            assertNotNull(lootIn, "Missing quench_barrel loot table");
            assertTrue(new String(lootIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).contains("mod_template:quench_barrel"));
        }
        try (var axeIn = ModTemplateTest.class.getResourceAsStream("/data/minecraft/tags/block/mineable/axe.json")) {
            assertNotNull(axeIn, "Missing mineable/axe tag");
            assertTrue(new String(axeIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).contains("mod_template:quench_barrel"));
        }

        // 4. Verify quench_barrel.json maintains strict 1:1 Minecraft texel density & [0..16] bounds
        try (var mIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/quench_barrel.json")) {
            assertNotNull(mIn);
            JsonObject obj = JsonParser.parseString(new String(mIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                .getAsJsonObject();
            var elements = obj.getAsJsonArray("elements");
            assertTrue(elements.size() >= 15, "Expected detailed coopered oak + iron hoops + ring handles barrel model");
            for (var el : elements) {
                JsonObject elObj = el.getAsJsonObject();
                var from = elObj.getAsJsonArray("from");
                var to = elObj.getAsJsonArray("to");
                double dx = to.get(0).getAsDouble() - from.get(0).getAsDouble();
                double dy = to.get(1).getAsDouble() - from.get(1).getAsDouble();
                double dz = to.get(2).getAsDouble() - from.get(2).getAsDouble();
                for (int i = 0; i < 3; i++) {
                    assertTrue(from.get(i).getAsDouble() >= 0.0 && to.get(i).getAsDouble() <= 16.0);
                }
                JsonObject faces = elObj.getAsJsonObject("faces");
                for (String key : faces.keySet()) {
                    var uv = faces.getAsJsonObject(key).getAsJsonArray("uv");
                    double uSpan = Math.abs(uv.get(2).getAsDouble() - uv.get(0).getAsDouble());
                    double vSpan = Math.abs(uv.get(3).getAsDouble() - uv.get(1).getAsDouble());
                    double fw = (key.equals("north") || key.equals("south")) ? dx : ((key.equals("east") || key.equals("west")) ? dz : dx);
                    double fh = (key.equals("north") || key.equals("south") || key.equals("east") || key.equals("west")) ? dy : dz;
                    assertEquals(fw, uSpan, 0.06, "Barrel face " + key + " must maintain 1:1 U texel density");
                    assertEquals(fh, vSpan, 0.06, "Barrel face " + key + " must maintain 1:1 V texel density");
                }
            }
        }

        // 5. Translations
        for (String lang : new String[] { "uk_ua", "en_us" }) {
            try (var langIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/lang/" + lang + ".json")) {
                assertNotNull(langIn);
                JsonObject map = JsonParser.parseString(new String(langIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                assertTrue(map.has("block.mod_template.quench_barrel"), "Missing quench_barrel name in " + lang);
                assertTrue(map.has("tooltip.mod_template.quench_barrel"), "Missing quench_barrel tooltip in " + lang);
                assertTrue(map.has("tooltip.mod_template.quench_barrel_use"), "Missing quench_barrel_use in " + lang);
            }
        }
    }

    @Test
    void forgeHammerAndToolRackHaveValidModelsZeroOverlapsAndTranslations() throws Exception {
        // 1. Verify all 3 crisp 16x16 hammer textures & tool rack iron texture
        for (String tex : new String[] {
            "item/forge_hammer_head", "item/heavy_forge_hammer_head", "item/heavy_forge_hammer_brass",
            "item/forge_hammer_wood", "item/forge_hammer_iron", "block/forge_tool_rack_iron"
        }) {
            try (var texIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/" + tex + ".png")) {
                assertNotNull(texIn, "Missing texture " + tex);
                java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(texIn);
                assertNotNull(img);
                assertEquals(16, img.getWidth());
                assertEquals(16, img.getHeight());
            }
        }

        // 2. Verify forge_hammer.json display transforms, bounds & zero overlapping boxes
        try (var mIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/forge_hammer.json")) {
            assertNotNull(mIn, "Missing forge_hammer 3D model");
            JsonObject obj = JsonParser.parseString(new String(mIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                .getAsJsonObject();
            JsonObject display = obj.getAsJsonObject("display");
            for (String slot : new String[] {
                "firstperson_righthand", "firstperson_lefthand",
                "thirdperson_righthand", "thirdperson_lefthand",
                "gui", "ground", "fixed"
            }) {
                assertTrue(display.has(slot), "Missing forge_hammer display slot " + slot);
            }
            assertNoBoxOverlapOrSamePlaneZFight(obj.getAsJsonArray("elements"), "forge_hammer");
        }

        // 3. Verify 2-block forge_tool_rack blockstate (4 facings x 2 halves = 8), loot table, pickaxe tag & item wrapper
        try (var bsIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/forge_tool_rack.json")) {
            assertNotNull(bsIn, "Missing forge_tool_rack blockstate");
            JsonObject variants = JsonParser.parseString(new String(bsIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonObject("variants");
            assertEquals(8, variants.size(), "Expected 4 facings x 2 halves = 8 tool rack blockstate variants");
            for (String f : new String[] { "north", "east", "south", "west" }) {
                assertTrue(variants.has("facing=" + f + ",half=lower"), "Missing forge_tool_rack lower " + f);
                assertTrue(variants.has("facing=" + f + ",half=upper"), "Missing forge_tool_rack upper " + f);
            }
        }
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/forge_tool_rack.json"));
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/forge_tool_rack_item.json"));
        try (var lootIn = ModTemplateTest.class.getResourceAsStream("/data/mod_template/loot_table/blocks/forge_tool_rack.json")) {
            assertNotNull(lootIn);
            String lootText = new String(lootIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(lootText.contains("mod_template:forge_tool_rack"));
            assertTrue(lootText.contains("\"half\": \"lower\""));
        }
        try (var pickIn = ModTemplateTest.class.getResourceAsStream("/data/minecraft/tags/block/mineable/pickaxe.json")) {
            assertNotNull(pickIn);
            assertTrue(new String(pickIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).contains("mod_template:forge_tool_rack"));
        }

        // 4. Verify zero volume overlap & zero same-side coplanar Z-fighting across ALL key forge models!
        for (String path : new String[] {
            "/assets/mod_template/models/item/forge_tongs.json",
            "/assets/mod_template/models/item/forge_hammer.json",
            "/assets/mod_template/models/item/heavy_forge_hammer.json",
            "/assets/mod_template/models/block/forge_tool_rack_lower.json",
            "/assets/mod_template/models/block/forge_tool_rack_upper.json",
            "/assets/mod_template/models/block/forge_anvil_back.json",
            "/assets/mod_template/models/block/forge_anvil_front.json",
            "/assets/mod_template/models/block/quench_barrel.json"
        }) {
            try (var in = ModTemplateTest.class.getResourceAsStream(path)) {
                assertNotNull(in, "Missing model " + path);
                JsonObject obj = JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                assertNoBoxOverlapOrSamePlaneZFight(obj.getAsJsonArray("elements"), path);
            }
        }

        // 5. Translations
        for (String lang : new String[] { "uk_ua", "en_us" }) {
            try (var langIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/lang/" + lang + ".json")) {
                assertNotNull(langIn);
                JsonObject map = JsonParser.parseString(new String(langIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                assertTrue(map.has("item.mod_template.forge_hammer"), "Missing forge_hammer name in " + lang);
                assertTrue(map.has("tooltip.mod_template.forge_hammer"), "Missing forge_hammer tooltip in " + lang);
                assertTrue(map.has("item.mod_template.heavy_forge_hammer"), "Missing heavy_forge_hammer name in " + lang);
                assertTrue(map.has("tooltip.mod_template.heavy_forge_hammer"), "Missing heavy_forge_hammer tooltip in " + lang);
                assertTrue(map.has("block.mod_template.forge_tool_rack"), "Missing forge_tool_rack name in " + lang);
                assertTrue(map.has("tooltip.mod_template.forge_tool_rack"), "Missing forge_tool_rack tooltip in " + lang);
            }
        }
    }

    private static void assertNoBoxOverlapOrSamePlaneZFight(com.google.gson.JsonArray elements, String label) {
        assertTrue(elements.size() >= 6, "Expected multi-part geometry in " + label);
        double[][] froms = new double[elements.size()][3];
        double[][] tos = new double[elements.size()][3];
        for (int i = 0; i < elements.size(); i++) {
            JsonObject el = elements.get(i).getAsJsonObject();
            var f = el.getAsJsonArray("from");
            var t = el.getAsJsonArray("to");
            for (int k = 0; k < 3; k++) {
                froms[i][k] = f.get(k).getAsDouble();
                tos[i][k] = t.get(k).getAsDouble();
                assertTrue(tos[i][k] > froms[i][k], "Invalid box dim in " + label + " #" + i);
                assertTrue(froms[i][k] >= -16.0 && tos[i][k] <= 32.0, "Out-of-bounds coord in " + label + " #" + i);
            }
        }
        for (int i = 0; i < elements.size(); i++) {
            for (int j = i + 1; j < elements.size(); j++) {
                double ox = Math.min(tos[i][0], tos[j][0]) - Math.max(froms[i][0], froms[j][0]);
                double oy = Math.min(tos[i][1], tos[j][1]) - Math.max(froms[i][1], froms[j][1]);
                double oz = Math.min(tos[i][2], tos[j][2]) - Math.max(froms[i][2], froms[j][2]);
                assertFalse(ox > 0.005 && oy > 0.005 && oz > 0.005,
                    "Overlapping 3D boxes in " + label + " #" + i + " vs #" + j);
            }
        }
    }

    @Test
    void integratedPotionsLdEntrypointsMixinsAssetsDataAndMergedTagsAreIntact() throws Exception {
        // 1. Verify fabric.mod.json declares both mod_template and Potions_LD entrypoints, mixins, and provides
        try (var modJsonIn = ModTemplateTest.class.getResourceAsStream("/fabric.mod.json")) {
            assertNotNull(modJsonIn, "Missing fabric.mod.json");
            JsonObject modJson = JsonParser.parseString(new String(modJsonIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                .getAsJsonObject();
            String raw = modJson.toString();
            assertTrue(raw.contains("net.ledok.potions_ld.PotionsLdMod"), "Missing Potions_LD main entrypoint");
            assertTrue(raw.contains("net.ledok.potions_ld.client.Potions_ldClient"), "Missing Potions_LD client entrypoint");
            assertTrue(raw.contains("net.ledok.potions_ld.compat.jei.PotionsLdJeiPlugin"), "Missing JEI plugin entrypoint");
            assertTrue(raw.contains("net.ledok.potions_ld.compat.emi.PotionsLdEmiPlugin"), "Missing EMI plugin entrypoint");
            assertTrue(raw.contains("potions_ld.mixins.json"), "Missing potions_ld.mixins.json");
            assertTrue(modJson.has("provides") && modJson.getAsJsonArray("provides").toString().contains("potions_ld"),
                "fabric.mod.json must declare provides=[potions_ld]");
        }

        // 2. Verify Potions_LD mixin config & merged mineable/axe tag preserve BOTH mods' blocks!
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/potions_ld.mixins.json"));
        try (var axeIn = ModTemplateTest.class.getResourceAsStream("/data/minecraft/tags/block/mineable/axe.json")) {
            assertNotNull(axeIn);
            String text = new String(axeIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(text.contains("mod_template:quench_barrel"), "Merged axe tag lost mod_template:quench_barrel");
            assertTrue(text.contains("potions_ld:alchemy_table"), "Merged axe tag missing potions_ld:alchemy_table");
        }

        // 3. Verify key Potions_LD assets, separate Creative tab translations, recipes, loot tables & worldgen
        assertEquals("potions_ld", net.ledok.potions_ld.PotionsLdMod.MOD_ID);
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/potions_ld/blockstates/alchemy_table.json"));
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/potions_ld/textures/gui/alchemy_table.png"));
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/data/potions_ld/recipe/alchemy_table.json"));
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/data/potions_ld/recipe/healing_potion_1.json"));
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/data/potions_ld/loot_table/blocks/alchemy_table.json"));
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/data/potions_ld/worldgen/placed_feature/vitality_bush_placed.json"));

        // Verify all 3 Alchemy Station upgrades have placeable floor blockstates, grounded floor models (minY == 0), and loot tables
        for (String upg : new String[] { "speed_upgrade", "efficiency_upgrade", "fortune_upgrade" }) {
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/potions_ld/blockstates/" + upg + ".json"),
                "Missing upgrade blockstate: " + upg);
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/data/potions_ld/loot_table/blocks/" + upg + ".json"),
                "Missing upgrade block loot table: " + upg);
            try (var mIn = ModTemplateTest.class.getResourceAsStream("/assets/potions_ld/models/block/" + upg + "_floor.json")) {
                assertNotNull(mIn, "Missing grounded floor model for " + upg);
                JsonObject obj = JsonParser.parseString(new String(mIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                double minY = Double.MAX_VALUE;
                for (var el : obj.getAsJsonArray("elements")) {
                    var f = el.getAsJsonObject().getAsJsonArray("from");
                    var t = el.getAsJsonObject().getAsJsonArray("to");
                    minY = Math.min(minY, Math.min(f.get(1).getAsDouble(), t.get(1).getAsDouble()));
                }
                assertEquals(0.0, minY, 0.001, "Floor upgrade model must sit flush at y=0: " + upg);
            }
        }

        for (String lang : new String[] { "uk_ua", "en_us" }) {
            try (var langIn = ModTemplateTest.class.getResourceAsStream("/assets/potions_ld/lang/" + lang + ".json")) {
                assertNotNull(langIn, "Missing Potions_LD lang " + lang);
                JsonObject map = JsonParser.parseString(new String(langIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                assertTrue(map.has("itemGroup.potions_ld.potions_ld_group"), "Missing Potions_LD creative tab name in " + lang);
                assertTrue(map.has("block.potions_ld.alchemy_table"), "Missing alchemy_table in " + lang);
                assertTrue(map.has("item.potions_ld.healing_potion_1"), "Missing healing_potion_1 in " + lang);
            }
        }
    }

    @Test
    void fiveRpgVitalityBushTiersHaveUniqueMechanicsInfiniteVariantsZeroOverlapModelsAndWorldgen() throws Exception {
        net.ledok.potions_ld.vitality.RpgVitalityTier[] tiers = net.ledok.potions_ld.vitality.RpgVitalityTier.values();
        assertEquals(5, tiers.length);

        Set<String> ids = new HashSet<>();
        Set<net.ledok.potions_ld.vitality.RpgVitalityTier.VitalityMechanic> mechs = new HashSet<>();
        float prevChance = Float.MAX_VALUE;
        int prevPlacedRarity = 0;
        int prevCooldown = 0;

        String[] placedFiles = {
            "vitality_bush_placed",
            "vitality_bush_2_placed",
            "vitality_bush_3_placed",
            "vitality_bush_4_placed",
            "vitality_bush_5_placed"
        };

        for (int i = 0; i < tiers.length; i++) {
            var t = tiers[i];
            assertEquals(i + 1, t.tierLevel());
            assertSame(t, net.ledok.potions_ld.vitality.RpgVitalityTier.byId(t.id()));
            assertSame(t, net.ledok.potions_ld.vitality.RpgVitalityTier.byId(t.bushBlockId()));
            assertTrue(ids.add(t.bushBlockId()));
            assertTrue(ids.add(t.regeneratingBushBlockId()));
            assertTrue(ids.add(t.herbItemId()));
            assertTrue(ids.add(t.seedItemId()));
            assertTrue(mechs.add(t.mechanic()), "Duplicate vitality mechanic on " + t);
            assertTrue(t.defaultSpawnChance() < prevChance, "Higher rarity vitality bush must spawn less often: " + t);
            prevChance = t.defaultSpawnChance();
            assertTrue(t.regenCooldownTicks() > prevCooldown, "Higher tier vitality cooldown must increase: " + t);
            prevCooldown = t.regenCooldownTicks();

            try (var in = ModTemplateTest.class.getResourceAsStream(
                "/data/potions_ld/worldgen/placed_feature/" + placedFiles[i] + ".json"
            )) {
                assertNotNull(in, "Missing vitality placed_feature JSON: " + placedFiles[i]);
                String text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                int rarity = JsonParser.parseString(text).getAsJsonObject()
                    .getAsJsonArray("placement").get(0).getAsJsonObject().get("chance").getAsInt();
                assertTrue(rarity > prevPlacedRarity, "Expected strictly rarer placed_feature for " + t);
                prevPlacedRarity = rarity;
            }

            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/potions_ld/blockstates/" + t.bushBlockId() + ".json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/potions_ld/blockstates/" + t.regeneratingBushBlockId() + ".json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/potions_ld/models/item/" + t.bushBlockId() + ".json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/potions_ld/models/item/" + t.regeneratingBushBlockId() + ".json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/data/potions_ld/loot_table/blocks/" + t.bushBlockId() + ".json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/data/potions_ld/loot_table/blocks/" + t.regeneratingBushBlockId() + ".json"));

            for (String suffix : new String[] { "_stage0", "_stage1", "_stage2" }) {
                String path = "/assets/potions_ld/models/block/" + t.bushBlockId() + suffix + ".json";
                try (var modelIn = ModTemplateTest.class.getResourceAsStream(path)) {
                    assertNotNull(modelIn, "Missing vitality bush model " + path);
                    JsonObject obj = JsonParser.parseString(
                        new String(modelIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)
                    ).getAsJsonObject();
                    assertEquals("minecraft:block/cross", obj.get("parent").getAsString());
                    String crossTex = obj.getAsJsonObject("textures").get("cross").getAsString();
                    String texRel = crossTex.replace("potions_ld:", "/assets/potions_ld/textures/") + ".png";
                    assertNotNull(ModTemplateTest.class.getResourceAsStream(texRel), "Missing original bush texture " + texRel);
                }
            }
        }

        // Verify all 5 distinct harvesting mechanics deterministically!
        long seed = 42L;
        // 1. Tier I (BERRY_SEQUENCE): direct berry hit -> PERFECT, far miss -> MISS
        Vec3 t1Target = net.ledok.potions_ld.vitality.VitalityMinigameLogic.activeTargetLocal(
            net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_1, 0, seed);
        assertEquals(net.ledok.potions_ld.vitality.VitalityMinigameLogic.CutOutcome.PERFECT,
            net.ledok.potions_ld.vitality.VitalityMinigameLogic.evaluateCut(
                net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_1, 0, seed, 0f, false, t1Target));
        assertEquals(net.ledok.potions_ld.vitality.VitalityMinigameLogic.CutOutcome.MISS,
            net.ledok.potions_ld.vitality.VitalityMinigameLogic.evaluateCut(
                net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_1, 0, seed, 0f, false, t1Target.add(0.8, 0, 0)));

        // 2. Tier II (BREATHING_PULSE): open peak -> PERFECT, closed trough -> MISS
        Vec3 t2Target = net.ledok.potions_ld.vitality.VitalityMinigameLogic.activeTargetLocal(
            net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_2, 0, seed);
        float peakTick = (float) (Math.PI / (2.0 * 0.092));
        float closedTick = (float) (3.0 * Math.PI / (2.0 * 0.092));
        assertEquals(net.ledok.potions_ld.vitality.VitalityMinigameLogic.CutOutcome.PERFECT,
            net.ledok.potions_ld.vitality.VitalityMinigameLogic.evaluateCut(
                net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_2, 0, seed, peakTick, false, t2Target));
        assertEquals(net.ledok.potions_ld.vitality.VitalityMinigameLogic.CutOutcome.MISS,
            net.ledok.potions_ld.vitality.VitalityMinigameLogic.evaluateCut(
                net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_2, 0, seed, closedTick, false, t2Target));

        // 3. Tier III (BRAMBLE_DODGE): active target at peak pulse -> PERFECT, crimson bramble -> BRAMBLE_THORN
        Vec3 t3Target = net.ledok.potions_ld.vitality.VitalityMinigameLogic.activeTargetLocal(
            net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_3, 0, seed);
        Vec3 t3Thorn = net.ledok.potions_ld.vitality.VitalityMinigameLogic.brambleTrapLocals(
            net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_3, 0, seed, 0f).getFirst();
        float t3PeakTick = (float) (Math.PI / (2.0 * 0.11));
        assertEquals(net.ledok.potions_ld.vitality.VitalityMinigameLogic.CutOutcome.PERFECT,
            net.ledok.potions_ld.vitality.VitalityMinigameLogic.evaluateCut(
                net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_3, 0, seed, t3PeakTick, false, t3Target));
        assertEquals(net.ledok.potions_ld.vitality.VitalityMinigameLogic.CutOutcome.BRAMBLE_THORN,
            net.ledok.potions_ld.vitality.VitalityMinigameLogic.evaluateCut(
                net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_3, 0, seed, 0f, false, t3Thorn));

        // 4. Tier IV (ORBIT_BLOOM): aligned crown crossing at t=0 -> PERFECT, wide excursion -> MISS
        Vec3 t4Target = net.ledok.potions_ld.vitality.VitalityMinigameLogic.activeTargetLocal(
            net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_4, 0, seed);
        float t4FarTick = (float) (Math.PI / (2.0 * 0.078));
        assertEquals(net.ledok.potions_ld.vitality.VitalityMinigameLogic.CutOutcome.PERFECT,
            net.ledok.potions_ld.vitality.VitalityMinigameLogic.evaluateCut(
                net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_4, 0, seed, 0f, false, t4Target));
        assertEquals(net.ledok.potions_ld.vitality.VitalityMinigameLogic.CutOutcome.MISS,
            net.ledok.potions_ld.vitality.VitalityMinigameLogic.evaluateCut(
                net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_4, 0, seed, t4FarTick, false, t4Target));

        // 5. Tier V (STARBURST_GUARD): aligned crown -> PERFECT, flank void-bramble -> BRAMBLE_THORN, far phase -> MISS
        Vec3 t5Target = net.ledok.potions_ld.vitality.VitalityMinigameLogic.activeTargetLocal(
            net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_5, 0, seed);
        Vec3 t5Thorn = net.ledok.potions_ld.vitality.VitalityMinigameLogic.brambleTrapLocals(
            net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_5, 0, seed, 0f).getFirst();
        float t5FarTick = (float) (Math.PI / (2.0 * 0.088));
        assertEquals(net.ledok.potions_ld.vitality.VitalityMinigameLogic.CutOutcome.PERFECT,
            net.ledok.potions_ld.vitality.VitalityMinigameLogic.evaluateCut(
                net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_5, 0, seed, 0f, false, t5Target));
        assertEquals(net.ledok.potions_ld.vitality.VitalityMinigameLogic.CutOutcome.BRAMBLE_THORN,
            net.ledok.potions_ld.vitality.VitalityMinigameLogic.evaluateCut(
                net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_5, 0, seed, 0f, false, t5Thorn));
        assertEquals(net.ledok.potions_ld.vitality.VitalityMinigameLogic.CutOutcome.MISS,
            net.ledok.potions_ld.vitality.VitalityMinigameLogic.evaluateCut(
                net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_5, 0, seed, t5FarTick, false, t5Target));

        // 6. Drop scaling: exceptional Pristine + 1% seed roll vs Crushed with normal seed roll
        var pristine = net.ledok.potions_ld.vitality.VitalityMinigameLogic.computeDrops(
            net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_5, 7, 7, 0, false, 0.005f, 0.005);
        var crushed = net.ledok.potions_ld.vitality.VitalityMinigameLogic.computeDrops(
            net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_5, 7, 0, 5, false, 0.50f, 0.99);
        assertEquals(HerbQuality.PRISTINE, pristine.quality());
        assertEquals(4, pristine.herbCount());
        assertEquals(1, pristine.seedCount());
        assertEquals(HerbQuality.CRUSHED, crushed.quality());
        assertEquals(1, crushed.herbCount());
        assertEquals(0, crushed.seedCount());

        // 7. Verify translations for all 5 wild + 5 infinite regenerating Vitality Bushes
        for (String lang : new String[] { "uk_ua", "en_us" }) {
            try (var langIn = ModTemplateTest.class.getResourceAsStream("/assets/potions_ld/lang/" + lang + ".json")) {
                assertNotNull(langIn);
                JsonObject map = JsonParser.parseString(new String(langIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                for (var t : tiers) {
                    assertTrue(map.has("block.potions_ld." + t.bushBlockId()), "Missing wild bush name in " + lang);
                    assertTrue(map.has("block.potions_ld." + t.regeneratingBushBlockId()), "Missing regen bush name in " + lang);
                    assertTrue(map.has("tooltip.potions_ld.vitality_mechanic." + t.id()), "Missing mechanic tooltip in " + lang);
                }
            }
        }
    }

    @Test
    void decorBlocksHaveValidAssetsLootAndTranslations() throws Exception {
        var specs = com.example.mod_template.registry.ModDecorBlocks.specs();
        assertEquals(16, specs.length, "Expected 16 selected decorative blocks in RPG Decor tab");

        JsonObject enMap;
        JsonObject ukMap;
        try (var enIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/lang/en_us.json");
             var ukIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/lang/uk_ua.json")) {
            assertNotNull(enIn);
            assertNotNull(ukIn);
            enMap = JsonParser.parseString(new String(enIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            ukMap = JsonParser.parseString(new String(ukIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        }
        assertTrue(enMap.has("itemGroup.mod_template.rpg_decor"));
        assertTrue(ukMap.has("itemGroup.mod_template.rpg_decor"));

        for (var spec : specs) {
            String bid = spec.blockId();
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/" + bid + ".json"), "Missing blockstate " + bid);
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/" + bid + ".json"), "Missing block model " + bid);
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/" + bid + ".json"), "Missing item model " + bid);
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/data/mod_template/loot_table/blocks/" + bid + ".json"), "Missing loot table " + bid);
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/block/" + spec.textureName() + ".png"), "Missing texture " + spec.textureName());
            assertTrue(enMap.has("block.mod_template." + bid), "Missing en_us key for " + bid);
            assertTrue(ukMap.has("block.mod_template." + bid), "Missing uk_ua key for " + bid);
        }
    }

    @Test
    void jewelerTableAndUpgradesHaveValidModelsAndOneToOneTexels() throws Exception {
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/jeweler_table.json"));
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/jeweler_table.json"));
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/jeweler_table_item.json"));
        assertNotNull(ModTemplateTest.class.getResourceAsStream("/data/mod_template/loot_table/blocks/jeweler_table.json"));

        for (String tex : new String[] { "brass", "steel", "glass", "details" }) {
            try (var texIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/block/jeweler_" + tex + ".png")) {
                assertNotNull(texIn, "Missing jeweler texture " + tex);
                java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(texIn);
                assertNotNull(img);
                assertEquals(16, img.getWidth());
                assertEquals(16, img.getHeight());
            }
        }

        for (String part : new String[] { "left", "right" }) {
            try (var modelIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/jeweler_table_" + part + ".json")) {
                assertNotNull(modelIn, "Missing jeweler_table_" + part);
                JsonObject obj = JsonParser.parseString(new String(modelIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                var elements = obj.getAsJsonArray("elements");
                assertTrue(elements.size() >= 10, "Expected clean multi-part jeweler half: " + part);
                for (int i = 0; i < elements.size(); i++) {
                    JsonObject elObj = elements.get(i).getAsJsonObject();
                    var from = elObj.getAsJsonArray("from");
                    var to = elObj.getAsJsonArray("to");
                    double dx = to.get(0).getAsDouble() - from.get(0).getAsDouble();
                    double dy = to.get(1).getAsDouble() - from.get(1).getAsDouble();
                    double dz = to.get(2).getAsDouble() - from.get(2).getAsDouble();
                    JsonObject faces = elObj.getAsJsonObject("faces");
                    for (String key : faces.keySet()) {
                        var uv = faces.getAsJsonObject(key).getAsJsonArray("uv");
                        double uSpan = Math.abs(uv.get(2).getAsDouble() - uv.get(0).getAsDouble());
                        double vSpan = Math.abs(uv.get(3).getAsDouble() - uv.get(1).getAsDouble());
                        double fw = (key.equals("north") || key.equals("south")) ? dx : ((key.equals("east") || key.equals("west")) ? dz : dx);
                        double fh = (key.equals("north") || key.equals("south") || key.equals("east") || key.equals("west")) ? dy : dz;
                        assertEquals(fw, uSpan, 0.06, "Jeweler " + part + " face " + key + " must maintain 1:1 U texel density");
                        assertEquals(fh, vSpan, 0.06, "Jeweler " + part + " face " + key + " must maintain 1:1 V texel density");
                    }
                }
            }
        }

        for (var kind : com.example.mod_template.jeweler.JewelerUpgradeKind.values()) {
            String uid = kind.blockId();
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/" + uid + ".json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/" + uid + "_floor.json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/" + uid + "_mount.json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/" + uid + ".json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/data/mod_template/loot_table/blocks/" + uid + ".json"));
        }
    }

    @Test
    void singleBlockBoulderOreNodesHaveValidFullAndDepletedModels() throws Exception {
        for (var tier : com.example.mod_template.ore.RpgOreTier.values()) {
            String id = tier.id();
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/" + tier.nodeBlockId() + ".json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/" + tier.regeneratingNodeBlockId() + ".json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/" + tier.nodeBlockId() + ".json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/" + tier.regeneratingNodeBlockId() + ".json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/data/mod_template/loot_table/blocks/" + tier.nodeBlockId() + ".json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/data/mod_template/loot_table/blocks/" + tier.regeneratingNodeBlockId() + ".json"));
            for (String tex : new String[] { "shell", "chunk", "crystal" }) {
                try (var texIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/block/" + id + "_node_" + tex + ".png")) {
                    assertNotNull(texIn, "Missing node texture " + id + "_node_" + tex);
                    java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(texIn);
                    assertEquals(16, img.getWidth());
                    assertEquals(16, img.getHeight());
                }
            }
            for (String variant : new String[] { "full", "depleted" }) {
                try (var mIn = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/block/" + id + "_node_" + variant + ".json")) {
                    assertNotNull(mIn, "Missing " + id + "_node_" + variant);
                    JsonObject obj = JsonParser.parseString(new String(mIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                    var elements = obj.getAsJsonArray("elements");
                    assertTrue(elements.size() >= 20, "Expected sculpted 3D boulder node elements for " + id + "_" + variant);
                    for (int i = 0; i < elements.size(); i++) {
                        JsonObject faces = elements.get(i).getAsJsonObject().getAsJsonObject("faces");
                        assertEquals(6, faces.size(), "All 6 faces must be watertight on " + id + "_node_" + variant);
                    }
                }
            }
        }
    }

    @Test
    void blacksmithKcd2PacingHudAndEmiCodexTranslationsAreComplete() throws Exception {
        assertEquals(3, com.example.mod_template.smith.AnvilWork.WELD_HITS);
        // Verify all new Forged-Brass HUD, Rhythm Flow, Hearth thermal cue, and EMI cursor keys exist in both locales
        String[] requiredKeys = {
            "emi.mod_template.heat.cursor.cold",
            "emi.mod_template.heat.cursor.warm",
            "emi.mod_template.heat.cursor.ideal",
            "emi.mod_template.heat.cursor.hot",
            "emi.mod_template.heat.cursor.overheat",
            "hud.mod_template.stage_short.0",
            "hud.mod_template.stage_short.1",
            "hud.mod_template.stage_short.2",
            "hud.mod_template.stage_short.3",
            "hud.mod_template.stage_short.4",
            "hud.mod_template.stage_short.5",
            "hud.mod_template.inspect.barrel.water_label",
            "hud.mod_template.forge.step.forged",
            "hud.mod_template.forge.how.forged",
            "hud.mod_template.forge.step.equip_hammer",
            "hud.mod_template.forge.how.equip_hammer",
            "hud.mod_template.forge.rhythm_streak",
            "hud.mod_template.forge.rhythm_flow",
            "message.mod_template.forge.hearth_ready",
            "message.mod_template.forge.hearth_near_overheat",
            "message.mod_template.quench.reheat_warning",
            "hud.mod_template.inspect.anvil.legend_pending",
            "hud.mod_template.inspect.anvil.legend_warn",
            "hud.mod_template.inspect.anvil.sharpen_hint",
            "hud.mod_template.inspect.tool_rack",
            "hud.mod_template.inspect.tool_rack.hammer",
            "hud.mod_template.inspect.tool_rack.tongs",
            "hud.mod_template.inspect.tool_rack.present",
            "hud.mod_template.inspect.tool_rack.empty_slot",
            "hud.mod_template.inspect.tool_rack.hang",
            "hud.mod_template.inspect.tool_rack.take",
            "hud.mod_template.inspect.grindstone.resmelt",
            "message.mod_template.quench.step",
            "message.mod_template.quench.step_reheat",
            "message.mod_template.forge.missed_legend",
            "hud.mod_template.complexity.light",
            "hud.mod_template.complexity.standard",
            "hud.mod_template.complexity.heavy",
            "hud.mod_template.inspect.quench_dips",
            "hud.mod_template.forge.temper_stage.0",
            "hud.mod_template.forge.temper_stage.1",
            "hud.mod_template.forge.temper_stage.2",
            "hud.mod_template.forge.temper_stage.3",
            "hud.mod_template.forge.temper_stage.4",
            "hud.mod_template.forge.how.temper_rev"
        };
        for (String lang : new String[] { "uk_ua", "en_us" }) {
            try (var in = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/lang/" + lang + ".json")) {
                assertNotNull(in, "Missing lang file " + lang);
                JsonObject map = JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                for (String key : requiredKeys) {
                    assertTrue(map.has(key) && !map.get(key).getAsString().isBlank(),
                        "Missing translation key " + key + " in " + lang);
                }
            }
        }
    }

    @Test
    void blacksmithStationRecipesTongsHeatModelsAndStarMultipliersAreValid() throws Exception {
        // 1. All 6 core blacksmith stations & tools must have valid Survival crafting recipes with distinct patterns
        String[] recipes = {
            "forge_hammer", "heavy_forge_hammer", "forge_tongs", "forge_anvil", "forge_hearth", "quench_barrel", "forge_tool_rack"
        };
        Set<String> signatures = new HashSet<>();
        for (String id : recipes) {
            try (var in = ModTemplateTest.class.getResourceAsStream("/data/mod_template/recipe/" + id + ".json")) {
                assertNotNull(in, "Missing Survival crafting recipe for mod_template:" + id);
                JsonObject obj = JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                assertEquals("minecraft:crafting_shaped", obj.get("type").getAsString());
                assertEquals("mod_template:" + id, obj.getAsJsonObject("result").get("id").getAsString());
                String pattern = obj.getAsJsonArray("pattern").toString();
                assertTrue(signatures.add(pattern + obj.getAsJsonObject("key").toString()),
                    "Duplicate crafting recipe pattern for " + id);
            }
        }

        // 2. Cold tongs models must use dark forged steel (#iron), while hot variants glow (#hot)
        for (String cold : new String[] { "forge_tongs", "forge_tongs_holding" }) {
            try (var in = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/" + cold + ".json")) {
                assertNotNull(in, "Missing cold tongs model: " + cold);
                JsonObject obj = JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                var jaw0 = obj.getAsJsonArray("elements").get(0).getAsJsonObject();
                assertTrue(jaw0.get("shade").getAsBoolean(), cold + " jaw must be shaded cold steel");
                assertEquals("#iron", jaw0.getAsJsonObject("faces").getAsJsonObject("north").get("texture").getAsString());
            }
        }
        for (String hot : new String[] { "forge_tongs_hot", "forge_tongs_holding_hot" }) {
            try (var in = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/" + hot + ".json")) {
                assertNotNull(in, "Missing hot tongs model: " + hot);
                JsonObject obj = JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                var jaw0 = obj.getAsJsonArray("elements").get(0).getAsJsonObject();
                assertFalse(jaw0.get("shade").getAsBoolean(), hot + " jaw must glow unshaded");
                assertEquals("#hot", jaw0.getAsJsonObject("faces").getAsJsonObject("north").get("texture").getAsString());
                assertFalse(obj.has("overrides"), hot + " variant must not declare recursive overrides");
            }
        }

        // 3. Verify star multipliers match player-facing documentation (+8%/+18%/+30%/+50%)
        assertEquals(0.95, com.example.mod_template.smith.ForgeWork.multiplier(0), 1e-6);
        assertEquals(1.08, com.example.mod_template.smith.ForgeWork.multiplier(1), 1e-6);
        assertEquals(1.18, com.example.mod_template.smith.ForgeWork.multiplier(2), 1e-6);
        assertEquals(1.30, com.example.mod_template.smith.ForgeWork.multiplier(3), 1e-6);
        assertEquals(1.50, com.example.mod_template.smith.ForgeWork.multiplier(4), 1e-6);

        // 4. Item-specific forging complexity, multi-stage tempering, multi-dip quench & skill-driven Legendary rules
        assertEquals(com.example.mod_template.smith.ForgeWork.ItemComplexity.LIGHT,
            com.example.mod_template.smith.ForgeWork.complexityOf("iron_dagger", "weapon", 2, 0));
        assertEquals(com.example.mod_template.smith.ForgeWork.ItemComplexity.STANDARD,
            com.example.mod_template.smith.ForgeWork.complexityOf("iron_spear", "weapon", 3, 0));
        assertEquals(com.example.mod_template.smith.ForgeWork.ItemComplexity.HEAVY,
            com.example.mod_template.smith.ForgeWork.complexityOf("iron_claymore", "weapon", 4, 0));
        assertEquals(com.example.mod_template.smith.ForgeWork.ItemComplexity.HEAVY,
            com.example.mod_template.smith.ForgeWork.complexityOf("paladin_chestplate", "armor", 6, 0));

        assertEquals(3, com.example.mod_template.smith.ForgeWork.temperingStagesFor(2, 1));
        assertEquals(3, com.example.mod_template.smith.ForgeWork.temperingStagesFor(2, 2));
        assertEquals(4, com.example.mod_template.smith.ForgeWork.temperingStagesFor(2, 3));
        assertEquals(6, com.example.mod_template.smith.ForgeWork.temperingStagesFor(5, 3));
        assertEquals(4, com.example.mod_template.smith.ForgeWork.temperingStagesFor(2, 2, 3.6f));
        assertEquals(7, com.example.mod_template.smith.ForgeWork.temperingStagesFor(5, 3, 4.0f));

        // Single crisp plunge quench (water minigame & multi-dip spam removed)
        assertEquals(1, com.example.mod_template.smith.ForgeWork.quenchDipsFor(2, 1));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.quenchDipsFor(2, 2));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.quenchDipsFor(2, 3));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.quenchDipsFor(4, 3));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.quenchDipsFor(5, 3));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.quenchDipsFor(2, 2, 3.6f));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.quenchDipsFor(5, 3, 4.0f));

        // Material-star difficulty progression: plain/2★ -> 0, mixed 3★/4★ -> intermediate, full 4★ Legendary -> 1.0
        assertEquals(0f, com.example.mod_template.smith.ForgeWork.materialDifficulty(2.0f, 2), 1e-6f);
        float diffMix3 = com.example.mod_template.smith.ForgeWork.materialDifficulty(2.5f, 3);
        float diffMix4 = com.example.mod_template.smith.ForgeWork.materialDifficulty(2.8f, 4);
        float diffLeg4 = com.example.mod_template.smith.ForgeWork.materialDifficulty(4.0f, 4);
        assertTrue(diffMix3 > 0.25f && diffMix3 < diffMix4 && diffMix4 < diffLeg4 && Math.abs(diffLeg4 - 1.0f) < 1e-6f,
            "Expected monotonic materialDifficulty: " + diffMix3 + " < " + diffMix4 + " < " + diffLeg4);

        // Final Blacksmith overhaul: 5 elemental hearth flames, tier-gradated flame sequences & per-craft calibration
        assertEquals(5, com.example.mod_template.forge.ForgeFlame.values().length);
        assertTrue(com.example.mod_template.forge.ForgeFlame.COAL.maxBlastTempC()
            < com.example.mod_template.forge.ForgeFlame.SOUL.maxBlastTempC());
        assertTrue(com.example.mod_template.forge.ForgeFlame.SOUL.maxBlastTempC()
            < com.example.mod_template.forge.ForgeFlame.AMETHYST.maxBlastTempC());
        assertTrue(com.example.mod_template.forge.ForgeFlame.AMETHYST.maxBlastTempC()
            < com.example.mod_template.forge.ForgeFlame.BLAZE.maxBlastTempC());
        assertTrue(com.example.mod_template.forge.ForgeFlame.BLAZE.maxBlastTempC()
            < com.example.mod_template.forge.ForgeFlame.DRAGON.maxBlastTempC());
        assertEquals(6, com.example.mod_template.smith.ForgeWork.strikesFor(2, 1));
        assertEquals(12, com.example.mod_template.smith.ForgeWork.strikesFor(5, 3));
        // Clean tier gradation with multi-stage forge → mid-quench → reheat loops (starter dagger stays 1 snappy cycle!)
        var seqT2Light = com.example.mod_template.smith.ForgeWork.flameSequence(2, 1, 0, "iron_dagger");
        assertArrayEquals(new com.example.mod_template.forge.ForgeFlame[] {
            com.example.mod_template.forge.ForgeFlame.COAL
        }, seqT2Light);
        var seqT2 = com.example.mod_template.smith.ForgeWork.flameSequence(2, 2, 5, "iron_sword");
        assertArrayEquals(new com.example.mod_template.forge.ForgeFlame[] {
            com.example.mod_template.forge.ForgeFlame.COAL,
            com.example.mod_template.forge.ForgeFlame.COAL
        }, seqT2);
        var seqT3 = com.example.mod_template.smith.ForgeWork.flameSequence(3, 2, 25, "diamond_sword");
        assertArrayEquals(new com.example.mod_template.forge.ForgeFlame[] {
            com.example.mod_template.forge.ForgeFlame.COAL,
            com.example.mod_template.forge.ForgeFlame.SOUL
        }, seqT3);
        var seqT4 = com.example.mod_template.smith.ForgeWork.flameSequence(4, 2, 45, "netherite_sword");
        assertArrayEquals(new com.example.mod_template.forge.ForgeFlame[] {
            com.example.mod_template.forge.ForgeFlame.COAL,
            com.example.mod_template.forge.ForgeFlame.SOUL,
            com.example.mod_template.forge.ForgeFlame.AMETHYST
        }, seqT4);
        var seqT5Mid = com.example.mod_template.smith.ForgeWork.flameSequence(5, 2, 65, "astralite_sword");
        assertArrayEquals(new com.example.mod_template.forge.ForgeFlame[] {
            com.example.mod_template.forge.ForgeFlame.COAL,
            com.example.mod_template.forge.ForgeFlame.AMETHYST,
            com.example.mod_template.forge.ForgeFlame.BLAZE
        }, seqT5Mid);
        var seqT5Boss = com.example.mod_template.smith.ForgeWork.flameSequence(5, 3, 85, "draconite_claymore");
        assertArrayEquals(new com.example.mod_template.forge.ForgeFlame[] {
            com.example.mod_template.forge.ForgeFlame.COAL,
            com.example.mod_template.forge.ForgeFlame.AMETHYST,
            com.example.mod_template.forge.ForgeFlame.BLAZE,
            com.example.mod_template.forge.ForgeFlame.DRAGON
        }, seqT5Boss);
        // Mid-forge quench is 1 crisp plunge (no water minigame); Legendaries (★★★★) are genuinely rare & earned!
        assertEquals(1, com.example.mod_template.smith.ForgeWork.midQuenchDipsFor(2, 2, 0, 2.0f));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.midQuenchDipsFor(4, 2, 1, 2.0f));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.midQuenchDipsFor(5, 3, 0, 4.0f));
        assertEquals(0f, com.example.mod_template.smith.ForgeWork.legendTriggerChance(0.89f, true), 1e-6f);
        assertEquals(0.22f, com.example.mod_template.smith.ForgeWork.legendTriggerChance(0.90f, false), 1e-4f);
        assertEquals(0.50f, com.example.mod_template.smith.ForgeWork.legendTriggerChance(1.00f, false), 1e-4f);
        assertEquals(0.60f, com.example.mod_template.smith.ForgeWork.legendTriggerChance(1.00f, true), 1e-4f);
        // Honest starCap: plain unstarred (1.0) -> ★; graded 2.0 -> ★★; mixed 3.5 -> ★★★ (NOT 4★!); pure >=3.85 -> ★★★★
        assertEquals(1, com.example.mod_template.smith.ForgeWork.starCap(
            new com.example.mod_template.smith.ForgeWork.Work(net.minecraft.resources.ResourceLocation.withDefaultNamespace("iron_sword"),
                null, 8, 8, 8f, 1.0f, true, null)));
        assertEquals(3, com.example.mod_template.smith.ForgeWork.starCap(
            new com.example.mod_template.smith.ForgeWork.Work(net.minecraft.resources.ResourceLocation.withDefaultNamespace("iron_sword"),
                null, 8, 8, 8f, 3.55f, true, null)));
        assertEquals(4, com.example.mod_template.smith.ForgeWork.starCap(
            new com.example.mod_template.smith.ForgeWork.Work(net.minecraft.resources.ResourceLocation.withDefaultNamespace("iron_sword"),
                null, 8, 8, 8f, 3.90f, true, null)));
        assertFalse(com.example.mod_template.smith.ForgeWork.requiresHeavyHammer("iron_dagger", "weapon", 2));
        assertFalse(com.example.mod_template.smith.ForgeWork.requiresHeavyHammer("iron_sword", "weapon", 2));
        assertTrue(com.example.mod_template.smith.ForgeWork.requiresHeavyHammer("iron_claymore", "weapon", 2));
        assertTrue(com.example.mod_template.smith.ForgeWork.requiresHeavyHammer("paladin_chestplate", "armor", 3));
        assertTrue(com.example.mod_template.smith.ForgeWork.requiresHeavyHammer("iron_kite_shield", "shield", 2));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.requiredForce("iron_dagger", "weapon", 1));
        assertEquals(3, com.example.mod_template.smith.ForgeWork.requiredForce("iron_claymore", "weapon", 3));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.requiredBalance("iron_dagger", "weapon", 2));
        assertEquals(3, com.example.mod_template.smith.ForgeWork.requiredBalance("iron_claymore", "weapon", 2));
        assertTrue(com.example.mod_template.forge.ForgeMetalLogic.STATION_REACH <= 3.5);

        // The HUD and the server apply the same material and overheat limits.
        assertEquals(1, com.example.mod_template.smith.ForgeWork.remainingStarCap(1.49f, 0));
        assertEquals(2, com.example.mod_template.smith.ForgeWork.remainingStarCap(1.5f, 0));
        assertEquals(3, com.example.mod_template.smith.ForgeWork.remainingStarCap(2.5f, 0));
        assertEquals(3, com.example.mod_template.smith.ForgeWork.remainingStarCap(3.84f, 0));
        assertEquals(4, com.example.mod_template.smith.ForgeWork.remainingStarCap(3.85f, 0));
        assertEquals(3, com.example.mod_template.smith.ForgeWork.remainingStarCap(4, 0.15f));
        assertEquals(2, com.example.mod_template.smith.ForgeWork.remainingStarCap(4, 0.45f));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.remainingStarCap(4, 0.85f));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.remainingStarCap(1, 0.15f));
        assertEquals(4, com.example.mod_template.smith.ForgeWork.rollStars(0.90f, 4, -2.5));
        assertTrue(com.example.mod_template.smith.ForgeWork.rollStars(0.75f, 4, 3.0) <= 3);
        assertEquals(1, com.example.mod_template.smith.ForgeWork.rollStars(0.0f, 4, 0.0));

        // 4b. Datapack flame aliases & SmithData dual legendary chat toggles + variety / first-craft ×2 XP
        assertEquals(com.example.mod_template.forge.ForgeFlame.BLAZE, com.example.mod_template.forge.ForgeFlame.tryParse("magma"));
        assertEquals(com.example.mod_template.forge.ForgeFlame.DRAGON, com.example.mod_template.forge.ForgeFlame.tryParse("DRAGON"));
        assertNull(com.example.mod_template.forge.ForgeFlame.tryParse("nonexistent_flame"));
        com.example.mod_template.smith.SmithData sd = new com.example.mod_template.smith.SmithData();
        assertTrue(sd.announceOwn());
        assertTrue(sd.receiveLegendChat());
        sd.setAnnounceOwn(false);
        assertFalse(sd.announceOwn());
        assertTrue(sd.receiveLegendChat());
        sd.setReceiveLegendChat(false);
        assertFalse(sd.receiveLegendChat());
        var rSword = net.minecraft.resources.ResourceLocation.withDefaultNamespace("iron_sword");
        var rAxe = net.minecraft.resources.ResourceLocation.withDefaultNamespace("iron_axe");
        var m1 = sd.recordForgedRecipe(rSword);
        assertTrue(m1.firstTime());
        assertEquals(0, m1.recentMatches());
        assertEquals(1, m1.totalUnique());
        assertEquals(2.0f, com.example.mod_template.smith.SmithData.varietyMultiplier(m1.firstTime(), m1.recentMatches()), 1e-4f);
        var m2 = sd.recordForgedRecipe(rSword);
        assertFalse(m2.firstTime());
        assertEquals(1, m2.recentMatches());
        assertEquals(0.75f, com.example.mod_template.smith.SmithData.varietyMultiplier(m2.firstTime(), m2.recentMatches()), 1e-4f);
        var m3 = sd.recordForgedRecipe(rSword);
        assertEquals(2, m3.recentMatches());
        assertEquals(0.55f, com.example.mod_template.smith.SmithData.varietyMultiplier(m3.firstTime(), m3.recentMatches()), 1e-4f);
        var m4 = sd.recordForgedRecipe(rAxe);
        assertTrue(m4.firstTime());
        assertEquals(2, m4.totalUnique());
        assertEquals(2.0f, com.example.mod_template.smith.SmithData.varietyMultiplier(m4.firstTime(), m4.recentMatches()), 1e-4f);

        // 5. Hot-weld preheat thresholds & translation keys for mandatory sharpen/oil + in-world minigames
        assertTrue(com.example.mod_template.smith.ForgeWork.WELD_COOL_FACTOR > 0.2f
            && com.example.mod_template.smith.ForgeWork.WELD_COOL_FACTOR < 0.7f);
        int defaultWeld = com.example.mod_template.smith.ForgeWork.minWeldTempC(null);
        assertTrue(defaultWeld >= 360 && defaultWeld <= 560);
        String[] requiredKeys = {
            "item.mod_template.forge_blank.sharpen", "item.mod_template.forge_blank.oil",
            "tooltip.mod_template.forge_blank.sharpen", "tooltip.mod_template.forge_blank.oil",
            "message.mod_template.anvil.weld_cold", "message.mod_template.anvil.blank_ready_hot",
            "message.mod_template.anvil.needs_sharpen", "message.mod_template.anvil.needs_oil",
            "message.mod_template.quench.sharpen", "message.mod_template.quench.oil",
            "message.mod_template.sharpen.next_oil", "message.mod_template.oil.finalized",
            "message.mod_template.oil.finalized_rough",
            "hud.mod_template.smith_game.mandatory", "hud.mod_template.smith_game.final",
            "hud.mod_template.smith_game.cancelled",
            "hud.mod_template.sharpen.title", "hud.mod_template.sharpen.how",
            "hud.mod_template.sharpen.zone.0", "hud.mod_template.sharpen.zone.4",
            "hud.mod_template.oil.title", "hud.mod_template.oil.how",
            "hud.mod_template.oil.cue.rub", "hud.mod_template.oil.cue.redip",
            "hud.mod_template.inlay.title", "hud.mod_template.inlay.how",
            "hud.mod_template.inspect.anvil.weld_cold", "hud.mod_template.inspect.anvil.needs_sharpen",
            "hud.mod_template.inspect.anvil.needs_oil", "hud.mod_template.inspect.grindstone.mandatory",
            "hud.mod_template.inspect.tongs.weld_ready", "hud.mod_template.inspect.tongs.weld_heat",
            "emi.mod_template.heat.weld_line",
            "flame.mod_template.soul", "flame.mod_template.amethyst", "flame.mod_template.blaze", "flame.mod_template.dragon",
            "spec.mod_template.force.1", "spec.mod_template.force.3", "spec.mod_template.balance.1", "spec.mod_template.balance.3",
            "message.mod_template.forge.too_far", "message.mod_template.forge.wrong_flame",
            "message.mod_template.forge.wrong_spec", "message.mod_template.forge.cycle_done",
            "message.mod_template.hearth.infused", "message.mod_template.hearth.infused_lit",
            "message.mod_template.anvil.cal_force", "message.mod_template.anvil.cal_balance",
            "hud.mod_template.forge.temper_stage.5", "hud.mod_template.forge.cycle_name.0", "hud.mod_template.forge.cycle_name.4",
            "emi.mod_template.flames.title", "emi.mod_template.forging.summary_specs", "emi.mod_template.forging.summary_flips_v2",
            "message.mod_template.hearth.inserted_wrong_flame",
            "hud.mod_template.inspect.hearth.wrong_flame_src", "hud.mod_template.inspect.anvil.need_flame_src",
            "emi.mod_template.badge.reach", "emi.mod_template.scene.hint",
            "emi.mod_template.key.rmb", "emi.mod_template.key.hold_lmb", "emi.mod_template.key.shift_rmb",
            "emi.mod_template.chap_short.heat", "emi.mod_template.chap_short.forge",
            "emi.mod_template.step.heat.0", "emi.mod_template.step.forge.2", "emi.mod_template.note.forge",
            "emi.mod_template.flames.btn", "emi.mod_template.flames.tier.4", "emi.mod_template.flames.short.1",
            "emi.mod_template.forging.mats_legend", "emi.mod_template.forging.flames_lbl", "emi.mod_template.chip_lbl.blank",
            "message.mod_template.hearth.fuel_bottom_only", "message.mod_template.hearth.flame_top_only",
            "message.mod_template.hearth.need_coal", "message.mod_template.hearth.infused_need_coal",
            "message.mod_template.hearth.already_infused",
            "hud.mod_template.inspect.hearth.aim_top", "hud.mod_template.inspect.hearth.aim_bottom",
            "hud.mod_template.inspect.hearth.bottom_hint",
            "message.mod_template.anvil.ready_quench", "message.mod_template.anvil.legend_bare_guard",
            "message.mod_template.anvil.quench_bare_guard", "hud.mod_template.forge.step.next_cycle",
            "hud.mod_template.forge.how.next_cycle", "hud.mod_template.forge.how.cold_flame",
            "hud.mod_template.inspect.anvil.strike_temper",
            "emi.mod_template.flames.alt_soul", "emi.mod_template.flames.alt_dragon",
            "hud.mod_template.forge.temper_stage.6", "hud.mod_template.inspect.anvil.legend_hard",
            "tooltip.mod_template.forge_blank.alloy_stars", "tooltip.mod_template.forge_blank.legend_challenge",
            "hud.mod_template.inspect.anvil.alloy_stars",
            "emi.mod_template.forging.open_guide", "emi.mod_template.forging.spec_force_how",
            "emi.mod_template.forging.spec_bal_how", "emi.mod_template.forging.flames_more",
            "emi.mod_template.step.blank.3", "emi.mod_template.step.forge.4", "emi.mod_template.step.utility.3",
            "emi.mod_template.dia.hearth_top", "emi.mod_template.dia.hearth_bot",
            "emi.mod_template.dia.anvil_center", "emi.mod_template.dia.anvil_horn",
            "emi.mod_template.dia.tiers_rule",
            "message.mod_template.forge.wrong_hammer", "hud.mod_template.forge.hammer_light",
            "hud.mod_template.forge.hammer_heavy", "hud.mod_template.inspect.anvil.req_hammer",
            "tooltip.mod_template.forge_blank.req_hammer", "emi.mod_template.forging.hammer_lbl",
            "emi.mod_template.dia.hammer_light_card", "emi.mod_template.dia.hammer_heavy_card",
            "message.mod_template.forge.cycle_reheat", "message.mod_template.forge.first_craft",
            "message.mod_template.forge.repeat_hint",
            "chat.mod_template.legend.forged", "chat.mod_template.legend.private",
            "chat.mod_template.legend.btn_mute", "chat.mod_template.legend.btn_hide_own",
            "command.mod_template.smith.header", "command.mod_template.smith.mastery_line",
            "emi.mod_template.forging.variety_rule", "emi.mod_template.vis.skipped",
            "emi.mod_template.vis.grind_only", "emi.mod_template.vis.direct_done"
        };
        for (String lang : new String[] { "uk_ua", "en_us" }) {
            try (var in = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/lang/" + lang + ".json")) {
                assertNotNull(in, "Missing lang file: " + lang);
                JsonObject obj = JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                for (String k : requiredKeys) {
                    assertTrue(obj.has(k) && !obj.get(k).getAsString().isBlank(),
                        "Missing translation key " + k + " in " + lang + ".json");
                }
            }
        }

        // 6. Validate all forging recipe JSON files on disk: well-formed, no duplicate results, ZERO ingredient collisions,
        // ZERO smithing templates/upgrades, ZERO base upgrade chains, and strict tier -> RPG alloy progression!
        java.nio.file.Path forgingDir = java.nio.file.Path.of("src/main/resources/data/mod_template/recipe/forging");
        assertTrue(java.nio.file.Files.isDirectory(forgingDir), "Missing forging recipe directory");
        assertFalse(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/data/mod_template/forging")),
            "Built-in forging recipes belong in recipe/forging (the old folder is for third-party data packs)");
        assertBookRecipes(forgingDir, "mod_template:forging");
        java.util.Set<String> seenResults = new java.util.HashSet<>();
        java.util.Map<String, String> seenSignatures = new java.util.HashMap<>();
        java.util.Set<String> plainMetals = java.util.Set.of(
            "minecraft:iron_ingot", "minecraft:gold_ingot", "minecraft:copper_ingot", "minecraft:netherite_ingot");
        try (var stream = java.nio.file.Files.list(forgingDir)) {
            for (java.nio.file.Path p : stream.filter(f -> f.toString().endsWith(".json")).toList()) {
                JsonObject r = JsonParser.parseString(java.nio.file.Files.readString(p, java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                String res = r.get("result").getAsString();
                assertTrue(seenResults.add(res), "Duplicate forging recipe result: " + res + " in " + p.getFileName());
                assertFalse(r.has("base"), "Standalone forging recipe must not have base upgrade chain: " + p.getFileName());
                assertTrue(r.get("tier").getAsInt() >= 1 && r.get("tier").getAsInt() <= 5, "Invalid tier in " + p.getFileName());
                int lvl = r.get("level").getAsInt();
                assertTrue(lvl >= 0 && lvl <= 100, "Invalid level in " + p.getFileName());
                String kind = r.get("kind").getAsString();
                assertTrue("weapon".equals(kind) || "armor".equals(kind) || "shield".equals(kind),
                    "Invalid kind in " + p.getFileName() + ": " + kind);
                JsonObject metal = r.getAsJsonObject("metal");
                assertNotNull(metal, "Missing metal object in " + p.getFileName());
                int metalCnt = metal.get("count").getAsInt();
                assertTrue(metalCnt >= 1, "Invalid metal count in " + p.getFileName());
                String metalItem = metal.get("item").getAsString();
                assertFalse(metalItem.isBlank(), "Blank metal item in " + p.getFileName());
                String expectedAlloy = lvl < 20 ? "mod_template:sunbrass_ingot"
                    : lvl < 40 ? "mod_template:glacite_ingot"
                    : lvl < 60 ? "mod_template:verdantite_ingot"
                    : lvl < 80 ? "mod_template:astralite_ingot"
                    : "mod_template:draconite_ingot";
                if (metalItem.startsWith("mod_template:") && metalItem.endsWith("_ingot")) {
                    assertEquals(expectedAlloy, metalItem,
                        "Out-of-tier RPG metal in " + p.getFileName() + " (lvl " + lvl + ")");
                }
                java.util.TreeMap<String, Integer> bag = new java.util.TreeMap<>();
                bag.merge(metalItem, metalCnt, Integer::sum);
                if (plainMetals.contains(metalItem)) {
                    bag.merge(expectedAlloy, Math.max(1, (metalCnt + 3) / 4), Integer::sum);
                }
                if (r.has("parts")) {
                    for (var pe : r.getAsJsonArray("parts")) {
                        JsonObject po = pe.getAsJsonObject();
                        String it = po.has("item") ? po.get("item").getAsString() : "#" + po.get("tag").getAsString();
                        String low = it.toLowerCase(java.util.Locale.ROOT);
                        if (!low.startsWith("mod_template:")) {
                            assertFalse(low.contains("template") || low.contains("upgrade"),
                                "Forbidden template/upgrade part " + it + " in " + p.getFileName());
                        }
                        bag.merge(it, po.get("count").getAsInt(), Integer::sum);
                    }
                }
                String sig = bag.toString();
                String prev = seenSignatures.putIfAbsent(sig, res);
                assertNull(prev, "Colliding forging ingredient multiset between " + prev + " and " + res + ": " + sig);
            }
        }
        assertTrue(seenResults.size() >= 450, "Expected comprehensive RPG forging coverage (>=450), got " + seenResults.size());
        for (String expected : new String[] {
            "arsenal:unique_sickle_2", "arsenal:unique_claymore_1", "arsenal:unique_shield_1",
            "paladins:iron_claymore", "minecraft:iron_sword", "minecraft:diamond_chestplate",
            "eternal_starlight:deepsilver_sword", "lne_archers:ender_dragon_bow", "farmersdelight:iron_knife"
        }) {
            assertTrue(seenResults.contains(expected), "Missing expected forging recipe for " + expected);
        }

        // 6b. Jewelcraft recipes: real recipes of their own type, unique results, every unique jewel of the pack
        // (Jewelry, Additional RPG Jewelry) made with a cut gem so its stars follow the gem; relics stay out.
        java.nio.file.Path jewelDir = java.nio.file.Path.of("src/main/resources/data/mod_template/recipe/jewelcraft");
        assertBookRecipes(jewelDir, "mod_template:jewelcraft");
        java.util.Set<String> jewelResults = new java.util.HashSet<>();
        try (var stream = java.nio.file.Files.list(jewelDir)) {
            for (java.nio.file.Path p : stream.filter(f -> f.toString().endsWith(".json")).toList()) {
                JsonObject r = JsonParser.parseString(java.nio.file.Files.readString(p, java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                String res = r.get("result").getAsString();
                assertTrue(jewelResults.add(res), "Duplicate jewelcraft result: " + res);
                assertFalse(seenResults.contains(res), "Made both by the smith and the jeweler: " + res);
                assertFalse(res.startsWith("relics:") || res.startsWith("morerelics:") || res.contains("figurine"),
                    "Relics are not the jeweler's: " + res);
                assertFalse(res.startsWith("witcher_rpg:") || r.toString().contains("witcher_rpg:"),
                    "witcher_rpg is not in the pack: " + p.getFileName());
                String kind = r.get("kind").getAsString();
                assertTrue(java.util.Set.of("wand", "staff", "instrument", "ring", "necklace", "crown").contains(kind),
                    "Invalid jewelcraft kind in " + p.getFileName() + ": " + kind);
                int parts = r.has("parts") ? r.getAsJsonArray("parts").size() : 0;
                assertTrue(parts <= 6, "More parts than the editor and the table show in " + p.getFileName());
                if (res.contains(":unique_") || res.contains("vampire_")) {
                    assertTrue(r.toString().contains("#mod_template:cut_gems"), "A unique jewel needs a cut gem: " + res);
                    assertEquals(5, r.get("tier").getAsInt(), "Unique jewels are tier 5: " + res);
                }
            }
        }
        for (String expected : new String[] {
            "jewelry:unique_fire_ring", "jewelry:unique_tank_necklace", "additional_rpg_jewelry:vampire_ring",
            "additional_rpg_jewelry:unique_witcher_necklace", "additional_rpg_jewelry:steel_jade_ring",
            "aquamirae:abyssal_tiara", "friendsandfoes:wildfire_crown", "soulsweapons:moonstone_ring"
        }) {
            assertTrue(jewelResults.contains(expected), "Missing expected jewelcraft recipe for " + expected);
        }
        assertEquals(36, jewelResults.stream().filter(s -> s.contains(":unique_") || s.contains("vampire_")).count(),
            "Every unique jewel of Jewelry and Additional RPG Jewelry");

        // 7. Unified Material + Minigame Quality Law across professions (non-blue materials NEVER produce Blue ★★★!)
        assertEquals(net.minecraft.ChatFormatting.AQUA, com.example.mod_template.mining.OreQuality.SELECT.color());
        assertEquals(net.minecraft.ChatFormatting.AQUA, com.example.mod_template.herb.HerbQuality.CHOICE.color());
        assertEquals(2, com.example.mod_template.smith.ForgeWork.rollStars(1.0f, 2, 0.0));
        assertEquals(1, com.example.mod_template.smith.ForgeWork.rollStars(0.2f, 2, 0.0));
        assertEquals(3, com.example.mod_template.smith.ForgeWork.rollStars(0.9f, 3, 0.0));
        assertEquals(2, com.example.mod_template.smith.ForgeWork.rollStars(0.55f, 3, 0.0));
        assertEquals(com.example.mod_template.alchemy.PotionGrade.PLAIN,
            com.example.mod_template.alchemy.Alchemy.batchGrade(1, 3, com.example.mod_template.alchemy.Alchemy.Brewer.NONE,
                net.minecraft.util.RandomSource.create(42)));
        assertEquals(com.example.mod_template.alchemy.PotionGrade.CLEAR,
            com.example.mod_template.alchemy.Alchemy.batchGrade(2, 3, com.example.mod_template.alchemy.Alchemy.Brewer.NONE,
                net.minecraft.util.RandomSource.create(42)));
    }

    @Test
    void minerOverhaulCrucibleAssetsQualityPerksAndWorldgenAreConsistent() throws Exception {
        // 1. Crucible Smelter blockstate, 3D models, recipe, loot table, pickaxe tag, and 4x 16x16 PNGs
        String[] jsonAssets = {
            "/assets/mod_template/blockstates/crucible_smelter.json",
            "/assets/mod_template/models/block/crucible_smelter.json",
            "/assets/mod_template/models/block/crucible_smelter_lit.json",
            "/assets/mod_template/models/item/crucible_smelter.json",
            "/data/mod_template/recipe/crucible_smelter.json",
            "/data/mod_template/loot_table/blocks/crucible_smelter.json"
        };
        for (String res : jsonAssets) {
            try (var in = ModTemplateTest.class.getResourceAsStream(res)) {
                assertNotNull(in, "Missing Crucible Smelter asset: " + res);
                assertNotNull(JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)));
            }
        }
        try (var in = ModTemplateTest.class.getResourceAsStream("/data/minecraft/tags/block/mineable/pickaxe.json")) {
            assertNotNull(in);
            assertTrue(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).contains("mod_template:crucible_smelter"));
        }

        // 2. Verify all 4 Crucible Smelter block textures + 12 redrawn Miner item sprites are crisp 16x16 PNGs
        String[] pngs = {
            "/assets/mod_template/textures/block/crucible_smelter_side.png",
            "/assets/mod_template/textures/block/crucible_smelter_front.png",
            "/assets/mod_template/textures/block/crucible_smelter_front_lit.png",
            "/assets/mod_template/textures/block/crucible_smelter_top.png",
            "/assets/mod_template/textures/item/gold_pan.png",
            "/assets/mod_template/textures/item/raw_sunbrass.png",
            "/assets/mod_template/textures/item/sunbrass_core.png",
            "/assets/mod_template/textures/item/glacite_shard.png",
            "/assets/mod_template/textures/item/glacite_heart.png",
            "/assets/mod_template/textures/item/verdantite_chunk.png",
            "/assets/mod_template/textures/item/verdantite_gem.png",
            "/assets/mod_template/textures/item/astralite_fragment.png",
            "/assets/mod_template/textures/item/astralite_singularity.png",
            "/assets/mod_template/textures/item/draconite_clump.png",
            "/assets/mod_template/textures/item/draconite_ruby.png"
        };
        for (String p : pngs) {
            try (var in = ModTemplateTest.class.getResourceAsStream(p)) {
                assertNotNull(in, "Missing texture: " + p);
                var img = javax.imageio.ImageIO.read(in);
                assertNotNull(img, "Unreadable PNG: " + p);
                assertEquals(16, img.getWidth(), "Width != 16 for " + p);
                assertEquals(16, img.getHeight(), "Height != 16 for " + p);
            }
        }

        // 3. Rebalanced Miner XP curve (matched to Blacksmith ~1 wk Lv 40 / ~1 mo Lv 100), Gold Pan & perks
        assertEquals(60, com.example.mod_template.profession.ProfessionXp.mining(0, 1, 1));
        assertTrue(com.example.mod_template.profession.ProfessionXp.mining(4, 1, 1) >= 700
            && com.example.mod_template.profession.ProfessionXp.mining(4, 1, 1) <= 850);
        assertEquals(24, com.example.mod_template.mining.GoldPan.GRAINS);
        assertEquals(6, com.example.mod_template.mining.GoldPan.SCOOPS);
        int prevSingle = 0, prevCrys = 0, prevSpider = 0;
        for (int i = 0; i < 5; i++) {
            int s = com.example.mod_template.profession.ProfessionXp.singleNodeMining(i);
            int c = com.example.mod_template.profession.ProfessionXp.crystalMining(i, 2);
            int sp = com.example.mod_template.profession.ProfessionXp.crystalSpiderXp(i, true);
            assertTrue(s > prevSingle && c > prevCrys && sp > prevSpider);
            prevSingle = s; prevCrys = c; prevSpider = sp;
        }
        assertEquals(0f, com.example.mod_template.mining.Mining.legendTriggerChance(0.49f, null));
        assertTrue(com.example.mod_template.mining.Mining.legendTriggerChance(0.50f, null) >= 0.20f);
        assertTrue(com.example.mod_template.mining.Mining.legendTriggerChance(1.00f, null) <= 0.75f);
        assertEquals(1.0f, com.example.mod_template.mining.Mining.smeltSpeedMultiplier(null));
        assertEquals(0.10f, com.example.mod_template.mining.Mining.smeltBonusIngotChance(null), 1e-5f);
        var minerTree = com.example.mod_template.profession.ProfessionTrees.get(com.example.mod_template.profession.Profession.MINER);
        assertTrue(minerTree.perks().stream().anyMatch(p -> p.id().equals("eternal_veins")),
            "Saved perk id eternal_veins must be preserved");
        assertTrue(minerTree.perks().stream().anyMatch(p -> p.id().equals("king_under_mountain")),
            "Saved perk id king_under_mountain must be preserved");

        // 4. Deep ore vein, single-block boulder node, and crystal/spider worldgen JSON sanity
        for (RpgOreTier t : RpgOreTier.values()) {
            for (String kind : new String[] { "_overworld", "_node_overworld", "_crystal_overworld" }) {
                for (String dir : new String[] { "configured_feature", "placed_feature" }) {
                    String path = "/data/mod_template/worldgen/" + dir + "/" + t.id() + kind + ".json";
                    try (var in = ModTemplateTest.class.getResourceAsStream(path)) {
                        assertNotNull(in, "Missing worldgen JSON: " + path);
                        assertNotNull(JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)));
                    }
                }
            }
            // Crystal blockstate, 3 size models, item model, 2 block PNGs (16x16), 2 spider entity PNGs (64x64)
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/blockstates/" + t.id() + "_crystal.json"));
            assertNotNull(ModTemplateTest.class.getResourceAsStream("/assets/mod_template/models/item/" + t.id() + "_crystal.json"));
            for (int sz = 1; sz <= 3; sz++) {
                String mPath = "/assets/mod_template/models/block/" + t.id() + "_crystal_" + sz + ".json";
                try (var mIn = ModTemplateTest.class.getResourceAsStream(mPath)) {
                    assertNotNull(mIn, "Missing crystal model: " + mPath);
                    JsonObject model = JsonParser.parseString(new String(mIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                    for (var elRaw : model.getAsJsonArray("elements")) {
                        JsonObject el = elRaw.getAsJsonObject();
                        var from = el.getAsJsonArray("from");
                        var to = el.getAsJsonArray("to");
                        double dx = Math.max(0.01, to.get(0).getAsDouble() - from.get(0).getAsDouble());
                        double dy = Math.max(0.01, to.get(1).getAsDouble() - from.get(1).getAsDouble());
                        double dz = Math.max(0.01, to.get(2).getAsDouble() - from.get(2).getAsDouble());
                        JsonObject faces = el.getAsJsonObject("faces");
                        for (String fk : faces.keySet()) {
                            var uv = faces.getAsJsonObject(fk).getAsJsonArray("uv");
                            double uw = Math.abs(uv.get(2).getAsDouble() - uv.get(0).getAsDouble());
                            double vh = Math.abs(uv.get(3).getAsDouble() - uv.get(1).getAsDouble());
                            double fw = (fk.equals("east") || fk.equals("west")) ? dz : dx;
                            double fh = (fk.equals("up") || fk.equals("down")) ? dz : dy;
                            assertTrue(uw / fw <= 1.05 && vh / fh <= 1.05,
                                "Squished UV density on " + mPath + " face " + fk + ": " + (uw / fw) + "x" + (vh / fh));
                        }
                    }
                }
            }
            for (String tex : new String[] { "_crystal_base.png", "_crystal_spire.png" }) {
                try (var in = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/block/" + t.id() + tex)) {
                    assertNotNull(in, "Missing crystal texture: " + t.id() + tex);
                    var img = javax.imageio.ImageIO.read(in);
                    assertEquals(16, img.getWidth());
                    assertEquals(16, img.getHeight());
                }
            }
            for (String mob : new String[] { "crystal_spider_", "crystal_zombie_", "crystal_skeleton_" }) {
                for (String etex : new String[] { ".png", "_glow.png" }) {
                    try (var in = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/entity/" + mob + t.id() + etex)) {
                        assertNotNull(in, "Missing crystal mob texture: " + mob + t.id() + etex);
                        var img = javax.imageio.ImageIO.read(in);
                        assertEquals(64, img.getWidth());
                        assertEquals(64, img.getHeight());
                    }
                }
            }
        }
        // 5. Blockbench source .bbmodel projects exist and parse as valid JSON
        for (String bb : new String[] {
            "docs/blockbench/rpg_crystal_cluster.bbmodel",
            "docs/blockbench/crystal_spider.bbmodel",
            "docs/blockbench/crystal_zombie.bbmodel",
            "docs/blockbench/crystal_skeleton.bbmodel"
        }) {
            java.nio.file.Path p = java.nio.file.Path.of(bb);
            assertTrue(java.nio.file.Files.isRegularFile(p), "Missing Blockbench model: " + bb);
            assertNotNull(JsonParser.parseString(java.nio.file.Files.readString(p, java.nio.charset.StandardCharsets.UTF_8)));
        }
        for (String egg : new String[] { "crystal_spider_spawn_egg.png", "crystal_zombie_spawn_egg.png", "crystal_skeleton_spawn_egg.png" }) {
            try (var in = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/item/" + egg)) {
                assertNotNull(in, "Missing spawn egg texture: " + egg);
                var img = javax.imageio.ImageIO.read(in);
                assertEquals(16, img.getWidth());
                assertEquals(16, img.getHeight());
            }
        }
        // 6. RpgCrystalGeometry exact 3D round-trip & raycast verification across all 6 FACING orientations
        BlockPos originPos = new BlockPos(10, 40, -12);
        for (Direction dir : Direction.values()) {
            for (var sp : com.example.mod_template.mining.crystal.RpgCrystalGeometry.allSpires(3)) {
                Vec3 local = com.example.mod_template.mining.crystal.RpgCrystalGeometry.resonanceCenterBlockLocal(sp, dir, 0.5f);
                double bandDist = com.example.mod_template.mining.crystal.RpgCrystalGeometry.distanceToResonanceBand(sp, dir, 0.5f, local);
                assertTrue(bandDist < 1e-4, "Crystal resonance transform drift on " + dir + "/" + sp.id() + ": " + bandDist);
                Vec3 worldTarget = Vec3.atLowerCornerOf(originPos).add(local);
                Vec3 eye = worldTarget.add(1.8, 0.6, 1.4);
                Vec3 look = worldTarget.subtract(eye).normalize();
                Vec3 hit = com.example.mod_template.mining.crystal.RpgCrystalGeometry.raycastSpire(originPos, sp, dir, eye, look, 0.02, 6.0);
                assertNotNull(hit, "Crystal spire raycast missed on " + dir + "/" + sp.id());
                assertTrue(com.example.mod_template.mining.crystal.RpgCrystalGeometry.distanceToResonanceBand(sp, dir, 0.5f, hit) < 0.14,
                    "Crystal raycast hit too far from band on " + dir + "/" + sp.id());
            }
        }
        // 7. All 5 ore tiers are represented in natural cave strata + Spawn Egg 5-tier cycle
        assertEquals(RpgOreTier.SUNBRASS, com.example.mod_template.mining.crystal.CrystalCaveMobs.tierForDepth(40));
        assertEquals(RpgOreTier.GLACITE, com.example.mod_template.mining.crystal.CrystalCaveMobs.tierForDepth(14));
        assertEquals(RpgOreTier.VERDANTITE, com.example.mod_template.mining.crystal.CrystalCaveMobs.tierForDepth(-6));
        assertEquals(RpgOreTier.ASTRALITE, com.example.mod_template.mining.crystal.CrystalCaveMobs.tierForDepth(-26));
        assertEquals(RpgOreTier.DRACONITE, com.example.mod_template.mining.crystal.CrystalCaveMobs.tierForDepth(-48));
        for (RpgOreTier expected : RpgOreTier.values()) {
            assertEquals(expected, com.example.mod_template.mining.crystal.CrystalCaveMobs.nextEggTier("junit_cycle"));
        }
    }

    /**
     * Every recipe of a profession's book is a real recipe of its type, and loads only when the items of other mods it
     * names are in the game (so a pack without one of them loads without errors).
     */
    private static void assertBookRecipes(java.nio.file.Path dir, String type) throws java.io.IOException {
        java.util.Set<String> own = java.util.Set.of("minecraft", "mod_template", "c");
        try (var stream = java.nio.file.Files.list(dir)) {
            for (java.nio.file.Path p : stream.filter(f -> f.toString().endsWith(".json")).toList()) {
                JsonObject r = JsonParser.parseString(java.nio.file.Files.readString(p, java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
                assertEquals(type, r.get("type").getAsString(), "Recipe type of " + p.getFileName());
                java.util.Set<String> foreign = new java.util.TreeSet<>();
                java.util.List<String> ids = new java.util.ArrayList<>();
                ids.add(r.get("result").getAsString());
                ids.add(r.getAsJsonObject("metal").get("item").getAsString());
                if (r.has("base")) {
                    ids.add(r.get("base").getAsString());
                }
                if (r.has("parts")) {
                    r.getAsJsonArray("parts").forEach(e -> ids.add(e.getAsJsonObject().get("item").getAsString()));
                }
                for (String id : ids) {
                    if (!id.startsWith("#") && !own.contains(id.substring(0, id.indexOf(':')))) {
                        foreign.add(id);
                    }
                }
                java.util.Set<String> conditioned = new java.util.TreeSet<>();
                if (r.has("fabric:load_conditions")) {
                    for (var c : r.getAsJsonArray("fabric:load_conditions")) {
                        JsonObject co = c.getAsJsonObject();
                        assertEquals("fabric:registry_contains", co.get("condition").getAsString(), "Condition in " + p.getFileName());
                        co.getAsJsonArray("values").forEach(v -> conditioned.add(v.getAsString()));
                    }
                }
                assertTrue(conditioned.containsAll(foreign), "Items of other mods without a load condition in "
                    + p.getFileName() + ": " + foreign);
            }
        }
    }

    @Test
    void alchemistOilsStarsDrinkTimesAndBrewArtAreConsistent() throws Exception {
        // the oils, each with its own effect; the oil's grade, «Бойові масла» and a poison groove add blows
        String[] oils = java.util.Arrays.stream(com.example.mod_template.alchemy.OilKind.values())
            .map(com.example.mod_template.alchemy.OilKind::id).toArray(String[]::new);
        assertEquals(java.util.List.of("poison", "fire", "frost", "weakness", "blessed"), java.util.List.of(oils).subList(0, 5),
            "a coat keeps its oil by number");
        for (int k = 0; k < oils.length; k++) {
            assertEquals(oils[k], com.example.mod_template.alchemy.WeaponOil.id(k));
        }
        assertEquals("mod_template_oil", com.example.mod_template.alchemy.WeaponOil.KEY);
        assertEquals("mod_template_forge_oil", com.example.mod_template.smith.SmithOil.KEY);
        assertEquals(8, com.example.mod_template.alchemy.WeaponOil.hits(0, 0, 0));
        assertEquals(8, com.example.mod_template.alchemy.WeaponOil.hits(1, 0, 0));
        assertEquals(12, com.example.mod_template.alchemy.WeaponOil.hits(3, 0, 0));
        assertEquals(19, com.example.mod_template.alchemy.WeaponOil.hits(3, 2, 1));
        assertEquals(0, com.example.mod_template.alchemy.WeaponOil.seconds(com.example.mod_template.alchemy.WeaponOil.FIRE, 3), "fire oil sets nothing on fire");
        for (int k : new int[]{com.example.mod_template.alchemy.WeaponOil.POISON, com.example.mod_template.alchemy.WeaponOil.FROST,
            com.example.mod_template.alchemy.WeaponOil.WEAKNESS}) {
            assertTrue(com.example.mod_template.alchemy.WeaponOil.seconds(k, 0) > 0, oils[k]);
            for (int g = 1; g < 4; g++) {
                assertTrue(com.example.mod_template.alchemy.WeaponOil.seconds(k, g) > com.example.mod_template.alchemy.WeaponOil.seconds(k, g - 1),
                    oils[k] + " grade " + g);
            }
        }
        for (int g = 1; g < 4; g++) {
            assertTrue(com.example.mod_template.alchemy.WeaponOil.blessedPercent(g) > com.example.mod_template.alchemy.WeaponOil.blessedPercent(g - 1));
        }
        int poison = com.example.mod_template.alchemy.WeaponOil.POISON;
        int frost = com.example.mod_template.alchemy.WeaponOil.FROST;
        assertEquals(com.example.mod_template.alchemy.WeaponOil.seconds(poison, 1) * 20,
            com.example.mod_template.alchemy.WeaponOil.effectTicks(poison, 1, 0, 0));
        assertEquals(Math.round(com.example.mod_template.alchemy.WeaponOil.seconds(poison, 3) * 20 * 1.3f * 1.2f),
            com.example.mod_template.alchemy.WeaponOil.effectTicks(poison, 3, 2, 20));
        // «Отруйник» lengthens poison only; an essence lengthens every oil
        assertEquals(com.example.mod_template.alchemy.WeaponOil.seconds(frost, 2) * 20,
            com.example.mod_template.alchemy.WeaponOil.effectTicks(frost, 2, 3, 0));
        assertEquals(Math.round(com.example.mod_template.alchemy.WeaponOil.seconds(frost, 2) * 20 * 1.1f),
            com.example.mod_template.alchemy.WeaponOil.effectTicks(frost, 2, 0, 10));
        assertEquals(25, com.example.mod_template.alchemy.Alchemy.LEVELS.get("mod_template:alchemy/poison_oil"));
        assertEquals(45, com.example.mod_template.alchemy.Alchemy.LEVELS.get("mod_template:alchemy/fire_oil"));
        assertEquals(55, com.example.mod_template.alchemy.Alchemy.LEVELS.get("mod_template:alchemy/weakness_oil"));
        assertEquals(75, com.example.mod_template.alchemy.Alchemy.LEVELS.get("mod_template:alchemy/frost_oil"));
        assertEquals(85, com.example.mod_template.alchemy.Alchemy.LEVELS.get("mod_template:alchemy/blessed_oil"));

        // stars of a brew: ★ murky .. ★★★★ perfect, coloured like the other professions' qualities
        var grades = com.example.mod_template.alchemy.PotionGrade.values();
        String[] stars = {"★☆☆☆", "★★☆☆", "★★★☆", "★★★★"};
        net.minecraft.ChatFormatting[] colors = {net.minecraft.ChatFormatting.WHITE, net.minecraft.ChatFormatting.GREEN,
            net.minecraft.ChatFormatting.AQUA, net.minecraft.ChatFormatting.GOLD};
        assertEquals(4, grades.length);
        for (int i = 0; i < 4; i++) {
            assertEquals(i + 1, grades[i].stars());
            assertEquals(stars[i], grades[i].starText());
            assertEquals(colors[i], grades[i].color());
        }

        // a drink lasts what its tooltip says: Loot n Explore's quality q is (q + 1) minutes, our share on top
        assertEquals(4800, com.example.mod_template.alchemy.BrewedDrinks.lneTicks(3));
        assertEquals(1200, com.example.mod_template.alchemy.BrewedDrinks.lneTicks(0));
        assertEquals(5520, com.example.mod_template.alchemy.BrewedDrinks.scaledTicks(4800, 1.15f));
        assertEquals(20, com.example.mod_template.alchemy.BrewedDrinks.scaledTicks(10, 0.5f));
        assertEquals(1, com.example.mod_template.alchemy.BrewedDrinks.scaledAmplifier(0, 1));
        assertEquals(4, com.example.mod_template.alchemy.BrewedDrinks.scaledAmplifier(3, 5));

        // the oil recipes fit the 4-slot table; every oil and brew has its own 16x16 art and model
        for (String oil : java.util.Arrays.stream(oils).map(o -> o + "_oil").toList()) {
            assertNotNull(com.example.mod_template.alchemy.Alchemy.LEVELS.get("mod_template:alchemy/" + oil), oil);
            try (var in = ModTemplateTest.class.getResourceAsStream("/data/mod_template/recipe/alchemy/" + oil + ".json")) {
                assertNotNull(in, "Missing oil recipe " + oil);
                JsonObject r = JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                assertEquals("potions_ld:potion_brewing", r.get("type").getAsString());
                assertTrue(r.getAsJsonArray("ingredients").size() <= 4, oil);
                assertEquals("mod_template:" + oil, r.getAsJsonObject("result").get("item").getAsString());
            }
        }
        java.util.List<String> art = new java.util.ArrayList<>();
        for (String oil : oils) {
            String model = "/assets/mod_template/models/item/" + oil + "_oil.json";
            try (var in = ModTemplateTest.class.getResourceAsStream(model)) {
                assertNotNull(in, "Missing model " + model);
                JsonObject m = JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                assertEquals("mod_template:item/" + oil + "_oil", m.getAsJsonObject("textures").get("layer0").getAsString());
            }
            art.add("/assets/mod_template/textures/item/" + oil + "_oil.png");
        }
        for (String look : new String[]{"smiths_precision", "thermal_hold", "scorch_ward", "craftsmen_insight", "miners_focus",
            "miners_greed", "herbalists_sight", "harvest_blessing", "jewelers_eye", "chefs_palate", "alchemists_clarity",
            "grand_blacksmith_elixir", "grand_gatherer_elixir", "grand_artisan_elixir"}) {
            String model = "/assets/mod_template/models/item/brew/" + look + ".json";
            try (var in = ModTemplateTest.class.getResourceAsStream(model)) {
                assertNotNull(in, "Missing model " + model);
                JsonObject t = JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonObject("textures");
                // layer 0 is the one vanilla tints with the potion's colour: it stays blank, the flask is layer 1
                assertEquals("mod_template:item/brew/blank", t.get("layer0").getAsString());
                assertEquals("mod_template:item/brew/" + look, t.get("layer1").getAsString());
            }
            art.add("/assets/mod_template/textures/item/brew/" + look + ".png");
        }
        java.util.Set<Integer> distinct = new java.util.HashSet<>();
        for (String p : art) {
            try (var in = ModTemplateTest.class.getResourceAsStream(p)) {
                assertNotNull(in, "Missing texture: " + p);
                var img = javax.imageio.ImageIO.read(in);
                assertNotNull(img, "Unreadable PNG: " + p);
                assertEquals(16, img.getWidth(), p);
                assertEquals(16, img.getHeight(), p);
                distinct.add(java.util.Arrays.hashCode(img.getRGB(0, 0, 16, 16, null, 0, 16)));
            }
        }
        assertEquals(art.size(), distinct.size(), "Every oil and brew has art of its own");
        try (var in = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/textures/item/brew/blank.png")) {
            assertNotNull(in);
            var img = javax.imageio.ImageIO.read(in);
            for (int x = 0; x < img.getWidth(); x++) {
                for (int y = 0; y < img.getHeight(); y++) {
                    assertEquals(0, img.getRGB(x, y) >>> 24, "blank.png must be fully transparent");
                }
            }
        }
        // the vanilla potion model is wrapped in code, never replaced (Soulslike Weaponry ships its own potion.json)
        assertFalse(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/minecraft/models/item/potion.json")));

        // names and lines of every oil in both languages
        for (String lang : new String[]{"uk_ua", "en_us"}) {
            try (var in = ModTemplateTest.class.getResourceAsStream("/assets/mod_template/lang/" + lang + ".json")) {
                JsonObject l = JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                for (String oil : oils) {
                    assertTrue(l.has("item.mod_template." + oil + "_oil"), lang + " " + oil);
                    assertTrue(l.has("tooltip.mod_template.oil." + oil), lang + " " + oil);
                    assertTrue(l.has("tooltip.mod_template.oil.coat." + oil), lang + " " + oil);
                }
                assertTrue(l.has("tooltip.mod_template.oil.hits"), lang);
            }
        }
    }

    @Test
    void gathererRaySphereHitMatchesServerEvaluationAcrossAllSevenFamilies() {
        BlockPos pos = new BlockPos(10, 64, -5);
        Vec3 origin = Vec3.atLowerCornerOf(pos);
        Vec3 eye = origin.add(0.5, 1.8, 2.4);

        // 1. Mushroom (SCARLETCAP breathing bloom + BROWNCAP) using client handler's exact hitRadius + 0.04
        long seed = 12345L;
        Vec3 scarletLocal = HerbMinigameLogic.activeTargetLocal(RpgHerbTier.SCARLETCAP, 0, seed);
        Vec3 scarletWorld = origin.add(scarletLocal);
        Vec3 lookScarlet = scarletWorld.subtract(eye).normalize();
        Vec3 scarletHit = HerbMinigameLogic.raySphereHit(eye, lookScarlet, scarletWorld, RpgHerbTier.SCARLETCAP.hitRadiusBlocks() + 0.04, 7.5);
        assertNotNull(scarletHit);
        assertEquals(0.0, scarletHit.distanceTo(scarletWorld), 1e-6);
        float openTick = (float) (Math.PI / (2.0 * 0.095));
        assertEquals(HerbMinigameLogic.CutOutcome.PERFECT,
            HerbMinigameLogic.evaluateCut(RpgHerbTier.SCARLETCAP, 0, seed, openTick, false, scarletHit.subtract(origin)));

        // Off-center aim outside hitRadius (0.26 > 0.24) still registers as a genuine MISS
        Vec3 missedTarget = scarletWorld.add(0.26, 0.0, 0.0);
        Vec3 missHit = HerbMinigameLogic.raySphereHit(eye, missedTarget.subtract(eye).normalize(), scarletWorld, RpgHerbTier.SCARLETCAP.hitRadiusBlocks() + 0.04, 7.5);
        assertNotNull(missHit);
        assertEquals(HerbMinigameLogic.CutOutcome.MISS,
            HerbMinigameLogic.evaluateCut(RpgHerbTier.SCARLETCAP, 0, seed, openTick, false, missHit.subtract(origin)));

        // 2. Moss using client handler's hitRadius + 0.04
        VeinCluster.SurfaceNode mossNode = new VeinCluster.SurfaceNode(pos, Direction.UP);
        MossCluster moss = new MossCluster(mossNode, RpgMossTier.SYLVAN, false, List.of(mossNode));
        Vec3 mossTarget = MossMinigameLogic.activeTargetWorld(moss, 0, moss.clusterSeed());
        Vec3 mossHit = MossMinigameLogic.raySphereHit(eye, mossTarget.subtract(eye).normalize(), mossTarget, RpgMossTier.SYLVAN.hitRadiusBlocks() + 0.04, 7.5);
        assertNotNull(mossHit);
        assertEquals(MossMinigameLogic.CutOutcome.PERFECT,
            MossMinigameLogic.evaluateCut(moss, 0, moss.clusterSeed(), 0f, false, mossHit));

        // 3. Vitality Bush using client handler's hitRadius + 0.04
        Vec3 vitLocal = net.ledok.potions_ld.vitality.VitalityMinigameLogic.activeTargetLocal(
            net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_1, 0, seed);
        Vec3 vitWorld = origin.add(vitLocal);
        Vec3 vitHit = net.ledok.potions_ld.vitality.VitalityMinigameLogic.raySphereHit(
            eye, vitWorld.subtract(eye).normalize(), vitWorld,
            net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_1.hitRadiusBlocks() + 0.04, 7.5);
        assertNotNull(vitHit);
        assertEquals(net.ledok.potions_ld.vitality.VitalityMinigameLogic.CutOutcome.PERFECT,
            net.ledok.potions_ld.vitality.VitalityMinigameLogic.evaluateCut(
                net.ledok.potions_ld.vitality.RpgVitalityTier.TIER_1, 0, seed, 0f, false, vitHit.subtract(origin)));

        // 4. Bamboo from a steep downward angle
        BambooStalk bamboo = new BambooStalk(pos, 4, RpgBambooTier.JADE, false);
        Vec3 joint = BambooMinigameLogic.activeJointCenter(bamboo, 0);
        Vec3 steepEye = joint.add(0.0, 2.2, 0.35);
        Vec3 bambooHit = BambooMinigameLogic.raySphereHit(steepEye, joint.subtract(steepEye).normalize(), joint,
            BambooMinigameLogic.RING_RADIUS + RpgBambooTier.JADE.hitRadiusBlocks() * 0.65, 7.5);
        assertNotNull(bambooHit);
        assertEquals(BambooMinigameLogic.CutOutcome.PERFECT,
            BambooMinigameLogic.evaluateCut(bamboo, 0, 0f, false, bambooHit));

        // 5. Reed (Russet Bulrush has radius 0.32 while client raycasts 0.34!)
        Vec3 bulrush = ReedMinigameLogic.nodeWorldPos(RpgReedTier.RUSSET_BULRUSH, pos, 0, 0, 20f);
        Vec3 reedHit = ReedMinigameLogic.raySphereHit(eye, bulrush.subtract(eye).normalize(), bulrush, 0.34, 7.5);
        assertNotNull(reedHit);
        assertEquals(ReedMinigameLogic.CutOutcome.PERFECT,
            ReedMinigameLogic.evaluateCut(RpgReedTier.RUSSET_BULRUSH, pos, 0, 0, 20f, false, reedHit));

        // 6. Water Lily (Spatterdock PERFECT requires <= 0.22 while client raycasts 0.34!)
        Vec3 lily = LilyMinigameLogic.flowerCenterWorld(RpgLilyTier.SPATTERDOCK, pos, Direction.NORTH, 0, 0);
        Vec3 lilyHit = LilyMinigameLogic.raySphereHit(eye, lily.subtract(eye).normalize(), lily, 0.34, 7.5);
        assertNotNull(lilyHit);
        assertEquals(LilyMinigameLogic.CutOutcome.PERFECT,
            LilyMinigameLogic.evaluateCut(RpgLilyTier.SPATTERDOCK, pos, Direction.NORTH, 0, 0, 18f, false, lilyHit));

        // 7. Resin
        Vec3 resin = ResinMinigameLogic.pocketCenterWorld(pos, Direction.SOUTH);
        Vec3 resinHit = ResinMinigameLogic.raySphereHit(eye, resin.subtract(eye).normalize(), resin, 0.36, 7.5);
        assertNotNull(resinHit);
        float resinPeak = (float) (Math.PI / (2.0 * 0.072));
        assertEquals(ResinMinigameLogic.CutOutcome.PERFECT,
            ResinMinigameLogic.evaluateCut(RpgResinTier.RAW_SAP, pos, Direction.SOUTH, 2.0, 0, resinPeak, false, resinHit));
    }
}
