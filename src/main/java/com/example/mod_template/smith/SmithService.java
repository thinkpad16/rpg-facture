package com.example.mod_template.smith;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.net.ForgePayloads;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

/**
 * Wires the forge: reads the forging recipes, takes the crafting-table and smithing-table recipes of everything forged
 * out of the game (a forged weapon is made on the anvil only), sends the recipe book to clients and handles the strike
 * game's packets.
 */
public final class SmithService {

    private SmithService() {
    }

    public static void init() {
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(ForgingRecipes.listener());
        PayloadTypeRegistry.playS2C().register(ForgePayloads.Book.TYPE, ForgePayloads.Book.CODEC);
        PayloadTypeRegistry.playS2C().register(ForgePayloads.Start.TYPE, ForgePayloads.Start.CODEC);
        PayloadTypeRegistry.playS2C().register(ForgePayloads.State.TYPE, ForgePayloads.State.CODEC);
        PayloadTypeRegistry.playC2S().register(ForgePayloads.Strike.TYPE, ForgePayloads.Strike.CODEC);
        PayloadTypeRegistry.playC2S().register(ForgePayloads.Stop.TYPE, ForgePayloads.Stop.CODEC);
        PayloadTypeRegistry.playC2S().register(ForgePayloads.Hammer.TYPE, ForgePayloads.Hammer.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(ForgePayloads.Strike.TYPE,
            (payload, context) -> AnvilWork.strike(context.player(), payload.pos(), payload.accuracy(), payload.kind()));
        ServerPlayNetworking.registerGlobalReceiver(ForgePayloads.Stop.TYPE,
            (payload, context) -> AnvilWork.stop(context.player(), payload.pos()));
        ServerPlayNetworking.registerGlobalReceiver(ForgePayloads.Hammer.TYPE,
            (payload, context) -> AnvilWork.hammer(context.player(), payload.pos()));

        // left click with a material lays it on the anvil (a spell weapon never gets there by right click)
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            net.minecraft.world.level.block.state.BlockState state = world.getBlockState(pos);
            ItemStack stack = player.getItemInHand(hand);
            if (player.isSpectator() || stack.isEmpty()
                || !(state.getBlock() instanceof com.example.mod_template.forge.ForgeAnvilBlock)) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            ForgingRecipes.Book book = world.isClientSide ? ForgingRecipes.CLIENT : ForgingRecipes.SERVER;
            if (!book.usesAsMaterial(stack)) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            net.minecraft.core.BlockPos work = com.example.mod_template.forge.ForgeAnvilBlock.workPos(pos, state);
            if (!world.isClientSide && world.getBlockEntity(work) instanceof com.example.mod_template.forge.ForgeAnvilBlockEntity anvil) {
                AnvilWork.attack(stack, world, work, player, anvil);
            }
            return net.minecraft.world.InteractionResult.SUCCESS;
        });

        ServerLifecycleEvents.SERVER_STARTED.register(server -> removeOldRecipes(server, false));
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) {
                removeOldRecipes(server, true);
                server.getPlayerList().getPlayers().forEach(SmithService::sendBook);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sendBook(handler.getPlayer()));
    }

    /** The recipes were changed while the game runs: the old ones of forged pieces out again, the book to everyone. */
    static void afterRecipesChanged(MinecraftServer server) {
        removeOldRecipes(server, true);
        server.getPlayerList().getPlayers().forEach(SmithService::sendBook);
    }

    /**
     * Reserve forged equipment and ore smelting for their respective profession stations. A recipe a server's admin
     * added or replaced with DataRewriter stays: they meant it to be there.
     */
    static void removeOldRecipes(MinecraftServer server, boolean resend) {
        List<RecipeHolder<?>> kept = new ArrayList<>();
        int removed = 0;
        int smelting = 0;
        for (RecipeHolder<?> h : server.getRecipeManager().getRecipes()) {
            if (com.example.mod_template.compat.RecipeRewrites.added(h.id())) {
                kept.add(h);
                continue;
            }
            RecipeType<?> type = h.value().getType();
            ItemStack out = h.value().getResultItem(server.registryAccess());
            if (com.example.mod_template.mining.crucible.CrucibleRecipes.replaces(h.value(), out)) {
                smelting++;
                continue;
            }
            if ((type == RecipeType.CRAFTING || type == RecipeType.SMITHING) && !out.isEmpty()
                && (ForgingRecipes.SERVER.isForged(out.getItem()) || ForgingRecipes.JEWEL_SERVER.isForged(out.getItem()))) {
                removed++;
                continue;
            }
            kept.add(h);
        }
        if (removed + smelting > 0) {
            server.getRecipeManager().replaceRecipes(kept);
            if (resend) {
                server.getPlayerList().broadcastAll(new ClientboundUpdateRecipesPacket(server.getRecipeManager().getOrderedRecipes()));
            }
        }
        ModTemplate.LOGGER.info("Forging: {} crafting and smithing recipes of forged pieces taken out", removed);
        ModTemplate.LOGGER.info("Mining: {} smelting and blasting recipes replaced by the crucible", smelting);
    }

    static void sendBook(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, ForgePayloads.Book.TYPE)) {
            ServerPlayNetworking.send(player, new ForgePayloads.Book(ForgingRecipes.SERVER.json()));
        }
    }
}
