package com.example.mod_template.profession;

/**
 * Which side of the chart a perk stands on (left wing, right wing, middle column). Talent points are NOT split by
 * side: each profession has one budget (see {@link TalentRules}); the side only decides floor rivals and the class.
 */
public enum PerkSide {
    LEFT,
    RIGHT,
    /** Middle column of the chart: paid by the side of the profession's class (see {@link TalentRules#payingSide}). */
    CENTER;

    public PerkSide opposite() {
        return this == LEFT ? RIGHT : this == RIGHT ? LEFT : CENTER;
    }
}
