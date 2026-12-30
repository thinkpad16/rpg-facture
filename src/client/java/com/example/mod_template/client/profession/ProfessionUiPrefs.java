package com.example.mod_template.client.profession;

import com.example.mod_template.ModTemplate;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** Personal settings of the profession menu, kept in config/mod_template_professions_ui.properties. */
public final class ProfessionUiPrefs {

    static boolean showNames;
    /** "Менше анімацій": no particles, sway, bobbing or typewriter text. */
    static boolean calm;
    static boolean seenLegend;
    static int lastProfession = 2;
    /** The picture of the next step over the alchemy table's pot. */
    private static boolean brewHints = true;
    /** The recipes this player has marked in the alchemist's book. */
    private static final java.util.Set<String> BREW_PINS = new java.util.LinkedHashSet<>();

    /** The tasks of a mentor's quest stay on the screen all the time. */
    private static boolean questsPinned;

    private static boolean loaded;

    private ProfessionUiPrefs() {
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("mod_template_professions_ui.properties");
    }

    static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        Path path = file();
        if (!Files.exists(path)) {
            return;
        }
        Properties p = new Properties();
        try (Reader in = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            p.load(in);
            showNames = Boolean.parseBoolean(p.getProperty("showNames", "false"));
            calm = Boolean.parseBoolean(p.getProperty("calm", "false"));
            seenLegend = Boolean.parseBoolean(p.getProperty("seenLegend", "false"));
            lastProfession = Integer.parseInt(p.getProperty("lastProfession", "2"));
            questsPinned = Boolean.parseBoolean(p.getProperty("questsPinned", "false"));
            brewHints = Boolean.parseBoolean(p.getProperty("brewHints", "true"));
            for (String id : p.getProperty("brewPins", "").split(",")) {
                if (!id.isBlank()) {
                    BREW_PINS.add(id.trim());
                }
            }
        } catch (IOException | NumberFormatException e) {
            ModTemplate.LOGGER.warn("Could not read profession menu settings", e);
        }
    }

    public static boolean calm() {
        load();
        return calm;
    }

    public static boolean questsPinned() {
        load();
        return questsPinned;
    }

    static void pinQuests() {
        questsPinned = !questsPinned;
        save();
    }

    public static boolean brewHints() {
        load();
        return brewHints;
    }

    public static void setBrewHints(boolean on) {
        load();
        brewHints = on;
        save();
    }

    public static boolean brewPinned(String recipe) {
        load();
        return BREW_PINS.contains(recipe);
    }

    /** Everything marked in the book, in the order it was marked. */
    public static java.util.List<String> brewPins() {
        load();
        return java.util.List.copyOf(BREW_PINS);
    }

    /** Marks a recipe in the book, or takes the mark off. */
    public static void pinBrew(String recipe) {
        load();
        if (!BREW_PINS.remove(recipe)) {
            BREW_PINS.add(recipe);
        }
        save();
    }

    static void save() {
        Properties p = new Properties();
        p.setProperty("showNames", Boolean.toString(showNames));
        p.setProperty("calm", Boolean.toString(calm));
        p.setProperty("seenLegend", Boolean.toString(seenLegend));
        p.setProperty("lastProfession", Integer.toString(lastProfession));
        p.setProperty("questsPinned", Boolean.toString(questsPinned));
        p.setProperty("brewHints", Boolean.toString(brewHints));
        p.setProperty("brewPins", String.join(",", BREW_PINS));
        try (Writer out = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
            p.store(out, "Profession menu settings");
        } catch (IOException e) {
            ModTemplate.LOGGER.warn("Could not save profession menu settings", e);
        }
    }
}
