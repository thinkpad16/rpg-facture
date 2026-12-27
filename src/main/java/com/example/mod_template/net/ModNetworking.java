package com.example.mod_template.net;

import com.example.mod_template.compat.Claims;
import net.minecraft.core.BlockPos;
import com.example.mod_template.bamboo.RpgBambooBlockEntity;
import com.example.mod_template.herb.RpgHerbBlockEntity;
import com.example.mod_template.lily.RpgLilyBlockEntity;
import com.example.mod_template.moss.RpgMossBlockEntity;
import com.example.mod_template.ore.RpgOreBlockEntity;
import com.example.mod_template.reed.RpgReedBlockEntity;
import com.example.mod_template.resin.RpgResinBlockEntity;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.ledok.potions_ld.vitality.RpgVitalityBushBlockEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class ModNetworking {

    private ModNetworking() { }

    public static void init() {
        PayloadTypeRegistry.playC2S().register(OreStrikePayload.TYPE, OreStrikePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(CrystalStrikePayload.TYPE, CrystalStrikePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(HerbHarvestPayload.TYPE, HerbHarvestPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(MossHarvestPayload.TYPE, MossHarvestPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(BambooHarvestPayload.TYPE, BambooHarvestPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ResinHarvestPayload.TYPE, ResinHarvestPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ReedHarvestPayload.TYPE, ReedHarvestPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(LilyHarvestPayload.TYPE, LilyHarvestPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(VitalityHarvestPayload.TYPE, VitalityHarvestPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OreConfigSyncPayload.TYPE, OreConfigSyncPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenProfessionScreenPayload.TYPE, OpenProfessionScreenPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(OreStrikePayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                ServerLevel level = player.serverLevel();
                if (!mayHarvest(player, payload.pos())) {
                    return;
                }
                if (level.getBlockEntity(payload.pos()) instanceof RpgOreBlockEntity oreBe) {
                    float u = sanitizeLocal(payload.u());
                    float v = sanitizeLocal(payload.v());
                    oreBe.handleSurfaceStrike(player, payload.facing(), u, v);
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(CrystalStrikePayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                ServerLevel level = player.serverLevel();
                if (!mayHarvest(player, payload.pos())) {
                    return;
                }
                if (level.getBlockEntity(payload.pos()) instanceof com.example.mod_template.mining.crystal.RpgCrystalBlockEntity crysBe) {
                    float x = sanitizeUnit(payload.localX());
                    float y = sanitizeUnit(payload.localY());
                    float z = sanitizeUnit(payload.localZ());
                    crysBe.handleCrystalStrike(player, x, y, z);
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(HerbHarvestPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                ServerLevel level = player.serverLevel();
                if (!mayHarvest(player, payload.pos())) {
                    return;
                }
                if (level.getBlockEntity(payload.pos()) instanceof RpgHerbBlockEntity herbBe) {
                    float x = sanitizeUnit(payload.hitX());
                    float y = sanitizeUnit(payload.hitY());
                    float z = sanitizeUnit(payload.hitZ());
                    herbBe.handleCutAttempt(player, x, y, z);
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(MossHarvestPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                ServerLevel level = player.serverLevel();
                if (!mayHarvest(player, payload.pos())) {
                    return;
                }
                if (level.getBlockEntity(payload.pos()) instanceof RpgMossBlockEntity mossBe) {
                    double wx = payload.pos().getX() + sanitizeMossOffset(payload.relX());
                    double wy = payload.pos().getY() + sanitizeMossOffset(payload.relY());
                    double wz = payload.pos().getZ() + sanitizeMossOffset(payload.relZ());
                    mossBe.handleHarvestClick(player, payload.face(), wx, wy, wz);
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(BambooHarvestPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                ServerLevel level = player.serverLevel();
                if (!mayHarvest(player, payload.pos())) {
                    return;
                }
                if (level.getBlockEntity(payload.pos()) instanceof RpgBambooBlockEntity bambooBe) {
                    double wx = payload.pos().getX() + sanitizeMossOffset(payload.relX());
                    double wy = payload.pos().getY() + sanitizeMossOffset(payload.relY());
                    double wz = payload.pos().getZ() + sanitizeMossOffset(payload.relZ());
                    bambooBe.handleCutClick(player, wx, wy, wz);
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(ResinHarvestPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                ServerLevel level = player.serverLevel();
                if (!mayHarvest(player, payload.pos())) {
                    return;
                }
                if (level.getBlockEntity(payload.pos()) instanceof RpgResinBlockEntity resinBe) {
                    double wx = payload.pos().getX() + sanitizeMossOffset(payload.relX());
                    double wy = payload.pos().getY() + sanitizeMossOffset(payload.relY());
                    double wz = payload.pos().getZ() + sanitizeMossOffset(payload.relZ());
                    resinBe.handleHarvestClick(player, wx, wy, wz);
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(ReedHarvestPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                ServerLevel level = player.serverLevel();
                if (!mayHarvest(player, payload.pos())) {
                    return;
                }
                if (level.getBlockEntity(payload.pos()) instanceof RpgReedBlockEntity reedBe) {
                    double wx = payload.pos().getX() + sanitizeMossOffset(payload.relX());
                    double wy = payload.pos().getY() + sanitizeMossOffset(payload.relY());
                    double wz = payload.pos().getZ() + sanitizeMossOffset(payload.relZ());
                    reedBe.handleHarvestClick(player, wx, wy, wz);
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(LilyHarvestPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                ServerLevel level = player.serverLevel();
                if (!mayHarvest(player, payload.pos())) {
                    return;
                }
                if (level.getBlockEntity(payload.pos()) instanceof RpgLilyBlockEntity lilyBe) {
                    double wx = payload.pos().getX() + sanitizeMossOffset(payload.relX());
                    double wy = payload.pos().getY() + sanitizeMossOffset(payload.relY());
                    double wz = payload.pos().getZ() + sanitizeMossOffset(payload.relZ());
                    lilyBe.handleHarvestClick(player, wx, wy, wz);
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(VitalityHarvestPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                ServerLevel level = player.serverLevel();
                if (!mayHarvest(player, payload.pos())) {
                    return;
                }
                if (level.getBlockEntity(payload.pos()) instanceof RpgVitalityBushBlockEntity vitalityBe) {
                    float x = sanitizeUnit(payload.hitX());
                    float y = sanitizeUnit(payload.hitY());
                    float z = sanitizeUnit(payload.hitZ());
                    vitalityBe.handleCutAttempt(player, x, y, z);
                }
            });
        });
    }

    /** These clicks pass the claims mod by, so whose land it is is asked here. */
    private static boolean mayHarvest(ServerPlayer player, BlockPos pos) {
        return player.level().isLoaded(pos) && player.level().getBlockEntity(pos) != null
            && player.blockPosition().closerThan(pos, 16) && Claims.orTell(player, Claims.mayChange(player, pos));
    }

    private static float sanitizeMossOffset(float offset) {
        if (!Float.isFinite(offset)) {
            return 0.5f;
        }
        return Math.max(-16.0f, Math.min(16.0f, offset));
    }

    private static float sanitizeLocal(float coord) {
        if (!Float.isFinite(coord)) {
            return 8.0f;
        }
        return Math.max(-4.0f, Math.min(20.0f, coord));
    }

    private static float sanitizeUnit(float coord) {
        if (!Float.isFinite(coord)) {
            return 0.5f;
        }
        return Math.max(-0.5f, Math.min(1.5f, coord));
    }
}
