package com.example.mod_template.client.profession;

import static com.example.mod_template.client.profession.ChartArt.*;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** Reusable procedural wall materials, parameterised by colour, used for the deeper tiers of the tower. */
final class WallPaint {

    private WallPaint() {
    }

    /** Irregular rounded field stones. */
    static void cobble(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, int base, int mortar) {
        g.fill(x0, y0, x1, y1, mortar);
        int row = 0;
        for (int y = y0; y < y1; row++) {
            int rh = 5 + hash(seed, row, 1) % 4;
            int x = x0 - hash(seed, row, 2) % 6;
            int i = 0;
            while (x < x1) {
                int sw = 6 + hash(seed, row, i + 3) % 8;
                int sx0 = Math.max(x0, x + 1);
                int sx1 = Math.min(x1, x + sw);
                int sy1 = Math.min(y1, y + rh - 1);
                if (sx1 > sx0 && sy1 > y) {
                    int c = shade(base, (hash(seed + row, i, 4) & 31) - 15);
                    g.fill(sx0, y + 1, sx1, sy1, c);
                    g.fill(sx0 + 1, y, sx1 - 1, y + 1, c);
                    g.fill(sx0 + 1, y + 1, sx1 - 1, y + 2, shade(c, 18));
                    g.fill(sx0 + 1, sy1 - 1, sx1 - 1, sy1, shade(c, -22));
                }
                x += sw;
                i++;
            }
            y += rh;
        }
    }

    /** Basket-weave parquet of short boards. */
    static void parquet(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, int a, int b) {
        final int cell = 8;
        g.fill(x0, y0, x1, y1, shade(b, -40));
        for (int y = y0, cy = 0; y < y1; y += cell, cy++) {
            for (int x = x0, cx = 0; x < x1; x += cell, cx++) {
                boolean horizontal = ((cx + cy) & 1) == 0;
                for (int k = 0; k < 2; k++) {
                    int c = shade(k == 0 ? a : b, (hash(seed, cx * 7 + cy, k) & 15) - 7);
                    int bx0;
                    int by0;
                    int bx1;
                    int by1;
                    if (horizontal) {
                        bx0 = x;
                        bx1 = x + cell - 1;
                        by0 = y + k * 4;
                        by1 = by0 + 3;
                    } else {
                        bx0 = x + k * 4;
                        bx1 = bx0 + 3;
                        by0 = y;
                        by1 = y + cell - 1;
                    }
                    bx0 = Math.max(bx0, x0);
                    by0 = Math.max(by0, y0);
                    bx1 = Math.min(bx1, x1);
                    by1 = Math.min(by1, y1);
                    if (bx1 > bx0 && by1 > by0) {
                        g.fill(bx0, by0, bx1, by1, c);
                        g.fill(bx0, by0, horizontal ? bx1 : bx0 + 1, horizontal ? by0 + 1 : by1, shade(c, 14));
                    }
                }
            }
        }
    }

    /** Square tiles in two alternating colours with grout lines. */
    static void checker(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, int size, int a, int b, int grout) {
        g.fill(x0, y0, x1, y1, grout);
        for (int y = y0, row = 0; y < y1; y += size, row++) {
            for (int x = x0, i = 0; x < x1; x += size, i++) {
                int c = shade(((row + i) & 1) == 0 ? a : b, (hash(seed, row, i + 90) & 7) - 3);
                int tx1 = Math.min(x + size - 1, x1);
                int ty1 = Math.min(y + size - 1, y1);
                g.fill(x, y, tx1, ty1, c);
                g.fill(x, y, tx1, y + 1, shade(c, 14));
            }
        }
    }

    /** Vertical boards. */
    static void boards(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, int base, int seam, int width) {
        int h = Math.max(1, y1 - y0);
        for (int x = x0, i = 0; x < x1; x += width, i++) {
            int c = shade(base, (hash(seed, i, 12) & 15) - 7);
            int xb = Math.min(x + width - 1, x1);
            g.fill(x, y0, xb, y1, c);
            g.fill(x, y0, x + 1, y1, shade(c, 12));
            g.fill(xb, y0, Math.min(xb + 1, x1), y1, seam);
            for (int k = 0; k < 3; k++) {
                int hh = hash(seed + i, k, 13);
                int gx = x + 2 + hh % Math.max(1, width - 4);
                int gy = y0 + (hh >>> 5) % h;
                g.fill(gx, gy, gx + 1, Math.min(y1, gy + 5 + (hh >>> 3) % 6), shade(c, -14));
            }
        }
    }

    /** Horizontal logs. */
    static void logs(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, int base) {
        int w = Math.max(1, x1 - x0);
        final int logH = 7;
        for (int y = y0, i = 0; y < y1; y += logH, i++) {
            int c = shade(base, (hash(seed, i, 3) & 15) - 7);
            int yb = Math.min(y + logH, y1);
            g.fill(x0, y, x1, yb, c);
            g.fill(x0, y, x1, y + 1, shade(c, 18));
            g.fill(x0, yb - 1, x1, yb, shade(c, -34));
            for (int k = 0; k < w / 12; k++) {
                int hh = hash(seed + i, k, 8);
                int sx = x0 + hh % w;
                int sy = y + 2 + (hh >>> 6) % (logH - 3);
                g.fill(sx, sy, Math.min(x1, sx + 3 + (hh >>> 3) % 5), sy + 1, shade(c, -18));
            }
        }
    }

    /** Rough unworked rock. */
    static void rough(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, int base) {
        int w = Math.max(1, x1 - x0);
        int h = Math.max(1, y1 - y0);
        g.fill(x0, y0, x1, y1, base);
        for (int i = 0; i < (w * h) / 45; i++) {
            int hh = hash(seed, i, 15);
            int bx = x0 + hh % w;
            int by = y0 + (hh >>> 8) % h;
            int bw = 3 + (hh >>> 3) % 6;
            int bh = 2 + (hh >>> 5) % 3;
            g.fill(bx, by, Math.min(x1, bx + bw), Math.min(y1, by + bh), shade(base, ((hh >>> 12) & 31) - 15));
        }
        for (int i = 0; i < w / 20; i++) {
            int hh = hash(seed, i, 16);
            int cx = x0 + hh % w;
            int cy = y0 + (hh >>> 8) % h;
            for (int k = 0; k < 5; k++) {
                g.fill(cx + k, cy + (k * k) % 3, cx + k + 1, cy + (k * k) % 3 + 1, shade(base, -34));
            }
        }
    }

    /** Riveted metal plates. */
    static void plates(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, int base, int rivet) {
        g.fill(x0, y0, x1, y1, shade(base, -48));
        final int pw = 18;
        final int ph = 12;
        for (int y = y0, row = 0; y < y1; y += ph, row++) {
            int off = (row & 1) * (pw / 2);
            for (int x = x0 - off, i = 0; x < x1; x += pw, i++) {
                int c = shade(base, (hash(seed, row, i + 80) & 15) - 7);
                int px0 = Math.max(x, x0);
                int px1 = Math.min(x + pw - 1, x1);
                int py1 = Math.min(y + ph - 1, y1);
                if (px1 <= px0) {
                    continue;
                }
                g.fill(px0, y, px1, py1, c);
                g.fill(px0, y, px1, y + 1, shade(c, 22));
                g.fill(px0, py1 - 1, px1, py1, shade(c, -24));
                if (x >= x0) {
                    g.fill(x + 2, y + 2, x + 3, y + 3, rivet);
                }
                if (x + pw - 1 <= x1) {
                    g.fill(x + pw - 4, y + 2, x + pw - 3, y + 3, rivet);
                }
            }
        }
    }

    /** Large dressed blocks with bevels and a gilded inlay: the grandmaster floor. */
    static void polished(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, int base, int trim) {
        g.fill(x0, y0, x1, y1, shade(base, -36));
        final int bw = 24;
        final int bh = 13;
        for (int y = y0 + 3, row = 0; y < y1 - 3; y += bh, row++) {
            int off = (row & 1) * (bw / 2);
            for (int x = x0 - off, i = 0; x < x1; x += bw, i++) {
                int bx0 = Math.max(x + 1, x0);
                int bx1 = Math.min(x + bw - 1, x1);
                int by1 = Math.min(y + bh - 1, y1 - 3);
                if (bx1 <= bx0 || by1 <= y) {
                    continue;
                }
                int c = shade(base, (hash(seed, row, i + 70) & 7) - 3);
                g.fill(bx0, y, bx1, by1, c);
                g.fill(bx0, y, bx1, y + 1, shade(c, 26));
                g.fill(bx0, y, bx0 + 1, by1, shade(c, 14));
                g.fill(bx0, by1 - 1, bx1, by1, shade(c, -26));
                if (bx1 - bx0 > 10 && by1 - y > 8 && hash(seed, row, i) % 3 == 0) {
                    int ix0 = bx0 + 3;
                    int ix1 = bx1 - 3;
                    int iy0 = y + 3;
                    int iy1 = by1 - 3;
                    g.fill(ix0, iy0, ix1, iy0 + 1, withAlpha(trim & 0xFFFFFF, 0x90));
                    g.fill(ix0, iy1 - 1, ix1, iy1, withAlpha(trim & 0xFFFFFF, 0x90));
                    g.fill(ix0, iy0, ix0 + 1, iy1, withAlpha(trim & 0xFFFFFF, 0x90));
                    g.fill(ix1 - 1, iy0, ix1, iy1, withAlpha(trim & 0xFFFFFF, 0x90));
                }
            }
        }
        g.fill(x0, y0, x1, y0 + 2, trim);
        g.fill(x0, y0 + 2, x1, y0 + 3, shade(trim, -50));
        g.fill(x0, y1 - 3, x1, y1 - 1, trim);
        g.fill(x0, y1 - 1, x1, y1, shade(trim, -50));
    }

    // ------------------------------------------------------------------ overlays

    static void vines(GuiGraphics g, int x0, int y0, int x1, int y1, int seed) {
        int h = Math.max(1, y1 - y0);
        for (int vx = x0 + 5 + hash(seed, 1, 4) % 8, i = 0; vx < x1 - 3; vx += 13 + hash(seed, i, 5) % 11, i++) {
            int len = 6 + hash(seed, i, 6) % Math.max(1, h / 2);
            g.fill(vx, y0, vx + 1, y0 + len, 0xFF3E6E2E);
            for (int ly = y0 + 2; ly < y0 + len; ly += 3) {
                int side = ((ly - y0) / 3) % 2 == 0 ? -2 : 1;
                g.fill(vx + side, ly, vx + side + 2, ly + 2, 0xFF5FA046);
            }
        }
    }

    static void crystals(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, float t, boolean calm,
                         int light, int mid, int dark) {
        int w = Math.max(1, x1 - x0);
        int h = Math.max(1, y1 - y0);
        String[] shape = {".1.", "121", "123", "123", ".3."};
        for (int i = 0; i < Math.max(2, w / 26); i++) {
            int hh = hash(seed, i, 17);
            int cx = x0 + 3 + hh % Math.max(1, w - 6);
            int cy = y0 + 4 + (hh >>> 8) % Math.max(1, h - 10);
            float pulse = calm ? 0.5f : (Mth.sin(t * 1.8f + i * 1.3f) + 1f) / 2f;
            g.fill(cx - 4, cy - 2, cx + 7, cy + 8, withAlpha(mid & 0xFFFFFF, 0x10 + Math.round(pulse * 0x18)));
            art(g, shape, cx, cy, 1, light, mid, dark);
        }
    }

    static void specks(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, int count, int color) {
        int w = Math.max(1, x1 - x0);
        int h = Math.max(1, y1 - y0);
        for (int i = 0; i < count; i++) {
            int hh = hash(seed, i, 52);
            int ox = x0 + 1 + hh % Math.max(1, w - 2);
            int oy = y0 + 1 + (hh >>> 8) % Math.max(1, h - 2);
            g.fill(ox, oy, ox + 2, oy + 1, color);
            g.fill(ox + 1, oy + 1, ox + 2, oy + 2, color);
        }
    }

    static void glyphs(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, float t, boolean calm, String[][] glyphs, int rgb) {
        for (int y = y0 + 2, row = 0; y < y1 - 6; y += 9, row++) {
            for (int x = x0 + 3 + (row & 1) * 6, i = 0; x < x1 - 4; x += 13, i++) {
                int hh = hash(seed, row, i + 7);
                if (hh % 3 != 0) {
                    continue;
                }
                float pulse = calm ? 0.6f : (Mth.sin(t * 1.6f + row * 0.9f + i * 1.7f) + 1f) / 2f;
                art(g, glyphs[(hh >>> 4) % glyphs.length], x, y, 1, withAlpha(rgb, 0x40 + Math.round(pulse * 0xA0)));
            }
        }
    }

    static void glow(GuiGraphics g, int x0, int y1, int x1, float t, boolean calm, int rgb) {
        float f = calm ? 0.5f : (Mth.sin(t * 3.1f) + 1f) / 2f;
        g.fillGradient(x0, y1 - 14, x1, y1, withAlpha(rgb, 0), withAlpha(rgb, 0x28 + Math.round(f * 0x18)));
    }

    static void beams(GuiGraphics g, int x0, int y0, int x1, int y1, int wood) {
        g.fill(x0, y0, x1, y0 + 4, wood);
        g.fill(x0, y0 + 4, x1, y0 + 5, shade(wood, -50));
        for (int px : new int[] {x0 + 2, x1 - 7}) {
            g.fill(px, y0, px + 5, y1, wood);
            g.fill(px, y0, px + 1, y1, shade(wood, 16));
            g.fill(px + 4, y0, px + 5, y1, shade(wood, -50));
        }
    }

    static void band(GuiGraphics g, int x0, int y, int x1, int color) {
        g.fill(x0, y, x1, y + 3, color);
        g.fill(x0, y, x1, y + 1, shade(color, 24));
        g.fill(x0, y + 3, x1, y + 4, 0x70000000);
    }
}
