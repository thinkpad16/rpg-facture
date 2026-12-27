package com.example.mod_template;

import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionClass;
import com.example.mod_template.profession.ProfessionPerk;
import com.example.mod_template.profession.ProfessionTree;
import com.example.mod_template.profession.ProfessionTrees;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** What a player reads: both languages say everything, one thing has one name, and every bench can be made. */
class PlayerTextTest {
    private static final Path RES = Path.of("src/main/resources");
    private static final Path MENU = Path.of("src/client/java/com/example/mod_template/client/profession/ProfessionScreen.java");
    private static final JsonObject UK = json("assets/mod_template/lang/uk_ua.json");
    private static final JsonObject EN = json("assets/mod_template/lang/en_us.json");

    private static JsonObject json(String path) {
        try {
            return JsonParser.parseString(Files.readString(RES.resolve(path))).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException(path, e);
        }
    }

    private static void said(String key) {
        assertTrue(UK.has(key), "uk_ua lacks " + key);
        assertTrue(EN.has(key), "en_us lacks " + key);
        assertFalse(EN.get(key).getAsString().matches("(?s).*[А-Яа-яІіЇїЄєҐґ].*"), "en_us is Ukrainian: " + key);
    }

    /** The Ukrainian of the language file wins over the text in the code, so the two must not drift apart. */
    private static void said(String key, String code) {
        said(key);
        assertEquals(code, UK.get(key).getAsString(), key);
    }

    @Test
    void everyTalentIsNamedAndExplainedInBothLanguages() {
        int talents = 0;
        for (Profession profession : Profession.values()) {
            ProfessionTree tree = ProfessionTrees.get(profession);
            said("profession.mod_template." + profession.id() + ".desc");
            for (ProfessionClass c : List.of(tree.classA(), tree.classB())) {
                said(c.descKey(profession), c.description());
                said(c.descKey(profession).replaceFirst("\\.desc$", ""), c.name());
            }
            for (ProfessionPerk perk : tree.perks()) {
                said(perk.nameKey(), perk.name());
                said(perk.descKey(), perk.description());
                talents++;
            }
        }
        assertTrue(talents > 150, "talents: " + talents);
    }

    @Test
    void levelUpTellsEveryProfessionWhatOpened() {
        for (Profession profession : Profession.values()) {
            said("message.mod_template.unlock.opened." + profession.id());
        }
    }

    @Test
    void professionsMenuHasNoTextOfItsOwn() throws IOException {
        String code = Files.readString(MENU).replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)//.*$", "");
        Matcher own = Pattern.compile("\"[^\"\\n]*[А-Яа-яІіЇїЄєҐґ][^\"\\n]*\"").matcher(code);
        assertFalse(own.find(), () -> "text outside the language files: " + own.group());
        List<String> keys = new ArrayList<>();
        for (Matcher m = Pattern.compile("\\btr\\(\"([a-z_]+)\"").matcher(code); m.find(); ) {
            keys.add(m.group(1));
        }
        assertTrue(keys.size() > 150, "keys: " + keys.size());
        keys.forEach(k -> said("ui.mod_template.profession." + k));
        for (String word : List.of("points", "changes")) {
            for (String form : List.of("1", "one", "few", "many")) {
                said("ui.mod_template.profession." + word + "." + form);
            }
        }
    }

    @Test
    void oneThingHasOneName() {
        Pattern old = Pattern.compile("(?iu)гумус|(?<![а-яіїєґ])(тигель|тиглі|тигля)|зливо?к|печатк|(?<![а-яіїєґ])горн(?![а-яіїєґ])|апгрейд|доглянут[ау] рілл"
            + "|(?<![а-яіїєґ])гартуванн|огранован|книг[аиу] ремесел|шляхи\\s+ремесла|(?<![а-яіїєґ])дроп|\\bxp\\b|\\[h\\]");
        UK.entrySet().forEach(e -> {
            if (!e.getKey().endsWith("magma_crucible_staff") && !e.getKey().contains("aether_crucible")) { // names of their own
                assertFalse(old.matcher(e.getValue().getAsString()).find(), e.getKey() + ": " + e.getValue().getAsString());
            }
        });
    }

    /** The miner polishes a stone, the jeweler cuts it. */
    @Test
    void onlyTheJewelerCutsStones() {
        UK.entrySet().forEach(e -> {
            if (e.getKey().contains(".polish.") || e.getKey().contains(".mining") || e.getKey().contains(".miner.")) {
                assertFalse(e.getValue().getAsString().toLowerCase().contains("огранк"), e.getKey());
            }
        });
    }

    /** What only map builders place stays out of the item lists of JEI, EMI and TEI: all of it, and nothing else. */
    @Test
    void technicalItemsAreHiddenFromRecipeViewers() {
        java.util.Set<String> hidden = new java.util.TreeSet<>();
        json("data/c/tags/item/hidden_from_recipe_viewers.json").getAsJsonArray("values").forEach(v -> hidden.add(v.getAsString()));
        java.util.Set<String> technical = new java.util.TreeSet<>();
        Pattern id = Pattern.compile("(?:item|block)\\.(mod_template|potions_ld)\\.(\\w*regenerating\\w*|decor_\\w+|\\w+_spawn_egg|quest_item|keepsake_\\w+)");
        for (String key : EN.keySet()) {
            Matcher m = id.matcher(key);
            if (m.matches()) {
                technical.add(m.group(1) + ":" + m.group(2));
            }
        }
        assertEquals(technical, hidden);
    }

    @Test
    void jewelerBenchAndItsToolsCanBeMade() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        for (String id : List.of("jeweler_table", "jeweler_magnifier_upgrade", "jeweler_scale_upgrade", "jeweler_vise_upgrade")) {
            JsonObject recipe = json("data/mod_template/recipe/" + id + ".json");
            assertEquals("mod_template:" + id, recipe.getAsJsonObject("result").get("id").getAsString());
            JsonObject key = recipe.getAsJsonObject("key");
            StringBuilder used = new StringBuilder();
            recipe.getAsJsonArray("pattern").forEach(row -> used.append(row.getAsString()));
            assertEquals(3, recipe.getAsJsonArray("pattern").size(), id);
            used.toString().chars().filter(c -> c != ' ').forEach(c -> assertTrue(key.has(String.valueOf((char) c)), id + " " + (char) c));
            key.keySet().forEach(c -> assertTrue(used.indexOf(c) >= 0, id + " unused " + c));
            key.entrySet().forEach(e -> {
                JsonObject part = e.getValue().getAsJsonObject();
                if (part.has("item")) {
                    var item = net.minecraft.resources.ResourceLocation.parse(part.get("item").getAsString());
                    assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(item), id + ": no item " + item);
                }
            });
        }
    }
}
