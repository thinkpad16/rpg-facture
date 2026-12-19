package com.example.mod_template.alchemy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CircleExchangeTest {
    @Test
    void availablePointsFollowVanillaLevelCostsUntilDailyBudget() {
        int points = 0;
        for (int level = 0; level <= 50; level++) {
            int next = level < 15 ? 7 + 2 * level : level < 30 ? 37 + 5 * (level - 15) : 112 + 9 * (level - 30);
            int cap = CircleBlockEntity.EXCHANGE_DAILY_CAP * CircleBlockEntity.EXCHANGE_RATE;
            assertEquals(Math.min(cap, points + 3),
                Math.min(cap, CircleBlockEntity.spendableXp(level, 3f / next, next)));
            points += next;
        }
    }
}
