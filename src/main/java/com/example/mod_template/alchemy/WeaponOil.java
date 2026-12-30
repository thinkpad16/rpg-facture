package com.example.mod_template.alchemy;

import com.example.mod_template.alchemy.ether.SchoolPower;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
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
 * A weapon oil: rubbed into the weapon in the other hand, it works for some blows. Its kind ({@link OilKind}) says which
 * stats of the RPG Series it adds: a fused school for the oils of an ether, a chance or a number for the rest; poison,
 * frost, weakness and blessing do a little of their own as well. A coat is kept on the weapon under {@link #KEY}.
 * A blow counts when it lands, however it is dealt (vanilla, Better Combat, an arrow of the oiled bow): see
 * {@code WeaponOilMixin}.
 */
public final class WeaponOil extends Item {

    public static final int POISON = 0;
    public static final int FIRE = 1;
    public static final int FROST = 2;
    public static final int WEAKNESS = 3;
    public static final int BLESSED = 4;
    public static final String KEY = "mod_template_oil";

    /** How long it is rubbed in. */
    public static final int RUB_TICKS = 28;

    /** Seconds the effect of a blow lasts, by the oil's grade (★ .. ★★★★): poison, slowness, weakness. */
    private static final int[] POISON_SECONDS = {4, 5, 6, 8};
    private static final int[] FROST_SECONDS = {1, 2, 3, 4};
    private static final int[] WEAKNESS_SECONDS = {4, 6, 8, 10};
    /** Blessed oil: how much more damage (percent) a blow deals to the undead, by grade. */
    private static final int[] BLESSED_PERCENT = {15, 20, 25, 30};

    private final int kind;

    public WeaponOil(int kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    public int kind() {
        return kind;
    }

    public static String id(int kind) {
        return OilKind.of(kind).id();
    }

    public static ChatFormatting color(int kind) {
        return OilKind.of(kind).style();
    }

    /** How long the kind's effect lasts, in seconds, at this grade (0..3), before perks and essence; 0 when it has none. */
    public static int seconds(int kind, int grade) {
        int g = Math.max(0, Math.min(3, grade));
        return switch (kind) {
            case POISON -> POISON_SECONDS[g];
            case FROST -> FROST_SECONDS[g];
            case WEAKNESS -> WEAKNESS_SECONDS[g];
            default -> 0;
        };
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

    /** The number of an oil's own line: seconds of its effect, percent for blessed oil; 0 when the line has none. */
    public static int amount(int kind, int grade) {
        return kind == BLESSED ? blessedPercent(grade) : seconds(kind, grade);
    }

    private static final net.minecraft.resources.ResourceLocation OIL_MOD_ID =
        com.example.mod_template.ModTemplate.id("weapon_oil_attr");

    private static void syncOilAttribute(ItemStack weapon, int kind, int grade) {
        var existing = weapon.get(DataComponents.ATTRIBUTE_MODIFIERS);
        var builder = net.minecraft.world.item.component.ItemAttributeModifiers.builder();
        if (existing != null) {
            for (var e : existing.modifiers()) {
                if (!e.modifier().id().getNamespace().equals(OIL_MOD_ID.getNamespace()) || !e.modifier().id().getPath().startsWith(OIL_MOD_ID.getPath())) {
                    builder.add(e.attribute(), e.modifier(), e.slot());
                }
            }
        }
        if (kind >= 0) {
            int n = 0;
            for (OilKind.Line line : OilKind.of(kind).lines(grade)) {
                var id = n++ == 0 ? OIL_MOD_ID : OIL_MOD_ID.withSuffix("_" + n);
                builder.add(line.attribute(), new net.minecraft.world.entity.ai.attributes.AttributeModifier(id, line.percent() / 100.0,
                    net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                    net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND);
            }
        }
        weapon.set(DataComponents.ATTRIBUTE_MODIFIERS, builder.build());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack oil = player.getItemInHand(hand);
        if (!takes(player.getItemInHand(other(hand)))) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.mod_template.oil.no_weapon"), true);
            }
            return InteractionResultHolder.fail(oil);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(oil);
    }

    private static InteractionHand other(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    /** Whether this is a weapon (or a tool) an oil can be rubbed into; a bow carries it to its arrows. */
    public static boolean takes(ItemStack weapon) {
        return !weapon.isEmpty() && weapon.isDamageableItem() && !(weapon.getItem() instanceof WeaponOil)
            && !com.example.mod_template.jeweler.Jewel.armor(weapon);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return RUB_TICKS;
    }

    @Override
    public net.minecraft.world.item.UseAnim getUseAnimation(ItemStack stack) {
        return net.minecraft.world.item.UseAnim.BRUSH;
    }

    /** Rubbing: a drop of the oil falls and the rag goes along the blade. */
    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack oil, int left) {
        if (!(user instanceof Player player) || !takes(player.getItemInHand(other(player.getUsedItemHand())))) {
            user.releaseUsingItem();
            return;
        }
        if (left % 7 == 0) {
            level.playSound(player, player.blockPosition(), SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.PLAYERS, 0.5f, 1.1f + 0.05f * (RUB_TICKS - left));
        }
        if (level.isClientSide && left % 2 == 0) {
            var look = player.getViewVector(1f);
            var at = player.getEyePosition().add(look.scale(0.6)).add(0, -0.35, 0);
            level.addParticle(SchoolPower.dust(OilKind.of(kind).color(), 0.6f),
                at.x + (level.random.nextDouble() - 0.5) * 0.4, at.y, at.z + (level.random.nextDouble() - 0.5) * 0.4, 0, -0.04, 0);
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack oil, Level level, LivingEntity user) {
        if (user instanceof ServerPlayer player) {
            rub(player, player.getUsedItemHand());
        }
        return oil;
    }

    /** Coats the weapon in the other hand with the oil in this one; false when there is nothing to coat. */
    public static boolean rub(ServerPlayer player, InteractionHand hand) {
        ItemStack oil = player.getItemInHand(hand);
        ItemStack weapon = player.getItemInHand(other(hand));
        if (!(oil.getItem() instanceof WeaponOil item) || !takes(weapon)) {
            return false;
        }
        int kind = item.kind;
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
        player.level().playSound(null, player.blockPosition(), SoundEvents.HONEY_BLOCK_PLACE, SoundSource.PLAYERS, 0.8f, 1.2f);
        player.displayClientMessage(Component.translatable("message.mod_template.oil.coated", weapon.getHoverName(), hits)
            .withStyle(color(kind)), true);
        if (!player.getAbilities().instabuild) {
            oil.shrink(1);
        }
        return true;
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

    /** The player whose own weapon struck: a melee blow, or an arrow (a spell and the environment are nobody's). */
    @Nullable
    private static Player striker(DamageSource source) {
        if (!(source.getEntity() instanceof Player p)) {
            return null;
        }
        return source.getDirectEntity() == p && source.is(DamageTypes.PLAYER_ATTACK)
            || source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow ? p : null;
    }

    private static ItemStack weapon(DamageSource source, Player player) {
        ItemStack w = source.getWeaponItem();
        // an arrow remembers a copy of its bow: the coat is on the one in hand
        return source.getDirectEntity() == player && w != null && !w.isEmpty() ? w : player.getMainHandItem();
    }

    /** Blessed oil: a blow on the undead deals its percent more. Called before the damage is dealt. */
    public static float bane(LivingEntity victim, DamageSource source, float amount) {
        if (amount <= 0 || victim.level().isClientSide || !victim.getType().is(EntityTypeTags.UNDEAD)) {
            return amount;
        }
        Player player = striker(source);
        CompoundTag coat = player == null ? null : coat(weapon(source, player));
        if (coat == null || coat.getInt("kind") != BLESSED) {
            return amount;
        }
        return amount * (1f + blessedPercent(grade(coat)) / 100f);
    }

    /** A blow that landed: the coat does its work on the victim, and one blow of it is used up. */
    public static void struck(LivingEntity victim, DamageSource source) {
        if (!(victim.level() instanceof ServerLevel) || !(striker(source) instanceof ServerPlayer player) || player == victim) {
            return;
        }
        ItemStack weapon = weapon(source, player);
        CompoundTag coat = coat(weapon);
        if (coat == null) {
            return;
        }
        int kind = coat.getInt("kind");
        int grade = grade(coat);
        OilKind oil = OilKind.of(kind);
        int ticks = effectTicks(kind, grade, coat.getInt("poisoner"), coat.getInt("essence"));
        switch (kind) {
            case POISON -> victim.addEffect(new MobEffectInstance(MobEffects.POISON, ticks, 0), player);
            case FROST -> victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 0), player);
            case WEAKNESS -> victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, 0), player);
            default -> {
            }
        }
        if (oil.ether() != null) {
            SchoolPower.fused(victim, player, oil.ether(), OilKind.fuse(grade) / 100.0 * (1 + coat.getInt("essence") / 100.0));
        }
        SchoolPower.puff(victim, oil.color(), 5);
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

    /** What an oil does: its own line, the stats it adds, and what is lent to one without power. */
    public static List<Component> lines(int kind, int grade) {
        List<Component> out = new java.util.ArrayList<>();
        OilKind oil = OilKind.of(kind);
        out.add(Component.translatable("tooltip.mod_template.oil." + oil.id(), amount(kind, grade)).withStyle(oil.style()));
        for (OilKind.Line line : oil.lines(grade)) {
            out.add(line.text().copy().withStyle(ChatFormatting.BLUE));
        }
        if (oil.ether() != null) {
            out.add(Component.translatable("tooltip.mod_template.oil.lent", (int) OilKind.lent(grade)).withStyle(ChatFormatting.GRAY));
        }
        return out;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        int grade = PotionGrade.read(stack).level();
        lines.addAll(lines(kind, grade));
        lines.add(Component.translatable("tooltip.mod_template.oil.hits", com.example.mod_template.alchemy.brew.BrewBase.coats(hits(grade, 0, 0),
            com.example.mod_template.alchemy.brew.BrewBase.in(stack))).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.mod_template.oil.how").withStyle(ChatFormatting.DARK_GRAY));
    }
}
