package com.example.mod_template.client.jeweler;

import com.example.mod_template.net.JewelcraftPayloads;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import com.example.mod_template.unlock.Unlocks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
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
 * The jeweler's list at the table: every piece made here (wands, staves, lutes and lyres, rings, necklaces), sorted
 * ready first. A piece shows what it takes and what is still missing; «Гравіювати» starts its game.
 */
public final class JewelcraftScreen extends Screen {

    private static final String[] TABS = {"all", "wand", "staff", "instrument", "ring", "necklace"};
    private static final int COLS = 8;
    private static final int ROWS = 5;
    private static final int CELL = 22;
    private static final int W = 330;
    private static final int H = 200;

    private final BlockPos table;
    private int tab;
    private int page;
    private ForgingRecipe selected;
    private List<ForgingRecipe> shown = List.of();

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
        if (level() < r.level()) {
            return 2;
        }
        return creative() || ForgingRecipes.missing(r, carried(minecraft.player)).isEmpty() ? 0 : 1;
    }

    static List<ItemStack> carried(Player p) {
        List<ItemStack> out = new ArrayList<>();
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
        for (ForgingRecipe r : ForgingRecipes.JEWEL_CLIENT.all()) {
            if (tab == 0 || r.kind().equals(TABS[tab])) {
                list.add(r);
            }
        }
        list.sort(Comparator.comparingInt(this::status).thenComparingInt(ForgingRecipe::level)
            .thenComparing(r -> r.result().getDescriptionId()));
        shown = list;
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
        g.fill(0, 0, width, height, 0x99000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int x0 = x0();
        int y0 = y0();
        g.fill(x0 - 4, y0 - 4, x0 + W + 4, y0 + H + 4, 0xFF2A1C10);
        g.fill(x0 - 2, y0 - 2, x0 + W + 2, y0 + H + 2, 0xFFC89A40);
        g.fill(x0, y0, x0 + W, y0 + H, 0xFFE8DCC0);
        g.drawCenteredString(font, title, x0 + W / 2, y0 + 6, 0xFF5A2A8A);
        g.drawString(font, Component.translatable("screen.mod_template.jewelcraft.level", level()), x0 + 8, y0 + 6, 0xFF6A5A40, false);
        // tabs
        int tx = x0 + 8;
        for (int i = 0; i < TABS.length; i++) {
            Component name = Component.translatable("screen.mod_template.jewelcraft.tab." + TABS[i]);
            int w = font.width(name) + 8;
            boolean on = i == tab;
            boolean hover = mouseX >= tx && mouseX < tx + w && mouseY >= y0 + 18 && mouseY < y0 + 30;
            g.fill(tx, y0 + 18, tx + w, y0 + 30, on ? 0xFFC89A40 : hover ? 0xFFD8C8A0 : 0xFFD0C4A4);
            g.drawString(font, name, tx + 4, y0 + 20, on ? 0xFF2A1C10 : 0xFF6A5A40, false);
            tx += w + 3;
        }
        // grid
        int gx = x0 + 8;
        int gy = y0 + 36;
        int per = COLS * ROWS;
        ForgingRecipe hovered = null;
        for (int i = 0; i < per; i++) {
            int idx = page * per + i;
            if (idx >= shown.size()) {
                break;
            }
            ForgingRecipe r = shown.get(idx);
            int cx = gx + (i % COLS) * CELL;
            int cy = gy + (i / COLS) * CELL;
            int st = status(r);
            int bg = st == 0 ? 0xFF9AD69A : st == 1 ? 0xFFC8BCA0 : 0xFFB89890;
            if (r == selected) {
                g.fill(cx - 1, cy - 1, cx + 21, cy + 21, 0xFF5A2A8A);
            }
            g.fill(cx, cy, cx + 20, cy + 20, bg);
            g.renderItem(new ItemStack(r.result()), cx + 2, cy + 2);
            if (st == 2) {
                g.fill(cx, cy, cx + 20, cy + 20, 0x80402020);
                g.drawString(font, String.valueOf(r.level()), cx + 2, cy + 11, 0xFFFFD0C0, true);
            }
            if (mouseX >= cx && mouseX < cx + 20 && mouseY >= cy && mouseY < cy + 20) {
                hovered = r;
                g.fill(cx, cy, cx + 20, cy + 20, 0x30FFFFFF);
            }
        }
        int pages = Math.max(1, (shown.size() + per - 1) / per);
        if (pages > 1) {
            g.drawCenteredString(font, "◀ " + (page + 1) + "/" + pages + " ▶", gx + COLS * CELL / 2, gy + ROWS * CELL + 4, 0xFF6A5A40);
        }
        drawDetails(g, x0 + 8 + COLS * CELL + 8, y0 + 36, mouseX, mouseY);
        if (hovered != null) {
            g.renderTooltip(font, new ItemStack(hovered.result()), mouseX, mouseY);
        }
    }

    private int buttonX;
    private int buttonY;

    private void drawDetails(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        int right = x0() + W - 8;
        if (selected == null) {
            g.drawString(font, Component.translatable("screen.mod_template.jewelcraft.empty"), x, y, 0xFF6A5A40, false);
            return;
        }
        ForgingRecipe r = selected;
        ItemStack result = new ItemStack(r.result());
        g.renderItem(result, x, y);
        for (var line : font.split(result.getHoverName(), right - x - 20)) {
            g.drawString(font, line, x + 20, y + 4, 0xFF2A1C10, false);
            y += 10;
        }
        y += 12;
        int st = status(r);
        Component lv = Component.translatable("screen.mod_template.jewelcraft.needs_level", r.level());
        g.drawString(font, lv, x, y, st == 2 ? 0xFFB03030 : 0xFF3A7A2A, false);
        y += 12;
        g.drawString(font, Component.translatable("screen.mod_template.jewelcraft.materials"), x, y, 0xFF6A5A40, false);
        y += 11;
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
            g.renderItem(pic, x, y - 4);
            Component name = p.key().equals("#mod_template:cut_gems")
                ? Component.translatable("screen.mod_template.jewelcraft.any_gem") : pic.getHoverName();
            String count = (p.count() - lack) + "/" + p.count();
            int c = lack > 0 && !creative() ? 0xFFB03030 : 0xFF3A7A2A;
            g.drawString(font, font.plainSubstrByWidth(name.getString(), right - x - 46), x + 18, y, 0xFF3A2A18, false);
            g.drawString(font, count, right - font.width(count), y, c, false);
            y += 16;
        }
        y += 2;
        for (var line : font.split(Component.translatable("screen.mod_template.jewelcraft.stars_hint." + r.kind().equals("staff")), right - x)) {
            g.drawString(font, line, x, y, 0xFF8A6A30, false);
            y += 10;
        }
        // the button
        buttonX = x;
        buttonY = y0() + H - 22;
        boolean ok = st == 0;
        boolean hover = ok && mouseX >= buttonX && mouseX < right && mouseY >= buttonY && mouseY < buttonY + 14;
        g.fill(buttonX, buttonY, right, buttonY + 14, ok ? (hover ? 0xFF6AB04A : 0xFF4A9030) : 0xFFA89A80);
        g.drawCenteredString(font, Component.translatable(ok ? "screen.mod_template.jewelcraft.make"
            : st == 2 ? "screen.mod_template.jewelcraft.locked" : "screen.mod_template.jewelcraft.missing"),
            (buttonX + right) / 2, buttonY + 3, 0xFFFFFFFF);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x0 = x0();
        int y0 = y0();
        int tx = x0 + 8;
        for (int i = 0; i < TABS.length; i++) {
            int w = font.width(Component.translatable("screen.mod_template.jewelcraft.tab." + TABS[i])) + 8;
            if (mx >= tx && mx < tx + w && my >= y0 + 18 && my < y0 + 30) {
                tab = i;
                page = 0;
                selected = null;
                refresh();
                click();
                return true;
            }
            tx += w + 3;
        }
        int gx = x0 + 8;
        int gy = y0 + 36;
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
        if (pages > 1 && my >= gy + ROWS * CELL + 2 && my < gy + ROWS * CELL + 14) {
            page = mx < gx + COLS * CELL / 2 ? Math.max(0, page - 1) : Math.min(pages - 1, page + 1);
            click();
            return true;
        }
        if (selected != null && status(selected) == 0 && mx >= buttonX && mx < x0 + W - 8 && my >= buttonY && my < buttonY + 14) {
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
