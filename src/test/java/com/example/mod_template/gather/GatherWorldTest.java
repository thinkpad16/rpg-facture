package com.example.mod_template.gather;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GatherWorldTest {
    @Test
    void chunkDistanceIncludesBothEdgesAndHandlesNegativeCoordinates() {
        assertEquals(0, GatherWorld.chunkDistanceSquared(-16, -1, -1, -1));
        assertEquals(0, GatherWorld.chunkDistanceSquared(15, 0, 0, 0));
        assertEquals(2, GatherWorld.chunkDistanceSquared(-1, 16, 0, 0));
        assertEquals(25, GatherWorld.chunkDistanceSquared(2, 3, -1, -1));
        assertEquals(64 * 64, GatherWorld.chunkDistanceSquared(0, 0, 4, 0));
    }

    @Test
    void anOldFightDoesNotCountAfterARejoin() {
        assertFalse(GatherWorld.recent(500, 0), "never fought");
        assertTrue(GatherWorld.recent(500, 450));
        assertTrue(GatherWorld.recent(500, 500));
        assertFalse(GatherWorld.recent(500, 400));
        assertFalse(GatherWorld.recent(40, 72_000), "noted before the rejoin, ticks count from 0 again");
    }
}
