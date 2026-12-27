package com.example.mod_template.client.masters;

import com.example.mod_template.client.profession.ProfessionProgress;
import com.example.mod_template.client.smith.ForgeUi;
import com.example.mod_template.craft.Stars;
import com.example.mod_template.orders.OrderPayloads.Do;
import com.example.mod_template.orders.OrderPayloads.Open;
import com.example.mod_template.orders.OrderPayloads.Royal;
import com.example.mod_template.orders.OrderPayloads.View;
import com.example.mod_template.orders.OrderPayloads.What;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.royal.Stock;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

/** The order board: orders for me, all, mine and the king's, on the left; what the chosen one asks and pays on the right. */
final class OrderBoardScreen extends WorkScreen {

    private enum Tab {
        FOR_ME, ALL, MINE, ROYAL
    }

    private static final int ROWS = 7;
    private static final int LIST = 214;

    private Open data;
    private final List<View> orders = new ArrayList<>();
    private final OrderCatalog catalog = new OrderCatalog();
    private Tab tab = Tab.FOR_ME;
    private String chosen = "";
    private boolean looked;

    OrderBoardScreen(Open data) {
        super(Component.translatable("block.mod_template.order_board"), data.pos(), ForgeUi.PlaqueTheme.IRON_BRASS);
        this.data = data;
    }

    void update(Open now) {
        data = now;
        orders.clear();
    }

    void add(List<View> some) {
        orders.addAll(some);
    }

    Open data() {
        return data;
    }

    OrderCatalog catalog() {
        return catalog;
    }

    long mine() {
        return orders.stream().filter(View::mine).count();
    }

    private List<View> shown(Tab t) {
        String me = minecraft.player.getGameProfile().getName();
        return orders.stream().filter(o -> switch (t) {
            case FOR_ME -> !o.mine() && (o.only().isEmpty() || o.only().equalsIgnoreCase(me))
                && (o.only().equalsIgnoreCase(me) || catalog.canMake(o.want()));
            case MINE -> o.mine();
            default -> true;
        }).toList();
    }

    @Override
    protected void draw(GuiGraphics g, int x, int y) {
        if (!looked && !orders.isEmpty()) {
            looked = true;
            tab = shown(Tab.FOR_ME).isEmpty() ? data.royals().isEmpty() ? Tab.ALL : Tab.ROYAL : Tab.FOR_ME;
        } else if (!looked && !data.royals().isEmpty() && tab == Tab.FOR_ME) {
            tab = Tab.ROYAL;
        }
        if (data.coins() >= 0) {
            Component coins = Component.translatable("screen.mod_template.masters.coins", data.coins());
            ForgeUi.drawPill(g, font, x + W - 8 - ForgeUi.pillWidth(font, coins), y + 6, coins, 0xC03A2A10, ForgeUi.COL_GOLD, ForgeUi.COL_GOLD);
        }
        int tx = x + 8;
        for (Tab t : Tab.values()) {
            int n = t == Tab.ROYAL ? (int) data.royals().stream().filter(r -> !r.closed()).count()
                : t == Tab.MINE ? (int) mine() + (data.parcels().isEmpty() ? 0 : 1) : shown(t).size();
            MutableComponent name = Component.translatable("screen.mod_template.orders.tab." + t.name().toLowerCase(java.util.Locale.ROOT));
            tx = tab(g, tx, y + 25, n > 0 ? name.append(" " + n) : name, t == tab, () -> {
                tab = t;
                scroll = 0;
                chosen = "";
                looked = true;
            });
        }
        Component create = Component.translatable("screen.mod_template.orders.new");
        int cw = font.width(create) + 12;
        button(g, x + W - 8 - cw, y + 24, cw, create, mine() < data.limit(), () -> minecraft.setScreen(new OrderNewScreen(this)));

        int lx = x + 8;
        int ly = y + 44;
        int rows = ROWS;
        if (tab == Tab.MINE && !data.parcels().isEmpty()) {
            parcels(g, lx, ly);
            ly += 26;
            rows--;
        }
        tray(g, lx, ly, LIST, rows * 25 + 4);
        int dx = lx + LIST + 6;
        int dw = x + W - 8 - dx;
        tray(g, dx, y + 44, dw, H - 52);
        if (tab == Tab.ROYAL) {
            royals(g, lx, ly, rows, dx, y + 44, dw, H - 52);
        } else {
            players(g, shown(tab), lx, ly, rows, dx, y + 44, dw, H - 52);
        }
    }

    private void parcels(GuiGraphics g, int x, int y) {
        frame(g, x, y, LIST, 23, ForgeUi.COL_GOLD, 0xFF2E2210);
        Component take = Component.translatable("screen.mod_template.orders.collect");
        int bw = font.width(take) + 12;
        int room = (LIST - bw - 12) / 18;
        for (int i = 0; i < data.parcels().size() && i < room; i++) {
            item(g, data.parcels().get(i), data.parcels().get(i).getCount(), x + 4 + i * 18, y + 4);
        }
        button(g, x + LIST - bw - 3, y + 3, bw, take, true, () -> send(What.COLLECT, 0, Do.NO_RECIPE));
    }

    private void row(GuiGraphics g, int x, int y, boolean on, boolean dim, ItemStack icon, int count, Component name, Component under,
                     List<ItemStack> pay, Runnable click) {
        boolean hover = over(x, y, LIST - 8, 24);
        frame(g, x, y, LIST - 8, 24, on ? ForgeUi.COL_GOLD : hover ? theme.rimHi : 0xFF4A3A26, on ? 0xFF3C2C16 : 0xFF221A12);
        item(g, icon, count, x + 4, y + 4);
        int paid = Math.min(4, pay.size());
        int px = x + LIST - 12 - paid * 17;
        for (int i = 0; i < paid; i++) {
            item(g, pay.get(i), pay.get(i).getCount(), px + i * 17, y + 4);
        }
        fit(g, name, x + 24, y + 3, px - x - 28, dim ? 0xFF8A7E6C : ForgeUi.COL_CREAM);
        fit(g, under, x + 24, y + 13, px - x - 28, 0xFFB09870);
        zone(x, y, LIST - 8, 24, click);
    }

    // ---------------------------------------------------------------- players' orders

    private Component stars(int stars) {
        return stars <= 0 ? Component.translatable("screen.mod_template.orders.any_stars") : Component.literal(Stars.text(stars));
    }

    private static Component left(long until) {
        long hours = Math.max(0, (until - System.currentTimeMillis()) / 3_600_000);
        return hours >= 24 ? Component.translatable("screen.mod_template.orders.days", hours / 24)
            : Component.translatable("screen.mod_template.orders.hours", hours);
    }

    private void players(GuiGraphics g, List<View> list, int lx, int ly, int rows, int dx, int dy, int dw, int dh) {
        View picked = null;
        for (View o : list) {
            picked = ("o" + o.id()).equals(chosen) ? o : picked;
        }
        picked = picked == null && !list.isEmpty() ? list.get(0) : picked;
        scrollbar(g, lx + LIST - 4, ly + 2, rows * 25, list.size(), rows);
        for (int i = 0; i < rows && i + scroll < list.size(); i++) {
            View o = list.get(i + scroll);
            row(g, lx + 2, ly + 2 + i * 25, o == picked, false, o.want(), o.count(), o.want().getHoverName(),
                stars(o.stars()).copy().append(" · ").append(left(o.until())), o.pay(), () -> chosen = "o" + o.id());
        }
        if (picked == null) {
            wrapped(g, Component.translatable("screen.mod_template.orders.empty." + tab.name().toLowerCase(java.util.Locale.ROOT)),
                lx + 8, ly + 8, LIST - 16, ForgeUi.COL_MUTED);
            wrapped(g, Component.translatable("screen.mod_template.orders.how", data.limit(), data.days()), dx + 6, dy + 6, dw - 12, ForgeUi.COL_MUTED);
            return;
        }
        View o = picked;
        int ix = dx + 6;
        int iw = dw - 12;
        int iy = head(g, o.want(), o.count(), o.want().getHoverName(), ix, dy + 6, iw);
        iy = pair(g, "quality", stars(o.stars()), ix, iy, iw);
        iy = pair(g, "from", Component.literal(o.owner()), ix, iy, iw);
        if (!o.only().isEmpty()) {
            iy = pair(g, "only", Component.literal(o.only()), ix, iy, iw);
        }
        iy = pair(g, "left", left(o.until()), ix, iy, iw);
        for (OrderCatalog.Entry e : catalog.makers(o.want()).stream().limit(1).toList()) {
            iy = pair(g, "maker", Component.translatable(e.profession().translationKey()).append(" " + e.level()), ix, iy, iw);
        }
        iy = pay(g, o.pay(), o.coins(), ix, iy + 2, iw);
        int by = dy + dh - 21;
        if (o.mine()) {
            button(g, ix, by, iw, Component.translatable("screen.mod_template.orders.cancel"), true, 0xFF8A3030, () -> send(What.CANCEL, o.id(), Do.NO_RECIPE));
            return;
        }
        int have = 0;
        int same = 0;
        for (ItemStack s : minecraft.player.getInventory().items) {
            same += com.example.mod_template.orders.Order.same(o.want(), s) ? s.getCount() : 0;
            have += com.example.mod_template.orders.Order.same(o.want(), s) && Stock.fit(s, o.stars()) ? s.getCount() : 0;
        }
        recipe(g, o.want(), ix, by - 19, iw);
        // there, but not good enough: the button stays alive, the server says what is wrong with it
        boolean unfit = have < o.count() && same >= o.count();
        button(g, ix, by, iw, Component.translatable(unfit ? "screen.mod_template.orders.unfit" : "screen.mod_template.orders.deliver",
            Math.min(have, o.count()), o.count()), unfit || have >= o.count(),
            () -> send(What.DELIVER, o.id(), Do.NO_RECIPE));
    }

    // ---------------------------------------------------------------- the king's

    private void royals(GuiGraphics g, int lx, int ly, int rows, int dx, int dy, int dw, int dh) {
        List<RecipeHolder<StationRecipe>> list = new ArrayList<>();
        List<Boolean> closed = new ArrayList<>();
        for (Royal r : data.royals()) {
            for (RecipeHolder<StationRecipe> h : StationRecipes.of(StationRecipe.Kind.ROYAL_ORDER)) {
                if (h.id().equals(r.recipe())) {
                    list.add(h);
                    closed.add(r.closed());
                }
            }
        }
        int picked = list.isEmpty() ? -1 : 0;
        for (int i = 0; i < list.size(); i++) {
            picked = ("r" + list.get(i).id()).equals(chosen) ? i : picked;
        }
        scrollbar(g, lx + LIST - 4, ly + 2, rows * 25, list.size(), rows);
        for (int i = 0; i < rows && i + scroll < list.size(); i++) {
            RecipeHolder<StationRecipe> h = list.get(i + scroll);
            StationRecipe r = h.value();
            boolean done = closed.get(i + scroll);
            ItemStack first = icon(r.input());
            MutableComponent name = first.getHoverName().copy();
            if (r.parts().size() > 1) {
                name.append(" +" + (r.parts().size() - 1));
            }
            Profession p = Profession.byId(r.numbers().profession());
            Component under = done ? Component.translatable("screen.mod_template.orders.done")
                : stars(r.numbers().quality()).copy().append(p == null ? "" : " · ").append(p == null ? Component.empty() : Component.translatable(p.translationKey()));
            row(g, lx + 2, ly + 2 + i * 25, i + scroll == picked, done, first, r.input().count(), name, under, List.of(r.result()),
                () -> chosen = "r" + h.id());
        }
        if (picked < 0) {
            wrapped(g, Component.translatable("screen.mod_template.orders.empty.royal"), lx + 8, ly + 8, LIST - 16, ForgeUi.COL_MUTED);
            wrapped(g, Component.translatable("screen.mod_template.orders.royal_how"), dx + 6, dy + 6, dw - 12, ForgeUi.COL_MUTED);
            return;
        }
        RecipeHolder<StationRecipe> h = list.get(picked);
        StationRecipe r = h.value();
        int ix = dx + 6;
        int iw = dw - 12;
        int iy = dy + 6;
        g.drawString(font, Component.translatable("screen.mod_template.orders.king_asks"), ix, iy, ForgeUi.COL_GOLD, true);
        iy += 13;
        iy = pair(g, "quality", stars(r.numbers().quality()), ix, iy, iw);
        boolean all = true;
        for (StationRecipe.Part part : r.parts()) {
            int have = Stock.count(minecraft.player.getInventory(), part, r.numbers().quality());
            boolean enough = have >= part.count();
            all &= enough;
            ItemStack pic = icon(part);
            g.fill(ix, iy, ix + iw, iy + 17, enough ? 0x401E4428 : 0x40441A22);
            item(g, pic, 1, ix + 1, iy);
            String count = Math.min(have, 999) + "/" + part.count();
            fit(g, pic.getHoverName(), ix + 20, iy + 4, iw - 26 - font.width(count), ForgeUi.COL_CREAM);
            g.drawString(font, count, ix + iw - 3 - font.width(count), iy + 4, enough ? ForgeUi.COL_GREEN : ForgeUi.COL_RED, true);
            iy += 18;
        }
        iy = pay(g, List.of(r.result()), 0, ix, iy + 2, iw);
        if (iy + 30 < dy + dh - 24) {
            wrapped(g, Component.translatable("screen.mod_template.orders.royal_daily"), ix, iy + 2, iw, ForgeUi.COL_MUTED);
        }
        boolean done = closed.get(picked);
        button(g, ix, dy + dh - 21, iw, Component.translatable(done ? "screen.mod_template.orders.done" : "screen.mod_template.orders.royal_deliver"),
            all && !done, () -> send(What.ROYAL, 0, h.id()));
    }

    private static ItemStack icon(StationRecipe.Part part) {
        ItemStack[] all = part.ingredient().getItems();
        return all.length == 0 ? ItemStack.EMPTY : all[(int) (net.minecraft.Util.getMillis() / 1200 % all.length)];
    }

    // ---------------------------------------------------------------- parts of the right side

    private int head(GuiGraphics g, ItemStack stack, int count, Component name, int x, int y, int w) {
        ForgeUi.drawItemSocket(g, x, y, ItemStack.EMPTY, theme);
        item(g, stack, count, x + 1, y + 1);
        int ny = y;
        for (var line : font.split(name, w - 24)) {
            g.drawString(font, line, x + 23, ny, 0xFFFFF0C8, true);
            ny += 10;
        }
        return Math.max(y + 22, ny + 3);
    }

    private int pair(GuiGraphics g, String key, Component value, int x, int y, int w) {
        Component name = Component.translatable("screen.mod_template.orders." + key);
        g.drawString(font, name, x, y, ForgeUi.COL_MUTED, false);
        int room = w - font.width(name) - 4;
        int vw = Math.min(room, font.width(value));
        fit(g, value, x + w - vw, y, room, ForgeUi.COL_CREAM);
        return y + 11;
    }

    private int pay(GuiGraphics g, List<ItemStack> pay, long coins, int x, int y, int w) {
        g.drawString(font, Component.translatable("screen.mod_template.orders.pay"), x, y, ForgeUi.COL_GOLD, false);
        y += 11;
        int cols = Math.max(1, w / 18);
        for (int i = 0; i < pay.size(); i++) {
            item(g, pay.get(i), pay.get(i).getCount(), x + i % cols * 18, y + i / cols * 18);
        }
        y += (pay.size() + cols - 1) / cols * 18;
        if (coins > 0) {
            g.drawString(font, Component.translatable("screen.mod_template.masters.coins", coins), x, y + 1, ForgeUi.COL_GOLD, true);
            y += 12;
        } else if (pay.isEmpty()) {
            g.drawString(font, Component.translatable("screen.mod_template.orders.free"), x, y + 1, ForgeUi.COL_MUTED, false);
            y += 12;
        }
        return y;
    }

    private void recipe(GuiGraphics g, ItemStack want, int x, int y, int w) {
        if (com.example.mod_template.client.compat.RecipeViewer.PRESENT) {
            button(g, x, y, w, Component.translatable("screen.mod_template.orders.recipe"), true, 0xFF4A4060,
                () -> com.example.mod_template.client.compat.emi.EmiOpen.recipes(want));
        }
    }

    private void send(What what, int id, ResourceLocation recipe) {
        if (ask()) {
            ClientPlayNetworking.send(new Do(pos, what, id, recipe));
        }
    }
}
