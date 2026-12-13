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
final class ProfessionUiPrefs {

    static boolean showNames;
    /** "Менше анімацій": no particles, sway, bobbing or typewriter text. */
    static boolean calm;
    static boolean seenLegend;
    static int lastProfession = 2;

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
        } catch (IOException | NumberFormatException e) {
            ModTemplate.LOGGER.warn("Could not read profession menu settings", e);
        }
    }

    static void save() {
        Properties p = new Properties();
        p.setProperty("showNames", Boolean.toString(showNames));
        p.setProperty("calm", Boolean.toString(calm));
        p.setProperty("seenLegend", Boolean.toString(seenLegend));
        p.setProperty("lastProfession", Integer.toString(lastProfession));
        try (Writer out = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
            p.store(out, "Profession menu settings");
        } catch (IOException e) {
            ModTemplate.LOGGER.warn("Could not save profession menu settings", e);
        }
    }
}
