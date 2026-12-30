package com.example.mod_template.client.alchemy;

import com.example.mod_template.alchemy.Alchemy;
import com.example.mod_template.alchemy.VanillaBrews;
import com.example.mod_template.alchemy.brew.BrewBase;
import com.example.mod_template.alchemy.formula.Formula;
import com.example.mod_template.alchemy.brew.BrewNet;
import com.example.mod_template.alchemy.brew.BrewPlan;
import com.example.mod_template.alchemy.brew.BrewSeals;
import com.example.mod_template.alchemy.brew.BrewSteps;
import com.example.mod_template.alchemy.brew.HandBrew;
import com.example.mod_template.client.profession.ProfessionProgress;
import com.example.mod_template.client.profession.ProfessionUiPrefs;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.registry.ModSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.ledok.potions_ld.blocks.entity.AlchemyTableBlockEntity;
import net.ledok.potions_ld.recipe.CountedIngredient;
import net.ledok.potions_ld.recipe.PotionBrewingRecipe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

/**
 * The book lying on the alchemy table: on the left everything this alchemist can brew, what the pockets have enough for
 * first; on the right the chosen brew: what goes in, and its steps as pictures, one row for a turn of the hourglass.
 * «Lay out» puts the ingredients on the table from the pockets and the chests beside it, with Shift for several brews. The
 * tabs over the book leave only some of the brews; a right click marks one with a star.
 */
public final class BrewBookScreen extends Screen {

    private static final int W = 304;
    private static final int H = 190;
    private static final int COLS = 6;
    private static final int ROWS = 6;
    private static final int CELL = 21;
    private static final int INK = 0xFF3A2412;
    private static final int FAINT = 0xFF8A6A44;
    private static final int RED = 0xFFA02A1A;
    private static final int GREEN = 0xFF2F6B24;
    private static final int[] WAX = {0xFFC8382A, 0xFFC4CCD6, 0xFFF0C040};

    /** The tabs over the book. */
    private enum Tab {
        ALL("pages"), /** Elixirs put together from ethers, powders and catalysts, and the secret ones among them. */
        ELIXIRS(null), SECRETS(null), READY("ready"), PINNED("star"), UNSEALED("seal_1"), BASES("jug"),
        /** What the brewing stand makes too: with the potions of other mods there are hundreds, so they keep to their own page. */
        STAND(null);

        @Nullable
        final String icon;

        Tab(@Nullable String icon) {
            this.icon = icon;
        }

        boolean shows(Entry e) {
            return switch (this) {
                case ALL -> !e.stand();
                case READY -> e.brews() > 0;
                case PINNED -> ProfessionUiPrefs.brewPinned(e.recipe().id().toString());
                case UNSEALED -> e.flawless() == 0 && !e.stand();
                case BASES -> BrewBase.of(e.recipe().value().output()) != null;
                case STAND -> e.stand();
                case ELIXIRS, SECRETS -> false;
            };
        }
    }

    /** The last recipe looked at, and the tab: the book opens where it was left. */
    private static ResourceLocation lastRecipe;
    private static Tab tab = Tab.ALL;

    /** {@code brews}: for how many there is enough; {@code flawless}: how many times it came out without a fault. */
    private record Entry(RecipeHolder<PotionBrewingRecipe> recipe, int brews, boolean known, int level, int flawless) {

        boolean ready() {
            return brews > 0;
        }

        boolean stand() {
            return VanillaBrews.is(recipe.id());
        }
    }

    private final BlockPos pos;
    private final float speed;
    private final List<String> journal;
    private final Map<String, Integer> flawless;
    private final CompoundTag secrets;
    private final List<String> atlas;
    private ElixirPage elixir;
    private SecretPage secret;
    /** What lies in the chests beside the table and goes into some brew. */
    private final List<ItemStack> stored;
    /** How many recipes the table has in all, and how many of them this master has sealed. */
    private int recipes;
    private int sealed;
    private final List<Entry> all = new ArrayList<>();
    /** The elixirs marked with a star: they are in no list of recipes, so they are put together here. */
    private List<Entry> elixirs = List.of();
    private List<Entry> shown = List.of();
    private Entry chosen;
    private int page;
    /** The level that opens the next recipe of a tab. */
    private final Map<Tab, Integer> nextLevel = new EnumMap<>(Tab.class);
    private EditBox search;
    private int x;
    private int y;

    private BrewBookScreen(BlockPos pos, float speed, List<String> journal, Map<String, Integer> flawless, List<ItemStack> stored,
                           CompoundTag secrets, List<String> atlas) {
        super(Component.translatable("screen.mod_template.brew_book"));
        this.pos = pos;
        this.speed = speed;
        this.journal = journal;
        this.flawless = flawless;
        this.stored = stored;
        this.secrets = secrets;
        this.atlas = atlas;
    }

    static void open(BrewNet.OpenBook payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !(mc.level.getBlockEntity(payload.pos()) instanceof AlchemyTableBlockEntity)) {
            return;
        }
        mc.setScreen(new BrewBookScreen(payload.pos(), payload.speed(), payload.journal(), payload.flawless(), payload.stored(),
            payload.secrets(), payload.atlas()));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.get("brew.page"), 1f, 0.7f));
    }

    private AlchemyTableBlockEntity table() {
        return minecraft != null && minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof AlchemyTableBlockEntity t ? t : null;
    }

    @Override
    protected void init() {
        x = (width - W) / 2;
        y = (height - H) / 2;
        String typed = search == null ? "" : search.getValue();
        search = new EditBox(font, x + 15, y + 12, 118, 12, Component.translatable("screen.mod_template.brew_book.search"));
        search.setBordered(false);
        search.setTextColor(0xFFF0D0);
        search.setMaxLength(40);
        search.setValue(typed);
        search.setResponder(s -> {
            page = 0;
            filter();
        });
        addRenderableWidget(search);
        boolean first = all.isEmpty();
        if (first) {
            read();
        }
        int level = ProfessionProgress.levelIn(Profession.ALCHEMIST);
        elixir = new ElixirPage(level, this::have, atlas);
        secret = new SecretPage(secrets, level);
        marked();
        filter();
        if (first) {
            openOn();
        }
        leaf();
    }

    /** The book opens on the elixir that lies on the table, or on the marked one looked at last. */
    private void openOn() {
        AlchemyTableBlockEntity table = table();
        ResourceLocation on = table == null ? null : table.brewing() != null ? table.brewing().id() : table.offered();
        Formula f = on == null ? null : Formula.of(on);
        if (f != null) {
            ElixirPage.show(f);
            tab = Tab.ELIXIRS;
        } else if (on == null && tab == Tab.PINNED) {
            shown.stream().filter(e -> e.recipe().id().equals(lastRecipe)).findFirst().ifPresent(e -> chosen = e);
        }
    }

    /** The marked elixirs this alchemist is up to; what a mod that went away made is passed over. */
    private void marked() {
        int level = ProfessionProgress.levelIn(Profession.ALCHEMIST);
        List<Entry> out = new ArrayList<>();
        for (String id : ProfessionUiPrefs.brewPins()) {
            ResourceLocation at = ResourceLocation.tryParse(id);
            Formula f = at == null ? null : Formula.of(at);
            if (f != null && f.level() <= level && table() != null) {
                out.add(entry(f, secret.number(f)));
            }
        }
        out.sort(Comparator.comparing((Entry e) -> !e.ready()).thenComparing(e -> -e.level()).thenComparing(e -> e.recipe().id().toString()));
        elixirs = out;
    }

    private boolean composing() {
        return tab == Tab.ELIXIRS || tab == Tab.SECRETS;
    }

    /** On the pages of elixirs the brew across is the one put together, or the secret one that was found. */
    private void leaf() {
        search.visible = !composing();
        if (!composing()) {
            // an elixir stays across only where it is listed
            if (chosen == null || Formula.is(chosen.recipe().id()) && shown.stream().noneMatch(e -> e.recipe().id().equals(chosen.recipe().id()))) {
                chosen = shown.isEmpty() ? null : shown.get(0);
            }
            return;
        }
        Formula f = tab == Tab.ELIXIRS ? elixir.formula() : secret.found(secret.chosen());
        chosen = f == null || table() == null ? null : entry(f, tab == Tab.SECRETS ? secret.chosen() : secret.number(f));
    }

    private Entry entry(Formula f, int hidden) {
        RecipeHolder<PotionBrewingRecipe> r = f.recipe();
        if (hidden >= 0) {
            r = new RecipeHolder<>(r.id(), new PotionBrewingRecipe(r.value().ingredients(),
                SecretPage.bottle(f, hidden).copyWithCount(Formula.FLASKS), r.value().cookingTime()));
        }
        int brews = 99;
        for (CountedIngredient c : r.value().ingredients()) {
            brews = Math.min(brews, have(c) / Math.max(1, table().needs(c)));
        }
        return new Entry(r, brews, journal.contains(f.note()), f.level(), flawless.getOrDefault(f.note(), 0));
    }

    private int have(ItemStack one) {
        return have(new CountedIngredient(net.minecraft.world.item.crafting.Ingredient.of(one.getItem()), 1));
    }

    /** What can be brewed at this level, the brews there is enough for first, then those of the highest level. */
    private void read() {
        AlchemyTableBlockEntity table = table();
        if (table == null || minecraft == null || minecraft.player == null) {
            return;
        }
        int level = ProfessionProgress.levelIn(Profession.ALCHEMIST);
        all.clear();
        nextLevel.clear();
        recipes = 0;
        sealed = 0;
        for (RecipeHolder<PotionBrewingRecipe> r : BrewSteps.all(minecraft.level)) {
            int need = Alchemy.recipeLevel(r.id());
            int clean = flawless.getOrDefault(r.id().toString(), 0);
            recipes++;
            sealed += clean > 0 ? 1 : 0;
            if (need > level) {
                nextLevel.merge(VanillaBrews.is(r.id()) ? Tab.STAND : Tab.ALL, need, Math::min);
                if (BrewBase.of(r.value().output()) != null) {
                    nextLevel.merge(Tab.BASES, need, Math::min);
                }
                continue;
            }
            int brews = 99;
            for (CountedIngredient c : r.value().ingredients()) {
                brews = Math.min(brews, have(c) / Math.max(1, table.needs(c)));
            }
            all.add(new Entry(r, brews, journal.contains(r.id().toString()), need, clean));
        }
        for (var e : flawless.entrySet()) { // a clean elixir is a seal too
            if (e.getValue() > 0 && e.getKey().startsWith("mod_template:formula/")) {
                recipes++;
                sealed++;
            }
        }
        all.sort(Comparator.comparing((Entry e) -> !e.ready()).thenComparing(e -> -e.level())
            .thenComparing(e -> e.recipe().value().output().getHoverName().getString()).thenComparing(e -> e.recipe().id().toString()));
        ResourceLocation now = table.brewing() != null ? table.brewing().id() : table.offered() != null ? table.offered() : lastRecipe;
        chosen = all.stream().filter(e -> e.recipe().id().equals(now)).findFirst().orElse(all.isEmpty() ? null : all.get(0));
    }

    private int have(CountedIngredient c) {
        int n = 0;
        for (ItemStack s : BrewSteps.best(minecraft.player.getInventory(), c.ingredient())) {
            n += s.getCount();
        }
        for (ItemStack s : stored) {
            n += c.ingredient().test(s) ? s.getCount() : 0;
        }
        AlchemyTableBlockEntity table = table();
        for (int i = 0; table != null && table.brewing() == null && i < 4; i++) {
            n += c.ingredient().test(table.getItem(i)) ? table.getItem(i).getCount() : 0;
        }
        return n;
    }

    private void filter() {
        String q = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        // a search on the first tab goes through everything
        shown = java.util.stream.Stream.concat(all.stream(), elixirs.stream()).filter(e -> Formula.is(e.recipe().id())
            ? tab == Tab.PINNED || tab == Tab.ALL && !q.isEmpty() : tab.shows(e) || tab == Tab.ALL && !q.isEmpty()).filter(e -> {
            if (q.isEmpty() || e.recipe().value().output().getHoverName().getString().toLowerCase(Locale.ROOT).contains(q)) {
                return true;
            }
            for (CountedIngredient c : e.recipe().value().ingredients()) {
                if (BrewSteps.name(c.ingredient()).getString().toLowerCase(Locale.ROOT).contains(q)) {
                    return true;
                }
            }
            return false;
        }).toList();
        page = Math.min(page, Math.max(0, pages() - 1));
    }

    private int pages() {
        return Math.max(1, (shown.size() + COLS * ROWS - 1) / (COLS * ROWS));
    }

    // ------------------------------------------------------------------------------------------------------ drawing

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        // the table stays in sight behind the book
        g.fillGradient(0, 0, width, height, 0x50100804, 0x90100804);
        for (Tab t : Tab.values()) { // leather tabs, the open one stands higher
            int tx = tabX(t);
            int ty = y - (t == tab ? 19 : 16);
            g.fill(tx, ty + 1, tx + 22, y - 2, 0xFF2A170B);
            g.fill(tx + 1, ty, tx + 21, y - 2, 0xFF2A170B);
            g.fill(tx + 1, ty + 1, tx + 21, y - 2, t == tab ? 0xFFE9D6AE : inside(mx, my, tx, y - 19, 22, 16) ? 0xFFB08450 : 0xFF8A5C34);
            if (t.icon != null) {
                icon(g, t.icon, tx + 4, ty + 2, 14);
            } else if (t == Tab.SECRETS) {
                ElixirPage.effect(g, com.example.mod_template.alchemy.formula.ElixirEffects.spark(com.example.mod_template.alchemy.ether.Ether.ARCANE),
                    tx + 4, ty + 1, 14);
            } else {
                g.pose().pushPose();
                g.pose().translate(tx + 5, ty + 2, 0);
                g.pose().scale(0.75f, 0.75f, 1f);
                g.renderItem(t == Tab.STAND ? new ItemStack(Items.BREWING_STAND) : com.example.mod_template.alchemy.formula.ElixirItem.make(
                    new Formula(com.example.mod_template.alchemy.ether.Ether.FIRE, com.example.mod_template.gather.GatherKind.HERB,
                        com.example.mod_template.alchemy.formula.Catalyst.SUGAR, null), 1, 1f), 0, 0);
                g.pose().popPose();
            }
        }
        g.fill(x - 5, y - 3, x + W + 5, y + H + 5, 0xFF2A170B);
        g.fill(x - 4, y - 2, x + W + 4, y + H + 4, 0xFF5E3519);
        g.fill(x - 4, y - 2, x + W + 4, y - 1, 0xFF7E4C26);
        for (int i = 3; i >= 1; i--) { // the edges of the other leaves
            g.fill(x - i, y + i - 1, x + W + i, y + H + i - 1, i % 2 == 0 ? 0xFFE9D6AE : 0xFFB99C6C);
        }
        g.fill(x, y, x + W, y + H, 0xFFF0DFB8);
        for (int i = 0; i < 14; i++) { // the fold
            int a = (14 - i) * 7;
            g.fill(x + W / 2 - i - 1, y, x + W / 2 - i, y + H, a << 24 | 0x6B4A22);
            g.fill(x + W / 2 + i, y, x + W / 2 + i + 1, y + H, a << 24 | 0x6B4A22);
        }
        frame(g, x + 6, y + 6, W / 2 - 14, H - 12);
        if (!composing()) {
            g.fill(x + 12, y + 9, x + 137, y + 23, 0xFF4A2C14);
        }
        frame(g, x + W / 2 + 8, y + 6, W / 2 - 14, H - 12);
    }

    private int tabX(Tab t) {
        return x + 12 + t.ordinal() * 24;
    }

    private static void frame(GuiGraphics g, int x, int y, int w, int h) {
        int c = 0x70A07A44;
        g.fill(x, y, x + w, y + 1, c);
        g.fill(x, y + h - 1, x + w, y + h, c);
        g.fill(x, y + 1, x + 1, y + h - 1, c);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        List<Component> tip = new ArrayList<>();
        switch (tab) {
            case ELIXIRS -> elixir.render(g, x, y, mx, my, tip);
            case SECRETS -> secret.list(g, x, y, mx, my, tip);
            default -> list(g, mx, my, tip);
        }
        if (chosen != null) {
            recipe(g, mx, my, tip);
        } else if (tab == Tab.SECRETS) {
            secret.page(g, x + W / 2 + 14, y, mx, my, tip);
            button(g, x + W / 2 + 14, y + H - 28, 78, Component.translatable(secret.chosen() == secret.sought()
                ? "screen.mod_template.secrets.seeking" : "screen.mod_template.secrets.seek"), secret.canSeek(), mx, my);
        }
        for (Tab t : Tab.values()) {
            if (inside(mx, my, tabX(t), y - 19, 22, 16)) {
                tip.add(Component.translatable("screen.mod_template.brew_book.tab." + t.name().toLowerCase(Locale.ROOT)));
            }
        }
        if (!tip.isEmpty()) {
            g.renderComponentTooltip(font, tip, mx, my);
        }
    }

    private void list(GuiGraphics g, int mx, int my, List<Component> tip) {
        if (search.getValue().isEmpty() && !search.isFocused()) {
            g.drawString(font, Component.translatable("screen.mod_template.brew_book.search"), x + 15, y + 12, 0xFFB89868, false);
        }
        int from = page * COLS * ROWS;
        for (int i = 0; i < COLS * ROWS && from + i < shown.size(); i++) {
            Entry e = shown.get(from + i);
            int cx = x + 12 + i % COLS * CELL;
            int cy = y + 28 + i / COLS * CELL;
            boolean over = inside(mx, my, cx, cy, CELL - 1, CELL - 1);
            boolean on = chosen != null && chosen.recipe().id().equals(e.recipe().id());
            g.fill(cx, cy, cx + CELL - 1, cy + CELL - 1, on ? 0xFFC99A4A : over ? 0xFFE0C48C : e.ready() ? 0xFFE3E0AE : 0xFFE2CDA0);
            if (e.ready()) {
                g.fill(cx, cy + CELL - 2, cx + CELL - 1, cy + CELL - 1, 0xFF6FA04A);
            }
            g.renderItem(e.recipe().value().output(), cx + 2, cy + 2);
            if (e.known() && e.flawless() == 0) { // written down in the journal
                g.fill(cx + CELL - 5, cy, cx + CELL - 1, cy + 4, 0xFF9A6A38);
            }
            if (!e.ready() && !on) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 200);
                g.fill(cx, cy, cx + CELL - 1, cy + CELL - 1, 0x60E2CDA0);
                g.pose().popPose();
            }
            wax(g, cx + CELL - 7, cy, BrewSeals.of(e.flawless()));
            if (ProfessionUiPrefs.brewPinned(e.recipe().id().toString())) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 210);
                icon(g, "star", cx - 1, cy - 1, 8);
                g.pose().popPose();
            }
            if (over) {
                tip.add(e.recipe().value().output().getHoverName());
                tip.add((e.brews() > 1 ? Component.translatable("screen.mod_template.brew_book.ready_many", e.brews())
                    : Component.translatable(e.ready() ? "screen.mod_template.brew_book.ready" : "screen.mod_template.brew_book.lacking"))
                    .withStyle(e.ready() ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.GRAY));
                if (e.known()) {
                    tip.add(Component.translatable("screen.mod_template.brew_book.known").withStyle(net.minecraft.ChatFormatting.GOLD));
                }
                if (e.flawless() > 0) {
                    tip.add(sealName(e.flawless()));
                }
                tip.add(Component.translatable("screen.mod_template.brew_book.pin").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
            }
        }
        if (shown.isEmpty()) {
            text(g, Component.translatable(tab == Tab.PINNED && search.getValue().isBlank() ? "screen.mod_template.brew_book.none_pinned"
                : "screen.mod_template.brew_book.none"), x + 16, y + 60, 116, FAINT, 4);
        }
        seals(g, mx, my, tip);
        int foot = y + H - 24;
        int next = nextLevel.getOrDefault(tab == Tab.UNSEALED ? Tab.ALL : tab, 0);
        if (pages() > 1) {
            arrow(g, x + 14, foot, true, page > 0, mx, my);
            arrow(g, x + 124, foot, false, page < pages() - 1, mx, my);
            Component n = Component.literal(page + 1 + " / " + pages());
            g.drawString(font, n, x + 72 - font.width(n) / 2, foot + 1, INK, false);
        } else if (next > 0) {
            Component n = Component.translatable("screen.mod_template.brew_book.next", next);
            g.drawString(font, n, x + 72 - font.width(n) / 2, foot + 1, FAINT, false);
        }
    }

    /** A drop of wax in the corner of a cell. */
    private static void wax(GuiGraphics g, int wx, int wy, int seal) {
        if (seal <= 0) {
            return;
        }
        int c = WAX[seal - 1];
        g.pose().pushPose();
        g.pose().translate(0, 0, 210);
        g.fill(wx + 1, wy, wx + 5, wy + 6, 0xFF3A1A10);
        g.fill(wx, wy + 1, wx + 6, wy + 5, 0xFF3A1A10);
        g.fill(wx + 1, wy + 1, wx + 5, wy + 5, c);
        g.fill(wx + 2, wy + 2, wx + 3, wy + 3, 0xC0FFFFFF);
        g.pose().popPose();
    }

    /** The wax seal of a found secret. */
    static void seal(GuiGraphics g, int x, int y, int size) {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(BrewClient.picture("seal_3"), x, y, size, size, 0, 0, 16, 16, 16, 16);
    }

    private static Component sealName(int flawless) {
        return Component.translatable("screen.mod_template.brew_book.seal." + BrewSeals.of(flawless)).withStyle(switch (BrewSeals.of(flawless)) {
            case 1 -> net.minecraft.ChatFormatting.RED;
            case 2 -> net.minecraft.ChatFormatting.WHITE;
            default -> net.minecraft.ChatFormatting.YELLOW;
        });
    }

    /** Under the list: how many recipes are sealed, and how far it is to the table's next adornment. */
    private void seals(GuiGraphics g, int mx, int my, List<Component> tip) {
        int sx = x + 12;
        int sy = y + 155;
        int rich = BrewSeals.adorned(sealed);
        int next = BrewSeals.nextAdorned(sealed);
        g.blit(BrewClient.picture("seal_" + (sealed == 0 ? 1 : next == 0 ? 3 : 1)), sx, sy, 9, 9, 0, 0, 16, 16, 16, 16);
        Component n = Component.literal(sealed + " / " + (next == 0 ? recipes : next));
        g.drawString(font, n, sx + 12, sy + 1, INK, false);
        int from = sx + 16 + font.width(n);
        int to = x + 137;
        float share = next == 0 ? 1f : (float) sealed / next;
        g.fill(from, sy + 2, to, sy + 7, 0xFF8A6A44);
        g.fill(from + 1, sy + 3, to - 1, sy + 6, 0xFFD8C49A);
        g.fill(from + 1, sy + 3, from + 1 + Math.round((to - from - 2) * share), sy + 6, next == 0 ? 0xFFE0A830 : 0xFFB83226);
        if (inside(mx, my, sx, sy - 1, 126, 11)) {
            tip.add(Component.translatable("screen.mod_template.brew_book.seals", sealed, recipes));
            tip.add(Component.translatable("screen.mod_template.brew_book.adorned", rich, BrewSeals.RICHEST).withStyle(net.minecraft.ChatFormatting.GOLD));
            if (next > 0) {
                tip.add(Component.translatable("screen.mod_template.brew_book.adorned.next", next).withStyle(net.minecraft.ChatFormatting.GRAY));
            }
            tip.add(Component.translatable("screen.mod_template.brew_book.adorned.jug", BrewBase.room(rich)).withStyle(net.minecraft.ChatFormatting.AQUA));
            tip.add(Component.translatable("screen.mod_template.brew_book.adorned.tip").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        }
    }

    private void arrow(GuiGraphics g, int ax, int ay, boolean left, boolean on, int mx, int my) {
        int c = !on ? 0x50A07A44 : inside(mx, my, ax - 2, ay - 2, 12, 14) ? 0xFFC0792A : INK;
        for (int i = 0; i < 5; i++) {
            int px = left ? ax + i : ax + 7 - i;
            g.fill(px, ay + 4 - i, px + 1, ay + 5 + i, c);
        }
    }

    private void recipe(GuiGraphics g, int mx, int my, List<Component> tip) {
        AlchemyTableBlockEntity table = table();
        if (table == null) {
            return;
        }
        PotionBrewingRecipe r = chosen.recipe().value();
        int px = x + W / 2 + 14;
        g.renderItem(r.output(), px, y + 11);
        g.renderItemDecorations(font, r.output(), px, y + 11);
        text(g, Component.literal(r.output().getHoverName().getString()), px + 20, y + 11, 92, INK, 2); // in ink, whatever its own colour
        boolean pinned = ProfessionUiPrefs.brewPinned(chosen.recipe().id().toString());
        g.setColor(1f, 1f, 1f, pinned ? 1f : 0.3f);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        icon(g, "star", px + 114, y + 11, 14);
        g.setColor(1f, 1f, 1f, 1f);
        if (inside(mx, my, px + 113, y + 10, 16, 16)) {
            tip.add(Component.translatable(pinned ? "screen.mod_template.brew_book.unpin" : "screen.mod_template.brew_book.pin_it"));
            tip.add(Component.translatable("screen.mod_template.brew_book.write_1").withStyle(net.minecraft.ChatFormatting.GRAY));
            tip.add(Component.translatable("screen.mod_template.brew_book.write_2").withStyle(net.minecraft.ChatFormatting.GRAY));
        }

        int cy = y + 32;
        int cx = px;
        for (CountedIngredient c : r.ingredients()) {
            ItemStack[] items = c.ingredient().getItems();
            if (items.length == 0) {
                continue;
            }
            ItemStack one = items[(int) (System.currentTimeMillis() / 1200 % items.length)];
            int need = table.needs(c);
            int have = have(c);
            g.renderItem(one, cx, cy);
            Component n = Component.literal(have >= need ? "×" + need : Math.min(have, 99) + "/" + need);
            g.drawString(font, n, cx + 8 - font.width(n) / 2, cy + 17, have >= need ? GREEN : RED, false);
            if (inside(mx, my, cx, cy, 16, 26)) {
                tip.addAll(Screen.getTooltipFromItem(minecraft, one));
            }
            cx += 32;
        }

        BrewPlan plan = plan(table);
        steps(g, px, y + 62, plan, r, mx, my, tip);
        jug(g, px + 112, y + 62, table, r, mx, my, tip);
        button(g, px, y + H - 28, 78, Component.translatable("screen.mod_template.brew_book.lay_out"),
            table.brewing() == null, mx, my);
        boolean hints = ProfessionUiPrefs.brewHints();
        icon(g, hints ? "stir_right" : "glass", px + 88, y + H - 29, 16);
        if (!hints) {
            g.fill(px + 87, y + H - 22, px + 105, y + H - 20, RED);
        }
        if (inside(mx, my, px + 86, y + H - 31, 20, 20)) {
            tip.add(Component.translatable(hints ? "screen.mod_template.brew_book.hints_on" : "screen.mod_template.brew_book.hints_off"));
        }
        int sx = px + 110;
        int sy = y + H - 31;
        int seal = BrewSeals.of(chosen.flawless());
        if (seal > 0) {
            g.blit(BrewClient.picture("seal_" + seal), sx, sy, 18, 18, 0, 0, 16, 16, 16, 16);
        } else { // the place for it
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * i / 12;
                int dx = sx + 9 + (int) Math.round(Math.cos(a) * 7);
                int dy = sy + 9 + (int) Math.round(Math.sin(a) * 7);
                g.fill(dx, dy, dx + 1, dy + 1, FAINT);
            }
        }
        if (inside(mx, my, sx, sy, 18, 18)) {
            if (seal > 0) {
                tip.add(sealName(chosen.flawless()));
                tip.add(Component.translatable("screen.mod_template.brew_book.seal.flawless", chosen.flawless()).withStyle(net.minecraft.ChatFormatting.GRAY));
                if (BrewSeals.toNext(chosen.flawless()) > 0) {
                    tip.add(Component.translatable("screen.mod_template.brew_book.seal.next", BrewSeals.toNext(chosen.flawless()))
                        .withStyle(net.minecraft.ChatFormatting.GRAY));
                }
            } else {
                tip.add(Component.translatable("screen.mod_template.brew_book.seal.none"));
            }
            tip.add(Component.translatable("screen.mod_template.brew_book.seal.golden").withStyle(net.minecraft.ChatFormatting.GOLD));
        }
        if (inside(mx, my, px, y + H - 28, 78, 14)) {
            tip.add(Component.translatable(table.brewing() == null ? "screen.mod_template.brew_book.lay_out.tip" : "screen.mod_template.brew_book.lay_out.busy"));
            if (table.brewing() == null && chosen.brews() > 1) {
                tip.add(Component.translatable("screen.mod_template.brew_book.lay_out.many").withStyle(net.minecraft.ChatFormatting.GRAY));
            }
            if (table.brewing() == null && !stored.isEmpty()) {
                tip.add(Component.translatable("screen.mod_template.brew_book.lay_out.chests").withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        }
    }

    /** What the brew will be boiled in: the base in the jug, or plain water. */
    private void jug(GuiGraphics g, int jx, int jy, AlchemyTableBlockEntity table, PotionBrewingRecipe r, int mx, int my, List<Component> tip) {
        BrewBase.Poured in = table.jug();
        boolean goes = in != null && in.base().suits(r.output());
        if (goes) {
            g.pose().pushPose();
            g.pose().translate(jx, jy, 0);
            g.pose().scale(0.875f, 0.875f, 1f);
            g.renderItem(new ItemStack(in.base().item()), 0, 0);
            g.pose().popPose();
        } else {
            icon(g, "jug", jx, jy, 14);
        }
        if (inside(mx, my, jx, jy, 15, 15)) {
            tip.add(goes ? in.base().item().getDescription() : Component.translatable("screen.mod_template.brew_book.water"));
            if (goes) {
                tip.add(Component.translatable(in.base().lineKey(r.output()), in.base().lineNumber(r.output(), in.grade()))
                    .withStyle(net.minecraft.ChatFormatting.AQUA));
            } else {
                tip.add((in == null ? Component.translatable("screen.mod_template.brew_book.water.how")
                    : Component.translatable("screen.mod_template.brew_book.water.not", in.base().item().getDescription())).withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        }
    }

    private BrewPlan plan(AlchemyTableBlockEntity table) {
        HandBrew now = table.hand();
        if (now != null && table.brewing() != null && table.brewing().id().equals(chosen.recipe().id())) {
            return now.plan;
        }
        int rank = chosen.known() ? ProfessionProgress.learnedRank(Profession.ALCHEMIST, "alchemy_journal") : 0;
        int time = Math.max(1, Math.round(Math.max(1, Math.round(chosen.recipe().value().cookingTime() * speed)) * (1f - 0.15f * rank)));
        return BrewSteps.plan(minecraft.level, chosen.recipe(), time, false);
    }

    /** First what is thrown in at once, then a row for every turn of the hourglass, then the pot is lifted and poured. */
    private void steps(GuiGraphics g, int px, int py, BrewPlan plan, PotionBrewingRecipe r, int mx, int my, List<Component> tip) {
        List<CountedIngredient> stuffs = BrewSteps.stuffs(r);
        int cx = px;
        for (int i = 0; i < plan.firstThrows(); i++) {
            cx = thrown(g, cx, py, i, stuffs, mx, my, tip);
        }
        step(g, "glass", cx + 2, py, 1, mx, my, tip);
        var ether = plan.temper().ether();
        if (ether != null) { // whose temper the pot will have
            g.pose().pushPose();
            g.pose().translate(px + 94, py, 0);
            g.pose().scale(0.875f, 0.875f, 1f);
            g.renderItem(new ItemStack(com.example.mod_template.alchemy.ether.EtherContent.flask(ether)), 0, 0);
            g.pose().popPose();
            if (inside(mx, my, px + 94, py, 15, 15)) {
                tip.add(ether.title().copy().withStyle(ether.style()));
                tip.add(Component.translatable(plan.temper().key()).withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        }
        for (int turn = 0; turn < plan.turns(); turn++) {
            int ry = py + 18 + turn * 15 - (plan.turns() > 4 ? turn : 0);
            g.fill(px, ry - 1, px + 128, ry, 0x40A07A44);
            g.drawString(font, String.valueOf(turn + 1), px + 1, ry + 3, FAINT, false);
            cx = step(g, plan.vigorous()[turn] ? "boil" : "simmer", px + 10, ry, 1, mx, my, tip) + 4;
            for (BrewPlan.Task task : plan.tasks()) {
                if (task.turn() != turn) {
                    continue;
                }
                if (task.kind() == BrewPlan.Kind.THROW) {
                    cx = thrown(g, cx, ry, task.arg(), stuffs, mx, my, tip) + 2;
                    continue;
                }
                for (int s = 0; s < task.strokes(); ) { // strokes the same way in one picture
                    int same = 1;
                    while (s + same < task.strokes() && task.clockwise(s + same) == task.clockwise(s)) {
                        same++;
                    }
                    cx = step(g, task.clockwise(s) ? "stir_right" : "stir_left", cx, ry, same, mx, my, tip);
                    s += same;
                }
                cx += 2;
            }
        }
        int ry = py + 18 + plan.turns() * 15 - (plan.turns() > 4 ? plan.turns() : 0);
        g.fill(px, ry - 1, px + 128, ry, 0x40A07A44);
        cx = step(g, "lift", px + 10, ry, 1, mx, my, tip);
        if (plan.bottles() > 0) {
            step(g, "bottle", cx + 4, ry, plan.bottles(), mx, my, tip);
        }
    }

    private int thrown(GuiGraphics g, int cx, int cy, int which, List<CountedIngredient> stuffs, int mx, int my, List<Component> tip) {
        ItemStack[] items = which < stuffs.size() ? stuffs.get(which).ingredient().getItems() : new ItemStack[0];
        ItemStack one = items.length == 0 ? ItemStack.EMPTY : items[0];
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(0.875f, 0.875f, 1f);
        g.renderItem(one, 0, 0);
        g.pose().popPose();
        if (inside(mx, my, cx, cy, 14, 14)) {
            tip.add(Component.translatable("hud.mod_template.brew.step.throw"));
            tip.add(one.getHoverName().copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        return cx + 16;
    }

    private int step(GuiGraphics g, String step, int cx, int cy, int times, int mx, int my, List<Component> tip) {
        icon(g, step, cx, cy, 14);
        int w = 15;
        if (times > 1) {
            String n = "×" + times;
            g.drawString(font, n, cx + 15, cy + 4, INK, false);
            w += font.width(n) + 1;
        }
        if (inside(mx, my, cx, cy, w, 14)) {
            tip.add(Component.translatable("hud.mod_template.brew.step." + step));
        }
        return cx + w + 1;
    }

    private static void icon(GuiGraphics g, String step, int x, int y, int size) {
        g.blit(BrewClient.picture(step), x, y, size, size, 0, 0, 16, 16, 16, 16);
    }

    private void button(GuiGraphics g, int bx, int by, int w, Component text, boolean on, int mx, int my) {
        boolean over = on && inside(mx, my, bx, by, w, 14);
        g.fill(bx, by, bx + w, by + 14, on ? 0xFF4A2C14 : 0x80A07A44);
        g.fill(bx + 1, by + 1, bx + w - 1, by + 13, !on ? 0xFFD8C49A : over ? 0xFFD29A44 : 0xFFBE8436);
        g.drawString(font, text, bx + w / 2 - font.width(text) / 2, by + 3, on ? 0xFFFFF4DC : FAINT, false);
    }

    private void text(GuiGraphics g, Component text, int tx, int ty, int w, int color, int lines) {
        List<FormattedCharSequence> split = font.split(text, w);
        if (lines == 2 && split.size() > 2) { // the long name of an elixir goes in smaller letters
            split = font.split(text, w * 4 / 3);
            g.pose().pushPose();
            g.pose().translate(tx, ty, 0);
            g.pose().scale(0.75f, 0.75f, 1f);
            for (int i = 0; i < Math.min(3, split.size()); i++) {
                g.drawString(font, split.get(i), 0, i * 9 - (split.size() > 2 ? 2 : 0), color, false);
            }
            g.pose().popPose();
            return;
        }
        for (int i = 0; i < Math.min(lines, split.size()); i++) {
            g.drawString(font, split.get(i), tx, ty + i * 9 + (split.size() == 1 && lines == 2 ? 4 : 0), color, false);
        }
    }

    static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    // -------------------------------------------------------------------------------------------------------- clicks

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        setFocused(null);
        if (tab == Tab.ELIXIRS && elixir.click(mx, my, x, y, button == 1) || tab == Tab.SECRETS && secret.click(mx, my, x, y)) {
            leaf();
            turnPage();
            return true;
        }
        if (tab == Tab.SECRETS && chosen == null && secret.canSeek() && inside(mx, my, x + W / 2 + 14, y + H - 28, 78, 14)) {
            ClientPlayNetworking.send(new BrewNet.Seek(secret.chosen()));
            secret.seek();
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.get("brew.stamp"), 1f, 0.6f));
            return true;
        }
        int from = page * COLS * ROWS;
        for (int i = 0; !composing() && i < COLS * ROWS && from + i < shown.size(); i++) {
            if (inside(mx, my, x + 12 + i % COLS * CELL, y + 28 + i / COLS * CELL, CELL - 1, CELL - 1)) {
                if (button == 1) {
                    pin(shown.get(from + i));
                    return true;
                }
                chosen = shown.get(from + i);
                lastRecipe = chosen.recipe().id();
                turnPage();
                return true;
            }
        }
        for (Tab t : Tab.values()) {
            if (inside(mx, my, tabX(t), y - 19, 22, 16)) {
                tab = t;
                page = 0;
                filter();
                leaf();
                turnPage();
                return true;
            }
        }
        if (!composing() && inside(mx, my, x + 12, y + H - 26, 12, 14)) {
            return turn(-1);
        }
        if (!composing() && inside(mx, my, x + 122, y + H - 26, 12, 14)) {
            return turn(1);
        }
        int px = x + W / 2 + 14;
        if (chosen != null && inside(mx, my, px + 113, y + 10, 16, 16)) {
            pin(chosen);
            return true;
        }
        if (inside(mx, my, px + 86, y + H - 31, 20, 20)) {
            ProfessionUiPrefs.setBrewHints(!ProfessionUiPrefs.brewHints());
            turnPage();
            return true;
        }
        AlchemyTableBlockEntity table = table();
        if (chosen != null && table != null && table.brewing() == null && inside(mx, my, px, y + H - 28, 78, 14)) {
            lastRecipe = chosen.recipe().id();
            ClientPlayNetworking.send(new BrewNet.LayOut(pos, chosen.recipe().id(), hasShiftDown()));
            onClose();
            return true;
        }
        return false;
    }

    private void pin(Entry e) {
        ProfessionUiPrefs.pinBrew(e.recipe().id().toString());
        marked();
        filter();
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.get("brew.stamp"), 1.3f, 0.4f));
    }

    private boolean turn(int by) {
        int to = Math.max(0, Math.min(pages() - 1, page + by));
        if (to != page) {
            page = to;
            turnPage();
        }
        return true;
    }

    private void turnPage() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.get("brew.page"), 1.1f, 0.6f));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        return sy != 0 ? turn(sy > 0 ? -1 : 1) : super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (!search.isFocused() && minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void tick() {
        AlchemyTableBlockEntity table = table();
        if (table == null || minecraft.player == null || !minecraft.player.canInteractWithBlock(pos, 2.0)) {
            onClose();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
