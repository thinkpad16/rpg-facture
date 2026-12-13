package com.example.mod_template.gather;

import com.example.mod_template.ModTemplate;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * The herbarium: a book of every species the gatherer has gathered (it keeps count whether they have the book or
 * not). With the perk «Гербарій» each species found gives +1 % chance of one quality step better on every harvest.
 */
public final class Herbarium extends Item {

    public static final int TOTAL = total();

    public Herbarium(Properties properties) {
        super(properties);
    }

    private static int total() {
        int n = 0;
        for (GatherKind kind : GatherKind.values()) {
            n += kind.tiers();
        }
        return n;
    }

    /** The chance (%) of a better quality from so many species. */
    public static int bonusPercent(int species) {
        return Math.max(0, Math.min(TOTAL, species));
    }

    /** Server → client: the species the player has found, and whether the perk is learned. */
    public record Open(List<String> species, boolean perk) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(ModTemplate.id("herbarium_open"));
        public static final StreamCodec<ByteBuf, Open> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64).apply(ByteBufCodecs.list(256)), Open::species, ByteBufCodecs.BOOL, Open::perk, Open::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(Open.TYPE, Open.CODEC);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) {
            ServerPlayNetworking.send(sp, new Open(List.copyOf(GathererData.of(sp).species()), Gathering.rank(sp, "herbarium") > 0));
            level.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.8f, 1.0f);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.mod_template.herbarium").withStyle(ChatFormatting.GRAY));
    }
}
