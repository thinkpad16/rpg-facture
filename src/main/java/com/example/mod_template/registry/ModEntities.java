package com.example.mod_template.registry;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.mining.crystal.CrystalSkeletonEntity;
import com.example.mod_template.mining.crystal.CrystalSpiderEntity;
import com.example.mod_template.mining.crystal.CrystalZombieEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.levelgen.Heightmap;

/** Registers all custom cave crystalline monsters (Crystal Spider, Crystal Zombie, Crystal Skeleton). */
public final class ModEntities {

    public static EntityType<CrystalSpiderEntity> CRYSTAL_SPIDER;
    public static EntityType<CrystalZombieEntity> CRYSTAL_ZOMBIE;
    public static EntityType<CrystalSkeletonEntity> CRYSTAL_SKELETON;

    private ModEntities() {
    }

    public static void init() {
        CRYSTAL_SPIDER = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ModTemplate.id("crystal_spider"),
            EntityType.Builder.of(CrystalSpiderEntity::new, MobCategory.MONSTER)
                .sized(0.85f, 0.78f)
                .clientTrackingRange(8)
                .build()
        );
        CRYSTAL_ZOMBIE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ModTemplate.id("crystal_zombie"),
            EntityType.Builder.of(CrystalZombieEntity::new, MobCategory.MONSTER)
                .sized(0.6f, 1.95f)
                .clientTrackingRange(8)
                .build()
        );
        CRYSTAL_SKELETON = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ModTemplate.id("crystal_skeleton"),
            EntityType.Builder.of(CrystalSkeletonEntity::new, MobCategory.MONSTER)
                .sized(0.6f, 1.99f)
                .clientTrackingRange(8)
                .build()
        );

        FabricDefaultAttributeRegistry.register(CRYSTAL_SPIDER, CrystalSpiderEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(CRYSTAL_ZOMBIE, CrystalZombieEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(CRYSTAL_SKELETON, CrystalSkeletonEntity.createAttributes());

        SpawnPlacements.register(CRYSTAL_SPIDER, SpawnPlacementTypes.ON_GROUND,
            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, CrystalSpiderEntity::checkCaveSpawnRules);
        SpawnPlacements.register(CRYSTAL_ZOMBIE, SpawnPlacementTypes.ON_GROUND,
            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, CrystalZombieEntity::checkCaveSpawnRules);
        SpawnPlacements.register(CRYSTAL_SKELETON, SpawnPlacementTypes.ON_GROUND,
            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, CrystalSkeletonEntity::checkCaveSpawnRules);
    }
}
