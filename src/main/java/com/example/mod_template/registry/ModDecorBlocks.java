package com.example.mod_template.registry;

import com.example.mod_template.ModTemplate;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Registers full-cube decorative building blocks derived from every opaque 16x16 block texture
 * in {@code mod_template} and exposes them in the dedicated {@code RPG_DECOR_TAB} creative tab.
 */
public final class ModDecorBlocks {

    public enum DecorKind {
        STONE(2.0f, 6.0f, true),
        METAL(3.0f, 6.0f, true),
        ORE(3.0f, 6.0f, true),
        WOOD(1.8f, 3.0f, false),
        LEATHER(1.0f, 1.5f, false),
        FUNGUS(0.8f, 1.0f, false),
        PLANT(0.6f, 0.8f, false),
        BAMBOO(1.2f, 2.0f, false),
        RESIN(1.0f, 1.5f, false);

        final float destroyTime;
        final float explosionResistance;
        final boolean requiresTool;

        DecorKind(float destroyTime, float explosionResistance, boolean requiresTool) {
            this.destroyTime = destroyTime;
            this.explosionResistance = explosionResistance;
            this.requiresTool = requiresTool;
        }

        MapColor mapColor() {
            return switch (this) {
                case STONE -> MapColor.STONE;
                case METAL -> MapColor.METAL;
                case ORE -> MapColor.DIAMOND;
                case WOOD -> MapColor.WOOD;
                case LEATHER, FUNGUS -> MapColor.COLOR_BROWN;
                case PLANT, BAMBOO -> MapColor.PLANT;
                case RESIN -> MapColor.COLOR_ORANGE;
            };
        }

        SoundType soundType() {
            return switch (this) {
                case STONE -> SoundType.STONE;
                case METAL -> SoundType.METAL;
                case ORE -> SoundType.AMETHYST;
                case WOOD -> SoundType.WOOD;
                case LEATHER -> SoundType.WOOL;
                case FUNGUS -> SoundType.FUNGUS;
                case PLANT -> SoundType.MOSS;
                case BAMBOO -> SoundType.BAMBOO_WOOD;
                case RESIN -> SoundType.HONEY_BLOCK;
            };
        }
    }

    public record DecorSpec(String textureName, DecorKind kind, int lightLevel) {
        public String blockId() {
            return "decor_" + textureName;
        }
    }

    private static final DecorSpec[] SPECS = {
        // --- 1. Forge Hearth Masonry, Iron, Wood, Leather & Coals ---
        new DecorSpec("forge_hearth_stone", DecorKind.STONE, 0),
        new DecorSpec("forge_hearth_brick", DecorKind.STONE, 0),
        new DecorSpec("forge_hearth_iron", DecorKind.METAL, 0),
        new DecorSpec("forge_hearth_wood", DecorKind.WOOD, 0),
        new DecorSpec("forge_hearth_leather", DecorKind.LEATHER, 0),
        new DecorSpec("forge_hearth_coal_0", DecorKind.STONE, 0),
        new DecorSpec("forge_hearth_coal_1", DecorKind.STONE, 2),
        new DecorSpec("forge_hearth_coal_2", DecorKind.STONE, 5),
        new DecorSpec("forge_hearth_coal_3", DecorKind.STONE, 10),

        // --- 2. Selected RPG Ore Blocks ---
        new DecorSpec("sunbrass_ore", DecorKind.ORE, 3),
        new DecorSpec("sunbrass_accent", DecorKind.ORE, 3),
        new DecorSpec("verdantite_ore", DecorKind.ORE, 3),
        new DecorSpec("verdantite_accent", DecorKind.ORE, 3),
        new DecorSpec("glacite_ore", DecorKind.ORE, 4),
        new DecorSpec("glacite_accent", DecorKind.ORE, 4),
        new DecorSpec("draconite_ore", DecorKind.ORE, 6)
    };

    private static final Map<String, Block> BLOCKS = new LinkedHashMap<>();
    private static final Map<String, BlockItem> ITEMS = new LinkedHashMap<>();

    public static CreativeModeTab RPG_DECOR_TAB;

    private ModDecorBlocks() { }

    public static void initBlocks() {
        for (DecorSpec spec : SPECS) {
            BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
                .mapColor(spec.kind().mapColor())
                .sound(spec.kind().soundType())
                .strength(spec.kind().destroyTime, spec.kind().explosionResistance)
                .lightLevel(state -> spec.lightLevel());
            if (spec.kind().requiresTool) {
                props = props.requiresCorrectToolForDrops();
            }
            Block block = Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id(spec.blockId()), new Block(props));
            BLOCKS.put(spec.blockId(), block);
        }
    }

    public static void initItems() {
        for (DecorSpec spec : SPECS) {
            Block block = BLOCKS.get(spec.blockId());
            BlockItem item = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(spec.blockId()),
                new BlockItem(block, new Item.Properties())
            );
            ITEMS.put(spec.blockId(), item);
        }
    }

    /** Registers the RPG Decor creative tab after all other mod tabs so it appears last. */
    public static void registerTab() {
        if (RPG_DECOR_TAB != null) {
            return;
        }
        RPG_DECOR_TAB = Registry.register(
            BuiltInRegistries.CREATIVE_MODE_TAB,
            ModTemplate.id("rpg_decor"),
            FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.mod_template.rpg_decor"))
                .icon(() -> new ItemStack(ITEMS.get("decor_forge_hearth_stone")))
                .displayItems((params, output) -> ITEMS.values().forEach(output::accept))
                .build()
        );
    }

    public static DecorSpec[] specs() {
        return SPECS.clone();
    }

    public static Map<String, Block> allBlocks() {
        return Collections.unmodifiableMap(BLOCKS);
    }

    public static Map<String, BlockItem> allItems() {
        return Collections.unmodifiableMap(ITEMS);
    }
}
