package com.example.mod_template.client.alchemy;

import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.PotionGrade;
import com.example.mod_template.alchemy.RecipeSheet;
import com.example.mod_template.alchemy.brew.BrewBase;
import com.example.mod_template.alchemy.WeaponOil;
import com.example.mod_template.client.profession.ProfessionProgress;
import com.example.mod_template.client.profession.ProfessionUiPrefs;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.registry.ModSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.ledok.potions_ld.recipe.CountedIngredient;
import net.ledok.potions_ld.recipe.PotionBrewingRecipeType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The alchemist on the client: the games, the blocks' contents drawn, powder and oil colours, tooltips. */
public final class ClientAlchemy {

    private static final Map<Item, List<Component>> USES = new HashMap<>();

    private ClientAlchemy() {
    }

    public static void register() {
        BlockRenderLayerMap.INSTANCE.putBlock(AlchemyContent.ALEMBIC, RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(AlchemyContent.CIRCLE, RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(AlchemyContent.MORTAR, RenderType.cutout());
        StationClient.register();
        WorkHand.register();
        ItemTooltipCallback.EVENT.register(ClientAlchemy::tooltip);
        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack held = player.getItemInHand(hand);
            ResourceLocation recipe = RecipeSheet.recipe(held);
            if (recipe != null && player instanceof LocalPlayer reader) {
                read(reader, recipe);
            }
            return InteractionResultHolder.pass(held);
        });
        BrewLooks.register();
        BrewClient.register();
        ClientEther.register();
    }

    /** A written recipe is read: it is marked with a star in the reader's own book. */
    private static void read(LocalPlayer reader, ResourceLocation recipe) {
        int level = ProfessionProgress.levelIn(Profession.ALCHEMIST);
        String id = recipe.toString();
        boolean had = ProfessionUiPrefs.brewPinned(id);
        if (level >= 0 && !had) {
            ProfessionUiPrefs.pinBrew(id);
            reader.playSound(ModSounds.get("brew.stamp"), 0.5f, 1.3f);
        }
        int need = com.example.mod_template.alchemy.Alchemy.recipeLevel(recipe);
        reader.displayClientMessage(level < 0 ? Component.translatable("message.mod_template.written_recipe.not_yours")
            : level < need ? Component.translatable("message.mod_template.written_recipe.later", need)
            : Component.translatable(had ? "message.mod_template.written_recipe.marked_already" : "message.mod_template.written_recipe.marked"), true);
    }

    private static void tooltip(ItemStack stack, Item.TooltipContext context, net.minecraft.world.item.TooltipFlag flag,
                                List<Component> lines) {
        if (lines.isEmpty()) {
            return;
        }
        // another mod's drink: its effect lines as drinking it really gives them (before our lines move them down)
        DrinkTooltip.fix(stack, context, lines);
        PotionGrade grade = PotionGrade.read(stack);
        boolean concentrate = PotionGrade.has(stack, PotionGrade.CONCENTRATE);
        if (PotionGrade.brewed(stack)) {
            // its stars, as every profession shows them: «★★☆☆ Звичайне»
            lines.add(1, Component.literal(grade.starText() + " ").withStyle(ChatFormatting.GOLD)
                .append(Component.translatable(grade.translationKey()).withStyle(grade.color())));
        }
        float drink = PotionGrade.drinkTime(stack);
        int amp = PotionGrade.drinkAmp(stack);
        if ((drink != 1f || amp > 0) && !stack.has(net.minecraft.core.component.DataComponents.POTION_CONTENTS)
            && !(stack.getItem() instanceof WeaponOil)) {
            int pct = Math.round((drink - 1f) * 100);
            lines.add(Math.min(2, lines.size()), Component.translatable(amp > 0 ? "tooltip.mod_template.drink.brewed_strong"
                : "tooltip.mod_template.drink.brewed", (pct >= 0 ? "+" : "") + pct).withStyle(ChatFormatting.DARK_AQUA));
        }
        int essence = PotionGrade.essence(stack);
        if (essence > 0) {
            lines.add(Math.min(2, lines.size()), Component.translatable("tooltip.mod_template.alchemy.essence", essence)
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        BrewBase.Poured poured = BrewBase.in(stack);
        if (poured != null) { // what it was boiled in, and what that gives
            lines.add(Math.min(2, lines.size()), Component.translatable(poured.base().lineKey(stack), poured.base().lineNumber(stack, poured.grade()))
                .withStyle(s -> s.withColor(bright(poured.base().color))));
        }
        BrewBase base = BrewBase.of(stack);
        if (base != null) {
            int g = PotionGrade.read(stack).level();
            lines.add(Math.min(2, lines.size()), Component.translatable(base.lineKey(ItemStack.EMPTY), base.worth(g)).withStyle(s -> s.withColor(bright(base.color))));
            lines.add(Math.min(3, lines.size()), Component.translatable("tooltip.mod_template.base.how").withStyle(ChatFormatting.GRAY));
        }
        if (PotionGrade.has(stack, PotionGrade.BLEND)) {
            lines.add(1, Component.translatable("tooltip.mod_template.potion.blend").withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (concentrate) {
            lines.add(1, Component.translatable("tooltip.mod_template.potion.concentrate").withStyle(ChatFormatting.AQUA));
        }
        var contents = stack.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        if (contents != null) {
            for (var inst : contents.getAllEffects()) {
                String key = com.example.mod_template.alchemy.ProfessionEffects.tooltipKey(inst.getEffect());
                if (key != null) {
                    int tier = Math.max(1, inst.getAmplifier() + 1);
                    int pct = com.example.mod_template.alchemy.ProfessionEffects.tooltipPercent(inst.getEffect(), tier);
                    lines.add(Component.translatable(key, pct).withStyle(ChatFormatting.GOLD));
                }
            }
        }
        if (AlchemyContent.isPowder(stack.getItem())) {
            HerbQuality q = HerbQuality.readFromStack(stack);
            lines.add(1, Component.translatable(q.translationKey()).withStyle(q.color()));
            lines.add(Component.translatable("tooltip.mod_template.powder").withStyle(ChatFormatting.GRAY));
        }
        if (ProfessionProgress.learnedRank(Profession.ALCHEMIST, "ingredient_sense") > 0) {
            List<Component> uses = uses(stack.getItem());
            if (!uses.isEmpty()) {
                lines.add(Component.translatable("tooltip.mod_template.alchemy.uses").withStyle(ChatFormatting.DARK_PURPLE));
                for (Component u : uses) {
                    lines.add(Component.literal(" · ").append(u).withStyle(ChatFormatting.LIGHT_PURPLE));
                }
            }
        }
        var temper = com.example.mod_template.smith.Tempering.of(stack);
        if (temper != null) {
            lines.add(1, temper.line());
        }
        CompoundTag coat = WeaponOil.coat(stack);
        if (coat != null) {
            int kind = coat.getInt("kind");
            lines.add(1, Component.translatable("tooltip.mod_template.oil.coat." + WeaponOil.id(kind), coat.getInt("hits"))
                .withStyle(WeaponOil.color(kind)));
        }
        var catalyst = com.example.mod_template.alchemy.formula.Catalyst.of(stack);
        if (catalyst != null && ProfessionProgress.levelIn(Profession.ALCHEMIST) >= catalyst.level()) {
            for (var line : com.example.mod_template.alchemy.formula.ElixirEffects.lines(com.example.mod_template.alchemy.formula.ElixirEffects.catalyst(catalyst), 4)) {
                lines.add(Component.translatable("tooltip.mod_template.catalyst", line.text()).withStyle(ChatFormatting.DARK_AQUA));
            }
        }
        String hint = stack.is(AlchemyContent.MORTAR.asItem()) ? "mortar" : stack.is(AlchemyContent.ALEMBIC.asItem()) ? "alembic"
            : stack.is(AlchemyContent.CIRCLE.asItem()) ? "transmutation_circle" : stack.is(AlchemyContent.SHELF.asItem()) ? "alchemist_shelf"
            : stack.is(AlchemyContent.PHILOSOPHERS_STONE) ? "philosophers_stone" : null;
        if (hint != null) {
            lines.add(Component.translatable("tooltip.mod_template." + hint).withStyle(ChatFormatting.GRAY));
        }
    }

    /** A colour light enough to be read on a tooltip. */
    private static int bright(int rgb) {
        int most = Math.max(rgb >> 16 & 255, Math.max(rgb >> 8 & 255, rgb & 255));
        return com.example.mod_template.client.render.PxBoxes.mix(rgb, 0xFFFFFF, most < 200 ? 0.45f : 0.25f) & 0xFFFFFF;
    }

    /** «Чуття інгредієнтів»: which table recipes an ingredient goes into. */
    private static List<Component> uses(Item item) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return List.of();
        }
        return USES.computeIfAbsent(item, it -> {
            List<Component> out = new ArrayList<>();
            ItemStack probe = new ItemStack(it);
            for (var holder : level.getRecipeManager().getAllRecipesFor(PotionBrewingRecipeType.INSTANCE)) {
                for (CountedIngredient c : holder.value().ingredients()) {
                    if (c.ingredient().test(probe)) {
                        Component name = holder.value().getResultItem(level.registryAccess()).getHoverName();
                        if (out.stream().noneMatch(n -> n.getString().equals(name.getString())) && out.size() < 4) {
                            out.add(name);
                        }
                        break;
                    }
                }
            }
            return out;
        });
    }
}
