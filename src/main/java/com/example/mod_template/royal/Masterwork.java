package com.example.mod_template.royal;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.craft.Maker;
import com.example.mod_template.craft.MadeBy;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
import com.example.mod_template.unlock.Unlocks;
import io.netty.buffer.ByteBuf;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;

/**
 * The royal table: every profession's own works from level 30, for royal materials and coins, and the ranks of mastery.
 * The window only shows and asks; everything is checked and taken here, at once: materials first, then the coins, and if
 * the bank says no the materials go back.
 */
public final class Masterwork {

    /** The window of the table; {@code coins} -1 where the pack has none (or the bank is silent). */
    public record Open(BlockPos pos, long coins, boolean bank) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(ModTemplate.id("masterwork_open"));
        public static final StreamCodec<ByteBuf, Open> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Open::pos,
            ByteBufCodecs.VAR_LONG, Open::coins, ByteBufCodecs.BOOL, Open::bank, Open::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Make(BlockPos pos, ResourceLocation recipe) implements CustomPacketPayload {
        public static final Type<Make> TYPE = new Type<>(ModTemplate.id("masterwork_make"));
        public static final StreamCodec<ByteBuf, Make> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Make::pos,
            ResourceLocation.STREAM_CODEC, Make::recipe, Make::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Players whose payment the bank is still answering: one work at a time. */
    private static final Set<UUID> PAYING = new HashSet<>();

    private Masterwork() {
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(Open.TYPE, Open.CODEC);
        PayloadTypeRegistry.playC2S().register(Make.TYPE, Make.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Make.TYPE, (payload, context) -> context.server().execute(() -> {
            ServerPlayer p = context.player();
            if (near(p, payload.pos(), RoyalContent.MASTERWORK_TABLE)) {
                make(p, payload.recipe(), () -> open(p, payload.pos()));
            }
        }));
    }

    /** Whether the player really stands at this block: a window's request proves nothing by itself. */
    public static boolean near(ServerPlayer p, BlockPos pos, Block block) {
        return p.isAlive() && !p.isSpectator() && p.blockPosition().closerThan(pos, 8) && p.level().isLoaded(pos)
            && p.level().getBlockState(pos).is(block);
    }

    public static void open(ServerPlayer p, BlockPos pos) {
        if (!Coins.exist()) {
            ServerPlayNetworking.send(p, new Open(pos, -1, false));
            return;
        }
        Coins.balance(p, coins -> {
            if (!p.hasDisconnected()) {
                ServerPlayNetworking.send(p, new Open(pos, coins, true));
            }
        });
    }

    /** The reason this work cannot be made now, null when it can (materials and coins aside). */
    @org.jetbrains.annotations.Nullable
    static Component refuse(ServerPlayer p, StationRecipe r) {
        Profession profession = Profession.byId(r.numbers().profession());
        int need = r.numbers().level();
        if (r.kind() == StationRecipe.Kind.MASTERY) {
            if (profession == null) {
                return Component.translatable("message.mod_template.masterwork.unknown");
            }
            PlayerProfessions.Entry e = ProfessionService.get(p).get(profession);
            if (!e.chosen() || e.level() < Profession.MAX_LEVEL) {
                return Component.translatable("message.mod_template.mastery.level", Profession.MAX_LEVEL);
            }
            if (e.mastery() + 1 != need) {
                return Component.translatable("message.mod_template.mastery.order");
            }
            if (!com.example.mod_template.quest.QuestService.rankOpen(p, profession, need)) {
                return Component.translatable("message.mod_template.mastery.quest");
            }
            return e.masteryXp() < Mastery.price(r) ? Component.translatable("message.mod_template.mastery.xp",
                Mastery.price(r) - e.masteryXp()) : null;
        }
        if (profession == null) {
            // a work of any master: the best of the player's professions counts
            int best = 0;
            for (Profession any : Profession.values()) {
                best = Math.max(best, Unlocks.effectiveLevel(p, any));
            }
            return best < need ? Component.translatable("message.mod_template.masterwork.any_level", need) : null;
        }
        int level = Unlocks.effectiveLevel(p, profession);
        return level < need ? Component.translatable("message.mod_template.masterwork.level",
            Component.translatable(profession.translationKey()), need, level) : null;
    }

    static void make(ServerPlayer p, ResourceLocation id, Runnable after) {
        RecipeHolder<StationRecipe> found = null;
        for (StationRecipe.Kind kind : new StationRecipe.Kind[]{StationRecipe.Kind.MASTERWORK, StationRecipe.Kind.MASTERY}) {
            for (RecipeHolder<StationRecipe> h : StationRecipes.of(kind)) {
                if (h.id().equals(id)) {
                    found = h;
                }
            }
        }
        if (found == null || PAYING.contains(p.getUUID())) {
            return;
        }
        StationRecipe r = found.value();
        Component no = refuse(p, r);
        if (no != null) {
            say(p, no);
            return;
        }
        boolean free = p.getAbilities().instabuild;
        List<ItemStack> taken = free ? List.of() : Stock.take(p.getInventory(), r.parts(), 0);
        if (taken == null) {
            say(p, Component.translatable("message.mod_template.masterwork.materials"));
            return;
        }
        UUID who = p.getUUID();
        MinecraftServer server = p.server;
        PAYING.add(who);
        Coins.take(p, free ? 0 : r.numbers().coins(), id.toString(), paid -> {
            PAYING.remove(who);
            // the player may have left, died or changed while the bank was thinking
            Component late = paid ? refuse(p, r) : null;
            if (!paid || late != null) {
                Parcels.give(server, who, taken);
                if (paid) {
                    Coins.give(server, who, p.getGameProfile().getName(), free ? 0 : r.numbers().coins(), "refund " + id);
                }
                say(p, late != null ? late : Component.translatable("message.mod_template.masterwork.coins", r.numbers().coins()));
            } else {
                finish(p, r);
            }
            if (!p.hasDisconnected()) {
                after.run();
            }
        });
    }

    private static void finish(ServerPlayer p, StationRecipe r) {
        Profession profession = Profession.byId(r.numbers().profession());
        if (r.kind() == StationRecipe.Kind.MASTERY) {
            ProfessionService.get(p).raiseMastery(profession, Mastery.price(r));
            ProfessionService.changed(p);
            p.sendSystemMessage(Component.translatable("message.mod_template.mastery.raised",
                Component.translatable(profession.translationKey()), Mastery.roman(r.numbers().level())).withStyle(s -> s.withColor(profession.color())));
        } else if (profession != null && r.numbers().xp() > 0) {
            ProfessionXp.award(p, profession, Math.round(r.numbers().xp()));
        }
        com.example.mod_template.profession.Deed.MASTERWORKS.done(p);
        ItemStack made = r.result().copy();
        if (made.getItem() instanceof WeaponTrace) {
            WeaponTrace.setPower(made, bestMastery(p, profession));
        }
        if (profession != null) {
            MadeBy.sign(made, Maker.signature(p, profession));
        }
        Parcels.give(p.server, p.getUUID(), List.of(made));
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f, 1.4f);
        p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 1f);
    }

    private static int bestMastery(ServerPlayer p, @org.jetbrains.annotations.Nullable Profession profession) {
        int best = 0;
        for (Profession any : Profession.values()) {
            if (profession == null || any == profession) {
                best = Math.max(best, ProfessionService.get(p).get(any).mastery());
            }
        }
        return best;
    }

    static void reset() {
        PAYING.clear();
    }

    private static void say(ServerPlayer p, Component line) {
        if (!p.hasDisconnected()) {
            p.displayClientMessage(line.copy().withStyle(ChatFormatting.RED), true);
        }
    }
}
