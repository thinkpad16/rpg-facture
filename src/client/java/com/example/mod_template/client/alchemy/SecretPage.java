package com.example.mod_template.client.alchemy;

import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.ether.Ether;
import com.example.mod_template.alchemy.formula.ElixirEffects;
import com.example.mod_template.alchemy.formula.ElixirItem;
import com.example.mod_template.alchemy.formula.Formula;
import com.example.mod_template.alchemy.formula.Secrets;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

/**
 * The pages of the secret formulas: on the left the named ones, three to an ether, sealed when found; on the right what
 * is known of the chosen one, and how the last tries answered.
 */
final class SecretPage {

    private static final int INK = 0xFF3A2412;
    private static final int FAINT = 0xFF8A6A44;
    /** The secret looked at last. */
    private static int chosen = -1;

    private final Font font = Minecraft.getInstance().font;
    private final CompoundTag known;
    private final int level;

    SecretPage(CompoundTag known, int level) {
        this.known = known;
        this.level = level;
        if (chosen < 0 || chosen >= Secrets.NAMED && chosen != nameless()) {
            chosen = Math.max(0, sought());
        }
    }

    int sought() {
        return known.getInt("sought");
    }

    private int nameless() {
        return known.getInt("nameless");
    }

    int chosen() {
        return chosen;
    }

    /** The formula of a found secret, null when it is not found. */
    @Nullable
    Formula found(int n) {
        String id = known.getCompound("found").getString(Integer.toString(n));
        return id.isEmpty() ? null : Formula.of(ResourceLocation.parse(id));
    }

    /** The number of the secret this formula was found to be, -1 when it is none, or not found yet. */
    int number(Formula f) {
        CompoundTag found = known.getCompound("found");
        for (String n : found.getAllKeys()) {
            if (found.getString(n).equals(f.id().toString())) {
                return Integer.parseInt(n);
            }
        }
        return -1;
    }

    private int count() {
        int n = 0;
        for (int i = 0; i < Secrets.NAMED; i++) {
            n += found(i) != null ? 1 : 0;
        }
        return n;
    }

    /** The elixir of a found secret, as it comes out of the pot. */
    static ItemStack bottle(Formula f, int n) {
        ItemStack out = ElixirItem.make(f, 1, 1f);
        CustomData.update(DataComponents.CUSTOM_DATA, out, t -> t.putInt(ElixirItem.SECRET, n));
        ElixirItem.fill(out, f, 1, 1f, 0);
        return out;
    }

    void list(GuiGraphics g, int x, int y, int mx, int my, List<Component> tip) {
        int cx = x + 12;
        Component head = Component.translatable("screen.mod_template.secrets.count", count(), Secrets.NAMED);
        g.drawString(font, head, cx + 63 - font.width(head) / 2, y + 12, INK, false);
        for (Ether e : Ether.values()) {
            int ry = y + 25 + e.ordinal() * 15;
            ElixirPage.effect(g, ElixirEffects.ether(e), cx, ry, 14);
            for (int k = 0; k < 3; k++) {
                int n = e.ordinal() + k * Ether.values().length;
                int px = cx + 18 + k * 36;
                boolean over = BrewBookScreen.inside(mx, my, px, ry, 35, 14);
                boolean open = level >= Secrets.level(n);
                boolean solved = found(n) != null;
                g.fill(px, ry, px + 35, ry + 14, n == chosen ? 0xFFC99A4A : over ? 0xFFE0C48C : solved ? 0xFFE3E0AE : 0xFFE2CDA0);
                if (solved) {
                    BrewBookScreen.seal(g, px + 11, ry + 1, 12);
                } else {
                    String mark = open ? n == sought() ? "…" : "?" : Integer.toString(Secrets.level(n));
                    g.drawString(font, mark, px + 18 - font.width(mark) / 2, ry + 3, open ? INK : 0x90A07A44, false);
                }
                if (over) {
                    tip.add(Secrets.title(n).copy().withStyle(e.style()));
                    tip.add(Component.translatable(solved ? "screen.mod_template.secrets.found" : open ? n == sought()
                        ? "screen.mod_template.secrets.seeking" : "screen.mod_template.secrets.hidden" : "screen.mod_template.brew_book.next",
                        Secrets.level(n)).withStyle(solved ? ChatFormatting.GREEN : ChatFormatting.GRAY));
                }
            }
        }
        if (count() >= Secrets.NAMED) {
            int n = nameless();
            int ry = y + 163;
            boolean over = BrewBookScreen.inside(mx, my, cx, ry, 126, 14);
            g.fill(cx, ry, cx + 126, ry + 14, n == chosen ? 0xFFC99A4A : over ? 0xFFE0C48C : 0xFFE2CDA0);
            Component t = Secrets.title(n);
            g.drawString(font, t, cx + 63 - font.width(t) / 2, ry + 3, INK, false);
        }
    }

    /** What is known of a secret that is still looked for. */
    void page(GuiGraphics g, int px, int y, int mx, int my, List<Component> tip) {
        Ether e = Secrets.ether(chosen);
        ElixirPage.effect(g, ElixirEffects.spark(e), px, y + 11, 18);
        lines(g, Secrets.title(chosen), px + 22, y + 11, 106, INK, 2);
        int ry = lines(g, ElixirItem.spark(e), px, y + 32, 128, 0xFF7A3A9A, 3) + 3;
        g.fill(px, ry, px + 128, ry + 1, 0x40A07A44);
        ry += 3;
        CompoundTag hints = known.getCompound("hints").getCompound(Integer.toString(chosen));
        for (int i = 0; i < Secrets.HINTS; i++) {
            String key = hints.getString(Integer.toString(i));
            Component line = key.isEmpty() ? Component.translatable("screen.mod_template.secrets.unknown." + (i == 2 ? "powder" : "catalyst"))
                : Component.translatable(key);
            ry = lines(g, Component.literal("· ").append(line), px, ry, 128, key.isEmpty() ? FAINT : INK, 2);
        }
        ry += 2;
        g.fill(px, ry, px + 128, ry + 1, 0x40A07A44);
        ry += 3;
        boolean on = chosen == sought();
        var tries = known.getList("tries", Tag.TAG_STRING);
        if (!on || tries.isEmpty()) {
            lines(g, Component.translatable(on ? "screen.mod_template.secrets.how" : "screen.mod_template.secrets.start"), px, ry, 128, FAINT, 5);
        }
        for (int i = 0; on && i < tries.size() && ry < y + 145; i++) {
            String[] part = tries.getString(i).split("\\|");
            Formula f = part.length == 2 ? Formula.of(ResourceLocation.parse(part[0])) : null;
            if (f == null || f.second() == null) {
                continue;
            }
            int cx = px + i % 2 * 65;
            small(g, new ItemStack(f.first().item()), cx, ry);
            small(g, new ItemStack(f.second().item()), cx + 12, ry);
            small(g, new ItemStack(AlchemyContent.powder(f.powder())), cx + 26, ry);
            int right = part[1].charAt(0) - '0';
            pip(g, cx + 41, ry + 3, right > 0, 0xFF2F8A34);
            pip(g, cx + 47, ry + 3, right > 1, 0xFF2F8A34);
            pip(g, cx + 54, ry + 3, part[1].endsWith("+"), 0xFFC0792A);
            if (BrewBookScreen.inside(mx, my, cx, ry, 62, 12)) {
                tip.add(f.title());
                tip.add(Component.translatable("message.mod_template.secret.answer", Secrets.title(chosen), right, Component.translatable(
                    part[1].endsWith("+") ? "message.mod_template.secret.powder_yes" : "message.mod_template.secret.powder_no")).withStyle(ChatFormatting.GRAY));
            }
            ry += i % 2 == 1 ? 13 : 0;
        }
    }

    private static void small(GuiGraphics g, ItemStack stack, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    private static void pip(GuiGraphics g, int x, int y, boolean on, int color) {
        g.fill(x, y, x + 5, y + 5, 0xFF6A4A26);
        g.fill(x + 1, y + 1, x + 4, y + 4, on ? color : 0xFFE9D6AE);
    }

    private int lines(GuiGraphics g, Component text, int x, int y, int w, int color, int most) {
        var split = font.split(text, w);
        int n = Math.min(most, split.size());
        for (int i = 0; i < n; i++) {
            g.drawString(font, split.get(i), x, y + i * 9, color, false);
        }
        return y + n * 9;
    }

    boolean click(double mx, double my, int x, int y) {
        for (int n = 0; n < Secrets.NAMED; n++) {
            if (BrewBookScreen.inside(mx, my, x + 30 + n / 9 * 36, y + 25 + n % 9 * 15, 35, 14) && (level >= Secrets.level(n) || found(n) != null)) {
                chosen = n;
                return true;
            }
        }
        if (count() >= Secrets.NAMED && BrewBookScreen.inside(mx, my, x + 12, y + 163, 126, 14)) {
            chosen = nameless();
            return true;
        }
        return false;
    }

    boolean canSeek() {
        return found(chosen) == null && chosen != sought() && level >= Secrets.level(chosen);
    }

    void seek() {
        known.putInt("sought", chosen);
        known.remove("tries");
    }
}
