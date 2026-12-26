package com.example.mod_template.weapon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** The RPG weapons are a Java list plus generated files: nothing may be missing on either side. */
class WeaponFilesTest {
    private static final Path RES = Path.of("src/main/resources");
    private static final Path JAVA = Path.of("src/main/java/com/example/mod_template/weapon");
    private static final Pattern SERIES = Pattern.compile("series\\(\\d, \"(\\w+)\", \"(\\w+)\"((?:, \"\\w+\")+)\\)");
    private static final Pattern NAMED = Pattern.compile("named\\(\"(\\w+)\", \"(\\w+)\"((?:, \"\\w+\")+)\\)");

    private static final Pattern SERIES_2 = Pattern.compile("series2\\(\\d, \"(\\w+)\", \"(\\w+)\"((?:, \"\\w+\")+)\\)");
    private static final Pattern NAMED_2 = Pattern.compile("named2\\(\"(\\w+)\", \"(\\w+)\"((?:, \"\\w+\")+)\\)");
    private static final Pattern BOWS = Pattern.compile("bow\\((\\w+), \"(\\w+)\", .*?((?:, \"\\w+\")+)\\)");

    private static final Pattern STAVES = Pattern.compile("stave\\(\"(\\w+)\", \"(\\w+)\"((?:, \"\\w+\")+)\\)");
    private static final Pattern HEAVY = Pattern.compile("heavy\\(\"(\\w+)\", \"(\\w+)\"((?:, \"\\w+\")+)\\)");
    private static final Pattern SHIELD_FAMILIES = Pattern.compile("family\\((\\d), \"(\\w+)\"((?:, \"\\w+\")+)\\)");
    private static final Pattern NAMED_SHIELDS = Pattern.compile("(named)\\(\"(\\w+)\"((?:, \"\\w+\")+)\\)");

    private static JsonObject json(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    private static Map<String, List<String>> list(Pattern pattern, String file, int id) throws IOException {
        Map<String, List<String>> out = new LinkedHashMap<>();
        Matcher m = pattern.matcher(Files.readString(JAVA.resolve(file)));
        while (m.find()) {
            List<String> passives = Stream.of(m.group(id + 1).split(",")).map(s -> s.replace("\"", "").trim()).filter(s -> !s.isEmpty()).toList();
            assertNull(out.put(m.group(id), passives), m.group(id) + " is listed twice");
        }
        return out;
    }

    private static Map<String, List<String>> named() throws IOException {
        Map<String, List<String>> out = list(NAMED, "RpgWeapons.java", 2);
        out.putAll(list(NAMED_2, "RpgWeapons.java", 2));
        out.putAll(list(STAVES, "RpgWeapons.java", 2));
        out.putAll(list(HEAVY, "RpgWeapons.java", 2));
        out.putAll(list(NAMED_SHIELDS, "RpgShields.java", 2));
        out.put("red_bough_bow", list(BOWS, "WeaponBows.java", 2).get("red_bough_bow"));
        return out;
    }

    private static Map<String, List<String>> shields() throws IOException {
        Map<String, List<String>> out = list(SHIELD_FAMILIES, "RpgShields.java", 2);
        out.putAll(list(NAMED_SHIELDS, "RpgShields.java", 2));
        return out;
    }

    private static Map<String, List<String>> all() throws IOException {
        Map<String, List<String>> out = list(SERIES, "RpgWeapons.java", 2);
        out.putAll(list(SERIES_2, "RpgWeapons.java", 2));
        out.putAll(list(BOWS, "WeaponBows.java", 2));
        out.putAll(named());
        out.putAll(shields());
        return out;
    }

    private static Set<String> names(String folder) throws IOException {
        try (Stream<Path> files = Files.list(RES.resolve(folder))) {
            return files.map(p -> p.getFileName().toString().replaceAll("\\.\\w+$", "")).collect(Collectors.toCollection(TreeSet::new));
        }
    }

    /** Raised as Paladins and Arsenal raise theirs: any other offset tears the shield off the hand. */
    @Test
    void everyRaisedShieldStaysInTheHand() throws IOException {
        Map<String, String> pose = Map.of("thirdperson_righthand", "[-135,-45,-180] [0,-1.5,1.5]", "thirdperson_lefthand", "[45,45,0] [0,-1.5,1.5]",
            "firstperson_righthand", "[0,-90,0] [0,-1,-1]", "firstperson_lefthand", "[0,90,0] [0,-1,-1]");
        for (String id : shields().keySet()) {
            JsonObject display = json(RES.resolve("assets/mod_template/models/item/" + id + "_blocking.json")).getAsJsonObject("display");
            pose.forEach((hand, value) -> assertEquals(value,
                display.getAsJsonObject(hand).get("rotation") + " " + display.getAsJsonObject(hand).get("translation"), id + " " + hand));
        }
    }

    @Test
    void everyWeaponTypeHasItsCreativeTab() throws IOException {
        String code = Files.readString(JAVA.resolve("RpgWeapons.java"));
        Set<String> sorted = new HashSet<>();
        Matcher tab = Pattern.compile("weapons\\((\\w+_TAB), \"\\w+\"((?:, \"\\w+\")+)\\)").matcher(code);
        while (tab.find()) {
            Matcher type = Pattern.compile("\\w+").matcher(tab.group(2));
            while (type.find()) {
                assertTrue(sorted.add(type.group()), type.group() + " is in two tabs");
            }
        }
        for (Pattern pattern : List.of(SERIES, NAMED, SERIES_2, NAMED_2, HEAVY)) {
            Matcher m = pattern.matcher(code);
            while (m.find()) {
                assertTrue(sorted.contains(m.group(1)), m.group(2) + ": no tab lists the type " + m.group(1));
            }
        }
    }

    @Test
    void everyFlatWeaponIsHeldByItsOwnHandle() throws IOException {
        int flat = 0;
        for (String id : all().keySet()) {
            JsonObject model = json(RES.resolve("assets/mod_template/models/item/" + id + ".json"));
            if (model.has("parent") && model.get("parent").getAsString().startsWith("mod_template:item/weapon_base/")) {
                assertTrue(model.has("display") && model.getAsJsonObject("display").has("thirdperson_righthand")
                    && model.getAsJsonObject("display").has("thirdperson_lefthand"), id + " has no grip: run tools/weapons/grip.py");
                flat++;
            }
        }
        assertEquals(103 + 28, flat);
    }

    @Test
    void everyWeaponHasItsModelTextureNameAndPassives() throws IOException {
        Map<String, List<String>> all = all();
        Set<String> shields = shields().keySet();
        assertEquals(42, shields.size());
        assertEquals(66 + 65 + 42 + 28 + 10, all.size());
        JsonObject uk = json(RES.resolve("assets/mod_template/lang/uk_ua.json"));
        JsonObject en = json(RES.resolve("assets/mod_template/lang/en_us.json"));
        Set<String> spells = names("data/mod_template/spell");
        for (var e : all.entrySet()) {
            String id = e.getKey();
            assertTrue(Files.exists(RES.resolve("assets/mod_template/models/item/" + id + ".json")), id + " model");
            assertTrue(Files.exists(RES.resolve("assets/mod_template/textures/item/weapon/" + id + ".png")), id + " texture");
            assertTrue(uk.has("item.mod_template." + id) && en.has("item.mod_template." + id), id + " name");
            if (id.endsWith("_bow")) {
                for (int i = 0; i < 3; i++) {
                    assertTrue(Files.exists(RES.resolve("assets/mod_template/models/item/" + id + "_pulling_" + i + ".json"))
                        && Files.exists(RES.resolve("assets/mod_template/textures/item/weapon/" + id + "_pulling_" + i + ".png")), id + " drawing frame " + i);
                }
            } else if (shields.contains(id)) {
                assertTrue(Files.exists(RES.resolve("assets/mod_template/models/item/" + id + "_blocking.json")), id + " raised");
            } else {
                assertTrue(Files.exists(RES.resolve("data/mod_template/weapon_attributes/" + id + ".json")), id + " swing");
            }
            for (String passive : e.getValue()) {
                assertTrue(spells.contains(passive), id + " passive " + passive);
            }
        }
    }

    @Test
    void everyPassiveIsUsedAndNamedOnce() throws IOException {
        Set<String> used = new TreeSet<>();
        all().values().forEach(used::addAll);
        used.add("blood_hex_burst"); // called by the hex itself
        used.add("hound_dash_cut"); // called by the dash
        used.addAll(Set.of("tide_spit", "shade_bolt", "valkyrie_light")); // cast by the summoned creatures
        assertEquals(names("data/mod_template/spell"), used);

        Set<String> own = new HashSet<>();
        for (var e : named().entrySet()) {
            assertTrue(own.add(e.getValue().get(0)), e.getKey() + " shares its passive");
        }
        JsonObject uk = json(RES.resolve("assets/mod_template/lang/uk_ua.json"));
        for (List<String> passives : all().values()) {
            assertTrue(uk.has("spell.mod_template." + passives.get(0) + ".name"), passives.get(0));
            assertTrue(uk.has("spell.mod_template." + passives.get(0) + ".description"), passives.get(0));
        }
    }

    /** The owner's rule: a passive works by its cooldown, never by chance; a description that names the seconds names the true ones. */
    @Test
    void passivesWorkByCooldownNotByChance() throws IOException {
        Map<String, String> told = Map.of("furnace_heat", "furnace_ignite", "blood_thirst", "blood_thirst_cut"); // the half that waits has no text of its own
        JsonObject uk = json(RES.resolve("assets/mod_template/lang/uk_ua.json"));
        JsonObject en = json(RES.resolve("assets/mod_template/lang/en_us.json"));
        int timed = 0;
        for (String spell : names("data/mod_template/spell")) {
            assertFalse(Files.readString(RES.resolve("data/mod_template/spell/" + spell + ".json")).contains("\"chance"), spell + " works by chance");
            String key = "spell.mod_template." + spell + ".description";
            if (!uk.has(key)) {
                continue;
            }
            assertFalse(uk.get(key).getAsString().contains("шанс") || en.get(key).getAsString().contains("chance"), spell + " speaks of a chance");
            Matcher m = Pattern.compile("^Раз на (\\d+) с ").matcher(uk.get(key).getAsString());
            if (m.find()) {
                JsonObject cooldown = json(RES.resolve("data/mod_template/spell/" + told.getOrDefault(spell, spell) + ".json")).getAsJsonObject("cost").getAsJsonObject("cooldown");
                assertEquals(Integer.parseInt(m.group(1)), cooldown.get("duration").getAsInt(), spell);
                assertFalse(cooldown.get("haste_affected").getAsBoolean(), spell);
                assertTrue(en.get(key).getAsString().startsWith("Once every " + m.group(1) + " seconds "), spell);
                timed++;
            }
        }
        assertEquals(72, timed);
    }

    @Test
    void everySummonedCreatureHasItsBodyTexturesAndName() throws IOException {
        Matcher m = Pattern.compile("= creature\\(\"(\\w+)\"").matcher(Files.readString(JAVA.resolve("SummonedCreatures.java")));
        String shapes = Files.readString(Path.of("src/client/java/com/example/mod_template/client/weapon/CreatureShapes.java"));
        StringBuilder spells = new StringBuilder();
        for (String spell : names("data/mod_template/spell")) {
            spells.append(Files.readString(RES.resolve("data/mod_template/spell/" + spell + ".json")));
        }
        JsonObject uk = json(RES.resolve("assets/mod_template/lang/uk_ua.json"));
        int found = 0;
        while (m.find()) {
            String id = m.group(1);
            assertTrue(shapes.contains("LayerDefinition " + id + "()"), id + " body");
            assertTrue(Files.exists(RES.resolve("assets/mod_template/textures/entity/summon/" + id + ".png"))
                && Files.exists(RES.resolve("assets/mod_template/textures/entity/summon/" + id + "_glow.png")), id + " textures");
            assertTrue(uk.has("entity.mod_template." + id), id + " name");
            assertTrue(spells.indexOf("\"mod_template:" + id + "\"") >= 0, id + " is never called");
            found++;
        }
        assertEquals(6, found);
    }

    @Test
    void effectModelsOnTheClientExist() throws IOException {
        Matcher m = Pattern.compile("(orbiting|around|turning)\\(WeaponEffects\\.\\w+, \"(\\w+)\"")
            .matcher(Files.readString(Path.of("src/client/java/com/example/mod_template/client/weapon/ClientWeapons.java")));
        int found = 0;
        while (m.find()) {
            String model = "spell_effect/" + (m.group(1).equals("orbiting") ? "orbit_" : "") + m.group(2);
            assertTrue(Files.exists(RES.resolve("assets/mod_template/models/" + model + ".json")), model);
            found++;
        }
        assertTrue(found > 20);
    }

    @Test
    void onlyTheFirstSeriesAreForged() throws IOException {
        StringBuilder recipes = new StringBuilder();
        try (Stream<Path> files = Files.walk(RES.resolve("data/mod_template/recipe"))) {
            for (Path p : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                recipes.append(Files.readString(p));
            }
        }
        Set<String> forged = list(SERIES, "RpgWeapons.java", 2).keySet();
        for (String id : all().keySet()) {
            if (forged.contains(id)) {
                continue;
            }
            assertFalse(recipes.indexOf("\"mod_template:" + id + "\"") >= 0, id + " must have no recipe");
        }
        for (String id : forged) {
            assertTrue(recipes.indexOf("\"mod_template:" + id + "\"") >= 0, id + " must be forged");
        }
    }

    @Test
    void effectModelsAndEffectsNamedInSpellsExist() throws IOException {
        Path assets = RES.resolve("assets/mod_template");
        Set<String> effects = names("assets/mod_template/textures/mob_effect");
        try (Stream<Path> files = Files.list(RES.resolve("data/mod_template/spell"))) {
            for (Path p : files.toList()) {
                visit(json(p), id -> {
                    String path = id.substring("mod_template:".length()).replaceAll("\\|.*", ""); // "effect|stacks"
                    boolean known = effects.contains(path) || Files.exists(assets.resolve("textures/entity/summon/" + path + ".png")) || Files.exists(p.resolveSibling(path + ".json")) || Files.exists(assets.resolve("models/" + path + ".json")) || Files.exists(assets.resolve("models/item/" + path + ".json"))
                        || Set.of("health_before", "stacks", "caster_stacks", "hex_owner", "step_back", "anchor", "dash", "near", "night", "airborne").contains(path);
                    assertTrue(known, p.getFileName() + " names " + id);
                });
            }
        }
    }

    private static void visit(JsonElement e, java.util.function.Consumer<String> ids) {
        if (e.isJsonObject()) {
            e.getAsJsonObject().asMap().values().forEach(v -> visit(v, ids));
        } else if (e.isJsonArray()) {
            e.getAsJsonArray().forEach(v -> visit(v, ids));
        } else if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() && e.getAsString().startsWith("mod_template:")) {
            ids.accept(e.getAsString());
        }
    }
}
