package com.example.mod_template.craft;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.craft.play.BeatPlay;
import com.example.mod_template.craft.play.OilPlay;
import com.example.mod_template.craft.play.Play;
import com.example.mod_template.craft.play.ProngPlay;
import com.example.mod_template.craft.play.SharpenPlay;
import com.example.mod_template.craft.play.TablePlay;
import com.example.mod_template.net.ForgePayloads;
import com.example.mod_template.smith.ForgeRules;
import com.example.mod_template.smith.LegendFinale;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.junit.jupiter.api.Test;

/** The server grades a game by playing the player's moves over: it must see the very game the player played. */
class PlayReplayTest {

    private static final int[] KINDS = {CraftGame.STIR, CraftGame.GRIND, CraftGame.DISTILL, CraftGame.RUNES, CraftGame.PAN,
        CraftGame.POLISH, CraftGame.CUT, CraftGame.SET, CraftGame.SHARPEN, CraftGame.ENGRAVE, CraftGame.OIL, CraftGame.SMELT};

    private static int size(int kind) {
        return kind == CraftGame.DISTILL ? 300 : 5;
    }

    /** Plays to the end, a good player ({@code slips} 0) or one who errs now and then. */
    private static Play play(int kind, boolean anvil, long seed, float ease, double slips) {
        Play game = Play.of(kind, anvil, seed, size(kind), ease);
        Random hand = new Random(seed ^ 77);
        while (!game.over()) {
            assertTrue(game.ticks < Play.MAX_TICKS, "kind " + kind + " never ends");
            boolean slip = hand.nextDouble() < slips;
            move(game, slip, hand);
            if (!game.over()) {
                game.tick();
            }
        }
        return game;
    }

    private static void move(Play game, boolean slip, Random hand) {
        if (game instanceof BeatPlay b) {
            if (slip || b.cursor(0) >= 0 && Math.abs(b.cursor(0) - b.centre()) <= b.coreWidth * 0.5f) {
                b.input(Play.PRESS);
            }
        } else if (game instanceof SharpenPlay s) {
            s.hold(slip || s.pressure < s.bandCenter);
        } else if (game instanceof OilPlay o) {
            int z = Mth.clamp((int) (o.cursor * o.totalZones), 0, o.totalZones - 1);
            if (o.ragOil < 0.2f) {
                o.input(Play.DIP);
            }
            o.hold(slip || o.zoneFill[z] < 1f);
        } else if (game instanceof ProngPlay p) {
            if (slip || Math.abs(p.share(0) - 0.5f) <= p.core / 2) {
                p.input(Play.PRESS);
            }
        } else if (game instanceof TablePlay t) {
            table(t, slip, hand);
        }
    }

    private static void table(TablePlay t, boolean slip, Random hand) {
        switch (t.kind) {
            case CraftGame.STIR -> {
                if (slip || Math.abs(Mth.wrapDegrees((t.ladle - t.zone) * Mth.RAD_TO_DEG)) < 6) {
                    t.input(Play.PRESS);
                }
            }
            case CraftGame.GRIND -> {
                for (int i = 0; i < t.pulses.length; i++) {
                    if (slip || t.ticks == t.pulseAt(i)) {
                        t.input(Play.PRESS);
                        return;
                    }
                }
            }
            case CraftGame.DISTILL -> t.hold(slip != t.heat < t.band(t.ticks));
            case CraftGame.CUT -> {
                if (slip || Math.abs(Mth.sin(t.swing) - t.roundTarget[t.round]) <= t.cutWindow() / 2) {
                    t.input(Play.PRESS);
                }
            }
            case CraftGame.SET -> t.hold(!slip && t.bend < t.roundTarget[t.round] - 0.01f);
            case CraftGame.ENGRAVE -> {
                float[] at = t.along(t.round, t.engraveArmed ? t.bead + 2 : 0);
                t.input(Play.AIM, Math.round(at[0] * 8) + (slip ? 200 : hand.nextInt(9) - 4), Math.round(at[1] * 8));
                t.hold(true);
            }
            default -> {
                if (t.ticks >= t.showEnds() && t.ticks % 7 == 0) {
                    t.input(Play.PICK, slip ? hand.nextInt(t.order.length) : t.order[t.next], 0);
                }
            }
        }
    }

    @Test
    void theServerSeesTheGameThePlayerPlayed() {
        for (int kind : KINDS) {
            for (int anvil = 0; anvil < (kind == CraftGame.SET ? 2 : 1); anvil++) {
                for (int i = 0; i < 60; i++) {
                    float ease = -0.25f + (i % 20) * 0.05f;
                    long seed = 0x5EED0000L + i * 7919L;
                    double slips = i % 3 * 0.08;
                    Play mine = play(kind, anvil == 1, seed, ease, slips);
                    int[] moves = sent(mine.log());
                    int theirs = Play.replay(Play.of(kind, anvil == 1, seed, size(kind), ease), moves, mine.ticks);
                    assertEquals(mine.grade, theirs, "kind " + kind + ", game " + i);
                }
            }
        }
    }

    @Test
    void playingWellStillWinsTheBestGrade() {
        for (int kind : KINDS) {
            int best = 0;
            for (int i = 0; i < 20; i++) {
                best += play(kind, false, 1000 + i, 0.2f, 0).grade == 3 ? 1 : 0;
            }
            assertTrue(best >= 16, "kind " + kind + ": only " + best + " of 20 clean games won");
        }
    }

    @Test
    void aGameNotPlayedIsNotWon() {
        for (int kind : KINDS) {
            int none = Play.replay(Play.of(kind, false, 5, size(kind), 0.1f), new int[0], Play.MAX_TICKS);
            assertTrue(none <= 1, "kind " + kind + " gives " + none + " for nothing");
            assertEquals(0, Play.replay(Play.of(kind, false, 5, size(kind), 0.1f), new int[0], 5), "kind " + kind);
        }
        Play clean = play(CraftGame.CUT, false, 9, 0.1f, 0);
        assertTrue(clean.grade >= 2);
        int other = Play.replay(Play.of(CraftGame.CUT, false, 10, 5, 0.1f), clean.log(), clean.ticks);
        assertTrue(other < clean.grade, "the moves of one game must not win another");
    }

    @Test
    void brokenListsAreWorthNothing() {
        int[][] bad = {null, {1, 2, 3}, {50, 0, 0, 0, 20, 0, 0, 0}, {-4, 0, 0, 0}, {900, 0, 0, 0}, new int[Play.MAX_LOG + 4]};
        for (int[] moves : bad) {
            assertEquals(0, Play.replay(Play.of(CraftGame.STIR, false, 1, 5, 0f), moves, 400));
        }
        // moves the game does not know are passed over, whatever numbers they carry
        assertEquals(0, Play.replay(Play.of(CraftGame.RUNES, false, 1, 5, 0f),
            new int[] {200, Play.PICK, 99, 0, 201, Play.PICK, -5, 0, 202, 88, Integer.MIN_VALUE, Integer.MAX_VALUE}, 210));
    }

    @Test
    void aGameCannotEndBeforeItsTime() {
        long now = System.nanoTime();
        assertFalse(Play.fits(600, now), "thirty seconds of play in no time");
        assertTrue(Play.fits(600, now - 30_000_000_000L));
        assertTrue(Play.fits(20, now), "a hitch of the net is forgiven");
    }

    private static int[] sent(int[] moves) {
        ByteBuf buf = Unpooled.buffer();
        CraftGame.MOVES.encode(buf, moves);
        assertTrue(buf.readableBytes() < 32767, "too long for a message: " + buf.readableBytes());
        int[] back = CraftGame.MOVES.decode(buf);
        assertArrayEquals(moves, back);
        return back;
    }

    // ------------------------------------------------------------------ the anvil

    private static ForgePayloads.Start forging(int tier) {
        return new ForgePayloads.Start(new BlockPos(3, 64, -7), ResourceLocation.withDefaultNamespace("diamond_sword"), 0, 9, tier, 2,
            1000f, 700, 1200, 1300, 0f, 0, 0, 0, 1f, 1f, 0.3f, 0, 0, 1, 3, 3, 3f, 3, 3);
    }

    @Test
    void aBlowOnTheMarkIsExquisiteAndOffItIsNot() {
        ForgePayloads.Start s = forging(3);
        int ticks = ForgeRules.markTicks(s, 0, 0);
        assertEquals(3, ForgeRules.blow(s, 0, 0, ticks / 2, 8, 0, false).grade());
        assertEquals(1, ForgeRules.blow(s, 0, 0, 1, 8, 0, false).grade());
        assertEquals(2, ForgeRules.blow(s, 0, 0, ticks / 2, 8, 400, false).grade(), "off the heart");
        assertEquals("overheat", ForgeRules.blow(s, 0, 0, ticks / 2, 8, 0, true).why());
    }

    @Test
    void temperingIsCountedFromTheBlows() {
        ForgeRules.Temper mine = new ForgeRules.Temper(forging(4));
        ForgeRules.Temper theirs = new ForgeRules.Temper(forging(4));
        assertArrayEquals(mine.windows, theirs.windows);
        assertEquals(0, theirs.grade(), "nothing struck, nothing tempered");
        for (int t = 0; t < mine.length(); t++) {
            int run = mine.run(t);
            for (int k = 0; run >= 0 && k < mine.spots; k++) {
                int w = run * mine.spots + k;
                if (!mine.hit(w) && mine.line(t) >= mine.windows[w * 2] && mine.line(t) <= mine.windows[w * 2 + 1]) {
                    if (mine.blow(t) >= 0) {
                        theirs.blow(t);
                    }
                    break;
                }
            }
        }
        assertEquals(3, mine.grade());
        assertEquals(mine.grade(), theirs.grade());
    }

    @Test
    void theSealIsJudgedFromItsMoves() {
        ForgePayloads.Start s = forging(5);
        LegendFinale.Run run = ForgeRules.seal(s);
        IntArrayList moves = new IntArrayList();
        int t = 0;
        while (!run.finished()) {
            run.expire(t);
            int struck = Integer.MIN_VALUE;
            if (run.phase() == LegendFinale.PHASE_MEMORY_INPUT && t % 9 == 0) {
                struck = run.memoryStep();
                run.clickMemory(struck, t);
            } else if (run.phase() == LegendFinale.PHASE_OSU && run.nextOsuNode() >= 0
                && Math.abs(t - LegendFinale.osuIdeal(run.spec(), run.plan(), run.memoryDoneAt(), run.nextOsuNode())) < 1) {
                struck = run.nextOsuNode();
                run.clickOsu(struck, t);
            }
            if (struck != Integer.MIN_VALUE) {
                moves.add(t);
                moves.add(struck);
            }
            t++;
        }
        assertEquals(3, ForgeRules.judge(ForgeRules.seal(s), moves.toIntArray(), 0, t));
        assertEquals(0, ForgeRules.judge(ForgeRules.seal(s), new int[0], 0, Play.MAX_TICKS), "a Seal nobody struck is lost");
        assertEquals(0, ForgeRules.judge(ForgeRules.seal(s), moves.toIntArray(), 0, 60), "not finished");
    }

    @Test
    void theSparksAreJudgedFromTheirMoves() {
        ForgePayloads.Start s = forging(5);
        ForgeRules.Sparks sparks = new ForgeRules.Sparks(s);
        IntArrayList moves = new IntArrayList();
        for (int t = 1; !sparks.over(); t++) {
            sparks.step();
            if (sparks.tick == sparks.duration() / 2) {
                sparks.blow();
                moves.add(t);
            }
        }
        assertEquals(3, sparks.grade());
        assertEquals(3, ForgeRules.judge(new ForgeRules.Sparks(s), moves.toIntArray(), 0, 2000));
        assertEquals(0, ForgeRules.judge(new ForgeRules.Sparks(s), new int[0], 0, 2000));
    }

    @Test
    void aFittingIsJudgedBlowByBlow() {
        ForgeRules.Seat seat = ForgeRules.Seat.of(5, 0);
        int[] good = new int[seat.blows() * 2];
        int[] missed = new int[seat.blows() * 2];
        for (int i = 0; i < seat.blows(); i++) {
            good[i * 2] = seat.ticks(i) / 2;
            missed[i * 2] = -1;
        }
        assertEquals(1f, seat.judge(good), 1e-4);
        assertEquals(1f / 3f, seat.judge(missed), 1e-4);
        assertEquals(0f, seat.judge(new int[2]), "not every blow is there");
        assertTrue(seat.length(good) > 60);
    }
}
