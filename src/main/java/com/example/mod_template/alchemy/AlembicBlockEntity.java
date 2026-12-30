package com.example.mod_template.alchemy;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.ledok.potions_ld.items.PercentageHealItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The alembic («Перегінний куб», opened by «Перегонка»). Two like potions distil into one concentrate: a level stronger
 * (a healing potion heals 60% more), from two clear or perfect potions only. The game is «Перегонка»: hold the heat inside the band while the drops fall.
 * From level {@link #BLEND_LEVEL} two different potions run together into one bottle with the effects of both, a blend.
 * With «Еліксир Вічності», three potions of different effects become, once a day, an elixir whose three effects last
 * until death.
 */
public final class AlembicBlockEntity extends StationBlockEntity {

    public static final int DISTILL_TICKS = 160;
    public static final int BLEND_LEVEL = 60;

    public AlembicBlockEntity(BlockPos pos, BlockState state) {
        super(AlchemyContent.ALEMBIC_BE, pos, state, 3);
    }

    public static boolean potion(ItemStack stack) {
        return stack.getItem() instanceof PotionItem || stack.getItem() instanceof PercentageHealItem;
    }

    @Override
    protected boolean accepts(ItemStack held) {
        return potion(held);
    }

    @Override
    protected boolean serverUse(ServerPlayer p, InteractionHand hand, ItemStack held) {
        if (!held.isEmpty()) {
            if (!potion(held)) {
                return false;
            }
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i).isEmpty()) {
                    putInto(i, p, hand, held, 1);
                    level.playSound(null, worldPosition, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.6f, 1.2f);
                    return true;
                }
            }
            p.displayClientMessage(Component.translatable("message.mod_template.alembic.full"), true);
            return true;
        }
        int last = -1;
        int count = 0;
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).isEmpty()) {
                last = i;
                count++;
            }
        }
        if (last < 0) {
            return false;
        }
        if (p.isShiftKeyDown()) {
            give(p, items.get(last).copy());
            items.set(last, ItemStack.EMPTY);
            sync();
            return true;
        }
        if (!p.getAbilities().instabuild && Alchemy.rank(p, "distillation") <= 0) {
            com.example.mod_template.profession.Refuse.talent(p, "message.mod_template.alembic.locked", com.example.mod_template.profession.Profession.ALCHEMIST, "distillation");
            return true;
        }
        if (!elixir(p) && !pair() && blends(items.get(0), items.get(1)) && items.get(2).isEmpty()) {
            if (Alchemy.level(p) < BLEND_LEVEL) {
                com.example.mod_template.profession.Refuse.level(p, "message.mod_template.alembic.blend_level", Profession.ALCHEMIST, BLEND_LEVEL);
                return true;
            }
        } else if (!elixir(p) && !pair()) {
            // three potions that would make the Elixir, but today's is already made: say so instead of asking for a pair
            boolean spent = Alchemy.rank(p, "elixir_of_eternity") > 0 && firstEffects().size() == 3;
            p.displayClientMessage(Component.translatable(spent ? "message.mod_template.alembic.elixir_spent"
                : "message.mod_template.alembic.pair"), true);
            return true;
        }
        begin(p, CraftGame.DISTILL, 0, DISTILL_TICKS, CraftGame.ease(Alchemy.level(p)));
        return true;
    }

    /** The colour of the potion that is distilled. */
    public static int color(ItemStack stack) {
        PotionContents pc = stack.get(DataComponents.POTION_CONTENTS);
        return pc != null ? pc.getColor() : 0xE04848;
    }

    /** The first two potions are alike and not yet a concentrate. */
    boolean pair() {
        return pair(items.get(0), items.get(1));
    }

    /**
     * Two like potions of a clear or perfect batch, not yet a concentrate (a plain or murky batch cannot be concentrated;
     * nor can a weapon oil, which is not drunk).
     */
    public static boolean pair(ItemStack a, ItemStack b) {
        return !a.isEmpty() && !(a.getItem() instanceof WeaponOil) && ItemStack.isSameItemSameComponents(a, b)
            && !PotionGrade.has(a, PotionGrade.CONCENTRATE) && !PotionGrade.has(a, PotionGrade.BLEND)
            && PotionGrade.read(a).level() >= PotionGrade.CLEAR.level()
            && !(a.getItem() instanceof PercentageHealItem heal && !heal.canConcentrate());
    }

    /** Two clear or perfect potions whose lasting effects are not the same: they can be run together into one bottle. */
    public static boolean blends(ItemStack a, ItemStack b) {
        if (!blendable(a) || !blendable(b)) {
            return false;
        }
        java.util.Set<Holder<MobEffect>> first = new java.util.HashSet<>();
        a.get(DataComponents.POTION_CONTENTS).getAllEffects().forEach(e -> first.add(e.getEffect()));
        java.util.Set<Holder<MobEffect>> second = new java.util.HashSet<>();
        b.get(DataComponents.POTION_CONTENTS).getAllEffects().forEach(e -> second.add(e.getEffect()));
        return !first.containsAll(second) && !second.containsAll(first);
    }

    private static boolean blendable(ItemStack s) {
        PotionContents pc = s.get(DataComponents.POTION_CONTENTS);
        if (!s.is(Items.POTION) || pc == null || !pc.hasEffects() || PotionGrade.has(s, PotionGrade.BLEND)
            || PotionGrade.read(s).level() < PotionGrade.CLEAR.level()) {
            return false;
        }
        for (MobEffectInstance e : pc.getAllEffects()) {
            if (e.getEffect().value().isInstantenous() || e.isInfiniteDuration()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Both potions in one bottle: every effect with its own time and level (of the same one the stronger, then the longer).
     * Nothing becomes stronger; the grade is the lower of the two, and a poor run loses some of it. A base both share stays.
     */
    public static ItemStack blend(ItemStack a, ItemStack b, int grade) {
        java.util.Map<Holder<MobEffect>, MobEffectInstance> all = new java.util.LinkedHashMap<>();
        for (ItemStack s : List.of(a, b)) {
            for (MobEffectInstance e : s.get(DataComponents.POTION_CONTENTS).getAllEffects()) {
                MobEffectInstance there = all.get(e.getEffect());
                if (there == null || e.getAmplifier() > there.getAmplifier()
                    || e.getAmplifier() == there.getAmplifier() && e.getDuration() > there.getDuration()) {
                    all.put(e.getEffect(), new MobEffectInstance(e));
                }
            }
        }
        int ca = color(a);
        int cb = color(b);
        int mixed = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            mixed |= ((ca >> shift & 255) + (cb >> shift & 255)) / 2 << shift;
        }
        ItemStack out = new ItemStack(Items.POTION);
        out.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(mixed), List.copyOf(all.values())));
        out.set(DataComponents.ITEM_NAME, Component.translatable("item.mod_template.blend", first(a), first(b)));
        out.set(DataComponents.RARITY, Rarity.RARE);
        out.set(DataComponents.MAX_STACK_SIZE, 16);
        PotionGrade.flag(out, PotionGrade.BLEND);
        int q = Math.min(PotionGrade.read(a).level(), PotionGrade.read(b).level());
        PotionGrade.write(out, PotionGrade.of(grade <= 1 ? q - 1 : q));
        var left = com.example.mod_template.alchemy.brew.BrewBase.in(a);
        var right = com.example.mod_template.alchemy.brew.BrewBase.in(b);
        if (left != null && right != null && left.base() == right.base()) {
            com.example.mod_template.alchemy.brew.BrewBase.write(out, left.grade() <= right.grade() ? left : right);
        }
        return out;
    }

    /** The name of a potion's first effect. */
    private static Component first(ItemStack potion) {
        return Component.translatable(potion.get(DataComponents.POTION_CONTENTS).getAllEffects().iterator().next().getDescriptionId());
    }

    /** Three potions of three different first effects, for an alchemist with «Еліксир Вічності» whose day has come. */
    boolean elixir(ServerPlayer p) {
        if (Alchemy.rank(p, "elixir_of_eternity") <= 0 || !AlchemistData.of(p).elixirReady(p.level().getDayTime() / 24000L)) {
            return false;
        }
        return firstEffects().size() == 3;
    }

    /** How long combat effects of the Elixir of Eternity last: 30 minutes. */
    public static final int ELIXIR_COMBAT_TICKS = 30 * 60 * 20;

    /** Duration an effect gets in the Elixir of Eternity: combat effects 30 minutes, utility effects until death. */
    static int eternityDuration(MobEffectInstance e) {
        return isCombat(e.getEffect()) ? ELIXIR_COMBAT_TICKS : MobEffectInstance.INFINITE_DURATION;
    }

    /** Strength, resistance, absorption, health boost, regeneration, haste, or any effect changing attack damage/speed, armour or max health. */
    static boolean isCombat(Holder<MobEffect> effect) {
        if (effect.is(MobEffects.DAMAGE_BOOST) || effect.is(MobEffects.DAMAGE_RESISTANCE) || effect.is(MobEffects.ABSORPTION)
            || effect.is(MobEffects.HEALTH_BOOST) || effect.is(MobEffects.REGENERATION) || effect.is(MobEffects.DIG_SPEED)) {
            return true;
        }
        boolean[] hit = {false};
        effect.value().createModifiers(0, (attribute, modifier) -> {
            if (attribute.is(Attributes.ATTACK_DAMAGE) || attribute.is(Attributes.ATTACK_SPEED) || attribute.is(Attributes.ARMOR)
                || attribute.is(Attributes.ARMOR_TOUGHNESS) || attribute.is(Attributes.MAX_HEALTH)) {
                hit[0] = true;
            }
        });
        return hit[0];
    }

    private List<MobEffectInstance> firstEffects() {
        List<MobEffectInstance> out = new ArrayList<>();
        List<Holder<MobEffect>> seen = new ArrayList<>();
        for (ItemStack s : items) {
            PotionContents pc = s.get(DataComponents.POTION_CONTENTS);
            if (pc == null || !pc.hasEffects() || PotionGrade.has(s, PotionGrade.BLEND)
                || s.getItem() instanceof com.example.mod_template.alchemy.formula.ElixirItem) { // an elixir works alone
                return List.of();
            }
            MobEffectInstance e = pc.getAllEffects().iterator().next();
            if (e.getEffect().value().isInstantenous() || seen.contains(e.getEffect())) {
                return List.of();
            }
            seen.add(e.getEffect());
            out.add(e);
        }
        return out;
    }

    @Override
    protected void finish(ServerPlayer p, int grade) {
        if (elixir(p)) {
            if (grade <= 0) {
                p.displayClientMessage(Component.translatable("message.mod_template.alembic.elixir_failed"), true);
                level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6f, 1f);
                return;
            }
            List<MobEffectInstance> effects = new ArrayList<>();
            for (MobEffectInstance e : firstEffects()) {
                effects.add(new MobEffectInstance(e.getEffect(), eternityDuration(e), e.getAmplifier()));
            }
            ItemStack elixir = new ItemStack(Items.POTION);
            elixir.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(0xFFD24A), effects));
            elixir.set(DataComponents.ITEM_NAME, Component.translatable("item.mod_template.elixir_of_eternity"));
            elixir.set(DataComponents.RARITY, Rarity.EPIC);
            elixir.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            int best = 0;
            for (int i = 0; i < 3; i++) {
                best = Math.max(best, Alchemy.levelOf(level, items.get(i)));
                items.set(i, ItemStack.EMPTY);
            }
            AlchemistData.of(p).takeElixirDay(p.level().getDayTime() / 24000L);
            com.example.mod_template.craft.MadeBy.sign(elixir, com.example.mod_template.craft.Maker.signature(p, com.example.mod_template.profession.Profession.ALCHEMIST));
            give(p, elixir);
            // as much as two brews of its best potion
            ProfessionXp.award(p, Profession.ALCHEMIST, 2 * Alchemy.brewXp(best, grade));
            com.example.mod_template.profession.Deed.DISTILLED.done(p);
            level.playSound(null, worldPosition, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 0.8f, 1.2f);
            p.displayClientMessage(Component.translatable("message.mod_template.alembic.elixir").withStyle(ChatFormatting.GOLD), true);
            return;
        }
        if (!pair() && blends(items.get(0), items.get(1))) {
            ItemStack out = blend(items.get(0), items.get(1), grade);
            int xp = Alchemy.brewXp(Alchemy.levelOf(level, items.get(0)), grade) + Alchemy.brewXp(Alchemy.levelOf(level, items.get(1)), grade);
            items.set(0, ItemStack.EMPTY);
            items.set(1, ItemStack.EMPTY);
            if (grade >= 3) {
                com.example.mod_template.craft.MadeBy.sign(out, com.example.mod_template.craft.Maker.signature(p, com.example.mod_template.profession.Profession.ALCHEMIST));
            }
            Component name = out.getHoverName();
            give(p, out);
            ProfessionXp.award(p, Profession.ALCHEMIST, Math.max(5 + 2 * grade, xp / 3));
            com.example.mod_template.profession.Deed.BLENDED.done(p);
            level.playSound(null, worldPosition, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.8f, 0.9f);
            p.displayClientMessage(Component.translatable("message.mod_template.alembic.blended", name).withStyle(ChatFormatting.LIGHT_PURPLE), true);
            return;
        }
        if (!pair()) {
            return;
        }
        ItemStack out = items.get(0).copyWithCount(1);
        int recipe = Alchemy.levelOf(level, out);
        items.set(0, ItemStack.EMPTY);
        items.set(1, ItemStack.EMPTY);
        if (!items.get(2).isEmpty()) {
            items.set(0, items.get(2));
            items.set(2, ItemStack.EMPTY);
        }
        concentrate(out, grade, p.getRandom());
        give(p, out);
        // half of what brewing the potion gives
        ProfessionXp.award(p, Profession.ALCHEMIST, Math.max(5 + 2 * grade, Alchemy.brewXp(recipe, grade) / 2));
        com.example.mod_template.profession.Deed.DISTILLED.done(p);
        level.playSound(null, worldPosition, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.8f, 1.1f);
        p.displayClientMessage(Component.translatable("message.mod_template.alembic.done", out.getHoverName())
            .withStyle(ChatFormatting.AQUA), true);
    }

    /**
     * Makes a potion a concentrate: a level stronger (never over one level above the recipe; healing: one tier up, it
     * heals with the next tier's base share, see {@link PercentageHealItem#baseHeal}, inside the same ×1.4 potency cap).
     * The grade
     * is the inputs' grade: the alembic never raises it, a poor run clouds it.
     */
    public static void concentrate(ItemStack out, int grade, net.minecraft.util.RandomSource random) {
        if (out.getItem() instanceof PercentageHealItem) {
            // no multiplier: baseHeal() reads the CONCENTRATE flag set below
        } else if (out.has(DataComponents.POTION_CONTENTS)) {
            Alchemy.rewrite(out, 1f, 1);
        } else {
            // another mod's drink (Loot n Explore): it gives its effects a level stronger when drunk
            Alchemy.raiseDrink(out);
        }
        PotionGrade.flag(out, PotionGrade.CONCENTRATE);
        int q = PotionGrade.read(out).level();
        if (grade <= 1) {
            q--;
        }
        PotionGrade.write(out, PotionGrade.of(q));
    }

    @Override
    public void clientTick() {
        super.clientTick();
        com.example.mod_template.alchemy.brew.StationEffects.alembic(this);
    }
}
