package com.example.mod_template.alchemy;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * A weapon oil brewed at the alchemy table. Use it with the weapon in the other hand: the blade is coated for a number
 * of blows (8, two more a grade above plain, and «Бойові масла» two or four more). Each oil does one thing of its own,
 * stronger with its stars:
 * <ul>
 *   <li>poison — Poison II on what it strikes («Отруйник»: longer);</li>
 *   <li>fire — sets it alight;</li>
 *   <li>frost — Slowness II;</li>
 *   <li>weakness — Weakness I: the target hits softer;</li>
 *   <li>blessed — more damage to the undead.</li>
 * </ul>
 * A blow counts when it lands, however it is dealt (vanilla or Better Combat): see {@code WeaponOilMixin}.
 */
public final class WeaponOil extends Item {

    public static final int POISON = 0;
    public static final int FIRE = 1;
    public static final int FROST = 2;
    public static final int WEAKNESS = 3;
    public static final int BLESSED = 4;
    public static final String KEY = "mod_template_oil";

    /** The kinds' ids, for their lang keys ({@code tooltip.mod_template.oil.<id>}, {@code ...oil.coat.<id>}). */
    private static final String[] IDS = {"poison", "fire", "frost", "weakness", "blessed"};
    private static final ChatFormatting[] COLORS = {ChatFormatting.DARK_GREEN, ChatFormatting.GOLD, ChatFormatting.AQUA,
        ChatFormatting.DARK_PURPLE, ChatFormatting.YELLOW};
    /** Seconds each kind's effect lasts, by the oil's grade (★ .. ★★★★); blessed oil has none, it adds damage. */
    private static final int[][] SECONDS = {
        {4, 5, 6, 8},
        {3, 5, 6, 8},
        {2, 3, 4, 5},
        {4, 6, 8, 10},
        {0, 0, 0, 0}};
    /** Blessed oil: how much more damage (percent) a blow deals to the undead, by grade. */
    private static final int[] BLESSED_PERCENT = {25, 40, 50, 60};

    private final int kind;

    public WeaponOil(int kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    public int kind() {
        return kind;
    }

    public static String id(int kind) {
        return IDS[Math.max(0, Math.min(IDS.length - 1, kind))];
    }

    public static ChatFormatting color(int kind) {
        return COLORS[Math.max(0, Math.min(COLORS.length - 1, kind))];
    }

    /** How long the kind's effect lasts, in seconds, at this grade (0..3), before perks and essence. */
    public static int seconds(int kind, int grade) {
        return SECONDS[Math.max(0, Math.min(SECONDS.length - 1, kind))][Math.max(0, Math.min(3, grade))];
    }

    /** Blessed oil's extra damage to the undead (percent) at this grade (0..3). */
    public static int blessedPercent(int grade) {
        return BLESSED_PERCENT[Math.max(0, Math.min(3, grade))];
    }

    /** Blows a coat lasts: 8, +2 a grade above plain, +2 a rank of «Бойові масла», +3 a rank of the smith's poison groove. */
    public static int hits(int grade, int battleOils, int groove) {
        return 8 + 2 * Math.max(0, grade - 1) + 2 * battleOils + 3 * groove;
    }

    /**
     * Ticks of the effect a coat gives per blow: its kind's seconds at its grade, «Отруйник» +15% a rank on poison, an
     * essence its percent longer.
     */
    public static int effectTicks(int kind, int grade, int poisoner, int essence) {
        float t = seconds(kind, grade) * 20f;
        if (kind == POISON) {
            t *= 1f + 0.15f * poisoner;
        }
        return Math.round(t * (1f + Math.max(0, essence) / 100f));
    }

    /** The number of an oil's tooltip line: percent for blessed and fire oil (which sets nothing alight), seconds for the rest. */
    public static int amount(int kind, int grade) {
        return switch (kind) {
            case BLESSED -> blessedPercent(grade);
            case FIRE -> (int) Math.round(RPG_ATTR_VAL[FIRE][Math.max(0, Math.min(3, grade))] * 100);
            default -> seconds(kind, grade);
        };
    }

    /** RPG attribute modifier ID applied by each weapon oil kind while coated (removed when hits expire). */
    private static final String[] RPG_ATTR_ID = {
        "critical_strike:damage",   // POISON: +crit damage
        "spell_power:fire",         // FIRE: RPG Fire Spell Power (no vanilla ignite!)
        "spell_power:frost",        // FROST: RPG Frost Spell Power
        "critical_strike:chance",   // WEAKNESS: +crit chance
        "spell_power:healing"       // BLESSED: RPG Healing/Holy Spell Power
    };
    private static final double[][] RPG_ATTR_VAL = {
        {0.03, 0.05, 0.07, 0.09},   // POISON
        {0.04, 0.06, 0.08, 0.10},   // FIRE
        {0.04, 0.06, 0.08, 0.10},   // FROST
        {0.02, 0.03, 0.04, 0.05},   // WEAKNESS
        {0.04, 0.06, 0.08, 0.10}    // BLESSED
    };
    private static final net.minecraft.resources.ResourceLocation OIL_MOD_ID =
        com.example.mod_template.ModTemplate.id("weapon_oil_attr");

    private static void syncOilAttribute(ItemStack weapon, int kind, int grade) {
        var existing = weapon.get(DataComponents.ATTRIBUTE_MODIFIERS);
        var builder = net.minecraft.world.item.component.ItemAttributeModifiers.builder();
        if (existing != null) {
            for (var e : existing.modifiers()) {
                if (!e.modifier().id().equals(OIL_MOD_ID)) {
                    builder.add(e.attribute(), e.modifier(), e.slot());
                }
            }
        }
        if (kind >= 0 && kind < RPG_ATTR_ID.length) {
            var attrId = net.minecraft.resources.ResourceLocation.parse(RPG_ATTR_ID[kind]);
            net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.getHolder(attrId).ifPresent(holder -> {
                double val = RPG_ATTR_VAL[kind][Math.max(0, Math.min(3, grade))];
                builder.add(holder,
                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        OIL_MOD_ID, val, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                    net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND);
            });
        }
        weapon.set(DataComponents.ATTRIBUTE_MODIFIERS, builder.build());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack oil = player.getItemInHand(hand);
        ItemStack weapon = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (weapon.getItem() instanceof net.minecraft.world.item.ProjectileWeaponItem) {
            // an oil works on the blow of the blade itself: on a bow it would only be wasted
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.mod_template.oil.ranged"), true);
            }
            return InteractionResultHolder.fail(oil);
        }
        if (weapon.isEmpty() || !weapon.isDamageableItem() || weapon.getItem() instanceof WeaponOil
            || com.example.mod_template.jeweler.Jewel.armor(weapon)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.mod_template.oil.no_weapon"), true);
            }
            return InteractionResultHolder.fail(oil);
        }
        if (!level.isClientSide) {
            CompoundTag prev = coat(weapon);
            int grade = PotionGrade.read(oil).level();
            int hits = com.example.mod_template.alchemy.brew.BrewBase.coats(hits(grade, Alchemy.rank(player, "battle_oils"),
                com.example.mod_template.smith.SmithPerks.mark(weapon, "poison_groove")), com.example.mod_template.alchemy.brew.BrewBase.in(oil));
            CompoundTag tag = new CompoundTag();
            tag.putInt("kind", kind);
            tag.putInt("hits", hits);
            tag.putInt("grade", grade);
            tag.putInt("poisoner", Alchemy.rank(player, "poisoner"));
            tag.putInt("essence", PotionGrade.essence(oil));
            CustomData.update(DataComponents.CUSTOM_DATA, weapon, t -> t.put(KEY, tag));
            syncOilAttribute(weapon, kind, grade);
            player.inventoryMenu.broadcastChanges();
            level.playSound(null, player.blockPosition(), SoundEvents.HONEY_BLOCK_PLACE, SoundSource.PLAYERS, 0.8f, 1.2f);
            if (prev != null && prev.getInt("kind") != kind) {
                player.displayClientMessage(Component.translatable("message.mod_template.oil.coated", weapon.getHoverName(), hits)
                    .withStyle(color(kind)), true);
            } else {
                player.displayClientMessage(Component.translatable("message.mod_template.oil.coated", weapon.getHoverName(), hits)
                    .withStyle(color(kind)), true);
            }
            if (!player.getAbilities().instabuild) {
                oil.shrink(1);
            }
        }
        return InteractionResultHolder.sidedSuccess(oil, level.isClientSide);
    }

    /** The oil on a weapon: {kind, hits, grade, poisoner, essence}, or null. */
    @Nullable
    public static CompoundTag coat(ItemStack weapon) {
        if (weapon == null || weapon.isEmpty()) {
            return null;
        }
        CustomData data = weapon.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty()) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        if (!tag.contains(KEY)) {
            return null;
        }
        CompoundTag c = tag.getCompound(KEY);
        return c.contains("hits") && c.getInt("hits") > 0 ? c : null;
    }

    /** A coat's grade (a coat from before oils kept theirs is plain). */
    public static int grade(CompoundTag coat) {
        return coat.contains("grade") ? coat.getInt("grade") : PotionGrade.PLAIN.level();
    }

    /** The player who struck in melee, or null (a projectile, a spell, the environment). */
    @Nullable
    private static Player meleeAttacker(DamageSource source) {
        return source.getEntity() instanceof Player p && source.getDirectEntity() == p && source.is(DamageTypes.PLAYER_ATTACK)
            ? p : null;
    }

    private static ItemStack weapon(DamageSource source, Player player) {
        ItemStack w = source.getWeaponItem();
        return w != null && !w.isEmpty() ? w : player.getMainHandItem();
    }

    /** Blessed oil: a melee blow on the undead deals its percent more. Called before the damage is dealt. */
    public static float bane(LivingEntity victim, DamageSource source, float amount) {
        if (amount <= 0 || victim.level().isClientSide || !victim.getType().is(EntityTypeTags.UNDEAD)) {
            return amount;
        }
        Player player = meleeAttacker(source);
        CompoundTag coat = player == null ? null : coat(weapon(source, player));
        if (coat == null || coat.getInt("kind") != BLESSED) {
            return amount;
        }
        return amount * (1f + blessedPercent(grade(coat)) / 100f);
    }

    /** A melee blow that landed: the coat does its work on the victim, and one blow of it is used up. */
    public static void struck(LivingEntity victim, DamageSource source) {
        if (!(victim.level() instanceof ServerLevel level)) {
            return;
        }
        Player player = meleeAttacker(source);
        if (!(player instanceof ServerPlayer)) {
            return;
        }
        ItemStack weapon = weapon(source, player);
        CompoundTag coat = coat(weapon);
        if (coat == null) {
            return;
        }
        int kind = coat.getInt("kind");
        int ticks = effectTicks(kind, grade(coat), coat.getInt("poisoner"), coat.getInt("essence"));
        ParticleOptions puff = null;
        switch (kind) {
            case POISON -> victim.addEffect(new MobEffectInstance(MobEffects.POISON, ticks, 1), player);
            case FIRE -> {
                // RPG Fire oil grants spell_power:fire attribute on the weapon + flame feedback (no plain vanilla ignite)
                puff = ParticleTypes.FLAME;
            }
            case FROST -> {
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 1), player);
                puff = ParticleTypes.SNOWFLAKE;
            }
            case WEAKNESS -> victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, 0), player);
            case BLESSED -> puff = victim.getType().is(EntityTypeTags.UNDEAD) ? ParticleTypes.END_ROD : null;
            default -> {
            }
        }
        if (puff != null) {
            level.sendParticles(puff, victim.getX(), victim.getY(0.6), victim.getZ(), 6, 0.25, 0.3, 0.25, 0.02);
        }
        int left = coat.getInt("hits") - 1;
        CustomData.update(DataComponents.CUSTOM_DATA, weapon, t -> {
            if (left <= 0) {
                t.remove(KEY);
            } else {
                t.getCompound(KEY).putInt("hits", left);
            }
        });
        if (left <= 0) {
            syncOilAttribute(weapon, -1, 0);
        }
        player.inventoryMenu.broadcastChanges();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        int grade = PotionGrade.read(stack).level();
        lines.add(Component.translatable("tooltip.mod_template.oil." + id(kind), amount(kind, grade)).withStyle(color(kind)));
        lines.add(Component.translatable("tooltip.mod_template.oil.hits", com.example.mod_template.alchemy.brew.BrewBase.coats(hits(grade, 0, 0),
            com.example.mod_template.alchemy.brew.BrewBase.in(stack))).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.mod_template.oil.how").withStyle(ChatFormatting.DARK_GRAY));
    }
}
