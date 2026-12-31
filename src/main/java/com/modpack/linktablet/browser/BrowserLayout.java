package com.modpack.linktablet.browser;

/**
 * Layout math for the Browser screens (1.15.0), pure so the tests pin it
 * against the 240-unit GUI budget. The handheld browser fills the whole
 * screen: a toolbar row (four glyph slots on the left, the address bar,
 * one reserved slot on the right) above the page viewport.
 */
public final class BrowserLayout {

    public static final int MARGIN = 6;
    public static final int TOOLBAR_H = 20;
    public static final int GLYPH = 12;
    public static final int GAP = 4;
    /** Glyph slots left of the address bar (Home, Back, Forward, Reload). */
    public static final int LEFT_SLOTS = 4;

    private BrowserLayout() {}

    public record Rect(int x, int y, int w, int h) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    /**
     * @param toolbar  the toolbar row
     * @param address  the address bar's ink-well (the EditBox goes inset by (4, 5) / (w-8, h-10))
     * @param viewport the page area, in GUI units
     */
    public record Handheld(Rect toolbar, Rect address, Rect viewport) {

        /** Left glyph slot {@code i} (0 = Home, 1 = Back, 2 = Forward, 3 = Reload). */
        public Rect slot(int i) {
            return new Rect(MARGIN + 4 + i * (GLYPH + GAP), toolbar.y() + (TOOLBAR_H - GLYPH) / 2, GLYPH, GLYPH);
        }

        /** The reserved right-hand glyph slot. */
        public Rect rightSlot() {
            return new Rect(toolbar.x() + toolbar.w() - 4 - GLYPH, toolbar.y() + (TOOLBAR_H - GLYPH) / 2, GLYPH, GLYPH);
        }
    }

    public static Handheld handheld(int screenW, int screenH) {
        Rect toolbar = new Rect(MARGIN, MARGIN, screenW - 2 * MARGIN, TOOLBAR_H);
        int addrX = MARGIN + 4 + LEFT_SLOTS * (GLYPH + GAP);
        int addrRight = toolbar.x() + toolbar.w() - 4 - GLYPH - GAP;
        Rect address = new Rect(addrX, MARGIN + 1, Math.max(24, addrRight - addrX), TOOLBAR_H - 2);
        Rect viewport = new Rect(MARGIN + 4, MARGIN + TOOLBAR_H,
                screenW - 2 * MARGIN - 8, screenH - 2 * MARGIN - TOOLBAR_H - 4);
        return new Handheld(toolbar, address, viewport);
    }

    // ------------------------------------------------------------------
    // Wall control panel: header, address row, preview, view row, and
    // (with media) the play row — inside the 240-unit budget
    // ------------------------------------------------------------------

    public static final int PANEL_W = 240;
    public static final int HEADER = 34;
    public static final int ADDRESS_ROW = 26;
    public static final int PREVIEW_H = 120;
    public static final int VIEW_ROW = 20;
    public static final int PLAY_ROW = 20;
    public static final int BOTTOM_PAD = 8;
    /** Preview mouse-wheel scroll per notch, in page pixels. */
    public static final int SCROLL_STEP_PX = 120;

    public static int panelBodyHeight(boolean withPlayRow) {
        return HEADER + ADDRESS_ROW + PREVIEW_H + VIEW_ROW + (withPlayRow ? PLAY_ROW : 0) + BOTTOM_PAD;
    }

    /** The page's {@code pageW}×{@code pageH} picture fitted into a box, aspect kept, centred, in whole units. */
    public static Rect fitPreview(int boxW, int boxH, int pageW, int pageH) {
        if (pageW <= 0 || pageH <= 0 || boxW <= 0 || boxH <= 0) return new Rect(0, 0, Math.max(0, boxW), Math.max(0, boxH));
        int w, h;
        if ((long) boxW * pageH >= (long) boxH * pageW) {
            h = boxH;
            w = (int) Math.round((double) pageW * boxH / pageH);
        } else {
            w = boxW;
            h = (int) Math.round((double) pageH * boxW / pageW);
        }
        return new Rect((boxW - w) / 2, (boxH - h) / 2, w, h);
    }

    /** GUI coordinate → browser pixel along one axis: {@code floor((mouse - origin) × guiScale)}. */
    public static int toBrowserPx(double mouse, int origin, double guiScale) {
        return (int) Math.floor((mouse - origin) * guiScale);
    }
}
