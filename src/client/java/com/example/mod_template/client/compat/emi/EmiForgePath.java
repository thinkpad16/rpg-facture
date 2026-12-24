package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.smith.ForgeStagePlan;
import com.example.mod_template.smith.ForgeStagePlan.Step;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import com.example.mod_template.unlock.Unlocks;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.Comparison;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

/**
 * One numbered step-by-step card per forged item. Looking a live blank up in EMI (R / U on it) lands here: the blank is
 * matched by the item it becomes (stored in its data), the stage it is at is lit, the stages after it are listed in
 * order. A recipe the player has not opened yet shows only the level it opens at.
 */
final class EmiForgePath {

    private static final int W = 304;
    private static final int ROW_H = 19;
    private static final int TOP = 18;

    private static final Map<String, EmiRecipe> BY_RESULT = new HashMap<>();
    /** The blank the player jumped from (H key or world station); cleared when EMI closes. */
    private static @Nullable ItemStack focus;
    private static boolean tickHooked;
    private static int checkTicks;
    private static final boolean CAPTURE = "1".equals(System.getenv("FALLEN_EDEN_GUIDE_SHOTS"));
    private static final boolean SELF_TEST = Boolean.getBoolean("mod_template.farmerSelfTest");

    private EmiForgePath() {
    }

    @Nullable
    static EmiRecipe pathFor(Item result) {
        return BY_RESULT.get(ForgeStagePlan.keyOf(result));
    }

    /** Remembers the blank to light up in the card opened next. */
    static EmiRecipe forBlank(ItemStack blank, float temperature, long now) {
        EmiRecipe card = BY_RESULT.get(ForgeStagePlan.recipeKey(blank));
        if (card != null) {
            focus = blank.copy();
            ForgeMetalLogic.writeStackTemperature(focus, temperature, now);
        }
        return card;
    }

    /** EMI must tell a blank bound for one item from another, so R / U lead to the right card. */
    static Comparison blankComparison() {
        return Comparison.of(
            (a, b) -> ForgeStagePlan.recipeKey(a.getItemStack()).equals(ForgeStagePlan.recipeKey(b.getItemStack())),
            s -> ForgeStagePlan.recipeKey(s.getItemStack()).hashCode());
    }

    static void register(EmiRegistry registry) {
        BY_RESULT.clear();
        checkTicks = 0;
        if (!tickHooked) {
            tickHooked = true;
            ClientTickEvents.END_CLIENT_TICK.register(mc -> {
                if (SELF_TEST && mc.level != null && mc.player != null && ++checkTicks == 120) {
                    verifyIndex();
                }
                if (SELF_TEST && checkTicks >= 130 && checkTicks < 130 + 10 * 24
                    && "1".equals(System.getenv("FALLEN_EDEN_FARM_SHOTS"))) {
                    int tick = checkTicks - 130;
                    if (tick == 0) mc.setScreen(com.example.mod_template.client.farmer.SeedPreviewScreen.example());
                    if (tick % 24 == 0 && tick > 0 && tick < 216) EmiApi.displayRecipe(EmiFarmer.page(tick / 24 - 1));
                    if (tick == 216) EmiApi.getRecipeManager().getRecipes().stream().filter(EmiGrafting.class::isInstance)
                        .findFirst().ifPresent(EmiApi::displayRecipe);
                    if (tick % 24 == 18) net.minecraft.client.Screenshot.grab(mc.gameDirectory,
                        "farm_review_" + (tick / 24) + ".png", mc.getMainRenderTarget(),
                        message -> ModTemplate.LOGGER.info("Farm preview {}", message.getString()));
                }
                if (EmiAuditShots.ON) {
                    EmiAuditShots.tick(mc);
                }
                if (SELF_TEST && CAPTURE && mc.level != null && mc.player != null && checkTicks >= 130) {
                    captureGuide(mc, checkTicks - 130);
                }
                if (focus != null && (mc.screen == null || !mc.screen.getClass().getName().startsWith("dev.emi.emi."))) {
                    focus = null;
                }
            });
        }
        for (ForgingRecipe r : ForgingRecipes.CLIENT.all()) {
            PathCard card = new PathCard(r);
            BY_RESULT.put(ForgeStagePlan.keyOf(r.result()), card);
            registry.addRecipe(card);
        }
    }

    /** Run only on the dev test client, after EMI has built both lookup indexes. */
    private static void verifyIndex() {
        var index = EmiApi.getRecipeManager();
        int paths = 0;
        for (ForgingRecipe recipe : ForgingRecipes.CLIENT.all()) {
            ItemStack live = blankFor(recipe);
            ForgeMetalLogic.writeStackTemperature(live, 950f, Minecraft.getInstance().level.getGameTime());
            EmiStack probe = EmiStack.of(live);
            EmiRecipe path = pathFor(recipe.result());
            if (path != null && path.getDisplayHeight() <= 158
                && index.getRecipesByInput(probe).contains(path) && index.getRecipesByOutput(probe).contains(path)) paths++;
        }
        var counts = index.getRecipes().stream().filter(r -> r instanceof EmiDrying || r instanceof EmiMortar
            || r instanceof PotionBrewingEmiRecipe || r instanceof EmiJewelcraft || r instanceof EmiFarmer || r instanceof EmiGrafting)
            .collect(java.util.stream.Collectors.groupingBy(r -> r.getClass().getSimpleName(), java.util.stream.Collectors.counting()));
        ModTemplate.LOGGER.info("EMI profession cards {} farmer step {} crop locks {} stale {}", counts,
            EmiGrafting.registeredLevel, com.example.mod_template.unlock.Unlocks.CLIENT.cropBlocks.size(),EmiGrafting.stale());
        long jewelry = index.getRecipes().stream().filter(EmiJewelcraft.class::isInstance).count();
        ModTemplate.LOGGER.info("EMI guide check: blank R/U {}/{}, jewelry {}/{}", paths,
            ForgingRecipes.CLIENT.all().size(), jewelry, ForgingRecipes.JEWEL_CLIENT.all().size());
    }

    /** Optional visual QA on a disposable dev world. Does not change the player's unlocks. */
    private static void captureGuide(Minecraft mc, int ticks) {
        int page = ticks / 35;
        if (page >= 6) return;
        if (ticks % 35 == 0) {
            var index = EmiApi.getRecipeManager();
            EmiRecipe recipe = switch (page) {
                case 0 -> EmiForging.forgingRecipe(BuiltInRegistries.ITEM.get(ResourceLocation.parse("arsenal:unique_dagger_1")));
                case 1 -> EmiForgeStages.stageRecipe(EmiForgeStages.Stage.BLANK);
                case 2 -> index.getRecipes().stream().filter(EmiJewelcraft.class::isInstance)
                    .max(java.util.Comparator.comparingInt(r -> r.getInputs().size())).orElse(null);
                case 3 -> index.getRecipes().stream().filter(EmiDrying.class::isInstance).findFirst().orElse(null);
                case 4 -> index.getRecipes().stream().filter(r -> r.getId() != null &&
                    r.getId().getPath().startsWith("/profession_guide/")).findFirst().orElse(null);
                default -> index.getRecipes().stream().filter(PotionBrewingEmiRecipe.class::isInstance).findFirst().orElse(null);
            };
            if (recipe != null) EmiApi.displayRecipe(recipe);
        } else if (ticks % 35 == 28) {
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, "steps_624c_" + page + ".png",
                mc.getMainRenderTarget(), message -> ModTemplate.LOGGER.info("Guide preview {}", message.getString()));
        }
    }

    private static ItemStack blankFor(ForgingRecipe r) {
        ItemStack b = new ItemStack(ModItems.FORGE_BLANK);
        CompoundTag t = new CompoundTag();
        t.putString("recipe", ForgeStagePlan.keyOf(r.result()));
        t.putString("metal", BuiltInRegistries.ITEM.getKey(r.metal()).toString());
        t.putInt("strikes", Math.max(1, r.strikes()));
        CompoundTag root = new CompoundTag();
        root.put(ForgeWork.KEY, t);
        b.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        return b;
    }

    /** The player's blank for this item: the one jumped from, else the first in hands and inventory. */
    @Nullable
    private static ItemStack liveBlank(String key) {
        if (focus != null && ForgeStagePlan.recipeKey(focus).equals(key)) {
            return focus;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return null;
        }
        Inventory inv = mc.player.getInventory();
        List<ItemStack> all = new ArrayList<>();
        all.add(mc.player.getMainHandItem());
        all.add(mc.player.getOffhandItem());
        all.addAll(inv.items);
        for (ItemStack s : all) {
            ItemStack b = s;
            if (s.getItem() instanceof com.example.mod_template.forge.ForgeTongsItem
                && com.example.mod_template.forge.ForgeTongsItem.hasHeldMetal(s) && mc.level != null) {
                b = com.example.mod_template.forge.ForgeTongsItem.getHeldMetal(s, mc.level.registryAccess()).copy();
                if (ForgeWork.isBlank(b)) {
                    long now = mc.level.getGameTime();
                    ForgeMetalLogic.writeStackTemperature(b, com.example.mod_template.forge.ForgeTongsItem.getHeldTemperature(s, now), now);
                }
            }
            if (!b.isEmpty() && ForgeWork.isBlank(b) && ForgeStagePlan.recipeKey(b).equals(key)) {
                return b;
            }
        }
        return null;
    }

    private static final class PathCard implements EmiRecipe {
        private final ForgingRecipe recipe;
        private final String key;
        private final List<Step> steps;
        private final EmiStack blank;
        private final EmiStack result;

        PathCard(ForgingRecipe recipe) {
            this.recipe = recipe;
            this.key = ForgeStagePlan.keyOf(recipe.result());
            this.steps = ForgeStagePlan.stepsFor(recipe, ForgingRecipes.CLIENT);
            this.blank = EmiStack.of(blankFor(recipe));
            this.result = EmiStack.of(recipe.result());
        }

        /** Rows close up on a long path, so the card stays clear of EMI's own strip below it. */
        private int rowH() {
            return Math.min(ROW_H, (142 - TOP - 4) / steps.size());
        }

        private boolean open() {
            Minecraft mc = Minecraft.getInstance();
            return mc.player != null && Unlocks.canForge(mc.player, recipe.result());
        }

        @Override public dev.emi.emi.api.recipe.EmiRecipeCategory getCategory() { return EmiForgeStages.STAGES_CATEGORY; }
        @Override public ResourceLocation getId() {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(recipe.result());
            return ModTemplate.id("/forge_path/" + id.getNamespace() + "/" + id.getPath());
        }
        @Override public List<EmiIngredient> getInputs() { return List.of(blank); }
        @Override public List<EmiIngredient> getCatalysts() {
            return List.of(EmiStack.of(ModBlocks.FORGE_ANVIL), EmiStack.of(ModBlocks.FORGE_HEARTH),
                EmiStack.of(ModBlocks.QUENCH_BARREL));
        }
        @Override public List<EmiStack> getOutputs() { return List.of(blank, result); }
        @Override public boolean supportsRecipeTree() { return false; }
        @Override public int getDisplayWidth() { return W; }

        @Override
        public int getDisplayHeight() {
            return open() ? TOP + steps.size() * rowH() + 4 : 64;
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            int h = getDisplayHeight();
            EmiForgeWidgets.addCardBackdrop(w, W, h);
            Component name = recipe.result().getDescription();
            if (!open()) {
                EmiForgeWidgets.addBanner(w, W, Component.translatable("emi.mod_template.path.title", name),
                    Component.empty(), 0xFFE8DCC0);
                w.addSlot(result, 8, 28);
                int lvl = Unlocks.CLIENT.forgeLevel(recipe.result());
                EmiForgeWidgets.addWrappedText(w,
                    Component.translatable("emi.mod_template.path.locked", lvl).withStyle(ChatFormatting.DARK_RED),
                    34, 28, W - 44, EmiForgeWidgets.COL_TEXT, 10);
                return;
            }
            ItemStack live = liveBlank(key);
            Minecraft mc = Minecraft.getInstance();
            Step cur = live == null ? null : ForgeStagePlan.current(live, ForgeMetalLogic.readStackTemperature(live, mc.level.getGameTime()));
            boolean ruined = live != null && ForgeWork.isRuined(live);
            int curIdx = cur == null ? -1 : steps.indexOf(cur);
            Component badge = ruined ? Component.translatable("emi.mod_template.path.badge_ruined")
                : curIdx >= 0 ? Component.translatable("emi.mod_template.path.badge_at", curIdx + 1, steps.size())
                : Component.translatable("emi.mod_template.path.badge_start", steps.size());
            EmiForgeWidgets.addBanner(w, W, Component.translatable("emi.mod_template.path.title", name), badge,
                ruined ? EmiForgeWidgets.KEY_RED : curIdx >= 0 ? EmiForgeWidgets.KEY_GREEN : 0xFFE8DCC0);

            for (int i = 0; i < steps.size(); i++) {
                Step s = steps.get(i);
                int y = TOP + i * rowH();
                // 0 = done, 1 = now, 2 = later, 3 = nothing lit yet (first stage is the start)
                int state = curIdx < 0 ? (i == 0 && !ruined ? 1 : 2) : i < curIdx ? 0 : i == curIdx ? 1 : 2;
                boolean startHint = curIdx < 0 && i == 0 && !ruined;
                Component action = null;
                if (s == Step.QUENCH && state == 1 && live != null && ForgeWork.needsMidQuench(live)) {
                    action = Component.translatable("emi.mod_template.path.mid_quench");
                }
                if (s == Step.HEAT && state == 1 && live != null && !ForgeWork.isForged(live) && !ForgeWork.needsMidQuench(live)) {
                    var profile = ForgeMetalLogic.profileFor(live);
                    action = Component.translatable("emi.mod_template.path.heat_live",
                        Component.translatable(ForgeWork.requiredFlame(live).nameKey()),
                        ForgeWork.effectiveMinForgeTemp(live, profile), ForgeWork.effectiveMaxForgeTemp(live, profile));
                }
                w.add(new RowWidget(4, y, W - 8, rowH() - 1, i + 1, s, state, startHint, recipe, action));
                w.addSlot(stationOf(s), 24, y).drawBack(false);
                EmiStack side = sideItem(s);
                if (side != null) {
                    w.addSlot(side, W - 26, y).drawBack(false);
                }
            }
        }

        private EmiStack stationOf(Step s) {
            return switch (s) {
                case PREHEAT, HEAT -> EmiStack.of(ModBlocks.FORGE_HEARTH);
                case QUENCH -> EmiStack.of(ModBlocks.QUENCH_BARREL);
                case SHARPEN -> EmiStack.of(Items.GRINDSTONE);
                default -> EmiStack.of(ModBlocks.FORGE_ANVIL);
            };
        }

        @Nullable
        private EmiStack sideItem(Step s) {
            return switch (s) {
                case PREHEAT -> EmiStack.of(recipe.metal());
                case FUSE -> EmiStack.of(ModItems.FORGE_HAMMER);
                case HEAT -> EmiStack.of(ModItems.FORGE_TONGS);
                case FORGE -> EmiStack.of(ForgeWork.requiredHammerItem(recipe));
                case QUENCH -> EmiStack.of(Items.WATER_BUCKET);
                case FIT -> {
                    List<ForgingRecipe.Part> parts = ForgingRecipes.CLIENT.fittings(recipe);
                    ItemStack pic = parts.isEmpty() ? ItemStack.EMPTY : parts.get(0).picture();
                    yield pic.isEmpty() ? null : EmiStack.of(pic);
                }
                case SHARPEN -> result;
                case OIL -> EmiStack.of(ModItems.FORGE_OIL);
            };
        }
    }

    /** One stage line: number, name, one action line; lit when it is the current stage. Click opens the stage detail. */
    private static final class RowWidget extends Widget {
        private final Bounds bounds;
        private final int num;
        private final Step step;
        private final int state;
        private final boolean startHint;
        private final ForgingRecipe recipe;

        private final Component action;

        RowWidget(int x, int y, int w, int h, int num, Step step, int state, boolean startHint, ForgingRecipe recipe, Component action) {
            this.action = action;
            this.bounds = new Bounds(x, y, w, h);
            this.num = num;
            this.step = step;
            this.state = state;
            this.startHint = startHint;
            this.recipe = recipe;
        }

        @Override
        public Bounds getBounds() {
            return bounds;
        }

        private Component nameC() {
            return Component.translatable("emi.mod_template.path.step." + step.key + ".name");
        }

        private Component doC() {
            if (step == Step.PREHEAT) {
                int min = ForgeWork.minWeldTempC(ForgeMetalLogic.profileFor(new ItemStack(recipe.metal())));
                return Component.translatable("emi.mod_template.path.step.preheat.do", min);
            }
            if (action != null) return action;
            return Component.translatable("emi.mod_template.path.step." + step.key + ".do");
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float delta) {
            Font font = Minecraft.getInstance().font;
            int x = bounds.x();
            int y = bounds.y();
            int w = bounds.width();
            int h = bounds.height();
            boolean hover = bounds.contains(mx, my);
            int bg = state == 1 ? 0x80FFD86A : hover ? 0x30FFFFFF : state == 0 ? 0x18000000 : 0x10000000;
            g.fill(x, y, x + w, y + h, bg);
            if (state == 1) {
                g.fill(x, y, x + w, y + 1, 0xFFC8902C);
                g.fill(x, y + h - 1, x + w, y + h, 0xFFC8902C);
                g.fill(x, y, x + 2, y + h, 0xFFE86A18);
            }
            int chip = state == 0 ? 0xFF4A9A52 : state == 1 ? 0xFFE8A022 : 0xFF6B5A48;
            g.fill(x + 3, y + 1, x + 17, y + h - 1, chip);
            String n = Integer.toString(num);
            g.drawString(font, n, x + 10 - font.width(n) / 2, y + (h - 8) / 2, 0xFFFFFFFF, true);
            int tx = x + 44;
            int right = x + w - 26;
            int nameCol = state == 0 ? 0xFF4A6A4A : state == 1 ? 0xFF6A2A08 : EmiForgeWidgets.COL_TEXT;
            Component nm = nameC();
            g.drawString(font, nm, tx, y + 1, nameCol, false);
            int after = tx + font.width(nm) + 6;
            Component tag = null;
            if (state == 1) {
                tag = Component.translatable(startHint ? "emi.mod_template.path.start" : "emi.mod_template.path.here");
            } else if (state == 0) {
                tag = Component.translatable("emi.mod_template.path.done");
            }
            if (tag != null) {
                int tc = state == 1 ? 0xFFB02800 : 0xFF3A8A42;
                g.drawString(font, tag, after, y + 1, tc, false);
            }
            Component act = doC();
            int avail = right - tx - 2;
            float sc = Math.min(h < 18 ? 0.78f : 0.85f, avail / (float) Math.max(1, font.width(act)));
            g.pose().pushPose();
            g.pose().translate(tx, y + h - 7, 0);
            g.pose().scale(sc, sc, 1f);
            g.drawString(font, act, 0, 0, state == 2 ? EmiForgeWidgets.COL_MUTED : 0xFF3A2A18, false);
            g.pose().popPose();
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mx, int my) {
            if (mx >= bounds.x() + 44 && mx <= bounds.x() + bounds.width() - 30) {
                return ForgeInstruction.details(recipe, step);
            }
            return List.of();
        }

        @Override
        public boolean mouseClicked(int mx, int my, int button) {
            if (button != 0 || !bounds.contains(mx, my)) {
                return false;
            }
            if (mx >= bounds.x() + 20 && mx < bounds.x() + 44 || mx > bounds.x() + bounds.width() - 28) {
                return false; // the item slots handle their own clicks
            }
            EmiRecipe target = switch (step) {
                case PREHEAT -> EmiForgeStages.stageRecipe(EmiForgeStages.Stage.HEAT);
                case FUSE -> EmiForging.forgingRecipe(recipe.result());
                case HEAT -> EmiForgeStages.stageRecipe(EmiForgeStages.Stage.HEAT);
                case FORGE -> EmiForgeStages.stageRecipe(EmiForgeStages.Stage.FORGE);
                case QUENCH -> EmiForgeStages.stageRecipe(EmiForgeStages.Stage.QUENCH);
                case FIT -> EmiForging.forgingRecipe(recipe.result());
                case SHARPEN -> EmiForgeStages.stageRecipe(EmiForgeStages.Stage.SHARPEN);
                case OIL -> EmiForgeStages.stageRecipe(EmiForgeStages.Stage.OIL);
            };
            if (target == null) {
                return false;
            }
            EmiForgeWidgets.clickSound();
            EmiApi.displayRecipe(target);
            return true;
        }
    }
}
