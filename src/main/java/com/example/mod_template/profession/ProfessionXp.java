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

    /** Gatherer: one finished gathering minigame, by tier (common … legendary). */
    private static final int[] GATHER_BY_TIER = {12, 30, 70, 150};
    /** Miner: one node of a split vein, by ore tier. */
    private static final int[] ORE_NODE_BY_TIER = {15, 35, 80, 160, 300};
    /** A cluster (vein, moss patch, bamboo stalk) pays for at most this many nodes. */
    private static final int MAX_NODES_PAID = 8;
    /** A gathering or mining minigame finished without a single miss pays this much more (percent). */
    private static final int CLEAN_BONUS_PERCENT = 25;
    /** Farmer: one ripe crop harvested by hand, by the crop's rank I..IV (index 1..4). */
    private static final int[] CROP_BY_TIER = {0, 2, 4, 7, 12};
    /** Farmer: multiplier in percent by the stars of the harvest (plain, ★, ★★, ★★★, ★★★★). */
    private static final int[] CROP_GRADE_PERCENT = {100, 150, 200, 300, 400};
    /** Farmer: feeding farmland with humus. */
    public static final int FERTILIZE = 3;
    /** Farmer: a calf bred by a farmer. */
    public static final int BREED = 4;
    /** Farmer: shearing, milking and the like — base before the stars multiplier. */
    private static final int TEND_BASE = 3;
    /** Farmer: meat and hides from an animal a farmer slaughtered — base before the stars multiplier. */
    private static final int SLAUGHTER_BASE = 2;

    /** Cook: experience for a dish of this many products (0 = one product turned into another) by its stars. */
    public static int dish(int complexity, int stars) {
        return Math.max(1, Math.round((1 + Math.max(0, Math.min(complexity, 9))) * CROP_GRADE_PERCENT[clampTier(stars, CROP_GRADE_PERCENT)] / 100f));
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
        return Math.max(1, Math.min(MAX_NODES_PAID, nodes));
    }

    // ------------------------------------------------------------------ awarding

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
        if (amount <= 0 || !practises(player, profession)) {
            return 0;
        }
        if (player.hasEffect(com.example.mod_template.cook.CookContent.INSPIRED)) {
            amount += Math.max(1, amount * com.example.mod_template.cook.CookContent.INSPIRED_PERCENT / 100);
        }
        amount = com.example.mod_template.alchemy.ProfessionEffects.scaleXp(player, profession, amount);
        PlayerProfessions data = ProfessionService.get(player);
        int before = data.level(profession);
        int pointsBefore = TalentRules.pointsForLevel(before);
        int gained = data.addXp(profession, amount);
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
        return gained;
    }

    private static void celebrate(ServerPlayer player, Component name, Profession profession, int level, int points,
                                  int opened) {
        int color = profession.color();
        Component title = Component.translatable("message.mod_template.profession.level", name, level)
            .withStyle(s -> s.withColor(color).withBold(true));
        MutableComponent msg = Component.translatable("message.mod_template.profession.level_up", title)
            .withStyle(ChatFormatting.GOLD);
        if (points > 0) {
            msg.append("\n").append(Component.translatable("message.mod_template.profession.points", points)
                .withStyle(ChatFormatting.YELLOW));
        }
        if (opened > 0) {
            // what the new level opened: dishes for the cook, crops for the farmer (the chart's «Відкриття» lists them)
            msg.append("\n").append(Component.translatable("message.mod_template.unlock.opened." + profession.id(), opened)
                .withStyle(ChatFormatting.GREEN));
        }
        player.sendSystemMessage(msg);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS,
            0.8f, 0.8f);
    }
}
