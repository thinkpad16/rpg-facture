package net.ledok.potions_ld.vitality;

import net.minecraft.ChatFormatting;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.function.Supplier;

/**
 * Five volumetric 3D RPG Vitality Bush tiers (Tier I - Tier V), preserving all original
 * {@code potions_ld} IDs while upgrading every tier to our RPG Professions gathering system:
 * escalating diegetic 3D mechanics, quality-graded vitality fruits, rare seed drops,
 * biome-stratified worldgen, and creative-only infinite regenerating bushes.
 */
public enum RpgVitalityTier {
    TIER_1(
        1,
        "vitality_1",
        "vitality_bush_1",
        "regenerating_vitality_bush_1",
        "vitality_herb_1",
        "vitality_seed_1",
        VitalityMechanic.BERRY_SEQUENCE,
        ChatFormatting.AQUA,
        0xFF7CD4D8, 0xFFE6FFFF,
        0.48f, 0.82f, 0.84f,
        3, 0.25, 0.15, 180,
        0,
        300, 1.00f, 6, 4,
        () -> SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES,
        () -> SoundEvents.AZALEA_LEAVES_BREAK
    ),
    TIER_2(
        2,
        "vitality_2",
        "vitality_bush_2",
        "regenerating_vitality_bush_2",
        "vitality_herb_2",
        "vitality_seed_2",
        VitalityMechanic.BREATHING_PULSE,
        ChatFormatting.BLUE,
        0xFF56AEFF, 0xFFD4F8FF,
        0.34f, 0.68f, 1.00f,
        4, 0.24, 0.14, 165,
        2,
        440, 0.78f, 12, 6,
        () -> SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES,
        () -> SoundEvents.FLOWERING_AZALEA_BREAK
    ),
    TIER_3(
        3,
        "vitality_3",
        "vitality_bush_3",
        "regenerating_vitality_bush_3",
        "vitality_herb_3",
        "vitality_seed_3",
        VitalityMechanic.BRAMBLE_DODGE,
        ChatFormatting.LIGHT_PURPLE,
        0xFF8C72F5, 0xFFD8F6FF,
        0.55f, 0.45f, 0.96f,
        5, 0.23, 0.13, 150,
        3,
        600, 0.56f, 18, 8,
        () -> SoundEvents.FLOWERING_AZALEA_HIT,
        () -> SoundEvents.FLOWERING_AZALEA_BREAK
    ),
    TIER_4(
        4,
        "vitality_4",
        "vitality_bush_4",
        "regenerating_vitality_bush_4",
        "vitality_herb_4",
        "vitality_seed_4",
        VitalityMechanic.ORBIT_BLOOM,
        ChatFormatting.DARK_PURPLE,
        0xFFE45CEB, 0xFFFFD8FF,
        0.89f, 0.36f, 0.92f,
        5, 0.24, 0.14, 140,
        5,
        800, 0.38f, 26, 10,
        () -> SoundEvents.AMETHYST_BLOCK_CHIME,
        () -> SoundEvents.SPORE_BLOSSOM_BREAK
    ),
    TIER_5(
        5,
        "vitality_5",
        "vitality_bush_5",
        "regenerating_vitality_bush_5",
        "vitality_herb_5",
        "vitality_seed_5",
        VitalityMechanic.STARBURST_GUARD,
        ChatFormatting.GOLD,
        0xFF7D48F2, 0xFF9EFFFF,
        0.49f, 0.30f, 0.95f,
        6, 0.24, 0.14, 130,
        7,
        1000, 0.24f, 38, 13,
        () -> SoundEvents.AMETHYST_CLUSTER_HIT,
        () -> SoundEvents.AMETHYST_BLOCK_CHIME
    );

    public enum VitalityMechanic {
        /** Tier I: Calm sequential plucking of glowing seafoam vitality berry clusters. */
        BERRY_SEQUENCE,
        /** Tier II: Sky-blue vitality buds pulse rhythmically — pluck during peak radiant bloom. */
        BREATHING_PULSE,
        /** Tier III: Indigo-violet berry clusters guarded by a shifting crimson bramble thorn. */
        BRAMBLE_DODGE,
        /** Tier IV: Luminous 3D nectar wisp orbits the magenta bush crown — intercept at center. */
        ORBIT_BLOOM,
        /** Tier V: Starlight wisp orbits the cosmic crown while a shifting crimson bramble guards the flanks. */
        STARBURST_GUARD
    }

    private final int tierLevel;
    private final String id;
    private final String bushBlockId;
    private final String regeneratingBushBlockId;
    private final String herbItemId;
    private final String seedItemId;
    private final VitalityMechanic mechanic;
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
    private final int naturalGrowthRarity;
    private final Supplier<SoundEvent> cutSound;
    private final Supplier<SoundEvent> completeSound;

    RpgVitalityTier(
        int tierLevel,
        String id,
        String bushBlockId,
        String regeneratingBushBlockId,
        String herbItemId,
        String seedItemId,
        VitalityMechanic mechanic,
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
        int naturalGrowthRarity,
        Supplier<SoundEvent> cutSound,
        Supplier<SoundEvent> completeSound
    ) {
        this.tierLevel = tierLevel;
        this.id = id;
        this.bushBlockId = bushBlockId;
        this.regeneratingBushBlockId = regeneratingBushBlockId;
        this.herbItemId = herbItemId;
        this.seedItemId = seedItemId;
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
        this.naturalGrowthRarity = naturalGrowthRarity;
        this.cutSound = cutSound;
        this.completeSound = completeSound;
    }

    public int tierLevel() { return tierLevel; }
    public String id() { return id; }
    public String bushBlockId() { return bushBlockId; }
    public String regeneratingBushBlockId() { return regeneratingBushBlockId; }
    public String herbItemId() { return herbItemId; }
    public String seedItemId() { return seedItemId; }
    public VitalityMechanic mechanic() { return mechanic; }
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
    public int naturalGrowthRarity() { return naturalGrowthRarity; }
    public SoundEvent cutSound() { return cutSound.get(); }
    public SoundEvent completeSound() { return completeSound.get(); }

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

    public static RpgVitalityTier byId(String id) {
        if (id == null) {
            return null;
        }
        for (RpgVitalityTier tier : values()) {
            if (tier.id.equalsIgnoreCase(id) || tier.bushBlockId.equalsIgnoreCase(id)) {
                return tier;
            }
        }
        return null;
    }

    public static RpgVitalityTier byLevel(int level) {
        for (RpgVitalityTier tier : values()) {
            if (tier.tierLevel == level) {
                return tier;
            }
        }
        return TIER_1;
    }
}
