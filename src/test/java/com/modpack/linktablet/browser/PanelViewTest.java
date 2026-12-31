package com.modpack.linktablet.browser;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class PanelViewTest {

    private static final BrowserPage SYNCED = new BrowserPage("https://a.com", 100, 0, 0);

    // A zoom click and a wheel scroll sent before the wall syncs back must not undo each other
    @Test
    void zoomThenScrollKeepsTheZoom() {
        PanelView v = PanelView.NONE.zoomed(1, SYNCED).scrolled(0, 360, 0, 5000, SYNCED);
        assertEquals(new BrowserPage("https://a.com", 110, 0, 360), v.target(SYNCED));
    }

    @Test
    void scrollThenZoomKeepsTheScroll() {
        PanelView v = PanelView.NONE.scrolled(0, 360, 0, 5000, SYNCED).zoomed(1, SYNCED);
        assertEquals(new BrowserPage("https://a.com", 110, 0, 360), v.target(SYNCED));
    }

    @Test
    void settlesOnceTheWallCatchesUp() {
        PanelView v = PanelView.NONE.zoomed(1, SYNCED).scrolled(0, 360, 0, 5000, SYNCED);
        PanelView settled = v.settled(new BrowserPage("https://a.com", 110, 0, 360));
        assertEquals(PanelView.NONE, settled);
        assertFalse(settled.pending());
    }

    @Test
    void scrollClampsToThePage() {
        assertEquals(5000, PanelView.NONE.scrolled(0, 9000, 0, 5000, SYNCED).target(SYNCED).scrollY());
        assertEquals(0, PanelView.NONE.scrolled(0, -120, 0, 5000, SYNCED).target(SYNCED).scrollY());
    }
}
