package com.example.mod_template.alchemy.ether;

import com.example.mod_template.ModTemplate;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import org.jetbrains.annotations.Nullable;

/**
 * The nine ethers an alchemist works with: the seven schools of spells whose power fuses with a blow in the pack
 * (More RPG Library: {@code <school>_fuse_modifier}), and lightning and soul, which only have power. An ether is caught
 * in the world ({@link EtherWisp}), carries its school into an elixir and gives a weapon oil its fusion.
 */
public enum Ether {
    FIRE("fire", 0xFF8A2A, 0xFFE08A, ChatFormatting.GOLD, true),
    FROST("frost", 0x7FD8FF, 0xF2FDFF, ChatFormatting.AQUA, true),
    ARCANE("arcane", 0xC07BFF, 0xF6DCFF, ChatFormatting.LIGHT_PURPLE, true),
    LIFE("healing", 0x7CE05A, 0xF3FFC2, ChatFormatting.GREEN, true),
    AIR("air", 0xBFE9DE, 0xFFFFFF, ChatFormatting.WHITE, true),
    EARTH("earth", 0xC98A4A, 0xFFDFA6, ChatFormatting.YELLOW, true),
    WATER("water", 0x3F86FF, 0xBCE4FF, ChatFormatting.BLUE, true),
    STORM("lightning", 0xFFE14A, 0xFFFFE0, ChatFormatting.YELLOW, false),
    SOUL("soul", 0x3FD6C6, 0xD8FFF6, ChatFormatting.DARK_AQUA, false);

    private static final Ether[] VALUES = values();

    private final String school;
    private final int color;
    private final int core;
    private final ChatFormatting style;
    private final boolean fuses;

    Ether(String school, int color, int core, ChatFormatting style, boolean fuses) {
        this.school = school;
        this.color = color;
        this.core = core;
        this.style = style;
        this.fuses = fuses;
    }

    public static Ether of(int n) {
        return VALUES[Math.floorMod(n, VALUES.length)];
    }

    @Nullable
    public static Ether byId(String id) {
        for (Ether e : VALUES) {
            if (e.id().equals(id)) {
                return e;
            }
        }
        return null;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The alchemist's level that opens it. */
    public int level() {
        return switch (this) {
            case WATER, LIFE -> 10;
            case EARTH -> 15;
            case AIR -> 20;
            case FROST -> 25;
            case FIRE -> 30;
            case ARCANE -> 40;
            case STORM -> 55;
            case SOUL -> 70;
        };
    }

    /** RRGGBB of its glow. */
    public int color() {
        return color;
    }

    /** RRGGBB of its bright heart. */
    public int core() {
        return core;
    }

    public ChatFormatting style() {
        return style;
    }

    /** Whether a blow can carry its power (there is no fusion of lightning and of souls). */
    public boolean fuses() {
        return fuses;
    }

    /** The spell power attribute of its school. */
    public ResourceLocation power() {
        return ResourceLocation.fromNamespaceAndPath("spell_power", school);
    }

    /** The fusion attribute of its school; null when it has none. */
    @Nullable
    public ResourceLocation fuse() {
        return fuses ? ResourceLocation.fromNamespaceAndPath("mrpg_lib", school + "_fuse_modifier") : null;
    }

    public Component title() {
        return Component.translatable("ether." + ModTemplate.MOD_ID + "." + id());
    }

    /** An attribute of another mod by its id; null when that mod is not here. */
    @Nullable
    public static Holder<Attribute> attribute(@Nullable ResourceLocation id) {
        return id == null ? null : BuiltInRegistries.ATTRIBUTE.getHolder(id).orElse(null);
    }
}
