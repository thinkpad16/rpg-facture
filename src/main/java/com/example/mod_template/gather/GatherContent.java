package com.example.mod_template.gather;

import com.example.mod_template.ModTemplate;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/** The gatherer's things: the satchel, the herbarium and the drying rack. */
public final class GatherContent {

    public static Satchel SATCHEL;
    public static Herbarium HERBARIUM;
    public static DryingRackBlock DRYING_RACK;
    public static BlockItem DRYING_RACK_ITEM;
    public static BlockEntityType<DryingRackBlockEntity> DRYING_RACK_BE;

    private GatherContent() {
    }

    public static void init() {
        SATCHEL = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("gatherer_satchel"),
            new Satchel(new Item.Properties().stacksTo(1)));
        HERBARIUM = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("herbarium"),
            new Herbarium(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
        DRYING_RACK = Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id("drying_rack"),
            new DryingRackBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).sound(SoundType.WOOD)
                .strength(1.5f).noOcclusion().ignitedByLava()));
        DRYING_RACK_ITEM = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("drying_rack"),
            new BlockItem(DRYING_RACK, new Item.Properties()));
        DRYING_RACK_BE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ModTemplate.id("drying_rack"),
            BlockEntityType.Builder.of(DryingRackBlockEntity::new, DRYING_RACK).build(null));
        ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, ModTemplate.id("rpg_herbs")))
            .register(entries -> {
                entries.accept(SATCHEL);
                entries.accept(HERBARIUM);
                entries.accept(DRYING_RACK_ITEM);
            });
        Herbarium.init();
        Gathering.init();
    }
}
