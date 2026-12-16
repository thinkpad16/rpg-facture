package com.example.mod_template.smith;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.forge.ForgeAnvilBlock;
import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.forge.ForgeFlame;
import com.example.mod_template.forge.ForgeHearthBlock;
import com.example.mod_template.forge.ForgeHearthBlockEntity;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.forge.ForgeTongsItem;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Self-check of the forge in a running world (part of {@code -PfarmerSelfTest}, meaningful with
 * {@code -PdevMods=libs/pack-rpg}): the recipe book, the old recipes gone, and a whole piece made the way a player
 * makes it — materials on the anvil, the blank, strikes, the tongs, the quench — with its stars and stats.
 */
public final class SmithSelfTest {

    private SmithSelfTest() {
    }

    /**
     * Runs this check alone on joining when the game starts with {@code -Dmod_template.smithSelfTest=true}
     * ({@code ./gradlew runClient -PquickPlay="New World" -PdevMods=libs/pack-rpg -PsmithSelfTest}), and writes the
     * result to the log and to {@code run/mod_template/smith_selftest.txt}.
     */
    public static void init() {
        if (!Boolean.getBoolean("mod_template.smithSelfTest")) {
            return;
        }
        ServerPlayer[] pending = new ServerPlayer[1];
        int[] countdown = new int[1];
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            pending[0] = handler.getPlayer();
            countdown[0] = 60;
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (demoStart != null && --demoIn <= 0) {
                Runnable r = demoStart;
                demoStart = null;
                r.run();
            }
            if (pending[0] != null && --countdown[0] <= 0) {
                ServerPlayer player = pending[0];
                pending[0] = null;
                String result = run(player.serverLevel(), player, player.blockPosition().offset(0, 0, 2));
                ModTemplate.LOGGER.info("Smith self-test: {}", result);
                try {
                    java.nio.file.Path file = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir()
                        .resolve("mod_template").resolve("smith_selftest.txt");
                    java.nio.file.Files.createDirectories(file.getParent());
                    java.nio.file.Files.writeString(file, result.replace("; ", "\n") + "\n");
                } catch (java.io.IOException e) {
                    ModTemplate.LOGGER.warn("Could not write the smith self-test", e);
                }
                if (Boolean.getBoolean("mod_template.smithLegendDemo")) {
                    legendDemo(player.serverLevel(), player, player.blockPosition().offset(0, 0, 2));
                }
            }
        });
    }

    public static String run(ServerLevel level, ServerPlayer player, BlockPos pos) {
        List<String> out = new ArrayList<>();
        boolean ok = true;
        PlayerProfessions data = ProfessionService.get(player);
        // the test smith takes up only the blacksmith for the test (two professions at most), the rest comes back after
        java.util.Map<Profession, Integer> had = new java.util.EnumMap<>(Profession.class);
        for (Profession p : Profession.values()) {
            if (data.isChosen(p)) {
                had.put(p, data.level(p));
                data.abandon(p);
            }
        }
        GameType mode = player.gameMode.getGameModeForPlayer();
        player.setGameMode(GameType.SURVIVAL);
        // level 0 for the star checks (their stats are the stars' alone); the level check sets its own
        net.minecraft.world.entity.ai.attributes.AttributeInstance stage = com.example.mod_template.compat.ItemLevels.stageOf(player);
        double stageWas = stage == null ? 0 : stage.getBaseValue();
        if (stage != null) {
            stage.setBaseValue(0);
        }
        BlockPos back = pos;
        try {
            int recipes = ForgingRecipes.SERVER.all().size();
            out.add(recipes + " forging recipes");
            Item claymore = item("paladins:iron_claymore");
            if (claymore == Items.AIR) {
                out.add("no RPG mods loaded: only the book checked");
                return String.join("; ", out) + (recipes >= 0 ? " (ok)" : " (FAIL)");
            }
            int oldLeft = 0;
            for (RecipeHolder<?> h : level.getRecipeManager().getRecipes()) {
                RecipeType<?> t = h.value().getType();
                if ((t == RecipeType.CRAFTING || t == RecipeType.SMITHING)
                    && ForgingRecipes.SERVER.isForged(h.value().getResultItem(level.registryAccess()).getItem())) {
                    oldLeft++;
                }
            }
            ok &= recipes > 150 && oldLeft == 0;
            out.add("old recipes left " + oldLeft);

            if (!data.isChosen(Profession.BLACKSMITH)) {
                data.choose(Profession.BLACKSMITH);
            }
            data.setLevel(Profession.BLACKSMITH, 100);
            ForgeAnvilBlockEntity anvil = placeAnvil(level, back);

            // 0. the roll: a flawless game +10 levels and the metal's best stars, a spoiled one −5 and ★
            boolean rolls = ForgeWork.rollOffset(1f, 0) == 10 && ForgeWork.rollOffset(0f, 0) == -5
                && ForgeWork.rollOffset(1f, 9) == 10 && ForgeWork.rollOffset(0f, -9) == -5
                && ForgeWork.rollStars(1f, 4, 0) == 4 && ForgeWork.rollStars(1f, 3, 0) == 3 && ForgeWork.rollStars(0f, 4, 0) == 1;
            ok &= rolls;
            out.add("rolls " + (rolls ? "ok" : "FAIL"));

            // 0b. the ore its level wants: iron alone is not enough for an iron claymore, iron with the furnace's sunbrass
            // (or a better ore) is
            ForgingRecipe cr = ForgingRecipes.SERVER.forResult(claymore);
            Item sunbrass = ModItems.ingotFor(com.example.mod_template.ore.RpgOreTier.SUNBRASS);
            Item glacite = ModItems.ingotFor(com.example.mod_template.ore.RpgOreTier.GLACITE);
            boolean plainRefused = ForgingRecipes.SERVER.readyToForge(List.of(new ItemStack(Items.IRON_INGOT, 4), new ItemStack(Items.STICK)))
                .stream().noneMatch(r -> r.result() == claymore);
            boolean betterOk = ForgingRecipes.SERVER.readyToForge(List.of(new ItemStack(Items.IRON_INGOT, 4), new ItemStack(glacite),
                new ItemStack(Items.STICK))).stream().anyMatch(r -> r.result() == claymore);
            boolean ladder = cr != null && cr.alloy() == sunbrass && cr.orePart() != null && cr.orePart().count() == 1
                && Alloys.required("weapon", 50, Items.NETHERITE_INGOT) == ModItems.ingotFor(com.example.mod_template.ore.RpgOreTier.VERDANTITE)
                && Alloys.required("weapon", 80, ModItems.ingotFor(com.example.mod_template.ore.RpgOreTier.DRACONITE)) == null
                && cr.orePart().forged() && !ForgingRecipes.SERVER.fittings(cr).contains(cr.orePart());
            // the stars of the metal: 0.4 × the iron's and 0.6 × the ore's
            ItemStack ore3 = new ItemStack(sunbrass);
            CropQuality.writeToStack(ore3, CropQuality.THREE_STARS);
            ItemStack blended = cr == null ? ItemStack.EMPTY : ForgeWork.makeBlank(cr, List.of(new ItemStack(Items.IRON_INGOT, 4), ore3),
                true, level.registryAccess());
            ForgeWork.Work bw = ForgeWork.read(blended);
            boolean blendOk = bw != null && Math.abs(bw.material() - 2.6f) < 1e-3f;
            ok &= plainRefused && betterOk && ladder && blendOk;
            out.add("ore wanted: iron alone refused " + plainRefused + ", glacite in its place " + betterOk + ", ladder "
                + (ladder ? "ok" : "FAIL") + " (iron claymore lvl " + (cr == null ? "?" : cr.level() + " → "
                + BuiltInRegistries.ITEM.getKey(cr.alloy()).getPath()) + "), metal stars " + (bw == null ? "?" : bw.material())
                + (blendOk ? " ok" : " FAIL"));

            // 1. a claymore from plain iron, perfect strikes, quenched, sharpened & oiled: ★★★ (+30 %)
            ItemStack piece = forge(level, player, anvil, back, withStick(metal(claymore, 0)),
                claymore, 1f, true);
            int stars = CropQuality.readFromStack(piece).level();
            double dmg = damage(piece);
            double plain = damage(new ItemStack(claymore));
            // mandatory sharpen + oil stages ran and unlocked the full +30 % bonus + fresh oil coat
            boolean first = piece.is(claymore) && stars == 3 && Math.abs(dmg - plain * 1.30) < 0.01
                && lastNeededSharpen && lastNeededOil && SmithOil.grade(piece) == 3
                && ForgeWork.stage(piece).getFloat("finish") == 1f;
            ok &= first;
            out.add("iron claymore " + stars + "★ dmg " + round(plain) + "→" + round(dmg)
                + " (sharpen=" + lastNeededSharpen + ", oil=" + lastNeededOil + ")" + (first ? " ok" : " FAIL"));
            // No «Насадка» / bare blade: quenched piece advances straight to mandatory sharpen -> oil
            ok &= !lastBare;
            out.add("no bare/seating stage (direct sharpen->oil) " + (!lastBare ? "ok" : "FAIL"));
            // poor sharpen/oil (grade 1) with full seat share (1.0): share(1, 1/3) = 7/9; finer edge later raises to 1.0,
            // worse one later takes nothing away
            sharpenGrade = 1;
            oilGrade = 1;
            ItemStack looseOne = forge(level, player, anvil, back, withStick(metal(claymore, 0)),
                claymore, 1f, true);
            sharpenGrade = 3;
            oilGrade = 3;
            double edge1 = damage(looseOne);
            ForgeWork.finishStage(looseOne, 3);
            ForgeWork.finishStage(looseOne, 2);
            double edge3 = damage(looseOne);
            boolean stagesOk = Math.abs(edge1 - plain * (1 + 0.3 * 7 / 9.0)) < 0.01
                && Math.abs(edge3 - plain * 1.30) < 0.01;
            ok &= stagesOk;
            out.add("stages: poor finish " + round(edge1) + ", +fine edge " + round(edge3)
                + "; full " + round(dmg) + (stagesOk ? " ok" : " FAIL"));
            // oiled ★★★: half the losses spared while the coat lasts, and it wears off
            ItemStack oiled = new ItemStack(claymore);
            SmithOil.oiled(player, InteractionHand.OFF_HAND, oiled, 3);
            int spared = 0;
            for (int i = 0; i < 300; i++) {
                spared += SmithCombat.spareBreak(oiled, 1) == 0 ? 1 : 0;
            }
            boolean oilOk = spared > 110 && spared < 190 && SmithOil.grade(oiled) == 0;
            ok &= oilOk;
            out.add("oil coat: spared " + spared + "/300, worn off " + (oilOk ? "ok" : "FAIL"));

            // 2. starred metal (★★★★ ingots) and perfect strikes: a legendary roll, won in the seal ★★★★, lost ★★★;
            // not quenched: one less
            ItemStack best = forge(level, player, anvil, back, withStick(metal(claymore, 4)), claymore, 1f, true, 1f);
            boolean legendRolled = lastLegend;
            ItemStack lost = forge(level, player, anvil, back, withStick(metal(claymore, 4)), claymore, 1f, true, 0f);
            ItemStack aired = forge(level, player, anvil, back, withStick(metal(claymore, 4)), claymore, 1f, false, 1f);
            int s1 = CropQuality.readFromStack(best).level();
            int sLost = CropQuality.readFromStack(lost).level();
            int s2 = CropQuality.readFromStack(aired).level();
            ForgeWork.finishStage(best, 3);
            boolean legendOk = legendRolled && s1 == 4 && sLost == 3 && s2 == 3
                && Math.abs(damage(best) - plain * 1.50) < 0.01;
            ok &= legendOk;
            out.add("★★★★ metal: seal played " + legendRolled + ", won → " + s1 + "★ dmg " + round(damage(best)) + ", lost → " + sLost
                + "★, left in the air → " + s2 + "★" + (legendOk ? " ok" : " FAIL"));

            // 3. sloppy strikes: ★
            ItemStack sloppy = forge(level, player, anvil, back, withStick(metal(claymore, 0)),
                claymore, 0.1f, true);
            int s3 = CropQuality.readFromStack(sloppy).level();
            ok &= s3 >= 1 && s3 <= 2;
            out.add("missed strikes → " + s3 + "★");

            // 4. Standalone forging (no upgrade base chain), multi-heat cycles, calibration & wrong-flame gates, & reach
            Item diamond = item("paladins:diamond_claymore");
            ForgingRecipe dr = ForgingRecipes.SERVER.forResult(diamond);
            if (dr != null) {
                boolean standaloneOk = dr.base() == null && ForgingRecipes.SERVER.fittings(dr).isEmpty();
                List<ItemStack> mats = new ArrayList<>();
                for (ForgingRecipe.Part p : dr.needs()) {
                    mats.add(p.picture());
                }
                ItemStack up = forge(level, player, anvil, back, mats, diamond, 1f, true);
                boolean craftedOk = up.is(diamond) && !lastBare && lastReheats >= 2;
                // Verify calibration & wrong-flame gating + tight proximity refusal
                ItemStack testBlank = ForgeWork.makeBlank(dr, mats, true, level.registryAccess());
                anvil.setWork(testBlank);
                long tNow = level.getGameTime();
                var tProf = ForgeMetalLogic.profileFor(testBlank);
                float tIdeal = (ForgeWork.effectiveMinForgeTemp(testBlank, tProf) + ForgeWork.effectiveMaxForgeTemp(testBlank, tProf)) * 0.5f;
                ForgeMetalLogic.writeStackTemperature(testBlank, tIdeal, tNow);
                ForgeWork.setHeatedFlame(testBlank, com.example.mod_template.forge.ForgeFlame.COAL);
                int badForce = (ForgeWork.targetForce(testBlank) % 3) + 1;
                anvil.setCalibration(badForce, ForgeWork.targetBalance(testBlank));
                use(level, player, anvil, back, new ItemStack(ModItems.FORGE_HAMMER));
                boolean badSpecRefused = anvil.striker() == null;
                anvil.setCalibration(ForgeWork.targetForce(testBlank), ForgeWork.targetBalance(testBlank));
                ForgeWork.setHeatedFlame(testBlank, com.example.mod_template.forge.ForgeFlame.DRAGON); // wrong for cycle 0 (COAL)
                use(level, player, anvil, back, new ItemStack(ModItems.FORGE_HAMMER));
                boolean badFlameRefused = anvil.striker() == null;
                BlockPos farPos = back.offset(0, 0, 5);
                ForgeAnvilBlockEntity farAnvil = placeAnvil(level, farPos);
                farAnvil.setWork(testBlank.copy());
                ForgeWork.setHeatedFlame(farAnvil.work(), com.example.mod_template.forge.ForgeFlame.COAL);
                farAnvil.setCalibration(ForgeWork.targetForce(testBlank), ForgeWork.targetBalance(testBlank));
                use(level, player, farAnvil, farPos, new ItemStack(ModItems.FORGE_HAMMER));
                boolean farRefused = farAnvil.striker() == null;
                level.setBlock(farPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(farPos.relative(Direction.EAST), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                clearAnvil(anvil);
                boolean gateOk = standaloneOk && craftedOk && badSpecRefused && badFlameRefused && farRefused;
                ok &= gateOk;
                out.add("standalone diamond claymore: noBase=" + standaloneOk + ", reheats=" + lastReheats
                    + ", badSpecRefused=" + badSpecRefused + ", badFlameRefused=" + badFlameRefused
                    + ", farRefused=" + farRefused + (gateOk ? " ok" : " FAIL"));

                // 4b. Real ForgeHearthBlockEntity Soul Flame reheat regression check (NO manual setNeedsReheat(false)!)
                BlockPos hOrigin = back.offset(-4, 0, -4);
                Direction hFacing = Direction.SOUTH;
                boolean soulReheatOk = false;
                String soulDetail = "init";
                try {
                    for (ForgeHearthBlock.HearthPart part : ForgeHearthBlock.HearthPart.values()) {
                        BlockPos pp = ForgeHearthBlock.partPos(hOrigin, hFacing, part);
                        level.setBlock(pp, ModBlocks.FORGE_HEARTH.defaultBlockState()
                            .setValue(ForgeHearthBlock.FACING, hFacing)
                            .setValue(ForgeHearthBlock.PART, part)
                            .setValue(ForgeHearthBlock.HEAT_STAGE, 0), Block.UPDATE_ALL);
                    }
                    if (level.getBlockEntity(hOrigin) instanceof ForgeHearthBlockEntity hearth) {
                        ItemStack blank = ForgeWork.makeBlank(dr, mats, true, level.registryAccess());
                        anvil.setWork(blank);
                        anvil.setCalibration(ForgeWork.targetForce(blank), ForgeWork.targetBalance(blank));
                        long sNow = level.getGameTime();
                        var sProf = ForgeMetalLogic.profileFor(blank);
                        float c0Ideal = (ForgeWork.effectiveMinForgeTemp(blank, sProf) + ForgeWork.effectiveMaxForgeTemp(blank, sProf)) * 0.5f;
                        ForgeWork.setHeatedFlame(blank, ForgeFlame.COAL);
                        ForgeMetalLogic.writeStackTemperature(blank, c0Ideal, sNow);
                        use(level, player, anvil, back, new ItemStack(ModItems.FORGE_HAMMER));
                        // Strike through cycle 0 (COAL) until cycle 1 requires SOUL
                        for (int k = 0; k < 20 && ForgeWork.requiredFlame(anvil.work()) == ForgeFlame.COAL; k++) {
                            if (anvil.striker() == null) {
                                ForgeMetalLogic.writeStackTemperature(anvil.work(), c0Ideal, sNow);
                                use(level, player, anvil, back, new ItemStack(ModItems.FORGE_HAMMER));
                            }
                            anvil.setLastStrike(sNow - 10);
                            if (ForgeWork.needsFlip(anvil.work())) {
                                AnvilWork.strike(player, back, 1f, AnvilWork.FLIP);
                                anvil.setLastStrike(sNow - 10);
                            }
                            AnvilWork.strike(player, back, 1f, AnvilWork.BLOW);
                        }
                        ItemStack afterC0 = anvil.work().copy();
                        boolean enteredSoul = ForgeWork.requiredFlame(afterC0) == ForgeFlame.SOUL
                            && ForgeWork.needsReheat(afterC0) && anvil.striker() == null;
                        int doneAfterC0 = ForgeWork.read(afterC0) != null ? ForgeWork.read(afterC0).done() : -1;
                        int soulMin = ForgeWork.effectiveMinForgeTemp(afterC0, sProf);
                        float coldTemp = ForgeMetalLogic.readStackTemperature(afterC0, sNow);
                        clearAnvil(anvil);

                        // Infuse real hearth with SOUL flame, ignite, pump bellows, tick serverTick until ready
                        hearth.addFuel(2400, 8);
                        hearth.infuseFlame(ForgeFlame.SOUL);
                        hearth.ignite();
                        for (int p = 0; p < 4; p++) {
                            hearth.pumpBellows();
                        }
                        hearth.insertMetal(afterC0, coldTemp);
                        int ticksUsed = 0;
                        for (int tk = 1; tk <= 500; tk++) {
                            if (tk % 28 == 0) {
                                hearth.pumpBellows();
                            }
                            ForgeHearthBlockEntity.serverTick(level, hOrigin, level.getBlockState(hOrigin), hearth);
                            ticksUsed = tk;
                            ItemStack inSlot = hearth.workpiece(0);
                            if (!inSlot.isEmpty() && !ForgeWork.needsReheat(inSlot)
                                && ForgeWork.heatedFlame(inSlot) == ForgeFlame.SOUL
                                && hearth.workpieceTempC(0) >= soulMin + 30f) {
                                break;
                            }
                        }
                        ForgeHearthBlockEntity.ExtractedMetal ext = hearth.extractHottestMetal();
                        boolean extOk = ext != null && !ForgeWork.needsReheat(ext.item())
                            && ForgeWork.heatedFlame(ext.item()) == ForgeFlame.SOUL
                            && ext.tempC() >= soulMin + 30f;

                        // Carry back via real ForgeTongsItem & start cycle 2 while holding Hammer + empty offhand Tongs
                        boolean startedC2 = false;
                        boolean progressedC2 = false;
                        boolean legacyRecovered = false;
                        if (extOk) {
                            ItemStack carryTongs = new ItemStack(ModItems.FORGE_TONGS);
                            ForgeTongsItem.clampMetal(carryTongs, ext.item(), ext.tempC(), sNow, level.registryAccess());
                            ItemStack placed = ForgeTongsItem.getHeldMetal(carryTongs, level.registryAccess());
                            float placedTemp = ForgeTongsItem.getHeldTemperature(carryTongs, sNow);
                            ForgeMetalLogic.writeStackTemperature(placed, placedTemp, sNow);
                            anvil.setWork(placed);
                            anvil.setCalibration(ForgeWork.targetForce(placed), ForgeWork.targetBalance(placed));
                            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.FORGE_TONGS));
                            use(level, player, anvil, back, new ItemStack(ModItems.FORGE_HAMMER));
                            startedC2 = player.getUUID().equals(anvil.striker()) && !anvil.work().isEmpty();
                            if (startedC2) {
                                anvil.setLastStrike(sNow - 10);
                                if (ForgeWork.needsFlip(anvil.work())) {
                                    AnvilWork.strike(player, back, 1f, AnvilWork.FLIP);
                                    anvil.setLastStrike(sNow - 10);
                                }
                                AnvilWork.strike(player, back, 1f, AnvilWork.BLOW);
                                progressedC2 = ForgeWork.read(anvil.work()) != null
                                    && ForgeWork.read(anvil.work()).done() > doneAfterC0;
                            }
                            // Verify legacy stuck blank (stale needs_reheat=true even though hot in SOUL) auto-recovers
                            anvil.setStriker(null);
                            ItemStack legacy = ext.item().copy();
                            ForgeWork.setNeedsReheat(legacy, true);
                            ForgeMetalLogic.writeStackTemperature(legacy, soulMin + 60f, sNow);
                            anvil.setWork(legacy);
                            use(level, player, anvil, back, new ItemStack(ModItems.FORGE_HAMMER));
                            legacyRecovered = player.getUUID().equals(anvil.striker()) && !ForgeWork.needsReheat(anvil.work());
                            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                            clearAnvil(anvil);
                        }
                        soulReheatOk = enteredSoul && extOk && startedC2 && progressedC2 && legacyRecovered;
                        soulDetail = "enteredSoul=" + enteredSoul + ", ticks=" + ticksUsed
                            + ", extTemp=" + (ext == null ? "null" : Math.round(ext.tempC())) + "/" + soulMin
                            + ", extOk=" + extOk + ", startedC2=" + startedC2 + ", progressedC2=" + progressedC2
                            + ", legacyRecovered=" + legacyRecovered;
                    }
                } finally {
                    player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    clearAnvil(anvil);
                    for (ForgeHearthBlock.HearthPart part : ForgeHearthBlock.HearthPart.values()) {
                        level.setBlock(ForgeHearthBlock.partPos(hOrigin, hFacing, part),
                            Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
                ok &= soulReheatOk;
                out.add("real hearth soul reheat: " + soulDetail + (soulReheatOk ? " ok" : " FAIL"));
            }

            // 5. levels: a level-1 smith cannot start a netherite piece; a non-smith forges a plain dagger
            data.setLevel(Profession.BLACKSMITH, 1);
            Item netherite = item("paladins:netherite_claymore");
            ForgingRecipe nr = ForgingRecipes.SERVER.forResult(netherite);
            if (nr != null && dr != null) {
                List<ItemStack> mats = new ArrayList<>();
                for (ForgingRecipe.Part p : nr.needs()) {
                    mats.add(p.picture());
                }
                lay(level, player, anvil, back, mats);
                use(level, player, anvil, back, new ItemStack(ModItems.FORGE_HAMMER));
                boolean refused = anvil.work().isEmpty();
                ok &= refused;
                out.add("netherite claymore at smith level 1 refused " + refused);
                clearAnvil(anvil);
            }
            data.abandon(Profession.BLACKSMITH);
            Item dagger = item("rogues:iron_dagger");
            ForgingRecipe dg = ForgingRecipes.SERVER.forResult(dagger);
            if (dg != null) {
                List<ItemStack> mats = new ArrayList<>();
                for (ForgingRecipe.Part p : dg.needs()) {
                    mats.add(p.picture());
                }
                ItemStack d = forge(level, player, anvil, back, mats, dagger, 1f, true);
                // rough work: no stars and weaker than a plain piece (×0.75)
                boolean plainDagger = d.is(dagger) && CropQuality.readFromStack(d).level() == 0 && ForgeWork.isRough(d)
                    && Math.abs(damage(d) - damage(new ItemStack(dagger)) * 0.95) < 0.01;
                ok &= plainDagger;
                out.add("dagger by a non-smith " + (d.isEmpty() ? "nothing" : CropQuality.readFromStack(d).level() + "★ rough "
                    + ForgeWork.isRough(d) + " dmg " + round(damage(new ItemStack(dagger))) + "→" + round(damage(d))) + (plainDagger ? " ok" : " FAIL"));
            }

            // 6. a blank heats in the hearth like its metal
            ItemStack blank = ForgeWork.makeBlank(ForgingRecipes.SERVER.forResult(claymore), List.of(metal(claymore, 0)),
                true, level.registryAccess());
            boolean heats = ForgeMetalLogic.isHeatableMetal(blank);
            ok &= heats;
            out.add("blank heats " + heats);

            // 6b. empty tongs clicking a finished weapon on the anvil must NEVER delete it (returns safely to inventory)
            clearAnvil(anvil);
            int beforeClaymores = player.getInventory().countItem(claymore);
            anvil.setWork(piece.copy());
            ItemStack emptyTongs = new ItemStack(ModItems.FORGE_TONGS);
            player.setItemInHand(InteractionHand.MAIN_HAND, emptyTongs);
            AnvilWork.use(emptyTongs, level, back, player, InteractionHand.MAIN_HAND, anvil);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            boolean tongsSafe = anvil.work().isEmpty() && !ForgeTongsItem.hasHeldMetal(emptyTongs)
                && player.getInventory().countItem(claymore) == beforeClaymores + 1;
            ok &= tongsSafe;
            out.add("finished weapon safe from tongs " + (tongsSafe ? "ok" : "FAIL"));

            // 6c. cold ingots cannot be forge-welded into a blank until heated in the hearth above minWeldTempC
            data.choose(Profession.BLACKSMITH);
            data.setLevel(Profession.BLACKSMITH, 100);
            clearAnvil(anvil);
            lay(level, player, anvil, back, withStick(metal(claymore, 0)));
            for (int w = 0; w < AnvilWork.WELD_HITS; w++) {
                use(level, player, anvil, back, new ItemStack(ModItems.FORGE_HAMMER));
            }
            boolean coldRefused = anvil.work().isEmpty();
            heatMaterialsForWeld(anvil, level.getGameTime());
            for (int w = 0; w < AnvilWork.WELD_HITS; w++) {
                use(level, player, anvil, back, new ItemStack(ModItems.FORGE_HAMMER));
            }
            boolean hotWelded = ForgeWork.isBlank(anvil.work());
            clearAnvil(anvil);
            ok &= coldRefused && hotWelded;
            out.add("hot-weld gate: cold refused " + coldRefused + ", hot welded " + hotWelded + (coldRefused && hotWelded ? " ok" : " FAIL"));

            // 7. made gear comes out at the maker's level (the loot stage), by Dungeon Difficulty's config
            if (stage != null && net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("dungeon_difficulty")) {
                stage.setBaseValue(20);
                data.choose(Profession.BLACKSMITH);
                data.setLevel(Profession.BLACKSMITH, 100);
                ItemStack lv = forge(level, player, anvil, back, withStick(metal(claymore, 0)),
                    claymore, 1f, true);
                int forgedLevel = com.example.mod_template.compat.ItemLevels.levelOf(lv);
                double lvDmg = damage(lv);
                ItemStack sword = new ItemStack(Items.IRON_SWORD);
                double swordPlain = damage(sword);
                sword.getItem().onCraftedBy(sword, level, player);
                int craftedLevel = com.example.mod_template.compat.ItemLevels.levelOf(sword);
                ItemStack chest = new ItemStack(Items.IRON_CHESTPLATE);
                chest.getItem().onCraftedBy(chest, level, player);
                int armorLevel = com.example.mod_template.compat.ItemLevels.levelOf(chest);
                ItemStack stick = new ItemStack(Items.STICK);
                stick.getItem().onCraftedBy(stick, level, player);
                boolean stickPlain = com.example.mod_template.compat.ItemLevels.levelOf(stick) == 0;
                // a piece that has a level keeps it when crafted on (a smithing upgrade)
                stage.setBaseValue(5);
                sword.getItem().onCraftedBy(sword, level, player);
                boolean kept = com.example.mod_template.compat.ItemLevels.levelOf(sword) == craftedLevel;
                // the stars come on top of the level: a level-20 sword, then ★★ = +10 % of it, rough = −5 %
                ItemStack lv2 = new ItemStack(Items.IRON_SWORD);
                com.example.mod_template.compat.ItemLevels.apply(lv2, 20);
                double atLevel = damage(lv2);
                ItemStack rough = lv2.copy();
                ForgeWork.applyStars(lv2, 2);
                ForgeWork.applyStars(rough, 0);
                boolean onTop = Math.abs(damage(lv2) - atLevel * 1.18) < 0.01 && Math.abs(damage(rough) - atLevel * 0.95) < 0.01;
                // Dungeon Difficulty's /power_level rescales the piece: the stars stay on top of the new level
                ItemStack plain30 = new ItemStack(Items.IRON_SWORD);
                com.example.mod_template.compat.ItemLevels.apply(plain30, 30);
                boolean rescaled = false;
                try {
                    Class.forName("net.dungeon_difficulty.logic.ItemScaling").getMethod("rescale", ItemStack.class, int.class)
                        .invoke(null, lv2, 30);
                    rescaled = com.example.mod_template.compat.ItemLevels.levelOf(lv2) == 30
                        && Math.abs(damage(lv2) - damage(plain30) * 1.18) < 0.02;
                } catch (ReflectiveOperationException e) {
                    out.add("rescale threw " + e);
                }
                out.add("★★ sword rescaled 20→30: dmg " + round(damage(lv2)) + " (plain 30: " + round(damage(plain30)) + ")"
                    + (rescaled ? " ok" : " FAIL"));
                onTop &= rescaled;
                // the maker's name stays on what they made
                String name = player.getGameProfile().getName();
                boolean signed = name.equals(com.example.mod_template.craft.Maker.nameOf(lv))
                    && name.equals(com.example.mod_template.craft.Maker.nameOf(sword));
                out.add("maker signed " + signed);
                onTop &= signed;
                // the level: a flawless game makes the maker's +8..+10, a spoiled one about −5 (the maker at level 20 again)
                stage.setBaseValue(20);
                ItemStack poor = forge(level, player, anvil, back, withStick(metal(claymore, 0)),
                    claymore, 0.05f, true);
                int poorLevel = com.example.mod_template.compat.ItemLevels.levelOf(poor);
                boolean levelRange = forgedLevel >= 28 && forgedLevel <= 30 && poorLevel >= 15 && poorLevel <= 22;
                onTop &= levelRange;
                out.add("forged at level 20: flawless → level " + forgedLevel + ", spoiled → level " + poorLevel
                    + (levelRange ? " ok" : " FAIL"));
                out.add("level-20 sword dmg " + round(atLevel) + ", ★★ " + round(damage(lv2)) + ", rough " + round(damage(rough))
                    + (onTop ? " ok" : " FAIL"));
                boolean lvOk = onTop && lvDmg > dmg * 1.5 && craftedLevel >= 15 && craftedLevel <= 30
                    && damage(sword) > swordPlain * 1.4 && armorLevel >= 15 && armorLevel <= 30 && stickPlain && kept;
                ok &= lvOk;
                out.add("at character level 20: forged claymore level " + forgedLevel + " dmg " + round(dmg) + "→" + round(lvDmg)
                    + ", crafted sword level " + craftedLevel + " dmg " + round(swordPlain) + "→" + round(damage(sword))
                    + ", chestplate level " + armorLevel + ", stick none " + stickPlain + ", level kept " + kept + (lvOk ? " ok" : " FAIL"));
            } else {
                out.add("no loot stage or Dungeon Difficulty: item levels not checked");
            }
        } catch (RuntimeException e) {
            ModTemplate.LOGGER.warn("Smith self-test threw", e);
            out.add("threw " + e);
            ok = false;
        } finally {
            for (Profession p : Profession.values()) {
                if (data.isChosen(p)) {
                    data.abandon(p);
                }
            }
            had.forEach((p, l) -> {
                data.choose(p);
                data.setLevel(p, l);
            });
            player.setGameMode(mode);
            if (stage != null) {
                stage.setBaseValue(stageWas);
            }
            player.getInventory().clearContent();
            level.setBlock(back, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(back.relative(Direction.EAST), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        return String.join("; ", out) + (ok ? " (ok)" : " (FAIL)");
    }

    /** The whole way: lay, hammer (blank), heat, strike to the end, tongs, quench or not, release. */
    /** Whether the last {@link #forge} rolled a legendary piece (and so played the Seal of Legend). */
    private static boolean lastLegend;

    private static ItemStack forge(ServerLevel level, ServerPlayer player, ForgeAnvilBlockEntity anvil, BlockPos pos,
                                   List<ItemStack> materials, Item want, float accuracy, boolean quench) {
        return forge(level, player, anvil, pos, materials, want, accuracy, quench, 1f);
    }

    /** The whole way, with the Seal of Legend played to this grade (0..1) if the forging rolls a legendary piece. */
    private static ItemStack forge(ServerLevel level, ServerPlayer player, ForgeAnvilBlockEntity anvil, BlockPos pos,
                                   List<ItemStack> materials, Item want, float accuracy, boolean quench, float seal) {
        lastLegend = false;
        lastNeededSharpen = false;
        lastNeededOil = false;
        lastReheats = 0;
        clearAnvil(anvil);
        lay(level, player, anvil, pos, materials);
        // pick the wanted design among what these materials make
        List<ForgingRecipe> ready = ForgingRecipes.SERVER.readyToForge(anvil.materials());
        for (int i = 0; i < ready.size(); i++) {
            if (ready.get(i).result() == want) {
                anvil.setChoice(i);
            }
        }
        long now = level.getGameTime();
        heatMaterialsForWeld(anvil, now);
        for (int w = 0; w < AnvilWork.WELD_HITS; w++) {
            use(level, player, anvil, pos, new ItemStack(ModItems.FORGE_HAMMER));
        }
        if (!ForgeWork.isBlank(anvil.work())) {
            clearAnvil(anvil);
            return ItemStack.EMPTY;
        }
        anvil.setCalibration(ForgeWork.targetForce(anvil.work()), ForgeWork.targetBalance(anvil.work()));
        for (int i = 0; i < 40 && !ForgeWork.isForged(anvil.work()); i++) {
            ItemStack cur = anvil.work();
            var prof = ForgeMetalLogic.profileFor(cur);
            float ideal = (ForgeWork.effectiveMinForgeTemp(cur, prof) + ForgeWork.effectiveMaxForgeTemp(cur, prof)) * 0.5f;
            if (anvil.striker() == null || ForgeWork.needsReheat(cur)
                || ForgeWork.heatedFlame(cur) != ForgeWork.requiredFlame(cur)
                || ForgeMetalLogic.readStackTemperature(cur, now) < ForgeWork.effectiveMinForgeTemp(cur, prof)) {
                if (ForgeWork.needsReheat(cur)) {
                    lastReheats++;
                }
                ForgeWork.setHeatedFlame(cur, ForgeWork.requiredFlame(cur));
                ForgeWork.setNeedsReheat(cur, false);
                ForgeMetalLogic.writeStackTemperature(cur, ideal, now);
                use(level, player, anvil, pos, new ItemStack(ModItems.FORGE_HAMMER));
            }
            anvil.setLastStrike(now - 10);
            if (ForgeWork.needsFlip(anvil.work())) {
                AnvilWork.strike(player, pos, 1f, AnvilWork.FLIP);
                anvil.setLastStrike(now - 10);
            }
            AnvilWork.strike(player, pos, accuracy, AnvilWork.BLOW);
        }
        if (ForgeWork.legendPending(anvil.work())) {
            lastLegend = true;
            AnvilWork.strike(player, pos, seal, AnvilWork.LEGEND);
        }
        ItemStack tongs = new ItemStack(ModItems.FORGE_TONGS);
        player.setItemInHand(InteractionHand.MAIN_HAND, tongs);
        AnvilWork.use(tongs, level, pos, player, InteractionHand.MAIN_HAND, anvil);
        ItemStack result = quench
            ? ForgeTongsItem.quenchHeld(tongs, 1100, now, level.registryAccess())
            : ForgeTongsItem.releaseMetal(tongs, now + 2000, level.registryAccess());
        ForgeMetalLogic.clearStackTemperature(result);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        lastBare = ForgeWork.isBare(result);
        if (lastBare) {
            result = ForgeWork.finish(result, quench, level.registryAccess());
        }
        // Mandatory finishing pipeline: Grindstone sharpen (weapons) -> Forge Oil (all forged pieces)
        if (ForgeWork.needsSharpen(result)) {
            lastNeededSharpen = true;
            ForgeWork.completeSharpen(result, sharpenGrade);
        }
        if (ForgeWork.needsOil(result)) {
            lastNeededOil = true;
            result = ForgeWork.finalizePiece(result, oilGrade, level.registryAccess());
        }
        return result;
    }

    private static void heatMaterialsForWeld(ForgeAnvilBlockEntity anvil, long now) {
        for (ItemStack m : anvil.materials()) {
            if (ForgeWork.requiresWeldHeat(m)) {
                var prof = ForgeMetalLogic.profileFor(m);
                float target = Math.max(ForgeWork.minWeldTempC(prof) + 80f, ForgeMetalLogic.idealForgeTemp(prof));
                ForgeMetalLogic.writeStackTemperature(m, target, now);
            }
        }
    }

    /** Whether the last {@link #forge} came out of the quench a bare blade that took its fittings cold. */
    private static boolean lastBare;
    /** Whether the last {@link #forge} passed through the mandatory sharpening / oiling stages. */
    private static boolean lastNeededSharpen;
    private static boolean lastNeededOil;
    private static int lastReheats;
    /** How the finishing stages of the next {@link #forge} are sharpened (1..3) and oiled (1..3). */
    private static int sharpenGrade = 3;
    private static int oilGrade = 3;

    private static void lay(ServerLevel level, ServerPlayer player, ForgeAnvilBlockEntity anvil, BlockPos pos, List<ItemStack> materials) {
        player.setShiftKeyDown(true);
        for (ItemStack m : materials) {
            ItemStack hand = m.copy();
            player.setItemInHand(InteractionHand.MAIN_HAND, hand);
            AnvilWork.use(hand, level, pos, player, InteractionHand.MAIN_HAND, anvil);
        }
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    private static void use(ServerLevel level, ServerPlayer player, ForgeAnvilBlockEntity anvil, BlockPos pos, ItemStack hand) {
        player.setItemInHand(InteractionHand.MAIN_HAND, hand);
        AnvilWork.use(hand, level, pos, player, InteractionHand.MAIN_HAND, anvil);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    private static void clearAnvil(ForgeAnvilBlockEntity anvil) {
        anvil.materials().clear();
        anvil.setWork(ItemStack.EMPTY);
        anvil.setChoice(0);
        anvil.setStriker(null);
    }

    private static ForgeAnvilBlockEntity placeAnvil(ServerLevel level, BlockPos back) {
        level.setBlock(back.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(back.relative(Direction.EAST).below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(back, ModBlocks.FORGE_ANVIL.defaultBlockState().setValue(ForgeAnvilBlock.FACING, Direction.EAST)
            .setValue(ForgeAnvilBlock.PART, ForgeAnvilBlock.AnvilPart.BACK), Block.UPDATE_ALL);
        level.setBlock(back.relative(Direction.EAST), ModBlocks.FORGE_ANVIL.defaultBlockState().setValue(ForgeAnvilBlock.FACING, Direction.EAST)
            .setValue(ForgeAnvilBlock.PART, ForgeAnvilBlock.AnvilPart.FRONT), Block.UPDATE_ALL);
        return (ForgeAnvilBlockEntity) level.getBlockEntity(back);
    }

    /**
     * For a look by eye (-PsmithLegendDemo): starred things in the inventory, and a legendary blade on an anvil in
     * front of the player with its Seal of Legend begun.
     */
    private static void legendDemo(ServerLevel level, ServerPlayer player, BlockPos back) {
        PlayerProfessions data = ProfessionService.get(player);
        if (!data.isChosen(Profession.BLACKSMITH)) {
            data.choose(Profession.BLACKSMITH);
        }
        data.setLevel(Profession.BLACKSMITH, 100);
        for (CropQuality q : new CropQuality[] {CropQuality.ONE_STAR, CropQuality.TWO_STARS, CropQuality.THREE_STARS, CropQuality.FOUR_STARS}) {
            ItemStack ingot = new ItemStack(Items.IRON_INGOT, 8);
            CropQuality.writeToStack(ingot, q);
            player.getInventory().add(ingot);
            ItemStack bread = new ItemStack(Items.BREAD, 4);
            CropQuality.writeToStack(bread, q);
            player.getInventory().add(bread);
        }
        ForgeAnvilBlockEntity anvil = placeAnvil(level, back);
        Item claymore = item("paladins:iron_claymore");
        if (claymore == Items.AIR) {
            return;
        }
        clearAnvil(anvil);
        lay(level, player, anvil, back, withStick(metal(claymore, 4)));
        List<ForgingRecipe> ready = ForgingRecipes.SERVER.ready(anvil.materials());
        for (int i = 0; i < ready.size(); i++) {
            if (ready.get(i).result() == claymore) {
                anvil.setChoice(i);
            }
        }
        long now = level.getGameTime();
        heatMaterialsForWeld(anvil, now);
        for (int w = 0; w < AnvilWork.WELD_HITS; w++) {
            use(level, player, anvil, back, new ItemStack(ModItems.FORGE_HAMMER));
        }
        anvil.setCalibration(ForgeWork.targetForce(anvil.work()), ForgeWork.targetBalance(anvil.work()));
        for (int i = 0; i < 40 && ForgeWork.isBlank(anvil.work()) && !ForgeWork.isForged(anvil.work()); i++) {
            ItemStack cur = anvil.work();
            var prof = ForgeMetalLogic.profileFor(cur);
            float ideal = (ForgeWork.effectiveMinForgeTemp(cur, prof) + ForgeWork.effectiveMaxForgeTemp(cur, prof)) * 0.5f;
            if (anvil.striker() == null || ForgeWork.needsReheat(cur)
                || ForgeWork.heatedFlame(cur) != ForgeWork.requiredFlame(cur)) {
                ForgeWork.setHeatedFlame(cur, ForgeWork.requiredFlame(cur));
                ForgeWork.setNeedsReheat(cur, false);
                ForgeMetalLogic.writeStackTemperature(cur, ideal, now);
                use(level, player, anvil, back, new ItemStack(ModItems.FORGE_HAMMER));
            }
            anvil.setLastStrike(now - 10);
            if (ForgeWork.needsFlip(anvil.work())) {
                AnvilWork.strike(player, back, 1f, AnvilWork.FLIP);
                anvil.setLastStrike(now - 10);
            }
            AnvilWork.strike(player, back, 1f, AnvilWork.BLOW);
        }
        ItemStack blade = anvil.work();
        ForgeWork.Work w = ForgeWork.read(blade);
        ForgingRecipe recipe = w == null ? null : ForgeWork.recipeOf(w, ForgingRecipes.SERVER);
        if (!ForgeWork.legendPending(blade) || recipe == null) {
            ModTemplate.LOGGER.info("Legend demo: no legendary roll");
            return;
        }
        player.getInventory().setItem(0, new ItemStack(ModItems.FORGE_HAMMER));
        player.getInventory().selected = 0;
        net.minecraft.world.phys.Vec3 centre = AnvilWork.workCentre(level, back);
        player.connection.teleport(centre.x - 1.3, back.getY(), centre.z, -90f, 55f);
        float temp = ForgeMetalLogic.readStackTemperature(blade, now);
        anvil.setStriker(player.getUUID());
        // begin once the client stands by the anvil
        demoStart = () -> {
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player, new com.example.mod_template.net.ForgePayloads.Start(
                back, BuiltInRegistries.ITEM.getKey(recipe.result()), w.strikes(), w.strikes(), recipe.tier(),
                ForgeWork.complexityOf(recipe).level(), temp, 400, 1130, 1210, 0f, 1, 0, 0, 1f, 1f, 0f,
                com.example.mod_template.forge.ForgeFlame.DRAGON.id(), 0, 1, 2, 2));
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
                new com.example.mod_template.net.ForgePayloads.State(back, w.strikes(), temp, AnvilWork.STATE_LEGEND));
            ModTemplate.LOGGER.info("Legend demo: seal begun at {}", back);
        };
        demoIn = 60;
    }

    private static Runnable demoStart;
    private static int demoIn;

    /** The metal a piece wants and the ore that goes with it, with these stars on both (0 plain). */
    private static ItemStack[] metal(Item piece, int stars) {
        ForgingRecipe r = ForgingRecipes.SERVER.forResult(piece);
        ItemStack plain = new ItemStack(r == null ? Items.IRON_INGOT : r.metal(), r == null ? 4 : r.metalCount());
        ItemStack ore = r == null || r.orePart() == null ? ItemStack.EMPTY : r.orePart().picture();
        if (stars > 0) {
            CropQuality.writeToStack(plain, CropQuality.byLevel(stars));
            if (!ore.isEmpty()) {
                CropQuality.writeToStack(ore, CropQuality.byLevel(stars));
            }
        }
        return ore.isEmpty() ? new ItemStack[] {plain} : new ItemStack[] {plain, ore};
    }

    /** The metal and ore with a stick: an iron claymore's materials. */
    private static List<ItemStack> withStick(ItemStack[] metal) {
        List<ItemStack> out = new ArrayList<>(List.of(metal));
        out.add(new ItemStack(Items.STICK));
        return out;
    }

    private static double damage(ItemStack stack) {
        ItemAttributeModifiers mods = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        double sum = 0;
        for (ItemAttributeModifiers.Entry e : mods.modifiers()) {
            if (e.attribute().is(Attributes.ATTACK_DAMAGE)) {
                sum += e.modifier().amount();
            }
        }
        return sum;
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
    }

    private static String round(double d) {
        return String.valueOf(Math.round(d * 100) / 100.0);
    }
}
