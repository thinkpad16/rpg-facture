package com.example.mod_template.config;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.ore.RpgOreTier;
import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Per-ore-tier configurable settings controlling minigame difficulty, drop items & quantities,
 * XP rewards, and regenerating ore cooldowns.
 * <p>
 * Editable via {@code config/mod_template.json} or datapack {@code data/<ns>/rpg_ores/<tier>.json}
 * (supports partial overrides — omitted fields inherit defaults).
 */
public record OreTierSettings(
    // --- Minigame difficulty & pacing ---
    int requiredPickaxeLevel,
    int strikesRequired,
    int extraStrikesMax,
    int extraBranches,
    float glideSpeedPerTick,
    float comboSpeedRamp,
    float speedWaveAmp,
    float hitRadiusPixels,
    float perfectRadiusPixels,
    int cooldownTicks,
    int bounceMissInterval,
    // --- Drops & rewards ---
    String rawItemId,
    String coreItemId,
    double minVeinPotential,
    int maxTotalDrops,
    int fullPotentialVeinSize,
    double fortuneBonusPerLevel,
    double fortuneMaxBonus,
    boolean allowRareCore,
    int maxCoresPerVein,
    float coreChanceClean,
    float coreChanceOneMiss,
    int baseXp,
    // --- Regenerating (Creative) ore cooldown ---
    int regenCooldownTicks,
    int regenExtraTicksPerBlock,
    // --- Worldgen rarity spawn chance (0.0 .. 1.0, higher rarity -> lower chance) ---
    float spawnChance
) {
    public OreTierSettings {
        requiredPickaxeLevel = clampInt(requiredPickaxeLevel, 0, 4);
        strikesRequired = clampInt(strikesRequired, 1, 40);
        extraStrikesMax = clampInt(extraStrikesMax, 0, 160);
        extraBranches = clampInt(extraBranches, 0, 3);
        glideSpeedPerTick = clampFloat(glideSpeedPerTick, 0.0f, 1.5f);
        comboSpeedRamp = clampFloat(comboSpeedRamp, 0.0f, 1.0f);
        speedWaveAmp = clampFloat(speedWaveAmp, 0.0f, 0.85f);
        hitRadiusPixels = clampFloat(hitRadiusPixels, 0.5f, 8.0f);
        perfectRadiusPixels = clampFloat(perfectRadiusPixels, 0.3f, hitRadiusPixels);
        cooldownTicks = clampInt(cooldownTicks, 20, 6000);
        bounceMissInterval = clampInt(bounceMissInterval, 0, 10);

        rawItemId = (rawItemId == null || rawItemId.isBlank()) ? "" : rawItemId.trim();
        coreItemId = (coreItemId == null || coreItemId.isBlank()) ? "" : coreItemId.trim();
        minVeinPotential = clampDouble(minVeinPotential, 0.0, 64.0);
        maxTotalDrops = clampInt(maxTotalDrops, 0, 64);
        fullPotentialVeinSize = clampInt(fullPotentialVeinSize, 1, 64);
        fortuneBonusPerLevel = clampDouble(fortuneBonusPerLevel, 0.0, 10.0);
        fortuneMaxBonus = clampDouble(fortuneMaxBonus, 0.0, 32.0);
        maxCoresPerVein = clampInt(maxCoresPerVein, 0, Math.max(0, maxTotalDrops));
        coreChanceClean = clampFloat(coreChanceClean, 0.0f, 1.0f);
        coreChanceOneMiss = clampFloat(coreChanceOneMiss, 0.0f, 1.0f);
        baseXp = clampInt(baseXp, 0, 1000);

        regenCooldownTicks = clampInt(regenCooldownTicks, 20, 72000);
        regenExtraTicksPerBlock = clampInt(regenExtraTicksPerBlock, 0, 6000);
        spawnChance = clampFloat(spawnChance, 0.0f, 1.0f);
    }

    public static OreTierSettings defaultsFor(RpgOreTier tier) {
        return new OreTierSettings(
            tier.defaultRequiredPickaxeLevel(),
            tier.defaultStrikesRequired(),
            96,
            tier.defaultExtraBranches(),
            tier.defaultGlideSpeedPerTick(),
            tier.defaultComboSpeedRamp(),
            tier.defaultSpeedWaveAmp(),
            tier.defaultHitRadiusPixels(),
            tier.defaultPerfectRadiusPixels(),
            tier.defaultCooldownTicks(),
            tier.defaultBounceMissInterval(),
            ModTemplate.MOD_ID + ":" + tier.rawItemId(),
            ModTemplate.MOD_ID + ":" + tier.coreItemId(),
            1.0,
            8,
            12,
            0.30,
            1.0,
            true,
            2,
            0.35f,
            0.22f,
            tier.defaultBaseXp(),
            tier.defaultRegenCooldownTicks(),
            0,
            tier.defaultSpawnChance()
        );
    }

    /** Computes deterministic smooth per-tick glide velocity shared identically by server and client. */
    public float effectiveGlideSpeed(int tierLevel, int strikesLanded, int activeTicks) {
        if (glideSpeedPerTick <= 0.0f) {
            return 0.0f;
        }
        float ramp = 1.0f + Math.min(8, Math.max(0, strikesLanded)) * comboSpeedRamp;
        float wave = speedWaveAmp > 0.0f
            ? 1.0f + speedWaveAmp * (float) Math.sin(activeTicks * (0.14 + tierLevel * 0.02))
            : 1.0f;
        return Math.max(0.03f, glideSpeedPerTick * ramp * wave);
    }

    /** Smoothly scales drop potential with vein size from {@code minVeinPotential} up to {@code maxTotalDrops}. */
    public double potentialForVeinSize(int faceCount) {
        if (maxTotalDrops <= 0) {
            return 0.0;
        }
        int clamped = Math.max(1, faceCount);
        double lo = Math.min(maxTotalDrops, minVeinPotential);
        if (fullPotentialVeinSize <= 1 || clamped >= fullPotentialVeinSize) {
            return maxTotalDrops;
        }
        double t = (double) (clamped - 1) / (double) (fullPotentialVeinSize - 1);
        return Math.min(maxTotalDrops, lo + (maxTotalDrops - lo) * t);
    }

    /** Cooldown duration (in ticks) for a regenerating vein of {@code faceCount} connected faces. */
    public int regenCooldownForVein(int faceCount) {
        int extra = Math.max(0, faceCount - 1) * regenExtraTicksPerBlock;
        return clampInt(regenCooldownTicks + extra, 20, 72000);
    }

    public JsonObject toJson() {
        JsonObject root = new JsonObject();

        JsonObject mg = new JsonObject();
        mg.addProperty("required_pickaxe_level", requiredPickaxeLevel);
        mg.addProperty("strikes_required", strikesRequired);
        mg.addProperty("extra_strikes_max", extraStrikesMax);
        mg.addProperty("extra_branches", extraBranches);
        mg.addProperty("glide_speed_per_tick", round3(glideSpeedPerTick));
        mg.addProperty("combo_speed_ramp", round3(comboSpeedRamp));
        mg.addProperty("speed_wave_amp", round3(speedWaveAmp));
        mg.addProperty("hit_radius_pixels", round2(hitRadiusPixels));
        mg.addProperty("perfect_radius_pixels", round2(perfectRadiusPixels));
        mg.addProperty("cooldown_ticks", cooldownTicks);
        mg.addProperty("bounce_miss_interval", bounceMissInterval);
        root.add("minigame", mg);

        JsonObject dr = new JsonObject();
        dr.addProperty("raw_item", rawItemId);
        dr.addProperty("core_item", coreItemId);
        dr.addProperty("min_vein_potential", round2(minVeinPotential));
        dr.addProperty("max_total_drops", maxTotalDrops);
        dr.addProperty("full_potential_vein_size", fullPotentialVeinSize);
        dr.addProperty("fortune_bonus_per_level", round2(fortuneBonusPerLevel));
        dr.addProperty("fortune_max_bonus", round2(fortuneMaxBonus));
        dr.addProperty("allow_rare_core", allowRareCore);
        dr.addProperty("max_cores_per_vein", maxCoresPerVein);
        dr.addProperty("core_chance_clean", round2(coreChanceClean));
        dr.addProperty("core_chance_one_miss", round2(coreChanceOneMiss));
        dr.addProperty("base_xp", baseXp);
        root.add("drops", dr);

        JsonObject rg = new JsonObject();
        rg.addProperty("cooldown_seconds", Math.max(1, Math.round(regenCooldownTicks / 20.0f)));
        rg.addProperty("cooldown_ticks", regenCooldownTicks);
        rg.addProperty("extra_cooldown_ticks_per_block", regenExtraTicksPerBlock);
        root.add("regenerating", rg);

        JsonObject wg = new JsonObject();
        wg.addProperty("spawn_chance", round3(spawnChance));
        root.add("worldgen", wg);

        return root;
    }

    /**
     * Merges any present keys from {@code json} onto {@code base}.
     * Accepts both clean nested sections ({@code minigame}, {@code drops}, {@code regenerating}, {@code worldgen})
     * and flat top-level keys for datapack convenience.
     */
    public static OreTierSettings mergeFromJson(OreTierSettings base, JsonObject json) {
        if (json == null) {
            return base;
        }
        JsonObject mg = subOrRoot(json, "minigame");
        JsonObject dr = subOrRoot(json, "drops");
        JsonObject rg = subOrRoot(json, "regenerating");
        JsonObject wg = subOrRoot(json, "worldgen");

        int reqPick = getInt(mg, json, "required_pickaxe_level", base.requiredPickaxeLevel);
        int strikes = getInt(mg, json, "strikes_required", base.strikesRequired);
        int extraMax = getInt(mg, json, "extra_strikes_max", base.extraStrikesMax);
        int extraBr = getInt(mg, json, "extra_branches", base.extraBranches);
        float glide = getFloat(mg, json, "glide_speed_per_tick", base.glideSpeedPerTick);
        float ramp = getFloat(mg, json, "combo_speed_ramp", base.comboSpeedRamp);
        float wave = getFloat(mg, json, "speed_wave_amp", base.speedWaveAmp);
        float hitRad = getFloat(mg, json, "hit_radius_pixels", base.hitRadiusPixels);
        float perfRad = getFloat(mg, json, "perfect_radius_pixels", base.perfectRadiusPixels);
        int idleCd = getInt(mg, json, "cooldown_ticks", base.cooldownTicks);
        int bounceInt = getInt(mg, json, "bounce_miss_interval", base.bounceMissInterval);

        String rawItem = getString(dr, json, "raw_item", base.rawItemId);
        String coreItem = getString(dr, json, "core_item", base.coreItemId);
        double minPot = getDouble(dr, json, "min_vein_potential", base.minVeinPotential);
        int maxDrops = getInt(dr, json, "max_total_drops", base.maxTotalDrops);
        int fullSize = getInt(dr, json, "full_potential_vein_size", base.fullPotentialVeinSize);
        double fortPer = getDouble(dr, json, "fortune_bonus_per_level", base.fortuneBonusPerLevel);
        double fortMax = getDouble(dr, json, "fortune_max_bonus", base.fortuneMaxBonus);
        boolean allowCore = getBool(dr, json, "allow_rare_core", base.allowRareCore);
        int maxCores = getInt(dr, json, "max_cores_per_vein", base.maxCoresPerVein);
        float coreClean = getFloat(dr, json, "core_chance_clean", base.coreChanceClean);
        float coreOneMiss = getFloat(dr, json, "core_chance_one_miss", base.coreChanceOneMiss);
        int xp = getInt(dr, json, "base_xp", base.baseXp);

        // Cooldown: if only "cooldown_seconds" is explicitly specified (without "cooldown_ticks"), convert * 20;
        // if "cooldown_ticks" is specified inside regenerating, prefer it unless cooldown_seconds differs from base.
        int regenTicks = base.regenCooldownTicks;
        boolean hasRegenTicks = hasNum(rg, "cooldown_ticks") || hasNum(json, "regen_cooldown_ticks");
        boolean hasRegenSecs = hasNum(rg, "cooldown_seconds") || hasNum(json, "regen_cooldown_seconds");
        if (hasRegenTicks && !hasRegenSecs) {
            regenTicks = hasNum(rg, "cooldown_ticks")
                ? rg.get("cooldown_ticks").getAsInt()
                : json.get("regen_cooldown_ticks").getAsInt();
        } else if (hasRegenSecs && !hasRegenTicks) {
            double secs = hasNum(rg, "cooldown_seconds")
                ? rg.get("cooldown_seconds").getAsDouble()
                : json.get("regen_cooldown_seconds").getAsDouble();
            regenTicks = (int) Math.round(secs * 20.0);
        } else if (hasRegenTicks) {
            int parsedTicks = hasNum(rg, "cooldown_ticks")
                ? rg.get("cooldown_ticks").getAsInt()
                : json.get("regen_cooldown_ticks").getAsInt();
            double parsedSecs = hasNum(rg, "cooldown_seconds")
                ? rg.get("cooldown_seconds").getAsDouble()
                : json.get("regen_cooldown_seconds").getAsDouble();
            int fromSecs = (int) Math.round(parsedSecs * 20.0);
            // If user edited cooldown_seconds while leaving default cooldown_ticks untouched, honor cooldown_seconds!
            regenTicks = (parsedTicks == base.regenCooldownTicks && fromSecs != base.regenCooldownTicks)
                ? fromSecs : parsedTicks;
        }
        int regenExtra = getInt(rg, json, "extra_cooldown_ticks_per_block", base.regenExtraTicksPerBlock);
        float spawn = getFloat(wg, json, "spawn_chance", base.spawnChance);

        return new OreTierSettings(
            reqPick, strikes, extraMax, extraBr, glide, ramp, wave, hitRad, perfRad, idleCd, bounceInt,
            rawItem, coreItem, minPot, maxDrops, fullSize, fortPer, fortMax,
            allowCore, maxCores, coreClean, coreOneMiss, xp,
            regenTicks, regenExtra, spawn
        );
    }

    public void writeToBuf(FriendlyByteBuf buf) {
        buf.writeVarInt(requiredPickaxeLevel);
        buf.writeVarInt(strikesRequired);
        buf.writeVarInt(extraStrikesMax);
        buf.writeVarInt(extraBranches);
        buf.writeFloat(glideSpeedPerTick);
        buf.writeFloat(comboSpeedRamp);
        buf.writeFloat(speedWaveAmp);
        buf.writeFloat(hitRadiusPixels);
        buf.writeFloat(perfectRadiusPixels);
        buf.writeVarInt(cooldownTicks);
        buf.writeVarInt(bounceMissInterval);

        buf.writeUtf(rawItemId);
        buf.writeUtf(coreItemId);
        buf.writeDouble(minVeinPotential);
        buf.writeVarInt(maxTotalDrops);
        buf.writeVarInt(fullPotentialVeinSize);
        buf.writeDouble(fortuneBonusPerLevel);
        buf.writeDouble(fortuneMaxBonus);
        buf.writeBoolean(allowRareCore);
        buf.writeVarInt(maxCoresPerVein);
        buf.writeFloat(coreChanceClean);
        buf.writeFloat(coreChanceOneMiss);
        buf.writeVarInt(baseXp);

        buf.writeVarInt(regenCooldownTicks);
        buf.writeVarInt(regenExtraTicksPerBlock);
        buf.writeFloat(spawnChance);
    }

    public static OreTierSettings readFromBuf(FriendlyByteBuf buf) {
        return new OreTierSettings(
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readUtf(),
            buf.readUtf(),
            buf.readDouble(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readBoolean(),
            buf.readVarInt(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readFloat()
        );
    }

    private static JsonObject subOrRoot(JsonObject root, String section) {
        return root.has(section) && root.get(section).isJsonObject()
            ? root.getAsJsonObject(section)
            : null;
    }

    private static boolean hasNum(JsonObject o, String key) {
        return o != null && o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsJsonPrimitive().isNumber();
    }

    private static int getInt(JsonObject sub, JsonObject root, String key, int fallback) {
        if (hasNum(sub, key)) return sub.get(key).getAsInt();
        if (hasNum(root, key)) return root.get(key).getAsInt();
        return fallback;
    }

    private static float getFloat(JsonObject sub, JsonObject root, String key, float fallback) {
        if (hasNum(sub, key)) return sub.get(key).getAsFloat();
        if (hasNum(root, key)) return root.get(key).getAsFloat();
        return fallback;
    }

    private static double getDouble(JsonObject sub, JsonObject root, String key, double fallback) {
        if (hasNum(sub, key)) return sub.get(key).getAsDouble();
        if (hasNum(root, key)) return root.get(key).getAsDouble();
        return fallback;
    }

    private static boolean getBool(JsonObject sub, JsonObject root, String key, boolean fallback) {
        if (sub != null && sub.has(key) && sub.get(key).isJsonPrimitive() && sub.get(key).getAsJsonPrimitive().isBoolean()) {
            return sub.get(key).getAsBoolean();
        }
        if (root != null && root.has(key) && root.get(key).isJsonPrimitive() && root.get(key).getAsJsonPrimitive().isBoolean()) {
            return root.get(key).getAsBoolean();
        }
        return fallback;
    }

    private static String getString(JsonObject sub, JsonObject root, String key, String fallback) {
        if (sub != null && sub.has(key) && sub.get(key).isJsonPrimitive() && sub.get(key).getAsJsonPrimitive().isString()) {
            return sub.get(key).getAsString();
        }
        if (root != null && root.has(key) && root.get(key).isJsonPrimitive() && root.get(key).getAsJsonPrimitive().isString()) {
            return root.get(key).getAsString();
        }
        return fallback;
    }

    private static int clampInt(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float clampFloat(float v, float lo, float hi) {
        return Float.isFinite(v) ? Math.max(lo, Math.min(hi, v)) : lo;
    }

    private static double clampDouble(double v, double lo, double hi) {
        return Double.isFinite(v) ? Math.max(lo, Math.min(hi, v)) : lo;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
