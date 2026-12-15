package com.example.mod_template.smith;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.unlock.Unlocks;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * «Змащування»: the smith rubs a finished piece with forge oil, in a little game (the piece's own picture, dull and dry,
 * wiped glossy with an oiled rag). The coat keeps the metal from wearing: for a number of uses each loss of durability
 * has a chance to be spared. Played from the hand (oil in one hand, the piece in the other) or on the anvil.
 */
public final class SmithOil {

    public static final String KEY = "mod_template_oil";
    /** By grade 1..3: the chance a loss of durability is spared, and for how many losses the coat lasts. */
    private static final float[] SPARE = {0f, 0.2f, 0.35f, 0.5f};
    private static final int[] LASTS = {0, 150, 220, 300};

    private SmithOil() {
    }

    /** A piece the oil takes: anything that wears (a weapon, armour, a tool), not a blank. */
    public static boolean oilable(ItemStack stack) {
        return !stack.isEmpty() && stack.isDamageableItem() && !ForgeWork.isBlank(stack) && !(stack.getItem() instanceof ForgeOilItem);
    }

    /** Starts the game for this piece, the oil in {@code oilHand}; {@code piece} finds the piece again when it ends. */
    public static void start(ServerPlayer p, BlockPos pos, InteractionHand oilHand, Supplier<ItemStack> piece) {
        if (!SmithWorld.practises(p)) {
            p.displayClientMessage(Component.translatable("message.mod_template.oil.not_smith"), true);
            return;
        }
        ItemStack target = piece.get();
        if (!oilable(target)) {
            p.displayClientMessage(Component.translatable("message.mod_template.oil.what"), true);
            return;
        }
        int[] token = new int[1];
        token[0] = CraftGame.start(p, pos, CraftGame.OIL, 4, CraftGame.ease(Unlocks.effectiveLevel(p, Profession.BLACKSMITH)),
            BuiltInRegistries.ITEM.getId(target.getItem()), new CraftGame.Host() {
                @Override
                public void played(ServerPlayer sp, int grade) {
                    oiled(sp, oilHand, piece.get(), grade);
                }

                @Override
                public boolean waiting(int t) {
                    ItemStack now = piece.get();
                    return t == token[0] && oilable(now) && now.getItem() == target.getItem()
                        && p.getItemInHand(oilHand).getItem() instanceof ForgeOilItem;
                }
            });
        p.level().playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.7f, 1.1f);
    }

    /** The game is over: the coat by its grade, the oil spent either way. */
    static void oiled(ServerPlayer p, InteractionHand oilHand, ItemStack piece, int grade) {
        if (!p.getAbilities().instabuild) {
            p.getItemInHand(oilHand).shrink(1);
        }
        if (grade <= 0) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.PLAYERS, 0.8f, 0.7f);
            p.displayClientMessage(Component.translatable("message.mod_template.oil.patchy").withStyle(ChatFormatting.RED), true);
            ProfessionXp.award(p, Profession.BLACKSMITH, 1);
            return;
        }
        CompoundTag c = new CompoundTag();
        c.putInt("grade", grade);
        c.putInt("left", LASTS[grade]);
        CustomData.update(DataComponents.CUSTOM_DATA, piece, t -> t.put(KEY, c));
        ProfessionXp.award(p, Profession.BLACKSMITH, 2 + 2 * grade);
        p.level().playSound(null, p.blockPosition(), SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.PLAYERS, 0.9f, 1.3f + 0.1f * grade);
        p.serverLevel().sendParticles(ParticleTypes.WAX_ON, p.getX(), p.getY() + 1.1, p.getZ(), 6 + 4 * grade, 0.3, 0.2, 0.3, 0.4);
        p.displayClientMessage(Component.translatable("message.mod_template.oil.done", Math.round(SPARE[grade] * 100), LASTS[grade])
            .withStyle(ChatFormatting.GOLD), true);
        if (!ForgeWork.finishedBySharpening(piece) && ForgeWork.finishStage(piece, grade) > 0f) {
            // the first coat on new armour: the last third of its stars is set
            p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5f, 1.6f);
            p.displayClientMessage(Component.translatable("message.mod_template.stage.oiled", grade).withStyle(ChatFormatting.GOLD), false);
        }
    }

    /** The coat on a piece: its grade (0 none) and how many losses it still spares. */
    public static int grade(ItemStack stack) {
        CustomData d = stack.get(DataComponents.CUSTOM_DATA);
        return d == null ? 0 : d.copyTag().getCompound(KEY).getInt("grade");
    }

    public static int left(ItemStack stack) {
        CustomData d = stack.get(DataComponents.CUSTOM_DATA);
        return d == null ? 0 : d.copyTag().getCompound(KEY).getInt("left");
    }

    public static float spare(int grade) {
        return SPARE[Math.max(0, Math.min(3, grade))];
    }

    /** A loss of durability on an oiled piece: the coat wears by one, and by its chance spares the metal. */
    static int wear(ItemStack stack, int amount) {
        if (amount <= 0) {
            return amount;
        }
        int g = grade(stack);
        if (g <= 0) {
            return amount;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> {
            CompoundTag c = t.getCompound(KEY);
            int left = c.getInt("left") - 1;
            if (left <= 0) {
                t.remove(KEY);
            } else {
                c.putInt("left", left);
                t.put(KEY, c);
            }
        });
        return java.util.concurrent.ThreadLocalRandom.current().nextFloat() < SPARE[Math.min(3, g)] ? 0 : amount;
    }
}
