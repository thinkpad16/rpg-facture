package com.example.mod_template.client.compat.emi;

import com.example.mod_template.forge.ForgeMetalLogic;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * Illuminated medieval-codex widgets shared across all Blacksmithing EMI categories: warm parchment card backdrops,
 * riveted dark-iron &amp; brass headers, clickable stage chips with step badges, beveled navigation buttons, true
 * blackbody temperature spectrum bars with live cursor °C readout, and cleanly wrapped explanatory text blocks.
 */
final class EmiForgeWidgets {

    static final int PARCHMENT_TOP = 0xFFF3EAD7;
    static final int PARCHMENT_BOT = 0xFFE5D7B8;
    static final int BANNER_TOP = 0xFF322319;
    static final int BANNER_BOT = 0xFF1D140E;
    static final int BG_CHIP_TOP = 0xFF3E2D20;
    static final int BG_CHIP_BOT = 0xFF261B13;
    static final int BG_CHIP_HOVER_TOP = 0xFF5D422A;
    static final int BG_CHIP_HOVER_BOT = 0xFF3D2A19;
    static final int BORDER_DARK = 0xFF5A4022;
    static final int BORDER_BRASS = 0xFF9C7434;
    static final int BORDER_BRIGHT = 0xFFF2C85B;
    static final int COL_TITLE = 0xFFFFD86A;
    static final int COL_TEXT = 0xFF2A2018;
    static final int COL_MUTED = 0xFF635344;
    static final int COL_ACCENT = 0xFF8C3914;
    static final int COL_RULE = 0x557A5828;
    static final int KEY_BG = 0xFF2B211A;
    static final int KEY_GOLD = 0xFFE8B442;
    static final int KEY_CYAN = 0xFF4EC8EC;
    static final int KEY_GREEN = 0xFF62C86A;
    static final int KEY_RED = 0xFFE45440;
    static final int KEY_PURPLE = 0xFFC272F4;

    private EmiForgeWidgets() {
    }

    /**
     * Clickable 18×18 forged-bronze chip with a high-contrast step badge and beveled brass rim. Left-clicking opens the
     * linked EMI stage recipe (or category) immediately so players can drill into any forging step right inside EMI.
     */
    static final class StageChipWidget extends Widget {
        private final Bounds bounds;
        private final EmiStack icon;
        private final int stepNum;
        private final List<Component> tooltip;
        private final @Nullable Supplier<EmiRecipe> targetRecipe;
        private final @Nullable EmiRecipeCategory targetCategory;
        private final boolean highlight;

        StageChipWidget(int x, int y, EmiStack icon, int stepNum, List<Component> tooltip,
                        @Nullable Supplier<EmiRecipe> targetRecipe, @Nullable EmiRecipeCategory targetCategory,
                        boolean highlight) {
            this.bounds = new Bounds(x, y, 18, 18);
            this.icon = icon;
            this.stepNum = stepNum;
            this.tooltip = tooltip;
            this.targetRecipe = targetRecipe;
            this.targetCategory = targetCategory;
            this.highlight = highlight;
        }

        @Override
        public Bounds getBounds() {
            return bounds;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            boolean hovered = bounds.contains(mouseX, mouseY);
            int x = bounds.x();
            int y = bounds.y();
            if (hovered) {
                g.fill(x - 1, y - 1, x + 19, y + 19, 0x55F2C85B);
            }
            int top = hovered ? BG_CHIP_HOVER_TOP : (highlight ? 0xFF4A3522 : BG_CHIP_TOP);
            int bot = hovered ? BG_CHIP_HOVER_BOT : (highlight ? 0xFF2D1F14 : BG_CHIP_BOT);
            int rimTop = hovered ? BORDER_BRIGHT : (highlight ? 0xFFD9A648 : BORDER_BRASS);
            int rimBot = hovered ? 0xFFC4923A : BORDER_DARK;
            g.fillGradient(x, y, x + 18, y + 18, top, bot);
            g.fill(x, y, x + 18, y + 1, rimTop);
            g.fill(x, y + 17, x + 18, y + 18, rimBot);
            g.fill(x, y + 1, x + 1, y + 17, rimTop);
            g.fill(x + 17, y + 1, x + 18, y + 17, rimBot);
            icon.render(g, x + 1, y + 1, delta);
            if (stepNum > 0) {
                Font font = Minecraft.getInstance().font;
                String num = String.valueOf(stepNum);
                g.pose().pushPose();
                g.pose().translate(x + 11.2f, y + 10.2f, 250f);
                g.fill(-1, -1, 7, 8, 0xD81A120C);
                g.pose().scale(0.68f, 0.68f, 1f);
                g.drawString(font, num, 1, 1, hovered ? 0xFFFFFFFF : COL_TITLE, true);
                g.pose().popPose();
            }
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            List<ClientTooltipComponent> out = new ArrayList<>();
            Font font = Minecraft.getInstance().font;
            for (Component c : tooltip) {
                for (FormattedCharSequence line : font.split(c, 224)) {
                    out.add(ClientTooltipComponent.create(line));
                }
            }
            if (targetRecipe != null || targetCategory != null) {
                out.add(ClientTooltipComponent.create(
                    Component.translatable("emi.mod_template.click_stage")
                        .withStyle(ChatFormatting.YELLOW).getVisualOrderText()));
            }
            return out;
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button != 0 || !bounds.contains(mouseX, mouseY)) {
                return false;
            }
            if (targetRecipe != null) {
                EmiRecipe target = targetRecipe.get();
                if (target != null) {
                    clickSound();
                    EmiApi.displayRecipe(target);
                    return true;
                }
            }
            if (targetCategory != null) {
                clickSound();
                EmiApi.displayRecipeCategory(targetCategory);
                return true;
            }
            return false;
        }
    }

    /** Beveled forged-bronze handbook button (`← Попередній`, `Наступний →`, `Температури →`). */
    static final class NavButtonWidget extends Widget {
        private final Bounds bounds;
        private final Component label;
        private final @Nullable Supplier<EmiRecipe> targetRecipe;
        private final @Nullable EmiRecipeCategory targetCategory;

        NavButtonWidget(int x, int y, int minWidth, int height, Component label,
                        @Nullable Supplier<EmiRecipe> targetRecipe, @Nullable EmiRecipeCategory targetCategory) {
            Font font = Minecraft.getInstance().font;
            int w = Math.max(minWidth, font.width(label) + 12);
            this.bounds = new Bounds(x, y, w, height);
            this.label = label;
            this.targetRecipe = targetRecipe;
            this.targetCategory = targetCategory;
        }

        /** Right-aligned nav button anchored at {@code rightEdgeX} that auto-expands to fit {@code label} cleanly. */
        static NavButtonWidget rightAligned(int rightEdgeX, int y, int minWidth, int height, Component label,
                                            @Nullable Supplier<EmiRecipe> targetRecipe,
                                            @Nullable EmiRecipeCategory targetCategory) {
            Font font = Minecraft.getInstance().font;
            int w = Math.max(minWidth, font.width(label) + 12);
            return new NavButtonWidget(rightEdgeX - w, y, w, height, label, targetRecipe, targetCategory);
        }

        @Override
        public Bounds getBounds() {
            return bounds;
        }

        int width() {
            return bounds.width();
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            boolean hovered = bounds.contains(mouseX, mouseY);
            int x = bounds.x();
            int y = bounds.y();
            int w = bounds.width();
            int h = bounds.height();
            int top = hovered ? BG_CHIP_HOVER_TOP : BG_CHIP_TOP;
            int bot = hovered ? BG_CHIP_HOVER_BOT : BG_CHIP_BOT;
            int rimHi = hovered ? BORDER_BRIGHT : BORDER_BRASS;
            int rimLo = hovered ? 0xFFC4923A : BORDER_DARK;
            g.fillGradient(x, y, x + w, y + h, top, bot);
            g.fill(x + 1, y + 1, x + w - 1, y + 2, hovered ? 0x38FFF4CC : 0x20FFF0C0);
            g.fill(x, y, x + w, y + 1, rimHi);
            g.fill(x, y + h - 1, x + w, y + h, rimLo);
            g.fill(x, y + 1, x + 1, y + h - 1, rimHi);
            g.fill(x + w - 1, y + 1, x + w, y + h - 1, rimLo);
            Font font = Minecraft.getInstance().font;
            int tw = font.width(label);
            int tx = x + Math.max(4, (w - tw) / 2);
            int ty = y + (h - 7) / 2;
            g.drawString(font, label, tx, ty, hovered ? 0xFFFFF4C8 : COL_TITLE, true);
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button != 0 || !bounds.contains(mouseX, mouseY)) {
                return false;
            }
            if (targetRecipe != null) {
                EmiRecipe r = targetRecipe.get();
                if (r != null) {
                    clickSound();
                    EmiApi.displayRecipe(r);
                    return true;
                }
            }
            if (targetCategory != null) {
                clickSound();
                EmiApi.displayRecipeCategory(targetCategory);
                return true;
            }
            return false;
        }
    }

    /**
     * Continuous blackbody temperature spectrum bar (20°C .. 1280°C) with clearly bracketed forging window, crimson
     * overheat danger strip, crisp tick markers, and a live cursor °C readout in its hover tooltip.
     */
    static final class TempBarWidget extends Widget {
        private final Bounds bounds;
        private final int minForge;
        private final int maxForge;
        private final int overheat;

        TempBarWidget(int x, int y, int width, int height, int minForge, int maxForge, int overheat) {
            this.bounds = new Bounds(x, y, width, height);
            this.minForge = minForge;
            this.maxForge = maxForge;
            this.overheat = overheat;
        }

        @Override
        public Bounds getBounds() {
            return bounds;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            int x = bounds.x();
            int y = bounds.y();
            int w = bounds.width();
            int h = bounds.height();
            g.fill(x - 1, y - 1, x + w + 1, y + h + 1, BORDER_DARK);
            g.fill(x, y, x + w, y + h, 0xFF282220);

            // Smooth true-blackbody gradient across slices
            int slices = Math.max(16, Math.min(48, w / 4));
            for (int i = 0; i < slices; i++) {
                int sx0 = x + i * w / slices;
                int sx1 = x + (i + 1) * w / slices;
                float tempC = Mth.lerp((i + 0.5f) / slices, 20f, 1280f);
                int col = tempC >= overheat
                    ? (i % 2 == 0 ? 0xFFD82018 : 0xFFA61410)
                    : (0xFF000000 | ForgeMetalLogic.blackbodyRgb(0x5E6672, tempC));
                g.fill(sx0, y, sx1, y + h, col);
            }
            // Subtle glossy top highlight
            g.fill(x, y, x + w, y + 1, 0x35FFFFFF);

            int xMin = x + px(minForge, w);
            int xMax = x + px(maxForge, w);
            int xOver = x + px(overheat, w);

            // Emerald-gold bracket highlighting the ideal forging window [minForge .. maxForge]
            g.fill(xMin, y - 1, xMax, y, 0xFF7CE87A);
            g.fill(xMin, y + h, xMax, y + h + 1, 0xFF7CE87A);
            g.fill(xMin, y - 1, xMin + 1, y + h + 1, 0xFFFFFFFF);
            g.fill(xMax, y - 1, xMax + 1, y + h + 1, 0xFFFFF2B0);
            g.fill(xOver, y - 1, xOver + 1, y + h + 1, 0xFFFF3828);

            // Live cursor hairline when hovering the spectrum bar
            if (bounds.contains(mouseX, mouseY)) {
                g.fill(mouseX, y - 2, mouseX + 1, y + h + 2, 0xFFFFFFFF);
            }
        }

        private static int px(int tempC, int width) {
            float t = Mth.clamp((tempC - 20f) / (1280f - 20f), 0f, 1f);
            return Math.round(t * width);
        }

        private int tempAtMouse(int mouseX) {
            float frac = Mth.clamp((mouseX - bounds.x()) / (float) Math.max(1, bounds.width()), 0f, 1f);
            return Math.round(Mth.lerp(frac, 20f, 1280f) / 10f) * 10;
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            int hoverC = tempAtMouse(mouseX);
            String zoneKey = hoverC >= overheat ? "emi.mod_template.heat.cursor.overheat"
                : hoverC >= minForge && hoverC <= maxForge ? "emi.mod_template.heat.cursor.ideal"
                : hoverC > maxForge ? "emi.mod_template.heat.cursor.hot"
                : hoverC >= 350 ? "emi.mod_template.heat.cursor.warm"
                : "emi.mod_template.heat.cursor.cold";
            ChatFormatting zCol = hoverC >= overheat ? ChatFormatting.RED
                : hoverC >= minForge && hoverC <= maxForge ? ChatFormatting.GREEN
                : hoverC > maxForge ? ChatFormatting.GOLD
                : hoverC >= 350 ? ChatFormatting.YELLOW : ChatFormatting.GRAY;
            return List.of(
                ClientTooltipComponent.create(Component.translatable(zoneKey, hoverC)
                    .withStyle(zCol).getVisualOrderText()),
                ClientTooltipComponent.create(Component.translatable("emi.mod_template.heat.bar.window", minForge, maxForge)
                    .withStyle(ChatFormatting.GOLD).getVisualOrderText()),
                ClientTooltipComponent.create(Component.translatable("emi.mod_template.heat.bar.overheat", overheat)
                    .withStyle(ChatFormatting.RED).getVisualOrderText()),
                ClientTooltipComponent.create(Component.translatable("emi.mod_template.heat.bar.burn", 350)
                    .withStyle(ChatFormatting.YELLOW).getVisualOrderText())
            );
        }
    }

    /** Draws a warm illuminated parchment card background with bronze framing behind all widgets on an EMI page. */
    static void addCardBackdrop(WidgetHolder w, int width, int height) {
        w.addDrawable(0, 0, width, height, (g, mx, my, delta) -> {
            g.fillGradient(0, 0, width, height, PARCHMENT_TOP, PARCHMENT_BOT);
            g.fill(0, 0, width, 1, BORDER_BRASS);
            g.fill(0, height - 1, width, height, BORDER_DARK);
            g.fill(0, 0, 1, height, BORDER_BRASS);
            g.fill(width - 1, 0, width, height, BORDER_DARK);
            g.fill(1, 14, width - 1, 15, 0x38FFFFFF);
        });
    }

    /** Draws a delicate engraved bronze horizontal divider rule inside an EMI card. */
    static void addSectionRule(WidgetHolder w, int y, int width) {
        w.addDrawable(4, y, width - 8, 1, (g, mx, my, delta) -> g.fill(0, 0, width - 8, 1, COL_RULE));
    }

    // Two paragraphs of four lines at 10 px keep the tallest finishing card at 152 px.
    private static final int MAX_TEXT_LINES = 4;

    /** Computes pixel height needed to render {@code text} word-wrapped to {@code maxWidth}. */
    static int wrappedHeight(Component text, int maxWidth, int lineHeight) {
        Font font = Minecraft.getInstance().font;
        return Mth.clamp(font.split(text, maxWidth).size(), 1, MAX_TEXT_LINES) * lineHeight;
    }

    /** Adds word-wrapped text lines at {@code (x, y)} and returns the Y coordinate immediately below the block. */
    static int addWrappedText(WidgetHolder w, Component text, int x, int y, int maxWidth, int color, int lineHeight) {
        Font font = Minecraft.getInstance().font;
        List<FormattedCharSequence> lines = font.split(text, maxWidth);
        if (lines.size() > MAX_TEXT_LINES) {
            w.add(new Widget() {
                @Override public Bounds getBounds() {
                    return new Bounds(x, y, maxWidth, MAX_TEXT_LINES * lineHeight);
                }

                @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
                    for (int i = 0; i < MAX_TEXT_LINES - 1; i++) {
                        g.drawString(font, lines.get(i), x, y + i * lineHeight, color, false);
                    }
                    g.drawString(font, "...", x, y + (MAX_TEXT_LINES - 1) * lineHeight, color, false);
                }

                @Override public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
                    return lines.stream().map(ClientTooltipComponent::create).toList();
                }
            });
            return y + MAX_TEXT_LINES * lineHeight;
        }
        for (int i = 0; i < lines.size(); i++) {
            w.addText(lines.get(i), x, y + i * lineHeight, color, false);
        }
        return y + Math.max(1, lines.size()) * lineHeight;
    }

    /** Draws a riveted forged-iron &amp; brass header banner with gold title and an optional right-aligned badge pill. */
    static void addBanner(WidgetHolder w, int width, Component leftTitle, Component rightBadge, int rightColor) {
        Font font = Minecraft.getInstance().font;
        String badgeStr = rightBadge.getString();
        int badgeW = badgeStr.isEmpty() ? 0 : font.width(rightBadge) + 8;
        w.addDrawable(0, 0, width, 15, (g, mx, my, delta) -> {
            g.fillGradient(0, 0, width, 14, BANNER_TOP, BANNER_BOT);
            g.fill(0, 0, width, 1, BORDER_BRASS);
            g.fill(0, 13, width, 14, BORDER_BRIGHT);
            g.fill(0, 14, width, 15, 0x45000000);
            // Tiny brass corner studs
            g.fill(1, 1, 3, 3, BORDER_BRASS);
            g.fill(1, 1, 2, 2, 0xFFFFEEB8);
            g.fill(width - 3, 1, width - 1, 3, BORDER_BRASS);
            g.fill(width - 3, 1, width - 2, 2, 0xFFFFEEB8);
            if (badgeW > 0) {
                int bx = width - badgeW - 3;
                g.fill(bx, 2, bx + badgeW, 12, 0x90120B08);
                g.fill(bx, 2, bx + badgeW, 3, BORDER_DARK);
                g.fill(bx, 11, bx + badgeW, 12, BORDER_BRASS);
            }
        });
        w.addText(leftTitle, 5, 3, COL_TITLE, true);
        if (badgeW > 0) {
            w.addText(rightBadge, width - badgeW + 1, 3, rightColor, true);
        }
    }

    static void clickSound() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    /** Returns pixel width of a beveled miniature keycap badge rendered via {@link #drawKeycap}. */
    static int keycapWidth(Font font, Component label) {
        return font.width(label) + 7;
    }

    /** Draws a crisp 3D-beveled keycap pill (e.g. {@code ПКМ}, {@code Shift+ПКМ}, {@code ≤3 бл.}). */
    static void drawKeycap(GuiGraphics g, Font font, int x, int y, Component label, int accentColor) {
        int w = keycapWidth(font, label);
        int h = 10;
        g.fill(x, y + 1, x + w, y + h + 1, 0x99100A06); // drop shadow
        g.fill(x, y, x + w, y + h, KEY_BG);
        g.fill(x, y, x + w, y + 1, accentColor);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF140E0A);
        g.fill(x, y + 1, x + 1, y + h - 1, (accentColor & 0x00FFFFFF) | 0xAA000000);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, 0xFF1A120D);
        g.drawString(font, label, x + 4, y + 1, 0xFFFFF4DC, true);
    }

    /** Draws a dark recessed slate workshop diorama stage with a subtle drafting grid and brass border. */
    static void drawDioramaFrame(GuiGraphics g, int x, int y, int w, int h, int tintRgb) {
        int tr = (tintRgb >>> 16) & 0xFF;
        int tg = (tintRgb >>> 8) & 0xFF;
        int tb = tintRgb & 0xFF;
        int bgTop = 0xFF000000 | (Mth.clamp(22 + tr / 14, 0, 255) << 16)
            | (Mth.clamp(19 + tg / 14, 0, 255) << 8) | Mth.clamp(24 + tb / 14, 0, 255);
        int bgBot = 0xFF000000 | (Mth.clamp(13 + tr / 22, 0, 255) << 16)
            | (Mth.clamp(11 + tg / 22, 0, 255) << 8) | Mth.clamp(15 + tb / 22, 0, 255);
        g.fillGradient(x, y, x + w, y + h, bgTop, bgBot);
        // Subtle 12px workshop blueprint grid
        int gridCol = 0x16000000 | (tintRgb & 0x00FFFFFF);
        for (int gx = x + 12; gx < x + w - 1; gx += 12) {
            g.fill(gx, y + 1, gx + 1, y + h - 1, gridCol);
        }
        for (int gy = y + 12; gy < y + h - 1; gy += 12) {
            g.fill(x + 1, gy, x + w - 1, gy + 1, gridCol);
        }
        // Subtle floor perspective horizon line for grounded blocks
        int floorY = y + h - 18;
        g.fill(x + 1, floorY, x + w - 1, y + h - 1, 0x26000000);
        g.fill(x + 1, floorY, x + w - 1, floorY + 1, 0x22FFFFFF);
        // Beveled bronze bezel
        g.fill(x, y, x + w, y + 1, BORDER_DARK);
        g.fill(x, y + h - 1, x + w, y + h, BORDER_BRASS);
        g.fill(x, y + 1, x + 1, y + h - 1, BORDER_DARK);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, BORDER_BRASS);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x1CFFFFFF);
    }

    /** Draws a warm soft stepped pixel-art glow halo centered at {@code (cx, cy)}. */
    static void drawGlowDisc(GuiGraphics g, int cx, int cy, int radius, int rgb, float alpha) {
        if (alpha <= 0.01f || radius <= 0) {
            return;
        }
        int c = rgb & 0x00FFFFFF;
        for (int step = 3; step >= 1; step--) {
            int r = Math.max(2, radius * step / 3);
            int a = Mth.clamp(Math.round(alpha * (4 - step) * 28f), 0, 160);
            g.fill(cx - r, cy - r + 1, cx + r, cy + r - 1, (a << 24) | c);
            g.fill(cx - r + 1, cy - r, cx + r - 1, cy + r, (a << 24) | c);
        }
    }

    /** Draws animated directional chevrons gliding smoothly from {@code x0} to {@code x1}. */
    static void drawArrowAnim(GuiGraphics g, int x0, int y, int x1, float phase, int color) {
        int dir = x1 >= x0 ? 1 : -1;
        int len = Math.abs(x1 - x0);
        if (len < 6) {
            return;
        }
        int base = (color & 0x00FFFFFF) | 0x55000000;
        g.fill(Math.min(x0, x1), y, Math.max(x0, x1), y + 1, base);
        int count = Math.max(2, Math.min(4, len / 10));
        for (int i = 0; i < count; i++) {
            float t = (phase + i / (float) count) % 1.0f;
            int px = x0 + Math.round(dir * t * (len - 3));
            float fade = Mth.sin(t * Mth.PI);
            int a = Mth.clamp(Math.round(60 + fade * 195), 0, 255);
            int c = (a << 24) | (color & 0x00FFFFFF);
            g.fill(px, y - 2, px + 1, y + 3, c);
            g.fill(px + dir, y - 1, px + dir + 1, y + 2, c);
            g.fill(px + dir * 2, y, px + dir * 2 + 1, y + 1, c);
        }
    }

    /** Draws a tiny crisp 7×10 pixel mouse icon highlighting left and/or right button. */
    static void drawMouseIcon(GuiGraphics g, int x, int y, boolean left, boolean right) {
        g.fill(x + 1, y, x + 6, y + 1, 0xFF1A1410);
        g.fill(x, y + 1, x + 7, y + 9, 0xFF1A1410);
        g.fill(x + 1, y + 9, x + 6, y + 10, 0xFF1A1410);
        g.fill(x + 1, y + 1, x + 3, y + 4, left ? 0xFFFFD84C : 0xFF6B6258);
        g.fill(x + 4, y + 1, x + 6, y + 4, right ? 0xFF56E0FF : 0xFF6B6258);
        g.fill(x + 1, y + 5, x + 6, y + 9, 0xFF9C9082);
    }

    /** Renders an {@link net.minecraft.world.item.ItemStack} centered at {@code (cx, cy)} with scale. */
    static void drawMiniItem(GuiGraphics g, net.minecraft.world.item.ItemStack stack, float cx, float cy, float scale) {
        drawRotatedMiniItem(g, stack, cx, cy, scale, 0f);
    }

    /** Renders an {@link net.minecraft.world.item.ItemStack} centered at {@code (cx, cy)} with scale and Z rotation. */
    static void drawRotatedMiniItem(GuiGraphics g, net.minecraft.world.item.ItemStack stack,
                                    float cx, float cy, float scale, float angleDeg) {
        if (stack.isEmpty()) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(cx, cy, 40f);
        if (Math.abs(angleDeg) > 0.01f) {
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(angleDeg));
        }
        g.pose().scale(scale, scale, 1f);
        g.renderItem(stack, -8, -8);
        g.pose().popPose();
    }

    /** Draws a crisp scaled centered text string without overflowing narrow diorama zones. */
    static void drawTinyCentered(GuiGraphics g, Font font, Component text, float cx, float y, int color, float scale, boolean shadow) {
        int w = font.width(text);
        g.pose().pushPose();
        g.pose().translate(cx, y, 120f);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, text, -w / 2, 0, color, shadow);
        g.pose().popPose();
    }

    /** Centered text that never leaves its strip: shrunk when the translation is wider than {@code maxWidth}. */
    static void drawFitCentered(GuiGraphics g, Font font, Component text, int cx, int y, int maxWidth, int color, boolean shadow) {
        float scale = Math.min(1f, maxWidth / (float) Math.max(1, font.width(text)));
        drawTinyCentered(g, font, text, cx, y + (1f - scale) * 4f, color, scale, shadow);
    }

    /** Draws a dark high-contrast callout pill badge centered horizontally at {@code cx} inside a diorama. */
    static void drawPillTag(GuiGraphics g, Font font, int cx, int y, Component text, int accentRgb, int textColor) {
        int tw = font.width(text);
        float sc = 0.80f;
        int pw = Math.round(tw * sc) + 8;
        int ph = 10;
        int x0 = cx - pw / 2;
        int border = (accentRgb & 0x00FFFFFF) | 0xDD000000;
        g.pose().pushPose();
        g.pose().translate(0f, 0f, 110f);
        g.fill(x0, y, x0 + pw, y + ph, 0xD8140E0A);
        g.fill(x0, y, x0 + pw, y + 1, border);
        g.fill(x0, y + ph - 1, x0 + pw, y + ph, 0xCC2A1E16);
        g.fill(x0, y + 1, x0 + 1, y + ph - 1, border);
        g.fill(x0 + pw - 1, y + 1, x0 + pw, y + ph - 1, border);
        g.pose().translate(cx, y + 2f, 2f);
        g.pose().scale(sc, sc, 1f);
        g.drawString(font, text, -tw / 2, 0, textColor, true);
        g.pose().popPose();
    }

    /** Draws an expanding hollow square click-ripple ring to visualize the exact moment of a click. */
    static void drawClickRipple(GuiGraphics g, int cx, int cy, float phase, int rgb) {
        float p = Mth.clamp(phase, 0f, 1f);
        int r = 3 + Math.round(p * 11f);
        int a = Mth.clamp(Math.round((1f - p) * 220f), 0, 255);
        if (a <= 12) return;
        int col = (a << 24) | (rgb & 0x00FFFFFF);
        g.fill(cx - r, cy - r, cx + r, cy - r + 1, col);
        g.fill(cx - r, cy + r - 1, cx + r, cy + r, col);
        g.fill(cx - r, cy - r, cx - r + 1, cy + r, col);
        g.fill(cx + r - 1, cy - r, cx + r, cy + r, col);
    }

    /** Draws lively pixel-art sparks or steam puffs bursting outward from {@code (cx, cy)}. */
    static void drawSparkBurst(GuiGraphics g, int cx, int cy, float phase, int rgb, boolean riseUp) {
        float p = Mth.clamp(phase, 0f, 1f);
        int a = Mth.clamp(Math.round(Mth.sin(p * Mth.PI) * 240f), 0, 255);
        if (a <= 16) return;
        int col = (a << 24) | (rgb & 0x00FFFFFF);
        int[][] dirs = {{-11, -7}, {-5, -13}, {4, -14}, {11, -8}, {-13, -1}, {13, -2}};
        for (int i = 0; i < dirs.length; i++) {
            float k = Mth.clamp(p * 1.15f - i * 0.04f, 0f, 1f);
            int px = cx + Math.round(dirs[i][0] * k);
            int py = cy + Math.round((riseUp ? dirs[i][1] * 1.35f : dirs[i][1] + k * 7f) * k);
            int sz = (i % 2 == 0) ? 2 : 1;
            g.fill(px, py, px + sz, py + sz, col);
        }
    }

    /** Draws a Create-inspired callout step card with a bold left accent stripe and optional active glow. */
    static void drawCalloutBox(GuiGraphics g, int x, int y, int w, int h, int stripeColor, boolean active, boolean hovered) {
        int top = active ? 0xFFFFF8E6 : (hovered ? 0xFFFAF1DC : 0xFFF0E4CB);
        int bot = active ? 0xFFF6E9C8 : (hovered ? 0xFFF0E3C6 : 0xFFE6D6B4);
        int rim = active ? (stripeColor | 0xFF000000) : (hovered ? BORDER_BRASS : 0x888A6B3A);
        g.fillGradient(x, y, x + w, y + h, top, bot);
        g.fill(x, y, x + w, y + 1, rim);
        g.fill(x, y + h - 1, x + w, y + h, rim);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, rim);
        g.fill(x, y, x + (active ? 3 : 2), y + h, stripeColor | 0xFF000000);
    }

    /** Clickable 1..8 compact chapter jump strip so players can hop to any guide stage in one click. */
    static final class MiniChapterBarWidget extends Widget {
        private final Bounds bounds;
        private final EmiForgeStages.Stage current;

        MiniChapterBarWidget(int x, int y, int width, EmiForgeStages.Stage current) {
            this.bounds = new Bounds(x, y, width, 11);
            this.current = current;
        }

        @Override
        public Bounds getBounds() {
            return bounds;
        }

        private int cellW() {
            return (bounds.width() - (EmiForgeStages.Stage.values().length - 1) * 2) / EmiForgeStages.Stage.values().length;
        }

        private int indexAt(int mouseX) {
            int cw = cellW();
            int rel = mouseX - bounds.x();
            if (rel < 0) return -1;
            int idx = rel / (cw + 2);
            if (idx >= EmiForgeStages.Stage.values().length || rel - idx * (cw + 2) >= cw) return -1;
            return idx;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            Font font = Minecraft.getInstance().font;
            var stages = EmiForgeStages.Stage.values();
            int cw = cellW();
            int hov = bounds.contains(mouseX, mouseY) ? indexAt(mouseX) : -1;
            for (int i = 0; i < stages.length; i++) {
                int cx = bounds.x() + i * (cw + 2);
                int cy = bounds.y();
                boolean active = stages[i] == current;
                boolean done = stages[i].num < current.num;
                int bg = active ? 0xFF3E2918 : (i == hov ? 0xFF5A3F26 : (done ? 0xFFCEB88E : 0xFFDFCFAF));
                int rim = active ? BORDER_BRIGHT : (i == hov ? BORDER_BRASS : (done ? 0xFF8A7042 : 0x998C724A));
                int txt = active ? 0xFFFFEEAA : (i == hov ? 0xFFFFFFFF : (done ? 0xFF42301C : 0xFF6B5946));
                g.fill(cx, cy, cx + cw, cy + 11, bg);
                g.fill(cx, cy, cx + cw, cy + 1, rim);
                g.fill(cx, cy + 10, cx + cw, cy + 11, rim);
                g.fill(cx, cy + 1, cx + 1, cy + 10, rim);
                g.fill(cx + cw - 1, cy + 1, cx + cw, cy + 10, rim);
                Component shortLbl = Component.translatable("emi.mod_template.chap_short." + stages[i].key);
                boolean dark = active || i == hov;
                int lw = Math.max(1, font.width(shortLbl));
                float scale = Math.min(1.0f, Math.max(10f, cw - 3f) / lw);
                if (scale >= 0.98f) {
                    g.drawString(font, shortLbl, cx + (cw - lw) / 2, cy + 2, txt, dark);
                } else if (scale >= 0.62f) {
                    float dw = lw * scale;
                    float dh = 8f * scale;
                    g.pose().pushPose();
                    g.pose().translate(cx + (cw - dw) * 0.5f, cy + (11f - dh) * 0.5f + 0.25f, 0f);
                    g.pose().scale(scale, scale, 1f);
                    g.drawString(font, shortLbl, 0, 0, txt, dark);
                    g.pose().popPose();
                } else {
                    String num = String.valueOf(stages[i].num);
                    g.drawString(font, num, cx + (cw - font.width(num)) / 2, cy + 2, txt, dark);
                }
            }
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            int idx = indexAt(mouseX);
            if (idx < 0) return List.of();
            var st = EmiForgeStages.Stage.values()[idx];
            return List.of(ClientTooltipComponent.create(
                Component.translatable("emi.mod_template.stage." + st.key + ".title")
                    .withStyle(st == current ? ChatFormatting.GOLD : ChatFormatting.WHITE).getVisualOrderText()));
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button != 0 || !bounds.contains(mouseX, mouseY)) return false;
            int idx = indexAt(mouseX);
            if (idx < 0) return false;
            EmiRecipe target = EmiForgeStages.stageRecipe(EmiForgeStages.Stage.values()[idx]);
            if (target != null) {
                clickSound();
                EmiApi.displayRecipe(target);
                return true;
            }
            return false;
        }
    }

    static void addActions(WidgetHolder w, int width, int y, String group, int count) {
        for (int i = 1; i <= count; i++) {
            int step = i;
            Component label = Component.translatable("emi.mod_template." + group + ".how." + i);
            w.addDrawable(3, y + (i - 1) * 14, width - 6, 13, (g, mx, my, delta) -> {
                Font font = Minecraft.getInstance().font;
                g.fill(0, 0, width - 6, 13, step % 2 == 0 ? 0x28A37A52 : 0x50FFFFFF);
                g.fill(0, 0, 13, 13, 0xFF604222);
                g.drawCenteredString(font, Integer.toString(step), 6, 2, 0xFFFFFFFF);
                float scale = Math.min(1f, (width - 25f) / Math.max(1, font.width(label)));
                drawTinyCentered(g, font, label, (width + 7) / 2f, 6 - 4 * scale, 0xFF352312, scale, false);
            });
        }
    }
}
