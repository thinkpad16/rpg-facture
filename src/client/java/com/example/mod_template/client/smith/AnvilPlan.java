package com.example.mod_template.client.smith;

import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import com.example.mod_template.unlock.Unlocks;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** One recipe search per layout, shared by the ghost items, inspection HUD and optional EMI guide. */
public final class AnvilPlan {
    private static final Map<ForgeAnvilBlockEntity, AnvilPlan> PLANS = new WeakHashMap<>();
    private final List<ForgingRecipe> book = ForgingRecipes.CLIENT.all();
    private final List<ItemStack> stacks;
    private final List<ForgingRecipe> ready;
    private final List<ForgingRecipe> started;

    private AnvilPlan(List<ItemStack> materials) {
        stacks = materials.stream().map(ItemStack::copy).toList();
        ready = ForgingRecipes.CLIENT.readyToForge(stacks);
        started = ready.isEmpty() ? ForgingRecipes.CLIENT.startedToForge(stacks) : List.of();
    }

    public static AnvilPlan of(ForgeAnvilBlockEntity anvil) {
        AnvilPlan plan = PLANS.get(anvil);
        if (plan == null || !plan.matches(anvil.materials())) {
            plan = new AnvilPlan(anvil.materials());
            PLANS.put(anvil, plan);
        }
        return plan;
    }

    private boolean matches(List<ItemStack> mats) {
        if (book != ForgingRecipes.CLIENT.all() || stacks.size() != mats.size()) {
            return false;
        }
        for (int i = 0; i < mats.size(); i++) {
            if (!ItemStack.matches(stacks.get(i), mats.get(i))) {
                return false;
            }
        }
        return true;
    }

    public List<ForgingRecipe> ready() {
        return ready;
    }

    @Nullable
    public ForgingRecipe suggestion() {
        var player = Minecraft.getInstance().player;
        for (ForgingRecipe recipe : started) {
            if (player == null || Unlocks.canForge(player, recipe.result())) {
                return recipe;
            }
        }
        return started.isEmpty() ? null : started.getFirst();
    }
}
