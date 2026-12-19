package com.example.mod_template.farmer;

import com.example.mod_template.ModTemplate;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/** Blocks, items and the creative tab of the Farmer profession. */
public final class FarmerContent {

    public static final TendedFarmlandBlock TENDED_FARMLAND = Registry.register(
        BuiltInRegistries.BLOCK,
        ModTemplate.id("tended_farmland"),
        new TendedFarmlandBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.DIRT)
            .randomTicks()
            .strength(0.6f)
            .sound(SoundType.GRAVEL)
            .isViewBlocking((state, level, pos) -> true)
            .isSuffocating((state, level, pos) -> true))
    );

    public static final BlockItem TENDED_FARMLAND_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        ModTemplate.id("tended_farmland"),
        new BlockItem(TENDED_FARMLAND, new Item.Properties())
    );

    public static final HumusItem HUMUS = Registry.register(
        BuiltInRegistries.ITEM,
        ModTemplate.id("humus"),
        new HumusItem(new Item.Properties())
    );

    public static final CreativeModeTab RPG_FARMER_TAB = Registry.register(
        BuiltInRegistries.CREATIVE_MODE_TAB,
        ModTemplate.id("rpg_farmer"),
        FabricItemGroup.builder()
            .title(Component.translatable("itemGroup.mod_template.rpg_farmer"))
            .icon(() -> new ItemStack(HUMUS))
            .displayItems((params, output) -> {
                output.accept(HUMUS);
                output.accept(FarmerSupplies.SICKLE);
                output.accept(FarmerSupplies.SATCHEL);
                output.accept(FarmerSupplies.MINERAL);
                output.accept(FarmerSupplies.ALCHEMICAL);
                output.accept(TENDED_FARMLAND_ITEM);
                // graded harvest samples, so the grades can be seen without farming first
                for (CropQuality quality : CropQuality.values()) {
                    if (quality != CropQuality.NONE) {
                        ItemStack wheat = new ItemStack(Items.WHEAT);
                        CropQuality.writeToStack(wheat, quality);
                        output.accept(wheat);
                    }
                }
            })
            .build()
    );

    private FarmerContent() {
    }

    /** Touches the class so the static registrations run during mod init. */
    public static void init() {
        ModTemplate.LOGGER.debug("Farmer content registered: {}", TENDED_FARMLAND);
    }
}
