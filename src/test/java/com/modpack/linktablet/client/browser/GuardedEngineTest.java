package com.modpack.linktablet.client.browser;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

// Review fix 6: MCEF's methods link lazily, so a future MCEF with a changed
// API throws a LinkageError at the first call from a wall or a screen, long
// after binding. Every engine and page call is guarded: the browser turns
// itself off (FAILED) instead of crashing the game
class GuardedEngineTest {

    /** Counts calls; throws whatever is armed. */
    static final class FakeEngine implements BrowserEngine {
        RuntimeException runtime;
        Error error;
        int statusCalls;
        final FakePage page = new FakePage();

        @Override
        public BrowserStatus status() {
            statusCalls++;
            if (error != null) throw error;
            return BrowserStatus.READY;
        }

        @Override
        public PageView open(String url, int widthPx, int heightPx, PageView.Kind kind) {
            return page;
        }
    }

    static final class FakePage implements PageView {
        Error error;
        RuntimeException runtime;
        int calls, closes;

        private void hit() {
            calls++;
            if (error != null) throw error;
            if (runtime != null) throw runtime;
        }

        @Override public void load(String url) { hit(); }
        @Override public void back() { hit(); }
        @Override public void forward() { hit(); }
        @Override public void reload() { hit(); }
        @Override public boolean canGoBack() { hit(); return true; }
        @Override public boolean canGoForward() { hit(); return true; }
        @Override public String url() { hit(); return "https://a.com"; }
        @Override public boolean loading() { hit(); return true; }
        @Override public boolean ready() { hit(); return true; }
        @Override public void resize(int widthPx, int heightPx) { hit(); }
        @Override public int widthPx() { hit(); return 640; }
        @Override public int heightPx() { hit(); return 360; }
        @Override public ResourceLocation texture() { hit(); return ResourceLocation.fromNamespaceAndPath("linktablet", "browser/page_0"); }
        @Override public void mouseMove(int x, int y) { hit(); }
        @Override public void mousePress(int x, int y, int button) { hit(); }
        @Override public void mouseRelease(int x, int y, int button) { hit(); }
        @Override public void mouseWheel(int x, int y, double amount, int modifiers) { hit(); }
        @Override public void keyPress(int key, int scan, int mods) { hit(); }
        @Override public void keyRelease(int key, int scan, int mods) { hit(); }
        @Override public void charTyped(char c, int mods) { hit(); }
        @Override public void focus(boolean focused) { hit(); }
        @Override public void zoomPercent(int percent) { hit(); }
        @Override public void runScript(String js) { hit(); }
        @Override public void runScriptInSubframes(String js) { hit(); }
        @Override public void onConsole(Consumer<String> sink) { hit(); }
        @Override public ResourceLocation snapshot() { hit(); return null; }
        @Override public void close() { closes++; hit(); }
    }

    @Test
    void aLinkageErrorFromStatusTurnsTheBrowserOff() {
        FakeEngine mcef = new FakeEngine();
        mcef.error = new NoSuchMethodError("com.cinemamod.mcef.MCEF.isInitialized()Z");
        GuardedEngine engine = new GuardedEngine(mcef);
        assertEquals(BrowserStatus.FAILED, assertDoesNotThrow(engine::status));
        assertEquals(BrowserStatus.FAILED, engine.status());
        assertEquals(1, mcef.statusCalls);                   // MCEF is never called again
        assertNull(engine.open("https://a.com", 640, 360, PageView.Kind.WALL));
    }

    @Test
    void aLinkageErrorFromAPageTurnsEverythingOff() {
        FakeEngine mcef = new FakeEngine();
        GuardedEngine engine = new GuardedEngine(mcef);
        PageView page = engine.open("https://a.com", 640, 360, PageView.Kind.WALL);
        mcef.page.error = new AbstractMethodError("MCEFBrowser.sendMouseMove");
        assertDoesNotThrow(() -> page.mouseMove(1, 2));
        assertEquals(BrowserStatus.FAILED, engine.status());
        int callsAtFailure = mcef.page.calls;
        assertFalse(page.ready());
        assertNull(page.texture());
        assertEquals("", page.url());
        page.runScript("x");
        assertEquals(callsAtFailure, mcef.page.calls);       // inert: no more MCEF calls...
        assertDoesNotThrow(page::close);
        assertEquals(1, mcef.page.closes);                   // ...except one last close
        assertNull(engine.open("https://a.com", 640, 360, PageView.Kind.WALL));
    }

    @Test
    void otherExceptionsStillSurface() {
        FakeEngine mcef = new FakeEngine();
        GuardedEngine engine = new GuardedEngine(mcef);
        PageView page = engine.open("https://a.com", 640, 360, PageView.Kind.HANDHELD);
        mcef.page.runtime = new IllegalStateException("a real bug");
        assertThrows(IllegalStateException.class, () -> page.load("https://b.com"));
        assertEquals(BrowserStatus.READY, engine.status());
    }

    @Test
    void anMcefCallbackCanTurnItOffToo() {
        GuardedEngine engine = new GuardedEngine(new FakeEngine());
        engine.fail(new NoSuchMethodError("org.cef.browser.CefFrame.isMain()Z"));
        assertEquals(BrowserStatus.FAILED, engine.status());
    }
}
