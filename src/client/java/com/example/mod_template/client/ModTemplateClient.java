package com.example.mod_template.client;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.bamboo.RpgBambooBlock;
import com.example.mod_template.bamboo.RpgBambooTier;
import com.example.mod_template.client.profession.ProfessionKeybinds;
import com.example.mod_template.client.render.ForgeHearthRenderer;
import com.example.mod_template.client.render.ForgeToolRackRenderer;
import com.example.mod_template.client.render.QuenchBarrelRenderer;
import com.example.mod_template.client.render.RpgBambooBlockEntityRenderer;
import com.example.mod_template.client.render.RpgHerbBlockEntityRenderer;
import com.example.mod_template.client.render.RpgLilyBlockEntityRenderer;
import com.example.mod_template.client.render.RpgMossBlockEntityRenderer;
import com.example.mod_template.client.render.RpgOreBlockEntityRenderer;
import com.example.mod_template.client.render.RpgReedBlockEntityRenderer;
import com.example.mod_template.client.render.RpgResinBlockEntityRenderer;
import com.example.mod_template.config.OreSettingsManager;
import com.example.mod_template.herb.RpgHerbBlock;
import com.example.mod_template.lily.RpgLilyBlock;
import com.example.mod_template.lily.RpgLilyTier;
import com.example.mod_template.moss.RpgMossBlock;
import com.example.mod_template.moss.RpgMossTier;
import com.example.mod_template.net.OreConfigSyncPayload;
import com.example.mod_template.ore.RpgOreBlock;
import com.example.mod_template.reed.RpgReedBlock;
import com.example.mod_template.reed.RpgReedTier;
import com.example.mod_template.registry.ModBlockEntities;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.resin.RpgResinBlock;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

public class ModTemplateClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        // close the tongs' jaws tightly for thin blades/plates/nuggets/chain; keep wider jaws for ingots and raw ores
        net.minecraft.client.renderer.item.ItemProperties.register(com.example.mod_template.registry.ModItems.FORGE_TONGS,
            com.example.mod_template.ModTemplate.id("holding"),
            (stack, level, entity, seed) -> com.example.mod_template.client.smith.ForgeVisuals.usesClosedTongs(stack, level) ? 1f : 0f);
        // glow the tongs' jaw tips only while gripping genuinely hot metal (>= 380°C); cold/empty tongs stay dark forged steel
        net.minecraft.client.renderer.item.ItemProperties.register(com.example.mod_template.registry.ModItems.FORGE_TONGS,
            com.example.mod_template.ModTemplate.id("hot"),
            (stack, level, entity, seed) -> com.example.mod_template.client.smith.ForgeVisuals.isTongsHot(stack, level) ? 1f : 0f);
        com.example.mod_template.client.farmer.CropQualityTooltip.register();
        com.example.mod_template.client.unlock.ClientUnlocks.register();
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("spell_engine")) {
            com.example.mod_template.client.weapon.ClientWeapons.init();
            if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("shield_api") && net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("bettercombat")) {
                com.example.mod_template.client.inspect.WeaponCheck.register();
            }
        }
        for (RpgOreBlock block : ModBlocks.allOreBlocks()) {
            BlockRenderLayerMap.INSTANCE.putBlock(block, RenderType.cutout());
        }
        for (var crystal : ModBlocks.allCrystalBlocks()) {
            BlockRenderLayerMap.INSTANCE.putBlock(crystal, RenderType.cutout());
        }
        for (RpgHerbBlock block : ModBlocks.allHerbBlocks()) {
            BlockRenderLayerMap.INSTANCE.putBlock(block, RenderType.cutout());
        }
        for (RpgMossBlock block : ModBlocks.allMossBlocks()) {
            BlockRenderLayerMap.INSTANCE.putBlock(block, RenderType.cutout());
        }
        for (RpgBambooBlock block : ModBlocks.allBambooBlocks()) {
            BlockRenderLayerMap.INSTANCE.putBlock(block, RenderType.cutout());
        }
        for (RpgResinBlock block : ModBlocks.allResinBlocks()) {
            BlockRenderLayerMap.INSTANCE.putBlock(block, RenderType.cutout());
        }
        for (RpgReedBlock block : ModBlocks.allReedBlocks()) {
            BlockRenderLayerMap.INSTANCE.putBlock(block, RenderType.cutout());
        }
        for (RpgLilyBlock block : ModBlocks.allLilyBlocks()) {
            BlockRenderLayerMap.INSTANCE.putBlock(block, RenderType.cutout());
        }
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.JEWELER_TABLE, RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.JEWELER_MAGNIFIER_UPGRADE, RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.CRUCIBLE_SMELTER, RenderType.cutout());

        // Gentle biome grass tint blend for Sylvan Moss & Jade Valley Reed!
        ColorProviderRegistry.BLOCK.register(
            (state, world, pos, tintIndex) -> tintIndex == 0 ? RpgMossBlockEntityRenderer.computeSylvanTint(world, pos) : 0xFFFFFF,
            ModBlocks.mossFor(RpgMossTier.SYLVAN),
            ModBlocks.regeneratingMossFor(RpgMossTier.SYLVAN)
        );
        ColorProviderRegistry.ITEM.register(
            (stack, tintIndex) -> tintIndex == 0 ? RpgMossBlockEntityRenderer.computeSylvanTint(null, null) : 0xFFFFFF,
            ModItems.mossBlockFor(RpgMossTier.SYLVAN),
            ModItems.regeneratingMossBlockFor(RpgMossTier.SYLVAN)
        );
        ColorProviderRegistry.BLOCK.register(
            (state, world, pos, tintIndex) -> tintIndex == 0 ? RpgBambooBlockEntityRenderer.computeJadeTint(world, pos) : 0xFFFFFF,
            ModBlocks.bambooFor(RpgBambooTier.JADE),
            ModBlocks.regeneratingBambooFor(RpgBambooTier.JADE)
        );
        ColorProviderRegistry.ITEM.register(
            (stack, tintIndex) -> tintIndex == 0 ? RpgBambooBlockEntityRenderer.computeJadeTint(null, null) : 0xFFFFFF,
            ModItems.bambooBlockFor(RpgBambooTier.JADE),
            ModItems.regeneratingBambooBlockFor(RpgBambooTier.JADE)
        );
        ColorProviderRegistry.BLOCK.register(
            (state, world, pos, tintIndex) -> tintIndex == 0 ? RpgReedBlockEntityRenderer.computeCattailTint(world, pos) : 0xFFFFFF,
            ModBlocks.reedFor(RpgReedTier.RIVER_CATTAIL),
            ModBlocks.regeneratingReedFor(RpgReedTier.RIVER_CATTAIL)
        );
        ColorProviderRegistry.ITEM.register(
            (stack, tintIndex) -> tintIndex == 0 ? RpgReedBlockEntityRenderer.computeCattailTint(null, null) : 0xFFFFFF,
            ModItems.reedBlockFor(RpgReedTier.RIVER_CATTAIL),
            ModItems.regeneratingReedBlockFor(RpgReedTier.RIVER_CATTAIL)
        );
        ColorProviderRegistry.BLOCK.register(
            (state, world, pos, tintIndex) -> tintIndex == 0 ? RpgLilyBlockEntityRenderer.computeMeadowLilyTint(world, pos) : 0xFFFFFF,
            ModBlocks.lilyFor(RpgLilyTier.MEADOW),
            ModBlocks.regeneratingLilyFor(RpgLilyTier.MEADOW)
        );
        ColorProviderRegistry.ITEM.register(
            (stack, tintIndex) -> tintIndex == 0 ? RpgLilyBlockEntityRenderer.computeMeadowLilyTint(null, null) : 0xFFFFFF,
            ModItems.lilyBlockFor(RpgLilyTier.MEADOW),
            ModItems.regeneratingLilyBlockFor(RpgLilyTier.MEADOW)
        );

        BlockEntityRenderers.register(ModBlockEntities.RPG_ORE, RpgOreBlockEntityRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.RPG_HERB, RpgHerbBlockEntityRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.RPG_MOSS, RpgMossBlockEntityRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.RPG_BAMBOO, RpgBambooBlockEntityRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.RPG_RESIN, RpgResinBlockEntityRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.RPG_REED, RpgReedBlockEntityRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.RPG_LILY, RpgLilyBlockEntityRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.FORGE_HEARTH, ForgeHearthRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.QUENCH_BARREL, QuenchBarrelRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.FORGE_TOOL_RACK, ForgeToolRackRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.FORGE_ANVIL, com.example.mod_template.client.render.ForgeAnvilRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.INGOT_PILE, com.example.mod_template.client.render.IngotPileRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.CRUCIBLE_SMELTER, com.example.mod_template.client.render.CrucibleSmelterRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.RPG_CRYSTAL, com.example.mod_template.client.render.RpgCrystalBlockEntityRenderer::new);
        net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry.registerModelLayer(
            com.example.mod_template.client.render.CrystalSpiderModel.LAYER,
            com.example.mod_template.client.render.CrystalSpiderModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
            com.example.mod_template.registry.ModEntities.CRYSTAL_SPIDER,
            com.example.mod_template.client.render.CrystalSpiderRenderer::new);
        net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry.registerModelLayer(
            com.example.mod_template.client.render.CrystalZombieModel.LAYER,
            com.example.mod_template.client.render.CrystalZombieModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
            com.example.mod_template.registry.ModEntities.CRYSTAL_ZOMBIE,
            com.example.mod_template.client.render.CrystalZombieRenderer::new);
        net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry.registerModelLayer(
            com.example.mod_template.client.render.CrystalSkeletonModel.LAYER,
            com.example.mod_template.client.render.CrystalSkeletonModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
            com.example.mod_template.registry.ModEntities.CRYSTAL_SKELETON,
            com.example.mod_template.client.render.CrystalSkeletonRenderer::new);
        com.example.mod_template.client.smith.ClientSmith.register();
        com.example.mod_template.client.cook.ClientCookSeal.register();
        com.example.mod_template.client.gather.ClientGather.register();
        com.example.mod_template.client.gather.ClientGameWords.register();
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(
            com.example.mod_template.craft.CraftGame.Start.TYPE, (payload, context) -> context.client().execute(() -> {
                var mc = context.client();
                boolean anvilInlay = payload.kind() == com.example.mod_template.craft.CraftGame.SET && mc.level != null
                    && mc.level.getBlockState(payload.pos()).getBlock() instanceof com.example.mod_template.forge.ForgeAnvilBlock;
                if (payload.kind() == com.example.mod_template.craft.CraftGame.SHARPEN
                    || payload.kind() == com.example.mod_template.craft.CraftGame.OIL
                    || anvilInlay) {
                    com.example.mod_template.client.smith.SmithWorldSession.begin(mc, payload);
                } else if (payload.kind() == com.example.mod_template.craft.CraftGame.PAN
                    || payload.kind() == com.example.mod_template.craft.CraftGame.POLISH
                    || payload.kind() == com.example.mod_template.craft.CraftGame.SMELT) {
                    com.example.mod_template.client.mining.MinerWorldSession.begin(mc, payload);
                } else {
                    mc.setScreen(new com.example.mod_template.client.craft.CraftGameScreen(payload));
                }
            }));
        com.example.mod_template.client.alchemy.ClientAlchemy.register();
        com.example.mod_template.client.mining.ClientMining.register();
        com.example.mod_template.client.jeweler.ClientJeweler.register();
        com.example.mod_template.client.jeweler.ClientJewelcraft.register();
        com.example.mod_template.client.smith.ClientSmithPerks.register();
        com.example.mod_template.client.masters.ClientMasters.register();
        OreMinigameClientHandler.register();
        CrystalMinigameClientHandler.register();
        HerbMinigameClientHandler.register();
        MossMinigameClientHandler.register();
        BambooMinigameClientHandler.register();
        ResinMinigameClientHandler.register();
        ReedMinigameClientHandler.register();
        LilyMinigameClientHandler.register();
        ProfessionKeybinds.register();
        com.example.mod_template.client.inspect.HudAuditShots.register();
        com.example.mod_template.client.inspect.TextureShots.register();
        com.example.mod_template.client.inspect.MastersCheck.register();

        ClientPlayNetworking.registerGlobalReceiver(OreConfigSyncPayload.TYPE, (payload, context) ->
            context.client().execute(() ->
                OreSettingsManager.applyClientSynced(payload.global(), payload.tiers())
            )
        );
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
            OreSettingsManager.restoreLocalConfigOnClientDisconnect()
        );

        ModTemplate.LOGGER.info("Initialized {} client renderers, input & config sync", ModTemplate.MOD_ID);
    }
}
