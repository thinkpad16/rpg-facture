package com.example.mod_template.client.profession;

import static com.example.mod_template.client.profession.ChartArt.*;

import com.example.mod_template.profession.Profession;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * Interior of one class wing: every class gets its own walls, light source, floating particles,
 * and a wall/floor motif in the free column. Everything is flat procedural pixel art, so nothing in the
 * background can be mistaken for a perk (perks are the only real item icons on the chart).
 */
enum WingTheme {
    // ---- Збирач
    HERBALIST("herbalist", Wall.MOSSY, Light.LANTERN, 0xFFC872, Particle.LEAVES, 0x7FC85A, Motif.HERB_RACK),
    WARDEN("warden", Wall.LOGS, Light.TORCH, 0xFFAA50, Particle.FIREFLIES, 0xD8F070, Motif.ANTLERS),
    // ---- Фермер
    TILLER("tiller", Wall.PLANKS, Light.LANTERN, 0xFFD27A, Particle.CHAFF, 0xF0D070, Motif.WHEAT),
    RANCHER("rancher", Wall.BARN, Light.LANTERN, 0xFFC060, Particle.FEATHERS, 0xF4F0E6, Motif.HORSESHOE),
    // ---- Шахтар
    GEMCUTTER("gemcutter", Wall.CAVE, Light.CRYSTAL, 0x7FE0FF, Particle.GLINTS, 0xBFF4FF, Motif.CRYSTALS),
    DEEPDELVER("deepdelver", Wall.DEEPSLATE, Light.LANTERN, 0xFFB050, Particle.DRIPS, 0x8FB8E0, Motif.MINECART),
    // ---- Ювелір
    LAPIDARY("lapidary", Wall.VELVET, Light.LOUPE_LAMP, 0xFFE8C0, Particle.PRISM, 0xFF7A9A, Motif.GEM_TRAY),
    ARTIFICER("artificer", Wall.FILIGREE, Light.CHANDELIER, 0xFFD27A, Particle.GOLD_DUST, 0xF0C860, Motif.AMULETS),
    // ---- Кухар
    ROYAL_CHEF("royal_chef", Wall.KITCHEN, Light.CANDLES, 0xFFD890, Particle.STEAM, 0xF0F0F0, Motif.PANS),
    INNKEEPER("innkeeper", Wall.WAINSCOT, Light.LANTERN, 0xFFB860, Particle.NOTES, 0xF2D27A, Motif.MUGS),
    // ---- Коваль
    WEAPONSMITH("weaponsmith", Wall.SOOT, Light.BRAZIER, 0xFF8A30, Particle.EMBERS, 0xFFA040, Motif.SWORDS),
    ARMORSMITH("armorsmith", Wall.METAL, Light.COLD_LANTERN, 0x9FE4FF, Particle.SILVER, 0xD8E0EA, Motif.ARMOR),
    // ---- Алхімік
    POTION_MASTER("potion_master", Wall.ALCHEMY, Light.WITCH_CANDLE, 0xC870FF, Particle.BUBBLES, 0xD07CF0, Motif.POTIONS),
    TRANSMUTER("transmuter", Wall.RUNES, Light.ORB, 0x48E8C8, Particle.MOTES, 0x7FFFE0, Motif.RUNE_CIRCLE);

    private static final Map<String, WingTheme> BY_ID = new HashMap<>();

    static {
        for (WingTheme theme : values()) {
            BY_ID.put(theme.classId, theme);
        }
    }

    private final String classId;
    private final Wall wall;
    private final Light light;
    private final int lightColor;
    private final Particle particle;
    private final int particleColor;
    private final Motif motif;

    WingTheme(String classId, Wall wall, Light light, int lightColor, Particle particle, int particleColor,
              Motif motif) {
        this.classId = classId;
        this.wall = wall;
        this.light = light;
        this.lightColor = lightColor;
        this.particle = particle;
        this.particleColor = particleColor;
        this.motif = motif;
    }

    @Nullable
    static WingTheme of(String classId) {
        return BY_ID.get(classId);
    }

    int lightColor() {
        return lightColor;
    }

    // ================================================================== walls

    private enum Wall { MOSSY, LOGS, PLANKS, BARN, CAVE, DEEPSLATE, VELVET, FILIGREE, KITCHEN, WAINSCOT, SOOT, METAL, ALCHEMY, RUNES }

    /**
     * Wall of this class wing. The tower changes material every four floors on the way down:
     * tier 1 is the class's own workshop, tier 2 a deeper, older chamber, tier 3 the gilded grandmaster hall.
     */
    void paintWall(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, float t, boolean calm, int tier) {
        if (tier <= 1) {
            paintBaseWall(g, x0, y0, x1, y1, seed, t, calm);
        } else if (tier == 2) {
            paintDeepWall(g, x0, y0, x1, y1, seed, t, calm);
        } else {
            paintGrandWall(g, x0, y0, x1, y1, seed, t, calm);
        }
    }

    private void paintDeepWall(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, float t, boolean calm) {
        switch (this) {
            case HERBALIST -> { // greenhouse panes under the vines
                WallPaint.checker(g, x0, y0, x1, y1, seed, 9, 0xFF4E6A48, 0xFF587652, 0xFF3A2A1A);
                WallPaint.vines(g, x0, y0, x1, y1, seed);
            }
            case WARDEN -> { // dark hunting-lodge boards
                WallPaint.boards(g, x0, y0, x1, y1, seed, 0xFF5A3E26, 0xFF2E1E10, 11);
                WallPaint.band(g, x0, y0 + (y1 - y0) / 2, x1, 0xFF3E2A16);
            }
            case TILLER -> WallPaint.parquet(g, x0, y0, x1, y1, seed, 0xFFB89A5A, 0xFFA0844A);
            case RANCHER -> { // stable stones with a red trim
                WallPaint.cobble(g, x0, y0, x1, y1, seed, 0xFF7A7470, 0xFF3E3A36);
                WallPaint.band(g, x0, y0 + 2, x1, 0xFF8A3224);
            }
            case GEMCUTTER -> { // amethyst geode
                WallPaint.rough(g, x0, y0, x1, y1, seed, 0xFF4A3A5A);
                WallPaint.crystals(g, x0, y0, x1, y1, seed, t, calm, 0xFFF0D8FF, 0xFFB07AE0, 0xFF5A3A8A);
            }
            case DEEPDELVER -> { // cobbled deepslate shaft
                WallPaint.cobble(g, x0, y0, x1, y1, seed, 0xFF3A3A42, 0xFF1E1E22);
                WallPaint.beams(g, x0, y0, x1, y1, 0xFF5A3E24);
            }
            case LAPIDARY -> { // the cutting room: a ruby geode behind the wheel
                WallPaint.rough(g, x0, y0, x1, y1, seed, 0xFF3A2A34);
                WallPaint.crystals(g, x0, y0, x1, y1, seed, t, calm, 0xFFFFD8E2, 0xFFE04A6A, 0xFF7A1A34);
            }
            case ARTIFICER -> { // gilded vault with etched sigils
                WallPaint.plates(g, x0, y0, x1, y1, seed, 0xFF4A3A1E, 0xFFE8C860);
                WallPaint.glyphs(g, x0, y0, x1, y1, seed, t, calm, GLYPHS, 0xE0B84A);
            }
            case ROYAL_CHEF -> WallPaint.checker(g, x0, y0, x1, y1, seed, 7, 0xFFB0A898, 0xFF7A2A26, 0xFF5A5048);
            case INNKEEPER -> WallPaint.parquet(g, x0, y0, x1, y1, seed, 0xFF6A4426, 0xFF5A3820);
            case WEAPONSMITH -> { // blackstone forge pit
                WallPaint.cobble(g, x0, y0, x1, y1, seed, 0xFF3A3236, 0xFF1A1618);
                WallPaint.glow(g, x0, y1, x1, t, calm, 0xFF6A20);
            }
            case ARMORSMITH -> WallPaint.checker(g, x0, y0, x1, y1, seed, 8, 0xFF6A7482, 0xFF525A66, 0xFF2E333A);
            case POTION_MASTER -> WallPaint.checker(g, x0, y0, x1, y1, seed, 7, 0xFF4A3A60, 0xFF3A4A3A, 0xFF241C30);
            case TRANSMUTER -> {
                WallPaint.cobble(g, x0, y0, x1, y1, seed, 0xFF3E5A5C, 0xFF1E2E30);
                WallPaint.glyphs(g, x0, y0, x1, y1, seed, t, calm, GLYPHS, 0x48E8C8);
            }
        }
        g.fill(x0, y0, x1, y1, 0x18000000);
    }

    private void paintGrandWall(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, float t, boolean calm) {
        int gold = 0xFFC8962E;
        switch (this) {
            case HERBALIST -> WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF3E5A3A, gold);
            case WARDEN -> WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF4A3220, gold);
            case TILLER -> WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF7A5E2A, gold);
            case RANCHER -> WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF6A2A20, gold);
            case GEMCUTTER -> {
                WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF2E4A6A, gold);
                WallPaint.crystals(g, x0, y0, x1, y1, seed, t, calm, 0xFFE6FCFF, 0xFF7FE0FF, 0xFF3A9AC0);
            }
            case DEEPDELVER -> {
                WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF26262C, gold);
                WallPaint.specks(g, x0, y0, x1, y1, seed, Math.max(4, (x1 - x0) / 8), 0xFFE8C040);
            }
            case LAPIDARY -> {
                WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF5A1A30, gold);
                WallPaint.specks(g, x0, y0, x1, y1, seed, Math.max(4, (x1 - x0) / 8), 0xFFFF8AB0);
            }
            case ARTIFICER -> {
                WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF1E1A2E, gold);
                WallPaint.glyphs(g, x0, y0, x1, y1, seed, t, calm, GLYPHS, 0xE0B84A);
            }
            case ROYAL_CHEF -> {
                WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFFB8B0A0, gold);
                g.fill(x0, y0, x1, y1, 0x30000000);
            }
            case INNKEEPER -> WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF4A2414, gold);
            case WEAPONSMITH -> {
                WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF4A1A16, gold);
                WallPaint.glow(g, x0, y1, x1, t, calm, 0xFF6A20);
            }
            case ARMORSMITH -> WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF6E7886, gold);
            case POTION_MASTER -> WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF5A3A6E, gold);
            case TRANSMUTER -> {
                WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF1A1424, gold);
                WallPaint.glyphs(g, x0, y0, x1, y1, seed, t, calm, GLYPHS, 0x48E8C8);
            }
        }
    }

    private void paintBaseWall(GuiGraphics g, int x0, int y0, int x1, int y1, int seed, float t, boolean calm) {
        int w = Math.max(1, x1 - x0);
        int h = Math.max(1, y1 - y0);
        switch (wall) {
            case MOSSY -> {
                bricks(g, x0, y0, x1, y1, seed, 0xFF5F6650, 0xFF394030);
                for (int i = 0; i < w / 9; i++) {
                    int hh = hash(seed, i, 21);
                    int mx = x0 + hh % w;
                    int my = y0 + (hh >>> 8) % h;
                    int s = 2 + (hh >>> 4) % 3;
                    g.fill(mx, my, Math.min(x1, mx + s + 1), Math.min(y1, my + s), withAlpha(0x4E8A3A, 0x90));
                }
                for (int vx = x0 + 5 + hash(seed, 1, 4) % 8, i = 0; vx < x1 - 3; vx += 13 + hash(seed, i, 5) % 11, i++) {
                    int len = 6 + hash(seed, i, 6) % Math.max(1, h / 2);
                    g.fill(vx, y0, vx + 1, y0 + len, 0xFF3E6E2E);
                    for (int ly = y0 + 2; ly < y0 + len; ly += 3) {
                        int side = ((ly - y0) / 3) % 2 == 0 ? -2 : 1;
                        g.fill(vx + side, ly, vx + side + 2, ly + 2, 0xFF5FA046);
                    }
                    if (hash(seed, i, 7) % 3 == 0) {
                        g.fill(vx - 1, y0 + len, vx + 2, y0 + len + 2, 0xFFE06AA0);
                    }
                }
            }
            case LOGS -> {
                int logH = 7;
                for (int y = y0, i = 0; y < y1; y += logH, i++) {
                    int c = shade(0xFF6B4A2C, (hash(seed, i, 3) & 15) - 7);
                    int yb = Math.min(y + logH, y1);
                    g.fill(x0, y, x1, yb, c);
                    g.fill(x0, y, x1, y + 1, shade(c, 18));
                    g.fill(x0, yb - 1, x1, yb, shade(c, -34));
                    for (int k = 0; k < w / 12; k++) {
                        int hh = hash(seed + i, k, 8);
                        int sx = x0 + hh % w;
                        int sy = y + 2 + (hh >>> 6) % Math.max(1, logH - 3);
                        g.fill(sx, sy, Math.min(x1, sx + 3 + (hh >>> 3) % 5), sy + 1, shade(c, -18));
                    }
                    if (hash(seed, i, 9) % 4 == 0) {
                        int kx = x0 + 6 + hash(seed, i, 10) % Math.max(1, w - 12);
                        g.fill(kx, y + 2, kx + 3, y + 5, shade(c, -26));
                        g.fill(kx + 1, y + 3, kx + 2, y + 4, shade(c, 10));
                    }
                }
            }
            case PLANKS -> {
                int bw = 9;
                for (int x = x0, i = 0; x < x1; x += bw, i++) {
                    int c = shade(0xFFB08550, (hash(seed, i, 12) & 15) - 7);
                    int xb = Math.min(x + bw - 1, x1);
                    g.fill(x, y0, xb, y1, c);
                    g.fill(xb, y0, Math.min(xb + 1, x1), y1, 0xFF6E4E2A);
                    for (int k = 0; k < 3; k++) {
                        int hh = hash(seed + i, k, 13);
                        int gx = x + 1 + hh % Math.max(1, bw - 3);
                        int gy = y0 + (hh >>> 5) % h;
                        g.fill(gx, gy, gx + 1, Math.min(y1, gy + 5 + (hh >>> 3) % 6), shade(c, -14));
                    }
                    g.fill(x + bw / 2 - 1, y0 + 5, x + bw / 2, y0 + 6, 0xFF4A3A2A);
                    g.fill(x + bw / 2 - 1, y1 - 4, x + bw / 2, y1 - 3, 0xFF4A3A2A);
                }
                g.fill(x0, y0, x1, y0 + 3, 0xFF7A5230);
                g.fill(x0, y0 + 3, x1, y0 + 4, 0xFF452C18);
                g.fill(x0, y0, x1, y1, 0x18000000);
            }
            case BARN -> {
                int bw = 8;
                for (int x = x0, i = 0; x < x1; x += bw, i++) {
                    int c = shade(0xFF8A3224, (hash(seed, i, 14) & 15) - 7);
                    int xb = Math.min(x + bw - 1, x1);
                    g.fill(x, y0, xb, y1, c);
                    g.fill(x, y0, x + 1, y1, shade(c, 14));
                    g.fill(xb, y0, Math.min(xb + 1, x1), y1, 0xFF4A1610);
                }
                int trim = 0xFFD8D0C0;
                g.fill(x0, y0 + 2, x1, y0 + 4, trim);
                g.fill(x0, y0 + 4, x1, y0 + 5, 0x60000000);
                g.fill(x0, y1 - 6, x1, y1 - 4, trim);
                g.fill(x0, y1 - 4, x1, y1 - 3, 0x60000000);
                g.fill(x0, y0, x1, y1, 0x20000000);
            }
            case CAVE -> {
                g.fill(x0, y0, x1, y1, 0xFF4A4542);
                for (int i = 0; i < (w * h) / 45; i++) {
                    int hh = hash(seed, i, 15);
                    int bx = x0 + hh % w;
                    int by = y0 + (hh >>> 8) % h;
                    int bw = 3 + (hh >>> 3) % 6;
                    int bh = 2 + (hh >>> 5) % 3;
                    g.fill(bx, by, Math.min(x1, bx + bw), Math.min(y1, by + bh), shade(0xFF4A4542, ((hh >>> 12) & 31) - 15));
                }
                for (int i = 0; i < w / 20; i++) {
                    int hh = hash(seed, i, 16);
                    int cx = x0 + hh % w;
                    int cy = y0 + (hh >>> 8) % h;
                    for (int k = 0; k < 5; k++) {
                        g.fill(cx + k, cy + (k * k) % 3, cx + k + 1, cy + (k * k) % 3 + 1, 0xFF2A2624);
                    }
                }
                for (int i = 0; i < Math.max(2, w / 26); i++) {
                    int hh = hash(seed, i, 17);
                    int cx = x0 + 3 + hh % Math.max(1, w - 6);
                    int cy = y0 + 4 + (hh >>> 8) % Math.max(1, h - 10);
                    float pulse = calm ? 0.5f : (Mth.sin(t * 1.8f + i * 1.3f) + 1f) / 2f;
                    g.fill(cx - 4, cy - 2, cx + 7, cy + 8, withAlpha(0x7FD8FF, 0x10 + Math.round(pulse * 0x18)));
                    art(g, CRYSTAL_SMALL, cx, cy, 1, 0xFFBFF6FF, 0xFF4FB8D8, 0xFF2A6A8A);
                }
            }
            case DEEPSLATE -> {
                g.fill(x0, y0, x1, y1, 0xFF222226);
                int tw = 9;
                int th = 6;
                for (int y = y0, row = 0; y < y1; y += th, row++) {
                    int off = (row & 1) * (tw / 2);
                    for (int x = x0 - off, i = 0; x < x1; x += tw, i++) {
                        int c = shade(0xFF44444C, (hash(seed, row, i + 40) & 15) - 7);
                        g.fill(Math.max(x, x0), y, Math.min(x + tw - 1, x1), Math.min(y + th - 1, y1), c);
                    }
                }
                int beam = 0xFF6B4A2C;
                g.fill(x0, y0, x1, y0 + 4, beam);
                g.fill(x0, y0 + 4, x1, y0 + 5, 0xFF2C1C10);
                for (int px : new int[] {x0 + 2, x1 - 7}) {
                    g.fill(px, y0, px + 5, y1, beam);
                    g.fill(px, y0, px + 1, y1, shade(beam, 16));
                    g.fill(px + 4, y0, px + 5, y1, 0xFF2C1C10);
                }
            }
            case VELVET -> {
                // crimson velvet in soft pleats, with brass-rimmed niches holding single stones
                g.fill(x0, y0, x1, y1, 0xFF3A0E1C);
                for (int x = x0, i = 0; x < x1; x += 6, i++) {
                    int c = shade(0xFF5A1A30, (hash(seed, i, 90) & 7) - 3);
                    g.fill(x, y0, Math.min(x + 4, x1), y1, c);
                    g.fill(x + 1, y0, Math.min(x + 2, x1), y1, shade(c, 12));
                }
                g.fillGradient(x0, y0, x1, y0 + h / 3, 0x22FFC0D0, 0x00000000);
                int brass = 0xFFB08A3A;
                for (int i = 0; i < Math.max(1, w / 28); i++) {
                    int hh = hash(seed, i, 91);
                    int nx = x0 + 3 + hh % Math.max(1, w - 14);
                    int ny = y0 + 6 + (hh >>> 8) % Math.max(1, h / 2);
                    g.fill(nx - 1, ny - 1, nx + 10, ny + 10, brass);
                    g.fill(nx, ny, nx + 9, ny + 9, 0xFF1E0A12);
                    g.fill(nx - 1, ny + 9, nx + 10, ny + 10, shade(brass, -40));
                    int[] gem = GEMS[(hh >>> 4) % GEMS.length];
                    art(g, GEM_SMALL, nx + 2, ny + 2, 1, gem[0], gem[1], gem[2]);
                    float tw = calm ? 0f : Mth.sin(t * 2.1f + i * 1.9f + seed);
                    if (tw > 0.7f) {
                        g.fill(nx + 3, ny + 2, nx + 4, ny + 3, 0xFFFFFFFF);
                    }
                }
            }
            case FILIGREE -> {
                // dark walnut panels framed in gold filigree, an enamel lozenge in each
                g.fill(x0, y0, x1, y1, 0xFF22160E);
                int pw = 16;
                int ph = 14;
                int goldLine = 0xFFB8902E;
                for (int y = y0 + 1, row = 0; y < y1 - 3; y += ph, row++) {
                    for (int x = x0 + 1, i = 0; x < x1 - 3; x += pw, i++) {
                        int xb = Math.min(x + pw - 2, x1 - 1);
                        int yb = Math.min(y + ph - 2, y1 - 1);
                        int c = shade(0xFF3E2618, (hash(seed, row, i + 92) & 7) - 3);
                        g.fill(x, y, xb, yb, c);
                        g.fill(x, y, xb, y + 1, goldLine);
                        g.fill(x, y, x + 1, yb, goldLine);
                        g.fill(x, yb - 1, xb, yb, shade(goldLine, -50));
                        g.fill(xb - 1, y, xb, yb, shade(goldLine, -50));
                        if (xb - x >= 10 && yb - y >= 10) {
                            int mx = (x + xb) / 2;
                            int my = (y + yb) / 2;
                            g.fill(mx - 1, my - 3, mx + 1, my + 3, goldLine);
                            g.fill(mx - 3, my - 1, mx + 3, my + 1, goldLine);
                            g.fill(mx - 1, my - 2, mx + 1, my + 2, 0xFF2E5AA0);
                            g.fill(mx - 2, my - 1, mx + 2, my + 1, 0xFF2E5AA0);
                            g.fill(mx - 1, my - 1, mx, my, 0xFF8AB0F0);
                            g.fill(x + 2, y + 2, x + 3, y + 3, goldLine);
                            g.fill(xb - 3, yb - 3, xb - 2, yb - 2, shade(goldLine, -30));
                        }
                    }
                }
                g.fill(x0, y0, x1, y1, 0x18000000);
            }
            case KITCHEN -> {
                g.fill(x0, y0, x1, y1, 0xFF847A68);
                int ts = 7;
                int band = y0 + (h * 11) / 20;
                for (int y = y0, row = 0; y < y1; y += ts, row++) {
                    for (int x = x0, i = 0; x < x1; x += ts, i++) {
                        boolean blue = y <= band && band < y + ts;
                        int base = blue ? 0xFF3E62A0 : ((row + i) % 2 == 0 ? 0xFFC4BAA4 : 0xFFB8AE98);
                        int c = shade(base, (hash(seed, row, i + 60) & 7) - 3);
                        g.fill(x, y, Math.min(x + ts - 1, x1), Math.min(y + ts - 1, y1), c);
                        if (blue && (i % 2 == 0)) {
                            g.fill(x + 2, y + 2, x + 4, y + 4, 0xFFE0E8F4);
                        }
                    }
                }
                g.fill(x0, y0, x1, y1, 0x30000000);
            }
            case WAINSCOT -> {
                int mid = y0 + h * 9 / 20;
                g.fill(x0, y0, x1, mid, 0xFF8A7252);
                for (int i = 0; i < (w * (mid - y0)) / 30; i++) {
                    int hh = hash(seed, i, 18);
                    g.fill(x0 + hh % w, y0 + (hh >>> 8) % Math.max(1, mid - y0), x0 + hh % w + 1,
                        y0 + (hh >>> 8) % Math.max(1, mid - y0) + 1, (hh & 1) == 0 ? 0xFF9A8262 : 0xFF7A6446);
                }
                g.fill(x0, mid, x1, y1, 0xFF4A2E1A);
                for (int x = x0 + 3; x < x1 - 8; x += 16) {
                    int xb = Math.min(x + 13, x1 - 2);
                    g.fill(x, mid + 4, xb, y1 - 3, 0xFF3A2212);
                    g.fill(x, mid + 4, xb, mid + 5, 0xFF5E3C22);
                    g.fill(x, mid + 4, x + 1, y1 - 3, 0xFF5E3C22);
                }
                g.fill(x0, mid - 1, x1, mid + 2, 0xFF6B4426);
                g.fill(x0, mid - 1, x1, mid, 0xFF8A5E36);
            }
            case SOOT -> {
                bricks(g, x0, y0, x1, y1, seed, 0xFF5A463E, 0xFF2C221E);
                g.fillGradient(x0, y0, x1, y0 + h / 2, 0x9A000000, 0x00000000);
                float f = calm ? 0.5f : (Mth.sin(t * 3.1f + seed) + 1f) / 2f;
                g.fillGradient(x0, y1 - 14, x1, y1, 0x00FF6A20, withAlpha(0xFF6A20, 0x28 + Math.round(f * 0x18)));
            }
            case METAL -> {
                g.fill(x0, y0, x1, y1, 0xFF2E333A);
                int pw = 18;
                int ph = 12;
                for (int y = y0, row = 0; y < y1; y += ph, row++) {
                    int off = (row & 1) * (pw / 2);
                    for (int x = x0 - off, i = 0; x < x1; x += pw, i++) {
                        int c = shade(0xFF5E6672, (hash(seed, row, i + 80) & 15) - 7);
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
                            g.fill(x + 2, y + 2, x + 3, y + 3, 0xFFA8B0BC);
                        }
                        if (x + pw - 1 <= x1) {
                            g.fill(x + pw - 4, y + 2, x + pw - 3, y + 3, 0xFFA8B0BC);
                        }
                    }
                }
            }
            case ALCHEMY -> {
                bricks(g, x0, y0, x1, y1, seed, 0xFF54486A, 0xFF30283E);
                for (int i = 0; i < w / 18; i++) {
                    int hh = hash(seed, i, 19);
                    int sx = x0 + hh % w;
                    int sy = y0 + (hh >>> 8) % Math.max(1, h / 2);
                    int len = 4 + (hh >>> 4) % 10;
                    g.fill(sx, sy, sx + 1, Math.min(y1, sy + len), withAlpha(0x7CE070, 0x50));
                    g.fill(sx - 1, Math.min(y1 - 1, sy + len), sx + 2, Math.min(y1, sy + len + 1), withAlpha(0x7CE070, 0x60));
                }
                for (int i = 0; i < w / 30; i++) {
                    int hh = hash(seed, i, 20);
                    drawPixels(g, STAR, x0 + hh % Math.max(1, w - 7), y0 + 2 + (hh >>> 8) % Math.max(1, h - 9),
                        withAlpha(0xE6D8FF, 0x38));
                }
            }
            case RUNES -> {
                bricks(g, x0, y0, x1, y1, seed, 0xFF4A5658, 0xFF2A3234);
                int bw = 16;
                int bh = 7;
                for (int y = y0, row = 0; y < y1 - 5; y += bh, row++) {
                    int off = (row & 1) == 0 ? 0 : bw / 2;
                    for (int x = x0 - off, i = 0; x < x1 - 5; x += bw, i++) {
                        int hh = hash(seed, row, i + 7);
                        if (hh % 3 != 0 || x + 5 < x0) {
                            continue;
                        }
                        float pulse = calm ? 0.6f : (Mth.sin(t * 1.6f + row * 0.9f + i * 1.7f) + 1f) / 2f;
                        int a = 0x40 + Math.round(pulse * 0xA0);
                        art(g, GLYPHS[(hh >>> 4) % GLYPHS.length], x + 6, y + 1, 1, withAlpha(0x48E8C8, a));
                    }
                }
            }
        }
    }

    // ================================================================== core column: the profession's hall

    /**
     * Wall of the profession's shared hall. Tier 0 covers the shared floors (wall to wall),
     * tiers 1..3 the core column between the class wings, changing every four floors.
     */
    static void paintHall(Profession profession, GuiGraphics g, int x0, int y0, int x1, int y1, int seed, float t,
                          boolean calm, int tier) {
        if (tier <= 0) {
            paintHallBase(profession, g, x0, y0, x1, y1, seed, t, calm);
            return;
        }
        int gold = 0xFFC8962E;
        switch (profession) {
            case GATHERER -> {
                switch (tier) {
                    case 1 -> WallPaint.logs(g, x0, y0, x1, y1, seed, 0xFF6B4A2C);
                    case 2 -> WallPaint.parquet(g, x0, y0, x1, y1, seed, 0xFF8A6A3E, 0xFF7A5A32);
                    default -> WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF3E5A2E, gold);
                }
            }
            case FARMER -> {
                switch (tier) {
                    case 1 -> WallPaint.boards(g, x0, y0, x1, y1, seed, 0xFFA88050, 0xFF6E4E2A, 9);
                    case 2 -> WallPaint.cobble(g, x0, y0, x1, y1, seed, 0xFF8A8278, 0xFF4A443E);
                    default -> WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF7A5E2A, gold);
                }
            }
            case MINER -> {
                switch (tier) {
                    case 1 -> {
                        WallPaint.cobble(g, x0, y0, x1, y1, seed, 0xFF6A6662, 0xFF34312E);
                        WallPaint.specks(g, x0, y0, x1, y1, seed, Math.max(3, (x1 - x0) / 10), 0xFFD8AF93);
                    }
                    case 2 -> {
                        WallPaint.rough(g, x0, y0, x1, y1, seed, 0xFF4A4644);
                        WallPaint.specks(g, x0, y0, x1, y1, seed + 1, Math.max(3, (x1 - x0) / 12), 0xFFF0D040);
                    }
                    default -> WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF3A3A42, gold);
                }
            }
            case JEWELER -> {
                switch (tier) {
                    case 1 -> WallPaint.parquet(g, x0, y0, x1, y1, seed, 0xFF5A3A24, 0xFF4A3020);
                    case 2 -> WallPaint.checker(g, x0, y0, x1, y1, seed, 7, 0xFF3A3A44, 0xFF6A1A30, 0xFF1E1A22);
                    default -> {
                        WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF4A1A2E, gold);
                        WallPaint.specks(g, x0, y0, x1, y1, seed, Math.max(3, (x1 - x0) / 10), 0xFFFF8AB0);
                    }
                }
            }
            case COOK -> {
                switch (tier) {
                    case 1 -> WallPaint.checker(g, x0, y0, x1, y1, seed, 7, 0xFFA89E88, 0xFF8A3A2A, 0xFF5A4A3A);
                    case 2 -> WallPaint.parquet(g, x0, y0, x1, y1, seed, 0xFF7A5030, 0xFF6A4428);
                    default -> {
                        WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFFB8B0A0, gold);
                        g.fill(x0, y0, x1, y1, 0x30000000);
                    }
                }
            }
            case BLACKSMITH -> {
                switch (tier) {
                    case 1 -> WallPaint.cobble(g, x0, y0, x1, y1, seed, 0xFF3E3C40, 0xFF1C1A1E);
                    case 2 -> WallPaint.plates(g, x0, y0, x1, y1, seed, 0xFF4E545E, 0xFF8A929C);
                    default -> WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF2E2C30, gold);
                }
                WallPaint.glow(g, x0, y1, x1, t, calm, 0xFF6A20);
            }
            case ALCHEMIST -> {
                switch (tier) {
                    case 1 -> WallPaint.checker(g, x0, y0, x1, y1, seed, 7, 0xFF3A3050, 0xFF2A2A3A, 0xFF1A1622);
                    case 2 -> {
                        paintHallBase(profession, g, x0, y0, x1, y1, seed + 17, t, calm);
                        g.fill(x0, y0, x1, y1, 0x40200830);
                    }
                    default -> WallPaint.polished(g, x0, y0, x1, y1, seed, 0xFF3A2A4E, gold);
                }
            }
        }
        g.fill(x0, y0, x1, y1, 0x18000000);
    }

    private static void paintHallBase(Profession profession, GuiGraphics g, int x0, int y0, int x1, int y1, int seed,
                                      float t, boolean calm) {
        int w = Math.max(1, x1 - x0);
        int h = Math.max(1, y1 - y0);
        switch (profession) {
            case GATHERER -> {
                // woven wicker
                int cell = 6;
                g.fill(x0, y0, x1, y1, 0xFF4A3820);
                for (int y = y0, row = 0; y < y1; y += cell, row++) {
                    for (int x = x0, i = 0; x < x1; x += cell, i++) {
                        int c = shade(0xFF9A7A48, (hash(seed, row, i) & 15) - 7);
                        int xb = Math.min(x + cell - 1, x1);
                        int yb = Math.min(y + cell - 1, y1);
                        if (((row + i) & 1) == 0) {
                            g.fill(x, y + 1, xb, yb - 1, c);
                            g.fill(x, y + 1, xb, y + 2, shade(c, 18));
                        } else {
                            g.fill(x + 1, y, xb - 1, yb, shade(c, -10));
                            g.fill(x + 1, y, x + 2, yb, shade(c, 8));
                        }
                    }
                }
                g.fill(x0, y0, x1, y1, 0x60000000);
            }
            case FARMER -> {
                // whitewashed plaster in a timber frame
                g.fill(x0, y0, x1, y1, 0xFFB2A68C);
                for (int i = 0; i < (w * h) / 40; i++) {
                    int hh = hash(seed, i, 51);
                    g.fill(x0 + hh % w, y0 + (hh >>> 8) % h, x0 + hh % w + 1, y0 + (hh >>> 8) % h + 1,
                        (hh & 1) == 0 ? 0xFFA0947A : 0xFFC0B49A);
                }
                int timber = 0xFF4A3020;
                int mid = y0 + h / 2;
                g.fill(x0, y0, x1, y0 + 3, timber);
                g.fill(x0, mid - 1, x1, mid + 2, timber);
                g.fill(x0, y1 - 3, x1, y1, timber);
                int panel = Math.max(16, w / 3);
                for (int x = x0; x < x1; x += panel) {
                    g.fill(x, y0, x + 3, y1, timber);
                    int px1 = Math.min(x + panel, x1);
                    for (int k = 0; k < mid - y0 - 3; k++) {
                        int dx = (px1 - x - 3) * k / Math.max(1, mid - y0 - 3);
                        g.fill(x + 3 + dx, y0 + 3 + k, x + 5 + dx, y0 + 4 + k, timber);
                    }
                }
                g.fill(x0, y0, x1, y1, 0x48000000);
            }
            case MINER -> {
                // rough stone with ore veins
                bricks(g, x0, y0, x1, y1, seed, 0xFF6A6662, 0xFF3A3734);
                int[] ores = {0xFF1E1E1E, 0xFFD8AF93, 0xFFF0D040, 0xFF3A6AD8};
                for (int i = 0; i < w / 6; i++) {
                    int hh = hash(seed, i, 52);
                    int ox = x0 + 2 + hh % Math.max(1, w - 4);
                    int oy = y0 + 2 + (hh >>> 8) % Math.max(1, h - 4);
                    int c = ores[(hh >>> 4) % (i % 5 == 0 ? 4 : 3)];
                    g.fill(ox, oy, ox + 2, oy + 1, c);
                    g.fill(ox + 1, oy + 1, ox + 2, oy + 2, c);
                }
            }
            case JEWELER -> {
                // walnut showroom: glass vitrines with jewels on velvet shelves
                g.fill(x0, y0, x1, y1, 0xFF2E1C12);
                for (int x = x0 + 2, i = 0; x + 10 < x1; x += 22, i++) {
                    int xb = Math.min(x + 19, x1 - 2);
                    g.fill(x, y0 + 3, xb, y1 - 3, 0xFF5A3A22);
                    g.fill(x + 1, y0 + 4, xb - 1, y1 - 4, 0xFF16242A);
                    for (int k = 0; k < Math.min(xb - x - 4, 8); k++) {
                        g.fill(x + 3 + k, y0 + 12 - k, x + 4 + k, y0 + 13 - k, 0x30FFFFFF);
                    }
                    for (int sy = y0 + 13, row = 0; sy < y1 - 6; sy += 10, row++) {
                        g.fill(x + 1, sy, xb - 1, sy + 1, 0xFF6A1A30);
                        g.fill(x + 1, sy + 1, xb - 1, sy + 2, 0xFF3A0E1C);
                        int hh = hash(seed, i, row + 93);
                        int jx = x + 3 + hh % Math.max(1, xb - x - 7);
                        int[] gem = GEMS[(hh >>> 5) % GEMS.length];
                        g.fill(jx, sy - 2, jx + 2, sy, gem[1]);
                        g.fill(jx, sy - 2, jx + 1, sy - 1, gem[0]);
                        float tw = calm ? 0f : Mth.sin(t * 1.7f + i * 2.3f + row * 1.1f + seed);
                        if (tw > 0.8f) {
                            g.fill(jx, sy - 3, jx + 1, sy - 2, 0xFFFFFFFF);
                        }
                    }
                }
                g.fill(x0, y0, x1, y1, 0x30000000);
            }
            case COOK -> {
                // warm oven brick, sooty at the top
                bricks(g, x0, y0, x1, y1, seed, 0xFF9A5A3A, 0xFF5A3420);
                g.fillGradient(x0, y0, x1, y0 + h / 3, 0x80000000, 0x00000000);
                float f = calm ? 0.5f : (Mth.sin(t * 2.3f + seed) + 1f) / 2f;
                g.fillGradient(x0, y1 - 12, x1, y1, 0x00FF9040, withAlpha(0xFF9040, 0x20 + Math.round(f * 0x14)));
            }
            case BLACKSMITH -> {
                // dark basalt with hanging chains
                bricks(g, x0, y0, x1, y1, seed, 0xFF403E44, 0xFF222024);
                for (int cx : new int[] {x0 + 8, x1 - 9}) {
                    int len = h / 2 + hash(seed, cx, 53) % Math.max(1, h / 3);
                    for (int y = y0; y < y0 + len; y += 3) {
                        g.fill(cx, y, cx + 2, y + 2, 0xFF5A5A60);
                        g.fill(cx, y, cx + 1, y + 1, 0xFF7A7A82);
                    }
                    g.fill(cx - 1, y0 + len, cx + 3, y0 + len + 3, 0xFF4A4A50);
                }
                float f = calm ? 0.5f : (Mth.sin(t * 3.1f + seed) + 1f) / 2f;
                g.fillGradient(x0, y1 - 12, x1, y1, 0x00FF6A20, withAlpha(0xFF6A20, 0x20 + Math.round(f * 0x14)));
            }
            case ALCHEMIST -> {
                // bookshelves
                g.fill(x0, y0, x1, y1, 0xFF2E1C10);
                int shelf = 12;
                int[] covers = {0xFF7A2A2A, 0xFF2A4A7A, 0xFF2E6A3A, 0xFF6A4A8A, 0xFF8A6A2A, 0xFF5A3A22};
                for (int y = y0, row = 0; y + 4 < y1; y += shelf, row++) {
                    int floor = Math.min(y + shelf - 2, y1 - 2);
                    int x = x0 + 2;
                    int i = 0;
                    while (x < x1 - 3) {
                        int hh = hash(seed, row, i++);
                        int bw = 2 + hh % 2;
                        int bh = Math.min(floor - y - 1, 6 + (hh >>> 3) % 4);
                        if ((hh >>> 7) % 9 == 0) {
                            x += 3;
                            continue;
                        }
                        int c = covers[(hh >>> 5) % covers.length];
                        g.fill(x, floor - bh, Math.min(x + bw, x1 - 2), floor, c);
                        g.fill(x, floor - bh + 2, Math.min(x + bw, x1 - 2), floor - bh + 3, 0xFFC8A860);
                        x += bw + 1;
                    }
                    g.fill(x0, floor, x1, floor + 2, 0xFF6B4426);
                    g.fill(x0, floor, x1, floor + 1, 0xFF8A5E36);
                }
                g.fill(x0, y0, x1, y1, 0x58000000);
            }
        }
    }

    // ================================================================== light source

    private enum Light { LANTERN, TORCH, CRYSTAL, LOUPE_LAMP, CHANDELIER, CANDLES, BRAZIER, COLD_LANTERN, WITCH_CANDLE, ORB }

    /** A light hanging at ({@code x}, {@code y}); {@code wallTop} is where chains are fixed. */
    void paintLight(GuiGraphics g, int x, int y, int wallTop, float t, int seed, boolean lit, boolean calm) {
        float flicker = calm ? 0.5f
            : (Mth.sin(t * 9.1f + seed) * 0.5f + Mth.sin(t * 23.3f + seed * 1.7f) * 0.3f + 0.8f) / 1.6f;
        switch (light) {
            case TORCH -> torch(g, x, y, calm ? 0f : t, seed, lit);
            case LANTERN, COLD_LANTERN -> {
                if (lit) {
                    lightGlow(g, x, y + 3, lightColor, flicker, 14, 26);
                }
                for (int cy = wallTop; cy < y - 2; cy += 2) {
                    g.fill(x, cy, x + 1, cy + 1, 0xFF3A3A3A);
                }
                g.fill(x - 2, y - 2, x + 3, y - 1, 0xFF2A2A2A);
                g.fill(x - 3, y - 1, x + 4, y + 7, 0xFF2E2E2E);
                int inner = lit ? (0xFF000000 | mix(0xFF000000 | lightColor, 0xFFFFFFFF, 0.35f)) : 0xFF3A3530;
                g.fill(x - 2, y, x + 3, y + 6, inner);
                if (lit) {
                    g.fill(x - 1, y + 1, x + 2, y + 5, 0xFF000000 | mix(0xFF000000 | lightColor, 0xFFFFFFFF, 0.7f));
                }
                g.fill(x, y - 1, x + 1, y + 7, 0x80202020);
                g.fill(x - 3, y + 7, x + 4, y + 8, 0xFF2A2A2A);
            }
            case CRYSTAL -> {
                float pulse = calm ? 0.5f : (Mth.sin(t * 2.2f + seed) + 1f) / 2f;
                if (lit) {
                    lightGlow(g, x, y + 2, lightColor, pulse, 12, 24);
                }
                g.fill(x - 3, y + 6, x + 4, y + 8, 0xFF3D3D3D);
                g.fill(x - 1, y + 8, x + 2, y + 11, 0xFF2E2E2E);
                if (lit) {
                    art(g, CRYSTAL_LIGHT, x - 3, y - 6, 1, 0xFFE6FCFF, 0xFF7FE0FF, 0xFF3A9AC0);
                } else {
                    art(g, CRYSTAL_LIGHT, x - 3, y - 6, 1, 0xFF6A7A80, 0xFF4A5A62, 0xFF333C42);
                }
            }
            case LOUPE_LAMP -> {
                // brass work lamp with a magnifying lens swung out on an arm
                int brass = 0xFFB08A3A;
                int brassDark = 0xFF7A5A22;
                if (lit) {
                    lightGlow(g, x, y + 4, lightColor, flicker, 14, 26);
                }
                for (int cy = wallTop; cy < y - 3; cy += 2) {
                    g.fill(x, cy, x + 1, cy + 1, brassDark);
                }
                g.fill(x - 1, y - 3, x + 2, y - 2, brass);
                g.fill(x - 3, y - 2, x + 4, y, brass);
                g.fill(x - 4, y, x + 5, y + 1, brassDark);
                int bulb = lit ? 0xFF000000 | mix(0xFF000000 | lightColor, 0xFFFFFFFF, 0.6f) : 0xFF3A3530;
                g.fill(x - 1, y + 1, x + 2, y + 3, bulb);
                g.fill(x + 4, y + 1, x + 5, y + 5, brassDark);
                g.fill(x + 3, y + 5, x + 8, y + 6, brass);
                g.fill(x + 3, y + 10, x + 8, y + 11, brassDark);
                g.fill(x + 2, y + 6, x + 3, y + 10, brass);
                g.fill(x + 8, y + 6, x + 9, y + 10, brassDark);
                g.fill(x + 3, y + 6, x + 8, y + 10, withAlpha(0xBFE8FF, lit ? 0x70 : 0x38));
                g.fill(x + 4, y + 7, x + 5, y + 8, lit ? 0xD0FFFFFF : 0x60FFFFFF);
            }
            case CHANDELIER -> {
                // small gilt ring with two candles and hanging crystal drops
                int gilt = 0xFFD8B04A;
                int giltDark = 0xFF8A6A2A;
                if (lit) {
                    lightGlow(g, x, y + 1, lightColor, flicker, 14, 28);
                }
                for (int cy = wallTop; cy < y + 3; cy += 2) {
                    g.fill(x, cy, x + 1, cy + 1, giltDark);
                }
                g.fill(x - 7, y + 3, x + 8, y + 4, gilt);
                g.fill(x - 7, y + 4, x + 8, y + 5, giltDark);
                g.fill(x - 1, y + 2, x + 2, y + 3, gilt);
                for (int i = 0; i < 2; i++) {
                    int cx = i == 0 ? x - 6 : x + 6;
                    g.fill(cx - 1, y + 2, cx + 2, y + 3, gilt);
                    g.fill(cx, y - 1, cx + 1, y + 2, 0xFFEDE6D2);
                    if (lit) {
                        float f = calm ? 0.5f : (Mth.sin(t * 10f + i * 2.1f + seed) + 1f) / 2f;
                        g.fill(cx, y - 3, cx + 1, y - 1, 0xFFFFB040);
                        g.fill(cx, y - 4 - Math.round(f), cx + 1, y - 3, 0xFFFFE08A);
                    } else {
                        g.fill(cx, y - 2, cx + 1, y - 1, 0xFF262420);
                    }
                }
                for (int i = -1; i <= 1; i++) {
                    int dx = x + i * 4;
                    int len = i == 0 ? 4 : 2;
                    g.fill(dx, y + 5, dx + 1, y + 5 + len, 0x80E6FCFF);
                    float tw = calm || !lit ? 0f : Mth.sin(t * 3f + i * 1.7f + seed);
                    g.fill(dx, y + 5 + len, dx + 1, y + 6 + len, tw > 0.6f ? 0xFFFFFFFF : 0xFFFF8AB0);
                }
            }
            case CANDLES -> {
                if (lit) {
                    lightGlow(g, x, y, lightColor, flicker, 12, 22);
                }
                g.fill(x - 7, y + 5, x + 8, y + 7, 0xFF5B3E22);
                g.fill(x - 7, y + 5, x + 8, y + 6, 0xFF7A5634);
                g.fill(x - 5, y + 7, x - 4, y + 10, 0xFF3D2A18);
                g.fill(x + 5, y + 7, x + 6, y + 10, 0xFF3D2A18);
                int[] heights = {4, 6, 3};
                for (int i = 0; i < 3; i++) {
                    int cx = x - 5 + i * 5;
                    int top = y + 5 - heights[i];
                    g.fill(cx, top, cx + 2, y + 5, 0xFFEDE6D2);
                    g.fill(cx + 1, top, cx + 2, y + 5, 0xFFC8BEA8);
                    if (lit) {
                        float f = calm ? 0.5f : (Mth.sin(t * 10f + i * 2.1f + seed) + 1f) / 2f;
                        g.fill(cx, top - 3, cx + 2, top, 0xFFFFB040);
                        g.fill(cx + (f > 0.5f ? 0 : 1), top - 4 - Math.round(f), cx + (f > 0.5f ? 1 : 2), top - 3, 0xFFFFE08A);
                    } else {
                        g.fill(cx, top - 1, cx + 1, top, 0xFF262420);
                    }
                }
            }
            case BRAZIER -> {
                if (lit) {
                    lightGlow(g, x, y, lightColor, flicker, 18, 30);
                }
                g.fill(x - 6, y + 2, x + 7, y + 3, 0xFF3A3A3A);
                g.fill(x - 5, y + 3, x + 6, y + 5, 0xFF2E2E2E);
                g.fill(x - 3, y + 5, x + 4, y + 6, 0xFF2E2E2E);
                g.fill(x, y + 6, x + 1, y + 12, 0xFF2A2A2A);
                g.fill(x - 3, y + 11, x + 4, y + 12, 0xFF2A2A2A);
                if (lit) {
                    for (int i = 0; i < 5; i++) {
                        float f = calm ? 0.5f : (Mth.sin(t * (9f + i * 2.3f) + i * 1.9f + seed) + 1f) / 2f;
                        int fh = 2 + Math.round(f * 4f) + (i == 2 ? 2 : 0);
                        int fx = x - 4 + i * 2;
                        g.fill(fx, y + 2 - fh, fx + 2, y + 2, i % 2 == 0 ? 0xFFFF7A20 : 0xFFFFA030);
                        g.fill(fx, y + 2 - fh / 2, fx + 2, y + 2, 0xFFFFD25A);
                    }
                } else {
                    g.fill(x - 4, y + 1, x + 5, y + 2, 0xFF1E1A18);
                }
            }
            case WITCH_CANDLE -> {
                if (lit) {
                    lightGlow(g, x, y - 2, lightColor, flicker, 12, 22);
                }
                art(g, SKULL, x - 3, y + 3, 1, 0xFFE4DCC8, 0xFF1A1414);
                g.fill(x - 1, y - 3, x + 2, y + 3, 0xFF4A2A5E);
                g.fill(x, y - 3, x + 2, y + 3, 0xFF5E3A74);
                g.fill(x - 2, y + 1, x - 1, y + 4, 0xFF4A2A5E);
                if (lit) {
                    float f = calm ? 0.5f : (Mth.sin(t * 8.4f + seed) + 1f) / 2f;
                    g.fill(x - 1, y - 7, x + 2, y - 3, 0xFFB050F0);
                    g.fill(x, y - 8 - Math.round(f), x + 1, y - 4, 0xFF9CFF9C);
                } else {
                    g.fill(x, y - 4, x + 1, y - 3, 0xFF262420);
                }
            }
            case ORB -> {
                float bob = calm ? 0f : Mth.sin(t * 1.7f + seed) * 2f;
                int oy = Math.round(y + bob);
                float pulse = calm ? 0.5f : (Mth.sin(t * 2.6f + seed) + 1f) / 2f;
                if (lit) {
                    lightGlow(g, x, oy, lightColor, pulse, 12, 26);
                }
                g.fill(x - 4, y + 9, x + 5, y + 11, 0xFF3A4446);
                g.fill(x - 2, y + 8, x + 3, y + 9, 0xFF566466);
                int core = lit ? 0xFFD8FFF4 : 0xFF5A6664;
                int shell = lit ? 0xFF48E8C8 : 0xFF3A4A48;
                g.fill(x - 2, oy - 3, x + 3, oy + 4, shell);
                g.fill(x - 3, oy - 2, x + 4, oy + 3, shell);
                g.fill(x - 1, oy - 1, x + 2, oy + 2, core);
                if (lit && !calm) {
                    float a = t * 2.4f + seed;
                    int rx = Math.round(Mth.cos(a) * 6f);
                    int ry = Math.round(Mth.sin(a) * 2f);
                    g.fill(x + rx, oy + ry, x + rx + 1, oy + ry + 1, 0xFFB8FFF0);
                    g.fill(x - rx, oy - ry, x - rx + 1, oy - ry + 1, 0xFFB8FFF0);
                }
            }
        }
    }

    // ================================================================== motif in the free column

    private enum Motif { HERB_RACK, ANTLERS, WHEAT, HORSESHOE, CRYSTALS, MINECART, GEM_TRAY, AMULETS, PANS, MUGS, SWORDS, ARMOR, POTIONS, RUNE_CIRCLE }

    void paintMotif(GuiGraphics g, int cx, int wallTop, int wallBottom, float t, int seed, boolean lit, boolean calm) {
        int s = 2;
        // muted on purpose: decoration must never compete with the perk icons
        float dim = lit ? 0.8f : 0.55f;
        switch (motif) {
            case HERB_RACK -> artCentered(g, HERB_RACK, cx, wallTop + 5, s, dim,
                0xFF6B4A2C, 0xFFB8A27A, 0xFF4E8A3A, 0xFF7FC85A, 0xFFB070D0, 0xFFE8D070);
            case ANTLERS -> artCentered(g, ANTLERS, cx, wallTop + 4, s, dim,
                0xFFE8DCC0, 0xFF6B4A2C, 0xFF452C18, 0xFFB8A888);
            case WHEAT -> {
                artBottom(g, WHEAT, cx - 8, wallBottom, s, dim, 0xFFE8C860, 0xFFB08A30, 0xFF8A5230, 0xFFC8A858);
                artBottom(g, SICKLE, cx + 12, wallBottom - 10, 1, dim, 0xFFC8CED6, 0xFF6B4A2C);
            }
            case HORSESHOE -> {
                artCentered(g, HORSESHOE, cx - 9, wallTop + 6, s, dim, 0xFF9AA0A8, 0xFF5A6068, 0xFF2E2E2E);
                artBottom(g, PAIL, cx + 9, wallBottom, s, dim, 0xFF5A6068, 0xFF8A5A2E, 0xFF3A3A40, 0xFFF4F0E6);
            }
            case CRYSTALS -> {
                float pulse = calm ? 0.5f : (Mth.sin(t * 1.9f + seed) + 1f) / 2f;
                if (lit) {
                    g.fill(cx - 14, wallBottom - 22, cx + 14, wallBottom, withAlpha(0x7FD8FF, 0x14 + Math.round(pulse * 0x14)));
                }
                artBottom(g, CRYSTAL_CLUSTER, cx, wallBottom, s, dim, 0xFFD8FAFF, 0xFF6FD0EC, 0xFF2E7A9A, 0xFF4A4542);
            }
            case MINECART -> {
                g.fill(cx - 26, wallBottom - 2, cx + 26, wallBottom - 1, scaleColor(0xFF8A8A8A, dim));
                artBottom(g, MINECART, cx, wallBottom - 1, s, dim, 0xFF3A3A40, 0xFF6E6E78, 0xFFE8C040, 0xFF1A1A1A);
            }
            case GEM_TRAY -> {
                // a cut stone on a velvet cushion, the jeweler's tweezers beside it
                float pulse = calm ? 0.5f : (Mth.sin(t * 1.6f + seed) + 1f) / 2f;
                int gemBottom = wallBottom - CUSHION.length * s + 3;
                if (lit) {
                    g.fill(cx - 10, gemBottom - 18, cx + 10, gemBottom, withAlpha(0xFF7A9A, 0x10 + Math.round(pulse * 0x14)));
                }
                artBottom(g, CUSHION, cx, wallBottom, s, dim, 0xFF3A0E1C, 0xFF7A1E38, 0xFF5A1428);
                artBottom(g, BIG_GEM, cx, gemBottom, s, dim, 0xFFFFE6EE, 0xFFFF8AA8, 0xFFE04A6A, 0xFFB02A4A, 0xFF6A1430);
                if (lit && !calm && pulse > 0.75f) {
                    g.fill(cx - 4, gemBottom - 14, cx - 3, gemBottom - 11, 0xFFFFFFFF);
                    g.fill(cx - 5, gemBottom - 13, cx - 2, gemBottom - 12, 0xFFFFFFFF);
                }
                artBottom(g, TWEEZERS, cx + 17, wallBottom - 1, 1, dim, 0xFFC8CED6, 0xFF7A828C);
            }
            case AMULETS -> {
                // a necklace on two hooks with a pendant, and a ring on its stand below
                int top = wallTop + 5;
                int depth = Math.min(10, (wallBottom - wallTop) / 3);
                int gilt = scaleColor(0xFFD8B04A, dim);
                int giltDark = scaleColor(0xFF8A6A2A, dim);
                g.fill(cx - 12, top - 1, cx - 10, top + 1, giltDark);
                g.fill(cx + 11, top - 1, cx + 13, top + 1, giltDark);
                for (int k = -10; k <= 10; k++) {
                    float f = k / 10f;
                    int py = top + Math.round((1f - f * f) * depth);
                    g.fill(cx + k, py, cx + k + 1, py + 1, (k & 1) == 0 ? gilt : giltDark);
                }
                float pulse = calm ? 0.5f : (Mth.sin(t * 2f + seed) + 1f) / 2f;
                int pendant = top + depth + 1;
                if (lit) {
                    g.fill(cx - 4, pendant, cx + 5, pendant + 8, withAlpha(0x7AB8FF, 0x10 + Math.round(pulse * 0x18)));
                }
                artCentered(g, AMULET, cx, pendant, 1, dim, 0xFFD8B04A, 0xFF8A6A2A, 0xFF8AC0FF, 0xFF2E5AA0);
                artBottom(g, RING_STAND, cx + 14, wallBottom, 1, dim, 0xFFD8B04A, 0xFFE04A6A, 0xFF5A1428);
            }
            case PANS -> {
                int y = wallTop + 5;
                g.fill(cx - 17, y, cx + 17, y + 2, scaleColor(0xFF3A3A3A, dim));
                g.fill(cx - 18, y - 1, cx - 16, y + 3, scaleColor(0xFF2A2A2A, dim));
                g.fill(cx + 16, y - 1, cx + 18, y + 3, scaleColor(0xFF2A2A2A, dim));
                float sway = calm ? 0f : Mth.sin(t * 1.3f + seed) * 0.6f;
                artCentered(g, PAN, cx - 11 + Math.round(sway), y + 2, 1, dim, 0xFF2E2E2E, 0xFF5A5A5A, 0xFF6B4A2C);
                artCentered(g, POT, cx + 1, y + 2, 1, dim, 0xFFC87A3A, 0xFF8A4A20, 0xFF2E2E2E);
                artCentered(g, LADLE, cx + 12 - Math.round(sway), y + 2, 1, dim, 0xFF9AA0A8, 0xFF5A6068);
            }
            case MUGS -> {
                int y = wallTop + (wallBottom - wallTop) / 2 - 4;
                for (int i = -1; i <= 1; i++) {
                    art(g, MUG, cx + i * 10 - 3, y - 5, 1, scaleColor(0xFFF4EEDC, dim), scaleColor(0xFF8A5A2E, dim),
                        scaleColor(0xFF5A3A1A, dim));
                }
                g.fill(cx - 17, y, cx + 17, y + 2, scaleColor(0xFF6B4426, dim));
                g.fill(cx - 17, y, cx + 17, y + 1, scaleColor(0xFF8A5E36, dim));
                g.fill(cx - 14, y + 2, cx - 13, y + 5, scaleColor(0xFF3D2A18, dim));
                g.fill(cx + 13, y + 2, cx + 14, y + 5, scaleColor(0xFF3D2A18, dim));
                artCentered(g, BARREL_TAP, cx, wallBottom - 13, 1, dim, 0xFF7A5230, 0xFF452C18, 0xFF8A8A8A);
            }
            case SWORDS -> {
                int y = wallTop + 4;
                int len = Math.min(22, wallBottom - wallTop - 10);
                int blade = scaleColor(0xFFD0D6DE, dim);
                int edge = scaleColor(0xFF8A929C, dim);
                for (int i = 0; i < len; i++) {
                    g.fill(cx - len / 2 + i, y + i, cx - len / 2 + i + 2, y + i + 2, blade);
                    g.fill(cx + len / 2 - i - 2, y + i, cx + len / 2 - i, y + i + 2, blade);
                    g.fill(cx - len / 2 + i + 2, y + i + 1, cx - len / 2 + i + 3, y + i + 2, edge);
                }
                int hy = y + len - 2;
                g.fill(cx - len / 2 + len - 5, hy - 2, cx - len / 2 + len + 1, hy - 1, scaleColor(0xFFC8A040, dim));
                g.fill(cx + len / 2 - len - 1, hy - 2, cx + len / 2 - len + 5, hy - 1, scaleColor(0xFFC8A040, dim));
                artCentered(g, SHIELD, cx, y + len / 2 - 6, 1, dim, 0xFF2E2E2E, 0xFFB03A30, 0xFFE8C860);
            }
            case ARMOR -> artBottom(g, ARMOR_STAND, cx, wallBottom, s, dim, 0xFFC8D0DA, 0xFF7A8492, 0xFF6B4A2C, 0xFF1E2228);
            case POTIONS -> {
                int y = wallTop + (wallBottom - wallTop) / 2 - 2;
                int[] liquids = {0xFFD04A4A, 0xFF5AA0E8, 0xFF7CE070, 0xFFC870FF};
                for (int i = 0; i < 4; i++) {
                    int bx = cx - 15 + i * 8;
                    int liquid = liquids[(i + seed) & 3];
                    art(g, BOTTLE, bx, y - 8, 1, scaleColor(0xFFDCE8F0, dim), scaleColor(liquid, dim), scaleColor(0xFF8A5E36, dim));
                    if (lit && !calm) {
                        float phase = (t * 0.9f + i * 0.37f) % 1f;
                        int by = y - 8 - Math.round(phase * 8f);
                        g.fill(bx + 2, by, bx + 3, by + 1, withAlpha(liquid & 0xFFFFFF, Math.round(200 * (1f - phase))));
                    }
                }
                g.fill(cx - 18, y, cx + 18, y + 2, scaleColor(0xFF4A2E1A, dim));
                g.fill(cx - 18, y, cx + 18, y + 1, scaleColor(0xFF6B4426, dim));
                artBottom(g, CAULDRON_SMALL, cx, wallBottom, 1, dim, 0xFF3A3A40, 0xFF5E5E68, 0xFF7CE070);
            }
            case RUNE_CIRCLE -> {
                int cy = wallTop + (wallBottom - wallTop) / 2 - 2;
                int r = Math.min(12, (wallBottom - wallTop) / 2 - 4);
                float rot = calm ? 0f : t * 0.6f;
                float pulse = calm ? 0.6f : (Mth.sin(t * 2f + seed) + 1f) / 2f;
                int a = lit ? 0x70 + Math.round(pulse * 0x70) : 0x40;
                int c = withAlpha(0x48E8C8, a);
                for (int i = 0; i < 28; i++) {
                    float ang = i / 28f * Mth.TWO_PI;
                    int px = cx + Math.round(Mth.cos(ang) * r);
                    int py = cy + Math.round(Mth.sin(ang) * r);
                    g.fill(px, py, px + 1, py + 1, c);
                }
                for (int i = 0; i < 3; i++) {
                    float a0 = rot + i / 3f * Mth.TWO_PI;
                    float a1 = rot + (i + 1) / 3f * Mth.TWO_PI;
                    int x0 = cx + Math.round(Mth.cos(a0) * r);
                    int y0 = cy + Math.round(Mth.sin(a0) * r);
                    int x1 = cx + Math.round(Mth.cos(a1) * r);
                    int y1 = cy + Math.round(Mth.sin(a1) * r);
                    for (int k = 0; k <= 12; k++) {
                        int lx = x0 + (x1 - x0) * k / 12;
                        int ly = y0 + (y1 - y0) * k / 12;
                        g.fill(lx, ly, lx + 1, ly + 1, c);
                    }
                    art(g, GLYPHS[i], x0 - 1, y0 - 2, 1, withAlpha(0xB8FFF0, a));
                }
                g.fill(cx - 1, cy - 1, cx + 2, cy + 2, withAlpha(0xD8FFF4, a));
            }
        }
    }

    private static void artCentered(GuiGraphics g, String[] rows, int cx, int top, int scale, float dim, int... colors) {
        art(g, rows, cx - artWidth(rows) * scale / 2, top, scale, dimmed(colors, dim));
    }

    private static void artBottom(GuiGraphics g, String[] rows, int cx, int bottom, int scale, float dim, int... colors) {
        art(g, rows, cx - artWidth(rows) * scale / 2, bottom - rows.length * scale, scale, dimmed(colors, dim));
    }

    private static int[] dimmed(int[] colors, float dim) {
        if (dim >= 1f) {
            return colors;
        }
        int[] out = new int[colors.length];
        for (int i = 0; i < colors.length; i++) {
            out[i] = scaleColor(colors[i], dim);
        }
        return out;
    }

    // ================================================================== particles

    private enum Particle { LEAVES, FIREFLIES, CHAFF, FEATHERS, GLINTS, DRIPS, PRISM, GOLD_DUST, STEAM, NOTES, EMBERS, SILVER, BUBBLES, MOTES }

    /** Ambient particles inside one wing of one floor. {@code alpha} 0..1 dims them (locked / foreign wing). */
    void paintParticles(GuiGraphics g, int x0, int y0, int x1, int y1, float t, int seed, float alpha) {
        int w = Math.max(1, x1 - x0);
        int h = Math.max(1, y1 - y0);
        int count = 7;
        for (int i = 0; i < count; i++) {
            int hh = hash(seed, i, 77);
            float speed = 0.12f + ((hh >>> 3) % 100) / 600f;
            float phase = (t * speed + (hh % 1000) / 1000f) % 1f;
            float life = Mth.sin(phase * Mth.PI);
            int baseX = x0 + (hh >>> 6) % w;
            int baseY = y0 + (hh >>> 12) % h;
            int c = particleColor;
            switch (particle) {
                case LEAVES -> {
                    int x = baseX + Math.round(Mth.sin(t * 1.5f + i) * 5f);
                    int y = y0 + Math.round(phase * h);
                    int leaf = (i & 1) == 0 ? c : 0xC8A040;
                    g.fill(x, y, x + 2, y + 1, withAlpha(leaf, a(alpha, life, 220)));
                    g.fill(x + ((int) (t * 2 + i) % 2), y + 1, x + 1 + ((int) (t * 2 + i) % 2), y + 2, withAlpha(leaf, a(alpha, life, 160)));
                }
                case FIREFLIES -> {
                    int x = baseX + Math.round(Mth.sin(t * 0.6f + i * 2.1f) * 9f);
                    int y = baseY + Math.round(Mth.cos(t * 0.5f + i * 1.3f) * 5f);
                    float blink = Math.max(0f, Mth.sin(t * 2.2f + i * 1.7f));
                    g.fill(x - 1, y - 1, x + 2, y + 2, withAlpha(c, a(alpha, blink, 50)));
                    g.fill(x, y, x + 1, y + 1, withAlpha(c, a(alpha, blink, 255)));
                }
                case CHAFF -> {
                    int x = baseX + Math.round(phase * 14f) + Math.round(Mth.sin(t * 2f + i) * 2f);
                    int y = y0 + Math.round(phase * h);
                    g.fill(x, y, x + 1, y + 1, withAlpha(c, a(alpha, life, 230)));
                }
                case FEATHERS -> {
                    float sway = Mth.sin(t * 1.2f + i * 1.9f);
                    int x = baseX + Math.round(sway * 8f);
                    int y = y0 + Math.round(phase * h);
                    if (Math.abs(sway) > 0.5f) {
                        g.fill(x, y, x + 3, y + 1, withAlpha(c, a(alpha, life, 230)));
                    } else {
                        g.fill(x, y, x + 2, y + 1, withAlpha(c, a(alpha, life, 230)));
                        g.fill(x + 1, y + 1, x + 3, y + 2, withAlpha(c, a(alpha, life, 180)));
                    }
                }
                case GLINTS -> {
                    float tw = Mth.sin(t * (1.3f + (hh & 7) * 0.2f) + i * 2.3f);
                    if (tw > 0.55f) {
                        float k = (tw - 0.55f) / 0.45f;
                        int ca = a(alpha, k, 255);
                        g.fill(baseX - 1, baseY, baseX + 2, baseY + 1, withAlpha(c, ca));
                        g.fill(baseX, baseY - 1, baseX + 1, baseY + 2, withAlpha(c, ca));
                        if (k > 0.7f) {
                            g.fill(baseX - 2, baseY, baseX + 3, baseY + 1, withAlpha(c, ca / 2));
                            g.fill(baseX, baseY - 2, baseX + 1, baseY + 3, withAlpha(c, ca / 2));
                        }
                    }
                }
                case DRIPS -> {
                    int x = baseX;
                    if (phase < 0.55f) {
                        int size = phase > 0.3f ? 2 : 1;
                        g.fill(x, y0 + 5, x + 1, y0 + 5 + size, withAlpha(c, a(alpha, 1f, 200)));
                    } else {
                        float f = (phase - 0.55f) / 0.45f;
                        int y = y0 + 5 + Math.round(f * f * (h - 6));
                        g.fill(x, y, x + 1, y + 2, withAlpha(c, a(alpha, 1f - f * 0.5f, 220)));
                    }
                }
                case PRISM -> {
                    // light split by a cut stone: a white point with a colour fringe that keeps changing
                    float tw = Mth.sin(t * (1.1f + (hh & 7) * 0.15f) + i * 2.1f);
                    if (tw > 0.45f) {
                        float k = (tw - 0.45f) / 0.55f;
                        int fringe = PRISM_HUES[Math.floorMod(i + (int) (t * 0.7f), PRISM_HUES.length)];
                        if (i == 0) {
                            fringe = c;
                        }
                        int ca = a(alpha, k, 240);
                        g.fill(baseX, baseY, baseX + 1, baseY + 1, withAlpha(0xFFFFFF, ca));
                        g.fill(baseX - 1, baseY, baseX, baseY + 1, withAlpha(fringe, ca * 2 / 3));
                        g.fill(baseX + 1, baseY, baseX + 2, baseY + 1, withAlpha(fringe, ca * 2 / 3));
                        g.fill(baseX, baseY - 1, baseX + 1, baseY, withAlpha(fringe, ca / 2));
                        g.fill(baseX, baseY + 1, baseX + 1, baseY + 2, withAlpha(fringe, ca / 2));
                    }
                }
                case GOLD_DUST -> {
                    int x = baseX + Math.round(Mth.sin(t * 0.8f + i * 1.7f) * 3f);
                    int y = y0 + Math.round(phase * h);
                    float tw = (Mth.sin(t * 5f + i * 2.3f) + 1f) / 2f;
                    int da = a(alpha, life * (0.4f + 0.6f * tw), 240);
                    g.fill(x, y, x + 1, y + 1, withAlpha(c, da));
                    if (tw > 0.85f) {
                        g.fill(x - 1, y, x, y + 1, withAlpha(c, da / 3));
                        g.fill(x + 1, y, x + 2, y + 1, withAlpha(c, da / 3));
                    }
                }
                case STEAM -> {
                    int x = baseX + Math.round(Mth.sin(t * 1.1f + i) * 3f);
                    int y = y1 - Math.round(phase * h * 0.9f);
                    int size = 1 + Math.round(phase * 3f);
                    g.fill(x, y, x + size, y + size, withAlpha(c, a(alpha, 1f - phase, 90)));
                }
                case NOTES -> {
                    int x = baseX + Math.round(Mth.sin(t * 1.4f + i) * 4f);
                    int y = y1 - 4 - Math.round(phase * h * 0.85f);
                    art(g, (i & 1) == 0 ? NOTE : NOTE2, x, y, 1, withAlpha(c, a(alpha, life, 230)));
                }
                case EMBERS -> {
                    float fast = (t * speed * 3f + (hh % 1000) / 1000f) % 1f;
                    int x = baseX + Math.round(Mth.sin(t * 3f + i * 2.4f) * 3f);
                    int y = y1 - Math.round(fast * h);
                    int ember = fast < 0.5f ? 0xFFD25A : c;
                    g.fill(x, y, x + 1, y + 1, withAlpha(ember, a(alpha, 1f - fast, 255)));
                }
                case SILVER -> {
                    int x = x0 + Math.floorMod(Math.round(baseX - x0 + t * (3f + i)), w);
                    int y = baseY + Math.round(Mth.sin(t * 0.8f + i) * 3f);
                    float tw = (Mth.sin(t * 3f + i * 1.9f) + 1f) / 2f;
                    g.fill(x, y, x + 1, y + 1, withAlpha(c, a(alpha, 0.3f + 0.7f * tw, 220)));
                }
                case BUBBLES -> {
                    int x = baseX + Math.round(Mth.sin(t * 2f + i * 1.3f) * 2f);
                    int y = y1 - 3 - Math.round(phase * h * 0.9f);
                    int bc = (i % 3 == 0) ? 0x7CE070 : c;
                    int ba = a(alpha, life, 210);
                    g.fill(x, y - 1, x + 2, y, withAlpha(bc, ba));
                    g.fill(x - 1, y, x, y + 2, withAlpha(bc, ba));
                    g.fill(x + 2, y, x + 3, y + 2, withAlpha(bc, ba));
                    g.fill(x, y + 2, x + 2, y + 3, withAlpha(bc, ba));
                    g.fill(x, y, x + 1, y + 1, withAlpha(0xFFFFFF, ba / 2));
                }
                case MOTES -> {
                    float ang = t * 0.9f + i * (Mth.TWO_PI / count);
                    float rad = 6f + phase * Math.min(w, h) * 0.4f;
                    int cx = (x0 + x1) / 2;
                    int cy = (y0 + y1) / 2;
                    int x = cx + Math.round(Mth.cos(ang) * rad);
                    int y = cy + Math.round(Mth.sin(ang) * rad * 0.6f);
                    int ma = a(alpha, 1f - phase, 230);
                    g.fill(x, y, x + 1, y + 1, withAlpha(c, ma));
                    int tx = cx + Math.round(Mth.cos(ang - 0.25f) * rad);
                    int ty = cy + Math.round(Mth.sin(ang - 0.25f) * rad * 0.6f);
                    g.fill(tx, ty, tx + 1, ty + 1, withAlpha(c, ma / 3));
                }
            }
        }
    }

    private static int a(float alpha, float k, int max) {
        return Math.max(0, Math.min(255, Math.round(max * alpha * clamp01(k))));
    }

    // ================================================================== pixel art

    private static final String[] CRYSTAL_SMALL = {
        ".1.",
        "121",
        "123",
        "123",
        ".3.",
    };
    private static final String[] CRYSTAL_LIGHT = {
        "...1...",
        "..121..",
        "..122..",
        ".1123..",
        ".1223..",
        ".1223..",
        "..23...",
        "..33...",
    };
    private static final String[] SKULL = {
        ".111.",
        "11111",
        "12121",
        "11111",
        ".1.1.",
    };
    private static final String[][] GLYPHS = {
        {"1.1", "111", ".1.", ".1.", "1.1"},
        {"111", "1..", "111", "..1", "11."},
        {".1.", "1.1", ".1.", "111", ".1."},
        {"1..", "11.", "1.1", "11.", "1.."},
        {"111", ".1.", "1.1", ".1.", "111"},
        {"..1", ".11", "1.1", ".11", "..1"},
    };
    private static final String[] HERB_RACK = {
        "11111111111111",
        ".2....2....2..",
        ".2....2....2..",
        "343..353..343.",
        "434..535..434.",
        "343..353..363.",
        "434..434..434.",
        ".4....3....4..",
        ".3....4....3..",
    };
    private static final String[] ANTLERS = {
        "1.1........1.1",
        "1.1.1....1.1.1",
        ".111......111.",
        "..11......11..",
        "...11....11...",
        "....111111....",
        ".....4444.....",
        "....224422....",
        "....222222....",
        "....233332....",
        ".....2222.....",
    };
    private static final String[] WHEAT = {
        "1..1.1..1",
        "11.121.11",
        ".1121211.",
        "..12121..",
        "...444...",
        "..33333..",
        "...444...",
        "..44.44..",
        ".44...44.",
        "44.....44",
    };
    private static final String[] SICKLE = {
        "..111..",
        ".1...1.",
        "1.....1",
        "......1",
        ".....1.",
        "....2..",
        "...2...",
        "..2....",
    };
    private static final String[] HORSESHOE = {
        "11....11",
        "12....21",
        "12....21",
        "13....31",
        ".12..21.",
        "..1221..",
        "...11...",
    };
    private static final String[] PAIL = {
        ".1111.",
        "1....1",
        "244442",
        "222222",
        "333333",
        ".2222.",
        ".3333.",
    };
    private static final String[] CRYSTAL_CLUSTER = {
        "....1.......",
        "...121...1..",
        "...122..121.",
        ".1.122..122.",
        "121123.1123.",
        "1223123.1223",
        "122312231223",
        "444444444444",
    };
    /** Light, body and shadow of the stones the jeweler halls show off: ruby, sapphire, emerald, topaz, amethyst. */
    private static final int[][] GEMS = {
        {0xFFFFB8C8, 0xFFE04A6A, 0xFF8A1A3A},
        {0xFFC8E0FF, 0xFF4A7AE0, 0xFF1E2E8A},
        {0xFFC8FFD8, 0xFF3AC070, 0xFF1A6A3A},
        {0xFFFFF0B8, 0xFFE8B83A, 0xFF8A5A1A},
        {0xFFF0D8FF, 0xFFB070E0, 0xFF5A2A8A},
    };
    private static final int[] PRISM_HUES = {0xFF6A8A, 0x7AB8FF, 0x7CE0A0, 0xFFD870, 0xC890FF};
    private static final String[] GEM_SMALL = {
        "..1..",
        ".122.",
        "12223",
        ".223.",
        "..3..",
    };
    private static final String[] BIG_GEM = {
        "..11112..",
        ".1222233.",
        "122223334",
        "333333444",
        ".3334445.",
        "..34445..",
        "...345...",
        "....5....",
    };
    private static final String[] CUSHION = {
        ".22222222222.",
        "2222222222222",
        "1222222222221",
        "1333333333331",
        ".11111111111.",
    };
    private static final String[] TWEEZERS = {
        "1.1",
        "1.1",
        "1.1",
        "1.1",
        ".1.",
        ".2.",
        ".2.",
        ".2.",
    };
    private static final String[] AMULET = {
        "..1..",
        ".1.1.",
        ".111.",
        "12221",
        "23442",
        "24442",
        "12421",
        ".121.",
        "..1..",
    };
    private static final String[] RING_STAND = {
        "..2..",
        ".121.",
        "1...1",
        "1...1",
        ".111.",
        "..3..",
        ".333.",
        "33333",
    };
    private static final String[] MINECART = {
        "...33.3.33....",
        "..3333333333..",
        "11111111111111",
        "12222222222221",
        "12222222222221",
        ".122222222221.",
        "..44......44..",
        "..44......44..",
    };
    private static final String[] PAN = {
        ".3.",
        ".3.",
        ".3.",
        "222",
        "111",
        "111",
        ".1.",
    };
    private static final String[] POT = {
        "..3..",
        ".3.3.",
        "11111",
        "12221",
        "12221",
        ".222.",
    };
    private static final String[] LADLE = {
        "2",
        "2",
        "2",
        "2",
        "2",
        "11.",
        "111",
    };
    private static final String[] MUG = {
        "111..",
        "2222.",
        "22223",
        "222.3",
        "22223",
        "2222.",
    };
    private static final String[] BARREL_TAP = {
        ".111111.",
        "12222221",
        "11111111",
        "12222221",
        "122222213",
        "11111111.",
        "12222221",
        ".111111.",
    };
    private static final String[] SHIELD = {
        "1111111",
        "1222221",
        "1232321",
        "1223221",
        "1232321",
        ".12221.",
        "..121..",
        "...1...",
    };
    private static final String[] ARMOR_STAND = {
        "...1111...",
        "..122221..",
        "..144441..",
        "..122221..",
        "...1221...",
        "1111111111",
        "1222222221",
        ".12222221.",
        ".12222221.",
        "..122221..",
        "..111111..",
        "....33....",
        "....33....",
        "..333333..",
    };
    private static final String[] BOTTLE = {
        ".3.",
        ".1.",
        "1.1",
        "121",
        "222",
        "121",
        "111",
    };
    private static final String[] CAULDRON_SMALL = {
        "13333331",
        "12222221",
        "12222221",
        ".122221.",
        ".1....1.",
    };
    private static final String[] NOTE = {
        ".11",
        ".1.",
        ".1.",
        "11.",
        "11.",
    };
    private static final String[] NOTE2 = {
        ".1111",
        ".1..1",
        ".1..1",
        "11.11",
        "11.11",
    };
}
