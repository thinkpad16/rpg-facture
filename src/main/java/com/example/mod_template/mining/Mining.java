package com.example.mod_template.mining;

import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.unlock.Unlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The miner's rules: which veins open at which level, the grade of what a vein gives, crucible smelting perks,
 * rare Seal of Legend ignition for ★★★★ veins, and what perks do to a split.
 */
public final class Mining {

    /** Miner level a vein of each tier opens at; eternal (regenerating) veins five levels later. */
    static final int[] TIER_LEVEL = {0, 10, 25, 45, 65};
    static final int ETERNAL_LATER = 5;

    private static final ThreadLocal<ServerPlayer> CURRENT = new ThreadLocal<>();

    private Mining() {
    }

    public static int rank(@Nullable Player player, String perk) {
        if (!(player instanceof ServerPlayer sp) || ProfessionXp.isMachine(sp)) {
            return 0;
        }
        var data = ProfessionService.get(sp);
        return data.isChosen(Profession.MINER) ? data.get(Profession.MINER).rank(perk) : 0;
    }

    public static int level(RpgOreTier tier, boolean eternal) {
        return TIER_LEVEL[tier.ordinal()] + (eternal ? ETERNAL_LATER : 0);
    }

    public static boolean open(Player player, RpgOreTier tier, boolean eternal) {
        return Unlocks.effectiveLevel(player, Profession.MINER) >= level(tier, eternal);
    }

    /** Refuses a vein above the player's level, with a line saying from which level it opens. */
    public static boolean check(ServerPlayer player, RpgOreTier tier, boolean eternal) {
        if (open(player, tier, eternal)) {
            return true;
        }
        player.displayClientMessage(Component.translatable("message.mod_template.mining.locked", level(tier, eternal))
            .withStyle(ChatFormatting.RED), true);
        return false;
    }

    public static int openingAt(int level) {
        int n = 0;
        for (RpgOreTier t : RpgOreTier.values()) {
            n += level > 0 && level(t, false) == level ? 1 : 0;
            n += level > 0 && level(t, true) == level ? 1 : 0;
        }
        return n;
    }

    // ---------------------------------------------------------------- one split at a time

    public static void begin(ServerPlayer player) {
        CURRENT.set(player);
    }

    public static void end() {
        CURRENT.remove();
    }

    @Nullable
    public static ServerPlayer current() {
        return CURRENT.get();
    }

    /** «Гірницьке чуття»: the spark's hit zone +5% a rank. */
    public static double hitRadius(ServerPlayer player, double radius) {
        int focus = com.example.mod_template.alchemy.ProfessionEffects.level(player,
            com.example.mod_template.alchemy.ProfessionEffects.MINERS_FOCUS);
        return radius * (1 + 0.05 * rank(player, "miners_sense") + 0.12 * focus);
    }

    /** «Розкол по тріщині»: a hit splits the whole vein at once with 10/20/30%. */
    public static boolean splitAtOnce(ServerPlayer player) {
        int r = rank(player, "crack_split");
        return r > 0 && player.getRandom().nextInt(100) < 10 * r;
    }

    /** «Дбайливий інструмент»: a pickaxe's wear is spared with 15/30%. */
    public static boolean spareTool(@Nullable Player player) {
        int r = rank(player, "careful_tools");
        return r > 0 && player.getRandom().nextInt(100) < 15 * r;
    }

    /** «Майстер тигля / Вічні жили»: eternal veins regrow 20/40% sooner (and Crucible Smelter runs 20/40% faster). */
    public static int regrow(int ticks) {
        int r = rank(CURRENT.get(), "eternal_veins");
        return r <= 0 ? ticks : Math.max(20, Math.round(ticks * (1f - 0.2f * r)));
    }

    /** Crucible Smelter melt speed multiplier from «Майстер тигля» ({@code eternal_veins}): 1.0 / 1.2 / 1.4. */
    public static float smeltSpeedMultiplier(@Nullable Player player) {
        return 1.0f + 0.20f * rank(player, "eternal_veins");
    }

    /** Chance (0..0.30) for +1 bonus ingot on a flawless Crucible Smelter pour (10% base + 10/20% from «Майстер тигля»). */
    public static float smeltBonusIngotChance(@Nullable Player player) {
        return Math.min(0.30f, 0.10f + 0.10f * rank(player, "eternal_veins"));
    }

    /** «Удача копача»: the vein's fortune as if one level higher. */
    public static int fortune(int fortune) {
        return fortune + (rank(CURRENT.get(), "diggers_luck") > 0 ? 1 : 0);
    }

    /**
     * Probability (0..1) that a flawless vein split (0 misses, >= 50% perfect hits) ignites the rare
     * Seal of Legend ({@code Печать Легенди}) on the ore face for genuine {@code ★★★★ PURE} ore &amp; gems.
     */
    public static float legendTriggerChance(float perfectRatio, @Nullable ServerPlayer player) {
        if (perfectRatio < 0.50f) {
            return 0f;
        }
        float t = Mth.clamp((perfectRatio - 0.50f) / 0.50f, 0f, 1f);
        float chance = 0.24f + 0.30f * t;
        if (player != null) {
            if (rank(player, "heart_of_mountain") > 0) {
                chance += 0.10f;
            }
            chance += 0.04f * rank(player, "jewelers_eye");
        }
        return Mth.clamp(chance, 0f, 0.75f);
    }

    /**
     * Seal of Legend chance for cave CRYSTALS only (veins keep {@link #legendTriggerChance}): 0% below 60% perfect hits,
     * 4% at 60% rising linearly to 12% at 100%, +3% «Серце Гори», +1% per «Око ювеліра» rank, hard cap 18%.
     */
    public static float crystalLegendChance(float perfectRatio, @Nullable ServerPlayer player) {
        if (perfectRatio < 0.60f) {
            return 0f;
        }
        float t = Mth.clamp((perfectRatio - 0.60f) / 0.40f, 0f, 1f);
        float chance = 0.04f + 0.08f * t;
        if (player != null) {
            if (rank(player, "heart_of_mountain") > 0) {
                chance += 0.03f;
            }
            chance += 0.01f * rank(player, "jewelers_eye");
        }
        return Mth.clamp(chance, 0f, 0.18f);
    }

    /** Convenience overload preserving exact existing test signature ({@code allowPure = true}). */
    public static Drops drops(int raw, int cores, int misses, int perfect, int strikes, RandomSource random) {
        return drops(raw, cores, misses, perfect, strikes, random, true);
    }

    /**
     * Grades and perks on what a vein gives: raw ore grade comes from the split (capped at {@code SELECT} when a
     * {@code PURE} candidate did not win the Seal of Legend); «Чиста порода» &amp; «Благословення надр» enrich yield;
     * cores (gems) scale with «Клятва Самоцвітника», «Серцевина жили», «Око ювеліра», and «Серце Гори» (every 10th vein).
     */
    public static Drops drops(int raw, int cores, int misses, int perfect, int strikes, RandomSource random, boolean allowPure) {
        ServerPlayer p = CURRENT.get();
        // Hard invariant: ANY miss (misses > 0) strictly forbids ★★★★ PURE Legendary ore or gems!
        boolean pureAllowed = allowPure && misses == 0;
        OreQuality q = OreQuality.fromSplit(misses, perfect, strikes);
        if (!pureAllowed && q == OreQuality.PURE) {
            q = OreQuality.SELECT;
        }
        int greed = com.example.mod_template.alchemy.ProfessionEffects.level(p,
            com.example.mod_template.alchemy.ProfessionEffects.MINERS_GREED);
        boolean blessed = p != null && MinerData.of(p).hasBlessing(p.level().getGameTime());
        int pure = rank(p, "pure_ore");
        int extraChance = 15 * pure + 14 * greed + (blessed ? 15 : 0);
        int extraRaw = 0;
        for (int i = 0; i < raw && extraChance > 0; i++) {
            extraRaw += random.nextInt(100) < extraChance ? 1 : 0;
        }
        int coreChance = misses >= 4 ? 0
            : (rank(p, "gemcutter_oath") > 0 ? 10 : 0) + 3 * rank(p, "vein_core") + (blessed ? 15 : 0);
        int extraCores = coreChance > 0 && random.nextInt(100) < coreChance ? 1 : 0;
        int gem = q.level();
        int eye = rank(p, "jewelers_eye");
        if (eye > 0 && random.nextInt(100) < 10 * eye) {
            gem++;
        }
        if (greed > 0 && random.nextInt(100) < 10 * greed) {
            gem++;
        }
        if (p != null && random.nextInt(100) < 10 && com.example.mod_template.jeweler.JewelerWork.friendNear(p)) {
            gem++;
        }
        if (!pureAllowed && gem >= OreQuality.PURE.level()) {
            gem = OreQuality.SELECT.level();
        }
        // «Серце Гори»: only flawless (0-miss) splits advance and claim the 10th-vein guaranteed ★★★★ PURE core!
        boolean legend = false;
        if (p != null && ProfessionXp.practises(p, Profession.MINER) && misses == 0) {
            int n = MinerData.of(p).countVein();
            legend = pureAllowed && rank(p, "heart_of_mountain") > 0 && n % 10 == 0;
        }
        return new Drops(raw + extraRaw, cores + extraCores + (legend ? 1 : 0), q, OreQuality.of(legend ? 3 : gem));
    }

    /** Announces a newly won {@code ★★★★ PURE} Legendary vein split in server chat with dual opt-out (/miner). */
    public static void broadcastLegendary(ServerPlayer miner, RpgOreTier tier, ItemStack showcase) {
        if (miner == null || showcase.isEmpty() || miner.getServer() == null) {
            return;
        }
        MinerData minerData = MinerData.of(miner);
        if (!minerData.announceOwn()) {
            var enableBtn = Component.translatable("chat.mod_template.miner_legend.btn_enable_own")
                .withStyle(s -> s.withColor(ChatFormatting.GRAY)
                    .withUnderlined(true)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/miner legend broadcast on"))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        Component.translatable("chat.mod_template.miner_legend.enable_own_hover"))));
            miner.sendSystemMessage(Component.translatable("chat.mod_template.miner_legend.private", showcase.getDisplayName())
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal(" "))
                .append(enableBtn));
            return;
        }
        var baseMsg = Component.translatable(
            "chat.mod_template.miner_legend.mined",
            miner.getDisplayName().copy().withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD),
            showcase.getDisplayName())
            .withStyle(ChatFormatting.GOLD);
        var listenerMute = Component.translatable("chat.mod_template.legend.btn_mute")
            .withStyle(s -> s.withColor(ChatFormatting.DARK_GRAY)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/miner legend chat off"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                    Component.translatable("chat.mod_template.miner_legend.mute_hover"))));
        var minerHide = Component.translatable("chat.mod_template.legend.btn_hide_own")
            .withStyle(s -> s.withColor(ChatFormatting.DARK_GRAY)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/miner legend broadcast off"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                    Component.translatable("chat.mod_template.miner_legend.hide_own_hover"))));
        for (ServerPlayer listener : miner.getServer().getPlayerList().getPlayers()) {
            boolean isSelf = listener.getUUID().equals(miner.getUUID());
            if (!isSelf && !MinerData.of(listener).receiveLegendChat()) {
                continue;
            }
            listener.sendSystemMessage(baseMsg.copy()
                .append(Component.literal(" "))
                .append(isSelf ? minerHide : listenerMute));
            if (!isSelf) {
                listener.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.35f, 1.35f);
            }
        }
    }

    public record Drops(int raw, int cores, OreQuality ore, OreQuality gem) {
        public ItemStack rawStack(net.minecraft.world.item.Item item) {
            ItemStack s = new ItemStack(item, raw);
            OreQuality.write(s, ore);
            return s;
        }

        public ItemStack coreStack(net.minecraft.world.item.Item item) {
            ItemStack s = new ItemStack(item, cores);
            OreQuality.write(s, gem);
            return s;
        }
    }
}
