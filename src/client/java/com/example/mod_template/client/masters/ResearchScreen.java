package com.example.mod_template.client.masters;

import com.example.mod_template.client.profession.ProfessionProgress;
import com.example.mod_template.client.smith.ForgeUi;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.research.Mix;
import com.example.mod_template.research.Research;
import com.example.mod_template.royal.Stock;
import com.example.mod_template.station.StationRecipe;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;

/** The research stand: the drinks on the left, and on the right three sockets for powders and what the earlier tries said. */
final class ResearchScreen extends WorkScreen {

    private static final int LIST = 132;
    private static final int ROWS = 8;

    private Research.Open data;
    private ResourceLocation chosen;
    private final int[] put = {-1, -1, -1};
    private int active;

    ResearchScreen(Research.Open data) {
        super(Component.translatable("block.mod_template.research_stand"), data.pos(), ForgeUi.PlaqueTheme.AMETHYST_GILDED);
        this.data = data;
    }

    void update(Research.Open now) {
        data = now;
    }

    private int level() {
        return minecraft.player.getAbilities().instabuild ? Profession.MAX_LEVEL : Math.max(0, ProfessionProgress.levelIn(Profession.ALCHEMIST));
    }

    private record Line(Research.Entry entry, StationRecipe recipe) {
    }

    @Override
    protected void draw(GuiGraphics g, int x, int y) {
        List<Line> lines = new ArrayList<>();
        for (Research.Entry e : data.entries()) {
            RecipeHolder<StationRecipe> h = Research.find(e.recipe());
            if (h != null) {
                lines.add(new Line(e, h.value()));
            }
        }
        lines.sort(java.util.Comparator.comparingInt(l -> l.recipe.numbers().level()));
        long known = lines.stream().filter(l -> l.entry.known()).count();
        Component found = Component.translatable("screen.mod_template.research.found", known, lines.size());
        ForgeUi.drawPill(g, font, x + W - 8 - ForgeUi.pillWidth(font, found), y + 6, found, 0xC02A1840, 0xFFB878F8, 0xFFEAD4FF);
        Component lv = Component.translatable("screen.mod_template.masters.level", level());
        ForgeUi.drawPill(g, font, x + 8, y + 6, lv, 0xC02A1840, 0xFFB878F8, 0xFFEAD4FF);

        Line picked = lines.isEmpty() ? null : lines.get(0);
        for (Line l : lines) {
            picked = l.entry.recipe().equals(chosen) ? l : picked;
        }
        int lx = x + 8;
        int ly = y + 26;
        tray(g, lx, ly, LIST, ROWS * 24 + 4);
        scrollbar(g, lx + LIST - 4, ly + 2, ROWS * 24, lines.size(), ROWS);
        for (int i = 0; i < ROWS && i + scroll < lines.size(); i++) {
            Line l = lines.get(i + scroll);
            int ry = ly + 2 + i * 24;
            boolean open = level() >= l.recipe.numbers().level();
            boolean hover = over(lx + 2, ry, LIST - 8, 23);
            frame(g, lx + 2, ry, LIST - 8, 23, l == picked ? ForgeUi.COL_GOLD : hover ? theme.rimHi : l.entry.known() ? 0xFF6A9A50 : 0xFF543C6E,
                l == picked ? 0xFF3E2658 : 0xFF1E142A);
            if (l.entry.known()) {
                item(g, l.recipe.result(), 1, lx + 5, ry + 3);
                fit(g, l.recipe.result().getHoverName(), lx + 25, ry + 7, LIST - 36, ForgeUi.COL_CREAM);
            } else {
                item(g, new ItemStack(Items.GLASS_BOTTLE), 1, lx + 5, ry + 3);
                fit(g, open ? Component.translatable("screen.mod_template.research.unknown", i + scroll + 1)
                    : Component.translatable("screen.mod_template.research.locked", l.recipe.numbers().level()), lx + 25, ry + 3, LIST - 36,
                    open ? 0xFFC8A8F0 : 0xFF8A6A78);
                fit(g, Component.translatable("screen.mod_template.research.tries", l.entry.tries().size()), lx + 25, ry + 13, LIST - 36, 0xFF8A7A9C);
            }
            zone(lx + 2, ry, LIST - 8, 23, () -> {
                chosen = l.entry.recipe();
                put[0] = put[1] = put[2] = -1;
                active = 0;
            });
        }
        int dx = lx + LIST + 6;
        int dw = x + W - 8 - dx;
        tray(g, dx, ly, dw, H - 34);
        if (picked != null) {
            bench(g, picked, dx + 8, ly + 6, dw - 16, ly + H - 34);
        }
    }

    private static ItemStack icon(StationRecipe r, int powder) {
        ItemStack[] all = powder < 0 || powder >= r.parts().size() ? new ItemStack[0] : r.parts().get(powder).ingredient().getItems();
        return all.length == 0 ? ItemStack.EMPTY : all[0];
    }

    private void bench(GuiGraphics g, Line l, int x, int y, int w, int bottom) {
        StationRecipe r = l.recipe;
        boolean open = level() >= r.numbers().level();
        boolean known = l.entry.known();
        // what it does is told from the start: the secret is how to make it
        var potion = r.result().get(DataComponents.POTION_CONTENTS);
        g.drawString(font, known ? r.result().getHoverName() : Component.translatable("screen.mod_template.research.clue"), x, y, 0xFFFFF0C8, true);
        int ty = y + 12;
        if (potion != null) {
            for (MobEffectInstance e : potion.getAllEffects()) {
                var name = Component.translatable(e.getDescriptionId());
                if (e.getAmplifier() > 0) {
                    name.append(" ").append(Component.translatable("potion.potency." + e.getAmplifier()));
                }
                fit(g, name.append(" ").append(MobEffectUtil.formatDuration(e, 1f, minecraft.level.tickRateManager().tickrate())), x, ty, w, 0xFFA8C8F8);
                ty += 10;
            }
        }
        ty = Math.max(ty + 4, y + 38);

        // three sockets
        int[] shown = known ? new int[]{l.entry.a(), l.entry.b(), l.entry.c()} : put;
        int sx = x + w / 2 - 47;
        for (int i = 0; i < 3; i++) {
            int slot = i;
            int cx = sx + i * 34;
            boolean on = !known && open && active == i;
            frame(g, cx, ty, 26, 26, on ? ForgeUi.COL_GOLD : known ? 0xFF6A9A50 : 0xFF6A4A8C, on ? 0xFF3E2658 : 0xFF181020);
            ItemStack s = icon(r, shown[i]);
            if (s.isEmpty()) {
                g.drawCenteredString(font, "?", cx + 13, ty + 9, 0xFF8A6AB0);
            } else {
                item(g, s, 1, cx + 5, ty + 5);
            }
            if (!known && open) {
                zone(cx, ty, 26, 26, () -> {
                    active = slot;
                    put[slot] = -1;
                });
            }
        }
        ty += 31;
        if (!open) {
            wrapped(g, Component.translatable("screen.mod_template.research.need_level", r.numbers().level()), x, ty, w, ForgeUi.COL_RED);
            return;
        }
        if (known) {
            List<StationRecipe.Part> need = new ArrayList<>(Research.powders(r, shown));
            need.add(new StationRecipe.Part(Ingredient.of(Items.GLASS_BOTTLE), r.result().getCount()));
            boolean ready = minecraft.player.getAbilities().instabuild || Stock.has(minecraft.player.getInventory(), need, 0);
            ty = wrapped(g, Component.translatable("screen.mod_template.research.known"), x, ty, w, ForgeUi.COL_MUTED) + 4;
            button(g, x, ty, w, Component.translatable("screen.mod_template.research.make"), ready, () -> send(Research.What.MAKE, l, 0, 0, 0));
            List<StationRecipe.Part> paper = List.of(new StationRecipe.Part(Ingredient.of(Items.PAPER), 1), new StationRecipe.Part(Ingredient.of(Items.INK_SAC), 1));
            boolean write = minecraft.player.getAbilities().instabuild || Stock.has(minecraft.player.getInventory(), paper, 0);
            button(g, x, ty + 20, w, Component.translatable("screen.mod_template.research.write"), write, 0xFF4A4080, () -> send(Research.What.WRITE, l, 0, 0, 0));
            wrapped(g, Component.translatable("screen.mod_template.research.write_hint"), x, ty + 41, w, ForgeUi.COL_MUTED);
            return;
        }
        // the powders to choose from, with how many are carried
        int n = r.parts().size();
        int px = x + w / 2 - n * 22 / 2;
        for (int i = 0; i < n; i++) {
            int powder = i;
            int have = Stock.count(minecraft.player.getInventory(), r.parts().get(i), 0);
            int cx = px + i * 22;
            boolean hover = over(cx, ty, 20, 20);
            frame(g, cx, ty, 20, 20, hover ? 0xFFFFFFFF : have > 0 ? 0xFF6A4A8C : 0xFF883C44, have > 0 ? 0xFF221632 : 0xFF2E161C);
            item(g, icon(r, i), Math.min(have, 99), cx + 2, ty + 2);
            zone(cx, ty, 20, 20, () -> {
                put[active] = powder;
                for (int k = 1; k <= 3; k++) {
                    if (put[(active + k) % 3] < 0) {
                        active = (active + k) % 3;
                        break;
                    }
                }
            });
        }
        ty += 24;
        boolean full = put[0] >= 0 && put[1] >= 0 && put[2] >= 0;
        boolean ready = full && (minecraft.player.getAbilities().instabuild
            || Stock.has(minecraft.player.getInventory(), Research.powders(r, put), 0));
        button(g, x, ty, w, Component.translatable(full && !ready ? "screen.mod_template.research.no_powder" : "screen.mod_template.research.try"), ready,
            () -> send(Research.What.TRY, l, put[0], put[1], put[2]));
        ty += 20;
        List<Mix> tries = l.entry.tries();
        if (tries.isEmpty()) {
            wrapped(g, Component.translatable("screen.mod_template.research.how"), x, ty, w, ForgeUi.COL_MUTED);
            return;
        }
        // earlier tries, the last one first: ● stands right, ○ belongs elsewhere
        for (int i = tries.size() - 1; i >= 0 && ty + 16 <= bottom - 2; i--) {
            Mix m = tries.get(i);
            int cx = x + 6;
            for (int p : new int[]{m.a(), m.b(), m.c()}) {
                item(g, icon(r, p), 1, cx, ty);
                cx += 18;
            }
            for (int k = 0; k < 3; k++) {
                int color = k < m.right() ? 0xFF62D860 : k < m.right() + m.near() ? 0xFFFFC040 : 0xFF4A3A58;
                frame(g, cx + 8 + k * 11, ty + 4, 8, 8, 0xFF0C0610, color);
            }
            if (over(cx + 6, ty, 36, 16)) {
                tip(List.of(Component.translatable("screen.mod_template.research.right", m.right()),
                    Component.translatable("screen.mod_template.research.near", m.near())));
            }
            boolean again = over(x, ty, w, 16);
            if (again) {
                g.fill(x, ty, x + w, ty + 16, 0x18FFFFFF);
            }
            zone(x, ty, w, 16, () -> {
                put[0] = m.a();
                put[1] = m.b();
                put[2] = m.c();
            });
            ty += 17;
        }
    }

    private void send(Research.What what, Line l, int a, int b, int c) {
        if (ask()) {
            ClientPlayNetworking.send(new Research.Do(pos, what, l.entry.recipe(), a, b, c));
        }
    }
}
