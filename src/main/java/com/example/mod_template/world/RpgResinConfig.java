package com.example.mod_template.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Data-driven configuration for {@link RpgResinFeature} placing dripping resin pockets
 * directly on the vertical trunks of natural Overworld trees.
 */
public record RpgResinConfig(
    String tierId,
    int minCount,
    int maxCount,
    int searchRadius
) implements FeatureConfiguration {

    public static final Codec<RpgResinConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf("tier").forGetter(RpgResinConfig::tierId),
        Codec.intRange(1, 4).fieldOf("min_count").forGetter(RpgResinConfig::minCount),
        Codec.intRange(1, 6).fieldOf("max_count").forGetter(RpgResinConfig::maxCount),
        Codec.intRange(3, 10).fieldOf("search_radius").forGetter(RpgResinConfig::searchRadius)
    ).apply(instance, RpgResinConfig::new));
}
