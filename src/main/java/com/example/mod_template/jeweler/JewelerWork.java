package com.example.mod_template.jeweler;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.unlock.Unlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * The jeweler's work at the table: cutting a vein's core into a gem («Огранювання»), setting a gem into a ring, necklace
 * or crown («Оправа»), taking one out, making the crown, and the perks that act on all of it.
 */
public final class JewelerWork {

    /** Jeweler level each ore's gems open at, for cutting and setting. */
    static final int[] TIER_LEVEL = {0, 10, 25, 45, 65};
    static final int NUGGETS = 2;

    private JewelerWork() {
    }

    public static int rank(@Nullable Player player, String perk) {
        if (!(player instanceof ServerPlayer sp) || ProfessionXp.isMachine(sp)) {
            return 0;
        }
        var data = ProfessionService.get(sp);
        return data.isChosen(Profession.JEWELER) ? data.get(Profession.JEWELER).rank(perk) : 0;
    }

    public static int level(RpgOreTier tier) {
        return TIER_LEVEL[tier.ordinal()];
    }

    /** Jeweler level for the n-th socket a piece gets (1st, 2nd, 3rd). */
    static final int[] SOCKET_LEVEL = {5, 20, 40};

    public static int openingAt(int level) {
        int n = GemKind.openingAt(level) + Jewelcraft.openingAt(level);
        for (int l : SOCKET_LEVEL) {
            n += level > 0 && l == level ? 1 : 0;
        }
        return n;
    }

    static boolean practises(ServerPlayer p) {
        if (!p.getAbilities().instabuild && !ProfessionXp.practises(p, Profession.JEWELER)) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.not_jeweler"), true);
            return false;
        }
        return true;
    }

    private static boolean canWork(ServerPlayer p, GemKind kind) {
        if (!practises(p)) {
            return false;
        }
        if (Unlocks.effectiveLevel(p, Profession.JEWELER) < kind.level()) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.locked", kind.level())
                .withStyle(ChatFormatting.RED), true);
            return false;
        }
        return true;
    }

    static float ease(ServerPlayer p, BlockState table, float extra) {
        float e = CraftGame.ease(Unlocks.effectiveLevel(p, Profession.JEWELER)) + 0.1f * rank(p, "fine_files")
            + (table.getValue(JewelerTableBlock.HAS_MAGNIFIER) ? 0.1f : 0f) + extra;
        return Mth.clamp(e, 0f, 0.7f);
    }

    public static int colorOf(RpgOreTier t) {
        return color(t);
    }

    public static int colorOf(GemKind k) {
        return k.color();
    }

    static int color(RpgOreTier t) {
        return (Math.round(t.particleR() * 255) << 16) | (Math.round(t.particleG() * 255) << 8) | Math.round(t.particleB() * 255);
    }

    /** Right click on the table with something in hand; true when the jeweler's work took it. */
    public static boolean use(ServerPlayer p, InteractionHand hand, ItemStack held, BlockPos pos, BlockState table) {
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack other = p.getItemInHand(otherHand);
        GemKind raw = Gems.rawKind(held);
        if (raw != null) {
            startCut(p, hand, held, raw, pos, table);
            return true;
        }
        GemKind cut = Gems.cutKind(held);
        if (cut != null && p.isShiftKeyDown() && !Jewel.settable(other) && rank(p, "heart_of_stone") > 0) {
            heartOfStone(p, held);
            return true;
        }
        if (cut != null && Jewel.settable(other)) {
            startSet(p, hand, held, otherHand, other, cut, pos, table);
            return true;
        }
        if (cut != null) {
            p.displayClientMessage(Component.translatable(Jewel.gear(other) ? "message.mod_template.jeweler.no_socket"
                : "message.mod_template.jeweler.set_hint"), true);
            return true;
        }
        if (held.getItem() instanceof GemSocketItem) {
            if (Jewel.gear(other)) {
                startFit(p, hand, otherHand, pos, table);
            } else {
                p.displayClientMessage(Component.translatable("message.mod_template.jeweler.socket_hint"), true);
            }
            return true;
        }
        if (held.is(Items.GOLD_INGOT) && p.isShiftKeyDown()) {
            startSocket(p, hand, pos, table);
            return true;
        }
        if ((Jewel.jewelry(held) || Jewel.gear(held)) && p.isShiftKeyDown()) {
            takeOut(p, held);
            return true;
        }
        if (held.is(Items.GOLDEN_HELMET)) {
            makeCrown(p, hand, held);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ cutting

    private static Gems.Cut chosenCut(ServerPlayer p) {
        if (!p.isShiftKeyDown()) {
            return Gems.Cut.FACETED;
        }
        if (rank(p, "brilliant_cut") > 0) {
            return Gems.Cut.BRILLIANT;
        }
        return rank(p, "cabochon") > 0 ? Gems.Cut.CABOCHON : Gems.Cut.FACETED;
    }

    private static void startCut(ServerPlayer p, InteractionHand hand, ItemStack held, GemKind tier, BlockPos pos, BlockState table) {
        if (!canWork(p, tier)) {
            return;
        }
        Gems.Cut cut = chosenCut(p);
        int lines = 4 + rank(p, "facet_master") + (cut == Gems.Cut.BRILLIANT ? 2 : 0);
        float extra = cut == Gems.Cut.CABOCHON ? 0.15f : cut == Gems.Cut.BRILLIANT ? -0.1f : 0f;
        boolean vise = table.getValue(JewelerTableBlock.HAS_VISE);
        int[] token = new int[1];
        token[0] = CraftGame.start(p, pos, CraftGame.CUT, lines, ease(p, table, extra), tier.color(), new CraftGame.Host() {
            @Override
            public void played(ServerPlayer sp, int grade) {
                finishCut(sp, hand, tier, cut, grade, vise);
            }

            @Override
            public boolean waiting(int t) {
                return t == token[0] && Gems.rawKind(p.getItemInHand(hand)) == tier;
            }
        });
        if (cut != Gems.Cut.FACETED) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.cut." + cut.id()), true);
        }
    }

    /** The chance a cut cracks the stone: only on a poor game, less with the loupe, the flawless eye and the vise. */
    static float crackChance(ServerPlayer p, int grade, Gems.Cut cut, boolean vise) {
        if (grade >= 2 || cut == Gems.Cut.CABOCHON || rank(p, "heart_of_stone") > 0) {
            return 0f;
        }
        float c = grade == 0 ? 0.5f : 0.15f;
        c *= 1f - 0.05f * rank(p, "steady_loupe");
        c *= 1f - 0.25f * rank(p, "flawless_eye");
        return vise ? c * 0.5f : c;
    }

    static void finishCut(ServerPlayer p, InteractionHand hand, GemKind tier, Gems.Cut cut, int grade, boolean vise) {
        ItemStack raw = p.getItemInHand(hand);
        if (Gems.rawKind(raw) != tier) {
            return;
        }
        // Mined ore cores keep strictly at most their raw OreQuality (non-blue stone never jumps to blue!);
        // Jewelry-mod stones carry no mining grade, so high skill + perks decide up to SELECT/PURE.
        int q = tier.jewelry() ? OreQuality.STANDARD.level() : OreQuality.read(raw).level();
        int maxQ = tier.jewelry() ? OreQuality.PURE.level() : q;
        if (!p.getAbilities().instabuild) {
            raw.shrink(1);
        }
        var r = p.getRandom();
        if (r.nextFloat() < crackChance(p, grade, cut, vise)) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 1f, 0.6f);
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.cracked").withStyle(ChatFormatting.RED), true);
            ProfessionXp.award(p, Profession.JEWELER, 2);
            return;
        }
        if (tier.jewelry()) {
            if (grade >= 3) {
                q++;
            } else if (grade <= 1) {
                q--;
            }
        } else {
            if (grade == 0 || (grade == 1 && r.nextBoolean())) {
                q--;
            }
        }
        int paste = rank(p, "polishing_paste");
        if (paste > 0 && q < maxQ && r.nextInt(100) < 15 * paste) {
            q++;
        }
        int facets = rank(p, "facet_master");
        if (grade >= 3 && facets > 0 && q < maxQ && r.nextInt(100) < 20 * facets) {
            q++;
        }
        q = Math.max(0, Math.min(maxQ, q));
        int starRank = rank(p, "star_cut");
        boolean star = tier.starable() && starRank > 0 && r.nextInt(100) < 10 * starRank;
        int large = rank(p, "large_stones");
        int count = 1 + (large > 0 && r.nextInt(100) < 10 * large ? 1 : 0);
        ItemStack gem = Gems.cutGem(tier);
        gem.setCount(count);
        OreQuality grade4 = OreQuality.of(q);
        OreQuality.write(gem, grade4);
        Gems.mark(gem, cut, star, rank(p, "lapidary_oath") > 0);
        give(p, gem);
        ProfessionXp.award(p, Profession.JEWELER, xp(p, 4 + 3 * tier.weight() + 2 * grade));
        p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1f, 1.2f + 0.1f * grade);
        p.displayClientMessage(Component.translatable(count > 1 ? "message.mod_template.jeweler.cut_two" : "message.mod_template.jeweler.cut_done",
            Component.translatable(grade4.translationKey()).withStyle(grade4.color())).withStyle(star ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.AQUA), true);
    }

    // ------------------------------------------------------------------ setting

    private static boolean hasNuggets(ServerPlayer p) {
        return p.getAbilities().instabuild || p.getInventory().countItem(Items.GOLD_NUGGET) >= NUGGETS;
    }

    private static void startSet(ServerPlayer p, InteractionHand hand, ItemStack gem, InteractionHand pieceHand, ItemStack piece,
                                 GemKind tier, BlockPos pos, BlockState table) {
        if (!canWork(p, tier)) {
            return;
        }
        if (Jewel.jewelry(piece) && Jewel.gems(piece).isEmpty() && !Jewel.has(piece, Jewel.SOCKETS)) {
            Jewel.setSockets(piece, Jewel.sockets(piece) + (rank(p, "artificer_oath") > 0 ? 1 : 0));
        }
        if (Jewel.full(piece)) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.full"), true);
            return;
        }
        boolean scale = table.getValue(JewelerTableBlock.HAS_SCALE);
        if (!scale && !hasNuggets(p)) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.nuggets", NUGGETS), true);
            return;
        }
        int[] token = new int[1];
        token[0] = CraftGame.start(p, pos, CraftGame.SET, 4, ease(p, table, 0f), tier.color(), new CraftGame.Host() {
            @Override
            public void played(ServerPlayer sp, int grade) {
                finishSet(sp, hand, pieceHand, tier, grade, scale);
            }

            @Override
            public boolean waiting(int t) {
                return t == token[0] && Gems.cutKind(p.getItemInHand(hand)) == tier && Jewel.settable(p.getItemInHand(pieceHand));
            }
        });
    }

    /** The strength a gem gets from its setting: the game, «Живий метал», «Зачаровані оправи», the weekly Artifact. */
    static void finishSet(ServerPlayer p, InteractionHand hand, InteractionHand pieceHand, GemKind tier, int grade, boolean scale) {
        ItemStack gem = p.getItemInHand(hand);
        ItemStack piece = p.getItemInHand(pieceHand);
        if (Gems.cutKind(gem) != tier || !Jewel.settable(piece) || Jewel.full(piece)) {
            return;
        }
        int leaf = rank(p, "gold_leaf");
        if (!scale && !p.getAbilities().instabuild && !(leaf > 0 && p.getRandom().nextInt(100) < 10 * leaf)) {
            int left = NUGGETS;
            for (int i = 0; i < p.getInventory().getContainerSize() && left > 0; i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (s.is(Items.GOLD_NUGGET)) {
                    int take = Math.min(left, s.getCount());
                    s.shrink(take);
                    left -= take;
                }
            }
        }
        if (grade == 0 && Jewel.gems(piece).isEmpty() && rank(p, "matched_set") > 0) {
            grade = 2;
        }
        if (grade == 0) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 1f, 1.4f);
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.slipped").withStyle(ChatFormatting.RED), true);
            ProfessionXp.award(p, Profession.JEWELER, 2);
            return;
        }
        double v = Gems.strength(gem) * (grade == 3 ? 1.1 : grade == 2 ? 1.0 : 0.9);
        v *= Jewel.nextSocketWeight(piece);
        v *= 1 + affinity(p, tier);
        int living = rank(p, "living_metal");
        v *= 1 + 0.01 * living * (Unlocks.effectiveLevel(p, Profession.JEWELER) / 10);
        int ench = rank(p, "enchanted_settings");
        boolean enchanted = ench > 0 && p.getRandom().nextInt(100) < 10 * ench;
        if (enchanted) {
            v *= 1.25;
        }
        boolean artifact = false;
        if (rank(p, "grand_artificer") > 0) {
            JewelerData d = JewelerData.of(p);
            long week = p.level().getDayTime() / (24000L * 7);
            if (d.artifactWeek != week) {
                d.artifactWeek = week;
                artifact = true;
                v *= 2;
            }
        }
        Jewel.add(piece, new Jewel.Setting(tier, OreQuality.read(gem), Math.round(v * 10000) / 10000.0));
        if (rank(p, "gem_resonance") > 0) {
            Jewel.flag(piece, Jewel.RESONANCE, 1);
            Jewel.refresh(piece);
        }
        int soul = rank(p, "soul_binding");
        if (soul > 0) {
            Jewel.flag(piece, Jewel.BOUND, soul);
        }
        if (piece.getItem() instanceof RoyalCrownItem && rank(p, "royal_regalia") > 0) {
            Jewel.flag(piece, Jewel.REGALIA, 1);
        }
        if (!p.getAbilities().instabuild) {
            gem.shrink(1);
        }
        ProfessionXp.award(p, Profession.JEWELER, xp(p, 6 + 3 * tier.weight() + 2 * grade));
        p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.5f, 1.8f);
        String key = artifact ? "message.mod_template.jeweler.artifact" : enchanted ? "message.mod_template.jeweler.enchanted"
            : "message.mod_template.jeweler.set_done";
        p.displayClientMessage(Component.translatable(key).withStyle(artifact ? ChatFormatting.GOLD : ChatFormatting.AQUA), true);
    }

    // ------------------------------------------------------------------ the rest

    /** «Перезакріпка»: the last gem comes out of a piece, whole with 50/100%. */
    static void takeOut(ServerPlayer p, ItemStack piece) {
        int r = rank(p, "resetting");
        if (r <= 0 && !p.getAbilities().instabuild) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.no_resetting"), true);
            return;
        }
        Jewel.Setting s = Jewel.removeLast(piece);
        if (s == null) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.empty"), true);
            return;
        }
        if (p.getAbilities().instabuild || r >= 2 || p.getRandom().nextBoolean()) {
            ItemStack gem = Gems.cutGem(s.kind());
            OreQuality.write(gem, s.quality());
            give(p, gem);
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.taken_out"), true);
        } else {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.cracked").withStyle(ChatFormatting.RED), true);
        }
        p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8f, 1.3f);
    }

    /** «Коронний Ювелір»: a golden helmet becomes the Crown of the Kingdom. */
    static void makeCrown(ServerPlayer p, InteractionHand hand, ItemStack helmet) {
        if (rank(p, "crown_jeweler") <= 0 && !p.getAbilities().instabuild) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.no_crown"), true);
            return;
        }
        p.setItemInHand(hand, new ItemStack(JewelerContent.ROYAL_CROWN));
        ProfessionXp.award(p, Profession.JEWELER, 30);
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.2f);
        p.displayClientMessage(Component.translatable("message.mod_template.jeweler.crown").withStyle(ChatFormatting.GOLD), true);
    }

    /** «Серце Каменю»: once a day a cut gem becomes pure. */
    static void heartOfStone(ServerPlayer p, ItemStack gem) {
        JewelerData d = JewelerData.of(p);
        long day = p.level().getDayTime() / 24000L;
        if (d.heartDay == day) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.heart_wait"), true);
            return;
        }
        if (OreQuality.read(gem) == OreQuality.PURE) {
            p.displayClientMessage(Component.translatable("message.mod_template.polish.done_already"), true);
            return;
        }
        d.heartDay = day;
        ItemStack one = gem.copyWithCount(1);
        if (!p.getAbilities().instabuild) {
            gem.shrink(1);
        }
        OreQuality.write(one, OreQuality.PURE);
        give(p, one);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.8f, 1.6f);
        p.displayClientMessage(Component.translatable("message.mod_template.jeweler.heart").withStyle(ChatFormatting.GOLD), true);
    }

    /** «Оцінювач»: +10/20% experience for cutting and setting. */
    static int xp(ServerPlayer p, int base) {
        return Math.round(base * (1 + 0.1f * rank(p, "appraiser")));
    }

    /** The artificer's craft with some ores: «Обереги», «Перезарядка», «Нитки чарів». */
    static double affinity(ServerPlayer p, GemKind kind) {
        return switch (kind.affinity()) {
            case "recharge" -> 0.15 * rank(p, "recharge");
            default -> 0.05 * rank(p, kind.affinity());
        };
    }

    // ------------------------------------------------------------------ sockets

    /** Shift + a gold ingot at the table: the «Оправа» game shapes it into a socket, its grade the game's. */
    private static void startSocket(ServerPlayer p, InteractionHand hand, BlockPos pos, BlockState table) {
        if (!practises(p)) {
            return;
        }
        if (Unlocks.effectiveLevel(p, Profession.JEWELER) < SOCKET_LEVEL[0]) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.locked", SOCKET_LEVEL[0])
                .withStyle(ChatFormatting.RED), true);
            return;
        }
        int[] token = new int[1];
        token[0] = CraftGame.start(p, pos, CraftGame.SET, 3, ease(p, table, 0.05f), 0xFFC83C, new CraftGame.Host() {
            @Override
            public void played(ServerPlayer sp, int grade) {
                madeSocket(sp, hand, grade);
            }

            @Override
            public boolean waiting(int t) {
                return t == token[0] && p.getItemInHand(hand).is(Items.GOLD_INGOT);
            }
        });
    }

    static void madeSocket(ServerPlayer p, InteractionHand hand, int grade) {
        ItemStack ingot = p.getItemInHand(hand);
        if (!ingot.is(Items.GOLD_INGOT)) {
            return;
        }
        if (!p.getAbilities().instabuild) {
            ingot.shrink(1);
        }
        int q = grade;
        int paste = rank(p, "polishing_paste");
        if (q < 3 && paste > 0 && p.getRandom().nextInt(100) < 15 * paste) {
            q++;
        }
        ItemStack socket = new ItemStack(JewelerContent.GEM_SOCKET);
        OreQuality grade4 = OreQuality.of(q);
        OreQuality.write(socket, grade4);
        give(p, socket);
        ProfessionXp.award(p, Profession.JEWELER, xp(p, 4 + 2 * grade));
        p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.4f, 1.9f);
        p.displayClientMessage(Component.translatable("message.mod_template.jeweler.socket_made",
            Component.translatable(grade4.translationKey()).withStyle(grade4.color())).withStyle(ChatFormatting.GOLD), true);
    }

    /** The socket in hand, armour or a weapon in the other: the «Оправа» game fits it (a slip only gives the socket back). */
    private static void startFit(ServerPlayer p, InteractionHand hand, InteractionHand pieceHand, BlockPos pos, BlockState table) {
        if (!practises(p)) {
            return;
        }
        ItemStack piece = p.getItemInHand(pieceHand);
        int has = Jewel.sockets(piece);
        if (has >= Jewel.maxSockets(piece)) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.sockets_full", Jewel.maxSockets(piece)), true);
            return;
        }
        int need = SOCKET_LEVEL[Math.min(SOCKET_LEVEL.length - 1, has)];
        if (Unlocks.effectiveLevel(p, Profession.JEWELER) < need) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.socket_locked", has + 1, need)
                .withStyle(ChatFormatting.RED), true);
            return;
        }
        int[] token = new int[1];
        token[0] = CraftGame.start(p, pos, CraftGame.SET, 2 + has, ease(p, table, 0f), 0xFFC83C, new CraftGame.Host() {
            @Override
            public void played(ServerPlayer sp, int grade) {
                fitted(sp, hand, pieceHand, grade);
            }

            @Override
            public boolean waiting(int t) {
                return t == token[0] && p.getItemInHand(hand).getItem() instanceof GemSocketItem && Jewel.gear(p.getItemInHand(pieceHand));
            }
        });
    }

    static void fitted(ServerPlayer p, InteractionHand hand, InteractionHand pieceHand, int grade) {
        ItemStack socket = p.getItemInHand(hand);
        ItemStack piece = p.getItemInHand(pieceHand);
        if (!(socket.getItem() instanceof GemSocketItem) || !Jewel.gear(piece) || Jewel.sockets(piece) >= Jewel.maxSockets(piece)) {
            return;
        }
        if (grade == 0) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 1f, 1.4f);
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.socket_slipped").withStyle(ChatFormatting.RED), true);
            ProfessionXp.award(p, Profession.JEWELER, 1);
            return;
        }
        Jewel.addSocket(piece, OreQuality.read(socket));
        if (!p.getAbilities().instabuild) {
            socket.shrink(1);
        }
        ProfessionXp.award(p, Profession.JEWELER, xp(p, 5 + 3 * Jewel.sockets(piece)));
        p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.5f, 1.6f);
        p.displayClientMessage(Component.translatable("message.mod_template.jeweler.socket_fitted", Jewel.sockets(piece),
            Jewel.maxSockets(piece)).withStyle(ChatFormatting.AQUA), true);
    }

    static void give(ServerPlayer p, ItemStack s) {
        if (!p.getInventory().add(s)) {
            p.drop(s, false);
        }
    }

    /** «Побратим шахтаря»: a jeweler with the perk within 16 blocks of a miner. */
    public static boolean friendNear(ServerPlayer miner) {
        for (ServerPlayer o : miner.serverLevel().players()) {
            if (o != miner && o.distanceToSqr(miner) <= 16 * 16 && rank(o, "miners_friend") > 0) {
                return true;
            }
        }
        return false;
    }
}
