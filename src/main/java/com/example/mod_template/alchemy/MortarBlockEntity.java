package com.example.mod_template.alchemy;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.gather.DryingRackBlockEntity;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * The mortar and pestle. Lay a stack of gathered plants in it (mushrooms, moss, lilies, reeds, resin, bamboo) and grind
 * it in one go («Розтирання»: crush the herbs as each pulse closes on its mark). Higher-tier plants give more powder,
 * dried ones half as much again; the powder keeps the herbs' quality (a poor grind costs a step; a good one never raises it).
 */
public final class MortarBlockEntity extends StationBlockEntity {

    /** «Ступка й товкач»: more powder, percent a rank. */
    static final int BONUS = 10;
    public static final int PULSES = 8;

    public MortarBlockEntity(BlockPos pos, BlockState state) {
        super(AlchemyContent.MORTAR_BE, pos, state, 1);
    }

    @Override
    protected boolean accepts(ItemStack held) {
        return recipe(held) != null;
    }

    @Override
    protected boolean serverUse(ServerPlayer p, InteractionHand hand, ItemStack held) {
        ItemStack in = items.get(0);
        if (!held.isEmpty()) {
            if (recipe(held) == null) {
                if (!in.isEmpty() || AlchemyContent.isPowder(held.getItem())) {
                    p.displayClientMessage(Component.translatable("message.mod_template.mortar.not_herb"), true);
                    return true;
                }
                return false;
            }
            if (putInto(0, p, hand, held, 64)) {
                level.playSound(null, worldPosition, SoundEvents.GRASS_PLACE, SoundSource.BLOCKS, 0.7f, 1.2f);
            } else {
                p.displayClientMessage(Component.translatable("message.mod_template.mortar.full"), true);
            }
            return true;
        }
        if (in.isEmpty()) {
            return false;
        }
        if (p.isShiftKeyDown()) {
            give(p, in.copy());
            items.set(0, ItemStack.EMPTY);
            sync();
            return true;
        }
        if (!Alchemy.practises(p)) {
            com.example.mod_template.profession.Refuse.profession(p, "message.mod_template.alchemy.not_alchemist");
            return true;
        }
        StationRecipe recipe = recipe(in);
        if (recipe == null) {
            p.displayClientMessage(Component.translatable("message.mod_template.mortar.not_herb"), true);
            return true;
        }
        startGame(p, CraftGame.GRIND, PULSES, CraftGame.ease(Alchemy.level(p)), color(recipe));
        return true;
    }

    /** The {@code mod_template:mortar} recipe that takes this stack, null when it does not grind. */
    @Nullable
    public static StationRecipe recipe(ItemStack stack) {
        return StationRecipes.taking(StationRecipe.Kind.MORTAR, stack);
    }

    private static int color(StationRecipe recipe) {
        return recipe.numbers().rgb(AlchemyContent.powderColor(AlchemyContent.powderKind(recipe.result().getItem())));
    }

    /** How much powder a stack grinds into for a grade (before «Ступка й товкач»), as a fraction. */
    public static float powderFor(ItemStack in, int grade) {
        StationRecipe recipe = recipe(in);
        return recipe == null ? 0 : powderFor(recipe, in, grade);
    }

    static float powderFor(StationRecipe recipe, ItemStack in, int grade) {
        float n = in.getCount() * recipe.numbers().amount();
        if (DryingRackBlockEntity.isDried(in)) {
            n *= 1.5f;
        }
        return grade <= 0 ? n * 0.75f : n;
    }

    /** Experience for a grind: the recipe's a plant, ×0.6..1.2 by the grade; {@code roll} in [0, 1) decides the fraction. */
    public static int grindXp(int plants, float xpPerPlant, int grade, float roll) {
        // tenths, whole numbers: 8 × 1.6 must be the same 12.8 as eight times 1.6
        int tenths = plants * (Math.round(xpPerPlant * 10) * (6 + 2 * Math.max(0, Math.min(3, grade))) / 10);
        return tenths / 10 + (roll * 10 < tenths % 10 ? 1 : 0);
    }

    @Override
    protected void finish(ServerPlayer p, int grade) {
        ItemStack in = items.get(0);
        StationRecipe recipe = recipe(in);
        if (recipe == null) {
            return;
        }
        ItemStack made = recipe.result();
        float n = powderFor(recipe, in, grade) * (100 + BONUS * Alchemy.rank(p, "mortar_pestle")) / 100f;
        // Honest probabilistic rounding for any batch size (fixes 8x1 vs 1x8 split-batch exploit!).
        int count = (int) n + (p.getRandom().nextFloat() < n - (int) n ? 1 : 0);
        int inQ = HerbQuality.readFromStack(in).level();
        int quality = grade >= 2 ? inQ : Math.max(0, inQ - (grade == 0 ? 1 : (p.getRandom().nextBoolean() ? 1 : 0)));
        items.set(0, ItemStack.EMPTY);
        int left = count;
        while (left > 0) {
            ItemStack powder = made.copyWithCount(Math.min(made.getMaxStackSize(), left));
            left -= powder.getCount();
            if (quality != HerbQuality.STANDARD.level()) {
                HerbQuality.writeToStack(powder, HerbQuality.byLevel(quality));
            }
            give(p, powder);
        }
        // The same XP per plant however the stack is split: no cap and no rounding up, the fraction is a chance.
        ProfessionXp.award(p, Profession.ALCHEMIST, grindXp(in.getCount(), recipe.numbers().xp(), grade, p.getRandom().nextFloat()));
        com.example.mod_template.profession.Deed.GROUND.done(p, in.getCount());
        level.playSound(null, worldPosition, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.8f, 1.1f);
        if (level instanceof ServerLevel sl) {
            sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, made.copyWithCount(1)),
                worldPosition.getX() + 0.5, worldPosition.getY() + 0.4, worldPosition.getZ() + 0.5, 16, 0.15, 0.1, 0.15, 0.05);
        }
        if (count <= 0) {
            p.displayClientMessage(Component.translatable("message.mod_template.mortar.none").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        p.displayClientMessage(Component.translatable("message.mod_template.mortar.done", count,
            made.getHoverName()).withStyle(ChatFormatting.GREEN), true);
    }

    @Override
    public void clientTick() {
        if (inGame() && level.random.nextInt(3) == 0 && !items.get(0).isEmpty()) {
            level.addParticle(new ItemParticleOption(ParticleTypes.ITEM, items.get(0)), worldPosition.getX() + 0.5,
                worldPosition.getY() + 0.35, worldPosition.getZ() + 0.5, (level.random.nextFloat() - 0.5) * 0.1, 0.08,
                (level.random.nextFloat() - 0.5) * 0.1);
        }
    }
}
