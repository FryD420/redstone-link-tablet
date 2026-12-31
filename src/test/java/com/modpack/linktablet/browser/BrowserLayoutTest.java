package com.modpack.linktablet.browser;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    void guiToBrowserPixels() {
        assertEquals(814, BrowserLayout.toBrowserPx(417.0, 10, 2.0));
        assertEquals(0, BrowserLayout.toBrowserPx(10.0, 10, 2.0));
    }
}
