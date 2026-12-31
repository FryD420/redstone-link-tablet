package com.modpack.linktablet.browser;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrowserLayoutTest {

    @Test
    void devWindowViewportFitsTheBudget() {
        var h = BrowserLayout.handheld(427, 240);
        assertEquals(new BrowserLayout.Rect(10, 26, 407, 204), h.viewport());
        assertTrue(h.viewport().y() + h.viewport().h() <= 240 - 6);
    }

    @Test
    void panelFitsTheBudget() {
        assertEquals(208, BrowserLayout.panelBodyHeight(false));
        assertEquals(228, BrowserLayout.panelBodyHeight(true));
    }

    @Test
    void billboardPreviewLetterboxes() {
        assertEquals(new BrowserLayout.Rect(6, 0, 215, 120), BrowserLayout.fitPreview(228, 120, 1920, 1070));
    }

    @Test
    void portraitPreviewPillarboxes() {
        assertEquals(new BrowserLayout.Rect(65, 0, 97, 120), BrowserLayout.fitPreview(228, 120, 389, 480));
    }

    @Test
    void minutesAndSeconds() {
        assertEquals("1:05 / 3:20", BrowserLayout.timeLabel(65_000, 200.0));
    }

    @Test
    void hoursWhenLong() {
        assertEquals("1:02:03 / 2:00:00", BrowserLayout.timeLabel(3_723_000, 7200.0));
    }

    @Test
    void liveStreams() {
        assertEquals("0:05 / live", BrowserLayout.timeLabel(5_000, -1));
    }

    // The wall's timeline keeps running after a short video ends; the readout stops at the end
    @Test
    void readoutStopsAtTheEnd() {
        assertEquals("0:19 / 0:19", BrowserLayout.timeLabel(334_742, 19.021));
    }

    // Play on a finished video starts it over, like any player
    @Test
    void playAfterTheEndStartsOver() {
        assertTrue(BrowserLayout.playRestarts(334_742, 19.021));
        assertTrue(BrowserLayout.playRestarts(18_800, 19.021));
        assertFalse(BrowserLayout.playRestarts(5_000, 19.021));
        assertFalse(BrowserLayout.playRestarts(334_742, -1));
    }

    @Test
    void guiToBrowserPixels() {
        assertEquals(814, BrowserLayout.toBrowserPx(417.0, 10, 2.0));
        assertEquals(0, BrowserLayout.toBrowserPx(10.0, 10, 2.0));
    }
}
