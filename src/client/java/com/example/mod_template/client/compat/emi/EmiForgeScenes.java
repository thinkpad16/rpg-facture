package com.example.mod_template.client.compat.emi;

import com.example.mod_template.forge.ForgeFlame;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import java.util.ArrayList;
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
 * Rich interactive, animated workshop schematic dioramas and synchronized numbered step callouts for the Blacksmith
 * EMI guide: tall 88px blueprint viewport with labeled multiblock cutaways (Hearth bottom coal vs top flame bed, Anvil
 * center Force vs horn Style), animated tool motion, click ripples, spark/steam bursts, live minigame bar demos,
 * manual prev/next frame buttons, hover pause, and clickable synchronized step rows.
 */
final class EmiForgeScenes {

    private static final long FRAME_MS = 4200L;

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
            lockedUntilMs = nowMs + 11000L;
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

    // ------------------------------------------------------------------ Compact Active Step Panel (Create-Ponder style)

    /**
     * Compact fixed-height (24px) panel synced to {@link SceneController#frame(long)} that shows ONLY the active
     * animation step (keycap + mouse glyph + concise 1–2 line cue) plus a right-hand warning/tip badge ({@code !} or
     * {@code ★}) whose hover tooltip shows the stage's warning note — eliminating multi-paragraph walls of text and
     * keeping every EMI guide card strictly inside EMI's frame at all GUI scales.
     */
    static final class ActiveStepPanel extends Widget {
        static final int HEIGHT = 24;
        private static final int NOTE_W = 18;
        private final Bounds bounds;
        private final List<StepSpec> steps;
        private final SceneController ctrl;
        private final Component noteText;
        private final boolean noteWarning;

        ActiveStepPanel(int x, int y, int width, List<StepSpec> steps, SceneController ctrl,
                        Component noteText, boolean noteWarning) {
            this.bounds = new Bounds(x, y, width, HEIGHT);
            this.steps = steps;
            this.ctrl = ctrl;
            this.noteText = noteText;
            this.noteWarning = noteWarning;
        }

        @Override
        public Bounds getBounds() {
            return bounds;
        }

        private boolean inNote(int mouseX, int mouseY) {
            return bounds.contains(mouseX, mouseY) && mouseX >= bounds.x() + bounds.width() - NOTE_W;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            if (steps.isEmpty()) return;
            Font font = Minecraft.getInstance().font;
            long now = Util.getMillis();
            int f = Mth.clamp(ctrl.frame(now), 0, steps.size() - 1);
            StepSpec spec = steps.get(f);

            int x = bounds.x();
            int y = bounds.y();
            int w = bounds.width();
            int h = bounds.height();
            int mainW = w - NOTE_W - 2;
            boolean hovMain = bounds.contains(mouseX, mouseY) && mouseX < x + mainW;
            boolean hovNote = inNote(mouseX, mouseY);

            EmiForgeWidgets.drawCalloutBox(g, x, y, mainW, h, spec.accentColor(), true, hovMain);

            int ny = y + (h - 10) / 2;
            int numBg = spec.accentColor() | 0xFF000000;
            g.fill(x + 5, ny, x + 15, ny + 10, numBg);
            g.drawString(font, String.valueOf(f + 1), x + 8, ny + 1, 0xFF140D08, false);

            Component keycap = Component.translatable(spec.keycapKey());
            int kx = x + 18;
            EmiForgeWidgets.drawKeycap(g, font, kx, ny, keycap, spec.accentColor());
            int badgeW = EmiForgeWidgets.keycapWidth(font, keycap);
            int mouseW = (spec.leftMouse() || spec.rightMouse()) ? 10 : 0;
            if (mouseW > 0) {
                EmiForgeWidgets.drawMouseIcon(g, kx + badgeW + 2, ny, spec.leftMouse(), spec.rightMouse());
            }

            int tx = kx + badgeW + mouseW + 5;
            int availW = Math.max(60, mainW - (tx - x) - 5);
            Component txt = Component.translatable(spec.textKey());
            int rawW = font.width(txt);
            int tc = 0xFF1A120C;
            if (rawW <= availW) {
                g.drawString(font, txt, tx, y + (h - 7) / 2, tc, false);
            } else {
                List<FormattedCharSequence> lines = font.split(txt, availW);
                if (lines.size() <= 2) {
                    int ty = y + (h - lines.size() * 9) / 2 + 1;
                    for (FormattedCharSequence ln : lines) {
                        g.drawString(font, ln, tx, ty, tc, false);
                        ty += 9;
                    }
                } else {
                    // Auto-scale gently so even verbose text fits cleanly in 2 crisp lines!
                    float sc = 0.80f;
                    int scaledW = Math.round(availW / sc);
                    List<FormattedCharSequence> sl = font.split(txt, scaledW);
                    int show = Math.min(2, sl.size());
                    g.pose().pushPose();
                    g.pose().translate(tx, y + (h - show * 9f * sc) / 2f + 0.5f, 0f);
                    g.pose().scale(sc, sc, 1f);
                    for (int i = 0; i < show; i++) {
                        g.drawString(font, sl.get(i), 0, i * 9, tc, false);
                    }
                    g.pose().popPose();
                }
            }

            // Right-hand warning / tip icon badge (hover for full note!)
            int nx = x + w - NOTE_W;
            int bg = noteWarning ? (hovNote ? 0x66D83020 : 0x38C82818) : (hovNote ? 0x5844A048 : 0x303A8A3C);
            int rim = noteWarning ? (hovNote ? 0xFFFF6850 : 0xFFC83020) : (hovNote ? 0xFF7CE87A : 0xFF3E8E46);
            g.fill(nx, y, nx + NOTE_W, y + h, bg);
            g.fill(nx, y, nx + NOTE_W, y + 1, rim);
            g.fill(nx, y + h - 1, nx + NOTE_W, y + h, rim);
            g.fill(nx, y + 1, nx + 1, y + h - 1, rim);
            g.fill(nx + NOTE_W - 1, y + 1, nx + NOTE_W, y + h - 1, rim);
            g.drawCenteredString(font, noteWarning ? "!" : "★", nx + NOTE_W / 2, y + (h - 7) / 2,
                noteWarning ? 0xFFFF5848 : 0xFF68DC70);
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button == 0 && bounds.contains(mouseX, mouseY) && !inNote(mouseX, mouseY)) {
                EmiForgeWidgets.clickSound();
                long now = Util.getMillis();
                ctrl.jumpTo((ctrl.frame(now) + 1) % steps.size(), now);
                return true;
            }
            return false;
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            Font font = Minecraft.getInstance().font;
            List<ClientTooltipComponent> out = new ArrayList<>();
            if (inNote(mouseX, mouseY)) {
                ChatFormatting fmt = noteWarning ? ChatFormatting.RED : ChatFormatting.GREEN;
                for (FormattedCharSequence ln : font.split(noteText.copy().withStyle(fmt), 220)) {
                    out.add(ClientTooltipComponent.create(ln));
                }
                return out;
            }
            int cur = ctrl.frame(Util.getMillis());
            for (int i = 0; i < steps.size(); i++) {
                StepSpec s = steps.get(i);
                ChatFormatting fmt = i == cur ? ChatFormatting.GOLD : ChatFormatting.GRAY;
                Component line = Component.literal((i + 1) + ". ").withStyle(i == cur ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY)
                    .append(Component.translatable(s.textKey()).withStyle(fmt));
                for (FormattedCharSequence ln : font.split(line, 230)) {
                    out.add(ClientTooltipComponent.create(ln));
                }
            }
            out.add(ClientTooltipComponent.create(
                Component.translatable("emi.mod_template.scene.hint").withStyle(ChatFormatting.DARK_GRAY).getVisualOrderText()));
            return out;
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
            } else if (rawW <= avail * 1.38f) {
                this.singleScale = avail / (float) rawW;
                this.lines = List.of();
                this.bounds = new Bounds(x, y, width, 13);
            } else {
                // Keep the flame guide footer on one row, with the full instruction on hover.
                this.singleScale = 0.0f;
                this.lines = font.split(text, avail);
                this.bounds = new Bounds(x, y, width, 13);
            }
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            return lines.stream().map(ClientTooltipComponent::create).toList();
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
            int bg = warning ? 0x28C82818 : 0x243A8A3C;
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
                String preview = font.plainSubstrByWidth(rawText.getString(), w - 20 - font.width("..."));
                g.drawString(font, preview + "...", x + 15, y + (h - 7) / 2, tc, false);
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
                : (stage == EmiForgeStages.Stage.FORGE && f == 3) ? ForgeFlame.AMETHYST.primaryRgb()
                : (stage == EmiForgeStages.Stage.FORGE && f == 4) ? ForgeFlame.DRAGON.primaryRgb()
                : tintRgb;
            EmiForgeWidgets.drawDioramaFrame(g, x, y, w, h, dynTint);

            // Top-left live step caption + frame counter
            Component cap = Component.translatable("emi.mod_template.scene." + stage.key + ".cap." + f);
            String stepCount = "[" + (f + 1) + "/" + ctrl.frameCount + "] ";
            int capW = font.width(stepCount) + font.width(cap);
            g.fill(x + 3, y + 3, x + 9 + capW, y + 13, 0xCC120C08);
            g.fill(x + 3, y + 3, x + 5, y + 13, dynTint | 0xFF000000);
            g.drawString(font, stepCount, x + 7, y + 4, 0xFFB8A890, false);
            g.drawString(font, cap, x + 7 + font.width(stepCount), y + 4, 0xFFFFE6A0, true);

            // Top-right manual ◀ / ▶ buttons + optional ≤3 blocks reach badge + pause sign
            int rx = x + w - 3;
            int nextX0 = rx - 11;
            int prevX0 = nextX0 - 12;
            boolean hovNext = mouseX >= nextX0 && mouseX < rx && mouseY >= y + 3 && mouseY < y + 13;
            boolean hovPrev = mouseX >= prevX0 && mouseX < nextX0 - 1 && mouseY >= y + 3 && mouseY < y + 13;
            g.fill(nextX0, y + 3, rx, y + 13, hovNext ? 0xDD5A4024 : 0xCC18110C);
            g.drawString(font, "▸", nextX0 + 3, y + 4, hovNext ? 0xFFFFFFFF : 0xFFFFD878, false);
            g.fill(prevX0, y + 3, nextX0 - 1, y + 13, hovPrev ? 0xDD5A4024 : 0xCC18110C);
            g.drawString(font, "◂", prevX0 + 3, y + 4, hovPrev ? 0xFFFFFFFF : 0xFFFFD878, false);
            rx = prevX0 - 3;

            if (showReach) {
                Component reach = Component.translatable("emi.mod_template.badge.reach");
                int reachW = EmiForgeWidgets.keycapWidth(font, reach);
                EmiForgeWidgets.drawKeycap(g, font, rx - reachW, y + 3, reach, EmiForgeWidgets.KEY_CYAN);
                rx -= reachW + 3;
            }
            if (hov) {
                String tag = "❚❚";
                g.drawString(font, tag, rx - font.width(tag), y + 4, 0xDDFFD878, false);
            }

            // Stage-specific animated workshop schematic (adapts cleanly to viewport height)
            // They are drawn for a view 82 high and shrink with it, so labels keep clear of the caption and the step pills.
            float k = Math.min(1f, h / 82f);
            int sceneW = Math.round(w / k);
            int sceneH = Math.round(h / k);
            int cy = sceneH / 2;
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(k, k, 1f);
            switch (stage) {
                case BLANK -> drawBlankScene(g, font, 0, 0, sceneW, sceneH, cy, f, t);
                case HEAT -> drawHeatScene(g, font, 0, 0, sceneW, sceneH, cy, f, t);
                case FORGE -> drawForgeScene(g, font, 0, 0, sceneW, sceneH, cy, f, t);
                case QUENCH -> drawQuenchScene(g, font, 0, 0, sceneW, sceneH, cy, f, t);
                case SHARPEN -> drawSharpenScene(g, font, 0, 0, sceneW, sceneH, cy, f, t);
                case OIL -> drawOilScene(g, font, 0, 0, sceneW, sceneH, cy, f, t);
                case INLAY -> drawInlayScene(g, font, 0, 0, sceneW, sceneH, cy, f, t);
                case UTILITY -> drawUtilityScene(g, font, 0, 0, sceneW, sceneH, cy, f, t);
            }
            g.pose().popPose();

            // Bottom clickable numbered step pills with live progress fill (visual-first navigation!)
            int pad = 5;
            int gap = 3;
            int n = ctrl.frameCount;
            int segW = (w - pad * 2 - gap * (n - 1)) / n;
            int tabH = 9;
            int ty = y + h - tabH - 2;
            for (int i = 0; i < n; i++) {
                int sx = x + pad + i * (segW + gap);
                boolean hovTab = mouseX >= sx && mouseX < sx + segW && mouseY >= ty - 1 && mouseY <= ty + tabH;
                g.fill(sx, ty, sx + segW, ty + tabH, hovTab ? 0xDD32251B : 0xCC150F0B);
                if (i < f) {
                    g.fill(sx + 1, ty + 1, sx + segW - 1, ty + tabH - 1, 0xFF6B5022);
                    g.fill(sx + 1, ty + tabH - 2, sx + segW - 1, ty + tabH - 1, 0xFFD9A848);
                } else if (i == f) {
                    int fw = Math.max(3, Math.round((segW - 2) * t));
                    g.fill(sx + 1, ty + 1, sx + 1 + fw, ty + tabH - 1, 0xCC8A621C);
                    g.fill(sx + 1, ty + tabH - 2, sx + 1 + fw, ty + tabH - 1, 0xFFFFE680);
                }
                int rim = i == f ? 0xFFFFE278 : hovTab ? 0xFFD9B266 : 0xFF4A3A2C;
                g.fill(sx, ty, sx + segW, ty + 1, rim);
                g.fill(sx, ty + tabH - 1, sx + segW, ty + tabH, 0xFF0A0705);
                g.fill(sx, ty + 1, sx + 1, ty + tabH - 1, rim);
                g.fill(sx + segW - 1, ty + 1, sx + segW, ty + tabH - 1, rim);
                String lbl = String.valueOf(i + 1);
                int numCol = i == f ? 0xFFFFF8D0 : i < f ? 0xFFE8CA78 : (hovTab ? 0xFFFFFFFF : 0xFFA89884);
                g.pose().pushPose();
                g.pose().translate(sx + segW / 2f, ty + 1.5f, 0f);
                g.pose().scale(0.76f, 0.76f, 1f);
                g.drawString(font, lbl, -font.width(lbl) / 2, 0, numCol, false);
                g.pose().popPose();
            }
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button != 0 || !bounds.contains(mouseX, mouseY)) return false;
            EmiForgeWidgets.clickSound();
            long now = Util.getMillis();
            int n = ctrl.frameCount;
            int rx = bounds.x() + bounds.width() - 3;
            int nextX0 = rx - 11;
            int prevX0 = nextX0 - 12;
            if (mouseY >= bounds.y() + 2 && mouseY <= bounds.y() + 14 && mouseX >= prevX0 && mouseX < rx) {
                int cur = ctrl.frame(now);
                ctrl.jumpTo(mouseX >= nextX0 ? (cur + 1) % n : (cur + n - 1) % n, now);
                return true;
            }
            if (mouseY >= bounds.y() + bounds.height() - 14) {
                int rel = mouseX - (bounds.x() + 5);
                int span = Math.max(1, bounds.width() - 10);
                ctrl.jumpTo(Mth.clamp(rel * n / span, 0, n - 1), now);
            } else {
                ctrl.jumpTo((ctrl.frame(now) + 1) % n, now);
            }
            return true;
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            return List.of(ClientTooltipComponent.create(
                Component.translatable("emi.mod_template.scene.hint").withStyle(ChatFormatting.GRAY).getVisualOrderText()));
        }

        // ------------------------------------------------------------------ 1. BLANK (4 frames)
        private static void drawBlankScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int left = x + 68, mid = x + w / 2, right = x + w - 68;
            ItemStack hearth = new ItemStack(ModBlocks.FORGE_HEARTH);
            ItemStack anvil = new ItemStack(ModBlocks.FORGE_ANVIL);
            ItemStack ingot = new ItemStack(Items.IRON_INGOT);
            ItemStack oreIngot = new ItemStack(ModItems.ingotFor(RpgOreTier.SUNBRASS));
            ItemStack stick = new ItemStack(Items.STICK);
            ItemStack tongs = new ItemStack(ModItems.FORGE_TONGS);
            ItemStack hammer = new ItemStack(ModItems.FORGE_HAMMER);
            ItemStack blank = new ItemStack(ModItems.FORGE_BLANK);

            if (f == 0) {
                // Use the same threshold as the server for the example ingot.
                EmiForgeWidgets.drawGlowDisc(g, left, cy + 4, 24, 0xFF7A20, 0.72f + 0.28f * Mth.sin(t * 10f));
                EmiForgeWidgets.drawMiniItem(g, hearth, left, cy + 8, 1.55f);
                float drop = Math.min(1f, t * 2.2f);
                EmiForgeWidgets.drawMiniItem(g, ingot, left - 6, Mth.lerp(drop, cy - 22, cy - 8), 0.92f);
                EmiForgeWidgets.drawMiniItem(g, oreIngot, left + 8, Mth.lerp(drop, cy - 26, cy - 8), 0.92f);
                EmiForgeWidgets.drawSparkBurst(g, left, cy - 4, (t * 2f) % 1f, 0xFFFFB040, true);
                EmiForgeWidgets.drawPillTag(g, font, left, cy + 20, Component.translatable("emi.mod_template.dia.hearth_coal"), 0xFFFF8828, 0xFFFFE29A);

                int bx = mid - 18, by = cy + 2, bw = 152;
                int min = com.example.mod_template.smith.ForgeWork.minWeldTempC(
                    com.example.mod_template.forge.ForgeMetalLogic.profileFor(ingot));
                int curC = Math.round(Mth.lerp(t, 20, min + 100));
                g.drawString(font, curC + "°C", bx, by - 12, curC >= min ? 0xFF7CE87A : 0xFFFFC060, true);
                EmiForgeWidgets.drawTinyCentered(g, font, Component.translatable("emi.mod_template.dia.weld_min", min),
                    bx + bw - 34, by - 10, curC >= min ? 0xFF7CE87A : 0xFFD8CCB8, 0.82f, true);
                g.fill(bx, by, bx + bw, by + 8, 0xFF281E18);
                g.fill(bx, by, bx + Math.round(bw * t), by + 8, curC >= min ? 0xFFFF9828 : 0xFFB83818);
                int markX = bx + Math.round(bw * (min - 20f) / (min + 80f));
                g.fill(markX, by - 3, markX + 2, by + 11, 0xFF7CE87A);
                if (curC >= min) {
                    EmiForgeWidgets.drawPillTag(g, font, bx + bw / 2, by + 14,
                        Component.translatable("emi.mod_template.dia.hot_ready"), 0xFF56D860, 0xFF98FF9A);
                } else {
                    EmiForgeWidgets.drawTinyCentered(g, font, Component.translatable("emi.mod_template.dia.heating"),
                        bx + bw / 2, by + 15, 0xFFD0C0A8, 0.82f, false);
                }
            } else if (f == 1) {
                // Step 2: Carry hot ingots with TONGS from Hearth -> Anvil (never bare hands!)
                EmiForgeWidgets.drawGlowDisc(g, left, cy + 6, 18, 0xFF7A20, 0.7f);
                EmiForgeWidgets.drawMiniItem(g, hearth, left, cy + 8, 1.38f);
                EmiForgeWidgets.drawMiniItem(g, anvil, right, cy + 8, 1.42f);
                EmiForgeWidgets.drawArrowAnim(g, left + 26, cy + 4, right - 26, t * 1.5f, 0xFFFFA838);

                float carryP = Mth.clamp(t * 1.35f, 0f, 1f);
                float carryX = Mth.lerp(carryP, left + 8, right - 6);
                float arcY = cy - 12 - Mth.sin(carryP * Mth.PI) * 10f;
                EmiForgeWidgets.drawGlowDisc(g, Math.round(carryX), Math.round(arcY) + 2, 11, 0xFF9830, 0.9f);
                EmiForgeWidgets.drawRotatedMiniItem(g, tongs, carryX, arcY, 1.0f, -15f + carryP * 30f);
                EmiForgeWidgets.drawMiniItem(g, ingot, carryX + 5, arcY + 4, 0.72f);
                if (carryP > 0.9f) {
                    EmiForgeWidgets.drawClickRipple(g, right, cy + 2, (carryP - 0.9f) * 10f, 0xFFFFC848);
                }
                EmiForgeWidgets.drawPillTag(g, font, mid, cy + 19,
                    Component.translatable("emi.mod_template.dia.tongs_only"), 0xFFE45440, 0xFFFFB0A0);
            } else if (f == 2) {
                // Step 3: Show the two routes converging on the same anvil.
                EmiForgeWidgets.drawMiniItem(g, anvil, left + 26, cy + 9, 1.55f);
                EmiForgeWidgets.drawGlowDisc(g, left + 16, cy - 2, 9, 0xFF8020, 0.7f);
                EmiForgeWidgets.drawMiniItem(g, ingot, left + 16, cy - 3, 0.82f);
                float drop = Math.min(1f, t * 2.0f);
                EmiForgeWidgets.drawMiniItem(g, stick, left + 38, Mth.lerp(drop, cy - 26, cy - 5), 0.92f);
                if (drop >= 0.95f) {
                    EmiForgeWidgets.drawClickRipple(g, left + 38, cy - 5, (t - 0.47f) * 2f, 0xFF4EC8EC);
                }
                EmiForgeWidgets.drawPillTag(g, font, left + 26, cy + 21,
                    Component.translatable("emi.mod_template.dia.cold_ok"), 0xFF4EC8EC, 0xFFB8F0FF);

                // These parts bypass the hearth.
                EmiForgeWidgets.drawMiniItem(g, stick, right - 22, cy - 6, 1f);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.LEATHER), right, cy - 6, 1f);
                EmiForgeWidgets.drawArrowAnim(g, right - 36, cy - 4, left + 52, t, 0xFF4EC8EC);
                EmiForgeWidgets.drawPillTag(g, font, right - 12, cy + 12,
                    Component.translatable("emi.mod_template.dia.switch_plan"), 0xFFE8B442, 0xFFFFEAAC);
            } else {
                // Step 4: 3 hammer blows weld everything into a hot Blank!
                int ax = mid - 44;
                EmiForgeWidgets.drawMiniItem(g, anvil, ax, cy + 10, 1.55f);
                int hit = Math.min(3, 1 + (int) (t * 3f));
                float swingPhase = (t * 3f) % 1f;
                float slam = Mth.sin(swingPhase * Mth.PI);
                EmiForgeWidgets.drawGlowDisc(g, ax, cy - 3, 14, 0xFFFFB840, 0.9f - slam * 0.6f);
                EmiForgeWidgets.drawRotatedMiniItem(g, hammer, ax + 6, cy - 12 - slam * 10f, 1.1f, -35f * slam);
                if (swingPhase > 0.72f) {
                    EmiForgeWidgets.drawSparkBurst(g, ax, cy - 2, (swingPhase - 0.72f) / 0.28f, 0xFFFFD848, false);
                }
                EmiForgeWidgets.drawPillTag(g, font, ax, cy + 22,
                    Component.translatable("emi.mod_template.dia.weld_hits", hit), 0xFFFFB840, 0xFFFFF0A8);

                EmiForgeWidgets.drawArrowAnim(g, ax + 28, cy + 2, mid + 34, t * 1.6f, 0xFFFFD058);
                int bx = mid + 64;
                EmiForgeWidgets.drawGlowDisc(g, bx, cy + 2, 22, 0xFF8828, hit == 3 ? 0.95f : 0.35f);
                EmiForgeWidgets.drawMiniItem(g, blank, bx, cy + 2, hit == 3 ? 1.55f : 1.05f);
                EmiForgeWidgets.drawPillTag(g, font, bx, cy + 22,
                    Component.translatable("emi.mod_template.dia.blank_done"), 0xFF62C86A, 0xFFA8FFA8);
            }
        }

        // ------------------------------------------------------------------ 2. HEAT (4 frames)
        private static void drawHeatScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int mid = x + w / 2;
            ItemStack hearth = new ItemStack(ModBlocks.FORGE_HEARTH);
            ItemStack blank = new ItemStack(ModItems.FORGE_BLANK);

            if (f == 0) {
                // Crystal-clear 2-compartment cutaway of the Forge Hearth!
                int hx = x + 64;
                // Schematic 2-floor hearth box (TOP firepot vs BOTTOM coal alcove)
                g.fill(hx - 24, cy - 22, hx + 24, cy + 20, 0xFF2C2624);
                // Top chamber (elemental flame bed)
                boolean soulIn = t > 0.45f;
                int topCol = soulIn ? 0xFF1A6078 : 0xFF5A3018;
                g.fill(hx - 20, cy - 19, hx + 20, cy - 2, topCol);
                g.fill(hx - 20, cy - 19, hx + 20, cy - 18, soulIn ? 0xFF4CE0FF : 0xFFFF9838);
                // Divider bar
                g.fill(hx - 24, cy - 2, hx + 24, cy + 2, 0xFF524844);
                // Bottom chamber (coal alcove)
                g.fill(hx - 20, cy + 2, hx + 20, cy + 17, 0xFF3E180C);
                g.fill(hx - 20, cy + 16, hx + 20, cy + 17, 0xFFFF7020);
                // Drop Soul Sand into TOP, Coal into BOTTOM
                float drop = Math.min(1f, t / 0.45f);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.SOUL_SAND), hx, Mth.lerp(drop, cy - 24, cy - 10), 0.9f);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.COAL), hx, cy + 10, 0.85f);
                if (soulIn) {
                    EmiForgeWidgets.drawGlowDisc(g, hx, cy - 10, 14, ForgeFlame.SOUL.primaryRgb(), 0.7f);
                }

                // Clear arrows + right-side callout pills pointing to TOP vs BOTTOM
                EmiForgeWidgets.drawArrowAnim(g, hx + 28, cy - 10, hx + 62, t * 1.4f, 0xFF4EC8EC);
                EmiForgeWidgets.drawPillTag(g, font, x + 208, cy - 15,
                    Component.translatable("emi.mod_template.dia.hearth_top"), 0xFF4EC8EC, 0xFFB8F6FF);

                EmiForgeWidgets.drawArrowAnim(g, hx + 28, cy + 10, hx + 62, t * 1.4f, 0xFFFF9838);
                EmiForgeWidgets.drawPillTag(g, font, x + 208, cy + 5,
                    Component.translatable("emi.mod_template.dia.hearth_bot"), 0xFFFF9838, 0xFFFFE09A);

                // Tiny row of the 4 flame blocks under top label
                ForgeFlame[] extra = {ForgeFlame.SOUL, ForgeFlame.AMETHYST, ForgeFlame.BLAZE, ForgeFlame.DRAGON};
                for (int i = 0; i < extra.length; i++) {
                    int ix = x + 162 + i * 28;
                    EmiForgeWidgets.drawGlowDisc(g, ix, cy + 23, 7, extra[i].primaryRgb(), 0.55f);
                    EmiForgeWidgets.drawMiniItem(g, new ItemStack(extra[i].iconItem()), ix, cy + 23, 0.72f);
                }
            } else if (f == 1) {
                // Ignite with Flint & Steel + Pump Bellows on the right -> Temperature climbs!
                int left = x + 76;
                float pulse = 0.7f + 0.3f * Mth.sin(t * 14f);
                EmiForgeWidgets.drawGlowDisc(g, left, cy + 2, 24, ForgeFlame.SOUL.primaryRgb(), pulse);
                EmiForgeWidgets.drawMiniItem(g, hearth, left, cy + 6, 1.5f);
                EmiForgeWidgets.drawRotatedMiniItem(g, new ItemStack(Items.FLINT_AND_STEEL), left - 26, cy - 8, 0.92f, -18f * Mth.sin(t * 8f));
                EmiForgeWidgets.drawSparkBurst(g, left, cy - 8, (t * 2.5f) % 1f, 0xFF66E4FF, true);
                // Animated bellows push on right side of hearth
                float pump = Math.abs(Mth.sin(t * 4f * Mth.PI));
                EmiForgeWidgets.drawPillTag(g, font, left + 26, cy + 20,
                    Component.translatable("emi.mod_template.dia.bellows"), 0xFF4EC8EC, 0xFFB8F6FF);
                g.drawString(font, "»»", left + 22 - Math.round(pump * 4), cy + 2, 0xFF70ECFF, true);

                int bx = mid + 6, by = cy + 2, bw = 128;
                int c = Math.round(Mth.lerp(t, 640, 1290));
                g.drawString(font, c + "°C", bx, by - 13, 0xFF70ECFF, true);
                g.fill(bx, by, bx + bw, by + 8, 0xFF18242C);
                g.fill(bx, by, bx + Math.round(bw * t), by + 8, 0xFF38D4FF);
                EmiForgeWidgets.drawTinyCentered(g, font, Component.translatable("emi.mod_template.dia.pump_fast"),
                    bx + bw / 2, by + 13, 0xFFC8E4F0, 0.80f, false);
            } else if (f == 2) {
                // Thermometer zones: Cold | GREEN (chime + pull with tongs!) | RED (Overheat -> scorch!)
                int left = x + 46, right = x + w - 44;
                EmiForgeWidgets.drawGlowDisc(g, left, cy + 4, 18, ForgeFlame.SOUL.primaryRgb(), 0.85f);
                EmiForgeWidgets.drawMiniItem(g, hearth, left, cy + 7, 1.38f);
                EmiForgeWidgets.drawMiniItem(g, blank, left, cy - 9, 0.92f);

                int bx = mid - 66, by = cy + 2, bw = 132;
                g.fill(bx, by, bx + bw, by + 10, 0xFF241B15);
                g.fill(bx + 44, by, bx + 94, by + 10, 0xFF3EA84E); // green ideal window
                g.fill(bx + 100, by, bx + bw, by + 10, 0xFFD02818); // red overheat zone
                EmiForgeWidgets.drawTinyCentered(g, font, Component.translatable("emi.mod_template.dia.zone_green"),
                    bx + 69, by - 11, 0xFF7CE87A, 0.80f, true);
                EmiForgeWidgets.drawTinyCentered(g, font, Component.translatable("emi.mod_template.dia.zone_red"),
                    bx + 116, by - 11, 0xFFFF6858, 0.78f, true);
                int nx = bx + Math.round(Mth.lerp(Math.min(1f, t * 1.12f), 10, 74));
                g.fill(nx - 1, by - 3, nx + 2, by + 13, 0xFFFFFFFF);
                EmiForgeWidgets.drawPillTag(g, font, mid, by + 15,
                    Component.translatable("emi.mod_template.dia.chime_pull"), 0xFF62C86A, 0xFFA8FFA8);

                if (nx >= bx + 44) {
                    EmiForgeWidgets.drawGlowDisc(g, right, cy + 4, 14, 0x62C86A, 0.75f);
                    EmiForgeWidgets.drawMiniItem(g, new ItemStack(ModItems.FORGE_TONGS), right, cy + 4, 1.15f);
                    EmiForgeWidgets.drawClickRipple(g, right, cy + 4, (t * 2f) % 1f, 0xFF7CE87A);
                }
            } else {
                // Reset upper flame bed back to Coal with Shift+RMB Coal on TOP
                boolean reset = t > 0.45f;
                int hx = mid;
                EmiForgeWidgets.drawGlowDisc(g, hx, cy + 2, 24, reset ? 0xFF9028 : ForgeFlame.DRAGON.primaryRgb(), 0.9f);
                EmiForgeWidgets.drawMiniItem(g, hearth, hx, cy + 6, 1.52f);
                if (!reset) {
                    EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.COAL), hx, Mth.lerp(t / 0.45f, cy - 26, cy - 8), 1.05f);
                    EmiForgeWidgets.drawPillTag(g, font, hx, cy + 22,
                        Component.translatable("emi.mod_template.dia.reset_top"), 0xFFE8B442, 0xFFFFEAAC);
                } else {
                    EmiForgeWidgets.drawClickRipple(g, hx, cy - 4, (t - 0.45f) / 0.55f, 0xFFFFB84C);
                    EmiForgeWidgets.drawPillTag(g, font, hx, cy - 22,
                        Component.translatable("flame.mod_template.coal"), 0xFFFF9838, 0xFFFFD878);
                    EmiForgeWidgets.drawPillTag(g, font, hx, cy + 22,
                        Component.translatable("emi.mod_template.dia.reset_done"), 0xFF62C86A, 0xFFA8FFA8);
                }
            }
        }

        // ------------------------------------------------------------------ 3. FORGE (5 frames!)
        private static void drawForgeScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int mid = x + w / 2;
            ItemStack anvil = new ItemStack(ModBlocks.FORGE_ANVIL);
            ItemStack hammer = new ItemStack(ModItems.FORGE_HAMMER);
            ItemStack blank = new ItemStack(ModItems.FORGE_BLANK);
            ItemStack tongs = new ItemStack(ModItems.FORGE_TONGS);
            ItemStack hearth = new ItemStack(ModBlocks.FORGE_HEARTH);

            if (f == 0) {
                // Clean side-by-side 2-Hammer Chooser: Light Forge Hammer vs Heavy Sledgehammer!
                boolean heavySide = t >= 0.5f;
                int lx = x + w / 4 + 4;
                int rx = x + (w * 3) / 4 - 4;
                // Left card: Light Forge Hammer (swords, daggers, bows, light armor)
                g.fill(x + 10, cy - 26, mid - 4, cy + 28, !heavySide ? 0x4424586A : 0x261A1E24);
                g.fill(x + 10, cy - 26, mid - 4, cy - 24, !heavySide ? 0xFF56E0FF : 0xFF3E4E56);
                EmiForgeWidgets.drawGlowDisc(g, lx - 22, cy - 4, !heavySide ? 16 : 9, 0x4EC8EC, !heavySide ? 0.85f : 0.3f);
                EmiForgeWidgets.drawRotatedMiniItem(g, hammer, lx - 22, cy - 4, !heavySide ? 1.25f : 1.0f, !heavySide ? -12f : 0f);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.IRON_SWORD), lx + 16, cy - 8, 0.92f);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.BOW), lx + 34, cy + 2, 0.86f);
                EmiForgeWidgets.drawPillTag(g, font, lx, cy + 16,
                    Component.translatable("emi.mod_template.dia.hammer_light_card"), 0xFF4EC8EC, 0xFFB8F6FF);

                // Right card: Heavy Sledgehammer (claymores, axes, hammers, shields, chestplates)
                g.fill(mid + 4, cy - 26, x + w - 10, cy + 28, heavySide ? 0x4468481A : 0x26241E18);
                g.fill(mid + 4, cy - 26, x + w - 10, cy - 24, heavySide ? 0xFFFFC848 : 0xFF564830);
                EmiForgeWidgets.drawGlowDisc(g, rx - 22, cy - 4, heavySide ? 16 : 9, 0xFFB038, heavySide ? 0.85f : 0.3f);
                EmiForgeWidgets.drawRotatedMiniItem(g, new ItemStack(ModItems.HEAVY_FORGE_HAMMER), rx - 22, cy - 4,
                    heavySide ? 1.25f : 1.0f, heavySide ? -12f : 0f);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.NETHERITE_AXE), rx + 16, cy - 8, 0.92f);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.SHIELD), rx + 34, cy + 2, 0.88f);
                EmiForgeWidgets.drawPillTag(g, font, rx, cy + 16,
                    Component.translatable("emi.mod_template.dia.hammer_heavy_card"), 0xFFFFB038, 0xFFFFEAAC);
            } else if (f == 1) {
                // Live Hammer-Strike Minigame demo: left = shrinking ring on blade, right = golden charge meter!
                float share = (t * 1.35f) % 1.0f;
                int rx = x + 76, ry = cy - 4;
                EmiForgeWidgets.drawGlowDisc(g, rx, ry, 20, 0xFF8828, 0.5f);
                EmiForgeWidgets.drawMiniItem(g, blank, rx, ry, 1.35f);
                // Center target + shrinking timing ring
                g.fill(rx - 3, ry - 3, rx + 3, ry + 3, 0xFFFFFFFF);
                int r = Math.max(3, Math.round(Mth.lerp(share, 18, 2)));
                boolean sweet = Math.abs(share - 0.56f) < 0.14f;
                int rc = sweet ? 0xFFFFE258 : 0xFF88D888;
                g.fill(rx - r, ry - r, rx + r, ry - r + 1, rc);
                g.fill(rx - r, ry + r - 1, rx + r, ry + r, rc);
                g.fill(rx - r, ry - r, rx - r + 1, ry + r, rc);
                g.fill(rx + r - 1, ry - r, rx + r, ry + r, rc);
                if (sweet) {
                    EmiForgeWidgets.drawSparkBurst(g, rx, ry, (share - 0.42f) / 0.28f, 0xFFFFE860, false);
                    EmiForgeWidgets.drawPillTag(g, font, rx, cy + 20,
                        Component.translatable("emi.mod_template.dia.release_now"), 0xFFFFE048, 0xFFFFF4A0);
                } else {
                    EmiForgeWidgets.drawTinyCentered(g, font, Component.translatable("emi.mod_template.dia.wait_ring"),
                        rx, cy + 21, 0xFFD8CCB8, 0.80f, false);
                }

                // Right side: Charge power bar with labeled gold sweet spot
                int bx = mid - 12, by = cy - 2, bw = 148;
                EmiForgeWidgets.drawTinyCentered(g, font, Component.translatable("emi.mod_template.dia.hold_lmb_bar"),
                    bx + bw / 2, by - 13, 0xFFFFE498, 0.82f, true);
                g.fill(bx, by, bx + bw, by + 10, 0xFF281E18);
                g.fill(bx + 62, by, bx + 104, by + 10, 0xFF7A5E14); // gold sweet band
                int fw = Math.round(bw * Mth.clamp(share * 1.25f, 0f, 1f));
                g.fill(bx, by, bx + fw, by + 10, (fw >= 62 && fw <= 104) ? 0xFFFFE45C : 0xFFE68028);
                g.fill(bx + 62, by - 1, bx + 104, by, 0xFFFFF090);
                g.fill(bx + 62, by + 10, bx + 104, by + 11, 0xFFFFF090);
                EmiForgeWidgets.drawTinyCentered(g, font, Component.translatable("emi.mod_template.dia.gold_zone"),
                    bx + 83, by + 15, 0xFFFFE068, 0.80f, true);
            } else if (f == 2) {
                // Flip the workpiece on diamond marker (RMB with Hammer)!
                int fx = mid;
                EmiForgeWidgets.drawMiniItem(g, anvil, fx, cy + 12, 1.55f);
                float flipDeg = t < 0.35f ? 0f : t < 0.72f ? Mth.lerp((t - 0.35f) / 0.37f, 0f, 180f) : 180f;
                EmiForgeWidgets.drawGlowDisc(g, fx, cy - 6, 16, 0xC874FF, 0.7f);
                EmiForgeWidgets.drawRotatedMiniItem(g, blank, fx, cy - 6, 1.35f, flipDeg);
                if (t < 0.45f) {
                    // Glowing diamond flip glyph ❖
                    g.drawCenteredString(font, "❖", fx, cy - 26, 0xFFFFD84C);
                    EmiForgeWidgets.drawPillTag(g, font, fx, cy + 22,
                        Component.translatable("emi.mod_template.dia.flip_rmb"), 0xFFC272F4, 0xFFF0C8FF);
                } else {
                    EmiForgeWidgets.drawSparkBurst(g, fx, cy - 6, (t - 0.45f) / 0.55f, 0xFFD888FF, false);
                    EmiForgeWidgets.drawPillTag(g, font, fx, cy + 22,
                        Component.translatable("emi.mod_template.dia.flipped_ok"), 0xFF62C86A, 0xFFA8FFA8);
                }
            } else if (f == 3) {
                // Visual multi-stage thermal cycle loop: Anvil -> Quench Barrel -> Hearth (next Flame) -> Anvil!
                int ax = x + 48, qx = x + 122, hx = x + 196, ax2 = x + w - 42;
                int phase = Math.min(3, (int) (t * 4f));
                ItemStack barrel = new ItemStack(ModBlocks.QUENCH_BARREL);
                // 1. Anvil (stage 1)
                EmiForgeWidgets.drawGlowDisc(g, ax, cy - 2, phase == 0 ? 17 : 9, 0xFFB038, phase == 0 ? 0.9f : 0.35f);
                EmiForgeWidgets.drawMiniItem(g, anvil, ax, cy, phase == 0 ? 1.25f : 1.0f);
                EmiForgeWidgets.drawArrowAnim(g, ax + 18, cy - 2, qx - 18, t * 1.6f, 0xFF4EC8EC);
                // 2. Mid-Forge Quench Barrel!
                EmiForgeWidgets.drawGlowDisc(g, qx, cy - 2, phase == 1 ? 18 : 10, 0x38D4FF, phase == 1 ? 0.95f : 0.40f);
                EmiForgeWidgets.drawMiniItem(g, barrel, qx, cy, phase == 1 ? 1.28f : 1.02f);
                if (phase == 1) {
                    EmiForgeWidgets.drawSparkBurst(g, qx, cy - 10, (t * 4f) % 1f, 0xFFE8FAFF, true);
                }
                EmiForgeWidgets.drawArrowAnim(g, qx + 18, cy - 2, hx - 18, t * 1.6f, 0xFFC272F4);
                // 3. Reheat on next Hearth Flame!
                EmiForgeWidgets.drawGlowDisc(g, hx, cy - 2, phase == 2 ? 18 : 10, ForgeFlame.AMETHYST.primaryRgb(), phase == 2 ? 0.95f : 0.40f);
                EmiForgeWidgets.drawMiniItem(g, hearth, hx, cy, phase == 2 ? 1.28f : 1.02f);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(ForgeFlame.SOUL.iconItem()), hx - 8, cy - 15, 0.68f);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(ForgeFlame.AMETHYST.iconItem()), hx + 8, cy - 15, 0.68f);
                EmiForgeWidgets.drawArrowAnim(g, hx + 18, cy - 2, ax2 - 16, t * 1.6f, 0xFFFFD048);
                // 4. Back to Anvil (stage 2+)
                EmiForgeWidgets.drawGlowDisc(g, ax2, cy - 2, phase == 3 ? 17 : 9, 0x62C86A, phase == 3 ? 0.9f : 0.35f);
                EmiForgeWidgets.drawMiniItem(g, hammer, ax2, cy - 2, phase == 3 ? 1.22f : 0.98f);
                EmiForgeWidgets.drawPillTag(g, font, mid, cy + 20,
                    Component.translatable("emi.mod_template.dia.reheat_loop"), 0xFF4EC8EC, 0xFFD0F4FF);
            } else {
                // Tempering sweep across blade (3-6 passes, +1 for ★★★★ metal) + Seal of Legend!
                int bx = mid - 86, by = cy - 4, bw = 172;
                g.fill(bx, by, bx + bw, by + 12, 0xFF302420);
                int[] spots = {28, 86, 144};
                float line = (t < 0.5f) ? t * 2f : 2f - t * 2f;
                int lx = bx + Math.round(bw * line);
                boolean anyHit = false;
                for (int sp : spots) {
                    boolean hit = Math.abs((bx + sp) - lx) < 13;
                    anyHit |= hit;
                    g.fill(bx + sp - 12, by, bx + sp + 12, by + 12, hit ? 0xFFFFE060 : 0xFFA048E0);
                    g.fill(bx + sp - 12, by, bx + sp + 12, by + 1, 0xFFFFF4C0);
                }
                g.fill(lx - 1, by - 5, lx + 2, by + 17, 0xFFFFFFFF);
                if (anyHit) {
                    EmiForgeWidgets.drawSparkBurst(g, lx, by + 6, 0.45f, 0xFFFFE868, false);
                }
                EmiForgeWidgets.drawTinyCentered(g, font, Component.translatable("emi.mod_template.dia.temper_tap"),
                    mid, by - 15, 0xFFFFE698, 0.84f, true);
                EmiForgeWidgets.drawPillTag(g, font, mid, cy + 19,
                    Component.translatable("emi.mod_template.dia.temper_legend"), 0xFFE8B442, 0xFFFFEAAC);
            }
        }

        // ------------------------------------------------------------------ 4. QUENCH (3 frames)
        private static void drawQuenchScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int mid = x + w / 2;
            ItemStack barrel = new ItemStack(ModBlocks.QUENCH_BARREL);
            if (f == 0) {
                int fillLvl = Math.min(3, 1 + (int) (t * 3f));
                EmiForgeWidgets.drawGlowDisc(g, mid, cy + 6, 22, 0x38B8F0, 0.4f + fillLvl * 0.2f);
                EmiForgeWidgets.drawMiniItem(g, barrel, mid, cy + 8, 1.58f);
                float pour = (t * 3f) % 1f;
                EmiForgeWidgets.drawRotatedMiniItem(g, new ItemStack(Items.WATER_BUCKET), mid + 24, cy - 12 + pour * 6f, 1.05f, -35f * pour);
                EmiForgeWidgets.drawPillTag(g, font, mid - 58, cy + 2,
                    Component.translatable("emi.mod_template.dia.water_lvl", fillLvl), 0xFF4EC8EC, 0xFFB8F6FF);
                EmiForgeWidgets.drawPillTag(g, font, mid, cy + 22,
                    Component.translatable("emi.mod_template.dia.fill_barrel"), 0xFF4EC8EC, 0xFFD8F8FF);
            } else if (f == 1) {
                float plunge = Mth.sin(Mth.clamp(t * 2.2f, 0f, 1f) * Mth.PI);
                boolean steam = t > 0.35f;
                EmiForgeWidgets.drawGlowDisc(g, mid - 26, cy + 4, 22, steam ? 0x90ECFF : 0xFF8828, 0.85f);
                EmiForgeWidgets.drawMiniItem(g, barrel, mid - 26, cy + 9, 1.55f);
                EmiForgeWidgets.drawRotatedMiniItem(g, new ItemStack(ModItems.FORGE_TONGS), mid - 26, cy - 14 + plunge * 14f, 1.08f, 18f);
                if (steam) {
                    EmiForgeWidgets.drawSparkBurst(g, mid - 26, cy - 2, (t - 0.35f) / 0.65f, 0xFFE8FAFF, true);
                }
                EmiForgeWidgets.drawPillTag(g, font, mid + 62, cy - 10,
                    Component.translatable("emi.mod_template.dia.quench_one_dip"), 0xFF4EC8EC, 0xFFB8F6FF);
                EmiForgeWidgets.drawPillTag(g, font, mid + 62, cy + 6,
                    Component.translatable("emi.mod_template.dia.quench_hot"), 0xFF62C86A, 0xFFA8FFA8);
                EmiForgeWidgets.drawTinyCentered(g, font, Component.translatable("emi.mod_template.dia.quench_cold_warn"),
                    mid + 62, cy + 21, 0xFFFF8878, 0.78f, true);
            } else {
                EmiForgeWidgets.drawMiniItem(g, barrel, mid - 86, cy + 6, 1.38f);
                EmiForgeWidgets.drawArrowAnim(g, mid - 60, cy + 4, mid - 18, t * 1.4f, 0xFF70DCFF);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.GRINDSTONE), mid + 12, cy + 3, 1.32f);
                EmiForgeWidgets.drawTinyCentered(g, font, Component.translatable("emi.mod_template.dia.for_blades"),
                    mid + 12, cy + 20, 0xFFFFD878, 0.80f, true);
                g.drawCenteredString(font, "/", mid + 48, cy, 0xFFA89888);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(ModItems.FORGE_OIL), mid + 84, cy + 3, 1.32f);
                EmiForgeWidgets.drawTinyCentered(g, font, Component.translatable("emi.mod_template.dia.for_armor"),
                    mid + 84, cy + 20, 0xFF7AE8FF, 0.80f, true);
            }
        }

        // ------------------------------------------------------------------ 5. SHARPEN (3 frames)
        private static void drawSharpenScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int mid = x + w / 2;
            if (f == 0) {
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.IRON_SWORD), mid - 46, cy + 2, 1.38f);
                EmiForgeWidgets.drawArrowAnim(g, mid - 22, cy + 4, mid + 18, t * 1.4f, 0xFFFFD058);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.GRINDSTONE), mid + 46, cy + 6, 1.48f);
                EmiForgeWidgets.drawClickRipple(g, mid + 46, cy + 4, (t * 2f) % 1f, 0xFFFFD058);
                EmiForgeWidgets.drawPillTag(g, font, mid, cy + 22,
                    Component.translatable("emi.mod_template.dia.world_no_gui"), 0xFFFFD058, 0xFFFFF0A8);
            } else if (f == 1) {
                // Sword tilted against grindstone + sparks on top; pressure bar with green/gold/red labels below!
                float tilt = -22f + Mth.sin(t * 6f * Mth.PI) * 5f;
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.GRINDSTONE), mid - 12, cy - 10, 1.2f);
                EmiForgeWidgets.drawRotatedMiniItem(g, new ItemStack(Items.IRON_SWORD), mid + 10, cy - 14, 1.15f, tilt);
                EmiForgeWidgets.drawSparkBurst(g, mid - 2, cy - 14, (t * 3f) % 1f, 0xFFFFE060, false);

                int bx = mid - 92, by = cy + 6, bw = 184;
                g.fill(bx, by, bx + bw, by + 10, 0xFF28201A);
                float drift = 0.50f + Mth.sin(t * 2f * Mth.PI) * 0.12f;
                int z0 = bx + Math.round(bw * (drift - 0.14f));
                int z1 = bx + Math.round(bw * (drift + 0.14f));
                int c0 = bx + Math.round(bw * (drift - 0.06f));
                int c1 = bx + Math.round(bw * (drift + 0.06f));
                g.fill(z0, by, z1, by + 10, 0xFF3E984E);
                g.fill(c0, by, c1, by + 10, 0xFFFFD248);
                g.fill(bx + bw - 34, by, bx + bw, by + 10, 0xFFB02018);
                int nx = bx + Math.round(bw * (drift + Mth.sin(t * 6f * Mth.PI) * 0.05f));
                g.fill(nx - 1, by - 3, nx + 2, by + 13, 0xFFFFFFFF);
                EmiForgeWidgets.drawTinyCentered(g, font, Component.translatable("emi.mod_template.dia.sharpen_hold"),
                    bx + 46, by + 14, 0xFF90F090, 0.80f, true);
                EmiForgeWidgets.drawTinyCentered(g, font, Component.translatable("emi.mod_template.dia.sharpen_red"),
                    bx + bw - 32, by + 14, 0xFFFF7868, 0.78f, true);
            } else {
                for (int i = 0; i < 4; i++) {
                    int px = mid - 84 + i * 34;
                    boolean done = i <= (int) (t * 4f);
                    g.fill(px, cy - 2, px + 30, cy + 9, done ? 0xFFFFD048 : 0xFF342A22);
                    g.fill(px, cy - 2, px + 30, cy - 1, done ? 0xFFFFF6B0 : 0xFF56483C);
                }
                EmiForgeWidgets.drawArrowAnim(g, mid + 54, cy + 3, mid + 76, t * 1.5f, 0xFF56D4F0);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(ModItems.FORGE_OIL), mid + 94, cy + 3, 1.32f);
                EmiForgeWidgets.drawPillTag(g, font, mid, cy + 20,
                    Component.translatable("emi.mod_template.dia.sharpen_done"), 0xFF62C86A, 0xFFA8FFA8);
            }
        }

        // ------------------------------------------------------------------ 6. OIL (3 frames)
        private static void drawOilScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int mid = x + w / 2;
            if (f == 0) {
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(ModItems.FORGE_OIL), mid - 46, cy + 2, 1.38f);
                EmiForgeWidgets.drawArrowAnim(g, mid - 22, cy + 4, mid + 18, t * 1.4f, 0xFF56D4F0);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(ModBlocks.FORGE_ANVIL), mid + 46, cy + 6, 1.48f);
                EmiForgeWidgets.drawClickRipple(g, mid + 46, cy + 4, (t * 2f) % 1f, 0xFF56D4F0);
                EmiForgeWidgets.drawPillTag(g, font, mid, cy + 22,
                    Component.translatable("emi.mod_template.dia.oil_start"), 0xFF4EC8EC, 0xFFB8F6FF);
            } else if (f == 1) {
                int segW = 28, gap = 4, n = 5;
                int totalW = n * segW + (n - 1) * gap;
                int bx = mid - totalW / 2;
                float cur = t < 0.5f ? t * 2f : 2f - t * 2f;
                int done = Math.min(n, (int) (t * (n + 1)));
                for (int i = 0; i < n; i++) {
                    g.fill(bx + i * (segW + gap), cy - 8, bx + i * (segW + gap) + segW, cy + 3,
                        i < done ? 0xFFD4A238 : 0xFF484442);
                }
                int cx = bx + Math.round(totalW * cur);
                g.fill(cx - 1, cy - 12, cx + 2, cy + 7, 0xFFFFF4B8);
                EmiForgeWidgets.drawTinyCentered(g, font, Component.translatable("emi.mod_template.dia.oil_rule"),
                    mid, cy - 23, 0xFFFFE698, 0.80f, true);
                // Rag oil meter below + blinking RMB redip prompt!
                float rag = 1f - ((t * 1.6f) % 1f);
                g.fill(bx, cy + 12, bx + totalW, cy + 17, 0xFF282018);
                g.fill(bx, cy + 12, bx + Math.round(totalW * rag), cy + 17, rag < 0.3f ? 0xFFE45440 : 0xFFE0A838);
                EmiForgeWidgets.drawPillTag(g, font, mid, cy + 20,
                    Component.translatable("emi.mod_template.dia.oil_redip"), rag < 0.35f ? 0xFFE45440 : 0xFF4EC8EC,
                    rag < 0.35f ? 0xFFFFC0B0 : 0xFFD0F4FF);
            } else {
                EmiForgeWidgets.drawGlowDisc(g, mid, cy - 2, 26, 0xFFFFD248, 0.72f + 0.28f * Mth.sin(t * 10f));
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.NETHERITE_SWORD), mid, cy - 2, 1.62f);
                g.drawCenteredString(font, "★★★★", mid, cy - 24, 0xFFFFD84C);
                EmiForgeWidgets.drawPillTag(g, font, mid, cy + 20,
                    Component.translatable("emi.mod_template.dia.stars_bonus"), 0xFFE8B442, 0xFFFFF0A8);
            }
        }

        // ------------------------------------------------------------------ 7. INLAY (3 frames)
        private static void drawInlayScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int mid = x + w / 2;
            if (f == 0) {
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.AMETHYST_SHARD), mid - 58, cy + 2, 1.32f);
                g.drawCenteredString(font, "+", mid - 34, cy - 2, 0xFFD8CCB8);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.DIAMOND_SWORD), mid - 12, cy + 2, 1.28f);
                EmiForgeWidgets.drawArrowAnim(g, mid + 10, cy + 4, mid + 38, t * 1.4f, 0xFFC272F4);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(ModBlocks.FORGE_ANVIL), mid + 62, cy + 6, 1.42f);
                EmiForgeWidgets.drawPillTag(g, font, mid, cy + 22,
                    Component.translatable("emi.mod_template.dia.inlay_socket"), 0xFFC272F4, 0xFFF0C8FF);
            } else if (f == 1) {
                int bx = mid - 80, by = cy - 2, bw = 160;
                g.fill(bx, by, bx + bw, by + 10, 0xFF28201A);
                g.fill(mid - 22, by, mid + 22, by + 10, 0xFF3E984E);
                g.fill(mid - 8, by, mid + 8, by + 10, 0xFFC874FF);
                int cx = bx + Math.round(bw * ((t * 1.45f) % 1f));
                g.fill(cx - 1, by - 4, cx + 2, by + 14, 0xFFFFFFFF);
                EmiForgeWidgets.drawPillTag(g, font, mid, cy + 19,
                    Component.translatable("emi.mod_template.dia.inlay_hit"), 0xFFC272F4, 0xFFF0C8FF);
            } else {
                EmiForgeWidgets.drawGlowDisc(g, mid, cy - 2, 24, 0xC874FF, 0.85f);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.DIAMOND_SWORD), mid, cy - 2, 1.55f);
                g.drawCenteredString(font, "✦✦✦", mid, cy - 24, 0xFFE2A8FF);
                EmiForgeWidgets.drawPillTag(g, font, mid, cy + 20,
                    Component.translatable("emi.mod_template.dia.inlay_done"), 0xFF62C86A, 0xFFA8FFA8);
            }
        }

        // ------------------------------------------------------------------ 8. UTILITY & TIERS (4 frames)
        private static void drawUtilityScene(GuiGraphics g, Font font, int x, int y, int w, int h, int cy, int f, float t) {
            int mid = x + w / 2;
            if (f == 0) {
                ItemStack[] kits = {
                    new ItemStack(ModItems.FIELD_REPAIR_KIT_1),
                    new ItemStack(ModItems.FIELD_REPAIR_KIT_2),
                    new ItemStack(ModItems.FIELD_REPAIR_KIT_3)
                };
                String[] pcts = {"≤ 30%", "≤ 50%", "≤ 70%"};
                for (int i = 0; i < 3; i++) {
                    int kx = mid - 72 + i * 72;
                    EmiForgeWidgets.drawMiniItem(g, kits[i], kx, cy - 4, 1.38f);
                    EmiForgeWidgets.drawPillTag(g, font, kx, cy + 14, Component.literal(pcts[i]), 0xFF62C86A, 0xFFA8FFA8);
                }
            } else if (f == 1) {
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.IRON_SWORD), mid - 64, cy + 2, 1.35f);
                EmiForgeWidgets.drawArrowAnim(g, mid - 38, cy + 4, mid - 12, t * 1.4f, 0xFFFFAE46);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.GRINDSTONE), mid + 8, cy + 4, 1.38f);
                EmiForgeWidgets.drawArrowAnim(g, mid + 30, cy + 4, mid + 54, t * 1.4f, 0xFF7CE87A);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.IRON_INGOT, 2), mid + 74, cy + 2, 1.35f);
                EmiForgeWidgets.drawPillTag(g, font, mid, cy + 22,
                    Component.translatable("emi.mod_template.dia.resmelt_hint"), 0xFFE8B442, 0xFFFFEAAC);
            } else if (f == 2) {
                for (int i = 0; i < 6; i++) {
                    int ix = mid - 34 + (i % 3) * 16;
                    int iy = cy + 8 - (i / 3) * 8;
                    EmiForgeWidgets.drawMiniItem(g, new ItemStack(Items.IRON_INGOT), ix, iy, 1.05f);
                }
                EmiForgeWidgets.drawPillTag(g, font, mid + 54, cy + 2, Component.literal("≤ 24 шт."), 0xFF4EC8EC, 0xFFB8F6FF);
            } else {
                // Visual 5-tier RPG metal progression ladder!
                RpgOreTier[] tiers = RpgOreTier.values();
                String[] lvls = {"0–19", "20–39", "40–59", "60–79", "80+"};
                int gap = 54;
                int sx = mid - (tiers.length - 1) * gap / 2;
                int hi = Math.min(tiers.length - 1, (int) (t * tiers.length));
                for (int i = 0; i < tiers.length; i++) {
                    int ix = sx + i * gap;
                    boolean cur = i == hi;
                    EmiForgeWidgets.drawGlowDisc(g, ix, cy - 6, cur ? 15 : 8, tiers[i].sparkEdgeColor(), cur ? 0.9f : 0.35f);
                    EmiForgeWidgets.drawMiniItem(g, new ItemStack(ModItems.ingotFor(tiers[i])), ix, cy - 6, cur ? 1.18f : 0.88f);
                    EmiForgeWidgets.drawTinyCentered(g, font, Component.literal(lvls[i]), ix, cy + 8,
                        cur ? 0xFFFFE680 : 0xFFB8A890, 0.80f, cur);
                    if (i < tiers.length - 1) {
                        g.drawCenteredString(font, "›", ix + gap / 2, cy - 10, 0xFF8A7A68);
                    }
                }
                EmiForgeWidgets.drawPillTag(g, font, mid, cy + 21,
                    Component.translatable("emi.mod_template.dia.tiers_rule"), 0xFFE8B442, 0xFFFFEAAC);
            }
        }
    }
}
