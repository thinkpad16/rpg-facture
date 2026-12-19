package com.example.mod_template.cook;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.farmer.HarvestDiary;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import vectorwing.farmersdelight.common.block.entity.CookingPotBlockEntity;

/**
 * Farmer's Delight stations. Loaded only from their mixins, so only when Farmer's Delight is in the game.
 *
 * <p>The cooking pot cooks on its own; the meal gets stars only if the last player who opened the pot is a cook and
 * stands within {@value StationHand#REACH} blocks when it is done ({@link StationHand}). Meals of different stars do
 * not mix: the pot waits until the ready ones are taken out.
 */
public final class PotCooking {

    public static final int INPUT_SLOTS = 6;
    public static final int MEAL_SLOT = 6;

    @Nullable
    private static CookRules.Outcome lastOutcome;
    @Nullable
    private static ServerPlayer lastCook;

    private PotCooking() {
    }

    private static List<ItemStack> inputs(CookingPotBlockEntity pot) {
        List<ItemStack> list = new ArrayList<>(INPUT_SLOTS);
        for (int i = 0; i < INPUT_SLOTS; i++) {
            list.add(pot.getInventory().getStackInSlot(i));
        }
        return list;
    }

    /** The meal the pot is about to cook (or checks it can cook), with its stars. */
    public static ItemStack meal(BlockEntity be, ItemStack meal) {
        if (!(be instanceof CookingPotBlockEntity pot) || be.getLevel() == null || be.getLevel().isClientSide() || meal.isEmpty()) {
            return meal;
        }
        ServerPlayer cook = StationHand.cookAt(be);
        long seed = be.getBlockPos().asLong() * 31 + StationHand.batches(be) * 1_000_003L
            + (cook == null ? 0 : cook.getUUID().getLeastSignificantBits());
        CookRules.Outcome outcome = CookRules.dish(cook, inputs(pot), meal, CookRules.Station.POT, seed);
        lastOutcome = outcome;
        lastCook = cook;
        return outcome.applyTo(meal);
    }

    /** «Чистий казан» and «Похідна кухня»: extra cooking ticks this tick (0 or 1). */
    public static int extraCookTicks(BlockEntity be) {
        ServerPlayer cook = be.getLevel() == null || be.getLevel().isClientSide() ? null : StationHand.cookAt(be);
        if (cook == null) {
            return 0;
        }
        int pct = CookRules.at(CookRules.CLEAN_CAULDRON, CookRules.rank(cook, "clean_cauldron"))
            + CookRules.at(StationCooking.FIELD_KITCHEN_SPEED, CookRules.rank(cook, "field_kitchen"));
        return cook.getRandom().nextInt(100) < pct ? 1 : 0;
    }

    /** A meal is done: the cook is paid, «Великий казан» may add a portion. */
    public static void cooked(BlockEntity be) {
        CookRules.Outcome outcome = lastOutcome;
        ServerPlayer cook = lastCook;
        lastOutcome = null;
        lastCook = null;
        StationHand.madeBatch(be);
        if (!(be instanceof CookingPotBlockEntity pot) || outcome == null || cook == null) {
            return;
        }
        ItemStack stored = pot.getInventory().getStackInSlot(MEAL_SLOT);
        if (!stored.isEmpty() && stored.getCount() < stored.getMaxStackSize()
            && cook.getRandom().nextInt(100) < CookRules.at(CookRules.BIG_POT, CookRules.rank(cook, "big_pot"))) {
            stored.grow(1);
            be.setChanged();
        }
        if (outcome.bonus().masterpiece()) {
            HarvestDiary.of(cook).record(HarvestDiary.gameDay(cook.server), CookRules.MASTERPIECE_KEY);
        }
        if (outcome.complexity() >= 2) {
            CookRules.pay(cook, CookRules.key(stored.isEmpty() ? ItemStack.EMPTY : stored), outcome.complexity(), outcome.stars());
        }
    }

    /** The cutting board cuts what lies on it: the pieces keep its stars; a cook may get a portion more. */
    public static boolean cut(ItemStack stored, Player player, BooleanSupplier original) {
        if (player == null || player.level().isClientSide()) {
            return original.getAsBoolean();
        }
        boolean cook = CookRules.isCook(player);
        int extra = cook ? CookRules.at(CookRules.SHARP_BLADE, CookRules.rank((ServerPlayer) player, "sharp_blade")) : 0;
        boolean carry = CarryWork.begin(CropQuality.readFromStack(stored), CookBonus.read(stored), player, extra, 0);
        boolean done;
        int produced;
        try {
            done = original.getAsBoolean();
        } finally {
            produced = carry ? CarryWork.end() : 0;
        }
        if (done && cook && produced > 0 && CropQuality.isGraded(stored)) {
            CookRules.pay((ServerPlayer) player, CookRules.key(stored) + ":cut", 0, CropQuality.readFromStack(stored));
        }
        return done;
    }

    static RandomSource random() {
        return RandomSource.create();
    }
}
