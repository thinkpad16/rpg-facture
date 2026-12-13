package com.example.mod_template.moss;

import net.minecraft.ChatFormatting;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.function.Supplier;

/**
 * Four distinct 3D seamless-connecting RPG Moss tiers (Tier I - Tier IV),
 * each with unique visual cushions/textures, biome rarity scaling, and a dedicated diegetic 3D mechanic.
 */
public enum RpgMossTier {
    SYLVAN(
        1, "I", "sylvan_moss", "sylvan_moss_clump", null,
        MossMechanic.NODE_SEQUENCE,
        1.00f, 3, 0.24f, 0.14f, 180, 300, 0, true,
        ChatFormatting.GREEN,
        0xFF7CD452, 0xFFE6FFBA,
        0.48f, 0.82f, 0.34f,
        () -> SoundEvents.MOSS_HIT, () -> SoundEvents.MOSS_BREAK
    ),
    MIST(
        2, "II", "mist_moss", "mist_moss_clump", null,
        MossMechanic.BREATHING_BLOOM,
        0.78f, 3, 0.23f, 0.13f, 175, 450, 0, false,
        ChatFormatting.AQUA,
        0xFF88D6C2, 0xFFE2FFF8,
        0.54f, 0.84f, 0.76f,
        () -> SoundEvents.MOSS_CARPET_HIT, () -> SoundEvents.MOSS_CARPET_BREAK
    ),
    AMBER(
        3, "III", "amber_moss", "amber_moss_clump", null,
        MossMechanic.THORN_DODGE,
        0.56f, 4, 0.22f, 0.125f, 165, 650, 2, false,
        ChatFormatting.GOLD,
        0xFFE8A832, 0xFFFFEE9E,
        0.90f, 0.68f, 0.20f,
        () -> SoundEvents.MOSS_HIT, () -> SoundEvents.AMETHYST_BLOCK_CHIME
    ),
    STARLIGHT(
        4, "IV", "starlight_moss", "starlight_moss_clump", null,
        MossMechanic.ORBIT_POLLEN,
        0.36f, 4, 0.22f, 0.125f, 165, 900, 7, false,
        ChatFormatting.LIGHT_PURPLE,
        0xFF78D6F0, 0xFFE6ECFF,
        0.54f, 0.82f, 0.96f,
        () -> SoundEvents.AMETHYST_CLUSTER_HIT, () -> SoundEvents.AMETHYST_CLUSTER_BREAK
    );

    public enum MossMechanic {
        NODE_SEQUENCE,
        BREATHING_BLOOM,
        THORN_DODGE,
        ORBIT_POLLEN
    }

    private final int tierLevel;
    private final String romanNumeral;
    private final String id;
    private final String clumpItemId;
    private final String essenceItemId;
    private final MossMechanic mechanic;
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

    RpgMossTier(
        int tierLevel,
        String romanNumeral,
        String id,
        String clumpItemId,
        String essenceItemId,
        MossMechanic mechanic,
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
        this.clumpItemId = clumpItemId;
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
    public String clumpItemId() { return clumpItemId; }
    public String essenceItemId() { return essenceItemId; }
    public boolean hasEssenceItem() { return essenceItemId != null; }
    public MossMechanic mechanic() { return mechanic; }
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

    public static RpgMossTier byId(String id) {
        if (id == null) {
            return null;
        }
        String norm = id.toLowerCase(java.util.Locale.ROOT);
        for (RpgMossTier tier : values()) {
            if (tier.id.equals(norm) || tier.name().equalsIgnoreCase(norm)) {
                return tier;
            }
        }
        return null;
    }
}
