package com.example.mod_template.forge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BellowsMotionTest {
    @Test void allFoldRimsStayUnderThePaddleThroughoutTheStroke() {
        for (int step = 0; step <= 1000; step++) {
            float compression = step / 1000f;
            float pivot = BellowsMotion.pivot(compression);
            float slope = BellowsMotion.slope(BellowsMotion.angle(compression));
            double radians = Math.toRadians(BellowsMotion.angle(compression));
            for (float side : new float[]{-1f, 1f}) {
                float lastY = 0;
                for (int i = 0; i <= 6; i++) {
                    float x = 41f + side * ((i & 1) == 0 ? 5.2f : 5.65f);
                    float y = BellowsMotion.edgeHeight(x, i / 6f, pivot, slope);
                    double height = (y - pivot) * Math.cos(radians) - (x - 35) * Math.sin(radians);
                    assertTrue(y > lastY);
                    assertTrue(height < 0.05);
                    if (i == 6) {
                        double along = (x - 35) * Math.cos(radians) + (y - pivot) * Math.sin(radians);
                        assertTrue(height > 0 && along > 0 && along < 12);
                    }
                    lastY = y;
                }
            }
        }
    }

    @Test void repeatedPumpsStartAtCurrentCompressionAndNeverOvershoot() {
        for (int tick = 0; tick <= 16; tick++) {
            float current = BellowsMotion.compression(tick, 16, 0);
            assertEquals(current, BellowsMotion.compression(16, 16, current));
            for (int t = 15; t >= 10; t--) {
                float next = BellowsMotion.compression(t, 16, current);
                assertTrue(next >= current && next <= 1);
            }
            assertEquals(1f, BellowsMotion.compression(10, 16, current));
            assertEquals(0f, BellowsMotion.compression(0, 16, current));
        }
    }
}
