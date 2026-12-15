package com.example.mod_template.smith;

import com.example.mod_template.ModTemplate;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.server.MinecraftServer;

/**
 * What forged pieces do in a fight, read from their maker's mark: the weapon's keen edge, its sharpening and its thirst
 * for blood; the armour's plate, scales, spikes and fire-proofing (each piece a quarter); the unbreakable set's aura.
 */
public final class SmithCombat {

    public static final String SHARP = "mod_template_sharp";
    private static final ThreadLocal<Boolean> REFLECTING = ThreadLocal.withInitial(() -> false);

    private SmithCombat() {
    }

    /** How many worn armour pieces carry a perk, and its highest rank. */
    private static float share(LivingEntity wearer, String perk) {
        float s = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            s += SmithPerks.mark(wearer.getItemBySlot(slot), perk) / 4f;
        }
        return s;
    }

    public static float sharpBonus(ItemStack weapon) {
        CustomData d = weapon.get(DataComponents.CUSTOM_DATA);
        return d == null ? 0f : d.copyTag().getCompound(SHARP).getFloat("bonus");
    }

    public static int sharpHits(ItemStack weapon) {
        CustomData d = weapon.get(DataComponents.CUSTOM_DATA);
        return d == null ? 0 : d.copyTag().getCompound(SHARP).getInt("hits");
    }

    private static void wearSharp(ItemStack weapon) {
        CustomData.update(DataComponents.CUSTOM_DATA, weapon, t -> {
            var s = t.getCompound(SHARP);
            int hits = s.getInt("hits") - 1;
            if (hits <= 0) {
                t.remove(SHARP);
            } else {
                s.putInt("hits", hits);
                t.put(SHARP, s);
            }
        });
    }

    /** The damage a living thing takes, after the smith's work on both sides. */
    public static float hurt(LivingEntity victim, DamageSource source, float amount) {
        if (amount <= 0 || REFLECTING.get() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return amount;
        }
        boolean melee = source.getDirectEntity() instanceof LivingEntity && source.getDirectEntity() == source.getEntity();
        if (source.getEntity() instanceof Player attacker && !attacker.level().isClientSide) {
            ItemStack weapon = attacker.getMainHandItem();
            if (melee) {
                float sharp = sharpBonus(weapon);
                if (sharp > 0) {
                    amount *= 1 + sharp;
                    wearSharp(weapon);
                }
                int keen = SmithPerks.mark(weapon, "keen_edge");
                if (keen > 0 && attacker.getRandom().nextInt(100) < 2 * keen) {
                    amount *= 1.5f;
                    attacker.level().playSound(null, victim.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1f, 1.1f);
                }
                if (SmithPerks.mark(weapon, "blood_on_steel") > 0) {
                    attacker.heal(amount * 0.05f);
                }
            } else if (source.is(DamageTypeTags.IS_PROJECTILE)) {
                amount *= 1 + 0.1f * SmithPerks.rank(attacker, "bows_and_crossbows");
            }
        }
        if (source.is(DamageTypeTags.IS_FIRE)) {
            amount *= 1 - 0.1f * share(victim, "fireproof");
        }
        if (melee) {
            float dodge = 0.05f * share(victim, "scale_armor");
            if (dodge > 0 && victim.getRandom().nextFloat() < dodge) {
                victim.level().playSound(null, victim.blockPosition(), SoundEvents.ARMOR_EQUIP_CHAIN.value(), SoundSource.PLAYERS, 1f, 1.6f);
                return 0f;
            }
            amount *= 1 - 0.05f * share(victim, "heavy_plate");
            float spikes = 0.10f * share(victim, "spikes");
            if (spikes > 0 && source.getEntity() instanceof LivingEntity attacker) {
                REFLECTING.set(true);
                try {
                    attacker.hurt(victim.damageSources().thorns(victim), amount * spikes);
                } finally {
                    REFLECTING.set(false);
                }
            }
        }
        return amount;
    }

    /** «Незламний»: marked armour never wears past its last point. */
    public static int spareBreak(ItemStack stack, int amount) {
        amount = SmithOil.wear(stack, amount); // an oiled piece: the coat may spare the metal
        if (amount > 0 && SmithPerks.mark(stack, "unbreakable") > 0 && stack.isDamageableItem()) {
            return Math.max(0, Math.min(amount, stack.getMaxDamage() - 1 - stack.getDamageValue()));
        }
        return amount;
    }

    /** The unbreakable set's aura: two or more pieces give the wearer's allies within 8 blocks +10% armour. */
    static void aura(MinecraftServer server) {
        Set<UUID> now = new HashSet<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (share(p, "unbreakable") >= 0.5f) {
                for (ServerPlayer o : p.serverLevel().players()) {
                    if (o != p && o.distanceToSqr(p) <= 64) {
                        now.add(o.getUUID());
                    }
                }
            }
        }
        var id = ModTemplate.id("unbreakable_aura");
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            AttributeInstance armor = p.getAttribute(Attributes.ARMOR);
            if (armor == null) {
                continue;
            }
            boolean in = now.contains(p.getUUID());
            if (in && armor.getModifier(id) == null) {
                armor.addTransientModifier(new AttributeModifier(id, 0.10, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            } else if (!in && armor.getModifier(id) != null) {
                armor.removeModifier(id);
            }
        }
    }
}
