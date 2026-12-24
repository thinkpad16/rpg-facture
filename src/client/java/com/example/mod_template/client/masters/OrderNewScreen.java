package com.example.mod_template.client.masters;

import com.example.mod_template.client.smith.ForgeUi;
import com.example.mod_template.orders.OrderPayloads;
import com.example.mod_template.orders.OrderPayloads.Create;
import com.example.mod_template.orders.OrderPayloads.Paid;
import com.example.mod_template.profession.Profession;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** A new order: pick the thing, how many and how good, put stacks of the own bag down as payment, hang it up. */
final class OrderNewScreen extends WorkScreen {

    private static final int COLS = 9;
    private static final int ROWS = 3;

    private final OrderBoardScreen board;
    private EditBox search;
    private EditBox coins;
    private EditBox only;
    private Profession filter;
    private OrderCatalog.Entry want;
    private int count = 1;
    private int stars;
    private final Set<Integer> pay = new LinkedHashSet<>();

    OrderNewScreen(OrderBoardScreen board) {
        super(Component.translatable("screen.mod_template.orders.new_title"), board.data().pos(), ForgeUi.PlaqueTheme.IRON_BRASS);
        this.board = board;
    }

    OrderBoardScreen board() {
        return board;
    }

    @Override
    protected void init() {
        search = box(x0() + 9, y0() + 47, 166, search, 32, "screen.mod_template.orders.search");
        only = box(x0() + 247, y0() + 104, 117, only, OrderPayloads.NAME, "screen.mod_template.orders.only_hint");
        coins = box(x0() + 247, y0() + 124, 117, coins, 9, "screen.mod_template.orders.coins_hint");
        coins.setFilter(s -> s.chars().allMatch(Character::isDigit));
        coins.visible = board.data().coins() >= 0;
        search.setResponder(s -> scroll = 0);
    }

    private EditBox box(int x, int y, int w, EditBox was, int max, String hint) {
        EditBox b = new EditBox(font, x, y, w, 14, was, Component.translatable(hint));
        b.setMaxLength(max);
        b.setHint(Component.translatable(hint).withStyle(ChatFormatting.DARK_GRAY));
        if (was != null) {
            b.setValue(was.getValue());
        }
        return addRenderableWidget(b);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(board);
    }

    @Override
    protected void draw(GuiGraphics g, int x, int y) {
        int tx = x + 8;
        for (Profession p : Profession.values()) {
            boolean on = p == filter;
            boolean hover = over(tx, y + 25, 20, 20);
            frame(g, tx, y + 25, 20, 20, on ? ForgeUi.COL_GOLD : hover ? 0xFFFFFFFF : 0xFF000000 | p.color(), on ? 0xFF4A3414 : 0xFF1C1610);
            g.renderItem(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(p.icon()))), tx + 2, y + 27);
            if (hover) {
                tip(List.of(Component.translatable(p.translationKey())));
            }
            zone(tx, y + 25, 20, 20, () -> {
                filter = on ? null : p;
                scroll = 0;
            });
            tx += 24;
        }
        // what
        List<OrderCatalog.Entry> found = board.catalog().find(search.getValue(), filter);
        int gx = x + 8;
        int gy = y + 64;
        tray(g, gx, gy, COLS * 19 + 9, ROWS * 19 + 5);
        scrollbar(g, gx + COLS * 19 + 5, gy + 2, ROWS * 19, (found.size() + COLS - 1) / COLS, ROWS);
        for (int i = 0; i < COLS * ROWS; i++) {
            int at = scroll * COLS + i;
            if (at >= found.size()) {
                break;
            }
            OrderCatalog.Entry e = found.get(at);
            int cx = gx + 3 + i % COLS * 19;
            int cy = gy + 3 + i / COLS * 19;
            boolean hover = over(cx, cy, 18, 18);
            frame(g, cx, cy, 18, 18, e == want ? ForgeUi.COL_GOLD : hover ? 0xFFFFFFFF : 0xFF4A3A26, e == want ? 0xFF4A3414 : 0xFF221A12);
            g.renderItem(e.stack(), cx + 1, cy + 1);
            if (hover) {
                tip(List.of(e.stack().getHoverName(), Component.translatable("screen.mod_template.orders.made_by",
                    Component.translatable(e.profession().translationKey()), e.level()).withStyle(ChatFormatting.GRAY)));
            }
            zone(cx, cy, 18, 18, () -> {
                want = e;
                count = Math.min(count, max());
            });
        }

        // payment, from the bag
        g.drawString(font, Component.translatable("screen.mod_template.orders.pay_pick", pay.size(), OrderPayloads.PAY), gx, y + 131, ForgeUi.COL_GOLD, false);
        for (int i = 0; i < 36; i++) {
            int slot = i < 27 ? i + 9 : i - 27; // the bag above, the belt below, as in the inventory
            int cx = gx + i % 9 * 19;
            int cy = y + 142 + i / 9 * 19 + (i >= 27 ? 3 : 0);
            ItemStack s = minecraft.player.getInventory().items.get(slot);
            boolean on = pay.contains(slot);
            if (on && s.isEmpty()) {
                pay.remove(slot);
                on = false;
            }
            frame(g, cx, cy, 18, 18, on ? ForgeUi.COL_GOLD : 0xFF4A3A26, on ? 0xFF5A4010 : 0xFF17120E);
            if (!s.isEmpty()) {
                item(g, s, s.getCount(), cx + 1, cy + 1);
                boolean was = on;
                zone(cx, cy, 18, 18, () -> {
                    if (was) {
                        pay.remove(slot);
                    } else if (pay.size() < OrderPayloads.PAY && s.getItem().canFitInsideContainerItems()) {
                        pay.add(slot);
                    }
                });
            }
        }

        // how many, how good, for whom
        int dx = x + 190;
        int dw = W - 198;
        tray(g, dx, y + 25, dw, H - 33);
        int ix = dx + 7;
        int iw = dw - 14;
        if (want == null) {
            wrapped(g, Component.translatable("screen.mod_template.orders.pick"), ix, y + 32, iw, ForgeUi.COL_MUTED);
        } else {
            ForgeUi.drawItemSocket(g, ix, y + 31, ItemStack.EMPTY, theme);
            item(g, want.stack(), count, ix + 1, y + 32);
            int ny = y + 31;
            for (var line : font.split(want.stack().getHoverName(), iw - 24)) {
                g.drawString(font, line, ix + 23, ny, 0xFFFFF0C8, true);
                ny += 10;
            }
        }
        g.drawString(font, Component.translatable("screen.mod_template.orders.count"), ix, y + 60, ForgeUi.COL_MUTED, false);
        int step = hasShiftDown() ? 10 : 1;
        button(g, ix + 50, y + 56, 16, Component.literal("−"), count > 1, 0xFF4A4060, () -> count = Math.max(1, count - step));
        g.drawCenteredString(font, String.valueOf(count), ix + 82, y + 60, ForgeUi.COL_CREAM);
        button(g, ix + 98, y + 56, 16, Component.literal("+"), want != null && count < max(), 0xFF4A4060, () -> count = Math.min(max(), count + step));
        g.drawString(font, Component.translatable("screen.mod_template.orders.quality"), ix, y + 82, ForgeUi.COL_MUTED, false);
        for (int i = 1; i <= 4; i++) {
            int star = i;
            int sx = ix + 50 + i * 14 - 14;
            boolean hover = over(sx, y + 78, 14, 14);
            g.pose().pushPose();
            g.pose().translate(sx + 1, y + 78, 0);
            g.pose().scale(1.5f, 1.5f, 1f);
            g.drawString(font, "★", 0, 0, stars >= i ? 0xFFFFD04E : hover ? 0xFF9A8450 : 0xFF4A4038, true);
            g.pose().popPose();
            zone(sx, y + 78, 14, 14, () -> stars = stars == star ? 0 : star);
        }
        if (stars == 0) {
            fit(g, Component.translatable("screen.mod_template.orders.any_stars"), ix + 110, y + 82, iw - 110, ForgeUi.COL_MUTED);
        }
        fit(g, Component.translatable("screen.mod_template.orders.only"), ix, y + 107, 48, ForgeUi.COL_MUTED);
        if (coins.visible) {
            fit(g, Component.translatable("screen.mod_template.orders.coins"), ix, y + 127, 48, ForgeUi.COL_MUTED);
        }
        int ty = wrapped(g, Component.translatable("screen.mod_template.orders.pay_hint"), ix, y + 146, iw, ForgeUi.COL_MUTED);
        long money = money();
        boolean rich = money <= Math.max(0, board.data().coins());
        if (!rich) {
            wrapped(g, Component.translatable("screen.mod_template.orders.poor"), ix, ty, iw, ForgeUi.COL_RED);
        }
        int by = y + H - 29;
        Component back = Component.translatable("gui.back");
        button(g, ix, by, 50, back, true, 0xFF4A4060, this::onClose);
        button(g, ix + 54, by, iw - 54, Component.translatable("screen.mod_template.orders.hang"), want != null && rich, this::hang);
    }

    private int max() {
        return want == null ? 1 : Math.min(OrderPayloads.COUNT, Math.max(9, want.stack().getMaxStackSize()));
    }

    private long money() {
        return coins.visible && !coins.getValue().isEmpty() ? Long.parseLong(coins.getValue()) : 0;
    }

    private void hang() {
        if (!ask()) {
            return;
        }
        List<Paid> list = new ArrayList<>();
        for (int slot : pay) {
            list.add(new Paid(slot, minecraft.player.getInventory().items.get(slot).copy()));
        }
        ClientPlayNetworking.send(new Create(pos, want.stack(), count, stars, list, money(), only.getValue().trim()));
        minecraft.setScreen(board);
    }
}
