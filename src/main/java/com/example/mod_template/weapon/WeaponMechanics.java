package com.example.mod_template.weapon;

import com.example.mod_template.ModTemplate;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.spell_engine.api.entity.SpellEntityPredicates;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.event.SpellHandlers;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.internals.SpellExecution;
import net.spell_engine.internals.impact.SpellImpacts;
import net.spell_engine.internals.target.EntityRelations;
import net.spell_engine.internals.target.SpellTarget;
import net.spell_power.api.SpellPower;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** What the weapon passives need beyond Spell Engine's own words: conditions on charges, health, night and flight, the hex, the step back, the dash. */
public final class WeaponMechanics {
    private static final float STEP_BACK = 5f;
    private static final int DASH_TICKS = 12;
    private static final double DASH_REACH = 1.2;

    /** How full the target's health was before the last weapon blow: a passive fires only after the damage is done. */
    private static final Map<Entity, Float> HEALTH_BEFORE = new WeakHashMap<>();
    /** Who hexed the target, for the burst at its death. */
    private static final Map<Entity, UUID> HEX_OWNER = new WeakHashMap<>();
    /** Bursts wait for the next tick, so that one death inside another's damage never recurses. */
    private static final List<Burst> BURSTS = new ArrayList<>();

    private static final List<LivingEntity> STEPS_BACK = new ArrayList<>();

    /** Rolls that wound whoever they pass. */
    private static final List<Dash> DASHES = new ArrayList<>();

    private static final class Dash {
        final LivingEntity caster;
        final Set<Entity> passed = new HashSet<>();
        AABB at;
        int left = DASH_TICKS;

        Dash(LivingEntity caster) {
            this.caster = caster;
            this.at = caster.getBoundingBox();
        }
    }

    private record Burst(ServerLevel level, LivingEntity body, UUID owner) {
    }

    private WeaponMechanics() {
    }

    static void init() {
        SpellEntityPredicates.register(ModTemplate.id("health_before"), in ->
            in.param() != null && HEALTH_BEFORE.getOrDefault(in.entity(), 0f) >= Float.parseFloat(in.param()) - 1e-4f);
        SpellEntityPredicates.register(ModTemplate.id("stacks"), in -> hasStacks(in.entity(), in.param()));
        SpellEntityPredicates.register(ModTemplate.id("caster_stacks"), in -> hasStacks(in.other(), in.param()));

        SpellEntityPredicates.register(ModTemplate.id("near"), in -> in.other() != null && in.param() != null
            && in.entity().distanceTo(in.other()) <= Float.parseFloat(in.param()));
        SpellEntityPredicates.register(ModTemplate.id("night"), in -> in.entity().level().isNight());
        SpellEntityPredicates.register(ModTemplate.id("airborne"), in -> in.entity() instanceof LivingEntity e && !e.onGround() && !e.isInWater()
            && !e.onClimbable() && !e.isPassenger() && !(e instanceof Player player && player.getAbilities().flying));

        SpellHandlers.registerCustomImpact(ModTemplate.id("dash"), (spell, power, caster, target, context) -> {
            DASHES.removeIf(d -> d.caster == caster);
            DASHES.add(new Dash(caster));
            return new SpellHandlers.ImpactResult(true, false);
        });
        SpellHandlers.registerCustomImpact(ModTemplate.id("hex_owner"), (spell, power, caster, target, context) -> {
            if (target != null) {
                HEX_OWNER.put(target, caster.getUUID());
            }
            return new SpellHandlers.ImpactResult(target != null, false);
        });
        SpellHandlers.registerCustomImpact(ModTemplate.id("step_back"), (spell, power, caster, target, context) -> {
            STEPS_BACK.add(caster); // on the next tick: the blast around the old place goes first
            return new SpellHandlers.ImpactResult(true, false);
        });
        // does nothing to the one in the middle, but the engine starts a cooldown only after something was done to it
        SpellHandlers.registerCustomImpact(ModTemplate.id("anchor"), (spell, power, caster, target, context) -> new SpellHandlers.ImpactResult(true, false));

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (source.getEntity() instanceof LivingEntity && source.isDirect()) {
                HEALTH_BEFORE.put(entity, entity.getHealth() / Math.max(1f, entity.getMaxHealth()));
            }
            return true;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            UUID owner = HEX_OWNER.remove(entity);
            if (owner != null && entity.hasEffect(WeaponEffects.BLOOD_HEX.entry) && entity.level() instanceof ServerLevel level) {
                BURSTS.add(new Burst(level, entity, owner));
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!STEPS_BACK.isEmpty()) {
                List<LivingEntity> steps = List.copyOf(STEPS_BACK);
                STEPS_BACK.clear();
                steps.stream().filter(LivingEntity::isAlive).forEach(WeaponMechanics::stepBack);
            }
            DASHES.removeIf(WeaponMechanics::dash);
            if (BURSTS.isEmpty()) {
                return;
            }
            List<Burst> due = List.copyOf(BURSTS);
            BURSTS.clear();
            due.forEach(WeaponMechanics::burst);
        });
    }

    /** One tick of a roll; true when it is over. */
    private static boolean dash(Dash dash) {
        LivingEntity caster = dash.caster;
        if (!caster.isAlive() || caster.isRemoved() || !(caster.level() instanceof ServerLevel level)) {
            return true;
        }
        AABB now = caster.getBoundingBox();
        boolean jumped = now.getCenter().distanceToSqr(dash.at.getCenter()) > 9; // teleported, not rolled
        AABB path = (jumped ? now : now.minmax(dash.at)).inflate(DASH_REACH, 0.3, DASH_REACH);
        dash.at = now;
        SpellRegistry.from(level).getHolder(ModTemplate.id("hound_dash_cut")).ifPresent(entry -> {
            Spell spell = entry.value();
            for (LivingEntity passed : level.getEntitiesOfClass(LivingEntity.class, path, e -> e != caster && e.isAlive() && !dash.passed.contains(e))) {
                if (EntityRelations.actionAllowed(SpellTarget.FocusMode.AREA, SpellTarget.Intent.HARMFUL, caster, passed) && caster.hasLineOfSight(passed)) {
                    dash.passed.add(passed);
                    SpellImpacts.performImpacts(level, caster, passed, caster, entry, spell.impacts, new SpellExecution.ImpactContext()
                        .power(SpellPower.getSpellPower(spell.school, caster)).position(caster.position()).target(SpellTarget.FocusMode.AREA));
                }
            }
        });
        return --dash.left <= 0;
    }

    private static void burst(Burst burst) {
        if (!(burst.level.getEntity(burst.owner) instanceof LivingEntity owner) || !owner.isAlive()) {
            return;
        }
        SpellRegistry.from(burst.level).getHolder(ModTemplate.id("blood_hex_burst")).ifPresent(entry -> {
            Spell spell = entry.value();
            SpellImpacts.lookupAndPerformAreaImpact(spell.area_impact, entry, owner, burst.body, burst.body, spell.impacts,
                new SpellExecution.ImpactContext().power(SpellPower.getSpellPower(spell.school, owner)).position(burst.body.position()), false);
        });
    }

    /** param: "effect|stacks" - the entity carries the effect with at least that many stacks. */
    private static boolean hasStacks(Entity entity, String param) {
        if (!(entity instanceof LivingEntity living) || param == null) {
            return false;
        }
        int bar = param.indexOf('|');
        Holder<MobEffect> effect = BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(param.substring(0, bar))).orElse(null);
        MobEffectInstance instance = effect == null ? null : living.getEffect(effect);
        return instance != null && instance.getAmplifier() + 1 >= Integer.parseInt(param.substring(bar + 1));
    }

    /** Moves the wielder back from where they look, up to the first wall, and only onto ground they can stand on. */
    private static void stepBack(LivingEntity caster) {
        float yaw = caster.getYRot() * Mth.DEG_TO_RAD;
        Vec3 back = new Vec3(Mth.sin(yaw), 0, -Mth.cos(yaw));
        Vec3 best = null;
        for (float d = 1f; d <= STEP_BACK; d += 0.5f) {
            Vec3 at = standing(caster, caster.position().add(back.scale(d)));
            if (at == null) {
                break;
            }
            best = at;
        }
        if (best == null) {
            return;
        }
        caster.teleportTo(best.x, best.y, best.z);
        caster.fallDistance = 0f;
    }

    private static Vec3 standing(LivingEntity caster, Vec3 at) {
        for (int dy : new int[] {0, 1, -1}) {
            Vec3 pos = at.add(0, dy, 0);
            AABB box = caster.getDimensions(caster.getPose()).makeBoundingBox(pos);
            if (caster.level().noCollision(caster, box) && !caster.level().containsAnyLiquid(box)
                && !caster.level().getBlockState(BlockPos.containing(pos.x, pos.y - 0.1, pos.z)).getCollisionShape(caster.level(), BlockPos.containing(pos.x, pos.y - 0.1, pos.z)).isEmpty()) {
                return pos;
            }
        }
        return null;
    }
}
