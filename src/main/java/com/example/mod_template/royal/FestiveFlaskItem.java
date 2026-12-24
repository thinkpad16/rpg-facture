package com.example.mod_template.royal;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The festive flask: thrown up, it bursts into coloured sparks over everybody's heads. Nothing but joy. */
public final class FestiveFlaskItem extends Item {

    private static final int[] COLORS = {0xFF5A6A, 0x58A8F0, 0xFFD04A, 0x6FCF4A, 0xC070FF};

    public FestiveFlaskItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack flask = player.getItemInHand(hand);
        if (level instanceof ServerLevel sl) {
            Vec3 at = player.position().add(0, 4.5, 0);
            for (int c : COLORS) {
                sl.sendParticles(new DustParticleOptions(Vec3.fromRGB24(c).toVector3f(), 1.6f), at.x, at.y, at.z, 26, 1.8, 1.1, 1.8, 0);
            }
            sl.sendParticles(ParticleTypes.FIREWORK, at.x, at.y, at.z, 40, 0.3, 0.3, 0.3, 0.18);
            level.playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 1f, 1.1f);
            level.playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.PLAYERS, 1f, 1f);
            player.getCooldowns().addCooldown(this, 30);
            flask.consume(1, player);
        }
        return InteractionResultHolder.sidedSuccess(flask, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.festive_flask").withStyle(ChatFormatting.GRAY));
    }
}
