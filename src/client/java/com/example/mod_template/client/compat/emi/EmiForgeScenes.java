package com.example.mod_template.client.compat.emi;

import com.example.mod_template.forge.ForgeFlame;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Interactive, animated workshop mini-diagrams and synchronized numbered step callouts for the Blacksmith EMI guide.
 * Inspired by clean visual tutorial design (timed multi-frame blueprint scenes, pause on hover, clickable timeline and
 * step rows, tactile keycap badges, and unmistakable warning strips) — 100% original code using this mod's items.
 */
final class EmiForgeScenes {

    private static final long FRAME_MS = 2900L;

    private EmiForgeScenes() {
    }

    /** Shared per-card playback clock syncing the animated viewport and the clickable step callout rows below it. */
    static final class SceneController {
        final int frameCount;
        private int lockedFrame = -1;
        private long lockedUntilMs;
        private long pauseOffsetMs;
        private long pausedAtMs;
        private boolean hovered;

        SceneController(int frameCount) {
            this.frameCount = Math.max(1, frameCount);
        }

        void setHovered(boolean nowHovered, long nowMs) {
            if (nowHovered && !hovered) {
                pausedAtMs = nowMs;
            } else if (!nowHovered && hovered) {
                pauseOffsetMs += nowMs - pausedAtMs;
            }
            hovered = nowHovered;
        }

        void jumpTo(int frame, long nowMs) {
            lockedFrame = Mth.clamp(frame, 0, frameCount - 1);
            lockedUntilMs = nowMs + 8500L;
        }

        boolean isLocked(long nowMs) {
            return lockedFrame >= 0 && nowMs < lockedUntilMs;
        }

        int frame(long nowMs) {
            if (isLocked(nowMs)) {
                return lockedFrame;
            }
            lockedFrame = -1;
            long eff = (hovered ? pausedAtMs : nowMs) - pauseOffsetMs;
            return Math.floorMod(eff / FRAME_MS, frameCount);
        }

        /** Smooth 0..1 progress inside the currently active frame (for moving items &amp; pulsing bars). */
        float progress(long nowMs) {
            if (isLocked(nowMs)) {
                return (nowMs % FRAME_MS) / (float) FRAME_MS;
            }
            long eff = (hovered ? pausedAtMs : nowMs) - pauseOffsetMs;
            return Math.floorMod(eff, FRAME_MS) / (float) FRAME_MS;
        }
    }

    /** Specification for one numbered step callout tied to an animation frame. */
    record StepSpec(String keycapKey, int accentColor, String textKey, boolean leftMouse, boolean rightMouse) { }

    // ------------------------------------------------------------------ Interactive Step Row

    static final class StepRowWidget extends Widget {
        private final Bounds bounds;
        private final int index;
        private final StepSpec spec;
        private final SceneController ctrl;
        private final Component keycap;
        private final Component rawText;
        private final List<FormattedCharSequence> lines;
        private final float singleScale;
        private final int textOffsetX;

        StepRowWidget(int x, int y, int width, int index, StepSpec spec, SceneController ctrl) {
            Font font = Minecraft.getInstance().font;
            this.index = index;
            this.spec = spec;
            this.ctrl = ctrl;
            this.keycap = Component.translatable(spec.keycapKey());
            this.rawText = Component.translatable(spec.textKey());
            int badgeW = EmiForgeWidgets.keycapWidth(font, keycap);
            int mouseW = (spec.leftMouse() || spec.rightMouse()) ? 10 : 0;
            this.textOffsetX = 18 + badgeW + mouseW + 4;
            int textW = Math.max(60, width - textOffsetX - 4);
            int rawW = font.width(rawText);
            if (rawW <= textW) {
                this.singleScale = 1.0f;
                this.lines = List.of();
                this.bounds = new Bounds(x, y, width, 14);
            } else if (rawW <= textW * 1.22f) {
                this.singleScale = textW / (float) rawW;
                this.lines = List.of();
                this.bounds = new Bounds(x, y, width, 14);
            } else {
                this.singleScale = 0.0f;
                this.lines = font.split(rawText, textW);
                int h = Math.max(15, lines.size() * 9 + 4);
                this.bounds = new Bounds(x, y, width, h);
            }
        }

        int height() {
            return bounds.height();
        }

        @Override
        public Bounds getBounds() {
            return bounds;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            Font font = Minecraft.getInstance().font;
            long now = Util.getMillis();
            boolean active = ctrl.frame(now) == index;
            boolean hov = bounds.contains(mouseX, mouseY);
            int x = bounds.x();
            int y = bounds.y();
            int w = bounds.width();
            int h = bounds.height();
            EmiForgeWidgets.drawCalloutBox(g, x, y, w, h, spec.accentColor(), active, hov);

            // Numbered pill badge (1, 2, 3, 4)
            int ny = y + (h - 10) / 2;
            int numBg = active ? (spec.accentColor() | 0xFF000000) : 0xFF3D2E22;
            int numTxt = active ? 0xFF140D08 : 0xFFFFEAB0;
            g.fill(x + 5, ny, x + 15, ny + 10, numBg);
            g.drawString(font, String.valueOf(index + 1), x + 8, ny + 1, numTxt, !active);

            // Keycap + optional mini mouse icon
            int kx = x + 18;
            EmiForgeWidgets.drawKeycap(g, font, kx, ny, keycap, spec.accentColor());
            if (spec.leftMouse() || spec.rightMouse()) {
                int mx = kx + EmiForgeWidgets.keycapWidth(font, keycap) + 2;
                EmiForgeWidgets.drawMouseIcon(g, mx, ny, spec.leftMouse(), spec.rightMouse());
            }

            // Crisp single-line (auto-fit) or wrapped instruction text
            int tc = active ? 0xFF1A120C : EmiForgeWidgets.COL_TEXT;
            if (singleScale > 0.0f) {
                if (singleScale >= 0.995f) {
                    g.drawString(font, rawText, x + textOffsetX, y + (h - 7) / 2, tc, false);
                } else {
                    g.pose().pushPose();
                    g.pose().translate(x + textOffsetX, y + (h - 7f * singleScale) / 2f, 0f);
                    g.pose().scale(singleScale, singleScale, 1f);
                    g.drawString(font, rawText, 0, 0, tc, false);
                    g.pose().popPose();
                }
            } else {
                int ty = y + (h - lines.size() * 9) / 2 + 1;
                for (FormattedCharSequence line : lines) {
                    g.drawString(font, line, x + textOffsetX, ty, tc, false);
                    ty += 9;
                }
            }
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button == 0 && bounds.contains(mouseX, mouseY)) {
                EmiForgeWidgets.clickSound();
                ctrl.jumpTo(index, Util.getMillis());
                return true;
            }
            return false;
        }
    }

    // ------------------------------------------------------------------ Warning / Tip Callout Strip

    static final class CalloutStripWidget extends Widget {
        private final Bounds bounds;
        private final Component rawText;
        private final List<FormattedCharSequence> lines;
        private final float singleScale;
        private final boolean warning;

        CalloutStripWidget(int x, int y, int width, Component text, boolean warning) {
            Font font = Minecraft.getInstance().font;
            this.warning = warning;
            this.rawText = text;
            int avail = Math.max(60, width - 20);
            int rawW = font.width(text);
            if (rawW <= avail) {
                this.singleScale = 1.0f;
                this.lines = List.of();
                this.bounds = new Bounds(x, y, width, 13);
            } else if (rawW <= avail * 1.24f) {
                this.singleScale = avail / (float) rawW;
                this.lines = List.of();
                this.bounds = new Bounds(x, y, width, 13);
            } else {
                this.singleScale = 0.0f;
                this.lines = font.split(text, avail);
                int h = Math.max(14, lines.size() * 9 + 4);
                this.bounds = new Bounds(x, y, width, h);
            }
        }

        int height() {
            return bounds.height();
        }

        @Override
        public Bounds getBounds() {
            return bounds;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            Font font = Minecraft.getInstance().font;
            int x = bounds.x();
            int y = bounds.y();
            int w = bounds.width();
            int h = bounds.height();
            int bg = warning ? 0x26C82818 : 0x243A8A3C;
            int stripe = warning ? 0xFFC83020 : 0xFF3E8E46;
            int rim = warning ? 0x88A8281A : 0x88387A3E;
            g.fill(x, y, x + w, y + h, bg);
            g.fill(x, y, x + w, y + 1, rim);
            g.fill(x, y + h - 1, x + w, y + h, rim);
            g.fill(x + w - 1, y + 1, x + w, y + h - 1, rim);
            g.fill(x, y, x + 3, y + h, stripe);
            g.drawString(font, warning ? "!" : "★", x + 7, y + (h - 7) / 2, stripe, false);
            int tc = warning ? 0xFF5A1610 : 0xFF1F4222;
            if (singleScale > 0.0f) {
                if (singleScale >= 0.995f) {
                    g.drawString(font, rawText, x + 15, y + (h - 7) / 2, tc, false);
                } else {
                    g.pose().pushPose();
                    g.pose().translate(x + 15, y + (h - 7f * singleScale) / 2f, 0f);
                    g.pose().scale(singleScale, singleScale, 1f);
                    g.drawString(font, rawText, 0, 0, tc, false);
                    g.pose().popPose();
                }
            } else {
                int ty = y + (h - lines.size() * 9) / 2 + 1;
                for (FormattedCharSequence line : lines) {
                    g.drawString(font, line, x + 15, ty, tc, false);
                    ty += 9;
                }
            }
        }
    }

    // ------------------------------------------------------------------ Animated Workshop Diorama Viewport

    static final class SceneViewportWidget extends Widget {
        private final Bounds bounds;
        private final EmiForgeStages.Stage stage;
        private final SceneController ctrl;
        private final boolean showReach;
        private final int tintRgb;

        SceneViewportWidget(int x, int y, int width, int height, EmiForgeStages.Stage stage,
                            SceneController ctrl, boolean showReach, int tintRgb) {
            this.bounds = new Bounds(x, y, width, height);
            this.stage = stage;
            this.ctrl = ctrl;
            this.showReach = showReach;
            this.tintRgb = tintRgb;
        }

        @Override
        public Bounds getBounds() {
            return bounds;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            Font font = Minecraft.getInstance().font;
            long now = Util.getMillis();
            boolean hov = bounds.contains(mouseX, mouseY);
            ctrl.setHovered(hov, now);
            int f = ctrl.frame(now);
            float t = ctrl.progress(now);
            int x = bounds.x();
            int y = bounds.y();
            int w = bounds.width();
            int h = bounds.height();

            int dynTint = (stage == EmiForgeStages.Stage.HEAT && f >= 1 && f <= 2) ? ForgeFlame.SOUL.primaryRgb()
                : (stage == EmiForgeStages.Stage.FORGE && f == 2) ? ForgeFlame.AMETHYST.primaryRgb()
                : tintRgb;
            EmiForgeWidgets.drawDioramaFrame(g, x, y, w, h, dynTint);

            // Top-left live step caption + top-right reach / pause badge
            Component cap = Component.translatable("emi.mod_template.scene." + stage.key + ".cap." + f);
            g.fill(x + 3, y + 3, x + 8 + font.width(cap), y + 13, 0xB8120C08);
            g.drawString(font, cap, x + 6, y + 4, 0xFFFFE6A0, true);
            int reachW = 0;
            if (showReach) {
                Component reach = Component.translatable("emi.mod_template.badge.reach");
                reachW = EmiForgeWidgets.keycapWidth(font, reach);
                EmiForgeWidgets.drawKeycap(g, font, x + w - reachW - 3, y + 3, reach, EmiForgeWidgets.KEY_CYAN);
            }
            if (hov) {
                String tag = "❚❚";
                int px = showReach ? x + w - reachW - 6 - font.width(tag) : x + w - 4 - font.width(tag);
                g.drawString(font, tag, px, y + 4, 0xCCFFD878, false);
            }

            // Render stage-specific animated diorama scene
            int cy = y + h / 2 + 2;
            switch (stage) {
                case BLANK -> drawBlankScene(g, font, x, y, w, h, cy, f, t);
                case HEAT -> drawHeatScene(g, font, x, y, w, h, cy, f, t);
                case FORGE -> drawForgeScene(g, font, x, y, w, h, cy, f, t);
                case QUENCH -> drawQuenchScene(g, font, x, y, w, h, cy, f, t);
                case SHARPEN -> drawSharpenScene(g, font, x, y, w, h, cy, f, t);
                case OIL -> drawOilScene(g, font, x, y, w, h, cy, f, t);
                case INLAY -> drawInlayScene(g, font, x, y, w, h, cy, f, t);
                case UTILITY -> drawUtilityScene(g, font, x, y, w, h, cy, f, t);
            }

            // Bottom clickable timeline progress bar (one segment per frame)
            int pad = 5;
            int gap = 3;
            int n = ctrl.frameCount;
            int segW = (w - pad * 2 - gap * (n - 1)) / n;
            int ty = y + h - 5;
            for (int i = 0; i < n; i++) {
                int sx = x + pad + i * (segW + gap);
                g.fill(sx, ty, sx + segW, ty + 3, 0xAA0C0806);
                if (i < f) {
                    g.fill(sx, ty, sx + segW, ty + 3, 0xFFD9A848);
                } else if (i == f) {
                    int fw = Math.max(2, Math.round(segW * t));
                    g.fill(sx, ty, sx + fw, ty + 3, 0xFFFFE680);
                } else {
                    g.fill(sx, ty, sx + segW, ty + 3, 0xFF3E3228);
                }
            }
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button != 0 || !bounds.contains(mouseX, mouseY)) return false;
            EmiForgeWidgets.clickSound();
            int n = ctrl.frameCount;
            int rel = mouseX - (bounds.x() + 5);
            int span = Math.max(1, bounds.width() - 10);
            if (mouseY >= bounds.y() + bounds.height() - 12) {
                ctrl.jumpTo(Mth.clamp(rel * n / span, 0, n - 1), Util.getMillis());
            } else {
                ctrl.jumpTo((ctrl.frame(Util.getMillis()) + 1) % n, Util.getMillis());
            }
            return true;
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            return List.of(ClientTooltipComponent.create(
                Component.translatable("emi.mod_template.scene.hint").withStyle(ChatFormatting.GRAY).getVisualOrderText()));
        }

        // ---- 1. BLANK (Preheat -> Carry -> 3-blow Weld) ----
        private static void drawBlankScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int left = x + 64, mid = x + w / 2, right = x + w - 64;
            ItemStack hearth = new ItemStack(ModBlocks.FORGE_HEARTH);
            ItemStack anvil = new ItemStack(ModBlocks.FORGE_ANVIL);
            ItemStack ingot = new ItemStack(Items.IRON_INGOT);
            ItemStack stick = new ItemStack(Items.STICK);
            ItemStack tongs = new ItemStack(ModItems.FORGE_TONGS);
            ItemStack hammer = new ItemStack(ModItems.FORGE_HAMMER);
            ItemStack blank = new ItemStack(ModItems.FORGE_BLANK);
            if (f == 0) {
                EmiForgeWidgets.drawGlowDisc(g, left, cy + 4, 18, 0xFF7A20, 0.7f + 0.3f * t);
                EmiForgeWidgets.drawMiniItem(g, hearth, left, cy + 8, 1.35f);
                float drop = Math.min(1f, t * 2.2f);
                EmiForgeWidgets.drawMiniItem(g, ingot, left + 2, Mth.lerp(drop, cy - 12, cy - 3), 0.88f);
                // Rising temp gauge
                int bx = mid - 12, by = cy + 2, bw = 122;
                int curC = Math.round(Mth.lerp(t, 20, 520));
                g.drawString(font, curC + "°C / ≥460°C", bx, by - 11, curC >= 460 ? 0xFF7CE87A : 0xFFFFC060, true);
                g.fill(bx, by, bx + bw, by + 6, 0xFF281E18);
                g.fill(bx, by, bx + Math.round(bw * t), by + 6, curC >= 460 ? 0xFFFF9828 : 0xFFB83818);
                g.fill(bx + Math.round(bw * 0.88f), by - 2, bx + Math.round(bw * 0.88f) + 1, by + 8, 0xFF7CE87A);
                if (curC >= 460) {
                    g.drawString(font, "✓ OK", bx + bw - 22, by - 11, 0xFF7CE87A, true);
                }
            } else if (f == 1) {
                EmiForgeWidgets.drawGlowDisc(g, left, cy + 6, 15, 0xFF7A20, 0.7f);
                EmiForgeWidgets.drawMiniItem(g, hearth, left, cy + 8, 1.2f);
                EmiForgeWidgets.drawMiniItem(g, anvil, right, cy + 8, 1.25f);
                EmiForgeWidgets.drawArrowAnim(g, left + 22, cy + 2, right - 24, t * 1.5f, 0xFFFFA838);
                float carryX = Mth.lerp(Mth.clamp(t * 1.4f, 0f, 1f), left + 12, right - 12);
                EmiForgeWidgets.drawGlowDisc(g, Math.round(carryX), cy - 8, 9, 0xFF9830, 0.85f);
                EmiForgeWidgets.drawMiniItem(g, tongs, carryX, cy - 10, 0.85f);
                EmiForgeWidgets.drawMiniItem(g, ingot, carryX + 4, cy - 7, 0.6f);
                EmiForgeWidgets.drawMiniItem(g, stick, right + 18, cy - 6, 0.75f);
                g.drawCenteredString(font, "+", right + 10, cy - 10, 0xFFD8CCB8);
            } else {
                EmiForgeWidgets.drawMiniItem(g, anvil, mid - 26, cy + 9, 1.35f);
                int hit = Math.min(3, 1 + (int) (t * 3f));
                float slam = Math.abs(Mth.sin(t * 3f * Mth.PI));
                EmiForgeWidgets.drawGlowDisc(g, mid - 26, cy - 2, 12, 0xFFFFB840, 1f - slam);
                EmiForgeWidgets.drawMiniItem(g, hammer, mid - 22, cy - 5 - slam * 8f, 0.92f);
                g.drawCenteredString(font, hit + "/3", mid - 50, cy + 4, 0xFFFFE078);
                EmiForgeWidgets.drawArrowAnim(g, mid - 2, cy + 2, mid + 32, t * 1.4f, 0xFFFFD058);
                EmiForgeWidgets.drawGlowDisc(g, mid + 54, cy + 2, 16, 0xFF8828, hit == 3 ? 0.9f : 0.3f);
                EmiForgeWidgets.drawMiniItem(g, blank, mid + 54, cy + 2, hit == 3 ? 1.25f : 0.95f);
            }
        }

        // ---- 2. HEAT (Load flame bed -> Ignite & Bellows -> Take on Ready -> Reset w/ Coal) ----
        private static void drawHeatScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int mid = x + w / 2;
            ItemStack hearth = new ItemStack(ModBlocks.FORGE_HEARTH);
            ItemStack blank = new ItemStack(ModItems.FORGE_BLANK);
            if (f == 0) {
                boolean dropped = t > 0.45f;
                EmiForgeWidgets.drawGlowDisc(g, mid, cy + 6, 20, dropped ? ForgeFlame.SOUL.primaryRgb() : 0xFF8020, 0.85f);
                EmiForgeWidgets.drawMiniItem(g, hearth, mid, cy + 8, 1.4f);
                if (!dropped) {
                    EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.SOUL_SAND), mid, Mth.lerp(t / 0.45f, cy - 14, cy - 2), 0.9f);
                } else {
                    g.drawCenteredString(font, Component.translatable("flame.mod_template.soul"), mid, cy - 14, 0xFF66E2FF);
                }
                // Side mini icons of the 4 elemental blocks
                ForgeFlame[] extra = {ForgeFlame.SOUL, ForgeFlame.AMETHYST, ForgeFlame.BLAZE, ForgeFlame.DRAGON};
                for (int i = 0; i < extra.length; i++) {
                    int ix = x + 46 + (i >= 2 ? w - 92 : 0);
                    int iy = cy - 4 + (i % 2) * 16;
                    EmiForgeWidgets.drawGlowDisc(g, ix, iy, 8, extra[i].primaryRgb(), 0.55f);
                    EmiForgeWidgets.drawMiniItem(g, new ItemStack(extra[i].iconItem()), ix, iy, 0.72f);
                }
            } else if (f == 1) {
                int left = x + 78;
                EmiForgeWidgets.drawGlowDisc(g, left, cy + 4, 20, ForgeFlame.SOUL.primaryRgb(), 0.7f + 0.3f * Mth.sin(t * 14f));
                EmiForgeWidgets.drawMiniItem(g, hearth, left, cy + 7, 1.25f);
                float pump = Mth.sin(t * 6f * Mth.PI);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.FLINT_AND_STEEL), left - 22, cy - 6, 0.78f);
                g.drawString(font, "»", left + 16 + Math.round(pump * 2), cy + 4, 0xFF70ECFF, true);
                int bx = mid - 12, by = cy + 2, bw = 120;
                int c = Math.round(Mth.lerp(t, 680, 1260));
                g.drawString(font, c + "°C", bx, by - 10, 0xFF70ECFF, true);
                g.fill(bx, by, bx + bw, by + 6, 0xFF18242C);
                g.fill(bx, by, bx + Math.round(bw * t), by + 6, 0xFF38D4FF);
            } else if (f == 2) {
                int left = x + 56, right = x + w - 50;
                EmiForgeWidgets.drawGlowDisc(g, left, cy + 4, 16, ForgeFlame.SOUL.primaryRgb(), 0.85f);
                EmiForgeWidgets.drawMiniItem(g, hearth, left, cy + 7, 1.22f);
                EmiForgeWidgets.drawMiniItem(g, blank, left, cy - 6, 0.82f);
                int bx = mid - 56, by = cy + 3, bw = 112;
                g.fill(bx, by, bx + bw, by + 7, 0xFF241B15);
                g.fill(bx + 40, by, bx + 82, by + 7, 0xFF3EA84E); // green ready window
                g.fill(bx + 90, by, bx + bw, by + 7, 0xFFD02818); // red overheat!
                int nx = bx + Math.round(Mth.lerp(Math.min(1f, t * 1.15f), 10, 68));
                g.fill(nx - 1, by - 2, nx + 2, by + 9, 0xFFFFFFFF);
                if (nx >= bx + 40) {
                    g.drawCenteredString(font, "✓ OK!", right, cy - 11, 0xFF7CE87A);
                    EmiForgeWidgets.drawMiniItem(g, new ItemStack(ModItems.FORGE_TONGS), right, cy + 6, 0.9f);
                }
            } else {
                boolean reset = t > 0.45f;
                EmiForgeWidgets.drawGlowDisc(g, mid, cy + 5, 18, reset ? 0xFF9028 : ForgeFlame.DRAGON.primaryRgb(), 0.85f);
                EmiForgeWidgets.drawMiniItem(g, hearth, mid, cy + 7, 1.25f);
                if (!reset) {
                    EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.COAL), mid, Mth.lerp(t / 0.45f, cy - 14, cy - 2), 0.88f);
                } else {
                    g.drawCenteredString(font, Component.translatable("flame.mod_template.coal"), mid, cy - 14, 0xFFFFB84C);
                }
            }
        }

        // ---- 3. FORGE (Calibrate -> Charge & Strike -> Flip & Reheat Loop -> Temper Sweep) ----
        private static void drawForgeScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int mid = x + w / 2;
            ItemStack anvil = new ItemStack(ModBlocks.FORGE_ANVIL);
            ItemStack hammer = new ItemStack(ModItems.FORGE_HAMMER);
            if (f == 0) {
                // Visual split anvil: BACK (Force) vs FRONT (Balance)
                boolean forceOk = t > 0.35f;
                boolean balOk = t > 0.70f;
                g.fill(mid - 64, cy - 4, mid - 2, cy + 16, forceOk ? 0x4438A848 : 0x44C84028);
                g.fill(mid + 2, cy - 4, mid + 64, cy + 16, balOk ? 0x4438A848 : 0x44C84028);
                g.drawCenteredString(font, (forceOk ? "✓ " : "✗ ") + Component.translatable("emi.mod_template.scene.force").getString(),
                    mid - 33, cy + 2, forceOk ? 0xFF7CE87A : 0xFFFF9070);
                g.drawCenteredString(font, (balOk ? "✓ " : "✗ ") + Component.translatable("emi.mod_template.scene.style").getString(),
                    mid + 33, cy + 2, balOk ? 0xFF7CE87A : 0xFFFF9070);
                float hx = t < 0.5f ? mid - 33 : mid + 33;
                float bob = Math.abs(Mth.sin(t * 4f * Mth.PI)) * 4f;
                EmiForgeWidgets.drawMiniItem(g, hammer, hx, cy - 9 - bob, 0.82f);
            } else if (f == 1) {
                // Live shrinking timing ring + golden charge bar below!
                float share = (t * 1.4f) % 1.0f;
                int rx = mid, ry = cy - 4;
                g.fill(rx - 3, ry - 3, rx + 3, ry + 3, 0xFFFFFFFF);
                int r = Math.max(3, Math.round(Mth.lerp(share, 13, 2)));
                int rc = Math.abs(share - 0.5f) < 0.14f ? 0xFFFFE258 : 0xFF88D888;
                g.fill(rx - r, ry - r, rx + r, ry - r + 1, rc);
                g.fill(rx - r, ry + r - 1, rx + r, ry + r, rc);
                g.fill(rx - r, ry - r, rx - r + 1, ry + r, rc);
                g.fill(rx + r - 1, ry - r, rx + r, ry + r, rc);
                // Charge bar
                int bx = mid - 50, by = cy + 12, bw = 100;
                g.fill(bx, by, bx + bw, by + 5, 0xFF281E18);
                g.fill(bx + 44, by, bx + 68, by + 5, 0xFF8A6818);
                int fw = Math.round(bw * Mth.clamp(share * 1.25f, 0f, 1f));
                g.fill(bx, by, bx + fw, by + 5, fw >= 44 && fw <= 68 ? 0xFFFFE45C : 0xFFE68028);
                if (Math.abs(share - 0.5f) < 0.12f) {
                    g.drawString(font, "✦", rx + 24, ry - 4, 0xFFFFE878, true);
                }
            } else if (f == 2) {
                // Multi-heat flame sequence cycle loop!
                ForgeFlame[] seq = ForgeFlame.values();
                int gap = 40;
                int sx = mid - (seq.length - 1) * gap / 2;
                int activeIdx = Math.min(seq.length - 1, (int) (t * seq.length));
                for (int i = 0; i < seq.length; i++) {
                    int fx = sx + i * gap;
                    boolean cur = i == activeIdx;
                    EmiForgeWidgets.drawGlowDisc(g, fx, cy + 2, cur ? 13 : 8, seq[i].primaryRgb(), cur ? 0.95f : 0.4f);
                    EmiForgeWidgets.drawMiniItem(g, new ItemStack(seq[i].iconItem()), fx, cy + 2, cur ? 0.95f : 0.72f);
                    g.drawCenteredString(font, String.valueOf(i + 1), fx, cy - 14, cur ? 0xFFFFFFFF : 0xFFA89888);
                    if (i < seq.length - 1) {
                        g.drawCenteredString(font, "›", fx + gap / 2, cy - 2, i < activeIdx ? 0xFFFFD868 : 0xFF706050);
                    }
                }
            } else {
                // Tempering sweep across blade bar with glowing hot spots
                int bx = mid - 72, by = cy, bw = 144;
                g.fill(bx, by, bx + bw, by + 8, 0xFF302420);
                int[] spots = {26, 70, 114};
                float line = (t < 0.5f) ? t * 2f : 2f - t * 2f;
                int lx = bx + Math.round(bw * line);
                for (int sp : spots) {
                    boolean hit = Math.abs((bx + sp) - lx) < 12;
                    g.fill(bx + sp - 10, by, bx + sp + 10, by + 8, hit ? 0xFFFFE060 : 0xFFA048E0);
                }
                g.fill(lx - 1, by - 4, lx + 2, by + 12, 0xFFFFFFFF);
                EmiForgeWidgets.drawMiniItem(g, anvil, bx - 16, cy + 4, 0.8f);
            }
        }

        // ---- 4. QUENCH ----
        private static void drawQuenchScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int mid = x + w / 2;
            ItemStack barrel = new ItemStack(ModBlocks.QUENCH_BARREL);
            if (f == 0) {
                EmiForgeWidgets.drawGlowDisc(g, mid, cy + 8, 16, 0x38B8F0, t * 0.8f);
                EmiForgeWidgets.drawMiniItem(g, barrel, mid, cy + 9, 1.35f);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.WATER_BUCKET), mid + 14, cy - 10 + t * 8f, 0.9f);
                g.drawCenteredString(font, Math.min(3, 1 + (int) (t * 3f)) + "/3", mid - 24, cy + 4, 0xFF70DCFF);
            } else if (f == 1) {
                int dip = Math.min(3, 1 + (int) (t * 3f));
                float plunge = Math.abs(Mth.sin(t * 3f * Mth.PI));
                EmiForgeWidgets.drawGlowDisc(g, mid, cy + 6, 18, 0x80E0FF, 1f - plunge * 0.6f);
                EmiForgeWidgets.drawMiniItem(g, barrel, mid, cy + 10, 1.35f);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(ModItems.FORGE_TONGS), mid, cy - 10 + plunge * 11f, 0.9f);
                g.drawCenteredString(font, dip + "/3  ≥450°C", mid + 54, cy + 2, 0xFF70DCFF);
            } else {
                EmiForgeWidgets.drawMiniItem(g, barrel, mid - 72, cy + 6, 1.15f);
                EmiForgeWidgets.drawArrowAnim(g, mid - 48, cy + 4, mid - 10, t * 1.4f, 0xFF70DCFF);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.GRINDSTONE), mid + 14, cy + 5, 1.1f);
                g.drawCenteredString(font, "/", mid + 38, cy + 2, 0xFFA89888);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(ModItems.FORGE_OIL), mid + 62, cy + 5, 1.1f);
            }
        }

        // ---- 5. SHARPEN ----
        private static void drawSharpenScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int mid = x + w / 2;
            if (f == 0) {
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.IRON_SWORD), mid - 34, cy + 2, 1.15f);
                EmiForgeWidgets.drawArrowAnim(g, mid - 14, cy + 4, mid + 14, t * 1.4f, 0xFFFFD058);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.GRINDSTONE), mid + 34, cy + 6, 1.25f);
            } else if (f == 1) {
                int bx = mid - 72, by = cy + 2, bw = 144;
                g.fill(bx, by, bx + bw, by + 8, 0xFF28201A);
                float drift = 0.5f + Mth.sin(t * 2f * Mth.PI) * 0.14f;
                int z0 = bx + Math.round(bw * (drift - 0.14f));
                int z1 = bx + Math.round(bw * (drift + 0.14f));
                int c0 = bx + Math.round(bw * (drift - 0.06f));
                int c1 = bx + Math.round(bw * (drift + 0.06f));
                g.fill(z0, by, z1, by + 8, 0xFF3E984E);
                g.fill(c0, by, c1, by + 8, 0xFFFFD248);
                g.fill(z1 + 10, by, bx + bw, by + 8, 0xFF9E2018);
                int nx = bx + Math.round(bw * (drift + Mth.sin(t * 6f * Mth.PI) * 0.05f));
                g.fill(nx - 1, by - 3, nx + 2, by + 11, 0xFFFFFFFF);
            } else {
                for (int i = 0; i < 4; i++) {
                    int px = mid - 58 + i * 30;
                    boolean done = i <= (int) (t * 4f);
                    g.fill(px, cy, px + 26, cy + 7, done ? 0xFFFFD048 : 0xFF342A22);
                }
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(ModItems.FORGE_OIL), mid + 76, cy + 3, 1.0f);
            }
        }

        // ---- 6. OIL ----
        private static void drawOilScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int mid = x + w / 2;
            if (f == 0) {
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(ModItems.FORGE_OIL), mid - 34, cy + 2, 1.15f);
                EmiForgeWidgets.drawArrowAnim(g, mid - 14, cy + 4, mid + 14, t * 1.4f, 0xFF56D4F0);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(ModBlocks.FORGE_ANVIL), mid + 34, cy + 6, 1.25f);
            } else if (f == 1) {
                int segW = 24, gap = 4, n = 5;
                int bx = mid - (n * segW + (n - 1) * gap) / 2;
                float cur = t < 0.5f ? t * 2f : 2f - t * 2f;
                int done = Math.min(n, (int) (t * (n + 1)));
                for (int i = 0; i < n; i++) {
                    g.fill(bx + i * (segW + gap), cy, bx + i * (segW + gap) + segW, cy + 8,
                        i < done ? 0xFFD4A238 : 0xFF423E3C);
                }
                int cx = bx + Math.round((n * segW + (n - 1) * gap) * cur);
                g.fill(cx - 1, cy - 3, cx + 2, cy + 11, 0xFFFFF4B8);
                // Oil rag bar underneath
                g.fill(bx, cy + 13, bx + Math.round(136 * (1f - t * 0.6f)), cy + 16, 0xFFE0A838);
            } else {
                EmiForgeWidgets.drawGlowDisc(g, mid, cy + 2, 22, 0xFFFFD248, 0.7f + 0.3f * Mth.sin(t * 10f));
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.NETHERITE_SWORD), mid, cy + 2, 1.4f);
                g.drawCenteredString(font, "★★★★", mid, cy - 15, 0xFFFFD84C);
            }
        }

        // ---- 7. INLAY ----
        private static void drawInlayScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int mid = x + w / 2;
            if (f == 0) {
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.AMETHYST_SHARD), mid - 42, cy + 2, 1.1f);
                g.drawCenteredString(font, "+", mid - 24, cy - 2, 0xFFD8CCB8);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.DIAMOND_SWORD), mid - 8, cy + 2, 1.05f);
                EmiForgeWidgets.drawArrowAnim(g, mid + 10, cy + 4, mid + 32, t * 1.4f, 0xFFC272F4);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(ModBlocks.FORGE_ANVIL), mid + 52, cy + 6, 1.2f);
            } else if (f == 1) {
                int bx = mid - 66, by = cy + 2, bw = 132;
                g.fill(bx, by, bx + bw, by + 7, 0xFF28201A);
                g.fill(mid - 16, by, mid + 16, by + 7, 0xFF3E984E);
                g.fill(mid - 6, by, mid + 6, by + 7, 0xFFC874FF);
                int cx = bx + Math.round(bw * ((t * 1.5f) % 1f));
                g.fill(cx - 1, by - 3, cx + 2, by + 10, 0xFFFFFFFF);
            } else {
                EmiForgeWidgets.drawGlowDisc(g, mid, cy + 2, 20, 0xC874FF, 0.85f);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.DIAMOND_SWORD), mid, cy + 2, 1.35f);
                g.drawCenteredString(font, "✦✦✦", mid, cy - 15, 0xFFE2A8FF);
            }
        }

        // ---- 8. UTILITY ----
        private static void drawUtilityScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int mid = x + w / 2;
            if (f == 0) {
                ItemStack[] kits = {
                    new ItemStack(ModItems.FIELD_REPAIR_KIT_1),
                    new ItemStack(ModItems.FIELD_REPAIR_KIT_2),
                    new ItemStack(ModItems.FIELD_REPAIR_KIT_3)
                };
                String[] pcts = {"30%", "50%", "70%"};
                for (int i = 0; i < 3; i++) {
                    int kx = mid - 56 + i * 56;
                    EmiForgeWidgets.drawMiniItem(g, kits[i], kx, cy, 1.15f);
                    g.drawCenteredString(font, pcts[i], kx, cy + 12, 0xFF7CE87A);
                }
            } else if (f == 1) {
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.IRON_SWORD), mid - 48, cy + 2, 1.1f);
                EmiForgeWidgets.drawArrowAnim(g, mid - 28, cy + 4, mid - 6, t * 1.4f, 0xFFFFAE46);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.GRINDSTONE), mid + 10, cy + 4, 1.1f);
                EmiForgeWidgets.drawArrowAnim(g, mid + 26, cy + 4, mid + 46, t * 1.4f, 0xFF7CE87A);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.IRON_INGOT, 2), mid + 62, cy + 2, 1.1f);
            } else {
                for (int i = 0; i < 4; i++) {
                    int ix = mid - 18 + (i % 2) * 14;
                    int iy = cy + 8 - (i / 2) * 7;
                    EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.IRON_INGOT), ix, iy, 0.9f);
                }
                g.drawCenteredString(font, "≤ 24", mid + 28, cy + 2, 0xFFFFD868);
            }
        }
    }
}
