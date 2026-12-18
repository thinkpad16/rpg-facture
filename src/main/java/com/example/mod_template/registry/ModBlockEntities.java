package com.example.mod_template.registry;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.bamboo.RpgBambooBlockEntity;
import com.example.mod_template.forge.ForgeHearthBlockEntity;
import com.example.mod_template.forge.ForgeToolRackBlockEntity;
import com.example.mod_template.forge.QuenchBarrelBlockEntity;
import com.example.mod_template.herb.RpgHerbBlockEntity;
import com.example.mod_template.lily.RpgLilyBlockEntity;
import com.example.mod_template.moss.RpgMossBlockEntity;
import com.example.mod_template.ore.RpgOreBlockEntity;
import com.example.mod_template.reed.RpgReedBlockEntity;
import com.example.mod_template.resin.RpgResinBlockEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ModBlockEntities {

    public static BlockEntityType<RpgOreBlockEntity> RPG_ORE;
    public static BlockEntityType<RpgHerbBlockEntity> RPG_HERB;
    public static BlockEntityType<RpgMossBlockEntity> RPG_MOSS;
    public static BlockEntityType<RpgBambooBlockEntity> RPG_BAMBOO;
    public static BlockEntityType<RpgResinBlockEntity> RPG_RESIN;
    public static BlockEntityType<RpgReedBlockEntity> RPG_REED;
    public static BlockEntityType<RpgLilyBlockEntity> RPG_LILY;
    public static BlockEntityType<ForgeHearthBlockEntity> FORGE_HEARTH;
    public static BlockEntityType<QuenchBarrelBlockEntity> QUENCH_BARREL;
    public static BlockEntityType<ForgeToolRackBlockEntity> FORGE_TOOL_RACK;
    public static BlockEntityType<com.example.mod_template.forge.ForgeAnvilBlockEntity> FORGE_ANVIL;
    public static BlockEntityType<com.example.mod_template.forge.IngotPileBlockEntity> INGOT_PILE;
    public static BlockEntityType<com.example.mod_template.mining.crucible.CrucibleSmelterBlockEntity> CRUCIBLE_SMELTER;
    public static BlockEntityType<com.example.mod_template.mining.crystal.RpgCrystalBlockEntity> RPG_CRYSTAL;

    private ModBlockEntities() { }

    public static void init() {
        RPG_ORE = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModTemplate.id("rpg_ore"),
            BlockEntityType.Builder.of(RpgOreBlockEntity::new, ModBlocks.allOreBlockArray()).build(null)
        );
        RPG_HERB = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModTemplate.id("rpg_herb"),
            BlockEntityType.Builder.of(RpgHerbBlockEntity::new, ModBlocks.allHerbBlockArray()).build(null)
        );
        RPG_MOSS = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModTemplate.id("rpg_moss"),
            BlockEntityType.Builder.of(RpgMossBlockEntity::new, ModBlocks.allMossBlockArray()).build(null)
        );
        RPG_BAMBOO = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModTemplate.id("rpg_bamboo"),
            BlockEntityType.Builder.of(RpgBambooBlockEntity::new, ModBlocks.allBambooBlockArray()).build(null)
        );
        RPG_RESIN = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModTemplate.id("rpg_resin"),
            BlockEntityType.Builder.of(RpgResinBlockEntity::new, ModBlocks.allResinBlockArray()).build(null)
        );
        RPG_REED = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModTemplate.id("rpg_reed"),
            BlockEntityType.Builder.of(RpgReedBlockEntity::new, ModBlocks.allReedBlockArray()).build(null)
        );
        RPG_LILY = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModTemplate.id("rpg_lily"),
            BlockEntityType.Builder.of(RpgLilyBlockEntity::new, ModBlocks.allLilyBlockArray()).build(null)
        );
        FORGE_HEARTH = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModTemplate.id("forge_hearth"),
            BlockEntityType.Builder.of(ForgeHearthBlockEntity::new, ModBlocks.FORGE_HEARTH).build(null)
        );
        QUENCH_BARREL = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModTemplate.id("quench_barrel"),
            BlockEntityType.Builder.of(QuenchBarrelBlockEntity::new, ModBlocks.QUENCH_BARREL).build(null)
        );
        FORGE_TOOL_RACK = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModTemplate.id("forge_tool_rack"),
            BlockEntityType.Builder.of(ForgeToolRackBlockEntity::new, ModBlocks.FORGE_TOOL_RACK).build(null)
        );
        FORGE_ANVIL = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModTemplate.id("forge_anvil"),
            BlockEntityType.Builder.of(com.example.mod_template.forge.ForgeAnvilBlockEntity::new, ModBlocks.FORGE_ANVIL).build(null)
        );
        INGOT_PILE = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModTemplate.id("ingot_pile"),
            BlockEntityType.Builder.of(com.example.mod_template.forge.IngotPileBlockEntity::new, ModBlocks.INGOT_PILE).build(null)
        );
        CRUCIBLE_SMELTER = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModTemplate.id("crucible_smelter"),
            BlockEntityType.Builder.of(com.example.mod_template.mining.crucible.CrucibleSmelterBlockEntity::new, ModBlocks.CRUCIBLE_SMELTER).build(null)
        );
        RPG_CRYSTAL = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModTemplate.id("rpg_crystal"),
            BlockEntityType.Builder.of(com.example.mod_template.mining.crystal.RpgCrystalBlockEntity::new, ModBlocks.allCrystalBlockArray()).build(null)
        );
    }
}
