package com.example.mod_template.forge;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Elemental flame beds loaded into {@link ForgeHearthBlock}'s firepot. Higher-tier and multi-heat-cycle forging stages
 * require progressively hotter, infused hearth flames:
 * <ul>
 *   <li>{@link #COAL}: default warm orange flame (basic welding &amp; initial forging);</li>
 *   <li>{@link #SOUL}: Soul Sand / Soul Soil — vivid blue flame (Tier 3+ tempering &amp; frost/soul steel);</li>
 *   <li>{@link #AMETHYST}: Amethyst Block — violet crystalline flame (Tier 4+ arcane/crystal infusion);</li>
 *   <li>{@link #BLAZE}: Magma Block — molten crimson-gold flame (Tier 5 heavy core forging);</li>
 *   <li>{@link #DRAGON}: Crying Obsidian / Dragon's Breath — abyssal magenta-cyan flame (Legendary boss finale).</li>
 * </ul>
 * Kept free of eager Minecraft registry references in static fields so unit tests can inspect it safely.
 */
public enum ForgeFlame {

    COAL(0, "coal", 1280.0f, 520.0f, ChatFormatting.GOLD, 0xFFFF9A38, 0xFFFFD878, 0xFFE86418, 0),
    SOUL(1, "soul", 1460.0f, 740.0f, ChatFormatting.AQUA, 0xFF38D4FF, 0xFFB0F4FF, 0xFF1478B8, 16000),
    AMETHYST(2, "amethyst", 1600.0f, 860.0f, ChatFormatting.LIGHT_PURPLE, 0xFFC668FF, 0xFFF2C8FF, 0xFF7028B8, 16000),
    BLAZE(3, "blaze", 1720.0f, 980.0f, ChatFormatting.RED, 0xFFFF4E24, 0xFFFFDC64, 0xFFA81808, 16000),
    DRAGON(4, "dragon", 1880.0f, 1120.0f, ChatFormatting.DARK_PURPLE, 0xFFE848FF, 0xFF78FFF0, 0xFF561088, 18000);

    private final int id;
    private final String key;
    private final float maxBlastTempC;
    private final float naturalDraftTempC;
    private final ChatFormatting chatColor;
    private final int primaryRgb;
    private final int coreRgb;
    private final int deepRgb;
    private final int infusionTicks;

    ForgeFlame(int id, String key, float maxBlastTempC, float naturalDraftTempC,
               ChatFormatting chatColor, int primaryRgb, int coreRgb, int deepRgb, int infusionTicks) {
        this.id = id;
        this.key = key;
        this.maxBlastTempC = maxBlastTempC;
        this.naturalDraftTempC = naturalDraftTempC;
        this.chatColor = chatColor;
        this.primaryRgb = primaryRgb;
        this.coreRgb = coreRgb;
        this.deepRgb = deepRgb;
        this.infusionTicks = infusionTicks;
    }

    public int id() { return id; }
    public String key() { return key; }
    public float maxBlastTempC() { return maxBlastTempC; }
    public float naturalDraftTempC() { return naturalDraftTempC; }
    public ChatFormatting chatColor() { return chatColor; }
    public int primaryRgb() { return primaryRgb; }
    public int coreRgb() { return coreRgb; }
    public int deepRgb() { return deepRgb; }
    public int infusionTicks() { return infusionTicks; }

    public String nameKey() { return "flame.mod_template." + key; }
    public String sourceKey() { return "flame.mod_template." + key + ".source"; }

    /** Representative vanilla block/item used in EMI and tooltips. */
    public Item iconItem() {
        return switch (this) {
            case SOUL -> Items.SOUL_SAND;
            case AMETHYST -> Items.AMETHYST_BLOCK;
            case BLAZE -> Items.MAGMA_BLOCK;
            case DRAGON -> Items.CRYING_OBSIDIAN;
            default -> Items.COAL;
        };
    }

    public SoundEvent infuseSound() {
        return switch (this) {
            case SOUL -> SoundEvents.SOUL_ESCAPE.value();
            case AMETHYST -> SoundEvents.AMETHYST_BLOCK_CHIME;
            case BLAZE -> SoundEvents.BLAZE_SHOOT;
            case DRAGON -> SoundEvents.RESPAWN_ANCHOR_CHARGE;
            default -> SoundEvents.FIRECHARGE_USE;
        };
    }

    public ParticleOptions primaryParticle() {
        return switch (this) {
            case SOUL -> ParticleTypes.SOUL_FIRE_FLAME;
            case AMETHYST -> ParticleTypes.WITCH;
            case BLAZE -> ParticleTypes.FLAME;
            case DRAGON -> ParticleTypes.DRAGON_BREATH;
            default -> ParticleTypes.FLAME;
        };
    }

    public ParticleOptions smallParticle() {
        return switch (this) {
            case SOUL -> ParticleTypes.SOUL_FIRE_FLAME;
            case AMETHYST -> ParticleTypes.END_ROD;
            case BLAZE -> ParticleTypes.SMALL_FLAME;
            case DRAGON -> ParticleTypes.END_ROD;
            default -> ParticleTypes.SMALL_FLAME;
        };
    }

    public ParticleOptions emberParticle() {
        return switch (this) {
            case SOUL -> ParticleTypes.SOUL;
            case AMETHYST -> ParticleTypes.PORTAL;
            case BLAZE -> ParticleTypes.LAVA;
            case DRAGON -> ParticleTypes.PORTAL;
            default -> ParticleTypes.LAVA;
        };
    }

    public static ForgeFlame byId(int id) {
        for (ForgeFlame f : values()) {
            if (f.id == id) {
                return f;
            }
        }
        return COAL;
    }

    public static ForgeFlame byKey(@Nullable String key) {
        ForgeFlame parsed = tryParse(key);
        return parsed != null ? parsed : COAL;
    }

    /** Parses a datapack flame name ({@code coal}, {@code soul}, {@code amethyst}, {@code blaze}/{@code magma}, {@code dragon}), or null. */
    @Nullable
    public static ForgeFlame tryParse(@Nullable String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String k = key.trim().toLowerCase(java.util.Locale.ROOT);
        if ("magma".equals(k)) {
            return BLAZE;
        }
        for (ForgeFlame f : values()) {
            if (f.key.equals(k)) {
                return f;
            }
        }
        return null;
    }

    /** Returns the elemental flame infused by right-clicking the hearth with {@code stack}, or {@code null}. */
    @Nullable
    public static ForgeFlame fromInfusionItem(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        Item item = stack.getItem();
        if (item == Items.SOUL_SAND || item == Items.SOUL_SOIL) {
            return SOUL;
        }
        if (item == Items.AMETHYST_BLOCK) {
            return AMETHYST;
        }
        if (item == Items.MAGMA_BLOCK) {
            return BLAZE;
        }
        if (item == Items.CRYING_OBSIDIAN || item == Items.DRAGON_BREATH) {
            return DRAGON;
        }
        return null;
    }
}
