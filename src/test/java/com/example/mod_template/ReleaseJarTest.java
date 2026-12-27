package com.example.mod_template;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** The released jar has no test classes, so nothing that is in it may name one. */
class ReleaseJarTest {

    @Test
    void theGameDoesNotNeedTheTestTools() throws Exception {
        List<String> dev = Files.readAllLines(Path.of("gradle/dev-classes.txt")).stream()
            .filter(l -> !l.isBlank() && !l.startsWith("#")).toList();
        for (String c : dev) {
            assertTrue(Files.exists(Path.of("src/main/java/" + c + ".java")) || Files.exists(Path.of("src/client/java/" + c + ".java")),
                "gradle/dev-classes.txt names the missing " + c);
        }
        Pattern names = Pattern.compile(dev.stream().map(c -> c.substring(c.lastIndexOf('/') + 1))
            .collect(Collectors.joining("|", "\\b(", ")\\b")));
        for (String root : new String[] {"src/main/java", "src/client/java"}) {
            try (Stream<Path> files = Files.walk(Path.of(root))) {
                for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                    String id = Path.of(root).relativize(p).toString().replace('\\', '/').replace(".java", "");
                    if (dev.contains(id) || id.endsWith("/DevHooks")) {
                        continue;
                    }
                    String code = Files.readString(p).replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
                    assertFalse(names.matcher(code).find(), id + " names a test class");
                }
            }
        }
        for (String mixins : new String[] {"src/main/resources", "src/client/resources"}) {
            try (Stream<Path> files = Files.walk(Path.of(mixins), 1)) {
                for (Path p : files.filter(f -> f.toString().endsWith(".json")).toList()) {
                    assertFalse(names.matcher(Files.readString(p)).find(), p + " names a test class");
                }
            }
        }
    }
}
