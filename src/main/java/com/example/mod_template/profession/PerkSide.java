package com.example.mod_template.profession;

/**
 * Which talent point pool pays for a perk. The pools are shared by all professions: the left wing of every
 * chart (and the core perks standing on its side) is paid with left points, the right wing with right points.
 */
public enum PerkSide {
    LEFT("ліві", "лівих", "ліве"),
    RIGHT("праві", "правих", "праве"),
    /** Middle column of the chart: paid by the side of the profession's class (see {@link TalentRules#payingSide}). */
    CENTER("центральні", "центральних", "центральне");

    /** "ліві" — plural nominative, for labels like "ліві очки". */
    public final String plural;
    /** "лівих" — genitive, for "не вистачає лівих очок". */
    public final String genitive;
    /** "ліве" — singular, for "1 ліве очко". */
    public final String single;

    PerkSide(String plural, String genitive, String single) {
        this.plural = plural;
        this.genitive = genitive;
        this.single = single;
    }

    public PerkSide opposite() {
        return this == LEFT ? RIGHT : this == RIGHT ? LEFT : CENTER;
    }

    /** "1 ліве очко", "3 ліві очки", "5 лівих очок". */
    public String points(int n) {
        int mod100 = Math.abs(n) % 100;
        int mod10 = mod100 % 10;
        if (mod10 == 1 && mod100 != 11) {
            return n + " " + single + " очко";
        }
        if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) {
            return n + " " + plural + " очки";
        }
        return n + " " + genitive + " очок";
    }
}
