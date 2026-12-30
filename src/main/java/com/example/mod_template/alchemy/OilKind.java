package com.example.mod_template.alchemy;

import com.example.mod_template.alchemy.ether.Ether;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import org.jetbrains.annotations.Nullable;

/**
 * What an oil does to a weapon, in the stats of the RPG Series and its addons. An oil of an ether fuses its school with
 * the blow; the others lend a chance or a number the pack already knows. The order is what a coat keeps: add at the end.
 */
public enum OilKind {
    POISON("poison", ChatFormatting.DARK_GREEN, 0x4F9A2E, null, stat("mrpg_lib:poison_chance", 12, 16, 20, 25)),
    FIRE("fire", ChatFormatting.GOLD, 0xFF8A2A, Ether.FIRE),
    FROST("frost", ChatFormatting.AQUA, 0x7FD8FF, Ether.FROST),
    WEAKNESS("weakness", ChatFormatting.DARK_PURPLE, 0x7D5A96, null, stat("mrpg_lib:stagger_chance", 5, 7, 9, 12)),
    BLESSED("blessed", ChatFormatting.YELLOW, 0xF6E27A, Ether.LIFE),
    ARCANE("arcane", ChatFormatting.LIGHT_PURPLE, 0xC07BFF, Ether.ARCANE),
    WIND("wind", ChatFormatting.WHITE, 0xBFE9DE, Ether.AIR),
    STONE("stone", ChatFormatting.GOLD, 0xC98A4A, Ether.EARTH),
    TIDE("tide", ChatFormatting.BLUE, 0x3F86FF, Ether.WATER),
    HUNTER("hunter", ChatFormatting.GREEN, 0x9AB04A, null, stat("critical_strike:chance", 2, 3, 4, 5), stat("critical_strike:damage", 3, 4, 6, 8)),
    BLOOD("blood", ChatFormatting.DARK_RED, 0xA81E2A, null, stat("mrpg_lib:bleeding_chance", 14, 18, 23, 28)),
    ACID("acid", ChatFormatting.GREEN, 0xC4E03A, null, stat("mrpg_lib:armor_piercing", 6, 9, 12, 15)),
    THUNDER("thunder", ChatFormatting.YELLOW, 0xFFE14A, null, stat("mrpg_lib:stun_chance", 4, 6, 8, 10)),
    LEECH("leech", ChatFormatting.RED, 0xD2466A, null, stat("mrpg_lib:lifesteal_modifier", 2, 3, 4, 5));

    /** So many percent of the school's power go into a blow, by the oil's grade (★ .. ★★★★). */
    private static final int[] FUSE = {20, 25, 30, 35};
    /** The least power the fusion counts from, for one who has none of his own. */
    private static final double[] LENT = {3, 4, 5, 6};
    /** Where the stat's mod is missing the oil lends plain attack damage, percent. */
    private static final int[] PLAIN = {2, 3, 4, 5};

    private static final OilKind[] VALUES = values();

    /** One stat an oil adds to: percent of its base by grade. */
    public record Stat(ResourceLocation attribute, int[] percent) {
    }

    /** A stat as it is here: its attribute is present. */
    public record Line(Holder<Attribute> attribute, int percent) {
        /** «+25% Злиття сили вогню», in the pack's own words. */
        public Component text() {
            return Component.translatable("tooltip.mod_template.stat", percent, Component.translatable(attribute.value().getDescriptionId()));
        }
    }

    private final String id;
    private final ChatFormatting style;
    private final int color;
    @Nullable
    private final Ether ether;
    private final Stat[] stats;

    OilKind(String id, ChatFormatting style, int color, @Nullable Ether ether, Stat... stats) {
        this.id = id;
        this.style = style;
        this.color = color;
        this.ether = ether;
        this.stats = stats;
    }

    private static Stat stat(String attribute, int... percent) {
        return new Stat(ResourceLocation.parse(attribute), percent);
    }

    public static OilKind of(int kind) {
        return VALUES[Math.max(0, Math.min(VALUES.length - 1, kind))];
    }

    public String id() {
        return id;
    }

    public ChatFormatting style() {
        return style;
    }

    /** RRGGBB of the oil. */
    public int color() {
        return color;
    }

    /** The school it fuses with the blow, null when it fuses none. */
    @Nullable
    public Ether ether() {
        return ether;
    }

    public static int fuse(int grade) {
        return FUSE[grade(grade)];
    }

    public static double lent(int grade) {
        return LENT[grade(grade)];
    }

    private static int grade(int grade) {
        return Math.max(0, Math.min(3, grade));
    }

    /** What the oil adds at this grade, of the stats that are here. */
    public List<Line> lines(int grade) {
        List<Line> out = new ArrayList<>();
        if (ether != null) {
            add(out, ether.fuse(), fuse(grade));
        }
        for (Stat s : stats) {
            add(out, s.attribute(), s.percent()[grade(grade)]);
        }
        if (out.isEmpty() && ether == null) {
            add(out, ResourceLocation.withDefaultNamespace("generic.attack_damage"), PLAIN[grade(grade)]);
        }
        return out;
    }

    private static void add(List<Line> out, @Nullable ResourceLocation attribute, int percent) {
        Holder<Attribute> at = Ether.attribute(attribute);
        if (at != null) {
            out.add(new Line(at, percent));
        }
    }
}
