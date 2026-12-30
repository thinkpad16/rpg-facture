package com.example.mod_template.royal;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.formula.ElixirRules;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import net.fabricmc.loader.api.FabricLoader;

/**
 * {@code config/mod_template_masters.json}: the falling star, the order board, the pan's finds and the elixirs. Read when
 * the server starts and by {@code /alchemy reload}.
 */
public final class MastersConfig {

    /** The server's clock for «every day at 20:00» and for the day of the royal orders. */
    public String timeZone = "Europe/Kyiv";
    public Starfall starfall = new Starfall();
    public Orders orders = new Orders();
    public Finds finds = new Finds();
    public Elixirs elixirs = new Elixirs();

    public static final class Starfall {
        public boolean enabled = true;
        public int hour = 20;
        public int minute = 0;
        public int announceMinutes = 10;
        public int lastsMinutes = 60;
        public String dimension = "minecraft:overworld";
        /** Blocks from the middle of the zone to its edge. */
        public int radius = 128;
        /** Free of claims this many blocks further out than the edge. */
        public int claimMargin = 32;
        /** How far from the world's spawn the star may fall. */
        public int minDistance = 600;
        public int maxDistance = 2500;
        /** Players online for the star to fall at all. */
        public int minPlayers = 1;
        public int ores = 10;
        /** What is left of the damage one player does to another inside the zone. */
        public float pvpDamage = 0.5f;
    }

    public static final class Orders {
        public int openPerPlayer = 5;
        public int days = 7;
        public int total = 200;
        /** Royal orders a day for every profession of the player. */
        public int royalPerProfession = 2;
        /** Whether coins of Economy_LD may be a payment. */
        public boolean coins = true;
    }

    public static final class Finds {
        /** Coins of Economy_LD for one old coin from the gold pan. */
        public int oldCoin = 10;
    }

    public static final class Elixirs {
        /** Percent of the usual strength, for every elixir at once. */
        public int strength = ElixirRules.STRENGTH;
        /** How long an elixir works, before its powder and its brewer add to that. */
        public int minutes = ElixirRules.MINUTES;
        /** How often the lamp calls wisps out, percent of the usual; 0: never. */
        public int wisps = 100;
        /** Whether a spent elder wisp leads to a spring. */
        public boolean springs = true;
        /** Whether one who has found a secret formula may write it down for others. */
        public boolean secretSheets = true;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static MastersConfig now = new MastersConfig();
    /** The owner's file could not be read: it is not written over. */
    private static boolean broken;

    public static MastersConfig get() {
        return now;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("mod_template_masters.json");
    }

    /** False when the file cannot be read: what was in force stays so. */
    public static boolean load() {
        Path file = file();
        MastersConfig read = null;
        if (Files.exists(file)) {
            try {
                read = GSON.fromJson(Files.readString(file), MastersConfig.class);
            } catch (IOException | JsonParseException e) {
                // the owner's file stays as it is: they will want to mend it, not to find it overwritten
                ModTemplate.LOGGER.error("config/mod_template_masters.json cannot be read, the numbers stay as they were", e);
                broken = true;
                return false;
            }
        }
        broken = false;
        now = read == null ? new MastersConfig() : read;
        save();
        return true;
    }

    /** Puts what a command has changed in force and writes it down; false when it could not be written. */
    public static boolean save() {
        now.mend();
        ElixirRules.set(now.elixirs.strength, now.elixirs.minutes);
        if (broken) {
            return false;
        }
        try {
            Files.writeString(file(), GSON.toJson(now));
            return true;
        } catch (IOException e) {
            ModTemplate.LOGGER.warn("config/mod_template_masters.json cannot be written", e);
            return false;
        }
    }

    private void mend() {
        starfall = starfall == null ? new Starfall() : starfall;
        orders = orders == null ? new Orders() : orders;
        finds = finds == null ? new Finds() : finds;
        finds.oldCoin = clamp(finds.oldCoin, 1, 100_000);
        elixirs = elixirs == null ? new Elixirs() : elixirs;
        elixirs.strength = clamp(elixirs.strength, 10, 300);
        elixirs.minutes = clamp(elixirs.minutes, 1, 60);
        elixirs.wisps = clamp(elixirs.wisps, 0, 400);
        Starfall s = starfall;
        s.hour = clamp(s.hour, 0, 23);
        s.minute = clamp(s.minute, 0, 59);
        s.announceMinutes = clamp(s.announceMinutes, 0, 120);
        s.lastsMinutes = clamp(s.lastsMinutes, 5, 600);
        s.radius = clamp(s.radius, 32, 512);
        s.claimMargin = clamp(s.claimMargin, 0, 256);
        s.minDistance = Math.max(0, s.minDistance);
        s.maxDistance = Math.max(s.minDistance + 1, s.maxDistance);
        s.ores = clamp(s.ores, 1, 40);
        s.pvpDamage = Math.max(0f, Math.min(1f, s.pvpDamage));
        orders.openPerPlayer = clamp(orders.openPerPlayer, 1, 50);
        orders.days = clamp(orders.days, 1, 60);
        orders.total = clamp(orders.total, 1, 1000);
        orders.royalPerProfession = clamp(orders.royalPerProfession, 0, 10);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public ZoneId zone() {
        try {
            return ZoneId.of(timeZone);
        } catch (DateTimeException | NullPointerException e) {
            return ZoneId.systemDefault();
        }
    }

    /** The real day by the server's clock, as a number. */
    public static long today() {
        return LocalDate.now(now.zone()).toEpochDay();
    }
}
