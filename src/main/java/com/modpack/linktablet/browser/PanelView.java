package com.modpack.linktablet.browser;

/**
 * What a wall's control panel has asked for but the wall hasn't synced
 * back yet (1.15.0): zoom and scroll, each -1 when not pending. Every
 * payload the panel sends is {@link #target} — pending values laid over
 * the synced page — so a zoom click and a wheel scroll in flight together
 * never undo each other, however slow the server is.
 */
public record PanelView(int zoom, int scrollX, int scrollY) {

    public static final PanelView NONE = new PanelView(-1, -1, -1);

    public boolean pending() {
        return zoom >= 0 || scrollX >= 0 || scrollY >= 0;
    }

    /** The view to send: pending values over the synced page (sanitized). */
    public BrowserPage target(BrowserPage synced) {
        return synced.withView(
                zoom >= 0 ? zoom : synced.zoomPercent(),
                scrollX >= 0 ? scrollX : synced.scrollX(),
                scrollY >= 0 ? scrollY : synced.scrollY());
    }

    /** One step up ({@code direction > 0}) or down the zoom ladder from what's showing. */
    public PanelView zoomed(int direction, BrowserPage synced) {
        return new PanelView(BrowserPage.nextZoom(target(synced).zoomPercent(), direction), scrollX, scrollY);
    }

    /** Scrolled by ({@code dx}, {@code dy}) page pixels, clamped to the page's reported scroll range. */
    public PanelView scrolled(int dx, int dy, int maxX, int maxY, BrowserPage synced) {
        BrowserPage t = target(synced);
        return new PanelView(zoom,
                Math.max(0, Math.min(Math.max(0, maxX), t.scrollX() + dx)),
                Math.max(0, Math.min(Math.max(0, maxY), t.scrollY() + dy)));
    }

    /** Drops whatever the wall has caught up with. */
    public PanelView settled(BrowserPage synced) {
        return new PanelView(
                zoom == synced.zoomPercent() ? -1 : zoom,
                scrollX == synced.scrollX() ? -1 : scrollX,
                scrollY == synced.scrollY() ? -1 : scrollY);
    }
}
