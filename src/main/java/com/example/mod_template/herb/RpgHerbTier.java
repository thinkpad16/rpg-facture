package com.example.mod_template.herb;

import net.minecraft.ChatFormatting;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.function.Supplier;

/**
 * Four volumetric 3D Voxel Mushroom Tiers (Tier I - Tier IV), each with 4 distinct 3D cluster
 * silhouettes, 3 unique cap textures, its own diegetic harvesting mechanic, biome habitat, and rarity.
 */
public enum RpgHerbTier {
    BROWNCAP(
        1,
        "browncap", "browncap_mushroom", "forest_spores",
        HerbMechanic.NODE_SEQUENCE,
        ChatFormatting.YELLOW,
        0xFFC49C74, 0xFFF5EBD8,
        0.76f, 0.60f, 0.44f,
        3, 0.25, 0.15, 180,
        0,
        300, 1.00f, 6,
        () -> SoundEvents.FUNGUS_HIT,
        () -> SoundEvents.FUNGUS_BREAK
    ),
    SCARLETCAP(
        2,
        "scarletcap", "scarletcap_mushroom", "scarlet_spores",
        HerbMechanic.BREATHING_BLOOM,
        ChatFormatting.RED,
        0xFFE04840, 0xFFFFEFE6,
        0.88f, 0.28f, 0.25f,
        4, 0.24, 0.14, 160,
        0,
        450, 0.80f, 12,
        () -> SoundEvents.SHROOMLIGHT_HIT,
        () -> SoundEvents.FUNGUS_BREAK
    ),
    AMBERMOREL(
        3,
        "ambermorel", "ambermorel_mushroom", "golden_mycelium",
        HerbMechanic.THORN_DODGE,
        ChatFormatting.GOLD,
        0xFFE8AE38, 0xFFFFF2B8,
        0.92f, 0.72f, 0.24f,
        5, 0.23, 0.13, 140,
        2,
        650, 0.60f, 20,
        () -> SoundEvents.SHROOMLIGHT_STEP,
        () -> SoundEvents.SHROOMLIGHT_BREAK
    ),
    GLOOMSHROOM(
        4,
        "gloomshroom", "gloomshroom_mushroom", "abyssal_spores",
        HerbMechanic.ORBIT_POLLEN,
        ChatFormatting.DARK_PURPLE,
        0xFF8CE6E2, 0xFFE6FFF9,
        0.54f, 0.44f, 0.85f,
        6, 0.24, 0.14, 130,
        6,      // soft cavern spore bioluminescence
        900, 0.40f, 32,
        () -> SoundEvents.AMETHYST_BLOCK_CHIME,
        () -> SoundEvents.SPORE_BLOSSOM_BREAK
    );

    public enum HerbMechanic {
        /** Tier I: Calm sequential harvesting of spore nodes across the flat brown caps. */
        NODE_SEQUENCE,
        /** Tier II: Spotted caps rhythmically breathe open & shut — cut during open peak bloom. */
        BREATHING_BLOOM,
        /** Tier III: Golden funnel caps alternate with a rotating toxic mold trap — dodge the trap! */
        THORN_DODGE,
        /** Tier IV: Luminous 3D cavern spore wisps orbit the crown — intercept as they cross center! */
        ORBIT_POLLEN
    }

    private final int tierLevel;
    private final String id;
    private final String herbItemId;
    private final String essenceItemId;
    private final HerbMechanic mechanic;
    private final ChatFormatting chatColor;
    private final int primaryGlowColor;
    private final int coreGlowColor;
    private final float particleR;
    private final float particleG;
    private final float particleB;
    private final int cutsRequired;
    private final double hitRadiusBlocks;
    private final double perfectRadiusBlocks;
    private final int idleTimeoutTicks;
    private final int lightLevel;
    private final int regenCooldownTicks;
    private final float defaultSpawnChance;
    private final int baseXp;
    private final Supplier<SoundEvent> cutSound;
    private final Supplier<SoundEvent> completeSound;

    RpgHerbTier(
        int tierLevel,
        String id,
        String herbItemId,
        String essenceItemId,
        HerbMechanic mechanic,
        ChatFormatting chatColor,
        int primaryGlowColor,
        int coreGlowColor,
        float particleR,
        float particleG,
        float particleB,
        int cutsRequired,
        double hitRadiusBlocks,
        double perfectRadiusBlocks,
        int idleTimeoutTicks,
        int lightLevel,
        int regenCooldownTicks,
        float defaultSpawnChance,
        int baseXp,
        Supplier<SoundEvent> cutSound,
        Supplier<SoundEvent> completeSound
    ) {
        this.tierLevel = tierLevel;
        this.id = id;
        this.herbItemId = herbItemId;
        this.essenceItemId = essenceItemId;
        this.mechanic = mechanic;
        this.chatColor = chatColor;
        this.primaryGlowColor = primaryGlowColor;
        this.coreGlowColor = coreGlowColor;
        this.particleR = particleR;
        this.particleG = particleG;
        this.particleB = particleB;
        this.cutsRequired = cutsRequired;
        this.hitRadiusBlocks = hitRadiusBlocks;
        this.perfectRadiusBlocks = perfectRadiusBlocks;
        this.idleTimeoutTicks = idleTimeoutTicks;
        this.lightLevel = lightLevel;
        this.regenCooldownTicks = regenCooldownTicks;
        this.defaultSpawnChance = defaultSpawnChance;
        this.baseXp = baseXp;
        this.cutSound = cutSound;
        this.completeSound = completeSound;
    }

    public int tierLevel() { return tierLevel; }
    public String id() { return id; }
    public String bushBlockId() { return id + "_bush"; }
    public String regeneratingBushBlockId() { return "regenerating_" + id + "_bush"; }
    public String herbItemId() { return herbItemId; }
    public String essenceItemId() { return essenceItemId; }
    public HerbMechanic mechanic() { return mechanic; }
    public ChatFormatting chatColor() { return chatColor; }
    public int primaryGlowColor() { return primaryGlowColor; }
    public int coreGlowColor() { return coreGlowColor; }
    public float particleR() { return particleR; }
    public float particleG() { return particleG; }
    public float particleB() { return particleB; }
    public int cutsRequired() { return cutsRequired; }
    public double hitRadiusBlocks() { return hitRadiusBlocks; }
    public double perfectRadiusBlocks() { return perfectRadiusBlocks; }
    public int idleTimeoutTicks() { return idleTimeoutTicks; }
    public int lightLevel() { return lightLevel; }
    public int regenCooldownTicks() { return regenCooldownTicks; }
    public float defaultSpawnChance() { return defaultSpawnChance; }
    public int baseXp() { return baseXp; }
    public SoundEvent cutSound() { return cutSound.get(); }
    public SoundEvent completeSound() { return completeSound.get(); }

    public String romanNumeral() {
        return switch (tierLevel) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            default -> Integer.toString(tierLevel);
        };
    }

    public static RpgHerbTier byId(String id) {
        for (RpgHerbTier tier : values()) {
            if (tier.id.equalsIgnoreCase(id)) {
                return tier;
            }
        }
        return null;
    }
}
