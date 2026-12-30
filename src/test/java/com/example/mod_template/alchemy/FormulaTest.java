package com.example.mod_template.alchemy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.alchemy.ether.Ether;
import com.example.mod_template.alchemy.formula.Atlas;
import com.example.mod_template.alchemy.formula.Catalyst;
import com.example.mod_template.alchemy.formula.ElixirEffects;
import com.example.mod_template.alchemy.formula.ElixirRules;
import com.example.mod_template.alchemy.formula.Formula;
import com.example.mod_template.alchemy.formula.Secrets;
import com.example.mod_template.gather.GatherKind;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The formulas of elixirs: how many there are, that none is worth much more than another, and that a secret can be found. */
class FormulaTest {

    private static final Path RES = Path.of("src/main/resources/assets/mod_template");
    private static final List<Catalyst> ALL = List.of(Catalyst.values());

    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void everyFormulaHasItsOwnId() {
        Set<String> ids = new HashSet<>();
        int many = 0;
        for (Ether e : Ether.values()) {
            for (GatherKind p : Formula.POWDER_KINDS) {
                for (Catalyst a : ALL) {
                    many++;
                    ids.add(new Formula(e, p, a, null).id().toString());
                    for (Catalyst b : ALL) {
                        if (b.ordinal() > a.ordinal()) {
                            many++;
                            ids.add(new Formula(e, p, a, b).id().toString());
                            assertEquals(new Formula(e, p, a, b), new Formula(e, p, b, a), "the order of catalysts means nothing");
                        }
                    }
                }
            }
        }
        assertEquals(many, ids.size());
        assertTrue(many > 20_000, "variety: " + many);
    }

    @Test
    void catalystsAreDistinctAndOpenOneAfterAnother() {
        Set<Item> items = new HashSet<>();
        Set<String> stats = new HashSet<>();
        int before = 0;
        for (Catalyst c : ALL) {
            assertTrue(items.add(c.item()), c + " shares its item");
            assertTrue(stats.add(c.attribute().toString()), c + " shares its stat");
            assertTrue(c.level() >= before && c.level() <= 85, c.toString());
            before = c.level();
            assertTrue(c.unit() * 5 <= 10, c + ": the best elixir gives no more than a tenth of a stat");
        }
        assertEquals(EnumSet.allOf(Catalyst.Kin.class).size(), ALL.stream().map(Catalyst::kin).distinct().count());
        for (Catalyst.Kin k : Catalyst.Kin.values()) {
            assertTrue(ALL.stream().filter(c -> c.kin() == k).count() >= 3, k + " gives a riddle away");
        }
    }

    @Test
    void aSecondCatalystIsAChoiceNotAGift() {
        Formula one = new Formula(Ether.FIRE, GatherKind.HERB, Catalyst.SUGAR, null);
        Formula two = new Formula(Ether.FIRE, GatherKind.HERB, Catalyst.SUGAR, Catalyst.IRON);
        for (int g = 0; g < 4; g++) {
            assertEquals(one.parts(g), two.parts(g) + 1, "one catalyst is stronger in its own stat");
        }
        assertEquals(30, one.level());
        assertEquals(35, two.level());
        assertEquals(85, new Formula(Ether.WATER, GatherKind.HERB, Catalyst.SUGAR, Catalyst.BREATH).level());
        // the best elixir of an ether: 6% of its power and 16 points of its fusion
        assertTrue(ElixirEffects.POWER * 4 <= 6 && ElixirEffects.FUSE * 4 <= 16);
    }

    @Test
    void anOilIsNoStrongerThanItsLevelMayGive() {
        for (OilKind o : OilKind.values()) {
            for (int g = 1; g < 4; g++) {
                assertTrue(OilKind.fuse(g) > OilKind.fuse(g - 1));
                assertTrue(OilKind.lent(g) >= OilKind.lent(g - 1));
            }
            assertTrue(o.color() != 0);
        }
        assertEquals(35, OilKind.fuse(3));
        assertTrue(OilKind.lent(3) < 8, "a blade that has power of its own always has more");
        assertEquals(OilKind.values().length, java.util.Arrays.stream(OilKind.values()).map(OilKind::color).distinct().count());
    }

    @Test
    void aSecretCanAlwaysBeFound() {
        for (long seed = 1; seed < 200; seed++) {
            for (int n = 0; n < Secrets.NAMED + 9; n++) {
                Formula f = Secrets.roll(seed, n, ALL);
                assertNotNull(f);
                assertNotNull(f.second());
                assertEquals(Secrets.ether(n), f.ether());
                assertTrue(f.level() <= Secrets.level(n), "secret " + n + " asks for more than its level: " + f.id());
                assertEquals(f, Secrets.roll(seed, n, ALL), "a world keeps its secrets");
                assertTrue(Secrets.compare(f, f).solved());
            }
        }
        assertNotEquals(Secrets.roll(1, 0, ALL), Secrets.roll(2, 0, ALL));
    }

    /** The atlas counts what was brewed on each ether, whatever the powder, and its steps come one after another. */
    @Test
    void theAtlasFillsStepByStep() {
        Set<String> atlas = new HashSet<>();
        assertTrue(Atlas.note(atlas, new Formula(Ether.FIRE, GatherKind.HERB, Catalyst.SUGAR, null)));
        assertFalse(Atlas.note(atlas, new Formula(Ether.FIRE, GatherKind.MOSS, Catalyst.SUGAR, null)), "another powder is nothing new");
        assertTrue(Atlas.note(atlas, new Formula(Ether.FIRE, GatherKind.MOSS, Catalyst.SUGAR, Catalyst.IRON)), "the second one is");
        assertTrue(Atlas.note(atlas, new Formula(Ether.FROST, GatherKind.MOSS, Catalyst.SUGAR, null)));
        assertEquals(2, Atlas.count(atlas, Ether.FIRE, ALL));
        assertEquals(1, Atlas.count(atlas, Ether.FROST, ALL));
        assertEquals(0, Atlas.count(atlas, Ether.SOUL, ALL));

        assertEquals(List.of(10, 19, 28), List.of(Atlas.need(1, 28), Atlas.need(2, 28), Atlas.need(3, 28)));
        for (int all = 3; all <= 40; all++) { // fewer mods, fewer catalysts
            int before = 0;
            for (int n = 0; n <= all; n++) {
                int step = Atlas.step(n, all);
                assertTrue(step == before || step == before + 1, n + " of " + all);
                before = step;
            }
            assertEquals(Atlas.WHOLE, before);
            assertTrue(Atlas.step(all - 1, all) < Atlas.WHOLE, "the stone takes every one");
        }
        assertEquals(0, Atlas.step(0, 0), "without catalysts there is nothing to know");
    }

    @Test
    void theServerSaysHowStrongElixirsAre() {
        assertEquals(1.0, ElixirRules.strength());
        assertEquals(Formula.TICKS, ElixirRules.ticks());
        int turn = ElixirRules.turn();
        try {
            ElixirRules.set(150, 5);
            assertEquals(1.5, ElixirRules.strength());
            assertEquals(5 * 60 * 20, ElixirRules.ticks());
            ElixirRules.set(150, 5);
            assertEquals(turn + 1, ElixirRules.turn(), "the same rules change nothing");
        } finally {
            ElixirRules.set(ElixirRules.STRENGTH, ElixirRules.MINUTES);
        }
    }

    /** Following the book's advice, whatever is at hand, fills an ether's page to the end and never sends one back. */
    @Test
    void theBookAdvisesOnlyWhatIsNew() {
        Set<String> atlas = new HashSet<>();
        assertEquals(1, Atlas.advise(atlas, Ether.FIRE, ALL, Formula.PAIR_LEVEL - 1, c -> false, 0).size(), "no pairs before their level");
        assertEquals(List.of(Catalyst.BREATH, Catalyst.SUGAR), Atlas.advise(atlas, Ether.FIRE, ALL, 100, c -> c == Catalyst.BREATH, 0), "what is at hand comes first");
        assertFalse(Atlas.advise(atlas, Ether.FIRE, ALL, 40, c -> true, 0).contains(Catalyst.BREATH));
        for (Catalyst c : Atlas.advise(atlas, Ether.FIRE, ALL, 40, c -> c == Catalyst.BREATH, 3)) {
            assertTrue(c.level() <= 40, "nothing this level cannot use");
        }
        int brews = 0;
        for (var next = Atlas.advise(atlas, Ether.FIRE, ALL, 100, c -> c.ordinal() % 3 == 0, 0); !next.isEmpty();
             next = Atlas.advise(atlas, Ether.FIRE, ALL, 100, c -> c.ordinal() % 3 == 0, brews)) {
            assertTrue(Atlas.note(atlas, new Formula(Ether.FIRE, GatherKind.HERB, next.get(0), next.size() > 1 ? next.get(1) : null)));
            assertTrue(next.size() == 1 || next.get(0) != next.get(1));
            assertTrue(++brews <= ALL.size() / 2, "every advice tells of two new ones");
        }
        assertEquals(ALL.size(), Atlas.count(atlas, Ether.FIRE, ALL));
    }

    @Test
    void theSteamTellsHowMuchIsRight() {
        Formula secret = new Formula(Ether.SOUL, GatherKind.LILY, Catalyst.ECHO, Catalyst.PEARL);
        assertEquals("0-", Secrets.compare(secret, new Formula(Ether.SOUL, GatherKind.HERB, Catalyst.SUGAR, Catalyst.IRON)).pack());
        assertEquals("1-", Secrets.compare(secret, new Formula(Ether.SOUL, GatherKind.HERB, Catalyst.PEARL, Catalyst.IRON)).pack());
        assertEquals("0+", Secrets.compare(secret, new Formula(Ether.SOUL, GatherKind.LILY, Catalyst.SUGAR, Catalyst.IRON)).pack());
        assertFalse(Secrets.compare(secret, new Formula(Ether.SOUL, GatherKind.HERB, Catalyst.PEARL, Catalyst.ECHO)).solved());
        assertTrue(Secrets.compare(secret, new Formula(Ether.SOUL, GatherKind.LILY, Catalyst.PEARL, Catalyst.ECHO)).solved());
    }

    @Test
    void everythingHasItsWordsAndItsPicture() throws Exception {
        for (String lang : List.of("uk_ua", "en_us")) {
            JsonObject t = JsonParser.parseString(Files.readString(RES.resolve("lang/" + lang + ".json"))).getAsJsonObject();
            Set<String> names = new HashSet<>();
            for (int n = 0; n < Secrets.NAMED; n++) {
                assertTrue(t.has("secret.mod_template." + n) && names.add(t.get("secret.mod_template." + n).getAsString()), lang + " secret " + n);
            }
            for (Ether e : Ether.values()) {
                for (String k : List.of("ether.mod_template.", "elixir.mod_template.", "item.mod_template.ether_", "effect.mod_template.ether_",
                    "effect.mod_template.spark_", "tooltip.mod_template.spark.", "tooltip.mod_template.ether.where.")) {
                    assertTrue(t.has(k + e.id()), lang + " " + k + e.id());
                }
            }
            Set<String> of = new HashSet<>();
            for (Catalyst c : ALL) {
                assertTrue(t.has("effect.mod_template.catalyst_" + c.id()), lang + " " + c);
                assertTrue(of.add(t.get("catalyst.mod_template." + c.id()).getAsString()), lang + ": two elixirs of one name, " + c);
                assertTrue(t.has("riddle.mod_template.kin." + c.kin().id()));
            }
            for (int step = Atlas.FEARLESS; step <= Atlas.WHOLE; step++) {
                assertTrue(t.has("message.mod_template.atlas.step." + step) && t.has("screen.mod_template.atlas.gift." + step), lang + " step " + step);
            }
            for (String k : List.of("item.mod_template.written_recipe", "item.mod_template.written_recipe.of", "tooltip.mod_template.written_recipe.part",
                "message.mod_template.written_recipe.done", "message.mod_template.written_recipe.marked", "message.mod_template.ether.leads",
                "message.mod_template.ether.spring", "screen.mod_template.atlas.advise")) {
                assertTrue(t.has(k), lang + " " + k);
            }
            for (var temper : com.example.mod_template.alchemy.brew.Temper.values()) {
                assertTrue(temper.ether() == null || t.has(temper.key()), lang + " " + temper);
            }
            for (GatherKind p : Formula.POWDER_KINDS) {
                assertTrue(t.has("riddle.mod_template.powder." + p.id()));
                assertTrue(t.has("tooltip.mod_template.twist." + Formula.Twist.of(p).name().toLowerCase(java.util.Locale.ROOT)));
            }
            for (OilKind o : OilKind.values()) {
                assertTrue(t.has("tooltip.mod_template.oil." + o.id()) && t.has("tooltip.mod_template.oil.coat." + o.id()), lang + " " + o);
            }
        }
        for (Ether e : Ether.values()) {
            for (String p : List.of("mob_effect/ether_", "mob_effect/spark_", "item/ether_")) {
                assertTrue(Files.exists(RES.resolve("textures/" + p + e.id() + ".png")), p + e.id());
            }
        }
        assertTrue(Files.exists(RES.resolve("textures/item/written_recipe.png")) && Files.exists(RES.resolve("models/item/written_recipe.json")));
        assertTrue(Files.exists(RES.resolve("textures/block/brew_flame.png")) && Files.exists(RES.resolve("textures/block/brew_flame.png.mcmeta")));
        for (Catalyst c : ALL) {
            assertTrue(Files.exists(RES.resolve("textures/mob_effect/catalyst_" + c.id() + ".png")), c.toString());
        }
    }
}
