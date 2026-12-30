package com.example.mod_template.alchemy.formula;

import com.example.mod_template.alchemy.ether.Ether;
import com.example.mod_template.alchemy.ether.SchoolPower;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;

/**
 * The spark of a secret formula: a small thing its elixir does besides the stats, one for each ether. None of them is a
 * stronger blow; each is a comfort one gets used to.
 */
public final class Sparks {

    private static final int SECOND = 20;
    /** The second breath and the stone skin come back after so long. */
    private static final int BREATH_REST = 180 * SECOND;
    private static final int STONE_REST = 45 * SECOND;

    private static final Map<ServerPlayer, long[]> RESTS = new WeakHashMap<>();

    private Sparks() {
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % SECOND == 0) {
                server.getPlayerList().getPlayers().forEach(Sparks::second);
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((dead, source) -> {
            if (source.getEntity() instanceof ServerPlayer p && p != dead && dead instanceof Enemy) {
                if (has(p, Ether.STORM)) {
                    p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 4 * SECOND, 1, false, false, true));
                }
                if (has(p, Ether.SOUL)) {
                    p.heal(2f);
                    SchoolPower.puff(p, Ether.SOUL.color(), 6);
                }
            }
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((hurt, source, amount) ->
            !(hurt instanceof ServerPlayer p && source.is(DamageTypeTags.IS_FIRE) && source.getEntity() == null
                && source.is(net.minecraft.world.damagesource.DamageTypes.ON_FIRE) && has(p, Ether.FIRE)));
        ServerLivingEntityEvents.AFTER_DAMAGE.register((hurt, source, dealt, taken, blocked) -> {
            if (!(hurt instanceof ServerPlayer p) || !p.isAlive()) {
                return;
            }
            if (has(p, Ether.FROST) && source.getDirectEntity() instanceof LivingEntity foe && foe != p) {
                foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 2 * SECOND, 0), p);
                SchoolPower.puff(foe, Ether.FROST.color(), 6);
            }
            if (has(p, Ether.LIFE) && p.getHealth() < p.getMaxHealth() * 0.25f && rested(p, 0, BREATH_REST)) {
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 6 * SECOND, 1, false, false, true));
                p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.5f, 1.6f);
                SchoolPower.puff(p, Ether.LIFE.color(), 16);
            }
        });
    }

    public static boolean has(LivingEntity who, Ether ether) {
        return who.hasEffect(ElixirEffects.spark(ether));
    }

    /** How much of a fall is left for one with the spark of air. */
    public static float fall(LivingEntity who, float damage) {
        return who instanceof ServerPlayer && has(who, Ether.AIR) ? damage * 0.5f : damage;
    }

    private static void second(ServerPlayer p) {
        if (has(p, Ether.WATER) && p.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) {
            p.setAirSupply(p.getMaxAirSupply());
        }
        if (has(p, Ether.ARCANE)) {
            for (Mob m : p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(14), m -> m.getTarget() == p)) {
                m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 2 * SECOND, 0, false, false), p);
            }
        }
        if (has(p, Ether.EARTH) && p.getAbsorptionAmount() <= 0 && rested(p, 1, STONE_REST)) {
            p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, STONE_REST, 0, false, false, true));
        }
    }

    /** Whether the thing has rested since it last came, and if so it comes now. */
    private static boolean rested(ServerPlayer p, int which, int rest) {
        long now = p.serverLevel().getGameTime();
        long[] at = RESTS.computeIfAbsent(p, k -> new long[]{Long.MIN_VALUE / 2, Long.MIN_VALUE / 2});
        if (now >= at[which] && now - at[which] < rest) {
            return false;
        }
        at[which] = now;
        return true;
    }
}
