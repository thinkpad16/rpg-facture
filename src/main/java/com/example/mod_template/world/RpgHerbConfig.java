package com.example.mod_template.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Data-driven configuration for {@link RpgHerbFeature} controlling herb tier, patch size,
 * search radius, and surface vs deep-cave placement.
 */
public record RpgHerbConfig(
    String tierId,
    int minCount,
    int maxCount,
    int spreadRadius,
    boolean underground
) implements FeatureConfiguration {

    public static final Codec<RpgHerbConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf("tier").forGetter(RpgHerbConfig::tierId),
        Codec.intRange(1, 8).fieldOf("min_count").forGetter(RpgHerbConfig::minCount),
        Codec.intRange(1, 12).fieldOf("max_count").forGetter(RpgHerbConfig::maxCount),
        Codec.intRange(1, 8).fieldOf("spread_radius").forGetter(RpgHerbConfig::spreadRadius),
        Codec.BOOL.optionalFieldOf("underground", false).forGetter(RpgHerbConfig::underground)
    ).apply(instance, RpgHerbConfig::new));
}
