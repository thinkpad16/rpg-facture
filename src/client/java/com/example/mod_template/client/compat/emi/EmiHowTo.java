package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.Alchemy;
import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.AlembicBlockEntity;
import com.example.mod_template.alchemy.PotionGrade;
import com.example.mod_template.alchemy.brew.BrewBase;
import com.example.mod_template.cook.CookBonus;
import com.example.mod_template.cook.CookRules;
import com.example.mod_template.cook.CookSeal;
import com.example.mod_template.cook.Seasoning;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.gather.DryingRackBlockEntity;
import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.jeweler.JewelerContent;
import com.example.mod_template.jeweler.JewelerWork;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionTrees;
import com.example.mod_template.registry.ModBlocks;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.ledok.potions_ld.compat.emi.PotionsLdEmiPlugin;
import net.ledok.potions_ld.registry.BlockRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

/**
 * Cards for the work that is no recipe: concentrates and the Elixir of Eternity in the alembic, an essence in a brew, a
 * gem socket, a dish's stars and its Seal, a dish seasoned with dried plants. Each shows what goes in, where and what
 * comes out, then the steps with the levels they need.
 */
final class EmiHowTo implements EmiRecipe {

    static final String ALEMBIC = "/alembic/concentrate";
    static final String SOCKET = "/gem_socket";
    static final String DISH = "/dish/stars";

    private static final EmiRecipeCategory ALEMBIC_CATEGORY = category("alembic", AlchemyContent.ALEMBIC.asItem());
    private static final EmiRecipeCategory ETHER_CATEGORY = category("ether", com.example.mod_template.alchemy.ether.EtherContent.LAMP);
    static final EmiRecipeCategory SOCKET_CATEGORY = category("gem_socket", JewelerContent.GEM_SOCKET);
    static final EmiRecipeCategory DISH_CATEGORY = category("dish", Items.RABBIT_STEW);
    private static final int WIDTH = 264;
    private static final int LINE = 14;

    private final EmiRecipeCategory category;
    private final ResourceLocation id;
    private final String key;
    private final int color;
    private final List<EmiIngredient> in;
    private final EmiStack station;
    private final EmiStack out;
    private final List<Component> lines;
    /** The stop of the plant ribbon under the steps, or -1 for none. */
    private final int chain;

    private EmiHowTo(EmiRecipeCategory category, String path, String key, int color, List<EmiIngredient> in, EmiStack station,
                     EmiStack out, int chain, Object[]... args) {
        this.category = category;
        this.id = ModTemplate.id(path);
        this.key = "emi.mod_template.howto." + key + ".";
        this.color = color;
        this.in = in;
        this.station = station;
        this.out = out;
        this.chain = chain;
        this.lines = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            lines.add(Component.translatable(this.key + (i + 1), args[i]));
        }
    }

    private static EmiRecipeCategory category(String id, Item icon) {
        return new EmiRecipeCategory(ModTemplate.id(id), EmiStack.of(icon));
    }

    static void register(EmiRegistry registry) {
        Object[] none = {};
        // the alembic
        registry.addCategory(ALEMBIC_CATEGORY);
        EmiStack alembic = EmiStack.of(AlchemyContent.ALEMBIC);
        registry.addWorkstation(ALEMBIC_CATEGORY, alembic);
        ItemStack clear = potion(Potions.SWIFTNESS, 2);
        ItemStack strong = clear.copyWithCount(1);
        Alchemy.rewrite(strong, 1f, 1);
        PotionGrade.flag(strong, PotionGrade.CONCENTRATE);
        registry.addRecipe(new EmiHowTo(ALEMBIC_CATEGORY, ALEMBIC, "concentrate", 0xFF97E4FF, List.of(EmiStack.of(clear)), alembic,
            EmiStack.of(strong), EmiChain.DISTILL, new Object[]{level(Profession.ALCHEMIST, "distillation")}, none, none, none));
        ItemStack elixir = new ItemStack(Items.POTION);
        elixir.set(DataComponents.POTION_CONTENTS, new PotionContents(java.util.Optional.empty(), java.util.Optional.of(0xFFD24A), List.of()));
        elixir.set(DataComponents.ITEM_NAME, Component.translatable("item.mod_template.elixir_of_eternity"));
        elixir.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        registry.addRecipe(new EmiHowTo(ALEMBIC_CATEGORY, "/alembic/elixir", "elixir", 0xFFFFD24A,
            List.of(EmiStack.of(potion(Potions.STRENGTH, 1)), EmiStack.of(potion(Potions.REGENERATION, 1)),
                EmiStack.of(potion(Potions.FIRE_RESISTANCE, 1))),
            alembic, EmiStack.of(elixir), -1, new Object[]{level(Profession.ALCHEMIST, "elixir_of_eternity")}, none, none, none));
        ItemStack left = potion(Potions.STRENGTH, 1);
        ItemStack right = potion(Potions.REGENERATION, 1);
        registry.addRecipe(new EmiHowTo(ALEMBIC_CATEGORY, "/alembic/blend", "blend", 0xFFD59BFF, List.of(EmiStack.of(left), EmiStack.of(right)), alembic,
            EmiStack.of(AlembicBlockEntity.blend(left, right, 3)), EmiChain.DISTILL, new Object[]{AlembicBlockEntity.BLEND_LEVEL}, none, none, none));
        // a base instead of water
        List<EmiStack> bases = new ArrayList<>();
        for (BrewBase base : BrewBase.values()) {
            bases.add(EmiStack.of(base.item()));
        }
        ItemStack shared = potion(Potions.STRENGTH, 1);
        BrewBase.write(shared, new BrewBase.Poured(BrewBase.WINE, 3));
        registry.addRecipe(new EmiHowTo(PotionsLdEmiPlugin.ALCHEMY_TABLE, "/base", "base", 0xFFFFB85A,
            List.of(EmiIngredient.of(bases), EmiStack.of(potion(Potions.STRENGTH, 1))), EmiStack.of(BlockRegistry.ALCHEMY_TABLE), EmiStack.of(shared), -1,
            none, none, none, none, none));
        ethers(registry);
        // an essence in a brew
        List<EmiIngredient> essences = new ArrayList<>();
        List<EmiStack> all = new ArrayList<>();
        for (GatherKind kind : GatherKind.values()) {
            for (int t = 0; t < kind.tiers(); t++) {
                Item extra = kind.extra(t);
                if (extra != null && Alchemy.essenceTier(new ItemStack(extra)) >= 0) {
                    all.add(EmiStack.of(extra));
                }
            }
        }
        essences.add(EmiIngredient.of(all));
        essences.add(EmiStack.of(AlchemyContent.powder(GatherKind.HERB)));
        ItemStack longer = potion(Potions.NIGHT_VISION, 1);
        CustomData.update(DataComponents.CUSTOM_DATA, longer, t -> t.putInt(PotionGrade.ESSENCE, Alchemy.essencePercent(3)));
        registry.addRecipe(new EmiHowTo(PotionsLdEmiPlugin.ALCHEMY_TABLE, "/essence", "essence", 0xFFC59BFF, essences,
            EmiStack.of(BlockRegistry.ALCHEMY_TABLE), EmiStack.of(longer), -1, none, none,
            new Object[]{Alchemy.essencePercent(0), Alchemy.essencePercent(1), Alchemy.essencePercent(2), Alchemy.essencePercent(3)}, none));
        // a gem socket, from the ingot to the set stone
        registry.addCategory(SOCKET_CATEGORY);
        EmiStack table = EmiStack.of(ModBlocks.JEWELER_TABLE);
        registry.addWorkstation(SOCKET_CATEGORY, table);
        int[] levels = JewelerWork.socketLevels();
        registry.addRecipe(new EmiHowTo(SOCKET_CATEGORY, SOCKET, "socket", 0xFFE2B8FF, List.of(EmiStack.of(Items.GOLD_INGOT)), table,
            EmiStack.of(JewelerContent.GEM_SOCKET), -1, new Object[]{levels[0]}, none, none, new Object[]{levels[1]}));
        // a dish: its stars, its Seal, its spices
        registry.addCategory(DISH_CATEGORY);
        ItemStack stew = starred(Items.RABBIT_STEW, CropQuality.FOUR_STARS);
        registry.addRecipe(new EmiHowTo(DISH_CATEGORY, DISH, "dish", 0xFFFFD86A,
            List.of(EmiStack.of(starred(Items.CARROT, CropQuality.FOUR_STARS)), EmiStack.of(starred(Items.BAKED_POTATO, CropQuality.FOUR_STARS))),
            EmiStack.of(Items.CRAFTING_TABLE), EmiStack.of(stew), -1, none,
            new Object[]{CookRules.STAR_CAP_LEVEL[3], CookRules.STAR_CAP_LEVEL[4]}, none, new Object[]{CookSeal.PORTION}, none));
        if (FabricLoader.getInstance().isModLoaded("florafare")) {
            List<EmiStack> dried = new ArrayList<>();
            for (GatherKind kind : GatherKind.values()) {
                for (int t = 0; t < kind.tiers(); t++) {
                    if (kind.drop(t) != null && DryingRackBlockEntity.dryable(new ItemStack(kind.drop(t)))) {
                        ItemStack s = new ItemStack(kind.drop(t));
                        CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.putBoolean(DryingRackBlockEntity.DRIED_KEY, true));
                        dried.add(EmiStack.of(s));
                    }
                }
            }
            ItemStack plain = starred(Items.RABBIT_STEW, CropQuality.THREE_STARS);
            ItemStack spiced = plain.copy();
            CookBonus.write(spiced, CookBonus.NONE.withSpices(4));
            int[] p = Seasoning.PERCENT;
            registry.addRecipe(new EmiHowTo(DISH_CATEGORY, "/dish/spices", "spices", 0xFFA6E99C,
                List.of(EmiStack.of(plain), EmiIngredient.of(dried)), EmiStack.EMPTY, EmiStack.of(spiced), -1, none, none,
                new Object[]{p[0], p[1], p[2], p[3]}, new Object[]{Seasoning.PORTIONS}));
        }
    }

    /** Where each ether is caught, and what an elixir is put together from. */
    private static void ethers(EmiRegistry registry) {
        registry.addCategory(ETHER_CATEGORY);
        EmiStack lamp = EmiStack.of(com.example.mod_template.alchemy.ether.EtherContent.LAMP);
        registry.addWorkstation(ETHER_CATEGORY, lamp);
        List<EmiStack> flasks = new ArrayList<>();
        for (var ether : com.example.mod_template.alchemy.ether.Ether.values()) {
            EmiStack flask = EmiStack.of(com.example.mod_template.alchemy.ether.EtherContent.flask(ether));
            flasks.add(flask);
            registry.addRecipe(new EmiHowTo(ETHER_CATEGORY, "/ether/" + ether.id(), "ether", 0xFF000000 | ether.color(),
                List.of(EmiStack.of(Items.GLASS_BOTTLE)), lamp, flask, -1,
                new Object[]{Component.translatable("tooltip.mod_template.ether.where." + ether.id())}, new Object[]{ether.level()},
                new Object[]{}, new Object[]{}, new Object[]{},
                new Object[]{Component.translatable(com.example.mod_template.alchemy.brew.Temper.of(ether).key())}));
        }
        List<EmiStack> powders = new ArrayList<>();
        for (GatherKind kind : com.example.mod_template.alchemy.formula.Formula.POWDER_KINDS) {
            powders.add(EmiStack.of(AlchemyContent.powder(kind)));
        }
        List<EmiStack> catalysts = new ArrayList<>();
        for (var c : com.example.mod_template.alchemy.formula.Catalyst.present()) {
            catalysts.add(EmiStack.of(c.item()));
        }
        ItemStack made = com.example.mod_template.alchemy.formula.ElixirItem.make(new com.example.mod_template.alchemy.formula.Formula(
            com.example.mod_template.alchemy.ether.Ether.FIRE, GatherKind.HERB, com.example.mod_template.alchemy.formula.Catalyst.BLAZE,
            com.example.mod_template.alchemy.formula.Catalyst.SUGAR), 1, 1f);
        registry.addRecipe(new EmiHowTo(PotionsLdEmiPlugin.ALCHEMY_TABLE, "/elixir", "formula", 0xFFFF9A4A,
            List.of(EmiIngredient.of(flasks), EmiIngredient.of(powders), EmiIngredient.of(catalysts)), EmiStack.of(BlockRegistry.ALCHEMY_TABLE),
            EmiStack.of(made), -1, new Object[]{}, new Object[]{com.example.mod_template.alchemy.formula.Formula.PAIR_LEVEL}, new Object[]{},
            new Object[]{com.example.mod_template.alchemy.formula.Secrets.NAMED}));
    }

    @Nullable
    static EmiRecipe byPath(String path) {
        return EmiApi.getRecipeManager().getRecipe(ModTemplate.id(path));
    }

    private static ItemStack potion(net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion> potion, int count) {
        ItemStack s = PotionContents.createItemStack(Items.POTION, potion);
        PotionGrade.write(s, PotionGrade.CLEAR);
        s.setCount(count);
        return s;
    }

    private static ItemStack starred(Item item, CropQuality stars) {
        ItemStack s = new ItemStack(item);
        CropQuality.writeToStack(s, stars);
        return s;
    }

    private static int level(Profession profession, String perk) {
        return PlayerProfessions.findPerk(ProfessionTrees.get(profession), perk).levelForRank(0);
    }

    @Override public EmiRecipeCategory getCategory() { return category; }
    @Override public ResourceLocation getId() { return id; }
    @Override public List<EmiIngredient> getInputs() { return in; }
    @Override public List<EmiIngredient> getCatalysts() { return station.isEmpty() ? List.of() : List.of(station); }
    /** Not listed as a way to get a potion or a dish: only the socket, an ether and an elixir have no other card. */
    @Override public List<EmiStack> getOutputs() {
        return category == SOCKET_CATEGORY || category == ETHER_CATEGORY || key.endsWith(".formula.") ? List.of(out) : List.of();
    }
    @Override public boolean supportsRecipeTree() { return false; }
    @Override public int getDisplayWidth() { return WIDTH; }
    @Override public int getDisplayHeight() { return 54 + lines.size() * LINE + (chain >= 0 ? EmiChain.HEIGHT + 4 : 0); }

    @Override
    public void addWidgets(WidgetHolder w) {
        EmiForgeWidgets.addCardBackdrop(w, WIDTH, getDisplayHeight());
        EmiForgeWidgets.addBanner(w, WIDTH, Component.translatable(key + "title"), Component.empty(), color);
        w.addDrawable(4, 16, WIDTH - 8, 32, (g, mx, my, d) -> {
            EmiForgeWidgets.drawDioramaFrame(g, 0, 0, WIDTH - 8, 32, color & 0xFFFFFF);
            float phase = (System.currentTimeMillis() % 1800L) / 1800f;
            EmiForgeWidgets.drawArrowAnim(g, 86, 16, station.isEmpty() ? 194 : 112, phase, color);
            if (!station.isEmpty()) {
                EmiForgeWidgets.drawArrowAnim(g, 144, 16, 194, phase, 0xFFEAC064);
            }
        });
        for (int i = 0; i < in.size(); i++) {
            w.addSlot(in.get(i), 50 - in.size() * 10 + i * 20, 23);
        }
        if (!station.isEmpty()) {
            w.addSlot(station, 122, 23).catalyst(true);
        }
        w.addSlot(out, 208, 23).recipeContext(this);
        for (int i = 0; i < lines.size(); i++) {
            int n = i + 1;
            Component text = lines.get(i);
            w.addDrawable(4, 51 + i * LINE, WIDTH - 8, LINE - 1, (g, mx, my, d) -> {
                var font = Minecraft.getInstance().font;
                g.fill(0, 0, WIDTH - 8, LINE - 1, n % 2 == 0 ? 0x28A37A52 : 0x50FFFFFF);
                g.fill(0, 0, 13, LINE - 1, 0xFF604222);
                g.drawCenteredString(font, Integer.toString(n), 6, 2, 0xFFFFFFFF);
                float scale = Math.min(1f, (WIDTH - 28f) / Math.max(1, font.width(text)));
                g.pose().pushPose();
                g.pose().translate(17, 6.5f - 4 * scale, 0);
                g.pose().scale(scale, scale, 1);
                g.drawString(font, text, 0, 0, 0xFF352312, false);
                g.pose().popPose();
            });
        }
        if (chain >= 0) {
            w.add(new EmiChain(53 + lines.size() * LINE, WIDTH, GatherKind.HERB.drop(0), chain));
        }
    }
}
