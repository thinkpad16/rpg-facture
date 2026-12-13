package net.ledok.potions_ld;

import com.example.mod_template.registry.ModDecorBlocks;
import net.fabricmc.api.ModInitializer;
import net.ledok.potions_ld.blocks.entity.BlockEntityTypeRegistry;
import net.ledok.potions_ld.config.PotionsLdConfig;
import net.ledok.potions_ld.registry.BlockRegistry;
import net.ledok.potions_ld.registry.EffectRegistry;
import net.ledok.potions_ld.registry.ItemGroupRegistry;
import net.ledok.potions_ld.registry.ItemRegistry;
import net.ledok.potions_ld.registry.RecipeRegistry;
import net.ledok.potions_ld.screen.ScreenHandlerTypeRegistry;
import net.ledok.potions_ld.world.ModBiomeModifications;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class PotionsLdMod implements ModInitializer {
    public static final String MOD_ID = "potions_ld";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        PotionsLdConfig.load();

        // Register blocks first, then block entities, then items (matching mod_template order)
        BlockRegistry.initialize();
        BlockEntityTypeRegistry.initialize();
        ItemRegistry.initialize();
        EffectRegistry.initialize();
        RecipeRegistry.initialize();
        ScreenHandlerTypeRegistry.initialize();
        ModBiomeModifications.initialize();

        ItemGroupRegistry.initialize();
        ModDecorBlocks.registerTab();
    }
}
