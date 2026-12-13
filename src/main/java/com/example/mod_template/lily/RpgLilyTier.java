package com.example.mod_template.lily;

import net.minecraft.ChatFormatting;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * 4 natural Mojang-authentic floating water lily (кувшинки) tiers drifting on still ponds,
 * swamps, rivers, and lush cave pools — each with a unique floating pad, 3D flower silhouette,
 * calm Minecraft botanical palette, and unique water-surface harvesting minigame.
 */
public enum RpgLilyTier {
    MEADOW(
        "meadow_lily",
        "meadow_lily_blossom",
        null,
        1, "I",
        LilyMechanic.PETAL_BLOOM,
        3,
        0.72f,
        540,
        0,
        ChatFormatting.GREEN,
        0xE8E4D6,
        0xF5D25B,
        () -> SoundEvents.LILY_PAD_PLACE,
        () -> SoundEvents.GRASS_BREAK
    ),
    LOTUS(
        "pond_lotus",
        "pond_lotus_flower",
        null,
        2, "II",
        LilyMechanic.RIPPLE_SYNC,
        4,
        0.42f,
        800,
        0,
        ChatFormatting.LIGHT_PURPLE,
        0xDF96AA,
        0xFCE2E9,
        () -> SoundEvents.PINK_PETALS_PLACE,
        () -> SoundEvents.PINK_PETALS_BREAK
    ),
    SPATTERDOCK(
        "golden_spatterdock",
        "spatterdock_cup",
        null,
        3, "III",
        LilyMechanic.WATER_STRIDER_DODGE,
        4,
        0.24f,
        1140,
        0,
        ChatFormatting.GOLD,
        0xE0AA2B,
        0xFCE486,
        () -> SoundEvents.WET_GRASS_HIT,
        () -> SoundEvents.WET_GRASS_BREAK
    ),
    MOONDEW(
        "moondew_lily",
        "moondew_lily_crown",
        null,
        4, "IV",
        LilyMechanic.MOONDEW_DRIFT,
        5,
        0.12f,
        1620,
        6,
        ChatFormatting.AQUA,
        0x9EB1D4,
        0xFFF5C4,
        () -> SoundEvents.AMETHYST_BLOCK_STEP,
        () -> SoundEvents.AMETHYST_CLUSTER_BREAK
    );

    public enum LilyMechanic {
        /** Tier I (Meadow Water Lily): gentle bloom swell — pluck the white lily as its golden heart opens. */
        PETAL_BLOOM,
        /** Tier II (Pond Lotus): expanding pond water ripple — harvest right as the ripple crest rings the lotus. */
        RIPPLE_SYNC,
        /** Tier III (Golden Spatterdock): dual golden goblets guarded by a skittering pond-beetle on the pad rim. */
        WATER_STRIDER_DODGE,
        /** Tier IV (Moondew Water Lily): catch the luminous moon-dew pearl drifting into the twilight chalice. */
        MOONDEW_DRIFT
    }

    private final String id;
    private final String dropItemId;
    private final String essenceItemId;
    private final int tierLevel;
    private final String romanNumeral;
    private final LilyMechanic mechanic;
    private final int requiredCuts;
    private final float defaultSpawnChance;
    private final int regenCooldownTicks;
    private final int lightLevel;
    private final ChatFormatting chatColor;
    private final int primaryRgb;
    private final int highlightRgb;
    private final Supplier<SoundEvent> cutSound;
    private final Supplier<SoundEvent> harvestSound;

    RpgLilyTier(
        String id,
        String dropItemId,
        String essenceItemId,
        int tierLevel,
        String romanNumeral,
        LilyMechanic mechanic,
        int requiredCuts,
        float defaultSpawnChance,
        int regenCooldownTicks,
        int lightLevel,
        ChatFormatting chatColor,
        int primaryRgb,
        int highlightRgb,
        Supplier<SoundEvent> cutSound,
        Supplier<SoundEvent> harvestSound
    ) {
        this.id = id;
        this.dropItemId = dropItemId;
        this.essenceItemId = essenceItemId;
        this.tierLevel = tierLevel;
        this.romanNumeral = romanNumeral;
        this.mechanic = mechanic;
        this.requiredCuts = requiredCuts;
        this.defaultSpawnChance = defaultSpawnChance;
        this.regenCooldownTicks = regenCooldownTicks;
        this.lightLevel = lightLevel;
        this.chatColor = chatColor;
        this.primaryRgb = primaryRgb;
        this.highlightRgb = highlightRgb;
        this.cutSound = cutSound;
        this.harvestSound = harvestSound;
    }

    public String id() { return id; }
    public String blockId() { return id; }
    public String regeneratingBlockId() { return "regenerating_" + id; }
    public String dropItemId() { return dropItemId; }
    public String essenceItemId() { return essenceItemId; }
    public boolean hasEssenceItem() { return essenceItemId != null; }
    public int tierLevel() { return tierLevel; }
    public String romanNumeral() { return romanNumeral; }
    public LilyMechanic mechanic() { return mechanic; }
    public int requiredCuts() { return requiredCuts; }
    public float defaultSpawnChance() { return defaultSpawnChance; }
    public int regenCooldownTicks() { return regenCooldownTicks; }
    public int lightLevel() { return lightLevel; }
    public ChatFormatting chatColor() { return chatColor; }
    public int primaryRgb() { return primaryRgb; }
    public int highlightRgb() { return highlightRgb; }
    public SoundEvent cutSound() { return cutSound.get(); }
    public SoundEvent harvestSound() { return harvestSound.get(); }

    public static RpgLilyTier byId(String id) {
        if (id == null) {
            return MEADOW;
        }
        String norm = id.toLowerCase(Locale.ROOT);
        for (RpgLilyTier tier : values()) {
            if (tier.id.equals(norm)) {
                return tier;
            }
        }
        return MEADOW;
    }
}
