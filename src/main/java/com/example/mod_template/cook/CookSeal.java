package com.example.mod_template.cook;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.unlock.Unlocks;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * The cook's Seal of Legend ({@link com.example.mod_template.smith.LegendFinale}, as on the anvil). A dish of several
 * products that comes out ★★★★ in a cook's hands — on the crafting grid, in a pot, a kettle, a keg, wherever — comes
 * out ★★★ marked <i>awaiting its seal</i> ({@link #mark}). When such a dish is in a player's inventory and no menu is
 * open, the seal is played on a screen with the dish: won, every awaiting dish of that kind the player carries becomes
 * ★★★★; lost, they stay ★★★. One seal decides a whole batch, so a stack crafted at once (shift-click, a pot's batch, a
 * keg's mugs) is one seal, not one per dish.
 */
public final class CookSeal {

    /** Custom data flag of a dish that rolled ★★★★ and awaits its seal. */
    public static final String PENDING_KEY = "mod_template_legend_pending";
    /** How long the server waits for the seal's answer before it offers the seal again. */
    private static final int ANSWER_TICKS = 20 * 60 * 5;

    private record Active(Item item, int startedAt) {
    }

    private static final Map<UUID, Active> ACTIVE = new HashMap<>();

    private CookSeal() {
    }

    /** Server → client: play the seal on this dish. {@code tier} 3 a dish, 5 a grand one; {@code ease} 0..0.5. */
    public record Start(ResourceLocation item, long seed, int tier, float ease) implements CustomPacketPayload {
        public static final Type<Start> TYPE = new Type<>(ModTemplate.id("cook_seal_start"));
        public static final StreamCodec<ByteBuf, Start> CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, Start::item, ByteBufCodecs.VAR_LONG, Start::seed, ByteBufCodecs.VAR_INT, Start::tier,
            ByteBufCodecs.FLOAT, Start::ease, Start::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client → server: the seal played to the end, with its grade 0..3. */
    public record Result(ResourceLocation item, int grade) implements CustomPacketPayload {
        public static final Type<Result> TYPE = new Type<>(ModTemplate.id("cook_seal_result"));
        public static final StreamCodec<ByteBuf, Result> CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, Result::item, ByteBufCodecs.VAR_INT, Result::grade, Result::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(Start.TYPE, Start.CODEC);
        PayloadTypeRegistry.playC2S().register(Result.TYPE, Result.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Result.TYPE, (payload, context) ->
            context.server().execute(() -> answered(context.player(), payload)));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ACTIVE.remove(handler.getPlayer().getUUID()));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 != 0) {
                return;
            }
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                offer(player, server.getTickCount());
            }
        });
    }

    /** The dish as it comes out of a cook's ★★★★ roll: ★★★, awaiting its seal. */
    public static void mark(ItemStack dish) {
        CropQuality.writeToStack(dish, CropQuality.THREE_STARS);
        CustomData.update(DataComponents.CUSTOM_DATA, dish, tag -> tag.putBoolean(PENDING_KEY, true));
    }

    public static boolean isPending(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && !data.isEmpty() && data.copyTag().getBoolean(PENDING_KEY);
    }

    /** A player carrying a dish that awaits its seal, and not playing one: the seal begins. */
    private static void offer(ServerPlayer player, int now) {
        ItemStack pending = firstPending(player);
        if (pending.isEmpty()) {
            ACTIVE.remove(player.getUUID()); // eaten or put away: the next dish does not wait for this one
            return;
        }
        Active a = ACTIVE.get(player.getUUID());
        if (a != null && now - a.startedAt() < ANSWER_TICKS) {
            return;
        }
        ACTIVE.put(player.getUUID(), new Active(pending.getItem(), now));
        int level = Unlocks.level(player, Profession.COOK);
        float ease = Math.max(0f, Math.min(0.5f, (level - 35) / 130f));
        ServerPlayNetworking.send(player, new Start(BuiltInRegistries.ITEM.getKey(pending.getItem()), player.getRandom().nextLong(),
            3, ease));
    }

    private static ItemStack firstPending(ServerPlayer player) {
        ItemStack carried = player.containerMenu.getCarried();
        if (isPending(carried)) {
            return carried;
        }
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (isPending(inv.getItem(i))) {
                return inv.getItem(i);
            }
        }
        return ItemStack.EMPTY;
    }

    /** The seal's answer: the awaiting dishes of that kind the player carries are settled, a share of them ★★★★. */
    private static void answered(ServerPlayer player, Result result) {
        Active a = ACTIVE.remove(player.getUUID());
        Item item = BuiltInRegistries.ITEM.get(result.item());
        if (a == null || a.item() != item) {
            return;
        }
        int pending = pendingCount(player, item);
        if (pending == 0) {
            return;
        }
        int won = settle(player, item, result.grade());
        if (won > 0) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8f, 1.3f);
            player.displayClientMessage(Component.translatable("message.mod_template.cook.legend.won", won, pending, item.getDescription())
                .withStyle(ChatFormatting.GOLD), true);
        } else {
            player.level().playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.7f, 0.9f);
            player.displayClientMessage(Component.translatable("message.mod_template.cook.legend.lost", item.getDescription())
                .withStyle(ChatFormatting.GRAY), true);
        }
    }

    /**
     * How many of a batch of {@code count} become ★★★★ for the seal's grade: 3 (great) all, 2 (good) half, rounded up
     * (so a single dish played well is won), 1 or 0 none.
     */
    public static int share(int count, int grade) {
        if (grade >= 3) {
            return count;
        }
        return grade == 2 ? (count + 1) / 2 : 0;
    }

    private static int pendingCount(ServerPlayer player, Item item) {
        int n = 0;
        ItemStack carried = player.containerMenu.getCarried();
        if (carried.is(item) && isPending(carried)) {
            n += carried.getCount();
        }
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(item) && isPending(stack)) {
                n += stack.getCount();
            }
        }
        return n;
    }

    /** One seal decides at most this many dishes; the rest keep waiting for the next seal. */
    public static final int PORTION = 8;

    /**
     * Settles a portion (up to {@link #PORTION}) of the awaiting dishes of this kind the player carries: {@link #share}
     * of them become ★★★★, the rest of the portion ★★★ (split off into stacks of their own); any beyond the portion stay
     * awaiting. Returns how many became ★★★★.
     */
    public static int settle(ServerPlayer player, Item item, int grade) {
        int portion = Math.min(PORTION, pendingCount(player, item));
        int legends = share(portion, grade);
        int plains = portion - legends;
        int won = 0;
        java.util.List<ItemStack> splits = new java.util.ArrayList<>();
        java.util.List<ItemStack> stacks = new java.util.ArrayList<>();
        stacks.add(player.containerMenu.getCarried());
        stacks.addAll(player.getInventory().items);
        for (ItemStack stack : stacks) {
            if (legends + plains == 0) {
                break;
            }
            if (!stack.is(item) || !isPending(stack)) {
                continue;
            }
            int l = Math.min(legends, stack.getCount());
            int p = Math.min(plains, stack.getCount() - l);
            legends -= l;
            plains -= p;
            won += l;
            ItemStack legend = stack.copyWithCount(l);
            ItemStack plain = stack.copyWithCount(p);
            stack.shrink(l + p);
            for (ItemStack s : new ItemStack[] {legend, plain}) {
                if (s.isEmpty()) {
                    continue;
                }
                CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.remove(PENDING_KEY));
                CropQuality.writeToStack(s, s == legend ? CropQuality.FOUR_STARS : CropQuality.THREE_STARS);
                if (s == legend) {
                    com.example.mod_template.craft.MadeBy.sign(s, com.example.mod_template.craft.Maker.signature(player, Profession.COOK));
                }
                if (stack.isEmpty() && stack == player.containerMenu.getCarried()) {
                    player.containerMenu.setCarried(s.copy());
                    s.setCount(0);
                } else {
                    splits.add(s);
                }
            }
        }
        for (ItemStack s : splits) {
            if (!s.isEmpty() && !player.getInventory().add(s)) {
                player.drop(s, false);
            }
        }
        player.containerMenu.broadcastChanges();
        return won;
    }
}