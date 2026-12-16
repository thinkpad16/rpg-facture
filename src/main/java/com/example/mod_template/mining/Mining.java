package com.example.mod_template.mining;

import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.unlock.Unlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The miner's rules: which veins open at which level, the grade of what a vein gives, and what the perks do to a split.
 * The vein code asks this class at each step (strike, finish, drops), with the splitting player set by {@link #begin}.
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

    /** «Вічні жили»: eternal veins split by the miner come back 20/40% sooner. */
    public static int regrow(int ticks) {
        int r = rank(CURRENT.get(), "eternal_veins");
        return r <= 0 ? ticks : Math.max(20, Math.round(ticks * (1f - 0.2f * r)));
    }

    /** «Удача копача»: the vein's fortune as if one level higher. */
    public static int fortune(int fortune) {
        return fortune + (rank(CURRENT.get(), "diggers_luck") > 0 ? 1 : 0);
    }

    /**
     * Grades and perks on what a vein gives: the raw ore gets its grade from the split; «Чиста порода» doubles a share of
     * it; cores (gems) come a little more often with «Клятва Самоцвітника» and «Серцевина жили», «Око ювеліра» lifts
     * their grade, and «Серце Гори» gives a pure gem every tenth vein.
     */
    public static Drops drops(int raw, int cores, int misses, int perfect, int strikes, RandomSource random) {
        ServerPlayer p = CURRENT.get();
        OreQuality q = OreQuality.fromSplit(misses, perfect, strikes);
        int greed = com.example.mod_template.alchemy.ProfessionEffects.level(p,
            com.example.mod_template.alchemy.ProfessionEffects.MINERS_GREED);
        int pure = rank(p, "pure_ore");
        int extraChance = 15 * pure + 14 * greed;
        int extraRaw = 0;
        for (int i = 0; i < raw && extraChance > 0; i++) {
            extraRaw += random.nextInt(100) < extraChance ? 1 : 0;
        }
        int coreChance = (rank(p, "gemcutter_oath") > 0 ? 10 : 0) + 3 * rank(p, "vein_core");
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
        boolean legend = false;
        if (p != null && ProfessionXp.practises(p, Profession.MINER)) {
            int n = MinerData.of(p).countVein();
            legend = rank(p, "heart_of_mountain") > 0 && n % 10 == 0;
        }
        return new Drops(raw + extraRaw, cores + extraCores + (legend ? 1 : 0), q, OreQuality.of(legend ? 3 : gem));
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
