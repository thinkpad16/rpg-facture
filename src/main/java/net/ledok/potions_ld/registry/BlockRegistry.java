package net.ledok.potions_ld.registry;

import net.ledok.potions_ld.PotionsLdMod;
import net.ledok.potions_ld.blocks.AlchemyTableBlock;
import net.ledok.potions_ld.blocks.StationUpgradeBlock;
import net.ledok.potions_ld.vitality.RpgVitalityBushBlock;
import net.ledok.potions_ld.vitality.RpgVitalityTier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class BlockRegistry {

    private static final Map<RpgVitalityTier, RpgVitalityBushBlock> VITALITY_BUSHES = new EnumMap<>(RpgVitalityTier.class);
    private static final Map<RpgVitalityTier, RpgVitalityBushBlock> REGENERATING_VITALITY_BUSHES = new EnumMap<>(RpgVitalityTier.class);

    public static final Block ALCHEMY_TABLE = registerBlock("alchemy_table",
        new AlchemyTableBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.CRAFTING_TABLE).noOcclusion()));

    // Placeable 3D Alchemy Station Upgrade Blocks (floor/tabletop decoration + pickable back into upgrades!)
    public static final StationUpgradeBlock SPEED_UPGRADE = registerStandaloneBlock("speed_upgrade",
        new StationUpgradeBlock(StationUpgradeBlock.Kind.SPEED, BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL)
            .sound(SoundType.METAL)
            .strength(0.5f, 3.0f)
            .noOcclusion()
            .pushReaction(PushReaction.DESTROY)));
    public static final StationUpgradeBlock EFFICIENCY_UPGRADE = registerStandaloneBlock("efficiency_upgrade",
        new StationUpgradeBlock(StationUpgradeBlock.Kind.EFFICIENCY, BlockBehaviour.Properties.of()
            .mapColor(MapColor.QUARTZ)
            .sound(SoundType.STONE)
            .strength(0.5f, 3.0f)
            .noOcclusion()
            .pushReaction(PushReaction.DESTROY)));
    public static final StationUpgradeBlock FORTUNE_UPGRADE = registerStandaloneBlock("fortune_upgrade",
        new StationUpgradeBlock(StationUpgradeBlock.Kind.FORTUNE, BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_ORANGE)
            .sound(SoundType.COPPER)
            .strength(0.5f, 3.0f)
            .noOcclusion()
            .lightLevel(state -> 5)
            .pushReaction(PushReaction.DESTROY)));

    // 5 Volumetric 3D RPG Vitality Bush Tiers (Tier I - Tier V)
    public static final RpgVitalityBushBlock VITALITY_BUSH_1 = registerVitalityBush(RpgVitalityTier.TIER_1, false, MapColor.COLOR_CYAN);
    public static final RpgVitalityBushBlock VITALITY_BUSH_2 = registerVitalityBush(RpgVitalityTier.TIER_2, false, MapColor.COLOR_LIGHT_BLUE);
    public static final RpgVitalityBushBlock VITALITY_BUSH_3 = registerVitalityBush(RpgVitalityTier.TIER_3, false, MapColor.COLOR_BLUE);
    public static final RpgVitalityBushBlock VITALITY_BUSH_4 = registerVitalityBush(RpgVitalityTier.TIER_4, false, MapColor.COLOR_MAGENTA);
    public static final RpgVitalityBushBlock VITALITY_BUSH_5 = registerVitalityBush(RpgVitalityTier.TIER_5, false, MapColor.COLOR_PURPLE);

    // 5 Creative-Only Infinite Regenerating Vitality Bushes (never break on harvest, regrow visually on cooldown!)
    public static final RpgVitalityBushBlock REGENERATING_VITALITY_BUSH_1 = registerVitalityBush(RpgVitalityTier.TIER_1, true, MapColor.COLOR_CYAN);
    public static final RpgVitalityBushBlock REGENERATING_VITALITY_BUSH_2 = registerVitalityBush(RpgVitalityTier.TIER_2, true, MapColor.COLOR_LIGHT_BLUE);
    public static final RpgVitalityBushBlock REGENERATING_VITALITY_BUSH_3 = registerVitalityBush(RpgVitalityTier.TIER_3, true, MapColor.COLOR_BLUE);
    public static final RpgVitalityBushBlock REGENERATING_VITALITY_BUSH_4 = registerVitalityBush(RpgVitalityTier.TIER_4, true, MapColor.COLOR_MAGENTA);
    public static final RpgVitalityBushBlock REGENERATING_VITALITY_BUSH_5 = registerVitalityBush(RpgVitalityTier.TIER_5, true, MapColor.COLOR_PURPLE);

    private static RpgVitalityBushBlock registerVitalityBush(RpgVitalityTier tier, boolean regenerating, MapColor mapColor) {
        BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
            .mapColor(mapColor)
            .sound(SoundType.SWEET_BERRY_BUSH)
            .strength(0.55f, 0.5f)
            .noCollission()
            .noOcclusion()
            .pushReaction(PushReaction.DESTROY)
            .lightLevel(state -> state.getValue(RpgVitalityBushBlock.STAGE) == 2
                ? tier.lightLevel()
                : Math.min(3, tier.lightLevel() / 2));
        RpgVitalityBushBlock block = new RpgVitalityBushBlock(tier, regenerating, props);
        String id = regenerating ? tier.regeneratingBushBlockId() : tier.bushBlockId();
        Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.fromNamespaceAndPath(PotionsLdMod.MOD_ID, id), block);
        if (regenerating) {
            REGENERATING_VITALITY_BUSHES.put(tier, block);
        } else {
            VITALITY_BUSHES.put(tier, block);
        }
        return block;
    }

    private static <T extends Block> T registerStandaloneBlock(String name, T block) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(PotionsLdMod.MOD_ID, name);
        return Registry.register(BuiltInRegistries.BLOCK, id, block);
    }

    private static Block registerBlock(String name, Block block) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(PotionsLdMod.MOD_ID, name);
        Registry.register(BuiltInRegistries.BLOCK, id, block);
        Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Item.Properties()));
        return block;
    }

    public static RpgVitalityBushBlock bushFor(RpgVitalityTier tier) {
        return VITALITY_BUSHES.get(tier);
    }

    public static RpgVitalityBushBlock regeneratingBushFor(RpgVitalityTier tier) {
        return REGENERATING_VITALITY_BUSHES.get(tier);
    }

    public static Collection<RpgVitalityBushBlock> allVitalityBushBlocks() {
        List<RpgVitalityBushBlock> all = new ArrayList<>(VITALITY_BUSHES.size() + REGENERATING_VITALITY_BUSHES.size());
        all.addAll(VITALITY_BUSHES.values());
        all.addAll(REGENERATING_VITALITY_BUSHES.values());
        return all;
    }

    public static Block[] allVitalityBushBlockArray() {
        return allVitalityBushBlocks().toArray(Block[]::new);
    }

    public static void initialize() {
        // Triggers static block registration.
    }
}
