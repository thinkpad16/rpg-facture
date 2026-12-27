package com.example.mod_template.quest;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.quest.npc.MentorNpcs;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import net.fabricmc.loader.api.FabricLoader;

/**
 * {@code config/mod_template_quests.json}: the mentors' quests. Every number and switch here is also a command
 * ({@code /profession quests …}), and a command writes the file at once, so a restart changes nothing.
 */
public final class QuestConfig {

    /** Who must pass a trial to take up a profession. */
    public enum Entry { OFF, SECOND, ALL }

    public static final List<Integer> DEFAULT_GATES = List.of(5, 20, 40, 60, 80);

    /** Everything at once. Off until the owner has placed the mentors: a gate without a mentor would lock players out. */
    public boolean enabled = false;
    /** Levels a profession stops at until its quest is done: the first is chapter 1, the second chapter 2 and so on. */
    public List<Integer> gates = new ArrayList<>(DEFAULT_GATES);
    public Entry entry = Entry.ALL;
    /** How many levels ahead experience earned at a gate is kept. */
    public int bankLevels = 3;
    /** A quest before every rank of mastery. */
    public boolean ranks = true;
    /** The high masters' own quests after level 100. */
    public boolean masters = true;
    /** Professions without quests: they grow as they always did. */
    public List<String> without = new ArrayList<>();
    /** Hiding places appear at least this far from the world's spawn, and never on claimed land. */
    public int findDistance = 200;
    /** Where the mentors stand is told to the player (in the profession menu). */
    public boolean tellPlaces = true;
    public int backupsKept = 14;
    public int backupEveryHours = 12;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static QuestConfig now = new QuestConfig();
    private static boolean unreadable;

    public static QuestConfig get() {
        return now;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("mod_template_quests.json");
    }

    /** False when the owner's file cannot be read; the settings in force then stay as they are. */
    public static boolean load() {
        Path file = file();
        unreadable = false;
        QuestConfig read = null;
        if (Files.exists(file)) {
            try {
                read = GSON.fromJson(Files.readString(file), QuestConfig.class);
            } catch (IOException | JsonParseException e) {
                ModTemplate.LOGGER.error("config/mod_template_quests.json cannot be read, the settings in force stay", e);
                unreadable = true;
                return false;
            }
        }
        now = read == null ? new QuestConfig() : read;
        now.mend();
        save();
        return true;
    }

    /** Writes the settings; a file the owner has broken by hand is kept beside the new one. */
    public static void save() {
        now.mend();
        Path file = file();
        try {
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(now));
            if (unreadable) {
                Files.move(file, file.resolveSibling(file.getFileName() + ".broken"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                unreadable = false;
            }
            Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            ModTemplate.LOGGER.error("config/mod_template_quests.json cannot be written", e);
        }
    }

    /** Sorted, without repeats, 1..99. */
    public static List<Integer> cleanGates(List<Integer> levels) {
        TreeSet<Integer> set = new TreeSet<>();
        for (Integer l : levels) {
            if (l != null && l >= 1 && l < Profession.MAX_LEVEL) {
                set.add(l);
            }
        }
        return new ArrayList<>(set);
    }

    private void mend() {
        gates = cleanGates(gates == null ? DEFAULT_GATES : gates);
        entry = entry == null ? Entry.ALL : entry;
        without = without == null ? new ArrayList<>() : new ArrayList<>(new TreeSet<>(without));
        bankLevels = Math.max(0, Math.min(20, bankLevels));
        findDistance = Math.max(0, Math.min(5000, findDistance));
        backupsKept = Math.max(1, Math.min(365, backupsKept));
        backupEveryHours = Math.max(1, Math.min(168, backupEveryHours));
    }

    /** Switched on, but there is nobody to talk to: the gates stand open until NPCs_LD is back. */
    public boolean paused() {
        return enabled && !MentorNpcs.PRESENT;
    }

    public boolean covers(Profession profession) {
        return enabled && !paused() && !without.contains(profession.id());
    }
}
