package com.example.mod_template.cook;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.farmer.HarvestDiary;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * More stations of the pack, with no types of their mods in sight (the mixins hand over block entities and stacks):
 * the UbesDelight baking mat, the Frights Delight candy molds, the Eternal Starlight drying rack and the Vinery
 * barrel and apple press. Create machines are not hooked: what they make is not cooked by a cook.
 */
public final class ExtraStations {

    /** Ingredients on a baking mat when its first stage began (the stages replace them with their own items). */
    public static final AttachmentType<CompoundTag> MAT_INPUTS = AttachmentRegistry.create(
        ModTemplate.id("mat_inputs"), builder -> builder.persistent(CompoundTag.CODEC));
    /** {stars, bonus} of the syrup in a candy mold. */
    public static final AttachmentType<CompoundTag> MOLD = AttachmentRegistry.create(
        ModTemplate.id("mold_syrup"), builder -> builder.persistent(CompoundTag.CODEC));

    @Nullable
    private static ServerPlayer matCook;
    private static final ThreadLocal<List<ItemStack>> PRESS_INPUT = new ThreadLocal<>();
    private static final ThreadLocal<BlockEntity> PRESS = new ThreadLocal<>();

    private ExtraStations() {
    }

    public static void init() {
        // touching the class registers the attachments
    }

    // ---- UbesDelight baking mat ------------------------------------------------------------------------------------

    /** A player works the mat with a tool: remember the ingredients (once) and who works. */
    public static void matBegin(BlockEntity mat, @Nullable Player player, NonNullList<ItemStack> items) {
        matCook = player instanceof ServerPlayer sp ? sp : null;
        if (mat.getLevel() == null || mat.getLevel().isClientSide() || mat.getAttached(MAT_INPUTS) != null) {
            return;
        }
        ListTag list = new ListTag();
        for (ItemStack s : items) {
            if (!s.isEmpty() && CookRules.isRated(s)) {
                list.add(s.copyWithCount(1).save(mat.getLevel().registryAccess()));
            }
        }
        if (!list.isEmpty()) {
            CompoundTag t = new CompoundTag();
            t.put("items", list);
            mat.setAttached(MAT_INPUTS, t);
        }
    }

    public static void matEnd() {
        matCook = null;
    }

    /** Ingredients are added or taken off the mat: what was remembered no longer fits. */
    public static void matChanged(BlockEntity mat) {
        if (mat.getAttached(MAT_INPUTS) != null) {
            mat.removeAttached(MAT_INPUTS);
        }
    }

    /** The mat is done: its products get the stars of a dish of the remembered ingredients. */
    public static List<ItemStack> matResults(BlockEntity mat, List<ItemStack> results, NonNullList<ItemStack> now) {
        if (mat.getLevel() == null || mat.getLevel().isClientSide()) {
            return results;
        }
        List<ItemStack> inputs = new ArrayList<>();
        CompoundTag t = mat.getAttached(MAT_INPUTS);
        if (t != null) {
            for (Tag tag : t.getList("items", Tag.TAG_COMPOUND)) {
                ItemStack.parse(mat.getLevel().registryAccess(), tag).ifPresent(inputs::add);
            }
            mat.removeAttached(MAT_INPUTS);
        } else {
            for (ItemStack s : now) {
                inputs.add(s.copyWithCount(1));
            }
        }
        ServerPlayer cook = matCook;
        List<ItemStack> out = new ArrayList<>(results.size());
        boolean paid = false;
        for (ItemStack r : results) {
            if (r.isEmpty() || CropQuality.isGraded(r) || !CookRules.isRatedResult(r)) {
                out.add(r);
                continue;
            }
            long seed = mat.getBlockPos().asLong() * 31 + (cook == null ? 0 : CookRules.seed(cook, CookRules.key(r), 0));
            CookRules.Outcome outcome = CookRules.dish(cook, inputs, r, CookRules.Station.GRID, seed);
            out.add(outcome.applyTo(r));
            if (!paid && cook != null && outcome.complexity() >= 2) {
                paid = true;
                if (outcome.bonus().masterpiece()) {
                    HarvestDiary.of(cook).record(HarvestDiary.gameDay(cook.server), CookRules.MASTERPIECE_KEY);
                }
                CookRules.pay(cook, CookRules.key(r), outcome.complexity(), outcome.stars());
            }
        }
        return out;
    }

    // ---- Frights Delight candy molds -------------------------------------------------------------------------------

    /** A syrup went into the mold (or came out): the candy made of it carries its stars. */
    public static void moldFilled(BlockEntity mold, ItemStack syrup, boolean nowFilled) {
        if (!nowFilled || !CropQuality.isGraded(syrup)) {
            mold.removeAttached(MOLD);
            return;
        }
        CompoundTag t = new CompoundTag();
        t.putInt("stars", CropQuality.readFromStack(syrup).level());
        t.put("bonus", CookBonus.read(syrup).toTag());
        mold.setAttached(MOLD, t);
    }

    /** Starts carrying the stars of the syrup onto what comes out of a hardened mold; returns whether it began. */
    public static boolean moldCollect(@Nullable BlockEntity mold, Player player) {
        CompoundTag t = mold == null ? null : mold.getAttached(MOLD);
        if (t == null) {
            return false;
        }
        return CarryWork.begin(CropQuality.byLevel(t.getInt("stars")), CookBonus.fromTag(t.getCompound("bonus")), player, 0, 0);
    }

    // ---- Eternal Starlight drying rack -----------------------------------------------------------------------------

    /** The rack dried what hangs on it: the dried product keeps its stars. */
    public static ItemStack dried(BlockEntity rack, ItemStack output) {
        if (rack instanceof Container c && !c.getItem(0).isEmpty()) {
            return CookRules.carry(c.getItem(0), output);
        }
        return output;
    }

    // ---- Vinery ----------------------------------------------------------------------------------------------------

    /** A wine is made from these ingredients. */
    public static ItemStack wine(BlockEntity be, List<ItemStack> inputs, ItemStack result) {
        if (be.getLevel() == null || be.getLevel().isClientSide() || result.isEmpty()) {
            return result;
        }
        CookRules.Outcome outcome = StationCooking.outcome(be, inputs, result);
        StationCooking.done(be, outcome, result);
        return outcome.applyTo(result);
    }

    /** Whether the station may make this wine now: open to its owner, and never mixing stars in the output slot. */
    public static boolean wineAllowed(BlockEntity be, List<ItemStack> inputs, ItemStack result, ItemStack waiting) {
        if (be.getLevel() == null || result.isEmpty()) {
            return true;
        }
        if (!StationHand.mayCook(be, result)) {
            return false;
        }
        return waiting.isEmpty() || StationCooking.joins(waiting, StationCooking.outcome(be, inputs, result.copyWithCount(1)));
    }

    public static List<ItemStack> slots(Container c, int from, int toInclusive) {
        List<ItemStack> list = new ArrayList<>();
        for (int i = from; i <= toInclusive; i++) {
            list.add(c.getItem(i).copyWithCount(1));
        }
        return list;
    }

    /** The press takes its input out before it makes the product: keep it (and which press it is). */
    public static void pressTake(BlockEntity press, int slot) {
        PRESS.set(press);
        PRESS_INPUT.set(List.of(((Container) press).getItem(slot).copyWithCount(1)));
    }

    public static ItemStack pressMade(ItemStack result) {
        List<ItemStack> in = PRESS_INPUT.get();
        BlockEntity press = PRESS.get();
        PRESS_INPUT.remove();
        PRESS.remove();
        return in == null || press == null ? result : wine(press, in, result);
    }

    public static String key(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }
}
