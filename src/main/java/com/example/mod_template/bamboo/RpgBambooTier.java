package com.example.mod_template.bamboo;

import net.minecraft.ChatFormatting;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.function.Supplier;

/**
 * Four distinct 3D segmented RPG Bamboo / Spirit Cane tiers (Tier I - Tier IV),
 * each with unique vertical anatomy, biome rarity scaling, and a dedicated vertical harvesting mechanic.
 */
public enum RpgBambooTier {
    JADE(
        1, "I", "jade_reed", "jade_reed_stalk", null,
        BambooMechanic.ASCENDING_JOINTS,
        1.00f, 3, 0.30f, 0.17f, 180, 300, 0, true,
        ChatFormatting.GREEN,
        0xFF82DC5C, 0xFFE8FFBE,
        0.52f, 0.86f, 0.36f,
        () -> SoundEvents.BAMBOO_HIT, () -> SoundEvents.BAMBOO_BREAK
    ),
    MIST(
        2, "II", "mist_bamboo", "mist_bamboo_stalk", null,
        BambooMechanic.SLIDING_SAP_RING,
        0.78f, 3, 0.30f, 0.16f, 175, 450, 0, false,
        ChatFormatting.AQUA,
        0xFF90DDD0, 0xFFE8FFFC,
        0.56f, 0.86f, 0.80f,
        () -> SoundEvents.BAMBOO_WOOD_HIT, () -> SoundEvents.BAMBOO_BREAK
    ),
    AMBER(
        3, "III", "amber_cane", "amber_cane_stalk", null,
        BambooMechanic.KNOT_DODGE,
        0.56f, 4, 0.28f, 0.15f, 165, 650, 3, false,
        ChatFormatting.GOLD,
        0xFFF0B23A, 0xFFFFF2AA,
        0.92f, 0.70f, 0.22f,
        () -> SoundEvents.BAMBOO_WOOD_HIT, () -> SoundEvents.AMETHYST_BLOCK_CHIME
    ),
    MOON(
        4, "IV", "moon_bamboo", "moon_bamboo_stalk", null,
        BambooMechanic.SPIRAL_SPIRIT,
        0.36f, 4, 0.28f, 0.15f, 165, 900, 8, false,
        ChatFormatting.LIGHT_PURPLE,
        0xFF84DCF6, 0xFFEAEFFF,
        0.56f, 0.84f, 0.98f,
        () -> SoundEvents.AMETHYST_CLUSTER_HIT, () -> SoundEvents.AMETHYST_CLUSTER_BREAK
    );

    public enum BambooMechanic {
        /** Tier I: Crisp ascending joint-to-joint vertical slice climbing up the bamboo culm. */
        ASCENDING_JOINTS,
        /** Tier II: Luminous horizontal sap ring glides vertically up & down — cut as it passes the target joint! */
        SLIDING_SAP_RING,
        /** Tier III: Spiky crimson thorn-knots orbit the stalk circumference — slice the clean amber side! */
        KNOT_DODGE,
        /** Tier IV: Helical 3D spirit wisp spirals around the vertical culm — intercept as it crosses the moon ring! */
        SPIRAL_SPIRIT
    }

    private final int tierLevel;
    private final String romanNumeral;
    private final String id;
    private final String stalkItemId;
    private final String essenceItemId;
    private final BambooMechanic mechanic;
    private final float defaultSpawnChance;
    private final int baseCutsRequired;
    private final float hitRadiusBlocks;
    private final float perfectRadiusBlocks;
    private final int idleTimeoutTicks;
    private final int regenCooldownTicks;
    private final int lightLevel;
    private final boolean biomeTinted;
    private final ChatFormatting chatColor;
    private final int primaryGlowColor;
    private final int coreGlowColor;
    private final float particleR;
    private final float particleG;
    private final float particleB;
    private final Supplier<SoundEvent> cutSound;
    private final Supplier<SoundEvent> completeSound;

    RpgBambooTier(
        int tierLevel,
        String romanNumeral,
        String id,
        String stalkItemId,
        String essenceItemId,
        BambooMechanic mechanic,
        float defaultSpawnChance,
        int baseCutsRequired,
        float hitRadiusBlocks,
        float perfectRadiusBlocks,
        int idleTimeoutTicks,
        int regenCooldownTicks,
        int lightLevel,
        boolean biomeTinted,
        ChatFormatting chatColor,
        int primaryGlowColor,
        int coreGlowColor,
        float particleR,
        float particleG,
        float particleB,
        Supplier<SoundEvent> cutSound,
        Supplier<SoundEvent> completeSound
    ) {
        this.tierLevel = tierLevel;
        this.romanNumeral = romanNumeral;
        this.id = id;
        this.stalkItemId = stalkItemId;
        this.essenceItemId = essenceItemId;
        this.mechanic = mechanic;
        this.defaultSpawnChance = defaultSpawnChance;
        this.baseCutsRequired = baseCutsRequired;
        this.hitRadiusBlocks = hitRadiusBlocks;
        this.perfectRadiusBlocks = perfectRadiusBlocks;
        this.idleTimeoutTicks = idleTimeoutTicks;
        this.regenCooldownTicks = regenCooldownTicks;
        this.lightLevel = lightLevel;
        this.biomeTinted = biomeTinted;
        this.chatColor = chatColor;
        this.primaryGlowColor = primaryGlowColor;
        this.coreGlowColor = coreGlowColor;
        this.particleR = particleR;
        this.particleG = particleG;
        this.particleB = particleB;
        this.cutSound = cutSound;
        this.completeSound = completeSound;
    }

    public int tierLevel() { return tierLevel; }
    public String romanNumeral() { return romanNumeral; }
    public String id() { return id; }
    public String blockId() { return id; }
    public String regeneratingBlockId() { return "regenerating_" + id; }
    public String stalkItemId() { return stalkItemId; }
    public String essenceItemId() { return essenceItemId; }
    public boolean hasEssenceItem() { return essenceItemId != null; }
    public BambooMechanic mechanic() { return mechanic; }
    public float defaultSpawnChance() { return defaultSpawnChance; }
    public int baseCutsRequired() { return baseCutsRequired; }
    public float hitRadiusBlocks() { return hitRadiusBlocks; }
    public float perfectRadiusBlocks() { return perfectRadiusBlocks; }
    public int idleTimeoutTicks() { return idleTimeoutTicks; }
    public int regenCooldownTicks() { return regenCooldownTicks; }
    public int lightLevel() { return lightLevel; }
    public boolean isBiomeTinted() { return biomeTinted; }
    public ChatFormatting chatColor() { return chatColor; }
    public int primaryGlowColor() { return primaryGlowColor; }
    public int coreGlowColor() { return coreGlowColor; }
    public float particleR() { return particleR; }
    public float particleG() { return particleG; }
    public float particleB() { return particleB; }
    public SoundEvent cutSound() { return cutSound.get(); }
    public SoundEvent completeSound() { return completeSound.get(); }

    public static RpgBambooTier byId(String id) {
        if (id == null) {
            return null;
        }
        String norm = id.toLowerCase(java.util.Locale.ROOT);
        for (RpgBambooTier t : values()) {
            if (t.id.equals(norm) || t.name().equalsIgnoreCase(norm)) {
                return t;
            }
        }
        return null;
    }
}
