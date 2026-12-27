package com.example.mod_template.client.jeweler;

import com.example.mod_template.client.smith.ForgeUi;
import com.example.mod_template.jeweler.GemCatalog;
import com.example.mod_template.net.JewelcraftPayloads;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/**
 * The cut to give a stone: one row per offered cut (stone icon, attribute, the value at the best reachable grade).
 * Sends the pick; Shift held on the click asks for the brilliant/cabochon manner (the server checks the talent).
 */
public final class CutChoiceScreen extends Screen {

    private static final int W = 230;
    private static final int ROW = 22;

    private final JewelcraftPayloads.CutOpen offer;
    private final List<GemCatalog.Cut> cuts = new ArrayList<>();

    public CutChoiceScreen(JewelcraftPayloads.CutOpen offer) {
        super(Component.translatable(offer.recut() ? "screen.mod_template.cut.title_recut" : "screen.mod_template.cut.title"));
        this.offer = offer;
        for (String id : offer.cuts()) {
            GemCatalog.Cut c = GemCatalog.byId(id);
            if (c != null) {
                cuts.add(c);
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int h() {
        return 58 + cuts.size() * ROW + 16;
    }

    private int x0() {
        return (width - W) / 2;
    }

    private int y0() {
        return (height - h()) / 2;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0xA80C0810);
    }

    static Component attributeName(GemCatalog.Cut c) {
        return BuiltInRegistries.ATTRIBUTE.getOptional(ResourceLocation.parse(c.attribute()))
            .<Component>map(a -> Component.translatable(a.getDescriptionId()))
            .orElse(Component.literal(c.attribute()));
    }

    /** A value as the player reads it: «+3%», «−1.5%», «+0.25». */
    static String amount(GemCatalog.Cut c, double v) {
        boolean add = c.operation().equals("add_value");
        String sign = v < 0 ? "\u2212" : "+";
        double a = Math.abs(v);
        String num = add ? trim(String.format(Locale.ROOT, "%.2f", a)) : trim(String.format(Locale.ROOT, "%.2f", a * 100)) + "%";
        return sign + num;
    }

    private static String trim(String s) {
        if (s.contains(".")) {
            s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        }
        return s;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int x0 = x0();
        int y0 = y0();
        int h = h();
        ForgeUi.drawPlaque(g, x0, y0, W, h, ForgeUi.PlaqueTheme.AMETHYST_GILDED, 0);
        g.drawCenteredString(font, title, x0 + W / 2, y0 + 8, 0xFFFFE49E);
        int cap = Math.max(0, Math.min(3, offer.cap()));
        g.drawCenteredString(font, Component.translatable("screen.mod_template.cut.best", "\u2605".repeat(cap + 1)),
            x0 + W / 2, y0 + 21, 0xFFD8B8FF);
        ForgeUi.drawDivider(g, x0 + 6, y0 + 34, W - 12, ForgeUi.PlaqueTheme.AMETHYST_GILDED);
        for (int i = 0; i < cuts.size(); i++) {
            GemCatalog.Cut c = cuts.get(i);
            int ry = y0 + 40 + i * ROW;
            int rx = x0 + 10;
            boolean hov = mouseX >= rx && mouseX < rx + W - 20 && mouseY >= ry && mouseY < ry + ROW - 2;
            int rim = hov ? ForgeUi.COL_GOLD : 0xFF5A3E78;
            g.fill(rx, ry, rx + W - 20, ry + ROW - 2, hov ? 0xD0281A38 : 0xD0160F20);
            g.fill(rx, ry, rx + W - 20, ry + 1, rim);
            g.fill(rx, ry + ROW - 3, rx + W - 20, ry + ROW - 2, rim);
            g.fill(rx, ry + 1, rx + 1, ry + ROW - 3, rim);
            g.fill(rx + W - 21, ry + 1, rx + W - 20, ry + ROW - 3, rim);
            ItemStack icon = icon(c);
            if (!icon.isEmpty()) {
                g.renderItem(icon, rx + 3, ry + 2);
            }
            g.drawString(font, attributeName(c), rx + 24, ry + 3, 0xFF000000 | c.color(), true);
            double v = c.value(cap);
            g.drawString(font, amount(c, v), rx + 24, ry + 12, v < 0 ? 0xFF8CE8A0 : ForgeUi.COL_GREEN, false);
        }
        g.drawCenteredString(font, Component.translatable("screen.mod_template.cut.shift"), x0 + W / 2, y0 + h - 14, ForgeUi.COL_MUTED);
    }

    private static ItemStack icon(GemCatalog.Cut c) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(c.gem())).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            int x0 = x0();
            int y0 = y0();
            for (int i = 0; i < cuts.size(); i++) {
                int ry = y0 + 40 + i * ROW;
                if (mx >= x0 + 10 && mx < x0 + W - 10 && my >= ry && my < ry + ROW - 2) {
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    ClientPlayNetworking.send(new JewelcraftPayloads.CutPick(offer.pos(), offer.hand(), cuts.get(i).id(), hasShiftDown()));
                    onClose();
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }
}
