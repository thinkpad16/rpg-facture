package com.example.mod_template.smith;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.registry.ModItems;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.jetbrains.annotations.Nullable;

/**
 * The life of a forged piece: the materials laid on the anvil become a {@link ForgeBlankItem blank} ("заготовка"),
 * the blank is heated in the hearth and beaten on the anvil strike by strike, the last strike turns it into the hot
 * weapon or armour piece, and the quench in water settles its quality.
 *
 * <p>Quality is the same four stars as everywhere ★–★★★★: the strikes' accuracy, capped by the materials (starred
 * metal from the miner raises the cap, plain metal stops at ★★★), and a piece left to cool in the air instead of
 * quenched loses one. Only a blacksmith forges stars; anyone else forges a rough piece without stars. The stars add
 * strength on top of the maker's level: ★ is a plain levelled piece (×1), every star more +25 % (★★ ×1.25, ★★★ ×1.5,
 * ★★★★ ×1.75), and a rough piece is weaker than a plain one (×0.75). They scale attack damage, armour, spell power and
 * the like, never attack speed.
 */
public final class ForgeWork {

    public static final String KEY = "mod_template_forge";
    /** Below this a quench no longer hardens the piece. */
    public static final float QUENCH_MIN_C = 450.0f;
    /** Marks a piece forged by a non-blacksmith: no stars, weaker than a plain levelled piece. */
    public static final String ROUGH_KEY = "mod_template_rough";

    private ForgeWork() {
    }

    /** A blank in progress, or a finished piece waiting for its quench. */
    public record Work(ResourceLocation recipe, Item metal, int strikes, int done, float accuracy, float material,
                       boolean smith, @Nullable CompoundTag base) {
        public float averageAccuracy() {
            return done == 0 ? 0 : accuracy / done;
        }
    }

    @Nullable
    public static Work read(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(KEY)) {
            return null;
        }
        CompoundTag t = data.copyTag().getCompound(KEY);
        return new Work(ResourceLocation.parse(t.getString("recipe")), BuiltInRegistries.ITEM.get(ResourceLocation.parse(t.getString("metal"))),
            t.getInt("strikes"), t.getInt("done"), t.getFloat("acc"), t.getFloat("mat"), t.getBoolean("smith"),
            t.contains("base", Tag.TAG_COMPOUND) ? t.getCompound("base") : null);
    }

    private static void write(ItemStack stack, Work w) {
        CompoundTag t = new CompoundTag();
        t.putString("recipe", w.recipe().toString());
        t.putString("metal", BuiltInRegistries.ITEM.getKey(w.metal()).toString());
        t.putInt("strikes", w.strikes());
        t.putInt("done", w.done());
        t.putFloat("acc", w.accuracy());
        t.putFloat("mat", w.material());
        t.putBoolean("smith", w.smith());
        if (w.base() != null) {
            t.put("base", w.base());
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.put(KEY, t));
    }

    public static boolean isBlank(ItemStack stack) {
        return stack.is(ModItems.FORGE_BLANK) && read(stack) != null;
    }

    /** A piece that has been forged and not yet settled (quenched or cooled). */
    public static boolean isUnsettled(ItemStack stack) {
        return !stack.is(ModItems.FORGE_BLANK) && read(stack) != null;
    }

    @Nullable
    public static ForgingRecipe recipeOf(Work w, ForgingRecipes.Book book) {
        Item result = BuiltInRegistries.ITEM.get(w.recipe());
        return book.forResult(result);
    }

    /** The materials taken off the anvil become one blank. */
    public static ItemStack makeBlank(ForgingRecipe recipe, List<ItemStack> taken, boolean smith, HolderLookup.Provider registries) {
        float stars = 0;
        int counted = 0;
        CompoundTag base = null;
        for (ItemStack m : taken) {
            if (recipe.base() != null && m.is(recipe.base()) && base == null) {
                base = (CompoundTag) m.save(registries);
                continue;
            }
            if (m.is(recipe.metal())) {
                CropQuality q = CropQuality.readFromStack(m);
                stars += (q.level() == 0 ? 2.0f : q.level()) * m.getCount();
                counted += m.getCount();
            }
        }
        ItemStack blank = new ItemStack(ModItems.FORGE_BLANK);
        write(blank, new Work(BuiltInRegistries.ITEM.getKey(recipe.result()), recipe.metal(), recipe.strikes(), 0, 0,
            counted == 0 ? 2.0f : stars / counted, smith, base));
        return blank;
    }

    /**
     * One worked step of the forging game (a mark struck or let pass, a tempering pass) with its grade 0..1. The blank
     * stays a blank: after the last step it is a forged blade, still metal, that becomes the piece only in the quench
     * ({@link #finish}).
     */
    public static ItemStack strike(ItemStack blank, float accuracy, ForgingRecipes.Book book, HolderLookup.Provider registries, long now) {
        Work w = read(blank);
        if (w == null || w.done() >= w.strikes()) {
            return blank;
        }
        write(blank, new Work(w.recipe(), w.metal(), w.strikes(), w.done() + 1, w.accuracy() + Math.max(0, Math.min(1, accuracy)),
            w.material(), w.smith(), w.base()));
        return blank;
    }

    /** A blank whose forging is done: a blade of metal waiting for its quench. */
    public static boolean isForged(ItemStack stack) {
        Work w = isBlank(stack) ? read(stack) : null;
        return w != null && w.done() >= w.strikes();
    }

    /**
     * The forged blade becomes the piece, its stars settled at once: quenched in water while hot, or left to cool in the
     * air (one star less). Only now does it get its grip, guard and the rest: the tongs never hold a finished weapon.
     */
    public static ItemStack finish(ItemStack blade, boolean quenched, HolderLookup.Provider registries) {
        Work w = read(blade);
        if (w == null) {
            return blade;
        }
        Item result = BuiltInRegistries.ITEM.get(w.recipe());
        ItemStack piece;
        if (w.base() != null) {
            // forged up from the earlier piece: it keeps its enchantments, name and the like, as on a smithing table
            ItemStack old = ItemStack.parseOptional(registries, w.base());
            piece = old.transmuteCopy(result, 1);
            // the new piece's own stats, not the old piece's (which its stars may have raised)
            piece.set(DataComponents.ATTRIBUTE_MODIFIERS, new ItemStack(result).getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,
                ItemAttributeModifiers.EMPTY));
            CropQuality.writeToStack(piece, CropQuality.NONE);
            CustomData.update(DataComponents.CUSTOM_DATA, piece, tag -> tag.remove(ROUGH_KEY));
        } else {
            piece = new ItemStack(result);
        }
        // first the maker's level, as loot has it (an upgrade gets the higher of its old level and the maker's)...
        int level = makerLevel(blade);
        if (w.base() != null) {
            level = Math.max(level, com.example.mod_template.compat.ItemLevels.levelOf(piece));
            com.example.mod_template.compat.ItemLevels.clear(piece);
        }
        com.example.mod_template.compat.ItemLevels.apply(piece, level);
        // ...then the stars add their strength on top of it
        applyStars(piece, w.smith() ? Math.max(1, earnedStars(w) - (quenched ? 0 : 1)) : 0);
        return piece;
    }

    /** Notes on the blank the level of who forged it, for the finished piece. */
    public static void stampMaker(ItemStack blank, int level) {
        if (read(blank) != null && level > 0) {
            CustomData.update(DataComponents.CUSTOM_DATA, blank, tag -> {
                net.minecraft.nbt.CompoundTag work = tag.getCompound(KEY);
                work.putInt("maker_level", level);
                tag.put(KEY, work);
            });
        }
    }

    /** The level of who forged the blank, 0 if not noted. */
    public static int makerLevel(ItemStack blank) {
        CustomData data = blank.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : data.copyTag().getCompound(KEY).getInt("maker_level");
    }

    /**
     * The stars the forging earned, before the quench. Every step is graded 0..3 (spoiled, rough, fine, exquisite) as
     * in the forging game; the mean grade gives the stars: 2.5+ ★★★★, 1.75+ ★★★, 1+ ★★, below ★.
     */
    public static int earnedStars(Work w) {
        if (!w.smith()) {
            return 0;
        }
        float grade = w.averageAccuracy() * 3f;
        int stars = grade >= 2.5f ? 4 : grade >= 1.75f ? 3 : grade >= 1f ? 2 : 1;
        int cap = Math.min(4, Math.round(w.material()) + 1); // plain metal (2) → ★★★; ★★★ ingots → ★★★★
        return Math.max(1, Math.min(stars, cap));
    }

    /** Marks a hot unsettled piece as quenched in water. */
    public static void quenched(ItemStack piece, float tempBefore) {
        if (tempBefore < QUENCH_MIN_C || !isUnsettled(piece)) {
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, piece, tag -> tag.getCompound(KEY).putBoolean("quenched", true));
    }

    /**
     * Settles a forged piece once it is out of the tongs: stars, stronger stats, the work data gone. A piece that was
     * not quenched while hot loses a star.
     */
    public static void settle(ItemStack piece) {
        if (!isUnsettled(piece)) {
            return;
        }
        Work w = read(piece);
        boolean quenched = piece.get(DataComponents.CUSTOM_DATA).copyTag().getCompound(KEY).getBoolean("quenched");
        CustomData.update(DataComponents.CUSTOM_DATA, piece, tag -> tag.remove(KEY));
        ForgeMetalLogic.clearStackTemperature(piece);
        if (w == null) {
            return;
        }
        applyStars(piece, w.smith() ? Math.max(1, earnedStars(w) - (quenched ? 0 : 1)) : 0);
    }

    /**
     * Writes the stars on a finished piece and scales its stats by them, on top of whatever level it already has. Zero
     * stars is a rough piece (a non-blacksmith's work), marked so and weaker than a plain one.
     */
    public static void applyStars(ItemStack piece, int stars) {
        CropQuality.writeToStack(piece, CropQuality.byLevel(stars));
        if (stars <= 0) {
            CustomData.update(DataComponents.CUSTOM_DATA, piece, tag -> tag.putBoolean(ROUGH_KEY, true));
        }
        scaleStats(piece, multiplier(stars));
    }

    /** A piece forged by a non-blacksmith. */
    public static boolean isRough(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBoolean(ROUGH_KEY);
    }

    /** Strength by stars: rough ×0.75, ★ ×1 (a plain levelled piece), each star more +25 %. */
    public static double multiplier(int stars) {
        return switch (stars) {
            case 0 -> 0.75;
            case 2 -> 1.25;
            case 3 -> 1.5;
            case 4 -> 1.75;
            default -> 1.0;
        };
    }

    /** Scales the piece's own attack damage, armour, spell power and the like (not attack speed). */
    private static void scaleStats(ItemStack piece, double k) {
        if (k == 1.0) {
            return;
        }
        ItemAttributeModifiers mods = piece.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        if (mods.modifiers().isEmpty()) {
            return;
        }
        ItemAttributeModifiers.Builder b = ItemAttributeModifiers.builder();
        for (ItemAttributeModifiers.Entry e : mods.modifiers()) {
            AttributeModifier m = e.modifier();
            boolean scale = m.amount() > 0 && !e.attribute().is(Attributes.ATTACK_SPEED);
            b.add(e.attribute(), scale ? new AttributeModifier(m.id(), m.amount() * k, m.operation()) : m, e.slot());
        }
        piece.set(DataComponents.ATTRIBUTE_MODIFIERS, b.build().withTooltip(mods.showInTooltip()));
    }

    /** Blacksmith experience for a finished piece. */
    public static void award(ServerPlayer player, ForgingRecipe recipe, Work w) {
        int base = switch (recipe.tier()) {
            case 2 -> 14;
            case 3 -> 24;
            case 4 -> 36;
            default -> 55;
        };
        int xp = Math.round(base * (0.5f + 0.5f * w.averageAccuracy()) * (recipe.kind().equals("armor") ? 1.2f : 1f));
        ProfessionXp.award(player, Profession.BLACKSMITH, Math.max(1, xp));
    }
}
