package com.modpack.linktablet.browser;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BrowserPageTest {

    @Test
    void sanitizedClampsZoomAndScroll() {
        assertEquals(new BrowserPage("https://a.com", 25, 0, 1_000_000),
                new BrowserPage("https://a.com", 5, -3, 2_000_000).sanitized());
    }

    @Test
    void sanitizedDropsUnsafeUrls() {
        assertEquals(BrowserPage.EMPTY, new BrowserPage("file:///c:/x", 100, 0, 0).sanitized());
    }

    @Test
    void zoomLadderWalks() {
        assertEquals(110, BrowserPage.nextZoom(100, 1));
        assertEquals(90, BrowserPage.nextZoom(100, -1));
        assertEquals(300, BrowserPage.nextZoom(300, 1));
        assertEquals(25, BrowserPage.nextZoom(25, -1));
        assertEquals(110, BrowserPage.nextZoom(104, 1));
    }

    @Test
    void cefZoomLevels() {
        assertEquals(0.0, BrowserPage.cefZoomLevel(100), 1e-9);
        assertEquals(1.0, BrowserPage.cefZoomLevel(120), 1e-9);
        assertEquals(-3.8017840169239308, BrowserPage.cefZoomLevel(50), 1e-9);
    }

    @Test
    void nbtRoundTrip() {
        var p = new BrowserPage("https://a.com", 150, 3, 900);
        assertEquals(p, BrowserPage.CODEC.parse(NbtOps.INSTANCE,
                BrowserPage.CODEC.encodeStart(NbtOps.INSTANCE, p).getOrThrow()).getOrThrow());
    }

    @Test
    void minimalTagDecodesWithDefaults() {
        var tag = new CompoundTag();
        tag.putString("url", "https://a.com");
        assertEquals(new BrowserPage("https://a.com", 100, 0, 0), BrowserPage.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow());
    }
}
