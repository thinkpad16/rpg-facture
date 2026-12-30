package com.example.mod_template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.Test;

/** Every sound the code asks for is written in sounds.json, plays something that exists and has its subtitle. */
class ModSoundsTest {

    private static final Path ASSETS = Path.of("src/main/resources/assets/mod_template");

    @Test
    void everySoundPlaysSomethingAndSaysWhat() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        JsonObject sounds = JsonParser.parseString(Files.readString(ASSETS.resolve("sounds.json"))).getAsJsonObject();
        assertEquals(declared(), new TreeSet<>(sounds.keySet()));
        JsonObject uk = JsonParser.parseString(Files.readString(ASSETS.resolve("lang/uk_ua.json"))).getAsJsonObject();
        JsonObject en = JsonParser.parseString(Files.readString(ASSETS.resolve("lang/en_us.json"))).getAsJsonObject();
        for (String id : sounds.keySet()) {
            JsonObject sound = sounds.getAsJsonObject(id);
            String subtitle = sound.get("subtitle").getAsString();
            assertTrue(uk.has(subtitle) && en.has(subtitle), subtitle);
            assertTrue(!sound.getAsJsonArray("sounds").isEmpty(), id + " plays nothing");
            for (JsonElement e : sound.getAsJsonArray("sounds")) {
                if (e.isJsonObject() && e.getAsJsonObject().has("type")) {
                    String of = e.getAsJsonObject().get("name").getAsString();
                    assertTrue(BuiltInRegistries.SOUND_EVENT.containsKey(ResourceLocation.parse(of)), id + ": no sound " + of);
                } else {
                    String file = (e.isJsonObject() ? e.getAsJsonObject().get("name") : e).getAsString();
                    assertTrue(file.startsWith("mod_template:")
                        && Files.exists(ASSETS.resolve("sounds/" + file.substring("mod_template:".length()) + ".ogg")), id + ": " + file);
                }
            }
        }
    }

    /** Every recording is Ogg Vorbis with one channel (two would not fade with distance) and is played by some event. */
    @Test
    void recordingsAreMonoAndUsed() throws Exception {
        String sounds = Files.readString(ASSETS.resolve("sounds.json"));
        Path dir = ASSETS.resolve("sounds");
        try (Stream<Path> files = Files.walk(dir)) {
            for (Path p : files.filter(Files::isRegularFile).toList()) {
                String name = dir.relativize(p).toString().replace('\\', '/');
                assertTrue(name.endsWith(".ogg") && sounds.contains("\"mod_template:" + name.replace(".ogg", "") + "\""), name + " is not played");
                byte[] b = Files.readAllBytes(p);
                String head = new String(b, 0, 40, java.nio.charset.StandardCharsets.ISO_8859_1);
                assertTrue(head.startsWith("OggS") && head.startsWith("\u0001vorbis", 28), name + " is not Ogg Vorbis");
                assertEquals(1, b[39], name + " is not mono");
            }
        }
    }

    /** The names in ModSounds and every name the code plays by word. */
    private static Set<String> declared() throws Exception {
        String code = Files.readString(Path.of("src/main/java/com/example/mod_template/registry/ModSounds.java"));
        Set<String> out = new TreeSet<>();
        Matcher m = Pattern.compile("= sound\\(\"([a-z._]+)\"\\)").matcher(code);
        while (m.find()) {
            out.add(m.group(1));
        }
        // for (String id : new String[] {"stir", …}) { sound("craft." + id); }
        Matcher lists = Pattern.compile("new String\\[\\] \\{([^}]*)\\}\\) \\{\\s*sound\\(\"([a-z]+\\.)\" \\+ id\\)").matcher(code);
        while (lists.find()) {
            m = Pattern.compile("\"([a-z_]+)\"").matcher(lists.group(1));
            while (m.find()) {
                out.add(lists.group(2) + m.group(1));
            }
        }
        for (String root : new String[] {"src/main/java", "src/client/java"}) {
            try (Stream<Path> files = Files.walk(Path.of(root))) {
                for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                    m = Pattern.compile("(?:ModSounds\\.get|cue|sound)\\(\"((?:craft|brew|forge|seal|mining)\\.[a-z_]+)\"").matcher(Files.readString(p));
                    while (m.find()) {
                        assertTrue(out.contains(m.group(1)), p + " plays the unknown " + m.group(1));
                    }
                }
            }
        }
        return out;
    }
}
