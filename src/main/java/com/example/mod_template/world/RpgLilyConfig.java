package com.example.mod_template.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Data-driven configuration for {@link RpgLilyFeature} placing floating clusters of blooming water lilies on still ponds & rivers.
 */
public record RpgLilyConfig(
    String tierId,
    int minCount,
    int maxCount,
    int searchRadius
) implements FeatureConfiguration {

    public static final Codec<RpgLilyConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf("tier").forGetter(RpgLilyConfig::tierId),
        Codec.intRange(1, 8).fieldOf("min_count").forGetter(RpgLilyConfig::minCount),
        Codec.intRange(1, 10).fieldOf("max_count").forGetter(RpgLilyConfig::maxCount),
        Codec.intRange(2, 8).fieldOf("search_radius").forGetter(RpgLilyConfig::searchRadius)
    ).apply(instance, RpgLilyConfig::new));
}
