package com.example.mod_template.smith;

import com.example.mod_template.forge.QuenchBarrelBlock;
import com.example.mod_template.forge.QuenchBarrelBlockEntity;
import com.example.mod_template.profession.Deed;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.Refuse;
import com.example.mod_template.registry.ModSounds;
import com.example.mod_template.unlock.Unlocks;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * The special quench. An infusion (an alchemist's weapon oil with star and royal materials, made at the master's table)
 * is poured into an empty barrel instead of water; a blacksmith dips a finished weapon in it and the weapon keeps one
 * small property for good. One property a weapon: another infusion replaces it. The property answers a landed blow, not
 * more often than once in {@link #COOLDOWN} ticks for the one who strikes; there are no chances in it.
 */
public final class Tempering {

    /** On the weapon: the kind's id. Not an oil: neither {@link SmithOil#KEY} nor the alchemist's coat touches it. */
    public static final String KEY = "mod_template_temper";
    public static final int LEVEL = 30;
    public static final int COOLDOWN = 160;
    public static final int SLOW_TICKS = 50;
    /** Fire of the special quench: this much damage, or this share of the striker's own fire power when that is more. */
    public static final float FLAME_DAMAGE = 3f;
    public static final float FLAME_SHARE = 0.25f;
    public static final float HEAL = 2f;

    public enum Kind {
        ICE(0x7FC8FF, ChatFormatting.AQUA, ParticleTypes.SNOWFLAKE),
        FLAME(0xFF8A3A, ChatFormatting.GOLD, ParticleTypes.FLAME),
        SOUL(0xC9F0E0, ChatFormatting.GREEN, ParticleTypes.SOUL);

        private final int color;
        private final ChatFormatting style;
        private final SimpleParticleType puff;

        Kind(int color, ChatFormatting style, SimpleParticleType puff) {
            this.color = color;
            this.style = style;
            this.puff = puff;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** RRGGBB of the infusion in the barrel. */
        public int color() {
            return color;
        }

        /** «Крижаний гарт: ...», the line a weapon and an infusion carry. */
        public Component line() {
            return Component.translatable("tooltip.mod_template.temper." + id(), COOLDOWN / 20).withStyle(style);
        }

        @Nullable
        public static Kind byId(String id) {
            for (Kind k : values()) {
                if (k.id().equals(id)) {
                    return k;
                }
            }
            return null;
        }
    }

    /** The bottle that is poured into the barrel. */
    public static final class Infusion extends Item {
        private final Kind kind;

        public Infusion(Kind kind, Properties properties) {
            super(properties);
            this.kind = kind;
            INFUSIONS.put(kind, this);
        }

        public Kind kind() {
            return kind;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines, TooltipFlag flag) {
            lines.add(kind.line());
            lines.add(Component.translatable("tooltip.mod_template.temper.how").withStyle(ChatFormatting.GRAY));
        }
    }

    private static final Map<Kind, Infusion> INFUSIONS = new EnumMap<>(Kind.class);
    /** The game tick each player's property may answer again. */
    private static final Map<Player, Long> READY = new WeakHashMap<>();

    private Tempering() {
    }

    public static ItemStack infusion(Kind kind) {
        Infusion item = INFUSIONS.get(kind);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    /** The property a weapon was quenched with, or null. */
    @Nullable
    public static Kind of(ItemStack weapon) {
        CustomData data = weapon.get(DataComponents.CUSTOM_DATA);
        return data == null || !data.contains(KEY) ? null : Kind.byId(data.copyTag().getString(KEY));
    }

    /** A whole melee weapon: neither a blank nor a piece that still waits for its edge or its oil. */
    public static boolean takes(ItemStack stack) {
        return !ForgeWork.isBlank(stack) && !ForgeWork.isFinishing(stack) && SmithWorld.weapon(stack);
    }

    /**
     * The barrel used with something in hand, as far as the special quench goes; false when it is an ordinary barrel's
     * matter. Runs on both sides, changes things on the server only.
     */
    public static boolean use(QuenchBarrelBlockEntity barrel, BlockState state, Level level, BlockPos pos, Player user,
                              InteractionHand hand, ItemStack stack) {
        Kind inside = barrel.infusion();
        if (inside == null && !(stack.getItem() instanceof Infusion)) {
            return false;
        }
        if (!(user instanceof ServerPlayer p) || !(level instanceof ServerLevel sl)) {
            return true;
        }
        if (stack.getItem() instanceof Infusion infusion) {
            if (inside != null || barrel.hasItem() || state.getValue(QuenchBarrelBlock.WATER_LEVEL) > 0) {
                say(p, "message.mod_template.temper.busy", ChatFormatting.YELLOW);
                return true;
            }
            barrel.setInfusion(infusion.kind());
            sl.setBlock(pos, state.setValue(QuenchBarrelBlock.WATER_LEVEL, 3), Block.UPDATE_ALL);
            p.setItemInHand(hand, ItemUtils.createFilledResult(stack, p, new ItemStack(Items.GLASS_BOTTLE)));
            sl.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.9f, 0.8f);
            say(p, "message.mod_template.temper.ready", ChatFormatting.AQUA);
            return true;
        }
        if (stack.is(Items.GLASS_BOTTLE)) {
            barrel.setInfusion(null);
            sl.setBlock(pos, state.setValue(QuenchBarrelBlock.WATER_LEVEL, 0), Block.UPDATE_ALL);
            p.setItemInHand(hand, ItemUtils.createFilledResult(stack, p, infusion(inside)));
            sl.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.9f, 0.9f);
            return true;
        }
        if (!takes(stack)) {
            say(p, "message.mod_template.temper.weapon", ChatFormatting.YELLOW);
            return true;
        }
        if (!SmithWorld.practises(p)) {
            Refuse.profession(p, "message.mod_template.temper.not_smith");
            return true;
        }
        if (!p.getAbilities().instabuild && Unlocks.effectiveLevel(p, Profession.BLACKSMITH) < LEVEL) {
            Refuse.level(p, "message.mod_template.temper.locked", Profession.BLACKSMITH, LEVEL);
            return true;
        }
        if (of(stack) == inside) {
            say(p, "message.mod_template.temper.same", ChatFormatting.YELLOW);
            return true;
        }
        quench(stack, inside);
        barrel.setInfusion(null);
        sl.setBlock(pos, state.setValue(QuenchBarrelBlock.WATER_LEVEL, 0), Block.UPDATE_ALL);
        p.inventoryMenu.broadcastChanges();
        Deed.TEMPERED.done(p);
        double y = pos.getY() + QuenchBarrelBlock.waterSurfacePx(3) / 16.0;
        sl.playSound(null, pos, ModSounds.FORGE_QUENCH, SoundSource.BLOCKS, 1f, 0.8f);
        sl.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 0.8f, 1.2f);
        sl.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, y, pos.getZ() + 0.5, 16, 0.2, 0.14, 0.2, 0.03);
        sl.sendParticles(inside.puff, pos.getX() + 0.5, y + 0.1, pos.getZ() + 0.5, 24, 0.22, 0.2, 0.22, 0.04);
        p.displayClientMessage(Component.translatable("message.mod_template.temper.done", stack.getHoverName()).withStyle(inside.style), true);
        return true;
    }

    static void quench(ItemStack weapon, Kind kind) {
        CustomData.update(DataComponents.CUSTOM_DATA, weapon, t -> t.putString(KEY, kind.id()));
    }

    /** Whether a property may answer now, and from when it may again. */
    static boolean ready(@Nullable Long readyAt, long now) {
        // a clock set back (another world, /time) must not lock the property for long
        return readyAt == null || now >= readyAt || readyAt - now > COOLDOWN;
    }

    /** A melee blow that landed on a living thing. */
    public static void struck(LivingEntity victim, DamageSource source) {
        if (!(victim.level() instanceof ServerLevel level) || !source.is(DamageTypes.PLAYER_ATTACK)
            || !(source.getEntity() instanceof ServerPlayer player) || source.getDirectEntity() != player || victim == player) {
            return;
        }
        ItemStack weapon = source.getWeaponItem();
        Kind kind = of(weapon != null && !weapon.isEmpty() ? weapon : player.getMainHandItem());
        long now = level.getGameTime();
        if (kind == null || !ready(READY.get(player), now)) {
            return;
        }
        switch (kind) {
            case ICE -> victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW_TICKS, 1), player);
            case FLAME -> com.example.mod_template.alchemy.ether.SchoolPower.strike(victim, player,
                com.example.mod_template.alchemy.ether.Ether.FIRE, flame(player));
            case SOUL -> {
                if (player.getHealth() >= player.getMaxHealth()) {
                    return; // nothing to heal: it waits for a blow that needs it
                }
                player.heal(HEAL);
            }
        }
        READY.put(player, now + COOLDOWN);
        LivingEntity at = kind == Kind.SOUL ? player : victim;
        level.sendParticles(kind.puff, at.getX(), at.getY(0.6), at.getZ(), 8, 0.25, 0.3, 0.25, 0.02);
    }

    private static float flame(ServerPlayer player) {
        var power = com.example.mod_template.alchemy.ether.Ether.attribute(com.example.mod_template.alchemy.ether.Ether.FIRE.power());
        double own = power == null || player.getAttribute(power) == null ? 0 : player.getAttributeValue(power);
        return Math.max(FLAME_DAMAGE, (float) (own * FLAME_SHARE));
    }

    private static void say(ServerPlayer p, String key, ChatFormatting color) {
        p.displayClientMessage(Component.translatable(key).withStyle(color), true);
    }
}
