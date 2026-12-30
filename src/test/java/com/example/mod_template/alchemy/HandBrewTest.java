package com.example.mod_template.alchemy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.alchemy.brew.BrewPlan;
import com.example.mod_template.alchemy.brew.HandBrew;
import com.example.mod_template.alchemy.brew.HandWord;
import com.example.mod_template.alchemy.brew.Temper;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** The steps worked out of a recipe, and the hands that follow them well, badly or not at all. */
class HandBrewTest {

    private record Case(String id, int level, int time, int stuffs, int bottles, boolean strong) {
        BrewPlan plan() {
            return BrewPlan.of(id, level, time, stuffs, bottles, strong);
        }
    }

    /** Every shape a recipe of the table can have. */
    private static List<Case> cases() {
        List<Case> out = new ArrayList<>();
        int n = 0;
        for (int level : new int[] {1, 5, 20, 30, 45, 60, 85, 100}) {
            for (int time : new int[] {1, 60, 140, 200, 400, 600, 1200}) {
                for (int stuffs = 0; stuffs <= 4; stuffs++) {
                    out.add(new Case("test:brew_" + n++, level, time, stuffs, n % 5, n % 7 == 0));
                }
            }
        }
        return out;
    }

    @Test
    void everyRecipeGetsStepsThatFitIntoItsSand() {
        for (Case c : cases()) {
            BrewPlan p = c.plan();
            assertTrue(p.turns() >= 1 && p.turns() <= 5, c.toString());
            assertEquals(p.turns(), p.vigorous().length);
            assertTrue(p.sand() <= Math.max(60, c.time), c + " takes longer than the table alone: " + p.sand());
            int throwsLeft = c.stuffs - p.firstThrows();
            int turn = 0;
            float at = -1f;
            for (BrewPlan.Task t : p.tasks()) {
                assertTrue(t.turn() >= turn && t.turn() < p.turns(), c.toString());
                assertTrue(t.turn() > turn || t.at() > at, c + ": two things at once");
                turn = t.turn();
                at = t.at();
                assertTrue(at >= 0f && at < 1f);
                if (t.kind() == BrewPlan.Kind.THROW) {
                    assertEquals(c.stuffs - throwsLeft, t.arg(), c + ": out of order");
                    throwsLeft--;
                } else {
                    assertTrue(t.strokes() >= 2 && t.strokes() <= 4);
                }
            }
            assertEquals(0, throwsLeft, c + ": something is never thrown in");
            assertEquals(c.plan().tasks(), p.tasks(), "the same recipe must always have the same steps");
        }
    }

    @Test
    void theLadleGoesBothWaysAcrossRecipes() {
        int right = 0;
        int all = 0;
        for (Case c : cases()) {
            for (BrewPlan.Task t : c.plan().tasks()) {
                for (int s = 0; t.kind() == BrewPlan.Kind.STIR && s < t.strokes(); s++) {
                    right += t.clockwise(s) ? 1 : 0;
                    all++;
                }
            }
        }
        assertTrue(right > all * 0.3 && right < all * 0.7, right + " of " + all);
    }

    /** What a pair of hands does: how far off the beat, how often to the wrong side, whether it keeps the fire. */
    private static final class Hands {
        final Random random = new Random(7);
        double off;
        double wrong;
        /** Only this stroke of the whole brew goes the wrong way; -1 none. */
        int slip = -1;
        boolean fire = true;
        boolean pours = true;
        int slow;

        HandBrew brew(BrewPlan plan, float ease) {
            return brew(plan, ease, -1f, 0);
        }

        /** {@code gold}: when a golden bubble may come; it is clicked {@code after} so many ticks. */
        HandBrew brew(BrewPlan plan, float ease, float gold, int after) {
            HandBrew h = new HandBrew(plan, ease, false).golden(gold);
            int up = 0;
            int stroke = -1;
            int due = 0;
            boolean right = false;
            int waiting = 0;
            HandBrew.Phase was = null;
            for (int i = 0; i < 20 * 60 * 4 && h.phase() != HandBrew.Phase.DONE && !h.alone(); i++) {
                h.tick();
                up = h.goldAge() < 0f ? 0 : up + 1;
                if (up >= after && up > 0 && (h.open() == null || h.open().kind() == BrewPlan.Kind.THROW)) { // when the tag says so
                    h.pot(true, 0);
                    continue;
                }
                if (h.phase() != was) {
                    was = h.phase();
                    waiting = slow;
                }
                if (waiting-- > 0) {
                    continue;
                }
                if (fire && h.phase() == HandBrew.Phase.RUN && h.heat() < h.band()[0] + 0.05f) {
                    h.pump(false);
                }
                switch (h.phase()) {
                    case FILL, LIFT -> h.pot(true, 0);
                    case START, TURN -> h.glass(0);
                    case RUN -> {
                        BrewPlan.Task open = h.open();
                        if (open == null) {
                            stroke = -1;
                        } else if (open.kind() == BrewPlan.Kind.THROW) {
                            h.pot(true, 0);
                        } else {
                            if (stroke != h.strokeIndex()) {
                                stroke = h.strokeIndex();
                                due = h.beat(stroke) + (int) Math.round(random.nextGaussian() * off);
                                right = open.clockwise(stroke) ^ (random.nextDouble() < wrong || slip-- == 0);
                            }
                            if (h.time() >= due) {
                                h.pot(right, 0);
                            }
                        }
                    }
                    case POUR -> {
                        if (!h.pouring()) {
                            h.pot(true, 0);
                        } else if (pours && h.fill() > 0.9f) {
                            h.release(0);
                        }
                    }
                    default -> { }
                }
            }
            return h;
        }
    }

    @Test
    void goodHandsBrewEveryRecipeFlawlessly() {
        for (Case c : cases()) {
            HandBrew h = new Hands().brew(c.plan(), 0f);
            assertEquals(HandBrew.Phase.DONE, h.phase(), c.toString());
            assertEquals(3, h.grade(), c + ": " + h.share() + " with " + h.mistakes() + " mistakes");
            assertEquals(1f, h.poured(), 1e-4, c.toString());
            assertTrue(h.time() < Math.max(c.time * 1.35, 260) + 45 * c.bottles + 60, c + " took " + h.time());
        }
    }

    /** Every ether asks for something of its own, and none of it is beyond hands that know what they do. */
    @Test
    void goodHandsBrewOnEveryEtherFlawlessly() {
        for (Temper temper : Temper.values()) {
            for (Case c : cases()) {
                HandBrew h = new Hands().brew(c.plan().with(temper), 0f);
                String what = temper + " " + c;
                assertEquals(HandBrew.Phase.DONE, h.phase(), what);
                assertEquals(3, h.grade(), what + ": " + h.share() + " with " + h.mistakes() + " mistakes");
                assertEquals(0, h.mistakes(), what);
            }
        }
    }

    /** No ether is so much harder than the others that an attentive beginner would keep away from it. */
    @Test
    void noEtherIsOnlyForMasters() {
        for (Temper temper : Temper.values()) {
            double sum = 0;
            int n = 0;
            for (Case c : cases()) {
                Hands ok = new Hands();
                ok.off = 3.2;
                ok.slow = 12;
                sum += ok.brew(c.plan().with(temper), 0f).grade();
                n++;
            }
            assertTrue(sum / n > 1.9, temper + ": " + sum / n);
        }
    }

    @Test
    void lifeHealsTheFirstMistakeAndOnlyThat() {
        for (Case c : cases()) {
            if (c.plan().tasks().stream().noneMatch(t -> t.kind() == BrewPlan.Kind.STIR)) {
                continue;
            }
            Hands once = new Hands();
            once.slip = 0;
            Hands again = new Hands();
            again.slip = 0;
            assertEquals(1, once.brew(c.plan(), 0f).mistakes(), c.toString());
            assertEquals(0, again.brew(c.plan().with(Temper.LIFE), 0f).mistakes(), c.toString());
        }
        for (Temper temper : new Temper[]{Temper.CALM, Temper.LIFE}) { // a brew that boils over
            HandBrew h = new HandBrew(new BrewPlan(1, 400, new boolean[]{false}, 1, List.of(), 0, temper), 0f, true);
            h.glass(0);
            for (int i = 0; i < 300 && h.foam() < 0.75f; i++) {
                h.pump(false);
                h.tick();
            }
            assertTrue(h.foam() >= 0.75f, temper + " did not boil over");
            assertEquals(temper == Temper.LIFE ? 0 : 1, h.mistakes(), temper.toString());
            assertEquals(temper == Temper.LIFE ? HandWord.MENDED : HandWord.BOILS_OVER, h.word());
        }
        Hands wild = new Hands();
        wild.wrong = 1;
        assertTrue(wild.brew(cases().get(60).plan().with(Temper.LIFE), 0f).mistakes() > 0, "the second one counts");
    }

    @Test
    void whatTheHandsDoCounts() {
        double[] mean = new double[6];
        int n = 0;
        for (Case c : cases()) {
            Hands ok = new Hands();
            ok.off = 3.2;
            ok.slow = 12;
            Hands sloppy = new Hands();
            sloppy.off = 7;
            sloppy.wrong = 0.35;
            sloppy.slow = 30;
            Hands cold = new Hands();
            cold.fire = false;
            Hands wild = new Hands();
            wild.wrong = 1;
            Hands spill = new Hands();
            spill.pours = false;
            HandBrew[] all = {new Hands().brew(c.plan(), 0f), ok.brew(c.plan(), 0f), sloppy.brew(c.plan(), 0f), cold.brew(c.plan(), 0f),
                wild.brew(c.plan(), 0f), spill.brew(c.plan(), 0f)};
            for (int i = 0; i < all.length; i++) {
                assertEquals(HandBrew.Phase.DONE, all[i].phase(), c + " by hands " + i);
                mean[i] += all[i].grade();
            }
            if (c.bottles > 0) {
                assertEquals(0.85f, all[5].poured(), 1e-4, "spilt bottles cost a little experience");
                assertEquals(3, all[5].grade(), "but never the quality");
            }
            n++;
        }
        for (int i = 0; i < mean.length; i++) {
            mean[i] /= n;
        }
        String seen = java.util.Arrays.toString(mean);
        assertTrue(mean[1] > 2.2 && mean[1] <= 3, "an attentive beginner: " + seen);
        assertTrue(mean[2] < 1.6, "sloppy hands: " + seen);
        assertTrue(mean[3] < 2.95, "a neglected fire: " + seen);
        assertTrue(mean[4] < 1.3, "always the wrong way: " + seen);
    }

    /** A golden bubble comes in every brew it is promised to, leaves time to catch it, and spoils nothing either way. */
    @Test
    void aGoldenBubbleCanBeCaughtInEveryRecipe() {
        int come = 0;
        int all = 0;
        for (Case c : cases()) {
            for (boolean caught : new boolean[] {true, false}) { // now early in the brew, now late
                HandBrew h = new Hands().brew(c.plan(), 0f, 0.06f + 0.2f * (all % 5), caught ? 15 : 1000);
                assertEquals(HandBrew.Phase.DONE, h.phase(), c.toString());
                assertEquals(3, h.grade(), c + ": " + h.share());
                if (caught) {
                    all++;
                    come += h.gold() ? 1 : 0;
                }
            }
        }
        assertTrue(come > all * 0.9, come + " of " + all);
        assertFalse(new Hands().brew(cases().get(40).plan(), 0f).gold(), "never where none was promised");
    }

    @Test
    void easeWidensTheMarkAndAHelperToo() {
        BrewPlan p = BrewPlan.of("test:ease", 50, 400, 3, 3, false);
        HandBrew plain = new HandBrew(p, 0f, false);
        HandBrew eased = new HandBrew(p, 0.6f, false);
        assertTrue(eased.window() > plain.window() * 1.5f);
        float before = plain.window();
        plain.tick();
        assertTrue(plain.pump(true));
        assertTrue(plain.window() > before, "a helper at the bellows makes the mark wider");
    }

    @Test
    void anAbandonedPotIsLeftToTheTable() {
        HandBrew h = new HandBrew(BrewPlan.of("test:alone", 10, 400, 2, 3, false), 0f, false);
        h.pot(true, 0);
        while (h.phase() == HandBrew.Phase.FILL) {
            h.pot(true, 0);
        }
        h.glass(0);
        for (int i = 0; i < HandBrew.LEFT_ALONE + 2; i++) {
            assertFalse(h.alone() && i < HandBrew.LEFT_ALONE - 2);
            h.tick();
        }
        assertTrue(h.alone());
    }

    @Test
    void aSavedBrewGoesOnWhereItWas() {
        for (Temper temper : Temper.values()) {
            goesOn(BrewPlan.of("test:save", 65, 400, 3, 3, false).with(temper));
        }
    }

    private static void goesOn(BrewPlan p) {
        HandBrew h = new HandBrew(p, 0.3f, false);
        while (h.phase() == HandBrew.Phase.FILL) {
            h.pot(true, 0);
        }
        h.glass(0);
        for (int i = 0; i < 40; i++) {
            h.tick();
        }
        h.pump(false);
        HandBrew back = new HandBrew(p, 0.3f, false);
        assertTrue(back.load(h.save()));
        for (int i = 0; i < 200; i++) {
            h.tick();
            back.tick();
            assertEquals(h.phase(), back.phase());
            assertEquals(h.heat(), back.heat(), 1e-5);
            assertEquals(h.share(), back.share(), 1e-5);
            assertEquals(h.sand(), back.sand(), 1e-5);
        }
    }
}
