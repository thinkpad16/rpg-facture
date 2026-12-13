package com.example.mod_template.client.gather;

import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.gather.Gathering;
import com.example.mod_template.gather.Herbarium;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The herbarium's pages: every plant of the gatherer, by kind; found ones in colour, the rest as shadows. */
public final class HerbariumScreen extends Screen {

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
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int w = 330;
        int h = 40 + GatherKind.values().length * 24 + 30;
        int x0 = (width - w) / 2;
        int y0 = (height - h) / 2;
        g.fill(x0 - 4, y0 - 4, x0 + w + 4, y0 + h + 4, 0xFF3A2A18);
        g.fill(x0, y0, x0 + w, y0 + h, 0xFFE8DCC0);
        g.drawCenteredString(font, title.copy().withStyle(ChatFormatting.DARK_GREEN), width / 2, y0 + 8, 0xFF2E5A20);
        g.drawCenteredString(font, Component.translatable("screen.mod_template.herbarium.count", found.size(), Herbarium.TOTAL),
            width / 2, y0 + 20, 0xFF5A4A30);
        Component hover = null;
        int y = y0 + 36;
        for (GatherKind kind : GatherKind.values()) {
            g.drawString(font, Component.translatable("gather.mod_template.kind." + kind.id()), x0 + 8, y + 5, 0xFF3A2A18, false);
            for (int t = 0; t < kind.tiers(); t++) {
                int ix = x0 + 110 + t * 22;
                Item drop = kind.drop(t);
                if (drop == null) {
                    continue;
                }
                boolean has = found.contains(kind.species(t));
                g.fill(ix - 1, y - 1, ix + 17, y + 17, has ? 0xFF9CC48A : 0xFFB8A888);
                if (has) {
                    g.renderItem(new ItemStack(drop), ix, y);
                } else {
                    g.drawCenteredString(font, "?", ix + 8, y + 4, 0xFF6A5A40);
                }
                if (mouseX >= ix && mouseX < ix + 16 && mouseY >= y && mouseY < y + 16) {
                    hover = has ? Gathering.speciesName(kind, t).copy()
                        : Component.translatable("screen.mod_template.herbarium.unknown", kind.level(t));
                }
            }
            y += 24;
        }
        Component foot = perk
            ? Component.translatable("screen.mod_template.herbarium.bonus", Herbarium.bonusPercent(found.size()))
            : Component.translatable("screen.mod_template.herbarium.no_perk");
        g.drawCenteredString(font, foot, width / 2, y0 + h - 16, perk ? 0xFF2E5A20 : 0xFF7A6A50);
        if (hover != null) {
            g.renderTooltip(font, hover, mouseX, mouseY);
        }
    }
}
