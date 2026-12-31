package com.modpack.linktablet.browser;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;

class BrowserUrlsTest {

    @Test
    void bareHostGetsHttps() {
        assertEquals("https://example.com", BrowserUrls.normalize("example.com"));
    }

    @Test
    void explicitHttpsKept() {
        assertEquals("HTTPS://Example.com/a?b=1", BrowserUrls.normalize("  HTTPS://Example.com/a?b=1 "));
    }

    @Test
    void wordsSearch() {
        assertEquals("https://www.google.com/search?q=minecraft+wiki", BrowserUrls.normalize("minecraft wiki"));
        assertEquals("https://www.google.com/search?q=creeper", BrowserUrls.normalize("creeper"));
    }

    @Test
    void localhostIsPlainHttp() {
        assertEquals("http://localhost:8080/x", BrowserUrls.normalize("localhost:8080/x"));
    }

    @Test
    void dangerousSchemesRefused() {
        for (String s : new String[]{"file:///C:/Users", "javascript:alert(1)", "data:text/html,hi",
                "ftp://example.com", "about:blank", "https://", ""}) {
            assertNull(BrowserUrls.normalize(s), s);
        }
        assertNull(BrowserUrls.normalize("a".repeat(2049)));
    }

    // Review fix 1: the cap is on the URL normalize BUILDS, not on what was
    // typed. A search or a bare host can grow past MAX_URL, and the panel
    // would then send a payload its codec refuses (sender disconnected)
    @Test
    void builtUrlOverTheCapIsRefused() {
        assertNull(BrowserUrls.normalize("漢".repeat(230)));          // search: 32 + 230 x 9 = 2102
        assertNull(BrowserUrls.normalize("a".repeat(2043) + ".com"));     // bare host: 8 + 2047 = 2055
        String atCap = "a".repeat(2036) + ".com";                        // 8 + 2040 = 2048
        assertEquals("https://" + atCap, BrowserUrls.normalize(atCap));
    }

    @Test
    void youtubeIdsFromEveryShape() {
        for (String u : new String[]{"https://www.youtube.com/watch?v=jNQXAC9IVRw", "https://youtu.be/jNQXAC9IVRw?t=5",
                "https://m.youtube.com/watch?feature=share&v=jNQXAC9IVRw", "https://www.youtube.com/shorts/jNQXAC9IVRw",
                "https://www.youtube.com/live/jNQXAC9IVRw", "https://www.youtube.com/embed/jNQXAC9IVRw",
                "https://www.youtube-nocookie.com/embed/jNQXAC9IVRw"}) {
            assertEquals("jNQXAC9IVRw", BrowserUrls.youtubeVideoId(u), u);
        }
        assertNull(BrowserUrls.youtubeVideoId("https://example.com/watch?v=jNQXAC9IVRw"));
        assertNull(BrowserUrls.youtubeVideoId("https://www.youtube.com/watch?v=short"));
    }

    // Popups (spike S8 + gate decision): JCEF cancels every popup of an
    // off-screen browser, so the handheld's page script reports new-window
    // targets as "open:<absolute url>" and only real web pages load in place
    @Test
    void popupTargetsOpenInPlaceOnlyForWebPages() {
        assertEquals("https://example.com/a?b=1", BrowserUrls.popupTarget("open:https://example.com/a?b=1"));
        assertEquals("http://localhost:8080/", BrowserUrls.popupTarget("open:http://localhost:8080/"));
        for (String s : new String[]{"open:javascript:alert(1)", "open:file:///C:/Users", "open:data:text/html,hi",
                "open:example.com", "open:", "{\"m\":true}", "https://example.com", "open:https://" + "a".repeat(2048)}) {
            assertNull(BrowserUrls.popupTarget(s), s);
        }
        assertNull(BrowserUrls.popupTarget(null));
    }

    // S3 (gate decision): the embeds sat paused at 0:00, the watch page played → YOUTUBE_FORM = WATCH
    @Test
    void wallTargetUsesTheSpikedForm() {
        assertEquals(BrowserUrls.YoutubeForm.WATCH, BrowserUrls.YOUTUBE_FORM);
        assertEquals("https://www.youtube.com/watch?v=jNQXAC9IVRw&t=90s", BrowserUrls.wallTarget("https://youtu.be/jNQXAC9IVRw?t=90"));
        assertEquals("https://example.com/a", BrowserUrls.wallTarget("https://example.com/a"));
    }

    // Watch page (gate decision): YouTube can auto-advance a wall to the next
    // video; only a DIFFERENT video counts as leaving (redirects, consent
    // pages and timestamps don't)
    @Test
    void wallLeavesItsVideoOnlyForAnotherVideo() {
        String target = "https://www.youtube.com/watch?v=jNQXAC9IVRw";
        assertTrue(BrowserUrls.leftTargetVideo(target, "https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
        assertFalse(BrowserUrls.leftTargetVideo(target, "https://www.youtube.com/watch?v=jNQXAC9IVRw&t=42s"));
        assertFalse(BrowserUrls.leftTargetVideo(target, "https://consent.youtube.com/m?continue=x"));
        assertFalse(BrowserUrls.leftTargetVideo("https://example.com/a", "https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
    }

    @Test
    void startTimes() {
        assertEquals(90, BrowserUrls.youtubeStartSeconds("https://youtu.be/x?t=90"));
        assertEquals(90, BrowserUrls.youtubeStartSeconds("https://y/w?v=x&t=1m30s"));
        assertEquals(3723, BrowserUrls.youtubeStartSeconds("https://y/w?v=x&t=1h2m3s"));
        assertEquals(45, BrowserUrls.youtubeStartSeconds("https://y/embed/x?start=45"));
        assertEquals(0, BrowserUrls.youtubeStartSeconds("https://y/w?v=x&t=abc"));
    }
}
