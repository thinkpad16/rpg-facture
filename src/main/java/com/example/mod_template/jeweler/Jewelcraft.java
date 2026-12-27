package com.example.mod_template.jeweler;

import com.example.mod_template.compat.Claims;
import com.example.mod_template.compat.ItemLevels;
import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.net.JewelcraftPayloads;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import com.example.mod_template.smith.SmithPerks;
import com.example.mod_template.unlock.Unlocks;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The jeweler's own pieces, made at the table from a list (recipes of type {@code mod_template:jewelcraft}, in
 * {@code data/<ns>/recipe/jewelcraft/}, and the old folder {@code data/<ns>/jewelcraft/*.json}): the RPG Series' wands
 * and staves (Wizards, Elemental Wizards, Paladins, their Loot n Explore boss staves), the bards' lutes and lyres, the
 * Jewelry mod's rings and necklaces. Each is engraved in the «Гравіювання» game; its grade gives the piece its stars
 * (1–4, stronger stats, as a smith's), its level (the maker's, by the game), and a staff's focus gem sits in its socket.
 */
public final class Jewelcraft {

    private Jewelcraft() {
    }

    public static void init() {
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(
            ForgingRecipes.listener("jewelcraft", ForgingRecipes.JEWEL_SERVER));
        PayloadTypeRegistry.playS2C().register(JewelcraftPayloads.Book.TYPE, JewelcraftPayloads.Book.CODEC);
        PayloadTypeRegistry.playS2C().register(JewelcraftPayloads.Open.TYPE, JewelcraftPayloads.Open.CODEC);
        PayloadTypeRegistry.playC2S().register(JewelcraftPayloads.Pick.TYPE, JewelcraftPayloads.Pick.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(JewelcraftPayloads.Pick.TYPE,
            (payload, context) -> context.server().execute(() -> pick(context.player(), payload.pos(), payload.recipe())));
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) {
                server.getPlayerList().getPlayers().forEach(Jewelcraft::sendBook);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sendBook(handler.getPlayer()));
    }

    public static void sendBook(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, JewelcraftPayloads.Book.TYPE)) {
            ServerPlayNetworking.send(player, new JewelcraftPayloads.Book(ForgingRecipes.JEWEL_SERVER.json()));
        }
    }

    /** Right click on the table with an empty hand: the list of pieces opens. */
    public static void open(ServerPlayer p, BlockPos table) {
        if (!JewelerWork.practises(p)) {
            return;
        }
        ServerPlayNetworking.send(p, new JewelcraftPayloads.Open(table));
    }

    /** What the player carries, as the materials a recipe is taken from. */
    static List<ItemStack> carried(ServerPlayer p) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.isEmpty()) {
                out.add(s);
            }
        }
        return out;
    }

    static void pick(ServerPlayer p, BlockPos pos, String id) {
        BlockState table = p.level().getBlockState(pos);
        if (!(table.getBlock() instanceof JewelerTableBlock) || p.distanceToSqr(pos.getCenter()) > 64
            || !Claims.orTell(p, Claims.mayUse(p, pos)) || !JewelerWork.practises(p)) {
            return;
        }
        ForgingRecipe recipe = find(id);
        if (recipe == null) {
            return;
        }
        if (Unlocks.effectiveLevel(p, Profession.JEWELER) < recipe.level()) {
            com.example.mod_template.profession.Refuse.level(p, "message.mod_template.jewelcraft.locked", Profession.JEWELER, recipe.level());
            return;
        }
        if (!ForgingRecipes.missing(recipe, carried(p)).isEmpty() && !p.getAbilities().instabuild) {
            p.displayClientMessage(Component.translatable("message.mod_template.jewelcraft.missing"), true);
            return;
        }
        int[] token = new int[1];
        float ease = JewelerWork.ease(p, table, JewelerWork.rank(p, "artificer_oath") > 0 ? 0.1f : 0f);
        token[0] = CraftGame.start(p, pos, CraftGame.ENGRAVE, recipe.strikes(), ease,
            color(recipe), new CraftGame.Host() {
                @Override
                public void played(ServerPlayer sp, int grade) {
                    make(sp, recipe, grade);
                }

                @Override
                public boolean waiting(int t) {
                    return t == token[0];
                }
            });
    }

    static ForgingRecipe find(String id) {
        for (ForgingRecipe r : ForgingRecipes.JEWEL_SERVER.all()) {
            if (r.id().toString().equals(id)) {
                return r;
            }
        }
        return null;
    }

    /** The ink of the engraving: gold for rings, a school's colour for the rest. */
    static int color(ForgingRecipe r) {
        String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(r.result()).getPath();
        if (path.contains("fire") || path.contains("ruby")) {
            return 0xE8503A;
        }
        if (path.contains("frost") || path.contains("crystal") || path.contains("glacial")) {
            return 0x7AD0F0;
        }
        if (path.contains("aqua") || path.contains("kelp") || path.contains("sapphire")) {
            return 0x3C8CE0;
        }
        if (path.contains("terra") || path.contains("clay") || path.contains("jade")) {
            return 0x6AB04A;
        }
        if (path.contains("wind") || path.contains("feather")) {
            return 0xC8E8D8;
        }
        if (path.contains("holy") || path.contains("acolyte") || path.contains("citrine")) {
            return 0xF0D870;
        }
        if (path.contains("arcane") || path.contains("wizard") || path.contains("tanzanite")) {
            return 0xB06AE8;
        }
        return 0xFFC83C;
    }

    /** The game is over: grade 0 spoils the materials but the base piece and the gem; 1..3 make the piece. */
    static void make(ServerPlayer p, ForgingRecipe recipe, int grade) {
        List<ItemStack> have = carried(p);
        boolean free = p.getAbilities().instabuild;
        if (!free && !ForgingRecipes.missing(recipe, have).isEmpty()) {
            return;
        }
        if (grade == 0 && JewelerWork.rank(p, "crown_jeweler") > 0) {
            // «Клеймо майстра»: a master's slip still makes the piece, at its lowest
            grade = 1;
        }
        if (grade == 0) {
            // a slip of the graver: the cheap materials are spent, the piece it was made up from and the gem are not
            if (!free) {
                List<ForgingRecipe.Part> spent = new ArrayList<>();
                spent.add(new ForgingRecipe.Part(net.minecraft.world.item.crafting.Ingredient.of(recipe.metal()), recipe.metalCount(), ""));
                for (ForgingRecipe.Part part : recipe.parts()) {
                    if (!part.key().equals("#mod_template:cut_gems")) {
                        spent.add(part);
                    }
                }
                for (ForgingRecipe.Part part : spent) {
                    int left = part.count();
                    for (ItemStack m : have) {
                        if (left > 0 && part.test(m)) {
                            int n = Math.min(left, m.getCount());
                            m.shrink(n);
                            left -= n;
                        }
                    }
                }
            }
            p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 0.8f, 1.2f);
            p.displayClientMessage(Component.translatable("message.mod_template.jewelcraft.spoiled").withStyle(ChatFormatting.RED), true);
            ProfessionXp.award(p, Profession.JEWELER, 2);
            return;
        }
        List<ItemStack> taken = free ? new ArrayList<>() : ForgingRecipes.take(recipe, have);
        ItemStack base = ItemStack.EMPTY;
        ItemStack focus = ItemStack.EMPTY;
        for (ItemStack t : taken) {
            if (recipe.base() != null && t.is(recipe.base())) {
                base = t;
            } else if (GemLink.isCut(t)) {
                focus = t;
            }
        }
        int cap = cap(taken);
        boolean jewelry = Jewel.trinket(new ItemStack(recipe.result()));
        // «Шедевр»: once a week the best stars the materials allow, and two sockets
        boolean masterpiece = false;
        if (JewelerWork.rank(p, "grand_artificer") > 0) {
            JewelerData d = JewelerData.of(p);
            long week = p.level().getDayTime() / (24000L * 7);
            if (d.artifactWeek != week) {
                d.artifactWeek = week;
                masterpiece = true;
            }
        }
        ItemStack piece = build(recipe, base, p.getRandom(), masterpiece ? 3 : grade, ItemLevels.characterLevel(p), cap,
            masterpiece ? cap : -1);
        int stars = CropQuality.readFromStack(piece).level();
        // «Обереги» (rings, necklaces) and «Нитки чарів» (staves, wands, lutes): a chance of one more star, within the cap
        int bump = JewelerWork.rank(p, jewelry ? "ward_charms" : "spell_threads");
        if (!masterpiece && bump > 0 && stars < cap && p.getRandom().nextInt(100) < 10 * bump) {
            piece = build(recipe, base, p.getRandom(), grade, ItemLevels.characterLevel(p), cap, stars + 1);
            stars = CropQuality.readFromStack(piece).level();
        }
        com.example.mod_template.craft.Maker.sign(piece, com.example.mod_template.craft.Maker.signature(p, com.example.mod_template.profession.Profession.JEWELER));
        // its sockets: one, two at ★★★★ (★★★ with «Друге гніздо», or a masterpiece)
        Jewel.setSockets(piece, masterpiece ? 2 : Jewel.maxSockets(piece, JewelerWork.rank(p, "recharge")));
        if (!focus.isEmpty()) {
            GemLink.insert(piece, focus);
        }
        if (jewelry) {
            if (JewelerWork.rank(p, "matched_set") > 0) {
                String who = p.getGameProfile().getName();
                boolean small = JewelerWork.rank(p, "royal_regalia") > 0;
                CustomData.update(DataComponents.CUSTOM_DATA, piece, t -> {
                    t.putString(GemLedger.SET_KEY, who);
                    if (small) {
                        t.putBoolean(GemLedger.SET_SMALL_KEY, true);
                    }
                });
            }
            int soul = JewelerWork.rank(p, "soul_binding");
            if (soul > 0) {
                Jewel.flag(piece, Jewel.BOUND, soul);
            }
        }
        JewelerWork.give(p, piece);
        ProfessionXp.award(p, Profession.JEWELER, JewelerWork.xp(p, JewelerWork.pieceXp(recipe.level(), grade)));
        com.example.mod_template.profession.Deed.JEWELS.done(p);
        if (stars >= 4) {
            com.example.mod_template.profession.Deed.LEGENDS.done(p);
        }
        p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1f, 1.1f + 0.1f * grade);
        p.displayClientMessage(Component.translatable("message.mod_template.jewelcraft.made", piece.getHoverName(),
            "★".repeat(Math.max(1, stars))).withStyle(ChatFormatting.AQUA), true);
    }

    /**
     * The most stars these materials allow (strictly governed by material quality, matching Blacksmith/Alchemist/Cook):
     * plain/standard materials cap at {@code ★★} (never Blue {@code ★★★}), Blue ({@code SELECT}) gems/materials
     * unlock {@code ★★★}, and Gold ({@code PURE}) gems/materials unlock {@code ★★★★}.
     */
    static int cap(List<ItemStack> taken) {
        float sum = 0f;
        int n = 0;
        for (ItemStack t : taken) {
            if (t.getItem() instanceof CutGemItem || GemLink.isCut(t)
                || com.example.mod_template.smith.Alloys.isExplicitlyGraded(t)) {
                sum += com.example.mod_template.smith.Alloys.starsOf(t) * t.getCount();
                n += t.getCount();
            }
        }
        if (n <= 0) {
            return 2;
        }
        return Math.max(1, Math.min(4, Math.round(sum / n)));
    }

    /**
     * The piece itself: up from its base (which keeps its enchantments, name and gems), its stars rolled from the
     * game's grade (as a smith's), its level the maker's by the game, and the jeweler's mark (one socket of its own).
     */
    public static ItemStack build(ForgingRecipe recipe, ItemStack base, net.minecraft.util.RandomSource random, int grade,
                                  int makerLevel, int cap) {
        return build(recipe, base, random, grade, makerLevel, cap, -1);
    }

    /** As {@link #build(ForgingRecipe, ItemStack, net.minecraft.util.RandomSource, int, int, int)}; {@code stars} ≥ 1 sets them. */
    public static ItemStack build(ForgingRecipe recipe, ItemStack base, net.minecraft.util.RandomSource random, int grade,
                                  int makerLevel, int cap, int forcedStars) {
        ItemStack piece;
        int level = 0;
        if (!base.isEmpty()) {
            piece = base.transmuteCopy(recipe.result(), 1);
            piece.set(DataComponents.ATTRIBUTE_MODIFIERS, SmithPerks.modifiers(new ItemStack(recipe.result())));
            level = ItemLevels.levelOf(piece);
            ItemLevels.clear(piece);
            CropQuality.writeToStack(piece, CropQuality.NONE);
        } else {
            piece = new ItemStack(recipe.result());
        }
        float accuracy = grade / 3f;
        if (makerLevel > 0) {
            level = Math.max(level, Math.max(1, Math.min(ItemLevels.CAP, makerLevel + ForgeWork.rollOffset(accuracy, random.nextGaussian()))));
        }
        ItemLevels.apply(piece, level);
        int stars = forcedStars >= 1 ? Math.min(4, forcedStars) : ForgeWork.rollStars(accuracy, cap, random.nextGaussian());
        ForgeWork.applyStars(piece, stars);
        CustomData.update(DataComponents.CUSTOM_DATA, piece, t -> t.putInt(Jewel.JEWELCRAFT, stars));
        return piece;
    }

    /** Jewelcraft recipes that open at this jeweler level. */
    public static int openingAt(int level) {
        int n = 0;
        for (ForgingRecipe r : ForgingRecipes.JEWEL_SERVER.all()) {
            n += level > 0 && r.level() == level ? 1 : 0;
        }
        return n;
    }

    public static ResourceLocation idOf(ForgingRecipe r) {
        return r.id();
    }
}
