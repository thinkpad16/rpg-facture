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
 * how many times each recipe came out flawless ({@link com.example.mod_template.alchemy.brew.BrewSeals}), and the atlas of elixirs. */
public final class AlchemistData {

    public static final Codec<AlchemistData> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.STRING.listOf().fieldOf("journal").forGetter(d -> List.copyOf(d.journal)),
        Codec.LONG.fieldOf("elixir_day").forGetter(d -> d.elixirDay),
        Codec.INT.fieldOf("transmutes").forGetter(d -> d.transmutes),
        Codec.LONG.optionalFieldOf("exchange_day", -1L).forGetter(d -> d.exchangeDay),
        Codec.INT.optionalFieldOf("exchanged", 0).forGetter(d -> d.exchanged),
        Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("flawless", Map.of()).forGetter(d -> Map.copyOf(d.flawless)),
        Search.CODEC.optionalFieldOf("search").forGetter(d -> java.util.Optional.of(d.search)),
        Codec.STRING.listOf().optionalFieldOf("atlas", List.of()).forGetter(d -> List.copyOf(d.atlas))
    ).apply(i, AlchemistData::new));

    public static final AttachmentType<AlchemistData> ATTACHMENT = AttachmentRegistry.create(
        ModTemplate.id("alchemist_data"), builder -> builder.persistent(CODEC).copyOnDeath().initializer(AlchemistData::new));

    private final Set<String> journal;
    private long elixirDay;
    private int transmutes;
    private long exchangeDay;
    private int exchanged;
    private final Map<String, Integer> flawless;
    private final Search search;
    /** What was brewed on which ether ({@link com.example.mod_template.alchemy.formula.Atlas}). */
    private final Set<String> atlas;

    /** The search for the secret formulas: which are found, which is looked for, what is known of each, the last tries. */
    public static final class Search {
        static final Codec<Search> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.listOf().fieldOf("solved").forGetter(s -> List.copyOf(s.solved)),
            Codec.INT.optionalFieldOf("sought", -1).forGetter(s -> s.sought),
            Codec.INT.optionalFieldOf("nameless", com.example.mod_template.alchemy.formula.Secrets.NAMED).forGetter(s -> s.nameless),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("hints", Map.of()).forGetter(s -> Map.copyOf(s.hints)),
            Codec.STRING.listOf().optionalFieldOf("tries", List.of()).forGetter(s -> List.copyOf(s.tries))
        ).apply(i, Search::new));

        private final Set<Integer> solved;
        private int sought;
        private int nameless;
        private final Map<String, Integer> hints;
        private final List<String> tries;

        private Search(List<Integer> solved, int sought, int nameless, Map<String, Integer> hints, List<String> tries) {
            this.solved = new LinkedHashSet<>(solved);
            this.sought = sought;
            this.nameless = nameless;
            this.hints = new HashMap<>(hints);
            this.tries = new java.util.ArrayList<>(tries);
        }

        private Search() {
            this(List.of(), -1, com.example.mod_template.alchemy.formula.Secrets.NAMED, Map.of(), List.of());
        }

        public Set<Integer> solved() {
            return solved;
        }

        /** The number of the secret looked for, -1 when none is. */
        public int sought() {
            return sought;
        }

        /** Takes up another search: the tries of the last one go. */
        public void seek(int n) {
            if (n != sought) {
                sought = n;
                tries.clear();
            }
        }

        /** The number of the nameless one that is up. */
        public int nameless() {
            return nameless;
        }

        public void next(int n) {
            nameless = n;
            seek(n);
        }

        public void solve(int n) {
            solved.add(n);
            hints.remove(Integer.toString(n));
            if (sought == n) {
                seek(-1);
            }
        }

        public int hints(int n) {
            return hints.getOrDefault(Integer.toString(n), 0);
        }

        public void hint(int n, int i) {
            hints.merge(Integer.toString(n), 1 << i, (a, b) -> a | b);
        }

        /** The last tries, the newest first: {@code <formula>|<right catalysts><+ or - for the powder>}. */
        public List<String> tries() {
            return tries;
        }

        public void tried(String what) {
            tries.remove(what);
            tries.add(0, what);
            while (tries.size() > com.example.mod_template.alchemy.formula.Secrets.TRIES) {
                tries.remove(tries.size() - 1);
            }
        }
    }

    public AlchemistData() {
        this(List.of(), -1, 0, -1, 0, Map.of(), java.util.Optional.empty(), List.of());
    }

    private AlchemistData(List<String> journal, long elixirDay, int transmutes, long exchangeDay, int exchanged,
                          Map<String, Integer> flawless, java.util.Optional<Search> search, List<String> atlas) {
        this.journal = new LinkedHashSet<>(journal);
        this.elixirDay = elixirDay;
        this.transmutes = transmutes;
        this.exchangeDay = exchangeDay;
        this.exchanged = exchanged;
        this.flawless = new HashMap<>(flawless);
        this.search = search.orElseGet(Search::new);
        this.atlas = new LinkedHashSet<>(atlas);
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

    public Search search() {
        return search;
    }

    /** The pairs of ether and catalyst this alchemist has brewed. */
    public Set<String> atlas() {
        return atlas;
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
