package com.example.mod_template.ledger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LedgerFilesTest {

    @Test
    void aBrokenFileGivesWayToTheOneBefore(@TempDir Path dir) throws Exception {
        LedgerFiles files = new LedgerFiles(dir);
        UUID id = UUID.randomUUID();
        files.write(id, "{\"n\":1}");
        files.write(id, "{\"n\":2}");
        files.flush();
        assertEquals("{\"n\":2}", files.read(id, s -> s.endsWith("}")));
        Files.writeString(dir.resolve("players").resolve(id + ".json"), "{\"n\":");
        assertEquals("{\"n\":1}", files.read(id, s -> s.endsWith("}")));
        assertEquals(List.of(id), files.known());
        files.close();
    }

    @Test
    void backupsAreKeptAndReadBack(@TempDir Path dir) {
        LedgerFiles files = new LedgerFiles(dir);
        UUID id = UUID.randomUUID();
        AtomicReference<String> made = new AtomicReference<>();
        for (int i = 1; i <= 4; i++) {
            files.write(id, "v" + i);
            files.backup("2026-12-0" + i, 3, made::set);
        }
        files.flush();
        assertEquals("2026-12-04", made.get());
        assertEquals(List.of("2026-12-04", "2026-12-03", "2026-12-02"), files.backupNames());
        assertEquals("v2", files.fromBackup("2026-12-02", id));
        assertNull(files.fromBackup("2026-12-01", id));
        assertNull(files.fromBackup("2026-12-02", UUID.randomUUID()));
        files.log("2026-12-26 10:00 Olha: gate_1");
        files.log("2026-12-26 10:01 Ihor: gate_2");
        assertEquals(List.of("2026-12-26 10:00 Olha: gate_1"), files.logOf("Olha", 5));
        files.close();
    }
}
