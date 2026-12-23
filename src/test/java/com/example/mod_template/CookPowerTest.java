package com.example.mod_template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.cook.FloraFareStars;
import org.junit.jupiter.api.Test;

class CookPowerTest {
    @Test
    void starBonusAndPerksAddUp() {
        // four stars +100 %, royal table 30 + eastern spices 10 + enchanted sauce 20 = x2.6, not x3.2
        assertEquals(2.6, FloraFareStars.power(4, 60, false), 1e-9);
        assertEquals(2.0, FloraFareStars.power(4, 0, false), 1e-9);
        assertEquals(1.75, FloraFareStars.power(3, 0, false), 1e-9);
        assertEquals(1.0, FloraFareStars.power(0, 0, false), 1e-9);
    }

    @Test
    void plainFoodGivesNoEffectsTheyStartAtOneStar() {
        // bread of plain wheat (a 10-minute buff in FloraFare's data): no effects, only food points
        assertTrue(FloraFareStars.withholds(0, 12000));
        // from ★ the buff is given, and grows with the stars
        for (int stars = 1; stars <= 4; stars++) {
            assertFalse(FloraFareStars.withholds(stars, 12000));
        }
        // food that is only food points (raw crops; rotten flesh keeps its hunger) is left as it is
        assertFalse(FloraFareStars.withholds(0, 0));
    }

    @Test
    void oneIngredientTransformationCountsFourStarsAsThree() {
        assertEquals(1.75, FloraFareStars.power(4, 0, true), 1e-9);
        assertEquals(1.75, FloraFareStars.power(3, 0, true), 1e-9);
        assertEquals(2.35, FloraFareStars.power(4, 60, true), 1e-9);
    }
}
