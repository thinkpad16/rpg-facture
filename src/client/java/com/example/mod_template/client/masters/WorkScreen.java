package com.example.mod_template.client.masters;

import com.example.mod_template.client.smith.ForgeUi;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/**
 * The shared look of the masters' windows (royal table, order board, research stand): one plaque, tabs, framed lists and
 * buttons in the style of the jeweler's catalogue. Everything is drawn anew each frame and remembers where it may be
 * clicked, so a window is a single method that draws.
 */
abstract class WorkScreen extends Screen {

    static final int W = 374;
    static final int H = 234;
    static final int DIM = 0xFFA89AB4;

    protected final BlockPos pos;
    protected final ForgeUi.PlaqueTheme theme;
    /** Rows skipped at the top of the scrolled list; the screen says how far it may go with {@link #maxScroll}. */
    protected int scroll;
    protected int maxScroll;
    protected int mx;
    protected int my;

    private record Zone(int x, int y, int w, int h, Runnable click, String name) {
    }

    private final List<Zone> zones = new ArrayList<>();
    private ItemStack tipStack = ItemStack.EMPTY;
    private List<Component> tipLines = List.of();
    private long busyUntil;

    WorkScreen(Component title, BlockPos pos, ForgeUi.PlaqueTheme theme) {
        super(title);
        this.pos = pos;
        this.theme = theme;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    protected int x0() {
        return (width - W) / 2;
    }

    protected int y0() {
        return (height - H) / 2;
    }

    /** Draws everything inside the plaque; {@code x}, {@code y} its corner. */
    protected abstract void draw(GuiGraphics g, int x, int y);

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0xA80C0810);
        ForgeUi.drawPlaque(g, x0(), y0(), W, H, theme, 0);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        mx = mouseX;
        my = mouseY;
        zones.clear();
        tipStack = ItemStack.EMPTY;
        tipLines = List.of();
        super.render(g, mouseX, mouseY, partial);
        int x = x0();
        int y = y0();
        g.drawCenteredString(font, title, x + W / 2, y + 8, 0xFFFFE49E);
        ForgeUi.drawDivider(g, x + 6, y + 21, W - 12, theme);
        draw(g, x, y);
        scroll = Math.max(0, Math.min(maxScroll, scroll));
        if (!tipLines.isEmpty()) {
            g.renderComponentTooltip(font, tipLines, mouseX, mouseY);
        } else if (!tipStack.isEmpty()) {
            g.renderTooltip(font, tipStack, mouseX, mouseY);
        }
    }

    // ---------------------------------------------------------------- parts

    protected boolean over(int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    protected void zone(int x, int y, int w, int h, Runnable click) {
        zone(x, y, w, h, click, "");
    }

    private void zone(int x, int y, int w, int h, Runnable click, String name) {
        zones.add(new Zone(x, y, w, h, click, name));
    }

    /** Presses the button or tab whose words begin so, as a click would; false when it is not there or not lit. */
    boolean press(String name) {
        for (Zone z : zones) {
            if (!z.name.isEmpty() && z.name.startsWith(name)) {
                z.click.run();
                return true;
            }
        }
        return false;
    }

    protected static void frame(GuiGraphics g, int x, int y, int w, int h, int rim, int fill) {
        g.fill(x, y, x + w, y + h, rim);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    protected void tray(GuiGraphics g, int x, int y, int w, int h) {
        frame(g, x, y, w, h, (theme.rimLo & 0xFFFFFF) | 0xFF000000, 0xE8120C14);
    }

    /** A tab as wide as its word; returns where the next one starts. */
    protected int tab(GuiGraphics g, int x, int y, Component name, boolean on, Runnable click) {
        int w = font.width(name) + 10;
        boolean hover = over(x, y, w, 14);
        frame(g, x, y, w, 14, on ? ForgeUi.COL_GOLD : hover ? theme.rimHi : theme.rimLo, on ? theme.rimLo | 0xFF000000 : hover ? 0xFF33263C : 0xFF1C1420);
        g.drawString(font, name, x + 5, y + 3, on ? 0xFFFFF0B8 : hover ? 0xFFFFFFFF : 0xFFC2B4D4, on);
        zone(x, y, w, 14, click, name.getString());
        return x + w + 3;
    }

    protected void button(GuiGraphics g, int x, int y, int w, Component text, boolean on, Runnable click) {
        button(g, x, y, w, text, on, 0xFF2E8238, click);
    }

    protected void button(GuiGraphics g, int x, int y, int w, Component text, boolean on, int color, Runnable click) {
        boolean hover = on && over(x, y, w, 16);
        int bg = !on ? 0xFF342A3C : hover ? lighter(color) : color;
        frame(g, x, y, w, 16, !on ? 0xFF5C4C68 : hover ? 0xFFFFEC88 : lighter(lighter(color)), bg);
        if (on) {
            g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x40FFFFFF);
            zone(x, y, w, 16, click, text.getString());
        }
        fitCentered(g, text, x + w / 2, y + 4, w - 6, on ? 0xFFFFFFFF : DIM);
    }

    private static int lighter(int c) {
        int r = Math.min(255, (c >> 16 & 255) + 32);
        int gr = Math.min(255, (c >> 8 & 255) + 38);
        int b = Math.min(255, (c & 255) + 32);
        return 0xFF000000 | r << 16 | gr << 8 | b;
    }

    /** An item with its count and tooltip. */
    protected void item(GuiGraphics g, ItemStack stack, int count, int x, int y) {
        g.renderItem(stack, x, y);
        g.renderItemDecorations(font, stack, x, y, count > 1 ? String.valueOf(count) : null);
        if (over(x, y, 16, 16)) {
            tipStack = stack;
        }
    }

    protected void tip(ItemStack stack) {
        tipStack = stack;
    }

    protected void tip(List<Component> lines) {
        tipLines = lines;
    }

    /** Text cut to the width, with the whole of it in a tooltip when it was cut. */
    protected void fit(GuiGraphics g, Component text, int x, int y, int w, int color) {
        if (font.width(text) <= w) {
            g.drawString(font, text, x, y, color, true);
            return;
        }
        String cut = font.plainSubstrByWidth(text.getString(), w - font.width("…")) + "…";
        g.drawString(font, cut, x, y, color, true);
        if (over(x, y - 1, w, 11)) {
            tipLines = List.of(text);
        }
    }

    protected void fitCentered(GuiGraphics g, Component text, int cx, int y, int w, int color) {
        int tw = Math.min(w, font.width(text));
        fit(g, text, cx - tw / 2, y, w, color);
    }

    /** Text over as many lines as it takes; returns the y under it. */
    protected int wrapped(GuiGraphics g, Component text, int x, int y, int w, int color) {
        for (var line : font.split(text, w)) {
            g.drawString(font, line, x, y, color, false);
            y += 10;
        }
        return y;
    }

    /** The thin bar beside a scrolled list. */
    protected void scrollbar(GuiGraphics g, int x, int y, int h, int rows, int shown) {
        maxScroll = Math.max(0, rows - shown);
        scroll = Math.max(0, Math.min(maxScroll, scroll));
        if (maxScroll > 0) {
            int bar = Math.max(10, h * shown / rows);
            int top = y + (h - bar) * scroll / maxScroll;
            g.fill(x, y, x + 2, y + h, 0xFF2A2030);
            g.fill(x, top, x + 2, top + bar, theme.rimHi);
        }
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int i = zones.size() - 1; i >= 0; i--) {
                Zone z = zones.get(i);
                if (mouseX >= z.x && mouseX < z.x + z.w && mouseY >= z.y && mouseY < z.y + z.h) {
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                    setFocused(null);
                    z.click.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.signum(dy)));
        return true;
    }

    /** Whether a request may go to the server now: a double click must not ask twice. */
    protected boolean ask() {
        long now = net.minecraft.Util.getMillis();
        if (now < busyUntil) {
            return false;
        }
        busyUntil = now + 400;
        return true;
    }
}
