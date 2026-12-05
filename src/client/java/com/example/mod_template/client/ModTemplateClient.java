package com.example.mod_template.client;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.client.render.RpgOreBlockEntityRenderer;
import com.example.mod_template.config.OreSettingsManager;
import com.example.mod_template.net.OreConfigSyncPayload;
import com.example.mod_template.ore.RpgOreBlock;
import com.example.mod_template.registry.ModBlockEntities;
import com.example.mod_template.registry.ModBlocks;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

public class ModTemplateClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        for (RpgOreBlock block : ModBlocks.allOreBlocks()) {
            BlockRenderLayerMap.INSTANCE.putBlock(block, RenderType.cutout());
        }
        BlockEntityRenderers.register(ModBlockEntities.RPG_ORE, RpgOreBlockEntityRenderer::new);
        OreMinigameClientHandler.register();

        ClientPlayNetworking.registerGlobalReceiver(OreConfigSyncPayload.TYPE, (payload, context) ->
            context.client().execute(() ->
                OreSettingsManager.applyClientSynced(payload.global(), payload.tiers())
            )
        );
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
            OreSettingsManager.restoreLocalConfigOnClientDisconnect()
        );

        ModTemplate.LOGGER.info("Initialized {} client fissure renderer, input & config sync", ModTemplate.MOD_ID);
    }
}
