package com.example.mod_template.client.smith;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.net.ForgePayloads;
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
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Client side of the forge: the recipe book from the server, the strike game, the tooltips of forged pieces. */
public final class ClientSmith {

    private static long lastHammer = -100;

    private ClientSmith() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ForgePayloads.Book.TYPE,
            (payload, context) -> {
                ForgingRecipes.CLIENT.loadJson(payload.recipes());
                if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("emi")) {
                    com.example.mod_template.client.compat.emi.EmiUnlocks.reload(); // the forging pages come from the book
                }
            });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ForgingRecipes.CLIENT.loadJson(List.of()));
        ClientPlayNetworking.registerGlobalReceiver(ForgePayloads.Start.TYPE, (payload, context) -> ForgeSession.begin(payload));
        ClientPlayNetworking.registerGlobalReceiver(ForgePayloads.State.TYPE, (payload, context) -> ForgeSession.update(payload));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(ForgeSession::tick);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(SeatSession::tick);
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((g, counter) -> {
            ForgeSession s = ForgeSession.current();
            if (s != null && Minecraft.getInstance().screen == null) {
                s.renderHud(g, counter.getGameTimeDeltaPartialTick(false));
            }
            SeatSession seat = SeatSession.current();
            if (seat != null && s == null && Minecraft.getInstance().screen == null) {
                seat.renderHud(g, counter.getGameTimeDeltaPartialTick(false));
            }
        });
        // left click on the anvil with the hammer: a blow in the strike game, or else the hammer's work (forge, begin)
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if (!world.isClientSide || hand != net.minecraft.world.InteractionHand.MAIN_HAND
                || !(player.getMainHandItem().getItem() instanceof com.example.mod_template.forge.ForgeHammerItem)) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            net.minecraft.world.level.block.state.BlockState state = world.getBlockState(pos);
            if (!(state.getBlock() instanceof com.example.mod_template.forge.ForgeAnvilBlock)) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            net.minecraft.core.BlockPos work = com.example.mod_template.forge.ForgeAnvilBlock.workPos(pos, state);
            ForgeSession session = ForgeSession.at(work);
            SeatSession seat = SeatSession.at(work);
            Minecraft mc = Minecraft.getInstance();
            if (session != null) {
                session.strike(mc);
            } else if (seat != null) {
                seat.strike(mc); // «Насадка»: the blow that drives the loose fitting home
            } else if (world.getGameTime() - lastHammer >= 8) {
                lastHammer = world.getGameTime();
                ClientPlayNetworking.send(new ForgePayloads.Hammer(work));
                player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            }
            return net.minecraft.world.InteractionResult.SUCCESS;
        });
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (!lines.isEmpty()) {
                String maker = com.example.mod_template.craft.Maker.nameOf(stack);
                if (!maker.isEmpty()) {
                    lines.add(1, Component.translatable("tooltip.mod_template.maker", maker).withStyle(ChatFormatting.GRAY));
                }
                addLines(stack, lines);
            }
        });
    }

    private static void addLines(ItemStack stack, List<Component> lines) {
        if (ForgeWork.isUnsettled(stack)) {
            lines.add(1, Component.translatable("tooltip.mod_template.forge.unsettled").withStyle(ChatFormatting.GOLD));
            return;
        }
        ForgingRecipe r = ForgingRecipes.CLIENT.forResult(stack.getItem());
        if (r == null) {
            return;
        }
        int at = 1;
        CropQuality q = CropQuality.readFromStack(stack);
        boolean rough = q.level() == 0 && ForgeWork.isRough(stack);
        if (q.level() > 0 || rough) {
            int pct = (int) Math.round((ForgeWork.multiplier(q.level()) - 1) * 100);
            lines.add(at++, Component.translatable("tooltip.mod_template.forge.quality." + q.level(),
                (pct >= 0 ? "+" : "") + pct + "%").withStyle(rough ? ChatFormatting.GRAY : q.formatting()));
        }
        Minecraft mc = Minecraft.getInstance();
        boolean open = mc.player != null && Unlocks.canForge(mc.player, stack.getItem());
        boolean creative = mc.player != null && mc.player.getAbilities().instabuild;
        if (r.level() <= 0) {
            lines.add(at, Component.translatable("tooltip.mod_template.forge.everyone").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            lines.add(at, Component.translatable(open ? "tooltip.mod_template.forge.open" : "tooltip.mod_template.forge.locked",
                r.level()).withStyle(open ? ChatFormatting.GREEN : ChatFormatting.RED)
                .append(creative && Unlocks.level(mc.player, com.example.mod_template.profession.Profession.BLACKSMITH) < r.level()
                    ? Component.translatable("tooltip.mod_template.unlock.creative").withStyle(ChatFormatting.DARK_GRAY)
                    : Component.empty()));
        }
    }
}
