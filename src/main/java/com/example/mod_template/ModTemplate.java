package com.example.mod_template;

import com.example.mod_template.command.BambooCommand;
import com.example.mod_template.command.HerbCommand;
import com.example.mod_template.command.LilyCommand;
import com.example.mod_template.command.MossCommand;
import com.example.mod_template.command.OreVeinCommand;
import com.example.mod_template.command.ReedCommand;
import com.example.mod_template.command.ResinCommand;
import com.example.mod_template.command.VitalityCommand;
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
        // before anything that reads a player on joining: what a crash took back is put right first
        com.example.mod_template.ledger.PlayerLedger.init();
        com.example.mod_template.registry.ModSounds.init();
        ModBlocks.init();
        ModBlockEntities.init();
        com.example.mod_template.registry.ModEntities.init();
        ModItems.init();
        // the books from the game's recipes: before every profession's own handlers of the same events
        com.example.mod_template.smith.RecipeBooks.init();
        com.example.mod_template.station.StationRecipes.init();
        com.example.mod_template.farmer.FarmerContent.init();
        com.example.mod_template.farmer.FarmerSupplies.init();
        com.example.mod_template.farmer.SeedSelection.init();
        com.example.mod_template.farmer.HarvestDiary.init();
        com.example.mod_template.farmer.BonemealMarks.init();
        com.example.mod_template.farmer.Pedigree.init();
        com.example.mod_template.craft.MadeBy.init();
        com.example.mod_template.cook.CookContent.init();
        com.example.mod_template.cook.CookSeal.init();
        com.example.mod_template.gather.WildForage.init();
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("florafare")) {
            com.example.mod_template.cook.MealSynergy.init();
        }
        com.example.mod_template.gather.GatherContent.init();
        com.example.mod_template.craft.CraftGame.init();
        com.example.mod_template.craft.MasterAtWork.init();
        com.example.mod_template.craft.SneakUse.init();
        com.example.mod_template.gather.GameWords.init();
        com.example.mod_template.alchemy.AlchemyContent.init();
        com.example.mod_template.alchemy.brew.BrewNet.init();
        com.example.mod_template.mining.MiningContent.init();
        com.example.mod_template.jeweler.JewelerContent.init();
        com.example.mod_template.royal.RoyalContent.init();
        com.example.mod_template.orders.OrderBoard.init();
        com.example.mod_template.research.Research.init();
        com.example.mod_template.starfall.Starfall.init();
        com.example.mod_template.compat.Claims.init();
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("spell_engine")) {
            com.example.mod_template.weapon.RpgWeapons.init();
        }
        com.example.mod_template.smith.SmithWorld.init();
        com.example.mod_template.farmer.FarmerPerks.init();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.END_DATA_PACK_RELOAD.register(
            (server, resources, success) -> com.example.mod_template.farmer.CropCatalog.clearCache());
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTING.register(
            com.example.mod_template.farmer.CropCatalog::setServer);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(
            server -> com.example.mod_template.farmer.CropCatalog.setServer(null));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(
            server -> com.example.mod_template.farmer.CropCatalog.writeReport());
        ModNetworking.init();
        com.example.mod_template.profession.ProfessionService.init();
        com.example.mod_template.profession.MasterTriggers.init();
        com.example.mod_template.quest.QuestContent.init();
        com.example.mod_template.quest.QuestService.init();
        com.example.mod_template.unlock.UnlockService.init();
        com.example.mod_template.smith.SmithService.init();
        com.example.mod_template.jeweler.Jewelcraft.init();
        OreSettingsManager.init();
        ModWorldGen.init();
        com.example.mod_template.dev.DevHooks.common();

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            OreVeinCommand.register(dispatcher);
            HerbCommand.register(dispatcher);
            MossCommand.register(dispatcher);
            BambooCommand.register(dispatcher);
            ResinCommand.register(dispatcher);
            ReedCommand.register(dispatcher);
            LilyCommand.register(dispatcher);
            VitalityCommand.register(dispatcher);
            com.example.mod_template.command.ProfessionScreenCommand.register(dispatcher);
            com.example.mod_template.command.ProfessionCommand.register(dispatcher);
            com.example.mod_template.command.QuestCommand.register(dispatcher);
            com.example.mod_template.command.FarmerCommand.register(dispatcher);
            com.example.mod_template.command.SmithCommand.register(dispatcher);
            com.example.mod_template.command.MinerCommand.register(dispatcher);
            com.example.mod_template.command.AlchemyCommand.register(dispatcher);
        });

        LOGGER.info("Initialized {} RPG Ores (5), Mushrooms (4), Moss (4), Spirit Bamboo (4), Oak Resin (4), Cattails (4) & Water Lilies (4)", MOD_ID);
    }
}
