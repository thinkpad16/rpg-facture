package com.example.mod_template.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Data-driven configuration for {@link RpgMossFeature} controlling moss tier,
 * connected 3D face count, search radius, and surface vs deep-cave placement.
 */
public record RpgMossConfig(
    String tierId,
    int minFaces,
    int maxFaces,
    int searchRadius,
    boolean underground
) implements FeatureConfiguration {

    public static final Codec<RpgMossConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf("tier").forGetter(RpgMossConfig::tierId),
        Codec.intRange(2, 16).fieldOf("min_faces").forGetter(RpgMossConfig::minFaces),
        Codec.intRange(3, 24).fieldOf("max_faces").forGetter(RpgMossConfig::maxFaces),
        Codec.intRange(2, 10).fieldOf("search_radius").forGetter(RpgMossConfig::searchRadius),
        Codec.BOOL.optionalFieldOf("underground", false).forGetter(RpgMossConfig::underground)
    ).apply(instance, RpgMossConfig::new));
}
