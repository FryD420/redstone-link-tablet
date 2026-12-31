package com.modpack.linktablet.browser;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * What a browser wall shows (1.15.0): the page, its zoom, and the scroll
 * position the wall's controller picked. Lives on the controller block
 * entity, rides the normal update tag to every viewer, and round-trips on
 * the tablet item like {@code twitch_channel}.
 *
 * <p>FROZEN disk form once shipped: component {@code browser_page} and BE
 * NBT {@code browser_page} = {@code {url, zoom, scroll_x, scroll_y}}
 * (zoom/scroll optional, defaults 100/0/0). Absent means no page; never
 * written empty.
 */
public record BrowserPage(String url, int zoomPercent, int scrollX, int scrollY) {

    public static final BrowserPage EMPTY = new BrowserPage("", 100, 0, 0);
    public static final int MIN_ZOOM = 25;
    public static final int MAX_ZOOM = 300;
    public static final int DEFAULT_ZOOM = 100;
    public static final int MAX_SCROLL = 1_000_000;
    /** The zoom ladder the panel's −/+ walk (Chrome's steps). */
    public static final int[] ZOOM_STEPS = {25, 33, 50, 67, 75, 80, 90, 100, 110, 125, 150, 175, 200, 250, 300};

    /** Saved form. The url is capped like {@link #STREAM_CODEC}'s, or an over-long one would load and then kick every client its item is sent to. */
    public static final Codec<BrowserPage> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.string(0, BrowserUrls.MAX_URL).fieldOf("url").forGetter(BrowserPage::url),
            Codec.INT.optionalFieldOf("zoom", DEFAULT_ZOOM).forGetter(BrowserPage::zoomPercent),
            Codec.INT.optionalFieldOf("scroll_x", 0).forGetter(BrowserPage::scrollX),
            Codec.INT.optionalFieldOf("scroll_y", 0).forGetter(BrowserPage::scrollY)
    ).apply(i, BrowserPage::new));

    public static final StreamCodec<ByteBuf, BrowserPage> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(BrowserUrls.MAX_URL), BrowserPage::url,
            ByteBufCodecs.VAR_INT, BrowserPage::zoomPercent,
            ByteBufCodecs.VAR_INT, BrowserPage::scrollX,
            ByteBufCodecs.VAR_INT, BrowserPage::scrollY,
            BrowserPage::new);

    public boolean isEmpty() {
        return url.isEmpty();
    }

    /** Address rules re-applied (an unsafe url empties the page), zoom and scroll clamped. */
    public BrowserPage sanitized() {
        String safe = BrowserUrls.normalize(url);
        if (safe == null) return EMPTY;
        return new BrowserPage(safe,
                Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoomPercent)),
                Math.max(0, Math.min(MAX_SCROLL, scrollX)),
                Math.max(0, Math.min(MAX_SCROLL, scrollY)));
    }

    /** Same page, new view (sanitized). */
    public BrowserPage withView(int zoomPercent, int scrollX, int scrollY) {
        return new BrowserPage(url, zoomPercent, scrollX, scrollY).sanitized();
    }

    /** The next ladder step above ({@code direction > 0}) or below the current zoom, held at the ends. */
    public static int nextZoom(int current, int direction) {
        if (direction > 0) {
            for (int step : ZOOM_STEPS) {
                if (step > current) return step;
            }
            return MAX_ZOOM;
        }
        for (int i = ZOOM_STEPS.length - 1; i >= 0; i--) {
            if (ZOOM_STEPS[i] < current) return ZOOM_STEPS[i];
        }
        return MIN_ZOOM;
    }

    /** CEF zoom level for a percentage: CEF zooms by 1.2^level. */
    public static double cefZoomLevel(int percent) {
        return Math.log(percent / 100.0) / Math.log(1.2);
    }
}
