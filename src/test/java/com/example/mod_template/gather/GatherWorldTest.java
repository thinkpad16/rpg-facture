package com.example.mod_template.gather;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GatherWorldTest {
    @Test
    void chunkDistanceIncludesBothEdgesAndHandlesNegativeCoordinates() {
        assertEquals(0, GatherWorld.chunkDistanceSquared(-16, -1, -1, -1));
        assertEquals(0, GatherWorld.chunkDistanceSquared(15, 0, 0, 0));
        assertEquals(2, GatherWorld.chunkDistanceSquared(-1, 16, 0, 0));
        assertEquals(25, GatherWorld.chunkDistanceSquared(2, 3, -1, -1));
        assertEquals(64 * 64, GatherWorld.chunkDistanceSquared(0, 0, 4, 0));
    }
}
