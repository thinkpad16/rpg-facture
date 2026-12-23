package com.example.mod_template.alchemy;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.gather.DryingRackBlockEntity;
import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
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

/**
 * The mortar and pestle. Lay a stack of gathered plants in it (mushrooms, moss, lilies, reeds, resin, bamboo) and grind
 * it in one go («Розтирання»: crush the herbs as each pulse closes on its mark). Higher-tier plants give more powder,
 * dried ones half as much again; the powder keeps the herbs' quality (a poor grind costs a step; a good one never raises it).
 */
public final class MortarBlockEntity extends StationBlockEntity {

    /** Powder per plant by tier. */
    static final float[] YIELD = {0.5f, 1f, 2f, 3f};
    public static final int PULSES = 8;

    public MortarBlockEntity(BlockPos pos, BlockState state) {
        super(AlchemyContent.MORTAR_BE, pos, state, 1);
    }

    @Override
    protected boolean accepts(ItemStack held) {
        return Alchemy.grindKind(held) != null;
    }

    @Override
    protected boolean serverUse(ServerPlayer p, InteractionHand hand, ItemStack held) {
        ItemStack in = items.get(0);
        if (!held.isEmpty()) {
            if (Alchemy.grindKind(held) == null) {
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
            p.displayClientMessage(Component.translatable("message.mod_template.alchemy.not_alchemist"), true);
            return true;
        }
        GatherKind kind = Alchemy.grindKind(in);
        startGame(p, CraftGame.GRIND, PULSES, CraftGame.ease(Alchemy.level(p)), AlchemyContent.powderColor(kind));
        return true;
    }

    /** How much powder a stack grinds into for a grade (before «Ступка й товкач»), as a fraction. */
    public static float powderFor(ItemStack in, int grade) {
        float n = in.getCount() * YIELD[Math.min(3, Alchemy.grindTier(in))];
        if (DryingRackBlockEntity.isDried(in)) {
            n *= 1.5f;
        }
        return grade <= 0 ? n * 0.75f : n;
    }

    @Override
    protected void finish(ServerPlayer p, int grade) {
        ItemStack in = items.get(0);
        GatherKind kind = Alchemy.grindKind(in);
        if (kind == null) {
            return;
        }
        float n = powderFor(in, grade);
        // Honest probabilistic rounding for any batch size (fixes 8x1 vs 1x8 split-batch exploit!).
        int count = (int) n + (p.getRandom().nextFloat() < n - (int) n ? 1 : 0);
        int mortarBonus = Alchemy.rank(p, "mortar_pestle");
        if (mortarBonus > 0 && (in.getCount() >= 2 || n >= 1.0f)) {
            count += mortarBonus;
        }
        int inQ = HerbQuality.readFromStack(in).level();
        int quality = grade >= 2 ? inQ : Math.max(0, inQ - (grade == 0 ? 1 : (p.getRandom().nextBoolean() ? 1 : 0)));
        items.set(0, ItemStack.EMPTY);
        int left = count;
        while (left > 0) {
            ItemStack powder = new ItemStack(AlchemyContent.powder(kind), Math.min(64, left));
            left -= powder.getCount();
            if (quality != HerbQuality.STANDARD.level()) {
                HerbQuality.writeToStack(powder, HerbQuality.byLevel(quality));
            }
            give(p, powder);
        }
        // Linear XP per ground plant so batching 8 and grinding 8x1 award equal XP (no split-stack exploit).
        int grindXp = Math.min(48, Math.max(1, Math.round(in.getCount() * (1.2f + 0.4f * grade))));
        ProfessionXp.award(p, Profession.ALCHEMIST, grindXp);
        level.playSound(null, worldPosition, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.8f, 1.1f);
        if (level instanceof ServerLevel sl) {
            sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(AlchemyContent.powder(kind))),
                worldPosition.getX() + 0.5, worldPosition.getY() + 0.4, worldPosition.getZ() + 0.5, 16, 0.15, 0.1, 0.15, 0.05);
        }
        p.displayClientMessage(Component.translatable("message.mod_template.mortar.done", count,
            AlchemyContent.powder(kind).getDescription()).withStyle(ChatFormatting.GREEN), true);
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
