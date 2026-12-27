package com.example.mod_template.gather;

import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.unlock.Unlocks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * The gatherer, in one place, for every plant (mushrooms, moss, lilies, reeds, resin, bamboo, the vitality bush).
 *
 * <p>Each plant's harvest click goes through {@link #begin}/{@link #end}: the right vanilla tool must be in hand and the
 * tier must be open at the player's gatherer level ({@link GatherKind}). While a click is handled the plant asks here
 * whether a miss is forgiven ({@link #forgive}), how long it regrows ({@link #regrow}); the finished harvest is
 * announced by {@link #harvested} (experience, herbarium, the tool wears) and every item it drops passes
 * {@link #drop} (the perks' quality and amount, then into the satchel).
 */
public final class Gathering {

    // ---- perk tables (by rank; index 0 = not learned)
    static final int[] LIGHT_HAND = {0, 10, 20, 30};
    static final int[] SECOND_BLOOM = {0, 15, 30, 45};
    static final int[] QUIET_HAND = {0, 5, 10, 15};
    static final int[] RARE_FIND = {0, 2, 4};
    static final int[] DOUBLE_BASKET = {0, 10, 20};
    static final int[] LONE_WOLF = {0, 20, 40};
    static final int[] GROVE_KEEPER = {0, 25, 50};
    static final int[] RESIN_TAPPER = {0, 20, 40};
    static final int[] IRON_LUNGS = {0, 40, 80, 120};
    static final int HERBALIST_OATH = 15;
    static final int WARDEN_OATH = 10;
    static final int WEATHER_SENSE = 10;
    static final int LORD_SKIP = 25;
    /** «Повелитель Хащ»: the chance (percent) of two more items from a lucky plant. */
    static final int LORD_EXTRA = 10;
    /** «Нічний збір»: a night plant at night gives this many percent more (added to the other percents). */
    static final int NIGHT_BONUS = 50;
    /** «Шлях мисливця»: the next minigame after a clean one forgives this many percent more misses. */
    static final int HUNTER_EASE = 10;
    /** «Сік життя»: plants this gatherer harvested regrow this many percent faster. */
    static final int SAP_REGROW = 15;
    /** A harvest never gives more than this many tenths of its base (25 = x2.5), all bonuses together. */
    static final int COUNT_CAP_TENTHS = 25;
    /** «Дикий інстинкт»: how long (ticks) rare plants stay marked after a harvest. */
    static final int INSTINCT_TICKS = 100;

    /** The click being handled now (the server thread does one at a time). */
    @Nullable
    private static Context current;

    private record Lucky(boolean lucky, long until) {
    }

    /** «Повелитель Хащ»: whether a plant is lucky for its whole harvest, rolled at the first click. */
    private static final Map<Long, Lucky> LUCKY = new HashMap<>();
    /** The plants each player missed on and has not finished yet (a miss counts whether forgiven or not). */
    private static final Map<UUID, java.util.Set<Long>> MISSED = new HashMap<>();
    /** Players whose next minigame is easier («Шлях мисливця»). */
    static final java.util.Set<UUID> EASED = new java.util.HashSet<>();
    /** Players whose rare plants are marked now («Дикий інстинкт»): until which game tick. */
    static final Map<UUID, Long> INSTINCT = new HashMap<>();
    private static final Map<UUID, Long> NOTICE = new HashMap<>();

    private static final class Context {
        final ServerPlayer player;
        final GatherKind kind;
        final int tier;
        final BlockPos pos;
        final boolean lucky;
        boolean finished;

        Context(ServerPlayer player, GatherKind kind, int tier, BlockPos pos, boolean lucky) {
            this.player = player;
            this.kind = kind;
            this.tier = tier;
            this.pos = pos;
            this.lucky = lucky;
        }
    }

    private Gathering() {
    }

    public static void init() {
        GathererData.ATTACHMENT.identifier(); // registers the attachment
        GatherWorld.init();
    }

    public static int rank(ServerPlayer player, String perk) {
        if (player == null || ProfessionXp.isMachine(player)) {
            return 0;
        }
        var data = ProfessionService.get(player);
        return data.isChosen(Profession.GATHERER) ? data.get(Profession.GATHERER).rank(perk) : 0;
    }

    private static boolean chance(ServerPlayer player, int percent) {
        return percent > 0 && player.getRandom().nextInt(100) < percent;
    }

    static int at(int[] table, int rank) {
        return table[Math.max(0, Math.min(table.length - 1, rank))];
    }

    /** Whether the tier is open to the player (creative opens everything). */
    public static boolean open(ServerPlayer player, GatherKind kind, int tier) {
        return kind.level(tier) <= Unlocks.effectiveLevel(player, Profession.GATHERER);
    }

    /**
     * A harvest click begins: checks the tool and the level. False (with a line above the hotbar) when the click must
     * do nothing. Every true must be followed by {@link #end}.
     */
    public static boolean begin(ServerPlayer player, GatherKind kind, int tier, BlockPos pos) {
        if (!player.getAbilities().instabuild) {
            if (!open(player, kind, tier)) {
                com.example.mod_template.profession.Refuse.level(player, "message.mod_template.gather.locked", Profession.GATHERER, kind.level(tier));
                return false;
            }
            if (!kind.tool().matches(player.getMainHandItem())) {
                notice(player, Component.translatable("message.mod_template.gather.tool",
                    Component.translatable("gather.mod_template.tool." + kind.tool().id())).withStyle(ChatFormatting.GOLD));
                return false;
            }
        }
        long key = plantKey(player, pos);
        long now = player.level().getGameTime();
        Lucky l = LUCKY.get(key);
        if (l == null || l.until() < now) {
            l = new Lucky(rank(player, "lord_of_thickets") > 0 && chance(player, LORD_SKIP), now + 20 * 90);
            LUCKY.put(key, l);
            if (LUCKY.size() > 512) {
                LUCKY.values().removeIf(x -> x.until() < now);
            }
        }
        current = new Context(player, kind, tier, pos, l.lucky());
        if (player.isUnderWater()) {
            int lungs = at(IRON_LUNGS, rank(player, "iron_lungs"));
            if (lungs > 0) {
                player.setAirSupply(Math.min(player.getMaxAirSupply(), player.getAirSupply() + lungs / 4));
            }
        }
        return true;
    }

    private static long plantKey(ServerPlayer player, BlockPos pos) {
        return pos.asLong() ^ ((long) player.level().dimension().location().hashCode() << 40);
    }

    public static void end() {
        Context c = current;
        current = null;
        if (c != null && c.finished) {
            LUCKY.remove(plantKey(c.player, c.pos));
        }
    }

    public static boolean active() {
        return current != null;
    }

    private static void notice(ServerPlayer player, Component text) {
        long now = player.level().getGameTime();
        Long last = NOTICE.get(player.getUUID());
        if (last == null || now - last > 30) {
            NOTICE.put(player.getUUID(), now);
            player.displayClientMessage(text, true);
        }
    }

    /** A miss: forgiven by «Легка рука» (a chance) or on a plant lucky by «Повелитель Хащ» (always). */
    public static boolean forgive() {
        Context c = current;
        if (c == null) {
            return false;
        }
        java.util.Set<Long> missed = MISSED.computeIfAbsent(c.player.getUUID(), u -> new java.util.HashSet<>());
        if (missed.size() > 64) {
            missed.clear(); // plants missed on and left for good
        }
        missed.add(plantKey(c.player, c.pos));
        int percent = at(LIGHT_HAND, rank(c.player, "light_hand"));
        if (EASED.contains(c.player.getUUID())) {
            percent += HUNTER_EASE;
        }
        return c.lucky || chance(c.player, percent);
    }

    /** The harvest quality ceiling of a plant tier (0-based): tier I -> Standard, II -> Choice, III and up -> Pristine. */
    public static int ceiling(int tier) {
        return GatherKind.ceiling(tier);
    }

    /** The regrowth time of a plant just gathered: «Друге цвітіння», and «Смоляр» for resin. */
    public static int regrow(int ticks) {
        Context c = current;
        if (c == null) {
            return ticks;
        }
        int percent = at(SECOND_BLOOM, rank(c.player, "second_bloom"));
        if (c.kind == GatherKind.RESIN) {
            percent += at(RESIN_TAPPER, rank(c.player, "resin_tapper"));
        }
        if (rank(c.player, "sap_of_life") > 0) {
            percent += SAP_REGROW;
        }
        return Math.max(20, ticks * (100 - Math.min(80, percent)) / 100);
    }

    /** «Хранитель угідь»: an extra tick of regrowth now and then for plants near such a gatherer. */
    public static int groveBonus(Level level, BlockPos pos) {
        return GatherWorld.groveBonus(level, pos);
    }

    /**
     * A plant was gathered to the end: the gatherer's experience (with «Чуття погоди» at dawn and «Дитя Лісу»'s every
     * tenth), the herbarium, the tool wears, and the moment's perks.
     */
    public static void harvested(ServerPlayer player, int xp) {
        com.example.mod_template.profession.Deed.GATHERED.done(player);
        Context c = current;
        if (c == null || c.player != player) {
            ProfessionXp.award(player, Profession.GATHERER, xp);
            return;
        }
        c.finished = true;
        ServerLevel level = player.serverLevel();
        GathererData data = GathererData.of(player);
        long dayTime = level.getDayTime() % 24000L;
        if (rank(player, "weather_sense") > 0 && (dayTime >= 22500 || dayTime < 1000)) {
            xp += 2;
        }
        int count = data.countHarvest();
        // Owner A4: child_of_forest grants +20% nearby plant regrowth & calm beasts (no wasted 2x XP at Lv 100).
        ProfessionXp.award(player, Profession.GATHERER, xp);

        data.record(c.kind.species(c.tier));
        ItemStack tool = player.getMainHandItem();
        if (!player.getAbilities().instabuild && c.kind.tool().matches(tool) && tool.isDamageableItem()) {
            tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        }
        // «Шлях мисливця»: a clean (no miss) harvest eases the next minigame; the eased one is spent either way
        // (misses on a plant left unfinished do not spoil the next one)
        java.util.Set<Long> missed = MISSED.get(player.getUUID());
        boolean clean = missed == null || !missed.remove(plantKey(player, c.pos));
        EASED.remove(player.getUUID());
        if (clean && rank(player, "hunters_path") > 0) {
            EASED.add(player.getUUID());
        }
        // «Дикий інстинкт»: rare plants (tier III+) near the gatherer are marked for a few seconds (GatherWorld)
        if (rank(player, "wild_instinct") > 0) {
            INSTINCT.put(player.getUUID(), level.getGameTime() + INSTINCT_TICKS);
        }
    }

    public static Component speciesName(GatherKind kind, int tier) {
        Item drop = kind.drop(tier);
        return drop == null ? Component.literal(kind.species(tier)) : drop.getDescription();
    }

    /**
     * An item a finished harvest drops: the perks change its quality and amount; then it goes into the gatherer's
     * satchel if there is room. Returns what is left to drop on the ground (maybe empty).
     */
    public static ItemStack drop(ItemStack stack) {
        Context c = current;
        if (c == null || !c.finished || stack.isEmpty()) {
            return stack;
        }
        adjust(c, stack);
        return Satchel.collect(c.player, stack);
    }

    private static void adjust(Context c, ItemStack stack) {
        ServerPlayer p = c.player;
        boolean main = stack.is(c.kind.drop(c.tier) == null ? net.minecraft.world.item.Items.AIR : c.kind.drop(c.tier));
        if (!main) {
            return;
        }
        // quality: exceptional PRISTINE (3) earned by clean manual skill is preserved as-is;
        // normal perks/weather/potions only lift quality up to the tier's typical cap (never guaranteed PRISTINE).
        int have = HerbQuality.readFromStack(stack).level();
        int typicalCap = GatherBalance.typicalCeiling(c.tier);
        int q = have;
        long day = p.level().getDayTime() / 24000L;
        boolean rare = false;
        if (have < HerbQuality.PRISTINE.level()) {
            if (rank(p, "heart_of_grove") > 0 && GathererData.of(p).takeHeart(day)) {
                q = Math.max(q, typicalCap);
            }
            if (chance(p, at(QUIET_HAND, rank(p, "quiet_hand")))) {
                q = Math.max(q, typicalCap);
            }
            if (rank(p, "herbalist_oath") > 0 && chance(p, HERBALIST_OATH)) {
                q++;
            }
            if (rank(p, "weather_sense") > 0 && p.level().isRaining() && chance(p, WEATHER_SENSE)) {
                q++;
            }
            // «Погляд травника»: only for those who practise gathering
            int sight = ProfessionXp.practises(p, Profession.GATHERER)
                ? com.example.mod_template.alchemy.ProfessionEffects.level(p,
                    com.example.mod_template.alchemy.ProfessionEffects.HERBALISTS_SIGHT) : 0;
            if (sight > 0 && chance(p, 16 * sight)) {
                q++;
            }
            q = Math.min(typicalCap, Math.max(0, q));
        }
        if (chance(p, at(RARE_FIND, rank(p, "rare_find")))) {
            rare = true;
            q = Math.max(q, typicalCap);
        }
        HerbQuality.writeToStack(stack, HerbQuality.byLevel(Math.max(have, q)));

        // amount: count = base x (1 + sum of the percent bonuses) + flat extras, all together at most x2.5 of the base.
        //   percent bonuses (added, never multiplied): «Клятва Лісничого» +10, «Вовк-одинак» +20/40,
        //     «Нічний збір» +50 (night plants at night)
        //   flat extras: «Мова квітів» +1/2, «Корінщик» +1/2, «Широкий замах» +1/2, «Смоляр» +1 (20/40%),
        //     «Рідкісна знахідка» +1, «Подвійний кошик» +1 (10/20%), «Повелитель Хащ» +2 (10%, on a lucky plant)
        int n = stack.getCount();
        int percent = 0;
        if (rank(p, "warden_oath") > 0) {
            percent += WARDEN_OATH;
        }
        int lone = at(LONE_WOLF, rank(p, "lone_wolf"));
        if (lone > 0 && GatherWorld.alone(p)) {
            percent += lone;
        }
        if (rank(p, "night_harvest") > 0 && c.kind.nightPlant(c.tier) && p.level().isNight()) {
            percent += NIGHT_BONUS;
        }
        int extra = percent > 0 ? share(p, n, percent) : 0;
        if (c.kind == GatherKind.LILY || c.kind == GatherKind.VITALITY) {
            extra += rank(p, "flower_tongue");
        }
        if (c.kind == GatherKind.REED || c.kind == GatherKind.MOSS) {
            extra += rank(p, "root_digger");
        }
        if (c.kind == GatherKind.REED || c.kind == GatherKind.BAMBOO) {
            extra += rank(p, "wide_swing");
        }
        if (c.kind == GatherKind.RESIN && chance(p, at(RESIN_TAPPER, rank(p, "resin_tapper")))) {
            extra += 1;
        }
        if (rare) {
            extra += 1;
        }
        if (chance(p, at(DOUBLE_BASKET, rank(p, "double_basket")))) {
            extra += 1;
        }
        if (c.lucky && chance(p, LORD_EXTRA)) {
            extra += 2;
        }
        int total = Math.min(countCap(n), n + extra);
        stack.setCount(Math.min(stack.getMaxStackSize(), Math.max(1, total)));
        if (rare) {
            p.displayClientMessage(Component.translatable("message.mod_template.gather.rare_find").withStyle(ChatFormatting.LIGHT_PURPLE), true);
            p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.8f, 1.4f);
        }
    }

    /** The most a harvest of {@code base} items may give: x2.5 of the base, rounded down (never below the base). */
    static int countCap(int base) {
        return Math.max(base, base * COUNT_CAP_TENTHS / 10);
    }

    /** {@code percent} of {@code n}, the remainder as a chance. */
    private static int share(ServerPlayer p, int n, int percent) {
        int whole = n * percent / 100;
        int rest = n * percent % 100;
        return whole + (p.getRandom().nextInt(100) < rest ? 1 : 0);
    }

    /** Every tier open at exactly this gatherer level (for the level-up line). */
    public static int openingAt(int level) {
        int n = 0;
        for (GatherKind kind : GatherKind.values()) {
            for (int t = 0; t < kind.tiers(); t++) {
                n += kind.level(t) == level ? 1 : 0;
            }
        }
        return n;
    }

    /** The plants a level opens (for tests and the book). */
    public static List<String> openedAt(int level) {
        List<String> out = new ArrayList<>();
        for (GatherKind kind : GatherKind.values()) {
            for (int t = 0; t < kind.tiers(); t++) {
                if (kind.level(t) == level) {
                    out.add(kind.species(t));
                }
            }
        }
        return out;
    }
}
