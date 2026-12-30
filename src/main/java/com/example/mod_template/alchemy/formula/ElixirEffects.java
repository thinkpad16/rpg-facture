package com.example.mod_template.alchemy.formula;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.ether.Ether;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * The effects of elixirs: one for each ether, one for each catalyst, one for the spark of a secret formula. An effect's
 * level is how many parts of its stat the elixir holds (I..V). Only one elixir works at a time ({@link ElixirItem}).
 */
public final class ElixirEffects {

    /** Percent a part of an ether gives: to its school's power, and to its fusion with a blow. */
    public static final double POWER = 1.5;
    public static final double FUSE = 4;
    /** Lightning quickens the hand, a soul gives back a part of what it takes: they have no fusion. */
    public static final double STORM_SPEED = 0.6;
    public static final double SOUL_LEECH = 0.4;
    /** The least power a part of an ether lends to one who casts nothing. */
    public static final double FLOOR = 0.8;

    private static final Map<Ether, Holder<MobEffect>> ETHERS = new EnumMap<>(Ether.class);
    private static final Map<Ether, Holder<MobEffect>> SPARKS = new EnumMap<>(Ether.class);
    private static final Map<Catalyst, Holder<MobEffect>> CATALYSTS = new EnumMap<>(Catalyst.class);

    /** A stat of an elixir as it is here. */
    public record Line(Holder<Attribute> attribute, double percent) {
        /** «+4.5% Сила вогняних заклять», in the pack's own words. */
        public Component text() {
            return Component.translatable("tooltip.mod_template.stat", number(percent), Component.translatable(attribute.value().getDescriptionId()));
        }
    }

    private record Part(ResourceLocation attribute, double unit) {
    }

    private ElixirEffects() {
    }

    public static void init() {
        for (Ether e : Ether.values()) {
            List<Part> parts = new ArrayList<>();
            parts.add(new Part(e.power(), POWER));
            if (e.fuse() != null) {
                parts.add(new Part(e.fuse(), FUSE));
            } else if (e == Ether.STORM) {
                parts.add(new Part(ResourceLocation.withDefaultNamespace("generic.attack_speed"), STORM_SPEED));
            } else {
                parts.add(new Part(ResourceLocation.fromNamespaceAndPath("mrpg_lib", "lifesteal_modifier"), SOUL_LEECH));
            }
            ETHERS.put(e, register("ether_" + e.id(), new StatEffect(e.color(), parts)));
            SPARKS.put(e, register("spark_" + e.id(), new StatEffect(e.core(), List.of())));
        }
        for (Catalyst c : Catalyst.values()) {
            CATALYSTS.put(c, register("catalyst_" + c.id(), new StatEffect(0xD9C28A, List.of(new Part(c.attribute(), c.unit())))));
        }
    }

    private static Holder<MobEffect> register(String id, MobEffect effect) {
        return Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, ModTemplate.id(id), effect);
    }

    public static Holder<MobEffect> ether(Ether e) {
        return ETHERS.get(e);
    }

    public static Holder<MobEffect> spark(Ether e) {
        return SPARKS.get(e);
    }

    public static Holder<MobEffect> catalyst(Catalyst c) {
        return CATALYSTS.get(c);
    }

    /** Whether the effect came from an elixir. */
    public static boolean is(Holder<MobEffect> effect) {
        return effect.value() instanceof StatEffect;
    }

    /** What an elixir under this effect holds up the power of the school to, for one who has none. */
    public static double floor(LivingEntity who, Ether e) {
        MobEffectInstance on = ETHERS.isEmpty() || !e.fuses() ? null : who.getEffect(ETHERS.get(e));
        return on == null ? 0 : (on.getAmplifier() + 1) * FLOOR * ElixirRules.strength();
    }

    /** The stats an effect of this level adds, those that exist here. */
    public static List<Line> lines(Holder<MobEffect> effect, int amplifier) {
        List<Line> out = new ArrayList<>();
        if (effect.value() instanceof StatEffect s) {
            for (Part p : s.parts) {
                Holder<Attribute> at = Ether.attribute(p.attribute);
                if (at != null) {
                    out.add(new Line(at, p.unit * (amplifier + 1) * ElixirRules.strength()));
                }
            }
        }
        return out;
    }

    /** 4.5 → «4.5», 4.0 → «4». */
    public static String number(double n) {
        long tenths = Math.round(n * 10);
        return tenths % 10 == 0 ? Long.toString(tenths / 10) : tenths / 10 + "." + Math.abs(tenths % 10);
    }

    /** An effect whose attributes belong to other mods: they are looked up when it works, not when it is made. */
    private static final class StatEffect extends MobEffect {
        private final List<Part> parts;
        /** The rules its numbers were last written by. */
        private int found = -1;

        StatEffect(int color, List<Part> parts) {
            super(MobEffectCategory.BENEFICIAL, color);
            this.parts = parts;
        }

        private void find() {
            int turn = ElixirRules.turn();
            if (found == turn) {
                return;
            }
            found = turn;
            int n = 0;
            for (Part p : parts) {
                Holder<Attribute> at = Ether.attribute(p.attribute);
                ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(this);
                if (at != null && id != null) {
                    addAttributeModifier(at, id.withSuffix("_" + n++), p.unit / 100 * ElixirRules.strength(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
                }
            }
        }

        @Override
        public void addAttributeModifiers(AttributeMap map, int amplifier) {
            find();
            super.addAttributeModifiers(map, amplifier);
        }

        @Override
        public void removeAttributeModifiers(AttributeMap map) {
            find();
            super.removeAttributeModifiers(map);
        }

        @Override
        public void createModifiers(int amplifier, BiConsumer<Holder<Attribute>, AttributeModifier> out) {
            find();
            super.createModifiers(amplifier, out);
        }
    }
}
