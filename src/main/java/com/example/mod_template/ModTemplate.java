package com.example.mod_template;

import com.example.mod_template.command.OreDemoShowcase;
import com.example.mod_template.command.OreVeinCommand;
import com.example.mod_template.config.OreSettingsManager;
import com.example.mod_template.net.ModNetworking;
import com.example.mod_template.registry.ModBlockEntities;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.world.ModWorldGen;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ModTemplate implements ModInitializer {
    public static final String MOD_ID = "mod_template";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        ModBlocks.init();
        ModBlockEntities.init();
        ModItems.init();
        ModNetworking.init();
        OreSettingsManager.init();
        ModWorldGen.init();
        OreDemoShowcase.init();

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            OreVeinCommand.register(dispatcher)
        );

        LOGGER.info("Initialized {} RPG Fracture Ores (5 tiers)", MOD_ID);
    }
}
