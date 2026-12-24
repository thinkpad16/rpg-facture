package com.example.mod_template.client.compat.emi;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.world.item.ItemStack;

/** Opens EMI on how a thing is made; called only where EMI is loaded. */
public final class EmiOpen {

    private EmiOpen() {
    }

    public static void recipes(ItemStack stack) {
        EmiApi.displayRecipes(EmiStack.of(stack));
    }
}
