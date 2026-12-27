package com.example.mod_template.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

/**
 * Where and when something counts: any of the biomes ({@code id} or {@code #tag}), a height, a time of day, a weather.
 * An empty place is everywhere and always.
 */
public record Place(Optional<ResourceLocation> dimension, List<String> biomes, int minY, int maxY, String time,
                    String weather) {

    public static final Place ANYWHERE = new Place(Optional.empty(), List.of(), Integer.MIN_VALUE, Integer.MAX_VALUE, "", "");

    public static final Codec<Place> CODEC = RecordCodecBuilder.create(i -> i.group(
        ResourceLocation.CODEC.optionalFieldOf("dimension").forGetter(Place::dimension),
        Codec.STRING.listOf().optionalFieldOf("biomes", List.of()).forGetter(Place::biomes),
        Codec.INT.optionalFieldOf("min_y", Integer.MIN_VALUE).forGetter(Place::minY),
        Codec.INT.optionalFieldOf("max_y", Integer.MAX_VALUE).forGetter(Place::maxY),
        Codec.STRING.optionalFieldOf("time", "").forGetter(Place::time),
        Codec.STRING.optionalFieldOf("weather", "").forGetter(Place::weather)
    ).apply(i, Place::new));

    public boolean matches(ServerLevel level, BlockPos pos) {
        if (dimension.isPresent() && !level.dimension().location().equals(dimension.get())) {
            return false;
        }
        if (pos.getY() < minY || pos.getY() > maxY) {
            return false;
        }
        return rightTime(level) && rightWeather(level) && rightBiome(level.getBiome(pos));
    }

    /** A spot for a thing, next to a player who already stands in the right country: only the height matters. */
    boolean fits(BlockPos pos) {
        return pos.getY() >= minY && pos.getY() <= maxY;
    }

    private boolean rightTime(ServerLevel level) {
        long t = Math.floorMod(level.getDayTime(), 24000L);
        return switch (time) {
            case "day" -> t < 12500;
            case "night" -> t >= 13000 && t < 23000;
            case "dawn" -> t >= 22500 || t < 1500;
            case "dusk" -> t >= 11500 && t < 14000;
            default -> true;
        };
    }

    private boolean rightWeather(ServerLevel level) {
        return switch (weather) {
            case "rain" -> level.isRaining();
            case "thunder" -> level.isThundering();
            case "clear" -> !level.isRaining();
            default -> true;
        };
    }

    boolean rightBiome(Holder<Biome> biome) {
        if (biomes.isEmpty()) {
            return true;
        }
        for (String s : biomes) {
            if (s.startsWith("#")) {
                ResourceLocation tag = ResourceLocation.tryParse(s.substring(1));
                if (tag != null && biome.is(TagKey.create(Registries.BIOME, tag))) {
                    return true;
                }
            } else {
                ResourceLocation id = ResourceLocation.tryParse(s);
                if (id != null && biome.is(id)) {
                    return true;
                }
            }
        }
        return false;
    }
}
