package net.ledok.potions_ld.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.ledok.potions_ld.blocks.entity.BlockEntityTypeRegistry;
import net.ledok.potions_ld.client.render.RpgVitalityBushBlockEntityRenderer;
import net.ledok.potions_ld.client.screen.AlchemyTableScreen;
import net.ledok.potions_ld.registry.BlockRegistry;
import net.ledok.potions_ld.screen.ScreenHandlerTypeRegistry;
import net.ledok.potions_ld.vitality.RpgVitalityBushBlock;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

public class Potions_ldClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        for (RpgVitalityBushBlock bush : BlockRegistry.allVitalityBushBlocks()) {
            BlockRenderLayerMap.INSTANCE.putBlock(bush, RenderType.cutout());
        }
        BlockRenderLayerMap.INSTANCE.putBlock(BlockRegistry.ALCHEMY_TABLE, RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(BlockRegistry.SPEED_UPGRADE, RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(BlockRegistry.EFFICIENCY_UPGRADE, RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(BlockRegistry.FORTUNE_UPGRADE, RenderType.cutout());

        BlockEntityRenderers.register(BlockEntityTypeRegistry.RPG_VITALITY_BUSH, RpgVitalityBushBlockEntityRenderer::new);
        VitalityMinigameClientHandler.register();

        MenuScreens.register(ScreenHandlerTypeRegistry.ALCHEMY_TABLE, AlchemyTableScreen::new);
    }
}
