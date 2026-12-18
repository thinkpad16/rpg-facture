package com.example.mod_template.client.smith;

import com.example.mod_template.forge.ForgeFlame;
import com.example.mod_template.forge.ForgeMetalLogic;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * Shared medieval forged-iron and brass UI primitives used across {@link ForgeInspectHud}, {@link ForgeSession}, and
 * {@link SeatSession} so every blacksmithing panel looks cohesive, crisp, and legible at a glance.
 */
public final class ForgeUi {

    public static final int BG_TOP = 0xDC261A12;
    public static final int BG_BOT = 0xE2150E0A;
    public static final int FRAME_DARK = 0xFF0E0906;
    public static final int BRASS_HI = 0xFFD9AE56;
    public static final int BRASS_MID = 0xFF9C7432;
    public static final int BRASS_LO = 0xFF5C421C;
    public static final int DIVIDER = 0x60A67E38;

    public static final int COL_GOLD = 0xFFFFD04E;
    public static final int COL_CREAM = 0xFFF0E4CC;
    public static final int COL_MUTED = 0xFFB8AA92;
    public static final int COL_GREEN = 0xFF7CE07A;
    public static final int COL_CYAN = 0xFF7ADCF5;
    public static final int COL_WARN = 0xFFFFAE46;
    public static final int COL_RED = 0xFFFF5A44;
    public static final int COL_EPIC = 0xFFD688FF;

    /**
     * Tier- and flame-themed medieval plaque palettes so higher-tier gear and elemental hearth flames feel regal and
     * visually unmistakable at a glance (ornate filigree doubles &amp; crests unlock on {@code ornament >= 2}).
     */
    public enum PlaqueTheme {
        IRON_BRASS(0xDC261A12, 0xE4150E0A, 0xFF0E0906, 0xFFD9AE56, 0xFF9C7432, 0xFF5C421C, 0x60A67E38, 0xFFFFEAB0, 0),
        SOUL_STEEL(0xDC11222C, 0xE609141C, 0xFF060B10, 0xFF5EE0FF, 0xFF2C92B8, 0xFF154E68, 0x6640C4E8, 0xFFC4F8FF, 1),
        AMETHYST_GILDED(0xDC221330, 0xE6130A1E, 0xFF0A0510, 0xFFE6B85C, 0xFFAE5CE6, 0xFF5B2588, 0x68C074F4, 0xFFF4D4FF, 2),
        BLAZE_EMBER(0xDC2C120C, 0xE61A0906, 0xFF0F0403, 0xFFFF7A38, 0xFFC83418, 0xFF6E160A, 0x68FF6030, 0xFFFFE090, 2),
        CRIMSON_DRAGON(0xDC260B18, 0xEA12050E, 0xFF090208, 0xFFFFD866, 0xFFC82850, 0xFF681038, 0x70E84C78, 0xFF94FFF2, 3);

        public final int bgTop;
        public final int bgBot;
        public final int frameDark;
        public final int rimHi;
        public final int rimMid;
        public final int rimLo;
        public final int divider;
        public final int jewel;
        /** 0 = standard rivets, 1 = double inner trim, 2 = diamond filigree corners, 3 = full royal crown crest. */
        public final int ornament;

        PlaqueTheme(int bgTop, int bgBot, int frameDark, int rimHi, int rimMid, int rimLo,
                    int divider, int jewel, int ornament) {
            this.bgTop = bgTop;
            this.bgBot = bgBot;
            this.frameDark = frameDark;
            this.rimHi = rimHi;
            this.rimMid = rimMid;
            this.rimLo = rimLo;
            this.divider = divider;
            this.jewel = jewel;
            this.ornament = ornament;
        }

        public static PlaqueTheme forTier(int tier) {
            if (tier >= 5) {
                return CRIMSON_DRAGON;
            }
            if (tier == 4) {
                return AMETHYST_GILDED;
            }
            if (tier == 3) {
                return SOUL_STEEL;
            }
            return IRON_BRASS;
        }

        public static PlaqueTheme forFlame(ForgeFlame flame) {
            if (flame == null) {
                return IRON_BRASS;
            }
            return switch (flame) {
                case SOUL -> SOUL_STEEL;
                case AMETHYST -> AMETHYST_GILDED;
                case BLAZE -> BLAZE_EMBER;
                case DRAGON -> CRIMSON_DRAGON;
                default -> IRON_BRASS;
            };
        }
    }

    private ForgeUi() {
    }

    /** Draws a standard {@link PlaqueTheme#IRON_BRASS} plaque (delegates to the themed overload). */
    public static void drawPlaque(GuiGraphics g, int x, int y, int w, int h, int accentGlow) {
        drawPlaque(g, x, y, w, h, PlaqueTheme.IRON_BRASS, accentGlow);
    }

    /**
     * Draws a tier- or flame-themed ornate medieval plaque with soft drop shadow, vertical gradient, beveled metallic
     * trim, optional double inner filigree, stepped diamond rivets, and a royal top-center jewel crest on Tier 4–5.
     */
    public static void drawPlaque(GuiGraphics g, int x, int y, int w, int h, PlaqueTheme theme, int accentGlow) {
        PlaqueTheme t = theme != null ? theme : PlaqueTheme.IRON_BRASS;
        // Soft drop shadow
        g.fill(x + 2, y + 2, x + w + 3, y + h + 3, 0x6A000000);
        // Outer dark forged outline
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, t.frameDark);
        // Main rich vertical gradient
        g.fillGradient(x, y, x + w, y + h, t.bgTop, t.bgBot);
        // Subtle inner top sheen
        g.fill(x + 2, y + 1, x + w - 2, y + 2, 0x2AFFF2CC);
        // Double inner filigree border for Tier 3+ / infused flames
        if (t.ornament >= 1 && w > 12 && h > 10) {
            int inner = (t.rimMid & 0x00FFFFFF) | 0x55000000;
            g.fill(x + 2, y + 2, x + w - 2, y + 3, inner);
            g.fill(x + 2, y + h - 3, x + w - 2, y + h - 2, inner);
            g.fill(x + 2, y + 3, x + 3, y + h - 3, inner);
            g.fill(x + w - 3, y + 3, x + w - 2, y + h - 3, inner);
        }
        // Beveled metallic rim
        int topRim = accentGlow != 0 ? accentGlow : t.rimHi;
        int botRim = accentGlow != 0 ? accentGlow : t.rimMid;
        g.fill(x, y, x + w, y + 1, topRim);
        g.fill(x, y + h - 1, x + w, y + h, botRim);
        g.fill(x, y + 1, x + 1, y + h - 1, t.rimMid);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, t.rimLo);
        // Corner rivets / stepped diamond filigree brackets
        if (t.ornament >= 2) {
            drawFiligreeCorner(g, x, y, 1, 1, t);
            drawFiligreeCorner(g, x + w - 1, y, -1, 1, t);
            drawFiligreeCorner(g, x, y + h - 1, 1, -1, t);
            drawFiligreeCorner(g, x + w - 1, y + h - 1, -1, -1, t);
        } else {
            drawRivet(g, x + 1, y + 1, t);
            drawRivet(g, x + w - 3, y + 1, t);
            drawRivet(g, x + 1, y + h - 3, t);
            drawRivet(g, x + w - 3, y + h - 3, t);
        }
        // Top-center jewel crest on Epic / Legendary / Blaze / Dragon plaques
        if (t.ornament >= 2 && w >= 60) {
            int cx = x + w / 2;
            int wing = t.ornament >= 3 ? 16 : 10;
            g.fill(cx - wing, y - 1, cx + wing + 1, y, t.rimHi);
            g.fill(cx - wing + 4, y - 2, cx + wing - 3, y - 1, t.rimMid);
            g.fill(cx - 2, y - 2, cx + 3, y + 2, t.rimHi);
            g.fill(cx - 1, y - 1, cx + 2, y + 1, t.jewel);
            if (t.ornament >= 3) {
                g.fill(cx - 1, y - 3, cx + 2, y - 2, t.rimHi);
                g.fill(cx, y - 4, cx + 1, y - 3, t.jewel);
            }
        }
    }

    private static void drawRivet(GuiGraphics g, int x, int y, PlaqueTheme t) {
        g.fill(x, y, x + 2, y + 2, t.rimMid);
        g.fill(x, y, x + 1, y + 1, t.jewel);
    }

    private static void drawFiligreeCorner(GuiGraphics g, int cx, int cy, int dx, int dy, PlaqueTheme t) {
        for (int i = 0; i < 6; i++) {
            int px = cx + dx * i;
            int py = cy + dy * i;
            g.fill(px, cy, px + 1, cy + 1, t.rimHi);
            g.fill(cx, py, cx + 1, py + 1, t.rimHi);
        }
        g.fill(Math.min(cx, cx + dx * 2), Math.min(cy, cy + dy * 2),
            Math.max(cx, cx + dx * 2) + 1, Math.max(cy, cy + dy * 2) + 1, t.rimMid);
        g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, t.jewel);
        g.fill(cx - dx, cy - dy, cx - dx + 1, cy - dy + 1, t.rimHi);
    }

    /** Draws a recessed dark-iron item socket and renders {@code icon} cleanly centered inside it. */
    public static void drawItemSocket(GuiGraphics g, int x, int y, ItemStack icon) {
        drawItemSocket(g, x, y, icon, PlaqueTheme.IRON_BRASS);
    }

    public static void drawItemSocket(GuiGraphics g, int x, int y, ItemStack icon, PlaqueTheme theme) {
        PlaqueTheme t = theme != null ? theme : PlaqueTheme.IRON_BRASS;
        g.fill(x, y, x + 18, y + 18, 0xD4100A08);
        g.fill(x, y, x + 18, y + 1, t.rimLo);
        g.fill(x, y + 17, x + 18, y + 18, t.rimHi);
        g.fill(x, y + 1, x + 1, y + 17, t.rimLo);
        g.fill(x + 17, y + 1, x + 18, y + 17, t.rimMid);
        if (!icon.isEmpty()) {
            g.renderItem(icon, x + 1, y + 1);
        }
    }

    /** Draws a subtle horizontal rule inside a plaque. */
    public static void drawDivider(GuiGraphics g, int x, int y, int w) {
        drawDivider(g, x, y, w, PlaqueTheme.IRON_BRASS);
    }

    public static void drawDivider(GuiGraphics g, int x, int y, int w, PlaqueTheme theme) {
        PlaqueTheme t = theme != null ? theme : PlaqueTheme.IRON_BRASS;
        g.fill(x, y, x + w, y + 1, t.divider);
    }

    /** Draws a compact rounded-corner style status pill (used for tier badges, streaks, and stage chips). */
    public static void drawPill(GuiGraphics g, Font font, int x, int y, Component text, int bg, int border, int textCol) {
        int tw = font.width(text);
        int pw = tw + 8;
        int ph = 11;
        g.fill(x, y, x + pw, y + ph, bg);
        g.fill(x, y, x + pw, y + 1, border);
        g.fill(x, y + ph - 1, x + pw, y + ph, border);
        g.fill(x, y + 1, x + 1, y + ph - 1, border);
        g.fill(x + pw - 1, y + 1, x + pw, y + ph - 1, border);
        g.drawString(font, text, x + 4, y + 2, textCol, true);
    }

    public static int pillWidth(Font font, Component text) {
        return font.width(text) + 8;
    }

    /**
     * Draws a continuous KCD2-style thermal spectrum bar with a clearly bracketed {@code [minForge .. maxForge]}
     * working window, crimson overheat zone, and crisp animated temperature needle.
     */
    public static void drawHeatGauge(GuiGraphics g, int x, int y, int w, int h,
                                     float temp, float scaleMin, float scaleMax,
                                     float minForge, float maxForge, float overheat,
                                     boolean coolStyle, int ticks) {
        float span = Math.max(1f, scaleMax - scaleMin);
        float frac = Mth.clamp((temp - scaleMin) / span, 0f, 1f);

        // Recessed iron trough
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF100A07);
        g.fill(x, y, x + w, y + h, 0xFF231A15);

        if (coolStyle) {
            int fillW = Math.round(w * frac);
            if (fillW > 0) {
                int col = temp > 450f ? 0xFFFF8830 : temp > 140f ? 0xFF56B8EC : 0xFF68E088;
                g.fill(x, y, x + fillW, y + h, col);
                g.fill(x, y, x + fillW, y + 1, 0x44FFFFFF);
            }
            int nx = x + Mth.clamp(fillW, 1, Math.max(1, w - 1));
            g.fill(nx - 1, y - 1, nx + 1, y + h + 1, 0xFFFFFFFF);
            return;
        }

        int minX = x + Math.round(w * Mth.clamp((minForge - scaleMin) / span, 0f, 1f));
        int maxX = x + Math.round(w * Mth.clamp((maxForge - scaleMin) / span, 0f, 1f));
        int overX = x + Math.round(w * Mth.clamp((overheat - scaleMin) / span, 0f, 1f));

        // Background zone hints so the smith always sees where the forging window and overheat zone sit
        if (maxX > minX) {
            g.fill(minX, y, maxX, y + h, 0x3858C868);
        }
        if (overX < x + w) {
            g.fill(overX, y, x + w, y + h, 0x708A1812);
        }

        // Smooth multi-slice blackbody fill up to current temperature
        int fillW = Math.round(w * frac);
        if (fillW > 0) {
            int slices = Math.max(1, Math.min(24, fillW / 4));
            boolean over = temp > overheat;
            for (int i = 0; i < slices; i++) {
                int sx0 = x + i * fillW / slices;
                int sx1 = x + (i + 1) * fillW / slices;
                if (sx1 <= sx0) {
                    continue;
                }
                float sliceT = Mth.lerp((i + 0.5f) / slices, scaleMin, temp);
                int col;
                if (over && sliceT > overheat && ticks / 3 % 2 == 0) {
                    col = 0xFFFFDFC8;
                } else {
                    col = 0xFF000000 | ForgeMetalLogic.blackbodyRgb(0x6D7580, Math.max(sliceT, 280f));
                }
                g.fill(sx0, y, sx1, y + h, col);
            }
            // Crisp top specular highlight along molten fill
            g.fill(x, y, x + fillW, y + 1, 0x38FFFFFF);
        }

        // Forging window bracket [minForge .. maxForge] in bright emerald-gold along top & bottom edges
        if (maxX > minX && minForge > scaleMin + 1f && maxForge < scaleMax - 1f) {
            boolean inWindow = temp >= minForge && temp <= maxForge;
            int bracketCol = inWindow ? 0xFF88FF88 : 0xB8E8C868;
            g.fill(minX, y - 1, maxX, y, bracketCol);
            g.fill(minX, y + h, maxX, y + h + 1, bracketCol);
            g.fill(minX, y - 1, minX + 1, y + h + 1, bracketCol);
            g.fill(maxX, y - 1, maxX + 1, y + h + 1, bracketCol);
        } else if (maxX > x && maxX < x + w) {
            g.fill(maxX, y - 1, maxX + 1, y + h + 1, 0xD0FFE080);
        }

        // Overheat threshold tick
        if (overX > x && overX < x + w) {
            g.fill(overX, y - 1, overX + 1, y + h + 1, 0xE8FF4028);
        }

        // Current temperature pointer needle
        int nx = x + Mth.clamp(fillW, 1, Math.max(1, w - 1));
        int needleCol = temp > overheat ? (ticks / 3 % 2 == 0 ? 0xFFFFFFFF : 0xFFFF5030)
            : temp >= minForge ? 0xFFFFF4C0 : 0xFFD0C6B8;
        g.fill(nx - 1, y - 2, nx + 1, y + h + 2, 0xCC120A06);
        g.fill(nx, y - 2, nx + 1, y + h + 2, needleCol);
    }

    /**
     * Draws a compact 6-stage blacksmith journey breadcrumb strip ({@code activeStep} in {@code 0..5}:
     * 0=Weld, 1=Hearth, 2=Forge, 3=Quench, 4=Grind, 5=Oil) with auto-fitted labels so full stage names stay legible.
     */
    public static void drawStageStrip(GuiGraphics g, Font font, int x, int y, int w, int activeStep, int ticks) {
        String[] keys = {
            "hud.mod_template.stage_short.0",
            "hud.mod_template.stage_short.1",
            "hud.mod_template.stage_short.2",
            "hud.mod_template.stage_short.3",
            "hud.mod_template.stage_short.4",
            "hud.mod_template.stage_short.5"
        };
        int n = keys.length;
        int gap = 4;
        int segW = Math.max(22, (w - gap * (n - 1)) / n);
        int usedW = segW * n + gap * (n - 1);
        int cx = x + Math.max(0, (w - usedW) / 2);
        int h = 12;
        for (int i = 0; i < n; i++) {
            int sx = cx + i * (segW + gap);
            boolean done = i < activeStep;
            boolean active = i == activeStep;
            int bg = done ? 0x9022482A : active ? (ticks / 8 % 2 == 0 ? 0xD4624218 : 0xCC4E3414) : 0x801A130F;
            int rim = done ? 0xFF62CC6A : active ? COL_GOLD : 0xFF4A3A2A;
            int txtCol = done ? COL_GREEN : active ? 0xFFFFF4C0 : 0xFF948676;
            g.fill(sx, y, sx + segW, y + h, bg);
            g.fill(sx, y, sx + segW, y + 1, rim);
            g.fill(sx, y + h - 1, sx + segW, y + h, rim);
            g.fill(sx, y + 1, sx + 1, y + h - 1, rim);
            g.fill(sx + segW - 1, y + 1, sx + segW, y + h - 1, rim);
            if (done || active) {
                g.fill(sx + 1, y + 1, sx + segW - 1, y + 2, active ? 0x38FFF0B8 : 0x24A8FFB0);
            }
            if (i + 1 < n) {
                int dotCol = i < activeStep ? 0xFF62CC6A : 0xFF5A4838;
                g.fill(sx + segW + 1, y + h / 2 - 1, sx + segW + 3, y + h / 2 + 1, dotCol);
            }
            Component lbl = Component.translatable(keys[i]);
            int lw = Math.max(1, font.width(lbl));
            float avail = Math.max(10f, segW - 4f);
            float scale = Math.min(1.0f, avail / lw);
            if (scale >= 0.98f) {
                g.drawString(font, lbl, sx + (segW - lw) / 2, y + 2, txtCol, active);
            } else if (scale >= 0.62f) {
                float drawW = lw * scale;
                float drawH = 8f * scale;
                g.pose().pushPose();
                g.pose().translate(sx + (segW - drawW) * 0.5f, y + (h - drawH) * 0.5f + 0.25f, 0f);
                g.pose().scale(scale, scale, 1f);
                g.drawString(font, lbl, 0, 0, txtCol, active);
                g.pose().popPose();
            } else {
                String num = String.valueOf(i + 1);
                g.drawString(font, num, sx + (segW - font.width(num)) / 2, y + 2, txtCol, active);
            }
        }
    }

    /** Draws a row of crisp beveled pips (used for welding blows, water levels, or rivet counts). */
    public static void drawPips(GuiGraphics g, int x, int y, int count, int filled, int filledCol, int activeCol, int emptyCol, int pipW, int pipH, int gap) {
        for (int i = 0; i < count; i++) {
            int px = x + i * (pipW + gap);
            int col = i < filled ? filledCol : i == filled ? activeCol : emptyCol;
            g.fill(px - 1, y - 1, px + pipW + 1, y + pipH + 1, 0xCC120B08);
            g.fill(px, y, px + pipW, y + pipH, col);
            if (i < filled) {
                g.fill(px, y, px + pipW, y + 1, 0x48FFFFFF);
            }
        }
    }

    /**
     * Compact visual roadmap for multi-stage forging ({@code totalCycles >= 2}), showing every Forge → Mid-Quench →
     * Reheat → Forge → Final-Quench hop in one clean scannable row with active pulse &amp; emerald completed nodes.
     */
    public static void drawCycleRoadmap(GuiGraphics g, Font font, int x, int y, int w, int totalCycles, int currentCycle,
                                        boolean needsMidQuench, boolean needsReheat, boolean isForged, int ticks) {
        int cyc = Math.max(2, totalCycles);
        // Nodes: for each cycle i: Forge(i), then if i < cyc-1: Quench(i); at very end: Final Quench!
        // Total nodes = 2 * cyc (e.g., 2 cycles -> ⚒1 › 💧 › ⚒2 › 💧★ ; 3 cycles -> ⚒1 › 💧 › ⚒2 › 💧 › ⚒3 › 💧★)
        int nodeCount = cyc * 2;
        int activeNode;
        if (isForged) {
            activeNode = nodeCount - 1;
        } else if (needsMidQuench) {
            activeNode = Math.max(0, (currentCycle - 1) * 2 + 1);
        } else {
            activeNode = Math.min(nodeCount - 2, currentCycle * 2);
        }
        int gap = 5;
        int cellW = Math.max(18, Math.min(34, (w - gap * (nodeCount - 1)) / nodeCount));
        int totalW = cellW * nodeCount + gap * (nodeCount - 1);
        int sx0 = x + Math.max(0, (w - totalW) / 2);
        int h = 11;
        for (int i = 0; i < nodeCount; i++) {
            int nx = sx0 + i * (cellW + gap);
            boolean isQuenchNode = (i % 2 == 1);
            boolean isFinalNode = (i == nodeCount - 1);
            boolean done = i < activeNode;
            boolean active = i == activeNode;
            boolean pulse = ticks / 7 % 2 == 0;
            int bg = done ? 0x9022482A
                : active ? (isQuenchNode ? (pulse ? 0xD41B5E78 : 0xCC14485E) : (needsReheat ? 0xD46A3412 : (pulse ? 0xD4684818 : 0xCC503614)))
                : 0x7A18120E;
            int rim = done ? 0xFF62CC6A
                : active ? (isQuenchNode ? COL_CYAN : (needsReheat ? 0xFFFF9838 : COL_GOLD))
                : 0xFF46382A;
            int txtCol = done ? COL_GREEN : active ? 0xFFFFF8D0 : 0xFF8C7E6E;

            g.fill(nx, y, nx + cellW, y + h, bg);
            g.fill(nx, y, nx + cellW, y + 1, rim);
            g.fill(nx, y + h - 1, nx + cellW, y + h, rim);
            g.fill(nx, y + 1, nx + 1, y + h - 1, rim);
            g.fill(nx + cellW - 1, y + 1, nx + cellW, y + h - 1, rim);

            if (i + 1 < nodeCount) {
                g.drawString(font, "›", nx + cellW + 1, y + 1, i < activeNode ? 0xFF62CC6A : 0xFF6C5A46, false);
            }
            String lbl = done ? "✓" : isFinalNode ? "💧★" : isQuenchNode ? "💧" : (active && needsReheat ? "🔥" + (i / 2 + 1) : "⚒" + (i / 2 + 1));
            int lw = font.width(lbl);
            g.drawString(font, lbl, nx + (cellW - lw) / 2, y + 2, txtCol, active);
        }
    }
}
