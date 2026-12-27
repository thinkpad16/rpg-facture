package com.example.mod_template.ledger;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.AlchemistData;
import com.example.mod_template.gather.GathererData;
import com.example.mod_template.jeweler.JewelerData;
import com.example.mod_template.mining.MinerData;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.quest.QuestConfig;
import com.example.mod_template.quest.QuestLog;
import com.example.mod_template.quest.QuestService;
import com.example.mod_template.smith.SmithData;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;

/**
 * A second, quicker record of what players achieved in the professions. The game writes a player's file only every few
 * minutes; this one is written a few seconds after every change, and at once when a quest moves on. Each writing has a
 * number, kept in both: if the ledger's is higher when the player comes back, the server went down in between, and the
 * ledger's word stands.
 *
 * <p>Bags and chests are left to the game on purpose. Saving a bag more often than the chests around it would lose or
 * double things after a crash; so they go back together, and what a quest gave in between is given again.
 */
public final class PlayerLedger {

    private static final AttachmentType<Long> NUMBER = AttachmentRegistry.create(ModTemplate.id("ledger_number"),
        b -> b.persistent(Codec.LONG).copyOnDeath());
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final DateTimeFormatter LOG_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter BACKUP_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    private record Kept<T>(AttachmentType<T> type, Codec<T> codec) {
        @Nullable
        JsonElement read(ServerPlayer p) {
            T now = p.getAttached(type);
            return now == null ? null : codec.encodeStart(JsonOps.INSTANCE, now).getOrThrow();
        }

        void write(ServerPlayer p, JsonElement json) {
            p.setAttached(type, codec.parse(JsonOps.INSTANCE, json).getOrThrow());
        }
    }

    private static final Map<String, Kept<?>> KEPT = new LinkedHashMap<>();
    private static final Set<UUID> CHANGED = new HashSet<>();
    private static final Map<UUID, String> LAST = new HashMap<>();
    /** Everybody with a record, by name: read from the disk once, when the server starts. */
    private static final Map<UUID, String> NAMES = new LinkedHashMap<>();
    @Nullable
    private static LedgerFiles files;
    private static long nextBackup;

    /** An offline player's record an admin may change. */
    public record Record(PlayerProfessions professions, QuestLog quests) {
    }

    private PlayerLedger() {
    }

    public static void init() {
        KEPT.put("professions", new Kept<>(ProfessionService.PROGRESS, PlayerProfessions.CODEC));
        KEPT.put("quests", new Kept<>(QuestLog.ATTACHMENT, QuestLog.CODEC));
        KEPT.put("smith", new Kept<>(SmithData.ATTACHMENT, SmithData.CODEC));
        KEPT.put("jeweler", new Kept<>(JewelerData.ATTACHMENT, JewelerData.CODEC));
        KEPT.put("miner", new Kept<>(MinerData.ATTACHMENT, MinerData.CODEC));
        KEPT.put("gatherer", new Kept<>(GathererData.ATTACHMENT, GathererData.CODEC));
        KEPT.put("alchemist", new Kept<>(AlchemistData.ATTACHMENT, AlchemistData.CODEC));

        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            files = new LedgerFiles(server.getWorldPath(LevelResource.ROOT).resolve("mod_template"));
            nextBackup = 0;
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            for (UUID id : files.known()) {
                JsonObject file = file(id);
                if (file != null && file.has("name")) {
                    NAMES.put(id, file.get("name").getAsString());
                }
            }
            backup(name -> { });
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> joined(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            now(handler.getPlayer());
            CHANGED.remove(handler.getPlayer().getUUID());
            LAST.remove(handler.getPlayer().getUUID());
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> server.getPlayerList().getPlayers().forEach(PlayerLedger::now));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            if (files != null) {
                files.close();
                files = null;
            }
            CHANGED.clear();
            LAST.clear();
            NAMES.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int t = server.getTickCount();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                // changed: within five seconds; and everybody once a minute, for what nobody reported
                if ((t + p.getId()) % 1200 == 0 || (t + p.getId()) % 100 == 0 && CHANGED.contains(p.getUUID())) {
                    now(p);
                }
            }
            if (nextBackup > 0 && System.currentTimeMillis() >= nextBackup) {
                backup(name -> { });
            }
        });
    }

    /** Something changed: it will be written within a few seconds. */
    public static void touch(ServerPlayer p) {
        CHANGED.add(p.getUUID());
    }

    /** Writes the player's record now, unless it is the same as the last one. */
    public static void now(ServerPlayer p) {
        CHANGED.remove(p.getUUID());
        if (files == null || p instanceof net.fabricmc.fabric.api.entity.FakePlayer) {
            return;
        }
        try {
            JsonObject data = new JsonObject();
            KEPT.forEach((key, kept) -> {
                JsonElement one = kept.read(p);
                if (one != null) {
                    data.add(key, one);
                }
            });
            String text = GSON.toJson(data);
            if (text.equals(LAST.put(p.getUUID(), text))) {
                return;
            }
            long number = number(p) + 1;
            p.setAttached(NUMBER, number);
            NAMES.put(p.getUUID(), p.getGameProfile().getName());
            files.write(p.getUUID(), wrap(number, p.getGameProfile().getName(), data));
        } catch (RuntimeException e) {
            ModTemplate.LOGGER.error("The ledger of {} could not be made", p.getGameProfile().getName(), e);
        }
    }

    private static String wrap(long number, String name, JsonObject data) {
        JsonObject all = new JsonObject();
        all.addProperty("number", number);
        all.addProperty("name", name);
        all.addProperty("saved", LocalDateTime.now().format(LOG_TIME));
        all.add("data", data);
        return GSON.toJson(all);
    }

    private static long number(ServerPlayer p) {
        Long n = p.getAttached(NUMBER);
        return n == null ? 0 : n;
    }

    private static boolean whole(String text) {
        try {
            JsonObject o = JsonParser.parseString(text).getAsJsonObject();
            return o.has("number") && o.has("data");
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Nullable
    private static JsonObject file(UUID id) {
        String text = files == null ? null : files.read(id, PlayerLedger::whole);
        return text == null ? null : JsonParser.parseString(text).getAsJsonObject();
    }

    private static void joined(ServerPlayer p) {
        try {
            JsonObject file = file(p.getUUID());
            if (file == null || file.get("number").getAsLong() <= number(p)) {
                return;
            }
            put(p, file);
            event(p, "record " + file.get("number").getAsLong() + " put back (" + file.get("saved").getAsString() + ")");
            ModTemplate.LOGGER.info("The professions of {} were newer in the ledger and are put back", p.getGameProfile().getName());
        } catch (RuntimeException e) {
            // whatever is in the player's own file stays; the ledger's file is not touched until something changes
            ModTemplate.LOGGER.error("The ledger of {} could not be read back", p.getGameProfile().getName(), e);
        }
    }

    private static void put(ServerPlayer p, JsonObject file) {
        QuestLog bagKnows = QuestLog.CODEC.parse(JsonOps.INSTANCE,
            QuestLog.CODEC.encodeStart(JsonOps.INSTANCE, QuestLog.of(p)).getOrThrow()).getOrThrow();
        JsonObject data = file.getAsJsonObject("data");
        KEPT.forEach((key, kept) -> {
            if (data.has(key)) {
                kept.write(p, data.get(key));
            }
        });
        p.setAttached(NUMBER, Math.max(number(p), file.get("number").getAsLong()));
        LAST.remove(p.getUUID());
        QuestService.restored(p, bagKnows);
    }

    // ------------------------------------------------------------------ for admins

    public static void event(ServerPlayer p, String what) {
        event(p.getGameProfile().getName(), what);
    }

    /** One line in {@code log/<month>.log}: when, who, what. */
    public static void event(String player, String what) {
        if (files != null) {
            files.log(LocalDateTime.now().format(LOG_TIME) + " " + player + ": " + what);
        }
    }

    public static List<String> log(String player, int lines) {
        return files == null ? List.of() : files.logOf(player, lines);
    }

    /** The record of a player who is away, null when they have none yet. */
    @Nullable
    public static Record peek(UUID id) {
        try {
            JsonObject file = file(id);
            return file == null ? null : record(file.getAsJsonObject("data"));
        } catch (RuntimeException e) {
            ModTemplate.LOGGER.error("The ledger {} cannot be read", id, e);
            return null;
        }
    }

    private static Record record(JsonObject data) {
        return new Record(
            data.has("professions") ? PlayerProfessions.CODEC.parse(JsonOps.INSTANCE, data.get("professions")).getOrThrow() : new PlayerProfessions(),
            data.has("quests") ? QuestLog.CODEC.parse(JsonOps.INSTANCE, data.get("quests")).getOrThrow() : new QuestLog());
    }

    /** Changes the record of a player who is away; it is theirs when they come in. False when they have none yet. */
    public static boolean edit(UUID id, Consumer<Record> change) {
        JsonObject file = file(id);
        if (file == null || files == null) {
            return false;
        }
        JsonObject data = file.getAsJsonObject("data");
        Record r = record(data);
        change.accept(r);
        data.add("professions", PlayerProfessions.CODEC.encodeStart(JsonOps.INSTANCE, r.professions()).getOrThrow());
        data.add("quests", QuestLog.CODEC.encodeStart(JsonOps.INSTANCE, r.quests()).getOrThrow());
        files.write(id, wrap(file.get("number").getAsLong() + 1, file.get("name").getAsString(), data));
        return true;
    }

    /** All players with a record: id → name. */
    public static Map<UUID, String> known() {
        return java.util.Collections.unmodifiableMap(NAMES);
    }

    public static void saveAll(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(PlayerLedger::now);
        if (files != null) {
            files.flush();
        }
    }

    /** Packs all records now; {@code then} hears the name (null: it failed) on the writer's thread. */
    public static void backup(Consumer<String> then) {
        if (files == null) {
            then.accept(null);
            return;
        }
        nextBackup = System.currentTimeMillis() + QuestConfig.get().backupEveryHours * 3_600_000L;
        files.backup(LocalDateTime.now().format(BACKUP_TIME), QuestConfig.get().backupsKept, then);
    }

    public static List<String> backups() {
        return files == null ? List.of() : files.backupNames();
    }

    /** Puts a player's professions and quests back as they were in a backup. False when it knows nothing of them. */
    public static boolean restore(MinecraftServer server, UUID id, String backup) {
        String text = files == null ? null : files.fromBackup(backup, id);
        if (text == null || !whole(text)) {
            return false;
        }
        JsonObject old = JsonParser.parseString(text).getAsJsonObject();
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (p != null) {
            JsonObject data = old.getAsJsonObject("data");
            KEPT.forEach((key, kept) -> {
                if (data.has(key)) {
                    kept.write(p, data.get(key));
                }
            });
            LAST.remove(id);
            event(p, "restored from backup " + backup);
            now(p);
            ProfessionService.changed(p);
            QuestService.releaseAll(p);
            QuestService.refresh(p);
            return true;
        }
        JsonObject current = file(id);
        long number = Math.max(old.get("number").getAsLong(), current == null ? 0 : current.get("number").getAsLong()) + 1;
        files.write(id, wrap(number, old.get("name").getAsString(), old.getAsJsonObject("data")));
        event(old.get("name").getAsString(), "restored from backup " + backup);
        return true;
    }
}
