package com.example.mod_template.ore;

import com.example.mod_template.config.OreSettingsManager;
import com.example.mod_template.config.OreTierSettings;
import net.minecraft.ChatFormatting;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.function.Supplier;

/**
 * Five distinct RPG ore tiers (Tier I - Tier V), each with its own visual identity,
 * color palette, worldgen habitat, pickaxe requirement, and fracture-minigame pacing.
 */
public enum RpgOreTier {
    SUNBRASS(
        1,
        "sunbrass",
        "raw_sunbrass",
        "sunbrass_core",
        ChatFormatting.GOLD,
        // Fissure trail tail -> mid -> head -> spark border -> spark core (ARGB)
        0xFFD93800,
        0xFFFF7A00,
        0xFFFFD54F,
        0xFFFF9100,
        0xFFFFFDE7,
        // Ambient glint RGB (0..1)
        1.0f, 0.56f, 0.14f,
        0,      // Wooden Pickaxe+
        4,      // strikes to shatter
        0,      // extra branches on single face (1 clean path)
        0.0f,   // stationary waypoint + smooth surge (calm intro tier)
        0.0f,   // combo speed ramp
        0.0f,   // speed pulse wave amplitude
        2.65f,  // hit radius in pixels (forgiving)
        1.65f,  // perfect radius in pixels
        160,    // idle cool-down ticks (8s)
        0,      // tip-bounce miss interval (0 = never penalizes)
        7,      // light level (same cozy cave glow as Glow Lichen)
        4.5f,   // brute-force destroy time
        8,      // base XP on minigame completion
        () -> SoundEvents.COPPER_HIT,
        () -> SoundEvents.COPPER_BREAK
    ),
    GLACITE(
        2,
        "glacite",
        "glacite_shard",
        "glacite_heart",
        ChatFormatting.AQUA,
        0xFF0284C7,
        0xFF22D3EE,
        0xFFA5F3FC,
        0xFF38BDF8,
        0xFFFFFFFF,
        0.25f, 0.88f, 1.0f,
        1,      // Stone Pickaxe+
        5,
        1,      // main + 1 branch
        0.075f, // smooth steady icy glide
        0.07f,  // gentle speed ramp per strike
        0.0f,   // steady pace (no wave yet)
        2.35f,  // hit radius in pixels
        1.45f,  // perfect radius in pixels
        140,    // 7s
        0,      // tip-bounce resets combo only, no miss
        7,
        6.5f,
        14,
        () -> SoundEvents.AMETHYST_CLUSTER_HIT,
        () -> SoundEvents.GLASS_BREAK
    ),
    VERDANTITE(
        3,
        "verdantite",
        "verdantite_chunk",
        "verdantite_gem",
        ChatFormatting.GREEN,
        0xFF15803D,
        0xFF22C55E,
        0xFFBBF7D0,
        0xFF4ADE80,
        0xFFF0FDF4,
        0.18f, 0.90f, 0.42f,
        2,      // Iron Pickaxe+
        6,
        2,      // main + 2 branches
        0.120f, // brisk subterranean glide
        0.11f,  // accelerates noticeably as combo grows
        0.14f,  // subtle rhythmic pulse
        2.10f,  // tighter hit window
        1.30f,  // tighter perfect window
        120,    // 6s
        2,      // every 2nd tip-bounce adds a yield miss
        8,
        8.5f,
        22,
        () -> SoundEvents.AMETHYST_BLOCK_CHIME,
        () -> SoundEvents.DEEPSLATE_BREAK
    ),
    ASTRALITE(
        4,
        "astralite",
        "astralite_fragment",
        "astralite_singularity",
        ChatFormatting.LIGHT_PURPLE,
        0xFF6B21A8,
        0xFFA855F7,
        0xFFF5D0FE,
        0xFFD946EF,
        0xFFFAF5FF,
        0.72f, 0.30f, 1.0f,
        3,      // Diamond Pickaxe+
        7,
        3,      // main + 3 branches
        0.165f, // fast astral rift glide
        0.15f,  // strong speed escalation
        0.26f,  // rhythmic rift speed wave
        1.90f,  // demanding precision
        1.15f,  // crisp perfect center
        105,    // 5.25s
        1,      // bouncing off tip adds a miss
        8,
        11.0f,
        34,
        () -> SoundEvents.AMETHYST_CLUSTER_STEP,
        () -> SoundEvents.AMETHYST_CLUSTER_BREAK
    ),
    DRACONITE(
        5,
        "draconite",
        "draconite_clump",
        "draconite_ruby",
        ChatFormatting.RED,
        0xFF991B1B,
        0xFFEF4444,
        0xFFFDE68A,
        0xFFFF2E55,
        0xFFFFFBEB,
        1.0f, 0.18f, 0.25f,
        4,      // Netherite Pickaxe
        8,
        3,      // main + 3 branches
        0.215f, // rapid dragonfire glide
        0.18f,  // fierce combo acceleration
        0.34f,  // dynamic dragon-pulse speed wave
        1.75f,  // endgame precision window
        1.05f,  // razor-tight perfect center
        90,     // 4.5s
        1,      // bouncing off tip adds a miss
        9,
        14.0f,
        50,
        () -> SoundEvents.NETHERITE_BLOCK_HIT,
        () -> SoundEvents.NETHERITE_BLOCK_BREAK
    );

    private final int tierLevel;
    private final String id;
    private final String rawItemId;
    private final String coreItemId;
    private final ChatFormatting chatColor;
    private final int trailTailColor;
    private final int trailMidColor;
    private final int trailHeadColor;
    private final int sparkEdgeColor;
    private final int sparkCoreColor;
    private final float particleR;
    private final float particleG;
    private final float particleB;
    private final int requiredPickaxeLevel;
    private final int strikesRequired;
    private final int extraBranches;
    private final float glideSpeedPerTick;
    private final float comboSpeedRamp;
    private final float speedWaveAmp;
    private final float hitRadiusPixels;
    private final float perfectRadiusPixels;
    private final int cooldownTicks;
    private final int bounceMissInterval;
    private final int lightLevel;
    private final float bruteForceHardness;
    private final int baseXp;
    private final Supplier<SoundEvent> strikeSound;
    private final Supplier<SoundEvent> shatterSound;

    RpgOreTier(
        int tierLevel,
        String id,
        String rawItemId,
        String coreItemId,
        ChatFormatting chatColor,
        int trailTailColor,
        int trailMidColor,
        int trailHeadColor,
        int sparkEdgeColor,
        int sparkCoreColor,
        float particleR,
        float particleG,
        float particleB,
        int requiredPickaxeLevel,
        int strikesRequired,
        int extraBranches,
        float glideSpeedPerTick,
        float comboSpeedRamp,
        float speedWaveAmp,
        float hitRadiusPixels,
        float perfectRadiusPixels,
        int cooldownTicks,
        int bounceMissInterval,
        int lightLevel,
        float bruteForceHardness,
        int baseXp,
        Supplier<SoundEvent> strikeSound,
        Supplier<SoundEvent> shatterSound
    ) {
        this.tierLevel = tierLevel;
        this.id = id;
        this.rawItemId = rawItemId;
        this.coreItemId = coreItemId;
        this.chatColor = chatColor;
        this.trailTailColor = trailTailColor;
        this.trailMidColor = trailMidColor;
        this.trailHeadColor = trailHeadColor;
        this.sparkEdgeColor = sparkEdgeColor;
        this.sparkCoreColor = sparkCoreColor;
        this.particleR = particleR;
        this.particleG = particleG;
        this.particleB = particleB;
        this.requiredPickaxeLevel = requiredPickaxeLevel;
        this.strikesRequired = strikesRequired;
        this.extraBranches = extraBranches;
        this.glideSpeedPerTick = glideSpeedPerTick;
        this.comboSpeedRamp = comboSpeedRamp;
        this.speedWaveAmp = speedWaveAmp;
        this.hitRadiusPixels = hitRadiusPixels;
        this.perfectRadiusPixels = perfectRadiusPixels;
        this.cooldownTicks = cooldownTicks;
        this.bounceMissInterval = bounceMissInterval;
        this.lightLevel = lightLevel;
        this.bruteForceHardness = bruteForceHardness;
        this.baseXp = baseXp;
        this.strikeSound = strikeSound;
        this.shatterSound = shatterSound;
    }

    public int tierLevel() { return tierLevel; }
    public String id() { return id; }
    public String depositBlockId() { return id + "_deposit"; }
    public String regeneratingDepositBlockId() { return "regenerating_" + id + "_deposit"; }
    public String nodeBlockId() { return id + "_node"; }
    public String regeneratingNodeBlockId() { return "regenerating_" + id + "_node"; }
    public String rawItemId() { return rawItemId; }
    public String coreItemId() { return coreItemId; }
    public ChatFormatting chatColor() { return chatColor; }
    public int trailTailColor() { return trailTailColor; }
    public int trailMidColor() { return trailMidColor; }
    public int trailHeadColor() { return trailHeadColor; }
    public int sparkEdgeColor() { return sparkEdgeColor; }
    public int sparkCoreColor() { return sparkCoreColor; }
    public float particleR() { return particleR; }
    public float particleG() { return particleG; }
    public float particleB() { return particleB; }
    /** Live configurable settings for this tier (sourced from config + datapacks + server sync). */
    public OreTierSettings settings() {
        return OreSettingsManager.tier(this);
    }

    // --- Built-in immutable defaults (used to seed config/datapack baselines) ---
    public int defaultRequiredPickaxeLevel() { return requiredPickaxeLevel; }
    public int defaultStrikesRequired() { return strikesRequired; }
    public int defaultExtraBranches() { return extraBranches; }
    public float defaultGlideSpeedPerTick() { return glideSpeedPerTick; }
    public float defaultComboSpeedRamp() { return comboSpeedRamp; }
    public float defaultSpeedWaveAmp() { return speedWaveAmp; }
    public float defaultHitRadiusPixels() { return hitRadiusPixels; }
    public float defaultPerfectRadiusPixels() { return perfectRadiusPixels; }
    public int defaultCooldownTicks() { return cooldownTicks; }
    public int defaultBounceMissInterval() { return bounceMissInterval; }
    public int defaultBaseXp() { return baseXp; }
    public int defaultRegenCooldownTicks() {
        return switch (tierLevel) {
            case 1 -> 400;   // 20s
            case 2 -> 600;   // 30s
            case 3 -> 900;   // 45s
            case 4 -> 1200;  // 60s
            default -> 1500; // 75s
        };
    }

    /**
     * Built-in per-attempt worldgen spawn chance strictly decreasing with ore rarity
     * (stacks multiplicatively with each tier's {@code rarity_filter} placed feature).
     */
    public float defaultSpawnChance() {
        return switch (tierLevel) {
            case 1 -> 1.00f; // Common    (Sunbrass)
            case 2 -> 0.80f; // Uncommon  (Glacite)
            case 3 -> 0.65f; // Rare      (Verdantite)
            case 4 -> 0.45f; // Epic      (Astralite)
            default -> 0.30f; // Legendary (Draconite)
        };
    }

    // --- Live gameplay getters (automatically reflect live datapack/config overrides!) ---
    public int requiredPickaxeLevel() { return settings().requiredPickaxeLevel(); }
    public int strikesRequired() { return settings().strikesRequired(); }
    public int extraBranches() { return settings().extraBranches(); }
    public float glideSpeedPerTick() { return settings().glideSpeedPerTick(); }
    public float comboSpeedRamp() { return settings().comboSpeedRamp(); }
    public float speedWaveAmp() { return settings().speedWaveAmp(); }
    public float hitRadiusPixels() { return settings().hitRadiusPixels(); }
    public float perfectRadiusPixels() { return settings().perfectRadiusPixels(); }
    public int cooldownTicks() { return settings().cooldownTicks(); }
    public int bounceMissInterval() { return settings().bounceMissInterval(); }
    public int lightLevel() { return lightLevel; }
    public float bruteForceHardness() { return bruteForceHardness; }
    public int baseXp() { return settings().baseXp(); }
    public int regenCooldownTicks() { return settings().regenCooldownTicks(); }
    public float spawnChance() { return settings().spawnChance(); }
    public SoundEvent strikeSound() { return strikeSound.get(); }
    public SoundEvent shatterSound() { return shatterSound.get(); }

    /**
     * Deterministic smooth per-tick glide velocity shared identically by server and client:
     * escalates smoothly with landed strikes and applies a gentle sinusoidal pulse on Tier III-V.
     */
    public float effectiveGlideSpeed(int strikesLanded, int activeTicks) {
        return settings().effectiveGlideSpeed(tierLevel, strikesLanded, activeTicks);
    }

    public String romanNumeral() {
        return switch (tierLevel) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> Integer.toString(tierLevel);
        };
    }

    public static RpgOreTier byId(String id) {
        for (RpgOreTier tier : values()) {
            if (tier.id.equalsIgnoreCase(id)) {
                return tier;
            }
        }
        return null;
    }
}
