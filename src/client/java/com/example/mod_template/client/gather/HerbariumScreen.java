package com.example.mod_template.client.gather;

import com.example.mod_template.client.smith.ForgeUi;
import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.gather.Gathering;
import com.example.mod_template.gather.Herbarium;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Illuminated botanical field journal showing every gatherable plant family, its required tool,
 * collection progress bar, discovered specimens, and rich level/tool hints for undiscovered species.
 */
public final class HerbariumScreen extends Screen {

    private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};

    private final Set<String> found;
    private final boolean perk;

    public HerbariumScreen(Herbarium.Open open) {
        super(Component.translatable("screen.mod_template.herbarium"));
        this.found = Set.copyOf(open.species());
        this.perk = open.perk();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0xA80B100A);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int w = 368;
        int rowH = 24;
        int h = 54 + GatherKind.values().length * rowH + 26;
        int x0 = (width - w) / 2;
        int y0 = (height - h) / 2;

        // Forged brass & leather botanical frame
        ForgeUi.drawPlaque(g, x0, y0, w, h, ForgeUi.PlaqueTheme.IRON_BRASS, 0xFF66C870);

        // Title + collection count pill
        g.drawString(font, title, x0 + 10, y0 + 8, 0xFFB8F8A8, true);
        Component countPill = Component.translatable("screen.mod_template.herbarium.count", found.size(), Herbarium.TOTAL);
        int cpw = ForgeUi.pillWidth(font, countPill);
        ForgeUi.drawPill(g, font, x0 + w - 10 - cpw, y0 + 6, countPill,
            0xC01B3620, 0xFF62C86A, 0xFFC8FFBA);

        // Overall botanical progress bar
        int bx = x0 + 10;
        int bw = w - 20;
        int by = y0 + 24;
        float frac = Herbarium.TOTAL <= 0 ? 0f : Mth.clamp(found.size() / (float) Herbarium.TOTAL, 0f, 1f);
        g.fill(bx - 1, by - 1, bx + bw + 1, by + 7, 0xFF100A06);
        g.fill(bx, by, bx + bw, by + 6, 0xFF201A14);
        int fw = Math.round(bw * frac);
        if (fw > 0) {
            g.fillGradient(bx, by, bx + fw, by + 6, 0xFF5CE070, 0xFF2C8E40);
            g.fill(bx, by, bx + fw, by + 1, 0x44FFFFFF);
        }
        Component subHint = Component.translatable("screen.mod_template.herbarium.subtitle");
        g.drawString(font, subHint, bx, by + 10, ForgeUi.COL_MUTED, false);

        ForgeUi.drawDivider(g, x0 + 6, y0 + 46, w - 12, ForgeUi.PlaqueTheme.IRON_BRASS);

        List<Component> hoverLines = null;
        int y = y0 + 52;
        for (GatherKind kind : GatherKind.values()) {
            // Subtle alternating row tray
            g.fill(x0 + 8, y - 1, x0 + w - 8, y + rowH - 3, 0x7016120E);
            g.fill(x0 + 8, y - 1, x0 + 10, y + rowH - 3, 0xFF56A85E);

            // Family name + required tool badge pill
            g.drawString(font, Component.translatable("gather.mod_template.kind." + kind.id()),
                x0 + 14, y + 6, ForgeUi.COL_CREAM, true);

            Component toolPill = Component.translatable("gather.mod_template.tool." + kind.tool().id());
            ForgeUi.drawPill(g, font, x0 + 106, y + 4, toolPill, 0xB0221C14, 0xFF8C724A, 0xFFE8D0A0);

            // Specimen sockets
            for (int t = 0; t < kind.tiers(); t++) {
                int ix = x0 + 186 + t * 32;
                Item drop = kind.drop(t);
                if (drop == null) {
                    continue;
                }
                boolean has = found.contains(kind.species(t));
                boolean hov = mouseX >= ix - 2 && mouseX < ix + 20 && mouseY >= y && mouseY < y + 20;
                int rim = hov ? ForgeUi.COL_GOLD : has ? 0xFF62C86A : 0xFF4E3E30;
                int bg = has ? 0xFF1F3824 : 0xFF1C1612;
                g.fill(ix - 2, y, ix + 20, y + 20, rim);
                g.fill(ix - 1, y + 1, ix + 19, y + 19, bg);
                if (has) {
                    g.renderItem(new ItemStack(drop), ix + 1, y + 2);
                    g.fill(ix + 15, y + 2, ix + 18, y + 5, 0xFF70F480);
                } else {
                    String tierLbl = t < ROMAN.length ? ROMAN[t] : String.valueOf(t + 1);
                    g.drawCenteredString(font, tierLbl, ix + 9, y + 6, 0xFF7A6A58);
                }
                if (hov) {
                    hoverLines = buildTooltip(kind, t, has);
                }
            }
            y += rowH;
        }

        // Footer bonus banner
        ForgeUi.drawDivider(g, x0 + 6, y0 + h - 24, w - 12, ForgeUi.PlaqueTheme.IRON_BRASS);
        Component foot = perk
            ? Component.translatable("screen.mod_template.herbarium.bonus", Herbarium.bonusPercent(found.size()))
            : Component.translatable("screen.mod_template.herbarium.no_perk");
        g.drawCenteredString(font, foot, width / 2, y0 + h - 16, perk ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN);

        if (hoverLines != null) {
            g.renderComponentTooltip(font, hoverLines, mouseX, mouseY);
        }
    }

    private static List<Component> buildTooltip(GatherKind kind, int tier, boolean has) {
        List<Component> tip = new ArrayList<>();
        Component toolName = Component.translatable("gather.mod_template.tool." + kind.tool().id());
        int reqLvl = kind.level(tier);
        if (has) {
            tip.add(Gathering.speciesName(kind, tier).copy().withStyle(ChatFormatting.GREEN));
            tip.add(Component.translatable("screen.mod_template.herbarium.tip_found").withStyle(ChatFormatting.DARK_GREEN));
        } else {
            String tierLbl = tier < ROMAN.length ? ROMAN[tier] : String.valueOf(tier + 1);
            tip.add(Component.translatable("screen.mod_template.herbarium.tip_unknown_title", tierLbl).withStyle(ChatFormatting.GOLD));
        }
        tip.add(Component.translatable(reqLvl <= 0
            ? "screen.mod_template.herbarium.tip_req_any"
            : "screen.mod_template.herbarium.tip_req", toolName, reqLvl).withStyle(ChatFormatting.GRAY));
        if (kind.nightPlant(tier)) {
            tip.add(Component.translatable("screen.mod_template.herbarium.tip_night").withStyle(ChatFormatting.AQUA));
        }
        return tip;
    }
}
