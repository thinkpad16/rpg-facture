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
import net.minecraft.core.particles.ParticleTypes;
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
 * With «Еліксир Вічності», three potions of different effects become, once a day, an elixir whose three effects last
 * until death.
 */
public final class AlembicBlockEntity extends StationBlockEntity {

    public static final int DISTILL_TICKS = 160;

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
        if (!elixir(p) && !pair()) {
            // three potions that would make the Elixir, but today's is already made: say so instead of asking for a pair
            boolean spent = Alchemy.rank(p, "elixir_of_eternity") > 0 && firstEffects().size() == 3;
            p.displayClientMessage(Component.translatable(spent ? "message.mod_template.alembic.elixir_spent"
                : "message.mod_template.alembic.pair"), true);
            return true;
        }
        startGame(p, CraftGame.DISTILL, DISTILL_TICKS, CraftGame.ease(Alchemy.level(p)), color(items.get(0)));
        return true;
    }

    private static int color(ItemStack stack) {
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
            && !PotionGrade.has(a, PotionGrade.CONCENTRATE)
            && PotionGrade.read(a).level() >= PotionGrade.CLEAR.level()
            && !(a.getItem() instanceof PercentageHealItem heal && !heal.canConcentrate());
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
            if (pc == null || !pc.hasEffects()) {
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
        if (inGame() && level.random.nextInt(2) == 0) {
            level.addParticle(ParticleTypes.BUBBLE_POP, worldPosition.getX() + 0.5 + (level.random.nextFloat() - 0.5) * 0.2,
                worldPosition.getY() + 0.55, worldPosition.getZ() + 0.5 + (level.random.nextFloat() - 0.5) * 0.2, 0, 0.02, 0);
            if (level.random.nextInt(4) == 0) {
                level.addParticle(ParticleTypes.SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 0.95,
                    worldPosition.getZ() + 0.5, 0, 0.03, 0);
            }
        }
    }
}
