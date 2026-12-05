package com.example.mod_template.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Data-driven configuration for {@link RpgOreClusterFeature}, guaranteeing rare multi-face
 * connected cave veins between {@code minDeposits} and {@code maxDeposits} (e.g. 4..15).
 */
public record RpgOreClusterConfig(
    String tierId,
    int minDeposits,
    int maxDeposits,
    int searchRadius,
    HolderSet<Block> hostBlocks
) implements FeatureConfiguration {

    public static final Codec<RpgOreClusterConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf("tier").forGetter(RpgOreClusterConfig::tierId),
        Codec.intRange(1, 24).fieldOf("min_deposits").forGetter(RpgOreClusterConfig::minDeposits),
        Codec.intRange(1, 32).fieldOf("max_deposits").forGetter(RpgOreClusterConfig::maxDeposits),
        Codec.intRange(1, 10).fieldOf("search_radius").forGetter(RpgOreClusterConfig::searchRadius),
        RegistryCodecs.homogeneousList(Registries.BLOCK).fieldOf("host_blocks").forGetter(RpgOreClusterConfig::hostBlocks)
    ).apply(instance, RpgOreClusterConfig::new));
}
