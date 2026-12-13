package com.example.mod_template.profession;

/**
 * The seven crafting professions of the server. Each one owns a {@link ProfessionTree}
 * with a shared core column and two class wings; on each floor the player lights the left or the right side.
 */
public enum Profession {
    GATHERER("gatherer", "Збирач", "minecraft:fern", 0x6FA84A),
    FARMER("farmer", "Фермер", "minecraft:wheat", 0xD9B13B),
    MINER("miner", "Шахтар", "minecraft:iron_pickaxe", 0x8FA3B8),
    JEWELER("jeweler", "Ювелір", "minecraft:diamond", 0xD95C9A),
    COOK("cook", "Кухар", "minecraft:rabbit_stew", 0xD9744A),
    BLACKSMITH("blacksmith", "Коваль", "minecraft:anvil", 0xC2482F),
    ALCHEMIST("alchemist", "Алхімік", "minecraft:brewing_stand", 0x9B59D0);

    public static final int MAX_LEVEL = 100;

    private final String id;
    private final String defaultName;
    private final String icon;
    private final int color;

    Profession(String id, String defaultName, String icon, int color) {
        this.id = id;
        this.defaultName = defaultName;
        this.icon = icon;
        this.color = color;
    }

    public String id() {
        return id;
    }

    public String defaultName() {
        return defaultName;
    }

    /** Item id used as a placeholder icon until a dedicated texture exists. */
    public String icon() {
        return icon;
    }

    public int color() {
        return color;
    }

    /** The profession with this id ("miner", "cook", …), or null. Case-insensitive. */
    @org.jetbrains.annotations.Nullable
    public static Profession byId(String id) {
        for (Profession p : values()) {
            if (p.id.equalsIgnoreCase(id)) {
                return p;
            }
        }
        return null;
    }

    public String translationKey() {
        return "profession.mod_template." + id;
    }
}
