package com.example.mod_template.unlock;

import com.example.mod_template.ModTemplate;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Levels set by hand, from datapacks: {@code data/<any>/mod_template_unlocks/<name>.json}
 *
 * <pre>{@code
 * {
 *   "cook":   { "minecraft:bread": 0, "farmersdelight:beef_stew": 20, "#c:foods/soup": 10 },
 *   "farmer": { "croptopia:tomato_crop": 5, "croptopia:tomato_seed": 5, "#minecraft:crops": 0 }
 * }
 * }</pre>
 *
 * <p>Cook keys are items or item tags (a dish), farmer keys are crop blocks, items that plant a crop, or tags of
 * either. A value is a level (any number, shown and checked as it is). Files are read in pack order, so a later pack
 * wins; the mod's own {@code basics.json} opens the vanilla basics to everyone.
 */
public final class UnlockOverrides implements SimpleSynchronousResourceReloadListener {

    static volatile Map<String, Integer> cook = Map.of();
    static volatile Map<String, Integer> farmer = Map.of();

    private UnlockOverrides() {
    }

    static void init() {
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new UnlockOverrides());
    }

    @Override
    public ResourceLocation getFabricId() {
        return ModTemplate.id("unlock_overrides");
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        Map<String, Integer> c = new LinkedHashMap<>();
        Map<String, Integer> f = new LinkedHashMap<>();
        Map<ResourceLocation, List<Resource>> files = manager.listResourceStacks("mod_template_unlocks",
            id -> id.getPath().endsWith(".json"));
        for (Map.Entry<ResourceLocation, List<Resource>> e : files.entrySet()) {
            for (Resource r : e.getValue()) {
                try (Reader reader = r.openAsReader()) {
                    JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                    read(root, "cook", c);
                    read(root, "farmer", f);
                } catch (Exception ex) {
                    ModTemplate.LOGGER.warn("Bad unlock file {}: {}", e.getKey(), ex.toString());
                }
            }
        }
        cook = Map.copyOf(c);
        farmer = Map.copyOf(f);
    }

    private static void read(JsonObject root, String key, Map<String, Integer> into) {
        if (!root.has(key) || !root.get(key).isJsonObject()) {
            return;
        }
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject(key).entrySet()) {
            if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) {
                into.put(e.getKey(), Math.max(0, e.getValue().getAsInt()));
            }
        }
    }
}
