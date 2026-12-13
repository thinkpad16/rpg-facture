package com.example.mod_template.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Data-driven configuration for {@link RpgReedFeature} placing shoreline clusters of 2-block cattails & wetland reeds.
 */
public record RpgReedConfig(
    String tierId,
    int minCount,
    int maxCount,
    int searchRadius
) implements FeatureConfiguration {

    public static final Codec<RpgReedConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf("tier").forGetter(RpgReedConfig::tierId),
        Codec.intRange(1, 8).fieldOf("min_count").forGetter(RpgReedConfig::minCount),
        Codec.intRange(1, 10).fieldOf("max_count").forGetter(RpgReedConfig::maxCount),
        Codec.intRange(2, 8).fieldOf("search_radius").forGetter(RpgReedConfig::searchRadius)
    ).apply(instance, RpgReedConfig::new));
}
