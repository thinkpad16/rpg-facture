package net.ledok.potions_ld.blocks.entity;

import net.ledok.potions_ld.PotionsLdMod;
import net.ledok.potions_ld.registry.BlockRegistry;
import net.ledok.potions_ld.vitality.RpgVitalityBushBlockEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;

public class BlockEntityTypeRegistry {
    public static BlockEntityType<AlchemyTableBlockEntity> ALCHEMY_TABLE;
    public static BlockEntityType<RpgVitalityBushBlockEntity> RPG_VITALITY_BUSH;

    public static void initialize() {
        ALCHEMY_TABLE = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(PotionsLdMod.MOD_ID, "alchemy_table"),
            BlockEntityType.Builder.of(AlchemyTableBlockEntity::new, BlockRegistry.ALCHEMY_TABLE).build(null)
        );
        RPG_VITALITY_BUSH = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(PotionsLdMod.MOD_ID, "rpg_vitality_bush"),
            BlockEntityType.Builder.of(RpgVitalityBushBlockEntity::new, BlockRegistry.allVitalityBushBlockArray()).build(null)
        );
    }
}
