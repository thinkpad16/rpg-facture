package com.example.mod_template.client.masters;

import com.example.mod_template.client.profession.ProfessionProgress;
import com.example.mod_template.client.smith.ForgeUi;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.royal.Masterwork;
import com.example.mod_template.royal.Mastery;
import com.example.mod_template.royal.Stock;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

/** The royal table: a tab for every profession, its works on the left, and what the chosen one takes on the right. */
final class MasterworkScreen extends WorkScreen {

    private static final int COLS = 5;
    private Masterwork.Open data;
    /** Null is the tab of works any master may make. */
    @Nullable
    private Profession tab;
    @Nullable
    private ResourceLocation chosen;

    MasterworkScreen(Masterwork.Open data) {
        super(Component.translatable("block.mod_template.masterwork_table"), data.pos(), ForgeUi.PlaqueTheme.CRIMSON_DRAGON);
        this.data = data;
        List<Profession> mine = ProfessionProgress.chosenProfessions();
        this.tab = mine.isEmpty() ? Profession.BLACKSMITH : mine.get(0);
    }

    void update(Masterwork.Open now) {
        data = now;
    }

    private int level(@Nullable Profession p) {
        if (minecraft.player.getAbilities().instabuild) {
            return Profession.MAX_LEVEL;
        }
        if (p != null) {
            return Math.max(0, ProfessionProgress.levelIn(p));
        }
        int best = 0;
        for (Profession any : Profession.values()) {
            best = Math.max(best, ProfessionProgress.levelIn(any));
        }
        return best;
    }

    private List<RecipeHolder<StationRecipe>> works(StationRecipe.Kind kind) {
        String id = tab == null ? "" : tab.id();
        List<RecipeHolder<StationRecipe>> out = new ArrayList<>();
        for (RecipeHolder<StationRecipe> h : StationRecipes.of(kind)) {
            if (h.value().numbers().profession().equals(id)) {
                out.add(h);
            }
        }
        out.sort(Comparator.<RecipeHolder<StationRecipe>>comparingInt(h -> h.value().numbers().level()).thenComparing(h -> h.id().toString()));
        return out;
    }

    @Override
    protected void draw(GuiGraphics g, int x, int y) {
        if (data.bank()) {
            Component coins = data.coins() < 0 ? Component.translatable("screen.mod_template.masters.bank_silent")
                : Component.translatable("screen.mod_template.masters.coins", data.coins());
            ForgeUi.drawPill(g, font, x + W - 8 - ForgeUi.pillWidth(font, coins), y + 6, coins, 0xC03A2A10, ForgeUi.COL_GOLD, ForgeUi.COL_GOLD);
        }
        // the professions as icons: seven words would not fit
        int tx = x + 8;
        for (int i = 0; i <= Profession.values().length; i++) {
            Profession p = i < Profession.values().length ? Profession.values()[i] : null;
            boolean on = p == tab;
            boolean hover = over(tx, y + 25, 20, 20);
            frame(g, tx, y + 25, 20, 20, on ? ForgeUi.COL_GOLD : hover ? 0xFFFFFFFF : 0xFF000000 | (p == null ? 0x8A7A50 : p.color()), on ? 0xFF4A1A2C : 0xFF1A1018);
            ItemStack icon = p == null ? new ItemStack(net.minecraft.world.item.Items.NETHER_STAR)
                : new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(p.icon())));
            g.renderItem(icon, tx + 2, y + 27);
            if (hover) {
                tip(List.of(p == null ? Component.translatable("screen.mod_template.masters.any") : Component.translatable(p.translationKey()),
                    Component.translatable("screen.mod_template.masters.level", level(p)).withStyle(ChatFormatting.GRAY)));
            }
            zone(tx, y + 25, 20, 20, () -> {
                tab = p;
                chosen = null;
            });
            tx += 23;
        }
        Component name = tab == null ? Component.translatable("screen.mod_template.masters.any") : Component.translatable(tab.translationKey());
        fit(g, name, tx + 4, y + 31, x + W - 10 - tx - 4, tab == null ? ForgeUi.COL_GOLD : 0xFF000000 | tab.color());

        List<RecipeHolder<StationRecipe>> works = works(StationRecipe.Kind.MASTERWORK);
        List<RecipeHolder<StationRecipe>> ranks = works(StationRecipe.Kind.MASTERY);
        RecipeHolder<StationRecipe> picked = null;
        for (List<RecipeHolder<StationRecipe>> list : List.of(works, ranks)) {
            for (RecipeHolder<StationRecipe> h : list) {
                picked = h.id().equals(chosen) ? h : picked;
            }
        }
        if (picked == null && !works.isEmpty()) {
            picked = works.get(0);
        }

        int gx = x + 8;
        int gy = y + 52;
        int gw = COLS * 24 + 6;
        g.drawString(font, Component.translatable("screen.mod_template.masters.works"), gx, gy, ForgeUi.COL_CREAM, false);
        tray(g, gx, gy + 11, gw, 78);
        for (int i = 0; i < works.size() && i < COLS * 3; i++) {
            cell(g, works.get(i), gx + 4 + i % COLS * 24, gy + 15 + i / COLS * 24, works.get(i) == picked);
        }
        if (!ranks.isEmpty()) {
            int ry = gy + 95;
            g.drawString(font, Component.translatable("screen.mod_template.masters.mastery"), gx, ry, ForgeUi.COL_CREAM, false);
            tray(g, gx, ry + 11, gw, 32);
            for (int i = 0; i < ranks.size() && i < COLS; i++) {
                rank(g, ranks.get(i), gx + 4 + i * 24, ry + 16, ranks.get(i) == picked);
            }
            ProfessionProgress.Mastered m = ProfessionProgress.mastery(tab);
            wrapped(g, level(tab) < Profession.MAX_LEVEL ? Component.translatable("screen.mod_template.masters.mastery_locked", Profession.MAX_LEVEL)
                : Component.translatable("screen.mod_template.masters.mastery_xp", m.xp()), gx, ry + 47, gw, ForgeUi.COL_MUTED);
        }
        if (picked != null) {
            details(g, picked, gx + gw + 6, y + 52, x + W - 8 - (gx + gw + 6), H - 60);
        }
    }

    private void cell(GuiGraphics g, RecipeHolder<StationRecipe> h, int x, int y, boolean on) {
        StationRecipe r = h.value();
        boolean open = level(tab) >= r.numbers().level();
        boolean ready = open && Stock.has(minecraft.player.getInventory(), r.parts(), 0);
        frame(g, x, y, 22, 22, on ? ForgeUi.COL_GOLD : ready ? 0xFF52B864 : open ? 0xFF6A4A58 : 0xFF883C44, ready ? 0xFF1E3E28 : open ? 0xFF281820 : 0xFF361A20);
        item(g, r.result(), r.result().getCount(), x + 3, y + 3);
        if (!open) {
            g.fill(x + 1, y + 1, x + 21, y + 21, 0x841A0A0E);
            String n = String.valueOf(r.numbers().level());
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.drawString(font, n, x + 20 - font.width(n), y + 12, 0xFFFFB0A0, true);
            g.pose().popPose();
        }
        zone(x, y, 22, 22, () -> chosen = h.id());
    }

    private void rank(GuiGraphics g, RecipeHolder<StationRecipe> h, int x, int y, boolean on) {
        int rank = h.value().numbers().level();
        int have = ProfessionProgress.mastery(tab).rank();
        boolean done = have >= rank;
        boolean next = have + 1 == rank && level(tab) >= Profession.MAX_LEVEL;
        boolean hover = over(x, y, 22, 22);
        frame(g, x, y, 22, 22, on ? ForgeUi.COL_GOLD : hover ? 0xFFFFFFFF : done ? 0xFFE6B85C : next ? 0xFFB87050 : 0xFF4A3440,
            done ? 0xFF5A3A12 : next ? 0xFF3A2018 : 0xFF1E1418);
        g.drawCenteredString(font, Mastery.roman(rank), x + 11, y + 7, done ? 0xFFFFE27A : next ? ForgeUi.COL_CREAM : 0xFF7A6870);
        zone(x, y, 22, 22, () -> chosen = h.id());
    }

    private void details(GuiGraphics g, RecipeHolder<StationRecipe> h, int x, int y, int w, int h0) {
        tray(g, x, y, w, h0);
        StationRecipe r = h.value();
        StationRecipe.Numbers n = r.numbers();
        boolean mastery = r.kind() == StationRecipe.Kind.MASTERY;
        int ix = x + 6;
        int iw = w - 12;
        int iy = y + 6;
        ForgeUi.drawItemSocket(g, ix, iy, ItemStack.EMPTY, theme);
        item(g, r.result(), r.result().getCount(), ix + 1, iy + 1);
        Component name = mastery ? Component.translatable("screen.mod_template.masters.rank", Mastery.roman(n.level())) : r.result().getHoverName();
        int ny = iy;
        for (var line : font.split(name, iw - 24)) {
            g.drawString(font, line, ix + 23, ny, 0xFFFFF0C8, true);
            ny += 10;
        }
        iy = Math.max(iy + 22, ny + 2);

        boolean creative = minecraft.player.getAbilities().instabuild;
        ProfessionProgress.Mastered m = ProfessionProgress.mastery(tab);
        boolean open;
        if (mastery) {
            iy = wrapped(g, Component.translatable("screen.mod_template.masters.rank_gives"), ix, iy, iw, ForgeUi.COL_MUTED) + 2;
            boolean waits = m.rank() + 1 == n.level() && com.example.mod_template.client.quest.ClientQuests.rankWaits(tab);
            open = level(tab) >= Profession.MAX_LEVEL && m.rank() + 1 == n.level() && m.xp() >= Mastery.price(r) && !waits;
            if (waits) {
                need(g, Component.translatable("screen.mod_template.masters.quest"), "!", false, ix, iy, iw);
                iy += 13;
            }
            if (m.rank() < n.level()) {
                need(g, Component.translatable("screen.mod_template.masters.xp"), brief(m.xp()) + "/" + brief(Mastery.price(r)), m.xp() >= Mastery.price(r), ix, iy, iw);
                iy += 13;
            }
        } else {
            open = level(tab) >= n.level();
            need(g, Component.translatable("screen.mod_template.masters.needs_level"), level(tab) + "/" + n.level(), open, ix, iy, iw);
            iy += 13;
        }
        boolean all = true;
        for (StationRecipe.Part p : r.parts()) {
            int have = Stock.count(minecraft.player.getInventory(), p, 0);
            boolean enough = creative || have >= p.count();
            all &= enough;
            ItemStack pic = p.ingredient().getItems().length == 0 ? ItemStack.EMPTY : p.ingredient().getItems()[0];
            g.fill(ix, iy, ix + iw, iy + 17, enough ? 0x401E4428 : 0x40441A22);
            item(g, pic, 1, ix + 1, iy);
            String count = Math.min(have, 999) + "/" + p.count();
            fit(g, pic.getHoverName(), ix + 20, iy + 4, iw - 26 - font.width(count), ForgeUi.COL_CREAM);
            g.drawString(font, count, ix + iw - 3 - font.width(count), iy + 4, enough ? ForgeUi.COL_GREEN : ForgeUi.COL_RED, true);
            iy += 18;
        }
        boolean rich = true;
        if (data.bank() && n.coins() > 0) {
            rich = creative || data.coins() >= n.coins();
            need(g, Component.translatable("screen.mod_template.masters.price"), String.valueOf(n.coins()), rich, ix, iy + 1, iw);
        }
        boolean done = mastery && m.rank() >= n.level();
        Component text = done ? Component.translatable("screen.mod_template.masters.done")
            : mastery && m.rank() + 1 < n.level() ? Component.translatable("screen.mod_template.masters.rank_first", Mastery.roman(m.rank() + 1))
            : Component.translatable(mastery ? "screen.mod_template.masters.raise" : "screen.mod_template.masters.make");
        button(g, ix, y + h0 - 21, iw, text, !done && open && all && rich, () -> {
            if (ask()) {
                ClientPlayNetworking.send(new Masterwork.Make(pos, h.id()));
            }
        });
    }

    private void need(GuiGraphics g, Component what, String value, boolean ok, int x, int y, int w) {
        fit(g, what, x, y + 1, w - 6 - font.width(value), ForgeUi.COL_CREAM);
        g.drawString(font, value, x + w - 3 - font.width(value), y + 1, ok ? ForgeUi.COL_GREEN : ForgeUi.COL_RED, true);
    }

    /** «450k» for big sums of experience. */
    private static String brief(long n) {
        return n >= 10_000 ? n / 1000 + "k" : String.valueOf(n);
    }
}
