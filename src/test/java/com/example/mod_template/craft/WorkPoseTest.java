package com.example.mod_template.craft;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WorkPoseTest {

    @Test
    void everyGameHasItsPose() {
        for (int kind : new int[] {CraftGame.STIR, CraftGame.GRIND, CraftGame.DISTILL, CraftGame.RUNES, CraftGame.PAN, CraftGame.POLISH,
            CraftGame.CUT, CraftGame.SET, CraftGame.SHARPEN, CraftGame.ENGRAVE, CraftGame.OIL, CraftGame.SMELT, CraftGame.CRYSTAL}) {
            assertNotEquals(WorkPose.NONE, WorkPose.of(kind), "kind " + kind);
        }
        assertEquals(WorkPose.NONE, WorkPose.byId(-1));
        assertEquals(WorkPose.NONE, WorkPose.byId(99));
    }

    /** Hands stay in front of the master, over the work, and never jump from one tick to the next. */
    @Test
    void handsStayOnTheWork() {
        for (WorkPose pose : WorkPose.values()) {
            for (int side = 0; side < 2; side++) {
                float[] before = null;
                for (int t = 0; t < 400; t++) {
                    float[] arm = pose.arm(side == 0, t);
                    if (arm == null) {
                        assertTrue(pose == WorkPose.NONE || pose == WorkPose.HAMMER && side == 0, pose + " leaves an arm hanging");
                        break;
                    }
                    assertTrue(arm[0] <= -0.4f && arm[0] >= -1.5f, pose + " lifts an arm to " + arm[0]);
                    assertTrue(Math.abs(arm[1]) <= 0.7f && Math.abs(arm[2]) <= 0.4f, pose + " twists an arm");
                    for (int i = 0; before != null && i < 3; i++) {
                        assertTrue(Math.abs(arm[i] - before[i]) < 0.2f, pose + " jerks at " + t);
                    }
                    before = arm;
                }
            }
        }
    }
}
