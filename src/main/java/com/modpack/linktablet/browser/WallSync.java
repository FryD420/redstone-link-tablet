package com.modpack.linktablet.browser;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

/**
 * The wall sync wire between the mod and the page agent (1.15.0): the
 * state the mod pushes into a wall page every {@link #SYNC_INTERVAL_TICKS}
 * ticks, and the report the agent sends back on the console channel. Pure,
 * so the JSON shapes are pinned by tests.
 */
public final class WallSync {

    public static final int SYNC_INTERVAL_TICKS = 4;
    /** The agent re-seeks a playing video only when it drifts further than this (agent.js mirrors it). */
    public static final double DRIFT_SEEK_S = 1.0;
    /** ...and at most this often, so a slow seek can't snowball (agent.js mirrors it). */
    public static final long SEEK_COOLDOWN_MS = 2000;

    private WallSync() {}

    /** Where the wall's video should be: playing or not, at this many seconds. */
    public record MediaTarget(boolean playing, double positionS) {
        public String toJson() {
            return "{\"playing\":" + playing + ",\"pos\":" + positionS + "}";
        }
    }

    /** What every viewer's copy of a wall page is told to do: scroll, sound mix ({@link WallAudioMix}), timeline. */
    public record SyncState(int sx, int sy, double gain, double pan, @Nullable MediaTarget media) {
        public String toJson() {
            return "{\"sx\":" + sx + ",\"sy\":" + sy + ",\"gain\":" + round3(gain) + ",\"pan\":" + round3(pan)
                    + (media != null ? ",\"media\":" + media.toJson() : "") + "}";
        }
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    /** The timeline's position, in seconds, on THIS client's clock. */
    public static double expectedSeconds(BrowserPlayback playback, long nowMs) {
        return playback.positionAt(nowMs) / 1000.0;
    }

    /** The page's last report: its primary media element and how far it can scroll. */
    public record MediaInfo(boolean hasMedia, double durationS, double currentS, boolean paused,
                            int maxScrollX, int maxScrollY) {
        public static final MediaInfo NONE = new MediaInfo(false, -1, 0, true, 0, 0);
    }

    /**
     * The main frame's script: installs the sound guard and then the agent,
     * each once per document, and hands the agent the state (its sync
     * passes the mix on to the guard).
     */
    public static String script(String guardSource, String agentSource, String stateJson) {
        return "(function(){if(!window.__linktabletGuard){" + guardSource + "}if(!window.__linktablet){" + agentSource
                + "}window.__linktablet.sync(" + stateJson + ");})();";
    }

    /**
     * Every OTHER frame's script (iframes, cross-site ones included): the
     * sound guard, installed once per document, and this viewer's mix.
     */
    public static String frameScript(String guardSource, double gain, double pan) {
        return "(function(){if(!window.__linktabletGuard){" + guardSource + "}window.__linktabletGuard.mix("
                + round3(gain) + "," + round3(pan) + ");})();";
    }

    /** The agent's report (the {@code linktablet:} prefix already stripped); null when it isn't a JSON object. */
    @Nullable
    public static MediaInfo parseReport(String json) {
        JsonObject o;
        try {
            JsonElement e = JsonParser.parseString(json);
            if (!e.isJsonObject()) return null;
            o = e.getAsJsonObject();
        } catch (RuntimeException notJson) {
            return null;
        }
        MediaInfo d = MediaInfo.NONE;
        return new MediaInfo(
                bool(o, "m", d.hasMedia()),
                num(o, "d", d.durationS()),
                num(o, "c", d.currentS()),
                bool(o, "p", d.paused()),
                (int) num(o, "sx", d.maxScrollX()),
                (int) num(o, "sy", d.maxScrollY()));
    }

    private static boolean bool(JsonObject o, String key, boolean fallback) {
        try {
            return o.has(key) ? o.get(key).getAsBoolean() : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static double num(JsonObject o, String key, double fallback) {
        try {
            if (!o.has(key)) return fallback;
            double v = o.get(key).getAsDouble();
            return Double.isFinite(v) ? v : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }
}
