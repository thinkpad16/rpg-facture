package com.example.mod_template.config;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.net.OreConfigSyncPayload;
import com.example.mod_template.ore.RpgOreTier;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Manages live hot-reloadable configuration for all 5 RPG ore tiers and global minigame rules.
 * <p>
 * Supports BOTH:
 * <ol>
 *   <li>Local JSON config file: {@code config/mod_template.json} (auto-generated on first launch).</li>
 *   <li>Datapack JSON overrides: {@code data/<namespace>/rpg_ores/_global.json} and
 *       {@code data/<namespace>/rpg_ores/<tier>.json} ({@code sunbrass}, {@code glacite},
 *       {@code verdantite}, {@code astralite}, {@code draconite}), hot-reloaded via {@code /reload}.</li>
 * </ol>
 * Changes sync automatically from server to every connected client on join and on reload!
 */
public final class OreSettingsManager {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String DATAPACK_DIR = "rpg_ores";
    private static final ResourceLocation RELOAD_ID = ModTemplate.id("rpg_ore_settings");

    /** Immutable snapshot published atomically across server/client threads. */
    public record Snapshot(OreGlobalSettings global, EnumMap<RpgOreTier, OreTierSettings> tiers) {
        public static Snapshot defaults() {
            EnumMap<RpgOreTier, OreTierSettings> map = new EnumMap<>(RpgOreTier.class);
            for (RpgOreTier tier : RpgOreTier.values()) {
                map.put(tier, OreTierSettings.defaultsFor(tier));
            }
            return new Snapshot(OreGlobalSettings.DEFAULTS, map);
        }

        public OreTierSettings tier(RpgOreTier tier) {
            OreTierSettings s = tiers.get(tier);
            return s != null ? s : OreTierSettings.defaultsFor(tier);
        }
    }

    private static volatile Snapshot active = Snapshot.defaults();
    private static volatile Snapshot localConfigCache = Snapshot.defaults();
    private static volatile ResourceManager lastResourceManager;
    private static final AtomicInteger REVISION = new AtomicInteger(1);

    private OreSettingsManager() { }

    public static OreGlobalSettings global() {
        return active.global();
    }

    public static OreTierSettings tier(RpgOreTier tier) {
        return active.tier(tier);
    }

    public static Snapshot snapshot() {
        return active;
    }

    public static int revision() {
        return REVISION.get();
    }

    public static Path configFilePath() {
        return FabricLoader.getInstance().getConfigDir().resolve(ModTemplate.MOD_ID + ".json");
    }

    public static void init() {
        loadOrCreateLocalConfig();

        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return RELOAD_ID;
            }

            @Override
            public void onResourceManagerReload(ResourceManager resourceManager) {
                lastResourceManager = resourceManager;
                reloadAll(resourceManager);
            }
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
            ServerPlayNetworking.send(handler.getPlayer(), OreConfigSyncPayload.fromSnapshot(active))
        );

        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
            if (success) {
                syncAllPlayers(server);
            }
        });
    }

    /** Reloads {@code config/mod_template.json} + datapacks and syncs all connected players immediately. */
    public static void reloadAndSync(MinecraftServer server) {
        if (lastResourceManager != null) {
            reloadAll(lastResourceManager);
        } else {
            loadOrCreateLocalConfig();
            publish(localConfigCache);
        }
        syncAllPlayers(server);
    }

    public static void syncAllPlayers(MinecraftServer server) {
        if (server == null) {
            return;
        }
        OreConfigSyncPayload packet = OreConfigSyncPayload.fromSnapshot(active);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    /** Called on the client when receiving {@link OreConfigSyncPayload} from the server. */
    public static void applyClientSynced(OreGlobalSettings global, EnumMap<RpgOreTier, OreTierSettings> tiers) {
        EnumMap<RpgOreTier, OreTierSettings> safe = new EnumMap<>(RpgOreTier.class);
        for (RpgOreTier t : RpgOreTier.values()) {
            OreTierSettings s = tiers.get(t);
            safe.put(t, s != null ? s : OreTierSettings.defaultsFor(t));
        }
        publish(new Snapshot(global != null ? global : OreGlobalSettings.DEFAULTS, safe));
    }

    /** Restores local config snapshot on client disconnect. */
    public static void restoreLocalConfigOnClientDisconnect() {
        publish(localConfigCache);
    }

    /** Resets to built-in defaults (useful in headless JUnit tests). */
    public static void resetToDefaultsForTests() {
        publish(Snapshot.defaults());
    }

    /** Directly installs a custom snapshot (useful in headless JUnit tests). */
    public static void installForTests(OreGlobalSettings global, EnumMap<RpgOreTier, OreTierSettings> tiers) {
        applyClientSynced(global, tiers);
    }

    private static void publish(Snapshot next) {
        active = next;
        REVISION.incrementAndGet();
    }

    /** Loads (or auto-generates) {@code config/mod_template.json}. */
    public static void loadOrCreateLocalConfig() {
        Snapshot defaults = Snapshot.defaults();
        Path path = configFilePath();
        try {
            if (!Files.exists(path)) {
                Files.createDirectories(path.getParent());
                Files.writeString(path, GSON.toJson(buildDefaultConfigJson(defaults)) + "\n", StandardCharsets.UTF_8);
                ModTemplate.LOGGER.info("Created default RPG ore config at {}", path);
                localConfigCache = defaults;
                publish(defaults);
                return;
            }
            String text = Files.readString(path, StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject()) {
                ModTemplate.LOGGER.warn("Config {} is not a JSON object; using defaults.", path);
                localConfigCache = defaults;
                publish(defaults);
                return;
            }
            Snapshot loaded = parseCombinedConfigJson(defaults, parsed.getAsJsonObject());
            localConfigCache = loaded;
            publish(loaded);
        } catch (Exception ex) {
            ModTemplate.LOGGER.error("Failed reading config {}: {}", path, ex.getMessage());
            localConfigCache = defaults;
            publish(defaults);
        }
    }

    /**
     * Merges Built-in Defaults -> Built-in Mod Datapack JSONs -> Local {@code config/mod_template.json}
     * -> External User Datapacks (unless {@code config_overrides_datapacks} is true, in which case local
     * config is applied last).
     */
    private static void reloadAll(ResourceManager resourceManager) {
        loadOrCreateLocalConfig();
        Snapshot localCfg = localConfigCache;
        boolean configWins = localCfg.global().configOverridesDatapacks();

        // Start from built-in defaults
        OreGlobalSettings global = OreGlobalSettings.DEFAULTS;
        EnumMap<RpgOreTier, OreTierSettings> tiers = new EnumMap<>(RpgOreTier.class);
        for (RpgOreTier t : RpgOreTier.values()) {
            tiers.put(t, OreTierSettings.defaultsFor(t));
        }

        // Collect all rpg_ores/*.json across all namespaces in pack order
        Map<ResourceLocation, List<Resource>> stacks = resourceManager.listResourceStacks(
            DATAPACK_DIR,
            id -> id.getPath().endsWith(".json")
        );

        // Pass 1: Built-in mod pack resources (base datapack layer)
        global = applyDatapackLayer(global, tiers, stacks, true);

        // Pass 2: Apply local config/mod_template.json before external datapacks (default)
        if (!configWins) {
            global = applyLocalOverrides(localCfg, global, tiers);
        }

        // Pass 3: External user datapacks (world/datapacks/*) override cleanly!
        global = applyDatapackLayer(global, tiers, stacks, false);

        // Optional Pass 4: If admin set config_overrides_datapacks=true, config/mod_template.json wins last
        if (configWins) {
            global = applyLocalOverrides(localCfg, global, tiers);
        }

        publish(new Snapshot(global, tiers));
        ModTemplate.LOGGER.info(
            "Loaded RPG ore settings (revision {}, configOverridesDatapacks={})",
            REVISION.get(),
            global.configOverridesDatapacks()
        );
    }

    private static OreGlobalSettings applyLocalOverrides(
        Snapshot localCfg,
        OreGlobalSettings baseGlobal,
        EnumMap<RpgOreTier, OreTierSettings> tiers
    ) {
        // Re-parse the raw config file onto the current base so only fields present in config/mod_template.json override
        Path path = configFilePath();
        if (Files.exists(path)) {
            try {
                JsonElement el = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
                if (el.isJsonObject()) {
                    Snapshot merged = parseCombinedConfigJson(new Snapshot(baseGlobal, new EnumMap<>(tiers)), el.getAsJsonObject());
                    tiers.putAll(merged.tiers());
                    return merged.global();
                }
            } catch (Exception ex) {
                ModTemplate.LOGGER.warn("Could not re-apply {}: {}", path, ex.getMessage());
            }
        }
        tiers.putAll(localCfg.tiers());
        return localCfg.global();
    }

    private static OreGlobalSettings applyDatapackLayer(
        OreGlobalSettings global,
        EnumMap<RpgOreTier, OreTierSettings> tiers,
        Map<ResourceLocation, List<Resource>> stacks,
        boolean builtInOnly
    ) {
        for (Map.Entry<ResourceLocation, List<Resource>> entry : stacks.entrySet()) {
            String path = entry.getKey().getPath(); // e.g. "rpg_ores/draconite.json"
            String fileName = path.substring(path.lastIndexOf('/') + 1, path.length() - ".json".length());
            boolean isGlobalFile = fileName.equalsIgnoreCase("_global") || fileName.equalsIgnoreCase("global");
            RpgOreTier tier = isGlobalFile ? null : RpgOreTier.byId(fileName);
            if (!isGlobalFile && tier == null) {
                continue;
            }

            for (Resource res : entry.getValue()) {
                boolean isBuiltIn = isBuiltInModPack(res.sourcePackId());
                if (isBuiltIn != builtInOnly) {
                    continue;
                }
                JsonObject obj = readJsonObject(res, entry.getKey());
                if (obj == null) {
                    continue;
                }
                if (isGlobalFile) {
                    global = OreGlobalSettings.mergeFromJson(global, obj);
                } else {
                    tiers.put(tier, OreTierSettings.mergeFromJson(tiers.get(tier), obj));
                }
            }
        }
        return global;
    }

    private static boolean isBuiltInModPack(String packId) {
        if (packId == null) {
            return false;
        }
        return packId.equals(ModTemplate.MOD_ID)
            || packId.equals("fabric")
            || packId.equals("vanilla")
            || packId.startsWith(ModTemplate.MOD_ID + ":");
    }

    private static JsonObject readJsonObject(Resource resource, ResourceLocation id) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource.open(), StandardCharsets.UTF_8))) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (parsed != null && parsed.isJsonObject()) {
                return parsed.getAsJsonObject();
            }
            ModTemplate.LOGGER.warn("Datapack file {} is not a JSON object", id);
        } catch (IOException | RuntimeException ex) {
            ModTemplate.LOGGER.error("Failed parsing datapack ore settings {}: {}", id, ex.getMessage());
        }
        return null;
    }

    public static JsonObject buildDefaultConfigJson(Snapshot defaults) {
        JsonObject root = new JsonObject();
        root.addProperty(
            "_comment",
            "RPG Fracture Ores config. Also editable per-world via datapacks at data/mod_template/rpg_ores/_global.json and data/mod_template/rpg_ores/<tier>.json (run /reload or /orevein reload)."
        );
        root.add("global", defaults.global().toJson());
        JsonObject tiersObj = new JsonObject();
        for (RpgOreTier t : RpgOreTier.values()) {
            tiersObj.add(t.id(), defaults.tier(t).toJson());
        }
        root.add("tiers", tiersObj);
        return root;
    }

    public static Snapshot parseCombinedConfigJson(Snapshot base, JsonObject root) {
        OreGlobalSettings global = base.global();
        if (root.has("global") && root.get("global").isJsonObject()) {
            global = OreGlobalSettings.mergeFromJson(global, root.getAsJsonObject("global"));
        }
        EnumMap<RpgOreTier, OreTierSettings> tiers = new EnumMap<>(base.tiers());
        if (root.has("tiers") && root.get("tiers").isJsonObject()) {
            JsonObject tiersObj = root.getAsJsonObject("tiers");
            for (RpgOreTier t : RpgOreTier.values()) {
                if (tiersObj.has(t.id()) && tiersObj.get(t.id()).isJsonObject()) {
                    tiers.put(t, OreTierSettings.mergeFromJson(tiers.get(t), tiersObj.getAsJsonObject(t.id())));
                }
            }
        }
        return new Snapshot(global, tiers);
    }
}
