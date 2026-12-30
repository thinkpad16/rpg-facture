package com.example.mod_template.alchemy.brew;

import com.example.mod_template.alchemy.BrewedDrinks;
import com.example.mod_template.alchemy.PotionGrade;
import com.example.mod_template.alchemy.WeaponOil;
import java.util.List;
import java.util.Locale;
import net.ledok.potions_ld.items.PercentageHealItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

/**
 * What a brew is boiled in instead of water. A base stands in the table's jug and goes into every brew that suits it; it
 * never makes a drink stronger, but gives it a handiness of its own, the more of it the better the base is brewed. The
 * bases themselves are brewed at the same table, mostly of other professions' goods.
 */
public enum BrewBase {
    /** Drunk quicker by so many percent. */
    HONEY(0xE9A21C, 35, 45, 55, 65),
    /** So many percent of the same effect's time that was still left are added; a coat of oil lasts that share longer. */
    RESIN(0xB4561A, 40, 60, 80, 100),
    /** Those around get so many percent of the drink's time. */
    WINE(0x8E1F48, 30, 40, 50, 60),
    /** So many percent of what is left of the effect stay after death. */
    SPIRIT(0xBFE3EE, 40, 55, 70, 85),
    /** So many harmful effects are washed off. */
    DEW(0x74E0C8, 1, 1, 2, 3);

    public static final String KEY = "mod_template_base";
    /** One bottle of a base is enough for one brew; so many fit into the jug, and more with every adornment of the table. */
    public static final int JUG = 4;
    public static final int JUG_PER_ADORNMENT = 2;
    /** The shared cup reaches this far. */
    public static final double CUP = 7;

    private static final BrewBase[] VALUES = values();

    public final int color;
    private final int[] worth;
    private Item item = Items.AIR;

    BrewBase(int color, int... worth) {
        this.color = color;
        this.worth = worth;
    }

    /** A base as good as it was brewed, as it stands in a jug or has gone into a drink. */
    public record Poured(BrewBase base, int grade) {

        public int worth() {
            return base.worth(grade);
        }

        /** As one number, never 0. */
        public int pack() {
            return 1 + base.ordinal() * 4 + Math.max(0, Math.min(3, grade));
        }

        @Nullable
        public static Poured unpack(int n) {
            return n < 1 || n > VALUES.length * 4 ? null : new Poured(VALUES[(n - 1) / 4], (n - 1) % 4);
        }
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT) + "_base";
    }

    public Item item() {
        return item;
    }

    public void is(Item registered) {
        item = registered;
    }

    /** What the base does at this grade (0..3): percent, or how many effects. */
    public int worth(int grade) {
        return worth[Math.max(0, Math.min(3, grade))];
    }

    /** The line that says what it does for a drink; its number is {@link #worth}. */
    public String lineKey(ItemStack drink) {
        String of = drink.getItem() instanceof WeaponOil ? ".oil" : drink.getItem() instanceof PercentageHealItem && this == WINE ? ".heal" : "";
        return "tooltip.mod_template.base." + name().toLowerCase(Locale.ROOT) + of;
    }

    /** The number of that line: a healing drink is shared by half, and an oil lasts longer by half of what a drink does. */
    public int lineNumber(ItemStack drink, int grade) {
        return drink.getItem() instanceof PercentageHealItem && this == WINE || drink.getItem() instanceof WeaponOil ? worth(grade) / 2 : worth(grade);
    }

    /** How many bottles the jug of a table with so many adornments holds. */
    public static int room(int adorned) {
        return JUG + JUG_PER_ADORNMENT * Math.max(0, adorned);
    }

    @Nullable
    public static BrewBase of(ItemStack stack) {
        for (BrewBase b : VALUES) {
            if (!stack.isEmpty() && stack.is(b.item) && b.item != Items.AIR) {
                return b;
            }
        }
        return null;
    }

    /** Whether this drink has any use for the base: what is thrown, or does nothing yet, is brewed in water. */
    public boolean suits(ItemStack made) {
        if (made.isEmpty() || of(made) != null) {
            return false;
        }
        if (made.getItem() instanceof WeaponOil) {
            return this == RESIN;
        }
        if (made.getItem() instanceof PercentageHealItem) {
            return this == HONEY || this == WINE || this == DEW;
        }
        PotionContents pc = made.get(DataComponents.POTION_CONTENTS);
        if (pc != null && !made.is(Items.POTION) && !(made.getItem() instanceof com.example.mod_template.alchemy.formula.ElixirItem)) {
            return false; // splash and lingering ones are not drunk
        }
        List<MobEffectInstance> given = pc != null ? effects(pc) : BrewedDrinks.drinkEffects(made);
        return given.stream().anyMatch(e -> switch (this) {
            case HONEY, DEW -> true;
            case WINE -> e.getEffect().value().isBeneficial() && !e.getEffect().value().isInstantenous();
            case RESIN, SPIRIT -> !e.getEffect().value().isInstantenous();
        });
    }

    static List<MobEffectInstance> effects(PotionContents pc) {
        List<MobEffectInstance> out = new java.util.ArrayList<>();
        pc.getAllEffects().forEach(out::add);
        return out;
    }

    /** The base this drink was brewed in, null for water. */
    @Nullable
    public static Poured in(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null || !data.contains(KEY) ? null : Poured.unpack(data.copyTag().getInt(KEY));
    }

    public static void write(ItemStack stack, Poured poured) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putInt(KEY, poured.pack()));
    }

    /** What a bottle of this base is when it is poured into a jug. */
    public Poured poured(ItemStack bottle) {
        return new Poured(this, PotionGrade.read(bottle).level());
    }

    /** A drink on honey goes down quicker, never at once. */
    public static int quicker(ItemStack stack, int ticks) {
        Poured p = in(stack);
        return p == null || p.base != HONEY ? ticks : Math.max(4, Math.round(ticks * (100 - p.worth()) / 100f));
    }

    /** The time an effect gets when {@code left} ticks of it are still there: never more than two drinks' worth. */
    public static int steeped(int given, int left, int percent) {
        return Math.max(given, Math.min(given * 2, given + Math.round(Math.max(0, left) * percent / 100f)));
    }

    /** More blows from a coat of oil, a part of its own number. */
    public static int coats(int hits, @Nullable Poured p) {
        return p == null || p.base != RESIN ? hits : hits + Math.max(1, Math.round(hits * p.worth() / 200f));
    }
}
