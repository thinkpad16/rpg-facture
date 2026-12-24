package com.example.mod_template.client.compat.datarewriter;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.ledok.datarewriter.api.DataRewriterClientAddon;
import net.ledok.datarewriter.client.gui.EditorLayout;
import net.ledok.datarewriter.client.gui.EditorLayouts;

/**
 * DataRewriter's recipe editor learns the blacksmith's and the jeweler's recipes (loaded only through its
 * "datarewriter_client" entrypoint). Each gets a plain card: what it makes, the metal, the base piece (a jeweler's
 * staff or wand is built on one), up to six parts (an item or a #tag, the amount by the mouse wheel), and the numbers
 * the professions read (kind, tier, level, strikes); a smith's recipe also its forging stages (flames, quenches,
 * tempering, hammer, sharpening, oil), each "auto" unless set. The names and labels are translated
 * ({@code gui.datarewriter.layout.mod_template.*}, {@code gui.datarewriter.field.*}, {@code gui.datarewriter.slot.*}).
 */
public final class DataRewriterLayouts implements DataRewriterClientAddon {

    private static final int PARTS = 6;
    private static final String AUTO = "auto";
    private static final String YES = "yes";
    private static final String NO = "no";
    /** The forging stages that are on or off: key, label. */
    private static final String[][] SWITCHES = {
        {"mid_quench", "Mid quench"}, {"quench", "Final quench"}, {"heavy_hammer", "Heavy hammer"},
        {"sharpen", "Sharpen"}, {"oil", "Forge oil"}};

    @Override
    public void registerClient() {
        register(layout("mod_template:jewelcraft", "Jeweler's table (Professions)", true));
        register(layout("mod_template:forging", "Smith's anvil (Professions)", false));
        // the stations: plain cards, saved just as they are written ({@code station.StationRecipe})
        station("crucible", "Miner's smelter (Professions)", 1,
            field("level", "Profession level", "int", "0", false), field("ticks", "Time, ticks", "int", "120", false),
            field("xp", "Experience for one", "float", "30", false), field("color", "Melt colour RRGGBB", "string", "FF8A28", false));
        station("mortar", "Mortar (Professions)", 1,
            field("amount", "Powder from one", "float", "1", false), field("xp", "Experience for one", "float", "4", false));
        station("drying", "Drying rack (Professions)", 1,
            field("ticks", "Time, ticks", "int", "1200", false), field("xp", "Experience for the work", "float", "2", false));
        station("transmutation", "Transmutation circle (Professions)", 1,
            field("talent", "Alchemist talent", "string", "", false, "", "ore_to_metal", "metal_to_gem", "magnum_opus"),
            field("quality", "Least quality 0-3", "int", "0", false),
            field("sample", "Needs a sample in the other hand", "bool", "false", false),
            field("xp", "Experience for the work", "float", "20", false));
        station("panning", "Gold pan (Professions)", 1,
            field("chance", "Chance in one scoop, 0-1", "float", "0.05", true), field("level", "Profession level", "int", "0", false));
        station("masterwork", "Royal table (Professions)", PARTS,
            field("profession", "Profession", "string", "blacksmith", true, professions()),
            field("level", "Profession level", "int", "30", true), field("coins", "Coins", "int", "100", false),
            field("xp", "Experience for the work", "float", "0", false));
        station("mastery", "Mastery at the royal table (Professions)", PARTS,
            field("profession", "Profession", "string", "blacksmith", true, professions()),
            field("level", "Mastery rank 1-5", "int", "1", true), field("coins", "Coins", "int", "500", false),
            field("xp", "Price in mastery experience", "float", "100000", true));
        station("royal_order", "Royal order on the board (Professions)", PARTS,
            field("profession", "Profession", "string", "blacksmith", true, professions()),
            field("level", "Profession level", "int", "30", true), field("quality", "Least stars 0-4", "int", "2", false));
        station("research", "Research stand (Professions)", PARTS,
            field("level", "Profession level", "int", "20", true), field("xp", "Experience for the discovery", "float", "600", false));
        potion();
    }

    private static String[] professions() {
        return java.util.Arrays.stream(com.example.mod_template.profession.Profession.values())
            .map(com.example.mod_template.profession.Profession::id).toArray(String[]::new);
    }

    private static void station(String type, String name, int parts, JsonObject... fields) {
        EditorLayouts.register(EditorLayout.fromJson(plain("mod_template:" + type, name, parts, "item", fields)));
    }

    /** The alchemy table's potions and oils. */
    private static void potion() {
        EditorLayouts.register(EditorLayout.fromJson(plain("potions_ld:potion_brewing", "Alchemy table (Professions)", 5,
            "item_named", field("cookingTime", "Time, ticks", "int", "300", false))));
    }

    private static JsonObject plain(String type, String name, int parts, String result, JsonObject... fields) {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        o.addProperty("name", name);
        JsonArray slots = new JsonArray();
        for (int i = 0; i < parts; i++) {
            JsonObject part = slot("ingredients[]", "counted_ingredient", i == 0, false);
            part.addProperty("tags", true);
            slots.add(part);
        }
        slots.add(slot("result", result, true, true));
        o.add("slots", slots);
        JsonArray list = new JsonArray();
        for (JsonObject f : fields) {
            list.add(f);
        }
        o.add("fields", list);
        return o;
    }

    private static void register(JsonObject json) {
        EditorLayout layout = EditorLayout.fromJson(json);
        layout.prepareLoad = DataRewriterLayouts::toEditor;
        layout.finishSave = DataRewriterLayouts::fromEditor;
        EditorLayouts.register(layout);
    }

    private static JsonObject layout(String type, String name, boolean jewel) {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        o.addProperty("name", name);
        JsonArray slots = new JsonArray();
        slots.add(slot("metal", "item_named", true, false));
        if (jewel) {
            slots.add(slot("base", "string", false, false));
        }
        for (int i = 0; i < PARTS; i++) {
            JsonObject part = slot("parts[]", "counted_ingredient", false, false);
            part.addProperty("tags", true);
            slots.add(part);
        }
        slots.add(slot("result", "string", true, true));
        o.add("slots", slots);
        JsonArray fields = new JsonArray();
        fields.add(field("kind", "Piece kind", "string", jewel ? "ring" : "weapon", true,
            jewel ? new String[]{"ring", "necklace", "crown", "wand", "staff", "instrument"}
                : new String[]{"weapon", "armor", "shield"}));
        fields.add(field("tier", "Quality tier 1-5", "int", "2", true));
        fields.add(field("level", "Profession level", "int", "0", true));
        fields.add(field("strikes", "Hammer strikes", "int", jewel ? "4" : "5", true));
        if (!jewel) {
            fields.add(field("alloy", "Alloy ore", "string", "", false, "none"));
            // the forging stages: "auto" leaves one to the tier and the level
            fields.add(field("flames", "Flames", "string", AUTO, false, AUTO, "coal", "coal, soul", "coal, amethyst, blaze",
                "soul, amethyst, magma, dragon"));
            for (String[] s : SWITCHES) {
                fields.add(field(s[0], s[1], "string", AUTO, false, AUTO, YES, NO));
            }
            fields.add(field("tempering", "Tempering passes", "string", AUTO, false, AUTO, "0", "3", "5", "7"));
        }
        o.add("fields", fields);
        return o;
    }

    private static JsonObject slot(String field, String format, boolean required, boolean result) {
        JsonObject s = new JsonObject();
        s.addProperty("field", field);
        s.addProperty("format", format);
        if (required) {
            s.addProperty("required", true);
        }
        if (result) {
            s.addProperty("result", true);
        }
        return s;
    }

    private static JsonObject field(String path, String label, String type, String def, boolean required, String... suggestions) {
        JsonObject f = new JsonObject();
        f.addProperty("field", path);
        f.addProperty("label", label);
        f.addProperty("type", type);
        f.addProperty("default", def);
        if (required) {
            f.addProperty("required", true);
        }
        if (suggestions.length > 0) {
            JsonArray s = new JsonArray();
            for (String v : suggestions) {
                s.add(v);
            }
            f.add("suggestions", s);
        }
        return f;
    }

    /** A recipe as the professions write it, put in the editor's shape: each part as {"ingredient": ..., "count": n}. */
    static JsonObject toEditor(JsonObject recipe) {
        JsonObject out = recipe.deepCopy();
        if (out.get("stages") instanceof JsonObject stages) {
            out.remove("stages");
            for (var e : stages.entrySet()) {
                out.add(e.getKey(), e.getValue());
            }
        }
        if (out.get("hammer") instanceof JsonElement h && h.isJsonPrimitive() && !out.has("heavy_hammer")) {
            out.addProperty("heavy_hammer", "heavy".equalsIgnoreCase(h.getAsString()));
        }
        out.remove("hammer");
        if (out.get("flames") instanceof JsonArray flames) {
            StringBuilder s = new StringBuilder();
            for (JsonElement f : flames) {
                s.append(s.isEmpty() ? "" : ", ").append(f.getAsString());
            }
            out.addProperty("flames", s.toString());
        }
        for (String[] s : SWITCHES) {
            if (out.get(s[0]) instanceof JsonElement v && v.isJsonPrimitive()) {
                out.addProperty(s[0], v.getAsBoolean() ? YES : NO);
            }
        }
        if (out.get("tempering") instanceof JsonElement v && v.isJsonPrimitive()) {
            out.addProperty("tempering", v.getAsString());
        }
        if (out.get("metal") instanceof JsonElement m && m.isJsonPrimitive()) {
            JsonObject metal = new JsonObject();
            metal.addProperty("item", m.getAsString());
            metal.addProperty("count", 1);
            out.add("metal", metal);
        }
        if (out.get("parts") instanceof JsonArray parts) {
            JsonArray edited = new JsonArray();
            for (JsonElement e : parts) {
                if (!(e instanceof JsonObject p) || p.has("ingredient")) {
                    edited.add(e);
                    continue;
                }
                String key = p.has("tag") ? "#" + p.get("tag").getAsString() : p.has("item") ? p.get("item").getAsString() : "";
                JsonObject ing = new JsonObject();
                if (key.startsWith("#")) {
                    ing.addProperty("tag", key.substring(1));
                } else {
                    ing.addProperty("item", key);
                }
                JsonObject q = new JsonObject();
                q.add("ingredient", ing);
                q.addProperty("count", p.has("count") ? p.get("count").getAsInt() : 1);
                edited.add(q);
            }
            out.add("parts", edited);
        }
        return out;
    }

    /** What the editor built, back in the professions' own shape: parts as {"item": "id" or "#tag", "count": n}. */
    static JsonObject fromEditor(JsonObject recipe) {
        JsonObject out = recipe.deepCopy();
        if (out.get("parts") instanceof JsonArray parts) {
            JsonArray plain = new JsonArray();
            for (JsonElement e : parts) {
                if (!(e instanceof JsonObject p)) {
                    continue;
                }
                JsonObject ing = p.get("ingredient") instanceof JsonObject i ? i : p;
                String key = ing.has("tag") ? "#" + ing.get("tag").getAsString()
                    : ing.has("item") ? ing.get("item").getAsString() : ing.has("id") ? ing.get("id").getAsString() : "";
                if (key.isEmpty()) {
                    continue;
                }
                JsonObject q = new JsonObject();
                q.addProperty("item", key);
                q.addProperty("count", p.has("count") ? Math.max(1, p.get("count").getAsInt()) : 1);
                plain.add(q);
            }
            out.add("parts", plain);
        } else {
            out.add("parts", new JsonArray());
        }
        if (out.get("base") instanceof JsonElement b && b.isJsonPrimitive() && b.getAsString().isBlank()) {
            out.remove("base");
        }
        if (out.get("alloy") instanceof JsonElement a && a.isJsonPrimitive() && a.getAsString().isBlank()) {
            out.remove("alloy");
        }
        String flames = text(out, "flames");
        out.remove("flames");
        if (!flames.isEmpty() && !flames.equalsIgnoreCase(AUTO)) {
            JsonArray list = new JsonArray();
            for (String f : flames.split("[,;\\s]+")) {
                if (!f.isBlank()) {
                    list.add(f.trim().toLowerCase(java.util.Locale.ROOT));
                }
            }
            out.add("flames", list);
        }
        for (String[] s : SWITCHES) {
            String v = text(out, s[0]).toLowerCase(java.util.Locale.ROOT);
            out.remove(s[0]);
            if (v.equals(YES) || v.equals("true")) {
                out.addProperty(s[0], true);
            } else if (v.equals(NO) || v.equals("false")) {
                out.addProperty(s[0], false);
            }
        }
        String tempering = text(out, "tempering");
        out.remove("tempering");
        if (tempering.matches("\\d+")) {
            out.addProperty("tempering", Integer.parseInt(tempering));
        }
        return out;
    }

    private static String text(JsonObject o, String key) {
        return o.get(key) instanceof JsonElement e && e.isJsonPrimitive() ? e.getAsString().trim() : "";
    }
}
