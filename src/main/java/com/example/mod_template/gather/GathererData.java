package com.example.mod_template.gather;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/** What the gatherer keeps: the herbarium's species, the harvest count, the day of «Серце Гаю». */
public final class GathererData {

    public static final Codec<GathererData> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.STRING.listOf().fieldOf("species").forGetter(d -> List.copyOf(d.species)),
        Codec.INT.fieldOf("harvests").forGetter(d -> d.harvests),
        Codec.LONG.fieldOf("heart_day").forGetter(d -> d.heartDay)
    ).apply(i, GathererData::new));

    public static final AttachmentType<GathererData> ATTACHMENT = AttachmentRegistry.create(
        ModTemplate.id("gatherer_data"), builder -> builder.persistent(CODEC).copyOnDeath().initializer(GathererData::new));

    private final Set<String> species;
    private int harvests;
    private long heartDay;

    public GathererData() {
        this(List.of(), 0, -1);
    }

    private GathererData(List<String> species, int harvests, long heartDay) {
        this.species = new LinkedHashSet<>(species);
        this.harvests = harvests;
        this.heartDay = heartDay;
    }

    public static GathererData of(ServerPlayer player) {
        return player.getAttachedOrCreate(ATTACHMENT);
    }

    /** Records a species; true when it is new to the herbarium. */
    public boolean record(String key) {
        return species.add(key);
    }

    public Set<String> species() {
        return species;
    }

    /** One more finished harvest; returns the new count. */
    public int countHarvest() {
        return ++harvests;
    }

    /** True once a game day (and marks the day used). */
    public boolean takeHeart(long day) {
        if (heartDay == day) {
            return false;
        }
        heartDay = day;
        return true;
    }
}
