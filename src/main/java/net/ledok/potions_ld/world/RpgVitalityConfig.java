package net.ledok.potions_ld.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

public record RpgVitalityConfig(
    String tierId,
    int minCount,
    int maxCount,
    int spreadRadius,
    boolean underground
) implements FeatureConfiguration {

    public static final Codec<RpgVitalityConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf("tier").forGetter(RpgVitalityConfig::tierId),
        Codec.INT.fieldOf("min_count").forGetter(RpgVitalityConfig::minCount),
        Codec.INT.fieldOf("max_count").forGetter(RpgVitalityConfig::maxCount),
        Codec.INT.fieldOf("spread_radius").forGetter(RpgVitalityConfig::spreadRadius),
        Codec.BOOL.optionalFieldOf("underground", false).forGetter(RpgVitalityConfig::underground)
    ).apply(instance, RpgVitalityConfig::new));
}
