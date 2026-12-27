package com.example.mod_template.research;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.craft.MadeBy;
import com.example.mod_template.craft.Maker;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.royal.Masterwork;
import com.example.mod_template.royal.Parcels;
import com.example.mod_template.royal.RoyalContent;
import com.example.mod_template.royal.Stock;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
import com.example.mod_template.unlock.Unlocks;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

/**
 * The research stand: an alchemist looks for three powders, in order, that make a drink nobody sells. Every try costs its
 * powders and says how many of them were right; every alchemist has their own answer. A drink once found is theirs for
 * good, and can be written down for another alchemist. The drinks help to live, not to fight.
 */
public final class Research {

    /** What the window shows of one discovery: the answer is sent only to who knows it. */
    public record Entry(ResourceLocation recipe, boolean known, int a, int b, int c, List<Mix> tries) {
    }

    public record Open(BlockPos pos, List<Entry> entries) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(ModTemplate.id("research_open"));
        public static final StreamCodec<FriendlyByteBuf, Open> CODEC = StreamCodec.of((b, p) -> {
            b.writeBlockPos(p.pos);
            b.writeCollection(p.entries, (x, e) -> {
                x.writeResourceLocation(e.recipe());
                x.writeBoolean(e.known());
                x.writeByte(e.a());
                x.writeByte(e.b());
                x.writeByte(e.c());
                x.writeCollection(e.tries(), (y, m) -> {
                    y.writeByte(m.a());
                    y.writeByte(m.b());
                    y.writeByte(m.c());
                    y.writeByte(m.right());
                    y.writeByte(m.near());
                });
            });
        }, b -> new Open(b.readBlockPos(), b.readList(x -> new Entry(x.readResourceLocation(), x.readBoolean(), x.readByte(), x.readByte(),
            x.readByte(), x.readList(y -> new Mix(y.readByte(), y.readByte(), y.readByte(), y.readByte(), y.readByte()))))));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public enum What {
        TRY, MAKE, WRITE
    }

    public record Do(BlockPos pos, What what, ResourceLocation recipe, int a, int b, int c) implements CustomPacketPayload {
        public static final Type<Do> TYPE = new Type<>(ModTemplate.id("research_do"));
        public static final StreamCodec<FriendlyByteBuf, Do> CODEC = StreamCodec.of((b, p) -> {
            b.writeBlockPos(p.pos);
            b.writeEnum(p.what);
            b.writeResourceLocation(p.recipe);
            b.writeByte(p.a);
            b.writeByte(p.b);
            b.writeByte(p.c);
        }, b -> new Do(b.readBlockPos(), b.readEnum(What.class), b.readResourceLocation(), b.readByte(), b.readByte(), b.readByte()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private Research() {
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(Open.TYPE, Open.CODEC);
        PayloadTypeRegistry.playC2S().register(Do.TYPE, Do.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Do.TYPE, (payload, context) -> context.server().execute(() -> {
            ServerPlayer p = context.player();
            if (!Masterwork.near(p, payload.pos(), RoyalContent.RESEARCH_STAND)) {
                return;
            }
            RecipeHolder<StationRecipe> h = find(payload.recipe());
            Component no = h == null ? null : act(p, payload, h);
            if (no != null) {
                p.displayClientMessage(no.copy().withStyle(ChatFormatting.RED), true);
            }
            open(p, payload.pos());
        }));
    }

    @Nullable
    public static RecipeHolder<StationRecipe> find(ResourceLocation id) {
        for (RecipeHolder<StationRecipe> h : StationRecipes.of(StationRecipe.Kind.RESEARCH)) {
            if (h.id().equals(id)) {
                return h;
            }
        }
        return null;
    }

    /** Whether a drink this alchemist may discover now is still unknown to them. */
    public static boolean anyLeft(ServerPlayer p) {
        Journals journals = Journals.get(p.server);
        int level = Unlocks.effectiveLevel(p, Profession.ALCHEMIST);
        return StationRecipes.of(StationRecipe.Kind.RESEARCH).stream()
            .anyMatch(h -> h.value().numbers().level() <= level && !journals.knows(p.getUUID(), h.id().toString()));
    }

    private static Mix secret(ServerPlayer p, RecipeHolder<StationRecipe> h) {
        return Mix.secret(p.server.getWorldData().worldGenOptions().seed(), p.getUUID(), h.id().toString(), h.value().parts().size());
    }

    public static void open(ServerPlayer p, BlockPos pos) {
        Journals journals = Journals.get(p.server);
        List<Entry> entries = new ArrayList<>();
        for (RecipeHolder<StationRecipe> h : StationRecipes.of(StationRecipe.Kind.RESEARCH)) {
            String id = h.id().toString();
            boolean known = journals.knows(p.getUUID(), id);
            Mix s = known ? secret(p, h) : new Mix(-1, -1, -1, 0, 0);
            entries.add(new Entry(h.id(), known, s.a(), s.b(), s.c(), List.copyOf(journals.of(p.getUUID()).tries.getOrDefault(id, List.of()))));
        }
        ServerPlayNetworking.send(p, new Open(pos, entries));
    }

    @Nullable
    private static Component act(ServerPlayer p, Do ask, RecipeHolder<StationRecipe> h) {
        StationRecipe r = h.value();
        String id = h.id().toString();
        int level = Unlocks.effectiveLevel(p, Profession.ALCHEMIST);
        if (level < r.numbers().level()) {
            return Component.translatable("message.mod_template.research.level", r.numbers().level(), level);
        }
        Journals journals = Journals.get(p.server);
        boolean known = journals.knows(p.getUUID(), id);
        boolean free = p.getAbilities().instabuild;
        return switch (ask.what()) {
            case TRY -> {
                int n = r.parts().size();
                if (known || ask.a() < 0 || ask.b() < 0 || ask.c() < 0 || ask.a() >= n || ask.b() >= n || ask.c() >= n) {
                    yield null;
                }
                if (!free && Stock.take(p.getInventory(), powders(r, ask.a(), ask.b(), ask.c()), 0) == null) {
                    yield Component.translatable("message.mod_template.research.powders");
                }
                Mix mix = Mix.tried(secret(p, h), ask.a(), ask.b(), ask.c());
                if (!mix.solved()) {
                    journals.note(p.getUUID(), id, mix);
                    p.level().playSound(null, ask.pos(), SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.8f, 0.8f + mix.right() * 0.2f);
                    p.serverLevel().sendParticles(ParticleTypes.SMOKE, ask.pos().getX() + 0.5, ask.pos().getY() + 1.1, ask.pos().getZ() + 0.5,
                        8, 0.15, 0.1, 0.15, 0.01);
                    yield null;
                }
                journals.learn(p.getUUID(), id);
                ProfessionXp.award(p, Profession.ALCHEMIST, Math.round(r.numbers().xp()));
                com.example.mod_template.profession.Deed.RESEARCHED.done(p);
                hand(p, r);
                p.sendSystemMessage(Component.translatable("message.mod_template.research.found", r.result().getHoverName())
                    .withStyle(s -> s.withColor(Profession.ALCHEMIST.color())));
                p.level().playSound(null, ask.pos(), SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.7f, 1.5f);
                p.serverLevel().sendParticles(ParticleTypes.WITCH, ask.pos().getX() + 0.5, ask.pos().getY() + 1.2, ask.pos().getZ() + 0.5,
                    30, 0.3, 0.3, 0.3, 0.1);
                yield null;
            }
            case MAKE -> {
                if (!known) {
                    yield null;
                }
                Mix s = secret(p, h);
                List<StationRecipe.Part> parts = new ArrayList<>(powders(r, s.a(), s.b(), s.c()));
                parts.add(new StationRecipe.Part(Ingredient.of(Items.GLASS_BOTTLE), r.result().getCount()));
                if (!free && Stock.take(p.getInventory(), parts, 0) == null) {
                    yield Component.translatable("message.mod_template.research.make");
                }
                hand(p, r);
                p.level().playSound(null, ask.pos(), SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.8f, 1.2f);
                yield null;
            }
            case WRITE -> {
                if (!known) {
                    yield null;
                }
                if (!free && Stock.take(p.getInventory(), List.of(new StationRecipe.Part(Ingredient.of(Items.PAPER), 1),
                    new StationRecipe.Part(Ingredient.of(Items.INK_SAC), 1)), 0) == null) {
                    yield Component.translatable("message.mod_template.research.paper");
                }
                ItemStack notes = new ItemStack(RoyalContent.RESEARCH_NOTES);
                ResearchNotesItem.write(notes, h.id());
                MadeBy.sign(notes, Maker.signature(p, Profession.ALCHEMIST));
                Parcels.give(p.server, p.getUUID(), List.of(notes));
                p.level().playSound(null, ask.pos(), SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1f, 1f);
                yield null;
            }
        };
    }

    private static void hand(ServerPlayer p, StationRecipe r) {
        ItemStack drink = r.result().copy();
        MadeBy.sign(drink, Maker.signature(p, Profession.ALCHEMIST));
        Parcels.give(p.server, p.getUUID(), List.of(drink));
    }

    /** The three chosen powders as parts, the same one twice put together. */
    public static List<StationRecipe.Part> powders(StationRecipe r, int... chosen) {
        int[] times = new int[r.parts().size()];
        for (int c : chosen) {
            times[c]++;
        }
        List<StationRecipe.Part> out = new ArrayList<>();
        for (int i = 0; i < times.length; i++) {
            if (times[i] > 0) {
                StationRecipe.Part part = r.parts().get(i);
                out.add(new StationRecipe.Part(part.ingredient(), part.count() * times[i]));
            }
        }
        return out;
    }
}
