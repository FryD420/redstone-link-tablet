package com.modpack.linktablet.block;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SurfaceRulesTest {

    @Test
    void sixteenByNineFullRectangleIsValid() {
        assertTrue(SurfaceRules.validSurface(16, 9, 144));
    }

    @Test
    void oldOversizeShapesNowMerge() {
        assertTrue(SurfaceRules.validSurface(5, 3, 15));
        assertTrue(SurfaceRules.validSurface(4, 4, 16));
    }

    @Test
    void beyondTheCapDissolves() {
        assertFalse(SurfaceRules.validSurface(17, 9, 153));
        assertFalse(SurfaceRules.validSurface(16, 10, 160));
    }

    @Test
    void holesAndSinglesNeverMerge() {
        assertFalse(SurfaceRules.validSurface(3, 3, 8));
        assertFalse(SurfaceRules.validSurface(1, 1, 1));
    }

    @Test
    void walkCoversTwoJoinedMaxWalls() {
        assertTrue(SurfaceRules.MAX_WALK >= 2 * 16 * 9 + 1);
    }

    @Test
    void signalCapStopsAtTodaysMaximum() {
        assertEquals(32, SurfaceRules.maxSignalsFor(1));
        assertEquals(384, SurfaceRules.maxSignalsFor(12));
        assertEquals(384, SurfaceRules.maxSignalsFor(144));
    }

    @Test
    void farCornerMemberIsInReach() {
        // 16x9 wall, member centres (0.5,0.5,0.5)..(15.5,-7.5,0.5); eye 3 blocks out from the far corner
        assertTrue(SurfaceRules.reachDistSqr(new Vec3(15.5, -7.5, 3.5),
                new Vec3(0.5, 0.5, 0.5), new Vec3(15.5, -7.5, 0.5)) <= 64.0);
    }

    @Test
    void awayFromEveryMemberIsOutOfReach() {
        assertTrue(SurfaceRules.reachDistSqr(new Vec3(30, 0, 0.5),
                new Vec3(0.5, 0.5, 0.5), new Vec3(15.5, -7.5, 0.5)) > 64.0);
    }

    @Test
    void standaloneMatchesTheOldCentreRule() {
        Vec3 c = new Vec3(0.5, 0.5, 0.5);
        assertEquals(9.0, SurfaceRules.reachDistSqr(new Vec3(3.5, 0.5, 0.5), c, c), 1e-9);
    }
}
