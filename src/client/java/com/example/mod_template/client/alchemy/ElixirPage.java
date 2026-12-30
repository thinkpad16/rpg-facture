package com.example.mod_template.client.alchemy;

import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.ether.Ether;
import com.example.mod_template.alchemy.ether.EtherContent;
import com.example.mod_template.alchemy.formula.Atlas;
import com.example.mod_template.alchemy.formula.Catalyst;
import com.example.mod_template.alchemy.formula.ElixirEffects;
import com.example.mod_template.alchemy.formula.Formula;
import com.example.mod_template.gather.GatherKind;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The page of the book where an elixir is put together: an ether, a powder, one or two catalysts, and under them what
 * comes of it, from the poorest quality to the best. The page across shows how it is brewed.
 */
final class ElixirPage {

    private static final int CATS = 7;
    private static final int CAT = 18;
    /** A catalyst makes room for the sign of its stat in the corner. */
    private static final float CAT_SIZE = 0.75f;

    /** What was put together last: the book opens on it. */
    private static Ether ether = Ether.WATER;
    private static GatherKind powder = GatherKind.HERB;
    @Nullable
    private static Catalyst first = Catalyst.SUGAR;
    @Nullable
    private static Catalyst second;

    /** How many of a thing the pockets, the chests and the table have. */
    interface Have {
        int count(ItemStack one);
    }

    private final Font font = Minecraft.getInstance().font;
    private final Have have;
    private final int level;
    /** What was already brewed on which ether, and how many catalysts that makes for each. */
    private final Set<String> atlas;
    private final int[] tried = new int[Ether.values().length];
    private final int catalysts;
    /** The ether advice was asked for last, and how many times over. */
    @Nullable
    private Ether asked;
    private int turn;

    ElixirPage(int level, Have have, List<String> atlas) {
        this.level = level;
        this.have = have;
        this.atlas = new HashSet<>(atlas);
        List<Catalyst> all = Catalyst.present();
        catalysts = all.size();
        for (Ether e : Ether.values()) {
            tried[e.ordinal()] = Atlas.count(this.atlas, e, all);
        }
    }

    static void show(Formula f) {
        ether = f.ether();
        powder = f.powder();
        first = f.first();
        second = f.second();
    }

    /** The formula on the page; null while it has no catalyst. */
    @Nullable
    Formula formula() {
        Catalyst a = first != null ? first : second;
        Catalyst b = first != null ? second : null;
        return a == null || !a.here() || b != null && !b.here() ? null : new Formula(ether, powder, a, b);
    }

    void render(GuiGraphics g, int x, int y, int mx, int my, List<Component> tip) {
        int cx = x + 12;
        Ether[] ethers = Ether.values();
        for (int i = 0; i < ethers.length; i++) {
            Ether e = ethers[i];
            int need = EtherContent.level(e);
            ItemStack flask = new ItemStack(EtherContent.flask(e));
            if (cell(g, cx + i * 14, y + 10, 14, 15, flask, 0.8125f, e == ether, need, mx, my)) {
                tip.add(flask.getHoverName().copy().withStyle(e.style()));
                tip.add(Component.translatable("tooltip.mod_template.ether.where." + e.id()).withStyle(ChatFormatting.GRAY));
                tip.add(Component.translatable(com.example.mod_template.alchemy.brew.Temper.of(e).key()).withStyle(ChatFormatting.GRAY));
                lines(tip, ElixirEffects.ether(e), 0, 3);
                had(tip, flask, need);
                if (level >= need && have.count(flask) == 0) {
                    tip.add(Component.translatable("screen.mod_template.elixirs.lamp").withStyle(ChatFormatting.YELLOW));
                }
                if (level >= need) {
                    known(tip, e);
                }
            }
            if (tried[i] > 0) { // so much of its atlas is filled
                g.pose().pushPose();
                g.pose().translate(0, 0, 210);
                g.fill(cx + i * 14, y + 10, cx + i * 14 + Math.max(1, 13 * tried[i] / catalysts), y + 11, dark(e));
                g.pose().popPose();
            }
        }
        int i = 0;
        for (GatherKind k : AlchemyContent.powders().keySet()) {
            ItemStack stack = new ItemStack(AlchemyContent.powder(k));
            if (cell(g, cx + i++ * 21, y + 27, 21, 17, stack, 0.875f, k == powder, 0, mx, my)) {
                tip.add(stack.getHoverName());
                tip.add(Formula.Twist.of(k).line().copy().withStyle(ChatFormatting.GOLD));
                had(tip, stack, 0);
            }
        }
        List<Catalyst> all = Catalyst.present();
        for (i = 0; i < all.size(); i++) {
            Catalyst c = all.get(i);
            ItemStack stack = new ItemStack(c.item());
            int px = cx + i % CATS * CAT;
            int py = y + 46 + i / CATS * CAT;
            boolean on = c == first || c == second;
            if (cell(g, px, py, CAT, CAT, stack, CAT_SIZE, on, c.level(), mx, my)) {
                tip.add(stack.getHoverName());
                lines(tip, ElixirEffects.catalyst(c), 0, 4);
                had(tip, stack, c.level());
                if (level >= c.level()) {
                    tip.add(Component.translatable(brewed(c) ? "screen.mod_template.atlas.tried" : "screen.mod_template.atlas.new")
                        .withStyle(brewed(c) ? ChatFormatting.DARK_GRAY : ChatFormatting.GOLD));
                }
            }
            if (brewed(c)) { // a bead in the ether's colour: this one is in the atlas
                g.pose().pushPose();
                g.pose().translate(0, 0, 210);
                g.fill(px + 12, py + 1, px + 16, py + 5, 0xFF3A2412);
                g.fill(px + 13, py + 2, px + 15, py + 4, 0xFF000000 | ether.color());
                g.pose().popPose();
            }
            if (on || level >= c.level()) {
                effect(g, ElixirEffects.catalyst(c), px + 9, py + 8, 8);
            }
        }
        Formula f = formula();
        int ly = y + 121;
        if (f == null) {
            book(g, Component.translatable("screen.mod_template.elixirs.pick"), x + 14, ly + 6, 122, 0xFF8A6A44, 4);
            return;
        }
        List<Row> rows = rows(f);
        ly -= 2; // four rows and two lines of words still end above the frame
        for (Row row : rows) {
            effect(g, row.effect, cx, ly, 11);
            String from = ElixirEffects.number(row.low);
            String to = ElixirEffects.number(row.high);
            String n = "+" + (from.equals(to) ? from : from + "–" + to) + "%";
            g.drawString(font, n, cx + 14, ly + 2, 0xFF2F6B24, false);
            fit(g, row.name, cx + 17 + font.width(n), ly + 2, 126 - 17 - font.width(n), 0xFF3A2412);
            if (BrewBookScreen.inside(mx, my, cx, ly, 126, 11)) {
                tip.add(Component.translatable("tooltip.mod_template.stat", n.substring(1, n.length() - 1), row.name).withStyle(ChatFormatting.BLUE));
                tip.add(Component.translatable("screen.mod_template.elixirs.stars").withStyle(ChatFormatting.GRAY));
            }
            ly += 11;
        }
        book(g, f.twist().line(), cx, ly, 126, 0xFF8A5A1C, rows.size() > 4 ? 1 : 2);
    }

    private boolean brewed(Catalyst c) {
        return atlas.contains(Atlas.pair(ether, c));
    }

    /** The ether's colour, darkened so that it is seen on the page. */
    private static int dark(Ether e) {
        int c = e.color();
        return 0xFF000000 | (c >> 16 & 255) * 5 / 8 << 16 | (c >> 8 & 255) * 5 / 8 << 8 | (c & 255) * 5 / 8;
    }

    /** How well an ether is known, and what the next step to it gives. */
    private void known(List<Component> tip, Ether e) {
        int n = tried[e.ordinal()];
        int step = Atlas.step(n, catalysts);
        tip.add(Component.translatable("screen.mod_template.atlas.count", n, catalysts).withStyle(ChatFormatting.GRAY));
        tip.add(step == Atlas.WHOLE ? Component.translatable("screen.mod_template.atlas.whole").withStyle(ChatFormatting.GOLD)
            : Component.translatable("screen.mod_template.atlas.next", Atlas.need(step + 1, catalysts) - n, Atlas.gift(step + 1)).withStyle(ChatFormatting.GOLD));
        if (!advice(e, 0).isEmpty()) {
            tip.add(Component.translatable("screen.mod_template.atlas.advise").withStyle(ChatFormatting.YELLOW));
        }
    }

    private List<Catalyst> advice(Ether e, int turn) {
        return Atlas.advise(atlas, e, Catalyst.present(), level, c -> have.count(new ItemStack(c.item())) > 0, turn);
    }

    /** The book turns to an elixir of this ether that was not brewed yet, the next time to another one. */
    private void advise(Ether e) {
        turn = e == asked ? turn + 1 : 0;
        asked = e;
        ether = e;
        List<Catalyst> of = advice(e, turn);
        if (of.isEmpty()) {
            return;
        }
        first = of.get(0);
        second = of.size() > 1 ? of.get(1) : null;
        int most = have.count(new ItemStack(AlchemyContent.powder(powder)));
        for (GatherKind k : most >= Formula.POWDERS ? List.<GatherKind>of() : Formula.POWDER_KINDS) { // on what there is most of
            int n = have.count(new ItemStack(AlchemyContent.powder(k)));
            if (n > most) {
                most = n;
                powder = k;
            }
        }
    }

    /** A line made as small as it takes to fit, down to a half; what is still too long ends in dots. */
    private void fit(GuiGraphics g, Component text, int x, int y, int w, int color) {
        String s = text.getString();
        float scale = Math.max(0.5f, Math.min(1f, w / (float) Math.max(1, font.width(s))));
        if (font.width(s) * scale > w + 1) {
            s = font.plainSubstrByWidth(s, (int) (w / scale) - font.width("…")) + "…";
        }
        g.pose().pushPose();
        g.pose().translate(x, y + 4 * (1 - scale), 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, s, 0, 0, color, false);
        g.pose().popPose();
    }

    /** One stat of the elixir on the page, from ★ to ★★★★. */
    private record Row(Holder<MobEffect> effect, Component name, double low, double high) {
    }

    private static List<Row> rows(Formula f) {
        List<Row> out = new ArrayList<>();
        row(out, ElixirEffects.ether(f.ether()), 0, 3);
        row(out, ElixirEffects.catalyst(f.first()), f.parts(0), f.parts(3));
        if (f.second() != null) {
            row(out, ElixirEffects.catalyst(f.second()), f.parts(0), f.parts(3));
        }
        return out;
    }

    private static void row(List<Row> out, Holder<MobEffect> effect, int low, int high) {
        List<ElixirEffects.Line> a = ElixirEffects.lines(effect, low);
        List<ElixirEffects.Line> b = ElixirEffects.lines(effect, high);
        for (int i = 0; i < a.size(); i++) {
            out.add(new Row(effect, Component.translatable(a.get(i).attribute().value().getDescriptionId()), a.get(i).percent(), b.get(i).percent()));
        }
    }

    private static void lines(List<Component> tip, Holder<MobEffect> effect, int low, int high) {
        List<Row> rows = new ArrayList<>();
        row(rows, effect, low, high);
        for (Row r : rows) {
            tip.add(Component.translatable("tooltip.mod_template.stat", ElixirEffects.number(r.low) + "–" + ElixirEffects.number(r.high), r.name)
                .withStyle(ChatFormatting.BLUE));
        }
    }

    private void had(List<Component> tip, ItemStack one, int need) {
        int n = have.count(one);
        tip.add(level < need ? Component.translatable("screen.mod_template.brew_book.next", need).withStyle(ChatFormatting.RED)
            : Component.translatable("screen.mod_template.elixirs.have", n).withStyle(n > 0 ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
    }

    /** A cell with a thing in it; true when the mouse is over it. */
    private boolean cell(GuiGraphics g, int x, int y, int w, int h, ItemStack stack, float size, boolean on, int need, int mx, int my) {
        boolean over = BrewBookScreen.inside(mx, my, x, y, w - 1, h - 1);
        boolean open = level >= need;
        boolean some = open && have.count(stack) > 0;
        g.fill(x, y, x + w - 1, y + h - 1, on ? 0xFFC99A4A : over ? 0xFFE0C48C : some ? 0xFFE3E0AE : 0xFFE2CDA0);
        if (some) {
            g.fill(x, y + h - 2, x + w - 1, y + h - 1, 0xFF6FA04A);
        }
        g.pose().pushPose();
        boolean corner = size == CAT_SIZE;
        g.pose().translate(corner ? x : x + (w - 1 - 16 * size) / 2, corner ? y : y + (h - 2 - 16 * size) / 2, 0);
        g.pose().scale(size, size, 1);
        if (!open) {
            g.setColor(0.25f, 0.2f, 0.15f, 1f);
        }
        g.renderItem(stack, 0, 0);
        g.flush();
        g.setColor(1f, 1f, 1f, 1f);
        g.pose().popPose();
        if (!open || !some && !on) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.fill(x, y, x + w - 1, y + h - 1, open ? 0x58E2CDA0 : 0xA0E2CDA0);
            g.pose().popPose();
        }
        return over;
    }

    static void effect(GuiGraphics g, Holder<MobEffect> effect, int x, int y, int size) {
        ResourceLocation id = effect.unwrapKey().orElseThrow().location();
        g.pose().pushPose();
        g.pose().translate(0, 0, 210);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(id.withPath("textures/mob_effect/" + id.getPath() + ".png"), x, y, size, size, 0, 0, 18, 18, 18, 18);
        g.pose().popPose();
    }

    private void book(GuiGraphics g, Component text, int x, int y, int w, int color, int lines) {
        var split = font.split(text, w);
        for (int i = 0; i < Math.min(lines, split.size()); i++) {
            g.drawString(font, split.get(i), x, y + i * 9, color, false);
        }
    }

    /** A click on the page; true when something on it was changed. The right button on an ether asks the book for advice. */
    boolean click(double mx, double my, int x, int y, boolean right) {
        int cx = x + 12;
        for (Ether e : Ether.values()) {
            if (BrewBookScreen.inside(mx, my, cx + e.ordinal() * 14, y + 10, 13, 14) && level >= EtherContent.level(e)) {
                if (right) {
                    advise(e);
                } else {
                    ether = e;
                }
                return true;
            }
        }
        int i = 0;
        for (GatherKind k : AlchemyContent.powders().keySet()) {
            if (BrewBookScreen.inside(mx, my, cx + i++ * 21, y + 27, 20, 16)) {
                powder = k;
                return true;
            }
        }
        List<Catalyst> all = Catalyst.present();
        for (i = 0; i < all.size(); i++) {
            Catalyst c = all.get(i);
            if (BrewBookScreen.inside(mx, my, cx + i % CATS * CAT, y + 46 + i / CATS * CAT, CAT - 1, CAT - 1) && level >= c.level()) {
                if (c == first) {
                    first = second;
                    second = null;
                } else if (c == second) {
                    second = null;
                } else if (first == null) {
                    first = c;
                } else if (level >= Formula.PAIR_LEVEL) {
                    if (second != null) {
                        first = second; // the older of the two makes room
                    }
                    second = c;
                } else {
                    first = c;
                }
                return true;
            }
        }
        return false;
    }
}
