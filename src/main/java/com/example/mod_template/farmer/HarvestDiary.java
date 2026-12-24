package com.example.mod_template.farmer;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/**
 * The farmer's harvest diary for one game day: how many times each crop was harvested today. It keeps one huge field of
 * wheat from paying like a varied garden:
 * <ul>
 *   <li>the first {@value #FULL_HARVESTS} harvests of each crop a day pay in full, then 10 points less per batch down to {@value #TIRED_PERCENT}%;</li>
 *   <li>every other crop harvested today adds {@value #DIVERSITY_STEP_PERCENT}% (up to +{@value #DIVERSITY_MAX_PERCENT}%);</li>
 *   <li>a plant ripened with bone meal pays {@value #BONEMEAL_PERCENT}%.</li>
 * </ul>
 * A new day (by the overworld clock) starts a clean page. The diary lives with the player and survives relogging.
 */
public final class HarvestDiary {

    public static final int FULL_HARVESTS = 32;
    public static final int TIRED_PERCENT = 50;
    public static final int DIVERSITY_STEP_PERCENT = 10;
    public static final int DIVERSITY_MAX_PERCENT = 100;
    public static final int BONEMEAL_PERCENT = 25;
    /** Prefix of the marks of talents that work once a day. */
    public static final String ONCE = "once:";
    private static final long TICKS_PER_DAY = 24000L;

    public static final Codec<HarvestDiary> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.LONG.fieldOf("day").forGetter(d -> d.day),
        Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("harvests").forGetter(d -> d.harvests)
    ).apply(i, HarvestDiary::new));

    public static final AttachmentType<HarvestDiary> ATTACHMENT = AttachmentRegistry.create(
        ModTemplate.id("harvest_diary"),
        builder -> builder.persistent(CODEC).copyOnDeath().initializer(HarvestDiary::new));

    private long day;
    private final Map<String, Integer> harvests;

    public HarvestDiary() {
        this(-1, Map.of());
    }

    private HarvestDiary(long day, Map<String, Integer> harvests) {
        this.day = day;
        this.harvests = new HashMap<>(harvests);
    }

    public static void init() {
        // touching the class registers the attachment
    }

    public static HarvestDiary of(ServerPlayer player) {
        return player.getAttachedOrCreate(ATTACHMENT);
    }

    /** One more harvest of this crop today. Returns what it pays, in percent of the full price. */
    public int record(long gameDay, String crop) {
        if (gameDay != day) {
            day = gameDay;
            harvests.clear();
        }
        int before = harvests.getOrDefault(crop, 0);
        harvests.put(crop, before + 1);
        return tiredPercent(before);
    }

    /** How many times the crop was harvested today (0 on a new day). */
    public int harvestsToday(long gameDay, String crop) {
        return gameDay == day ? harvests.getOrDefault(crop, 0) : 0;
    }

    /** How many kinds of work were done today; the once-a-day marks ({@code "once:…"}) are not a kind of work. */
    public int cropsToday(long gameDay) {
        return gameDay == day ? (int) harvests.keySet().stream().filter(k -> !k.startsWith(ONCE)).count() : 0;
    }

    public void clear() {
        day = -1;
        harvests.clear();
    }

    /** Pay in percent for a harvest after {@code before} earlier ones of the same crop today. */
    public static int tiredPercent(int before) {
        return Math.max(TIRED_PERCENT, 100 - 10 * (Math.max(0, before) / FULL_HARVESTS));
    }

    /** The diversity bonus in percent for this many different crops today (the first one adds nothing). */
    public static int diversityPercent(int crops) {
        return Math.min(DIVERSITY_MAX_PERCENT, Math.max(0, crops - 1) * DIVERSITY_STEP_PERCENT);
    }

    /**
     * Final experience: the base price × the day's tiredness × (1 + diversity) × bone meal. Never below 1, so a harvest
     * always shows on the bar.
     */
    public static int apply(int base, int tiredPercent, int diversityPercent, boolean bonemeal) {
        long value = (long) base * tiredPercent * (100 + diversityPercent) * (bonemeal ? BONEMEAL_PERCENT : 100);
        return (int) Math.max(1, Math.round(value / 1_000_000.0));
    }

    public static long gameDay(net.minecraft.server.MinecraftServer server) {
        return server.overworld().getDayTime() / TICKS_PER_DAY;
    }
}
