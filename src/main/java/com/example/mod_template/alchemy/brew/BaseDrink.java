package com.example.mod_template.alchemy.brew;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.BrewedDrinks;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.ledok.potions_ld.items.PercentageHealItem;
import net.ledok.potions_ld.registry.EffectRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;

/** What a drink's base does when it is drunk; every kind of drink passes here, a flask as well as another mod's ale. */
public final class BaseDrink {

    /** An effect that outlasts death: how much of what is left, and until when the drink itself works. */
    private record Kept(int percent, long until) {
        static final Codec<Kept> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("percent").forGetter(Kept::percent), Codec.LONG.fieldOf("until").forGetter(Kept::until)).apply(i, Kept::new));
    }

    private static final AttachmentType<Map<Holder<MobEffect>, Kept>> KEPT = AttachmentRegistry.create(ModTemplate.id("steadfast_drinks"),
        b -> b.persistent(Codec.unboundedMap(MobEffect.CODEC, Kept.CODEC)).initializer(Map::of));

    /** A drink on its way down: the bottle, and what the drinker had before it. */
    private record Sip(ServerPlayer who, ItemStack drink, Map<Holder<MobEffect>, MobEffectInstance> before, boolean hurt) {
    }

    private static Sip sip;

    private BaseDrink() {
    }

    public static void init() {
        ServerPlayerEvents.AFTER_RESPAWN.register((was, now, alive) -> {
            if (!alive) {
                outlast(was, now);
            }
        });
    }

    /** On the server, before the drink is swallowed. */
    public static void begin(LivingEntity who, ItemStack drink) {
        sip = null;
        if (who instanceof ServerPlayer p && !drink.isEmpty() && BrewedDrinks.isDrink(drink)) {
            Map<Holder<MobEffect>, MobEffectInstance> before = new HashMap<>();
            p.getActiveEffectsMap().forEach((effect, e) -> before.put(effect, new MobEffectInstance(e)));
            sip = new Sip(p, drink.copyWithCount(1), before, p.getHealth() < p.getMaxHealth());
        }
    }

    /** And after it, when its own effects are there. */
    public static void end(LivingEntity who) {
        Sip s = sip;
        sip = null;
        if (s != null && s.who == who) {
            swallowed(s.who, s.drink, s.before, s.hurt);
        }
    }

    private static void swallowed(ServerPlayer p, ItemStack drink, Map<Holder<MobEffect>, MobEffectInstance> before, boolean hurt) {
        boolean heals = drink.getItem() instanceof PercentageHealItem;
        if (heals && !hurt) {
            return; // a flask is not opened by one who is whole
        }
        List<MobEffectInstance> given = given(drink);
        BrewBase.Poured base = BrewBase.in(drink);
        keep(p, given, base != null && base.base() == BrewBase.SPIRIT ? base.worth() : 0);
        if (base == null) {
            return;
        }
        switch (base.base()) {
            case RESIN -> {
                for (MobEffectInstance e : given) {
                    MobEffectInstance was = before.get(e.getEffect());
                    int left = was == null || was.isInfiniteDuration() || was.getAmplifier() != e.getAmplifier() ? 0 : was.getDuration();
                    MobEffectInstance now = p.getEffect(e.getEffect());
                    if (now != null && !now.isInfiniteDuration() && now.getAmplifier() == e.getAmplifier()) { // and it does not smoke
                        p.addEffect(new MobEffectInstance(e.getEffect(), BrewBase.steeped(e.getDuration(), left, base.worth()), e.getAmplifier(),
                            e.isAmbient(), false, e.showIcon()));
                    }
                }
            }
            case WINE -> share(p, drink, given, base, heals);
            case DEW -> wash(p, base.worth());
            default -> { } // honey has done its work, spirit waits for its hour
        }
    }

    /** The lasting effects of a drink as its brew makes them. */
    static List<MobEffectInstance> given(ItemStack drink) {
        List<MobEffectInstance> out = new ArrayList<>();
        PotionContents pc = drink.get(DataComponents.POTION_CONTENTS);
        for (MobEffectInstance e : pc != null ? BrewBase.effects(pc) : BrewedDrinks.brewedEffects(drink)) {
            if (!e.getEffect().value().isInstantenous() && !e.isInfiniteDuration() && !e.getEffect().is(EffectRegistry.POTION_SICKNESS)) {
                out.add(e);
            }
        }
        return out;
    }

    /** The shared cup: a part of the good for everyone near. */
    private static void share(ServerPlayer p, ItemStack drink, List<MobEffectInstance> given, BrewBase.Poured base, boolean heals) {
        int cups = 0;
        for (ServerPlayer other : p.serverLevel().players()) {
            if (other == p || !other.isAlive() || other.isSpectator() || other.distanceToSqr(p) > BrewBase.CUP * BrewBase.CUP) {
                continue;
            }
            boolean got = false;
            if (heals && other.getHealth() < other.getMaxHealth() && !other.hasEffect(EffectRegistry.POTION_SICKNESS)) {
                other.heal(other.getMaxHealth() * ((PercentageHealItem) drink.getItem()).healFor(drink) * base.worth() / 200f);
                got = true;
            }
            if (drink.getItem() instanceof com.example.mod_template.alchemy.formula.ElixirItem
                && com.example.mod_template.alchemy.formula.ElixirItem.under(other)) {
                continue; // two elixirs do not work together, and his own is not taken from him
            }
            for (MobEffectInstance e : given) {
                if (e.getEffect().value().getCategory() == MobEffectCategory.BENEFICIAL) {
                    got |= other.addEffect(new MobEffectInstance(e.getEffect(), Math.max(20, e.getDuration() * base.worth() / 100), e.getAmplifier(),
                        e.isAmbient(), e.isVisible(), e.showIcon()), p);
                }
            }
            if (got) {
                cups++;
                p.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, other.getX(), other.getY(0.8), other.getZ(), 5, 0.3, 0.3, 0.3, 0);
                other.displayClientMessage(Component.translatable("message.mod_template.base.shared", p.getDisplayName(), drink.getHoverName()), true);
            }
        }
        if (cups > 0) {
            p.displayClientMessage(Component.translatable("message.mod_template.base.shares", cups), true);
        }
    }

    /** Harmful effects go, the longest first; the price of a healing flask stays. */
    private static void wash(ServerPlayer p, int many) {
        List<MobEffectInstance> bad = new ArrayList<>(p.getActiveEffects().stream()
            .filter(e -> e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL && !e.isInfiniteDuration()
                && !e.getEffect().is(EffectRegistry.POTION_SICKNESS)).toList());
        bad.sort(Comparator.comparingInt(MobEffectInstance::getDuration).reversed());
        for (int i = 0; i < Math.min(many, bad.size()); i++) {
            p.removeEffect(bad.get(i).getEffect());
        }
    }

    /** Notes which effects will outlast death; the same effect from a drink without spirit is not kept any more. */
    private static void keep(ServerPlayer p, List<MobEffectInstance> given, int percent) {
        Map<Holder<MobEffect>, Kept> was = p.getAttachedOrElse(KEPT, Map.of());
        if (given.isEmpty() || percent == 0 && was.isEmpty()) {
            return;
        }
        Map<Holder<MobEffect>, Kept> now = new HashMap<>(was);
        long time = p.level().getGameTime();
        now.values().removeIf(k -> k.until < time);
        for (MobEffectInstance e : given) {
            if (percent > 0) {
                now.put(e.getEffect(), new Kept(percent, time + e.getDuration()));
            } else {
                now.remove(e.getEffect());
            }
        }
        p.setAttached(KEPT, Map.copyOf(now));
    }

    private static void outlast(ServerPlayer was, ServerPlayer now) {
        Map<Holder<MobEffect>, Kept> kept = was.getAttachedOrElse(KEPT, Map.of());
        long time = now.server.overworld().getGameTime();
        Map<Holder<MobEffect>, Kept> on = new HashMap<>();
        kept.forEach((effect, k) -> {
            MobEffectInstance e = was.getActiveEffectsMap().get(effect);
            if (e != null && !e.isInfiniteDuration() && k.until >= time) {
                int ticks = left(e.getDuration(), k.percent);
                if (ticks > 0) {
                    now.addEffect(new MobEffectInstance(effect, ticks, e.getAmplifier(), e.isAmbient(), e.isVisible(), e.showIcon()));
                    on.put(effect, new Kept(k.percent, time + ticks));
                }
            }
        });
        if (!on.isEmpty()) {
            now.setAttached(KEPT, Map.copyOf(on));
            now.displayClientMessage(Component.translatable("message.mod_template.base.outlasted"), true);
        }
    }

    /** What death leaves of an effect; the last moments are not worth it. */
    static int left(int ticks, int percent) {
        int n = Math.round(ticks * percent / 100f);
        return n < 100 ? 0 : n;
    }

    /** For the checks: a drink swallowed as if the player had just emptied the bottle. */
    public static void drink(ServerPlayer p, ItemStack drink) {
        begin(p, drink);
        drink.copy().finishUsingItem(p.level(), p);
        end(p);
    }

    /** For the checks: the effects one life hands over to the next. */
    public static void die(ServerPlayer was, ServerPlayer now) {
        outlast(was, now);
    }
}
