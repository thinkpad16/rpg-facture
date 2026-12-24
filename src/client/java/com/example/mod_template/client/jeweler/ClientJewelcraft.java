package com.example.mod_template.client.jeweler;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.jeweler.Jewel;
import com.example.mod_template.jeweler.GemBudget;
import com.example.mod_template.jeweler.GemLedger;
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
        ItemTooltipCallback.EVENT.register(ClientJewelcraft::offenseLine);
        ItemTooltipCallback.EVENT.register(ClientJewelcraft::socketLine);
        ClientPlayNetworking.registerGlobalReceiver(JewelcraftPayloads.Book.TYPE,
            (payload, context) -> {
                ForgingRecipes.JEWEL_CLIENT.loadJson(payload.recipes());
                if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("emi")) {
                    com.example.mod_template.client.compat.emi.EmiUnlocks.reload();
                }
            });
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

    /** A piece's sockets told apart: with a gem, open, and those a jeweler may still add (by this player's own talent). */
    private static void socketLine(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.Item.TooltipContext context,
                                   net.minecraft.world.item.TooltipFlag flag, List<Component> lines) {
        if (lines.isEmpty() || !com.example.mod_template.jeweler.GemLink.on()) {
            return;
        }
        int have = com.example.mod_template.jeweler.GemLink.sockets(stack);
        if (have <= 0 && (Jewel.stars(stack) <= 0 || !Jewel.gear(stack))) {
            return; // not a crafted piece: nothing to say about its sockets
        }
        int filled = com.example.mod_template.jeweler.GemLink.filled(stack);
        var line = Component.translatable("tooltip.mod_template.jewel.sockets", filled, have - filled);
        int more = Jewel.maxSockets(stack, com.example.mod_template.client.profession.ProfessionProgress
            .learnedRank(Profession.JEWELER, "recharge")) - have;
        if (more > 0) {
            line.append(" · ").append(Component.translatable("tooltip.mod_template.jewel.sockets_more", more));
        }
        lines.add(line.withStyle(ChatFormatting.DARK_AQUA));
    }

    /** One line on a gem or a socketed piece that touches attack damage or speed: what the worn gems give after the caps. */
    private static void offenseLine(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.Item.TooltipContext context,
                                    net.minecraft.world.item.TooltipFlag flag, List<Component> lines) {
        var player = Minecraft.getInstance().player;
        if (player == null || lines.isEmpty() || !com.example.mod_template.jeweler.GemLink.on()) {
            return;
        }
        String[] pair = null;
        var entry = com.example.mod_template.jeweler.GemLink.entryOf(stack);
        if (entry != null) {
            pair = GemBudget.pairOf(entry.cut().attribute());
        } else {
            for (var cut : com.example.mod_template.jeweler.GemLink.gems(stack)) {
                var e = com.example.mod_template.jeweler.GemLink.entryOf(cut);
                if (e != null && (pair = GemBudget.pairOf(e.cut().attribute())) != null) {
                    break;
                }
            }
        }
        if (pair == null) {
            return;
        }
        var eff = GemLedger.effective(player);
        double d = eff.getOrDefault(new GemBudget.Key(pair[0], GemBudget.BASE), 0.0) * 100;
        double s = eff.getOrDefault(new GemBudget.Key(pair[1], GemBudget.BASE), 0.0) * 100;
        lines.add(Component.translatable("tooltip.mod_template.gem.offense", String.format(java.util.Locale.ROOT, "%.1f", d),
            String.format(java.util.Locale.ROOT, "%.1f", s)).withStyle(ChatFormatting.DARK_AQUA));
    }
}
