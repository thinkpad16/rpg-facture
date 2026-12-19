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
        // stand right beside the anvil: the anvil only answers within the station reach, and the caller's offset may fall outside it
        net.minecraft.world.phys.Vec3 stood = player.position();
        player.setPos(back.getX() - 0.5, back.getY(), back.getZ() + 0.5);
        try {
            int recipes = ForgingRecipes.SERVER.all().size();
            out.add(recipes + " forging recipes");
            // both books come from the game's recipes (types mod_template:forging / jewelcraft), so recipe tools see them
            int jewels = ForgingRecipes.JEWEL_SERVER.all().size();
            int typed = level.getRecipeManager().getAllRecipesFor(BookRecipe.FORGING).size();
            int typedJewels = level.getRecipeManager().getAllRecipesFor(BookRecipe.JEWELCRAFT).size();
            out.add(jewels + " jewelcraft recipes, " + typed + "+" + typedJewels + " as recipes of the game"
                + (com.example.mod_template.compat.RecipeRewrites.active() ? " (DataRewriter on)" : ""));
            if (typed == 0 || typedJewels == 0 || recipes == 0 || jewels == 0) {
                ok = false;
                out.add("FAIL: the books are not filled from the recipe types");
            }
            Item unique = item("jewelry:unique_fire_ring");
            if (unique != Items.AIR && !ForgingRecipes.JEWEL_SERVER.isForged(unique)) {
                ok = false;
                out.add("FAIL: the unique jewels are not the jeweler's");
            }
            Item claymore = item("paladins:iron_claymore");
            if (claymore == Items.AIR) {
                out.add("no RPG mods loaded: only the book checked");
                return String.join("; ", out) + (ok ? " (ok)" : " (FAIL)");
            }
            int oldLeft = 0;
            for (RecipeHolder<?> h : level.getRecipeManager().getRecipes()) {
                RecipeType<?> t = h.value().getType();
                if ((t == RecipeType.CRAFTING || t == RecipeType.SMITHING)
                    && ForgingRecipes.SERVER.isForged(h.value().getResultItem(level.registryAccess()).getItem())) {
                    oldLeft++;
                }
            }
            boolean arsenalLoaded = item("arsenal:unique_sickle_2") != Items.AIR;
            boolean esLoaded = item("eternal_starlight:deepsilver_sword") != Items.AIR;
            boolean newRecipesOk = ForgingRecipes.SERVER.forResult(Items.IRON_SWORD) != null
                && ForgingRecipes.SERVER.forResult(Items.DIAMOND_CHESTPLATE) != null
                && (!arsenalLoaded || (ForgingRecipes.SERVER.forResult(item("arsenal:unique_sickle_2")) != null
                    && ForgingRecipes.SERVER.forResult(item("arsenal:unique_claymore_1")) != null))
                && (!esLoaded || ForgingRecipes.SERVER.forResult(item("eternal_starlight:deepsilver_sword")) != null);
            ok &= recipes > 350 && oldLeft == 0 && newRecipesOk;
            out.add("old recipes left " + oldLeft + ", new RPG coverage " + (newRecipesOk ? "ok" : "FAIL"));

            if (!data.isChosen(Profession.BLACKSMITH)) {
                data.choose(Profession.BLACKSMITH);
            }
            data.setLevel(Profession.BLACKSMITH, 100);
            ForgeAnvilBlockEntity anvil = placeAnvil(level, back);
            List<String> ambiguous = new ArrayList<>();
            for (ForgingRecipe recipe : ForgingRecipes.SERVER.all()) {
                var exact = ForgingRecipes.SERVER.readyToForge(recipeMats(recipe.result(), 0));
                if (exact.size() != 1 || exact.get(0).result() != recipe.result()) {
                    ambiguous.add(recipe.id().toString());
                }
            }
            ok &= ambiguous.isEmpty();
            out.add("exact forge lookup " + (ambiguous.isEmpty() ? "ok" : "FAIL " + ambiguous));
            if (arsenalLoaded) {
                Item fang = item("arsenal:unique_dagger_1");
                data.setLevel(Profession.BLACKSMITH, 85);
                ItemStack made = forge(level, player, anvil, back, recipeMats(fang, 0), fang, 1f, true);
                boolean fangOk = !made.isEmpty() && made.is(fang);
                ok &= fangOk;
                out.add("Frost Fang level 85 " + (fangOk ? "ok" : "FAIL"));
                clearAnvil(anvil);
                data.setLevel(Profession.BLACKSMITH, 100);
            }

            // 0. the roll: a flawless game +10 levels and the metal's best stars, a spoiled one −5 and ★
            boolean rolls = ForgeWork.rollOffset(1f, 0) == 10 && ForgeWork.rollOffset(0f, 0) == -5
                && ForgeWork.rollOffset(1f, 9) == 10 && ForgeWork.rollOffset(0f, -9) == -5
                && ForgeWork.rollStars(1f, 4, 0) == 4 && ForgeWork.rollStars(1f, 3, 0) == 3 && ForgeWork.rollStars(0f, 4, 0) == 1;
            ok &= rolls;
            out.add("rolls " + (rolls ? "ok" : "FAIL"));

            // 0b. strict 1-metal-per-tier alloy rule + exact-match isolation (iron_dagger NEVER crafts iron_knife!)
            ForgingRecipe cr = ForgingRecipes.SERVER.forResult(claymore);
            Item sunbrass = ModItems.ingotFor(com.example.mod_template.ore.RpgOreTier.SUNBRASS);
            Item glacite = ModItems.ingotFor(com.example.mod_template.ore.RpgOreTier.GLACITE);
            List<ItemStack> claymoreFull = recipeMats(claymore, 0);
            List<ItemStack> claymoreNoAlloy = claymoreFull.stream().filter(s -> !s.is(sunbrass)).toList();
            List<ItemStack> claymoreWrongAlloy = claymoreFull.stream()
                .map(s -> s.is(sunbrass) ? new ItemStack(glacite, s.getCount()) : s.copy()).toList();
            boolean plainRefused = ForgingRecipes.SERVER.readyToForge(claymoreNoAlloy)
                .stream().noneMatch(r -> r.result() == claymore);
            boolean wrongTierRefused = ForgingRecipes.SERVER.readyToForge(claymoreWrongAlloy)
                .stream().noneMatch(r -> r.result() == claymore);
            List<ForgingRecipe> exactMatch = ForgingRecipes.SERVER.readyToForge(claymoreFull);
            boolean exactTierOk = exactMatch.size() == 1 && exactMatch.get(0).result() == claymore;
            Item daggerItem = item("rogues:iron_dagger");
            List<ForgingRecipe> daggerReady = ForgingRecipes.SERVER.readyToForge(recipeMats(daggerItem, 0));
            boolean daggerIsolated = daggerItem == Items.AIR
                || (daggerReady.size() == 1 && daggerReady.get(0).result() == daggerItem);
            boolean ladder = cr != null && cr.alloy() == sunbrass && cr.orePart() != null
                && cr.orePart().count() == Alloys.orePer(cr.metalCount())
                && cr.orePart().ingredient().getItems().length == 1
                && Alloys.required("weapon", 50, Items.NETHERITE_INGOT) == ModItems.ingotFor(com.example.mod_template.ore.RpgOreTier.VERDANTITE)
                && Alloys.required("weapon", 80, ModItems.ingotFor(com.example.mod_template.ore.RpgOreTier.DRACONITE)) == null
                && cr.orePart().forged() && !ForgingRecipes.SERVER.fittings(cr).contains(cr.orePart());
            // Plain ungraded vanilla iron + ★★★ (Blue) sunbrass → miner alloy sets 3.0★ (Blue cap=3)!
            ItemStack ore3 = new ItemStack(sunbrass, cr == null ? 1 : Alloys.orePer(cr.metalCount()));
            CropQuality.writeToStack(ore3, CropQuality.THREE_STARS);
            ItemStack blended = cr == null ? ItemStack.EMPTY : ForgeWork.makeBlank(cr,
                List.of(new ItemStack(Items.IRON_INGOT, cr.metalCount()), ore3), true, level.registryAccess());
            ForgeWork.Work bw = ForgeWork.read(blended);
            boolean blendOk = bw != null && Math.abs(bw.material() - 3.0f) < 1e-3f && ForgeWork.starCap(bw) == 3;
            boolean previewOk = cr != null;
            for (int quality = 1; cr != null && quality <= 4; quality++) {
                List<ItemStack> mats = recipeMats(claymore, quality);
                List<ItemStack> before = mats.stream().map(ItemStack::copy).toList();
                int predicted = ForgeWork.previewStarCap(cr, mats, level.getGameTime());
                previewOk &= mats.size() == before.size();
                for (int i = 0; i < Math.min(before.size(), mats.size()); i++) {
                    previewOk &= ItemStack.matches(before.get(i), mats.get(i));
                }
                var actual = ForgeWork.makeBlank(cr, ForgingRecipes.takeToForge(cr, new ArrayList<>(mats), level.getGameTime()),
                    true, level.registryAccess());
                previewOk &= predicted == ForgeWork.starCap(ForgeWork.read(actual));
                ForgeWork.reassignSmith(actual, false);
                previewOk &= !ForgeWork.read(actual).smith();
            }
            ok &= previewOk;
            out.add("non-destructive material preview and handoff " + (previewOk ? "ok" : "FAIL"));
            ok &= plainRefused && wrongTierRefused && exactTierOk && daggerIsolated && ladder && blendOk;
            out.add("ore wanted: iron alone refused " + plainRefused + ", wrong-tier glacite refused " + wrongTierRefused
                + ", exact sunbrass ok " + exactTierOk + ", daggerIsolated " + daggerIsolated + ", ladder " + (ladder ? "ok" : "FAIL")
                + " (iron claymore lvl " + (cr == null ? "?" : cr.level() + " → "
                + BuiltInRegistries.ITEM.getKey(cr.alloy()).getPath()) + "), metal stars " + (bw == null ? "?" : bw.material())
                + (blendOk ? " ok" : " FAIL"));

            // 0c. mixed-star materials (plain + ★★ + ★★★★ + OreQuality.PURE ★★★★) + hot/star priority in takeToForge + extra quench dips
            if (cr != null) {
                ItemStack ironPlain = new ItemStack(Items.IRON_INGOT, 2);
                ItemStack iron2 = new ItemStack(Items.IRON_INGOT, 1);
                CropQuality.writeToStack(iron2, CropQuality.TWO_STARS);
                ItemStack iron4 = new ItemStack(Items.IRON_INGOT, 2);
                CropQuality.writeToStack(iron4, CropQuality.FOUR_STARS);
                ItemStack pureOre = new ItemStack(sunbrass, Alloys.orePer(cr.metalCount()));
                com.example.mod_template.mining.OreQuality.write(pureOre, com.example.mod_template.mining.OreQuality.PURE);
                boolean oreStarOk = Math.abs(Alloys.starsOf(pureOre) - 4f) < 1e-4f && Alloys.isExplicitlyGraded(pureOre);
                ItemStack mixBlank = ForgeWork.makeBlank(cr, List.of(ironPlain, iron2, iron4, pureOre, new ItemStack(Items.STICK)),
                    true, level.registryAccess());
                ForgeWork.Work mw = ForgeWork.read(mixBlank);
                // 0.4 * ((1+1+2+4+4)/5 = 2.4) + 0.6 * 4.0 = 3.36 -> starCap = 3 (mixed plain iron CANNOT sneak into 4★ Legendary!)
                boolean mixMathOk = mw != null && Math.abs(mw.material() - 3.36f) < 1e-3f
                    && ForgeWork.maxMaterialStar(mixBlank) == 4
                    && ForgeWork.materialDifficulty(mixBlank) > 0.80f
                    && ForgeWork.starCap(mw) == 3
                    && ForgeWork.quenchDipsNeeded(mixBlank) == 1;
                // Mixed with FRACTURED (1★) + unstarred (1★) + 4★ iron + unstarred ore (1★) -> avg = 0.4 * ((1+1+1+4+4)/5 = 2.2) + 0.6 * 1.0 = 1.48, cap=1!
                ItemStack ironFrac = new ItemStack(Items.IRON_INGOT, 1);
                com.example.mod_template.mining.OreQuality.write(ironFrac, com.example.mod_template.mining.OreQuality.FRACTURED);
                ItemStack mixLow = ForgeWork.makeBlank(cr, List.of(ironFrac, new ItemStack(Items.IRON_INGOT, 2), iron4.copy(),
                    new ItemStack(sunbrass, Alloys.orePer(cr.metalCount())), new ItemStack(Items.STICK)), true, level.registryAccess());
                ForgeWork.Work mlw = ForgeWork.read(mixLow);
                boolean mixLowOk = mlw != null && Math.abs(mlw.material() - 1.48f) < 1e-3f
                    && ForgeWork.starCap(mlw) == 1
                    && ForgeWork.maxMaterialStar(mixLow) == 4
                    && ForgeWork.materialDifficulty(mixLow) > 0.30f;
                // takeToForge priority: cold plain iron sits before hot ★★★★ iron; must pick hot ★★★★ first!
                long pNow = level.getGameTime();
                List<ItemStack> pile = new ArrayList<>();
                pile.add(new ItemStack(Items.IRON_INGOT, cr.metalCount())); // cold plain
                ItemStack hot4 = new ItemStack(Items.IRON_INGOT, cr.metalCount());
                CropQuality.writeToStack(hot4, CropQuality.FOUR_STARS);
                ForgeMetalLogic.writeStackTemperature(hot4, 800f, pNow);
                pile.add(hot4);
                for (ForgingRecipe.Part p : cr.needs()) {
                    if (!p.picture().is(Items.IRON_INGOT)) {
                        ItemStack ps = p.picture();
                        if (ForgeWork.requiresWeldHeat(ps)) {
                            ForgeMetalLogic.writeStackTemperature(ps, 800f, pNow);
                        }
                        pile.add(ps);
                    }
                }
                List<ItemStack> picked = ForgingRecipes.takeToForge(cr, pile, pNow);
                boolean pickHotFirst = picked.stream().filter(s -> s.is(Items.IRON_INGOT))
                    .allMatch(s -> Math.abs(Alloys.starsOf(s) - 4f) < 1e-4f
                        && ForgeMetalLogic.readStackTemperature(s, pNow) >= 700f);
                boolean mixAllOk = oreStarOk && mixMathOk && mixLowOk && pickHotFirst;
                ok &= mixAllOk;
                out.add("mixed stars & OreQuality: ore4=" + oreStarOk + ", mix3.36=" + mixMathOk
                    + ", mixLow1.48=" + mixLowOk + ", pickHot4=" + pickHotFirst + (mixAllOk ? " ok" : " FAIL"));
            }

            // 1. Plain unstarred materials strictly cap at ★ without Master's Mark (and Master's Mark rank 2 elevates flawless plain -> ★★!)
            ItemStack plainPiece = forge(level, player, anvil, back, recipeMats(claymore, 0), claymore, 1f, true);
            int plainStars = CropQuality.readFromStack(plainPiece).level();
            // Verify Master's Mark rank 2 elevates flawless plain ★ -> ★★ (and NEVER ★★★!)
            ItemStack masterBlank = cr == null ? ItemStack.EMPTY : ForgeWork.makeBlank(cr, recipeMats(claymore, 0), true, level.registryAccess());
            int masterPlainStars = 0;
            if (!masterBlank.isEmpty()) {
                net.minecraft.nbt.CompoundTag mk = new net.minecraft.nbt.CompoundTag();
                mk.putInt("masters_mark", 2);
                net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    masterBlank, t -> t.put(SmithPerks.MARK, mk));
                var mw0 = ForgeWork.read(masterBlank);
                for (int si = 0; mw0 != null && si < mw0.strikes(); si++) {
                    ForgeWork.strike(masterBlank, 1f, ForgingRecipes.SERVER, level.registryAccess(), level.getGameTime());
                }
                ForgeWork.roll(masterBlank, 100, "Master", level.random);
                masterPlainStars = ForgeWork.outcomeStars(masterBlank, ForgeWork.read(masterBlank));
            }
            boolean plainCapOk = plainPiece.is(claymore) && plainStars == 1 && masterPlainStars == 2
                && com.example.mod_template.alchemy.WeaponOil.coat(plainPiece) == null;
            ok &= plainCapOk;
            out.add("plain materials cap: base=" + plainStars + "★, masterMark=" + masterPlainStars + "★ (not blue!), no poison bug="
                + (com.example.mod_template.alchemy.WeaponOil.coat(plainPiece) == null) + (plainCapOk ? " ok" : " FAIL"));

            // 1b. Blue (★★★) materials + perfect strikes, quenched, sharpened & oiled: ★★★ (+30 %)
            ItemStack piece = forge(level, player, anvil, back, recipeMats(claymore, 3),
                claymore, 1f, true);
            int stars = CropQuality.readFromStack(piece).level();
            double dmg = damage(piece);
            double plain = damage(new ItemStack(claymore));
            // mandatory sharpen + oil stages ran and unlocked the full +30 % bonus + fresh oil coat
            boolean first = piece.is(claymore) && stars == 3 && Math.abs(dmg - plain * 1.30) < 0.01
                && lastNeededSharpen && lastNeededOil && SmithOil.grade(piece) == 3
                && com.example.mod_template.alchemy.WeaponOil.coat(piece) == null
                && ForgeWork.stage(piece).getFloat("finish") == 1f;
            ok &= first;
            out.add("iron claymore 3★ (from 3★ mats) " + stars + "★ dmg " + round(plain) + "→" + round(dmg)
                + " (sharpen=" + lastNeededSharpen + ", oil=" + lastNeededOil + ")" + (first ? " ok" : " FAIL"));
            // No «Насадка» / bare blade: quenched piece advances straight to mandatory sharpen -> oil
            ok &= !lastBare;
            out.add("no bare/seating stage (direct sharpen->oil) " + (!lastBare ? "ok" : "FAIL"));
            // poor sharpen/oil (grade 1) with full seat share (1.0): share(1, 1/3) = 7/9; finer edge later raises to 1.0,
            // worse one later takes nothing away
            sharpenGrade = 1;
            oilGrade = 1;
            ItemStack looseOne = forge(level, player, anvil, back, recipeMats(claymore, 3),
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

            // 2. Pure ★★★★ ingots: Seal of Legend is genuinely rare (~50% on flawless 100%, NEVER guaranteed!);
            // when Seal ignites, >= 80% wins ★★★★ (+50%), 72% loses Seal (★★★), unquenched loses 1★
            int rareIgnites = 0;
            if (cr != null) {
                ItemStack probeBlank = ForgeWork.makeBlank(cr, recipeMats(claymore, 4), true, level.registryAccess());
                var pw0 = ForgeWork.read(probeBlank);
                for (int si = 0; pw0 != null && si < pw0.strikes(); si++) {
                    ForgeWork.strike(probeBlank, 1f, ForgingRecipes.SERVER, level.registryAccess(), level.getGameTime());
                }
                var rng = net.minecraft.util.RandomSource.create(12345L);
                for (int tr = 0; tr < 100; tr++) {
                    ItemStack cp = probeBlank.copy();
                    ForgeWork.roll(cp, 100, "Smith", rng);
                    if (ForgeWork.legendPending(cp)) {
                        rareIgnites++;
                    }
                }
            }
            boolean rarityOk = rareIgnites >= 30 && rareIgnites <= 70;
            ItemStack best = forge(level, player, anvil, back, recipeMats(claymore, 4), claymore, 1f, true, 1f, true);
            boolean legendRolled = lastLegend;
            ItemStack lost = forge(level, player, anvil, back, recipeMats(claymore, 4), claymore, 1f, true, 0.72f, true);
            ItemStack aired = forge(level, player, anvil, back, recipeMats(claymore, 4), claymore, 1f, false, 1f, true);
            int s1 = CropQuality.readFromStack(best).level();
            int sLost = CropQuality.readFromStack(lost).level();
            int s2 = CropQuality.readFromStack(aired).level();
            ForgeWork.finishStage(best, 3);
            boolean legendOk = rarityOk && legendRolled && s1 == 4 && sLost == 3 && s2 == 3
                && Math.abs(damage(best) - plain * 1.50) < 0.01;
            ok &= legendOk;
            out.add("★★★★ metal: rarity " + rareIgnites + "/100, seal played " + legendRolled + ", won → " + s1 + "★ dmg " + round(damage(best))
                + ", 72% lost → " + sLost + "★, left in the air → " + s2 + "★" + (legendOk ? " ok" : " FAIL"));

            // 3. sloppy strikes: ★
            ItemStack sloppy = forge(level, player, anvil, back, recipeMats(claymore, 0),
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
                // Verify 2-hammer gating (wrong hammer refused, right hammer starts without calibration), wrong-flame & reach
                ItemStack testBlank = ForgeWork.makeBlank(dr, mats, true, level.registryAccess());
                anvil.setWork(testBlank);
                long tNow = level.getGameTime();
                var tProf = ForgeMetalLogic.profileFor(testBlank);
                float tIdeal = (ForgeWork.effectiveMinForgeTemp(testBlank, tProf) + ForgeWork.effectiveMaxForgeTemp(testBlank, tProf)) * 0.5f;
                ForgeMetalLogic.writeStackTemperature(testBlank, tIdeal, tNow);
                ForgeWork.setHeatedFlame(testBlank, com.example.mod_template.forge.ForgeFlame.COAL);
                Item wrongHammer = ForgeWork.requiresHeavyHammer(testBlank) ? ModItems.FORGE_HAMMER : ModItems.HEAVY_FORGE_HAMMER;
                Item rightHammer = ForgeWork.requiredHammerItem(testBlank);
                use(level, player, anvil, back, new ItemStack(wrongHammer));
                boolean wrongHammerRefused = anvil.striker() == null;
                ForgeWork.setHeatedFlame(testBlank, com.example.mod_template.forge.ForgeFlame.DRAGON); // wrong for cycle 0 (COAL)
                use(level, player, anvil, back, new ItemStack(rightHammer));
                boolean badFlameRefused = anvil.striker() == null;
                BlockPos farPos = back.offset(0, 0, 5);
                ForgeAnvilBlockEntity farAnvil = placeAnvil(level, farPos);
                farAnvil.setWork(testBlank.copy());
                ForgeWork.setHeatedFlame(farAnvil.work(), com.example.mod_template.forge.ForgeFlame.COAL);
                use(level, player, farAnvil, farPos, new ItemStack(rightHammer));
                boolean farRefused = farAnvil.striker() == null;
                level.setBlock(farPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(farPos.relative(Direction.EAST), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                clearAnvil(anvil);
                boolean gateOk = standaloneOk && craftedOk && wrongHammerRefused && badFlameRefused && farRefused;
                ok &= gateOk;
                out.add("standalone diamond claymore: noBase=" + standaloneOk + ", reheats=" + lastReheats
                    + ", wrongHammerRefused=" + wrongHammerRefused + ", badFlameRefused=" + badFlameRefused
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
                        // Verify strict compartment split: coal -> bottom alcove ONLY, flame bed -> upper firepot ONLY, no free coal
                        double prevX = player.getX(), prevY = player.getY(), prevZ = player.getZ();
                        BlockPos botPos = ForgeHearthBlock.partPos(hOrigin, hFacing, ForgeHearthBlock.HearthPart.X0_Y0_Z1);
                        BlockPos topPos = ForgeHearthBlock.partPos(hOrigin, hFacing, ForgeHearthBlock.HearthPart.X0_Y1_Z1);
                        player.setPos(botPos.getX() + 0.5, botPos.getY(), botPos.getZ() + 1.8);
                        var botHit = new net.minecraft.world.phys.BlockHitResult(
                            net.minecraft.world.phys.Vec3.atCenterOf(botPos), Direction.SOUTH, botPos, false);
                        var topHit = new net.minecraft.world.phys.BlockHitResult(
                            net.minecraft.world.phys.Vec3.atCenterOf(topPos), Direction.SOUTH, topPos, false);
                        ItemStack coalTry = new ItemStack(Items.COAL, 4);
                        player.setItemInHand(InteractionHand.MAIN_HAND, coalTry);
                        level.getBlockState(topPos).useItemOn(coalTry, level, player, InteractionHand.MAIN_HAND, topHit);
                        boolean coalTopBlocked = hearth.fuelTicks() == 0 && coalTry.getCount() == 4;

                        ItemStack soulTry = new ItemStack(Items.SOUL_SAND, 2);
                        player.setItemInHand(InteractionHand.MAIN_HAND, soulTry);
                        level.getBlockState(botPos).useItemOn(soulTry, level, player, InteractionHand.MAIN_HAND, botHit);
                        boolean soulBotBlocked = hearth.flame() == ForgeFlame.COAL && soulTry.getCount() == 2;

                        level.getBlockState(topPos).useItemOn(soulTry, level, player, InteractionHand.MAIN_HAND, topHit);
                        boolean soulTopNoFreeCoal = hearth.flame() == ForgeFlame.SOUL && soulTry.getCount() == 1
                            && hearth.fuelTicks() == 0 && !hearth.ignite();

                        player.setShiftKeyDown(true);
                        player.setItemInHand(InteractionHand.MAIN_HAND, coalTry);
                        player.gameMode.useItemOn(player, level, coalTry, InteractionHand.MAIN_HAND, botHit);
                        boolean coalBotKeptSoul = hearth.flame() == ForgeFlame.SOUL && hearth.fuelTicks() > 0;

                        ItemStack resetCoal = new ItemStack(Items.COAL, 1);
                        player.setItemInHand(InteractionHand.MAIN_HAND, resetCoal);
                        player.gameMode.useItemOn(player, level, resetCoal, InteractionHand.MAIN_HAND, topHit);
                        boolean topShiftReset = hearth.flame() == ForgeFlame.COAL && resetCoal.getCount() == 1;
                        player.setShiftKeyDown(false);
                        hearth.infuseFlame(ForgeFlame.BLAZE);
                        boolean magmaSet = hearth.flame() == ForgeFlame.BLAZE;
                        player.gameMode.useItemOn(player, level, resetCoal, InteractionHand.MAIN_HAND, topHit);
                        boolean plainReset = magmaSet && hearth.flame() == ForgeFlame.COAL && resetCoal.getCount() == 1;
                        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                        player.setPos(prevX, prevY, prevZ);

                        ItemStack blank = ForgeWork.makeBlank(dr, mats, true, level.registryAccess());
                        Item drHammer = ForgeWork.requiredHammerItem(blank);
                        anvil.setWork(blank);
                        long sNow = level.getGameTime();
                        var sProf = ForgeMetalLogic.profileFor(blank);
                        float c0Ideal = (ForgeWork.effectiveMinForgeTemp(blank, sProf) + ForgeWork.effectiveMaxForgeTemp(blank, sProf)) * 0.5f;
                        ForgeWork.setHeatedFlame(blank, ForgeFlame.COAL);
                        ForgeMetalLogic.writeStackTemperature(blank, c0Ideal, sNow);
                        use(level, player, anvil, back, new ItemStack(drHammer));
                        // Strike through cycle 0 (COAL) until cycle 1 requires SOUL
                        for (int k = 0; k < 20 && ForgeWork.requiredFlame(anvil.work()) == ForgeFlame.COAL; k++) {
                            if (anvil.striker() == null) {
                                ForgeMetalLogic.writeStackTemperature(anvil.work(), c0Ideal, sNow);
                                use(level, player, anvil, back, new ItemStack(drHammer));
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
                            && ForgeWork.needsMidQuench(afterC0)
                            && ForgeWork.needsReheat(afterC0) && anvil.striker() == null;
                        int doneAfterC0 = ForgeWork.read(afterC0) != null ? ForgeWork.read(afterC0).done() : -1;
                        int soulMin = ForgeWork.effectiveMinForgeTemp(afterC0, sProf);
                        float midHotTemp = ForgeMetalLogic.readStackTemperature(afterC0, sNow);
                        // Verify hammering before mid-forge quench is refused cleanly
                        use(level, player, anvil, back, new ItemStack(drHammer));
                        boolean midQuenchBlockedAnvil = anvil.striker() == null;
                        clearAnvil(anvil);

                        // Perform real mid-forge quench in a real filled Quench Barrel using Tongs!
                        BlockPos bPos = back.offset(0, 0, -2);
                        var prevBarrel = level.getBlockState(bPos);
                        level.setBlock(bPos, ModBlocks.QUENCH_BARREL.defaultBlockState()
                            .setValue(com.example.mod_template.forge.QuenchBarrelBlock.WATER_LEVEL, 3), 3);
                        ItemStack midTongs = new ItemStack(ModItems.FORGE_TONGS);
                        ForgeTongsItem.clampMetal(midTongs, afterC0, midHotTemp, sNow, level.registryAccess());
                        player.setItemInHand(InteractionHand.MAIN_HAND, midTongs);
                        player.setPos(bPos.getX() + 0.5, bPos.getY(), bPos.getZ() + 1.4);
                        var bHit = new net.minecraft.world.phys.BlockHitResult(
                            new net.minecraft.world.phys.Vec3(bPos.getX() + 0.5, bPos.getY() + 0.85, bPos.getZ() + 0.5),
                            Direction.UP, bPos, false);
                        level.getBlockState(bPos).useItemOn(midTongs, level, player, InteractionHand.MAIN_HAND, bHit);
                        ItemStack afterMidQuench = ForgeTongsItem.getHeldMetal(midTongs, level.registryAccess());
                        float postQuenchTemp = ForgeTongsItem.getHeldTemperature(midTongs, sNow);
                        boolean midQuenchDone = midQuenchBlockedAnvil && !afterMidQuench.isEmpty()
                            && !ForgeWork.needsMidQuench(afterMidQuench) && ForgeWork.needsReheat(afterMidQuench)
                            && postQuenchTemp < ForgeWork.QUENCH_MIN_C;
                        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                        player.setPos(prevX, prevY, prevZ);
                        level.setBlock(bPos, prevBarrel, 3);

                        // Infuse real hearth with SOUL flame, ignite, pump bellows, tick serverTick until ready
                        hearth.addFuel(2400, 8);
                        hearth.infuseFlame(ForgeFlame.SOUL);
                        hearth.ignite();
                        for (int p = 0; p < 4; p++) {
                            hearth.pumpBellows();
                        }
                        hearth.insertMetal(afterMidQuench.isEmpty() ? afterC0 : afterMidQuench, postQuenchTemp);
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
                            clearAnvil(anvil);
                            player.setItemInHand(InteractionHand.OFF_HAND, carryTongs);
                            use(level, player, anvil, back, new ItemStack(drHammer));
                            startedC2 = !ForgeTongsItem.hasHeldMetal(carryTongs)
                                && player.getUUID().equals(anvil.striker()) && !anvil.work().isEmpty();
                            if (startedC2) {
                                player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(drHammer));
                                player.setItemInHand(InteractionHand.MAIN_HAND, carryTongs);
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
                            use(level, player, anvil, back, new ItemStack(drHammer));
                            legacyRecovered = player.getUUID().equals(anvil.striker()) && !ForgeWork.needsReheat(anvil.work());
                            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                            clearAnvil(anvil);
                        }
                        // 4c. Dragon Flame final tempering regression: must complete cleanly even after passive sweep cooling!
                        boolean dragonTemperOk = false;
                        ForgingRecipe t5 = ForgingRecipes.SERVER.all().stream()
                            .filter(r -> r.tier() >= 5 && r.level() >= 75 && "weapon".equals(r.kind()))
                            .findFirst().orElse(null);
                        if (t5 != null) {
                            List<ItemStack> t5Mats = new ArrayList<>();
                            for (ForgingRecipe.Part p : t5.needs()) {
                                t5Mats.add(p.picture());
                            }
                            ItemStack dBlank = ForgeWork.makeBlank(t5, t5Mats, true, level.registryAccess());
                            var dWork = ForgeWork.read(dBlank);
                            int marks = ForgeWork.marksOf(dWork.strikes());
                            // Advance directly to the final Tempering step (always on DRAGON flame for T5 lvl 75+)
                            for (int m = 0; m < marks; m++) {
                                ForgeWork.strike(dBlank, 0.85f, ForgingRecipes.SERVER, level.registryAccess(), sNow);
                            }
                            ForgeWork.setFlipped(dBlank, true);
                            for (int fl = 0; fl < 3; fl++) {
                                if (ForgeWork.needsFlip(dBlank)) {
                                    ForgeWork.recordFlip(dBlank);
                                }
                            }
                            ForgeFlame lastFl = ForgeWork.requiredFlame(dBlank);
                            var dProf = ForgeMetalLogic.profileFor(dBlank);
                            int dMin = ForgeWork.effectiveMinForgeTemp(dBlank, dProf);
                            ForgeWork.setHeatedFlame(dBlank, lastFl);
                            ForgeMetalLogic.writeStackTemperature(dBlank, dMin + 35f, sNow);
                            anvil.setWork(dBlank);
                            use(level, player, anvil, back, new ItemStack(ForgeWork.requiredHammerItem(dBlank)));
                            boolean startedTemper = player.getUUID().equals(anvil.striker());
                            // Simulate tempering blows + 120 ticks of sweep cooling so raw temp would have dipped below dMin!
                            ForgeMetalLogic.writeStackTemperature(anvil.work(), dMin - 40f, sNow);
                            anvil.setLastStrike(sNow - 10);
                            AnvilWork.strike(player, back, 1f, AnvilWork.TEMPER_BLOW);
                            anvil.setLastStrike(sNow - 10);
                            AnvilWork.strike(player, back, 0.9f, AnvilWork.PASSED);
                            boolean finishedTemper = ForgeWork.isForged(anvil.work());
                            float afterTemp = ForgeMetalLogic.readStackTemperature(anvil.work(), sNow);
                            // Also verify bare-hand misclick does NOT destroy the freshly forged hot blade's quench!
                            AnvilWork.takeBack(level, back, player, anvil);
                            boolean bareGuarded = !anvil.work().isEmpty() && ForgeWork.isForged(anvil.work());
                            dragonTemperOk = lastFl == ForgeFlame.DRAGON && startedTemper && finishedTemper
                                && afterTemp >= ForgeWork.QUENCH_MIN_C && bareGuarded;
                            clearAnvil(anvil);
                        }
                        boolean splitOk = coalTopBlocked && soulBotBlocked && soulTopNoFreeCoal && coalBotKeptSoul && topShiftReset && plainReset;
                        soulReheatOk = splitOk && enteredSoul && midQuenchDone && extOk && startedC2 && progressedC2 && legacyRecovered && dragonTemperOk;
                        soulDetail = "splitOk=" + splitOk + " (cTop=" + coalTopBlocked + ",sBot=" + soulBotBlocked
                            + ",noFree=" + soulTopNoFreeCoal + ",cBotKeep=" + coalBotKeptSoul + ",tRst=" + topShiftReset + ",magmaReset=" + plainReset + ")"
                            + ", midQ=" + midQuenchDone
                            + ", enteredSoul=" + enteredSoul + ", ticks=" + ticksUsed
                            + ", extTemp=" + (ext == null ? "null" : Math.round(ext.tempC())) + "/" + soulMin
                            + ", extOk=" + extOk + ", startedC2=" + startedC2 + ", progressedC2=" + progressedC2
                            + ", legacyRecovered=" + legacyRecovered + ", dragonTemperOk=" + dragonTemperOk;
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
            lay(level, player, anvil, back, recipeMats(claymore, 0));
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
                ItemStack lv = forge(level, player, anvil, back, recipeMats(claymore, 3),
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

            // 13. Full datapack stage overrides + bow star scaling + dual legendary chat toggles
            {
                com.google.gson.JsonObject dpJson = com.google.gson.JsonParser.parseString("""
                    {
                      "result": "minecraft:iron_sword",
                      "kind": "weapon",
                      "tier": 1,
                      "level": 0,
                      "metal": { "item": "minecraft:iron_ingot", "count": 2 },
                      "alloy": "none",
                      "stages": {
                        "strikes": 4,
                        "flames": ["coal", "magma", "dragon"],
                        "mid_quench": false,
                        "quench": false,
                        "tempering": 0,
                        "heavy_hammer": true,
                        "sharpen": false,
                        "oil": false
                      }
                    }
                    """).getAsJsonObject();
                ForgingRecipe dp = ForgingRecipe.parse(ModTemplate.id("selftest_datapack"), dpJson);
                boolean dpOk = dp != null && dp.strikes() == 4
                    && ForgeWork.flameSequence(dp).length == 3
                    && ForgeWork.flameSequence(dp)[1] == com.example.mod_template.forge.ForgeFlame.BLAZE
                    && ForgeWork.flameSequence(dp)[2] == com.example.mod_template.forge.ForgeFlame.DRAGON
                    && !ForgeWork.requiresMidQuench(dp)
                    && !ForgeWork.requiresFinalQuench(dp)
                    && ForgeWork.temperingStagesFor(dp, 2.0f) == 0
                    && ForgeWork.requiresHeavyHammer(dp)
                    && !ForgeWork.requiresSharpen(dp)
                    && !ForgeWork.requiresOil(dp);
                if (dpOk) {
                    ItemStack dpBlank = ForgeWork.makeBlank(dp, List.of(new ItemStack(Items.IRON_INGOT, 2)), true, level.registryAccess());
                    dpOk = ForgeWork.totalCycles(dpBlank) == 3
                        && ForgeWork.temperingStagesFor(dpBlank) == 0
                        && ForgeWork.marksOf(dpBlank) == 4
                        && !ForgeWork.requiresMidQuench(dpBlank)
                        && !ForgeWork.requiresFinalQuench(dpBlank)
                        && !ForgeWork.requiresSharpen(dpBlank)
                        && !ForgeWork.requiresOil(dpBlank)
                        && ForgeWork.requiresHeavyHammer(dpBlank);
                    ForgeWork.roll(dpBlank, 0, player.getGameProfile().getName(), level.random);
                    ItemStack instant = ForgeWork.finish(dpBlank, true, level.registryAccess());
                    dpOk &= instant.is(Items.IRON_SWORD) && !ForgeWork.isBlank(instant);
                }
                ItemStack bowPlain = new ItemStack(Items.BOW);
                ItemStack bow4 = new ItemStack(Items.BOW);
                ForgeWork.applyStars(bow4, 4);
                ItemStack bowRough = new ItemStack(Items.BOW);
                ForgeWork.applyStars(bowRough, 0);
                double plainR = rangedAttrDamage(bowPlain);
                double star4Eff = (plainR > 0 ? rangedAttrDamage(bow4) / plainR : 1.0) * SmithCombat.rangedStarMultiplier(bow4);
                double roughEff = (plainR > 0 ? rangedAttrDamage(bowRough) / plainR : 1.0) * SmithCombat.rangedStarMultiplier(bowRough);
                ItemStack noAttr4 = new ItemStack(Items.FISHING_ROD);
                ForgeWork.applyStars(noAttr4, 4);
                boolean bowOk = Math.abs(star4Eff - 1.50) < 1e-3
                    && Math.abs(roughEff - 0.95) < 1e-3
                    && Math.abs(SmithCombat.rangedStarMultiplier(noAttr4) - 1.50) < 1e-4;
                SmithData sd = SmithData.of(player);
                boolean wasOwn = sd.announceOwn();
                sd.setAnnounceOwn(false);
                ForgeWork.broadcastLegendary(player, bow4);
                sd.setAnnounceOwn(true);
                ForgeWork.broadcastLegendary(player, bow4);
                sd.setAnnounceOwn(wasOwn);
                ok &= dpOk && bowOk;
                out.add("datapack stages=" + dpOk + ", bow stars=" + bowOk
                    + " (4★×" + round(star4Eff) + ", rough×" + round(roughEff) + ")"
                    + (dpOk && bowOk ? " ok" : " FAIL"));
            }
            // 9. Run full Miner + Crucible Smelter live verification suite in the same world
            String miningReport = com.example.mod_template.mining.MiningSelfTest.run(level, player);
            boolean miningOk = miningReport.endsWith("(ok)");
            ok &= miningOk;
            out.add("mining=[" + miningReport + "]");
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
            player.setPos(stood.x, stood.y, stood.z);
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
        return forge(level, player, anvil, pos, materials, want, accuracy, quench, seal, false);
    }

    private static ItemStack forge(ServerLevel level, ServerPlayer player, ForgeAnvilBlockEntity anvil, BlockPos pos,
                                   List<ItemStack> materials, Item want, float accuracy, boolean quench, float seal,
                                   boolean forceLegend) {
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
        Item reqHammer = ForgeWork.requiredHammerItem(anvil.work());
        for (int i = 0; i < 40 && !ForgeWork.isForged(anvil.work()); i++) {
            ItemStack cur = anvil.work();
            var prof = ForgeMetalLogic.profileFor(cur);
            float ideal = (ForgeWork.effectiveMinForgeTemp(cur, prof) + ForgeWork.effectiveMaxForgeTemp(cur, prof)) * 0.5f;
            if (anvil.striker() == null || ForgeWork.needsMidQuench(cur) || ForgeWork.needsReheat(cur)
                || ForgeWork.heatedFlame(cur) != ForgeWork.requiredFlame(cur)
                || ForgeMetalLogic.readStackTemperature(cur, now) < ForgeWork.effectiveMinForgeTemp(cur, prof)) {
                if (ForgeWork.needsMidQuench(cur)) {
                    ForgeWork.setNeedsMidQuench(cur, false);
                }
                if (ForgeWork.needsReheat(cur)) {
                    lastReheats++;
                }
                ForgeWork.setHeatedFlame(cur, ForgeWork.requiredFlame(cur));
                ForgeWork.setNeedsReheat(cur, false);
                ForgeMetalLogic.writeStackTemperature(cur, ideal, now);
                if (i == 0 && want == item("arsenal:unique_dagger_1")) {
                    ItemStack tongs = new ItemStack(ModItems.FORGE_TONGS);
                    if (!ForgeTongsItem.clampMetal(tongs, cur, ideal, now, level.registryAccess())) return ItemStack.EMPTY;
                    clearAnvil(anvil);
                    player.setItemInHand(InteractionHand.MAIN_HAND, tongs);
                    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(reqHammer));
                    AnvilWork.use(tongs, level, pos, player, InteractionHand.MAIN_HAND, anvil);
                    if (anvil.striker() == null || ForgeTongsItem.hasHeldMetal(tongs)) return ItemStack.EMPTY;
                } else {
                    use(level, player, anvil, pos, new ItemStack(reqHammer));
                }
            }
            anvil.setLastStrike(now - 10);
            if (ForgeWork.needsFlip(anvil.work())) {
                AnvilWork.strike(player, pos, 1f, AnvilWork.FLIP);
                anvil.setLastStrike(now - 10);
            }
            AnvilWork.strike(player, pos, accuracy, AnvilWork.BLOW);
            if (i == 0 && want == item("arsenal:unique_dagger_1")) {
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(reqHammer));
                if (ForgeWork.read(anvil.work()) == null || ForgeWork.read(anvil.work()).done() == 0) return ItemStack.EMPTY;
            }
        }
        if (forceLegend && ForgeWork.isForged(anvil.work()) && !ForgeWork.legendPending(anvil.work())) {
            ItemStack b = anvil.work().copy();
            ForgeWork.roll(b, com.example.mod_template.compat.ItemLevels.characterLevel(player),
                player.getGameProfile().getName(), level.random, true);
            ForgeWork.noteHeat(b, 1100f);
            anvil.setWork(b);
            anvil.setStriker(player.getUUID());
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
        // Strike packets arrive after the initial interaction, with the hammer still equipped.
        if (!(hand.getItem() instanceof com.example.mod_template.forge.ForgeHammerItem)) {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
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
        lay(level, player, anvil, back, recipeMats(claymore, 4));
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
        Item legHammer = ForgeWork.requiredHammerItem(anvil.work());
        for (int i = 0; i < 40 && ForgeWork.isBlank(anvil.work()) && !ForgeWork.isForged(anvil.work()); i++) {
            ItemStack cur = anvil.work();
            var prof = ForgeMetalLogic.profileFor(cur);
            float ideal = (ForgeWork.effectiveMinForgeTemp(cur, prof) + ForgeWork.effectiveMaxForgeTemp(cur, prof)) * 0.5f;
            if (anvil.striker() == null || ForgeWork.needsReheat(cur)
                || ForgeWork.heatedFlame(cur) != ForgeWork.requiredFlame(cur)) {
                ForgeWork.setHeatedFlame(cur, ForgeWork.requiredFlame(cur));
                ForgeWork.setNeedsReheat(cur, false);
                ForgeMetalLogic.writeStackTemperature(cur, ideal, now);
                use(level, player, anvil, back, new ItemStack(legHammer));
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
        player.getInventory().setItem(0, new ItemStack(legHammer));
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
                com.example.mod_template.forge.ForgeFlame.DRAGON.id(), 0, 1, 2, 2,
                w.material(), ForgeWork.maxMaterialStar(blade), ForgeWork.temperingStagesFor(blade)));
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
                new com.example.mod_template.net.ForgePayloads.State(back, w.strikes(), temp, AnvilWork.STATE_LEGEND));
            ModTemplate.LOGGER.info("Legend demo: seal begun at {}", back);
        };
        demoIn = 60;
    }

    private static Runnable demoStart;
    private static int demoIn;

    /** All materials a recipe wants, with these stars applied to metal &amp; alloy (0 plain). */
    private static List<ItemStack> recipeMats(Item piece, int stars) {
        ForgingRecipe r = ForgingRecipes.SERVER.forResult(piece);
        List<ItemStack> out = new ArrayList<>();
        if (r == null) {
            return out;
        }
        for (ForgingRecipe.Part p : r.needs()) {
            ItemStack st = p.picture();
            if (stars > 0 && (st.is(r.metal()) || (r.alloy() != null && st.is(r.alloy())))) {
                CropQuality.writeToStack(st, CropQuality.byLevel(stars));
            }
            out.add(st);
        }
        return out;
    }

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

    private static double rangedAttrDamage(ItemStack stack) {
        double sum = 0;
        for (ItemAttributeModifiers.Entry e : SmithPerks.modifiers(stack).modifiers()) {
            String name = e.attribute().getRegisteredName();
            if (e.modifier().amount() > 0 && (name.contains("ranged") || name.contains("bow") || name.contains("arrow") || name.contains("projectile"))) {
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
