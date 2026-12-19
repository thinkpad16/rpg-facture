package com.example.mod_template.client.profession;

import static com.example.mod_template.client.profession.ChartArt.*;

import com.example.mod_template.profession.PerkBranch;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.PerkSide;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionClass;
import com.example.mod_template.profession.ProfessionPerk;
import com.example.mod_template.profession.ProfessionTree;
import com.example.mod_template.profession.ProfessionTrees;
import com.example.mod_template.profession.TalentRules;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Fallout-style perk chart for the seven professions, drawn as a cross-section of a castle keep:
 * floors are level milestones, the stairwell on the left shows the level, the left and right
 * wings belong to the two classes and the centre column holds the shared core perks.
 *
 * <p>Quality of life: planning mode with undo and a confirmation step, search across all
 * professions, a "my perks" summary, rank values highlighted in descriptions, scrollbar markers,
 * jump-to-available / jump-to-my-floor, optional name plates, and the view is remembered.
 *
 * <p>Everything is drawn procedurally; perk art can be added later through {@link PerkIcons}.
 */
public class ProfessionScreen extends Screen {

    // ------------------------------------------------------------------ layout constants
    private static final int MAX_TOWER_W = 540;
    private static final int TAB_H = 24;
    private static final int FRAME = 5;
    private static final int STAIR_W = 34;
    private static final int SCROLLBAR_W = 8;
    private static final int ROOF_H = 8;
    private static final int COLUMN_HEADER_H = 13;
    private static final int PLANK_H = 6;
    private static final int COLUMNS = 5;
    private static final int FOUNDATION_H = 42;
    private static final int TOOL_W = 13;
    /** The background changes material every this many floors on the way down. */
    private static final int FLOORS_PER_TIER = 4;

    // ------------------------------------------------------------------ remembered between openings
    private static final Map<Profession, Float> SCROLL_MEMORY = new EnumMap<>(Profession.class);
    private static final Map<Profession, String> SELECTION_MEMORY = new EnumMap<>(Profession.class);

    // ------------------------------------------------------------------ state
    private final List<ProfessionTree> trees = ProfessionTrees.all();
    private final List<Node> nodes = new ArrayList<>();
    private final List<Spark> sparks = new ArrayList<>();

    private int profIndex;
    private boolean loaded;
    private List<Integer> floorLevels = List.of();
    private int classRow = -1;
    @Nullable
    private Node selected;
    private float scroll;
    private float scrollTarget;
    private long openedAt = -1;
    private long selectedAt;
    private long switchedAt;
    private long lastFrame;

    private boolean draggingScrollbar;
    private boolean draggingView;
    private double dragAnchorY;
    private float dragAnchorScroll;
    private double lastDragY;
    private long lastDragTime;
    private float dragVelocity;
    private double lastMouseX = Double.NaN;
    private double lastMouseY = Double.NaN;

    // search
    private boolean searchActive;
    private boolean swallowChar;
    private String query = "";
    private final Set<Node> matches = new HashSet<>();
    private String otherMatches = "";

    // "my perks" summary
    private boolean summaryOpen;
    private long summaryToggledAt = -10_000L;
    private float summaryScroll;
    private final List<SummaryRow> summaryRows = new ArrayList<>();
    private int summaryContentH;

    // class comparison / legend panel
    private Panel panel = Panel.NONE;
    private Panel panelShown = Panel.NONE;
    private long panelToggledAt = -10_000L;
    private float panelScroll;
    private int panelContentH;
    private final List<PanelLink> panelLinks = new ArrayList<>();
    private Rect calmToggle = Rect.EMPTY;
    private Rect legendOk = Rect.EMPTY;

    // dialog / toast
    @Nullable
    private Dialog dialog;
    /** Open "fork of paths" window: both sides of a fork side by side. */
    @Nullable
    private ForkChoice forkChoice;
    /** Screen rects of the "або" plaques drawn this frame (click / hover targets). */
    private final List<ForkPlaque> forkPlaques = new ArrayList<>();
    private String toastText = "";
    private int toastColor = INK;
    private long toastAt = -10_000L;

    // clickable rectangles, refreshed every frame
    @Nullable
    private Rect applyButton;
    /** "Forget profession" button beside the experience bar (null when the profession is not taken). */
    private Rect forgetButton;
    /** Perk under the mouse this frame (null over panels/dialogs): drives the "what happens if" previews. */
    @Nullable
    private Node hoverNode;
    /** Edge arrows pointing at learnable perks scrolled out of view, and the floors they jump to. */
    @Nullable
    private Rect moreAbove;
    @Nullable
    private Rect moreBelow;
    private int moreAboveRow;
    private long hoverSince;
    private int moreBelowRow;
    @Nullable
    private Rect cancelButton;
    @Nullable
    private Rect xpBarRect;
    @Nullable
    private Rect pointsRect;
    /** "Обрати" button of the not-chosen banner, when drawn this frame. */
    @Nullable
    private Rect chooseRect;
    private Rect toolSearch = Rect.EMPTY;
    private Rect toolSummary = Rect.EMPTY;
    private Rect toolNames = Rect.EMPTY;
    private Rect toolCompare = Rect.EMPTY;
    private Rect toolUnlocks = Rect.EMPTY;
    /** The dish or crop under the mouse in the «Відкриття» panel (its tooltip is drawn last). */
    private net.minecraft.world.item.ItemStack panelHover = net.minecraft.world.item.ItemStack.EMPTY;
    private Rect toolHelp = Rect.EMPTY;

    // ------------------------------------------------------------------ layout (computed in init)
    private int towerX;
    private int towerW;
    private int stairLeft;
    private int gridLeft;
    private int gridRight;
    private int colW;
    private int floorH;
    private int titleH;
    private int hintsH;
    private int tabsY;
    private int xpY;
    private int infoH;
    private int infoY;
    private int baseTowerTop;
    private int baseViewTop;
    private int baseViewBottom;
    private int towerTop;
    private int viewTop;
    private int viewBottom;

    /** Screen to return to on close (another mod's screen), or null for the game. */
    @Nullable
    private final Screen parent;
    /** Perk id to select and scroll to when the screen first opens, or null. */
    @Nullable
    private String focusPerk;

    public ProfessionScreen() {
        this(null, null, null);
    }

    /**
     * The chart on a given profession tab. Other mods should go through
     * {@link com.example.mod_template.api.client.ProfessionScreens}.
     *
     * @param profession tab to show, or null for the last viewed one
     * @param parent     screen to return to on close, or null for the game
     * @param focusPerk  perk id to select and scroll to, or null
     */
    public ProfessionScreen(@Nullable Profession profession, @Nullable Screen parent, @Nullable String focusPerk) {
        super(Component.translatable("screen.mod_template.professions"));
        ProfessionUiPrefs.load();
        this.parent = parent;
        this.focusPerk = focusPerk;
        int index = Mth.clamp(ProfessionUiPrefs.lastProfession, 0, trees.size() - 1);
        if (profession != null) {
            for (int i = 0; i < trees.size(); i++) {
                if (trees.get(i).profession() == profession) {
                    index = i;
                }
            }
        }
        this.profIndex = index;
    }

    /** Whether the chart fully covers the world (the opening slide-in is over): the world may be shown as a still. */
    public boolean coversWorld() {
        return openedAt >= 0 && Util.getMillis() - openedAt > 500;
    }

    /** The profession tab on display. */
    public Profession profession() {
        return currentTree().profession();
    }

    // ================================================================== lifecycle

    @Override
    protected void init() {
        int inner = Math.min(width - 16, MAX_TOWER_W) - 2 * FRAME - STAIR_W - SCROLLBAR_W;
        colW = Math.max(40, inner / COLUMNS);
        towerW = 2 * FRAME + STAIR_W + SCROLLBAR_W + colW * COLUMNS;
        towerX = (width - towerW) / 2;
        stairLeft = towerX + FRAME;
        gridLeft = stairLeft + STAIR_W;
        gridRight = gridLeft + colW * COLUMNS;

        boolean tall = height >= 320;
        titleH = height >= 330 ? 16 : 0;
        hintsH = tall ? 13 : 0;
        tabsY = 4 + titleH;
        xpY = tabsY + TAB_H + 3;
        baseTowerTop = xpY + 13;
        infoH = tall ? 74 : 64;
        infoY = height - infoH - 5 - hintsH;
        baseViewTop = baseTowerTop + ROOF_H + COLUMN_HEADER_H;
        baseViewBottom = infoY - 6 - FRAME;
        floorH = computeFloorH();
        applyVerticalLayout(0);

        long now = Util.getMillis();
        if (openedAt < 0) {
            openedAt = now;
            PerkIcons.clearCache();
            playUi(SoundEvents.BOOK_PAGE_TURN, 0.9f, 0.8f);
        }
        if (!loaded) {
            loadProfession(profIndex);
            if (focusPerk != null) {
                for (Node n : nodes) {
                    if (n.kind == Kind.PERK && n.perk.id().equals(focusPerk)) {
                        selected = n;
                        ensureVisible(n);
                        scroll = scrollTarget;
                    }
                }
                focusPerk = null;
            }
        } else {
            scrollTarget = clampScroll(scrollTarget);
            scroll = clampScroll(scroll);
        }
    }

    private int computeFloorH() {
        return Mth.clamp((baseViewBottom - baseViewTop) / 3, ProfessionUiPrefs.showNames ? 58 : 50, 64);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Esc, the open key and other mods closing us all go through here: never lose planned ranks silently. */
    @Override
    public void onClose() {
        List<Profession> pendingIn = new ArrayList<>();
        for (ProfessionTree t : trees) {
            if (ProfessionProgress.of(t).pendingCount() > 0) {
                pendingIn.add(t.profession());
            }
        }
        if (pendingIn.isEmpty()) {
            reallyClose();
            return;
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("Ти розподілив очки, але ще не підтвердив їх:"));
        boolean classPending = false;
        for (Profession p : pendingIn) {
            ProfessionProgress pr = progressFor(p);
            lines.add(Component.literal("  • " + professionName(p).getString() + ": " + pr.pendingCount() + " змін"));
            classPending |= pr.committedClass() == null && pr.chosenClass() != null;
        }
        if (classPending) {
            lines.add(Component.literal("Вибір класу після підтвердження змінити не можна!").withStyle(s -> s.withColor(INK_RED & 0xFFFFFF)));
        }
        openDialog("Незастосовані зміни", lines, List.of(
            new DialogButton("Застосувати", 0xFF3E6B2A, () -> {
                for (ProfessionTree t : trees) {
                    ProfessionProgress.of(t).commit();
                }
                playUi(SoundEvents.PLAYER_LEVELUP, 1.2f, 0.4f);
                reallyClose();
            }),
            new DialogButton("Відкинути", 0xFF7A2A20, () -> {
                for (ProfessionTree t : trees) {
                    ProfessionProgress.of(t).discard();
                }
                reallyClose();
            }),
            new DialogButton("Назад", 0xFF5A4630, () -> dialog = null)
        ));
    }

    private void reallyClose() {
        rememberView();
        ProfessionUiPrefs.lastProfession = profIndex;
        ProfessionUiPrefs.save();
        if (parent != null && minecraft != null) {
            minecraft.setScreen(parent);
        } else {
            super.onClose();
        }
    }

    private void rememberView() {
        Profession p = currentTree().profession();
        SCROLL_MEMORY.put(p, scrollTarget / Math.max(1, floorH));
        if (selected != null) {
            SELECTION_MEMORY.put(p, selected.key());
        }
    }

    private void applyVerticalLayout(int slide) {
        towerTop = baseTowerTop + slide;
        viewTop = baseViewTop + slide;
        viewBottom = baseViewBottom + slide;
    }

    private void loadProfession(int index) {
        if (loaded) {
            rememberView();
        }
        profIndex = index;
        loaded = true;
        ProfessionTree tr = currentTree();
        floorLevels = tr.floorLevels();
        classRow = floorLevels.indexOf(ProfessionTree.CLASS_CHOICE_LEVEL);

        nodes.clear();
        nodes.add(new Node(Kind.CLASS_A, null, 0, 0.5f));
        nodes.add(new Node(Kind.PROFESSION, null, 0, 2f));
        nodes.add(new Node(Kind.CLASS_B, null, 0, 3.5f));
        for (ProfessionPerk perk : tr.perks()) {
            nodes.add(new Node(Kind.PERK, perk, floorLevels.indexOf(perk.unlockLevel()), perk.column()));
        }
        nodes.sort((a, b) -> a.row != b.row ? Integer.compare(a.row, b.row) : Float.compare(a.col, b.col));

        sparks.clear();
        summaryScroll = 0f;
        long now = Util.getMillis();
        switchedAt = now;
        selectedAt = now;

        String key = SELECTION_MEMORY.get(tr.profession());
        Node remembered = null;
        if (key != null) {
            for (Node n : nodes) {
                if (n.key().equals(key)) {
                    remembered = n;
                }
            }
        }
        if (remembered != null) {
            selected = remembered;
            scroll = scrollTarget = clampScroll(SCROLL_MEMORY.getOrDefault(tr.profession(), 0f) * floorH);
        } else {
            selected = nodeOfKind(Kind.PROFESSION);
            for (Node n : nodes) {
                State s = stateOf(n);
                if (s == State.AVAILABLE || s == State.CHOOSE_CLASS) {
                    selected = n;
                    break;
                }
            }
            scroll = scrollTarget = 0f;
            if (selected != null) {
                ensureVisible(selected);
                scroll = scrollTarget;
            }
        }
        refreshSearch();
    }

    // ================================================================== rendering

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (ProfessionBench.active) {
            ProfessionBench.begin();
            renderChart(g, mouseX, mouseY, partialTick);
            ProfessionBench.end(this);
        } else {
            renderChart(g, mouseX, mouseY, partialTick);
        }
    }

    /** Dev screenshots: a perk to treat as hovered, so previews can be checked without a mouse. */
    @Nullable
    private Node benchHover;

    /** Dev screenshots: scroll to the first floor still waiting for its side; optionally hover a perk there. */
    void benchHoverFirstChoice(boolean hover) {
        ProfessionProgress pr = currentProgress();
        for (Node n : nodes) {
            if (n.kind == Kind.PERK && stateOf(n) == State.AVAILABLE && lightsSide(n.perk, pr) && rivalOf(n.perk) == null) {
                scroll = scrollTarget = clampScroll((n.row - 1.2f) * floorH);
                benchHover = hover ? n : null;
                hoverSince = 0L;
                return;
            }
        }
    }

    /** Dev screenshots: hover the first open fork perk. */
    void benchHoverFork() {
        ProfessionProgress pr = currentProgress();
        for (Node n : nodes) {
            ProfessionPerk rival = n.kind == Kind.PERK ? rivalOf(n.perk) : null;
            if (rival != null && stateOf(n) == State.AVAILABLE && pr.rank(n.perk) == 0 && pr.rank(rival) == 0) {
                scroll = scrollTarget = clampScroll((n.row - 1.2f) * floorH);
                benchHover = n;
                hoverSince = 0L;
                return;
            }
        }
        benchHover = null;
    }

    /** Dev benchmark: jump the view to a floor. */
    void benchScrollToRow(int row) {
        scroll = scrollTarget = clampScroll(row * (float) floorH);
    }

    @SuppressWarnings("deprecation") // drawManaged: the 1.21.1 way to batch GUI fills
    private void renderChart(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = Util.getMillis();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        float t = (now % 3_600_000L) / 1000f;

        float follow = 1f - (float) Math.exp(-dt * 14f);
        scroll += (scrollTarget - scroll) * follow;
        if (Math.abs(scrollTarget - scroll) < 0.05f) {
            scroll = scrollTarget;
        }
        updateSparks(dt);

        float openP = easeOutCubic(clamp01((now - openedAt) / 450f));
        applyVerticalLayout(Math.round((1f - openP) * 28f));

        // Batch the thousands of small fills into a few draw calls. GuiGraphics flushes after every fill
        // otherwise; in managed mode it still flushes whenever the render type changes (fill -> text -> item),
        // so painter's order stays exactly the same.
        g.drawManaged(() -> drawChart(g, now, t, openP, mouseX, mouseY, partialTick));
        if (openP >= 1f && !modal()) {
            drawTooltips(g, mouseX, mouseY);
        }
    }

    private void drawChart(GuiGraphics g, long now, float t, float openP, int mouseX, int mouseY, float partialTick) {
        Node hover = !modal() && panel == Panel.NONE && !summaryOpen ? nodeAt(mouseX, mouseY) : null;
        Node perkHover = benchHover != null ? benchHover : hover != null && hover.kind == Kind.PERK ? hover : null;
        if (perkHover != hoverNode) {
            hoverSince = now;
        }
        hoverNode = perkHover;
        renderBackground(g, mouseX, mouseY, partialTick);
        ProfessionBench.lap(0);
        drawTowerShell(g, t);
        ProfessionBench.lap(1);
        drawViewport(g, now, t);
        drawScrollbar(g, mouseX, mouseY);

        g.pose().pushPose();
        g.pose().translate(0f, -(1f - openP) * 24f, 0f);
        drawTitle(g, t);
        ItemBatch.begin();
        drawTabs(g, mouseX, mouseY, t);
        ItemBatch.drain(g);
        drawXpStrip(g, mouseX, mouseY, t);
        g.pose().popPose();
        ProfessionBench.lap(7);

        g.pose().pushPose();
        g.pose().translate(0f, (1f - openP) * 36f, 300f);
        drawInfoPanel(g, now, t);
        if (hintsH > 0) {
            drawHints(g, towerX, infoY + infoH + 5, towerX + towerW, false, true);
        }
        g.pose().popPose();
        ProfessionBench.lap(8);

        drawSummary(g, now, mouseX, mouseY);
        drawPanel(g, now, mouseX, mouseY);
        drawToast(g, now);
        ProfessionBench.lap(9);

        if (forkChoice != null) {
            drawForkChoice(g, now, mouseX, mouseY, t);
        }
        if (dialog != null) {
            drawDialog(g, now, mouseX, mouseY);
        }
        if (openP < 1f) {
            g.pose().pushPose();
            g.pose().translate(0f, 0f, 800f);
            g.fill(0, 0, width, height, argb(Math.round((1f - openP) * 230f), 0, 0, 0));
            g.pose().popPose();
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, width, height, 0xF2241A12, 0xF20D0907);
        for (int i = 0; i < 160; i++) {
            int h = hash(i, 7, 13);
            int x = h % Math.max(1, width);
            int y = (h >>> 7) % Math.max(1, height);
            int size = 1 + ((h >>> 3) & 1);
            g.fill(x, y, x + size, y + size, (h & 4) == 0 ? 0x16FFE0B0 : 0x30000000);
        }
    }

    private void drawTooltips(GuiGraphics g, int mouseX, int mouseY) {
        int tab = tabAt(mouseX, mouseY);
        if (tab >= 0) {
            Profession p = trees.get(tab).profession();
            ProfessionProgress pr = progressFor(p);
            List<Component> lines = new ArrayList<>();
            lines.add(professionName(p).withStyle(ChatFormatting.GOLD));
            if (!pr.isChosen()) {
                lines.add(Component.literal("Не обрано").withStyle(ChatFormatting.RED));
                lines.add(Component.literal(ProfessionProgress.freeSlots() > 0
                    ? "Вільних місць: " + ProfessionProgress.freeSlots() + " з " + TalentRules.MAX_PROFESSIONS + " — можна обрати"
                    : "Місць немає: " + professionList(ProfessionProgress.chosenProfessions())).withStyle(ChatFormatting.GRAY));
                lines.add(Component.literal("Клавіша " + (tab + 1) + " · колесо — гортати професії").withStyle(ChatFormatting.DARK_GRAY));
                g.renderComponentTooltip(font, lines, mouseX, mouseY);
                return;
            }
            lines.add(Component.literal("Рівень " + pr.level() + " / " + Profession.MAX_LEVEL).withStyle(ChatFormatting.GRAY));
            PerkBranch cls = pr.chosenClass();
            if (cls != null) {
                lines.add(Component.literal("Клас: " + className(p, ProfessionTrees.get(p).classFor(cls)).getString()
                    + " (" + TalentRules.classSide(cls).plural + " очки)").withStyle(ChatFormatting.GRAY));
            }
            lines.add(Component.literal("Витрачено тут: ліві " + pr.committedSpent(PerkSide.LEFT) + " · праві "
                + pr.committedSpent(PerkSide.RIGHT)).withStyle(ChatFormatting.GRAY));
            if (hasLearnable(p)) {
                lines.add(Component.literal("Є що вивчити просто зараз").withStyle(ChatFormatting.GREEN));
            }
            if (pr.pendingCount() > 0) {
                lines.add(Component.literal("Незастосованих змін: " + pr.pendingCount()).withStyle(ChatFormatting.AQUA));
            }
            int forks = 0;
            int decided = 0;
            ProfessionTree ptree = ProfessionTrees.get(p);
            for (ProfessionPerk perk : ptree.perks()) {
                if (perk.isFork() && perk.fork().equals(perk.id())) {
                    forks++;
                    ProfessionPerk rival = ptree.forkRival(perk);
                    if (pr.rank(perk) > 0 || (rival != null && pr.rank(rival) > 0)) {
                        decided++;
                    }
                }
            }
            if (forks > 0) {
                lines.add(Component.literal("Розвилок пройдено: " + decided + " з " + forks).withStyle(ChatFormatting.GOLD));
            }
            lines.add(Component.literal("Клавіша " + (tab + 1) + " · колесо — гортати професії").withStyle(ChatFormatting.DARK_GRAY));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }
        if (inViewport(mouseX, mouseY) && panel == Panel.NONE && !summaryOpen) {
            for (ForkPlaque fp : forkPlaques) {
                if (fp.rect().contains(mouseX, mouseY)) {
                    ProfessionPerk rival = rivalOf(fp.first());
                    tooltip(g, "Розвилка: «" + perkName(fp.first()) + "» або «" + (rival == null ? "?" : perkName(rival)) + "»",
                        "ЛКМ або X — порівняти й обрати шлях", mouseX, mouseY);
                    return;
                }
            }
        }
        if (pointsRect != null && pointsRect.contains(mouseX, mouseY)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Очки талантів — спільні для всіх професій").withStyle(ChatFormatting.GOLD));
            for (PerkSide side : new PerkSide[] {PerkSide.LEFT, PerkSide.RIGHT}) {
                String name = side == PerkSide.LEFT ? "Ліві (місяць)" : "Праві (сонце)";
                lines.add(Component.literal(name + ": вільно " + ProfessionProgress.free(side) + " · зароблено "
                    + ProfessionProgress.earned(side) + " з " + TalentRules.POOL_CAP)
                    .withStyle(side == PerkSide.LEFT ? ChatFormatting.AQUA : ChatFormatting.YELLOW));
            }
            lines.add(Component.literal("Ліве крило й ліві Основи — лівими, праве — правими.").withStyle(ChatFormatting.GRAY));
            lines.add(Component.literal("Центральні Основи — очками того боку, де твій клас.").withStyle(ChatFormatting.GRAY));
            lines.add(Component.literal("Запас розрахований на твої " + TalentRules.MAX_PROFESSIONS
                + " професії — найкраще з класами на різних боках.")
                .withStyle(ChatFormatting.GREEN));
            for (PerkSide side : new PerkSide[] {PerkSide.LEFT, PerkSide.RIGHT}) {
                if (ProfessionProgress.earnedUncapped(side) > TalentRules.POOL_CAP) {
                    lines.add(Component.literal("Ліміт " + side.genitive + " очок досягнуто — нові рівні їх уже не додають")
                        .withStyle(ChatFormatting.RED));
                }
            }
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }
        if (toolSearch.contains(mouseX, mouseY)) {
            tooltip(g, "Пошук талантів", "F, / або Ctrl+F", mouseX, mouseY);
        } else if (toolSummary.contains(mouseX, mouseY)) {
            tooltip(g, "Мої таланти — усі активні бонуси", "I", mouseX, mouseY);
        } else if (toolNames.contains(mouseX, mouseY)) {
            tooltip(g, "Показати назви на схемі", "H", mouseX, mouseY);
        } else if (toolUnlocks.contains(mouseX, mouseY)) {
            tooltip(g, "Відкриття: що дає кожен рівень (страви, рослини)", "U", mouseX, mouseY);
        } else if (toolCompare.contains(mouseX, mouseY)) {
            tooltip(g, "Порівняти обидва класи", "V", mouseX, mouseY);
        } else if (toolHelp.contains(mouseX, mouseY)) {
            tooltip(g, "Довідка: позначки та клавіші", "F1 · M — менше анімацій", mouseX, mouseY);
        } else if (forgetButton != null && forgetButton.contains(mouseX, mouseY)) {
            tooltip(g, "Забути професію, щоб узяти іншу", "−25 % рівня · підтвердження", mouseX, mouseY);
        } else if (applyButton != null && applyButton.contains(mouseX, mouseY)) {
            tooltip(g, "Підтвердити розподілені очки", "Ctrl+Enter", mouseX, mouseY);
        } else if (cancelButton != null && cancelButton.contains(mouseX, mouseY)) {
            tooltip(g, "Скасувати все заплановане", "Ctrl+Z — лише останнє", mouseX, mouseY);
        } else if (xpBarRect != null && xpBarRect.contains(mouseX, mouseY)) {
            ProfessionProgress pr = currentProgress();
            if (pr.level() < Profession.MAX_LEVEL) {
                tooltip(g, "До рівня " + (pr.level() + 1) + ": ще " + formatNumber(pr.xpNeeded() - pr.xp()) + " досвіду",
                    nextUnlockHint(pr), mouseX, mouseY);
            }
        }
    }

    private void tooltip(GuiGraphics g, String title, String sub, int mouseX, int mouseY) {
        g.renderComponentTooltip(font, List.of(
            Component.literal(title).withStyle(ChatFormatting.GOLD),
            Component.literal(sub).withStyle(ChatFormatting.GRAY)
        ), mouseX, mouseY);
    }

    private String nextUnlockHint(ProfessionProgress pr) {
        for (int level : floorLevels) {
            if (level > pr.level()) {
                return "Наступний поверх відкриється на " + level + " рівні";
            }
        }
        return "Усі поверхи відкрито";
    }

    // ------------------------------------------------------------------ header

    private void drawTitle(GuiGraphics g, float t) {
        if (titleH <= 0) {
            return;
        }
        Component title = Component.literal("ШЛЯХИ  РЕМЕСЛА").withStyle(ChatFormatting.BOLD);
        int w = font.width(title);
        int cx = width / 2;
        int y = 5;
        g.drawString(font, title, cx - w / 2, y, GOLD, true);
        int lineY = y + 4;
        String hint = "Esc — закрити";
        int hw = font.width(hint);
        boolean hintFits = cx + w / 2 + 40 + hw < towerX + towerW;
        g.fill(towerX + 4, lineY, cx - w / 2 - 20, lineY + 1, GOLD_DARK);
        g.fill(cx + w / 2 + 20, lineY, hintFits ? towerX + towerW - hw - 8 : towerX + towerW - 4, lineY + 1, GOLD_DARK);
        drawPixels(g, STAR, cx - w / 2 - 16, y, GOLD_DARK);
        drawPixels(g, STAR, cx + w / 2 + 9, y, GOLD_DARK);
        if (hintFits) {
            int a = 0x80 + Math.round(0x30 * (Mth.sin(t * 1.5f) + 1f) / 2f);
            int hx = towerX + towerW - hw - 2;
            g.drawString(font, hint, hx, y, withAlpha(TEXT_DIM, a), false);
        }
    }

    private void drawTabs(GuiGraphics g, int mouseX, int mouseY, float t) {
        int count = trees.size();
        int tabW = towerW / count;
        int hovered = tabAt(mouseX, mouseY);
        for (int i = 0; i < count; i++) {
            Profession p = trees.get(i).profession();
            ProfessionProgress pr = progressFor(p);
            boolean sel = i == profIndex;
            boolean hov = i == hovered;
            int x0 = towerX + i * tabW + 1;
            int x1 = x0 + tabW - 2;
            int top = tabsY + (sel ? 0 : hov ? 1 : 3);
            int bottom = tabsY + TAB_H - 5;
            boolean taken = pr.isChosen();
            int body = scaleColor(0xFF000000 | p.color(), (sel ? 0.62f : hov ? 0.45f : 0.32f) * (taken ? 1f : 0.55f));

            g.fill(x0, top, x1, bottom + 1, OUTLINE);
            g.fill(x0 + 1, top + 1, x1 - 1, bottom, body);
            int step = Math.max(2, tabW / 9);
            for (int k = 0; k < 4; k++) {
                g.fill(x0 + 1 + k * step, bottom + k, x1 - 1 - k * step, bottom + k + 1, k == 3 ? OUTLINE : body);
            }
            g.fill(x0 + 1, top + 1, x1 - 1, top + 2, sel ? GOLD : shade(body, 25));
            if (sel) {
                g.fill(x0, top, x0 + 1, bottom, GOLD_DARK);
                g.fill(x1 - 1, top, x1, bottom, GOLD_DARK);
            }

            ItemBatch.queue(g, PerkIcons.stack(p.icon()), x0 + 4, top + 2);
            Component name = professionName(p);
            String lvl = taken ? String.valueOf(pr.level()) : "";
            int textX = x0 + 23;
            int room = x1 - 3 - textX;
            if (!taken) {
                g.drawString(font, font.plainSubstrByWidth(name.getString(), room - 9), textX, top + 6, sel ? 0xFFC8B080 : TEXT_DIM, true);
                g.fill(x1 - 10, top + 5, x1 - 3, top + 14, OUTLINE);
                drawPixels(g, LOCK, x1 - 9, top + 6, 0xFF9A9288);
            } else if (font.width(name) + font.width(lvl) + 4 <= room) {
                g.drawString(font, name, textX, top + 6, sel ? GOLD : TEXT_LIGHT, true);
                g.drawString(font, lvl, x1 - 3 - font.width(lvl), top + 6, sel ? TEXT_LIGHT : TEXT_DIM, true);
            } else if (font.width(name) <= room) {
                g.drawString(font, name, textX, top + 6, sel ? GOLD : TEXT_LIGHT, true);
            } else {
                g.drawString(font, lvl, textX, top + 6, sel ? GOLD : TEXT_LIGHT, true);
            }

            // badges: free points (green) and planned changes (blue)
            g.pose().pushPose();
            g.pose().translate(0f, 0f, 200f);
            if (hasLearnable(p)) {
                float pulse = (Mth.sin(t * 4f + i) + 1f) / 2f;
                int bx = x1 - 6;
                int by = top - 3;
                g.fill(bx - 1, by - 1, bx + 8, by + 9, OUTLINE);
                g.fill(bx, by, bx + 7, by + 8, mix(0xFF2F8A2F, 0xFF6FD86F, pulse));
                g.drawString(font, "+", bx + 4 - font.width("+") / 2, by, 0xFFFFFFFF, false);
            }
            if (pr.pendingCount() > 0) {
                int bx = x0 + 2;
                int by = top - 2;
                g.fill(bx - 1, by - 1, bx + 6, by + 6, OUTLINE);
                g.fill(bx, by, bx + 5, by + 5, BLUE);
            }
            g.pose().popPose();
        }
    }

    private void drawXpStrip(GuiGraphics g, int mouseX, int mouseY, float t) {
        ProfessionProgress pr = currentProgress();
        int y = xpY;
        MutableComponent left = professionName(currentTree().profession()).withStyle(ChatFormatting.BOLD)
            .append(Component.literal("  · рівень " + pr.level()).withStyle(s -> s.withBold(false)));
        int lw = font.width(left);
        g.drawString(font, left, towerX + 2, y + 1, GOLD, true);
        // shared pools: moon = left points, sun = right points; the pool of the selected perk is underlined
        int freeL = ProfessionProgress.free(PerkSide.LEFT);
        int freeR = ProfessionProgress.free(PerkSide.RIGHT);
        String ls = String.valueOf(freeL);
        String rs = String.valueOf(freeR);
        int rw = 10 + font.width(ls) + 9 + 10 + font.width(rs);
        int px = towerX + towerW - 2 - rw;
        pointsRect = new Rect(px - 3, y - 2, px + rw + 3, y + 11);
        float glowP = (Mth.sin(t * 4f) + 1f) / 2f;
        // the pool of the hovered perk (else the selected one) is underlined: red when it cannot pay
        Node payer = hoverNode != null ? hoverNode : selected != null && selected.kind == Kind.PERK ? selected : null;
        PerkSide paying = payer != null ? pr.payingSide(payer.perk) : null;
        boolean broke = payer != null && stateOf(payer) == State.NO_POINTS;
        for (int k = 0; k < 2; k++) {
            PerkSide side = k == 0 ? PerkSide.LEFT : PerkSide.RIGHT;
            int free = k == 0 ? freeL : freeR;
            String num = k == 0 ? ls : rs;
            int sx = k == 0 ? px : px + 10 + font.width(ls) + 9;
            drawPoolIcon(g, side, sx, y + 1);
            int c = free > 0 ? mix(poolColor(side), 0xFFFFFFFF, glowP * 0.35f) : TEXT_DIM;
            g.drawString(font, num, sx + 10, y + 1, c, true);
            if (side == paying) {
                g.fill(sx - 1, y + 10, sx + 10 + font.width(num) + 1, y + 11, broke ? 0xFFD05A4A : poolColor(side));
            }
        }

        // toolbar: search, summary, class comparison, names, help
        int tx = towerX + towerW - rw - 8 - 6 * (TOOL_W + 2);
        toolSearch = toolRect(tx, 0, y);
        toolSummary = toolRect(tx, 1, y);
        toolUnlocks = toolRect(tx, 2, y);
        toolCompare = toolRect(tx, 3, y);
        toolNames = toolRect(tx, 4, y);
        toolHelp = toolRect(tx, 5, y);
        drawTool(g, toolSearch, MAGNIFIER, searchActive, mouseX, mouseY);
        drawTool(g, toolSummary, SCROLL_ICON, summaryOpen, mouseX, mouseY);
        drawTool(g, toolUnlocks, UNLOCK_ICON, panel == Panel.UNLOCKS, mouseX, mouseY);
        drawTool(g, toolCompare, COMPARE_ICON, panel == Panel.COMPARE, mouseX, mouseY);
        drawTool(g, toolNames, SIGN_ICON, ProfessionUiPrefs.showNames, mouseX, mouseY);
        if (!ProfessionUiPrefs.seenLegend && panel != Panel.LEGEND) {
            // never opened the guide: the button glows softly instead of the guide popping up by itself
            float a = (Mth.sin(Util.getMillis() / 1000f * 3f) + 1f) / 2f;
            int c = withAlpha(GOLD, 0x30 + Math.round(a * 0x60));
            g.fill(toolHelp.x0 - 2, toolHelp.y0 - 2, toolHelp.x1 + 2, toolHelp.y0 - 1, c);
            g.fill(toolHelp.x0 - 2, toolHelp.y1 + 1, toolHelp.x1 + 2, toolHelp.y1 + 2, c);
            g.fill(toolHelp.x0 - 2, toolHelp.y0 - 1, toolHelp.x0 - 1, toolHelp.y1 + 1, c);
            g.fill(toolHelp.x1 + 1, toolHelp.y0 - 1, toolHelp.x1 + 2, toolHelp.y1 + 1, c);
        }
        drawTool(g, toolHelp, HELP_ICON, panel == Panel.LEGEND, mouseX, mouseY);

        int bx0 = towerX + lw + 12;
        int bx1 = tx - 10;
        applyButton = null;
        cancelButton = null;
        forgetButton = null;
        xpBarRect = null;
        if (bx1 - bx0 < 40) {
            return;
        }
        int by0 = y;
        int by1 = y + 10;

        if (pr.pendingCount() > 0) {
            String apply = "✔ Застосувати (" + pr.pendingCount() + ")";
            String cancel = "✖ Скасувати";
            if (font.width(apply) + font.width(cancel) + 30 > bx1 - bx0) {
                apply = "✔ " + pr.pendingCount();
                cancel = "✖";
            }
            int aw = font.width(apply) + 12;
            int cw = font.width(cancel) + 12;
            int start = (bx0 + bx1) / 2 - (aw + cw + 6) / 2;
            applyButton = new Rect(start, by0 - 2, start + aw, by1 + 2);
            cancelButton = new Rect(start + aw + 6, by0 - 2, start + aw + 6 + cw, by1 + 2);
            float pulse = (Mth.sin(t * 4f) + 1f) / 2f;
            woodButton(g, applyButton.x0, applyButton.y0, applyButton.x1, applyButton.y1,
                mix(0xFF2F5A22, 0xFF3E7A2E, pulse), applyButton.contains(mouseX, mouseY));
            woodButton(g, cancelButton.x0, cancelButton.y0, cancelButton.x1, cancelButton.y1,
                0xFF6A2A20, cancelButton.contains(mouseX, mouseY));
            g.drawString(font, apply, applyButton.x0 + 6, by0 + 1, 0xFFEFFFE0, true);
            g.drawString(font, cancel, cancelButton.x0 + 6, by0 + 1, 0xFFFFE6DC, true);
            return;
        }

        if (!pr.isChosen()) {
            String txt = ProfessionProgress.freeSlots() > 0 ? "не обрано · ЛКМ на гербі — обрати" : "не обрано · місць немає";
            if (pr.kept() > 0) {
                txt += " · збережено рів. " + pr.kept();
            }
            txt = font.plainSubstrByWidth(txt, bx1 - bx0);
            g.drawString(font, txt, (bx0 + bx1 - font.width(txt)) / 2, by0 + 1, TEXT_DIM, true);
            return;
        }
        String forget = "✖ Забути";
        int fw = font.width(forget) + 12;
        if (bx1 - bx0 > fw + 60) {
            forgetButton = new Rect(bx1 - fw, by0 - 2, bx1, by1 + 2);
            woodButton(g, forgetButton.x0, forgetButton.y0, forgetButton.x1, forgetButton.y1, 0xFF6A2A20,
                forgetButton.contains(mouseX, mouseY));
            g.drawString(font, forget, forgetButton.x0 + 6, by0 + 1, 0xFFFFE6DC, true);
            bx1 -= fw + 6;
        }
        xpBarRect = new Rect(bx0, by0, bx1, by1);
        g.fill(bx0 - 1, by0 - 1, bx1 + 1, by1 + 1, OUTLINE);
        g.fill(bx0, by0, bx1, by1, 0xFF2A1E14);
        float frac = pr.level() >= Profession.MAX_LEVEL ? 1f : clamp01(pr.xp() / (float) Math.max(1L, pr.xpNeeded()));
        int fillW = Math.round((bx1 - bx0) * frac);
        g.fillGradient(bx0, by0, bx0 + fillW, by1, 0xFFF4D27A, 0xFFA87420);
        float sp = (t % 2.6f) / 2.6f;
        int shx = bx0 + Math.round(sp * (fillW + 30)) - 15;
        int s0 = Math.max(bx0, shx);
        int s1 = Math.min(bx0 + fillW, shx + 9);
        if (s1 > s0) {
            g.fill(s0, by0, s1, by1, 0x55FFFFFF);
        }
        for (int i = 1; i < 10; i++) {
            int tickX = bx0 + (bx1 - bx0) * i / 10;
            g.fill(tickX, by0, tickX + 1, by1, 0x40000000);
        }
        String xpText = pr.level() >= Profession.MAX_LEVEL ? "МАКСИМУМ"
            : formatNumber(pr.xp()) + " / " + formatNumber(pr.xpNeeded());
        if (font.width(xpText) < bx1 - bx0 - 4) {
            g.drawString(font, xpText, (bx0 + bx1 - font.width(xpText)) / 2, by0 + 1, 0xFFFFF4DA, true);
        }
    }

    private static Rect toolRect(int tx, int index, int y) {
        int x = tx + index * (TOOL_W + 2);
        return new Rect(x, y - 1, x + TOOL_W, y + 11);
    }

    private static void drawTool(GuiGraphics g, Rect r, String[] icon, boolean active, int mouseX, int mouseY) {
        woodButton(g, r.x0, r.y0, r.x1, r.y1, active ? GOLD_DARK : 0xFF3A2C1E, r.contains(mouseX, mouseY));
        drawPixels(g, icon, r.x0 + 2, r.y0 + 2, active ? 0xFFFFF1C4 : TEXT_LIGHT);
    }

    // ------------------------------------------------------------------ tower

    private void drawTowerShell(GuiGraphics g, float t) {
        int x0 = towerX;
        int x1 = towerX + towerW;
        int frameTop = towerTop + ROOF_H;
        int frameBottom = viewBottom + FRAME;

        int merlon = 10;
        int gap = 6;
        for (int x = x0; x < x1; x += merlon + gap) {
            int mx1 = Math.min(x + merlon, x1);
            g.fill(x, towerTop, mx1, frameTop, STONE_FRAME);
            g.fill(x, towerTop, mx1, towerTop + 1, STONE_FRAME_LIGHT);
            g.fill(mx1 - 1, towerTop, mx1, frameTop, STONE_FRAME_DARK);
        }
        g.fill(x0, frameTop, x1, frameBottom, STONE_FRAME);
        g.fill(x0, frameTop, x1, frameTop + 1, STONE_FRAME_LIGHT);
        g.fill(x0, frameTop, x0 + 1, frameBottom, STONE_FRAME_LIGHT);
        g.fill(x1 - 1, frameTop, x1, frameBottom, STONE_FRAME_DARK);
        g.fill(x0, frameBottom - 1, x1, frameBottom, STONE_FRAME_DARK);
        for (int y = frameTop + 6, i = 0; y < frameBottom - 2; y += 9, i++) {
            int off = (i & 1) * 2;
            g.fill(x0 + 1, y, x0 + FRAME - off, y + 1, STONE_FRAME_DARK);
            g.fill(x1 - FRAME + off, y, x1 - 1, y + 1, STONE_FRAME_DARK);
        }

        int hy0 = frameTop;
        int hy1 = viewTop;
        int hx1 = gridRight + SCROLLBAR_W;
        if (searchActive) {
            drawSearchBar(g, hy0, hy1, hx1, t);
            return;
        }
        g.fill(stairLeft, hy0, hx1, hy1, WOOD_DARK);
        g.fill(stairLeft, hy0, hx1, hy0 + 1, WOOD);
        g.fill(stairLeft, hy1 - 1, hx1, hy1, OUTLINE);
        int ty = hy0 + 3;
        centered(g, "Рів.", stairLeft + STAIR_W / 2, ty, TEXT_DIM);

        ProfessionTree tr = currentTree();
        PerkBranch chosen = currentProgress().chosenClass();
        PerkBranch selBranch = selected == null ? null
            : selected.kind == Kind.PERK ? selected.perk.branch()
            : selected.kind == Kind.CLASS_A ? PerkBranch.CLASS_A
            : selected.kind == Kind.CLASS_B ? PerkBranch.CLASS_B : PerkBranch.CORE;
        drawWingLabel(g, tr.classA(), PerkBranch.CLASS_A, chosen, gridLeft, gridLeft + 2 * colW, ty, selBranch == PerkBranch.CLASS_A);
        int coreX0 = gridLeft + 2 * colW;
        centered(g, "Основи", coreX0 + colW / 2, ty, TEXT_LIGHT);
        if (selBranch == PerkBranch.CORE) {
            g.fill(coreX0 + 8, hy1 - 3, coreX0 + colW - 8, hy1 - 1, withAlpha(GOLD, 0xC0));
        }
        drawWingLabel(g, tr.classB(), PerkBranch.CLASS_B, chosen, gridLeft + 3 * colW, gridRight, ty, selBranch == PerkBranch.CLASS_B);
    }

    private void drawWingLabel(GuiGraphics g, ProfessionClass cls, PerkBranch branch, @Nullable PerkBranch chosen,
                               int x0, int x1, int y, boolean highlight) {
        Component name = className(currentTree().profession(), cls);
        boolean foreign = chosen != null && chosen != branch;
        int color = foreign ? 0xFF9C8A70 : mix(0xFF000000 | cls.color(), 0xFFFFFFFF, 0.35f);
        int w = font.width(name);
        int cx = (x0 + x1) / 2;
        if (foreign) {
            // second class: still learnable, but at a price
            String suffix = " · чужий";
            int sw = font.width(suffix);
            int total = w + sw + 13;
            int sx = cx - total / 2;
            g.drawString(font, name, sx, y, color, true);
            g.drawString(font, suffix, sx + w, y, 0xFF7A6A56, true);
            drawCostCoin(g, sx + w + sw + 3, y - 1, TalentRules.OFF_CLASS_COST, true);
        } else {
            g.drawString(font, name, cx - w / 2, y, color, true);
        }
        if (chosen == branch) {
            drawPixels(g, STAR, cx - w / 2 - 10, y, GOLD);
            drawPixels(g, STAR, cx + w / 2 + 3, y, GOLD);
        }
        PerkSide side = TalentRules.classSide(branch);
        drawPoolIcon(g, side, side == PerkSide.LEFT ? x0 + 4 : x1 - 12, y);
        if (highlight) {
            g.fill(x0 + 8, y + 8, x1 - 8, y + 10, withAlpha(cls.color(), 0xC0));
        }
    }

    private void drawSearchBar(GuiGraphics g, int y0, int y1, int x1, float t) {
        g.fill(stairLeft, y0, x1, y1, 0xFF20160E);
        g.fill(stairLeft, y0, x1, y0 + 1, GOLD_DARK);
        g.fill(stairLeft, y1 - 1, x1, y1, GOLD_DARK);
        int x = stairLeft + 4;
        drawPixels(g, MAGNIFIER, x, y0 + 2, GOLD);
        x += 13;
        String label = "Пошук: ";
        g.drawString(font, label, x, y0 + 3, TEXT_DIM, false);
        x += font.width(label);
        String q = query.isEmpty() ? "" : query;
        g.drawString(font, q, x, y0 + 3, TEXT_LIGHT, false);
        int caretX = x + font.width(q);
        if (((long) (t * 2f)) % 2 == 0) {
            g.fill(caretX + 1, y0 + 2, caretX + 2, y0 + 11, TEXT_LIGHT);
        }
        String info;
        int color;
        if (query.isEmpty()) {
            info = "назва або ефект…   Enter/↓ — далі · Esc — закрити";
            color = TEXT_DIM;
        } else if (matches.isEmpty() && otherMatches.isEmpty()) {
            info = "нічого не знайдено";
            color = 0xFFD07A6A;
        } else {
            info = matches.size() + " тут" + (otherMatches.isEmpty() ? "" : " · " + otherMatches);
            color = matches.isEmpty() ? TEXT_DIM : CYAN;
        }
        int room = x1 - 4 - (caretX + 12);
        if (room > 20) {
            info = font.plainSubstrByWidth(info, room);
            g.drawString(font, info, x1 - 4 - font.width(info), y0 + 3, color, false);
        }
    }

    private void drawViewport(GuiGraphics g, long now, float t) {
        int vx0 = stairLeft;
        int vx1 = gridRight;
        int viewH = viewBottom - viewTop;
        if (viewH <= 0) {
            return;
        }
        g.enableScissor(vx0, viewTop, vx1, viewBottom);
        g.fill(vx0, viewTop, vx1, viewBottom, 0xFF1A1714);

        ProfessionProgress pr = currentProgress();
        forkPlaques.clear();
        int rows = floorLevels.size();
        int scrollPx = Math.round(scroll);
        int firstRow = Math.max(0, scrollPx / floorH);
        int lastRow = Math.min(rows - 1, (scrollPx + viewH) / floorH);

        for (int r = firstRow; r <= lastRow; r++) {
            drawFloor(g, r, rowY(r), t, pr);
        }
        drawFoundation(g, rowY(rows));
        ProfessionBench.lap(2);
        for (int r = Math.max(1, firstRow); r <= lastRow; r++) {
            if (isReached(r - 1, pr) && !isReached(r, pr)) {
                int y = rowY(r);
                float pulse = (Mth.sin(t * 3f) + 1f) / 2f;
                int a = 0x90 + Math.round(0x6F * pulse);
                g.fillGradient(stairLeft, y - 7, gridRight, y - 1, 0x00E8B84A, withAlpha(GOLD, a / 3));
                g.fill(stairLeft, y - 1, gridRight, y + 1, withAlpha(GOLD, a));
                g.fillGradient(stairLeft, y + 1, gridRight, y + 7, withAlpha(GOLD, a / 3), 0x00E8B84A);
            }
        }
        drawPlayerMarker(g, pr, t);
        ProfessionBench.lap(3);
        if (!calm()) {
            drawWingParticles(g, firstRow, lastRow, t, pr);
        }
        ProfessionBench.lap(4);
        ItemBatch.begin();
        for (Node n : nodes) {
            if (n.row >= firstRow && n.row <= lastRow) {
                drawNode(g, n, now, t, pr);
            }
        }
        ItemBatch.drain(g);
        g.flush();
        ProfessionBench.lap(5);

        g.pose().pushPose();
        g.pose().translate(0f, 0f, 300f);
        chooseRect = null;
        if (!pr.isChosen()) {
            g.fill(vx0, viewTop, vx1, viewBottom, 0x68000000);
        }
        for (Node n : nodes) {
            if (n.row >= firstRow && n.row <= lastRow) {
                drawNodeOverlay(g, n, t, pr);
                if (n.kind == Kind.PERK && n.perk.isFork() && n.perk.fork().equals(n.perk.id())) {
                    drawForkPlaque(g, n.perk, n.row, t, pr);
                }
            }
        }
        drawSparks(g, now);
        if (!calm()) {
            drawDust(g, t);
        }
        drawMoreArrows(g, pr, t);
        if (!pr.isChosen()) {
            drawNotChosenBanner(g, pr, t);
        }
        g.fillGradient(vx0, viewTop, vx1, viewTop + 10, 0x90000000, 0x00000000);
        g.fillGradient(vx0, viewBottom - 10, vx1, viewBottom, 0x00000000, 0x90000000);
        g.pose().popPose();

        g.disableScissor();
        ProfessionBench.lap(6);
    }

    /**
     * Learnable perks scrolled out of view: a green arrow at that edge of the tower with how many there are.
     * Clicking it scrolls to the nearest one.
     */
    private void drawMoreArrows(GuiGraphics g, ProfessionProgress pr, float t) {
        moreAbove = null;
        moreBelow = null;
        if (!pr.isChosen() || modal()) {
            return;
        }
        int above = 0;
        int below = 0;
        int nearAbove = -1;
        int nearBelow = Integer.MAX_VALUE;
        for (Node n : nodes) {
            if (n.kind != Kind.PERK || stateOf(n) != State.AVAILABLE) {
                continue;
            }
            int y = rowY(n.row);
            if (y + floorH * 2 / 3 <= viewTop) {
                above++;
                nearAbove = Math.max(nearAbove, n.row);
            } else if (y + floorH / 3 >= viewBottom) {
                below++;
                nearBelow = Math.min(nearBelow, n.row);
            }
        }
        int cx = (gridLeft + gridRight) / 2;
        float bob = calm() ? 0f : (Mth.sin(t * 4f) + 1f) * 1.2f;
        if (above > 0) {
            moreAbove = edgeArrow(g, cx, viewTop + 3 - Math.round(bob), true, above);
            moreAboveRow = nearAbove;
        }
        if (below > 0) {
            moreBelow = edgeArrow(g, cx, viewBottom - 14 + Math.round(bob), false, below);
            moreBelowRow = nearBelow;
        }
    }

    private Rect edgeArrow(GuiGraphics g, int cx, int y, boolean up, int count) {
        String num = String.valueOf(count);
        int w = 13 + font.width(num) + 4;
        int x0 = cx - w / 2;
        Rect r = new Rect(x0, y, x0 + w, y + 11);
        g.fill(r.x0 - 1, r.y0 - 1, r.x1 + 1, r.y1 + 1, OUTLINE);
        g.fill(r.x0, r.y0, r.x1, r.y1, 0xF0203A1C);
        g.fill(r.x0, up ? r.y0 : r.y1 - 1, r.x1, up ? r.y0 + 1 : r.y1, GREEN);
        // chevron
        int ax = x0 + 3;
        for (int i = 0; i < 4; i++) {
            int yy = up ? y + 3 + i : y + 7 - i;
            g.fill(ax + 3 - i, yy, ax + 4 + i, yy + 1, 0xFF8BF07B);
        }
        g.drawString(font, num, x0 + 13, y + 2, 0xFFEFFFE0, false);
        return r;
    }

    private void drawFloor(GuiGraphics g, int r, int y0, float t, ProfessionProgress pr) {
        int y1 = y0 + floorH;
        int level = floorLevels.get(r);
        boolean reached = isReached(r, pr);
        int seed = profIndex * 131 + r * 17;
        int wallTop = y0 + 3;
        int wallBottom = y1 - PLANK_H;

        // stairwell
        g.fill(stairLeft, y0, gridLeft, y1, 0xFF2D2824);
        int steps = 5;
        int stepW = (STAIR_W - 6) / steps;
        int stepTop0 = y0 + 18;
        int stepH = Math.max(3, (wallBottom - stepTop0) / steps);
        for (int k = 0; k < steps; k++) {
            int sx = stairLeft + 3 + k * stepW;
            int top = stepTop0 + k * stepH;
            if (top >= wallBottom) {
                break;
            }
            g.fill(sx, top, sx + stepW, wallBottom, 0xFF5A524A);
            g.fill(sx, top, sx + stepW, top + 1, 0xFF857A6E);
            g.fill(sx + stepW - 1, top, sx + stepW, wallBottom, 0xFF443D37);
        }
        g.fill(stairLeft + 2, y0 + 16, stairLeft + 3 + steps * stepW, y0 + 17, 0xFF6B4A2A); // handrail
        g.fill(gridLeft - 1, y0, gridLeft, y1, 0xFF1C1916);

        // level plaque
        int px0 = stairLeft + 3;
        int px1 = gridLeft - 4;
        int py0 = y0 + 4;
        int py1 = py0 + 11;
        g.fill(px0 - 1, py0 - 1, px1 + 1, py1 + 1, OUTLINE);
        g.fill(px0, py0, px1, py1, reached ? WOOD : 0xFF4A3A2A);
        g.fill(px0, py0, px1, py0 + 1, reached ? WOOD_LIGHT : 0xFF5A4834);
        if (r == 0) {
            drawPixels(g, STAR, (px0 + px1) / 2 - 3, py0 + 2, GOLD);
        } else {
            centeredNoShadow(g, String.valueOf(level), (px0 + px1) / 2, py0 + 2, reached ? GOLD : TEXT_DIM);
        }

        if (r == 0) {
            drawCrestHall(g, y0, y1, wallTop, wallBottom, t, pr);
            return;
        }

        // wall: shared floors are the profession's hall from wall to wall; class wings get their own interior
        // only where class perks live (the entrance hall and from the class floor down)
        g.fill(gridLeft, y0, gridRight, wallTop, 0xFF2A2522);
        ProfessionTree tr = currentTree();
        PerkBranch chosen = pr.chosenClass();
        boolean classFloor = classRow >= 0 && r >= classRow;
        boolean wingFloor = isWingFloor(r);
        WingTheme themeA = wingFloor ? WingTheme.of(tr.classA().id()) : null;
        WingTheme themeB = wingFloor ? WingTheme.of(tr.classB().id()) : null;
        int wingA1 = gridLeft + 2 * colW;
        int wingB0 = gridLeft + 3 * colW;
        boolean calm = calm();
        int tier = depthTier(r);
        if (!wingFloor) {
            WingTheme.paintHall(tr.profession(), g, gridLeft, wallTop, gridRight, wallBottom, seed + 3, t, calm, tier);
            g.fill(gridLeft, wallTop, gridRight, wallBottom, withAlpha(tr.profession().color(), 0x12));
        } else if (themeA != null) {
            themeA.paintWall(g, gridLeft, wallTop, wingA1, wallBottom, seed, t, calm, tier);
        } else {
            bricks(g, gridLeft, wallTop, wingA1, wallBottom, seed);
        }
        if (themeB != null) {
            themeB.paintWall(g, wingB0, wallTop, gridRight, wallBottom, seed + 5, t, calm, tier);
        } else if (wingFloor) {
            bricks(g, wingB0, wallTop, gridRight, wallBottom, seed + 5);
        }
        if (wingFloor) {
            WingTheme.paintHall(tr.profession(), g, wingA1, wallTop, wingB0, wallBottom, seed + 3, t, calm, tier);
            g.fill(wingA1, wallTop, wingB0, wallBottom, withAlpha(tr.profession().color(), 0x12));
        }

        // the foreign wing goes dark only where class perks live
        boolean foreignA = classFloor && chosen == PerkBranch.CLASS_B;
        boolean foreignB = classFloor && chosen == PerkBranch.CLASS_A;
        // floors with perks on both sides: the lights wait for a choice, the chosen side burns, the other goes dark
        boolean sideChoice = r > 0 && rowHasSideChoice(r);
        boolean litL = sideChoice && sideLit(r, PerkSide.LEFT, pr);
        boolean litR = sideChoice && sideLit(r, PerkSide.RIGHT, pr);
        // hovering a perk that would light this floor previews it: its side burns, the other goes dark
        PerkSide preview = sideChoice && !litL && !litR ? previewSide(r, pr) : null;
        boolean lightA = reached && (!sideChoice || litL || preview == PerkSide.LEFT);
        boolean lightB = reached && (!sideChoice || litR || preview == PerkSide.RIGHT);
        boolean darkL = (litR && !litL) || preview == PerkSide.RIGHT;
        boolean darkR = (litL && !litR) || preview == PerkSide.LEFT;
        boolean embers = reached && sideChoice && !litL && !litR && preview == null && rowHasAvailable(r, pr);
        if (r > 0) {
            if (themeA != null) {
                float freeA = !hasNodeAt(r, 0f) ? 0f : !hasNodeAt(r, 1f) ? 1f : -1f;
                if (freeA >= 0f) {
                    themeA.paintMotif(g, gridLeft + Math.round((freeA + 0.5f) * colW), wallTop, wallBottom, t, seed,
                        lightA && !foreignA, calm);
                }
            }
            if (themeB != null) {
                float freeB = !hasNodeAt(r, 4f) ? 4f : !hasNodeAt(r, 3f) ? 3f : -1f;
                if (freeB >= 0f) {
                    themeB.paintMotif(g, gridLeft + Math.round((freeB + 0.5f) * colW), wallTop, wallBottom, t, seed + 5,
                        lightB && !foreignB, calm);
                }
            }
        }
        if (wingFloor) {
            g.fill(gridLeft, wallTop, wingA1, wallBottom, withAlpha(tr.classA().color(), 0x1C));
            g.fill(wingB0, wallTop, gridRight, wallBottom, withAlpha(tr.classB().color(), 0x1C));
        }
        if (darkL) {
            g.fill(gridLeft, wallTop, wingA1, wallBottom, preview != null ? previewDark(t) : 0x70000000);
        } else if (foreignA) {
            g.fill(gridLeft, wallTop, wingA1, wallBottom, 0x48000000);
        }
        if (darkR) {
            g.fill(wingB0, wallTop, gridRight, wallBottom, preview != null ? previewDark(t) : 0x70000000);
        } else if (foreignB) {
            g.fill(wingB0, wallTop, gridRight, wallBottom, 0x48000000);
        }
        // the lit side gets a warm halo over its cells
        if (reached && ((litL && !litR) || preview == PerkSide.LEFT)) {
            sideHalo(g, gridLeft, wingA1, wallTop, wallBottom, t, calm);
        } else if (reached && ((litR && !litL) || preview == PerkSide.RIGHT)) {
            sideHalo(g, wingB0, gridRight, wallTop, wallBottom, t, calm);
        }
        g.fillGradient(gridLeft, wallTop, gridRight, wallTop + 10, 0x70000000, 0x00000000);
        g.fillGradient(gridLeft, wallBottom - 5, gridRight, wallBottom, 0x00000000, 0x40000000);

        // window in the core column when it is free on this floor
        if (r > 0 && !hasNodeAt(r, 2f)) {
            window(g, gridLeft + 2 * colW + colW / 2, wallTop + 7, 16, Math.min(22, wallBottom - wallTop - 16), calm ? 0f : t, seed, reached);
        }
        for (int c = 2; c <= 3; c++) {
            int px = gridLeft + c * colW;
            g.fill(px - 3, wallTop, px + 3, wallBottom, 0xFF5C554E);
            g.fill(px - 3, wallTop, px - 2, wallBottom, 0xFF7E766C);
            g.fill(px + 2, wallTop, px + 3, wallBottom, 0xFF3E3833);
            g.fill(px - 4, wallTop, px + 4, wallTop + 3, 0xFF6A625A);
            g.fill(px - 4, wallBottom - 3, px + 4, wallBottom, 0xFF6A625A);
        }
        if (r > 1 && r != classRow && depthTier(r) != depthTier(r - 1)) {
            tierBand(g, wallTop, tier);
        }
        if (r == classRow && classRow >= 0) {
            lintel(g, gridLeft, wingA1 - 3, wallTop, gridLeft + colW, tr.classA().color(), seed);
            lintel(g, wingB0 + 3, gridRight, wallTop, gridLeft + 4 * colW, tr.classB().color(), seed + 9);
        }
        int lightY = wallTop + (wallBottom - wallTop) / 3;
        float lt = calm ? 0f : t;
        if (r > 0) {
            ProfessionPerk forkA = forkOnRow(r, PerkBranch.CLASS_A);
            ProfessionPerk forkB = forkOnRow(r, PerkBranch.CLASS_B);
            if (forkA != null) {
                signpost(g, forkPostX(forkA), wallTop, wallBottom, forkA, pr, reached);
            } else if (themeA != null) {
                themeA.paintLight(g, gridLeft + colW, lightY, wallTop, t, seed, lightA, calm);
            } else {
                torch(g, gridLeft + colW, lightY, lt, seed, lightA);
            }
            if (forkB != null) {
                signpost(g, forkPostX(forkB), wallTop, wallBottom, forkB, pr, reached);
            } else if (themeB != null) {
                themeB.paintLight(g, gridLeft + 4 * colW, lightY, wallTop, t, seed + 7, lightB, calm);
            } else {
                torch(g, gridLeft + 4 * colW, lightY, lt, seed + 7, lightB);
            }
            // a floor waiting for its choice: both cold lights glow like embers, asking to be lit
            if (embers) {
                if (forkA == null) {
                    ember(g, gridLeft + colW, lightY, t, seed);
                }
                if (forkB == null) {
                    ember(g, gridLeft + 4 * colW, lightY, t, seed + 7);
                }
            }
        }
        if (!reached && hash(seed, 3, 1) % 3 == 0) {
            cobweb(g, gridRight - 1, wallTop, -1);
        }
        if (!reached && hash(seed, 5, 2) % 4 == 0) {
            cobweb(g, gridLeft, wallTop, 1);
        }
        if (r == classRow && classRow >= 0) {
            banner(g, gridLeft + 8, wallTop, 12, 20, tr.classA().color(), lt, 0f);
            banner(g, gridRight - 20, wallTop, 12, 20, tr.classB().color(), lt, 1.3f);
        }

        // planks
        g.fill(stairLeft, wallBottom, gridRight, y1, WOOD);
        g.fill(stairLeft, wallBottom, gridRight, wallBottom + 1, WOOD_LIGHT);
        g.fill(stairLeft, y1 - 1, gridRight, y1, WOOD_DARK);
        for (int x = gridLeft + 20 + (r % 2) * 18; x < gridRight; x += 40) {
            g.fill(x, wallBottom + 1, x + 1, y1 - 1, WOOD_DARK);
        }
        if (!reached) {
            g.fill(stairLeft, y0, gridRight, y1, 0x78080605);
        }
    }

    /**
     * Crossroads signpost between the two sides of a fork: a post with one board pointing to each perk.
     * Once a side is taken its board is gilded and the other one hangs broken.
     */
    private void signpost(GuiGraphics g, int x, int wallTop, int wallBottom, ProfessionPerk first, ProfessionProgress pr,
                          boolean reached) {
        ProfessionPerk rival = rivalOf(first);
        Node a = nodeOf(first);
        if (rival == null || a == null) {
            return;
        }
        boolean firstLeft = nodeCenterX(a) < x;
        boolean takenFirst = pr.rank(first) > 0;
        boolean takenRival = pr.rank(rival) > 0;
        int len = Mth.clamp(colW / 2 - 20, 6, 12);
        int top = wallTop + 6;
        // post
        g.fill(x - 2, top, x + 2, wallBottom, 0xFF4A3220);
        g.fill(x - 2, top, x - 1, wallBottom, 0xFF6B4A2A);
        g.fill(x - 3, top - 2, x + 3, top, 0xFF3A2616);
        // boards: the upper one points left, the lower one right
        for (int k = 0; k < 2; k++) {
            boolean left = k == 0;
            boolean towardsFirst = left == firstLeft;
            boolean taken = towardsFirst ? takenFirst : takenRival;
            boolean rejected = towardsFirst ? takenRival : takenFirst;
            int by = top + 2 + k * 7;
            int body = taken ? 0xFFB8862E : rejected ? 0xFF3A2C22 : reached ? 0xFF8A6238 : 0xFF5A4430;
            int light = taken ? 0xFFF0C860 : rejected ? 0xFF4A3A2C : 0xFFA87A48;
            int dir = left ? -1 : 1;
            int x0 = left ? x - len : x - 3;
            int x1 = left ? x + 3 : x + len;
            int drop = rejected ? 2 : 0;
            g.fill(x0, by + drop, x1, by + 5 + drop, OUTLINE);
            g.fill(x0 + 1, by + 1 + drop, x1 - 1, by + 4 + drop, body);
            g.fill(x0 + 1, by + 1 + drop, x1 - 1, by + 2 + drop, light);
            int tip = left ? x0 : x1 - 1;
            g.fill(tip + dir, by + 1 + drop, tip + dir + 1, by + 4 + drop, OUTLINE);
            g.fill(tip + 2 * dir, by + 2 + drop, tip + 2 * dir + 1, by + 3 + drop, OUTLINE);
            if (rejected) {
                int cxk = (x0 + x1) / 2;
                g.fill(cxk, by + drop, cxk + 1, by + 5 + drop, 0xFF1A120C); // crack
            }
        }
        g.fill(x - 4, wallBottom - 2, x + 4, wallBottom, 0xFF5A524A);
    }

    /**
     * The top floor is the ceremonial "hall of crests", deliberately unlike the working floors below:
     * dark dressed stone, three stained-glass windows (class / profession / class) glowing behind the
     * banners, gilded columns and a red carpet instead of planks.
     */
    private void drawCrestHall(GuiGraphics g, int y0, int y1, int wallTop, int wallBottom, float t, ProfessionProgress pr) {
        ProfessionTree tr = currentTree();
        PerkBranch chosen = pr.chosenClass();
        boolean calm = calm();
        int seed = profIndex * 131 + 999;
        int h = wallBottom - wallTop;

        g.fill(gridLeft, y0, gridRight, wallTop, 0xFF1E1914);
        bricks(g, gridLeft, wallTop, gridRight, wallBottom, seed, 0xFF4E4640, 0xFF2A2420);
        g.fill(gridLeft, wallTop, gridRight, wallBottom, 0x40000000);

        int coreCx = gridLeft + 2 * colW + colW / 2;
        stainedWindow(g, gridLeft + colW, wallTop + 4, Math.min(2 * colW - 30, 80), h - 7, tr.classA().color(),
            chosen == PerkBranch.CLASS_B, t, seed, calm);
        stainedWindow(g, coreCx, wallTop + 4, Math.min(colW - 22, 52), h - 7, tr.profession().color(), false, t, seed + 1, calm);
        stainedWindow(g, gridLeft + 4 * colW, wallTop + 4, Math.min(2 * colW - 30, 80), h - 7, tr.classB().color(),
            chosen == PerkBranch.CLASS_A, t, seed + 2, calm);

        // gilded frieze and columns
        g.fill(gridLeft, wallTop, gridRight, wallTop + 3, 0xFF5E4A2A);
        g.fill(gridLeft, wallTop, gridRight, wallTop + 1, GOLD_DARK);
        g.fill(gridLeft, wallTop + 3, gridRight, wallTop + 4, 0x80000000);
        for (int c = 2; c <= 3; c++) {
            int px = gridLeft + c * colW;
            g.fill(px - 4, wallTop, px + 4, wallBottom, 0xFF6E665D);
            g.fill(px - 4, wallTop, px - 3, wallBottom, 0xFF948B80);
            g.fill(px + 3, wallTop, px + 4, wallBottom, 0xFF4A443E);
            g.fill(px - 1, wallTop + 6, px + 1, wallBottom - 6, 0xFF5A534C);
            g.fill(px - 6, wallTop + 3, px + 6, wallTop + 7, GOLD_DARK);
            g.fill(px - 6, wallTop + 3, px + 6, wallTop + 4, GOLD);
            g.fill(px - 6, wallBottom - 4, px + 6, wallBottom, GOLD_DARK);
            g.fill(px - 6, wallBottom - 4, px + 6, wallBottom - 3, GOLD);
        }
        g.fillGradient(gridLeft, wallTop + 4, gridRight, wallTop + 14, 0x60000000, 0x00000000);

        // carpet
        g.fill(stairLeft, wallBottom, gridRight, y1, 0xFF3A2416);
        g.fill(stairLeft, wallBottom, gridRight, wallBottom + 1, 0xFF5E3C22);
        g.fill(gridLeft + 6, wallBottom + 1, gridRight - 6, y1 - 1, 0xFF7A1E1E);
        g.fill(gridLeft + 6, wallBottom + 1, gridRight - 6, wallBottom + 2, GOLD_DARK);
        g.fill(gridLeft + 6, y1 - 2, gridRight - 6, y1 - 1, GOLD_DARK);
        for (int x = gridLeft + 12; x < gridRight - 12; x += 10) {
            g.fill(x, wallBottom + 3, x + 2, wallBottom + 4, 0xFFB0402E);
        }
        g.fill(stairLeft, y1 - 1, gridRight, y1, WOOD_DARK);
    }

    /** Arched stained-glass window; the panes glow softly in {@code color}. Greyed out for the other class. */
    private static void stainedWindow(GuiGraphics g, int cx, int top, int w, int h, int color, boolean faded, float t,
                                      int seed, boolean calm) {
        int r = w / 2;
        int base = faded ? mix(0xFF000000 | color, 0xFF4A4A4A, 0.7f) : 0xFF000000 | color;
        float pulse = calm ? 0.5f : (Mth.sin(t * 1.3f + seed) + 1f) / 2f;
        int cell = 6;
        for (int dy = -2; dy < h; dy++) {
            int y = top + dy;
            int hw = halfWidth(r + 2, dy + 2) ;
            if (hw <= 0) {
                continue;
            }
            g.fill(cx - hw, y, cx + hw, y + 1, 0xFF6E665D);
        }
        for (int dy = 0; dy < h - 2; dy++) {
            int y = top + dy;
            int hw = halfWidth(r, dy);
            if (hw <= 0) {
                continue;
            }
            int x0 = cx - hw;
            int x1 = cx + hw;
            if (dy % cell == 0) {
                g.fill(x0, y, x1, y + 1, 0xFF1A1410);
                continue;
            }
            int cy = dy / cell;
            for (int cx0 = cx - r - ((cx - r) % cell + cell) % cell; cx0 < x1; cx0 += cell) {
                int sx0 = Math.max(x0, cx0);
                int sx1 = Math.min(x1, cx0 + cell);
                if (sx1 <= sx0) {
                    continue;
                }
                int hh = hash(seed, cx0, cy);
                float k = 0.45f + (hh % 40) / 100f + (1f - dy / (float) h) * 0.25f;
                int pane = scaleColor(base, Math.min(1f, k + (faded ? 0f : pulse * 0.08f)));
                if (!faded && hh % 11 == 0) {
                    pane = mix(pane, 0xFFFFE6A0, 0.35f);
                }
                g.fill(sx0, y, sx1, y + 1, pane);
                if (cx0 >= x0) {
                    g.fill(cx0, y, cx0 + 1, y + 1, 0xFF1A1410);
                }
            }
        }
        g.fill(cx - r - 3, top + h - 2, cx + r + 3, top + h + 1, 0xFF8A8176);
        g.fill(cx - r - 3, top + h - 2, cx + r + 3, top + h - 1, 0xFFA89E90);
        if (!faded) {
            int a = 0x14 + Math.round(pulse * 0x10);
            g.fillGradient(cx - r, top + h + 1, cx + r, top + h + 9, withAlpha(color, a), withAlpha(color, 0));
        }
    }

    /** Half width of a round-topped arch of radius {@code r} at {@code dy} rows below its top. */
    private static int halfWidth(int r, int dy) {
        if (dy < 0) {
            return 0;
        }
        if (dy >= r) {
            return r;
        }
        double d = r - dy - 0.5;
        return (int) Math.round(Math.sqrt(Math.max(0.0, (double) r * r - d * d)));
    }

    /** Rows 1-4 are tier 0, 5-8 tier 1, 9-12 tier 2, deeper tier 3: the walls change material every four floors. */
    private static int depthTier(int r) {
        return r <= 0 ? 0 : Math.min(3, (r - 1) / FLOORS_PER_TIER);
    }

    /** Carved band marking the start of a new depth tier; it gets richer the deeper you go. */
    private void tierBand(GuiGraphics g, int y, int tier) {
        int stone = tier >= 3 ? 0xFF8A6A2E : 0xFF6E665D;
        g.fill(gridLeft, y, gridRight, y + 4, stone);
        g.fill(gridLeft, y, gridRight, y + 1, shade(stone, 30));
        g.fill(gridLeft, y + 4, gridRight, y + 5, 0x90000000);
        for (int x = gridLeft + 6, i = 0; x < gridRight - 6; x += 12, i++) {
            g.fill(x, y + 1, x + 2, y + 3, tier >= 3 ? GOLD : shade(stone, -26));
        }
        int cx = (gridLeft + gridRight) / 2;
        g.fill(cx - 20, y - 1, cx + 20, y + 6, OUTLINE);
        g.fill(cx - 19, y, cx + 19, y + 5, tier >= 3 ? GOLD_DARK : 0xFF5A524A);
        for (int i = 0; i < tier; i++) {
            drawPixels(g, STAR, cx - tier * 5 + i * 10 + 1, y - 1, tier >= 3 ? GOLD : 0xFFD0C4AE);
        }
    }

    /** Floors with class wings: the entrance hall with the class banners and every floor from the class choice down. */
    private boolean isWingFloor(int r) {
        return r == 0 || (classRow >= 0 && r >= classRow);
    }

    private static boolean calm() {
        return ProfessionUiPrefs.calm;
    }

    /** A dialog or the fork window is open: the chart underneath ignores input. */
    private boolean modal() {
        return dialog != null || forkChoice != null;
    }

    /** Stone lintel over a class wing on the class-choice floor, with a keystone in the class colour. */
    private static void lintel(GuiGraphics g, int x0, int x1, int y, int keyX, int color, int seed) {
        for (int x = x0, i = 0; x < x1; x += 11, i++) {
            int c = shade(0xFF7A7268, (hash(seed, i, 31) & 15) - 7);
            g.fill(x, y, Math.min(x + 10, x1), y + 4, c);
            g.fill(x, y, Math.min(x + 10, x1), y + 1, shade(c, 18));
        }
        g.fill(x0, y + 4, x1, y + 5, 0x80000000);
        int body = 0xFF000000 | color;
        g.fill(keyX - 6, y - 1, keyX + 6, y + 10, OUTLINE);
        g.fill(keyX - 5, y, keyX + 5, y + 9, scaleColor(body, 0.8f));
        g.fill(keyX - 5, y, keyX + 5, y + 1, mix(body, 0xFFFFFFFF, 0.35f));
        g.fill(keyX - 4, y + 9, keyX + 4, y + 10, scaleColor(body, 0.5f));
        drawPixels(g, STAR, keyX - 3, y + 1, GOLD);
    }

    private void drawFoundation(GuiGraphics g, int y) {
        if (y >= viewBottom) {
            return;
        }
        int y1 = y + FOUNDATION_H;
        g.fill(stairLeft, y, gridRight, y1, 0xFF33261A);
        for (int i = 0; i < 90; i++) {
            int h = hash(i, profIndex, 55);
            int sx = stairLeft + h % (gridRight - stairLeft);
            int sy = y + 8 + (h >>> 9) % Math.max(1, FOUNDATION_H - 8);
            int s = 1 + (h >>> 4) % 3;
            g.fill(sx, sy, sx + s + 1, sy + s, (h & 1) == 0 ? 0xFF46362A : 0xFF241A12);
        }
        // foundation stones
        for (int x = stairLeft, i = 0; x < gridRight; x += 22, i++) {
            int x1 = Math.min(x + 21, gridRight);
            int c = shade(0xFF5A524A, (hash(i, 3, profIndex) & 15) - 7);
            g.fill(x, y, x1, y + 7, c);
            g.fill(x, y, x1, y + 1, shade(c, 18));
        }
        Component slogan = Component.literal("Ремесло — то шлях до слави!").withStyle(ChatFormatting.BOLD, ChatFormatting.ITALIC);
        int sw = font.width(slogan);
        int cx = (gridLeft + gridRight) / 2;
        int px0 = cx - sw / 2 - 14;
        int px1 = cx + sw / 2 + 14;
        int py0 = y + 14;
        int py1 = py0 + 17;
        g.fill(px0 - 1, py0 - 1, px1 + 1, py1 + 1, OUTLINE);
        g.fill(px0, py0, px1, py1, 0xFF6E665D);
        g.fill(px0, py0, px1, py0 + 1, 0xFF948B80);
        g.fill(px0, py1 - 1, px1, py1, 0xFF4A443E);
        drawPixels(g, STAR, px0 + 4, py0 + 5, GOLD_DARK);
        drawPixels(g, STAR, px1 - 11, py0 + 5, GOLD_DARK);
        g.drawString(font, slogan, cx - sw / 2, py0 + 5, GOLD, true);
    }

    private void drawPlayerMarker(GuiGraphics g, ProfessionProgress pr, float t) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        int y0 = rowY(playerRow(pr));
        int bob = Math.round(Mth.sin(t * 3f) * 1.2f);
        int x = gridLeft - 15;
        int y = y0 + floorH - PLANK_H - 13 + bob;
        g.fill(x - 1, y - 1, x + 11, y + 11, GOLD);
        PlayerFaceRenderer.draw(g, player.getSkin(), x, y, 10);
        g.fill(x + 3, y + 11, x + 7, y + 12, GOLD);
        g.fill(x + 4, y + 12, x + 6, y + 13, GOLD);
    }

    // ------------------------------------------------------------------ nodes

    private void drawNode(GuiGraphics g, Node n, long now, float t, ProfessionProgress pr) {
        int y0 = rowY(n.row);
        int cx = nodeCenterX(n);
        int plankTop = y0 + floorH - PLANK_H;
        State st = stateOf(n);
        boolean sel = n == selected;

        boolean calm = calm();
        float appear = calm ? 1f : clamp01((now - switchedAt - n.row * 55L - (long) (n.col * 25f)) / 280f);
        float pop = sel && !calm ? (float) Math.sin(clamp01((now - selectedAt) / 300f) * Math.PI) : 0f;
        float bob = calm ? 0f : sel ? Mth.sin(t * 3.2f) * 1.5f
            : (st == State.AVAILABLE || st == State.CHOOSE_CLASS) ? Mth.sin(t * 2.4f + n.col) : 0f;
        float angle = sel && !calm ? Mth.sin(t * 2.1f) * 6f : 0f;
        float shake = 0f;
        if (n.shakeAt > 0 && now - n.shakeAt < 350) {
            float p = (now - n.shakeAt) / 350f;
            shake = Mth.sin((now - n.shakeAt) / 18f) * 3f * (1f - p);
        }

        float baseScale;
        float iconCy;
        if (n.kind == Kind.CLASS_A || n.kind == Kind.CLASS_B) {
            ProfessionClass cls = currentTree().classFor(n.kind == Kind.CLASS_A ? PerkBranch.CLASS_A : PerkBranch.CLASS_B);
            boolean locked = isClassLocked(n, pr);
            int bw = 36;
            int bx = cx - bw / 2;
            int by0 = y0 + 5;
            int by1 = plankTop - 10;
            int cloth = scaleColor(0xFF000000 | cls.color(), locked ? 0.3f : 0.62f);
            float sway = calm ? 0f : Mth.sin(t * 1.4f + n.col);
            g.fill(bx - 4, by0, bx + bw + 4, by0 + 3, 0xFF5B3E22);
            g.fill(bx - 5, by0, bx - 3, by0 + 3, GOLD_DARK);
            g.fill(bx + bw + 3, by0, bx + bw + 5, by0 + 3, GOLD_DARK);
            for (int y = by0 + 3; y < by1; y++) {
                int dx = Math.round(sway * (y - by0) / (float) Math.max(1, by1 - by0));
                g.fill(bx + dx, y, bx + bw + dx, y + 1, cloth);
                g.fill(bx + dx, y, bx + dx + 1, y + 1, shade(cloth, 30));
                g.fill(bx + bw + dx - 1, y, bx + bw + dx, y + 1, shade(cloth, -30));
            }
            int dx = Math.round(sway);
            for (int i = 0; i < 6; i++) {
                int notch = (i + 1) * (bw / 2) / 7;
                g.fill(bx + dx, by1 + i, cx - notch + dx, by1 + i + 1, cloth);
                g.fill(cx + notch + dx, by1 + i, bx + bw + dx, by1 + i + 1, cloth);
            }
            g.fill(bx + dx + 2, by1 - 3, bx + bw + dx - 2, by1 - 2, locked ? 0xFF5A4A2A : GOLD);
            baseScale = 1.75f;
            iconCy = (by0 + by1) / 2f + 2f;
            if (sel) {
                glow(g, cx, Math.round(iconCy), 0xFFD070, 0x16);
            }
        } else if (n.kind == Kind.PROFESSION) {
            g.fill(cx - 22, plankTop - 4, cx + 22, plankTop, 0xFF6F675F);
            g.fill(cx - 22, plankTop - 4, cx + 22, plankTop - 3, 0xFF948B80);
            g.fill(cx - 16, plankTop - 8, cx + 16, plankTop - 4, 0xFF7D756C);
            g.fill(cx - 16, plankTop - 8, cx + 16, plankTop - 7, 0xFF9C948A);
            baseScale = 2.25f;
            iconCy = plankTop - 8 - 19f;
            int c = currentTree().profession().color();
            int a = 0x18 + Math.round(0x10 * (Mth.sin(t * 2f) + 1f) / 2f);
            for (int rad = 22; rad >= 10; rad -= 6) {
                g.fill(cx - rad, Math.round(iconCy) - rad, cx + rad, Math.round(iconCy) + rad, withAlpha(c, a));
            }
            if (sel) {
                drawSpotlight(g, cx, y0 + 3, plankTop - 8);
            }
        } else {
            g.fill(cx - 13, plankTop - 3, cx + 13, plankTop, 0xFF7D756C);
            g.fill(cx - 13, plankTop - 3, cx + 13, plankTop - 2, 0xFF9C948A);
            g.fill(cx - 14, plankTop - 1, cx + 14, plankTop, 0xFF5A534C);
            g.fill(cx - 9, plankTop - 4, cx + 9, plankTop - 3, 0x50000000);
            baseScale = 2f;
            iconCy = plankTop - 3 - 18f;
            if (sel) {
                drawSpotlight(g, cx, y0 + 3, plankTop - 3);
                glow(g, cx, Math.round(iconCy), 0xFFD070, 0x16);
            } else if (st == State.MAXED) {
                glow(g, cx, Math.round(iconCy), 0xE8B84A, 0x12);
            }
            if (pr.pendingRank(n.perk) > 0) {
                glow(g, cx, Math.round(iconCy), 0x6FB6FF, 0x12);
            }
            drawRankPips(g, n.perk, cx, plankTop + 1, st, pr, t);
        }

        n.iconCy = iconCy + bob;
        n.iconHalf = Math.round(8f * baseScale);
        float scale = baseScale * easeOutBack(appear) * (1f + 0.22f * pop + (sel && !calm ? 0.04f * Mth.sin(t * 4.2f) : 0f));
        if (scale > 0.01f) {
            renderIcon(g, iconItem(n), PerkIcons.texture(iconTexture(n)), cx + shake, iconCy + bob, scale, angle, tintFor(n, st, pr));
        }
    }

    private void drawNodeOverlay(GuiGraphics g, Node n, float t, ProfessionProgress pr) {
        State st = stateOf(n);
        int cx = nodeCenterX(n);
        int y0 = rowY(n.row);
        int plankTop = y0 + floorH - PLANK_H;
        int top = Math.round(n.iconCy) - n.iconHalf;
        int right = cx + n.iconHalf;
        boolean classLocked = st == State.LOCKED_CLASS || isClassLocked(n, pr);

        // previews of what the hovered perk would close: the other side of its floor, the other side of its fork
        Node hv = hoverNode;
        if (hv != null && hv != n && n.kind == Kind.PERK && hv.row == n.row && stateOf(hv) == State.AVAILABLE) {
            PerkSide lit = previewSide(n.row, pr);
            boolean sideGoesDark = lit != null && TalentRules.side(n.perk) == lit.opposite();
            boolean forkCloses = pr.rank(hv.perk) == 0 && n.perk == rivalOf(hv.perk) && pr.rank(n.perk) == 0;
            if (sideGoesDark || forkCloses) {
                int half = n.iconHalf + 2;
                int cy = Math.round(n.iconCy);
                g.fill(cx - half, cy - half, cx + half, cy + half, previewDark(t));
                if (forkCloses) {
                    drawChains(g, cx, cy, n.iconHalf, t);
                }
            }
        }

        if (st == State.LOCKED_FORK) {
            drawChains(g, cx, Math.round(n.iconCy), n.iconHalf, t);
        } else if (st == State.LOCKED_SIDE) {
            // a dead torch: this side of the floor went dark
            int lx = right - 3;
            int ly = top - 1;
            g.fill(lx - 1, ly - 1, lx + 4, ly + 10, OUTLINE);
            g.fill(lx, ly + 3, lx + 3, ly + 9, 0xFF5B3E22);
            g.fill(lx, ly, lx + 3, ly + 3, 0xFF2A2622);
            g.fill(lx + 1, ly - 1, lx + 2, ly, 0x80A0A0A0);
        } else if (st == State.LOCKED_LEVEL || classLocked) {
            int lx = right - 4;
            int ly = top - 1;
            g.fill(lx - 1, ly - 1, lx + 6, ly + 8, OUTLINE);
            drawPixels(g, LOCK, lx, ly, classLocked ? 0xFFB0574A : 0xFF9A9288);
        } else if (st == State.AVAILABLE || st == State.CHOOSE_CLASS) {
            float pulse = (Mth.sin(t * 5f) + 1f) / 2f;
            int bx = right - 4;
            int by = top - 2;
            g.fill(bx - 1, by - 1, bx + 8, by + 8, OUTLINE);
            boolean off = n.kind == Kind.PERK && isOffClass(n.perk, pr);
            g.fill(bx, by, bx + 7, by + 7, off ? mix(0xFF9A6418, 0xFFF0C050, pulse) : mix(0xFF2F8A2F, 0xFF7BE07B, pulse));
            g.fill(bx + 3, by + 1, bx + 4, by + 6, 0xFFFFFFFF);
            g.fill(bx + 1, by + 3, bx + 6, by + 4, 0xFFFFFFFF);
        } else if (st == State.WAITING) {
            // the next rank opens on this level: say so right on the perk
            String lv = String.valueOf(n.perk.levelForRank(pr.rank(n.perk)));
            int tw = font.width(lv) + 4;
            int bx = right - tw + 5;
            int by = top - 2;
            g.fill(bx - 1, by - 1, bx + tw + 1, by + 9, OUTLINE);
            g.fill(bx, by, bx + tw, by + 8, 0xFF4A4038);
            g.drawString(font, lv, bx + 2, by, 0xFFD8C8A8, false);
        } else if (st == State.NO_POINTS) {
            PerkSide side = pr.payingSide(n.perk);
            int bx = right - 4;
            int by = top - 2;
            g.fill(bx - 1, by - 1, bx + 8, by + 8, OUTLINE);
            g.fill(bx, by, bx + 7, by + 7, 0xFF3A322C);
            drawPixels(g, side == PerkSide.RIGHT ? SUN : MOON, bx, by, 0xFF7A6E62);
        } else if (st == State.MAXED) {
            for (int i = 0; i < 3; i++) {
                float phase = (t * 0.8f + i / 3f) % 1f;
                float a = Mth.sin(phase * Mth.PI);
                int h = hash(n.row, (int) n.col, i + (int) (t * 0.8f + i / 3f));
                int sx = cx - n.iconHalf + h % (2 * n.iconHalf);
                int sy = top + (h >>> 5) % (2 * n.iconHalf);
                int c = withAlpha(0xFFF2C6, Math.round(a * 230));
                g.fill(sx - 1, sy, sx + 2, sy + 1, c);
                g.fill(sx, sy - 1, sx + 1, sy + 2, c);
            }
        }
        if (n.kind == Kind.PERK && isOffClass(n.perk, pr) && st != State.LOCKED_CLASS && st != State.LOCKED_FORK && st != State.LOCKED_SIDE && pr.rank(n.perk) < pr.maxRank(n.perk)) {
            drawCostCoin(g, cx - n.iconHalf - 3, Math.round(n.iconCy) + n.iconHalf - 7, TalentRules.OFF_CLASS_COST,
                st == State.AVAILABLE);
        }
        if (n.kind == Kind.PERK && pr.pendingRank(n.perk) > 0) {
            int bx = cx - n.iconHalf - 3;
            int by = top - 2;
            g.fill(bx - 1, by - 1, bx + 8, by + 8, OUTLINE);
            g.fill(bx, by, bx + 7, by + 7, BLUE);
            String s = String.valueOf(pr.pendingRank(n.perk));
            g.drawString(font, s, bx + 4 - font.width(s) / 2, by, 0xFFFFFFFF, false);
        }

        // the other class's oath explains itself: it can never be taken once a class is chosen
        if (n.kind == Kind.PERK && n.perk.classChoice() && st == State.LOCKED_CLASS
            && !ProfessionUiPrefs.showNames && n != selected) {
            String tag = "інший клас";
            int w = font.width(tag);
            int py = y0 + 4;
            g.fill(cx - w / 2 - 3, py - 1, cx + w / 2 + 3, py + 9, 0xB0201410);
            g.fill(cx - w / 2 - 3, py + 9, cx + w / 2 + 3, py + 10, 0xFF8A3A2A);
            g.drawString(font, tag, cx - w / 2, py, 0xFFD89080, false);
        }

        // name plates (always for the selected perk, for all with H)
        if (n.row > 0 && (ProfessionUiPrefs.showNames || n == selected)) {
            String name = font.plainSubstrByWidth(nodeName(n).getString(), colW - 10);
            int w = font.width(name);
            int py = y0 + 4;
            boolean dim = st == State.LOCKED_LEVEL || st == State.LOCKED_FORK || st == State.LOCKED_SIDE || classLocked;
            g.fill(cx - w / 2 - 3, py - 1, cx + w / 2 + 3, py + 9, n == selected ? 0xE0201410 : 0xB0201410);
            g.drawString(font, name, cx - w / 2, py, n == selected ? GOLD : dim ? TEXT_DIM : TEXT_LIGHT, false);
        }

        if (selected != null && selected != n && selected.kind == Kind.PERK && n.kind == Kind.PERK
            && selected.perk.isFork() && selected.perk.fork().equals(n.perk.fork())) {
            int half = Math.min(colW / 2 - 3, 24);
            int c = forkClosed(n.perk, pr) ? 0xFF8A4A3A : 0xFFC08A3A;
            brackets(g, cx - half, y0 + 6, cx + half, plankTop + PLANK_H - 2, 5, c);
        }
        boolean match = searchActive && !query.isEmpty() && matches.contains(n);
        int half = Math.min(colW / 2 - 3, n.kind == Kind.PERK ? 24 : 26);
        if (n == selected || match) {
            float pulse = (Mth.sin(t * 5f) + 1f) / 2f;
            int off = Math.round(pulse * 2f);
            int c = n == selected ? mix(GOLD, 0xFFFFF1C4, pulse) : mix(0xFF3A9AC8, CYAN, pulse);
            brackets(g, cx - half - off, y0 + 5 - off, cx + half + off, plankTop + PLANK_H - 1 + off, 7, c);
        }
    }

    /** Rusty chains crossed over a perk whose fork went the other way, held by a padlock. */
    private void drawChains(GuiGraphics g, int cx, int cy, int half, float t) {
        int h = half - 2;
        for (int d = -1; d <= 1; d += 2) {
            for (int i = -h, k = 0; i <= h; i += 3, k++) {
                int x = cx + i;
                int y = cy + d * i;
                g.fill(x - 2, y - 2, x + 2, y + 2, OUTLINE);
                g.fill(x - 1, y - 1, x + 1, y + 1, k % 2 == 0 ? 0xFFA09A92 : 0xFF5E5850);
            }
        }
        drawPixels(g, PADLOCK, cx - 3, cy - 3, OUTLINE);
        drawPixels(g, PADLOCK, cx - 4, cy - 4, 0xFFB08A3A);
        g.fill(cx - 3, cy - 4, cx - 2, cy - 3, 0xFFE0C070);
    }

    /**
     * A hanging "або" plaque between the two sides of a fork. Before the choice it glows when the fork is
     * open to the player; after it the plaque turns gold and an arrow points down the chosen path.
     */
    private void drawForkPlaque(GuiGraphics g, ProfessionPerk first, int row, float t, ProfessionProgress pr) {
        ProfessionPerk rival = rivalOf(first);
        Node a = nodeOf(first);
        Node b = rival == null ? null : nodeOf(rival);
        if (a == null || b == null) {
            return;
        }
        int ax = nodeCenterX(a);
        int bx = nodeCenterX(b);
        int mx = forkPostX(first);
        int plankTop = rowY(row) + floorH - PLANK_H;
        int y = plankTop - 15;
        boolean takenA = pr.rank(first) > 0;
        boolean takenB = pr.rank(rival) > 0;
        boolean open = !takenA && !takenB && (stateOf(a) == State.AVAILABLE || stateOf(b) == State.AVAILABLE);
        String text = "або";
        int w = font.width(text) + 6;
        int x0 = mx - w / 2;
        if (y + 11 > viewTop && y - 4 < viewBottom) {
            forkPlaques.add(new ForkPlaque(new Rect(x0 - 3, Math.max(viewTop, y - 5), x0 + w + 3, Math.min(viewBottom, y + 13)), first));
        }
        // chains it hangs on
        g.fill(x0 + 2, y - 4, x0 + 3, y, 0xFF6A625A);
        g.fill(x0 + w - 3, y - 4, x0 + w - 2, y, 0xFF6A625A);
        g.fill(x0 - 1, y - 1, x0 + w + 1, y + 11, OUTLINE);
        if (takenA || takenB) {
            g.fill(x0, y, x0 + w, y + 10, 0xFF8A6A2A);
            g.fill(x0, y, x0 + w, y + 1, GOLD);
            boolean left = (takenA ? ax : bx) < mx;
            int tip = left ? x0 - 5 : x0 + w + 4;
            int dir = left ? 1 : -1;
            for (int i = 0; i < 4; i++) {
                g.fill(tip + dir * i, y + 5 - i, tip + dir * i + 1, y + 6 + i, GOLD);
            }
            g.drawString(font, text, x0 + 3, y + 1, 0xFFFFF0C8, false);
        } else {
            float pulse = open && !calm() ? (Mth.sin(t * 4f) + 1f) / 2f : 0f;
            g.fill(x0, y, x0 + w, y + 10, mix(0xFF5B3E22, 0xFF8A5A22, pulse));
            g.fill(x0, y, x0 + w, y + 1, open ? mix(0xFF9A6418, GOLD, pulse) : WOOD_LIGHT);
            g.drawString(font, text, x0 + 3, y + 1, open ? mix(0xFFE8D8B0, 0xFFFFF4C0, pulse) : 0xFFC8B89A, false);
        }
    }

    /** Amber coin with the point price, shown on perks of the other class. */
    private void drawCostCoin(GuiGraphics g, int x, int y, int cost, boolean affordable) {
        String s = String.valueOf(cost);
        int w = Math.max(9, font.width(s) + 4);
        g.fill(x - 1, y - 1, x + w + 1, y + 10, OUTLINE);
        g.fill(x, y, x + w, y + 9, affordable ? 0xFFE0A030 : 0xFF8A6A3A);
        g.fill(x, y, x + w, y + 1, affordable ? 0xFFFFD880 : 0xFFA88A5A);
        g.fill(x, y + 8, x + w, y + 9, affordable ? 0xFF9A6418 : 0xFF5A4428);
        g.drawString(font, s, x + (w - font.width(s)) / 2 + 1, y + 1, affordable ? 0xFF3A2006 : 0xFF2A1E12, false);
    }

    private void drawSpotlight(GuiGraphics g, int cx, int top, int bottom) {
        g.fillGradient(cx - 17, top, cx + 17, bottom, 0x00FFE6A0, 0x40FFE6A0);
        g.fillGradient(cx - 10, top, cx + 10, bottom, 0x00FFF4D0, 0x30FFF4D0);
    }

    private void drawRankPips(GuiGraphics g, ProfessionPerk perk, int cx, int y, State st, ProfessionProgress pr, float t) {
        int n = perk.maxRank();
        int cap = pr.maxRank(perk);
        int committed = pr.committedRank(perk);
        int total = pr.rank(perk);
        int pw = 4;
        int gap = 2;
        int x = cx - (n * pw + (n - 1) * gap) / 2;
        boolean blink = (Mth.sin(t * 6f) + 1f) / 2f > 0.4f;
        for (int i = 0; i < n; i++) {
            int c;
            if (i < committed) {
                c = GOLD;
            } else if (i < total) {
                c = BLUE;
            } else if (i == total && st == State.AVAILABLE) {
                c = isOffClass(perk, pr) ? (blink ? 0xFFF0C050 : 0xFF9A6418) : blink ? GREEN : 0xFF2F6A2F;
            } else if (i >= cap) {
                c = 0xFF5A2018;
            } else {
                c = 0xFF2E2014;
            }
            g.fill(x, y, x + pw, y + 4, OUTLINE);
            g.fill(x + 1, y + 1, x + pw - 1, y + 3, c);
            if (i >= cap && i >= total) {
                g.fill(x + 1, y + 2, x + pw - 1, y + 3, 0xFF2A0E0A);
            }
            x += pw + gap;
        }
    }

    private static void renderIcon(GuiGraphics g, String itemId, @Nullable PerkIcons.Texture tex, float cx, float cy,
                                   float scale, float angle, @Nullable float[] tint) {
        if (tex == null && ItemBatch.active()) {
            g.pose().pushPose();
            g.pose().translate(cx, cy, 0f);
            if (angle != 0f) {
                g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
            }
            g.pose().scale(scale, scale, 1f);
            ItemBatch.queue(g, PerkIcons.stack(itemId), tint);
            g.pose().popPose();
            return;
        }
        g.flush();
        if (tint != null) {
            RenderSystem.setShaderColor(tint[0], tint[1], tint[2], 1f);
        }
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0f);
        if (angle != 0f) {
            g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        }
        if (tex != null) {
            g.pose().scale(scale / 2f, scale / 2f, 1f);
            int frames = tex.frames();
            int frame = frames > 1 ? (int) ((Util.getMillis() / 125L) % frames) : 0;
            RenderSystem.enableBlend();
            g.blit(tex.location(), -16, -16, 32, 32, 0f, (float) (frame * tex.frameSize()),
                tex.frameSize(), tex.frameSize(), tex.width(), tex.height());
            RenderSystem.disableBlend();
        } else {
            g.pose().scale(scale, scale, 1f);
            g.renderItem(PerkIcons.stack(itemId), -8, -8);
        }
        g.pose().popPose();
        g.flush();
        if (tint != null) {
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
    }

    @Nullable
    private float[] tintFor(Node n, State st, ProfessionProgress pr) {
        if (searchActive && !query.isEmpty() && !matches.contains(n)) {
            return new float[] {0.3f, 0.3f, 0.32f};
        }
        if (isClassLocked(n, pr) || st == State.LOCKED_CLASS) {
            return new float[] {0.45f, 0.3f, 0.3f};
        }
        if (st == State.LOCKED_LEVEL || st == State.NOT_CHOSEN) {
            return new float[] {0.28f, 0.27f, 0.3f};
        }
        if (st == State.LOCKED_FORK) {
            return new float[] {0.34f, 0.31f, 0.38f};
        }
        if (st == State.LOCKED_SIDE) {
            return new float[] {0.3f, 0.29f, 0.3f};
        }
        if (st == State.NEEDS_CLASS) {
            return new float[] {0.55f, 0.55f, 0.6f};
        }
        return null;
    }

    // ------------------------------------------------------------------ scrollbar, sparks, dust

    private void drawScrollbar(GuiGraphics g, int mouseX, int mouseY) {
        int x0 = gridRight + 1;
        int x1 = gridRight + SCROLLBAR_W - 1;
        g.fill(gridRight, viewTop, gridRight + SCROLLBAR_W, viewBottom, 0xFF1D1915);
        int cx = (x0 + x1) / 2;
        for (int y = viewTop + 2; y < viewBottom - 2; y += 4) {
            if (((y - viewTop) / 4) % 2 == 0) {
                g.fill(cx - 1, y, cx + 1, y + 3, 0xFF5E5A56);
            } else {
                g.fill(cx - 2, y, cx - 1, y + 3, 0xFF4A4642);
                g.fill(cx + 1, y, cx + 2, y + 3, 0xFF4A4642);
            }
        }
        float max = maxScroll();
        int viewH = viewBottom - viewTop;
        if (max > 0f) {
            int thumbH = thumbHeight();
            int thumbY = viewTop + Math.round((viewH - thumbH) * (scroll / max));
            boolean hot = draggingScrollbar || (mouseX >= gridRight && mouseX < gridRight + SCROLLBAR_W
                && mouseY >= thumbY && mouseY < thumbY + thumbH);
            g.fill(x0 - 1, thumbY, x1 + 1, thumbY + thumbH, OUTLINE);
            g.fill(x0, thumbY + 1, x1, thumbY + thumbH - 1, hot ? 0xFFB0AAA2 : 0xFF8C8680);
            g.fill(x0, thumbY + 1, x0 + 1, thumbY + thumbH - 1, 0xFFC8C2BA);
        }
        // minimap markers: available (green), search matches (cyan), your floor (gold), selection (white)
        float contentH = contentHeight();
        ProfessionProgress pr = currentProgress();
        int myY = viewTop + Math.round((playerRow(pr) + 1) * floorH / contentH * viewH);
        g.fill(gridRight, myY - 1, gridRight + SCROLLBAR_W, myY + 1, GOLD);
        boolean searching = searchActive && !query.isEmpty();
        for (Node n : nodes) {
            State st = stateOf(n);
            int c;
            if (searching && matches.contains(n)) {
                c = CYAN;
            } else if (st == State.AVAILABLE || st == State.CHOOSE_CLASS) {
                c = n.kind == Kind.PERK && isOffClass(n.perk, pr) ? 0xFFE0A030 : GREEN;
            } else if (n.kind == Kind.PERK && pr.pendingRank(n.perk) > 0) {
                c = BLUE;
            } else {
                continue;
            }
            int my = viewTop + Math.round((n.row * floorH + floorH / 2f) / contentH * viewH);
            g.fill(x0, my - 1, x1, my + 1, c);
        }
        if (selected != null) {
            int my = viewTop + Math.round((selected.row * floorH + floorH / 2f) / contentH * viewH);
            g.fill(gridRight, my, gridRight + SCROLLBAR_W, my + 1, 0xFFFFFFFF);
        }
    }

    private int thumbHeight() {
        int viewH = baseViewBottom - baseViewTop;
        return Mth.clamp(Math.round(viewH * (float) viewH / contentHeight()), 16, viewH);
    }

    private void spawnBurst(Node n, int color) {
        int cx = nodeCenterX(n);
        float contentY = n.iconCy - viewTop + Math.round(scroll);
        long now = Util.getMillis();
        for (int i = 0; i < 26; i++) {
            float a = (float) (Math.PI * 2 * i / 26f) + (hash(i, n.row, 9) % 100) / 100f;
            float speed = 40f + hash(i, 3, n.row) % 60;
            sparks.add(new Spark(cx, contentY, Mth.cos(a) * speed, Mth.sin(a) * speed - 30f, now,
                i % 3 == 0 ? 0xFFFFF4D0 : color));
        }
    }

    private void updateSparks(float dt) {
        long now = Util.getMillis();
        sparks.removeIf(s -> now - s.born > 800);
        for (Spark s : sparks) {
            s.vy += 140f * dt;
            s.x += s.vx * dt;
            s.y += s.vy * dt;
        }
    }

    private void drawSparks(GuiGraphics g, long now) {
        for (Spark s : sparks) {
            float life = 1f - (now - s.born) / 800f;
            int x = Math.round(s.x);
            int y = Math.round(viewTop + s.y - scroll);
            int size = life > 0.5f ? 2 : 1;
            g.fill(x, y, x + size, y + size, withAlpha(s.color, Math.round(255 * clamp01(life))));
        }
    }

    /** Each class wing's own ambient particles: leaves, fireflies, embers, bubbles… */
    private void drawWingParticles(GuiGraphics g, int firstRow, int lastRow, float t, ProfessionProgress pr) {
        ProfessionTree tr = currentTree();
        WingTheme themeA = WingTheme.of(tr.classA().id());
        WingTheme themeB = WingTheme.of(tr.classB().id());
        PerkBranch chosen = pr.chosenClass();
        for (int r = firstRow; r <= lastRow; r++) {
            if (r == 0 || !isWingFloor(r)) {
                continue;
            }
            int y0 = rowY(r) + 3;
            int y1 = rowY(r) + floorH - PLANK_H;
            float base = isReached(r, pr) ? 1f : 0.3f;
            boolean classFloor = classRow >= 0 && r >= classRow;
            boolean choice = rowHasSideChoice(r);
            float sideA = choice && sideLit(r, PerkSide.RIGHT, pr) && !sideLit(r, PerkSide.LEFT, pr) ? 0.2f : 1f;
            float sideB = choice && sideLit(r, PerkSide.LEFT, pr) && !sideLit(r, PerkSide.RIGHT, pr) ? 0.2f : 1f;
            int seed = profIndex * 131 + r * 17;
            if (themeA != null) {
                themeA.paintParticles(g, gridLeft + 4, y0, gridLeft + 2 * colW - 4, y1, t, seed,
                    base * sideA * (classFloor && chosen == PerkBranch.CLASS_B ? 0.3f : 1f));
            }
            if (themeB != null) {
                themeB.paintParticles(g, gridLeft + 3 * colW + 4, y0, gridRight - 4, y1, t, seed + 5,
                    base * sideB * (classFloor && chosen == PerkBranch.CLASS_A ? 0.3f : 1f));
            }
        }
    }

    private void drawDust(GuiGraphics g, float t) {
        int viewH = viewBottom - viewTop;
        int gridW = gridRight - gridLeft;
        for (int i = 0; i < 14; i++) {
            int h = hash(i, 41, 77);
            float speed = 3f + h % 7;
            float x = gridLeft + (h >>> 4) % gridW + Mth.sin(t * 0.7f + i) * 4f;
            float y = viewBottom - ((t * speed + (h >>> 9) % viewH) % viewH);
            int a = 40 + Math.round(35f * (Mth.sin(t * 2f + i) + 1f) / 2f);
            g.fill(Math.round(x), Math.round(y), Math.round(x) + 1, Math.round(y) + 1, withAlpha(0xE8D5A8, a));
        }
    }

    // ------------------------------------------------------------------ info scroll (bottom panel)

    private void drawInfoPanel(GuiGraphics g, long now, float t) {
        int x0 = towerX;
        int x1 = towerX + towerW;
        int y0 = infoY;
        int y1 = infoY + infoH;

        g.fill(x0 + 5, y0 + 3, x1 + 3, y1 + 4, 0x70000000);
        parchment(g, x0 + 7, y0, x1 - 7, y1, profIndex);
        roll(g, x0, y0 - 3, y1 + 3);
        roll(g, x1 - 9, y0 - 3, y1 + 3);

        Node n = selected;
        if (n == null) {
            return;
        }
        ProfessionProgress pr = currentProgress();
        State st = stateOf(n);

        int bx = x0 + 15;
        int by = y0 + (infoH - 38) / 2;
        g.fill(bx, by, bx + 38, by + 38, 0xFF6B4A28);
        g.fill(bx + 2, by + 2, bx + 36, by + 36, 0xFFD8C08C);
        g.fill(bx + 2, by + 2, bx + 36, by + 3, 0xFFB89C68);
        renderIcon(g, iconItem(n), PerkIcons.texture(iconTexture(n)), bx + 19f, by + 19f, 2f, calm() ? 0f : Mth.sin(t * 2f) * 3f, tintFor(n, st, pr));

        int tx = bx + 46;
        int ty = y0 + 6;
        int textRight = x1 - 16;

        // rank ladder on the right
        if (n.kind == Kind.PERK && towerW >= 430) {
            int lx = textRight - 62;
            textRight = lx - 8;
            g.fill(lx - 5, y0 + 5, lx - 4, y1 - 5, 0x305A3A1A);
            int committed = pr.committedRank(n.perk);
            int total = pr.rank(n.perk);
            int[] levels = n.perk.rankLevels();
            int lineH = Math.min(10, (infoH - 10) / Math.max(1, levels.length));
            for (int i = 0; i < levels.length; i++) {
                int ly = y0 + 6 + i * lineH;
                int color;
                String mark;
                if (i < committed) {
                    color = GOLD_DARK;
                    mark = "✔";
                } else if (i < total) {
                    color = INK_BLUE;
                    mark = "✔";
                } else if (levels[i] <= pr.level()) {
                    color = INK_GREEN;
                    mark = "»";
                } else {
                    color = INK_FADED;
                    mark = "";
                }
                g.drawString(font, roman(i + 1), lx, ly, color, false);
                g.drawString(font, "рів. " + levels[i], lx + 16, ly, color, false);
                if (!mark.isEmpty()) {
                    g.drawString(font, mark, lx + 56, ly, color, false);
                }
            }
        }

        MutableComponent name = nodeName(n).withStyle(ChatFormatting.BOLD);
        g.drawString(font, name, tx, ty, INK, false);
        if (n.kind == Kind.PERK) {
            int sx = tx + font.width(name) + 6;
            int committed = pr.committedRank(n.perk);
            int total = pr.rank(n.perk);
            int cap = pr.maxRank(n.perk);
            for (int i = 0; i < n.perk.maxRank() && sx + 7 < textRight; i++) {
                drawPixels(g, STAR, sx, ty, OUTLINE);
                drawPixels(g, STAR, sx, ty - 1, i < committed ? GOLD : i < total ? BLUE : i >= cap ? 0xFF9A6A5A : 0xFFBFA77A);
                sx += 9;
            }
        }

        String subtitle = font.plainSubstrByWidth(nodeSubtitle(n, pr), textRight - tx);
        g.drawString(font, subtitle, tx, ty + 11, INK_SOFT, false);
        g.fill(tx, ty + 21, textRight, ty + 22, 0x305A3A1A);

        int descY = ty + 25;
        int statusY = y1 - 12;
        int maxLines = Math.max(1, (statusY - descY) / 10);
        List<FormattedText> lines = wrap(font, nodeDescription(n, pr), textRight - tx);
        int reveal = calm() ? Integer.MAX_VALUE / 2 : (int) ((now - selectedAt) / 7L);
        for (int i = 0; i < Math.min(lines.size(), maxLines) && reveal > 0; i++) {
            FormattedText line = lines.get(i);
            int len = line.getString().length();
            MutableComponent part = take(line, reveal);
            if (i == maxLines - 1 && lines.size() > maxLines && reveal >= len) {
                part = Component.empty().append(Component.literal(font.plainSubstrByWidth(line.getString(),
                    textRight - tx - font.width("…")) + "…"));
            }
            g.drawString(font, part, tx, descY + i * 10, INK, false);
            if (reveal < len && (now / 250L) % 2 == 0) {
                int caret = tx + font.width(part);
                g.fill(caret + 1, descY + i * 10, caret + 2, descY + i * 10 + 8, INK);
            }
            reveal -= len;
        }

        Status status = statusOf(n, st, pr);
        int color = status.color;
        if (status.pulse) {
            color = mix(color, 0xFF6FCF5F, (Mth.sin(t * 5f) + 1f) / 2f * 0.6f);
        }
        String statusText = font.plainSubstrByWidth(status.text, textRight - tx);
        g.drawString(font, statusText, tx, statusY, color, false);
        if (hintsH == 0) {
            int from = tx + font.width(statusText) + 16;
            drawHints(g, from, statusY - 1, textRight, true, false);
        }
    }

    /** Keycap hint bar (Fallout's bottom button bar). */
    private void drawHints(GuiGraphics g, int x0, int y, int x1, boolean onParchment, boolean centered) {
        ProfessionProgress pr = currentProgress();
        List<String[]> hints = new ArrayList<>();
        if (pr.pendingCount() > 0) {
            hints.add(new String[] {"Ctrl+Enter", "застосувати"});
            hints.add(new String[] {"Ctrl+Z", "відмінити"});
        }
        if (selected != null && selected.kind == Kind.PERK && selected.perk.isFork()) {
            hints.add(new String[] {"X", "розвилка"});
        }
        hints.add(new String[] {"ЛКМ", "вивчити"});
        hints.add(new String[] {"ПКМ", "скасувати"});
        hints.add(new String[] {"F1", "довідка"});
        hints.add(new String[] {"N", "доступні"});
        hints.add(new String[] {"I", "мої таланти"});
        hints.add(new String[] {"V", "класи"});
        hints.add(new String[] {"F", "пошук"});
        hints.add(new String[] {"H", "назви"});
        hints.add(new String[] {"C", "мій рівень"});
        hints.add(new String[] {"Q/E", "професія"});

        List<String[]> fitting = new ArrayList<>();
        int total = 0;
        for (String[] h : hints) {
            int w = hintWidth(h);
            if (total + w > x1 - x0) {
                break;
            }
            fitting.add(h);
            total += w;
        }
        int x = centered ? (x0 + x1 - total) / 2 : x1 - total;
        for (String[] h : fitting) {
            int kw = font.width(h[0]) + 6;
            g.fill(x, y, x + kw, y + 11, onParchment ? 0xFF6B4A28 : 0xFF5A4630);
            g.fill(x + 1, y + 1, x + kw - 1, y + 10, onParchment ? 0xFFF4E8C8 : 0xFF2A2018);
            g.fill(x + 1, y + 9, x + kw - 1, y + 10, onParchment ? 0xFFC9B07A : 0xFF14100C);
            g.drawString(font, h[0], x + 3, y + 1, onParchment ? INK : TEXT_LIGHT, false);
            g.drawString(font, h[1], x + kw + 3, y + 2, onParchment ? INK_SOFT : TEXT_DIM, false);
            x += hintWidth(h);
        }
    }

    private int hintWidth(String[] h) {
        return font.width(h[0]) + 6 + 3 + font.width(h[1]) + 10;
    }

    // ------------------------------------------------------------------ "my perks" summary

    private float summaryProgress(long now) {
        float p = easeOutCubic(clamp01((now - summaryToggledAt) / 240f));
        return summaryOpen ? p : 1f - p;
    }

    private void rebuildSummary(ProfessionProgress pr) {
        summaryRows.clear();
        ProfessionTree tr = currentTree();
        int y = 0;
        PerkBranch[] order = {PerkBranch.CORE, PerkBranch.CLASS_A, PerkBranch.CLASS_B};
        for (PerkBranch branch : order) {
            List<ProfessionPerk> perks = new ArrayList<>();
            for (ProfessionPerk p : tr.perks()) {
                if (p.branch() == branch && pr.rank(p) > 0) {
                    perks.add(p);
                }
            }
            if (perks.isEmpty()) {
                continue;
            }
            String header = branch == PerkBranch.CORE ? "Основи професії"
                : "Клас «" + className(tr.profession(), tr.classFor(branch)).getString() + "»";
            summaryRows.add(new SummaryRow(null, header, y, 14));
            y += 14;
            for (ProfessionPerk p : perks) {
                summaryRows.add(new SummaryRow(p, "", y, 23));
                y += 23;
            }
        }
        summaryContentH = y;
    }

    private int summaryListTop() {
        return viewTop + 24;
    }

    private int summaryListBottom() {
        return viewBottom - 9;
    }

    private void drawSummary(GuiGraphics g, long now, int mouseX, int mouseY) {
        float p = summaryProgress(now);
        if (p <= 0.001f) {
            return;
        }
        ProfessionProgress pr = currentProgress();
        ProfessionTree tr = currentTree();
        rebuildSummary(pr);
        summaryScroll = Mth.clamp(summaryScroll, 0f, Math.max(0f, summaryContentH - (summaryListBottom() - summaryListTop())));

        int x0 = stairLeft;
        int x1 = gridRight;
        int regionH = viewBottom - viewTop;
        int top = viewTop - Math.round((1f - p) * regionH);

        g.pose().pushPose();
        g.pose().translate(0f, 0f, 350f);
        g.enableScissor(x0, viewTop, x1, viewBottom);
        parchment(g, x0, top, x1, top + regionH, 7 + profIndex);
        hRoll(g, x0 + 2, x1 - 2, top + regionH - 8);

        int learned = 0;
        int totalRanks = 0;
        int ownedRanks = 0;
        for (ProfessionPerk perk : tr.perks()) {
            totalRanks += perk.maxRank();
            ownedRanks += pr.rank(perk);
            if (pr.rank(perk) > 0) {
                learned++;
            }
        }
        Component title = Component.literal("Мої таланти — " + professionName(tr.profession()).getString()).withStyle(ChatFormatting.BOLD);
        g.drawString(font, title, x0 + 10, top + 6, INK, false);
        String totals = "талантів " + learned + "/" + tr.perks().size() + " · рангів " + ownedRanks + "/" + totalRanks
            + " · вільних: " + freeBoth();
        int tw = font.width(totals);
        if (x0 + 20 + font.width(title) + tw < x1 - 8) {
            g.drawString(font, totals, x1 - 10 - tw, top + 6, INK_SOFT, false);
        }
        g.fill(x0 + 8, top + 17, x1 - 8, top + 18, 0x405A3A1A);

        int listTop = summaryListTop() - (viewTop - top);
        int listBottom = summaryListBottom() - (viewTop - top);
        int clipTop = Math.max(viewTop, listTop);
        int clipBottom = Math.min(viewBottom, listBottom);
        if (clipBottom <= clipTop) {
            g.disableScissor();
            g.pose().popPose();
            return;
        }
        g.enableScissor(x0, clipTop, x1, clipBottom);
        if (summaryRows.isEmpty()) {
            centeredNoShadow(g, "Ти ще не вивчив жодного таланту.", (x0 + x1) / 2, listTop + 12, INK_SOFT);
            centeredNoShadow(g, "Зелені значки «+» на схемі — те, що можна взяти вже зараз.", (x0 + x1) / 2, listTop + 24, INK_FADED);
        }
        for (SummaryRow row : summaryRows) {
            int ry = listTop + row.y - Math.round(summaryScroll);
            if (ry + row.h < listTop || ry > listBottom) {
                continue;
            }
            if (row.perk == null) {
                g.drawString(font, row.header, x0 + 10, ry + 4, INK_AMBER, false);
                g.fill(x0 + 12 + font.width(row.header), ry + 8, x1 - 10, ry + 9, 0x305A3A1A);
                continue;
            }
            ProfessionPerk perk = row.perk;
            boolean hot = p >= 1f && mouseX >= x0 && mouseX < x1 && mouseY >= ry && mouseY < ry + row.h
                && mouseY >= listTop && mouseY < listBottom;
            if (hot) {
                g.fill(x0 + 4, ry, x1 - 4, ry + row.h - 1, 0x206B4A20);
            }
            renderIcon(g, perk.icon(), PerkIcons.texture(PerkIcons.path(tr.profession().id(), perk.id())),
                x0 + 18f, ry + 11f, 1f, 0f, null);
            int rank = pr.rank(perk);
            int pend = pr.pendingRank(perk);
            MutableComponent name = Component.translatableWithFallback(perk.nameKey(), perk.name()).withStyle(ChatFormatting.BOLD)
                .append(Component.literal("  " + roman(rank)).withStyle(s -> s.withColor(INK_AMBER & 0xFFFFFF)));
            if (pend > 0) {
                name.append(Component.literal("  (заплановано +" + pend + ")").withStyle(s -> s.withBold(false).withColor(INK_BLUE & 0xFFFFFF)));
            }
            g.drawString(font, name, x0 + 32, ry + 2, INK, false);
            int cap = pr.maxRank(perk);
            String rankText = (isOffClass(perk, pr) ? "чужий клас · " : "") + rank + "/" + cap;
            g.drawString(font, rankText, x1 - 12 - font.width(rankText), ry + 2, rank >= cap ? GOLD_DARK : INK_SOFT, false);
            FormattedText desc = font.substrByWidth(
                rankedDescription(Component.translatableWithFallback(perk.descKey(), perk.description()).getString(), rank),
                x1 - 12 - (x0 + 32));
            g.drawString(font, Language.getInstance().getVisualOrder(desc), x0 + 32, ry + 12, INK_SOFT, false);
        }
        g.disableScissor();
        g.disableScissor();
        g.pose().popPose();
    }

    // ------------------------------------------------------------------ side panels: class comparison & legend

    private float panelProgress(long now) {
        float p = easeOutCubic(clamp01((now - panelToggledAt) / 240f));
        return panel != Panel.NONE ? p : 1f - p;
    }

    private void openPanel(Panel which) {
        if (panel == which) {
            closePanel();
            return;
        }
        if (summaryOpen) {
            summaryOpen = false;
            summaryToggledAt = 0L;
        }
        panel = which;
        panelShown = which;
        panelToggledAt = Util.getMillis();
        if (which == Panel.LEGEND && !ProfessionUiPrefs.seenLegend) {
            ProfessionUiPrefs.seenLegend = true;
            ProfessionUiPrefs.save();
        }
        panelScroll = 0f;
        playUi(SoundEvents.BOOK_PAGE_TURN, 1.0f, 0.7f);
    }

    private void closePanel() {
        if (panel == Panel.NONE) {
            return;
        }
        panel = Panel.NONE;
        panelToggledAt = Util.getMillis();
        playUi(SoundEvents.BOOK_PAGE_TURN, 1.2f, 0.7f);
    }

    private void toggleCalm() {
        ProfessionUiPrefs.calm = !ProfessionUiPrefs.calm;
        ProfessionUiPrefs.save();
        toast(ProfessionUiPrefs.calm ? "Менше анімацій: увімкнено" : "Менше анімацій: вимкнено", INK_SOFT);
    }

    private void drawPanel(GuiGraphics g, long now, int mouseX, int mouseY) {
        float p = panelProgress(now);
        calmToggle = Rect.EMPTY;
        legendOk = Rect.EMPTY;
        panelLinks.clear();
        panelHover = net.minecraft.world.item.ItemStack.EMPTY;
        if (p <= 0.001f) {
            return;
        }
        ProfessionTree tr = currentTree();
        int x0 = stairLeft;
        int x1 = gridRight;
        int regionH = viewBottom - viewTop;
        int top = viewTop - Math.round((1f - p) * regionH);
        boolean interactive = p >= 1f && !modal();

        g.pose().pushPose();
        g.pose().translate(0f, 0f, 350f);
        g.enableScissor(x0, viewTop, x1, viewBottom);
        parchment(g, x0, top, x1, top + regionH, 11 + profIndex);
        hRoll(g, x0 + 2, x1 - 2, top + regionH - 8);

        String titleText = panelShown == Panel.COMPARE
            ? "Порівняння класів — " + professionName(tr.profession()).getString()
            : panelShown == Panel.UNLOCKS ? "Відкриття — " + professionName(tr.profession()).getString()
            : "Довідка — як читати схему";
        Component title = Component.literal(titleText).withStyle(ChatFormatting.BOLD);
        g.drawString(font, title, x0 + 10, top + 6, INK, false);
        String sub = panelShown == Panel.COMPARE ? "клік — перейти до таланту · V / Esc — закрити"
            : panelShown == Panel.UNLOCKS ? "наведи на предмет — підказка · U / Esc — закрити" : "F1 / Esc — закрити";
        int sw = font.width(sub);
        if (x0 + 24 + font.width(title) + sw < x1 - 8) {
            g.drawString(font, sub, x1 - 10 - sw, top + 6, INK_FADED, false);
        }
        g.fill(x0 + 8, top + 17, x1 - 8, top + 18, 0x405A3A1A);

        int listTop = top + 22;
        int listBottom = top + regionH - 9;
        int clipTop = Math.max(viewTop, listTop);
        int clipBottom = Math.min(viewBottom, listBottom);
        if (clipBottom <= clipTop) {
            g.disableScissor();
            g.pose().popPose();
            return;
        }
        g.enableScissor(x0, clipTop, x1, clipBottom);
        int y = listTop + 2 - Math.round(panelScroll);
        int contentH = panelShown == Panel.COMPARE
            ? drawCompare(g, x0, x1, y, mouseX, mouseY, interactive, clipTop, clipBottom)
            : panelShown == Panel.UNLOCKS ? drawUnlocks(g, x0, x1, y, mouseX, mouseY, interactive, clipTop, clipBottom)
            : drawLegend(g, x0, x1, y, mouseX, mouseY, interactive, clipTop, clipBottom);
        panelContentH = contentH + 6;
        g.disableScissor();
        g.disableScissor();

        float maxPanel = Math.max(0f, panelContentH - (listBottom - listTop));
        panelScroll = Mth.clamp(panelScroll, 0f, maxPanel);
        if (maxPanel > 0f) {
            int trackH = listBottom - listTop - 4;
            int thumbH = Math.max(12, Math.round(trackH * (listBottom - listTop) / (float) panelContentH));
            int ty = listTop + 2 + Math.round((trackH - thumbH) * (panelScroll / maxPanel));
            g.fill(x1 - 6, listTop + 2, x1 - 4, listTop + 2 + trackH, 0x305A3A1A);
            g.fill(x1 - 6, ty, x1 - 4, ty + thumbH, INK_SOFT);
        }
        g.pose().popPose();
        if (!panelHover.isEmpty()) {
            g.renderTooltip(font, panelHover, mouseX, mouseY);
        }
    }

    // ------------------------------------------------------------------ unlocks: what each level opens

    private static final int UNLOCK_CELL = 18;

    private int drawUnlocks(GuiGraphics g, int x0, int x1, int y, int mouseX, int mouseY, boolean interactive,
                            int clipTop, int clipBottom) {
        Profession prof = currentTree().profession();
        ProfessionProgress pr = currentProgress();
        boolean cook = prof == Profession.COOK;
        java.util.Map<net.minecraft.resources.ResourceLocation, Integer> table = cook
            ? com.example.mod_template.unlock.Unlocks.CLIENT.dishes
            : prof == Profession.FARMER ? com.example.mod_template.unlock.Unlocks.CLIENT.crops : java.util.Map.of();
        int pad = 12;
        int width = x1 - x0 - 2 * pad - 6;
        int yy = y;
        if (table.isEmpty()) {
            String text = cook || prof == Profession.FARMER
                ? "Список ще не прийшов від сервера — зайди у світ ще раз."
                : "У цієї професії нічого не відкривається за рівнями. Відкриття мають Фермер (рослини, які можна садити)"
                + " і Кухар (страви, які можна готувати).";
            return drawWrapped(g, text, x0 + pad, yy, width, INK_SOFT) + 4;
        }
        int level = pr.isChosen() ? pr.level() : 0;
        String intro = cook
            ? "Страви відкриваються щоп'ять рівнів: що слабший баф, то раніше. Закриту страву не приготуєш — "
            + "її рецепта в тебе просто немає (ні у верстаті, ні в EMI), а казан чи піч її не зварять."
            : "Рослини відкриваються щоп'ять рівнів: що цінніші страви з урожаю, то пізніше. Закриту рослину не посадиш, "
            + "а дикий урожай з неї — без зірок.";
        yy += drawWrapped(g, intro, x0 + pad, yy, width, INK_SOFT) + 3;

        java.util.TreeMap<Integer, java.util.List<net.minecraft.world.item.ItemStack>> groups = new java.util.TreeMap<>();
        for (java.util.Map.Entry<net.minecraft.resources.ResourceLocation, Integer> e : table.entrySet()) {
            net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(e.getKey());
            if (item != net.minecraft.world.item.Items.AIR) {
                groups.computeIfAbsent(e.getValue(), k -> new ArrayList<>()).add(new net.minecraft.world.item.ItemStack(item));
            }
        }
        int open = 0;
        int total = 0;
        for (java.util.Map.Entry<Integer, java.util.List<net.minecraft.world.item.ItemStack>> e : groups.entrySet()) {
            total += e.getValue().size();
            open += e.getKey() <= level ? e.getValue().size() : 0;
            e.getValue().sort(java.util.Comparator.comparing(st -> st.getHoverName().getString()));
        }
        String summary = (pr.isChosen() ? "Твій рівень " + level : "Професію не обрано — тобі доступне лише відкрите всім")
            + " · відкрито " + open + " з " + total;
        g.drawString(font, summary, x0 + pad, yy, INK_AMBER, false);
        yy += 13;

        Integer next = groups.higherKey(level);
        int cols = Math.max(1, width / UNLOCK_CELL);
        for (java.util.Map.Entry<Integer, java.util.List<net.minecraft.world.item.ItemStack>> e : groups.entrySet()) {
            int at = e.getKey();
            boolean reached = at <= level;
            boolean isNext = next != null && at == next;
            java.util.List<net.minecraft.world.item.ItemStack> items = e.getValue();
            if (yy + 14 > clipTop && yy < clipBottom) {
                if (isNext) {
                    g.fill(x0 + pad, yy - 2, x1 - pad - 6, yy - 1, GOLD); // the edge of what you can do now
                }
                String badge = at == 0 ? "усім" : String.valueOf(at);
                int bw = Math.max(19, font.width(badge) + 6);
                g.fill(x0 + pad, yy, x0 + pad + bw, yy + 10, reached ? 0xFF4E7A34 : isNext ? GOLD_DARK : 0xFF8A7A62);
                g.drawString(font, badge, x0 + pad + (bw - font.width(badge)) / 2, yy + 1, 0xFFFFF4DA, false);
                String label = at == 0 ? "Доступно кожному гравцеві, навіть без професії" : "Рівень " + at;
                int lx = x0 + pad + bw + 5;
                g.drawString(font, Component.literal(label).withStyle(ChatFormatting.BOLD), lx, yy + 1, reached ? INK : INK_FADED, false);
                String count = items.size() + " " + plural(items.size(), cook ? new String[] {"страва", "страви", "страв"}
                    : new String[] {"рослина", "рослини", "рослин"});
                g.drawString(font, count, lx + font.width(Component.literal(label).withStyle(ChatFormatting.BOLD)) + 6, yy + 1,
                    INK_FADED, false);
                String state = reached ? "відкрито ✔" : isNext ? "наступне · ще " + (at - level) + " рів." : "ще " + (at - level) + " рів.";
                g.drawString(font, state, x1 - pad - 6 - font.width(state), yy + 1,
                    reached ? 0xFF3E6A28 : isNext ? GOLD_DARK : INK_FADED, false);
            }
            yy += 13;
            for (int i = 0; i < items.size(); i++) {
                int cx = x0 + pad + (i % cols) * UNLOCK_CELL;
                int cy = yy + (i / cols) * UNLOCK_CELL;
                if (cy + UNLOCK_CELL <= clipTop || cy >= clipBottom) {
                    continue;
                }
                boolean hot = interactive && mouseX >= cx && mouseX < cx + UNLOCK_CELL - 1 && mouseY >= cy
                    && mouseY < cy + UNLOCK_CELL - 1 && mouseY >= clipTop && mouseY < clipBottom;
                g.fill(cx, cy, cx + UNLOCK_CELL - 1, cy + UNLOCK_CELL - 1, hot ? 0x60B8862E : reached ? 0x30FFF4DA : 0x225A3A1A);
                g.renderItem(items.get(i), cx + 1, cy + 1);
                if (!reached) {
                    g.pose().pushPose();
                    g.pose().translate(0f, 0f, 250f);
                    g.fill(cx, cy, cx + UNLOCK_CELL - 1, cy + UNLOCK_CELL - 1, 0x99D8C8A4); // faded: not open yet
                    g.pose().popPose();
                }
                if (hot) {
                    panelHover = items.get(i);
                }
            }
            yy += ((items.size() + cols - 1) / cols) * UNLOCK_CELL + 7;
        }
        return yy - y;
    }

    /** Draws text wrapped to the width; returns the height used. */
    private int drawWrapped(GuiGraphics g, String text, int x, int y, int width, int color) {
        List<FormattedText> lines = wrap(font, Component.literal(text), width);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, Language.getInstance().getVisualOrder(lines.get(i)), x, y + i * 9, color, false);
        }
        return lines.size() * 9;
    }

    /** Ukrainian plural: 1 страва, 2 страви, 5 страв. */
    private static String plural(int n, String[] forms) {
        int m10 = n % 10;
        int m100 = n % 100;
        if (m10 == 1 && m100 != 11) {
            return forms[0];
        }
        if (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) {
            return forms[1];
        }
        return forms[2];
    }

    private int drawCompare(GuiGraphics g, int x0, int x1, int y, int mouseX, int mouseY, boolean interactive,
                            int clipTop, int clipBottom) {
        ProfessionTree tr = currentTree();
        ProfessionProgress pr = currentProgress();
        Profession prof = tr.profession();
        PerkBranch chosen = pr.chosenClass();
        int pad = 10;
        int gap = 14;
        int colWidth = (x1 - x0 - 2 * pad - gap - 6) / 2;
        int height = 0;
        for (int side = 0; side < 2; side++) {
            PerkBranch branch = side == 0 ? PerkBranch.CLASS_A : PerkBranch.CLASS_B;
            ProfessionClass cls = tr.classFor(branch);
            int cx0 = x0 + pad + side * (colWidth + gap);
            int cx1 = cx0 + colWidth;
            int yy = y;
            int body = 0xFF000000 | cls.color();
            boolean closed = chosen != null && chosen != branch;

            g.fill(cx0 - 1, yy - 1, cx1 + 1, yy + 17, OUTLINE);
            g.fill(cx0, yy, cx1, yy + 16, scaleColor(body, closed ? 0.3f : 0.6f));
            g.fill(cx0, yy, cx1, yy + 1, scaleColor(body, closed ? 0.45f : 0.85f));
            renderIcon(g, cls.icon(), PerkIcons.texture(PerkIcons.path(prof.id(), cls.id())), cx0 + 9f, yy + 8f, 0.75f, 0f,
                closed ? new float[] {0.45f, 0.4f, 0.4f} : null);
            g.drawString(font, className(prof, cls).withStyle(ChatFormatting.BOLD), cx0 + 19, yy + 4,
                closed ? 0xFFB8AC9C : 0xFFFFF4DA, true);
            String tag = chosen == branch ? (pr.committedClass() == null ? "заплановано" : "твій клас")
                : closed ? "чужий: " + TalentRules.OFF_CLASS_COST + " очки, до " + TalentRules.OFF_CLASS_MAX_LEVEL + " рів."
                : TalentRules.classSide(branch).plural + " очки";
            if (!tag.isEmpty()) {
                g.drawString(font, tag, cx1 - 4 - font.width(tag), yy + 4, chosen == branch ? GOLD : 0xFFD8A090, true);
            }
            yy += 20;

            List<FormattedText> desc = wrap(font, Component.literal(
                Component.translatableWithFallback(cls.descKey(prof), cls.description()).getString()), colWidth);
            for (int i = 0; i < Math.min(4, desc.size()); i++) {
                g.drawString(font, Language.getInstance().getVisualOrder(desc.get(i)), cx0, yy, INK_SOFT, false);
                yy += 9;
            }
            // which pool this class spends, and whether other professions already lean on it
            drawPoolIcon(g, TalentRules.classSide(branch), cx0, yy + 1);
            Status advice = chosen == null ? classAdvice(branch)
                : new Status(TalentRules.classSide(branch).plural.substring(0, 1).toUpperCase(Locale.ROOT)
                    + TalentRules.classSide(branch).plural.substring(1) + " очки · вільно "
                    + ProfessionProgress.free(TalentRules.classSide(branch)), INK_SOFT, false);
            List<FormattedText> adv = wrap(font, Component.literal(advice.text()), colWidth - 12);
            for (int i = 0; i < Math.min(2, adv.size()); i++) {
                g.drawString(font, Language.getInstance().getVisualOrder(adv.get(i)), cx0 + 11, yy + 1, advice.color(), false);
                yy += 9;
            }
            yy += 4;

            List<ProfessionPerk> perks = new ArrayList<>();
            for (ProfessionPerk perk : tr.perks()) {
                if (perk.branch() == branch) {
                    perks.add(perk);
                }
            }
            perks.sort((a, b) -> Integer.compare(a.unlockLevel(), b.unlockLevel()));
            for (ProfessionPerk perk : perks) {
                int rowH = 22;
                boolean visible = yy + rowH > clipTop && yy < clipBottom;
                if (visible) {
                    boolean hot = interactive && mouseX >= cx0 && mouseX < cx1 && mouseY >= yy && mouseY < yy + rowH - 1
                        && mouseY >= clipTop && mouseY < clipBottom;
                    if (hot) {
                        g.fill(cx0 - 2, yy, cx1 + 2, yy + rowH - 1, 0x266B4A20);
                    }
                    boolean reached = perk.unlockLevel() <= pr.level();
                    boolean rivalSide = perk.isFork() && !perk.fork().equals(perk.id());
                    boolean chained = forkClosed(perk, pr);
                    String lvl = rivalSide ? "або" : String.valueOf(perk.unlockLevel());
                    int bw = Math.max(17, font.width("або") + 4);
                    g.fill(cx0, yy + 2, cx0 + bw, yy + 12, perk.isFork() ? (reached ? 0xFF8A5A22 : 0xFF7A6A52)
                        : reached ? 0xFF4E7A34 : 0xFF8A7A62);
                    g.drawString(font, lvl, cx0 + (bw - font.width(lvl)) / 2 + 1, yy + 3, 0xFFFFF4DA, false);
                    int rank = pr.rank(perk);
                    boolean perkClosed = (closed && !TalentRules.offClassAllowed(perk)) || chained;
                    renderIcon(g, perk.icon(), PerkIcons.texture(PerkIcons.path(prof.id(), perk.id())), cx0 + bw + 9f, yy + 8f,
                        0.75f, 0f, perkClosed ? new float[] {0.45f, 0.4f, 0.4f} : null);
                    if (closed && !perkClosed) {
                        drawCostCoin(g, cx0 + bw + 1, yy + 11, TalentRules.OFF_CLASS_COST,
                            ProfessionProgress.free(TalentRules.side(perk)) >= TalentRules.OFF_CLASS_COST);
                    }
                    int tx = cx0 + bw + 19;
                    MutableComponent name = Component.translatableWithFallback(perk.nameKey(), perk.name()).withStyle(ChatFormatting.BOLD);
                    if (perk.classChoice()) {
                        name.append(Component.literal(" ★").withStyle(s -> s.withColor(GOLD_DARK & 0xFFFFFF)));
                    }
                    if (rank > 0) {
                        name.append(Component.literal(" " + roman(rank)).withStyle(s -> s.withColor(INK_AMBER & 0xFFFFFF)));
                    }
                    g.drawString(font, Language.getInstance().getVisualOrder(font.substrByWidth(name, cx1 - tx)), tx, yy + 1,
                        perkClosed ? INK_FADED : INK, false);
                    FormattedText line = font.substrByWidth(rankedDescription(
                        Component.translatableWithFallback(perk.descKey(), perk.description()).getString(), rank), cx1 - tx);
                    g.drawString(font, Language.getInstance().getVisualOrder(line), tx, yy + 11, INK_SOFT, false);
                    if (interactive) {
                        panelLinks.add(new PanelLink(new Rect(cx0, Math.max(yy, clipTop), cx1, Math.min(yy + rowH - 1, clipBottom)), perk));
                    }
                }
                yy += rowH;
            }
            height = Math.max(height, yy - y);
        }
        int dx = x0 + pad + colWidth + gap / 2;
        g.fill(dx, y, dx + 1, y + height, 0x405A3A1A);
        return height;
    }

    private static final String[][] LEGEND_KEYS = {
        {"ЛКМ / Enter", "вивчити ранг (Shift — усі)"},
        {"ПКМ / Backspace", "скасувати запланований"},
        {"Ctrl+Enter", "застосувати зміни"},
        {"Ctrl+Z", "відмінити останнє"},
        {"WASD / стрілки", "ходити схемою"},
        {"Q / E · 1–6", "інша професія"},
        {"N", "наступний доступний"},
        {"X", "розвилка: порівняти шляхи"},
        {"C", "мій поверх"},
        {"F або /", "пошук талантів"},
        {"I", "мої таланти"},
        {"V", "порівняти класи"},
        {"U", "відкриття: страви й рослини за рівнями"},
        {"H", "назви на схемі"},
        {"M", "менше анімацій"},
        {"PgUp / PgDn", "гортати поверхи"},
    };

    private int drawLegend(GuiGraphics g, int x0, int x1, int y, int mouseX, int mouseY, boolean interactive,
                           int clipTop, int clipBottom) {
        int pad = 12;
        int yy = y;
        g.drawString(font, "Позначки на схемі", x0 + pad, yy, INK_AMBER, false);
        yy += 12;
        String[] texts = {
            "можна вивчити просто зараз",
            "заплановано — ще не підтверджено",
            "ранги: вивчені · заплановані · наступний",
            "потрібен вищий рівень професії",
            null, // (was: the other class is closed — both classes are open now)
            "золота лінія — межа твого рівня",
            "твій поверх (C — перейти)",
            "талант опановано повністю",
            null, // (was: off-class price)
            "дороговказ «або» — розвилка: з двох талантів лише один",
            "ланцюги — на розвилці ти обрав інший шлях",
            "місяць — ліві очки: ліве крило й ліві Основи",
            "сонце — праві очки: праве крило й праві Основи",
            "сіра цифра — наступний ранг відкриється на цьому рівні",
            "сірий місяць/сонце — бракує очок цього боку",
            "згаслий смолоскип — на поверсі горить інший бік",
        };
        List<Integer> shown = new ArrayList<>();
        for (int i = 0; i < texts.length; i++) {
            if (texts[i] != null) {
                shown.add(i);
            }
        }
        boolean twoCols = x1 - x0 >= 400;
        int colWidth = twoCols ? (x1 - x0 - 2 * pad) / 2 : x1 - x0 - 2 * pad;
        int perCol = twoCols ? (shown.size() + 1) / 2 : shown.size();
        float t = (Util.getMillis() % 3_600_000L) / 1000f;
        for (int k = 0; k < shown.size(); k++) {
            int i = shown.get(k);
            int col = k / perCol;
            int sx = x0 + pad + col * colWidth;
            int sy = yy + (k % perCol) * 13;
            drawLegendSymbol(g, i, sx + 1, sy, t);
            g.drawString(font, font.plainSubstrByWidth(texts[i], colWidth - 30), sx + 26, sy + 1, INK, false);
        }
        yy += perCol * 13 + 6;
        g.fill(x0 + pad, yy - 3, x1 - pad, yy - 2, 0x305A3A1A);

        g.drawString(font, "Керування", x0 + pad, yy, INK_AMBER, false);
        yy += 12;
        int keysPerCol = twoCols ? (LEGEND_KEYS.length + 1) / 2 : LEGEND_KEYS.length;
        for (int i = 0; i < LEGEND_KEYS.length; i++) {
            int col = i / keysPerCol;
            int kx = x0 + pad + col * colWidth;
            int ky = yy + (i % keysPerCol) * 13;
            String[] k = LEGEND_KEYS[i];
            int kw = font.width(k[0]) + 6;
            g.fill(kx, ky, kx + kw, ky + 11, 0xFF6B4A28);
            g.fill(kx + 1, ky + 1, kx + kw - 1, ky + 10, 0xFFF4E8C8);
            g.fill(kx + 1, ky + 9, kx + kw - 1, ky + 10, 0xFFC9B07A);
            g.drawString(font, k[0], kx + 3, ky + 1, INK, false);
            g.drawString(font, font.plainSubstrByWidth(k[1], colWidth - kw - 12), kx + kw + 4, ky + 2, INK_SOFT, false);
        }
        yy += keysPerCol * 13 + 8;

        String calmText = (ProfessionUiPrefs.calm ? "☑" : "☐") + " Менше анімацій";
        String okText = "Зрозуміло";
        int cw = font.width(calmText) + 14;
        int ow = font.width(okText) + 18;
        int bx = (x0 + x1) / 2 - (cw + ow + 10) / 2;
        Rect calmRect = new Rect(bx, yy, bx + cw, yy + 14);
        Rect okRect = new Rect(bx + cw + 10, yy, bx + cw + 10 + ow, yy + 14);
        woodButton(g, calmRect.x0, calmRect.y0, calmRect.x1, calmRect.y1, ProfessionUiPrefs.calm ? GOLD_DARK : 0xFF5A4630,
            interactive && calmRect.contains(mouseX, mouseY));
        woodButton(g, okRect.x0, okRect.y0, okRect.x1, okRect.y1, 0xFF3E6B2A, interactive && okRect.contains(mouseX, mouseY));
        g.drawString(font, calmText, calmRect.x0 + 7, yy + 3, 0xFFFFF4DA, true);
        g.drawString(font, okText, okRect.x0 + 9, yy + 3, 0xFFEFFFE0, true);
        if (interactive && yy >= clipTop && yy + 14 <= clipBottom) {
            calmToggle = calmRect;
            legendOk = okRect;
        }
        yy += 18;
        return yy - y;
    }

    /** Mini copies of the chart's markers, drawn exactly like on the chart. */
    private void drawLegendSymbol(GuiGraphics g, int index, int x, int y, float t) {
        switch (index) {
            case 0 -> {
                g.fill(x, y, x + 9, y + 9, OUTLINE);
                g.fill(x + 1, y + 1, x + 8, y + 8, mix(0xFF2F8A2F, 0xFF7BE07B, (Mth.sin(t * 5f) + 1f) / 2f));
                g.fill(x + 4, y + 2, x + 5, y + 7, 0xFFFFFFFF);
                g.fill(x + 2, y + 4, x + 7, y + 5, 0xFFFFFFFF);
            }
            case 1 -> {
                g.fill(x, y, x + 9, y + 9, OUTLINE);
                g.fill(x + 1, y + 1, x + 8, y + 8, BLUE);
                g.drawString(font, "1", x + 3, y + 1, 0xFFFFFFFF, false);
            }
            case 2 -> {
                int[] colors = {GOLD, BLUE, (Mth.sin(t * 6f) + 1f) / 2f > 0.4f ? GREEN : 0xFF2F6A2F, 0xFF2E2014};
                for (int i = 0; i < 4; i++) {
                    int px = x + i * 5;
                    g.fill(px, y + 3, px + 4, y + 7, OUTLINE);
                    g.fill(px + 1, y + 4, px + 3, y + 6, colors[i]);
                }
            }
            case 3, 4 -> {
                g.fill(x + 1, y, x + 8, y + 9, OUTLINE);
                drawPixels(g, LOCK, x + 2, y + 1, index == 3 ? 0xFF9A9288 : 0xFFB0574A);
            }
            case 5 -> {
                g.fill(x, y + 3, x + 20, y + 6, withAlpha(GOLD, 0x50));
                g.fill(x, y + 4, x + 20, y + 5, GOLD);
            }
            case 6 -> {
                LocalPlayer player = Minecraft.getInstance().player;
                g.fill(x, y - 1, x + 10, y + 9, GOLD);
                if (player != null) {
                    PlayerFaceRenderer.draw(g, player.getSkin(), x + 1, y, 8);
                }
            }
            case 8 -> drawCostCoin(g, x, y, TalentRules.OFF_CLASS_COST, true);
            case 9 -> {
                int w = font.width("або") + 6;
                g.fill(x - 1, y - 1, x + w + 1, y + 10, OUTLINE);
                g.fill(x, y, x + w, y + 9, mix(0xFF5B3E22, 0xFF8A5A22, (Mth.sin(t * 4f) + 1f) / 2f));
                g.fill(x, y, x + w, y + 1, GOLD_DARK);
                g.drawString(font, "або", x + 3, y + 1, 0xFFFFF0C8, false);
            }
            case 10 -> drawChains(g, x + 8, y + 4, 8, t);
            case 11 -> drawPoolIcon(g, PerkSide.LEFT, x + 2, y + 1);
            case 12 -> drawPoolIcon(g, PerkSide.RIGHT, x + 2, y + 1);
            case 13 -> {
                g.fill(x, y, x + 13, y + 9, OUTLINE);
                g.fill(x + 1, y + 1, x + 12, y + 8, 0xFF4A4038);
                g.drawString(font, "25", x + 2, y + 1, 0xFFD8C8A8, false);
            }
            case 14 -> {
                g.fill(x, y, x + 9, y + 9, OUTLINE);
                g.fill(x + 1, y + 1, x + 8, y + 8, 0xFF3A322C);
                drawPixels(g, MOON, x + 1, y + 1, 0xFF7A6E62);
            }
            case 15 -> {
                g.fill(x + 5, y - 1, x + 10, y + 10, OUTLINE);
                g.fill(x + 6, y + 3, x + 9, y + 9, 0xFF5B3E22);
                g.fill(x + 6, y, x + 9, y + 3, 0xFF2A2622);
                g.fill(x + 7, y - 1, x + 8, y, 0x80A0A0A0);
            }
            default -> {
                for (int i = 0; i < 2; i++) {
                    float a = (Mth.sin(t * 3f + i * 2f) + 1f) / 2f;
                    int sx = x + 3 + i * 8;
                    int sy = y + 2 + i * 3;
                    int c = withAlpha(0xC8901A, 120 + Math.round(a * 135));
                    g.fill(sx - 1, sy, sx + 2, sy + 1, c);
                    g.fill(sx, sy - 1, sx + 1, sy + 2, c);
                }
            }
        }
    }

    private void panelClick(double mouseX, double mouseY) {
        if (calmToggle.contains(mouseX, mouseY)) {
            playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1f, 0.5f);
            toggleCalm();
            return;
        }
        if (legendOk.contains(mouseX, mouseY)) {
            playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1f, 0.5f);
            closePanel();
            return;
        }
        for (PanelLink link : panelLinks) {
            if (link.rect.contains(mouseX, mouseY)) {
                for (Node n : nodes) {
                    if (n.perk == link.perk) {
                        closePanel();
                        select(n, true);
                        return;
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ toast & dialog

    private void toast(String text, int color) {
        toastText = text;
        toastColor = color;
        toastAt = Util.getMillis();
    }

    private void drawToast(GuiGraphics g, long now) {
        long age = now - toastAt;
        if (age > 1800 || toastText.isEmpty()) {
            return;
        }
        float in = clamp01(age / 150f);
        float out = clamp01((1800 - age) / 300f);
        float a = Math.min(in, out);
        int w = font.width(toastText) + 20;
        int cx = (gridLeft + gridRight) / 2;
        int y = viewTop + 8 + Math.round((1f - in) * -6f);
        g.pose().pushPose();
        g.pose().translate(0f, 0f, 600f);
        g.fill(cx - w / 2 - 1, y - 1, cx + w / 2 + 1, y + 14, withAlpha(OUTLINE, Math.round(a * 230)));
        g.fill(cx - w / 2, y, cx + w / 2, y + 13, withAlpha(PARCHMENT, Math.round(a * 240)));
        if (a > 0.05f) {
            g.drawString(font, toastText, cx - font.width(toastText) / 2, y + 3, withAlpha(toastColor, Math.round(a * 255)), false);
        }
        g.pose().popPose();
    }

    private void openDialog(String title, List<Component> lines, List<DialogButton> buttons) {
        dialog = new Dialog(title, lines, buttons, Util.getMillis());
        playUi(SoundEvents.BOOK_PAGE_TURN, 0.8f, 0.7f);
    }

    // ------------------------------------------------------------------ fork window

    /** Opens the "fork of paths" window for the fork this perk belongs to, focused on this perk. */
    private void openForkChoice(ProfessionPerk perk) {
        ProfessionPerk rival = rivalOf(perk);
        Node a = nodeOf(perk);
        Node b = rival == null ? null : nodeOf(rival);
        if (a == null || b == null) {
            return;
        }
        boolean perkLeft = nodeCenterX(a) < nodeCenterX(b);
        forkChoice = new ForkChoice(perkLeft ? perk : rival, perkLeft ? rival : perk, perkLeft ? 0 : 1, Util.getMillis());
        select(a, true);
        playUi(SoundEvents.BOOK_PAGE_TURN, 0.7f, 0.8f);
    }

    private ForkSide forkSide(ProfessionPerk perk, ProfessionProgress pr) {
        ProfessionPerk rival = rivalOf(perk);
        if (pr.committedRank(perk) > 0) {
            return ForkSide.MINE;
        }
        if (pr.pendingRank(perk) > 0) {
            return ForkSide.PLANNED;
        }
        if (rival != null && pr.committedRank(rival) > 0) {
            return ForkSide.CLOSED;
        }
        if (rival != null && pr.pendingRank(rival) > 0) {
            int refund = pr.pendingRank(rival) * pr.costOf(rival);
            boolean ok = pr.level() >= perk.unlockLevel() && pr.freeFor(perk) + refund >= pr.costOf(perk);
            return ok ? ForkSide.SWAP : ForkSide.BLOCKED;
        }
        Node n = nodeOf(perk);
        return n != null && stateOf(n) == State.AVAILABLE ? ForkSide.CHOOSE : ForkSide.BLOCKED;
    }

    /** Why a fork side cannot be chosen right now. */
    private String forkBlockedReason(ProfessionPerk perk, ProfessionProgress pr) {
        ProfessionPerk rival = rivalOf(perk);
        if (rival != null && pr.pendingRank(rival) > 0) {
            return "Не вистачить очок, щоб замінити";
        }
        Node n = nodeOf(perk);
        if (n == null) {
            return "";
        }
        State st = stateOf(n);
        if (st == State.NO_POINTS) {
            return "Потрібно " + pr.payingSide(perk).points(pr.costOf(perk)) + ", вільних " + pr.freeFor(perk);
        }
        return statusOf(n, st, pr).text().replace(" · ПКМ — скасувати", "");
    }

    /** Learns one side of a fork; a side only planned so far is swapped out first. */
    private void chooseFork(ProfessionPerk perk) {
        ProfessionProgress pr = currentProgress();
        ProfessionPerk rival = rivalOf(perk);
        Node n = nodeOf(perk);
        if (rival == null || n == null) {
            return;
        }
        boolean swapped = false;
        if (pr.committedRank(rival) == 0) {
            while (pr.pendingRank(rival) > 0 && pr.unlearn(rival)) {
                swapped = true;
            }
        }
        if (stateOf(n) != State.AVAILABLE) {
            n.shakeAt = Util.getMillis();
            playUi(SoundEvents.CHAIN_HIT, 0.8f, 0.6f);
            toast(forkBlockedReason(perk, pr), INK_RED);
            return;
        }
        pr.learn(perk);
        forkChoice = null;
        long now = Util.getMillis();
        select(n, true);
        selectedAt = now;
        spawnBurst(n, BLUE);
        playUi(SoundEvents.PLAYER_LEVELUP, 1.5f, 0.35f);
        playUi(SoundEvents.CHAIN_PLACE, 0.7f, 0.9f);
        Node other = nodeOf(rival);
        if (other != null) {
            other.shakeAt = now;
            spawnBurst(other, 0xFF5E5850);
        }
        toast((swapped ? "Передумав: тепер «" : "Шлях обрано: «") + perkName(perk) + "» · «" + perkName(rival)
            + "» закуто", INK_AMBER);
    }

    private void forkAction(int side) {
        ForkChoice fc = forkChoice;
        if (fc == null) {
            return;
        }
        ProfessionPerk perk = fc.sides[side];
        switch (forkSide(perk, currentProgress())) {
            case CHOOSE, SWAP -> chooseFork(perk);
            case PLANNED -> {
                forkChoice = null;
                playUi(SoundEvents.BOOK_PAGE_TURN, 1.2f, 0.7f);
            }
            default -> {
                playUi(SoundEvents.CHAIN_HIT, 0.8f, 0.6f);
                String reason = forkSide(perk, currentProgress()) == ForkSide.BLOCKED
                    ? forkBlockedReason(perk, currentProgress()) : "";
                if (!reason.isEmpty()) {
                    toast(reason, INK_RED);
                }
            }
        }
    }

    private void forkChoiceKey(int keyCode) {
        ForkChoice fc = forkChoice;
        switch (keyCode) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> focusForkSide(0);
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> focusForkSide(1);
            case GLFW.GLFW_KEY_TAB -> focusForkSide(1 - fc.focus);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> forkAction(fc.focus);
            case GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_BACKSPACE -> {
                forkChoice = null;
                playUi(SoundEvents.BOOK_PAGE_TURN, 1.2f, 0.7f);
            }
            default -> {
            }
        }
    }

    private void focusForkSide(int side) {
        ForkChoice fc = forkChoice;
        if (fc != null && fc.focus != side) {
            fc.focus = side;
            playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1.9f, 0.15f);
            Node n = nodeOf(fc.sides[side]);
            if (n != null) {
                select(n, false);
            }
        }
    }

    private void forkChoiceClick(double mouseX, double mouseY, int button) {
        ForkChoice fc = forkChoice;
        if (fc.back.contains(mouseX, mouseY) || button == 1) {
            forkChoice = null;
            playUi(SoundEvents.BOOK_PAGE_TURN, 1.2f, 0.7f);
            return;
        }
        for (int side = 0; side < 2; side++) {
            if (fc.buttons[side].contains(mouseX, mouseY)) {
                playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1f, 0.5f);
                forkAction(side);
                return;
            }
            if (fc.cards[side].contains(mouseX, mouseY)) {
                focusForkSide(side);
                return;
            }
        }
    }

    /**
     * The fork window: two parchment cards (one per path) with the perk, its ranks and the full description,
     * a hanging "або" plaque between them and one button per side. The chosen side gets gold, the closed one
     * chains; a side that is only planned can still be swapped for the other one.
     */
    private void drawForkChoice(GuiGraphics g, long now, int mouseX, int mouseY, float t) {
        ForkChoice fc = forkChoice;
        ProfessionProgress pr = currentProgress();
        ProfessionTree tr = currentTree();
        boolean hover = dialog == null;
        float p = easeOutCubic(clamp01((now - fc.openedAt) / 200f));
        g.pose().pushPose();
        g.pose().translate(0f, 0f, 650f);
        g.fill(0, 0, width, height, argb(Math.round(160 * p), 0, 0, 0));

        int w = Math.min(460, width - 24);
        int gap = 34;
        int cardW = (w - 28 - gap) / 2;
        int descLines = Mth.clamp((height - 210) / 10, 2, 8);
        int cardH = 70 + descLines * 10 + 34;
        int h = 34 + cardH + 30;
        int x0 = (width - w) / 2;
        int y0 = Math.max(4, (height - h) / 2) + Math.round((1f - p) * 14f);
        int x1 = x0 + w;
        int y1 = y0 + h;
        g.fill(x0 - 2, y0 - 2, x1 + 2, y1 + 2, 0xA0000000);
        parchment(g, x0, y0, x1, y1, 5);
        roll(g, x0 - 6, y0 - 3, y1 + 3);
        roll(g, x1 - 3, y0 - 3, y1 + 3);

        Component title = Component.literal("Розвилка шляхів · рівень " + fc.sides[0].unlockLevel()).withStyle(ChatFormatting.BOLD);
        g.drawString(font, title, (x0 + x1 - font.width(title)) / 2, y0 + 7, INK, false);
        boolean decided = pr.rank(fc.sides[0]) > 0 || pr.rank(fc.sides[1]) > 0;
        boolean final_ = pr.committedRank(fc.sides[0]) > 0 || pr.committedRank(fc.sides[1]) > 0;
        String sub = final_ ? "Шлях обрано — інша стежка заросла назавжди"
            : decided ? "Вибір заплановано — до підтвердження ще можна передумати"
            : "Обери один шлях — другий закриється назавжди";
        sub = font.plainSubstrByWidth(sub, w - 28);
        g.drawString(font, sub, (x0 + x1 - font.width(sub)) / 2, y0 + 18, final_ ? GOLD_DARK : INK_SOFT, false);
        g.fill(x0 + 14, y0 + 29, x1 - 14, y0 + 30, 0x405A3A1A);

        float pulse = (Mth.sin(t * 5f) + 1f) / 2f;
        int cy0 = y0 + 35;
        int cy1 = cy0 + cardH;
        for (int side = 0; side < 2; side++) {
            ProfessionPerk perk = fc.sides[side];
            ForkSide fs = forkSide(perk, pr);
            int cx0 = x0 + 14 + side * (cardW + gap);
            int cx1 = cx0 + cardW;
            fc.cards[side] = new Rect(cx0, cy0, cx1, cy1);
            boolean focus = fc.focus == side;
            boolean closed = fs == ForkSide.CLOSED;
            int classColor = 0xFF000000 | tr.classFor(perk.branch()).color();

            g.fill(cx0 - 1, cy0 - 1, cx1 + 1, cy1 + 1, 0x505A3A1A);
            g.fill(cx0, cy0, cx1, cy1, closed ? 0x30000000 : fs == ForkSide.MINE ? 0x30E8B84A : focus ? 0x28FFF4C0 : 0x12000000);
            g.fill(cx0, cy0, cx1, cy0 + 2, scaleColor(classColor, closed ? 0.4f : 0.8f));

            int mid = (cx0 + cx1) / 2;
            int by = cy0 + 7;
            g.fill(mid - 18, by, mid + 18, by + 36, 0xFF6B4A28);
            g.fill(mid - 16, by + 2, mid + 16, by + 34, closed ? 0xFFA89878 : 0xFFD8C08C);
            g.fill(mid - 16, by + 2, mid + 16, by + 3, 0xFFB89C68);
            if (fs == ForkSide.MINE || fs == ForkSide.PLANNED) {
                glow(g, mid, by + 18, fs == ForkSide.MINE ? 0xFFD070 : 0x6FB6FF, 0x18);
            }
            renderIcon(g, perk.icon(), PerkIcons.texture(PerkIcons.path(tr.profession().id(), perk.id())), mid, by + 18f, 2f,
                focus && !closed && !calm() ? Mth.sin(t * 2f) * 3f : 0f, closed ? new float[] {0.34f, 0.31f, 0.38f} : null);
            if (closed) {
                drawChains(g, mid, by + 18, 16, t);
            }

            MutableComponent name = Component.literal(perkName(perk)).withStyle(ChatFormatting.BOLD);
            FormattedText nameFit = font.substrByWidth(name, cardW - 6);
            int nw = font.width(nameFit);
            g.drawString(font, Language.getInstance().getVisualOrder(nameFit), mid - nw / 2, cy0 + 47, closed ? INK_FADED : INK, false);
            StringBuilder ranks = new StringBuilder();
            int[] levels = perk.rankLevels();
            for (int i = 0; i < levels.length; i++) {
                ranks.append(i == 0 ? "" : " · ").append(roman(i + 1)).append(" — ").append(levels[i]);
            }
            String rankLine = font.plainSubstrByWidth("Ранги: " + ranks + " рів.", cardW - 6);
            g.drawString(font, rankLine, mid - font.width(rankLine) / 2, cy0 + 58, INK_FADED, false);

            List<FormattedText> desc = wrap(font, rankedDescription(
                Component.translatableWithFallback(perk.descKey(), perk.description()).getString(), pr.rank(perk)), cardW - 8);
            for (int i = 0; i < Math.min(descLines, desc.size()); i++) {
                FormattedText line = desc.get(i);
                if (i == descLines - 1 && desc.size() > descLines) {
                    line = FormattedText.of(font.plainSubstrByWidth(line.getString(), cardW - 8 - font.width("…")) + "…");
                }
                g.drawString(font, Language.getInstance().getVisualOrder(line), cx0 + 4, cy0 + 70 + i * 10,
                    closed ? INK_FADED : INK, false);
            }

            // status line + button
            String status;
            int statusColor;
            String label = null;
            int body = 0;
            switch (fs) {
                case MINE -> {
                    status = "Твій шлях · ранг " + roman(Math.max(1, pr.rank(perk)));
                    statusColor = GOLD_DARK;
                }
                case PLANNED -> {
                    status = "Заплановано — ще можна передумати";
                    statusColor = INK_BLUE;
                    label = "Залишити";
                    body = 0xFF2C5E9A;
                }
                case CLOSED -> {
                    status = "Закрито: обрано інший шлях";
                    statusColor = INK_RED;
                }
                case SWAP -> {
                    status = "Замінить запланований «" + perkName(fc.sides[1 - side]) + "»";
                    statusColor = INK_AMBER;
                    label = "Обрати замість";
                    body = 0xFF8A5A22;
                }
                case CHOOSE -> {
                    boolean off = isOffClass(perk, pr);
                    status = (off ? "Чужий клас · ранг за " : "Ранг I за ") + pr.payingSide(perk).points(pr.costOf(perk));
                    statusColor = off ? INK_AMBER : INK_GREEN;
                    label = "Обрати цей шлях";
                    body = 0xFF3E6B2A;
                }
                default -> {
                    status = forkBlockedReason(perk, pr);
                    statusColor = INK_RED;
                }
            }
            status = font.plainSubstrByWidth(status, cardW - 6);
            int sy = cy1 - (label != null ? 30 : 16);
            g.drawString(font, status, mid - font.width(status) / 2, sy, statusColor, false);
            if (label != null) {
                int bwi = Math.min(cardW - 8, font.width(label) + 22);
                Rect r = new Rect(mid - bwi / 2, cy1 - 19, mid + bwi / 2, cy1 - 4);
                fc.buttons[side] = r;
                boolean hot = hover && (r.contains(mouseX, mouseY) || (focus && !calm() && pulse > 0.75f));
                woodButton(g, r.x0, r.y0, r.x1, r.y1, body, hot);
                g.drawString(font, label, mid - font.width(label) / 2, r.y0 + 4, 0xFFFFF4DA, true);
            } else {
                fc.buttons[side] = Rect.EMPTY;
            }
            if (focus) {
                int c = mix(GOLD, 0xFFFFF1C4, pulse);
                int off = calm() ? 0 : Math.round(pulse * 2f);
                brackets(g, cx0 - 3 - off, cy0 - 3 - off, cx1 + 3 + off, cy1 + 3 + off, 8, c);
            }
        }

        // the crossroads between the cards
        int mx = x0 + 14 + cardW + gap / 2;
        g.fill(mx, cy0 + 4, mx + 1, cy1 - 4, 0x505A3A1A);
        String or = "або";
        int ow = font.width(or) + 8;
        int oy = (cy0 + cy1) / 2 - 6;
        int chosenSide = pr.rank(fc.sides[0]) > 0 ? 0 : pr.rank(fc.sides[1]) > 0 ? 1 : -1;
        g.fill(mx - ow / 2 - 1, oy - 1, mx + ow / 2 + 1, oy + 12, OUTLINE);
        g.fill(mx - ow / 2, oy, mx + ow / 2, oy + 11, chosenSide >= 0 ? 0xFF8A6A2A : mix(0xFF5B3E22, 0xFF8A5A22, calm() ? 0f : pulse));
        g.fill(mx - ow / 2, oy, mx + ow / 2, oy + 1, chosenSide >= 0 ? GOLD : GOLD_DARK);
        g.drawString(font, or, mx - font.width(or) / 2, oy + 2, 0xFFFFF0C8, false);
        if (chosenSide >= 0) {
            int dir = chosenSide == 0 ? -1 : 1;
            int tip = mx + dir * (ow / 2 + 3);
            for (int i = 0; i < 4; i++) {
                g.fill(tip + dir * i, oy + 5 - i, tip + dir * i + 1, oy + 6 + i, GOLD);
            }
        }

        // footer
        String back = "Назад";
        int bw = font.width(back) + 18;
        fc.back = new Rect(x1 - 14 - bw, y1 - 22, x1 - 14, y1 - 7);
        woodButton(g, fc.back.x0, fc.back.y0, fc.back.x1, fc.back.y1, 0xFF5A4630, hover && fc.back.contains(mouseX, mouseY));
        g.drawString(font, back, fc.back.x0 + 9, fc.back.y0 + 4, 0xFFFFF4DA, true);
        String hint = font.plainSubstrByWidth("←/→ — шлях · Enter — обрати · Esc — назад · вільних: " + freeBoth(),
            fc.back.x0 - x0 - 24);
        g.drawString(font, hint, x0 + 14, y1 - 18, INK_FADED, false);
        g.pose().popPose();
    }

    private void drawDialog(GuiGraphics g, long now, int mouseX, int mouseY) {
        Dialog d = dialog;
        if (d == null) {
            return;
        }
        float p = easeOutCubic(clamp01((now - d.openedAt) / 180f));
        g.pose().pushPose();
        g.pose().translate(0f, 0f, 700f);
        g.fill(0, 0, width, height, argb(Math.round(150 * p), 0, 0, 0));

        int w = Math.min(360, width - 30);
        int h = 32 + d.lines.size() * 11 + 28 + (d.check != null ? 16 : 0);
        int x0 = (width - w) / 2;
        int y0 = (height - h) / 2 + Math.round((1f - p) * 14f);
        int x1 = x0 + w;
        int y1 = y0 + h;
        g.fill(x0 - 2, y0 - 2, x1 + 2, y1 + 2, 0xA0000000);
        parchment(g, x0, y0, x1, y1, 3);
        roll(g, x0 - 6, y0 - 3, y1 + 3);
        roll(g, x1 - 3, y0 - 3, y1 + 3);
        Component title = Component.literal(d.title).withStyle(ChatFormatting.BOLD);
        g.drawString(font, title, (x0 + x1 - font.width(title)) / 2, y0 + 8, INK, false);
        g.fill(x0 + 14, y0 + 19, x1 - 14, y0 + 20, 0x405A3A1A);
        for (int i = 0; i < d.lines.size(); i++) {
            FormattedText line = font.substrByWidth(d.lines.get(i), w - 28);
            g.drawString(font, Language.getInstance().getVisualOrder(line), x0 + 14, y0 + 25 + i * 11, INK, false);
        }
        if (d.check != null) {
            int cy = y1 - 40;
            int cx = x0 + 14;
            d.checkRect = new Rect(cx, cy, cx + 12 + 6 + font.width(d.check), cy + 12);
            boolean hov = d.checkRect.contains(mouseX, mouseY);
            g.fill(cx, cy, cx + 12, cy + 12, hov ? 0xFF8A6A40 : 0xFF5A4630);
            g.fill(cx + 1, cy + 1, cx + 11, cy + 11, 0xFFF3E6C4);
            if (d.checked) {
                g.drawString(font, "\u2714", cx + 2, cy + 2, INK_RED, false);
            }
            g.drawString(font, d.check, cx + 18, cy + 2, INK, false);
        }
        int bw = 0;
        for (DialogButton b : d.buttons) {
            bw += font.width(b.label) + 18 + 8;
        }
        int bx = (x0 + x1 - bw + 8) / 2;
        int by = y1 - 22;
        d.rects.clear();
        for (int i = 0; i < d.buttons.size(); i++) {
            DialogButton b = d.buttons.get(i);
            int bwi = font.width(b.label) + 18;
            Rect r = new Rect(bx, by, bx + bwi, by + 15);
            d.rects.add(r);
            boolean locked = i == d.gated && !d.checked;
            woodButton(g, r.x0, r.y0, r.x1, r.y1, locked ? 0xFF7A7068 : b.color, !locked && r.contains(mouseX, mouseY));
            g.drawString(font, b.label, bx + 9, by + 4, locked ? 0xFFB8B0A8 : 0xFFFFF4DA, true);
            if (i == d.enterIndex) {
                g.drawString(font, "Enter", r.x0 + (bwi - font.width("Enter")) / 2, by + 17, INK_FADED, false);
            } else if (i == d.buttons.size() - 1) {
                g.drawString(font, "Esc", r.x0 + (bwi - font.width("Esc")) / 2, by + 17, INK_FADED, false);
            }
            bx += bwi + 8;
        }
        g.pose().popPose();
    }

    // ================================================================== texts

    private MutableComponent nodeName(Node n) {
        Profession p = currentTree().profession();
        return switch (n.kind) {
            case PROFESSION -> professionName(p);
            case CLASS_A -> className(p, currentTree().classA());
            case CLASS_B -> className(p, currentTree().classB());
            case PERK -> Component.translatableWithFallback(n.perk.nameKey(), n.perk.name());
        };
    }

    private String nodeDescriptionText(Node n) {
        ProfessionTree tr = currentTree();
        Profession p = tr.profession();
        return switch (n.kind) {
            case PROFESSION -> Component.translatableWithFallback(tr.descKey(), tr.description()).getString();
            case CLASS_A -> Component.translatableWithFallback(tr.classA().descKey(p), tr.classA().description()).getString();
            case CLASS_B -> Component.translatableWithFallback(tr.classB().descKey(p), tr.classB().description()).getString();
            case PERK -> Component.translatableWithFallback(n.perk.descKey(), n.perk.description()).getString();
        };
    }

    private FormattedText nodeDescription(Node n, ProfessionProgress pr) {
        String text = nodeDescriptionText(n);
        if (n.kind != Kind.PERK) {
            return Component.literal(text);
        }
        MutableComponent out = rankedDescription(text, pr.rank(n.perk));
        ProfessionPerk rival = rivalOf(n.perk);
        if (rival != null) {
            String note;
            int color;
            if (pr.rank(rival) > 0) {
                note = " Розвилка: ти пішов шляхом «" + perkName(rival) + "», ця стежка заросла.";
                color = INK_RED;
            } else if (pr.rank(n.perk) > 0) {
                note = " Розвилка: це твій шлях, «" + perkName(rival) + "» закуто в ланцюги.";
                color = INK_AMBER;
            } else {
                note = " Розвилка: обравши цей шлях, назавжди закриєш «" + perkName(rival) + "».";
                color = INK_AMBER;
            }
            out.append(Component.literal(note).withStyle(s -> s.withColor(color & 0xFFFFFF).withItalic(true)));
        }
        if (!currentTree().sideRivals(n.perk).isEmpty()) {
            String note;
            int color;
            if (pr.sideClosed(currentTree(), n.perk)) {
                note = " Поверх: світло горить на іншому боці (" + sideRivalNames(n.perk, true) + "), тут темно.";
                color = INK_RED;
            } else if (lightsSide(n.perk, pr)) {
                note = " Поверх: лівий або правий бік. Вивчиш це — бік загориться, а " + sideRivalNames(n.perk, false)
                    + " згасне назавжди.";
                color = INK_AMBER;
            } else {
                note = " Поверх: цей бік горить, " + sideRivalNames(n.perk, false) + " у темряві.";
                color = INK_AMBER;
            }
            out.append(Component.literal(note).withStyle(s -> s.withColor(color & 0xFFFFFF).withItalic(true)));
        }
        return out;
    }

    private String nodeSubtitle(Node n, ProfessionProgress pr) {
        ProfessionTree tr = currentTree();
        return switch (n.kind) {
            case PROFESSION -> "Професія · рівень " + pr.level() + " з " + Profession.MAX_LEVEL
                + " · очки спільні для всіх професій: по " + TalentRules.POOL_CAP + " лівих і правих";
            case CLASS_A, CLASS_B -> "Клас професії «" + professionName(tr.profession()).getString() + "»";
            case PERK -> {
                StringBuilder sb = new StringBuilder();
                if (n.perk.branch() == PerkBranch.CORE) {
                    sb.append("Основа професії");
                } else if (isOffClass(n.perk, pr)) {
                    sb.append("Чужий клас: ").append(className(tr.profession(), tr.classFor(n.perk.branch())).getString())
                        .append(" · ").append(TalentRules.OFF_CLASS_COST).append(" очки за ранг");
                } else {
                    sb.append("Клас: ").append(className(tr.profession(), tr.classFor(n.perk.branch())).getString());
                }
                if (n.perk.isFork()) {
                    sb.append(" · розвилка");
                }
                if (!n.perk.classChoice()) {
                    sb.append(" · ").append(payLabel(n.perk, pr));
                }
                int rank = pr.rank(n.perk);
                int cap = pr.maxRank(n.perk);
                sb.append(" · ранг ").append(rank).append(" з ").append(cap);
                if (cap < n.perk.maxRank()) {
                    sb.append(" (з ").append(n.perk.maxRank()).append(" для свого класу)");
                }
                if (rank < cap) {
                    int next = n.perk.levelForRank(rank);
                    sb.append(" · наступний на рівні ").append(next);
                    if (next > pr.level()) {
                        sb.append(" (ще ").append(next - pr.level()).append(")");
                    }
                }
                yield sb.toString();
            }
        };
    }

    private Status statusOf(Node n, State st, ProfessionProgress pr) {
        ProfessionTree tr = currentTree();
        if (n.kind == Kind.PROFESSION) {
            if (!pr.isChosen()) {
                return ProfessionProgress.freeSlots() > 0
                    ? new Status("» ЛКМ — обрати професію (вільних місць: " + ProfessionProgress.freeSlots() + " з "
                        + TalentRules.MAX_PROFESSIONS + ")", INK_GREEN, true)
                    : notChosenStatus();
            }
            PerkBranch chosen = pr.chosenClass();
            if (chosen != null) {
                return new Status("Твій клас: " + className(tr.profession(), tr.classFor(chosen)).getString()
                    + " · " + TalentRules.classSide(chosen).plural + " очки", GOLD_DARK, false);
            }
            return new Status("Обидва класи відкриті: на кожному поверсі запалюй лівий або правий бік", INK_SOFT, false);
        }
        if (n.kind == Kind.CLASS_A || n.kind == Kind.CLASS_B) {
            PerkBranch branch = n.kind == Kind.CLASS_A ? PerkBranch.CLASS_A : PerkBranch.CLASS_B;
            PerkBranch chosen = pr.chosenClass();
            if (chosen == branch) {
                return pr.committedClass() == null
                    ? new Status("Заплановано — підтвердь зміни", INK_BLUE, false)
                    : new Status("Твій шлях", GOLD_DARK, false);
            }
            if (chosen != null) {
                return new Status("Чужий клас: таланти до " + TalentRules.OFF_CLASS_MAX_LEVEL + " рів. по "
                    + TalentRules.OFF_CLASS_COST + " очки за ранг, без останнього рангу", INK_AMBER, false);
            }
            return classAdvice(branch);
        }
        ProfessionPerk perk = n.perk;
        String cls = perk.branch() == PerkBranch.CORE ? ""
            : className(tr.profession(), tr.classFor(perk.branch())).getString();
        int rank = pr.rank(perk);
        String undo = pr.pendingRank(perk) > 0 ? " · ПКМ — скасувати" : "";
        ProfessionPerk rival = rivalOf(perk);
        if (st == State.LOCKED_FORK && rival != null) {
            return pr.pendingRank(rival) > 0
                ? new Status("Заплановано «" + perkName(rival) + "» · ЛКМ — передумати", INK_AMBER, false)
                : new Status("Шлях закрито: ти обрав «" + perkName(rival) + "»", INK_RED, false);
        }
        if (st == State.LOCKED_SIDE) {
            return pr.sideSwappable(tr, perk)
                ? new Status("Запланований інший бік (" + sideRivalNames(perk, true) + ") · ЛКМ — запалити цей", INK_AMBER, false)
                : new Status("Цей бік згас: на " + perk.unlockLevel() + "-му поверсі ти обрав " + sideRivalNames(perk, true),
                    INK_RED, false);
        }
        if (st == State.AVAILABLE && rival == null && rank == 0 && lightsSide(perk, pr)) {
            return new Status("» ЛКМ — запалити " + sideWord(TalentRules.side(perk)) + " бік поверху · "
                + sideRivalNames(perk, false) + " згасне", INK_GREEN, true);
        }
        if (st == State.AVAILABLE && rival != null && rank == 0) {
            return new Status("» Розвилка: ЛКМ — порівняти з «" + perkName(rival) + "» і обрати шлях", INK_GREEN, true);
        }
        if (isOffClass(perk, pr)) {
            int cost = TalentRules.OFF_CLASS_COST;
            switch (st) {
                case AVAILABLE:
                    return new Status("» ЛКМ — вивчити як чужий клас за " + pr.payingSide(perk).points(cost) + undo, INK_GREEN, true);
                case NO_POINTS:
                    return new Status("Чужий клас: потрібно " + pr.payingSide(perk).points(cost) + ", вільних "
                        + pr.freeFor(perk) + undo, INK_SOFT, false);
                case MAXED:
                    return undo.isEmpty()
                        ? new Status("Межа для чужого класу — ранг " + roman(pr.maxRank(perk)), GOLD_DARK, false)
                        : new Status("Заплановано за " + cost + " очки" + undo, INK_BLUE, false);
                default:
                    break;
            }
        }
        return switch (st) {
            case AVAILABLE -> new Status("» ЛКМ — ранг " + roman(rank + 1) + " за " + pr.payingSide(perk).points(pr.costOf(perk))
                + " (Shift — усі)" + undo, INK_GREEN, true);
            case CHOOSE_CLASS -> {
                Status advice = classAdvice(perk.branch());
                yield advice.color() == INK_RED
                    ? new Status("» ЛКМ — обрати «" + cls + "» · " + advice.text(), INK_AMBER, true)
                    : new Status("» ЛКМ — обрати «" + cls + "» (" + TalentRules.classSide(perk.branch()).plural
                        + " очки) · V — порівняти", INK_GREEN, true);
            }
            case NO_POINTS -> new Status("Немає вільних " + pr.payingSide(perk).genitive + " очок — вони спільні для всіх професій"
                + undo, INK_SOFT, false);
            case WAITING -> new Status("Наступний ранг — на рівні " + perk.levelForRank(rank) + undo,
                undo.isEmpty() ? INK_SOFT : INK_BLUE, false);
            case MAXED -> undo.isEmpty()
                ? new Status("Опановано повністю", GOLD_DARK, false)
                : new Status("Заплановано" + undo, INK_BLUE, false);
            case LOCKED_LEVEL -> new Status("Потрібен рівень " + perk.unlockLevel()
                + " (ще " + (perk.unlockLevel() - pr.level()) + ")", INK_RED, false);
            case LOCKED_CLASS -> new Status(perk.classChoice()
                ? "Клас лише один — твій «" + className(tr.profession(), tr.classFor(pr.chosenClass())).getString()
                    + "»; таланти «" + cls + "» вчаться як чужі"
                : "Вершина класу «" + cls + "» — лише для нього (чужий клас до " + TalentRules.OFF_CLASS_MAX_LEVEL + " рівня)",
                INK_RED, false);
            case NEEDS_CLASS -> new Status("Спершу обери клас «" + cls + "» на 20-му поверсі", INK_RED, false);
            case LOCKED_FORK -> new Status("На цій розвилці обрано інший шлях", INK_RED, false);
            case LOCKED_SIDE -> new Status("Цей бік поверху згас", INK_RED, false);
            case NOT_CHOSEN -> notChosenStatus();
            case INFO -> new Status("", INK, false);
        };
    }

    private static MutableComponent professionName(Profession p) {
        return Component.translatableWithFallback(p.translationKey(), p.defaultName());
    }

    private static MutableComponent className(Profession p, ProfessionClass cls) {
        return Component.translatableWithFallback(cls.nameKey(p), cls.name());
    }

    private String iconItem(Node n) {
        ProfessionTree tr = currentTree();
        return switch (n.kind) {
            case PROFESSION -> tr.profession().icon();
            case CLASS_A -> tr.classA().icon();
            case CLASS_B -> tr.classB().icon();
            case PERK -> n.perk.icon();
        };
    }

    private ResourceLocation iconTexture(Node n) {
        ProfessionTree tr = currentTree();
        String prof = tr.profession().id();
        return switch (n.kind) {
            case PROFESSION -> PerkIcons.path(prof, "emblem");
            case CLASS_A -> PerkIcons.path(prof, tr.classA().id());
            case CLASS_B -> PerkIcons.path(prof, tr.classB().id());
            case PERK -> PerkIcons.path(prof, n.perk.id());
        };
    }

    // ================================================================== state logic

    private State stateOf(Node n) {
        if (n.kind != Kind.PERK) {
            return State.INFO;
        }
        ProfessionPerk p = n.perk;
        ProfessionProgress pr = currentProgress();
        if (!pr.isChosen()) {
            return State.NOT_CHOSEN;
        }
        int level = pr.level();
        // both classes are open: only forks, the lit side of a floor and the level close a perk
        if (forkClosed(p, pr)) {
            return State.LOCKED_FORK;
        }
        if (pr.sideClosed(currentTree(), p)) {
            return State.LOCKED_SIDE;
        }
        if (level < p.unlockLevel()) {
            return State.LOCKED_LEVEL;
        }
        int rank = pr.rank(p);
        if (rank >= pr.maxRank(p)) {
            return State.MAXED;
        }
        if (p.levelForRank(rank) > level) {
            return State.WAITING;
        }
        return pr.canAfford(p) ? State.AVAILABLE : State.NO_POINTS;
    }

    private static boolean isOffClass(ProfessionPerk perk, ProfessionProgress pr) {
        return TalentRules.isOffClass(perk, pr.chosenClass());
    }

    /** The other side of the fork this perk belongs to, or null. */
    @Nullable
    private ProfessionPerk rivalOf(ProfessionPerk perk) {
        return currentTree().forkRival(perk);
    }

    /** True when the other side of this perk's fork is learned (or planned): this path is closed. */
    private boolean forkClosed(ProfessionPerk perk, ProfessionProgress pr) {
        ProfessionPerk rival = rivalOf(perk);
        return rival != null && pr.rank(rival) > 0;
    }

    /** The side the hovered perk would light on this floor, or null when hovering does not decide the floor. */
    @Nullable
    private PerkSide previewSide(int row, ProfessionProgress pr) {
        Node h = hoverNode;
        if (h == null || h.row != row || stateOf(h) != State.AVAILABLE || !lightsSide(h.perk, pr)) {
            return null;
        }
        return TalentRules.side(h.perk);
    }

    /** Whether something on this floor can be learned right now. */
    private boolean rowHasAvailable(int row, ProfessionProgress pr) {
        for (Node n : nodes) {
            if (n.row == row && n.kind == Kind.PERK && stateOf(n) == State.AVAILABLE) {
                return true;
            }
        }
        return false;
    }

    /** The preview darkness fades in and breathes, so it reads as "would happen", not "has happened". */
    private int previewDark(float t) {
        float in = clamp01((Util.getMillis() - hoverSince) / 180f);
        float pulse = calm() ? 0.5f : (Mth.sin(t * 5f) + 1f) / 2f;
        return argb(Math.round(in * (0x48 + pulse * 0x20)), 0, 0, 0);
    }

    /** A cold light that still glows: a small breathing ember with a faint halo. */
    private void ember(GuiGraphics g, int x, int y, float t, int seed) {
        float p = calm() ? 0.6f : (Mth.sin(t * 2.6f + seed) + 1f) / 2f;
        int halo = argb(10 + Math.round(p * 22), 255, 140, 50);
        g.fill(x - 6, y - 5, x + 7, y + 6, halo);
        g.fill(x - 3, y - 2, x + 4, y + 3, halo);
        g.fill(x - 1, y - 1, x + 2, y + 1, argb(140 + Math.round(p * 115), 255, 120 + Math.round(p * 60), 40));
    }

    /** Soft warm light over the chosen side of a floor, breathing slowly. */
    private static void sideHalo(GuiGraphics g, int x0, int x1, int top, int bottom, float t, boolean calm) {
        float pulse = calm ? 0.5f : (Mth.sin(t * 1.7f) + 1f) / 2f;
        int a = 0x10 + Math.round(pulse * 0x0C);
        g.fillGradient(x0, top, x1, bottom, (a << 24) | 0xFFB050, ((a + 0x10) << 24) | 0xFFC060);
        g.fill(x0, bottom - 1, x1, bottom, 0x60FFC060);
    }

    /** Names of the perks on the other side of this perk's floor, joined for messages. */
    private String sideRivalNames(ProfessionPerk perk, boolean onlyLearned) {
        ProfessionProgress pr = currentProgress();
        List<String> names = new ArrayList<>();
        for (ProfessionPerk other : currentTree().sideRivals(perk)) {
            if (!onlyLearned || pr.rank(other) > 0) {
                names.add("«" + perkName(other) + "»");
            }
        }
        return String.join(", ", names);
    }

    /** Whether this floor lets the player light only one side (perks on both the left and the right). */
    private boolean rowHasSideChoice(int row) {
        for (Node n : nodes) {
            if (n.row == row && n.kind == Kind.PERK) {
                return currentTree().hasSideChoice(n.perk.unlockLevel());
            }
        }
        return false;
    }

    /** Whether a perk on this side of the floor is learned or planned (the side is lit). */
    private boolean sideLit(int row, PerkSide side, ProfessionProgress pr) {
        for (Node n : nodes) {
            if (n.row == row && n.kind == Kind.PERK && TalentRules.side(n.perk) == side && pr.rank(n.perk) > 0) {
                return true;
            }
        }
        return false;
    }

    /** Learning this perk would light its side of an undecided floor (and put out the other side). */
    private boolean lightsSide(ProfessionPerk perk, ProfessionProgress pr) {
        List<ProfessionPerk> rivals = currentTree().sideRivals(perk);
        if (rivals.isEmpty()) {
            return false;
        }
        for (ProfessionPerk other : currentTree().perks()) {
            if (other.unlockLevel() == perk.unlockLevel() && TalentRules.side(other) == TalentRules.side(perk)
                && pr.rank(other) > 0) {
                return false;
            }
        }
        return true;
    }

    private static String sideWord(PerkSide side) {
        return side == PerkSide.LEFT ? "лівий" : side == PerkSide.RIGHT ? "правий" : "середній";
    }

    private static String floorName(ProfessionPerk perk) {
        return perk.unlockLevel() + "-го поверху";
    }

    /** X of the crossroads post of a fork: the seam between the two columns of its wing. */
    private int forkPostX(ProfessionPerk perk) {
        return gridLeft + (perk.branch() == PerkBranch.CLASS_B ? 4 : 1) * colW;
    }

    /** The fork perk of this class on this floor (the first side), or null when the floor has no fork there. */
    @Nullable
    private ProfessionPerk forkOnRow(int row, PerkBranch branch) {
        for (Node n : nodes) {
            if (n.kind == Kind.PERK && n.row == row && n.perk.branch() == branch && n.perk.isFork()
                && n.perk.fork().equals(n.perk.id())) {
                return n.perk;
            }
        }
        return null;
    }

    @Nullable
    private Node nodeOf(ProfessionPerk perk) {
        for (Node n : nodes) {
            if (n.kind == Kind.PERK && n.perk.id().equals(perk.id())) {
                return n;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ chosen professions (max 2)

    private Status notChosenStatus() {
        return ProfessionProgress.freeSlots() > 0
            ? new Status("Професію не обрано — ЛКМ на гербі вгорі, щоб обрати", INK_AMBER, false)
            : new Status("Місць немає: твої професії — " + professionList(ProfessionProgress.chosenProfessions()), INK_RED, false);
    }

    /** Emblem click: take up a not-chosen profession, or manage (drop) a chosen one. */
    private void professionAction() {
        if (currentProgress().isChosen()) {
            askAbandon();
        } else {
            askChooseProfession();
        }
    }

    private void askChooseProfession() {
        ProfessionProgress pr = currentProgress();
        Profession prof = currentTree().profession();
        int free = ProfessionProgress.freeSlots();
        if (free <= 0) {
            playUi(SoundEvents.CHAIN_HIT, 0.8f, 0.6f);
            toast("Можна мати лише " + TalentRules.MAX_PROFESSIONS + " професії: "
                + professionList(ProfessionProgress.chosenProfessions()) + ". Спершу відмовся від однієї", INK_RED);
            return;
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("Професій можна мати лише " + TalentRules.MAX_PROFESSIONS + "."));
        List<Profession> mine = ProfessionProgress.chosenProfessions();
        if (!mine.isEmpty()) {
            lines.add(Component.literal("Уже обрано: " + professionList(mine)));
        }
        if (free - 1 == 0) {
            lines.add(Component.literal("Після цього решта професій закриються, поки не відмовишся від однієї.")
                .withStyle(s -> s.withColor(INK_AMBER & 0xFFFFFF)));
        } else {
            lines.add(Component.literal("Після вибору залишиться вільних місць: " + (free - 1)));
        }
        lines.add(Component.literal("Порада: ліві й праві очки спільні для обох професій — розподіляй боки з розумом.")
            .withStyle(s -> s.withColor(INK_SOFT & 0xFFFFFF)));
        openDialog("Обрати професію «" + professionName(prof).getString() + "»?", lines, List.of(
            new DialogButton("Обрати професію", 0xFF3E6B2A, () -> {
                dialog = null;
                if (pr.choose()) {
                    playUi(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.2f, 0.5f);
                    toast("Нова професія: " + professionName(prof).getString() + "! Починаєш з 1-го рівня", INK_GREEN);
                    for (Node n : nodes) {
                        if (n.kind == Kind.PROFESSION) {
                            spawnBurst(n, 0xFF000000 | prof.color());
                        }
                    }
                }
            }),
            new DialogButton("Назад", 0xFF5A4630, () -> dialog = null)
        ));
    }

    private void askAbandon() {
        ProfessionProgress pr = currentProgress();
        ProfessionTree tr = currentTree();
        Profession prof = tr.profession();
        int ranks = 0;
        for (ProfessionPerk perk : tr.perks()) {
            ranks += pr.committedRank(perk);
        }
        List<Component> lines = new ArrayList<>();
        PerkBranch cls = pr.committedClass();
        lines.add(Component.literal("Рівень " + pr.level() + (cls == null ? "" : " · клас " + className(prof, tr.classFor(cls)).getString())
            + " · вивчено рангів: " + ranks));
        int keeps = PlayerProfessions.keptAfterForget(pr.level());
        lines.add(Component.literal("⚠ Забуваючи професію, ти втратиш 25 % її рівня: " + pr.level() + " → " + keeps + ".")
            .withStyle(s -> s.withColor(INK_RED & 0xFFFFFF).withBold(true)));
        lines.add(Component.literal("Клас і всі таланти буде скинуто, досвід до наступного рівня згорить.")
            .withStyle(s -> s.withColor(INK_RED & 0xFFFFFF)));
        lines.add(Component.literal("Повернуться очки: ліві " + pr.committedSpent(PerkSide.LEFT) + ", праві "
            + pr.committedSpent(PerkSide.RIGHT) + " · звільниться місце для іншої професії"));
        lines.add(Component.literal("Якщо колись повернешся до неї — почнеш з рівня " + Math.max(1, keeps) + "."));
        if (pr.pendingCount() > 0) {
            lines.add(Component.literal("Заплановані зміни теж буде скасовано.").withStyle(s -> s.withColor(INK_SOFT & 0xFFFFFF)));
        }
        openDialog("Забути професію «" + professionName(prof).getString() + "»?", lines, List.of(
            new DialogButton("ОК", 0xFF6A2A20, () -> {
                dialog = null;
                pr.abandon();
                playUi(SoundEvents.ANVIL_DESTROY, 0.8f, 0.4f);
                toast("Ти забув професію «" + professionName(prof).getString() + "» (рівень " + keeps
                    + " збережено) — місце вільне", INK_SOFT);
            }),
            new DialogButton("Скасувати", 0xFF5A4630, () -> dialog = null)
        ));
        dialog.check = "Я розумію, що втрачу 25 % рівня, клас і таланти";
        dialog.gated = 0;
        dialog.enterIndex = -1; // a destructive choice never fires on Enter
    }

    /** Sticky banner over the chart of a profession the player has not taken up. */
    private void drawNotChosenBanner(GuiGraphics g, ProfessionProgress pr, float t) {
        int free = ProfessionProgress.freeSlots();
        int w = Math.min(gridRight - stairLeft - 16, 400);
        int h = 46;
        int x0 = (stairLeft + gridRight) / 2 - w / 2;
        int x1 = x0 + w;
        int y0 = viewTop + 8;
        int y1 = y0 + h;
        g.fill(x0 + 3, y0 + 3, x1 + 3, y1 + 3, 0x80000000);
        parchment(g, x0, y0, x1, y1, profIndex);
        g.fill(x0, y0, x1, y0 + 2, 0xFF000000 | currentTree().profession().color());
        String button = free > 0 ? "Обрати" : null;
        int bw = button == null ? 0 : font.width(button) + 22;
        int textRight = x1 - 10 - (bw > 0 ? bw + 8 : 0);
        Component title = Component.literal("Професію «" + professionName(currentTree().profession()).getString() + "» не обрано")
            .withStyle(ChatFormatting.BOLD);
        g.drawString(font, Language.getInstance().getVisualOrder(font.substrByWidth(title, textRight - x0 - 10)), x0 + 10, y0 + 6, INK, false);
        String line2 = free > 0
            ? "Можна мати лише " + TalentRules.MAX_PROFESSIONS + " професії · вільних місць: " + free
            : "Твої професії: " + professionList(ProfessionProgress.chosenProfessions()) + " — місць немає";
        String line3 = free > 0
            ? "Схему можна роздивлятися; таланти вчаться лише в обраних професіях"
            : "Щоб узяти цю, відмовся від однієї (ЛКМ на гербі її професії)";
        g.drawString(font, font.plainSubstrByWidth(line2, textRight - x0 - 10), x0 + 10, y0 + 18, free > 0 ? INK_SOFT : INK_RED, false);
        g.drawString(font, font.plainSubstrByWidth(line3, textRight - x0 - 10), x0 + 10, y0 + 29, INK_FADED, false);
        chooseRect = null;
        if (button != null) {
            chooseRect = new Rect(x1 - 10 - bw, y0 + (h - 17) / 2, x1 - 10, y0 + (h - 17) / 2 + 17);
            float pulse = calm() ? 0f : (Mth.sin(t * 4f) + 1f) / 2f;
            boolean hot = chooseRect.contains(lastMouseX, lastMouseY);
            woodButton(g, chooseRect.x0, chooseRect.y0, chooseRect.x1, chooseRect.y1, mix(0xFF2F5A22, 0xFF3E7A2E, pulse), hot);
            g.drawString(font, button, chooseRect.x0 + 11, chooseRect.y0 + 5, 0xFFEFFFE0, true);
        }
    }

    // ------------------------------------------------------------------ shared point pools

    private static int poolColor(PerkSide side) {
        return side == PerkSide.RIGHT ? RIGHT_POOL : LEFT_POOL;
    }

    private static int poolInk(PerkSide side) {
        return side == PerkSide.RIGHT ? INK_SUN : INK_MOON;
    }

    private void drawPoolIcon(GuiGraphics g, PerkSide side, int x, int y) {
        String[] art = side == PerkSide.RIGHT ? SUN : MOON;
        drawPixels(g, art, x + 1, y + 1, OUTLINE);
        drawPixels(g, art, x, y, poolColor(side));
    }

    /** "ліві очки" / "праві очки" / "очки з більшого запасу" for the pool that pays this perk. */
    private String payLabel(ProfessionPerk perk, ProfessionProgress pr) {
        PerkSide side = TalentRules.payingSide(perk, pr.chosenClass());
        return side == PerkSide.CENTER ? "очки з більшого запасу" : side.plural + " очки";
    }

    /** "ліві 5 · праві 3" — free points of both pools. */
    private static String freeBoth() {
        return "ліві " + ProfessionProgress.free(PerkSide.LEFT) + " · праві " + ProfessionProgress.free(PerkSide.RIGHT);
    }

    private static String professionList(List<Profession> list) {
        StringBuilder sb = new StringBuilder();
        for (Profession p : list) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(professionName(p).getString());
        }
        return sb.toString();
    }

    /** Other professions whose class already sits on this side. */
    private List<Profession> othersOnSide(PerkSide side) {
        List<Profession> list = new ArrayList<>(ProfessionProgress.professionsOnSide(side));
        list.remove(currentTree().profession());
        return list;
    }

    /**
     * Advice for picking a class: the pools are shared, so a class on the side other professions already use
     * starves that pool. Returns a short text and its colour.
     */
    private Status classAdvice(PerkBranch branch) {
        PerkSide side = TalentRules.classSide(branch);
        List<Profession> same = othersOnSide(side);
        List<Profession> other = othersOnSide(side.opposite());
        if (same.size() > other.size()) {
            return new Status("Увага: " + side.plural + " очки вже бере " + professionList(same) + " — забракне", INK_RED, false);
        }
        if (same.size() < other.size()) {
            return new Status("Добрий вибір: " + side.plural + " очки ще не зайняті іншими професіями", INK_GREEN, false);
        }
        return new Status(side.plural.substring(0, 1).toUpperCase(Locale.ROOT) + side.plural.substring(1)
            + " очки · вільно " + ProfessionProgress.free(side), INK_SOFT, false);
    }

    /** Whether this profession has something (not of the other class) that can be learned right now. */
    private static boolean hasLearnable(Profession p) {
        ProfessionTree tree = ProfessionTrees.get(p);
        ProfessionProgress pr = progressFor(p);
        for (ProfessionPerk perk : tree.perks()) {
            if (!TalentRules.isOffClass(perk, pr.chosenClass()) && pr.canLearnNow(tree, perk)) {
                return true;
            }
        }
        return false;
    }

    private static String perkName(ProfessionPerk perk) {
        return Component.translatableWithFallback(perk.nameKey(), perk.name()).getString();
    }

    private boolean isClassLocked(Node n, ProfessionProgress pr) {
        PerkBranch chosen = pr.chosenClass();
        if (chosen == null) {
            return false;
        }
        return (n.kind == Kind.CLASS_A && chosen != PerkBranch.CLASS_A)
            || (n.kind == Kind.CLASS_B && chosen != PerkBranch.CLASS_B);
    }

    private boolean isReached(int row, ProfessionProgress pr) {
        return row == 0 || floorLevels.get(row) <= pr.level();
    }

    private int playerRow(ProfessionProgress pr) {
        int row = 0;
        for (int r = 1; r < floorLevels.size(); r++) {
            if (floorLevels.get(r) <= pr.level()) {
                row = r;
            }
        }
        return row;
    }

    private boolean hasNodeAt(int row, float col) {
        for (Node n : nodes) {
            if (n.row == row && Math.abs(n.col - col) < 0.01f) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ actions

    /** Plans a rank (or the class choice). Nothing is final until "Застосувати". */
    private void learn(Node n, boolean all) {
        if (n.kind == Kind.PROFESSION) {
            professionAction();
            return;
        }
        State st = stateOf(n);
        ProfessionProgress pr = currentProgress();
        long now = Util.getMillis();
        if (st == State.CHOOSE_CLASS) {
            pr.learn(n.perk);
            selectedAt = now;
            spawnBurst(n, 0xFF000000 | currentTree().classFor(n.perk.branch()).color());
            playUi(SoundEvents.PLAYER_LEVELUP, 1.1f, 0.4f);
            toast("Клас «" + className(currentTree().profession(), currentTree().classFor(n.perk.branch())).getString()
                + "» заплановано — підтвердь зміни", INK_BLUE);
        } else if (st == State.AVAILABLE && rivalOf(n.perk) != null && pr.rank(n.perk) == 0) {
            openForkChoice(n.perk);
        } else if (st == State.LOCKED_FORK && forkSide(n.perk, pr) == ForkSide.SWAP) {
            openForkChoice(n.perk);
        } else if (st == State.LOCKED_SIDE && pr.sideSwappable(currentTree(), n.perk)) {
            swapSide(n);
        } else if (st == State.AVAILABLE) {
            boolean lighting = lightsSide(n.perk, pr);
            int count = 0;
            boolean centerBeforeClass = TalentRules.side(n.perk) == PerkSide.CENTER && pr.chosenClass() == null;
            PerkSide paidFrom;
            do {
                paidFrom = pr.learn(n.perk);
                count++;
            } while (all && stateOf(n) == State.AVAILABLE);
            selectedAt = now;
            spawnBurst(n, BLUE);
            playUi(SoundEvents.PLAYER_LEVELUP, 1.5f, 0.35f);
            if (lighting) {
                playUi(SoundEvents.FLINTANDSTEEL_USE, 1f, 0.7f);
                toast("Запалено " + sideWord(TalentRules.side(n.perk)) + " бік " + floorName(n.perk)
                    + ", " + sideWord(TalentRules.side(n.perk).opposite()) + " згас", INK_AMBER);
            } else if (centerBeforeClass) {
                toast(nodeName(n).getString() + ": оплачено " + (paidFrom == PerkSide.RIGHT ? "правими" : "лівими")
                    + " очками (їх було більше)", INK_BLUE);
            } else if (isOffClass(n.perk, pr)) {
                toast("Чужий клас: −" + pr.payingSide(n.perk).points(TalentRules.OFF_CLASS_COST) + " · " + nodeName(n).getString(), INK_BLUE);
            } else if (count > 1) {
                toast("+" + count + " ранги: " + nodeName(n).getString(), INK_BLUE);
            }
        } else if (n.kind == Kind.PERK) {
            // say why nothing happened instead of only shaking
            n.shakeAt = now;
            playUi(SoundEvents.CHAIN_HIT, 0.8f, 0.6f);
            String reason = st == State.NO_POINTS
                ? "Не вистачає " + pr.payingSide(n.perk).genitive + " очок: потрібно " + pr.costOf(n.perk) + ", вільних " + pr.freeFor(n.perk)
                : statusOf(n, st, pr).text().replace(" · ПКМ — скасувати", "");
            if (!reason.isEmpty()) {
                toast(reason, INK_RED);
            }
        }
    }

    /** Moves the planned light of a floor to this side: drops the other side's planned ranks, plans this perk. */
    private void swapSide(Node n) {
        ProfessionProgress pr = currentProgress();
        ProfessionTree tr = currentTree();
        Map<ProfessionPerk, Integer> dropped = new LinkedHashMap<>();
        for (ProfessionPerk other : tr.sideRivals(n.perk)) {
            int c = pr.dropPending(other);
            if (c > 0) {
                dropped.put(other, c);
            }
        }
        if (stateOf(n) != State.AVAILABLE) {
            State st = stateOf(n);
            // nothing to gain: put the other side back as it was
            dropped.forEach((perk, c) -> {
                for (int i = 0; i < c; i++) {
                    pr.learn(perk);
                }
            });
            n.shakeAt = Util.getMillis();
            playUi(SoundEvents.CHAIN_HIT, 0.8f, 0.6f);
            toast(st == State.NO_POINTS ? "Не вистачає " + pr.payingSide(n.perk).genitive + " очок, бік не змінено"
                : statusOf(n, st, pr).text(), INK_RED);
            return;
        }
        pr.learn(n.perk);
        selectedAt = Util.getMillis();
        spawnBurst(n, BLUE);
        playUi(SoundEvents.FLINTANDSTEEL_USE, 1f, 0.7f);
        playUi(SoundEvents.FIRE_EXTINGUISH, 1.4f, 0.25f);
        toast("Світло перенесено: горить " + sideWord(TalentRules.side(n.perk)) + " бік " + floorName(n.perk),
            INK_AMBER);
    }

    private void unlearn(Node n) {
        if (n.kind != Kind.PERK) {
            return;
        }
        if (currentProgress().unlearn(n.perk)) {
            selectedAt = Util.getMillis();
            playUi(SoundEvents.BOOK_PAGE_TURN, 1.4f, 0.7f);
            ProfessionPerk rival = rivalOf(n.perk);
            if (rival != null && currentProgress().rank(n.perk) == 0) {
                playUi(SoundEvents.CHAIN_BREAK, 1.2f, 0.6f);
                toast("Розвилка знову відкрита: «" + perkName(n.perk) + "» або «" + perkName(rival) + "»", INK_SOFT);
            } else if (lightsSide(n.perk, currentProgress())) {
                playUi(SoundEvents.FIRE_EXTINGUISH, 1.3f, 0.25f);
                toast("Обидва боки " + floorName(n.perk) + " знову вільні", INK_SOFT);
            } else {
                toast("Скасовано: " + nodeName(n).getString(), INK_SOFT);
            }
        } else {
            n.shakeAt = Util.getMillis();
            playUi(SoundEvents.CHAIN_HIT, 0.8f, 0.6f);
        }
    }

    private void undo() {
        ProfessionPerk perk = currentProgress().undo();
        if (perk == null) {
            toast("Нічого відміняти", INK_SOFT);
            return;
        }
        playUi(SoundEvents.BOOK_PAGE_TURN, 1.4f, 0.7f);
        toast("Відмінено: " + Component.translatableWithFallback(perk.nameKey(), perk.name()).getString(), INK_SOFT);
    }

    private void askApply() {
        ProfessionProgress pr = currentProgress();
        if (pr.pendingCount() == 0) {
            toast("Немає запланованих змін", INK_SOFT);
            return;
        }
        ProfessionTree tr = currentTree();
        Map<ProfessionPerk, Integer> grouped = new LinkedHashMap<>();
        for (ProfessionPerk p : pr.pending()) {
            grouped.merge(p, 1, Integer::sum);
        }
        List<Component> lines = new ArrayList<>();
        List<Component> forkWarnings = new ArrayList<>();
        int shown = 0;
        Set<Integer> litFloors = new HashSet<>();
        for (Map.Entry<ProfessionPerk, Integer> e : grouped.entrySet()) {
            ProfessionPerk p = e.getKey();
            ProfessionPerk rival = rivalOf(p);
            if (!tr.sideRivals(p).isEmpty() && !p.classChoice() && litFloors.add(p.unlockLevel())
                && !committedOnSide(p, pr)) {
                forkWarnings.add(Component.literal("Поверх " + p.unlockLevel() + ": горітиме «" + perkName(p) + "», "
                    + sideRivalNames(p, false) + " згасне назавжди").withStyle(s -> s.withColor(INK_RED & 0xFFFFFF)));
            }
            if (rival != null && pr.committedRank(p) == 0) {
                forkWarnings.add(Component.literal("Розвилка: «" + perkName(p) + "» назавжди закриє «" + perkName(rival) + "»")
                    .withStyle(s -> s.withColor(INK_RED & 0xFFFFFF).withBold(true)));
            }
            if (p.classChoice()) {
                lines.add(0, Component.literal("Клас «" + className(tr.profession(), tr.classFor(p.branch())).getString()
                    + "» — вибір остаточний!").withStyle(s -> s.withColor(INK_RED & 0xFFFFFF).withBold(true)));
                continue;
            }
            if (shown++ < 6) {
                lines.add(Component.literal("• " + Component.translatableWithFallback(p.nameKey(), p.name()).getString()
                    + " → ранг " + roman(pr.rank(p))));
            }
        }
        if (shown > 6) {
            lines.add(Component.literal("…і ще " + (shown - 6)));
        }
        boolean hasClassLine = !lines.isEmpty() && lines.get(0).getString().startsWith("Клас «");
        lines.addAll(hasClassLine ? 1 : 0, forkWarnings);
        boolean forkChosen = !forkWarnings.isEmpty();
        PerkBranch planned = pr.committedClass() == null ? pr.chosenClass() : null;
        if (planned != null) {
            List<Profession> same = othersOnSide(TalentRules.classSide(planned));
            if (!same.isEmpty()) {
                lines.add(Math.min(1, lines.size()), Component.literal(TalentRules.classSide(planned).plural.substring(0, 1)
                    .toUpperCase(Locale.ROOT) + TalentRules.classSide(planned).plural.substring(1) + " очки вже бере: "
                    + professionList(same)).withStyle(s -> s.withColor(INK_AMBER & 0xFFFFFF)));
            }
        }
        lines.add(Component.literal("Витрата: ліві " + pr.pendingCost(PerkSide.LEFT) + ", праві " + pr.pendingCost(PerkSide.RIGHT)
            + " · залишиться: " + freeBoth()).withStyle(s -> s.withColor(INK_SOFT & 0xFFFFFF)));
        openDialog("Підтвердити зміни · " + professionName(tr.profession()).getString(), lines, List.of(
            new DialogButton("Підтвердити", 0xFF3E6B2A, () -> {
                dialog = null;
                for (Node n : nodes) {
                    if (n.kind == Kind.PERK && pr.pendingRank(n.perk) > 0) {
                        spawnBurst(n, GOLD);
                    }
                }
                boolean classChosen = pr.committedClass() == null && pr.chosenClass() != null;
                pr.commit();
                playUi(classChosen ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, 1.2f, 0.5f);
                if (forkChosen) {
                    playUi(SoundEvents.ANVIL_LAND, 0.8f, 0.25f);
                }
                toast(classChosen ? "Новий шлях обрано!" : forkChosen ? "Шлях обрано — назад дороги немає" : "Таланти вивчено!",
                    INK_GREEN);
            }),
            new DialogButton("Назад", 0xFF5A4630, () -> dialog = null)
        ));
    }

    /** Whether this perk's side of its floor was already lit before the current plan. */
    private boolean committedOnSide(ProfessionPerk perk, ProfessionProgress pr) {
        for (ProfessionPerk other : currentTree().perks()) {
            if (other.unlockLevel() == perk.unlockLevel() && TalentRules.side(other) == TalentRules.side(perk)
                && pr.committedRank(other) > 0) {
                return true;
            }
        }
        return false;
    }

    private void cancelAll() {
        ProfessionProgress pr = currentProgress();
        if (pr.pendingCount() == 0) {
            return;
        }
        pr.discard();
        playUi(SoundEvents.BOOK_PAGE_TURN, 0.7f, 0.8f);
        toast("Усі заплановані зміни скасовано", INK_SOFT);
    }

    private void toggleNames() {
        float rowPos = scrollTarget / Math.max(1, floorH);
        ProfessionUiPrefs.showNames = !ProfessionUiPrefs.showNames;
        floorH = computeFloorH();
        scroll = scrollTarget = clampScroll(rowPos * floorH);
        ProfessionUiPrefs.save();
        toast(ProfessionUiPrefs.showNames ? "Назви увімкнено" : "Назви вимкнено", INK_SOFT);
    }

    private void toggleSummary() {
        if (!summaryOpen && panel != Panel.NONE) {
            panel = Panel.NONE;
            panelToggledAt = 0L;
        }
        summaryOpen = !summaryOpen;
        summaryToggledAt = Util.getMillis();
        if (summaryOpen) {
            summaryScroll = 0f;
        }
        playUi(SoundEvents.BOOK_PAGE_TURN, summaryOpen ? 1.0f : 1.2f, 0.7f);
    }

    private void openSearch(boolean viaPrintableKey) {
        searchActive = true;
        swallowChar = viaPrintableKey;
        refreshSearch();
    }

    private void closeSearch() {
        searchActive = false;
        query = "";
        refreshSearch();
    }

    private void refreshSearch() {
        matches.clear();
        otherMatches = "";
        if (query.isEmpty()) {
            return;
        }
        String q = query.toLowerCase(Locale.ROOT);
        for (Node n : nodes) {
            if (nodeName(n).getString().toLowerCase(Locale.ROOT).contains(q)
                || nodeDescriptionText(n).toLowerCase(Locale.ROOT).contains(q)) {
                matches.add(n);
            }
        }
        StringBuilder others = new StringBuilder();
        for (int i = 0; i < trees.size(); i++) {
            if (i == profIndex) {
                continue;
            }
            ProfessionTree t = trees.get(i);
            int count = 0;
            for (ProfessionPerk p : t.perks()) {
                String name = Component.translatableWithFallback(p.nameKey(), p.name()).getString().toLowerCase(Locale.ROOT);
                String desc = Component.translatableWithFallback(p.descKey(), p.description()).getString().toLowerCase(Locale.ROOT);
                if (name.contains(q) || desc.contains(q)) {
                    count++;
                }
            }
            if (count > 0) {
                if (!others.isEmpty()) {
                    others.append(", ");
                }
                others.append(professionName(t.profession()).getString()).append(' ').append(count);
            }
        }
        otherMatches = others.toString();
    }

    private void jumpToMatch(int dir) {
        if (matches.isEmpty()) {
            return;
        }
        Node n = cycle(dir, matches::contains);
        if (n != null) {
            select(n, true);
        }
    }

    private void jumpToAvailable() {
        ProfessionProgress pr = currentProgress();
        if (!pr.isChosen()) {
            toast("Спершу обери професію — ЛКМ на гербі вгорі", INK_SOFT);
            return;
        }
        Node n = cycle(1, x -> {
            State s = stateOf(x);
            return (s == State.AVAILABLE || s == State.CHOOSE_CLASS) && !(x.kind == Kind.PERK && isOffClass(x.perk, pr));
        });
        if (n == null) {
            n = cycle(1, x -> stateOf(x) == State.AVAILABLE);
        }
        if (n == null) {
            toast(ProfessionProgress.free(PerkSide.LEFT) + ProfessionProgress.free(PerkSide.RIGHT) > 0
                ? "Тут усе доступне вже взято" : "Немає вільних очок — вони спільні для всіх професій", INK_SOFT);
            playUi(SoundEvents.CHAIN_HIT, 0.8f, 0.5f);
            return;
        }
        select(n, true);
    }

    @Nullable
    private Node cycle(int dir, java.util.function.Predicate<Node> filter) {
        int start = selected == null ? -1 : nodes.indexOf(selected);
        int size = nodes.size();
        for (int i = 1; i <= size; i++) {
            Node n = nodes.get(Math.floorMod(start + dir * i, size));
            if (filter.test(n)) {
                return n;
            }
        }
        return null;
    }

    private void jumpToMyFloor() {
        int row = playerRow(currentProgress());
        float viewH = baseViewBottom - baseViewTop;
        scrollTarget = clampScroll(row * floorH - viewH / 2f + floorH / 2f);
        Node best = null;
        for (Node n : nodes) {
            if (n.row == row && (best == null || stateOf(n) == State.AVAILABLE)) {
                best = n;
            }
        }
        if (best != null) {
            select(best, false);
        }
    }

    // ================================================================== input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (dialog == null && forkChoice != null) {
            forkChoiceClick(mouseX, mouseY, button);
            return true;
        }
        if (dialog != null) {
            if (dialog.check != null && dialog.checkRect.contains(mouseX, mouseY)) {
                dialog.checked = !dialog.checked;
                playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1f, dialog.checked ? 1.2f : 0.8f);
                return true;
            }
            for (int i = 0; i < dialog.rects.size(); i++) {
                if (dialog.rects.get(i).contains(mouseX, mouseY)) {
                    if (i == dialog.gated && !dialog.checked) {
                        playUi(SoundEvents.VILLAGER_NO, 0.6f, 1f);
                        return true;
                    }
                    playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1f, 0.5f);
                    dialog.buttons.get(i).action.run();
                    return true;
                }
            }
            return true;
        }
        if (applyButton != null && applyButton.contains(mouseX, mouseY)) {
            askApply();
            return true;
        }
        if (forgetButton != null && forgetButton.contains(mouseX, mouseY)) {
            playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1f, 0.5f);
            askAbandon();
            return true;
        }
        if (moreAbove != null && moreAbove.contains(mouseX, mouseY)) {
            scrollTarget = clampScroll((moreAboveRow - 0.35f) * floorH);
            playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.3f);
            return true;
        }
        if (moreBelow != null && moreBelow.contains(mouseX, mouseY)) {
            scrollTarget = clampScroll((moreBelowRow + 1.35f) * floorH - (baseViewBottom - baseViewTop));
            playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.3f);
            return true;
        }
        if (cancelButton != null && cancelButton.contains(mouseX, mouseY)) {
            cancelAll();
            return true;
        }
        if (toolSearch.contains(mouseX, mouseY)) {
            if (searchActive) {
                closeSearch();
            } else {
                openSearch(false);
            }
            return true;
        }
        if (toolSummary.contains(mouseX, mouseY)) {
            toggleSummary();
            return true;
        }
        if (toolNames.contains(mouseX, mouseY)) {
            toggleNames();
            return true;
        }
        if (toolUnlocks.contains(mouseX, mouseY)) {
            openPanel(Panel.UNLOCKS);
            return true;
        }
        if (toolCompare.contains(mouseX, mouseY)) {
            openPanel(Panel.COMPARE);
            return true;
        }
        if (toolHelp.contains(mouseX, mouseY)) {
            openPanel(Panel.LEGEND);
            return true;
        }
        int tab = tabAt(mouseX, mouseY);
        if (tab >= 0) {
            switchTo(tab);
            return true;
        }
        if (panel != Panel.NONE && inViewport(mouseX, mouseY)) {
            panelClick(mouseX, mouseY);
            return true;
        }
        if (summaryOpen && inViewport(mouseX, mouseY)) {
            summaryClick(mouseX, mouseY);
            return true;
        }
        if (button == 0 && mouseX >= gridRight && mouseX < gridRight + SCROLLBAR_W
            && mouseY >= viewTop && mouseY < viewBottom && maxScroll() > 0f) {
            draggingScrollbar = true;
            scrollFromBar(mouseY);
            return true;
        }
        if (button == 0 && chooseRect != null && chooseRect.contains(mouseX, mouseY) && panel == Panel.NONE && !summaryOpen) {
            playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1f, 0.5f);
            askChooseProfession();
            return true;
        }
        if (button == 0 && inViewport(mouseX, mouseY)) {
            for (ForkPlaque fp : forkPlaques) {
                if (fp.rect().contains(mouseX, mouseY)) {
                    openForkChoice(fp.first());
                    return true;
                }
            }
        }
        Node n = nodeAt(mouseX, mouseY);
        if (n != null) {
            select(n, false);
            if (button == 0) {
                learn(n, hasShiftDown());
            } else if (button == 1) {
                unlearn(n);
            }
            return true;
        }
        if (button == 0 && inViewport(mouseX, mouseY)) {
            draggingView = true;
            dragAnchorY = mouseY;
            dragAnchorScroll = scrollTarget;
            lastDragY = mouseY;
            lastDragTime = Util.getMillis();
            dragVelocity = 0f;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void summaryClick(double mouseX, double mouseY) {
        int listTop = summaryListTop();
        if (mouseY < listTop || mouseY >= summaryListBottom()) {
            return;
        }
        float contentY = (float) (mouseY - listTop) + summaryScroll;
        for (SummaryRow row : summaryRows) {
            if (row.perk != null && contentY >= row.y && contentY < row.y + row.h) {
                for (Node n : nodes) {
                    if (n.perk == row.perk) {
                        toggleSummary();
                        select(n, true);
                        return;
                    }
                }
            }
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (modal()) {
            return true;
        }
        if (draggingScrollbar) {
            scrollFromBar(mouseY);
            return true;
        }
        if (draggingView) {
            long now = Util.getMillis();
            float dtMs = Math.max(1, now - lastDragTime);
            float v = (float) (mouseY - lastDragY) / dtMs * 1000f;
            dragVelocity = dragVelocity * 0.6f + v * 0.4f;
            lastDragY = mouseY;
            lastDragTime = now;
            scrollTarget = clampScroll(dragAnchorScroll - (float) (mouseY - dragAnchorY));
            scroll = scrollTarget;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (draggingView && Util.getMillis() - lastDragTime < 80) {
            scrollTarget = clampScroll(scrollTarget - dragVelocity * 0.22f); // fling
        }
        draggingScrollbar = false;
        draggingView = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (modal()) {
            return true;
        }
        if (tabAt(mouseX, mouseY) >= 0) {
            switchTo(Math.floorMod(profIndex + (scrollY > 0 ? -1 : 1), trees.size()));
            return true;
        }
        if (panel != Panel.NONE) {
            panelScroll = Math.max(0f, panelScroll - (float) scrollY * 22f);
            return true;
        }
        if (summaryOpen) {
            summaryScroll = Math.max(0f, summaryScroll - (float) scrollY * 23f);
            return true;
        }
        scrollTarget = clampScroll(scrollTarget - (float) scrollY * floorH * 0.6f);
        return true;
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        boolean moved = Math.abs(mouseX - lastMouseX) > 0.5 || Math.abs(mouseY - lastMouseY) > 0.5;
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (moved && !modal() && !summaryOpen && panel == Panel.NONE && !draggingView && !draggingScrollbar) {
            Node n = nodeAt(mouseX, mouseY);
            if (n != null) {
                select(n, false);
            }
        }
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (!searchActive || modal()) {
            return false;
        }
        if (swallowChar) {
            swallowChar = false;
            return true;
        }
        if (Character.isISOControl(codePoint) || query.length() >= 32) {
            return true;
        }
        query += codePoint;
        refreshSearch();
        if (!matches.isEmpty() && (selected == null || !matches.contains(selected))) {
            jumpToMatch(1);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (dialog == null && forkChoice != null) {
            forkChoiceKey(keyCode);
            return true;
        }
        if (dialog != null) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                if (dialog.enterIndex >= 0) {
                    dialog.buttons.get(dialog.enterIndex).action.run();
                }
            } else if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                dialog.buttons.get(dialog.buttons.size() - 1).action.run();
            }
            return true;
        }
        if (searchActive) {
            switch (keyCode) {
                case GLFW.GLFW_KEY_ESCAPE -> closeSearch();
                case GLFW.GLFW_KEY_BACKSPACE -> {
                    if (hasControlDown() || query.length() <= 1) {
                        query = "";
                    } else {
                        query = query.substring(0, query.length() - 1);
                    }
                    refreshSearch();
                }
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_F3 -> jumpToMatch(hasShiftDown() ? -1 : 1);
                case GLFW.GLFW_KEY_UP -> jumpToMatch(-1);
                case GLFW.GLFW_KEY_TAB -> switchTo(Math.floorMod(profIndex + (hasShiftDown() ? -1 : 1), trees.size()));
                default -> {
                    // printable keys arrive through charTyped
                }
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (panel != Panel.NONE) {
                closePanel();
            } else if (summaryOpen) {
                toggleSummary();
            } else {
                onClose();
            }
            return true;
        }
        if (ProfessionKeybinds.OPEN.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        if (hasControlDown()) {
            switch (keyCode) {
                case GLFW.GLFW_KEY_F -> openSearch(false);
                case GLFW.GLFW_KEY_Z -> undo();
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_S -> askApply();
                default -> {
                    return super.keyPressed(keyCode, scanCode, modifiers);
                }
            }
            return true;
        }
        if (panel != Panel.NONE) {
            switch (keyCode) {
                case GLFW.GLFW_KEY_V -> openPanel(Panel.COMPARE);
                case GLFW.GLFW_KEY_U -> openPanel(Panel.UNLOCKS);
                case GLFW.GLFW_KEY_F1 -> openPanel(Panel.LEGEND);
                case GLFW.GLFW_KEY_I -> toggleSummary();
                case GLFW.GLFW_KEY_M -> toggleCalm();
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> closePanel();
                case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> panelScroll = Math.max(0f, panelScroll - 22f);
                case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> panelScroll += 22f;
                case GLFW.GLFW_KEY_PAGE_UP -> panelScroll = Math.max(0f, panelScroll - (viewBottom - viewTop) * 0.8f);
                case GLFW.GLFW_KEY_PAGE_DOWN -> panelScroll += (viewBottom - viewTop) * 0.8f;
                case GLFW.GLFW_KEY_Q -> switchTo(Math.floorMod(profIndex - 1, trees.size()));
                case GLFW.GLFW_KEY_E -> switchTo(Math.floorMod(profIndex + 1, trees.size()));
                default -> {
                    if (keyCode >= GLFW.GLFW_KEY_1 && keyCode < GLFW.GLFW_KEY_1 + trees.size()) {
                        switchTo(keyCode - GLFW.GLFW_KEY_1);
                    }
                }
            }
            return true;
        }
        if (summaryOpen) {
            switch (keyCode) {
                case GLFW.GLFW_KEY_I -> toggleSummary();
                case GLFW.GLFW_KEY_V -> openPanel(Panel.COMPARE);
                case GLFW.GLFW_KEY_U -> openPanel(Panel.UNLOCKS);
                case GLFW.GLFW_KEY_F1 -> openPanel(Panel.LEGEND);
                case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> summaryScroll = Math.max(0f, summaryScroll - 23f);
                case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> summaryScroll += 23f;
                case GLFW.GLFW_KEY_Q -> switchTo(Math.floorMod(profIndex - 1, trees.size()));
                case GLFW.GLFW_KEY_E -> switchTo(Math.floorMod(profIndex + 1, trees.size()));
                default -> {
                    if (keyCode >= GLFW.GLFW_KEY_1 && keyCode < GLFW.GLFW_KEY_1 + trees.size()) {
                        switchTo(keyCode - GLFW.GLFW_KEY_1);
                    }
                }
            }
            return true;
        }
        switch (keyCode) {
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> moveVertical(-1);
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> moveVertical(1);
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> moveHorizontal(-1);
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> moveHorizontal(1);
            case GLFW.GLFW_KEY_Q -> switchTo(Math.floorMod(profIndex - 1, trees.size()));
            case GLFW.GLFW_KEY_E -> switchTo(Math.floorMod(profIndex + 1, trees.size()));
            case GLFW.GLFW_KEY_TAB -> switchTo(Math.floorMod(profIndex + (hasShiftDown() ? -1 : 1), trees.size()));
            case GLFW.GLFW_KEY_PAGE_UP -> scrollTarget = clampScroll(scrollTarget - (baseViewBottom - baseViewTop) * 0.8f);
            case GLFW.GLFW_KEY_PAGE_DOWN -> scrollTarget = clampScroll(scrollTarget + (baseViewBottom - baseViewTop) * 0.8f);
            case GLFW.GLFW_KEY_HOME -> scrollTarget = 0f;
            case GLFW.GLFW_KEY_END -> scrollTarget = maxScroll();
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> {
                if (selected != null) {
                    learn(selected, hasShiftDown());
                }
            }
            case GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_DELETE -> {
                if (selected != null && selected.kind == Kind.PERK && currentProgress().pendingRank(selected.perk) > 0) {
                    unlearn(selected);
                } else {
                    undo();
                }
            }
            case GLFW.GLFW_KEY_F, GLFW.GLFW_KEY_SLASH -> openSearch(true);
            case GLFW.GLFW_KEY_N -> jumpToAvailable();
            case GLFW.GLFW_KEY_X -> {
                if (selected != null && selected.kind == Kind.PERK && selected.perk.isFork()) {
                    openForkChoice(selected.perk);
                } else {
                    toast("X — порівняти шляхи на розвилці (обери талант із табличкою «або»)", INK_SOFT);
                }
            }
            case GLFW.GLFW_KEY_I -> toggleSummary();
            case GLFW.GLFW_KEY_H -> toggleNames();
            case GLFW.GLFW_KEY_C -> jumpToMyFloor();
            case GLFW.GLFW_KEY_V -> openPanel(Panel.COMPARE);
            case GLFW.GLFW_KEY_U -> openPanel(Panel.UNLOCKS);
            case GLFW.GLFW_KEY_F1 -> openPanel(Panel.LEGEND);
            case GLFW.GLFW_KEY_M -> toggleCalm();
            default -> {
                if (keyCode >= GLFW.GLFW_KEY_1 && keyCode < GLFW.GLFW_KEY_1 + trees.size()) {
                    switchTo(keyCode - GLFW.GLFW_KEY_1);
                    return true;
                }
                return super.keyPressed(keyCode, scanCode, modifiers);
            }
        }
        return true;
    }

    private void switchTo(int index) {
        if (index == profIndex) {
            return;
        }
        loadProfession(index);
        playUi(SoundEvents.BOOK_PAGE_TURN, 1.1f, 0.8f);
    }

    private void moveVertical(int dir) {
        if (selected == null) {
            select(nodes.get(0), true);
            return;
        }
        for (int row = selected.row + dir; row >= 0 && row < floorLevels.size(); row += dir) {
            Node best = null;
            for (Node n : nodes) {
                if (n.row == row && (best == null || Math.abs(n.col - selected.col) < Math.abs(best.col - selected.col))) {
                    best = n;
                }
            }
            if (best != null) {
                select(best, true);
                return;
            }
        }
    }

    private void moveHorizontal(int dir) {
        if (selected == null) {
            select(nodes.get(0), true);
            return;
        }
        Node best = null;
        for (Node n : nodes) {
            float d = (n.col - selected.col) * dir;
            if (n.row == selected.row && d > 0 && (best == null || d < (best.col - selected.col) * dir)) {
                best = n;
            }
        }
        if (best != null) {
            select(best, true);
        }
    }

    private void select(Node n, boolean keyboard) {
        if (keyboard) {
            ensureVisible(n);
        }
        if (n == selected) {
            return;
        }
        selected = n;
        selectedAt = Util.getMillis();
        playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1.9f, 0.12f);
    }

    private void ensureVisible(Node n) {
        float viewH = baseViewBottom - baseViewTop;
        float top = n.row * floorH;
        float bottom = top + floorH;
        if (top < scrollTarget) {
            scrollTarget = top - (n.row == 0 ? 0f : floorH * 0.35f);
        } else if (bottom > scrollTarget + viewH) {
            scrollTarget = bottom - viewH + floorH * 0.35f;
        }
        scrollTarget = clampScroll(scrollTarget);
    }

    private void scrollFromBar(double mouseY) {
        int viewH = baseViewBottom - baseViewTop;
        int thumbH = thumbHeight();
        float p = clamp01((float) (mouseY - baseViewTop - thumbH / 2f) / Math.max(1, viewH - thumbH));
        scrollTarget = p * maxScroll();
        scroll = scrollTarget;
    }

    @Nullable
    private Node nodeAt(double mouseX, double mouseY) {
        if (!inViewport(mouseX, mouseY)) {
            return null;
        }
        for (Node n : nodes) {
            int cx = nodeCenterX(n);
            int y0 = rowY(n.row);
            int half = n.kind == Kind.PERK || n.kind == Kind.PROFESSION ? colW / 2 - 2 : colW / 2 + colW / 4;
            if (mouseX >= cx - half && mouseX < cx + half && mouseY >= y0 + 3 && mouseY < y0 + floorH) {
                return n;
            }
        }
        return null;
    }

    private boolean inViewport(double mouseX, double mouseY) {
        return mouseX >= stairLeft && mouseX < gridRight && mouseY >= viewTop && mouseY < viewBottom;
    }

    private int tabAt(double mouseX, double mouseY) {
        int tabW = towerW / trees.size();
        if (mouseY < tabsY || mouseY >= tabsY + TAB_H || mouseX < towerX || mouseX >= towerX + tabW * trees.size()) {
            return -1;
        }
        return (int) ((mouseX - towerX) / tabW);
    }

    // ================================================================== helpers

    private ProfessionTree currentTree() {
        return trees.get(profIndex);
    }

    private ProfessionProgress currentProgress() {
        return ProfessionProgress.of(currentTree());
    }

    private static ProfessionProgress progressFor(Profession p) {
        return ProfessionProgress.of(ProfessionTrees.get(p));
    }

    @Nullable
    private Node nodeOfKind(Kind kind) {
        for (Node n : nodes) {
            if (n.kind == kind) {
                return n;
            }
        }
        return null;
    }

    private int rowY(int row) {
        return viewTop + row * floorH - Math.round(scroll);
    }

    private int nodeCenterX(Node n) {
        return gridLeft + Math.round((n.col + 0.5f) * colW);
    }

    private int contentHeight() {
        return Math.max(1, floorLevels.size() * floorH + FOUNDATION_H);
    }

    private float maxScroll() {
        return Math.max(0f, contentHeight() - (baseViewBottom - baseViewTop));
    }

    private float clampScroll(float value) {
        return Mth.clamp(value, 0f, maxScroll());
    }

    private void centered(GuiGraphics g, String text, int cx, int y, int color) {
        g.drawString(font, text, cx - font.width(text) / 2, y, color, true);
    }

    private void centeredNoShadow(GuiGraphics g, String text, int cx, int y, int color) {
        g.drawString(font, text, cx - font.width(text) / 2, y, color, false);
    }

    private static void playUi(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ================================================================== small types

    private enum Kind { PROFESSION, CLASS_A, CLASS_B, PERK }

    private enum State { INFO, NOT_CHOSEN, LOCKED_LEVEL, LOCKED_CLASS, LOCKED_FORK, LOCKED_SIDE, NEEDS_CLASS, CHOOSE_CLASS, AVAILABLE, NO_POINTS, WAITING, MAXED }

    private record Status(String text, int color, boolean pulse) {
    }

    private record Rect(int x0, int y0, int x1, int y1) {
        static final Rect EMPTY = new Rect(0, 0, 0, 0);

        boolean contains(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    private enum Panel { NONE, COMPARE, LEGEND, UNLOCKS }

    private record PanelLink(Rect rect, ProfessionPerk perk) {
    }

    private record SummaryRow(@Nullable ProfessionPerk perk, String header, int y, int h) {
    }

    private record DialogButton(String label, int color, Runnable action) {
    }

    private record ForkPlaque(Rect rect, ProfessionPerk first) {
    }

    /** How one side of a fork looks to the player right now. */
    private enum ForkSide { MINE, PLANNED, CLOSED, CHOOSE, SWAP, BLOCKED }

    private static final class ForkChoice {
        final ProfessionPerk[] sides;
        int focus;
        final long openedAt;
        final Rect[] cards = {Rect.EMPTY, Rect.EMPTY};
        final Rect[] buttons = {Rect.EMPTY, Rect.EMPTY};
        Rect back = Rect.EMPTY;

        ForkChoice(ProfessionPerk left, ProfessionPerk right, int focus, long openedAt) {
            this.sides = new ProfessionPerk[] {left, right};
            this.focus = focus;
            this.openedAt = openedAt;
        }
    }

    private static final class Dialog {
        final String title;
        final List<Component> lines;
        final List<DialogButton> buttons;
        final long openedAt;
        final List<Rect> rects = new ArrayList<>();
        /** Button run by Enter; -1 = none (destructive dialogs). Esc always runs the last button. */
        int enterIndex = 0;
        /** A checkbox the player must tick before {@link #gated} works (null = no checkbox). */
        String check;
        boolean checked;
        Rect checkRect = Rect.EMPTY;
        /** Index of the button that stays locked until the checkbox is ticked; -1 = none. */
        int gated = -1;

        Dialog(String title, List<Component> lines, List<DialogButton> buttons, long openedAt) {
            this.title = title;
            this.lines = lines;
            this.buttons = buttons;
            this.openedAt = openedAt;
        }
    }

    private static final class Node {
        final Kind kind;
        final ProfessionPerk perk;
        final int row;
        final float col;
        long shakeAt = -1;
        float iconCy;
        int iconHalf = 16;

        Node(Kind kind, @Nullable ProfessionPerk perk, int row, float col) {
            this.kind = kind;
            this.perk = perk;
            this.row = row;
            this.col = col;
        }

        String key() {
            return kind == Kind.PERK ? perk.id() : kind.name();
        }
    }

    private static final class Spark {
        float x;
        float y;
        final float vx;
        float vy;
        final long born;
        final int color;

        Spark(float x, float y, float vx, float vy, long born, int color) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.born = born;
            this.color = color;
        }
    }
}
