package com.example.mod_template.registry;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.ore.RpgOreBlockEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ModBlockEntities {

    public static BlockEntityType<RpgOreBlockEntity> RPG_ORE;

    private ModBlockEntities() { }

    public static void init() {
        RPG_ORE = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModTemplate.id("rpg_ore"),
            BlockEntityType.Builder.of(RpgOreBlockEntity::new, ModBlocks.allOreBlockArray()).build(null)
        );
    }
}
