package com.example.mod_template.alchemy.ether;

import com.example.mod_template.alchemy.Alchemy;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.Refuse;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The ether lamp. Carried, it calls wisps out somewhere ahead ({@link EtherWorld}) and its light leans towards them;
 * held up at a wisp (the use button held down, the eye kept on it), it draws the ether into empty bottles.
 */
public final class EtherLamp extends Item {

    /** How far a wisp can be drawn from. */
    public static final double REACH = 8;
    /** How far off the eye may be, as if the wisp were this wide. */
    private static final double WIDTH = 0.62;
    /** With no wisp so near, the lamp held up tells what comes out here. */
    private static final double NOBODY_NEAR = 40;
    private static final String TUNED = "mod_template_tuned";

    public EtherLamp(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack lamp = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp && !Alchemy.practises(sp)) {
            Refuse.profession(sp, "message.mod_template.ether.not_alchemist");
            return InteractionResultHolder.fail(lamp);
        }
        if (player.isShiftKeyDown() && tune(player, lamp, player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND))) {
            return InteractionResultHolder.sidedSuccess(lamp, level.isClientSide);
        }
        if (player instanceof ServerPlayer sp && level.getEntitiesOfClass(EtherWisp.class, player.getBoundingBox().inflate(NOBODY_NEAR)).isEmpty()) {
            EtherWorld.tell(sp);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(lamp);
    }

    /** A flask of ether in the other hand is poured into the lamp and sets it to that ether. */
    private static boolean tune(Player player, ItemStack lamp, ItemStack other) {
        Ether ether = EtherContent.etherOf(other);
        if (ether == null || ether == tuned(lamp)) {
            return false;
        }
        if (player instanceof ServerPlayer p) {
            int need = EtherContent.level(ether);
            if (Alchemy.level(p) < need) {
                Refuse.level(p, "message.mod_template.ether.too_hard", Profession.ALCHEMIST, need);
                return true;
            }
            CustomData.update(DataComponents.CUSTOM_DATA, lamp, t -> t.putString(TUNED, ether.id()));
            other.consume(1, p);
            p.displayClientMessage(Component.translatable("message.mod_template.ether.tuned", ether.title()).withStyle(ether.style()), true);
            p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 1.4f);
        }
        return true;
    }

    /** The ether this lamp calls first of all; null when it calls whatever is about. */
    @Nullable
    public static Ether tuned(ItemStack lamp) {
        CustomData data = lamp.get(DataComponents.CUSTOM_DATA);
        return data == null ? null : Ether.byId(data.copyTag().getString(TUNED));
    }

    /** The same for the lamp a player has about them: one in the hand before those in the bag. */
    @Nullable
    static Ether tuned(Player p) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (p.getItemInHand(hand).getItem() instanceof EtherLamp) {
                return tuned(p.getItemInHand(hand));
            }
        }
        for (ItemStack s : p.getInventory().items) {
            if (s.getItem() instanceof EtherLamp && tuned(s) != null) {
                return tuned(s);
            }
        }
        return null;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack lamp, int left) {
        if (!(user instanceof ServerPlayer p)) {
            return;
        }
        EtherWisp held = null;
        for (EtherWisp w : level.getEntitiesOfClass(EtherWisp.class, p.getBoundingBox().inflate(REACH + 2))) {
            held = w.heldBy(p) ? w : held;
        }
        EtherWisp seen = aim(p);
        if (held != null && held != seen) {
            held.slips();
            return;
        }
        if (seen == null) {
            return;
        }
        int need = EtherContent.level(seen.ether());
        if (held == null) {
            if (Alchemy.level(p) < need) {
                if (left % 20 == 0) {
                    Refuse.level(p, "message.mod_template.ether.too_hard", Profession.ALCHEMIST, need);
                }
                return;
            }
            if (!bottles(p)) {
                if (left % 20 == 0) {
                    p.displayClientMessage(Component.translatable("message.mod_template.ether.no_bottles").withStyle(ChatFormatting.YELLOW), true);
                }
                return;
            }
            level.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8f, 1.3f);
        }
        seen.drawn(p);
    }

    /** The wisp the eye is on: the nearest to the line of sight, nothing solid between. */
    @Nullable
    public static EtherWisp aim(Player p) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getViewVector(1f);
        EtherWisp best = null;
        double least = WIDTH;
        for (EtherWisp w : p.level().getEntitiesOfClass(EtherWisp.class, p.getBoundingBox().inflate(REACH), EtherWisp::free)) {
            Vec3 to = w.heart().subtract(eye);
            double along = to.dot(look);
            if (along <= 0.2 || along > REACH) {
                continue;
            }
            // a held wisp is not let go of by a hair's breadth
            double off = to.subtract(look.scale(along)).length() * (w.heldBy(p) ? 0.72 : 1);
            if (off < least && p.level().clip(new ClipContext(eye, w.heart(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p))
                .getType() == HitResult.Type.MISS) {
                least = off;
                best = w;
            }
        }
        return best;
    }

    static boolean bottles(Player p) {
        return p.getAbilities().instabuild || p.getInventory().contains(new ItemStack(Items.GLASS_BOTTLE));
    }

    /** Takes one empty bottle; false when there is none. */
    static boolean bottle(ServerPlayer p) {
        if (p.getAbilities().instabuild) {
            return true;
        }
        int at = p.getInventory().findSlotMatchingItem(new ItemStack(Items.GLASS_BOTTLE));
        if (at < 0) {
            return false;
        }
        p.getInventory().removeItem(at, 1);
        return true;
    }

    /** Whether the player has a lamp about them. */
    public static boolean carried(Player p) {
        return p.getInventory().hasAnyMatching(s -> s.getItem() instanceof EtherLamp);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Ether ether = tuned(stack);
        if (ether != null) {
            lines.add(Component.translatable("tooltip.mod_template.ether_lamp.tuned", ether.title()).withStyle(ether.style()));
        }
        lines.add(Component.translatable("tooltip.mod_template.ether_lamp.1").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.mod_template.ether_lamp.2").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.mod_template.ether_lamp.3").withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.translatable("tooltip.mod_template.ether_lamp.4").withStyle(ChatFormatting.DARK_GRAY));
    }
}
