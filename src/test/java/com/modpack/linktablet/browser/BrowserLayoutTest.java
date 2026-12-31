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
    void guiToBrowserPixels() {
        assertEquals(814, BrowserLayout.toBrowserPx(417.0, 10, 2.0));
        assertEquals(0, BrowserLayout.toBrowserPx(10.0, 10, 2.0));
    }
}
