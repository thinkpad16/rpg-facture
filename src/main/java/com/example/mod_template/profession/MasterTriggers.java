package com.example.mod_template.profession;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;

/**
 * What the masters' achievements wait for: a number of deeds, or a level of a profession. Both are asked again when the
 * player joins, so achievements added later are given for what was reached before.
 */
public final class MasterTriggers {

    public static final class DeedTrigger extends SimpleCriterionTrigger<DeedTrigger.Instance> {
        public record Instance(Optional<ContextAwarePredicate> player, Deed deed, int count) implements SimpleInstance {
            public static final Codec<Instance> CODEC = RecordCodecBuilder.create(i -> i.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Instance::player),
                Deed.CODEC.fieldOf("deed").forGetter(Instance::deed),
                Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("count", 1).forGetter(Instance::count)
            ).apply(i, Instance::new));

            boolean met(Deed done, int times) {
                return deed == done && times >= count;
            }
        }

        @Override
        public Codec<Instance> codec() {
            return Instance.CODEC;
        }

        void trigger(ServerPlayer player, Deed deed, int count) {
            trigger(player, i -> i.met(deed, count));
        }
    }

    public static final class LevelTrigger extends SimpleCriterionTrigger<LevelTrigger.Instance> {
        /** {@code professions}: how many of them must be there at once; without {@code profession} any will do. */
        public record Instance(Optional<ContextAwarePredicate> player, Optional<String> profession, int level, int mastery,
                               int professions) implements SimpleInstance {
            private static final Codec<String> PROFESSION = Codec.STRING.validate(id -> Profession.byId(id) != null
                ? com.mojang.serialization.DataResult.success(id)
                : com.mojang.serialization.DataResult.error(() -> "No profession " + id));
            public static final Codec<Instance> CODEC = RecordCodecBuilder.create(i -> i.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Instance::player),
                PROFESSION.optionalFieldOf("profession").forGetter(Instance::profession),
                Codec.intRange(0, Profession.MAX_LEVEL).optionalFieldOf("level", 0).forGetter(Instance::level),
                Codec.intRange(0, PlayerProfessions.MAX_MASTERY).optionalFieldOf("mastery", 0).forGetter(Instance::mastery),
                Codec.intRange(1, Profession.values().length).optionalFieldOf("professions", 1).forGetter(Instance::professions)
            ).apply(i, Instance::new));

            boolean met(PlayerProfessions data) {
                int there = 0;
                for (Profession p : Profession.values()) {
                    PlayerProfessions.Entry e = data.get(p);
                    if (e.chosen() && e.level() >= level && e.mastery() >= mastery
                        && (profession.isEmpty() || p == Profession.byId(profession.get()))) {
                        there++;
                    }
                }
                return there >= professions;
            }
        }

        @Override
        public Codec<Instance> codec() {
            return Instance.CODEC;
        }

        void trigger(ServerPlayer player, PlayerProfessions data) {
            trigger(player, i -> i.met(data));
        }
    }

    public static final DeedTrigger DEED = new DeedTrigger();
    public static final LevelTrigger LEVEL = new LevelTrigger();

    private MasterTriggers() {
    }

    public static void init() {
        Deed.init();
        Registry.register(BuiltInRegistries.TRIGGER_TYPES, ModTemplate.id("deed"), DEED);
        Registry.register(BuiltInRegistries.TRIGGER_TYPES, ModTemplate.id("profession_level"), LEVEL);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> catchUp(handler.getPlayer()));
    }

    private static void catchUp(ServerPlayer player) {
        Deed.BLUEPRINTS.atLeast(player, com.example.mod_template.smith.SmithData.of(player).uniqueForgedCount());
        LEVEL.trigger(player, ProfessionService.get(player));
        for (Deed deed : Deed.values()) {
            int count = deed.count(player);
            if (count > 0) {
                DEED.trigger(player, deed, count);
            }
        }
    }
}
