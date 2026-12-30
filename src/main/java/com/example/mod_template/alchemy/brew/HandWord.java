package com.example.mod_template.alchemy.brew;

import java.util.Locale;

/** What an alchemist's hands have just done, shown over the work as a word. New ones go to the end: the number is sent. */
public enum HandWord {
    PERFECT(3), GOOD(2), EARLY(1), LATE(1), WRONG_WAY(0), MISSED(0),
    TURNED(3), TURNED_LATE(1), SAND_RUNS(4), LIFTED(3), OVERBOILED(1),
    BOILS_OVER(0), WENT_COLD(1), THROWN(2), THROWN_LATE(1), CORKED(3), SPILLED(1), NOT_YET(4),
    // the mortar: let go too soon, held too long
    UNDERDONE(1), OVERDONE(0),
    // the alembic: the flasks changed in time, or with something of the wrong part in them
    HEAD_OFF(3), HEART_KEPT(3), MIXED(1), SPITS(0), FIRE_LOW(1),
    // the circle
    RUNE(2), WRONG_RUNE(0), WATCH(4),
    // the glass beside a small work is empty
    SAND_OUT(0),
    // the candles round the circle have burnt down
    CANDLES_OUT(0),
    // a golden bubble was caught
    GOLDEN(3),
    // the ether of life has healed a mistake
    MENDED(2);

    /** 0 a mistake, 1 so-so, 2 good, 3 as it should be, 4 only a remark. */
    public final int tone;

    HandWord(int tone) {
        this.tone = tone;
    }

    public String key() {
        return "hud.mod_template.brew.word." + name().toLowerCase(Locale.ROOT);
    }
}
