package com.example.mod_template.ledger;

import com.example.mod_template.ModTemplate;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.jetbrains.annotations.Nullable;

/**
 * The files behind {@link PlayerLedger}: {@code players/<uuid>.json}, {@code backups/<time>.zip} and {@code log/<month>.log}
 * under {@code <world>/mod_template}. A file is written beside the old one, forced to the disk and only then put in its
 * place, and the one before it stays as {@code .bak}: a power cut at any moment leaves a whole file.
 *
 * <p>All writing goes through one thread in order, so the game never waits for the disk.
 */
public final class LedgerFiles {

    private final Path root;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "mod_template ledger");
        t.setDaemon(true);
        return t;
    });
    /** What is still on its way to the disk. */
    private final Map<UUID, String> coming = new ConcurrentHashMap<>();

    public LedgerFiles(Path root) {
        this.root = root;
    }

    private Path players() {
        return root.resolve("players");
    }

    public Path backups() {
        return root.resolve("backups");
    }

    public void write(UUID id, String json) {
        coming.put(id, json);
        writer.execute(() -> {
            try {
                put(players().resolve(id + ".json"), json);
            } catch (IOException e) {
                ModTemplate.LOGGER.error("The ledger of {} could not be written", id, e);
            }
            coming.remove(id, json);
        });
    }

    static void put(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (FileChannel out = FileChannel.open(tmp, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            ByteBuffer bytes = ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
            while (bytes.hasRemaining()) {
                out.write(bytes);
            }
            out.force(true);
        }
        if (Files.exists(file)) {
            Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
        }
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** The newest file {@code good} accepts: the one on its way, the one on the disk, or the one before it. */
    @Nullable
    public String read(UUID id, Predicate<String> good) {
        String fresh = coming.get(id);
        if (fresh != null) {
            return fresh;
        }
        Path file = players().resolve(id + ".json");
        for (Path p : List.of(file, file.resolveSibling(file.getFileName() + ".bak"))) {
            if (Files.exists(p)) {
                try {
                    String text = Files.readString(p);
                    if (good.test(text)) {
                        return text;
                    }
                    ModTemplate.LOGGER.error("The ledger {} is broken, the one before it is tried", p);
                } catch (IOException e) {
                    ModTemplate.LOGGER.error("The ledger {} cannot be read, the one before it is tried", p, e);
                }
            }
        }
        return null;
    }

    public List<UUID> known() {
        if (!Files.isDirectory(players())) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(players())) {
            return files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json"))
                .map(n -> uuid(n.substring(0, n.length() - 5))).filter(java.util.Objects::nonNull).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    @Nullable
    private static UUID uuid(String s) {
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public void log(String line) {
        writer.execute(() -> {
            Path file = root.resolve("log").resolve(java.time.LocalDate.now().toString().substring(0, 7) + ".log");
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                ModTemplate.LOGGER.warn("The ledger's log could not be written", e);
            }
        });
    }

    /** The last lines about a player, from this month's log and the one before. */
    public List<String> logOf(String name, int lines) {
        flush();
        java.util.ArrayDeque<String> last = new java.util.ArrayDeque<>();
        Path dir = root.resolve("log");
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            List<Path> months = files.sorted().toList();
            for (Path m : months.subList(Math.max(0, months.size() - 2), months.size())) {
                try (Stream<String> all = Files.lines(m)) {
                    all.filter(l -> l.contains(" " + name + ": ")).forEach(l -> {
                        last.add(l);
                        if (last.size() > lines) {
                            last.removeFirst();
                        }
                    });
                }
            }
        } catch (IOException | java.io.UncheckedIOException e) {
            ModTemplate.LOGGER.warn("The ledger's log could not be read", e);
        }
        return List.copyOf(last);
    }

    /** Packs all players' files; {@code then} hears the name, or null when it failed. Old backups beyond {@code keep} go. */
    public void backup(String name, int keep, java.util.function.Consumer<String> then) {
        writer.execute(() -> {
            String made = null;
            try {
                Files.createDirectories(backups());
                Path tmp = backups().resolve(name + ".tmp");
                try (OutputStream out = Files.newOutputStream(tmp); ZipOutputStream zip = new ZipOutputStream(out)) {
                    for (UUID id : known()) {
                        zip.putNextEntry(new ZipEntry(id + ".json"));
                        Files.copy(players().resolve(id + ".json"), zip);
                        zip.closeEntry();
                    }
                }
                Files.move(tmp, backups().resolve(name + ".zip"), StandardCopyOption.REPLACE_EXISTING);
                made = name;
                List<String> all = backupNames();
                for (String old : all.subList(Math.min(keep, all.size()), all.size())) {
                    Files.deleteIfExists(backups().resolve(old + ".zip"));
                }
            } catch (IOException e) {
                ModTemplate.LOGGER.error("The professions could not be backed up", e);
            }
            then.accept(made);
        });
    }

    /** Newest first. */
    public List<String> backupNames() {
        if (!Files.isDirectory(backups())) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(backups())) {
            return files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".zip"))
                .map(n -> n.substring(0, n.length() - 4)).sorted(Comparator.reverseOrder()).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    @Nullable
    public String fromBackup(String name, UUID id) {
        if (!backupNames().contains(name)) {
            return null;
        }
        try (InputStream in = Files.newInputStream(backups().resolve(name + ".zip")); ZipInputStream zip = new ZipInputStream(in)) {
            for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                if (e.getName().equals(id + ".json")) {
                    return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        } catch (IOException e) {
            ModTemplate.LOGGER.error("The backup {} cannot be read", name, e);
        }
        return null;
    }

    /** Waits until everything asked for so far is on the disk. */
    public void flush() {
        try {
            writer.submit(() -> { }).get(20, TimeUnit.SECONDS);
        } catch (Exception e) {
            ModTemplate.LOGGER.error("The ledger is still being written", e);
        }
    }

    public void close() {
        writer.shutdown();
        try {
            if (!writer.awaitTermination(30, TimeUnit.SECONDS)) {
                ModTemplate.LOGGER.error("The ledger was not written to the end in 30 seconds");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
