package com.example.mod_template.alchemy.ether;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.OilKind;
import com.example.mod_template.alchemy.WeaponOil;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.joml.Vector3f;

/**
 * Fusion for those who cast nothing. More RPG Library adds to a blow a share of the striker's own spell power, so a
 * swordsman without any would get nothing out of a fused weapon. While an oil (or an elixir) of a school works, its power
 * is lent up to a small floor: a mage, who has more of his own, gets the fusion alone. Without that library the blow is
 * dealt here, by the same count.
 */
public final class SchoolPower {

    private static final ResourceLocation LENT = ModTemplate.id("lent_power");
    private static final int EVERY = 5;
    /** Between two fused blows of the same striker, as the library keeps it. */
    private static final int REST = 20;

    private static final Map<Entity, Long> STRUCK = new WeakHashMap<>();

    private SchoolPower() {
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % EVERY == 0) {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    lend(p);
                }
            }
        });
    }

    /** The least power of this school the player strikes with now: his oil's floor, or his elixir's. */
    public static double floor(LivingEntity who, Ether ether) {
        double floor = com.example.mod_template.alchemy.formula.ElixirEffects.floor(who, ether);
        CompoundTag coat = WeaponOil.coat(who.getMainHandItem());
        if (coat != null && OilKind.of(coat.getInt("kind")).ether() == ether) {
            floor = Math.max(floor, OilKind.lent(WeaponOil.grade(coat)));
        }
        return floor;
    }

    public static void lend(ServerPlayer p) {
        for (Ether ether : Ether.values()) {
            Holder<Attribute> power = ether.fuses() ? Ether.attribute(ether.power()) : null;
            AttributeInstance at = power == null ? null : p.getAttribute(power);
            if (at == null) {
                continue;
            }
            double floor = floor(p, ether);
            double lent = floor <= 0 ? 0 : Math.max(0, floor - without(at, LENT));
            AttributeModifier now = at.getModifier(LENT);
            if (Math.abs(lent - (now == null ? 0 : now.amount())) > 0.01) {
                at.removeModifier(LENT);
                if (lent > 0) {
                    at.addTransientModifier(new AttributeModifier(LENT, lent, AttributeModifier.Operation.ADD_VALUE));
                }
            }
        }
    }

    /** What the attribute would be without this one modifier. */
    static double without(AttributeInstance at, ResourceLocation id) {
        double base = at.getBaseValue();
        double share = 0;
        double total = 1;
        for (AttributeModifier m : at.getModifiers()) {
            if (m.id().equals(id)) {
                continue;
            }
            switch (m.operation()) {
                case ADD_VALUE -> base += m.amount();
                case ADD_MULTIPLIED_BASE -> share += m.amount();
                case ADD_MULTIPLIED_TOTAL -> total *= 1 + m.amount();
            }
        }
        return at.getAttribute().value().sanitizeValue(base * (1 + share) * total);
    }

    /** The library deals the fused blow itself when it is here. */
    public static boolean library() {
        return FabricLoader.getInstance().isModLoaded("mrpg_lib") && FabricLoader.getInstance().isModLoaded("spell_power");
    }

    /** A blow with an oil of this school landed: without the library, its fused damage is dealt here, once a second. */
    public static void fused(LivingEntity victim, ServerPlayer striker, Ether ether, double share) {
        long now = victim.level().getGameTime();
        Long last = STRUCK.get(striker);
        if (library() || !ether.fuses() || last != null && now >= last && now - last < REST) {
            return;
        }
        STRUCK.put(striker, now);
        strike(victim, striker, ether, (float) (share * floor(striker, ether)));
    }

    /** Damage of this school, dealt over the blow that brought it: a spell of the RPG Series when it is here, plain magic otherwise. */
    public static void strike(LivingEntity victim, ServerPlayer striker, Ether ether, float amount) {
        if (amount <= 0 || !victim.isAlive()) {
            return;
        }
        int rest = victim.invulnerableTime;
        victim.invulnerableTime = 0;
        DamageSource source = FabricLoader.getInstance().isModLoaded("spell_power") ? Spells.source(ether, striker)
            : striker.damageSources().indirectMagic(striker, striker);
        victim.hurt(source, amount);
        victim.invulnerableTime = Math.max(rest, victim.invulnerableTime);
        puff(victim, ether.color(), 8);
    }

    public static void puff(LivingEntity at, int rgb, int many) {
        if (at.level() instanceof ServerLevel level) {
            level.sendParticles(dust(rgb, 1f), at.getX(), at.getY(0.6), at.getZ(), many, at.getBbWidth() * 0.35, 0.3, at.getBbWidth() * 0.35, 0.02);
        }
    }

    public static DustParticleOptions dust(int rgb, float size) {
        return new DustParticleOptions(new Vector3f((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f), size);
    }

    /** Names of Spell Power stay in here, so the mod runs without it. */
    private static final class Spells {
        static DamageSource source(Ether ether, LivingEntity striker) {
            var school = net.spell_power.api.SpellSchools.getSchool(ether.power().toString());
            return school == null ? striker.damageSources().indirectMagic(striker, striker)
                : net.spell_power.api.SpellDamageSource.create(school, striker);
        }
    }
}
