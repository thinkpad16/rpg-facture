package com.example.mod_template.smith;

import com.example.mod_template.registry.ModSounds;
import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.unlock.Unlocks;
import java.util.function.Consumer;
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

    public static final String KEY = "mod_template_forge_oil";
    private static final String LEGACY_KEY = "mod_template_oil";
    /** By grade 1..3: the chance a loss of durability is spared, and for how many losses the coat lasts. */
    private static final float[] SPARE = {0f, 0.2f, 0.35f, 0.5f};
    private static final int[] LASTS = {0, 150, 220, 300};

    private SmithOil() {
    }

    /** A piece the oil takes: an assembled unoiled forged blank, or a non-armor damageable piece (weapon, shield, tool). */
    public static boolean oilable(ItemStack stack) {
        if (ForgeWork.needsOil(stack)) {
            return true;
        }
        return !stack.isEmpty() && stack.isDamageableItem()
            && !(stack.getItem() instanceof net.minecraft.world.item.ArmorItem)
            && !ForgeWork.isBlank(stack) && !(stack.getItem() instanceof ForgeOilItem);
    }

    /** Why the oil does not take this piece (a language key). */
    static String refusal(ItemStack stack) {
        if (ForgeWork.needsSharpen(stack)) {
            return "message.mod_template.anvil.needs_sharpen";
        }
        return stack.getItem() instanceof net.minecraft.world.item.ArmorItem ? "message.mod_template.oil.armor"
            : "message.mod_template.oil.what";
    }

    /** Writes a protective forge oil durability coat (grade 1..3) onto a finished piece. */
    static void applyOilCoat(ItemStack piece, int grade) {
        int g = Math.max(1, Math.min(3, grade));
        CompoundTag c = new CompoundTag();
        c.putInt("grade", g);
        c.putInt("left", LASTS[g]);
        CustomData.update(DataComponents.CUSTOM_DATA, piece, t -> t.put(KEY, c));
    }

    /** Starts the in-world oiling game for this piece, replacing it via {@code setter} when finalizing a forged blank. */
    public static void start(ServerPlayer p, BlockPos pos, InteractionHand oilHand, Supplier<ItemStack> piece, Consumer<ItemStack> setter) {
        ItemStack target = piece.get();
        boolean mandatory = ForgeWork.needsOil(target);
        if (!mandatory && !SmithWorld.practises(p)) {
            com.example.mod_template.profession.Refuse.profession(p, "message.mod_template.oil.not_smith");
            return;
        }
        if (!oilable(target)) {
            p.displayClientMessage(Component.translatable(refusal(target)), true);
            return;
        }
        var targetItem = ForgeWork.targetItem(target);
        ForgingRecipe rec = ForgingRecipes.SERVER.forResult(targetItem);
        int tier = rec != null ? rec.tier() : 2;
        int comp = rec != null ? ForgeWork.complexityOf(rec).level() : 2;
        float matDiff = ForgeWork.materialDifficulty(target);
        int zones = Math.max(3, Math.min(6, 2 + Math.max(1, tier - 2)
            + (comp >= 3 && tier >= 4 ? 1 : 0) + (matDiff >= 0.70f ? 1 : 0)));
        float baseEase = CraftGame.ease(Unlocks.effectiveLevel(p, Profession.BLACKSMITH));
        float tierPenalty = tier >= 5 ? 0.14f : tier == 4 ? 0.09f : tier == 3 ? 0.04f : 0f;
        float matPenalty = 0.14f * matDiff;
        int[] token = new int[1];
        token[0] = CraftGame.start(p, pos, CraftGame.OIL, zones, Math.max(-0.20f, baseEase - tierPenalty - matPenalty),
            BuiltInRegistries.ITEM.getId(targetItem), new CraftGame.Host() {
                @Override
                public void played(ServerPlayer sp, int grade) {
                    oiled(sp, oilHand, piece.get(), setter, grade);
                }

                @Override
                public boolean waiting(int t) {
                    if (p.isRemoved()) {
                        return false;
                    }
                    ItemStack now = piece.get();
                    return t == token[0] && oilable(now) && ForgeWork.targetItem(now) == targetItem
                        && p.getItemInHand(oilHand).getItem() instanceof ForgeOilItem;
                }
            });
        p.level().playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.65f, 1.1f);
    }

    /** Convenience overload for legacy callers updating a finished stack in place. */
    static void oiled(ServerPlayer p, InteractionHand oilHand, ItemStack piece, int grade) {
        oiled(p, oilHand, piece, s -> {}, grade);
    }

    /** The game is over: finalizes an unoiled forged blank into the finished gear, or refreshes a finished piece's coat. */
    static void oiled(ServerPlayer p, InteractionHand oilHand, ItemStack piece, Consumer<ItemStack> setter, int grade) {
        if (!p.getAbilities().instabuild) {
            p.getItemInHand(oilHand).shrink(1);
        }
        if (grade <= 0) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 0.55f, 0.72f);
            p.displayClientMessage(Component.translatable("message.mod_template.oil.patchy").withStyle(ChatFormatting.RED), true);
            ProfessionXp.award(p, Profession.BLACKSMITH, 1);
            return;
        }
        if (ForgeWork.needsOil(piece)) {
            int t = Math.max(2, ForgeWork.tier(piece));
            ItemStack finished = ForgeWork.finalizePiece(piece, grade, p.level().registryAccess());
            setter.accept(finished);
            if (SmithWorld.practises(p)) {
                ProfessionXp.award(p, Profession.BLACKSMITH, (120 + 70 * grade) * t / 2);
            }
            p.level().playSound(null, p.blockPosition(), ModSounds.FORGE_OIL, SoundSource.PLAYERS, 0.45f, 1.2f);
            p.level().playSound(null, p.blockPosition(), ModSounds.FORGE_DONE, SoundSource.PLAYERS, 0.72f, 1.12f);
            p.level().playSound(null, p.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.36f, 1.48f);
            p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.16f, 1.92f);
            p.serverLevel().sendParticles(ParticleTypes.WAX_ON, p.getX(), p.getY() + 1.1, p.getZ(), 10 + 4 * grade, 0.35, 0.25, 0.35, 0.4);
            p.serverLevel().sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1.1, p.getZ(), 10, 0.30, 0.20, 0.30, 0.03);
            int stars = com.example.mod_template.farmer.CropQuality.readFromStack(finished).level();
            p.displayClientMessage(Component.translatable(
                stars > 0 ? "message.mod_template.oil.finalized" : "message.mod_template.oil.finalized_rough",
                finished.getHoverName(), stars).withStyle(ChatFormatting.GOLD), true);
            ForgeWork.broadcastLegendary(p, finished);
            return;
        }
        applyOilCoat(piece, grade);
        p.inventoryMenu.broadcastChanges();
        ProfessionXp.award(p, Profession.BLACKSMITH, 120 + 60 * grade);
        com.example.mod_template.profession.Deed.OILED.done(p);
        p.level().playSound(null, p.blockPosition(), ModSounds.FORGE_OIL, SoundSource.PLAYERS, 0.45f, 1.15f + 0.08f * grade);
        p.level().playSound(null, p.blockPosition(), SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.PLAYERS, 0.28f, 1.08f + 0.06f * grade);
        p.serverLevel().sendParticles(ParticleTypes.WAX_ON, p.getX(), p.getY() + 1.1, p.getZ(), 6 + 4 * grade, 0.3, 0.2, 0.3, 0.4);
        p.displayClientMessage(Component.translatable("message.mod_template.oil.done", Math.round(SPARE[grade] * 100), LASTS[grade])
            .withStyle(ChatFormatting.GOLD), true);
        if (!ForgeWork.finishedBySharpening(piece) && ForgeWork.finishStage(piece, grade) > 0f) {
            p.level().playSound(null, p.blockPosition(), ModSounds.FORGE_DONE, SoundSource.PLAYERS, 0.55f, 1.18f);
            p.level().playSound(null, p.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.32f, 1.46f);
            p.displayClientMessage(Component.translatable("message.mod_template.stage.oiled", grade).withStyle(ChatFormatting.GOLD), false);
        }
    }

    @org.jetbrains.annotations.Nullable
    private static CompoundTag readTag(ItemStack stack) {
        CustomData d = stack.get(DataComponents.CUSTOM_DATA);
        if (d == null || d.isEmpty()) {
            return null;
        }
        CompoundTag root = d.copyTag();
        if (root.contains(KEY)) {
            return root.getCompound(KEY);
        }
        if (root.contains(LEGACY_KEY)) {
            CompoundTag leg = root.getCompound(LEGACY_KEY);
            if (leg.contains("left") && !leg.contains("hits")) {
                return leg;
            }
        }
        return null;
    }

    /** The coat on a piece: its grade (0 none) and how many losses it still spares. */
    public static int grade(ItemStack stack) {
        CompoundTag c = readTag(stack);
        return c == null ? 0 : c.getInt("grade");
    }

    public static int left(ItemStack stack) {
        CompoundTag c = readTag(stack);
        return c == null ? 0 : c.getInt("left");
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
            String activeKey = t.contains(KEY) ? KEY : LEGACY_KEY;
            CompoundTag c = t.getCompound(activeKey);
            int left = c.getInt("left") - 1;
            if (left <= 0) {
                t.remove(activeKey);
            } else {
                c.putInt("left", left);
                t.put(KEY, c);
                if (!KEY.equals(activeKey)) {
                    t.remove(LEGACY_KEY);
                }
            }
        });
        return java.util.concurrent.ThreadLocalRandom.current().nextFloat() < SPARE[Math.min(3, g)] ? 0 : amount;
    }
}
