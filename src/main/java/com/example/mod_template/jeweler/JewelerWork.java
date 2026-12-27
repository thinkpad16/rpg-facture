package com.example.mod_template.jeweler;

import com.example.mod_template.compat.Claims;
import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.net.JewelcraftPayloads;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.unlock.Unlocks;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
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
 * The jeweler's work at the table, with the Jewelry mod's gems and sockets ({@link GemLink}):
 * <ul>
 * <li>«Огранювання» — a raw stone in hand: choose one of its cuts, play the game; the grade is the stone's (a plain
 * stone ★★ at best, a miner's graded one up to its grade), a poor game loses one; a ★★★★ cut on a perfect game may turn
 * legendary (a second stat).</li>
 * <li>A gold ingot (shift) becomes a socket; the socket in hand, a piece in the other: it is fitted (1 socket, a ★★★★
 * piece 2). Anyone sets a cut gem into a socket at an anvil, as in Jewelry.</li>
 * <li>Shift + a piece: «Перезакріпка» takes its last gem out; shift + a cut gem: «Переогранка» cuts it anew.</li>
 * </ul>
 * The gem's strength is its cut and grade alone: perks give chances, ease and economy, never raw power (docs/jeweler-plan.md).
 */
public final class JewelerWork {

    /** Jeweler level each ore's gems open at, for cutting. */
    static final int[] TIER_LEVEL = {0, 10, 25, 45, 65};
    /** Jeweler level for a piece's first and second socket. */
    static final int[] SOCKET_LEVEL = {5, 40};
    /** A ★★★★ cut on a perfect game turns legendary this often (in 100). */
    static final int LEGENDARY_BASE = 4;

    private JewelerWork() {
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(JewelcraftPayloads.CutOpen.TYPE, JewelcraftPayloads.CutOpen.CODEC);
        PayloadTypeRegistry.playC2S().register(JewelcraftPayloads.CutPick.TYPE, JewelcraftPayloads.CutPick.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(JewelcraftPayloads.CutPick.TYPE, (payload, context) -> context.server().execute(
            () -> pickCut(context.player(), payload.pos(), payload.hand() == 1 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND,
                payload.cut(), payload.special())));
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

    /** The jeweler level each socket opens at: the first socket, the second one (for the unlocks list). */
    public static int[] socketLevels() {
        return SOCKET_LEVEL.clone();
    }

    public static int openingAt(int level) {
        int n = GemKind.openingAt(level) + Jewelcraft.openingAt(level);
        for (int l : SOCKET_LEVEL) {
            n += level > 0 && l == level ? 1 : 0;
        }
        return n;
    }

    static boolean practises(ServerPlayer p) {
        if (!p.getAbilities().instabuild && !ProfessionXp.practises(p, Profession.JEWELER)) {
            com.example.mod_template.profession.Refuse.profession(p, "message.mod_template.jeweler.not_jeweler");
            return false;
        }
        return true;
    }

    private static boolean canWork(ServerPlayer p, GemKind kind) {
        if (!practises(p)) {
            return false;
        }
        if (Unlocks.effectiveLevel(p, Profession.JEWELER) < kind.level()) {
            com.example.mod_template.profession.Refuse.level(p, "message.mod_template.jeweler.locked", Profession.JEWELER, kind.level());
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
        return GemKind.of(t).color();
    }

    public static int colorOf(GemKind k) {
        return k.color();
    }

    /** Right click on the table with something in hand; true when the jeweler's work took it. */
    public static boolean use(ServerPlayer p, InteractionHand hand, ItemStack held, BlockPos pos, BlockState table) {
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack other = p.getItemInHand(otherHand);
        if (!GemLink.on()) {
            return false;
        }
        GemKind raw = rawKind(held);
        if (raw != null) {
            openCuts(p, hand, held, raw, pos, false);
            return true;
        }
        GemCatalog.Entry cut = GemLink.entryOf(held);
        if (cut != null && p.isShiftKeyDown() && rank(p, "gem_resonance") > 0) {
            if (cut.legendary()) {
                p.displayClientMessage(Component.translatable("message.mod_template.jeweler.recut_legendary"), true);
            } else {
                openCuts(p, hand, held, GemKind.byId(cut.cut().stone()), pos, true);
            }
            return true;
        }
        if (GemLink.isCut(held)) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.set_hint"), true);
            return true;
        }
        if (held.getItem() instanceof GemSocketItem) {
            if (Jewel.socketable(other)) {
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
        if (Jewel.socketable(held) && p.isShiftKeyDown()) {
            if (Jewel.socketable(other) && rank(p, "living_metal") > 0) {
                transfer(p, held, other);
            } else {
                takeOut(p, held);
            }
            return true;
        }
        return false;
    }

    /** A raw stone: an ore's core or a Jewelry gem that is not cut yet. */
    @Nullable
    static GemKind rawKind(ItemStack held) {
        if (GemLink.isCut(held)) {
            return null;
        }
        return GemKind.raw(held);
    }

    // ------------------------------------------------------------------ cutting

    /**
     * The best grade (0..3) a stone allows: a miner's graded stone its own grade, a plain stone ★★ (material quality is
     * the ceiling, as for every profession).
     */
    static int capOf(ItemStack stone) {
        int standard = OreQuality.STANDARD.level();
        return OreQuality.has(stone) ? Math.max(0, OreQuality.read(stone).level()) : standard;
    }

    private static void openCuts(ServerPlayer p, InteractionHand hand, ItemStack held, @Nullable GemKind kind, BlockPos pos, boolean recut) {
        if (kind == null || !canWork(p, kind)) {
            return;
        }
        List<String> ids = new ArrayList<>();
        GemCatalog.Entry now = recut ? GemLink.entryOf(held) : null;
        for (GemCatalog.Cut c : GemLink.available(p.level(), kind.id())) {
            if (now == null || c != now.cut()) {
                ids.add(c.id());
            }
        }
        if (ids.isEmpty()) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.no_cuts"), true);
            return;
        }
        int cap = recut && now != null ? now.grade() : capOf(held);
        ServerPlayNetworking.send(p, new JewelcraftPayloads.CutOpen(pos, hand == InteractionHand.OFF_HAND ? 1 : 0, ids, cap, recut));
    }

    private static Gems.Cut manner(ServerPlayer p, boolean special) {
        if (!special) {
            return Gems.Cut.FACETED;
        }
        if (rank(p, "brilliant_cut") > 0) {
            return Gems.Cut.BRILLIANT;
        }
        return rank(p, "cabochon") > 0 ? Gems.Cut.CABOCHON : Gems.Cut.FACETED;
    }

    static void pickCut(ServerPlayer p, BlockPos pos, InteractionHand hand, String id, boolean special) {
        BlockState table = p.level().getBlockState(pos);
        GemCatalog.Cut cut = GemCatalog.byId(id);
        ItemStack held = p.getItemInHand(hand);
        if (cut == null || !(table.getBlock() instanceof JewelerTableBlock) || p.distanceToSqr(pos.getCenter()) > 64
            || !Claims.orTell(p, Claims.mayUse(p, pos))) {
            return;
        }
        GemCatalog.Entry was = GemLink.entryOf(held);
        boolean recut = was != null;
        GemKind kind = recut ? GemKind.byId(was.cut().stone()) : rawKind(held);
        if (kind == null || !kind.id().equals(cut.stone()) || !canWork(p, kind) || recut && (was.legendary() || rank(p, "gem_resonance") <= 0)) {
            return;
        }
        Gems.Cut manner = recut ? Gems.Cut.CABOCHON : manner(p, special);
        int lines = recut ? 3 : 4 + rank(p, "facet_master") + (manner == Gems.Cut.BRILLIANT ? 2 : 0);
        float extra = (manner == Gems.Cut.CABOCHON ? 0.15f : manner == Gems.Cut.BRILLIANT ? -0.1f : 0f)
            + (rank(p, "lapidary_oath") > 0 ? 0.1f : 0f);
        boolean vise = table.getValue(JewelerTableBlock.HAS_VISE);
        int cap = recut ? was.grade() : capOf(held);
        net.minecraft.world.item.Item item = held.getItem();
        int[] token = new int[1];
        token[0] = CraftGame.start(p, pos, CraftGame.CUT, lines, ease(p, table, extra), cut.color(), new CraftGame.Host() {
            @Override
            public void played(ServerPlayer sp, int grade) {
                finishCut(sp, hand, cut, cap, manner, grade, vise, recut);
            }

            @Override
            public boolean waiting(int t) {
                return t == token[0] && p.getItemInHand(hand).is(item);
            }
        });
        if (manner != Gems.Cut.FACETED && !recut) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.cut." + manner.id()), true);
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

    /** The chance (in 100) a ★★★★ cut on a perfect game turns legendary. */
    static int legendaryChance(ServerPlayer p, Gems.Cut manner) {
        return LEGENDARY_BASE + (manner == Gems.Cut.BRILLIANT ? 3 : 0) + 3 * rank(p, "star_cut");
    }

    static void finishCut(ServerPlayer p, InteractionHand hand, GemCatalog.Cut cut, int cap, Gems.Cut manner, int grade,
                          boolean vise, boolean recut) {
        ItemStack held = p.getItemInHand(hand);
        GemCatalog.Entry was = GemLink.entryOf(held);
        if (recut ? was == null || !was.cut().stone().equals(cut.stone()) : rawKind(held) == null) {
            return;
        }
        if (!p.getAbilities().instabuild) {
            held.shrink(1);
        }
        var r = p.getRandom();
        if (recut) {
            // «Переогранка»: the same grade, another face; a slip only wastes the time
            // (no experience either: the stone is never spent, so it could be turned over and over)
            give(p, GemLink.cutGem(p.level(), cut, cap, false));
            p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1f, 1.4f);
            return;
        }
        if (r.nextFloat() < crackChance(p, grade, manner, vise)) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 1f, 0.6f);
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.cracked").withStyle(ChatFormatting.RED), true);
            ProfessionXp.award(p, Profession.JEWELER, 2);
            return;
        }
        int q = cap;
        if (grade == 0 || grade == 1 && r.nextBoolean()) {
            q--;
        }
        // the paste and the facets win back a grade a poor game lost, never above the stone's own
        int paste = rank(p, "polishing_paste");
        if (paste > 0 && q < cap && r.nextInt(100) < 15 * paste) {
            q++;
        }
        int facets = rank(p, "facet_master");
        if (facets > 0 && q < cap && r.nextInt(100) < 20 * facets) {
            q++;
        }
        q = Mth.clamp(q, 0, cap);
        boolean legendary = false;
        if (q == 3 && grade >= 3) {
            JewelerData d = JewelerData.of(p);
            long week = p.level().getDayTime() / (24000L * 7);
            if (rank(p, "heart_of_stone") > 0 && d.heartWeek != week) {
                d.heartWeek = week;
                legendary = true;
            } else {
                legendary = r.nextInt(100) < legendaryChance(p, manner);
            }
        }
        int large = rank(p, "large_stones");
        int count = 1 + (large > 0 && r.nextInt(100) < 10 * large ? 1 : 0);
        ItemStack gem = GemLink.cutGem(p.level(), cut, q, legendary);
        if (gem.isEmpty()) {
            return;
        }
        gem.setCount(count);
        OreQuality grade4 = OreQuality.of(q);
        OreQuality.write(gem, grade4);
        give(p, gem);
        GemKind kind = GemKind.byId(cut.stone());
        ProfessionXp.award(p, Profession.JEWELER, xp(p, cutXp(kind == null ? 0 : kind.level(), grade, legendary)));
        com.example.mod_template.profession.Deed.GEMS_CUT.done(p);
        if (legendary) {
            com.example.mod_template.profession.Deed.LEGENDS.done(p);
        }
        p.level().playSound(null, p.blockPosition(), legendary ? SoundEvents.PLAYER_LEVELUP : SoundEvents.AMETHYST_BLOCK_RESONATE,
            SoundSource.BLOCKS, 1f, 1.2f + 0.1f * grade);
        String key = legendary ? "message.mod_template.jeweler.cut_legendary"
            : count > 1 ? "message.mod_template.jeweler.cut_two" : "message.mod_template.jeweler.cut_done";
        p.displayClientMessage(Component.translatable(key, Component.translatable(grade4.translationKey()).withStyle(grade4.color()))
            .withStyle(legendary ? ChatFormatting.GOLD : ChatFormatting.AQUA), true);
    }

    // ------------------------------------------------------------------ the rest

    /** «Перезакріпка»: the last gem comes out of a piece, whole with 50/100%. */
    static void takeOut(ServerPlayer p, ItemStack piece) {
        int r = rank(p, "resetting");
        if (r <= 0 && !p.getAbilities().instabuild) {
            com.example.mod_template.profession.Refuse.talent(p, "message.mod_template.jeweler.no_resetting", Profession.JEWELER, "resetting");
            return;
        }
        ItemStack gem = GemLink.takeLast(piece);
        if (gem.isEmpty()) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.empty"), true);
            return;
        }
        if (p.getAbilities().instabuild || r >= 2 || p.getRandom().nextBoolean()) {
            give(p, gem);
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.taken_out"), true);
        } else {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.cracked").withStyle(ChatFormatting.RED), true);
        }
        p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8f, 1.3f);
    }

    /** «Жива оправа»: once a day (twice at rank 2) the gems of one piece move whole into the other's empty sockets. */
    static void transfer(ServerPlayer p, ItemStack from, ItemStack to) {
        JewelerData d = JewelerData.of(p);
        long day = p.level().getDayTime() / 24000L;
        int uses = d.livingDay == day ? d.livingUses : 0;
        if (uses >= rank(p, "living_metal")) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.living_wait"), true);
            return;
        }
        int moved = 0;
        while (GemLink.sockets(to) > GemLink.filled(to)) {
            ItemStack gem = GemLink.takeLast(from);
            if (gem.isEmpty()) {
                break;
            }
            GemLink.insert(to, gem);
            moved++;
        }
        if (moved == 0) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.empty"), true);
            return;
        }
        d.livingDay = day;
        d.livingUses = uses + 1;
        p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1f, 1.2f);
        p.displayClientMessage(Component.translatable("message.mod_template.jeweler.living_done", moved).withStyle(ChatFormatting.AQUA), true);
    }

    /** Experience for a cut stone, by the level it opens at: 15 for the first ones, 353 for a draconite; half as much again when legendary. */
    public static int cutXp(int gemLevel, int grade, boolean legendary) {
        return Math.round((15f + 0.08f * gemLevel * gemLevel) * (0.6f + 0.2f * grade) * (legendary ? 1.5f : 1f));
    }

    /** Experience for a piece, by the level its recipe opens at: 60 for the first ones, 2571 for a level 90 one. */
    public static int pieceXp(int recipeLevel, int grade) {
        return Math.round((60f + 0.31f * recipeLevel * recipeLevel) * (0.6f + 0.2f * grade));
    }

    /** «Оцінювач»: +10/20% experience for cutting and setting. */
    static int xp(ServerPlayer p, int base) {
        return Math.round(base * (1 + 0.1f * rank(p, "appraiser")));
    }

    // ------------------------------------------------------------------ sockets

    /** Shift + a gold ingot at the table: the «Оправа» game shapes it into a socket. */
    private static void startSocket(ServerPlayer p, InteractionHand hand, BlockPos pos, BlockState table) {
        if (!practises(p)) {
            return;
        }
        if (Unlocks.effectiveLevel(p, Profession.JEWELER) < SOCKET_LEVEL[0]) {
            com.example.mod_template.profession.Refuse.level(p, "message.mod_template.jeweler.make_socket_locked", Profession.JEWELER, SOCKET_LEVEL[0]);
            return;
        }
        int[] token = new int[1];
        token[0] = CraftGame.start(p, pos, CraftGame.SET, 3, ease(p, table, 0.05f + 0.1f * rank(p, "enchanted_settings")), 0xFFC83C,
            new CraftGame.Host() {
                @Override
                public void played(ServerPlayer sp, int grade) {
                    madeSocket(sp, hand, grade, table.getValue(JewelerTableBlock.HAS_SCALE));
                }

                @Override
                public boolean waiting(int t) {
                    return t == token[0] && p.getItemInHand(hand).is(Items.GOLD_INGOT);
                }
            });
    }

    /** {@code scale}: gold weighed out on the scales is not lost when the socket slips. */
    static void madeSocket(ServerPlayer p, InteractionHand hand, int grade, boolean scale) {
        ItemStack ingot = p.getItemInHand(hand);
        if (!ingot.is(Items.GOLD_INGOT)) {
            return;
        }
        int leaf = rank(p, "gold_leaf");
        boolean saved = leaf > 0 && p.getRandom().nextInt(100) < 10 * leaf;
        if (grade == 0 && rank(p, "enchanted_settings") <= 0) {
            boolean kept = saved || scale || p.getAbilities().instabuild;
            if (!kept) {
                ingot.shrink(1);
            }
            p.level().playSound(null, p.blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 1f, 1.4f);
            p.displayClientMessage(Component.translatable(kept ? "message.mod_template.jeweler.socket_slipped_kept"
                : "message.mod_template.jeweler.socket_slipped").withStyle(ChatFormatting.RED), true);
            ProfessionXp.award(p, Profession.JEWELER, 1);
            return;
        }
        if (!p.getAbilities().instabuild && !saved) {
            ingot.shrink(1);
        }
        give(p, new ItemStack(JewelerContent.GEM_SOCKET));
        ProfessionXp.award(p, Profession.JEWELER, xp(p, 4 + 2 * grade));
        com.example.mod_template.profession.Deed.SOCKETS.done(p);
        p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.4f, 1.9f);
        p.displayClientMessage(Component.translatable("message.mod_template.jeweler.socket_made_plain").withStyle(ChatFormatting.GOLD), true);
    }

    /** The socket in hand, a piece in the other: fitted, no game (the game was making the socket). */
    private static void startFit(ServerPlayer p, InteractionHand hand, InteractionHand pieceHand, BlockPos pos, BlockState table) {
        if (!practises(p)) {
            return;
        }
        ItemStack piece = p.getItemInHand(pieceHand);
        int has = GemLink.sockets(piece);
        int max = Jewel.maxSockets(piece, rank(p, "recharge"));
        if (has >= max) {
            p.displayClientMessage(Component.translatable(max < 2 ? "message.mod_template.jeweler.sockets_stars"
                : "message.mod_template.jeweler.sockets_full", max), true);
            return;
        }
        int need = SOCKET_LEVEL[Math.min(SOCKET_LEVEL.length - 1, has)];
        if (Unlocks.effectiveLevel(p, Profession.JEWELER) < need) {
            com.example.mod_template.profession.Refuse.level(p, "message.mod_template.jeweler.socket_locked", Profession.JEWELER, need, has + 1);
            return;
        }
        GemLink.addSockets(piece, 1);
        if (!p.getAbilities().instabuild) {
            p.getItemInHand(hand).shrink(1);
        }
        ProfessionXp.award(p, Profession.JEWELER, xp(p, 5 + 3 * GemLink.sockets(piece)));
        p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.5f, 1.6f);
        p.displayClientMessage(Component.translatable("message.mod_template.jeweler.socket_fitted", GemLink.sockets(piece), max)
            .withStyle(ChatFormatting.AQUA), true);
    }

    static void give(ServerPlayer p, ItemStack s) {
        if (s.isEmpty()) {
            return;
        }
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
