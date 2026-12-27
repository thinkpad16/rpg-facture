package com.example.mod_template.royal;

import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * A trace: a phial of light a master makes at the royal table. Used with a weapon in the other hand it makes the blade
 * shed the maker's sparks (petals, embers, spice...) when it is carried and swung, for good. It is only a look: no damage,
 * no attribute, nothing the weapon oils ({@code WeaponOil}) or the forge write. A higher mastery of the maker makes it
 * richer. Crouching while using it takes the weapon's trace off and spends nothing.
 */
public final class WeaponTrace extends Item {

    /** On the weapon: {kind, power}. */
    public static final String KEY = "mod_template_trace";
    /** On the phial: the maker's mastery rank. */
    public static final String POWER = "mod_template_trace_power";

    public enum Kind {
        EMBERS(0xFF8A3A), GLITTER(0xFF7AC0), VAPOUR(0x9A5CF0), PETALS(0x7FD45A), CRYSTAL(0x58D0FF), GOLDEN(0xFFCC3A),
        SPICE(0xE07A34), STARFALL(0x8FE6FF);

        private final int color;

        Kind(int color) {
            this.color = color;
        }

        public int color() {
            return color;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** What a weapon carries. */
    public record Trace(Kind kind, int power) {
    }

    private final Kind kind;

    public WeaponTrace(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    @Nullable
    public static Trace of(ItemStack weapon) {
        CustomData data = weapon.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(KEY)) {
            return null;
        }
        CompoundTag tag = data.copyTag().getCompound(KEY);
        try {
            return new Trace(Kind.valueOf(tag.getString("kind").toUpperCase(Locale.ROOT)), Math.max(0, Math.min(5, tag.getInt("power"))));
        } catch (IllegalArgumentException e) {
            return null; // a kind this version does not know
        }
    }

    public static void setPower(ItemStack phial, int rank) {
        if (rank > 0) {
            CustomData.update(DataComponents.CUSTOM_DATA, phial, t -> t.putInt(POWER, rank));
        }
    }

    public static int power(ItemStack phial) {
        CustomData data = phial.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : data.copyTag().getInt(POWER);
    }

    public static void put(ItemStack weapon, Kind kind, int power) {
        CompoundTag tag = new CompoundTag();
        tag.putString("kind", kind.id());
        tag.putInt("power", power);
        CustomData.update(DataComponents.CUSTOM_DATA, weapon, t -> t.put(KEY, tag));
    }

    /** Anything that is swung or shot: it wears out and is not worn. */
    public static boolean weapon(ItemStack stack) {
        return !stack.isEmpty() && stack.isDamageableItem() && !com.example.mod_template.jeweler.Jewel.armor(stack);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack phial = player.getItemInHand(hand);
        ItemStack weapon = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!weapon(weapon)) {
            say(level, player, Component.translatable("message.mod_template.trace.no_weapon").withStyle(ChatFormatting.GRAY));
            return InteractionResultHolder.fail(phial);
        }
        Trace now = of(weapon);
        if (player.isShiftKeyDown()) {
            if (now == null) {
                say(level, player, Component.translatable("message.mod_template.trace.none").withStyle(ChatFormatting.GRAY));
                return InteractionResultHolder.fail(phial);
            }
            if (!level.isClientSide) {
                CustomData.update(DataComponents.CUSTOM_DATA, weapon, t -> t.remove(KEY));
                say(level, player, Component.translatable("message.mod_template.trace.removed", weapon.getHoverName()).withStyle(ChatFormatting.GRAY));
            }
            return InteractionResultHolder.sidedSuccess(phial, level.isClientSide);
        }
        int power = power(phial);
        if (now != null && now.kind() == kind && now.power() >= power) {
            say(level, player, Component.translatable("message.mod_template.trace.same").withStyle(ChatFormatting.GRAY));
            return InteractionResultHolder.fail(phial);
        }
        if (now != null && now.kind() != kind) {
            // a new trace would wipe the old one out: that is the player's own decision
            say(level, player, Component.translatable("message.mod_template.trace.other").withStyle(ChatFormatting.YELLOW));
            return InteractionResultHolder.fail(phial);
        }
        if (!level.isClientSide) {
            put(weapon, kind, power);
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 1.2f);
            say(level, player, Component.translatable("message.mod_template.trace.done", weapon.getHoverName(), getDescription())
                .withStyle(s -> s.withColor(kind.color())));
            if (!player.getAbilities().instabuild) {
                phial.shrink(1);
            }
        }
        return InteractionResultHolder.sidedSuccess(phial, level.isClientSide);
    }

    private static void say(Level level, Player player, Component line) {
        if (!level.isClientSide) {
            player.displayClientMessage(line, true);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.trace." + kind.id()).withStyle(s -> s.withColor(kind.color())));
        int power = power(stack);
        if (power > 0) {
            tooltip.add(Component.translatable("tooltip.mod_template.trace.power", Mastery.roman(power)).withStyle(ChatFormatting.GOLD));
        }
        tooltip.add(Component.translatable("tooltip.mod_template.trace.how").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.trace.look").withStyle(ChatFormatting.DARK_GRAY));
    }
}
