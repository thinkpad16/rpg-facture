package com.example.mod_template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.cook.FloraFareStars;
import org.junit.jupiter.api.Test;

class CookPowerTest {
    @Test
    void starStrengthAndDurationScaleFromZeroToFourStars() {
        // Stage 4.4 table: 0★ 10%/20%, ★ 25%/40%, ★★ 50%/65%, ★★★ 75%/85%, ★★★★ 100%/100%
        assertEquals(0.10, FloraFareStars.power(0, 0, false), 1e-9);
        assertEquals(0.25, FloraFareStars.power(1, 0, false), 1e-9);
        assertEquals(0.50, FloraFareStars.power(2, 0, false), 1e-9);
        assertEquals(0.75, FloraFareStars.power(3, 0, false), 1e-9);
        assertEquals(1.00, FloraFareStars.power(4, 0, false), 1e-9);
        assertEquals(1.60, FloraFareStars.power(4, 60, false), 1e-9);

        assertEquals(0.20, FloraFareStars.durationFactor(0, false), 1e-9);
        assertEquals(0.40, FloraFareStars.durationFactor(1, false), 1e-9);
        assertEquals(0.65, FloraFareStars.durationFactor(2, false), 1e-9);
        assertEquals(0.85, FloraFareStars.durationFactor(3, false), 1e-9);
        assertEquals(1.00, FloraFareStars.durationFactor(4, false), 1e-9);
    }

    @Test
    void plainFoodGivesSmallBuffsInsteadOfZeroEffects() {
        for (int stars = 0; stars <= 4; stars++) {
            assertFalse(FloraFareStars.withholds(stars, 12000));
        }
        assertFalse(FloraFareStars.withholds(0, 0));
    }

    @Test
    void oneIngredientTransformationCountsFourStarsAsThree() {
        assertEquals(0.75, FloraFareStars.power(4, 0, true), 1e-9);
        assertEquals(0.75, FloraFareStars.power(3, 0, true), 1e-9);
        assertEquals(0.85, FloraFareStars.durationFactor(4, true), 1e-9);
    }
}
