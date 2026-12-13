package com.example.mod_template.client.profession;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;

/** Procedural pixel art, colours and text helpers for the profession chart. */
final class ChartArt {

    // ------------------------------------------------------------------ palette
    static final int INK = 0xFF3A2614;
    static final int INK_SOFT = 0xFF7A5634;
    static final int INK_FADED = 0xFF9C8466;
    static final int INK_RED = 0xFF9A2E22;
    static final int INK_GREEN = 0xFF2F7A2A;
    static final int INK_BLUE = 0xFF2C5E9A;
    static final int INK_AMBER = 0xFF9A5A10;
    static final int PARCHMENT = 0xFFE6D3A3;
    static final int PARCHMENT_DARK = 0xFFC7AA72;
    static final int GOLD = 0xFFE8B84A;
    static final int GOLD_DARK = 0xFF8E6420;
    static final int TEXT_LIGHT = 0xFFEADBB4;
    static final int TEXT_DIM = 0xFF9C8C70;
    static final int GREEN = 0xFF7BE07B;
    static final int BLUE = 0xFF6FB6FF;
    static final int CYAN = 0xFF7FD8FF;
    static final int STONE_FRAME = 0xFF4A4C52;
    static final int STONE_FRAME_DARK = 0xFF2B2C31;
    static final int STONE_FRAME_LIGHT = 0xFF71747D;
    static final int WALL = 0xFF6E655B;
    static final int MORTAR = 0xFF463F39;
    static final int WOOD = 0xFF7A5230;
    static final int WOOD_LIGHT = 0xFFA06E40;
    static final int WOOD_DARK = 0xFF452C18;
    static final int OUTLINE = 0xFF140E0A;

    // ------------------------------------------------------------------ pixel art
    /** Left talent pool: silver crescent moon. */
    static final int LEFT_POOL = 0xFFA8CCF4;
    /** Right talent pool: golden sun. */
    static final int RIGHT_POOL = 0xFFF4B23C;
    static final int INK_MOON = 0xFF2E5486;
    static final int INK_SUN = 0xFF9A5208;

    static final String[] MOON = {
        "..###..",
        ".##....",
        "##.....",
        "##.....",
        "##.....",
        ".##....",
        "..###..",
    };

    static final String[] SUN = {
        "#..#..#",
        ".#####.",
        ".#####.",
        "#######",
        ".#####.",
        ".#####.",
        "#..#..#",
    };

    static final String[] STAR = {
        "...#...",
        "..###..",
        "#######",
        ".#####.",
        "..###..",
        ".##.##.",
        "##...##",
    };
    /** Larger padlock for chained (closed fork) perks; the keyhole stays transparent. */
    static final String[] PADLOCK = {
        "..###..",
        ".#...#.",
        ".#...#.",
        "#######",
        "###.###",
        "###.###",
        "#######",
    };

    static final String[] LOCK = {
        ".###.",
        "#...#",
        "#...#",
        "#####",
        "##.##",
        "##.##",
        "#####",
    };
    static final String[] MAGNIFIER = {
        ".###.....",
        "#...#....",
        "#...#....",
        "#...#....",
        ".###.....",
        "....##...",
        ".....##..",
        "......##.",
        ".......#.",
    };
    static final String[] SCROLL_ICON = {
        "#########",
        "#.......#",
        "#.#####.#",
        "#.......#",
        "#.####..#",
        "#.......#",
        "#.#####.#",
        "#.......#",
        "#########",
    };
    static final String[] SIGN_ICON = {
        "#########",
        "#.......#",
        "#.##.##.#",
        "#.......#",
        "#########",
        "....#....",
        "....#....",
        "...###...",
        ".........",
    };

    static final String[] COMPARE_ICON = {
        "....#....",
        ".#######.",
        ".#..#..#.",
        "#.#.#.#.#",
        "###.#.###",
        "....#....",
        "....#....",
        "..#####..",
        ".........",
    };
    /** A key: what each level opens. */
    static final String[] UNLOCK_ICON = {
        ".###.....",
        "#...#....",
        "#...#....",
        ".###.....",
        "..#......",
        "..###....",
        "..#......",
        "..##.....",
        ".........",
    };
    static final String[] HELP_ICON = {
        "..####...",
        ".##..##..",
        ".....##..",
        "....##...",
        "...##....",
        "...##....",
        ".........",
        "...##....",
        ".........",
    };

    private static final Pattern SERIES = Pattern.compile(
        "[+\\-−]?\\d+(?:[.,]\\d+)?(?:×\\d+)?%?(?:\\s?/\\s?[+\\-−]?\\d+(?:[.,]\\d+)?(?:×\\d+)?%?)+");
    private static final String[] ROMAN = {"0", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    private ChartArt() {
    }

    // ------------------------------------------------------------------ text

    static String roman(int n) {
        return n >= 0 && n < ROMAN.length ? ROMAN[n] : Integer.toString(n);
    }

    /**
     * Turns "радіус 8/12/16 блоків" into styled text where the value of the current rank is
     * highlighted, the next rank's value is green and the rest is faded — so players see at a
     * glance what they have and what the next rank gives.
     */
    static MutableComponent rankedDescription(String text, int rank) {
        MutableComponent out = Component.empty();
        Matcher m = SERIES.matcher(text);
        int last = 0;
        while (m.find()) {
            if (m.start() > last) {
                out.append(Component.literal(text.substring(last, m.start())));
            }
            String[] parts = m.group().split("/", -1);
            int current = Math.min(rank, parts.length) - 1;
            int next = rank < parts.length ? rank : -1;
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) {
                    out.append(Component.literal("/").withStyle(Style.EMPTY.withColor(INK_FADED & 0xFFFFFF)));
                }
                Style style;
                if (i == current) {
                    style = Style.EMPTY.withColor(INK_AMBER & 0xFFFFFF).withBold(true).withUnderlined(true);
                } else if (i == next) {
                    style = Style.EMPTY.withColor(INK_GREEN & 0xFFFFFF).withBold(true);
                } else {
                    style = Style.EMPTY.withColor(INK_FADED & 0xFFFFFF);
                }
                out.append(Component.literal(parts[i]).withStyle(style));
            }
            last = m.end();
        }
        if (last < text.length()) {
            out.append(Component.literal(text.substring(last)));
        }
        return out;
    }

    /** First {@code chars} characters of a styled line, keeping its styles (typewriter effect). */
    static MutableComponent take(FormattedText line, int chars) {
        MutableComponent out = Component.empty();
        int[] left = {chars};
        line.<Object>visit((style, s) -> {
            if (left[0] > 0) {
                out.append(Component.literal(s.substring(0, Math.min(s.length(), left[0]))).withStyle(style));
                left[0] -= s.length();
            }
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    private record WrapKey(FormattedText text, int width) {
    }

    /** Wrapped lines of the texts drawn lately: splitting the same description every frame is wasted work. */
    private static final Map<WrapKey, List<FormattedText>> WRAP_CACHE = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<WrapKey, List<FormattedText>> eldest) {
            return size() > 96;
        }
    };

    static List<FormattedText> wrap(Font font, FormattedText text, int width) {
        if (!(text instanceof Component)) {
            return new ArrayList<>(font.getSplitter().splitLines(text, width, Style.EMPTY));
        }
        // components compare by content and style, so a cached split is exactly what splitting again would give
        List<FormattedText> lines = WRAP_CACHE.computeIfAbsent(new WrapKey(text, width),
            k -> List.copyOf(font.getSplitter().splitLines(k.text(), k.width(), Style.EMPTY)));
        return new ArrayList<>(lines);
    }

    // ------------------------------------------------------------------ shapes

    static void drawPixels(GuiGraphics g, String[] art, int x, int y, int color) {
        for (int row = 0; row < art.length; row++) {
            String line = art[row];
            int start = -1;
            for (int col = 0; col <= line.length(); col++) {
                boolean on = col < line.length() && line.charAt(col) == '#';
                if (on && start < 0) {
                    start = col;
                } else if (!on && start >= 0) {
                    g.fill(x + start, y + row, x + col, y + row + 1, color);
                    start = -1;
                }
            }
        }
    }

    /**
     * Pixel art from strings: '.' is transparent, '1'..'9' pick {@code colors[digit - 1]}.
     * Each art pixel becomes a {@code scale}×{@code scale} block.
     */
    static void art(GuiGraphics g, String[] rows, int x, int y, int scale, int... colors) {
        for (int r = 0; r < rows.length; r++) {
            String line = rows[r];
            int start = -1;
            char run = '.';
            for (int c = 0; c <= line.length(); c++) {
                char ch = c < line.length() ? line.charAt(c) : '.';
                if (ch != run) {
                    if (run != '.' && start >= 0) {
                        int idx = run - '1';
                        if (idx >= 0 && idx < colors.length) {
                            g.fill(x + start * scale, y + r * scale, x + c * scale, y + (r + 1) * scale, colors[idx]);
                        }
                    }
                    run = ch;
                    start = c;
                }
            }
        }
    }

    static int artWidth(String[] rows) {
        int w = 0;
        for (String r : rows) {
            w = Math.max(w, r.length());
        }
        return w;
    }

    /** Soft square glow used by every light source. */
    static void lightGlow(GuiGraphics g, int x, int y, int rgb, float flicker, int strength, int radius) {
        int alpha = strength + Math.round(flicker * 9f);
        for (int rad = radius; rad >= 8; rad -= 6) {
            g.fill(x - rad, y - rad, x + rad, y + rad, withAlpha(rgb, alpha));
        }
    }

    static void bricks(GuiGraphics g, int x0, int y0, int x1, int y1, int seed) {
        bricks(g, x0, y0, x1, y1, seed, WALL, MORTAR);
    }

    static void bricks(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, int wall, int mortar) {
        final int bw = 16;
        final int bh = 7;
        g.fill(x0, y0, x1, y1, mortar);
        int row = 0;
        for (int by = y0; by < y1; by += bh, row++) {
            int off = (row & 1) == 0 ? 0 : bw / 2;
            int i = 0;
            for (int bx = x0 - off; bx < x1; bx += bw, i++) {
                int bx0 = Math.max(bx, x0);
                int bx1 = Math.min(bx + bw - 1, x1);
                int by1 = Math.min(by + bh - 1, y1);
                if (bx1 <= bx0 || by1 <= by) {
                    continue;
                }
                int h = hash(seed, row, i);
                int color = shade(wall, (h & 15) - 7);
                if (h % 29 == 0) {
                    color = mix(color, 0xFF4F6B3A, 0.4f);
                } else if (h % 23 == 0) {
                    color = shade(color, -14);
                }
                g.fill(bx0, by, bx1, by1, color);
                g.fill(bx0, by, bx1, by + 1, shade(color, 10));
                if (h % 37 == 0 && bx1 - bx0 > 8) {
                    int cx = bx0 + 3 + (h >>> 8) % 6;
                    g.fill(cx, by + 1, cx + 1, by1 - 1, shade(color, -22));
                }
            }
        }
    }

    static void torch(GuiGraphics g, int x, int y, float t, int seed, boolean lit) {
        if (lit) {
            float f = (Mth.sin(t * 9.1f + seed) * 0.5f + Mth.sin(t * 23.3f + seed * 1.7f) * 0.3f + 0.8f) / 1.6f;
            int glow = 14 + Math.round(f * 9f);
            for (int rad = 26; rad >= 8; rad -= 6) {
                g.fill(x - rad, y - rad, x + rad, y + rad, argb(glow, 255, 170, 80));
            }
        }
        g.fill(x - 1, y + 2, x + 1, y + 10, 0xFF5B3E22);
        g.fill(x - 2, y + 1, x + 2, y + 3, 0xFF3D3D3D);
        g.fill(x - 2, y + 7, x + 2, y + 8, 0xFF3D3D3D);
        if (!lit) {
            g.fill(x - 1, y, x + 1, y + 1, 0xFF262420);
            return;
        }
        float f = (Mth.sin(t * 11.3f + seed * 0.7f) + 1f) / 2f;
        int fh = 3 + Math.round(f * 2f);
        g.fill(x - 2, y - fh, x + 2, y + 1, 0xFFFF8A2A);
        g.fill(x - 1, y - fh + 1, x + 1, y + 1, 0xFFFFD25A);
        int tipX = f > 0.5f ? x - 1 : x;
        g.fill(tipX, y - fh - 2, tipX + 1, y - fh, 0xFFFFB040);
    }

    static void cobweb(GuiGraphics g, int x, int y, int dir) {
        for (int i = 0; i < 7; i++) {
            int len = 7 - i;
            int xs = dir > 0 ? x : x - len;
            g.fill(xs, y + i, xs + (i % 2 == 0 ? len : 1), y + i + 1, 0x50D8D8D8);
        }
        for (int i = 0; i < 6; i++) {
            int px = dir > 0 ? x + i : x - i - 1;
            g.fill(px, y + i, px + 1, y + i + 1, 0x70E0E0E0);
        }
    }

    static void banner(GuiGraphics g, int x, int y, int w, int h, int color, float t, float phase) {
        int cloth = scaleColor(0xFF000000 | color, 0.75f);
        g.fill(x - 2, y, x + w + 2, y + 2, 0xFF5B3E22);
        float sway = Mth.sin(t * 1.6f + phase);
        for (int i = 0; i < h; i++) {
            int dx = Math.round(sway * i / (float) h);
            g.fill(x + dx, y + 2 + i, x + w + dx, y + 3 + i, i < 2 ? shade(cloth, 25) : cloth);
        }
        int bottom = y + 2 + h;
        int dx = Math.round(sway);
        for (int i = 0; i < 4; i++) {
            int notch = (i + 1) * (w / 2) / 5;
            g.fill(x + dx, bottom + i, x + w / 2 - notch + dx, bottom + i + 1, cloth);
            g.fill(x + w / 2 + notch + dx, bottom + i, x + w + dx, bottom + i + 1, cloth);
        }
        int mid = x + w / 2 + Math.round(sway / 2f);
        g.fill(mid - 1, y + 7, mid + 1, y + 12, GOLD);
    }

    /** Arched window with a night sky, twinkling stars and sometimes the moon. */
    static void window(GuiGraphics g, int cx, int top, int w, int h, float t, int seed, boolean lit) {
        int x0 = cx - w / 2;
        int x1 = x0 + w;
        int y1 = top + h;
        arch(g, x0 - 2, top - 2, x1 + 2, y1 + 1, 0xFF8A8176);
        arch(g, x0 - 1, top - 1, x1 + 1, y1, 0xFF5E574F);
        arch(g, x0, top, x1, y1, lit ? 0xFF0E1734 : 0xFF0A0D18);
        g.fillGradient(x0, top + 4, x1, y1, lit ? 0xFF14204A : 0xFF0A0D18, lit ? 0xFF2D4278 : 0xFF141A2E);
        for (int i = 0; i < 4; i++) {
            int h2 = hash(seed, i, 99);
            int sx = x0 + 1 + h2 % Math.max(1, w - 2);
            int sy = top + 3 + (h2 >>> 6) % Math.max(1, h - 6);
            int a = 120 + Math.round(120f * (Mth.sin(t * (1.5f + i * 0.7f) + i) + 1f) / 2f);
            g.fill(sx, sy, sx + 1, sy + 1, withAlpha(0xFFF4D0, a));
        }
        if (seed % 3 == 0) {
            int mx = x1 - 6;
            int my = top + 4;
            g.fill(mx, my, mx + 3, my + 3, 0xFFF2EBCB);
            g.fill(mx + 2, my, mx + 3, my + 2, 0xFF2A3A6A);
        }
        g.fill(cx, top, cx + 1, y1, 0xFF2A2724);
        g.fill(x0, top + h / 2, x1, top + h / 2 + 1, 0xFF2A2724);
        g.fill(x0 - 3, y1 + 1, x1 + 3, y1 + 3, 0xFF9A9186);
        g.fill(x0 - 3, y1 + 1, x1 + 3, y1 + 2, 0xFFB4AA9C);
    }

    private static void arch(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        int[] inset = {4, 2, 1, 1};
        for (int i = 0; i < inset.length && y0 + i < y1; i++) {
            g.fill(x0 + inset[i], y0 + i, x1 - inset[i], y0 + i + 1, color);
        }
        g.fill(x0, y0 + inset.length, x1, y1, color);
    }

    static void roll(GuiGraphics g, int x, int y0, int y1) {
        g.fill(x, y0, x + 9, y1, 0xFF8A6A3E);
        g.fill(x + 1, y0, x + 3, y1, 0xFFB08A52);
        g.fill(x + 6, y0, x + 9, y1, 0xFF5E4426);
        g.fill(x - 1, y0 - 2, x + 10, y0, 0xFF3E2A16);
        g.fill(x - 1, y1, x + 10, y1 + 2, 0xFF3E2A16);
    }

    static void hRoll(GuiGraphics g, int x0, int x1, int y) {
        g.fill(x0, y, x1, y + 7, 0xFF8A6A3E);
        g.fill(x0, y + 1, x1, y + 3, 0xFFB08A52);
        g.fill(x0, y + 5, x1, y + 7, 0xFF5E4426);
        g.fill(x0 - 2, y - 1, x0, y + 8, 0xFF3E2A16);
        g.fill(x1, y - 1, x1 + 2, y + 8, 0xFF3E2A16);
    }

    static void parchment(GuiGraphics g, int x0, int y0, int x1, int y1, int seed) {
        g.fill(x0, y0, x1, y1, PARCHMENT);
        g.fillGradient(x0, y0, x1, y0 + 5, PARCHMENT_DARK, PARCHMENT);
        g.fillGradient(x0, y1 - 5, x1, y1, PARCHMENT, PARCHMENT_DARK);
        int w = Math.max(1, x1 - x0 - 4);
        int h = Math.max(1, y1 - y0 - 4);
        for (int i = 0; i < (w * h) / 700 + 8; i++) {
            int hh = hash(i, 91, seed);
            int sx = x0 + 2 + hh % w;
            int sy = y0 + 2 + (hh >>> 8) % h;
            int s = 1 + (hh >>> 3) % 3;
            g.fill(sx, sy, Math.min(x1, sx + s), sy + 1, 0x186B4A20);
        }
    }

    static void corner(GuiGraphics g, int x, int y, int dx, int dy, int len, int color) {
        int hx0 = dx > 0 ? x : x - len;
        int vy0 = dy > 0 ? y : y - len;
        int hy0 = dy > 0 ? y : y - 2;
        int vx0 = dx > 0 ? x : x - 2;
        g.fill(hx0, hy0, hx0 + len, hy0 + 2, color);
        g.fill(vx0, vy0, vx0 + 2, vy0 + len, color);
    }

    static void brackets(GuiGraphics g, int x0, int y0, int x1, int y1, int len, int color) {
        corner(g, x0, y0, 1, 1, len, color);
        corner(g, x1, y0, -1, 1, len, color);
        corner(g, x0, y1, 1, -1, len, color);
        corner(g, x1, y1, -1, -1, len, color);
    }

    static void glow(GuiGraphics g, int cx, int cy, int rgb, int alpha) {
        for (int rad = 21; rad >= 9; rad -= 6) {
            g.fill(cx - rad, cy - rad, cx + rad, cy + rad, withAlpha(rgb, alpha));
        }
    }

    static void woodButton(GuiGraphics g, int x0, int y0, int x1, int y1, int body, boolean hot) {
        int c = hot ? shade(body, 22) : body;
        g.fill(x0, y0, x1, y1, OUTLINE);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, c);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 2, shade(c, 30));
        g.fill(x0 + 1, y1 - 2, x1 - 1, y1 - 1, shade(c, -30));
    }

    // ------------------------------------------------------------------ math & colour

    static int hash(int a, int b, int c) {
        int h = a * 0x27D4EB2D ^ b * 0x165667B1 ^ c * 0x9E3779B1;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        return h & 0x7FFFFFFF;
    }

    static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(v, 1f);
    }

    static float easeOutCubic(float x) {
        float inv = 1f - x;
        return 1f - inv * inv * inv;
    }

    static float easeOutBack(float x) {
        if (x <= 0f) {
            return 0f;
        }
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        float m = x - 1f;
        return 1f + c3 * m * m * m + c1 * m * m;
    }

    static int argb(int a, int r, int g, int b) {
        return (Mth.clamp(a, 0, 255) << 24) | (r << 16) | (g << 8) | b;
    }

    static int withAlpha(int rgb, int alpha) {
        return (Mth.clamp(alpha, 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    static int shade(int color, int delta) {
        int r = Mth.clamp(((color >> 16) & 0xFF) + delta, 0, 255);
        int g = Mth.clamp(((color >> 8) & 0xFF) + delta, 0, 255);
        int b = Mth.clamp((color & 0xFF) + delta, 0, 255);
        return (color & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    static int scaleColor(int color, float f) {
        int r = Mth.clamp(Math.round(((color >> 16) & 0xFF) * f), 0, 255);
        int g = Mth.clamp(Math.round(((color >> 8) & 0xFF) * f), 0, 255);
        int b = Mth.clamp(Math.round((color & 0xFF) * f), 0, 255);
        return (color & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    static int mix(int a, int b, float t) {
        int aa = (a >>> 24) & 0xFF;
        int ar = (a >> 16) & 0xFF;
        int ag = (a >> 8) & 0xFF;
        int ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF;
        int br = (b >> 16) & 0xFF;
        int bg = (b >> 8) & 0xFF;
        int bb = b & 0xFF;
        return (Math.round(aa + (ba - aa) * t) << 24)
            | (Math.round(ar + (br - ar) * t) << 16)
            | (Math.round(ag + (bg - ag) * t) << 8)
            | Math.round(ab + (bb - ab) * t);
    }

    static String formatNumber(long value) {
        String s = Long.toString(value);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) {
                sb.append(' ');
            }
            sb.append(s.charAt(i));
        }
        return sb.toString();
    }
}
