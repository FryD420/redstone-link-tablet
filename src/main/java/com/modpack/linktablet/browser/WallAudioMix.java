package com.modpack.linktablet.browser;

/**
 * How loud, and how far left or right, a wall's page sounds for one viewer
 * (1.15.0, decision D1: sound goes through the page's own Web Audio graph,
 * not MCEF's leaky audio hook). Full volume at the wall, a straight fade to
 * silence at {@link #CUTOFF} blocks (frozen walls past 52 have no browser at
 * all), scaled by the Master and Jukebox/Note Blocks sliders, silent while
 * the game is paused (singleplayer only: on a server the pause menu doesn't
 * pause the game); stereo pan from the wall's side. Pure, pinned by tests.
 */
public final class WallAudioMix {

    public static final double CUTOFF = 48.0;
    /** Full-side pan is softened so a wall at your shoulder still reaches both ears a little. */
    public static final double PAN_SCALE = 0.8;
    /** Spike S4 passed: StereoPanner moves sound left/right in MCEF's Chromium. */
    public static final boolean PAN_ENABLED = true;

    private WallAudioMix() {}

    public record Mix(double gain, double pan) {}

    /**
     * @param distance  blocks from the listener to the nearest point of the wall
     * @param rightDot  direction to that point · the camera's right vector (−1 left .. +1 right)
     */
    public static Mix mix(double distance, double rightDot, float masterVolume, float recordsVolume,
                          boolean gamePaused, boolean panEnabled) {
        double fade = clamp(1.0 - distance / CUTOFF, 0.0, 1.0);
        double gain = gamePaused ? 0.0 : fade * masterVolume * recordsVolume;
        double pan = panEnabled ? clamp(rightDot, -1.0, 1.0) * PAN_SCALE : 0.0;
        return new Mix(gain, pan);
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : Math.min(v, hi);
    }
}
