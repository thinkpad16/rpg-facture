package com.example.mod_template.alchemy;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/** What the alchemist keeps: the journal's recipes, the day of the last Elixir of Eternity, the transmutation count, the day's experience exchange,
 * and how many times each recipe came out flawless ({@link com.example.mod_template.alchemy.brew.BrewSeals}). */
public final class AlchemistData {

    public static final Codec<AlchemistData> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.STRING.listOf().fieldOf("journal").forGetter(d -> List.copyOf(d.journal)),
        Codec.LONG.fieldOf("elixir_day").forGetter(d -> d.elixirDay),
        Codec.INT.fieldOf("transmutes").forGetter(d -> d.transmutes),
        Codec.LONG.optionalFieldOf("exchange_day", -1L).forGetter(d -> d.exchangeDay),
        Codec.INT.optionalFieldOf("exchanged", 0).forGetter(d -> d.exchanged),
        Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("flawless", Map.of()).forGetter(d -> Map.copyOf(d.flawless))
    ).apply(i, AlchemistData::new));

    public static final AttachmentType<AlchemistData> ATTACHMENT = AttachmentRegistry.create(
        ModTemplate.id("alchemist_data"), builder -> builder.persistent(CODEC).copyOnDeath().initializer(AlchemistData::new));

    private final Set<String> journal;
    private long elixirDay;
    private int transmutes;
    private long exchangeDay;
    private int exchanged;
    private final Map<String, Integer> flawless;

    public AlchemistData() {
        this(List.of(), -1, 0, -1, 0, Map.of());
    }

    private AlchemistData(List<String> journal, long elixirDay, int transmutes, long exchangeDay, int exchanged,
                          Map<String, Integer> flawless) {
        this.journal = new LinkedHashSet<>(journal);
        this.elixirDay = elixirDay;
        this.transmutes = transmutes;
        this.exchangeDay = exchangeDay;
        this.exchanged = exchanged;
        this.flawless = new HashMap<>(flawless);
    }

    public static AlchemistData of(ServerPlayer player) {
        return player.getAttachedOrCreate(ATTACHMENT);
    }

    /** Writes a recipe into the journal; true when it was already there. */
    public boolean record(String recipe) {
        return !journal.add(recipe);
    }

    public boolean knows(String recipe) {
        return journal.contains(recipe);
    }

    public Set<String> journal() {
        return journal;
    }

    /** One more flawless brew of this recipe; returns how many there are now. */
    public int brewedFlawless(String recipe) {
        return flawless.merge(recipe, 1, Integer::sum);
    }

    /** The recipes that came out flawless, and how many times each. */
    public Map<String, Integer> flawless() {
        return flawless;
    }

    /** True once a game day (and marks the day used). */
    public boolean takeElixirDay(long day) {
        if (elixirDay == day) {
            return false;
        }
        elixirDay = day;
        return true;
    }

    public boolean elixirReady(long day) {
        return elixirDay != day;
    }

    /** How much alchemist experience «Рівноцінний обмін» may still give on this game day. */
    public int exchangeLeft(long day, int cap) {
        return exchangeDay == day ? Math.max(0, cap - exchanged) : cap;
    }

    /** Notes {@code amount} alchemist experience taken from the exchange on this game day. */
    public void takeExchange(long day, int amount) {
        if (exchangeDay != day) {
            exchangeDay = day;
            exchanged = 0;
        }
        exchanged += amount;
    }

    /** One more transmutation; returns the new count. */
    public int countTransmute() {
        return ++transmutes;
    }
}
