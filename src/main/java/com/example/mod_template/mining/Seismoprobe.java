package com.example.mod_template.mining;

import com.example.mod_template.ore.RpgOreBlockEntity;
import com.example.mod_template.registry.ModItems;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * The seismic probe («Сейсмощуп»): strike the ground with it and listen. It tells the nearest vein within 24 blocks
 * (48/96 with «Лозошукач»): which ore, how far, which way and whether it lies above or below.
 */
public final class Seismoprobe extends Item {

    public Seismoprobe(Properties properties) {
        super(properties);
    }

    public static int radius(Player player) {
        int r = Mining.rank(player, "dowsing_rod");
        return r >= 2 ? 96 : r == 1 ? 48 : 24;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack probe = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.success(probe);
        }
        player.getCooldowns().addCooldown(this, 40);
        level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.PLAYERS, 0.9f, 0.6f);
        RpgOreBlockEntity vein = MiningContent.nearestVein(level, player.blockPosition(), radius(player));
        ServerPlayer sp = (ServerPlayer) player;
        VeinGlow.scanSpiders(sp, radius(player));
        if (vein == null) {
            sp.displayClientMessage(Component.translatable("message.mod_template.probe.none", radius(player)), true);
            return InteractionResultHolder.consume(probe);
        }
        BlockPos at = vein.getBlockPos();
        int dist = (int) Math.round(Math.sqrt(at.distSqr(player.blockPosition())));
        double dx = at.getX() + 0.5 - player.getX();
        double dz = at.getZ() + 0.5 - player.getZ();
        int dir = Math.floorMod(Math.round((float) (Mth.atan2(dx, -dz) * Mth.RAD_TO_DEG) / 45f), 8);
        int dy = at.getY() - player.blockPosition().getY();
        String depth = dy > 2 ? "above" : dy < -2 ? "below" : "level";
        sp.displayClientMessage(Component.translatable("message.mod_template.probe.found",
            ModItems.rawFor(vein.getTier()).getDescription(), dist,
            Component.translatable("gather.mod_template.direction." + dir),
            Component.translatable("message.mod_template.probe." + depth, Math.abs(dy))).withStyle(vein.getTier().chatColor()), true);
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.7f,
            1.6f - Math.min(1f, dist / 96f));
        return InteractionResultHolder.consume(probe);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.mod_template.seismoprobe").withStyle(ChatFormatting.GRAY));
    }
}
