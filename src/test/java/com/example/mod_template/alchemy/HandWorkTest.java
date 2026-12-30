package com.example.mod_template.alchemy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.alchemy.brew.HandDistill;
import com.example.mod_template.alchemy.brew.HandGrind;
import com.example.mod_template.alchemy.brew.HandRunes;
import com.example.mod_template.alchemy.brew.HandWork;
import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.gather.GatherKind;
import java.util.Random;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** The mortar, the alembic and the circle worked by hand: well, badly and not at all. */
class HandWorkTest {

    private static final float[] EASES = {-0.25f, 0f, 0.35f, 0.72f};

    private static HandWork run(HandWork w, Consumer<HandWork> hands) {
        for (int i = 0; i < 2000 && !w.over(); i++) {
            w.tick();
            hands.accept(w);
        }
        return w;
    }

    private static void grindWell(HandWork w) {
        HandGrind g = (HandGrind) w;
        if (g.preparing()) {
            if (g.prep.hold) {
                if (!g.holding()) {
                    g.press(0, 0);
                } else if (g.value(0f) >= g.mark() - 0.01f) {
                    g.release(0);
                }
            } else if (!g.resting() && Math.abs(g.value(0f) - g.mark()) <= g.wide() * 0.9f) {
                g.press(0, 0);
            }
        } else if (!g.begun() || g.time() >= g.beatAt()) { // the first touch only takes up the pestle
            g.press(0, 0);
        }
    }

    private static void distillWell(HandWork w) {
        HandDistill d = (HandDistill) w;
        if (d.flask() < 2 && d.sand(0f) >= d.marks()[d.flask()]) {
            d.press(HandDistill.FLASK, 0);
        } else if (d.heat() < 0.45f) {
            d.press(HandDistill.FIRE, 0);
        }
    }

    private static void runesWell(HandWork w) {
        HandRunes u = (HandRunes) w;
        if (!u.showing() && u.wanted() >= 0) {
            u.press(u.wanted(), 0);
        }
    }

    @Test
    void everyPlantCanBeGroundWithoutASlipWhileTheSandRuns() {
        for (GatherKind plant : GatherKind.values()) {
            for (float ease : EASES) {
                for (long seed = 0; seed < 12; seed++) {
                    HandWork w = run(HandWork.of(CraftGame.GRIND, HandGrind.prepOf(plant), seed, 8, ease), HandWorkTest::grindWell);
                    assertTrue(w.over(), plant + " never ends");
                    assertEquals(3, w.grade(), plant + " seed " + seed + " ease " + ease);
                    assertTrue(w.sand(0f) < 0.95f, plant + " leaves no time: " + w.sand(0f));
                }
            }
        }
        assertEquals(3, run(HandWork.of(CraftGame.GRIND, -1, 5, 8, 0f), HandWorkTest::grindWell).grade(), "what is no plant is only ground");
    }

    @Test
    void theAlembicGivesItsBestToAWatchfulEye() {
        for (float ease : EASES) {
            for (long seed = 0; seed < 40; seed++) {
                HandWork w = run(HandWork.of(CraftGame.DISTILL, 0, seed, 160, ease), HandWorkTest::distillWell);
                assertEquals(3, w.grade(), "seed " + seed + " ease " + ease);
                HandWork late = run(HandWork.of(CraftGame.DISTILL, 0, seed, 160, ease), x -> {
                    HandDistill d = (HandDistill) x;
                    if (d.flask() < 2 && d.sand(0f) >= d.marks()[d.flask()] + 0.16f) {
                        d.press(HandDistill.FLASK, 0);
                    } else if (d.heat() < 0.45f) {
                        d.press(HandDistill.FIRE, 0);
                    }
                });
                assertTrue(late.grade() < 3, "a late flask is not the best");
            }
        }
    }

    @Test
    void aSlipOnTheCircleCostsAGrade() {
        for (int size = 3; size <= 5; size++) {
            for (long seed = 0; seed < 30; seed++) {
                assertEquals(3, run(HandWork.of(CraftGame.RUNES, 0, seed, size, 0f), HandWorkTest::runesWell).grade());
                for (int slips = 1; slips <= 4; slips++) {
                    int[] left = {slips};
                    HandWork w = run(HandWork.of(CraftGame.RUNES, 0, seed, size, 0f), x -> {
                        HandRunes u = (HandRunes) x;
                        if (u.showing() || u.wanted() < 0) {
                            return;
                        }
                        int touch = u.wanted();
                        for (int i = 0; i < u.size && left[0] > 0; i++) {
                            if (i != u.wanted() && !u.touched(i)) {
                                touch = i;
                                left[0]--;
                                break;
                            }
                        }
                        u.press(touch, 0);
                    });
                    assertEquals(Math.max(0, 3 - slips), w.grade(), slips + " slips");
                }
            }
        }
    }

    @Test
    void idleHandsEarnNothingAndKeepNobodyWaiting() {
        HandWork untouched = HandWork.of(CraftGame.GRIND, 0, 1, 8, 0f);
        for (int i = 0; i < 2000 && !untouched.forgotten(); i++) {
            untouched.tick();
        }
        assertTrue(untouched.forgotten() && untouched.sand(0f) == 0f, "the glass waits for the first touch");
        for (int kind : new int[] {CraftGame.GRIND, CraftGame.DISTILL, CraftGame.RUNES}) {
            HandWork w = HandWork.of(kind, 0, 7, kind == CraftGame.DISTILL ? 160 : kind == CraftGame.RUNES ? 5 : 8, 0f);
            boolean[] touched = {false};
            run(w, x -> {
                if (!touched[0] && x.time() > 30 && kind == CraftGame.GRIND) {
                    touched[0] = x.press(0, 0);
                }
            });
            assertTrue(w.over(), "kind " + kind + " never ends");
            assertEquals(0, w.grade(), "kind " + kind);
        }
    }

    /** A client gets the work as it stands and goes on by the same rules. */
    @Test
    void aCopyTicksLikeTheWorkItself() {
        Random random = new Random(3);
        for (int round = 0; round < 60; round++) {
            int kind = new int[] {CraftGame.GRIND, CraftGame.DISTILL, CraftGame.RUNES}[round % 3];
            HandWork w = HandWork.of(kind, round % 6, round, kind == CraftGame.DISTILL ? 160 : kind == CraftGame.RUNES ? 5 : 8, 0.2f);
            int stop = 30 + random.nextInt(200);
            for (int i = 0; i < stop && !w.over(); i++) {
                w.tick();
                if (random.nextInt(14) == 0) {
                    w.press(random.nextInt(3), 0);
                } else if (random.nextInt(20) == 0) {
                    w.release(0);
                }
            }
            HandWork copy = HandWork.load(w.save());
            assertNotNull(copy);
            for (int i = 0; i < 80; i++) {
                w.tick();
                copy.tick();
            }
            assertEquals(w.save(), copy.save(), "kind " + kind + " round " + round);
            assertEquals(w.grade(), copy.grade());
        }
    }
}
