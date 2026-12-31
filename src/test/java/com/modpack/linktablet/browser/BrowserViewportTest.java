package com.modpack.linktablet.browser;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BrowserViewportTest {

    @Test
    void singleTabletIsPortrait() {
        assertEquals(new BrowserViewport(389, 480), BrowserViewport.forSurface(1, 1, 0));
    }

    @Test
    void quarterTurnSwaps() {
        assertEquals(new BrowserViewport(480, 389), BrowserViewport.forSurface(1, 1, 1));
    }

    @Test
    void wideStripHitsTheFloor() {
        assertEquals(new BrowserViewport(480, 206), BrowserViewport.forSurface(2, 1, 0));
    }

    @Test
    void fourByThree() {
        assertEquals(new BrowserViewport(848, 638), BrowserViewport.forSurface(4, 3, 0));
    }

    @Test
    void billboardHitsTheCeiling() {
        assertEquals(new BrowserViewport(1920, 1070), BrowserViewport.forSurface(16, 9, 0));
    }

    @Test
    void squareWallQuarterTurn() {
        assertEquals(new BrowserViewport(638, 608), BrowserViewport.forSurface(3, 3, 1));
    }
}
