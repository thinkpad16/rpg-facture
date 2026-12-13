package com.example.mod_template.jeweler;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** The three functional & decorative upgrades that can be placed on the floor or mounted onto {@link JewelerTableBlock}. */
public enum JewelerUpgradeKind implements StringRepresentable {
    MAGNIFIER("magnifier", "jeweler_magnifier_upgrade"),
    SCALE("scale", "jeweler_scale_upgrade"),
    VISE("vise", "jeweler_vise_upgrade");

    public static final Codec<JewelerUpgradeKind> CODEC = StringRepresentable.fromEnum(JewelerUpgradeKind::values);

    private final String serializedName;
    private final String blockId;

    JewelerUpgradeKind(String serializedName, String blockId) {
        this.serializedName = serializedName;
        this.blockId = blockId;
    }

    public String blockId() {
        return blockId;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }
}
