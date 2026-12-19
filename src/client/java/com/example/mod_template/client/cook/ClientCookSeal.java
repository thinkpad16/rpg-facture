package com.example.mod_template.client.cook;

import com.example.mod_template.cook.CookSeal;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** The client side of the cook's Seal of Legend: it waits for no menu to be open, then plays the seal's screen. */
public final class ClientCookSeal {

    @Nullable
    private static CookSeal.Start waiting;

    private ClientCookSeal() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(CookSeal.Start.TYPE, (payload, context) -> {
            waiting = payload;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.screen != null) {
                mc.player.displayClientMessage(Component.translatable("message.mod_template.cook.legend.waiting")
                    .withStyle(ChatFormatting.GOLD), true);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (waiting != null && mc.player != null && mc.screen == null) {
                CookSeal.Start start = waiting;
                waiting = null;
                mc.setScreen(new CookSealScreen(start));
            }
        });
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (!lines.isEmpty() && CookSeal.isPending(stack)) {
                lines.add(1, Component.translatable("tooltip.mod_template.cook.legend_pending").withStyle(ChatFormatting.GOLD));
            }
            if (!lines.isEmpty() && com.example.mod_template.cook.FloraFareStars.isTransformed(stack)) {
                lines.add(Math.min(2, lines.size()), Component.translatable("tooltip.mod_template.cook.transformed").withStyle(ChatFormatting.GRAY));
            }
        });
    }
}
