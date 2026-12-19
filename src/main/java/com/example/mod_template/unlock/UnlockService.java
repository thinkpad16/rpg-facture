package com.example.mod_template.unlock;

import com.example.mod_template.net.UnlockTablePayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;

/** Works the unlock levels out when the server starts and on every /reload, and sends them to the players. */
public final class UnlockService {

    private UnlockService() {
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(UnlockTablePayload.TYPE, UnlockTablePayload.CODEC);
        UnlockOverrides.init();
        ServerLifecycleEvents.SERVER_STARTED.register(UnlockBuilder::rebuild);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) {
                rebuild(server);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> send(handler.getPlayer()));
    }

    /** Works the levels out again and tells everyone online. */
    public static void rebuild(MinecraftServer server) {
        UnlockBuilder.rebuild(server);
        server.getPlayerList().getPlayers().forEach(UnlockService::send);
    }

    public static void send(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, UnlockTablePayload.TYPE)) {
            Map<ResourceLocation, Integer> cropBlocks = new HashMap<>();
            Unlocks.SERVER.cropBlocks.forEach((block, level) -> cropBlocks.put(BuiltInRegistries.BLOCK.getKey(block), level));
            ServerPlayNetworking.send(player, new UnlockTablePayload(Unlocks.SERVER.dishes, Unlocks.SERVER.plants,
                Unlocks.SERVER.crops, Unlocks.SERVER.forged, cropBlocks));
        }
    }
}
