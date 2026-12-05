package com.example.mod_template.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;

import java.util.Arrays;

/**
 * Global configurable parameters for the RPG Ore Fracture minigame.
 * Editable via {@code config/mod_template.json} or datapack {@code data/<ns>/rpg_ores/_global.json}.
 */
public record OreGlobalSettings(
    boolean configOverridesDatapacks,
    int maxClusterSize,
    int[] missYieldCurve,
    int strikePickaxeDurabilityCost,
    int missPickaxeDurabilityPenalty,
    int midgameBreakPenaltyMisses,
    float perfectScoreWeight,
    float flawlessMinPerfectRatio
) {
    public static final OreGlobalSettings DEFAULTS = new OreGlobalSettings(
        false,
        64,
        new int[] { 100, 75, 55, 35, 20, 12 },
        1,
        2,
        1,
        0.38f,
        0.50f
    );

    public OreGlobalSettings {
        maxClusterSize = clampInt(maxClusterSize, 1, 128);
        if (missYieldCurve == null || missYieldCurve.length == 0) {
            missYieldCurve = new int[] { 100, 75, 55, 35, 20, 12 };
        } else {
            int[] copy = new int[missYieldCurve.length];
            for (int i = 0; i < missYieldCurve.length; i++) {
                copy[i] = clampInt(missYieldCurve[i], 0, 100);
            }
            missYieldCurve = copy;
        }
        strikePickaxeDurabilityCost = clampInt(strikePickaxeDurabilityCost, 0, 20);
        missPickaxeDurabilityPenalty = clampInt(missPickaxeDurabilityPenalty, 0, 20);
        midgameBreakPenaltyMisses = clampInt(midgameBreakPenaltyMisses, 0, 10);
        perfectScoreWeight = clampFloat(perfectScoreWeight, 0.0f, 0.90f);
        flawlessMinPerfectRatio = clampFloat(flawlessMinPerfectRatio, 0.0f, 1.0f);
    }

    public int yieldQualityPercent(int misses) {
        int idx = Math.max(0, Math.min(missYieldCurve.length - 1, misses));
        return missYieldCurve[idx];
    }

    public int[] missYieldCurveCopy() {
        return Arrays.copyOf(missYieldCurve, missYieldCurve.length);
    }

    public JsonObject toJson() {
        JsonObject obj = new JsonObject();
        obj.addProperty("config_overrides_datapacks", configOverridesDatapacks);
        obj.addProperty("max_cluster_size", maxClusterSize);
        JsonArray curve = new JsonArray();
        for (int v : missYieldCurve) {
            curve.add(v);
        }
        obj.add("miss_yield_curve", curve);
        obj.addProperty("strike_pickaxe_durability_cost", strikePickaxeDurabilityCost);
        obj.addProperty("miss_pickaxe_durability_penalty", missPickaxeDurabilityPenalty);
        obj.addProperty("midgame_break_penalty_misses", midgameBreakPenaltyMisses);
        obj.addProperty("perfect_score_weight", round2(perfectScoreWeight));
        obj.addProperty("flawless_min_perfect_ratio", round2(flawlessMinPerfectRatio));
        return obj;
    }

    /** Applies any present fields from {@code json} onto {@code base} (supports partial overrides). */
    public static OreGlobalSettings mergeFromJson(OreGlobalSettings base, JsonObject json) {
        if (json == null) {
            return base;
        }
        boolean cfgWins = getBool(json, "config_overrides_datapacks", base.configOverridesDatapacks);
        int maxCluster = getInt(json, "max_cluster_size", base.maxClusterSize);
        int[] curve = base.missYieldCurveCopy();
        if (json.has("miss_yield_curve") && json.get("miss_yield_curve").isJsonArray()) {
            JsonArray arr = json.getAsJsonArray("miss_yield_curve");
            if (!arr.isEmpty()) {
                int[] parsed = new int[arr.size()];
                boolean valid = true;
                for (int i = 0; i < arr.size(); i++) {
                    JsonElement el = arr.get(i);
                    if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
                        parsed[i] = el.getAsInt();
                    } else {
                        valid = false;
                        break;
                    }
                }
                if (valid) {
                    curve = parsed;
                }
            }
        }
        int strikeCost = getInt(json, "strike_pickaxe_durability_cost", base.strikePickaxeDurabilityCost);
        int missPenalty = getInt(json, "miss_pickaxe_durability_penalty", base.missPickaxeDurabilityPenalty);
        int breakPenalty = getInt(json, "midgame_break_penalty_misses", base.midgameBreakPenaltyMisses);
        float perfWeight = getFloat(json, "perfect_score_weight", base.perfectScoreWeight);
        float flawlessRatio = getFloat(json, "flawless_min_perfect_ratio", base.flawlessMinPerfectRatio);

        return new OreGlobalSettings(
            cfgWins, maxCluster, curve, strikeCost, missPenalty, breakPenalty, perfWeight, flawlessRatio
        );
    }

    public void writeToBuf(FriendlyByteBuf buf) {
        buf.writeBoolean(configOverridesDatapacks);
        buf.writeVarInt(maxClusterSize);
        buf.writeVarInt(missYieldCurve.length);
        for (int v : missYieldCurve) {
            buf.writeVarInt(v);
        }
        buf.writeVarInt(strikePickaxeDurabilityCost);
        buf.writeVarInt(missPickaxeDurabilityPenalty);
        buf.writeVarInt(midgameBreakPenaltyMisses);
        buf.writeFloat(perfectScoreWeight);
        buf.writeFloat(flawlessMinPerfectRatio);
    }

    public static OreGlobalSettings readFromBuf(FriendlyByteBuf buf) {
        boolean cfgWins = buf.readBoolean();
        int maxCluster = buf.readVarInt();
        int len = clampInt(buf.readVarInt(), 1, 32);
        int[] curve = new int[len];
        for (int i = 0; i < len; i++) {
            curve[i] = buf.readVarInt();
        }
        int strikeCost = buf.readVarInt();
        int missPenalty = buf.readVarInt();
        int breakPenalty = buf.readVarInt();
        float perfWeight = buf.readFloat();
        float flawlessRatio = buf.readFloat();
        return new OreGlobalSettings(
            cfgWins, maxCluster, curve, strikeCost, missPenalty, breakPenalty, perfWeight, flawlessRatio
        );
    }

    private static boolean getBool(JsonObject o, String key, boolean fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsJsonPrimitive().isBoolean()
            ? o.get(key).getAsBoolean() : fallback;
    }

    private static int getInt(JsonObject o, String key, int fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsJsonPrimitive().isNumber()
            ? o.get(key).getAsInt() : fallback;
    }

    private static float getFloat(JsonObject o, String key, float fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsJsonPrimitive().isNumber()
            ? o.get(key).getAsFloat() : fallback;
    }

    private static int clampInt(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float clampFloat(float v, float lo, float hi) {
        return Float.isFinite(v) ? Math.max(lo, Math.min(hi, v)) : lo;
    }

    private static double round2(float v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
