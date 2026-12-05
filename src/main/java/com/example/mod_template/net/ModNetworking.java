package com.example.mod_template.net;

import com.example.mod_template.ore.RpgOreBlockEntity;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class ModNetworking {

    private ModNetworking() { }

    public static void init() {
        PayloadTypeRegistry.playC2S().register(OreStrikePayload.TYPE, OreStrikePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OreConfigSyncPayload.TYPE, OreConfigSyncPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(OreStrikePayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                ServerLevel level = player.serverLevel();
                if (!level.isLoaded(payload.pos())) {
                    return;
                }
                if (level.getBlockEntity(payload.pos()) instanceof RpgOreBlockEntity oreBe) {
                    float u = sanitizeLocal(payload.u());
                    float v = sanitizeLocal(payload.v());
                    oreBe.handleSurfaceStrike(player, payload.facing(), u, v);
                }
            });
        });
    }

    private static float sanitizeLocal(float coord) {
        if (!Float.isFinite(coord)) {
            return 8.0f;
        }
        return Math.max(-4.0f, Math.min(20.0f, coord));
    }
}
