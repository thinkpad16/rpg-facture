package com.example.mod_template.alchemy.brew;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.AlchemistData;
import com.example.mod_template.alchemy.StationBlockEntity;
import com.example.mod_template.compat.Claims;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.ledok.potions_ld.blocks.entity.AlchemyTableBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The few words about hand brewing that are not clicks on a block: the pouring hand letting go, a recipe chosen in the
 * book. They are asked of the claims as a click would be.
 */
public final class BrewNet {

    /** Client → server: the button that held the pot tilted, or a plant over the mortar, is up. */
    public record Release(BlockPos pos) implements CustomPacketPayload {
        public static final Type<Release> TYPE = new Type<>(ModTemplate.id("brew_release"));
        public static final StreamCodec<ByteBuf, Release> CODEC = BlockPos.STREAM_CODEC.map(Release::new, Release::pos);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client → server: lay this recipe out on the table from my pockets and the chests beside it, once or as often as it goes. */
    public record LayOut(BlockPos pos, ResourceLocation recipe, boolean many) implements CustomPacketPayload {
        public static final Type<LayOut> TYPE = new Type<>(ModTemplate.id("brew_lay_out"));
        public static final StreamCodec<ByteBuf, LayOut> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, LayOut::pos,
            ResourceLocation.STREAM_CODEC, LayOut::recipe, ByteBufCodecs.BOOL, LayOut::many, LayOut::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Server → client: the book on this table is opened; how quick the table is, what this alchemist has written down, and
     * what lies in the chests beside the table, what is known of the secret formulas, and the atlas of elixirs.
     */
    public record OpenBook(BlockPos pos, float speed, List<String> journal, Map<String, Integer> flawless, List<ItemStack> stored,
                           net.minecraft.nbt.CompoundTag secrets, List<String> atlas) implements CustomPacketPayload {
        public static final Type<OpenBook> TYPE = new Type<>(ModTemplate.id("brew_book"));
        /** What was written down, how many times each was flawless, the secrets and the atlas: one tag, as there are more parts than a codec takes. */
        private static net.minecraft.nbt.CompoundTag pack(OpenBook b) {
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.put("journal", names(b.journal));
            tag.put("atlas", names(b.atlas));
            var clean = new net.minecraft.nbt.CompoundTag();
            b.flawless.forEach(clean::putInt);
            tag.put("flawless", clean);
            tag.put("secrets", b.secrets);
            return tag;
        }

        private static net.minecraft.nbt.ListTag names(List<String> of) {
            var out = new net.minecraft.nbt.ListTag();
            of.forEach(s -> out.add(net.minecraft.nbt.StringTag.valueOf(s)));
            return out;
        }

        private static List<String> names(net.minecraft.nbt.CompoundTag tag, String key) {
            return tag.getList(key, net.minecraft.nbt.Tag.TAG_STRING).stream().map(net.minecraft.nbt.Tag::getAsString).toList();
        }

        private static OpenBook unpack(BlockPos pos, float speed, List<ItemStack> stored, net.minecraft.nbt.CompoundTag tag) {
            Map<String, Integer> clean = new HashMap<>();
            var counts = tag.getCompound("flawless");
            counts.getAllKeys().forEach(k -> clean.put(k, counts.getInt(k)));
            return new OpenBook(pos, speed, names(tag, "journal"), clean, stored, tag.getCompound("secrets"), names(tag, "atlas"));
        }

        public static final StreamCodec<RegistryFriendlyByteBuf, OpenBook> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, OpenBook::pos,
            ByteBufCodecs.FLOAT, OpenBook::speed, ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list()), OpenBook::stored,
            ByteBufCodecs.TRUSTED_COMPOUND_TAG, OpenBook::pack, OpenBook::unpack);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client → server: this secret formula is the one I look for now. */
    public record Seek(int secret) implements CustomPacketPayload {
        public static final Type<Seek> TYPE = new Type<>(ModTemplate.id("brew_seek"));
        public static final StreamCodec<ByteBuf, Seek> CODEC = ByteBufCodecs.VAR_INT.map(Seek::new, Seek::secret);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server → client: how strong elixirs are here and how many minutes they work. */
    public record Rules(int strength, int minutes) implements CustomPacketPayload {
        public static final Type<Rules> TYPE = new Type<>(ModTemplate.id("brew_rules"));
        public static final StreamCodec<ByteBuf, Rules> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Rules::strength,
            ByteBufCodecs.VAR_INT, Rules::minutes, Rules::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private BrewNet() {
    }

    /** Tells a player by what rules elixirs work here. */
    public static void rules(ServerPlayer player) {
        var elixirs = com.example.mod_template.royal.MastersConfig.get().elixirs;
        ServerPlayNetworking.send(player, new Rules(elixirs.strength, elixirs.minutes));
    }

    public static void init() {
        EmptyHand.init();
        BaseDrink.init();
        PayloadTypeRegistry.playC2S().register(Release.TYPE, Release.CODEC);
        PayloadTypeRegistry.playC2S().register(LayOut.TYPE, LayOut.CODEC);
        PayloadTypeRegistry.playC2S().register(Seek.TYPE, Seek.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Seek.TYPE, (payload, context) -> context.server().execute(() ->
            com.example.mod_template.alchemy.formula.Secrets.seek(context.player(), payload.secret())));
        PayloadTypeRegistry.playS2C().register(OpenBook.TYPE, OpenBook.CODEC);
        PayloadTypeRegistry.playS2C().register(Rules.TYPE, Rules.CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> rules(handler.getPlayer()));
        ServerPlayNetworking.registerGlobalReceiver(Release.TYPE, (payload, context) -> context.server().execute(() -> {
            AlchemyTableBlockEntity table = table(context.player(), payload.pos());
            if (table != null) {
                table.release(context.player());
            } else if (within(context.player(), payload.pos())
                && context.player().level().getBlockEntity(payload.pos()) instanceof StationBlockEntity station) {
                station.release(context.player());
            }
        }));
        ServerPlayNetworking.registerGlobalReceiver(LayOut.TYPE, (payload, context) -> context.server().execute(() -> {
            AlchemyTableBlockEntity table = table(context.player(), payload.pos());
            if (table != null) {
                table.layOut(context.player(), payload.recipe(), payload.many());
            }
        }));
    }

    @Nullable
    private static AlchemyTableBlockEntity table(ServerPlayer player, BlockPos pos) {
        return within(player, pos) && player.level().getBlockEntity(pos) instanceof AlchemyTableBlockEntity table ? table : null;
    }

    private static boolean within(ServerPlayer player, BlockPos pos) {
        return !player.isSpectator() && player.level().isLoaded(pos) && player.canInteractWithBlock(pos, 2.0) && Claims.mayUse(player, pos);
    }

    public static void openBook(ServerPlayer player, BlockPos pos, float speed, List<ItemStack> stored) {
        if (ServerPlayNetworking.canSend(player, OpenBook.TYPE)) {
            AlchemistData data = AlchemistData.of(player);
            ServerPlayNetworking.send(player, new OpenBook(pos, speed, List.copyOf(data.journal()), Map.copyOf(data.flawless()), stored,
                com.example.mod_template.alchemy.formula.Secrets.page(player), List.copyOf(data.atlas())));
        }
    }
}
