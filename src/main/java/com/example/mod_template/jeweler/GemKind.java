package com.example.mod_template.jeweler;

import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import org.jetbrains.annotations.Nullable;

/**
 * A kind of stone the jeweler cuts: the cores of the five ores (health, armour, speed, attack speed, damage), and the
 * six gems of the Jewelry mod of the RPG Series — ruby, jade, sapphire, topaz, citrine, tanzanite — which give what
 * their rings give in that mod (attack and ranged damage, health, and the spell schools of Spell Power).
 *
 * @param id       its name, also the cut gem's item ({@code cut_<id>})
 * @param tier     the ore it comes from, or null for a Jewelry gem
 * @param raw      the uncut stone
 * @param level    the jeweler level it opens at, for cutting and setting
 * @param weight   0..4, how fine a stone it is (experience, star cuts)
 * @param affinity the jeweler perk that strengthens its settings
 * @param bonuses  what it gives, by its four grades; the first one is the stone's "strength"
 */
public record GemKind(String id, @Nullable RpgOreTier tier, ResourceLocation raw, int level, int color, int weight,
                      Rarity rarity, String affinity, List<Bonus> bonuses) {

    /** One attribute a stone gives; the attribute may come from a mod that is not installed, then it gives nothing. */
    public record Bonus(ResourceLocation attribute, Operation operation, double[] byGrade) {

        public Optional<Holder.Reference<Attribute>> holder() {
            return BuiltInRegistries.ATTRIBUTE.getHolder(attribute);
        }
    }

    public static final List<GemKind> ALL = new ArrayList<>();

    /** A Jewelry gem's share by grade: its rings give 4%, a stone 2/3/4/5%. */
    private static final double[] PCT = {0.02, 0.03, 0.04, 0.05};

    static {
        ore(RpgOreTier.SUNBRASS, 0, "ward_charms", bonus("minecraft:generic.max_health", Operation.ADD_VALUE, 1, 2, 3, 4));
        ore(RpgOreTier.GLACITE, 10, "ward_charms", bonus("minecraft:generic.armor", Operation.ADD_VALUE, 0.5, 1, 1.5, 2));
        ore(RpgOreTier.VERDANTITE, 25, "recharge",
            bonus("minecraft:generic.movement_speed", Operation.ADD_MULTIPLIED_BASE, 0.02, 0.03, 0.04, 0.06));
        ore(RpgOreTier.ASTRALITE, 45, "spell_threads",
            bonus("minecraft:generic.attack_speed", Operation.ADD_MULTIPLIED_BASE, 0.03, 0.05, 0.07, 0.10));
        ore(RpgOreTier.DRACONITE, 65, "spell_threads", bonus("minecraft:generic.attack_damage", Operation.ADD_VALUE, 0.5, 1, 1.5, 2));
        // the Jewelry mod's gems: what its rings give (4% a ring), here 2..5% a stone by its grade
        gem("ruby", 15, 0xE0283C, 2, "ward_charms", bonus("minecraft:generic.attack_damage", Operation.ADD_MULTIPLIED_BASE, PCT));
        gem("jade", 15, 0x3CC070, 2, "ward_charms", bonus("ranged_weapon:damage", Operation.ADD_MULTIPLIED_BASE, PCT));
        gem("sapphire", 20, 0x3A6CE8, 2, "ward_charms",
            bonus("minecraft:generic.max_health", Operation.ADD_MULTIPLIED_TOTAL, 0.015, 0.02, 0.03, 0.04));
        gem("topaz", 30, 0xF09A30, 3, "spell_threads", bonus("spell_power:arcane", Operation.ADD_MULTIPLIED_BASE, PCT),
            bonus("spell_power:fire", Operation.ADD_MULTIPLIED_BASE, PCT));
        gem("citrine", 30, 0xF0D040, 3, "spell_threads", bonus("spell_power:healing", Operation.ADD_MULTIPLIED_BASE, PCT),
            bonus("spell_power:lightning", Operation.ADD_MULTIPLIED_BASE, PCT));
        gem("tanzanite", 35, 0x8A58D8, 3, "spell_threads", bonus("spell_power:frost", Operation.ADD_MULTIPLIED_BASE, PCT),
            bonus("spell_power:soul", Operation.ADD_MULTIPLIED_BASE, PCT));
    }

    private static Bonus bonus(String attribute, Operation op, double... byGrade) {
        return new Bonus(ResourceLocation.parse(attribute), op, byGrade);
    }

    private static void ore(RpgOreTier t, int level, String affinity, Bonus... bonuses) {
        int color = (Math.round(t.particleR() * 255) << 16) | (Math.round(t.particleG() * 255) << 8) | Math.round(t.particleB() * 255);
        Rarity rarity = t.ordinal() >= 3 ? Rarity.EPIC : t.ordinal() >= 1 ? Rarity.RARE : Rarity.UNCOMMON;
        ALL.add(new GemKind(t.name().toLowerCase(Locale.ROOT), t, BuiltInRegistries.ITEM.getKey(ModItems.coreFor(t)), level, color,
            t.ordinal(), rarity, affinity, List.of(bonuses)));
    }

    private static void gem(String id, int level, int color, int weight, String affinity, Bonus... bonuses) {
        ALL.add(new GemKind(id, null, ResourceLocation.fromNamespaceAndPath("jewelry", id), level, color, weight,
            weight >= 3 ? Rarity.EPIC : Rarity.RARE, affinity, List.of(bonuses)));
    }

    /** A stone of the Jewelry mod (rather than one of our ores). */
    public boolean jewelry() {
        return tier == null;
    }

    /** Fine enough for «Зіркова огранка». */
    public boolean starable() {
        return weight >= 3;
    }

    public static GemKind of(RpgOreTier tier) {
        for (GemKind k : ALL) {
            if (k.tier == tier) {
                return k;
            }
        }
        throw new IllegalArgumentException(tier.name());
    }

    @Nullable
    public static GemKind byId(String id) {
        for (GemKind k : ALL) {
            if (k.id.equals(id)) {
                return k;
            }
        }
        return null;
    }

    /** The kind of an uncut stone in hand, or null. */
    @Nullable
    public static GemKind raw(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        for (GemKind k : ALL) {
            if (k.raw.equals(id)) {
                return k;
            }
        }
        return null;
    }

    public static int openingAt(int level) {
        int n = 0;
        for (GemKind k : ALL) {
            n += level > 0 && k.level == level ? 1 : 0;
        }
        return n;
    }
}
