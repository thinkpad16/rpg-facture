package com.example.mod_template.profession;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.Nullable;

/**
 * Profession experience: the one place every craft reports to ("player X earned N experience of profession Y").
 *
 * <p>Only a player who took up the profession earns it, and never a machine (Create deployers and other fake
 * players). All rewards live in the table below so balance is tuned in one file.
 *
 * <p>Curve for reference ({@link PlayerProfessions#xpNeededFor}): level 1 → 112, level 10 → 1 300,
 * level 30 → 10 900, level 50 → 30 100, level 90 → 97 300 experience to the next level.
 */
public final class ProfessionXp {

    // ------------------------------------------------------------------ reward table

    /** Gatherer: one finished gathering minigame, by tier (I..V including tier V vitality bushes). */
    private static final int[] GATHER_BY_TIER = {70, 170, 390, 840, 1450};
    /** Miner: one node of a split vein, by ore tier (tuned to match Blacksmith: ~1 week Lv 40, ~1 month Lv 100). */
    private static final int[] ORE_NODE_BY_TIER = {60, 135, 250, 440, 740};
    /** Miner: single-block protruding ore boulder, by ore tier (~2.2x single node). */
    private static final int[] SINGLE_NODE_BY_TIER = {130, 295, 550, 970, 1625};
    /** Miner: wild cave crystal cluster harvested via resonance chisel, by ore tier. */
    private static final int[] CRYSTAL_BY_TIER = {160, 350, 650, 1150, 1920};
    /** Miner: crystal spider ambush defeated in caves, by ore tier. */
    private static final int[] CRYSTAL_SPIDER_BY_TIER = {220, 480, 880, 1550, 2600};
    /** A cluster (vein, moss patch, bamboo stalk) pays for at most this many nodes. */
    private static final int MAX_NODES_PAID = 8;
    /** A gathering or mining minigame finished without a single miss pays this much more (percent). */
    private static final int CLEAN_BONUS_PERCENT = 25;
    /** Farmer: one ripe crop harvested by hand, by the crop's rank I..IV (index 1..4). */
    private static final int[] CROP_BY_TIER = {0, 12, 24, 42, 72};
    /** Farmer: multiplier in percent by the stars of the harvest (plain, ★, ★★, ★★★, ★★★★). */
    private static final int[] CROP_GRADE_PERCENT = {100, 150, 200, 300, 400};
    /** Farmer: feeding farmland with humus. */
    public static final int FERTILIZE = 3;
    /** Farmer: a calf bred by a farmer. */
    public static final int BREED = 4;
    /** Farmer: shearing, milking and the like — base before the stars multiplier. */
    private static final int TEND_BASE = 18;
    /** Farmer: meat and hides from an animal a farmer slaughtered — base before the stars multiplier. */
    private static final int SLAUGHTER_BASE = 12;

    /** Cook: experience for a dish of this many products (0 = one product turned into another) by its stars. */
    public static int dish(int complexity, int stars) {
        return 6 * Math.max(1, Math.round((1 + Math.max(0, Math.min(complexity, 9))) * CROP_GRADE_PERCENT[clampTier(stars, CROP_GRADE_PERCENT)] / 100f));
    }

    /** Experience for tending an animal (shearing, milking…) by the best stars it gave (0 plain … 4). */
    public static int tend(int stars) {
        return Math.max(1, Math.round(TEND_BASE * CROP_GRADE_PERCENT[clampTier(stars, CROP_GRADE_PERCENT)] / 100f));
    }

    /** Experience for slaughtering an animal by the best stars of its meat and hide (0 plain … 4). */
    public static int slaughter(int stars) {
        return Math.max(1, Math.round(SLAUGHTER_BASE * CROP_GRADE_PERCENT[clampTier(stars, CROP_GRADE_PERCENT)] / 100f));
    }
    /** Farmer: a crop the farmer does not know yet (rank above their level) pays only this. */
    public static final int UNKNOWN_CROP_XP = 1;

    private ProfessionXp() {
    }

    /** Experience for a finished gathering minigame. */
    public static int gathering(int tier, int nodes, int misses) {
        return clean(GATHER_BY_TIER[clampTier(tier, GATHER_BY_TIER)] * clampNodes(nodes), misses);
    }

    /** Experience for a split ore vein. */
    public static int mining(int tier, int nodes, int misses) {
        return clean(ORE_NODE_BY_TIER[clampTier(tier, ORE_NODE_BY_TIER)] * clampNodes(nodes), misses);
    }

    /** Experience for a single-block protruding ore boulder. */
    public static int singleNodeMining(int tier) {
        return SINGLE_NODE_BY_TIER[clampTier(tier, SINGLE_NODE_BY_TIER)];
    }

    /** Experience for chiseling a wild cave crystal cluster, scaled by star grade (0=★ .. 3=★★★★). */
    public static int crystalMining(int tier, int qualityLevel) {
        int base = CRYSTAL_BY_TIER[clampTier(tier, CRYSTAL_BY_TIER)];
        float mult = qualityLevel >= 3 ? 1.45f : qualityLevel == 2 ? 1.20f : qualityLevel == 1 ? 1.0f : 0.70f;
        return Math.max(25, Math.round(base * mult));
    }

    /** Experience for defeating a disguised Crystal Spider (boosted on clean pickaxe shatter kills). */
    public static int crystalSpiderXp(int tier, boolean cleanPickaxeKill) {
        int base = CRYSTAL_SPIDER_BY_TIER[clampTier(tier, CRYSTAL_SPIDER_BY_TIER)];
        return cleanPickaxeKill ? Math.round(base * 1.35f) : base;
    }

    /**
     * Gentle over-level XP taper matching Blacksmith: farming ore tiers far below your current Miner level
     * smoothly tapers down to 0.35× so players progress deeper into caves instead of grinding Sunbrass to Lv 100.
     */
    public static float miningTaper(int minerLevel, int opensAt) {
        int over = Math.max(0, minerLevel - (Math.max(1, opensAt) + 30));
        return Math.max(0.35f, 1.0f - over * 0.02f);
    }

    /**
     * Awards tapered Miner XP for any tier's ore, crystal, or crystal spider reward. An eternal vein opens later than a
     * wild one, so its reward starts to fade just as much later.
     */
    public static void awardMining(ServerPlayer player, com.example.mod_template.ore.RpgOreTier tier, boolean eternal, int rawXp) {
        if (rawXp <= 0) {
            return;
        }
        int scaled = Math.max(15, Math.round(rawXp * miningTaper(
            com.example.mod_template.unlock.Unlocks.level(player, Profession.MINER),
            com.example.mod_template.mining.Mining.level(tier, eternal))));
        award(player, Profession.MINER, scaled);
    }

    /**
     * Experience for one ripe plant harvested by hand: the crop's rank (1..4) times its best quality
     * (0 plain … 4 stars). Paid once per plant, however many items fell.
     */
    public static int crop(int tier, int grade) {
        int base = CROP_BY_TIER[Math.max(1, Math.min(CROP_BY_TIER.length - 1, tier))];
        int percent = CROP_GRADE_PERCENT[clampTier(grade, CROP_GRADE_PERCENT)];
        return Math.max(1, (base * percent + 50) / 100);
    }

    private static int clean(int base, int misses) {
        return misses <= 0 ? base + base * CLEAN_BONUS_PERCENT / 100 : base;
    }

    private static int clampTier(int tier, int[] table) {
        return Math.max(0, Math.min(table.length - 1, tier));
    }

    private static int clampNodes(int nodes) {
        return Math.max(0, Math.min(MAX_NODES_PAID, nodes));
    }

    // ------------------------------------------------------------------ awarding

    /** Keep buffs multiplicative, then round the fractional XP once using a uniform roll in [0, 10000).
     * A 1 XP task with both buffs should average 1.32 XP, not pay a guaranteed 3 XP. */
    public static long boostedXp(int base, int inspiredPercent, int insightPercent, int roll) {
        long scaled = (long) base * (100 + inspiredPercent) * (100 + insightPercent);
        return scaled / 10_000 + (roll < scaled % 10_000 ? 1 : 0);
    }

    public static boolean isMachine(ServerPlayer player) {
        return player instanceof FakePlayer || player.getClass().getName().contains("FakePlayer");
    }

    /** True when this is a real player who practises the profession. */
    public static boolean practises(ServerPlayer player, Profession profession) {
        return player != null && !isMachine(player) && ProfessionService.get(player).isChosen(profession);
    }

    /**
     * Gives experience if the player practises the profession. Silent: nothing is shown for the experience itself,
     * only a new level is announced (one chat line and a sound). Returns the levels gained.
     */
    public static int award(ServerPlayer player, Profession profession, int amount) {
        return award(player, profession, amount, true).levels();
    }

    /** What one award really did: levels gained, and experience added (after bonuses and the cap at level 100). */
    private record Award(int levels, long added) {
        static final Award NONE = new Award(0, 0L);
    }

    /**
     * Awards experience and returns the exact delta of {@link PlayerProfessions#cumulativeXp} actually added
     * (0 when not chosen, automated, or already at level 100). Preserves all side effects of {@link #award}.
     */
    public static long awardDelta(ServerPlayer player, Profession profession, int amount) {
        return award(player, profession, amount, true).added();
    }

    /**
     * Fixed-rate conversion: no crafting bonuses. Returns the experience really added — the price is charged for exactly
     * that much, so payment, daily limit and reward cannot drift apart.
     */
    public static int awardExchange(ServerPlayer player, int amount) {
        return (int) award(player, Profession.ALCHEMIST, amount, false).added();
    }

    private static Award award(ServerPlayer player, Profession profession, int amount, boolean bonuses) {
        if (amount <= 0 || !practises(player, profession)) {
            return Award.NONE;
        }
        PlayerProfessions data = ProfessionService.get(player);
        int before = data.level(profession);
        if (before >= Profession.MAX_LEVEL) {
            if (bonuses) { // work, not experience bought with materials
                data.addMasteryXp(profession, amount);
                ProfessionService.changed(player);
            }
            return Award.NONE;
        }
        int inspired = bonuses && player.hasEffect(com.example.mod_template.cook.CookContent.INSPIRED)
            ? com.example.mod_template.cook.CookContent.INSPIRED_PERCENT : 0;
        int insight = bonuses ? com.example.mod_template.alchemy.ProfessionEffects.xpPercent(player) : 0;
        long reward = inspired == 0 && insight == 0 ? amount
            : boostedXp(amount, inspired, insight, player.getRandom().nextInt(10_000));
        return grow(player, data, profession, reward);
    }

    /** Pays experience banked at a gate as far as the player may go now (also after a gate was moved or switched off). */
    public static void release(ServerPlayer player, Profession profession) {
        PlayerProfessions data = ProfessionService.get(player);
        PlayerProfessions.Entry e = data.get(profession);
        if (e.chosen() && e.level() < Profession.MAX_LEVEL && (e.bank() > 0 || e.xp() >= e.xpNeeded())
            && com.example.mod_template.quest.QuestService.ceiling(player, profession) > e.level()) {
            grow(player, data, profession, 0);
        }
    }

    private static Award grow(ServerPlayer player, PlayerProfessions data, Profession profession, long reward) {
        int before = data.level(profession);
        long total = data.totalXp(profession);
        int pointsBefore = TalentRules.pointsForLevel(before);
        int gained = data.addXp(profession, reward, com.example.mod_template.quest.QuestService.ceiling(player, profession),
            com.example.mod_template.quest.QuestService.bankCap(player, profession));
        ProfessionService.changed(player);

        if (gained > 0) {
            PlayerProfessions.Entry e = data.get(profession);
            Component name = Component.translatable("profession.mod_template." + profession.id());
            int opened = 0;
            for (int l = before + 1; l <= e.level(); l++) {
                opened += com.example.mod_template.unlock.Unlocks.SERVER.openingAt(profession, l);
            }
            celebrate(player, name, profession, e.level(), TalentRules.pointsForLevel(e.level()) - pointsBefore, opened);
        }
        long added = Math.max(0L, data.totalXp(profession) - total);
        PlayerProfessions.Entry after = data.get(profession);
        if (after.level() < Profession.MAX_LEVEL && after.xp() >= after.xpNeeded()) {
            com.example.mod_template.quest.QuestService.atGate(player, profession, false);
            if (added < reward) {
                com.example.mod_template.quest.QuestService.atGate(player, profession, true);
            }
        }
        return new Award(gained, added);
    }

    private static void celebrate(ServerPlayer player, Component name, Profession profession, int level, int points,
                                  int opened) {
        int color = profession.color();
        Component title = Component.translatable("message.mod_template.profession.level", name, level)
            .withStyle(s -> s.withColor(color).withBold(true));
        MutableComponent msg = Component.translatable("message.mod_template.profession.level_up", title)
            .withStyle(ChatFormatting.GOLD);
        if (points > 0) {
            msg.append("\n").append(Component.translatable("message.mod_template.profession.points", points, Refuse.menu())
                .withStyle(ChatFormatting.YELLOW));
        }
        if (opened > 0) {
            // what the new level opened: dishes for the cook, crops for the farmer (the chart's «Відкриття» lists them)
            msg.append("\n").append(Component.translatable("message.mod_template.unlock.opened." + profession.id(), opened,
                    Refuse.menu())
                .withStyle(ChatFormatting.GREEN));
        }
        player.sendSystemMessage(msg);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS,
            0.8f, 0.8f);
    }
}
