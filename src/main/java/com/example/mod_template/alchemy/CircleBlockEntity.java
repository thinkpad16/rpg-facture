package com.example.mod_template.alchemy;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * The transmutation circle (opened by «Печать Трансмутатора»). Lay a stack in its middle and trace its runes (the game
 * «Руни кола»: the runes light in turn, touch them in the same order). It works on the alchemist's reagents, not on
 * metal (the miner smelts that): four powders of a plant become three of another (the powder to turn into held in the
 * other hand, same grade), sixteen pristine powders become an essence of their plant, any crafted thing goes back into
 * a share of what it was made of, and at the very top a nether star becomes the Philosopher's Stone.
 */
public final class CircleBlockEntity extends StationBlockEntity {

    public static final int RUNES = 5;
    /** The talents of the circle's own recipes ({@code data/mod_template/recipe/transmutation/}). */
    static final String SWAP = "ore_to_metal";
    static final String ESSENCE = "metal_to_gem";
    static final String OPUS = "magnum_opus";
    /** The most alchemist experience «Рівноцінний обмін» gives in a game day, and player points per one given. */
    public static final int EXCHANGE_DAILY_CAP = 1000;
    public static final int EXCHANGE_RATE = 4;

    public CircleBlockEntity(BlockPos pos, BlockState state) {
        super(AlchemyContent.CIRCLE_BE, pos, state, 1);
    }

    /** What a transmutation takes and gives; {@code recipe} null for taking a crafted thing apart. */
    public record Plan(int cost, List<ItemStack> out, @Nullable StationRecipe recipe) {
    }

    /** What one work of a recipe takes: a quarter less for an essence with «Великий трансмутатор». */
    public static int cost(StationRecipe recipe, boolean great) {
        int count = recipe.input().count();
        return great && recipe.numbers().talent().equals(ESSENCE) ? Math.max(1, count * 3 / 4) : count;
    }

    private static boolean great(ServerPlayer p) {
        return p.getAbilities().instabuild || Alchemy.rank(p, "great_transmuter") > 0;
    }

    /** The talent a recipe needs: its own, or the circle's. */
    private static String talent(StationRecipe recipe) {
        return recipe.numbers().talent().isBlank() ? "transmuter_seal" : recipe.numbers().talent();
    }

    private static boolean knows(ServerPlayer p, StationRecipe recipe) {
        return p.getAbilities().instabuild || Alchemy.rank(p, talent(recipe)) > 0;
    }

    /** Whether the thing in the other hand asks for this recipe: its result, or an essence of the same tier. */
    private static boolean asks(ItemStack pattern, StationRecipe recipe) {
        if (pattern.isEmpty()) {
            return false;
        }
        int held = Alchemy.essenceTier(pattern);
        return pattern.is(recipe.result().getItem()) || held >= 0 && held == Alchemy.essenceTier(recipe.result());
    }

    /**
     * The recipe the circle would work by: the one the other hand asks for, or else the first that needs no sample (one
     * the player knows before one they do not).
     */
    @Nullable
    static StationRecipe choose(ServerPlayer p, ItemStack in) {
        ItemStack pattern = p.getOffhandItem();
        StationRecipe first = null;
        for (var h : StationRecipes.of(StationRecipe.Kind.TRANSMUTATION)) {
            StationRecipe r = h.value();
            if (!r.takes(in) || in.is(r.result().getItem())) {
                continue;
            }
            if (asks(pattern, r)) {
                return r;
            }
            if (!r.numbers().sample() && (first == null || !knows(p, first) && knows(p, r))) {
                first = r;
            }
        }
        return first;
    }

    private static boolean ready(ServerPlayer p, ItemStack in, StationRecipe r) {
        return knows(p, r) && in.getCount() >= cost(r, great(p))
            && HerbQuality.readFromStack(in).level() >= r.numbers().quality();
    }

    /** For tests: the essence a powder becomes with nothing in the other hand, null when it has none. */
    @Nullable
    static net.minecraft.world.item.Item essenceOf(net.minecraft.world.item.Item powder) {
        for (var h : StationRecipes.of(StationRecipe.Kind.TRANSMUTATION)) {
            if (h.value().numbers().talent().equals(ESSENCE) && h.value().takes(new ItemStack(powder))) {
                return h.value().result().getItem();
            }
        }
        return null;
    }

    @Override
    protected boolean accepts(ItemStack held) {
        return true;
    }

    private long lastTakeTick = -100L;

    /** An exchange shown to a player at one circle and not confirmed yet. */
    private record Pending(CircleBlockEntity circle, ExchangeOffer offer) {
    }

    /** At most one per player, by the player object itself: leaving the game or dying ends the offer. */
    private static final java.util.Map<ServerPlayer, Pending> OFFERS = new java.util.WeakHashMap<>();

    /** Laying something on the circle or taking it off ends every offer made at it. */
    private void dropOffers() {
        OFFERS.values().removeIf(o -> o.circle() == this);
    }

    @Override
    protected boolean serverUse(ServerPlayer p, InteractionHand hand, ItemStack held) {
        ItemStack in = items.get(0);
        // a recipe with a talent of its own opens the circle for what it takes
        boolean open = p.getAbilities().instabuild || Alchemy.rank(p, "transmuter_seal") > 0
            || knowsFor(p, held) || knowsFor(p, in);
        if (!held.isEmpty()) {
            if (!open) {
                com.example.mod_template.profession.Refuse.talent(p, "message.mod_template.circle.locked", com.example.mod_template.profession.Profession.ALCHEMIST, "transmuter_seal");
                return true;
            }
            if (putInto(0, p, hand, held, 64)) {
                dropOffers();
                level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_PLACE, SoundSource.BLOCKS, 0.6f, 1.3f);
            } else {
                p.displayClientMessage(Component.translatable("message.mod_template.circle.occupied").withStyle(ChatFormatting.YELLOW), true);
            }
            return true;
        }
        if (p.isShiftKeyDown()) {
            long now = level.getGameTime();
            if (!in.isEmpty()) {
                give(p, in.copy());
                items.set(0, ItemStack.EMPTY);
                lastTakeTick = now;
                dropOffers();
                sync();
            } else if (Alchemy.rank(p, "equivalent_exchange") > 0 && now - lastTakeTick >= 20L) {
                // Taking is kept apart from spending: a second of guard, then the exact forecast, then a press of its own.
                exchange(p);
            }
            return true;
        }
        if (in.isEmpty()) {
            return false;
        }
        if (!open) {
            com.example.mod_template.profession.Refuse.talent(p, "message.mod_template.circle.locked", com.example.mod_template.profession.Profession.ALCHEMIST, "transmuter_seal");
            return true;
        }
        if (plan(p, in, null) == null) {
            p.displayClientMessage(diagnoseFailure(p, in), true);
            return true;
        }
        int runes = Math.max(3, RUNES - Alchemy.rank(p, "aether_crucible"));
        float ease = CraftGame.ease(Alchemy.level(p)) + runeEase(p);
        begin(p, CraftGame.RUNES, 0, runes, ease);
        return true;
    }

    private static boolean knowsFor(ServerPlayer p, ItemStack stack) {
        StationRecipe r = stack.isEmpty() ? null : choose(p, stack);
        return r != null && knows(p, r);
    }

    /** «Чисті руни»: the rune game is 10/20% easier. */
    public static float runeEase(ServerPlayer p) {
        return 0.1f * Alchemy.rank(p, "fools_gold");
    }

    /**
     * «Рівноцінний обмін»: the player's own experience points become alchemist experience, {@link #EXCHANGE_RATE} to
     * one, at most {@link #EXCHANGE_DAILY_CAP} of it in a game day.
     */
    private void exchange(ServerPlayer p) {
        if (!ProfessionXp.practises(p, Profession.ALCHEMIST)) return;
        var entry = ProfessionService.get(p).get(Profession.ALCHEMIST);
        long day = p.level().getDayTime() / 24000L;
        AlchemistData data = AlchemistData.of(p);
        int left = data.exchangeLeft(day, EXCHANGE_DAILY_CAP);
        // Enchanting can change levels without updating totalExperience.
        int points = spendableXp(p.experienceLevel, p.experienceProgress, p.getXpNeededForNextLevel());
        // up to level 100, or to the gate a mentor's quest holds and what still fits beyond it
        long toMax = com.example.mod_template.quest.QuestService.room(p, Profession.ALCHEMIST);
        int gain = ExchangeOffer.gain(points, left, toMax);
        long now = level.getGameTime();
        Pending standing = OFFERS.get(p);
        ExchangeOffer offer = standing != null && standing.circle() == this ? standing.offer() : null;
        ExchangeOffer.Click click = ExchangeOffer.click(offer, now, day, gain);
        if (click == ExchangeOffer.Click.HELD) {
            OFFERS.put(p, new Pending(this, offer.clicked(now)));
            return;
        }
        OFFERS.remove(p);
        if (gain <= 0) {
            p.displayClientMessage(toMax <= 0 ? Component.translatable(entry.level() >= Profession.MAX_LEVEL
                    ? "message.mod_template.circle.max_level" : "message.mod_template.circle.at_gate")
                : left <= 0 ? Component.translatable("message.mod_template.circle.exchange_cap", EXCHANGE_DAILY_CAP)
                : Component.translatable("message.mod_template.circle.no_xp", EXCHANGE_RATE), true);
            return;
        }
        if (click == ExchangeOffer.Click.SHOW) {
            ExchangeOffer fresh = new ExchangeOffer(gain, day, now, now);
            OFFERS.put(p, new Pending(this, fresh));
            p.displayClientMessage(Component.translatable("message.mod_template.circle.exchange_confirm",
                fresh.price(), gain, left).withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        // the reward first: only what was really added is paid for and counted against the day
        int added = ProfessionXp.awardExchange(p, offer.gain());
        if (added <= 0) {
            return;
        }
        p.giveExperiencePoints(-added * EXCHANGE_RATE);
        data.takeExchange(day, added);
        level.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.8f, 0.7f);
        p.displayClientMessage(Component.translatable("message.mod_template.circle.exchanged", added * EXCHANGE_RATE, added)
            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    static int spendableXp(int level, float progress, int next) {
        // Level 50 already covers the entire 4000-point daily budget.
        if (level >= 50) return EXCHANGE_DAILY_CAP * EXCHANGE_RATE;
        int points = level <= 16 ? level * (level + 6)
            : level <= 31 ? (5 * level * level - 81 * level + 720) / 2
            : (9 * level * level - 325 * level + 4440) / 2;
        return points + Math.round(progress * next);
    }

    /**
     * What the circle would do with this stack for this player; {@code random} null only asks whether it can (no
     * chances rolled). Null when the circle knows nothing to do with it. A powder is turned into the powder held in the
     * other hand (when it is another plant's), or else, pristine, into the essence of its plant (a held essence picks the tier).
     */
    @Nullable
    public static Plan plan(ServerPlayer p, ItemStack in, @Nullable RandomSource random) {
        StationRecipe recipe = choose(p, in);
        if (recipe != null) {
            // something missing: say so, never take the thing apart instead
            return ready(p, in, recipe) ? work(p, in, recipe, random) : null;
        }
        if (swapped(in)) {
            return null;
        }
        int solvent = Alchemy.rank(p, "solvent");
        if (solvent > 0 || p.getAbilities().instabuild) {
            return dissolve(p, in, Math.max(1, solvent), p.getAbilities().instabuild || Alchemy.rank(p, "great_transmuter") > 0, random);
        }
        return null;
    }

    /** A powder or a caught ether: turned into another of its sort, stars and all, and never dissolved. */
    private static boolean swapped(ItemStack stack) {
        return AlchemyContent.isPowder(stack.getItem()) || com.example.mod_template.alchemy.ether.EtherContent.etherOf(stack) != null;
    }

    /** The talent's name exactly as the chart shows it. */
    private static Component perk(String id) {
        var perk = PlayerProfessions.findPerk(com.example.mod_template.profession.ProfessionTrees.get(Profession.ALCHEMIST), id);
        return Component.translatableWithFallback(perk.nameKey(), perk.name());
    }

    /** Actionable failure diagnosis for the Transmutation Circle (UX: replaces generic "unknown" with exact next step). */
    public static Component diagnoseFailure(ServerPlayer p, ItemStack in) {
        boolean creative = p.getAbilities().instabuild;
        StationRecipe recipe = choose(p, in);
        if (recipe == null && special(in)) {
            return Component.translatable("message.mod_template.circle.special").withStyle(ChatFormatting.YELLOW);
        }
        if (recipe != null) {
            String talent = talent(recipe);
            if (!knows(p, recipe)) {
                String key = switch (talent) {
                    case OPUS -> "message.mod_template.circle.need_magnum_opus";
                    case SWAP -> "message.mod_template.circle.need_swap_talent";
                    case ESSENCE -> "message.mod_template.circle.need_essence_talent";
                    default -> "message.mod_template.circle.need_talent";
                };
                return Component.translatable(key, perk(talent)).withStyle(ChatFormatting.YELLOW);
            }
            int need = cost(recipe, great(p));
            if (HerbQuality.readFromStack(in).level() < recipe.numbers().quality()) {
                return Component.translatable("message.mod_template.circle.pattern").withStyle(ChatFormatting.YELLOW);
            }
            if (in.getCount() < need) {
                return Component.translatable(talent.equals(ESSENCE) ? "message.mod_template.circle.need_essence_count"
                    : talent.equals(SWAP) ? "message.mod_template.circle.need_powder_count"
                    : "message.mod_template.circle.need_count", need, in.getCount()).withStyle(ChatFormatting.YELLOW);
            }
        }
        if (swapped(in)) {
            return Component.translatable("message.mod_template.circle.pattern").withStyle(ChatFormatting.YELLOW);
        }
        if (!creative && Alchemy.rank(p, "solvent") <= 0) {
            return Component.translatable("message.mod_template.circle.need_solvent", perk("solvent")).withStyle(ChatFormatting.YELLOW);
        }
        return Component.translatable("message.mod_template.circle.unknown").withStyle(ChatFormatting.YELLOW);
    }

    /** As many works of a recipe as the stack holds; what it makes keeps the grade of a gathered plant or powder. */
    private static Plan work(ServerPlayer p, ItemStack in, StationRecipe recipe, @Nullable RandomSource random) {
        boolean creative = p.getAbilities().instabuild;
        int need = cost(recipe, great(p));
        int works = in.getCount() / need;
        String talent = recipe.numbers().talent();
        // only «Перетворення реагентів» spares an input on a swap; «Рівновага стихій» is for one-way processes
        int cost = talent.equals(SWAP) && need == PowderSwap.IN
            ? PowderSwap.cost(in.getCount(), creative ? 3 : Alchemy.rank(p, SWAP), random)
            : talent.equals(ESSENCE) && random != null ? saved(works * need, p, random) : works * need;
        List<ItemStack> out = stacks(recipe.result(), works * recipe.result().getCount());
        if (swapped(recipe.result())) {
            HerbQuality quality = HerbQuality.readFromStack(in);
            if (quality != HerbQuality.STANDARD) {
                out.forEach(s -> HerbQuality.writeToStack(s, quality));
            }
        }
        return new Plan(cost, out, recipe);
    }

    private static int roll(float n, @Nullable RandomSource random) {
        int whole = (int) n;
        return whole + (random != null && random.nextFloat() < n - whole ? 1 : 0);
    }

    /** «Рівновага стихій» (essence from powders only, never a powder swap): each unit taken has a 10/20% chance to be spared. */
    private static int saved(int cost, ServerPlayer p, @Nullable RandomSource random) {
        int r = Alchemy.rank(p, "balance_of_elements");
        if (random == null || r <= 0) {
            return cost;
        }
        int spared = 0;
        for (int i = 0; i < cost; i++) {
            spared += random.nextInt(100) < 10 * r ? 1 : 0;
        }
        return Math.max(1, cost - spared);
    }

    private static List<ItemStack> stacks(ItemStack item, int count) {
        List<ItemStack> out = new ArrayList<>();
        while (count > 0) {
            int k = Math.min(item.getMaxStackSize(), count);
            out.add(item.copyWithCount(k));
            count -= k;
        }
        return out;
    }

    /** «Розчинник»: a crafted thing back into 30/60% of what it was made of (75% with «Великий трансмутатор»). */
    @Nullable
    private static Plan dissolve(ServerPlayer p, ItemStack in, int rank, boolean great, @Nullable RandomSource random) {
        if (special(in)) {
            return null; // an enchanted or a named thing is worth more than what it was made of
        }
        for (RecipeHolder<?> holder : p.server.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            var recipe = holder.value();
            ItemStack result = recipe.getResultItem(p.registryAccess());
            if (result.isEmpty() || result.getItem() != in.getItem() || recipe.getIngredients().isEmpty()) {
                continue;
            }
            int units = in.getCount() / result.getCount();
            if (units <= 0) {
                return null;
            }
            List<ItemStack> out = new ArrayList<>();
            float share = great ? 0.75f : rank >= 2 ? 0.6f : 0.3f;
            for (Ingredient ing : recipe.getIngredients()) {
                ItemStack[] options = ing.getItems();
                if (options.length == 0) {
                    continue;
                }
                int k = roll(units * share, random);
                if (k > 0) {
                    out.add(options[0].copyWithCount(k));
                }
            }
            return out.isEmpty() && random == null ? new Plan(units * result.getCount(), List.of(), null)
                : out.isEmpty() ? null : new Plan(units * result.getCount(), merge(out), null);
        }
        return null;
    }

    private static boolean special(ItemStack in) {
        return in.isEnchanted() || in.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
    }

    private static List<ItemStack> merge(List<ItemStack> in) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : in) {
            boolean merged = false;
            for (ItemStack o : out) {
                if (ItemStack.isSameItemSameComponents(o, s) && o.getCount() + s.getCount() <= o.getMaxStackSize()) {
                    o.grow(s.getCount());
                    merged = true;
                    break;
                }
            }
            if (!merged) {
                out.add(s.copy());
            }
        }
        return out;
    }

    @Override
    protected void finish(ServerPlayer p, int grade) {
        ItemStack in = items.get(0);
        if (in.isEmpty()) {
            return;
        }
        if (grade <= 0) {
            level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6f, 1.4f);
            p.displayClientMessage(Component.translatable("message.mod_template.circle.fizzled"), true);
            return;
        }
        Plan plan = plan(p, in, p.getRandom());
        if (plan == null || plan.out().isEmpty()) {
            // a thing that can be dissolved but gave nothing back this time is not spent
            p.displayClientMessage(plan(p, in, null) != null
                ? Component.translatable("message.mod_template.circle.nothing_out").withStyle(ChatFormatting.YELLOW)
                : diagnoseFailure(p, in), true);
            return;
        }
        int cost = plan.cost();
        int made = plan.out().stream().mapToInt(ItemStack::getCount).sum();
        StationRecipe recipe = plan.recipe();
        boolean swap = recipe != null && recipe.numbers().talent().equals(SWAP);
        int xp = recipe == null ? 4 + 2 * grade + Math.min(20, cost / 4) // taking things apart stays small: it can be done over and over
            : swap ? PowderSwap.xp(grade, cost, made)
            : Math.round(recipe.numbers().xp() * made / recipe.result().getCount() * Alchemy.gradeShare(grade));
        in.shrink(cost);
        for (ItemStack s : plan.out()) {
            give(p, s.copy());
        }
        if (in.isEmpty()) {
            items.set(0, ItemStack.EMPTY);
        }
        if (xp > 0) {
            ProfessionXp.award(p, Profession.ALCHEMIST, xp);
        }
        com.example.mod_template.profession.Deed.TRANSMUTED.done(p);
        level.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.7f, 1.4f);
        if (level instanceof ServerLevel sl) {
            for (int i = 0; i < RUNES; i++) { // the elements go out in all their colours
                sl.sendParticles(com.example.mod_template.alchemy.brew.StationEffects.dust(com.example.mod_template.alchemy.brew.HandRunes.colour(i), 0.6f),
                    worldPosition.getX() + 0.5, worldPosition.getY() + 0.68, worldPosition.getZ() + 0.5, 5, 0.09, 0.09, 0.09, 0.02);
            }
        }
        p.displayClientMessage(Component.translatable("message.mod_template.circle.done",
            plan.out().get(0).getHoverName()).withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    @Override
    public void clientTick() {
        super.clientTick();
        com.example.mod_template.alchemy.brew.StationEffects.circle(this);
    }
}
