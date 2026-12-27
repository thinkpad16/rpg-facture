package com.example.mod_template.quest;

import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * The arithmetic of the gates, without a world. A gate is a level; its chapter is its place in the list (1, 2, …).
 *
 * <p>Only the last gate at or below the level counts: a player who was already past several of them when the quests were
 * switched on does one quest, not all.
 */
public final class Gates {

    private Gates() {
    }

    /** The chapter whose quest holds this level, 0 when nothing does. */
    public static int blockedBy(int level, List<Integer> gates, IntPredicate passed) {
        if (level >= Profession.MAX_LEVEL) {
            return 0;
        }
        int last = lastAt(level, gates);
        return last > 0 && !passed.test(last) ? last : 0;
    }

    /** The chapter of the last gate at or below the level, 0 before the first. */
    public static int lastAt(int level, List<Integer> gates) {
        int chapter = 0;
        for (int i = 0; i < gates.size(); i++) {
            if (gates.get(i) <= level) {
                chapter = i + 1;
            }
        }
        return chapter;
    }

    /** The highest level that can be reached now. */
    public static int ceiling(int level, List<Integer> gates, IntPredicate passed) {
        if (blockedBy(level, gates, passed) > 0) {
            return level;
        }
        for (int i = lastAt(level, gates); i < gates.size(); i++) {
            if (!passed.test(i + 1)) {
                return gates.get(i);
            }
        }
        return Profession.MAX_LEVEL;
    }

    /** What the bank holds at this level: with the full bar beside it, {@code levels} levels in all. */
    public static long bankCap(int level, int levels) {
        long sum = 0;
        for (int l = level + 1; l < Math.min(level + levels, Profession.MAX_LEVEL); l++) {
            sum += PlayerProfessions.xpNeededFor(l);
        }
        return sum;
    }
}
