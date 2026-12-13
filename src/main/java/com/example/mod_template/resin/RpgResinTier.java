package com.example.mod_template.resin;

import net.minecraft.ChatFormatting;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.function.Supplier;

/**
 * Four cohesive, Mojang-authentic 3D Oak Tree Resin tiers (Tier I - Tier IV),
 * all native to {@code minecraft:oak_log} trunks with distinct silhouettes, palettes, and dripping minigames.
 */
public enum RpgResinTier {
    RAW_SAP(
        1, "I", "raw_oak_sap", "raw_oak_sap_drop", null,
        ResinMechanic.SWELL_CATCH,
        1.00f, 3, 180, 300, 0,
        ChatFormatting.YELLOW,
        0xFFCFA658, 0xFFF4E0A8,
        0.74f, 0.58f, 0.30f,
        () -> SoundEvents.HONEY_BLOCK_SLIDE, () -> SoundEvents.HONEY_BLOCK_BREAK
    ),
    AMBER(
        2, "II", "amber_oak_resin", "amber_oak_resin_drop", null,
        ResinMechanic.DRIP_INTERCEPT,
        0.78f, 3, 175, 450, 0,
        ChatFormatting.GOLD,
        0xFFE08024, 0xFFFFDF8E,
        0.86f, 0.48f, 0.14f,
        () -> SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, () -> SoundEvents.BOTTLE_FILL
    ),
    BLOOD(
        3, "III", "blood_oak_resin", "blood_oak_resin_drop", null,
        ResinMechanic.PUDDLE_RIPPLE,
        0.56f, 4, 165, 650, 2,
        ChatFormatting.DARK_RED,
        0xFFAD2E36, 0xFFF09E96,
        0.64f, 0.18f, 0.22f,
        () -> SoundEvents.HONEY_BLOCK_STEP, () -> SoundEvents.AMETHYST_BLOCK_CHIME
    ),
    ANCIENT(
        4, "IV", "ancient_oak_resin", "ancient_oak_resin_drop", null,
        ResinMechanic.DUAL_STREAM_HARMONY,
        0.36f, 4, 165, 900, 5,
        ChatFormatting.GOLD,
        0xFFE8B43A, 0xFFFFF2B0,
        0.92f, 0.72f, 0.24f,
        () -> SoundEvents.AMETHYST_CLUSTER_HIT, () -> SoundEvents.AMETHYST_CLUSTER_BREAK
    );

    public enum ResinMechanic {
        /** Tier I: Catch the pale-ochre oak sap droplet right as it swells plump on the bark fissure. */
        SWELL_CATCH,
        /** Tier II: Intercept the falling burnt-orange amber droplet inside the mid-trunk catch ring. */
        DRIP_INTERCEPT,
        /** Tier III: Harvest during the mahogany puddle splash-pulse while dodging hardened bark splinters. */
        PUDDLE_RIPPLE,
        /** Tier IV: Catch the moment molten antique-gold sap meets the rising amber wisp from the root puddle. */
        DUAL_STREAM_HARMONY
    }

    private final int tierLevel;
    private final String romanNumeral;
    private final String id;
    private final String dropItemId;
    private final String essenceItemId;
    private final ResinMechanic mechanic;
    private final float defaultSpawnChance;
    private final int cutsRequired;
    private final int idleTimeoutTicks;
    private final int regenCooldownTicks;
    private final int lightLevel;
    private final ChatFormatting chatColor;
    private final int primaryGlowColor;
    private final int coreGlowColor;
    private final float particleR;
    private final float particleG;
    private final float particleB;
    private final Supplier<SoundEvent> cutSound;
    private final Supplier<SoundEvent> completeSound;

    RpgResinTier(
        int tierLevel,
        String romanNumeral,
        String id,
        String dropItemId,
        String essenceItemId,
        ResinMechanic mechanic,
        float defaultSpawnChance,
        int cutsRequired,
        int idleTimeoutTicks,
        int regenCooldownTicks,
        int lightLevel,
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
        this.dropItemId = dropItemId;
        this.essenceItemId = essenceItemId;
        this.mechanic = mechanic;
        this.defaultSpawnChance = defaultSpawnChance;
        this.cutsRequired = cutsRequired;
        this.idleTimeoutTicks = idleTimeoutTicks;
        this.regenCooldownTicks = regenCooldownTicks;
        this.lightLevel = lightLevel;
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
    public String dropItemId() { return dropItemId; }
    public String essenceItemId() { return essenceItemId; }
    public boolean hasEssenceItem() { return essenceItemId != null; }
    public ResinMechanic mechanic() { return mechanic; }
    public float defaultSpawnChance() { return defaultSpawnChance; }
    public int cutsRequired() { return cutsRequired; }
    public int idleTimeoutTicks() { return idleTimeoutTicks; }
    public int regenCooldownTicks() { return regenCooldownTicks; }
    public int lightLevel() { return lightLevel; }
    public ChatFormatting chatColor() { return chatColor; }
    public int primaryGlowColor() { return primaryGlowColor; }
    public int coreGlowColor() { return coreGlowColor; }
    public float particleR() { return particleR; }
    public float particleG() { return particleG; }
    public float particleB() { return particleB; }
    public SoundEvent cutSound() { return cutSound.get(); }
    public SoundEvent completeSound() { return completeSound.get(); }

    public static RpgResinTier byId(String id) {
        if (id == null) {
            return null;
        }
        String norm = id.toLowerCase(java.util.Locale.ROOT);
        for (RpgResinTier t : values()) {
            if (t.id.equals(norm) || t.name().equalsIgnoreCase(norm)) {
                return t;
            }
        }
        return null;
    }
}
