package com.modpack.linktablet.browser;

import com.modpack.linktablet.block.TabletScreenMath;

/**
 * Deterministic page size, in CSS pixels, for a wall's browser (1.15.0).
 * Every viewer's client opens the wall page at exactly this size, so the
 * controller's scroll position lands on the same content for everyone.
 * Pure (no client state): the panel, the wall lifecycle and the tests all
 * derive it from the surface size and its effective rotation.
 */
public record BrowserViewport(int width, int height) {

    /** Glass inset per side: the 0.5-texel bezel bleed + {@link TabletScreenMath#SPACE} (the Twitch-face inset). */
    public static final float INSET_TEXELS = 0.75f;
    public static final int PX_PER_TEXEL = 15;
    public static final int MIN_LONG_PX = 480;
    public static final int MAX_LONG_PX = 1920;

    /**
     * Logical glass (minus the inset on every side, axes swapped on odd
     * quarter-turns); the long side becomes {@code round(long × 15)}
     * clamped to 480..1920 px, and the short side keeps the glass's
     * aspect ratio.
     */
    public static BrowserViewport forSurface(int blocksW, int blocksH, int rot) {
        double w = TabletScreenMath.surfaceGlassW(Math.max(1, blocksW)) - 2.0 * INSET_TEXELS;
        double h = TabletScreenMath.surfaceGlassH(Math.max(1, blocksH)) - 2.0 * INSET_TEXELS;
        if ((rot & 1) == 1) {
            double t = w;
            w = h;
            h = t;
        }
        double longT = Math.max(w, h);
        double shortT = Math.min(w, h);
        int longPx = Math.max(MIN_LONG_PX, Math.min(MAX_LONG_PX, (int) Math.round(longT * PX_PER_TEXEL)));
        int shortPx = (int) Math.round(longPx * shortT / longT);
        return w >= h ? new BrowserViewport(longPx, shortPx) : new BrowserViewport(shortPx, longPx);
    }
}
