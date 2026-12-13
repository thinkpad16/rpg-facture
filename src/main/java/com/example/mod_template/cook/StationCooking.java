package com.example.mod_template.cook;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.farmer.HarvestDiary;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Stations of other mods that cook on their own once filled (kettles, kegs): the result gets stars only when the last
 * player who opened the station is a cook and stands within {@value StationHand#REACH} blocks ({@link StationHand}).
 * The same batch always gives the same result, so checking it before cooking and cooking it agree.
 */
public final class StationCooking {

    private StationCooking() {
    }

    /** The outcome of the batch the station is about to make from these inputs. */
    public static CookRules.Outcome outcome(BlockEntity be, List<ItemStack> inputs, ItemStack result) {
        if (be.getLevel() == null || be.getLevel().isClientSide() || result.isEmpty()) {
            return CookRules.Outcome.PLAIN;
        }
        ServerPlayer cook = StationHand.cookAt(be);
        long seed = be.getBlockPos().asLong() * 31 + StationHand.batches(be) * 1_000_003L
            + (cook == null ? 0 : cook.getUUID().getLeastSignificantBits());
        return CookRules.dish(cook, inputs, result, CookRules.Station.POT, seed);
    }

    /** Whether a finished result may join what already waits in the output slot (stars never mix). */
    public static boolean joins(ItemStack waiting, CookRules.Outcome next) {
        if (waiting.isEmpty()) {
            return true;
        }
        ItemStack plain = waiting.copyWithCount(1);
        CropQuality.writeToStack(plain, CropQuality.NONE);
        CookBonus.write(plain, CookBonus.NONE);
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, plain,
            tag -> tag.remove(CookSeal.PENDING_KEY));
        return ItemStack.isSameItemSameComponents(next.applyTo(plain), waiting);
    }

    /** A batch is done: the next one is a new batch, the cook is paid. */
    public static void done(BlockEntity be, CookRules.Outcome outcome, ItemStack result) {
        ServerPlayer cook = be.getLevel() == null || be.getLevel().isClientSide() ? null : StationHand.cookAt(be);
        StationHand.madeBatch(be);
        if (cook == null) {
            return;
        }
        if (outcome.bonus().masterpiece()) {
            HarvestDiary.of(cook).record(HarvestDiary.gameDay(cook.server), CookRules.MASTERPIECE_KEY);
        }
        if (outcome.complexity() >= 2) {
            CookRules.pay(cook, CookRules.key(result), outcome.complexity(), outcome.stars());
        }
    }
}
