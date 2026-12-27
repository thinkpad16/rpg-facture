package com.example.mod_template.client.unlock;

import com.example.mod_template.client.profession.ProfessionProgress;
import com.example.mod_template.net.UnlockTablePayload;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.unlock.Unlocks;
import java.util.HashMap;
import java.util.List;
import net.minecraft.world.level.block.Block;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * The client side of {@link Unlocks}: takes the levels from the server, knows the local player's levels, writes on
 * every dish and seed from which level it opens, and hides recipes that are not open yet — from the recipe book and
 * from EMI or Truly Enough Items (which is told to reload whenever the player reaches a new step).
 */
public final class ClientUnlocks {

    private static final boolean VIEWER = com.example.mod_template.client.compat.RecipeViewer.PRESENT;

    /** What the recipes were last filtered for: cook step, farmer step, creative, table. */
    private static String filteredFor = "";
    private static int ticks;
    private static int nextRetry;

    private ClientUnlocks() {
    }

    public static void register() {
        Unlocks.clientLevel = ProfessionProgress::levelIn;
        ClientPlayNetworking.registerGlobalReceiver(UnlockTablePayload.TYPE, (payload, context) -> {
            Unlocks.CLIENT.dishes = Map.copyOf(payload.dishes());
            Unlocks.CLIENT.plants = Map.copyOf(payload.plants());
            Unlocks.CLIENT.crops = Map.copyOf(payload.crops());
            Unlocks.CLIENT.forged = Map.copyOf(payload.forged());
            Map<Block, Integer> levels = new HashMap<>();
            payload.cropBlocks().forEach((id, level) -> BuiltInRegistries.BLOCK.getOptional(id)
                .ifPresent(block -> levels.put(block, level)));
            Unlocks.CLIENT.cropBlocks = Map.copyOf(levels);
            filteredFor = "";
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            Unlocks.CLIENT.dishes = Map.of();
            Unlocks.CLIENT.plants = Map.of();
            Unlocks.CLIENT.crops = Map.of();
            Unlocks.CLIENT.forged = Map.of();
            Unlocks.CLIENT.cropBlocks = Map.of();
            filteredFor = "";
        });
        ClientTickEvents.END_CLIENT_TICK.register(ClientUnlocks::tick);
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (!lines.isEmpty()) {
                addLines(stack, lines);
            }
        });
    }

    /** Twice a second: when the player reached a new step (or the table changed), the hidden recipes are redone. */
    private static void tick(Minecraft mc) {
        if (mc.player == null || ++ticks % 10 != 0) {
            return;
        }
        if (com.example.mod_template.client.compat.RecipeViewer.TEI) {
            com.example.mod_template.client.compat.emi.EmiUnlocks.settle();
        }
        String now = Unlocks.stepOf(level(Profession.COOK)) + "/" + Unlocks.stepOf(level(Profession.FARMER)) + "/"
            + Unlocks.stepOf(level(Profession.BLACKSMITH)) + "/" + System.identityHashCode(Unlocks.CLIENT.forged) + "/"
            + mc.player.getAbilities().instabuild + "/" + System.identityHashCode(Unlocks.CLIENT.dishes);
        if (now.equals(filteredFor)) {
            // The first asynchronous EMI build can start before profession sync and finish after it.
            if (VIEWER && ticks >= nextRetry && !Unlocks.CLIENT.cropBlocks.isEmpty()
                    && com.example.mod_template.client.compat.emi.EmiUnlocks.needsGraftRefresh()) {
                nextRetry = ticks + 200;
                com.example.mod_template.client.compat.emi.EmiUnlocks.reload();
            }
            return;
        }
        boolean first = filteredFor.isEmpty() && Unlocks.CLIENT.dishes.isEmpty();
        filteredFor = now;
        if (!first && VIEWER) {
            nextRetry = ticks + 50;
            com.example.mod_template.client.compat.emi.EmiUnlocks.reload();
        }
    }

    public static int level(Profession profession) {
        return Math.max(0, ProfessionProgress.levelIn(profession));
    }

    /** Whether the local player may make this recipe now (the recipe book and EMI ask). */
    public static boolean open(ItemStack result) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null || Unlocks.canCook(mc.player, result) && Unlocks.canForge(mc.player, result.getItem());
    }

    public static boolean open(RecipeHolder<?> recipe) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return true;
        }
        try {
            return open(recipe.value().getResultItem(mc.level.registryAccess()));
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** «Кухар · з 25 рівня» on a dish, «Фермер · садити з 25 рівня» on a seed; red while not open yet. */
    private static void addLines(ItemStack stack, List<Component> lines) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        Minecraft mc = Minecraft.getInstance();
        boolean creative = mc.player != null && mc.player.getAbilities().instabuild;
        Integer dish = Unlocks.CLIENT.dishes.get(id);
        if (dish != null) {
            lines.add(line("cook", dish, level(Profession.COOK), creative));
        }
        Integer plant = Unlocks.CLIENT.plants.get(id);
        if (plant != null) {
            var seed = com.example.mod_template.farmer.SeedBreeding.read(stack);
            if (seed != null && seed.stable() && !creative && level(Profession.FARMER) < plant) return;
            lines.add(line("farmer", plant, level(Profession.FARMER), creative));
        }
    }

    private static Component line(String who, int needed, int have, boolean creative) {
        if (needed <= 0) {
            return Component.translatable("tooltip.mod_template.unlock." + who + ".everyone").withStyle(ChatFormatting.DARK_GRAY);
        }
        boolean open = have >= needed;
        Component text = Component.translatable("tooltip.mod_template.unlock." + who, needed);
        if (open) {
            return Component.literal("✔ ").append(text).withStyle(ChatFormatting.DARK_GREEN);
        }
        return Component.literal("🔒 ").append(text)
            .append(creative ? Component.translatable("tooltip.mod_template.unlock.creative") : Component.empty())
            .withStyle(ChatFormatting.RED);
    }
}
