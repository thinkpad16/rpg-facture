package com.example.mod_template.alchemy;

import com.example.mod_template.alchemy.brew.BrewSteps;
import com.example.mod_template.alchemy.formula.ElixirItem;
import java.util.ArrayList;
import java.util.List;
import net.ledok.potions_ld.blocks.entity.AlchemyTableBlockEntity;
import net.ledok.potions_ld.recipe.CountedIngredient;
import net.ledok.potions_ld.recipe.PotionBrewingRecipe;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * A brew written down on a sheet of paper: any recipe of the table, an elixir of one's own or a secret one that was
 * found. Paper held to the book on the table makes one. Used on a table it lays that brew out as the book does; read in
 * the air it is marked in the reader's own book. It is not used up, and sheets of one recipe lie in one pile.
 */
public final class RecipeSheet extends Item {

    private static final String RECIPE = "mod_template_recipe";

    public RecipeSheet(Properties properties) {
        super(properties);
    }

    /** The sheet of a recipe; {@code made}: what comes of it, under the name the writer knows it by. */
    public static ItemStack write(ResourceLocation id, PotionBrewingRecipe recipe, ItemStack made) {
        ItemStack out = new ItemStack(AlchemyContent.WRITTEN_RECIPE);
        CustomData.update(DataComponents.CUSTOM_DATA, out, t -> t.putString(RECIPE, id.toString()));
        out.set(DataComponents.ITEM_NAME, Component.translatable("item.mod_template.written_recipe.of", made.getHoverName()));
        List<Component> lines = new ArrayList<>();
        for (CountedIngredient c : recipe.ingredients()) {
            lines.add(line(Component.translatable("tooltip.mod_template.written_recipe.part", BrewSteps.name(c.ingredient()), c.count()), ChatFormatting.GRAY));
        }
        lines.add(line(Component.translatable("tooltip.mod_template.written_recipe.level", Alchemy.recipeLevel(id)), ChatFormatting.GRAY));
        lines.add(line(Component.translatable("tooltip.mod_template.written_recipe.table"), ChatFormatting.DARK_GRAY));
        lines.add(line(Component.translatable("tooltip.mod_template.written_recipe.book"), ChatFormatting.DARK_GRAY));
        out.set(DataComponents.LORE, new ItemLore(lines));
        if (ElixirItem.secret(made) >= 0) {
            out.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true); // a secret one is seen in the hand
        }
        return out;
    }

    private static Component line(MutableComponent text, ChatFormatting color) {
        return text.withStyle(s -> s.withItalic(false).withColor(color));
    }

    /** The recipe on a sheet; null when the thing is no sheet, or a blank one. */
    @Nullable
    public static ResourceLocation recipe(ItemStack stack) {
        CustomData data = stack.getItem() instanceof RecipeSheet ? stack.get(DataComponents.CUSTOM_DATA) : null;
        return data == null || !data.contains(RECIPE) ? null : ResourceLocation.tryParse(data.copyTag().getString(RECIPE));
    }

    /** Read in the air: the mark is made in the reader's own book, on his side ({@code ClientAlchemy}). */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack sheet = player.getItemInHand(hand);
        return recipe(sheet) == null ? InteractionResultHolder.pass(sheet) : InteractionResultHolder.sidedSuccess(sheet, level.isClientSide);
    }

    /** A sneaking click passes the table by and comes here: it lays out as many brews as there is enough for. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (recipe(context.getItemInHand()) == null || !(level.getBlockEntity(context.getClickedPos()) instanceof AlchemyTableBlockEntity table)) {
            return InteractionResult.PASS;
        }
        if (context.getPlayer() instanceof ServerPlayer p) {
            table.follow(p, context.getItemInHand(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
