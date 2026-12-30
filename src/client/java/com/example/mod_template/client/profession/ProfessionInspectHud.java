package com.example.mod_template.client.profession;

import com.example.mod_template.alchemy.brew.BrewBase;
import com.example.mod_template.alchemy.brew.BrewParts;
import com.example.mod_template.client.alchemy.BrewClient;
import net.ledok.potions_ld.registry.ItemRegistry;
import com.example.mod_template.alchemy.Alchemy;
import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.AlembicBlockEntity;
import com.example.mod_template.alchemy.CircleBlockEntity;
import com.example.mod_template.alchemy.MortarBlockEntity;
import com.example.mod_template.alchemy.PotionGrade;
import com.example.mod_template.bamboo.RpgBambooBlock;
import com.example.mod_template.bamboo.RpgBambooBlockEntity;
import com.example.mod_template.client.smith.ForgeUi;
import com.example.mod_template.client.farmer.FarmerOverlay;
import com.example.mod_template.farmer.BonemealMarks;
import com.example.mod_template.farmer.CropCatalog;
import com.example.mod_template.farmer.FarmerRules;
import com.example.mod_template.farmer.SeedSelection;
import com.example.mod_template.farmer.SeedBreeding;
import com.example.mod_template.farmer.GraftCrops;
import com.example.mod_template.farmer.TendedFarmlandBlock;
import com.example.mod_template.unlock.Unlocks;
import net.minecraft.world.level.block.FarmBlock;
import com.example.mod_template.gather.DryingRackBlock;
import com.example.mod_template.gather.DryingRackBlockEntity;
import com.example.mod_template.gather.GatherContent;
import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.herb.RpgHerbBlock;
import com.example.mod_template.herb.RpgHerbBlockEntity;
import com.example.mod_template.jeweler.GemKind;
import com.example.mod_template.jeweler.GemLink;
import com.example.mod_template.jeweler.Jewel;
import com.example.mod_template.jeweler.JewelerTableBlock;
import com.example.mod_template.jeweler.JewelerUpgradeItem;
import com.example.mod_template.lily.RpgLilyBlock;
import com.example.mod_template.lily.RpgLilyBlockEntity;
import com.example.mod_template.mining.Mining;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.mining.crucible.CrucibleRecipes;
import com.example.mod_template.mining.crucible.CrucibleSmelterBlock;
import com.example.mod_template.mining.crucible.CrucibleSmelterBlockEntity;
import com.example.mod_template.mining.crystal.RpgCrystalBlock;
import com.example.mod_template.moss.RpgMossBlock;
import com.example.mod_template.ore.RpgOreBlock;
import com.example.mod_template.ore.RpgOreBlockEntity;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.ore.VeinCluster;
import com.example.mod_template.ore.VeinCluster.SurfaceNode;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.reed.RpgReedBlock;
import com.example.mod_template.reed.RpgReedBlockEntity;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.resin.RpgResinBlock;
import com.example.mod_template.resin.RpgResinBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.ledok.potions_ld.vitality.RpgVitalityBushBlock;
import net.ledok.potions_ld.vitality.RpgVitalityBushBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Contextual top-center inspection HUD for every non-Blacksmith profession station and wild RPG resource node:
 * Jeweler's Workbench, Alchemist's Mortar / Alembic / Transmutation Circle, Gatherer's Drying Rack,
 * Farmer's Tended Farmland, plus wild RPG Ore veins and Gathering plants (Herb, Moss, Bamboo, Resin, Reed, Lily, Vitality).
 * Styled with {@link ForgeUi} plaques for cohesive, instant player clarity with zero HUD overlap.
 */
public final class ProfessionInspectHud {

    private ProfessionInspectHud() {
    }

    private record Progress(float frac, int col) { }

    private record Pips(int total, int filled, int filledCol, int activeCol) { }

    private record Row(Component left, Component right, int leftCol, int rightCol,
                       @Nullable Progress bar, @Nullable Pips pips) {
        Row(Component left, int leftCol) {
            this(left, Component.empty(), leftCol, leftCol, null, null);
        }

        Row(Component left, Component right, int leftCol, int rightCol) {
            this(left, right, leftCol, rightCol, null, null);
        }

        Row(Component left, Component right, int leftCol, int rightCol, Progress bar) {
            this(left, right, leftCol, rightCol, bar, null);
        }

        Row(Component left, int leftCol, Pips pips) {
            this(left, Component.empty(), leftCol, leftCol, null, pips);
        }
    }

    private static final class Card {
        final ItemStack icon;
        final Component title;
        final Component badge;
        final int titleCol;
        final int badgeCol;
        int accent;
        ForgeUi.PlaqueTheme theme = ForgeUi.PlaqueTheme.IRON_BRASS;
        final List<Row> rows = new ArrayList<>();

        Card(ItemStack icon, Component title, Component badge, int titleCol, int badgeCol) {
            this.icon = icon;
            this.title = title;
            this.badge = badge;
            this.titleCol = titleCol;
            this.badgeCol = badgeCol;
        }
    }

    public static void render(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null
            || mc.options.hideGui || mc.options.keyPlayerList.isDown()) {
            return;
        }
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockState hitState = mc.level.getBlockState(hit.getBlockPos());
        if (com.example.mod_template.client.inspect.InspectEmbed.embedded(hitState)) {
            return; // drawn inside Jade's tooltip (frame-0 check prevents flicker)
        }
        Card card = blockCard(mc, hit);
        if (card == null) {
            return;
        }
        Component emiHint = com.example.mod_template.client.compat.RecipeViewer.PRESENT
            ? Component.translatable("hud.mod_template.inspect.emi_hint",
                ProfessionKeybinds.FORGE_GUIDE.getTranslatedKeyMessage())
            : null;
        drawCard(g, mc.font, card, emiHint);
    }

    /** The profession card of the block hit, laid out for Jade's tooltip; null when it has none. */
    @Nullable
    public static com.example.mod_template.client.inspect.InspectPanel blockPanel(BlockHitResult hit, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return null;
        }
        Card card = blockCard(mc, hit);
        if (card == null) {
            return null;
        }
        boolean title = !card.title.getString().equals(mc.level.getBlockState(hit.getBlockPos()).getBlock().getName().getString());
        int[] size = measure(mc.font, card, null, true, title);
        return new com.example.mod_template.client.inspect.InspectPanel(size[0], size[1],
            (g, x, y) -> drawAt(g, mc.font, card, null, x, y, size[0], size[1], true, title));
    }

    /** For the dev check: how many lines the card of the block hit has, 0 without a card. */
    public static int rows(BlockHitResult hit) {
        Minecraft mc = Minecraft.getInstance();
        Card card = blockCard(mc, hit);
        return card == null ? 0 : card.rows.size();
    }

    @Nullable
    private static Card blockCard(Minecraft mc, BlockHitResult hit) {
        if (hit.getType() != HitResult.Type.BLOCK || mc.player.getEyePosition().distanceToSqr(hit.getLocation()) > 20.25) {
            return null;
        }
        Level level = mc.level;
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();
        ItemStack main = mc.player.getMainHandItem();
        ItemStack off = mc.player.getOffhandItem();
        int ticks = (int) (level.getGameTime() & 0x7FFFFFFF);

        Card card = null;
        if (com.example.mod_template.client.alchemy.StationClient.mine(mc, com.example.mod_template.client.alchemy.StationClient.aimed(mc))) {
            return null; // what is to be done is shown over the block itself
        }
        if (block == SeedSelection.TABLE) {
            var choice = com.example.mod_template.farmer.SeedSelectionTableBlock.variety(state);
            card = new Card(new ItemStack(SeedSelection.TABLE_ITEM), block.getName(), choice.title(),
                0xffb7e88d, ForgeUi.COL_GOLD);
            var parent = SeedBreeding.read(main);
            card.rows.add(new Row(SeedBreeding.text("pickTrait"), ForgeUi.COL_CREAM));
            String action = main.isEmpty() || !SeedSelection.plantable(main) || (parent == null && main.getCount() < 3) ? "placeThree"
                : parent != null && !parent.stable() ? "replant" : parent != null && off.isEmpty() ? "addOther" : "review";
            card.rows.add(new Row(SeedBreeding.text(action), ForgeUi.COL_GREEN));
        } else if (block instanceof JewelerTableBlock) {
            card = inspectJewelerTable(mc, level, pos, state, main, off);
        } else if (block == AlchemyContent.MORTAR && level.getBlockEntity(pos) instanceof MortarBlockEntity mortar) {
            card = inspectMortar(mortar, main);
        } else if (block == AlchemyContent.ALEMBIC && level.getBlockEntity(pos) instanceof AlembicBlockEntity alembic) {
            card = inspectAlembic(alembic, main);
        } else if (block == AlchemyContent.CIRCLE && level.getBlockEntity(pos) instanceof CircleBlockEntity circle) {
            card = inspectCircle(circle, main);
        } else if (block == AlchemyContent.SHELF && level.getBlockEntity(pos) instanceof com.example.mod_template.alchemy.ShelfBlockEntity shelf) {
            card = inspectShelf(mc, shelf, hit, main);
        } else if (block instanceof net.ledok.potions_ld.blocks.AlchemyTableBlock) {
            card = inspectAlchemyTable(mc, hit, main);
        } else if (block instanceof DryingRackBlock && level.getBlockEntity(pos) instanceof DryingRackBlockEntity rack) {
            card = inspectDryingRack(rack, hit, main, ticks);
        } else if (FarmerOverlay.enabled() && block instanceof TendedFarmlandBlock) {
            card = inspectFarmland(state, main);
        } else if (block instanceof CrucibleSmelterBlock && level.getBlockEntity(pos) instanceof CrucibleSmelterBlockEntity crucible) {
            card = inspectCrucible(crucible, main, ticks);
        } else if (block instanceof RpgCrystalBlock crystal) {
            card = inspectCrystal(mc, level, pos, state, crystal, main);
        } else if (block instanceof RpgOreBlock ore) {
            card = inspectOre(mc, level, pos, state, ore, hit.getDirection(), main, ticks);
        } else {
            card = inspectGatherNode(mc, level, pos, state, main);
            if (card == null && FarmerOverlay.enabled()) {
                card = inspectCrop(level, pos, state);
            }
        }
        return card;
    }

    // ---------------------------------------------------------------- jeweler

    private static Card inspectJewelerTable(Minecraft mc, Level level, BlockPos pos, BlockState state,
                                            ItemStack main, ItemStack off) {
        BlockPos ctrlPos = JewelerTableBlock.leftPos(pos, state);
        BlockState ctrl = level.getBlockState(ctrlPos);
        if (!(ctrl.getBlock() instanceof JewelerTableBlock)) {
            ctrl = state;
        }
        boolean hasMag = ctrl.getValue(JewelerTableBlock.HAS_MAGNIFIER);
        boolean hasScale = ctrl.getValue(JewelerTableBlock.HAS_SCALE);
        boolean hasVise = ctrl.getValue(JewelerTableBlock.HAS_VISE);
        int upgrades = (hasMag ? 1 : 0) + (hasScale ? 1 : 0) + (hasVise ? 1 : 0);

        Card card = new Card(new ItemStack(ModBlocks.JEWELER_TABLE),
            Component.translatable("hud.mod_template.inspect.jeweler.title"),
            Component.translatable("hud.mod_template.inspect.jeweler.upgrades", upgrades, 3),
            0xFFD89EFF, upgrades == 3 ? ForgeUi.COL_GREEN : ForgeUi.COL_CREAM);
        card.theme = ForgeUi.PlaqueTheme.AMETHYST_GILDED;

        // Context-aware hand action
        boolean cut = GemLink.isCut(main);
        GemKind raw = cut ? null : GemKind.raw(main);
        int jLvl = Math.max(0, ProfessionProgress.levelIn(Profession.JEWELER));
        boolean creative = mc.player != null && mc.player.getAbilities().instabuild;
        if (main.getItem() instanceof JewelerUpgradeItem) {
            card.accent = ForgeUi.COL_GREEN;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.jeweler.act_upgrade"), ForgeUi.COL_GREEN));
        } else if (raw != null) {
            boolean ok = creative || jLvl >= raw.level();
            card.accent = ok ? ForgeUi.COL_GREEN : ForgeUi.COL_RED;
            card.rows.add(new Row(
                Component.translatable(ok ? "hud.mod_template.inspect.jeweler.act_cut" : "hud.mod_template.inspect.jeweler.locked", raw.level()),
                ok ? ForgeUi.COL_GREEN : ForgeUi.COL_RED));
        } else if (cut) {
            // a cut gem goes into its socket at the anvil, not here
            card.accent = ForgeUi.COL_WARN;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.jeweler.act_set"), ForgeUi.COL_WARN));
        } else if (main.is(net.minecraft.world.item.Items.GOLD_INGOT)) {
            boolean ok = creative || jLvl >= com.example.mod_template.jeweler.JewelerWork.socketLevels()[0];
            card.accent = ok ? ForgeUi.COL_GREEN : ForgeUi.COL_RED;
            card.rows.add(new Row(ok ? Component.translatable("hud.mod_template.inspect.jeweler.act_make_socket")
                : Component.translatable("hud.mod_template.inspect.jeweler.locked", com.example.mod_template.jeweler.JewelerWork.socketLevels()[0]),
                ok ? ForgeUi.COL_GREEN : ForgeUi.COL_RED));
        } else if (main.is(com.example.mod_template.jeweler.JewelerContent.GEM_SOCKET)) {
            boolean ready = Jewel.socketable(off);
            card.accent = ready ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN;
            card.rows.add(new Row(Component.translatable(ready ? "hud.mod_template.inspect.jeweler.act_fit_socket"
                : "hud.mod_template.inspect.jeweler.need_gear_socket"), ready ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN));
        } else {
            // the empty hand, or a thing this table has no use for: what the table is for, and what stands on it
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.jeweler.act_catalog"), ForgeUi.COL_GOLD));
            var upLine = Component.empty()
                .append(Component.translatable("hud.mod_template.inspect.jeweler.mag")
                    .withStyle(hasMag ? ChatFormatting.GREEN : ChatFormatting.GRAY))
                .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable("hud.mod_template.inspect.jeweler.scale")
                    .withStyle(hasScale ? ChatFormatting.GREEN : ChatFormatting.GRAY))
                .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable("hud.mod_template.inspect.jeweler.vise")
                    .withStyle(hasVise ? ChatFormatting.GREEN : ChatFormatting.GRAY));
            card.rows.add(new Row(upLine, ForgeUi.COL_CREAM));
        }
        return card;
    }

    // ---------------------------------------------------------------- alchemy

    private static Card inspectMortar(MortarBlockEntity mortar, ItemStack held) {
        ItemStack in = mortar.item(0);
        ItemStack icon = in.isEmpty() ? new ItemStack(AlchemyContent.MORTAR) : in.copyWithCount(1);
        Card card = new Card(icon,
            Component.translatable("hud.mod_template.inspect.mortar.title"),
            in.isEmpty() ? Component.empty() : Component.literal("×" + in.getCount()),
            ForgeUi.COL_GOLD, ForgeUi.COL_GREEN);
        card.theme = ForgeUi.PlaqueTheme.SOUL_STEEL;
        if (in.isEmpty()) {
            boolean canLoad = com.example.mod_template.alchemy.MortarBlockEntity.recipe(held) != null;
            card.accent = canLoad ? ForgeUi.COL_GREEN : 0;
            card.rows.add(new Row(Component.translatable(canLoad
                ? "hud.mod_template.inspect.mortar.put_ready" : "hud.mod_template.inspect.mortar.empty"),
                canLoad ? ForgeUi.COL_GREEN : ForgeUi.COL_MUTED));
        } else {
            boolean dried = DryingRackBlockEntity.isDried(in);
            card.accent = ForgeUi.COL_GREEN;
            card.rows.add(new Row(
                trimName(in.getHoverName(), 24),
                dried ? Component.translatable("hud.mod_template.inspect.mortar.dried_bonus") : Component.empty(),
                ForgeUi.COL_CREAM, ForgeUi.COL_GOLD));
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.mortar.grind"), ForgeUi.COL_GREEN));
        }
        return card;
    }

    private static Card inspectAlembic(AlembicBlockEntity alembic, ItemStack held) {
        int filled = 0;
        ItemStack first = ItemStack.EMPTY;
        for (int i = 0; i < alembic.size(); i++) {
            ItemStack st = alembic.item(i);
            if (!st.isEmpty()) {
                if (first.isEmpty()) {
                    first = st;
                }
                filled++;
            }
        }
        Card card = new Card(first.isEmpty() ? new ItemStack(AlchemyContent.ALEMBIC) : first.copyWithCount(1),
            Component.translatable("hud.mod_template.inspect.alembic.title"),
            Component.literal(filled + "/3"),
            ForgeUi.COL_CYAN, filled >= 2 ? ForgeUi.COL_GREEN : ForgeUi.COL_CREAM);
        card.theme = ForgeUi.PlaqueTheme.SOUL_STEEL;
        card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.alembic.flasks"),
            ForgeUi.COL_CREAM, new Pips(3, filled, ForgeUi.COL_CYAN, 0xFF80F0FF)));

        if (filled == 0) {
            boolean holdsPot = AlembicBlockEntity.potion(held);
            card.accent = holdsPot ? ForgeUi.COL_GREEN : 0;
            card.rows.add(new Row(Component.translatable(holdsPot
                ? "hud.mod_template.inspect.alembic.put_ready" : "hud.mod_template.inspect.alembic.empty"),
                holdsPot ? ForgeUi.COL_GREEN : ForgeUi.COL_MUTED));
        } else {
            ItemStack a = alembic.item(0);
            ItemStack b = alembic.item(1);
            boolean pair = !b.isEmpty() && AlembicBlockEntity.pair(a, b);
            boolean blend = filled == 2 && AlembicBlockEntity.blends(a, b);
            boolean ready = pair || blend || filled == 3;
            card.accent = ready ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN;
            card.rows.add(new Row(Component.translatable(pair
                ? "hud.mod_template.inspect.alembic.ready_pair"
                : blend ? "hud.mod_template.inspect.alembic.ready_blend"
                : filled == 3 ? "hud.mod_template.inspect.alembic.ready_three"
                : "hud.mod_template.inspect.alembic.need_second"),
                ready ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN));
        }
        return card;
    }

    @Nullable
    /** The table: what brews on it, what the thing looked at is, and what a click will do. */
    private static Card inspectAlchemyTable(Minecraft mc, BlockHitResult hit, ItemStack held) {
        var aim = BrewClient.aim(mc, hit);
        if (aim == null) {
            return null;
        }
        boolean alchemist = ProfessionProgress.levelIn(com.example.mod_template.profession.Profession.ALCHEMIST) >= 0;
        var table = aim.table();
        ItemStack made = BrewClient.made(table);
        ItemStack out = table.getItem(4);
        var hand = table.hand();
        boolean mine = hand != null && mc.player.getUUID().equals(table.brewerId());
        if (mine && BrewClient.hints()) {
            return null; // all of it is over the pot
        }
        if (hand == null && (aim.part() == BrewParts.JUG || BrewBase.of(held) != null)) {
            return inspectJug(table, held);
        }
        if (aim.medal() >= 0) {
            ItemStack upgrade = new ItemStack(aim.medal() == 0 ? ItemRegistry.SPEED_UPGRADE : aim.medal() == 1 ? ItemRegistry.EFFICIENCY_UPGRADE
                : ItemRegistry.FORTUNE_UPGRADE);
            Card card = new Card(upgrade, upgrade.getHoverName(), Component.empty(), ForgeUi.COL_GOLD, ForgeUi.COL_GOLD);
            card.theme = ForgeUi.PlaqueTheme.SOUL_STEEL;
            card.rows.add(new Row(Component.translatable(upgrade.getDescriptionId() + ".tooltip"), ForgeUi.COL_CREAM));
            card.rows.add(new Row(Component.translatable("hud.mod_template.brew.upgrade_off"), ForgeUi.COL_MUTED));
            return card;
        }
        ItemStack icon = !made.isEmpty() ? made.copyWithCount(1) : !out.isEmpty() ? out.copyWithCount(1)
            : new ItemStack(table.getBlockState().getBlock());
        Card card = new Card(icon, icon.getHoverName(), hand == null ? Component.empty()
            : Component.translatable("hud.mod_template.brew.turn", Math.min(hand.turn() + 1, hand.plan.turns()), hand.plan.turns()),
            ForgeUi.COL_CYAN, ForgeUi.COL_GOLD);
        card.theme = ForgeUi.PlaqueTheme.SOUL_STEEL;
        if (held.getItem() instanceof net.ledok.potions_ld.items.StationUpgradeItem) {
            card.accent = ForgeUi.COL_GREEN;
            card.rows.add(new Row(Component.translatable("hud.mod_template.brew.upgrade_on"), ForgeUi.COL_GREEN));
        } else if (alchemist && hand == null && table.brewing() == null && com.example.mod_template.alchemy.RecipeSheet.recipe(held) != null) {
            card.accent = ForgeUi.COL_GREEN;
            card.rows.add(new Row(Component.translatable("hud.mod_template.brew.follow"), ForgeUi.COL_GREEN));
            card.rows.add(new Row(Component.translatable("hud.mod_template.brew.follow_many"), ForgeUi.COL_MUTED));
        } else if (alchemist && aim.part() == BrewParts.BOOK && held.is(net.minecraft.world.item.Items.PAPER)) {
            boolean lies = false;
            for (int i = 0; i < 4; i++) {
                lies |= !table.getItem(i).isEmpty();
            }
            ItemStack what = !made.isEmpty() || lies ? made : BrewClient.output(table, table.last());
            card.accent = what.isEmpty() ? ForgeUi.COL_WARN : ForgeUi.COL_GREEN;
            card.rows.add(what.isEmpty() ? new Row(Component.translatable("message.mod_template.written_recipe.nothing"), ForgeUi.COL_WARN)
                : new Row(Component.translatable("hud.mod_template.brew.write", what.getHoverName()), ForgeUi.COL_GREEN));
        } else if (hand != null) {
            String step = BrewClient.step(hand);
            card.rows.add(new Row(Component.translatable("hud.mod_template.brew.done"), Component.literal(Math.round(hand.done() * 100) + "%"),
                ForgeUi.COL_CREAM, ForgeUi.COL_GOLD, new Progress(hand.done(), ForgeUi.COL_CYAN)));
            float[] band = hand.band();
            boolean hot = hand.heat() >= band[0] && hand.heat() <= band[1];
            card.rows.add(new Row(Component.translatable(hand.vigorous() ? "hud.mod_template.brew.fire.boil" : "hud.mod_template.brew.fire.simmer"),
                Component.translatable(hot ? "hud.mod_template.brew.fire.ok" : hand.heat() < band[0] ? "hud.mod_template.brew.fire.low" : "hud.mod_template.brew.fire.high"),
                ForgeUi.COL_CREAM, hot ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN,
                new Progress(Math.min(1f, hand.heat()), hot ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN)));
            if (hand.done() > 0.15f) {
                int grade = hand.grade();
                card.rows.add(new Row(Component.translatable("hud.mod_template.brew.hands"), Component.translatable("message.mod_template.stir.grade." + grade),
                    ForgeUi.COL_CREAM, grade >= 3 ? ForgeUi.COL_GOLD : grade == 2 ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN));
            }
            if (!mine) {
                card.rows.add(new Row(Component.translatable("hud.mod_template.brew.help", com.example.mod_template.craft.Maker.name(table.brewerName())),
                    ForgeUi.COL_MUTED));
            } else if (step != null) {
                card.accent = ForgeUi.COL_GREEN;
                card.rows.add(new Row(Component.translatable("hud.mod_template.brew.step." + step), ForgeUi.COL_GREEN));
            }
        } else if (table.brewing() != null) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.brew.self"), Component.literal(Math.round(table.brewed() * 100) + "%"),
                ForgeUi.COL_CREAM, ForgeUi.COL_GOLD, new Progress(table.brewed(), ForgeUi.COL_CYAN)));
            if (alchemist) {
                card.rows.add(new Row(Component.translatable("hud.mod_template.brew.take_over"), ForgeUi.COL_GREEN));
            }
        } else if (!made.isEmpty()) {
            card.accent = ForgeUi.COL_GREEN;
            if (table.jug() != null && table.jug().base().suits(made)) {
                card.rows.add(new Row(Component.translatable("hud.mod_template.brew.jug_goes", table.jug().base().item().getDescription()), ForgeUi.COL_CYAN));
            }
            card.rows.add(new Row(Component.translatable(alchemist ? "hud.mod_template.brew.begin" : "hud.mod_template.brew.begin_alone"), ForgeUi.COL_GREEN));
            if (alchemist) {
                card.rows.add(new Row(Component.translatable("hud.mod_template.brew.alone"), ForgeUi.COL_MUTED));
            }
        } else if (!out.isEmpty()) {
            card.accent = ForgeUi.COL_GREEN;
            card.rows.add(new Row(Component.translatable("hud.mod_template.brew.collect"), ForgeUi.COL_GREEN));
        } else {
            boolean laid = false;
            for (int i = 0; i < 4; i++) {
                laid |= !table.getItem(i).isEmpty();
            }
            ItemStack again = laid || !alchemist ? ItemStack.EMPTY : BrewClient.output(table, table.last());
            if (aim.part() == BrewParts.POT && !again.isEmpty()) {
                card.accent = ForgeUi.COL_GREEN;
                card.rows.add(new Row(Component.translatable("hud.mod_template.brew.again", again.getHoverName()), ForgeUi.COL_GREEN));
            } else {
                card.rows.add(new Row(Component.translatable(!alchemist ? laid ? "hud.mod_template.brew.more_alone" : "hud.mod_template.brew.empty_alone"
                    : aim.part() == BrewParts.BOOK ? "hud.mod_template.brew.open_book" : laid ? "hud.mod_template.brew.more" : "hud.mod_template.brew.empty"),
                    laid ? ForgeUi.COL_WARN : ForgeUi.COL_MUTED));
            }
        }
        return card;
    }

    /** The jug: which base is in it, for how many brews, and what it gives them. */
    private static Card inspectJug(net.ledok.potions_ld.blocks.entity.AlchemyTableBlockEntity table, ItemStack held) {
        var in = table.jug();
        BrewBase pours = BrewBase.of(held);
        BrewBase shown = pours != null ? pours : in == null ? null : in.base();
        Card card = new Card(new ItemStack(shown == null ? net.minecraft.world.item.Items.WATER_BUCKET : shown.item()),
            Component.translatable("hud.mod_template.brew.jug"),
            in == null ? Component.translatable("hud.mod_template.brew.jug.water") : Component.literal(table.jugLeft() + " / " + BrewBase.room(table.adorned())),
            ForgeUi.COL_CYAN, ForgeUi.COL_GOLD);
        card.theme = ForgeUi.PlaqueTheme.SOUL_STEEL;
        if (shown != null) {
            card.rows.add(new Row(shown.item().getDescription(), ForgeUi.COL_CREAM));
            card.rows.add(new Row(Component.translatable(shown.lineKey(ItemStack.EMPTY),
                shown.worth(pours != null ? pours.poured(held).grade() : in.grade())), ForgeUi.COL_CYAN));
        }
        if (pours != null) {
            boolean goes = (in == null || in.base() == pours) && table.jugLeft() < BrewBase.room(table.adorned());
            card.accent = goes ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN;
            card.rows.add(new Row(Component.translatable(goes ? "hud.mod_template.brew.jug.pour" : in.base() != pours
                ? "hud.mod_template.brew.jug.other" : "hud.mod_template.brew.jug.full"), goes ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN));
        } else {
            card.rows.add(new Row(Component.translatable(in == null ? "hud.mod_template.brew.jug.how" : "hud.mod_template.brew.jug.take"), ForgeUi.COL_MUTED));
        }
        return card;
    }

    private static Card inspectCircle(CircleBlockEntity circle, ItemStack held) {
        ItemStack in = circle.item(0);
        ItemStack icon = in.isEmpty() ? new ItemStack(AlchemyContent.CIRCLE) : in.copyWithCount(1);
        Card card = new Card(icon,
            Component.translatable("hud.mod_template.inspect.circle.title"),
            in.isEmpty() ? Component.empty() : Component.literal("×" + in.getCount()),
            0xFFD490FF, ForgeUi.COL_GOLD);
        card.theme = ForgeUi.PlaqueTheme.AMETHYST_GILDED;
        if (in.isEmpty()) {
            card.rows.add(new Row(Component.translatable(held.isEmpty()
                ? "hud.mod_template.inspect.circle.empty" : "hud.mod_template.inspect.circle.put_ready"),
                held.isEmpty() ? ForgeUi.COL_MUTED : ForgeUi.COL_GREEN));
        } else {
            card.accent = 0xFFD084FF;
            card.rows.add(new Row(trimName(in.getHoverName(), 28), ForgeUi.COL_CREAM));
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.circle.start"), ForgeUi.COL_GREEN));
        }
        return card;
    }

    // ---------------------------------------------------------------- the alchemist's shelf

    /** The thing in the place looked at, its quality and what the hand would do. */
    private static Card inspectShelf(Minecraft mc, com.example.mod_template.alchemy.ShelfBlockEntity shelf, BlockHitResult hit, ItemStack held) {
        ItemStack at = shelf.getItem(shelf.nookAt(hit.getLocation()));
        int filled = 0;
        for (int i = 0; i < com.example.mod_template.alchemy.ShelfBlockEntity.NOOKS; i++) {
            filled += shelf.getItem(i).isEmpty() ? 0 : 1;
        }
        Card card = new Card(at.isEmpty() ? new ItemStack(AlchemyContent.SHELF) : at.copyWithCount(1),
            Component.translatable("hud.mod_template.inspect.shelf.title"),
            Component.literal(filled + "/" + com.example.mod_template.alchemy.ShelfBlockEntity.NOOKS),
            ForgeUi.COL_GOLD, filled > 0 ? ForgeUi.COL_GREEN : ForgeUi.COL_CREAM);
        card.theme = ForgeUi.PlaqueTheme.IRON_BRASS;
        if (!at.isEmpty()) {
            var quality = com.example.mod_template.client.render.ShelfRenderer.quality(at);
            Integer color = quality == null ? null : quality.getColor();
            card.rows.add(new Row(trimName(at.getHoverName(), 24), Component.literal("×" + at.getCount()),
                color == null ? ForgeUi.COL_CREAM : 0xFF000000 | color, ForgeUi.COL_GOLD));
        }
        boolean fits = com.example.mod_template.alchemy.ShelfBlockEntity.fits(mc.level, held);
        card.accent = fits || held.isEmpty() && !at.isEmpty() ? ForgeUi.COL_GREEN : 0;
        String does = held.isEmpty() ? mc.player.isShiftKeyDown() || at.isEmpty() ? "tidy" : "take" : fits ? "put" : "wrong";
        card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.shelf." + does),
            does.equals("wrong") || does.equals("tidy") && !mc.player.isShiftKeyDown() ? ForgeUi.COL_MUTED : ForgeUi.COL_GREEN));
        return card;
    }

    // ---------------------------------------------------------------- drying rack

    private static Card inspectDryingRack(DryingRackBlockEntity rack, BlockHitResult hit, ItemStack held, int ticks) {
        int filled = 0;
        int anyCurled = -1;
        for (int i = 0; i < DryingRackBlockEntity.HOOKS; i++) {
            if (!rack.stack(i).isEmpty()) {
                filled++;
                if (rack.curled(i)) {
                    anyCurled = i;
                }
            }
        }
        int hook = rack.hookAt(hit.getLocation());
        ItemStack target = rack.stack(hook);
        if (target.isEmpty() && anyCurled >= 0) {
            hook = anyCurled;
            target = rack.stack(hook);
        }
        ItemStack icon = target.isEmpty() ? new ItemStack(GatherContent.DRYING_RACK_ITEM) : target.copyWithCount(1);
        Card card = new Card(icon,
            Component.translatable("hud.mod_template.inspect.drying_rack.title"),
            Component.literal(filled + "/" + DryingRackBlockEntity.HOOKS),
            ForgeUi.COL_GOLD, filled > 0 ? ForgeUi.COL_GREEN : ForgeUi.COL_CREAM);
        card.theme = ForgeUi.PlaqueTheme.IRON_BRASS;

        if (!target.isEmpty()) {
            boolean curled = rack.curled(hook);
            boolean dried = rack.dried(hook);
            float prog = rack.progress(hook);
            int pct = dried ? 100 : Math.round(prog * 100);
            int barCol = dried ? ForgeUi.COL_GREEN : curled ? ForgeUi.COL_GOLD : 0xFF7AD07A;
            card.rows.add(new Row(
                trimName(target.getHoverName(), 24),
                Component.literal(pct + "%"),
                ForgeUi.COL_CREAM, dried ? ForgeUi.COL_GREEN : ForgeUi.COL_GOLD,
                new Progress(dried ? 1f : prog, barCol)));
            if (curled) {
                card.accent = ticks / 4 % 2 == 0 ? 0xFFFFE060 : ForgeUi.COL_WARN;
                card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.drying_rack.turn_now"), card.accent));
            } else if (dried) {
                card.accent = ForgeUi.COL_GREEN;
                card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.drying_rack.take"), ForgeUi.COL_GREEN));
            } else {
                card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.drying_rack.drying"), ForgeUi.COL_MUTED));
            }
        } else {
            boolean dryable = DryingRackBlockEntity.dryable(held);
            card.accent = dryable ? ForgeUi.COL_GREEN : 0;
            card.rows.add(new Row(Component.translatable(dryable
                ? "hud.mod_template.inspect.drying_rack.hang_ready"
                : "hud.mod_template.inspect.drying_rack.empty"),
                dryable ? ForgeUi.COL_GREEN : ForgeUi.COL_MUTED));
        }
        return card;
    }

    // ---------------------------------------------------------------- tended farmland

    @Nullable
    private static Card inspectCrop(Level level, BlockPos pos, BlockState state) {
        boolean isStem = FarmerRules.isStem(state);
        Block lookupBlock = state.getBlock();
        BlockState lookupState = state;
        if (isStem) {
            if (state.is(net.minecraft.world.level.block.Blocks.MELON_STEM)
                || state.is(net.minecraft.world.level.block.Blocks.ATTACHED_MELON_STEM)) {
                lookupBlock = net.minecraft.world.level.block.Blocks.MELON;
                lookupState = lookupBlock.defaultBlockState();
            } else if (state.is(net.minecraft.world.level.block.Blocks.PUMPKIN_STEM)
                || state.is(net.minecraft.world.level.block.Blocks.ATTACHED_PUMPKIN_STEM)) {
                lookupBlock = net.minecraft.world.level.block.Blocks.PUMPKIN;
                lookupState = lookupBlock.defaultBlockState();
            }
        }
        CropCatalog.CropInfo crop = CropCatalog.identify(lookupState);
        int required = Unlocks.CLIENT.cropLevel(lookupBlock);
        // On a dedicated server, only the server has loot tables for some modded bushes.
        if (!isStem && crop == null && required < 0) {
            return null;
        }
        BlockPos root = CropCatalog.plantRoot(level, pos, state);
        if (!isStem && crop != null && crop.kind() == CropCatalog.Kind.FRUIT) {
            root = FarmerRules.stemOf(level, pos);
            if (root == null) {
                return null;
            }
        }
        boolean ripe = state.getBlock() instanceof net.minecraft.world.level.block.AttachedStemBlock || CropCatalog.isRipe(state);
        String age = CropCatalog.ageText(state);
        Component badge = Component.translatable(ripe ? "hud.mod_template.crop.ripe" : "hud.mod_template.crop.growing");
        if (!ripe && age.contains("/")) {
            badge = badge.copy().append(" " + age);
        }
        ItemStack icon = isStem ? stemSeedIcon(level, pos, state) : new ItemStack(state.getBlock());
        if (icon.isEmpty()) {
            icon = new ItemStack(net.minecraft.world.item.Items.WHEAT_SEEDS);
        }
        Card card = new Card(icon, trimName(state.getBlock().getName(), 24), badge, 0xFFB7E88D, ripe ? ForgeUi.COL_GREEN : ForgeUi.COL_GOLD);
        BlockState soil = level.getBlockState(root.below());
        int fertility = soil.hasProperty(TendedFarmlandBlock.FERTILITY) ? soil.getValue(TendedFarmlandBlock.FERTILITY) : -1;
        int moisture = soil.hasProperty(FarmBlock.MOISTURE) ? soil.getValue(FarmBlock.MOISTURE) : -1;
        int light = level.getRawBrightness(pos, 0);
        boolean needsLight = !ripe && (state.getBlock() instanceof net.minecraft.world.level.block.CropBlock
            || state.getBlock() instanceof net.minecraft.world.level.block.StemBlock) && light < 9;
        Row soilRow = new Row(Component.translatable("hud.mod_template.crop.soil",
            fertility < 0 ? "-" : fertility + "/3", moisture < 0 ? "-" : moisture + "/7"),
            Component.translatable("hud.mod_template.crop.light", light), moisture == 0 ? ForgeUi.COL_WARN : ForgeUi.COL_CREAM,
            needsLight ? ForgeUi.COL_WARN : ForgeUi.COL_GOLD);
        int seed = SeedSelection.quality(level, root);
        boolean boosted = BonemealMarks.isMarked(level, root) || (!pos.equals(root) && BonemealMarks.isMarked(level, pos));
        int cap = FarmerRules.materialCap(fertility, boosted, seed);
        int farmer = ProfessionProgress.levelIn(Profession.FARMER);
        if (required < 0) {
            required = crop != null ? CropCatalog.knowledgeLevel(crop.tier()) : CropCatalog.knowledgeLevel(CropCatalog.MIN_TIER);
        }
        var line = SeedBreeding.at(level, root);
        if (line != null) {
            required = Math.max(required, Math.max(line.level(),com.example.mod_template.farmer.SeedGenome.gradeLevel(seed)));
            if (line.singleUse()) {
                card.rows.add(new Row(SeedBreeding.text("single"), ForgeUi.COL_WARN));
                return card;
            }
            if (line.stable()) { // what it bears; a variety still being fixed shows how far it is
                int more = line.crops().size() - 2;
                Component right = line.crops().size() < 2 ? Component.empty()
                    : trimName(GraftCrops.fruit(line.crops().get(1)).getHoverName(), 16).copy().append(more > 0 ? " +" + more : "");
                card.rows.add(new Row(trimName(GraftCrops.fruit(line.crops().getFirst()).getHoverName(), 16), right,
                    ForgeUi.COL_GREEN, ForgeUi.COL_GREEN));
            } else {
                card.rows.add(new Row(Component.translatable("hud.mod_template.graft.traits", Integer.bitCount(line.traits())),
                    Component.translatable("hud.mod_template.graft.progress", line.generation(), line.target()),
                    ForgeUi.COL_CREAM, ForgeUi.COL_GOLD,
                    new Progress((float) line.generation() / line.target(), ForgeUi.COL_GREEN)));
            }
        }
        card.rows.add(soilRow);
        Component variety = seed > 0 ? SeedSelection.variety(level, root).title().copy().append(" " + "★".repeat(seed))
            : Component.translatable("hud.mod_template.crop.plain");
        if (line == null || (line.stable() && farmer >= required && !boosted)) { // else the line below says what matters
            card.rows.add(new Row(variety, farmer < required ? Component.translatable("hud.mod_template.crop.level", required)
                : Component.translatable("hud.mod_template.crop.cap", "★".repeat(cap)), ForgeUi.COL_CREAM,
                farmer < required ? ForgeUi.COL_WARN : ForgeUi.COL_GREEN));
        }
        if (farmer < 0) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.crop.join"), ForgeUi.COL_WARN));
        } else if (farmer < required) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.crop.locked_need", farmer, required), ForgeUi.COL_WARN));
        } else if (!ripe && line == null) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.crop.not_ripe"), ForgeUi.COL_CREAM));
        } else if (line != null && !line.stable()) {
            boolean neighbour = line.has(com.example.mod_template.farmer.SeedGenome.NEIGHBOUR)
                && SeedBreeding.hasNeighbour(level,root,line);
            String problem = SeedBreeding.careProblem(line,fertility,boosted,neighbour);
            card.rows.add(new Row(SeedBreeding.text(problem == null ? (ripe ? "ok" : "wait") : problem),
                problem == null ? (ripe ? ForgeUi.COL_GREEN : ForgeUi.COL_CREAM) : ForgeUi.COL_WARN));
        } else if (boosted) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.crop.boosted"), ForgeUi.COL_WARN));
        } else if (fertility >= 0 && fertility < 3 && cap < seed && card.rows.size() < 3) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.crop.feed"), ForgeUi.COL_GOLD));
        } else if (line == null && seed < 4 && SeedSelection.plantable(icon)) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.crop.select"), ForgeUi.COL_MUTED));
        }
        return card;
    }

    private static ItemStack stemSeedIcon(Level level, BlockPos pos, BlockState state) {
        if (state.is(net.minecraft.world.level.block.Blocks.MELON_STEM)
            || state.is(net.minecraft.world.level.block.Blocks.ATTACHED_MELON_STEM)) {
            return new ItemStack(Items.MELON_SEEDS);
        }
        if (state.is(net.minecraft.world.level.block.Blocks.PUMPKIN_STEM)
            || state.is(net.minecraft.world.level.block.Blocks.ATTACHED_PUMPKIN_STEM)) {
            return new ItemStack(Items.PUMPKIN_SEEDS);
        }
        ItemStack pick = state.getBlock().getCloneItemStack(level, pos, state);
        return pick.isEmpty() ? new ItemStack(Items.MELON_SEEDS) : pick;
    }

    private static Card inspectFarmland(BlockState state, ItemStack held) {
        int fert = state.getValue(TendedFarmlandBlock.FERTILITY);
        int moist = state.getValue(TendedFarmlandBlock.MOISTURE);
        float mult = TendedFarmlandBlock.growthMultiplier(state);
        boolean wet = moist > 0;
        Card card = new Card(new ItemStack(com.example.mod_template.farmer.FarmerContent.TENDED_FARMLAND),
            Component.translatable("hud.mod_template.inspect.farmland.title"),
            Component.literal("×" + String.format(Locale.ROOT, "%.2f", mult)),
            0xFF8CE07A, fert >= 2 ? ForgeUi.COL_GREEN : ForgeUi.COL_GOLD);
        card.theme = ForgeUi.PlaqueTheme.IRON_BRASS;
        card.rows.add(new Row(
            TendedFarmlandBlock.fertilityName(fert),
            fert >= 3 ? ForgeUi.COL_GREEN : fert >= 1 ? ForgeUi.COL_GOLD : ForgeUi.COL_RED,
            new Pips(TendedFarmlandBlock.MAX_FERTILITY, fert, 0xFF66D86E, 0xFFA4F8A4)));
        card.rows.add(new Row(
            Component.translatable(wet ? "hud.mod_template.inspect.farmland.wet" : "hud.mod_template.inspect.farmland.dry"),
            fert < TendedFarmlandBlock.MAX_FERTILITY
                ? Component.translatable("hud.mod_template.inspect.farmland.add_humus")
                : Component.translatable("hud.mod_template.inspect.farmland.max"),
            wet ? ForgeUi.COL_CYAN : ForgeUi.COL_WARN,
            held.is(com.example.mod_template.farmer.FarmerContent.HUMUS) && fert < TendedFarmlandBlock.MAX_FERTILITY ? ForgeUi.COL_GREEN : ForgeUi.COL_MUTED));
        return card;
    }

    // ---------------------------------------------------------------- miner crucible smelter

    private static Card inspectCrucible(CrucibleSmelterBlockEntity be, ItemStack held, int ticks) {
        ItemStack ore = be.oreStack();
        boolean molten = be.isMolten();
        int fuel = be.fuelTicks();
        float meltFrac = be.meltFraction();
        float fuelFrac = Mth.clamp(fuel / (float) CrucibleSmelterBlockEntity.MAX_FUEL, 0f, 1f);

        ItemStack icon = !ore.isEmpty() ? ore.copyWithCount(1) : new ItemStack(ModItems.CRUCIBLE_SMELTER);
        Component badge = molten
            ? Component.translatable("hud.mod_template.inspect.crucible.ready_badge")
            : !ore.isEmpty()
                ? Component.literal(ore.getCount() + "/" + CrucibleSmelterBlockEntity.MAX_BATCH)
                : Component.translatable("hud.mod_template.inspect.crucible.empty_badge");
        int badgeCol = molten ? ForgeUi.COL_GOLD : !ore.isEmpty() ? ForgeUi.COL_CYAN : ForgeUi.COL_MUTED;
        int accentCol = molten ? ForgeUi.COL_GOLD : (fuel > 0 ? 0xFFFF8838 : ForgeUi.COL_MUTED);

        Card card = new Card(icon, Component.translatable("block.mod_template.crucible_smelter"),
            badge, ForgeUi.COL_GOLD, badgeCol);
        card.theme = molten || fuel > 0 ? ForgeUi.PlaqueTheme.BLAZE_EMBER : ForgeUi.PlaqueTheme.IRON_BRASS;
        card.accent = accentCol;

        if (!ore.isEmpty()) {
            OreQuality q = OreQuality.read(ore);
            String stars = OreQuality.has(ore) ? "★".repeat(q.level() + 1) + " " : "";
            Component oreLine = Component.literal(stars + ore.getCount() + "× ").append(trimName(ore.getHoverName(), 18));
            int qCol = OreQuality.has(ore) && q.color().getColor() != null
                ? (0xFF000000 | q.color().getColor()) : ForgeUi.COL_CREAM;
            int pct = Math.round(meltFrac * 100f);
            card.rows.add(new Row(oreLine, Component.literal(pct + "%"), qCol,
                molten ? ForgeUi.COL_GOLD : ForgeUi.COL_CYAN,
                new Progress(meltFrac, 0xFF000000 | (be.moltenColorRgb() & 0xFFFFFF))));
        }

        int fuelSec = Math.max(0, fuel / 20);
        card.rows.add(new Row(
            Component.translatable("hud.mod_template.inspect.crucible.fuel"),
            fuel > 0 ? Component.literal(fuelSec + "s") : Component.translatable("hud.mod_template.inspect.crucible.no_fuel"),
            ForgeUi.COL_MUTED, fuel > 0 ? ForgeUi.COL_WARN : ForgeUi.COL_RED,
            new Progress(fuelFrac, fuel > 0 ? 0xFFFF7828 : 0xFF4A3830)));

        int minerLvl = ProfessionProgress.levelIn(Profession.MINER);
        var activeRec = !ore.isEmpty() ? CrucibleRecipes.forRaw(ore) : CrucibleRecipes.forRaw(held);
        int reqLvl = activeRec != null ? activeRec.numbers().level() : 0;
        if (minerLvl < reqLvl && !molten) {
            card.rows.add(new Row(
                minerLvl < 0 ? Component.translatable("hud.mod_template.inspect.crucible.join")
                    : Component.translatable("hud.mod_template.inspect.crucible.need_level", minerLvl, reqLvl),
                ForgeUi.COL_RED));
        } else if (molten) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.crucible.cue_pour"),
                ticks / 6 % 2 == 0 ? ForgeUi.COL_GOLD : 0xFFFFFFFF));
        } else if (ore.isEmpty()) {
            boolean holdingOre = CrucibleRecipes.forRaw(held) != null;
            boolean holdingFuel = CrucibleRecipes.fuelTicks(held) > 0;
            String cueKey = fuel <= 0 && !holdingFuel ? "hud.mod_template.inspect.crucible.cue_add_fuel_ore"
                : "hud.mod_template.inspect.crucible.cue_add_ore";
            card.rows.add(new Row(Component.translatable(cueKey),
                (holdingOre || holdingFuel) ? ForgeUi.COL_GREEN : ForgeUi.COL_CREAM));
        } else if (fuel <= 0) {
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.crucible.cue_add_fuel"),
                CrucibleRecipes.fuelTicks(held) > 0 ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN));
        } else {
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.crucible.cue_stoke"),
                ForgeUi.COL_CREAM));
        }
        return card;
    }

    // ---------------------------------------------------------------- wild cave crystal

    private static Card inspectCrystal(Minecraft mc, net.minecraft.world.level.Level level, BlockPos pos, BlockState state, RpgCrystalBlock crystal, ItemStack held) {
        RpgOreTier tier = crystal.getTier();
        int sz = state.getValue(RpgCrystalBlock.SIZE);
        int reqLvl = Mining.level(tier, false);
        int myLvl = Math.max(0, ProfessionProgress.levelIn(Profession.MINER));
        boolean creative = mc.player != null && mc.player.getAbilities().instabuild;
        boolean unlocked = creative || myLvl >= reqLvl;
        boolean hasPick = held.is(ItemTags.PICKAXES);
        int reqPick = tier.requiredPickaxeLevel();
        boolean pickStrong = creative || (hasPick && RpgOreBlockEntity.getPickaxeLevel(held) >= reqPick);

        ItemStack icon = new ItemStack(ModItems.crystalFor(tier));
        Component badge = reqLvl <= 0
            ? Component.translatable("hud.mod_template.inspect.node.any_lvl")
            : Component.translatable("hud.mod_template.inspect.node.miner_lvl", reqLvl);
        Card card = new Card(icon, trimName(crystal.getName(), 24), badge,
            0xFF000000 | RpgCrystalBlock.tierColorRgb(tier), unlocked ? ForgeUi.COL_GREEN : ForgeUi.COL_RED);
        card.theme = ForgeUi.PlaqueTheme.forTier(Math.min(5, tier.ordinal() + 1));

        Component pickLabel = Component.translatable("hud.mod_template.inspect.ore.pick_" + Mth.clamp(reqPick, 0, 4));
        Component sizeLabel = Component.translatable("hud.mod_template.inspect.crystal.size_" + Mth.clamp(sz, 1, 3));
        card.rows.add(new Row(pickLabel, sizeLabel,
            pickStrong ? ForgeUi.COL_CREAM : (hasPick ? ForgeUi.COL_RED : ForgeUi.COL_WARN),
            ForgeUi.COL_CYAN));

        var be = level.getBlockEntity(pos) instanceof com.example.mod_template.mining.crystal.RpgCrystalBlockEntity cbe ? cbe : null;
        if (!unlocked) {
            card.accent = ForgeUi.COL_RED;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.node.locked_miner", reqLvl), ForgeUi.COL_RED));
        } else if (!hasPick) {
            card.accent = ForgeUi.COL_WARN;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.ore.need_pick"), ForgeUi.COL_WARN));
        } else if (!pickStrong) {
            card.accent = ForgeUi.COL_RED;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.ore.pick_too_weak"), ForgeUi.COL_RED));
        } else if (be != null && be.isLegendPending()) {
            card.accent = ForgeUi.COL_GOLD;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.ore.legend_seal",
                be.legendStrikesDone(), Math.max(1, be.legendStrikesTotal())), ForgeUi.COL_GOLD));
        } else if (be != null && be.isActive()) {
            card.accent = be.misses() > 0 ? ForgeUi.COL_WARN : ForgeUi.COL_GREEN;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.crystal.progress",
                be.strikesDone(), be.totalStrikesRequired()), card.accent));
        } else {
            card.accent = ForgeUi.COL_GREEN;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.crystal.how"), ForgeUi.COL_GREEN));
        }
        return card;
    }

    // ---------------------------------------------------------------- wild ore vein

    private static Card inspectOre(Minecraft mc, Level level, BlockPos pos, BlockState state, RpgOreBlock ore,
                                   net.minecraft.core.Direction hitFace, ItemStack held, int ticks) {
        RpgOreTier tier = ore.getTier();
        boolean eternal = ore.isRegenerating();
        boolean depleted = state.hasProperty(RpgOreBlock.DEPLETED) && state.getValue(RpgOreBlock.DEPLETED);
        int reqLvl = Mining.level(tier, eternal);
        int myLvl = Math.max(0, ProfessionProgress.levelIn(Profession.MINER));
        boolean creative = mc.player != null && mc.player.getAbilities().instabuild;
        boolean unlocked = creative || myLvl >= reqLvl;
        boolean hasPick = held.is(ItemTags.PICKAXES);
        int reqPick = tier.requiredPickaxeLevel();
        boolean pickStrong = creative || (hasPick && RpgOreBlockEntity.getPickaxeLevel(held) >= reqPick);

        // Resolve live vein controller state (regen timer, vein size, active strikes, Seal of Legend!)
        RpgOreBlockEntity.VeinState vs = null;
        int veinNodes = 1;
        if (!ore.isSingleNode() && level.getBlockEntity(pos) instanceof RpgOreBlockEntity be) {
            net.minecraft.core.Direction face = ore.hasFace(state, hitFace) ? hitFace
                : (be.getActiveFaces().isEmpty() ? hitFace : be.getActiveFaces().get(0));
            VeinCluster cluster = be.getClusterForFace(face);
            if (cluster != null) {
                veinNodes = cluster.nodes().size();
                SurfaceNode ctrl = cluster.controller();
                if (level.getBlockEntity(ctrl.pos()) instanceof RpgOreBlockEntity ctrlBe) {
                    vs = ctrlBe.getStateIfPresent(ctrl.facing());
                }
            }
        }

        ItemStack icon = new ItemStack(ModItems.rawFor(tier));
        Component title = trimName(ore.getName(), 24);
        Component badge = reqLvl <= 0
            ? Component.translatable("hud.mod_template.inspect.node.any_lvl")
            : Component.translatable("hud.mod_template.inspect.node.miner_lvl", reqLvl);
        Card card = new Card(icon, title, badge,
            tier.chatColor().getColor() != null ? (0xFF000000 | tier.chatColor().getColor()) : ForgeUi.COL_GOLD,
            unlocked ? ForgeUi.COL_GREEN : ForgeUi.COL_RED);
        card.theme = ForgeUi.PlaqueTheme.forTier(Math.min(5, tier.ordinal() + 1));

        // Pickaxe tier + vein size info line
        Component pickLabel = Component.translatable("hud.mod_template.inspect.ore.pick_" + Mth.clamp(reqPick, 0, 4));
        Component sizeLabel = ore.isSingleNode()
            ? Component.translatable("hud.mod_template.inspect.ore.boulder")
            : Component.translatable("hud.mod_template.inspect.ore.vein_size", veinNodes);
        card.rows.add(new Row(pickLabel, sizeLabel,
            pickStrong ? ForgeUi.COL_CREAM : (hasPick ? ForgeUi.COL_RED : ForgeUi.COL_WARN),
            ForgeUi.COL_MUTED));

        if (depleted || (vs != null && vs.isOnCooldown())) {
            card.accent = ForgeUi.COL_MUTED;
            int sec = vs != null && vs.respawnTicks > 0 ? Math.max(1, (vs.respawnTicks + 19) / 20) : 0;
            Component regen = sec > 0
                ? Component.translatable("hud.mod_template.inspect.ore.regrowing_sec", sec)
                : Component.translatable("hud.mod_template.inspect.node.regrowing");
            card.rows.add(new Row(regen, ForgeUi.COL_MUTED));
        } else if (!unlocked) {
            card.accent = ForgeUi.COL_RED;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.node.locked_miner", reqLvl), ForgeUi.COL_RED));
        } else if (!hasPick) {
            card.accent = ForgeUi.COL_WARN;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.ore.need_pick"), ForgeUi.COL_WARN));
        } else if (!pickStrong) {
            card.accent = ForgeUi.COL_RED;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.ore.pick_too_weak"), ForgeUi.COL_RED));
        } else if (vs != null && vs.active && vs.legendPending) {
            card.theme = ForgeUi.PlaqueTheme.CRIMSON_DRAGON;
            card.accent = ForgeUi.COL_GOLD;
            card.rows.add(new Row(
                Component.translatable("hud.mod_template.inspect.ore.legend_seal",
                    vs.legendStrikesDone, Math.max(1, vs.legendStrikesTotal)),
                ticks / 4 % 2 == 0 ? ForgeUi.COL_GOLD : 0xFFFFFFFF));
        } else if (vs != null && vs.active) {
            card.accent = ForgeUi.COL_CYAN;
            card.rows.add(new Row(
                Component.translatable("hud.mod_template.inspect.ore.active_hits", vs.totalStrikesLanded),
                Component.translatable("hud.mod_template.inspect.ore.active_misses", vs.misses),
                ForgeUi.COL_GREEN, vs.misses > 0 ? ForgeUi.COL_WARN : ForgeUi.COL_MUTED));
        } else {
            card.accent = ForgeUi.COL_GREEN;
            card.rows.add(new Row(Component.translatable(ore.isSingleNode()
                ? "hud.mod_template.inspect.ore.how_boulder" : "hud.mod_template.inspect.ore.how_vein"), ForgeUi.COL_GREEN));
        }
        return card;
    }

    // ---------------------------------------------------------------- wild gatherable plant

    @Nullable
    private static Card inspectGatherNode(Minecraft mc, Level level, BlockPos pos, BlockState state, ItemStack held) {
        Block block = state.getBlock();
        GatherKind kind = null;
        int tier = 0;
        boolean regrowing = false;
        if (block instanceof RpgHerbBlock hb) {
            kind = GatherKind.HERB;
            tier = hb.getTier().ordinal();
            regrowing = state.getValue(RpgHerbBlock.STAGE) < 2
                || (level.getBlockEntity(pos) instanceof RpgHerbBlockEntity hbe && hbe.isRegrowing());
        } else if (block instanceof RpgMossBlock mb) {
            kind = GatherKind.MOSS;
            tier = mb.getTier().ordinal();
        } else if (block instanceof RpgLilyBlock lb) {
            kind = GatherKind.LILY;
            tier = lb.getTier().ordinal();
            regrowing = level.getBlockEntity(pos) instanceof RpgLilyBlockEntity lbe && lbe.isOnCooldown();
        } else if (block instanceof RpgReedBlock rb) {
            kind = GatherKind.REED;
            tier = rb.getTier().ordinal();
            regrowing = state.getValue(RpgReedBlock.DEPLETED)
                || (level.getBlockEntity(pos) instanceof RpgReedBlockEntity rbe && rbe.isOnCooldown());
        } else if (block instanceof RpgResinBlock sb) {
            kind = GatherKind.RESIN;
            tier = sb.getTier().ordinal();
            regrowing = state.getValue(RpgResinBlock.DEPLETED)
                || (level.getBlockEntity(pos) instanceof RpgResinBlockEntity sbe && sbe.isOnCooldown());
        } else if (block instanceof RpgBambooBlock bb) {
            kind = GatherKind.BAMBOO;
            tier = bb.getTier().ordinal();
            regrowing = level.getBlockEntity(pos) instanceof RpgBambooBlockEntity bbe && bbe.isOnCooldown();
        } else if (block instanceof RpgVitalityBushBlock && level.getBlockEntity(pos) instanceof RpgVitalityBushBlockEntity vbe) {
            kind = GatherKind.VITALITY;
            tier = vbe.getTier().ordinal();
            regrowing = vbe.isRegrowing();
        }
        if (kind == null) {
            return null;
        }
        Item drop = kind.drop(tier);
        ItemStack icon = drop != null ? new ItemStack(drop) : new ItemStack(block);
        int reqLvl = kind.level(tier);
        int myLvl = Math.max(0, ProfessionProgress.levelIn(Profession.GATHERER));
        boolean creative = mc.player != null && mc.player.getAbilities().instabuild;
        boolean unlocked = creative || myLvl >= reqLvl;
        boolean rightTool = kind.tool().matches(held);
        Component toolName = Component.translatable("gather.mod_template.tool." + kind.tool().id());

        Component badge = reqLvl <= 0
            ? Component.translatable("hud.mod_template.inspect.node.any_lvl")
            : Component.translatable("hud.mod_template.inspect.node.gather_lvl", reqLvl);
        Card card = new Card(icon, trimName(block.getName(), 24), badge,
            0xFF9EE888, unlocked ? ForgeUi.COL_GREEN : ForgeUi.COL_RED);
        card.theme = ForgeUi.PlaqueTheme.IRON_BRASS;

        if (regrowing) {
            card.accent = ForgeUi.COL_MUTED;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.node.regrowing"), ForgeUi.COL_MUTED));
        } else if (!unlocked) {
            card.accent = ForgeUi.COL_RED;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.node.locked_gather", reqLvl), ForgeUi.COL_RED));
        } else if (!rightTool) {
            card.accent = ForgeUi.COL_WARN;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.gather.need_tool", toolName), ForgeUi.COL_WARN));
        } else {
            card.accent = ForgeUi.COL_GREEN;
            card.rows.add(new Row(Component.translatable("hud.mod_template.inspect.gather.how"), ForgeUi.COL_GREEN));
        }
        return card;
    }

    // ---------------------------------------------------------------- drawing

    private static void drawCard(GuiGraphics g, Font font, Card card, @Nullable Component emiHint) {
        int[] size = measure(font, card, emiHint, false, true);
        int w = Math.min(size[0], Math.max(210, g.guiWidth() - 20));
        int x0 = g.guiWidth() / 2 - w / 2;
        drawAt(g, font, card, emiHint, x0, com.example.mod_template.client.inspect.InspectEmbed.top(), w, size[1], false, true);
    }

    /**
     * The card's size: {w, h}. Embedded (inside Jade's tooltip) it has no plaque, socket or margins of its own, and
     * the title only when it is not the block's own name, which the tooltip already shows.
     */
    private static int[] measure(Font font, Card card, @Nullable Component emiHint, boolean embedded, boolean title) {
        int padX = embedded ? 0 : 7;
        int badgeW = card.badge.getString().isEmpty() ? 0 : font.width(card.badge) + (embedded ? 10 : 14);
        int headerW = (embedded ? 0 : 22) + (title ? font.width(card.title) : 0) + badgeW + padX * 2;
        int w = Math.max(embedded ? 140 : 210, headerW);
        for (Row r : card.rows) {
            int lw = font.width(r.left());
            int rw = r.right().getString().isEmpty() ? 0 : font.width(r.right()) + 12;
            int pipW = r.pips() != null ? (r.pips().total() * 14 + 14) : 0;
            w = Math.max(w, lw + Math.max(rw, pipW) + padX * 2);
        }
        if (emiHint != null) {
            w = Math.max(w, font.width(emiHint) + padX * 2);
        }
        int h = embedded ? (title || badgeW > 0 ? 14 : 0) : 27;
        for (Row r : card.rows) {
            h += r.bar() != null ? 19 : 12;
        }
        if (emiHint != null) {
            h += 14;
        }
        h += embedded ? -2 : 3;
        return new int[]{w, h};
    }

    private static void drawAt(GuiGraphics g, Font font, Card card, @Nullable Component emiHint,
                               int x0, int y0, int w, int totalH, boolean embedded, boolean title) {
        int padX = embedded ? 0 : 7;
        int y;
        if (embedded) {
            boolean badge = !card.badge.getString().isEmpty();
            if (title) {
                g.drawString(font, card.title, x0, y0 + 1, card.titleCol, true);
            }
            if (badge) {
                int bw = font.width(card.badge);
                g.drawString(font, card.badge, title ? x0 + w - bw : x0, y0 + 1, card.badgeCol, true);
            }
            y = y0;
            if (title || badge) {
                g.fill(x0, y0 + 11, x0 + w, y0 + 12, 0x40FFFFFF);
                y += 14;
            }
        } else {
            ForgeUi.drawPlaque(g, x0, y0, w, totalH, card.theme, card.accent);
            ForgeUi.drawItemSocket(g, x0 + 6, y0 + 5, card.icon, card.theme);
            g.drawString(font, card.title, x0 + 28, y0 + 9, card.titleCol, true);
            if (!card.badge.getString().isEmpty()) {
                int bw = font.width(card.badge);
                g.drawString(font, card.badge, x0 + w - padX - bw, y0 + 9, card.badgeCol, true);
            }
            y = y0 + 25;
            ForgeUi.drawDivider(g, x0 + 5, y, w - 10, card.theme);
            y += 3;
        }

        for (Row r : card.rows) {
            g.drawString(font, r.left(), x0 + padX, y, r.leftCol(), true);
            if (!r.right().getString().isEmpty()) {
                int rw = font.width(r.right());
                g.drawString(font, r.right(), x0 + w - padX - rw, y, r.rightCol(), true);
            } else if (r.pips() != null) {
                Pips p = r.pips();
                int pipW = 10;
                int gap = 4;
                int totalPipW = p.total() * pipW + (p.total() - 1) * gap;
                ForgeUi.drawPips(g, x0 + w - padX - totalPipW, y + 2, p.total(), p.filled(),
                    p.filledCol(), p.activeCol(), 0xFF3A2E24, pipW, 5, gap);
            }
            if (r.bar() != null) {
                Progress p = r.bar();
                int bx = x0 + padX;
                int bw = w - padX * 2;
                int by = y + 11;
                g.fill(bx - 1, by - 1, bx + bw + 1, by + 5, 0xCC120B08);
                g.fill(bx, by, bx + bw, by + 4, 0xFF221A14);
                int fw = Math.round(bw * Mth.clamp(p.frac(), 0f, 1f));
                if (fw > 0) {
                    g.fill(bx, by, bx + fw, by + 4, p.col());
                    g.fill(bx, by, bx + fw, by + 1, 0x48FFFFFF);
                }
                y += 19;
            } else {
                y += 12;
            }
        }
        if (emiHint != null) {
            ForgeUi.drawDivider(g, x0 + 5, y, w - 10, card.theme);
            g.drawString(font, emiHint, x0 + padX, y + 3, 0xFFDAB464, false);
        }
    }

    private static Component trimName(Component name, int maxChars) {
        String s = name.getString();
        if (s.length() <= maxChars) {
            return name;
        }
        return Component.literal(s.substring(0, Math.max(4, maxChars - 1)) + "…");
    }
}
