package com.example.mod_template.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Data-driven configuration for {@link RpgBambooFeature} controlling tier, grove size,
 * vertical stalk height range, spread radius, and surface vs cave placement.
 */
public record RpgBambooConfig(
    String tierId,
    int minStalks,
    int maxStalks,
    int minHeight,
    int maxHeight,
    int spreadRadius,
    boolean underground
) implements FeatureConfiguration {

    public static final Codec<RpgBambooConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf("tier").forGetter(RpgBambooConfig::tierId),
        Codec.intRange(1, 8).fieldOf("min_stalks").forGetter(RpgBambooConfig::minStalks),
        Codec.intRange(1, 10).fieldOf("max_stalks").forGetter(RpgBambooConfig::maxStalks),
        Codec.intRange(2, 6).fieldOf("min_height").forGetter(RpgBambooConfig::minHeight),
        Codec.intRange(2, 6).fieldOf("max_height").forGetter(RpgBambooConfig::maxHeight),
        Codec.intRange(2, 8).fieldOf("spread_radius").forGetter(RpgBambooConfig::spreadRadius),
        Codec.BOOL.optionalFieldOf("underground", false).forGetter(RpgBambooConfig::underground)
    ).apply(instance, RpgBambooConfig::new));
}
