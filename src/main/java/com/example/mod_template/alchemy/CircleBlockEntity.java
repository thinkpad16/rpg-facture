package com.example.mod_template.alchemy;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.registry.ModItems;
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
 * «Руни кола»: the runes light in turn, touch them in the same order). What it can do grows with the Transmuter's perks:
 * raw ore into ingots, sunbrass into glacite into verdantite, astralite and draconite into each other, any crafted thing
 * back into a share of what it was made of, and at the very top the Philosopher's Stone from a nether star.
 */
public final class CircleBlockEntity extends StationBlockEntity {

    public static final int RUNES = 5;
    static final float[] ORE_YIELD = {0f, 1f, 1.25f, 1.5f};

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

    @Override
    protected boolean serverUse(ServerPlayer p, InteractionHand hand, ItemStack held) {
        boolean open = p.getAbilities().instabuild || Alchemy.rank(p, "transmuter_seal") > 0;
        ItemStack in = items.get(0);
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
            if (!in.isEmpty()) {
                give(p, in.copy());
                items.set(0, ItemStack.EMPTY);
                sync();
            } else if (Alchemy.rank(p, "equivalent_exchange") > 0) {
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
            p.displayClientMessage(Component.translatable("message.mod_template.circle.unknown"), true);
            return true;
        }
        int runes = Math.max(3, RUNES - Alchemy.rank(p, "aether_crucible"));
        startGame(p, CraftGame.RUNES, runes, CraftGame.ease(Alchemy.level(p)), 0x9B6BFF);
        return true;
    }

    /** «Рівноцінний обмін»: the player's own experience points become alchemist experience, one for one (at most 200). */
    private void exchange(ServerPlayer p) {
        int points = Math.min(200, p.totalExperience);
        if (points <= 0) {
            p.displayClientMessage(Component.translatable("message.mod_template.circle.no_xp"), true);
            return;
        }
        p.giveExperiencePoints(-points);
        ProfessionXp.award(p, Profession.ALCHEMIST, points);
        level.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.8f, 0.7f);
        p.displayClientMessage(Component.translatable("message.mod_template.circle.exchanged", points)
            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    @Nullable
    private static RpgOreTier rawTier(Item item) {
        for (RpgOreTier t : RpgOreTier.values()) {
            if (ModItems.rawFor(t) == item) {
                return t;
            }
        }
        return null;
    }

    @Nullable
    private static RpgOreTier ingotTier(Item item) {
        for (RpgOreTier t : RpgOreTier.values()) {
            if (ModItems.ingotFor(t) == item) {
                return t;
            }
        }
        return null;
    }

    /**
     * What the circle would do with this stack for this player; {@code random} null only asks whether it can (no
     * chances rolled). Null when the circle knows nothing to do with it.
     */
    @Nullable
    public static Plan plan(ServerPlayer p, ItemStack in, @Nullable RandomSource random) {
        int n = in.getCount();
        if (in.is(Items.NETHER_STAR) && (Alchemy.rank(p, "magnum_opus") > 0 || p.getAbilities().instabuild)) {
            return new Plan(1, List.of(new ItemStack(AlchemyContent.PHILOSOPHERS_STONE)));
        }
        RpgOreTier raw = rawTier(in.getItem());
        int ore = p.getAbilities().instabuild ? 3 : Alchemy.rank(p, "ore_to_metal");
        if (raw != null && ore > 0) {
            float made = n * ORE_YIELD[Math.min(3, ore)];
            return new Plan(n, carryQuality(in, ingots(raw, roll(made, random), p, random)));
        }
        RpgOreTier ingot = ingotTier(in.getItem());
        boolean gem = p.getAbilities().instabuild || Alchemy.rank(p, "metal_to_gem") > 0;
        boolean great = p.getAbilities().instabuild || Alchemy.rank(p, "great_transmuter") > 0;
        if (ingot != null) {
            RpgOreTier[] t = RpgOreTier.values();
            if (gem && (ingot == RpgOreTier.SUNBRASS || ingot == RpgOreTier.GLACITE) && n >= 4) {
                return new Plan(saved(n / 4 * 4, p, random), carryQuality(in, ingots(t[ingot.ordinal() + 1], n / 4, p, random)));
            }
            if (great && ingot == RpgOreTier.ASTRALITE && n >= 4) {
                return new Plan(saved(n / 4 * 4, p, random), carryQuality(in, List.of(new ItemStack(ModItems.ingotFor(RpgOreTier.DRACONITE), n / 4))));
            }
            if (great && ingot == RpgOreTier.DRACONITE) {
                return new Plan(saved(n, p, random), carryQuality(in, stacks(ModItems.ingotFor(RpgOreTier.ASTRALITE), n * 3)));
            }
        }
        int solvent = Alchemy.rank(p, "solvent");
        if (solvent > 0 || p.getAbilities().instabuild) {
            return dissolve(p, in, Math.max(1, solvent), random);
        }
        return null;
    }

    private static int roll(float n, @Nullable RandomSource random) {
        int whole = (int) n;
        return whole + (random != null && random.nextFloat() < n - whole ? 1 : 0);
    }

    /** «Рівновага стихій»: each unit taken has a 10/20% chance to be spared. */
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

    /** Ingots of a tier; «Золото дурнів» turns each, with 5/10%, into the next tier's. */
    private static List<ItemStack> ingots(RpgOreTier tier, int count, ServerPlayer p, @Nullable RandomSource random) {
        int fools = Alchemy.rank(p, "fools_gold");
        int better = 0;
        if (random != null && fools > 0 && tier.ordinal() + 1 < RpgOreTier.values().length) {
            for (int i = 0; i < count; i++) {
                better += random.nextInt(100) < 5 * fools ? 1 : 0;
            }
        }
        List<ItemStack> out = new ArrayList<>(stacks(ModItems.ingotFor(tier), count - better));
        if (better > 0) {
            out.addAll(stacks(ModItems.ingotFor(RpgOreTier.values()[tier.ordinal() + 1]), better));
        }
        return out;
    }

    private static List<ItemStack> carryQuality(ItemStack in, List<ItemStack> items) {
        if (!com.example.mod_template.mining.OreQuality.has(in)) {
            return items;
        }
        List<ItemStack> out = new ArrayList<>(items.size());
        for (ItemStack s : items) {
            out.add(com.example.mod_template.mining.OreQuality.carry(in, s));
        }
        return out;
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

    /** «Розчинник»: a crafted thing back into 30/60% of what it was made of. */
    @Nullable
    private static Plan dissolve(ServerPlayer p, ItemStack in, int rank, @Nullable RandomSource random) {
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
            float share = rank >= 2 ? 0.6f : 0.3f;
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
            p.displayClientMessage(Component.translatable("message.mod_template.circle.unknown"), true);
            return;
        }
        int cost = plan.cost();
        int count = AlchemistData.of(p).countTransmute();
        boolean free = Alchemy.rank(p, "great_transmuter") > 0 && count % 10 == 0;
        if (!free) {
            in.shrink(cost);
        }
        boolean bonus = grade >= 3 || AlchemyContent.carriesStone(p);
        for (int i = 0; i < plan.out().size(); i++) {
            ItemStack s = plan.out().get(i).copy();
            if (i == 0 && bonus && !s.is(AlchemyContent.PHILOSOPHERS_STONE) && s.getCount() < s.getMaxStackSize()) {
                s.grow(1);
            }
            give(p, s);
        }
        if (in.isEmpty()) {
            items.set(0, ItemStack.EMPTY);
        }
        ProfessionXp.award(p, Profession.ALCHEMIST, 4 + 2 * grade + Math.min(20, cost / 4));
        level.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.7f, 1.4f);
        if (level instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.END_ROD, worldPosition.getX() + 0.5, worldPosition.getY() + 0.3,
                worldPosition.getZ() + 0.5, 30, 0.3, 0.2, 0.3, 0.05);
        }
        p.displayClientMessage(Component.translatable(free ? "message.mod_template.circle.free" : "message.mod_template.circle.done",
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
