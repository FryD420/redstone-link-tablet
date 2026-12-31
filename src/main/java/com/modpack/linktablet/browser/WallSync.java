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

    private WallSync() {}

    /** What every viewer's copy of a wall page is told to show. */
    public record SyncState(int sx, int sy, boolean muted) {
        public String toJson() {
            return "{\"sx\":" + sx + ",\"sy\":" + sy + ",\"muted\":" + muted + "}";
        }
    }

    /** The page's last report: its primary media element and how far it can scroll. */
    public record MediaInfo(boolean hasMedia, double durationS, double currentS, boolean paused,
                            int maxScrollX, int maxScrollY) {
        public static final MediaInfo NONE = new MediaInfo(false, -1, 0, true, 0, 0);
    }

    /** Installs the agent once per document, then hands it the state. */
    public static String script(String agentSource, String stateJson) {
        return "(function(){if(!window.__linktablet){" + agentSource + "}window.__linktablet.sync(" + stateJson + ");})();";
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
