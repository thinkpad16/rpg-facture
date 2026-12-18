package com.example.mod_template.jeweler;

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
 * The jeweler's own pieces, made at the table from a list ({@code data/<ns>/jewelcraft/*.json}): the RPG Series' wands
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

    static void sendBook(ServerPlayer player) {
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
        if (!(table.getBlock() instanceof JewelerTableBlock) || p.distanceToSqr(pos.getCenter()) > 64 || !JewelerWork.practises(p)) {
            return;
        }
        ForgingRecipe recipe = find(id);
        if (recipe == null) {
            return;
        }
        if (Unlocks.effectiveLevel(p, Profession.JEWELER) < recipe.level()) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.locked", recipe.level())
                .withStyle(ChatFormatting.RED), true);
            return;
        }
        if (!ForgingRecipes.missing(recipe, carried(p)).isEmpty() && !p.getAbilities().instabuild) {
            p.displayClientMessage(Component.translatable("message.mod_template.jewelcraft.missing"), true);
            return;
        }
        int[] token = new int[1];
        float ease = JewelerWork.ease(p, table, 0f);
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
            } else if (t.getItem() instanceof CutGemItem) {
                focus = t;
            }
        }
        ItemStack piece = build(recipe, base, p.getRandom(), grade, ItemLevels.characterLevel(p), cap(taken));
        com.example.mod_template.craft.Maker.sign(piece, p);
        int stars = CropQuality.readFromStack(piece).level();
        if (!focus.isEmpty()) {
            GemKind kind = Gems.cutKind(focus);
            double v = Gems.strength(focus) * (grade == 3 ? 1.1 : grade == 2 ? 1.0 : 0.9) * Jewel.nextSocketWeight(piece)
                * (1 + JewelerWork.affinity(p, kind));
            Jewel.add(piece, new Jewel.Setting(kind, OreQuality.read(focus), Math.round(v * 10000) / 10000.0));
            Jewel.refresh(piece);
        }
        JewelerWork.give(p, piece);
        int xp = switch (recipe.tier()) {
            case 1 -> 6;
            case 2 -> 12;
            case 3 -> 20;
            case 4 -> 30;
            default -> 45;
        };
        ProfessionXp.award(p, Profession.JEWELER, JewelerWork.xp(p, Math.round(xp * (0.6f + 0.2f * grade))));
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
            if (t.getItem() instanceof CutGemItem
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
        int stars = ForgeWork.rollStars(accuracy, cap, random.nextGaussian());
        ForgeWork.applyStars(piece, stars);
        CustomData.update(DataComponents.CUSTOM_DATA, piece, t -> t.putInt(Jewel.JEWELCRAFT, stars));
        if (!Jewel.gems(piece).isEmpty()) {
            Jewel.refresh(piece);
        }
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
