package com.example.mod_template.client.jeweler;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.jeweler.Jewel;
import com.example.mod_template.net.JewelcraftPayloads;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import com.example.mod_template.unlock.Unlocks;
import java.util.List;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;

/** The jeweler's pieces on the client: their book, the list at the table, and their tooltips (stars, who makes them). */
public final class ClientJewelcraft {

    private ClientJewelcraft() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(JewelcraftPayloads.Book.TYPE,
            (payload, context) -> ForgingRecipes.JEWEL_CLIENT.loadJson(payload.recipes()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ForgingRecipes.JEWEL_CLIENT.loadJson(List.of()));
        ClientPlayNetworking.registerGlobalReceiver(JewelcraftPayloads.Open.TYPE,
            (payload, context) -> context.client().setScreen(new JewelcraftScreen(payload.pos())));
        ClientPlayNetworking.registerGlobalReceiver(JewelcraftPayloads.CutOpen.TYPE,
            (payload, context) -> context.client().setScreen(new CutChoiceScreen(payload)));
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (lines.isEmpty()) {
                return;
            }
            ForgingRecipe r = ForgingRecipes.JEWEL_CLIENT.forResult(stack.getItem());
            if (r == null) {
                return;
            }
            int at = 1;
            var data = stack.get(DataComponents.CUSTOM_DATA);
            int stars = data != null && data.copyTag().contains(Jewel.JEWELCRAFT) ? data.copyTag().getInt(Jewel.JEWELCRAFT) : 0;
            if (stars > 0) {
                CropQuality q = CropQuality.byLevel(stars);
                int pct = (int) Math.round(((Jewel.trinket(stack) ? Jewel.ringMultiplier(stars) : ForgeWork.multiplier(stars)) - 1) * 100);
                lines.add(at++, Component.translatable("tooltip.mod_template.jewelcraft.quality", "★".repeat(stars), "+" + pct + "%")
                    .withStyle(q.formatting()));
            }
            var player = Minecraft.getInstance().player;
            boolean open = player != null && Unlocks.effectiveLevel(player, Profession.JEWELER) >= r.level();
            lines.add(at, Component.translatable(open ? "tooltip.mod_template.jewelcraft.open" : "tooltip.mod_template.jewelcraft.locked",
                r.level()).withStyle(open ? ChatFormatting.DARK_GREEN : ChatFormatting.DARK_RED));
        });
    }
}
