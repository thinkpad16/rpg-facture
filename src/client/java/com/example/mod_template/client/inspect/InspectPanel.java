package com.example.mod_template.client.inspect;

import net.minecraft.client.gui.GuiGraphics;

/**
 * A profession card of a block (a forge's hearth, an ore, a crop...) laid out to be drawn inside another mod's
 * tooltip: no frame of its own, {@code width} × {@code height} from its top left corner.
 */
public record InspectPanel(int width, int height, Drawer drawer) {

    @FunctionalInterface
    public interface Drawer {
        void draw(GuiGraphics g, int x, int y);
    }

    public void draw(GuiGraphics g, int x, int y) {
        drawer.draw(g, x, y);
    }
}
