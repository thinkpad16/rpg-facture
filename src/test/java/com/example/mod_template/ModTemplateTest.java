package com.example.mod_template;

import com.example.mod_template.config.OreGlobalSettings;
import com.example.mod_template.config.OreSettingsManager;
import com.example.mod_template.config.OreTierSettings;
import com.example.mod_template.ore.FissureLayout;
import com.example.mod_template.ore.FissureLayout.SurfacePixel;
import com.example.mod_template.ore.OreFaceBasis;
import com.example.mod_template.ore.RpgOreBlockEntity;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.ore.VeinCluster;
import com.example.mod_template.ore.VeinCluster.SurfaceNode;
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
}
