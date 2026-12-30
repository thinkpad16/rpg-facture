package com.example.mod_template.alchemy.formula;

import com.example.mod_template.alchemy.PotionGrade;
import com.example.mod_template.alchemy.ether.Ether;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * A bottle of an elixir. It carries its formula and its effects written out, so the brewer's perks, an essence, a base
 * and the alembic work on it as on any potion. Two elixirs never work together: a new one drives the old one out.
 */
public final class ElixirItem extends PotionItem {

    /** In the custom data: the formula's id, and the number of the secret one it turned out to be. */
    public static final String FORMULA = "mod_template_formula";
    public static final String SECRET = "mod_template_secret";

    public ElixirItem(Properties properties) {
        super(properties);
    }

    /** A bottle of this formula at a quality (0..3), its effects this many times as long. */
    public static ItemStack make(Formula f, int grade, float time) {
        ItemStack out = new ItemStack(com.example.mod_template.alchemy.ether.EtherContent.ELIXIR);
        CustomData.update(DataComponents.CUSTOM_DATA, out, t -> t.putString(FORMULA, f.id().toString()));
        fill(out, f, grade, time, 0);
        return out;
    }

    /** Writes the effects by the quality: a better brew holds more parts of each stat, never more than five. */
    public static void fill(ItemStack stack, Formula f, int grade, float time, int more) {
        int ticks = Math.round(ElixirRules.ticks() * time * (f.twist() == Formula.Twist.LONGER ? 1.25f : 1f));
        List<MobEffectInstance> in = new ArrayList<>();
        in.add(new MobEffectInstance(ElixirEffects.ether(f.ether()), ticks, Math.min(4, grade + more), false, false, true));
        in.add(quiet(ElixirEffects.catalyst(f.first()), ticks, Math.min(4, f.parts(grade) + more)));
        if (f.second() != null) {
            in.add(quiet(ElixirEffects.catalyst(f.second()), ticks, Math.min(4, f.parts(grade) + more)));
        }
        if (secret(stack) >= 0) {
            in.add(quiet(ElixirEffects.spark(f.ether()), ticks, 0));
        }
        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(f.ether().color()), in));
    }

    /** One icon on the screen is enough for an elixir: the ether's; the rest stand in the inventory's list. */
    private static MobEffectInstance quiet(Holder<MobEffect> effect, int ticks, int amplifier) {
        return new MobEffectInstance(effect, ticks, amplifier, false, false, false);
    }

    @Nullable
    public static Formula formula(ItemStack stack) {
        CustomData data = stack.getItem() instanceof ElixirItem ? stack.get(DataComponents.CUSTOM_DATA) : null;
        if (data == null || !data.contains(FORMULA)) {
            return null;
        }
        ResourceLocation id = ResourceLocation.tryParse(data.copyTag().getString(FORMULA));
        return id == null ? null : Formula.of(id);
    }

    /** The number of the secret formula it is, -1 when it is none. */
    public static int secret(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null || !data.contains(SECRET) ? -1 : data.copyTag().getInt(SECRET);
    }

    @Override
    public Component getName(ItemStack stack) {
        int secret = secret(stack);
        Formula f = formula(stack);
        return secret >= 0 ? Secrets.title(secret).copy().withStyle(ChatFormatting.LIGHT_PURPLE) : f != null ? f.title() : super.getName(stack);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return secret(stack) >= 0;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
        Formula f = formula(stack);
        if (!level.isClientSide && f != null) {
            clear(who);
        }
        ItemStack left = super.finishUsingItem(stack, level, who);
        if (who instanceof ServerPlayer p && f != null) {
            twist(p, f.twist());
        }
        return left;
    }

    /** An elixir's effects go, all of them. */
    public static void clear(LivingEntity who) {
        for (MobEffectInstance e : List.copyOf(who.getActiveEffects())) {
            if (ElixirEffects.is(e.getEffect())) {
                who.removeEffect(e.getEffect());
            }
        }
    }

    /** Whether an elixir is at work on them. */
    public static boolean under(LivingEntity who) {
        return who.getActiveEffects().stream().anyMatch(e -> ElixirEffects.is(e.getEffect()));
    }

    private static void twist(ServerPlayer p, Formula.Twist twist) {
        switch (twist) {
            case HEALS -> p.heal(4f);
            case CLEANS -> {
                p.clearFire();
                p.getActiveEffects().stream().filter(e -> e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL && !e.isInfiniteDuration()
                        && !e.getEffect().is(net.ledok.potions_ld.registry.EffectRegistry.POTION_SICKNESS))
                    .max(Comparator.comparingInt(MobEffectInstance::getDuration)).ifPresent(e -> p.removeEffect(e.getEffect()));
            }
            case SHIELDS -> p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 60 * 20, 0, false, false, true));
            case DASH -> p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 12 * 20, 1, false, false, true));
            default -> { } // longer is in the bottle, quick is in the swallowing
        }
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity who) {
        Formula f = formula(stack);
        int ticks = super.getUseDuration(stack, who);
        return f != null && f.twist() == Formula.Twist.QUICK ? Math.max(4, ticks / 2) : ticks;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Formula f = formula(stack);
        PotionContents pc = stack.get(DataComponents.POTION_CONTENTS);
        if (f == null || pc == null) {
            super.appendHoverText(stack, context, lines, flag);
            return;
        }
        if (secret(stack) >= 0) {
            lines.add(f.title().copy().withStyle(ChatFormatting.DARK_GRAY));
        }
        int ticks = 0;
        for (MobEffectInstance e : pc.getAllEffects()) {
            ticks = Math.max(ticks, e.getDuration());
            for (ElixirEffects.Line line : ElixirEffects.lines(e.getEffect(), e.getAmplifier())) {
                lines.add(line.text().copy().withStyle(e.getEffect() == ElixirEffects.ether(f.ether()) ? f.ether().style() : ChatFormatting.BLUE));
            }
        }
        lines.add(f.twist().line().copy().withStyle(ChatFormatting.GRAY));
        if (secret(stack) >= 0) {
            lines.add(spark(f.ether()).copy().withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        lines.add(Component.translatable("tooltip.mod_template.elixir.time", ticks / 1200, String.format(java.util.Locale.ROOT, "%02d", ticks / 20 % 60))
            .withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.mod_template.elixir.alone").withStyle(ChatFormatting.DARK_GRAY));
    }

    public static Component spark(Ether e) {
        return Component.translatable("tooltip.mod_template.spark." + e.id());
    }

    /** The grade a brew of the table gives an elixir: its parts and its time; the brewer's perks as on a potion. */
    public static void bake(ItemStack stack, PotionGrade grade, float time, int more) {
        Formula f = formula(stack);
        if (f != null) {
            fill(stack, f, grade.level(), time, more);
            if (more > 0) {
                PotionGrade.flag(stack, PotionGrade.AMP_BOOST);
            }
        }
    }
}
