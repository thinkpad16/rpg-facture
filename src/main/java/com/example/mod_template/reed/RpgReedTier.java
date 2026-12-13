package com.example.mod_template.reed;

import net.minecraft.ChatFormatting;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * 4 natural Mojang-authentic wetland cattail & reed tiers growing along riverbanks,
 * marshes, swamps, and shallow water margins — each with a distinct 3D botanical silhouette,
 * calm Minecraft-native palette, and unique riverside harvesting minigame.
 */
public enum RpgReedTier {
    RIVER_CATTAIL(
        "river_cattail",
        "river_cattail_head",
        null,
        1, "I",
        ReedMechanic.TUFT_BRUSH,
        3,
        0.72f,
        520,
        0,
        ChatFormatting.GREEN,
        0x7C4D2E,
        0xE3D3B3,
        () -> SoundEvents.GRASS_HIT,
        () -> SoundEvents.GRASS_BREAK
    ),
    GOLDEN_SEDGE(
        "golden_sedge",
        "golden_sedge_plume",
        null,
        2, "II",
        ReedMechanic.BREEZE_SWAY,
        4,
        0.42f,
        780,
        0,
        ChatFormatting.YELLOW,
        0xD6A844,
        0xF5DD8A,
        () -> SoundEvents.CROP_BREAK,
        () -> SoundEvents.AZALEA_LEAVES_BREAK
    ),
    RUSSET_BULRUSH(
        "russet_bulrush",
        "russet_bulrush_stalk",
        null,
        3, "III",
        ReedMechanic.BRAMBLE_TRIM,
        4,
        0.24f,
        1120,
        0,
        ChatFormatting.RED,
        0x9C3B2D,
        0xD97752,
        () -> SoundEvents.MANGROVE_ROOTS_HIT,
        () -> SoundEvents.MANGROVE_ROOTS_BREAK
    ),
    LANTERN_REED(
        "lantern_reed",
        "lantern_reed_husk",
        null,
        4, "IV",
        ReedMechanic.FIREFLY_CONVERGENCE,
        5,
        0.12f,
        1600,
        5,
        ChatFormatting.GOLD,
        0xE6B54C,
        0xFFF2BA,
        () -> SoundEvents.HANGING_ROOTS_HIT,
        () -> SoundEvents.AMETHYST_CLUSTER_BREAK
    );

    public enum ReedMechanic {
        /** Tier I (River Cattail): gently pluck the velvety cattail fluff as the warm node swells along the spike. */
        TUFT_BRUSH,
        /** Tier II (Golden Sedge): harvest right as the gentle river breeze crests across the feathery plumes. */
        BREEZE_SWAY,
        /** Tier III (Russet Bulrush): trim the double-beaded russet heads while dodging the orbiting saw-sedge blade. */
        BRAMBLE_TRIM,
        /** Tier IV (Lantern Reed): catch the warm firefly mote as it settles onto the glowing lantern seed-husk. */
        FIREFLY_CONVERGENCE
    }

    private final String id;
    private final String dropItemId;
    private final String essenceItemId;
    private final int tierLevel;
    private final String romanNumeral;
    private final ReedMechanic mechanic;
    private final int requiredCuts;
    private final float defaultSpawnChance;
    private final int regenCooldownTicks;
    private final int lightLevel;
    private final ChatFormatting chatColor;
    private final int primaryRgb;
    private final int highlightRgb;
    private final Supplier<SoundEvent> cutSound;
    private final Supplier<SoundEvent> harvestSound;

    RpgReedTier(
        String id,
        String dropItemId,
        String essenceItemId,
        int tierLevel,
        String romanNumeral,
        ReedMechanic mechanic,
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
    public ReedMechanic mechanic() { return mechanic; }
    public int requiredCuts() { return requiredCuts; }
    public float defaultSpawnChance() { return defaultSpawnChance; }
    public int regenCooldownTicks() { return regenCooldownTicks; }
    public int lightLevel() { return lightLevel; }
    public ChatFormatting chatColor() { return chatColor; }
    public int primaryRgb() { return primaryRgb; }
    public int highlightRgb() { return highlightRgb; }
    public SoundEvent cutSound() { return cutSound.get(); }
    public SoundEvent harvestSound() { return harvestSound.get(); }

    public static RpgReedTier byId(String id) {
        if (id == null) {
            return RIVER_CATTAIL;
        }
        String norm = id.toLowerCase(Locale.ROOT);
        for (RpgReedTier tier : values()) {
            if (tier.id.equals(norm)) {
                return tier;
            }
        }
        return RIVER_CATTAIL;
    }
}
