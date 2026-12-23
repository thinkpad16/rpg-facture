package com.example.mod_template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.jeweler.GemCatalog;
import com.example.mod_template.jeweler.GemCatalog.Cut;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * The gem cut data files and their names are made from {@link GemCatalog}: run with {@code -Dregen=true}
 * ({@code gradlew test -Pregen}) to write them, otherwise they are checked against it.
 */
class GemCatalogTest {

    private static final Path DATA = Path.of("src/main/resources/data/mod_template/gem_cut");
    private static final Path LANG = Path.of("src/main/resources/assets/mod_template_gems/lang");

    private static boolean regen() {
        return Boolean.getBoolean("regen");
    }

    @Test
    void dataFilesMatchTheCatalog() throws IOException {
        Map<String, String> files = new TreeMap<>();
        Map<String, String> en = new TreeMap<>();
        Map<String, String> uk = new TreeMap<>();
        for (Cut c : GemCatalog.ALL) {
            for (int g = 0; g < 4; g++) {
                files.put(c.entry(g), GemCatalog.json(c, g, false));
                en.put("gem_cut.mod_template." + c.entry(g), GemCatalog.nameEn(c, g, false));
                uk.put("gem_cut.mod_template." + c.entry(g), GemCatalog.nameUk(c, g, false));
            }
            files.put(c.legendaryEntry(), GemCatalog.json(c, 3, true));
            en.put("gem_cut.mod_template." + c.legendaryEntry(), GemCatalog.nameEn(c, 3, true));
            uk.put("gem_cut.mod_template." + c.legendaryEntry(), GemCatalog.nameUk(c, 3, true));
        }
        if (regen()) {
            Files.createDirectories(DATA);
            try (var old = Files.list(DATA)) {
                for (Path p : old.toList()) {
                    Files.delete(p);
                }
            }
            for (var e : files.entrySet()) {
                Files.writeString(DATA.resolve(e.getKey() + ".json"), e.getValue(), StandardCharsets.UTF_8);
            }
            Files.createDirectories(LANG);
            Files.writeString(LANG.resolve("en_us.json"), lang(en), StandardCharsets.UTF_8);
            Files.writeString(LANG.resolve("uk_ua.json"), lang(uk), StandardCharsets.UTF_8);
        }
        try (var all = Files.list(DATA)) {
            assertEquals(files.size(), all.count(), "gem_cut files: run gradlew test -Pregen");
        }
        for (var e : files.entrySet()) {
            assertEquals(e.getValue(), Files.readString(DATA.resolve(e.getKey() + ".json"), StandardCharsets.UTF_8), e.getKey());
        }
        assertEquals(lang(en), Files.readString(LANG.resolve("en_us.json"), StandardCharsets.UTF_8));
        assertEquals(lang(uk), Files.readString(LANG.resolve("uk_ua.json"), StandardCharsets.UTF_8));
    }

    private static String lang(Map<String, String> m) {
        StringBuilder b = new StringBuilder("{\n");
        int i = 0;
        for (var e : m.entrySet()) {
            b.append("  \"").append(e.getKey()).append("\": \"").append(e.getValue().replace("\"", "\\\"")).append('"')
                .append(++i < m.size() ? ",\n" : "\n");
        }
        return b.append("}\n").toString();
    }

    @Test
    void cutsAreUniqueAndPaired() {
        Set<String> ids = new HashSet<>();
        for (Cut c : GemCatalog.ALL) {
            assertTrue(ids.add(c.id()), c.id());
            Cut p = GemCatalog.pair(c);
            assertNotNull(p);
            assertEquals(c.stone(), p.stone());
            assertTrue(p != c, "a legendary cut's second face is another cut: " + c.id());
            assertEquals(c, GemCatalog.parse(c.entry(2)).cut());
            assertTrue(GemCatalog.parse(c.legendaryEntry()).legendary());
        }
        assertEquals(46, GemCatalog.ALL.size());
    }

    /** One stone's ★★★★ gem never gives more than its ceiling, so a single gem can't break the balance alone. */
    @Test
    void oneGemStaysUnderItsCeiling() {
        for (Cut c : GemCatalog.ALL) {
            double best = Math.abs(c.value(3));
            assertTrue(best <= c.group().cap * 0.5 + 1e-9, c.id() + " ★★★★ " + best + " vs cap " + c.group().cap);
        }
    }
}
