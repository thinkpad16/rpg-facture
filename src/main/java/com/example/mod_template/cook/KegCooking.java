package com.example.mod_template.cook;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.farmer.CropQuality;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import umpaz.brewinandchewin.common.block.entity.KegBlockEntity;
import umpaz.brewinandchewin.common.crafting.KegPouringRecipe;
import umpaz.brewinandchewin.common.utility.AbstractedFluidStack;

/**
 * Brewin' and Chewin' keg. Slots 0–3 are what ferments; a drink ferments into the keg's fluid and is poured out later,
 * so the stars of the brew are kept on the keg with the fluid they belong to, and every mug poured from that fluid
 * gets them. Loaded only from the keg mixin, so only when Brewin' and Chewin' is in the game.
 */
public final class KegCooking {

    private static final int INPUT_SLOTS = 4;

    /** {fluid: id, stars: n, bonus: {...}} of the brew in the keg. */
    public static final AttachmentType<CompoundTag> BREW = AttachmentRegistry.create(
        ModTemplate.id("keg_brew"), builder -> builder.persistent(CompoundTag.CODEC));

    private KegCooking() {
    }

    public static void init() {
        // touching the class registers the attachment
    }

    private static List<ItemStack> inputs(KegBlockEntity keg) {
        List<ItemStack> list = new ArrayList<>(INPUT_SLOTS);
        for (int i = 0; i < INPUT_SLOTS; i++) {
            list.add(keg.getInventory().getStackInSlot(i).copyWithCount(1));
        }
        return list;
    }

    private static String fluidId(AbstractedFluidStack fluid) {
        return BuiltInRegistries.FLUID.getKey(fluid.fluid()).toString();
    }

    /** A brew finished as fluid: remember its stars with the fluid. */
    public static void brewed(BlockEntity be, AbstractedFluidStack fluid) {
        if (!(be instanceof KegBlockEntity keg) || be.getLevel() == null || be.getLevel().isClientSide()) {
            return;
        }
        ItemStack drink = drinkOf(be, fluid);
        CookRules.Outcome outcome = StationCooking.outcome(be, inputs(keg), drink);
        StationCooking.done(be, outcome, drink);
        if (outcome.stars() == CropQuality.NONE && outcome.bonus().isEmpty()) {
            be.removeAttached(BREW);
            return;
        }
        CompoundTag t = new CompoundTag();
        t.putString("fluid", fluidId(fluid));
        t.putInt("stars", outcome.stars().level());
        t.put("bonus", outcome.bonus().toTag());
        t.putString("cook", outcome.cook());
        be.setAttached(BREW, t);
    }

    /** A brew finished as an item (cheese and the like): it gets its stars right away. */
    public static ItemStack brewedItem(BlockEntity be, ItemStack item) {
        if (!(be instanceof KegBlockEntity keg) || be.getLevel() == null || be.getLevel().isClientSide() || item.isEmpty()) {
            return item;
        }
        CookRules.Outcome outcome = StationCooking.outcome(be, inputs(keg), item);
        StationCooking.done(be, outcome, item);
        return outcome.applyTo(item);
    }

    /** Whether an item brew may join what waits in the output slot (stars never mix). */
    public static boolean itemJoins(BlockEntity be, ItemStack result, ItemStack waiting) {
        if (!(be instanceof KegBlockEntity keg) || waiting.isEmpty() || result.isEmpty()) {
            return true;
        }
        return StationCooking.joins(waiting, StationCooking.outcome(be, inputs(keg), result));
    }

    /** A mug poured: the stars of the brew, if it is still the same fluid. */
    public static ItemStack poured(BlockEntity be, ItemStack drink) {
        if (!(be instanceof KegBlockEntity keg) || drink.isEmpty()) {
            return drink;
        }
        CompoundTag t = be.getAttached(BREW);
        if (t == null || keg.getFluidTank().isEmpty() || !t.getString("fluid").equals(fluidId(keg.getFluidTank().getAbstractedFluid()))) {
            return drink;
        }
        return new CookRules.Outcome(CropQuality.byLevel(t.getInt("stars")), CookBonus.fromTag(t.getCompound("bonus")), 2, t.getString("cook"))
            .applyTo(drink); // a legendary brew: every mug awaits its seal
    }

    /** The keg is empty or holds another fluid now: the stars of the old brew are gone. */
    public static void settle(BlockEntity be) {
        if (!(be instanceof KegBlockEntity keg)) {
            return;
        }
        CompoundTag t = be.getAttached(BREW);
        if (t != null && (keg.getFluidTank().isEmpty()
            || !t.getString("fluid").equals(fluidId(keg.getFluidTank().getAbstractedFluid())))) {
            be.removeAttached(BREW);
        }
    }

    /** What a mug of this fluid is: the drink a pouring recipe makes of it. */
    /** Whether the keg may brew this: the drink it makes is open to the cook who last opened the keg. */
    public static boolean mayBrew(BlockEntity be, umpaz.brewinandchewin.common.crafting.KegFermentingRecipe recipe) {
        if (be.getLevel() == null) {
            return true;
        }
        ItemStack drink = recipe.getResult().right().orElse(ItemStack.EMPTY);
        if (drink.isEmpty() && recipe.getResult().left().isPresent()) {
            drink = drinkOf(be, recipe.getResult().left().get());
        }
        return StationHand.mayCook(be, drink);
    }

    private static ItemStack drinkOf(BlockEntity be, AbstractedFluidStack fluid) {
        for (RecipeHolder<?> h : be.getLevel().getRecipeManager().getRecipes()) {
            if (h.value() instanceof KegPouringRecipe r && r.getRawFluid().fluid() == fluid.fluid() && !r.getOutput().isEmpty()) {
                return r.getOutput().copyWithCount(1);
            }
        }
        return ItemStack.EMPTY;
    }

    @Nullable
    public static CompoundTag brew(BlockEntity be) {
        return be.getAttached(BREW);
    }
}
