package com.example.mod_template.orders;

import com.example.mod_template.ModTemplate;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** What the order board's window and the server tell each other. */
public final class OrderPayloads {

    /** Longest name of the one player an order is for. */
    public static final int NAME = 16;
    /** Most stacks one payment may have. */
    public static final int PAY = 9;
    /** Most of a thing one order may ask for. */
    public static final int COUNT = 64;

    private OrderPayloads() {
    }

    /** An order as a player sees it. */
    public record View(int id, String owner, boolean mine, ItemStack want, int count, int stars, List<ItemStack> pay, long coins,
                       String only, long until) {
        static void write(RegistryFriendlyByteBuf b, View v) {
            b.writeVarInt(v.id);
            b.writeUtf(v.owner);
            b.writeBoolean(v.mine);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(b, v.want);
            b.writeVarInt(v.count);
            b.writeByte(v.stars);
            ItemStack.OPTIONAL_LIST_STREAM_CODEC.encode(b, v.pay);
            b.writeVarLong(v.coins);
            b.writeUtf(v.only);
            b.writeLong(v.until);
        }

        static View read(RegistryFriendlyByteBuf b) {
            return new View(b.readVarInt(), b.readUtf(), b.readBoolean(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b), b.readVarInt(),
                b.readByte(), ItemStack.OPTIONAL_LIST_STREAM_CODEC.decode(b), b.readVarLong(), b.readUtf(), b.readLong());
        }
    }

    /** A royal order of today; {@code closed} when it is done or the day's share of its profession is used up. */
    public record Royal(ResourceLocation recipe, boolean closed) {
    }

    /** Opens (or refreshes) the window; the orders follow in {@link Part}s. {@code coins} -1 where there are none. */
    public record Open(BlockPos pos, List<Royal> royals, List<ItemStack> parcels, long coins, int limit, int days)
        implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(ModTemplate.id("orders_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.of((b, p) -> {
            b.writeBlockPos(p.pos);
            b.writeCollection(p.royals, (x, r) -> {
                x.writeResourceLocation(r.recipe());
                x.writeBoolean(r.closed());
            });
            ItemStack.OPTIONAL_LIST_STREAM_CODEC.encode(b, p.parcels);
            b.writeVarLong(p.coins);
            b.writeVarInt(p.limit);
            b.writeVarInt(p.days);
        }, b -> new Open(b.readBlockPos(), b.readList(x -> new Royal(x.readResourceLocation(), x.readBoolean())),
            ItemStack.OPTIONAL_LIST_STREAM_CODEC.decode(b), b.readVarLong(), b.readVarInt(), b.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Some of the orders: a payment may carry a lot of data, so they do not travel in one packet. */
    public record Part(List<View> orders) implements CustomPacketPayload {
        public static final Type<Part> TYPE = new Type<>(ModTemplate.id("orders_part"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Part> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.orders.size());
            p.orders.forEach(v -> View.write(b, v));
        }, b -> {
            int n = Math.min(64, b.readVarInt());
            List<View> list = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                list.add(View.read(b));
            }
            return new Part(list);
        });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public enum What {
        DELIVER, CANCEL, COLLECT, ROYAL
    }

    /** A button of the window: {@code id} the order, {@code recipe} the royal order. */
    public record Do(BlockPos pos, What what, int id, ResourceLocation recipe) implements CustomPacketPayload {
        public static final ResourceLocation NO_RECIPE = ModTemplate.id("none");
        public static final Type<Do> TYPE = new Type<>(ModTemplate.id("orders_do"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Do> CODEC = StreamCodec.of((b, p) -> {
            b.writeBlockPos(p.pos);
            b.writeEnum(p.what);
            b.writeVarInt(p.id);
            b.writeResourceLocation(p.recipe);
        }, b -> new Do(b.readBlockPos(), b.readEnum(What.class), b.readVarInt(), b.readResourceLocation()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** A stack of the bag put down as payment: the slot and what the player saw in it. */
    public record Paid(int slot, ItemStack seen) {
    }

    public record Create(BlockPos pos, ItemStack want, int count, int stars, List<Paid> pay, long coins, String only)
        implements CustomPacketPayload {
        public static final Type<Create> TYPE = new Type<>(ModTemplate.id("orders_create"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Create> CODEC = StreamCodec.of((b, p) -> {
            b.writeBlockPos(p.pos);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(b, p.want);
            b.writeVarInt(p.count);
            b.writeByte(p.stars);
            b.writeVarInt(p.pay.size());
            p.pay.forEach(x -> {
                b.writeVarInt(x.slot());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(b, x.seen());
            });
            b.writeVarLong(p.coins);
            b.writeUtf(p.only, NAME);
        }, b -> {
            BlockPos pos = b.readBlockPos();
            ItemStack want = ItemStack.OPTIONAL_STREAM_CODEC.decode(b);
            int count = b.readVarInt();
            int stars = b.readByte();
            int n = b.readVarInt();
            if (n < 0 || n > PAY) {
                throw new io.netty.handler.codec.DecoderException("Too many stacks in a payment: " + n);
            }
            List<Paid> pay = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                pay.add(new Paid(b.readVarInt(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b)));
            }
            return new Create(pos, want, count, stars, pay, b.readVarLong(), b.readUtf(NAME));
        });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
