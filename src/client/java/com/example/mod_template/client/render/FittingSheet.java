package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.client.smith.ForgePixels;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * Dev only ({@code -PfitSheet}): once in a world, draws every forged piece as the forge sees it, side by side: the
 * forged blade, the bare blade out of the quench, its first fitting on, all but the last on, and the finished piece. Sheets
 * go to {@code run/screenshots/fit_sheet_N.png}.
 */
public final class FittingSheet {

    private static final int CELL = 48;
    private static final int PER_ROW = 5;
    private static final int ROWS = 14;
    private static int ticks;

    private FittingSheet() {
    }

    public static void register() {
        if (!Boolean.getBoolean("mod_template.fitSheet")) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(FittingSheet::tick);
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || ticks < 0 || ++ticks < 100) {
            return;
        }
        ticks = -1;
        List<ForgingRecipe> all = ForgingRecipes.CLIENT.all();
        int blocks = (all.size() + PER_ROW * ROWS - 1) / (PER_ROW * ROWS);
        try {
            Path dir = mc.gameDirectory.toPath().resolve("screenshots");
            Files.createDirectories(dir);
            for (int sheet = 0; sheet < blocks; sheet++) {
                BufferedImage img = new BufferedImage(PER_ROW * (CELL * 5 + 12), ROWS * (CELL + 6), BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < img.getHeight(); y++) {
                    for (int x = 0; x < img.getWidth(); x++) {
                        img.setRGB(x, y, 0xFF5A6470);
                    }
                }
                for (int k = 0; k < PER_ROW * ROWS; k++) {
                    int idx = sheet * PER_ROW * ROWS + k;
                    if (idx >= all.size()) {
                        break;
                    }
                    ForgingRecipe r = all.get(idx);
                    int ox = (k % PER_ROW) * (CELL * 5 + 12);
                    int oy = (k / PER_ROW) * (CELL + 6);
                    drawRecipe(img, r, ox, oy);
                }
                javax.imageio.ImageIO.write(img, "png", dir.resolve("fit_sheet_" + sheet + ".png").toFile());
            }
            ModTemplate.LOGGER.info("Fitting sheet done: {} pieces", all.size());
        } catch (Exception e) {
            ModTemplate.LOGGER.warn("Fitting sheet failed", e);
        }
    }

    /** {@code n} of the fittings on, grips first. */
    private static int[] split(int[] units, int n) {
        int g = Math.min(n, units[1]);
        return new int[] {g, units[1], Math.min(units[3], n - g), units[3]};
    }

    private static void drawRecipe(BufferedImage img, ForgingRecipe r, int ox, int oy) {
        ForgePixels.Picture pic = ForgePixels.picture(r.result());
        if (pic == null) {
            return;
        }
        ForgePixels.Forming forming = ForgePixels.forming(r.result(), r.strikes());
        int[] units = new int[4];
        for (ForgingRecipe.Part p : ForgingRecipes.CLIENT.fittings(r)) {
            units[p.grip() ? 1 : 3] += p.count();
        }
        ForgePixels.Fitting fit = ForgePixels.fitting(r.result(), units[1] > 0, units[3] > 0, "armor".equals(r.kind()));
        int[][] states = {
            {0, units[1], 0, units[3]},
            {units[1] / 2, units[1], (units[3] + 1) / 2, units[3]},
            {units[1], units[1], units[3], units[3]},
        };
        if (units[1] + units[3] >= 2) {
            // more than one fitting: the first one on, then all but the last, so every column is a step further
            int total = units[1] + units[3];
            states[1] = split(units, 1);
            states[2] = split(units, total - 1);
        }
        int n = pic.w() * pic.h();
        int metal = ForgePixels.barColour(r.metal());
        int[][] cells = new int[5][n];
        for (int i = 0; i < n; i++) {
            // the forged blade: all its metal, beaten
            cells[0][i] = forming == null ? 0 : ForgePixels.formedMetal(forming, metal, i);
            cells[4][i] = pic.solid(i % pic.w(), i / pic.w()) ? pic.argb()[i] & 0xFFFFFF : 0; // whole: the finished piece
            for (int s = 0; s < 3; s++) {
                cells[s + 1][i] = fit == null || (units[1] + units[3]) == 0 ? cells[4][i]
                    : ForgePixels.bareColour(pic, forming, metal, fit, fit.revealed(states[s]), i);
            }
        }
        for (int c = 0; c < 5; c++) {
            for (int y = 0; y < CELL; y++) {
                for (int x = 0; x < CELL; x++) {
                    int px = x * pic.size() / CELL;
                    int py = y * pic.size() / CELL;
                    int col = px < pic.w() && py < pic.h() ? cells[c][py * pic.w() + px] : 0;
                    if (col != 0) {
                        img.setRGB(ox + c * CELL + x, oy + y, 0xFF000000 | col);
                    }
                }
            }
        }
        String id = BuiltInRegistries.ITEM.getKey(r.result()).getPath();
        ModTemplate.LOGGER.info("Fitting sheet: {} grips {} rest {}", id, units[1], units[3]);
    }
}
