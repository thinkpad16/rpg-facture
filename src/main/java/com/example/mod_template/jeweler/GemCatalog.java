package com.example.mod_template.jeweler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Every cut the jeweler can give a stone, as entries of the Jewelry mod's {@code jewelry:gem_cut} registry
 * ({@code data/mod_template/gem_cut/<cut>_q1..q4.json} and {@code <cut>_legendary.json}). Plain Java, no Minecraft: the
 * data files and the names are generated from here and checked against it by the tests.
 *
 * <p>Balance (docs/jeweler-plan.md): a cut's unit {@code U} is its ★★★ value; the four grades give 0.5/0.75/1/1.25 of it.
 * Every attribute has a ceiling on what all the gems a player wears give together ({@link Group#cap}); what goes over is
 * taken off again by {@link GemLedger}. A legendary cut gives its ★★★★ value and, as well, its pair's ★★ value.
 */
public final class GemCatalog {

    /** What all gems together may give to one attribute, in that attribute's own units. */
    public enum Group {
        DAMAGE(0.08), HASTE(0.05), CRIT(0.04), CRIT_DAMAGE(0.15), PROC(0.05), LIFESTEAL(0.03), HEALTH(0.06),
        DEFENSE(0.06), MOVE(0.04), HEAL_IN(0.10), BURN(0.40), EVASION(0.04), TOUGHNESS(1.0), KNOCKBACK(0.2),
        VELOCITY(0.5), ROLL(0.08), PIERCE(0.05), TENACITY(0.06);

        public final double cap;

        Group(double cap) {
            this.cap = cap;
        }
    }

    /** ★ … ★★★★ of a cut's unit. */
    public static final double[] GRADE = {0.5, 0.75, 1.0, 1.25};
    /** The pair's share in a legendary cut: its ★★ value. */
    public static final int LEGENDARY_SECOND_GRADE = 1;
    /** Raised by the «Гарнітур» perk: a matched set's ceiling for damage, procs and lifesteal. */
    public static final double MATCHED_SET_BONUS = 0.02;

    /**
     * One cut.
     *
     * @param id        the cut's own name (entries are {@code <id>_q1..q4}, {@code <id>_legendary})
     * @param stone     the stone it is cut from: a {@link GemKind#id()}
     * @param gem       the item the cut gem is (a Jewelry gem, or our cut ore gem)
     * @param attribute the attribute it gives
     * @param operation {@code add_value}, {@code add_multiplied_base} or {@code add_multiplied_total}
     * @param unit      its ★★★ value (negative: less is better, as damage taken)
     * @param condition a mod the attribute comes from that the pack may lack (the entry loads only with it), or null
     */
    public record Cut(String id, String stone, String gem, String attribute, String operation, double unit, Group group,
                      int color, String condition, String en, String uk) {

        public double value(int grade) {
            return round(unit * GRADE[grade]);
        }

        public String entry(int grade) {
            return id + "_q" + (grade + 1);
        }

        public String legendaryEntry() {
            return id + "_legendary";
        }
    }

    public static final List<Cut> ALL;
    private static final Map<String, Cut> BY_ID = new LinkedHashMap<>();

    static {
        List<Cut> l = new ArrayList<>();
        // ---- the Jewelry mod's 25 cuts, at half their own value (the jeweler's ★★★), flat health/armour made relative
        String ruby = "jewelry:ruby", sap = "jewelry:sapphire", jade = "jewelry:jade", topaz = "jewelry:topaz";
        String cit = "jewelry:citrine", tanz = "jewelry:tanzanite";
        l.add(cut("bold_ruby", "ruby", ruby, "minecraft:generic.attack_damage", "add_multiplied_base", 0.02, Group.DAMAGE, 0xE5404F, null, "Bold Ruby", "Сміливий рубін"));
        l.add(cut("quick_ruby", "ruby", ruby, "minecraft:generic.attack_speed", "add_multiplied_base", 0.015, Group.HASTE, 0xE5404F, null, "Quick Ruby", "Швидкий рубін"));
        l.add(cut("fierce_ruby", "ruby", ruby, "critical_strike:damage", "add_multiplied_base", 0.04, Group.CRIT_DAMAGE, 0xE5404F, "critical_strike", "Fierce Ruby", "Лютий рубін"));
        l.add(cut("keen_ruby", "ruby", ruby, "critical_strike:chance", "add_multiplied_base", 0.012, Group.CRIT, 0xE5404F, "critical_strike", "Keen Ruby", "Гострий рубін"));
        l.add(cut("flaming_ruby", "ruby", ruby, "spell_power:fire", "add_multiplied_base", 0.02, Group.DAMAGE, 0xE5404F, null, "Flaming Ruby", "Полум'яний рубін"));
        l.add(cut("solid_sapphire", "sapphire", sap, "minecraft:generic.max_health", "add_multiplied_total", 0.015, Group.HEALTH, 0x3F79E8, null, "Solid Sapphire", "Міцний сапфір"));
        l.add(cut("sturdy_sapphire", "sapphire", sap, "spell_engine:damage_taken", "add_multiplied_base", -0.015, Group.DEFENSE, 0x3F79E8, "spell_engine", "Sturdy Sapphire", "Кремезний сапфір"));
        l.add(cut("rigid_sapphire", "sapphire", sap, "minecraft:generic.armor_toughness", "add_value", 0.25, Group.TOUGHNESS, 0x3F79E8, null, "Rigid Sapphire", "Твердий сапфір"));
        l.add(cut("steadfast_sapphire", "sapphire", sap, "minecraft:generic.knockback_resistance", "add_value", 0.05, Group.KNOCKBACK, 0x3F79E8, null, "Steadfast Sapphire", "Непохитний сапфір"));
        l.add(cut("vital_sapphire", "sapphire", sap, "spell_engine:healing_taken", "add_multiplied_base", 0.03, Group.HEAL_IN, 0x3F79E8, "spell_engine", "Vital Sapphire", "Життєдайний сапфір"));
        l.add(cut("precise_jade", "jade", jade, "ranged_weapon:damage", "add_multiplied_base", 0.02, Group.DAMAGE, 0x4EC272, null, "Precise Jade", "Влучний нефрит"));
        l.add(cut("swift_jade", "jade", jade, "ranged_weapon:haste", "add_multiplied_base", 0.015, Group.HASTE, 0x4EC272, null, "Swift Jade", "Спритний нефрит"));
        l.add(cut("piercing_jade", "jade", jade, "ranged_weapon:velocity", "add_value", 0.125, Group.VELOCITY, 0x4EC272, null, "Piercing Jade", "Пронизливий нефрит"));
        l.add(cut("nimble_jade", "jade", jade, "combat_roll:recharge", "add_multiplied_base", 0.02, Group.ROLL, 0x4EC272, "combat_roll", "Nimble Jade", "Моторний нефрит"));
        l.add(cut("runed_topaz", "topaz", topaz, "spell_power:arcane", "add_multiplied_base", 0.02, Group.DAMAGE, 0xF2A33A, null, "Runed Topaz", "Руновий топаз"));
        l.add(cut("flaming_topaz", "topaz", topaz, "spell_power:fire", "add_multiplied_base", 0.02, Group.DAMAGE, 0xF2A33A, null, "Flaming Topaz", "Полум'яний топаз"));
        l.add(cut("brilliant_topaz", "topaz", topaz, "spell_power:generic", "add_multiplied_base", 0.015, Group.DAMAGE, 0xF2A33A, null, "Brilliant Topaz", "Блискучий топаз"));
        l.add(cut("gleaming_topaz", "topaz", topaz, "spell_power:critical_chance", "add_multiplied_base", 0.012, Group.CRIT, 0xF2A33A, null, "Gleaming Topaz", "Сяйливий топаз"));
        l.add(cut("radiant_citrine", "citrine", cit, "spell_power:healing", "add_multiplied_base", 0.02, Group.DAMAGE, 0xF4D44B, null, "Radiant Citrine", "Променистий цитрин"));
        l.add(cut("sparking_citrine", "citrine", cit, "spell_power:lightning", "add_multiplied_base", 0.02, Group.DAMAGE, 0xF4D44B, null, "Sparking Citrine", "Іскристий цитрин"));
        l.add(cut("reckless_citrine", "citrine", cit, "spell_power:haste", "add_multiplied_base", 0.015, Group.HASTE, 0xF4D44B, null, "Reckless Citrine", "Шалений цитрин"));
        l.add(cut("fleet_citrine", "citrine", cit, "minecraft:generic.movement_speed", "add_multiplied_base", 0.01, Group.MOVE, 0xF4D44B, null, "Fleet Citrine", "Прудкий цитрин"));
        l.add(cut("glacial_tanzanite", "tanzanite", tanz, "spell_power:frost", "add_multiplied_base", 0.02, Group.DAMAGE, 0x8A5BE0, null, "Glacial Tanzanite", "Льодовий танзаніт"));
        l.add(cut("shadowy_tanzanite", "tanzanite", tanz, "spell_power:soul", "add_multiplied_base", 0.02, Group.DAMAGE, 0x8A5BE0, null, "Shadowy Tanzanite", "Тіньовий танзаніт"));
        l.add(cut("wicked_tanzanite", "tanzanite", tanz, "spell_power:critical_damage", "add_multiplied_base", 0.025, Group.CRIT_DAMAGE, 0x8A5BE0, null, "Wicked Tanzanite", "Лиховісний танзаніт"));
        l.add(cut("elusive_tanzanite", "tanzanite", tanz, "spell_engine:evasion_chance", "add_multiplied_base", 0.01, Group.EVASION, 0x8A5BE0, "spell_engine", "Elusive Tanzanite", "Невловимий танзаніт"));
        // ---- the miner's five ores: four cuts each, effects of the RPG Series, mRPG Lib and Spell Power
        String sun = "mod_template:cut_sunbrass", gla = "mod_template:cut_glacite", ver = "mod_template:cut_verdantite";
        String ast = "mod_template:cut_astralite", dra = "mod_template:cut_draconite";
        l.add(cut("sunbrass_ember", "sunbrass", sun, "mrpg_lib:burning_chance", "add_multiplied_base", 0.017, Group.PROC, 0xF0A030, "mrpg_lib", "Ember Sunbrass", "Жаринна латунь"));
        l.add(cut("sunbrass_fireward", "sunbrass", sun, "minecraft:generic.burning_time", "add_multiplied_base", -0.10, Group.BURN, 0xF0A030, null, "Fireward Sunbrass", "Жаротривка латунь"));
        l.add(cut("sunbrass_vigor", "sunbrass", sun, "minecraft:generic.max_health", "add_multiplied_total", 0.015, Group.HEALTH, 0xF0A030, null, "Vigorous Sunbrass", "Життєва латунь"));
        l.add(cut("sunbrass_stride", "sunbrass", sun, "minecraft:generic.movement_speed", "add_multiplied_base", 0.015, Group.MOVE, 0xF0A030, null, "Striding Sunbrass", "Прудка латунь"));
        l.add(cut("glacite_frostbite", "glacite", gla, "mrpg_lib:freeze_chance", "add_multiplied_base", 0.017, Group.PROC, 0x7AD0F0, "mrpg_lib", "Frostbite Glacite", "Морозний гляцит"));
        l.add(cut("glacite_bulwark", "glacite", gla, "spell_engine:damage_taken", "add_multiplied_base", -0.015, Group.DEFENSE, 0x7AD0F0, "spell_engine", "Bulwark Glacite", "Заслонний гляцит"));
        l.add(cut("glacite_tenacity", "glacite", gla, "mrpg_lib:tenacity", "add_multiplied_base", 0.02, Group.TENACITY, 0x7AD0F0, "mrpg_lib", "Tenacious Glacite", "Стійкий гляцит"));
        l.add(cut("glacite_frostforce", "glacite", gla, "spell_power:frost", "add_multiplied_base", 0.02, Group.DAMAGE, 0x7AD0F0, null, "Frostforce Glacite", "Крижаносилий гляцит"));
        l.add(cut("verdantite_mending", "verdantite", ver, "spell_engine:healing_taken", "add_multiplied_base", 0.03, Group.HEAL_IN, 0x6AB04A, "spell_engine", "Mending Verdantite", "Цілющий верданіт"));
        l.add(cut("verdantite_venom", "verdantite", ver, "mrpg_lib:poison_chance", "add_multiplied_base", 0.017, Group.PROC, 0x6AB04A, "mrpg_lib", "Venom Verdantite", "Отруйний верданіт"));
        l.add(cut("verdantite_bloom", "verdantite", ver, "spell_power:nature", "add_multiplied_base", 0.02, Group.DAMAGE, 0x6AB04A, null, "Blooming Verdantite", "Квітучий верданіт"));
        l.add(cut("verdantite_grace", "verdantite", ver, "spell_power:healing", "add_multiplied_base", 0.02, Group.DAMAGE, 0x6AB04A, null, "Graceful Verdantite", "Благодатний верданіт"));
        l.add(cut("astralite_insight", "astralite", ast, "spell_power:critical_chance", "add_multiplied_base", 0.012, Group.CRIT, 0xB06AE8, null, "Insightful Astralite", "Прозірливий астраліт"));
        l.add(cut("astralite_quickcast", "astralite", ast, "spell_power:haste", "add_multiplied_base", 0.015, Group.HASTE, 0xB06AE8, null, "Quickcast Astralite", "Швидкочарний астраліт"));
        l.add(cut("astralite_surge", "astralite", ast, "spell_power:critical_damage", "add_multiplied_base", 0.04, Group.CRIT_DAMAGE, 0xB06AE8, null, "Surging Astralite", "Нуртовий астраліт"));
        l.add(cut("astralite_siphon", "astralite", ast, "mrpg_lib:spell_vampire", "add_multiplied_base", 0.0075, Group.LIFESTEAL, 0xB06AE8, "mrpg_lib", "Siphoning Astralite", "Чаропивний астраліт"));
        l.add(cut("draconite_bloodthirst", "draconite", dra, "mrpg_lib:lifesteal_modifier", "add_multiplied_base", 0.0075, Group.LIFESTEAL, 0xE8503A, "mrpg_lib", "Bloodthirsty Draconite", "Кровожерний драконіт"));
        l.add(cut("draconite_sunder", "draconite", dra, "mrpg_lib:armor_piercing", "add_multiplied_base", 0.017, Group.PIERCE, 0xE8503A, "mrpg_lib", "Sundering Draconite", "Пробивний драконіт"));
        l.add(cut("draconite_rend", "draconite", dra, "mrpg_lib:bleeding_chance", "add_multiplied_base", 0.017, Group.PROC, 0xE8503A, "mrpg_lib", "Rending Draconite", "Розтинний драконіт"));
        l.add(cut("draconite_daze", "draconite", dra, "mrpg_lib:stun_chance", "add_multiplied_base", 0.017, Group.PROC, 0xE8503A, "mrpg_lib", "Dazing Draconite", "Приголомшливий драконіт"));
        ALL = Collections.unmodifiableList(l);
        for (Cut c : l) {
            BY_ID.put(c.id(), c);
        }
    }

    private GemCatalog() {
    }

    private static Cut cut(String id, String stone, String gem, String attribute, String op, double unit, Group group,
                           int color, String condition, String en, String uk) {
        return new Cut(id, stone, gem, attribute, op, unit, group, color, condition, en, uk);
    }

    /** The operation the catalog gives an attribute's cuts in, null when no cut gives it. */
    public static String operationOf(String attribute) {
        for (Cut c : ALL) {
            if (c.attribute().equals(attribute)) {
                return c.operation();
            }
        }
        return null;
    }

    static double round(double v) {
        return Math.round(v * 100000) / 100000.0;
    }

    public static Cut byId(String id) {
        return BY_ID.get(id);
    }

    /** The cuts of one stone, in their order (pairs are 1↔2, 3↔4, a fifth pairs with the first). */
    public static List<Cut> of(String stone) {
        List<Cut> out = new ArrayList<>();
        for (Cut c : ALL) {
            if (c.stone().equals(stone)) {
                out.add(c);
            }
        }
        return out;
    }

    /** The cut a legendary one gives as its second face. */
    public static Cut pair(Cut cut) {
        List<Cut> same = of(cut.stone());
        int i = same.indexOf(cut);
        int j = i == 4 ? 0 : (i % 2 == 0 ? i + 1 : i - 1);
        return same.get(Math.min(j, same.size() - 1));
    }

    /** A registry entry's path ({@code bold_ruby_q3}, {@code bold_ruby_legendary}) as cut, grade 0..3 and legendary. */
    public record Entry(Cut cut, int grade, boolean legendary) {
    }

    public static Entry parse(String path) {
        if (path.endsWith("_legendary")) {
            Cut c = BY_ID.get(path.substring(0, path.length() - "_legendary".length()));
            return c == null ? null : new Entry(c, 3, true);
        }
        int q = path.lastIndexOf("_q");
        if (q < 0 || q + 3 != path.length()) {
            return null;
        }
        Cut c = BY_ID.get(path.substring(0, q));
        int g = path.charAt(q + 2) - '1';
        return c == null || g < 0 || g > 3 ? null : new Entry(c, g, false);
    }

    /** The ceiling for an attribute (by the group of the first cut that gives it), 0 when no cut gives it. */
    public static double capOf(String attribute) {
        for (Cut c : ALL) {
            if (c.attribute().equals(attribute)) {
                return c.group().cap;
            }
        }
        return 0;
    }

    public static Group groupOf(String attribute) {
        for (Cut c : ALL) {
            if (c.attribute().equals(attribute)) {
                return c.group();
            }
        }
        return null;
    }

    /** The JSON of one registry entry. */
    public static String json(Cut c, int grade, boolean legendary) {
        StringBuilder b = new StringBuilder("{\n");
        if (c.condition() != null) {
            b.append("  \"fabric:load_conditions\": [{ \"condition\": \"fabric:all_mods_loaded\", \"values\": [\"")
                .append(c.condition()).append("\"] }],\n");
        }
        b.append("  \"gem\": \"").append(c.gem()).append("\",\n");
        b.append("  \"bonus\": { \"attribute\": \"").append(c.attribute()).append("\", \"operation\": \"").append(c.operation())
            .append("\", \"value\": ").append(String.format(Locale.ROOT, "%s", c.value(legendary ? 3 : grade))).append(" },\n");
        b.append("  \"color\": \"").append(String.format(Locale.ROOT, "#%06X", c.color())).append("\"\n}\n");
        return b.toString();
    }

    private static final String[] STARS = {"★", "★★", "★★★", "★★★★"};

    public static String nameEn(Cut c, int grade, boolean legendary) {
        return legendary ? "Legendary " + c.en() : c.en() + " " + STARS[grade];
    }

    public static String nameUk(Cut c, int grade, boolean legendary) {
        return legendary ? "Легендарний: " + c.uk() : c.uk() + " " + STARS[grade];
    }
}
