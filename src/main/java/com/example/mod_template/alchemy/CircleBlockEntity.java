package com.example.mod_template.alchemy;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
    /** Powders in, powders out, of a reagent transmutation. */
    public static final int REAGENT_IN = 4;
    public static final int REAGENT_OUT = 3;
    /** Pristine powders for one essence (12 with «Великий трансмутатор»). */
    public static final int ESSENCE_COST = 16;
    public static final int ESSENCE_COST_GREAT = 12;
    /** The most alchemist experience «Рівноцінний обмін» gives in a game day, and player points per one given. */
    public static final int EXCHANGE_DAILY_CAP = 1000;
    public static final int EXCHANGE_RATE = 4;
    /** The first tier (0-based) whose plants can give a pristine powder: the default essence tier. */
    static final int ESSENCE_TIER = 2;

    public CircleBlockEntity(BlockPos pos, BlockState state) {
        super(AlchemyContent.CIRCLE_BE, pos, state, 1);
    }

    /** What a transmutation takes and gives. */
    public record Plan(int cost, List<ItemStack> out) {
    }

    @Override
    protected boolean accepts(ItemStack held) {
        return true;
    }

    private long lastTakeTick = -100L;
    private java.util.UUID pendingExchangePlayer = null;
    private long pendingExchangeUntil = 0L;

    @Override
    protected boolean serverUse(ServerPlayer p, InteractionHand hand, ItemStack held) {
        ItemStack in = items.get(0);
        boolean magnumStar = Alchemy.rank(p, "magnum_opus") > 0 && (held.is(Items.NETHER_STAR) || in.is(Items.NETHER_STAR));
        boolean open = p.getAbilities().instabuild || Alchemy.rank(p, "transmuter_seal") > 0 || magnumStar;
        if (!held.isEmpty()) {
            if (!open) {
                p.displayClientMessage(Component.translatable("message.mod_template.circle.locked"), true);
                return true;
            }
            if (putInto(0, p, hand, held, 64)) {
                level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_PLACE, SoundSource.BLOCKS, 0.6f, 1.3f);
            }
            return true;
        }
        if (p.isShiftKeyDown()) {
            long now = level.getGameTime();
            if (!in.isEmpty()) {
                give(p, in.copy());
                items.set(0, ItemStack.EMPTY);
                lastTakeTick = now;
                pendingExchangePlayer = null;
                sync();
            } else if (Alchemy.rank(p, "equivalent_exchange") > 0 && now - lastTakeTick >= 20L) {
                // Separate taking from XP spending: 1s guard after taking + explicit 2-step confirmation (Stage B).
                exchange(p);
            }
            return true;
        }
        if (in.isEmpty()) {
            return false;
        }
        if (!open) {
            p.displayClientMessage(Component.translatable("message.mod_template.circle.locked"), true);
            return true;
        }
        if (plan(p, in, null) == null) {
            p.displayClientMessage(diagnoseFailure(p, in), true);
            return true;
        }
        int runes = Math.max(3, RUNES - Alchemy.rank(p, "aether_crucible"));
        float ease = CraftGame.ease(Alchemy.level(p)) + runeEase(p);
        startGame(p, CraftGame.RUNES, runes, ease, 0x9B6BFF);
        return true;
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
        if (entry.level() >= Profession.MAX_LEVEL) {
            p.displayClientMessage(Component.translatable("message.mod_template.circle.max_level"), true);
            return;
        }
        long day = p.level().getDayTime() / 24000L;
        AlchemistData data = AlchemistData.of(p);
        int left = data.exchangeLeft(day, EXCHANGE_DAILY_CAP);
        if (left <= 0) {
            p.displayClientMessage(Component.translatable("message.mod_template.circle.exchange_cap", EXCHANGE_DAILY_CAP), true);
            return;
        }
        if (entry.level() == Profession.MAX_LEVEL - 1) {
            left = (int) Math.min(left, entry.xpNeeded() - entry.xp());
        }
        // Enchanting can change levels without updating totalExperience.
        int gain = Math.min(left, spendableXp(p.experienceLevel, p.experienceProgress, p.getXpNeededForNextLevel()) / EXCHANGE_RATE);
        if (gain <= 0) {
            p.displayClientMessage(Component.translatable("message.mod_template.circle.no_xp"), true);
            return;
        }
        long now = level.getGameTime();
        if (!p.getUUID().equals(pendingExchangePlayer) || now > pendingExchangeUntil) {
            pendingExchangePlayer = p.getUUID();
            pendingExchangeUntil = now + 100L; // 5-second confirmation window
            p.displayClientMessage(Component.translatable("message.mod_template.circle.exchange_confirm",
                gain * EXCHANGE_RATE, gain, left).withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        pendingExchangePlayer = null;
        pendingExchangeUntil = 0L;
        p.giveExperiencePoints(-gain * EXCHANGE_RATE);
        data.takeExchange(day, gain);
        ProfessionXp.awardExchange(p, gain);
        level.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.8f, 0.7f);
        p.displayClientMessage(Component.translatable("message.mod_template.circle.exchanged", gain * EXCHANGE_RATE, gain)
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
        if (in.is(Items.NETHER_STAR) && (Alchemy.rank(p, "magnum_opus") > 0 || p.getAbilities().instabuild)) {
            return new Plan(1, List.of(new ItemStack(AlchemyContent.PHILOSOPHERS_STONE)));
        }
        GatherKind kind = AlchemyContent.powderKind(in.getItem());
        if (kind != null) {
            return reagent(p, in, kind, random);
        }
        int solvent = Alchemy.rank(p, "solvent");
        if (solvent > 0 || p.getAbilities().instabuild) {
            return dissolve(p, in, Math.max(1, solvent), p.getAbilities().instabuild || Alchemy.rank(p, "great_transmuter") > 0, random);
        }
        return null;
    }

    /** Actionable failure diagnosis for the Transmutation Circle (UX: replaces generic "unknown" with exact next step). */
    public static Component diagnoseFailure(ServerPlayer p, ItemStack in) {
        boolean creative = p.getAbilities().instabuild;
        if (in.is(Items.NETHER_STAR) && !creative && Alchemy.rank(p, "magnum_opus") <= 0) {
            return Component.translatable("message.mod_template.circle.need_magnum_opus").withStyle(ChatFormatting.YELLOW);
        }
        GatherKind kind = AlchemyContent.powderKind(in.getItem());
        if (kind != null) {
            int swap = creative ? 3 : Alchemy.rank(p, "ore_to_metal");
            int essence = creative ? 1 : Alchemy.rank(p, "metal_to_gem");
            boolean great = creative || Alchemy.rank(p, "great_transmuter") > 0;
            ItemStack pattern = p.getOffhandItem();
            GatherKind target = pattern.isEmpty() ? null : AlchemyContent.powderKind(pattern.getItem());
            HerbQuality quality = HerbQuality.readFromStack(in);
            int n = in.getCount();
            if (target != null && target != kind) {
                if (swap <= 0) {
                    return Component.translatable("message.mod_template.circle.need_swap_talent").withStyle(ChatFormatting.YELLOW);
                }
                if (n < REAGENT_IN) {
                    return Component.translatable("message.mod_template.circle.need_powder_count", REAGENT_IN, n).withStyle(ChatFormatting.YELLOW);
                }
            }
            int need = great ? ESSENCE_COST_GREAT : ESSENCE_COST;
            if (quality == HerbQuality.PRISTINE) {
                if (essence <= 0) {
                    return Component.translatable("message.mod_template.circle.need_essence_talent").withStyle(ChatFormatting.YELLOW);
                }
                if (n < need) {
                    return Component.translatable("message.mod_template.circle.need_essence_count", need, n).withStyle(ChatFormatting.YELLOW);
                }
            }
            return Component.translatable("message.mod_template.circle.pattern").withStyle(ChatFormatting.YELLOW);
        }
        if (!creative && Alchemy.rank(p, "solvent") <= 0) {
            return Component.translatable("message.mod_template.circle.need_solvent").withStyle(ChatFormatting.YELLOW);
        }
        return Component.translatable("message.mod_template.circle.unknown").withStyle(ChatFormatting.YELLOW);
    }

    /** Reagent transmutation (powder into another plant's powder) or an essence out of pristine powders. */
    @Nullable
    private static Plan reagent(ServerPlayer p, ItemStack in, GatherKind kind, @Nullable RandomSource random) {
        boolean creative = p.getAbilities().instabuild;
        int swap = creative ? 3 : Alchemy.rank(p, "ore_to_metal");
        int essence = creative ? 1 : Alchemy.rank(p, "metal_to_gem");
        boolean great = creative || Alchemy.rank(p, "great_transmuter") > 0;
        ItemStack pattern = p.getOffhandItem();
        GatherKind target = pattern.isEmpty() ? null : AlchemyContent.powderKind(pattern.getItem());
        HerbQuality quality = HerbQuality.readFromStack(in);
        int n = in.getCount();
        if (target != null && target != kind) {
            if (swap <= 0 || n < REAGENT_IN) {
                return null;
            }
            int batches = n / REAGENT_IN;
            // only «Перетворення реагентів» spares an input on a swap; «Рівновага стихій» is for one-way processes
            int cost = PowderSwap.cost(n, swap, random);
            return new Plan(cost, powders(target, batches * REAGENT_OUT, quality));
        }
        int need = great ? ESSENCE_COST_GREAT : ESSENCE_COST;
        if (essence <= 0 || quality != HerbQuality.PRISTINE || n < need) {
            return null;
        }
        Item made = essenceOf(kind, Alchemy.essenceTier(pattern));
        if (made == null) {
            return null;
        }
        int count = n / need;
        int cost = random == null ? count * need : saved(count * need, p, random);
        return new Plan(cost, stacks(made, count));
    }

    /** The essence of a plant at the tier a held essence names (not below the first tier of pristine powders), null when it has none. */
    @Nullable
    static Item essenceOf(GatherKind kind, int held) {
        int first = Math.max(ESSENCE_TIER, held);
        for (int tier = first; tier < kind.tiers() && tier <= 3; tier++) {
            try {
                Item item = kind.extra(tier);
                if (item != null) {
                    return item;
                }
            } catch (RuntimeException ignored) {
                // this plant has no essence at this tier
            }
        }
        return null;
    }

    private static List<ItemStack> powders(GatherKind kind, int count, HerbQuality quality) {
        List<ItemStack> out = new ArrayList<>(stacks(AlchemyContent.powder(kind), count));
        if (quality != HerbQuality.STANDARD) {
            for (ItemStack s : out) {
                HerbQuality.writeToStack(s, quality);
            }
        }
        return out;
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

    private static List<ItemStack> stacks(Item item, int count) {
        List<ItemStack> out = new ArrayList<>();
        while (count > 0) {
            int k = Math.min(item.getDefaultMaxStackSize(), count);
            out.add(new ItemStack(item, k));
            count -= k;
        }
        return out;
    }

    /** «Розчинник»: a crafted thing back into 30/60% of what it was made of (75% with «Великий трансмутатор»). */
    @Nullable
    private static Plan dissolve(ServerPlayer p, ItemStack in, int rank, boolean great, @Nullable RandomSource random) {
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
            return out.isEmpty() && random == null ? new Plan(units * result.getCount(), List.of())
                : out.isEmpty() ? null : new Plan(units * result.getCount(), merge(out));
        }
        return null;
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
            p.displayClientMessage(diagnoseFailure(p, in), true);
            return;
        }
        int cost = plan.cost();
        // A fully consumed stack reports AIR after shrink, so classify the work first.
        boolean swap = AlchemyContent.powderKind(in.getItem()) != null
            && AlchemyContent.powderKind(plan.out().get(0).getItem()) != null;
        int xp = swap ? PowderSwap.xp(grade, cost, plan.out().stream().mapToInt(ItemStack::getCount).sum())
            : 4 + 2 * grade + Math.min(20, cost / 4);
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
        level.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.7f, 1.4f);
        if (level instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.END_ROD, worldPosition.getX() + 0.5, worldPosition.getY() + 0.3,
                worldPosition.getZ() + 0.5, 30, 0.3, 0.2, 0.3, 0.05);
        }
        p.displayClientMessage(Component.translatable("message.mod_template.circle.done",
            plan.out().get(0).getHoverName()).withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    @Override
    public void clientTick() {
        if (level.random.nextInt(inGame() ? 1 : 12) == 0) {
            double a = level.random.nextDouble() * Math.PI * 2;
            level.addParticle(inGame() ? ParticleTypes.END_ROD : ParticleTypes.ENCHANT, worldPosition.getX() + 0.5 + Math.cos(a) * 0.42,
                worldPosition.getY() + 0.08, worldPosition.getZ() + 0.5 + Math.sin(a) * 0.42, 0, inGame() ? 0.03 : 0.0, 0);
        }
    }
}
