package com.example.mod_template.registry;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.ore.RpgOreBlock;
import com.example.mod_template.ore.RpgOreTier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class ModBlocks {

    private static final Map<RpgOreTier, RpgOreBlock> ORE_BLOCKS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, RpgOreBlock> REGENERATING_ORE_BLOCKS = new EnumMap<>(RpgOreTier.class);

    public static final RpgOreBlock SUNBRASS_DEPOSIT = registerOre(RpgOreTier.SUNBRASS, false, MapColor.COLOR_ORANGE, SoundType.COPPER);
    public static final RpgOreBlock GLACITE_DEPOSIT = registerOre(RpgOreTier.GLACITE, false, MapColor.COLOR_CYAN, SoundType.AMETHYST_CLUSTER);
    public static final RpgOreBlock VERDANTITE_DEPOSIT = registerOre(RpgOreTier.VERDANTITE, false, MapColor.EMERALD, SoundType.DEEPSLATE);
    public static final RpgOreBlock ASTRALITE_DEPOSIT = registerOre(RpgOreTier.ASTRALITE, false, MapColor.COLOR_PURPLE, SoundType.AMETHYST);
    public static final RpgOreBlock DRACONITE_DEPOSIT = registerOre(RpgOreTier.DRACONITE, false, MapColor.CRIMSON_STEM, SoundType.NETHERITE_BLOCK);

    // Creative-only regenerating ore nodes (do NOT generate in worldgen; enter cooldown instead of breaking!)
    public static final RpgOreBlock REGENERATING_SUNBRASS_DEPOSIT = registerOre(RpgOreTier.SUNBRASS, true, MapColor.COLOR_ORANGE, SoundType.COPPER);
    public static final RpgOreBlock REGENERATING_GLACITE_DEPOSIT = registerOre(RpgOreTier.GLACITE, true, MapColor.COLOR_CYAN, SoundType.AMETHYST_CLUSTER);
    public static final RpgOreBlock REGENERATING_VERDANTITE_DEPOSIT = registerOre(RpgOreTier.VERDANTITE, true, MapColor.EMERALD, SoundType.DEEPSLATE);
    public static final RpgOreBlock REGENERATING_ASTRALITE_DEPOSIT = registerOre(RpgOreTier.ASTRALITE, true, MapColor.COLOR_PURPLE, SoundType.AMETHYST);
    public static final RpgOreBlock REGENERATING_DRACONITE_DEPOSIT = registerOre(RpgOreTier.DRACONITE, true, MapColor.CRIMSON_STEM, SoundType.NETHERITE_BLOCK);

    private ModBlocks() { }

    private static RpgOreBlock registerOre(RpgOreTier tier, boolean regenerating, MapColor mapColor, SoundType soundType) {
        BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
            .mapColor(mapColor)
            .sound(soundType)
            .strength(tier.bruteForceHardness(), 6.0f)
            .requiresCorrectToolForDrops()
            .noOcclusion()
            .dynamicShape()
            .pushReaction(PushReaction.DESTROY)
            .lightLevel(state -> state.getValue(RpgOreBlock.DEPLETED) ? 4 : tier.lightLevel());
        RpgOreBlock block = new RpgOreBlock(tier, regenerating, props);
        String id = regenerating ? tier.regeneratingDepositBlockId() : tier.depositBlockId();
        Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id(id), block);
        if (regenerating) {
            REGENERATING_ORE_BLOCKS.put(tier, block);
        } else {
            ORE_BLOCKS.put(tier, block);
        }
        return block;
    }

    public static RpgOreBlock oreFor(RpgOreTier tier) {
        return ORE_BLOCKS.get(tier);
    }

    public static RpgOreBlock regeneratingOreFor(RpgOreTier tier) {
        return REGENERATING_ORE_BLOCKS.get(tier);
    }

    public static Collection<RpgOreBlock> allOreBlocks() {
        List<RpgOreBlock> all = new ArrayList<>(ORE_BLOCKS.size() + REGENERATING_ORE_BLOCKS.size());
        all.addAll(ORE_BLOCKS.values());
        all.addAll(REGENERATING_ORE_BLOCKS.values());
        return all;
    }

    public static Block[] allOreBlockArray() {
        return allOreBlocks().toArray(Block[]::new);
    }

    public static void init() {
        // Triggers static initialization and block registration.
    }
}
