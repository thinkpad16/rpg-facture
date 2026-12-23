package com.example.mod_template.client.jeweler;

import com.example.mod_template.client.smith.ForgeUi;
import com.example.mod_template.net.JewelcraftPayloads;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import com.example.mod_template.unlock.Unlocks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * The jeweler's catalog at the workbench: wands, staves, instruments, rings, and necklaces sorted ready-first,
 * rendered on a gilded velvet-and-brass plaque with live ingredient counts, hover tooltips, and a footer quick-guide.
 */
public final class JewelcraftScreen extends Screen {

    private static final String[] TABS = {"all", "wand", "staff", "instrument", "ring", "necklace", "crown"};
    private static final int COLS = 8;
    private static final int ROWS = 5;
    private static final int CELL = 23;
    private static final int W = 374;
    private static final int H = 234;

    private final BlockPos table;
    private int tab;
    private int page;
    private ForgingRecipe selected;
    private List<ForgingRecipe> shown = List.of();
    private int readyCount;

    private int buttonX;
    private int buttonY;
    private int buttonW;

    public JewelcraftScreen(BlockPos table) {
        super(Component.translatable("screen.mod_template.jewelcraft.title"));
        this.table = table;
    }

    @Override
    protected void init() {
        refresh();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int level() {
        return Unlocks.effectiveLevel(minecraft.player, Profession.JEWELER);
    }

    private boolean creative() {
        return minecraft.player != null && minecraft.player.getAbilities().instabuild;
    }

    /** 0 ready, 1 missing something, 2 locked by level. */
    private int status(ForgingRecipe r) {
        if (!creative() && level() < r.level()) {
            return 2;
        }
        return creative() || ForgingRecipes.missing(r, carried(minecraft.player)).isEmpty() ? 0 : 1;
    }

    static List<ItemStack> carried(Player p) {
        List<ItemStack> out = new ArrayList<>();
        if (p == null) {
            return out;
        }
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.isEmpty()) {
                out.add(s.copy());
            }
        }
        return out;
    }

    private void refresh() {
        List<ForgingRecipe> list = new ArrayList<>();
        int ready = 0;
        for (ForgingRecipe r : ForgingRecipes.JEWEL_CLIENT.all()) {
            if (tab == 0 || r.kind().equals(TABS[tab])) {
                list.add(r);
                if (status(r) == 0) {
                    ready++;
                }
            }
        }
        list.sort(Comparator.comparingInt(this::status).thenComparingInt(ForgingRecipe::level)
            .thenComparing(r -> r.result().getDescriptionId()));
        shown = list;
        readyCount = ready;
        page = Math.min(page, Math.max(0, (shown.size() - 1) / (COLS * ROWS)));
        if (selected == null || !shown.contains(selected)) {
            selected = shown.isEmpty() ? null : shown.get(0);
        }
    }

    private int x0() {
        return (width - W) / 2;
    }

    private int y0() {
        return (height - H) / 2;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0xA80C0810);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int x0 = x0();
        int y0 = y0();

        // Main royal amethyst & brass plaque
        ForgeUi.drawPlaque(g, x0, y0, W, H, ForgeUi.PlaqueTheme.AMETHYST_GILDED, 0);

        // Header bar: level pill (left), title (center), ready pill (right)
        Component lvlPill = Component.translatable("screen.mod_template.jewelcraft.level", level());
        ForgeUi.drawPill(g, font, x0 + 8, y0 + 6, lvlPill, 0xC02A1840, 0xFFB878F8, 0xFFEAD4FF);
        g.drawCenteredString(font, title, x0 + W / 2, y0 + 8, 0xFFFFE49E);
        Component readyPill = Component.translatable("screen.mod_template.jewelcraft.ready_count", readyCount, shown.size());
        int rpw = ForgeUi.pillWidth(font, readyPill);
        ForgeUi.drawPill(g, font, x0 + W - 8 - rpw, y0 + 6, readyPill,
            readyCount > 0 ? 0xC0183A22 : 0xB0281E2C,
            readyCount > 0 ? ForgeUi.COL_GREEN : 0xFF70588A,
            readyCount > 0 ? ForgeUi.COL_GREEN : ForgeUi.COL_MUTED);

        ForgeUi.drawDivider(g, x0 + 6, y0 + 21, W - 12, ForgeUi.PlaqueTheme.AMETHYST_GILDED);

        // Category tab pills
        int tx = x0 + 8;
        int ty = y0 + 25;
        for (int i = 0; i < TABS.length; i++) {
            Component name = Component.translatable("screen.mod_template.jewelcraft.tab." + TABS[i]);
            int tw = font.width(name) + 10;
            boolean on = i == tab;
            boolean hover = mouseX >= tx && mouseX < tx + tw && mouseY >= ty && mouseY < ty + 14;
            int bg = on ? 0xFF5A3488 : hover ? 0xFF3E265C : 0xFF221632;
            int rim = on ? ForgeUi.COL_GOLD : hover ? 0xFFB880F8 : 0xFF5A3E78;
            int txt = on ? 0xFFFFF0B8 : hover ? 0xFFFFFFFF : 0xFFC2B4D4;
            g.fill(tx, ty, tx + tw, ty + 14, bg);
            g.fill(tx, ty, tx + tw, ty + 1, rim);
            g.fill(tx, ty + 13, tx + tw, ty + 14, rim);
            g.fill(tx, ty + 1, tx + 1, ty + 13, rim);
            g.fill(tx + tw - 1, ty + 1, tx + tw, ty + 13, rim);
            if (on) {
                g.fill(tx + 1, ty + 1, tx + tw - 1, ty + 2, 0x35FFFFFF);
            }
            g.drawString(font, name, tx + 5, ty + 3, txt, on);
            tx += tw + 3;
        }

        // Left grid tray
        int gx = x0 + 10;
        int gy = y0 + 44;
        int gridW = COLS * CELL + 4;
        int gridH = ROWS * CELL + 4;
        g.fill(gx - 3, gy - 3, gx + gridW - 1, gy + gridH - 1, 0xFF140D1C);
        g.fill(gx - 3, gy - 3, gx + gridW - 1, gy - 2, 0xFF6A488C);
        g.fill(gx - 3, gy + gridH - 2, gx + gridW - 1, gy + gridH - 1, 0xFF6A488C);
        g.fill(gx - 3, gy - 2, gx - 2, gy + gridH - 2, 0xFF6A488C);
        g.fill(gx + gridW - 2, gy - 2, gx + gridW - 1, gy + gridH - 2, 0xFF6A488C);

        int per = COLS * ROWS;
        ItemStack hoverTip = ItemStack.EMPTY;
        for (int i = 0; i < per; i++) {
            int idx = page * per + i;
            if (idx >= shown.size()) {
                break;
            }
            ForgingRecipe r = shown.get(idx);
            int cx = gx + (i % COLS) * CELL;
            int cy = gy + (i / COLS) * CELL;
            int st = status(r);
            boolean sel = r == selected;
            boolean hov = mouseX >= cx && mouseX < cx + 21 && mouseY >= cy && mouseY < cy + 21;

            int bg = st == 0 ? 0xFF1E3E28 : st == 1 ? 0xFF281E34 : 0xFF361A20;
            int rim = sel ? ForgeUi.COL_GOLD : hov ? 0xFFD8A8FF : st == 0 ? 0xFF52B864 : st == 1 ? 0xFF543C6E : 0xFF883C44;
            if (sel) {
                g.fill(cx - 1, cy - 1, cx + 22, cy + 22, ForgeUi.COL_GOLD);
            }
            g.fill(cx, cy, cx + 21, cy + 21, rim);
            g.fill(cx + 1, cy + 1, cx + 20, cy + 20, bg);
            ItemStack res = new ItemStack(r.result());
            g.renderItem(res, cx + 2, cy + 2);
            if (st == 0) {
                g.fill(cx + 16, cy + 2, cx + 19, cy + 5, 0xFF70F080);
            } else if (st == 2) {
                g.fill(cx + 1, cy + 1, cx + 20, cy + 20, 0x841A0A0E);
                String lvlStr = String.valueOf(r.level());
                g.drawString(font, lvlStr, cx + 19 - font.width(lvlStr), cy + 12, 0xFFFFB0A0, true);
            }
            if (hov) {
                hoverTip = res;
                g.fill(cx + 1, cy + 1, cx + 20, cy + 20, 0x2CFFFFFF);
            }
        }

        // Pagination strip under grid
        int pages = Math.max(1, (shown.size() + per - 1) / per);
        int py = gy + gridH + 4;
        if (pages > 1) {
            boolean hovPrev = mouseX >= gx && mouseX < gx + gridW / 2 && mouseY >= py - 2 && mouseY < py + 12;
            boolean hovNext = mouseX >= gx + gridW / 2 && mouseX < gx + gridW && mouseY >= py - 2 && mouseY < py + 12;
            g.drawString(font, "◀", gx + 24, py, page > 0 ? (hovPrev ? 0xFFFFFFFF : ForgeUi.COL_GOLD) : 0xFF564666, true);
            g.drawCenteredString(font, (page + 1) + " / " + pages, gx + gridW / 2, py, ForgeUi.COL_CREAM);
            g.drawString(font, "▶", gx + gridW - 30, py, page < pages - 1 ? (hovNext ? 0xFFFFFFFF : ForgeUi.COL_GOLD) : 0xFF564666, true);
        }

        // Right-hand inspector panel
        int dx = gx + gridW + 6;
        int dw = x0 + W - 8 - dx;
        ItemStack matHover = drawDetails(g, dx, gy - 3, dw, gridH + 18, mouseX, mouseY);
        if (!matHover.isEmpty()) {
            hoverTip = matHover;
        }

        // Bottom quick-guide footer strip
        int fy = y0 + H - 19;
        ForgeUi.drawDivider(g, x0 + 6, fy - 3, W - 12, ForgeUi.PlaqueTheme.AMETHYST_GILDED);
        g.drawCenteredString(font, Component.translatable("screen.mod_template.jewelcraft.footer_guide"),
            x0 + W / 2, fy + 2, 0xFFCDBCE0);

        if (!hoverTip.isEmpty()) {
            g.renderTooltip(font, hoverTip, mouseX, mouseY);
        }
    }

    private ItemStack drawDetails(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY) {
        ItemStack hoveredMat = ItemStack.EMPTY;
        g.fill(x, y, x + w, y + h, 0xD0160F20);
        g.fill(x, y, x + w, y + 1, 0xFF724E98);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF724E98);
        g.fill(x, y + 1, x + 1, y + h - 1, 0xFF724E98);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, 0xFF724E98);

        int ix = x + 6;
        int iy = y + 6;
        int innerW = w - 12;
        if (selected == null) {
            g.drawString(font, Component.translatable("screen.mod_template.jewelcraft.empty"), ix, iy, ForgeUi.COL_MUTED, false);
            return hoveredMat;
        }
        ForgingRecipe r = selected;
        ItemStack result = new ItemStack(r.result());
        ForgeUi.drawItemSocket(g, ix, iy, result, ForgeUi.PlaqueTheme.AMETHYST_GILDED);
        if (mouseX >= ix && mouseX < ix + 20 && mouseY >= iy && mouseY < iy + 20) {
            hoveredMat = result;
        }
        int ny = iy + 1;
        for (var line : font.split(result.getHoverName(), innerW - 24)) {
            g.drawString(font, line, ix + 24, ny, 0xFFFFF0C8, true);
            ny += 10;
        }
        iy = Math.max(iy + 23, ny + 2);

        int st = status(r);
        Component lv = Component.translatable("screen.mod_template.jewelcraft.needs_level", r.level());
        g.drawString(font, lv, ix, iy, st == 2 ? ForgeUi.COL_RED : ForgeUi.COL_GREEN, true);
        iy += 12;

        g.drawString(font, Component.translatable("screen.mod_template.jewelcraft.materials"), ix, iy, 0xFFB8A2D0, false);
        iy += 11;

        List<ItemStack> have = carried(minecraft.player);
        List<ForgingRecipe.Part> missing = ForgingRecipes.missing(r, have);
        for (ForgingRecipe.Part p : r.needs()) {
            ItemStack pic = p.picture();
            int lack = 0;
            for (ForgingRecipe.Part m : missing) {
                if (m.key().equals(p.key())) {
                    lack = m.count();
                }
            }
            boolean enough = lack <= 0 || creative();
            g.fill(ix, iy - 1, ix + innerW, iy + 15, enough ? 0x401E4428 : 0x40441A22);
            g.renderItem(pic, ix + 1, iy - 1);
            if (mouseX >= ix && mouseX < ix + innerW && mouseY >= iy - 1 && mouseY < iy + 15) {
                hoveredMat = pic;
            }
            Component name = p.key().equals("#mod_template:cut_gems")
                ? Component.translatable("screen.mod_template.jewelcraft.any_gem") : pic.getHoverName();
            String count = (p.count() - lack) + "/" + p.count();
            int cCol = enough ? ForgeUi.COL_GREEN : ForgeUi.COL_RED;
            g.drawString(font, font.plainSubstrByWidth(name.getString(), innerW - 24 - font.width(count)),
                ix + 19, iy + 3, ForgeUi.COL_CREAM, false);
            g.drawString(font, count, ix + innerW - 3 - font.width(count), iy + 3, cCol, true);
            iy += 17;
        }

        // Tip text above button (only if space allows)
        int btnY = y + h - 22;
        if (iy + 12 < btnY) {
            for (var line : font.split(Component.translatable("screen.mod_template.jewelcraft.stars_hint." + r.kind().equals("staff")), innerW)) {
                if (iy + 9 >= btnY) {
                    break;
                }
                g.drawString(font, line, ix, iy, 0xFFD4BA78, false);
                iy += 10;
            }
        }

        // Beveled Craft button
        buttonX = ix;
        buttonY = btnY;
        buttonW = innerW;
        boolean ok = st == 0;
        boolean hover = ok && mouseX >= buttonX && mouseX < buttonX + buttonW && mouseY >= buttonY && mouseY < buttonY + 16;
        int bBg = ok ? (hover ? 0xFF42A84C : 0xFF2E8238) : 0xFF3A2C44;
        int bRim = ok ? (hover ? 0xFFFFEC88 : 0xFF7AE884) : 0xFF66507A;
        g.fill(buttonX, buttonY, buttonX + buttonW, buttonY + 16, bBg);
        g.fill(buttonX, buttonY, buttonX + buttonW, buttonY + 1, bRim);
        g.fill(buttonX, buttonY + 15, buttonX + buttonW, buttonY + 16, bRim);
        g.fill(buttonX, buttonY + 1, buttonX + 1, buttonY + 15, bRim);
        g.fill(buttonX + buttonW - 1, buttonY + 1, buttonX + buttonW, buttonY + 15, bRim);
        if (ok) {
            g.fill(buttonX + 1, buttonY + 1, buttonX + buttonW - 1, buttonY + 2, 0x40FFFFFF);
        }
        Component btnTxt;
        if (ok) {
            btnTxt = Component.translatable("screen.mod_template.jewelcraft.make");
        } else if (st == 2) {
            boolean hasProf = com.example.mod_template.client.profession.ProfessionProgress.levelIn(Profession.JEWELER) >= 0;
            btnTxt = hasProf
                ? Component.translatable("screen.mod_template.jewelcraft.need_level", level(), r.level())
                : Component.translatable("screen.mod_template.jewelcraft.need_prof", r.level());
        } else {
            btnTxt = Component.translatable("screen.mod_template.jewelcraft.missing");
        }
        g.drawCenteredString(font, btnTxt, buttonX + buttonW / 2, buttonY + 4, ok ? 0xFFFFFFFF : 0xFFA89AB4);
        return hoveredMat;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x0 = x0();
        int y0 = y0();
        int tx = x0 + 8;
        int ty = y0 + 25;
        for (int i = 0; i < TABS.length; i++) {
            int tw = font.width(Component.translatable("screen.mod_template.jewelcraft.tab." + TABS[i])) + 10;
            if (mx >= tx && mx < tx + tw && my >= ty && my < ty + 14) {
                tab = i;
                page = 0;
                selected = null;
                refresh();
                click();
                return true;
            }
            tx += tw + 3;
        }
        int gx = x0 + 10;
        int gy = y0 + 44;
        int gridW = COLS * CELL + 4;
        int gridH = ROWS * CELL + 4;
        int per = COLS * ROWS;
        if (mx >= gx && mx < gx + COLS * CELL && my >= gy && my < gy + ROWS * CELL) {
            int i = (int) ((my - gy) / CELL) * COLS + (int) ((mx - gx) / CELL);
            int idx = page * per + i;
            if (idx < shown.size()) {
                ForgingRecipe r = shown.get(idx);
                if (r == selected && status(r) == 0) {
                    make();
                } else {
                    selected = r;
                    click();
                }
            }
            return true;
        }
        int pages = Math.max(1, (shown.size() + per - 1) / per);
        int py = gy + gridH + 4;
        if (pages > 1 && my >= py - 2 && my < py + 12 && mx >= gx && mx < gx + gridW) {
            page = mx < gx + gridW / 2 ? Math.max(0, page - 1) : Math.min(pages - 1, page + 1);
            click();
            return true;
        }
        if (selected != null && status(selected) == 0 && mx >= buttonX && mx < buttonX + buttonW && my >= buttonY && my < buttonY + 16) {
            make();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int pages = Math.max(1, (shown.size() + COLS * ROWS - 1) / (COLS * ROWS));
        page = Math.max(0, Math.min(pages - 1, page - (int) Math.signum(dy)));
        return true;
    }

    private void make() {
        ClientPlayNetworking.send(new JewelcraftPayloads.Pick(table, selected.id().toString()));
        click();
        onClose();
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }
}
