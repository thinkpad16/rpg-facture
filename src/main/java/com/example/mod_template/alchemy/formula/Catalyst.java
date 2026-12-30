package com.example.mod_template.alchemy.formula;

import com.example.mod_template.alchemy.ether.Ether;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * What turns an ether into an elixir: each catalyst carries one stat of the RPG Series (or of an addon, or plain
 * vanilla), always the same, so a brewer learns them by heart. One that has nothing to change here (its mod is missing)
 * is no catalyst. The numbers are small on purpose: {@link Formula} says how many times each is counted.
 */
public enum Catalyst {
    SUGAR(Items.SUGAR, 10, Kin.GROVE, "minecraft:generic.movement_speed", 1.5),
    IRON(Items.IRON_NUGGET, 10, Kin.STONE, "minecraft:generic.armor", 2),
    FLINT(Items.FLINT, 15, Kin.STONE, "ranged_weapon:damage", 1),
    GLOWSTONE(Items.GLOWSTONE_DUST, 15, Kin.NETHER, "minecraft:generic.attack_speed", 0.8),
    BLAZE(Items.BLAZE_POWDER, 20, Kin.NETHER, "minecraft:generic.attack_damage", 1),
    REDSTONE(Items.REDSTONE, 20, Kin.STONE, "spell_power:haste", 0.6),
    RABBIT(Items.RABBIT_FOOT, 25, Kin.BEAST, "critical_strike:chance", 0.5),
    FEATHER(Items.FEATHER, 25, Kin.BEAST, "ranged_weapon:haste", 1),
    QUARTZ(Items.QUARTZ, 30, Kin.NETHER, "critical_strike:damage", 1.2),
    CARROT(Items.GOLDEN_CARROT, 30, Kin.GROVE, "minecraft:generic.max_health", 2),
    CACTUS(Items.CACTUS, 35, Kin.GROVE, "mrpg_lib:damage_reflect_modifier", 2),
    LAPIS(Items.LAPIS_LAZULI, 35, Kin.STONE, "spell_power:critical_chance", 0.5),
    AMETHYST(Items.AMETHYST_SHARD, 40, Kin.STONE, "spell_power:critical_damage", 1.2),
    MAGMA(Items.MAGMA_CREAM, 40, Kin.NETHER, "mrpg_lib:burning_chance", 1),
    SPIDER(Items.SPIDER_EYE, 45, Kin.BEAST, "mrpg_lib:poison_chance", 1.5),
    MEMBRANE(Items.PHANTOM_MEMBRANE, 45, Kin.BEAST, "spell_engine:evasion_chance", 0.8),
    TEAR(Items.GHAST_TEAR, 50, Kin.NETHER, "spell_engine:healing_taken", 1.5),
    PRISMARINE(Items.PRISMARINE_SHARD, 50, Kin.SEA, "mrpg_lib:armor_piercing", 1),
    FERMENTED(Items.FERMENTED_SPIDER_EYE, 55, Kin.GROVE, "mrpg_lib:bleeding_chance", 1.2),
    ICE(Items.BLUE_ICE, 55, Kin.SEA, "mrpg_lib:freeze_chance", 0.8),
    PEARL(Items.ENDER_PEARL, 60, Kin.DARK, "combat_roll:recharge", 2),
    NAUTILUS(Items.NAUTILUS_SHELL, 60, Kin.SEA, "mrpg_lib:tenacity", 2),
    CRIMSON(Items.CRIMSON_FUNGUS, 65, Kin.GROVE, "mrpg_lib:rage_modifier", 1.2),
    SCUTE(Items.TURTLE_SCUTE, 65, Kin.SEA, "minecraft:generic.armor_toughness", 2),
    BONE(Items.WITHER_ROSE, 70, Kin.DARK, "mrpg_lib:stagger_chance", 1),
    GUNPOWDER(Items.GUNPOWDER, 75, Kin.BEAST, "mrpg_lib:stun_chance", 0.8),
    ECHO(Items.ECHO_SHARD, 80, Kin.DARK, "mrpg_lib:spell_vampire", 0.6),
    BREATH(Items.DRAGON_BREATH, 85, Kin.DARK, "mrpg_lib:lifesteal_modifier", 0.5);

    /** Where a catalyst comes from: what a riddle of a secret formula may tell. */
    public enum Kin {
        GROVE, STONE, NETHER, BEAST, SEA, DARK;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static final Catalyst[] VALUES = values();

    private final Item item;
    private final int level;
    private final Kin kin;
    private final ResourceLocation attribute;
    private final double unit;

    Catalyst(Item item, int level, Kin kin, String attribute, double unit) {
        this.item = item;
        this.level = level;
        this.kin = kin;
        this.attribute = ResourceLocation.parse(attribute);
        this.unit = unit;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    @Nullable
    public static Catalyst byId(String id) {
        for (Catalyst c : VALUES) {
            if (c.id().equals(id)) {
                return c;
            }
        }
        return null;
    }

    @Nullable
    public static Catalyst of(ItemStack stack) {
        for (Catalyst c : VALUES) {
            if (stack.is(c.item)) {
                return c.here() ? c : null;
            }
        }
        return null;
    }

    /** Those that do something here, in the order of their levels. */
    public static List<Catalyst> present() {
        List<Catalyst> out = new ArrayList<>();
        for (Catalyst c : VALUES) {
            if (c.here()) {
                out.add(c);
            }
        }
        return out;
    }

    /** Whether the stat it changes exists: the mod that brings it is here. */
    public boolean here() {
        return Ether.attribute(attribute) != null;
    }

    public Item item() {
        return item;
    }

    /** The alchemist's level that opens it. */
    public int level() {
        return level;
    }

    public Kin kin() {
        return kin;
    }

    public ResourceLocation attribute() {
        return attribute;
    }

    /** Percent of the stat's base for one part of it in an elixir. */
    public double unit() {
        return unit;
    }

    /** «гостроти», as it stands in an elixir's name. */
    public Component of() {
        return Component.translatable("catalyst.mod_template." + id());
    }
}
