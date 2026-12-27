package com.example.mod_template.client.smith;

import com.example.mod_template.forge.ForgeAnvilBlock;
import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.forge.ForgeCoalPile;
import com.example.mod_template.forge.ForgeFlame;
import com.example.mod_template.forge.ForgeHammerItem;
import com.example.mod_template.forge.ForgeHearthBlock;
import com.example.mod_template.forge.ForgeHearthBlockEntity;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.forge.ForgeTongsItem;
import com.example.mod_template.forge.ForgeToolRackBlock;
import com.example.mod_template.forge.ForgeToolRackBlockEntity;
import com.example.mod_template.forge.IngotPileBlock;
import com.example.mod_template.forge.IngotPileBlockEntity;
import com.example.mod_template.forge.QuenchBarrelBlock;
import com.example.mod_template.forge.QuenchBarrelBlockEntity;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.smith.AnvilWork;
import com.example.mod_template.smith.ForgeOilItem;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import com.example.mod_template.smith.SmithOil;
import com.example.mod_template.unlock.Unlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Forged-brass contextual QoL HUD panel shown when looking at any forge station (Hearth, Anvil, Quench Barrel,
 * Ingot Pile, Grindstone) or carrying heated metal in Forge Tongs. Features an item socket thumbnail, continuous
 * KCD2 blackbody thermal gauges with highlighted forging windows, visual 6-stage journey breadcrumbs, weld/water
 * pips, and a live EMI stage-jump shortcut. Never overlaps active {@link ForgeSession} or {@link SeatSession}.
 */
public final class ForgeInspectHud {

    private ForgeInspectHud() {
    }

    private record Bar(float value, float scaleMin, float scaleMax, float minForge, float maxForge,
                       float overheat, boolean coolStyle) { }

    private record Pips(int total, int filled, int filledCol, int activeCol) { }

    private record CycleRoad(int totalCycles, int currentCycle, boolean needsMidQuench, boolean needsReheat, boolean isForged) { }

    private record Row(Component left, Component right, int leftCol, int rightCol,
                       @Nullable Bar bar, @Nullable Pips pips) {
        Row(Component left, int leftCol) {
            this(left, Component.empty(), leftCol, leftCol, null, null);
        }

        Row(Component left, Component right, int leftCol, int rightCol) {
            this(left, right, leftCol, rightCol, null, null);
        }

        Row(Component left, Component right, int leftCol, int rightCol, Bar bar) {
            this(left, right, leftCol, rightCol, bar, null);
        }

        Row(Component left, int leftCol, Pips pips) {
            this(left, Component.empty(), leftCol, leftCol, null, pips);
        }
    }

    /** A card says at most this: the goal with its progress, the action, what stops it or the risk. */
    private static final int MAX_ROWS = 3;

    private static final class Card {
        final ItemStack icon;
        final Component title;
        final Component badge;
        final int titleCol;
        final int badgeCol;
        final int stageStep; // -1 = none, 0..5 = Blank..Oil
        int accent;
        ForgeUi.PlaqueTheme theme = ForgeUi.PlaqueTheme.IRON_BRASS;
        @Nullable CycleRoad cycleRoad;
        final List<Row> rows = new ArrayList<>();

        Card(ItemStack icon, Component title, Component badge, int titleCol, int badgeCol, int stageStep) {
            this.icon = icon;
            this.title = title;
            this.badge = badge;
            this.titleCol = titleCol;
            this.badgeCol = badgeCol;
            this.stageStep = stageStep;
        }
    }

    public static boolean render(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null
            || mc.options.hideGui || mc.options.keyPlayerList.isDown() || busy()) {
            return false;
        }
        Level level = mc.level;
        long now = level.getGameTime();
        int ticks = (int) (now & 0x7FFFFFFF);
        ItemStack main = mc.player.getMainHandItem();
        ItemStack off = mc.player.getOffhandItem();

        Card card = null;
        if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            card = blockCard(mc, hit, partial);
            if (card != null && com.example.mod_template.client.inspect.InspectEmbed.embedded(level.getBlockState(hit.getBlockPos()))) {
                return true; // drawn inside Jade's tooltip (frame-0 check prevents flicker)
            }
        }
        if (card == null) {
            ItemStack tongs = main.getItem() instanceof ForgeTongsItem && ForgeTongsItem.hasHeldMetal(main) ? main
                : off.getItem() instanceof ForgeTongsItem && ForgeTongsItem.hasHeldMetal(off) ? off : ItemStack.EMPTY;
            if (!tongs.isEmpty()) {
                card = inspectTongs(level, tongs, now, ticks);
            }
        }
        if (card != null) {
            Component emiHint = com.example.mod_template.client.compat.RecipeViewer.PRESENT
                ? Component.translatable("hud.mod_template.inspect.emi_hint",
                    com.example.mod_template.client.profession.ProfessionKeybinds.FORGE_GUIDE.getTranslatedKeyMessage())
                : null;
            drawCard(g, mc.font, card, emiHint, ticks);
            return true;
        }
        return false;
    }

    /** A forging minigame or a station's seat has the screen: no cards then. */
    private static boolean busy() {
        return ForgeSession.current() != null || SeatSession.current() != null
            || SmithWorldSession.current() != null
            || com.example.mod_template.client.mining.MinerWorldSession.current() != null;
    }

    /** The smith's card of the block hit, laid out for Jade's tooltip; null when it has none. */
    @Nullable
    public static com.example.mod_template.client.inspect.InspectPanel blockPanel(BlockHitResult hit, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || busy()) {
            return null;
        }
        Card card = blockCard(mc, hit, partial);
        if (card == null) {
            return null;
        }
        boolean title = !card.title.getString().equals(mc.level.getBlockState(hit.getBlockPos()).getBlock().getName().getString());
        int[] size = measure(mc.font, card, null, true, title);
        return new com.example.mod_template.client.inspect.InspectPanel(size[0], size[1], (g, x, y) -> drawAt(g, mc.font, card,
            null, (int) (mc.level.getGameTime() & 0x7FFFFFFF), x, y, size[0], size[1], true, title));
    }

    /** For the dev check: how many lines the card of the block hit has, 0 without a card. */
    public static int rows(BlockHitResult hit) {
        Minecraft mc = Minecraft.getInstance();
        Card card = blockCard(mc, hit, 0);
        return card == null ? 0 : card.rows.size();
    }

    @Nullable
    private static Card blockCard(Minecraft mc, BlockHitResult hit, float partial) {
        if (hit.getType() != HitResult.Type.BLOCK || mc.player.getEyePosition().distanceToSqr(hit.getLocation()) > 14.44) {
            return null;
        }
        Level level = mc.level;
        long now = level.getGameTime();
        int ticks = (int) (now & 0x7FFFFFFF);
        ItemStack main = mc.player.getMainHandItem();
        ItemStack off = mc.player.getOffhandItem();
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ForgeHearthBlock) {
            return inspectHearth(level, pos, state, main, ticks);
        } else if (state.getBlock() instanceof ForgeAnvilBlock) {
            return inspectAnvil(mc, level, pos, state, main, now, ticks);
        } else if (state.getBlock() instanceof QuenchBarrelBlock) {
            ItemStack barrelHeld = main.getItem() instanceof ForgeTongsItem && ForgeTongsItem.hasHeldMetal(main) ? main
                : off.getItem() instanceof ForgeTongsItem && ForgeTongsItem.hasHeldMetal(off) ? off : main;
            return inspectBarrel(level, pos, state, barrelHeld, now, partial, ticks);
        } else if (state.getBlock() instanceof ForgeToolRackBlock) {
            return inspectToolRack(level, pos, state, main);
        } else if (state.getBlock() instanceof IngotPileBlock) {
            return inspectIngotPile(level, pos, now);
        } else if (state.is(Blocks.GRINDSTONE)) {
            return inspectGrindstone(ForgeWork.needsSharpen(main) ? main : ForgeWork.needsSharpen(off) ? off : main);
        }
        return null;
    }

    // ---------------------------------------------------------------- hearth

    @Nullable
    private static Card inspectHearth(Level level, BlockPos pos, BlockState state, ItemStack held, int ticks) {
        ForgeHearthBlockEntity hearth = ForgeHearthBlock.findController(level, pos, state);
        if (hearth == null) {
            return null;
        }
        int lumps = ForgeCoalPile.lumps(hearth.fuelTicks());
        float hTemp = hearth.hearthTempC();
        int tempCol = hTemp >= 850f ? ForgeUi.COL_WARN : hTemp >= 480f ? ForgeUi.COL_GOLD : ForgeUi.COL_MUTED;

        // Pick hottest workpiece icon if any, else hearth block icon
        ItemStack icon = new ItemStack(ModBlocks.FORGE_HEARTH);
        boolean anyBlank = false;
        float bestT = -1f;
        for (int i = 0; i < ForgeHearthBlockEntity.SLOT_COUNT; i++) {
            ItemStack st = hearth.workpiece(i);
            if (!st.isEmpty()) {
                if (ForgeWork.isBlank(st)) {
                    anyBlank = true;
                }
                if (hearth.workpieceTempC(i) > bestT) {
                    bestT = hearth.workpieceTempC(i);
                    icon = displayIconFor(st);
                }
            }
        }

        Component right = Component.literal(Math.round(hTemp) + "°C  ·  " + lumps + "/" + ForgeCoalPile.MAX_LUMPS);
        ForgeFlame flame = hearth.flame();
        Card card = new Card(icon, Component.translatable("hud.mod_template.inspect.hearth"), right,
            flame == ForgeFlame.COAL ? ForgeUi.COL_GOLD : flame.primaryRgb(), tempCol, anyBlank ? 1 : -1);
        card.theme = ForgeUi.PlaqueTheme.forFlame(flame);
        Row flameRow = flame == ForgeFlame.COAL ? null : new Row(
            Component.translatable("hud.mod_template.inspect.hearth.flame_badge", Component.translatable(flame.nameKey())),
            Component.translatable("hud.mod_template.inspect.hearth.flame_meta",
                Math.max(1, (hearth.flameTicks() + 1199) / 1200), Math.round(flame.maxBlastTempC())),
            flame.primaryRgb(), ForgeUi.COL_CREAM);

        ForgeHearthBlock.HearthPart part = state.getValue(ForgeHearthBlock.PART);
        boolean holdingInfusion = ForgeFlame.fromInfusionItem(held) != null;
        boolean holdingFuel = ForgeMetalLogic.fuelTicksFor(held) > 0;
        if (holdingInfusion && !part.isUpperHearth()) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.hearth.aim_top"), ForgeUi.COL_WARN));
            return card;
        }
        if (holdingFuel && !part.isFuelAlcove() && !(part.isUpperHearth() && flame != ForgeFlame.COAL
            && (held.is(net.minecraft.world.item.Items.COAL) || held.is(net.minecraft.world.item.Items.CHARCOAL)))) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.hearth.aim_bottom"), ForgeUi.COL_WARN));
            return card;
        }
        if (hearth.fuelTicks() <= 0) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.hearth.no_fuel"), ForgeUi.COL_WARN));
            return card;
        }
        if (!hearth.isLit()) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.hearth.unlit"), ForgeUi.COL_WARN));
            return card;
        }
        boolean any = false;
        boolean bellowsSide = state.getValue(ForgeHearthBlock.PART).isBellowsSide();
        for (int i = 0; i < ForgeHearthBlockEntity.SLOT_COUNT; i++) {
            ItemStack st = hearth.workpiece(i);
            if (st.isEmpty()) {
                continue;
            }
            any = true;
            float t = hearth.workpieceTempC(i);
            ForgeMetalLogic.MetalProfile prof = ForgeMetalLogic.profileFor(st);
            boolean rawWeld = ForgeWork.requiresWeldHeat(st);
            boolean isBlank = ForgeWork.isBlank(st) && !ForgeWork.isBare(st) && !ForgeWork.isFinishing(st);
            boolean midQuench = ForgeWork.needsMidQuench(st);
            float minF = isBlank ? ForgeWork.effectiveMinForgeTemp(st, prof) : (prof != null ? prof.minForgeTempC() : 850f);
            float maxF = isBlank ? ForgeWork.effectiveMaxForgeTemp(st, prof) : (prof != null ? prof.maxForgeTempC() : 1130f);
            float overF = isBlank ? ForgeWork.effectiveOverheatTemp(st, prof) : (prof != null ? prof.overheatTempC() : 1210f);
            ForgeFlame reqFlame = isBlank ? ForgeWork.requiredFlame(st) : ForgeFlame.COAL;
            boolean wrongFlame = isBlank && !midQuench && flame != reqFlame;
            float scorch = ForgeWork.scorch(st);
            boolean ruined = ForgeWork.isRuined(st);
            Component status;
            int sCol;
            float minTarget = midQuench ? ForgeWork.QUENCH_MIN_C : (rawWeld ? ForgeWork.minWeldTempC(prof) : minF);
            if (ruined) {
                status = Component.translatable("hud.mod_template.inspect.state.ruined");
                sCol = ForgeUi.COL_RED;
                card.accent = ForgeUi.COL_RED;
            } else if (midQuench && t >= ForgeWork.QUENCH_MIN_C) {
                status = Component.translatable("hud.mod_template.inspect.state.quench_ready", Math.round(t));
                sCol = ForgeUi.COL_CYAN;
                card.accent = ForgeUi.COL_CYAN;
            } else if (wrongFlame) {
                status = Component.translatable("hud.mod_template.inspect.hearth.wrong_flame_src",
                    Component.translatable(reqFlame.nameKey()),
                    Component.translatable(reqFlame.sourceKey()));
                sCol = reqFlame.primaryRgb();
                card.accent = ForgeUi.COL_WARN;
            } else if (t > overF) {
                status = scorch >= ForgeWork.SCORCH_SINGED
                    ? Component.translatable("hud.mod_template.inspect.state.overheat_scorch", Math.round(t), Math.round(scorch * 100))
                    : Component.translatable("hud.mod_template.inspect.state.overheat", Math.round(t));
                sCol = ticks / 4 % 2 == 0 ? ForgeUi.COL_RED : 0xFFFFD0B8;
                card.accent = ticks / 4 % 2 == 0 ? ForgeUi.COL_RED : 0xFFFF8840;
            } else if (t >= minTarget) {
                status = Component.translatable(rawWeld ? "hud.mod_template.inspect.state.weld_ready"
                    : "hud.mod_template.inspect.state.ready", Math.round(t));
                sCol = t <= maxF ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN;
                if (card.accent == 0 && t <= maxF) {
                    card.accent = ForgeUi.COL_GREEN;
                }
            } else if (hTemp < minTarget) {
                status = Component.translatable("hud.mod_template.inspect.state.pump", Math.round(t));
                sCol = ForgeUi.COL_WARN;
            } else {
                status = Component.translatable("hud.mod_template.inspect.state.heating", Math.round(t));
                sCol = ForgeUi.COL_CREAM;
            }
            float scaleMax = Math.max(flame.maxBlastTempC(), Math.max(ForgeMetalLogic.MAX_BLAST_TEMP_C, overF + 50f));
            card.rows.add(new Row(trimName(st.getHoverName(), 28), status, ForgeUi.COL_CREAM, sCol,
                new Bar(t, ForgeMetalLogic.AMBIENT_TEMP_C, scaleMax, minTarget, maxF, overF, false)));
        }
        String hintKey;
        if (bellowsSide) {
            hintKey = "hud.mod_template.inspect.hearth.bellows";
        } else if (holdingInfusion) {
            hintKey = "hud.mod_template.inspect.hearth.infuse_top";
        } else if (holdingFuel && part.isUpperHearth() && flame != ForgeFlame.COAL) {
            hintKey = "hud.mod_template.inspect.hearth.fuel_or_reset";
        } else if (holdingFuel) {
            hintKey = "hud.mod_template.inspect.hearth.add_coal";
        } else if (held.getItem() instanceof ForgeTongsItem) {
            hintKey = ForgeTongsItem.hasHeldMetal(held) ? "hud.mod_template.inspect.hearth.tongs_put"
                : (any ? "hud.mod_template.inspect.hearth.tongs_take" : "hud.mod_template.inspect.hearth.put");
        } else if (part.isFuelAlcove()) {
            hintKey = "hud.mod_template.inspect.hearth.bottom_hint";
        } else {
            hintKey = any ? "hud.mod_template.inspect.hearth.active" : "hud.mod_template.inspect.hearth.put";
        }
        if (card.rows.size() < MAX_ROWS) {
            card.rows.add(new Row(Component.translatable(hintKey), ForgeUi.COL_MUTED));
        }
        if (flameRow != null && card.rows.size() < MAX_ROWS) {
            card.rows.add(0, flameRow);
        }
        return card;
    }

    // ---------------------------------------------------------------- anvil

    @Nullable
    private static Card inspectAnvil(Minecraft mc, Level level, BlockPos pos, BlockState state, ItemStack held, long now, int ticks) {
        BlockPos back = ForgeAnvilBlock.workPos(pos, state);
        if (!(level.getBlockEntity(back) instanceof ForgeAnvilBlockEntity anvil)) {
            return null;
        }
        ItemStack work = anvil.work();
        if (!work.isEmpty()) {
            float temp = ForgeMetalLogic.readStackTemperature(work, now);
            ItemStack icon = displayIconFor(work);
            if (ForgeWork.isBare(work)) {
                Card card = new Card(icon, trimName(work.getHoverName(), 26),
                    Component.translatable("hud.mod_template.inspect.anvil.bare"), ForgeUi.COL_GOLD, ForgeUi.COL_CYAN, 4);
                if (ForgeWork.loose(work) != null) {
                    card.accent = ForgeUi.COL_GOLD;
                    card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.seat_now"),
                        ticks / 6 % 2 == 0 ? ForgeUi.COL_GOLD : ForgeUi.COL_CREAM));
                } else {
                    List<ForgingRecipe.Part> miss = ForgeWork.missingFittings(work, ForgingRecipes.CLIENT);
                    if (!miss.isEmpty()) {
                        card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.missing", formatParts(miss)), ForgeUi.COL_WARN));
                    }
                    card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.fit_hint"), ForgeUi.COL_MUTED));
                }
                return card;
            }
            if (ForgeWork.isRuined(work)) {
                Card card = new Card(icon, trimName(work.getHoverName(), 26),
                    Component.translatable("hud.mod_template.inspect.state.ruined"), ForgeUi.COL_RED, ForgeUi.COL_RED, -1);
                card.accent = ForgeUi.COL_RED;
                card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.ruined_hint"), ForgeUi.COL_WARN));
                return card;
            }
            if (ForgeWork.legendPending(work)) {
                Card card = new Card(icon, trimName(work.getHoverName(), 24),
                    Component.literal("★★★★"), ForgeUi.COL_GOLD,
                    ticks / 6 % 2 == 0 ? ForgeUi.COL_GOLD : 0xFFFFF0A8, 2);
                card.theme = ForgeUi.PlaqueTheme.CRIMSON_DRAGON;
                card.accent = ticks / 6 % 2 == 0 ? ForgeUi.COL_GOLD : 0xFFE8A438;
                card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.legend_pending"), ForgeUi.COL_GOLD));
                card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.legend_warn"), ForgeUi.COL_WARN));
                return card;
            }
            if (ForgeWork.needsSharpen(work)) {
                Card card = new Card(icon, trimName(work.getHoverName(), 24),
                    Component.translatable("hud.mod_template.smith_game.mandatory"), ForgeUi.COL_GOLD, ForgeUi.COL_GOLD, 4);
                card.theme = ForgeUi.PlaqueTheme.forTier(tierOf(work));
                card.accent = ForgeUi.COL_GOLD;
                card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.needs_sharpen"), ForgeUi.COL_GOLD));
                card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.needs_sharpen_how"), ForgeUi.COL_MUTED));
                return card;
            }
            if (ForgeWork.needsOil(work)) {
                Card card = new Card(icon, trimName(work.getHoverName(), 24),
                    Component.translatable("hud.mod_template.smith_game.final"), ForgeUi.COL_CYAN, ForgeUi.COL_GOLD, 5);
                card.theme = ForgeUi.PlaqueTheme.forTier(tierOf(work));
                card.accent = ForgeUi.COL_CYAN;
                card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.needs_oil"), ForgeUi.COL_CYAN));
                card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.needs_oil_how"), ForgeUi.COL_MUTED));
                return card;
            }
            if (ForgeWork.isForged(work)) {
                boolean hotEnough = temp >= ForgeWork.QUENCH_MIN_C;
                int qNeed = ForgeWork.quenchDipsNeeded(work);
                int qDone = ForgeWork.quenchDipsDone(work);
                float qMax = Math.max(ForgeMetalLogic.MAX_BLAST_TEMP_C, temp + 60f);
                Card card = new Card(icon, trimName(work.getHoverName(), 24),
                    Component.literal(Math.round(temp) + "°C"), ForgeUi.COL_GOLD, hotEnough ? ForgeUi.COL_GREEN : ForgeUi.COL_RED, 3);
                card.theme = ForgeUi.PlaqueTheme.forTier(tierOf(work));
                if (ForgeWork.totalCycles(work) >= 2) {
                    card.cycleRoad = new CycleRoad(ForgeWork.totalCycles(work), ForgeWork.currentCycle(work), false, false, true);
                }
                card.accent = hotEnough ? ForgeUi.COL_CYAN : ForgeUi.COL_RED;
                card.rows.add(new Row(
                    Component.translatable(hotEnough ? "hud.mod_template.inspect.anvil.quench_hot"
                        : "hud.mod_template.inspect.anvil.quench_cold"),
                    Component.empty(), hotEnough ? ForgeUi.COL_GREEN : ForgeUi.COL_RED, ForgeUi.COL_CREAM,
                    new Bar(temp, ForgeMetalLogic.AMBIENT_TEMP_C, qMax,
                        ForgeWork.QUENCH_MIN_C, qMax, qMax + 50f, false)));
                if (qNeed > 1) {
                    card.rows.add(new Row(
                        Component.translatable("hud.mod_template.inspect.quench_dips", qDone, qNeed),
                        ForgeUi.COL_CYAN, new Pips(qNeed, qDone, ForgeUi.COL_CYAN, 0xFF70E0FF)));
                }
                return card;
            }
            if (ForgeWork.isBlank(work)) {
                ForgeWork.Work w = ForgeWork.read(work);
                ForgingRecipe rec = w == null ? null : ForgeWork.recipeOf(w, ForgingRecipes.CLIENT);
                ForgeMetalLogic.MetalProfile prof = ForgeMetalLogic.profileFor(work);
                float minF = ForgeWork.effectiveMinForgeTemp(work, prof);
                float maxF = ForgeWork.effectiveMaxForgeTemp(work, prof);
                float overF = ForgeWork.effectiveOverheatTemp(work, prof);
                ForgeFlame reqFlame = ForgeWork.requiredFlame(work);
                ForgeFlame curFlame = ForgeWork.heatedFlame(work);
                boolean needsMidQuench = ForgeWork.needsMidQuench(work);
                boolean needsReheat = ForgeWork.needsReheat(work) || temp < minF;
                boolean wrongFlame = !needsMidQuench && curFlame != reqFlame;
                boolean needsHeavy = ForgeWork.requiresHeavyHammer(work);
                ItemStack reqHammerStack = new ItemStack(ForgeWork.requiredHammerItem(work));
                var mcPlayer = Minecraft.getInstance().player;
                boolean hammerOk = ForgeWork.matchesRequiredHammer(work, held)
                    || (mcPlayer != null && ForgeWork.matchesRequiredHammer(work, mcPlayer.getOffhandItem()));
                int tier = rec != null ? rec.tier() : ForgeWork.tier(work);
                int step = needsMidQuench ? 3 : (needsReheat || wrongFlame) ? 1 : 2;
                Component right = Component.literal((w != null ? w.done() + "/" + w.strikes() + "  " : "") + Math.round(temp) + "°C");
                Card card = new Card(icon, trimName(work.getHoverName(), 24), right,
                    tierColor(tier), needsMidQuench ? ForgeUi.COL_CYAN : temp > overF ? ForgeUi.COL_RED : !needsReheat ? ForgeUi.COL_GREEN : ForgeUi.COL_MUTED, step);
                card.theme = ForgeUi.PlaqueTheme.forTier(tier);
                if (ForgeWork.totalCycles(work) >= 2) {
                    card.cycleRoad = new CycleRoad(ForgeWork.totalCycles(work), ForgeWork.currentCycle(work), needsMidQuench, needsReheat, false);
                }
                card.accent = needsMidQuench ? ForgeUi.COL_CYAN : temp > overF ? ForgeUi.COL_RED : (wrongFlame || !hammerOk) ? ForgeUi.COL_WARN
                    : !needsReheat ? ForgeUi.COL_GOLD : 0;

                Component stateLine;
                int stateCol;
                if (needsMidQuench) {
                    boolean hotQ = temp >= ForgeWork.QUENCH_MIN_C;
                    stateLine = Component.translatable(hotQ ? "hud.mod_template.inspect.anvil.mid_quench"
                        : "hud.mod_template.inspect.anvil.mid_quench_cold");
                    stateCol = hotQ ? ForgeUi.COL_CYAN : ForgeUi.COL_RED;
                } else if (ForgeWork.needsFlip(work)) {
                    stateLine = Component.translatable("hud.mod_template.inspect.anvil.flip");
                    stateCol = ForgeUi.COL_GOLD;
                } else if (wrongFlame) {
                    stateLine = Component.translatable("hud.mod_template.inspect.hearth.wrong_flame_src",
                        Component.translatable(reqFlame.nameKey()),
                        Component.translatable(reqFlame.sourceKey()));
                    stateCol = reqFlame.primaryRgb();
                } else if (needsReheat) {
                    stateLine = Component.translatable("hud.mod_template.inspect.anvil.need_flame_src",
                        Math.round(minF), Component.translatable(reqFlame.nameKey()),
                        Component.translatable(reqFlame.sourceKey()));
                    stateCol = reqFlame == ForgeFlame.COAL ? ForgeUi.COL_WARN : reqFlame.primaryRgb();
                } else if (temp > overF) {
                    stateLine = Component.translatable("hud.mod_template.forge.overheat_badge");
                    stateCol = ticks / 4 % 2 == 0 ? ForgeUi.COL_RED : 0xFFFFD0B8;
                } else if (!hammerOk) {
                    stateLine = Component.translatable("hud.mod_template.inspect.anvil.need_hammer",
                        reqHammerStack.getHoverName());
                    stateCol = ForgeUi.COL_WARN;
                } else if (w != null && ForgeWork.temperingStagesFor(work) > 0 && w.done() >= ForgeWork.marksOf(work)) {
                    stateLine = Component.translatable("hud.mod_template.inspect.anvil.strike_temper");
                    stateCol = ForgeUi.COL_GOLD;
                } else {
                    stateLine = Component.translatable("hud.mod_template.inspect.anvil.strike");
                    stateCol = ForgeUi.COL_GREEN;
                }
                Component cycRight = Component.literal((ForgeWork.currentCycle(work) + 1) + "/" + ForgeWork.totalCycles(work) + " ")
                    .append(Component.translatable(reqFlame.nameKey()));
                float scaleMax = Math.max(ForgeMetalLogic.MAX_BLAST_TEMP_C, overF + 50f);
                card.rows.add(new Row(stateLine, cycRight, stateCol, reqFlame.primaryRgb(),
                    new Bar(temp, ForgeMetalLogic.AMBIENT_TEMP_C, scaleMax,
                        needsMidQuench ? ForgeWork.QUENCH_MIN_C : minF, maxF, overF, false)));

                // Required Hammer readout (Light Forge Hammer vs Heavy Sledgehammer — zero manual calibration!)
                float scorch = ForgeWork.scorch(work);
                boolean singed = scorch >= ForgeWork.SCORCH_SINGED;
                Component hLeft = Component.translatable("hud.mod_template.inspect.anvil.req_hammer",
                    reqHammerStack.getHoverName());
                Row hammerRow = new Row(hLeft,
                    hammerOk ? Component.translatable("hud.mod_template.inspect.anvil.spec_ok")
                        : Component.translatable("hud.mod_template.inspect.anvil.hammer_swap"),
                    hammerOk ? ForgeUi.COL_GREEN : (needsHeavy ? ForgeUi.COL_GOLD : ForgeUi.COL_CYAN),
                    hammerOk ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN);
                if (!hammerOk || !singed) { // a singed blank with the right hammer: the scale matters more
                    card.rows.add(hammerRow);
                }

                if (w != null && w.smith() && (hammerOk || !singed)) {
                    int cap = ForgeWork.remainingStarCap(w.material(), ForgeWork.scorch(work));
                    int peak = ForgeWork.maxMaterialStar(work);
                    float md = ForgeWork.materialDifficulty(w.material(), peak);
                    String capStars = "★".repeat(cap) + "☆".repeat(Math.max(0, 4 - cap));
                    int mCol = cap >= 4 ? ForgeUi.COL_GOLD : cap == 3 ? ForgeUi.COL_CYAN : ForgeUi.COL_WARN;
                    card.rows.add(new Row(
                        Component.translatable("hud.mod_template.inspect.anvil.alloy_stars",
                            String.format(java.util.Locale.ROOT, "%.1f", w.material()), capStars),
                        md >= 0.45f ? Component.translatable("hud.mod_template.inspect.anvil.legend_hard") : Component.empty(),
                        mCol, 0xFFE088FF));
                }
                if (singed) {
                    card.rows.add(new Row(
                        Component.translatable("hud.mod_template.forge.scorch_badge", Math.round(scorch * 100)),
                        scorch >= ForgeWork.SCORCH_BURNT ? ForgeUi.COL_RED : ForgeUi.COL_WARN));
                }
                return card;
            }
            // Finished item lying on anvil
            var st = ForgeWork.stage(work);
            int pct = st == null ? 100 : Math.round(ForgeWork.share(st.getFloat("seat"), st.getFloat("finish")) * 100);
            boolean needsFinish = st != null && st.getFloat("finish") < 0.99f;
            boolean needsSharpen = needsFinish && ForgeWork.finishedBySharpening(work);
            boolean needsOil = needsFinish && !ForgeWork.finishedBySharpening(work) && SmithOil.oilable(work);
            Card card = new Card(icon, trimName(work.getHoverName(), 24),
                st == null ? Component.empty() : Component.literal(pct + "%"),
                ForgeUi.COL_GOLD, pct >= 100 ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN, (needsOil || needsSharpen) ? 5 : -1);
            if (needsOil || needsSharpen) {
                card.accent = ForgeUi.COL_GOLD;
            }
            String finishKey = needsOil ? "hud.mod_template.inspect.anvil.oil_hint"
                : needsSharpen ? "hud.mod_template.inspect.anvil.sharpen_hint"
                : "hud.mod_template.inspect.anvil.take";
            card.rows.add(new Row(Component.translatable(finishKey), (needsOil || needsSharpen) ? ForgeUi.COL_GOLD : ForgeUi.COL_MUTED));
            return card;
        }

        // No work yet: inspect laid materials
        List<ItemStack> mats = anvil.materials();
        if (mats.isEmpty()) {
            boolean relevant = held.getItem() instanceof ForgeHammerItem || held.getItem() instanceof ForgeTongsItem
                || ForgeMetalLogic.isHeatableMetal(held) || ForgeVisuals.isGear(held)
                || held.getItem() instanceof ForgeOilItem || ForgeWork.isFinishing(held);
            if (!relevant) {
                return null;
            }
            Card card = new Card(new ItemStack(ModBlocks.FORGE_ANVIL),
                Component.translatable("hud.mod_template.inspect.anvil"), Component.empty(),
                ForgeUi.COL_GOLD, ForgeUi.COL_CREAM, -1);
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.empty"), ForgeUi.COL_MUTED));
            return card;
        }
        AnvilPlan layout = AnvilPlan.of(anvil);
        List<ForgingRecipe> ready = layout.ready();
        if (!ready.isEmpty()) {
            int idx = Math.floorMod(anvil.choice(), ready.size());
            ForgingRecipe r = ready.get(idx);
            boolean open = mc.player == null || Unlocks.canForge(mc.player, r.result());
            Component countTag = ready.size() > 1
                ? Component.literal((idx + 1) + "/" + ready.size() + "  ").append(tierLabel(r.tier()))
                : tierLabel(r.tier());
            Card card = new Card(new ItemStack(r.result()), trimName(r.result().getDescription(), 22), countTag,
                open ? ForgeUi.COL_GOLD : ForgeUi.COL_RED, tierColor(r.tier()), 0);
            card.theme = ForgeUi.PlaqueTheme.forTier(r.tier());
            ForgeWork.ColdMetal cold = open ? ForgeWork.coldestUnheatedMetal(r, mats, now) : null;
            if (!open) {
                card.accent = ForgeUi.COL_RED;
                card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.locked", r.level()), ForgeUi.COL_RED));
            } else if (cold != null) {
                ForgeMetalLogic.MetalProfile cp = ForgeMetalLogic.profileFor(cold.stack());
                float cMax = cp != null ? cp.maxForgeTempC() : 1080f;
                float cOver = cp != null ? cp.overheatTempC() : 1180f;
                card.accent = ForgeUi.COL_WARN;
                card.rows.add(new Row(
                    Component.translatable("hud.mod_template.inspect.anvil.weld_cold",
                        trimName(cold.stack().getHoverName(), 16), Math.round(cold.tempC()), cold.minWeldC()),
                    Component.empty(), ForgeUi.COL_WARN, ForgeUi.COL_RED,
                    new Bar(cold.tempC(), ForgeMetalLogic.AMBIENT_TEMP_C, ForgeMetalLogic.MAX_BLAST_TEMP_C,
                        cold.minWeldC(), cMax, cOver, false)));
                card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.weld_cold_hint"), ForgeUi.COL_MUTED));
            } else if (anvil.weldHits() > 0) {
                card.accent = ForgeUi.COL_GOLD;
                card.rows.add(new Row(
                    Component.translatable("hud.mod_template.inspect.anvil.welding", anvil.weldHits(), AnvilWork.WELD_HITS),
                    ForgeUi.COL_GOLD,
                    new Pips(AnvilWork.WELD_HITS, anvil.weldHits(), ForgeUi.COL_GOLD, 0xFFE8C878)));
            } else {
                card.accent = ForgeUi.COL_GREEN;
                card.rows.add(new Row(Component.translatable(ready.size() > 1 ? "hud.mod_template.inspect.anvil.forge_multi"
                    : "hud.mod_template.inspect.anvil.forge"), ForgeUi.COL_GREEN));
            }
            if (open && cold == null) { // a cold metal first; the rest matters once it is hot
                if (mc.player != null && !mc.player.getAbilities().instabuild && Unlocks.level(mc.player, Profession.BLACKSMITH) == 0) {
                    card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.no_stars"), ForgeUi.COL_WARN));
                } else {
                    int cap = ForgeWork.previewStarCap(r, mats, now);
                    card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.material_cap"),
                        Component.literal("★".repeat(cap) + "☆".repeat(4 - cap)), ForgeUi.COL_CREAM,
                        cap == 4 ? ForgeUi.COL_GOLD : cap == 3 ? ForgeUi.COL_CYAN : cap == 2 ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN));
                }
                boolean needsHeavy = ForgeWork.requiresHeavyHammer(r);
                ItemStack reqH = new ItemStack(ForgeWork.requiredHammerItem(r));
                ForgeFlame[] seq = ForgeWork.flameSequence(r);
                var flames = Component.empty();
                for (int fi = 0; fi < seq.length; fi++) {
                    if (fi > 0) {
                        flames.append(Component.literal("→").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
                    }
                    flames.append(Component.translatable(seq[fi].nameKey()).withStyle(seq[fi].chatColor()));
                }
                card.rows.add(new Row(
                    Component.translatable("hud.mod_template.inspect.anvil.req_hammer", reqH.getHoverName()),
                    flames,
                    needsHeavy ? ForgeUi.COL_GOLD : ForgeUi.COL_CYAN, ForgeUi.COL_CREAM));
            }
            return card;
        }
        ForgingRecipe r = layout.suggestion();
        if (r != null) {
            List<ForgingRecipe.Part> miss = ForgingRecipes.missingToForge(r, mats);
            Card card = new Card(new ItemStack(r.result()), trimName(r.result().getDescription(), 22),
                tierLabel(r.tier()), ForgeUi.COL_WARN, tierColor(r.tier()), 0);
            card.theme = ForgeUi.PlaqueTheme.forTier(r.tier());
            if (mc.player != null && !Unlocks.canForge(mc.player, r.result())) {
                card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.locked", r.level()), ForgeUi.COL_RED));
            }
            int room = MAX_ROWS - card.rows.size();
            for (int i = 0; i < miss.size(); i++) {
                ForgingRecipe.Part part = miss.get(i);
                if (i == room - 1 && miss.size() > room) { // the rest of the list in the last line
                    card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.missing",
                        formatParts(miss.subList(i, miss.size()))), ForgeUi.COL_CREAM));
                    break;
                }
                ItemStack pic = part.picture();
                Component name = pic.isEmpty() ? Component.literal(part.key()) : pic.getHoverName();
                card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.missing", name),
                    Component.literal("×" + part.count()), ForgeUi.COL_CREAM, ForgeUi.COL_WARN));
            }
            return card;
        }
        Card card = new Card(new ItemStack(ModBlocks.FORGE_ANVIL),
            Component.translatable("hud.mod_template.inspect.anvil"), Component.empty(),
            ForgeUi.COL_GOLD, ForgeUi.COL_CREAM, -1);
        card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.anvil.nothing"), ForgeUi.COL_RED));
        return card;
    }

    // ---------------------------------------------------------------- barrel

    @Nullable
    private static Card inspectBarrel(Level level, BlockPos pos, BlockState state, ItemStack held, long now, float partial, int ticks) {
        if (!(level.getBlockEntity(pos) instanceof QuenchBarrelBlockEntity barrel)) {
            return null;
        }
        int wl = state.getValue(QuenchBarrelBlock.WATER_LEVEL);
        ItemStack icon = barrel.hasItem() ? displayIconFor(barrel.storedItem()) : new ItemStack(ModBlocks.QUENCH_BARREL);
        boolean activeQuench = barrel.hasItem() || (held.getItem() instanceof ForgeTongsItem && ForgeTongsItem.hasHeldMetal(held));
        Card card = new Card(icon, Component.translatable("hud.mod_template.inspect.barrel"),
            barrel.infusion() != null ? Component.translatable("hud.mod_template.inspect.barrel.infusion")
                : Component.translatable("hud.mod_template.inspect.barrel.water", wl, 3),
            ForgeUi.COL_GOLD, wl > 0 ? ForgeUi.COL_CYAN : ForgeUi.COL_RED, activeQuench ? 3 : -1);
        if (barrel.hasItem()) {
            card.theme = ForgeUi.PlaqueTheme.forTier(tierOf(barrel.storedItem()));
        } else if (held.getItem() instanceof ForgeTongsItem && ForgeTongsItem.hasHeldMetal(held)) {
            ItemStack in = ForgeTongsItem.getHeldMetal(held, level.registryAccess());
            card.theme = ForgeUi.PlaqueTheme.forTier(tierOf(in));
            if (ForgeWork.totalCycles(in) >= 2 && (ForgeWork.needsMidQuench(in) || ForgeWork.isForged(in))) {
                card.cycleRoad = new CycleRoad(ForgeWork.totalCycles(in), ForgeWork.currentCycle(in),
                    ForgeWork.needsMidQuench(in), ForgeWork.needsReheat(in), ForgeWork.isForged(in));
            }
        }

        if (barrel.infusion() != null) {
            card.accent = ForgeUi.COL_GOLD;
            card.rows.add(new Row(Component.translatable("item.mod_template.quench_infusion_" + barrel.infusion().id()), ForgeUi.COL_CREAM));
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.barrel.infusion_dip"), ForgeUi.COL_GREEN));
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.barrel.infusion_back"), ForgeUi.COL_MUTED));
            return card;
        }

        // Visual water level pips
        card.rows.add(new Row(
            Component.translatable("hud.mod_template.inspect.barrel.water_label"),
            wl > 0 ? ForgeUi.COL_CYAN : ForgeUi.COL_WARN,
            new Pips(3, wl, 0xFF4CC4F0, 0xFF3A4E5C)));

        if (barrel.hasItem()) {
            ItemStack st = barrel.storedItem();
            float t = barrel.itemTempC();
            boolean cool = t <= ForgeMetalLogic.AMBIENT_TEMP_C + 15f;
            if (cool) {
                card.accent = ForgeUi.COL_GREEN;
            }
            card.rows.add(new Row(trimName(st.getHoverName(), 28), Component.literal(Math.round(t) + "°C"),
                ForgeUi.COL_CREAM, cool ? ForgeUi.COL_GREEN : ForgeUi.COL_CYAN,
                new Bar(t, ForgeMetalLogic.AMBIENT_TEMP_C, 1100f, 20f, 1100f, 1200f, true)));
            String key = cool
                ? (ForgeWork.isForged(st) ? "hud.mod_template.inspect.barrel.take_reheat"
                    : ForgeWork.needsSharpen(st) ? "hud.mod_template.inspect.barrel.take_sharpen"
                    : ForgeWork.needsOil(st) ? "hud.mod_template.inspect.barrel.take_oil"
                    : "hud.mod_template.inspect.barrel.take")
                : wl > 0 ? "hud.mod_template.inspect.barrel.cooling" : "hud.mod_template.inspect.barrel.dry";
            card.rows.add(new Row(Component.translatable(key), cool ? ForgeUi.COL_GREEN : wl > 0 ? ForgeUi.COL_CYAN : ForgeUi.COL_RED));
            return card;
        }
        if (held.getItem() instanceof ForgeTongsItem && ForgeWork.legendPending(ForgeTongsItem.getHeldMetal(held, level.registryAccess()))) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.tongs.seal"), ForgeUi.COL_GOLD));
            return card;
        }
        if (wl <= 0) {
            card.accent = ForgeUi.COL_WARN;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.barrel.fill"), ForgeUi.COL_WARN));
            return card;
        }
        if (held.getItem() instanceof ForgeTongsItem && ForgeTongsItem.hasHeldMetal(held)) {
            ItemStack inner = ForgeTongsItem.getHeldMetal(held, level.registryAccess());
            float t = ForgeTongsItem.getHeldTemperature(held, now);
            boolean midQ = ForgeWork.needsMidQuench(inner);
            boolean finQ = ForgeWork.isForged(inner);
            if (midQ || finQ) {
                boolean hot = t >= ForgeWork.QUENCH_MIN_C;
                card.accent = !hot ? ForgeUi.COL_RED : midQ ? ForgeUi.COL_CYAN : ForgeUi.COL_GREEN;
                if (!hot) {
                    card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.barrel.quench_cold", Math.round(t)), ForgeUi.COL_RED));
                } else if (midQ) {
                    ForgeFlame nextFl = ForgeWork.requiredFlame(inner);
                    card.rows.add(new Row(
                        Component.translatable("hud.mod_template.inspect.barrel.mid_ready", Math.round(t)),
                        Component.translatable(nextFl.nameKey()),
                        ForgeUi.COL_CYAN, nextFl.primaryRgb()));
                } else {
                    card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.barrel.quench_ready", Math.round(t)), ForgeUi.COL_GREEN));
                }
            } else {
                card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.barrel.dip"), ForgeUi.COL_CYAN));
            }
        }
        return card;
    }

    // ---------------------------------------------------------------- tool rack

    @Nullable
    private static Card inspectToolRack(Level level, BlockPos pos, BlockState state, ItemStack held) {
        BlockPos lower = ForgeToolRackBlock.lowerPos(pos, state);
        if (!(level.getBlockEntity(lower) instanceof ForgeToolRackBlockEntity rack)) {
            return null;
        }
        int count = (rack.hasHammer() ? 1 : 0) + (rack.hasTongs() ? 1 : 0);
        Card card = new Card(new ItemStack(ModBlocks.FORGE_TOOL_RACK),
            Component.translatable("hud.mod_template.inspect.tool_rack"),
            Component.literal(count + "/2"),
            ForgeUi.COL_GOLD, count == 2 ? ForgeUi.COL_GREEN : ForgeUi.COL_CREAM, -1);
        card.rows.add(new Row(
            Component.translatable("hud.mod_template.inspect.tool_rack.hammer"),
            rack.hasHammer() ? trimName(rack.hammerStack().getHoverName(), 22)
                : Component.translatable("hud.mod_template.inspect.tool_rack.empty_slot"),
            ForgeUi.COL_CREAM, rack.hasHammer() ? ForgeUi.COL_GREEN : ForgeUi.COL_MUTED));
        card.rows.add(new Row(
            Component.translatable("hud.mod_template.inspect.tool_rack.tongs"),
            Component.translatable(rack.hasTongs() ? "hud.mod_template.inspect.tool_rack.present"
                : "hud.mod_template.inspect.tool_rack.empty_slot"),
            ForgeUi.COL_CREAM, rack.hasTongs() ? ForgeUi.COL_GREEN : ForgeUi.COL_MUTED));
        boolean holdingTool = held.getItem() instanceof ForgeHammerItem || held.getItem() instanceof ForgeTongsItem;
        card.rows.add(new Row(Component.translatable(holdingTool
            ? "hud.mod_template.inspect.tool_rack.hang"
            : "hud.mod_template.inspect.tool_rack.take"), ForgeUi.COL_MUTED));
        return card;
    }

    // ---------------------------------------------------------------- ingot pile

    @Nullable
    private static Card inspectIngotPile(Level level, BlockPos pos, long now) {
        if (!(level.getBlockEntity(pos) instanceof IngotPileBlockEntity pile) || pile.isEmpty()) {
            return null;
        }
        ItemStack top = pile.peekTop();
        float hot = pile.hottestTemp(now);
        boolean burning = hot >= ForgeMetalLogic.BURN_HAZARD_TEMP_C;
        Card card = new Card(top.isEmpty() ? new ItemStack(Items.IRON_INGOT) : top.copyWithCount(1),
            Component.translatable("hud.mod_template.inspect.ingot_pile"),
            Component.literal(pile.count() + "/" + IngotPileBlockEntity.MAX_INGOTS),
            ForgeUi.COL_GOLD, ForgeUi.COL_CREAM, -1);
        if (burning) {
            card.accent = ForgeUi.COL_WARN;
        }
        if (!top.isEmpty()) {
            Component right = hot >= 120f ? Component.literal(Math.round(hot) + "°C") : Component.empty();
            card.rows.add(new Row(trimName(top.getHoverName(), 26), right, ForgeUi.COL_CREAM, burning ? ForgeUi.COL_RED : ForgeUi.COL_WARN));
        }
        card.rows.add(new Row(Component.translatable(burning
            ? "hud.mod_template.inspect.ingot_pile.hot"
            : "hud.mod_template.inspect.ingot_pile.hint"), burning ? ForgeUi.COL_WARN : ForgeUi.COL_MUTED));
        return card;
    }

    // ---------------------------------------------------------------- grindstone

    @Nullable
    private static Card inspectGrindstone(ItemStack held) {
        if (ForgeWork.needsSharpen(held)) {
            Card card = new Card(displayIconFor(held),
                Component.translatable("hud.mod_template.inspect.grindstone"),
                Component.translatable("hud.mod_template.smith_game.mandatory"),
                ForgeUi.COL_GOLD, ForgeUi.COL_GOLD, 4);
            card.theme = ForgeUi.PlaqueTheme.forTier(tierOf(held));
            card.accent = ForgeUi.COL_GOLD;
            card.rows.add(new Row(trimName(held.getHoverName(), 28), ForgeUi.COL_CREAM));
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.grindstone.mandatory"), ForgeUi.COL_GOLD));
            return card;
        }
        if (held.isEmpty() || !held.isDamageableItem() || ForgeWork.isBlank(held)) {
            return null;
        }
        boolean worn = held.getMaxDamage() > 0 && held.getDamageValue() >= held.getMaxDamage() * 0.75f;
        boolean sharp = ForgeWork.finishedBySharpening(held);
        if (!sharp && !worn) {
            return null;
        }
        var stage = ForgeWork.stage(held);
        boolean needsFinish = sharp && stage != null && stage.getFloat("finish") < 0.99f;
        Card card = new Card(held.copyWithCount(1),
            Component.translatable("hud.mod_template.inspect.grindstone"), trimName(held.getHoverName(), 20),
            ForgeUi.COL_GOLD, ForgeUi.COL_CREAM, needsFinish ? 5 : -1);
        if (needsFinish) {
            card.accent = ForgeUi.COL_GOLD;
        }
        if (sharp) {
            card.rows.add(new Row(Component.translatable(needsFinish ? "hud.mod_template.inspect.grindstone.stage"
                : "hud.mod_template.inspect.grindstone.sharpen"), needsFinish ? ForgeUi.COL_GOLD : ForgeUi.COL_GREEN));
        }
        if (worn) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.grindstone.resmelt"), ForgeUi.COL_WARN));
        }
        return card;
    }

    // ---------------------------------------------------------------- tongs

    @Nullable
    private static Card inspectTongs(Level level, ItemStack tongs, long now, int ticks) {
        ItemStack held = ForgeTongsItem.getHeldMetal(tongs, level.registryAccess());
        if (held.isEmpty()) {
            return null;
        }
        float temp = ForgeTongsItem.getHeldTemperature(tongs, now);
        ForgeMetalLogic.MetalProfile prof = ForgeMetalLogic.profileFor(held);
        boolean isBlank = ForgeWork.isBlank(held) && !ForgeWork.isBare(held) && !ForgeWork.isFinishing(held);
        float minF = isBlank ? ForgeWork.effectiveMinForgeTemp(held, prof) : (prof != null ? prof.minForgeTempC() : 850f);
        float maxF = isBlank ? ForgeWork.effectiveMaxForgeTemp(held, prof) : (prof != null ? prof.maxForgeTempC() : 1130f);
        float overF = isBlank ? ForgeWork.effectiveOverheatTemp(held, prof) : (prof != null ? prof.overheatTempC() : 1210f);
        int tCol = temp > overF ? (ticks / 4 % 2 == 0 ? ForgeUi.COL_RED : 0xFFFFD0B8)
            : temp >= minF ? ForgeUi.COL_GREEN : temp >= ForgeWork.QUENCH_MIN_C ? ForgeUi.COL_WARN : ForgeUi.COL_MUTED;
        int step = ForgeWork.legendPending(held) ? 2 : (ForgeWork.isForged(held) || ForgeWork.needsMidQuench(held)) ? 3 : (isBlank ? (temp >= minF ? 2 : 1) : -1);

        Card card = new Card(displayIconFor(held), trimName(held.getHoverName(), 26),
            Component.literal(Math.round(temp) + "°C"), ForgeUi.COL_GOLD, tCol, step);
        if (ForgeWork.isBlank(held)) {
            card.theme = ForgeUi.PlaqueTheme.forTier(tierOf(held));
            if (ForgeWork.totalCycles(held) >= 2 && (isBlank || ForgeWork.isForged(held))) {
                card.cycleRoad = new CycleRoad(ForgeWork.totalCycles(held), ForgeWork.currentCycle(held),
                    ForgeWork.needsMidQuench(held), ForgeWork.needsReheat(held), ForgeWork.isForged(held));
            }
        }
        if (temp > overF) {
            card.accent = ForgeUi.COL_RED;
        }

        Component sub;
        int subCol;
        if (ForgeWork.isRuined(held)) {
            sub = Component.translatable("hud.mod_template.inspect.anvil.ruined_hint");
            subCol = ForgeUi.COL_RED;
        } else if (ForgeWork.legendPending(held)) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.tongs.seal"), ForgeUi.COL_GOLD));
            return card;
        } else if (ForgeWork.needsMidQuench(held)) {
            boolean hot = temp >= ForgeWork.QUENCH_MIN_C;
            sub = Component.translatable(hot ? "hud.mod_template.inspect.tongs.mid_quench"
                : "hud.mod_template.inspect.tongs.quench_cold");
            subCol = hot ? ForgeUi.COL_CYAN : ForgeUi.COL_RED;
            card.accent = hot ? ForgeUi.COL_CYAN : ForgeUi.COL_RED;
        } else if (ForgeWork.isForged(held)) {
            boolean hot = temp >= ForgeWork.QUENCH_MIN_C;
            sub = Component.translatable(hot ? "hud.mod_template.inspect.tongs.quench" : "hud.mod_template.inspect.tongs.quench_cold");
            subCol = hot ? ForgeUi.COL_CYAN : ForgeUi.COL_RED;
            card.accent = hot ? ForgeUi.COL_CYAN : ForgeUi.COL_RED;
        } else if (isBlank) {
            ForgeFlame reqFl = ForgeWork.requiredFlame(held);
            if (temp > overF) {
                sub = Component.translatable("hud.mod_template.forge.overheat_badge");
                subCol = ForgeUi.COL_RED;
            } else if (ForgeWork.heatedFlame(held) != reqFl) {
                sub = Component.translatable("hud.mod_template.inspect.hearth.wrong_flame_src",
                    Component.translatable(reqFl.nameKey()),
                    Component.translatable(reqFl.sourceKey()));
                subCol = reqFl.primaryRgb();
            } else if (temp < minF) {
                sub = Component.translatable("hud.mod_template.inspect.anvil.need_flame_src",
                    Math.round(minF), Component.translatable(reqFl.nameKey()),
                    Component.translatable(reqFl.sourceKey()));
                subCol = reqFl == ForgeFlame.COAL ? ForgeUi.COL_WARN : reqFl.primaryRgb();
            } else {
                sub = Component.translatable("hud.mod_template.inspect.tongs.to_anvil");
                subCol = ForgeUi.COL_GREEN;
                card.accent = ForgeUi.COL_GREEN;
            }
        } else if (ForgeWork.requiresWeldHeat(held)) {
            int req = ForgeWork.minWeldTempC(prof);
            boolean hot = temp >= req;
            sub = Component.translatable(hot ? "hud.mod_template.inspect.tongs.weld_ready"
                : "hud.mod_template.inspect.tongs.weld_heat", req);
            subCol = hot ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN;
            if (hot) {
                card.accent = ForgeUi.COL_GREEN;
            }
        } else {
            sub = Component.translatable("hud.mod_template.inspect.tongs.release");
            subCol = ForgeUi.COL_MUTED;
        }
        float barMin = (ForgeWork.isForged(held) || ForgeWork.needsMidQuench(held)) ? ForgeWork.QUENCH_MIN_C
            : ForgeWork.requiresWeldHeat(held) ? ForgeWork.minWeldTempC(prof) : minF;
        float tScaleMax = Math.max(ForgeMetalLogic.MAX_BLAST_TEMP_C, overF + 50f);
        card.rows.add(new Row(sub, Component.empty(), subCol, subCol,
            new Bar(temp, ForgeMetalLogic.AMBIENT_TEMP_C, tScaleMax, barMin, maxF, overF, false)));
        if (ForgeWork.isForged(held)) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.tongs.release_cost"), ForgeUi.COL_WARN));
        }
        if (ForgeWork.needsMidQuench(held) && ForgeWork.midQuenchDipsNeeded(held) > 1) {
            int qNeed = ForgeWork.midQuenchDipsNeeded(held);
            int qDone = ForgeWork.midQuenchDipsDone(held);
            card.rows.add(new Row(
                Component.translatable("hud.mod_template.inspect.quench_dips", qDone, qNeed),
                ForgeUi.COL_CYAN, new Pips(qNeed, qDone, ForgeUi.COL_CYAN, 0xFF70E0FF)));
        } else if (ForgeWork.isForged(held) && ForgeWork.quenchDipsNeeded(held) > 1) {
            int qNeed = ForgeWork.quenchDipsNeeded(held);
            int qDone = ForgeWork.quenchDipsDone(held);
            card.rows.add(new Row(
                Component.translatable("hud.mod_template.inspect.quench_dips", qDone, qNeed),
                ForgeUi.COL_CYAN, new Pips(qNeed, qDone, ForgeUi.COL_CYAN, 0xFF70E0FF)));
        }
        return card;
    }

    // ---------------------------------------------------------------- drawing

    private static void drawCard(GuiGraphics g, Font font, Card card, @Nullable Component emiHint, int ticks) {
        int sw = g.guiWidth();
        int[] size = measure(font, card, emiHint, false, true);
        int w = size[0];
        int totalH = size[1];
        int top = com.example.mod_template.client.inspect.InspectEmbed.top();
        // Fit the whole plaque, including long localized rows, at large GUI scales.
        float scale = Math.min(1f, Math.min((sw - 16f) / w, (g.guiHeight() - 35f - top) / (totalH + 7)));
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1f);
        int x0 = Math.round((sw / scale - w) / 2f);
        int y0 = Math.round(top / scale);
        drawAt(g, font, card, emiHint, ticks, x0, y0, w, totalH, false, true);
        g.pose().popPose();
    }

    /**
     * The card's size: {w, h}. Embedded (inside Jade's tooltip) it has no plaque, socket or margins of its own, and
     * the title only when it is not the block's own name, which the tooltip already shows.
     */
    private static int[] measure(Font font, Card card, @Nullable Component emiHint, boolean embedded, boolean title) {
        int padX = embedded ? 0 : 7;
        int badgeW = card.badge.getString().isEmpty() ? 0 : font.width(card.badge) + (embedded ? 10 : 14);
        int headerW = (embedded ? 0 : 22) + (title ? font.width(card.title) : 0) + badgeW + padX * 2;
        int w = Math.max(embedded ? (card.stageStep >= 0 ? 220 : 140) : card.stageStep >= 0 ? 260 : 216, headerW);
        for (Row r : card.rows) {
            int lw = font.width(r.left());
            int rw = r.right().getString().isEmpty() ? 0 : font.width(r.right()) + 12;
            int pipW = r.pips() != null ? (r.pips().total() * 14 + 14) : 0;
            w = Math.max(w, lw + Math.max(rw, pipW) + padX * 2);
        }
        if (emiHint != null) {
            w = Math.max(w, font.width(emiHint) + padX * 2);
        }
        int h = embedded ? (title || badgeW > 0 ? 14 : 0) : 26; // header (+ socket) + divider
        if (card.stageStep >= 0) {
            h += embedded ? 15 : 16;
        }
        if (card.cycleRoad != null) {
            h += 14;
        }
        for (Row r : card.rows) {
            h += r.bar() != null ? 21 : 12;
        }
        if (emiHint != null) {
            h += 14;
        }
        h += embedded ? -2 : 3;
        return new int[]{w, h};
    }

    private static void drawAt(GuiGraphics g, Font font, Card card, @Nullable Component emiHint, int ticks,
                               int x0, int y0, int w, int totalH, boolean embedded, boolean title) {
        int padX = embedded ? 0 : 7;
        int y;
        if (embedded) {
            boolean badge = !card.badge.getString().isEmpty();
            if (title) {
                g.drawString(font, card.title, x0, y0 + 1, card.titleCol, true);
            }
            if (badge) {
                int bw = font.width(card.badge);
                g.drawString(font, card.badge, title ? x0 + w - bw : x0, y0 + 1, card.badgeCol, true);
            }
            y = y0;
            if (title || badge) {
                g.fill(x0, y0 + 11, x0 + w, y0 + 12, 0x40FFFFFF);
                y += 14;
            }
        } else {
            ForgeUi.drawPlaque(g, x0, y0, w, totalH, card.theme, card.accent);
            ForgeUi.drawItemSocket(g, x0 + 6, y0 + 5, card.icon, card.theme);
            g.drawString(font, card.title, x0 + 28, y0 + 9, card.titleCol, true);
            if (!card.badge.getString().isEmpty()) {
                int bw = font.width(card.badge);
                g.drawString(font, card.badge, x0 + w - padX - bw, y0 + 9, card.badgeCol, true);
            }
            y = y0 + 25;
            ForgeUi.drawDivider(g, x0 + 5, y, w - 10, card.theme);
            y += 3;
        }

        if (card.stageStep >= 0) {
            ForgeUi.drawStageStrip(g, font, x0 + padX, y, w - padX * 2, card.stageStep, ticks);
            y += 15;
        }
        if (card.cycleRoad != null) {
            CycleRoad cr = card.cycleRoad;
            ForgeUi.drawCycleRoadmap(g, font, x0 + padX, y, w - padX * 2,
                cr.totalCycles(), cr.currentCycle(), cr.needsMidQuench(), cr.needsReheat(), cr.isForged(), ticks);
            y += 14;
        }

        for (Row r : card.rows) {
            g.drawString(font, r.left(), x0 + padX, y, r.leftCol(), true);
            if (!r.right().getString().isEmpty()) {
                int rw = font.width(r.right());
                g.drawString(font, r.right(), x0 + w - padX - rw, y, r.rightCol(), true);
            } else if (r.pips() != null) {
                Pips p = r.pips();
                int pipW = 10;
                int gap = 4;
                int totalPipW = p.total() * pipW + (p.total() - 1) * gap;
                ForgeUi.drawPips(g, x0 + w - padX - totalPipW, y + 2, p.total(), p.filled(),
                    p.filledCol(), p.activeCol(), 0xFF3A2E24, pipW, 5, gap);
            }
            if (r.bar() != null) {
                Bar b = r.bar();
                ForgeUi.drawHeatGauge(g, x0 + padX, y + 11, w - padX * 2, 5,
                    b.value(), b.scaleMin(), b.scaleMax(), b.minForge(), b.maxForge(), b.overheat(), b.coolStyle(), ticks);
                y += 21;
            } else {
                y += 12;
            }
        }

        if (emiHint != null) {
            ForgeUi.drawDivider(g, x0 + 5, y, w - 10, card.theme);
            g.drawString(font, emiHint, x0 + padX, y + 3, 0xFFDAB464, false);
        }
    }

    private static ItemStack displayIconFor(ItemStack stack) {
        if (ForgeWork.isBlank(stack)) {
            ForgeWork.Work w = ForgeWork.read(stack);
            if (w != null) {
                ItemStack res = new ItemStack(BuiltInRegistries.ITEM.get(w.recipe()));
                if (!res.isEmpty()) {
                    return res;
                }
            }
        }
        return stack.copyWithCount(1);
    }

    private static int tierOf(ItemStack stack) {
        if (ForgeWork.isBlank(stack)) {
            return ForgeWork.tier(stack);
        }
        ForgingRecipe r = ForgingRecipes.CLIENT.forResult(stack.getItem());
        return r != null ? r.tier() : 2;
    }

    private static Component tierLabel(int tier) {
        return Component.translatable(tier >= 5 ? "hud.mod_template.tier.5"
            : tier == 4 ? "hud.mod_template.tier.4"
            : tier == 3 ? "hud.mod_template.tier.3" : "hud.mod_template.tier.2");
    }

    private static int tierColor(int tier) {
        return tier >= 5 ? ForgeUi.COL_GOLD : tier == 4 ? ForgeUi.COL_EPIC : tier == 3 ? ForgeUi.COL_CYAN : ForgeUi.COL_CREAM;
    }

    private static Component trimName(Component c, int maxChars) {
        String s = c.getString();
        return s.length() <= maxChars ? c : Component.literal(s.substring(0, maxChars - 1) + "…");
    }

    private static String formatParts(List<ForgingRecipe.Part> parts) {
        StringBuilder sb = new StringBuilder();
        int shown = Math.min(3, parts.size());
        for (int i = 0; i < shown; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            ForgingRecipe.Part p = parts.get(i);
            ItemStack pic = p.picture();
            String name = pic.isEmpty() ? p.key() : pic.getHoverName().getString();
            if (name.length() > 16) {
                name = name.substring(0, 15) + "…";
            }
            sb.append(p.count()).append("× ").append(name);
        }
        if (parts.size() > shown) {
            sb.append(" +").append(parts.size() - shown);
        }
        return sb.toString();
    }
}
