package com.modpack.linktablet.client.browser;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * The MCEF self-disable switch at EVERY entry point (1.15.0), the
 * {@code SableCompat} precedent. {@link BrowserEngines} catches failures
 * while binding, but MCEF's methods link lazily: a future MCEF with a
 * changed API would throw a {@link LinkageError} (NoSuchMethodError,
 * AbstractMethodError, ...) the first time a wall or a screen called it,
 * and crash the game. Every engine and page call goes through here
 * instead — and MCEF's callbacks into us report to {@link #fail} — so the
 * first LinkageError is logged once, the engine says FAILED from then on
 * (the "couldn't start" notice), and pages go inert: no more MCEF calls
 * except one last best-effort {@link PageView#close}. Any other exception
 * still surfaces: only a broken MCEF link trips the switch.
 */
public final class GuardedEngine implements BrowserEngine {

    private static final Logger LOG = LoggerFactory.getLogger("linktablet-browser");

    private final BrowserEngine inner;
    private volatile boolean failed;

    public GuardedEngine(BrowserEngine inner) {
        this.inner = inner;
    }

    /** Turns the browser off for the rest of the session (first failure logged). */
    public void fail(LinkageError e) {
        if (failed) return;
        failed = true;
        LOG.warn("This MCEF doesn't match the one the Link Tablet was built against — the Browser turns itself off", e);
    }

    @Override
    public BrowserStatus status() {
        if (failed) return BrowserStatus.FAILED;
        try {
            return inner.status();
        } catch (LinkageError e) {
            fail(e);
            return BrowserStatus.FAILED;
        }
    }

    @Override
    @Nullable
    public PageView open(String url, int widthPx, int heightPx, PageView.Kind kind) {
        if (failed) return null;
        try {
            PageView view = inner.open(url, widthPx, heightPx, kind);
            return view == null ? null : new Page(view);
        } catch (LinkageError e) {
            fail(e);
            return null;
        }
    }

    private void run(Runnable call) {
        if (failed) return;
        try {
            call.run();
        } catch (LinkageError e) {
            fail(e);
        }
    }

    private boolean test(BooleanSupplier call) {
        if (failed) return false;
        try {
            return call.getAsBoolean();
        } catch (LinkageError e) {
            fail(e);
            return false;
        }
    }

    private int number(IntSupplier call) {
        if (failed) return 0;
        try {
            return call.getAsInt();
        } catch (LinkageError e) {
            fail(e);
            return 0;
        }
    }

    @Nullable
    private <T> T get(Supplier<T> call, @Nullable T fallback) {
        if (failed) return fallback;
        try {
            return call.get();
        } catch (LinkageError e) {
            fail(e);
            return fallback;
        }
    }

    /** One MCEF page behind the switch. */
    private final class Page implements PageView {

        private final PageView view;

        Page(PageView view) {
            this.view = view;
        }

        @Override public void load(String url) { run(() -> view.load(url)); }
        @Override public void back() { run(view::back); }
        @Override public void forward() { run(view::forward); }
        @Override public void reload() { run(view::reload); }
        @Override public boolean canGoBack() { return test(view::canGoBack); }
        @Override public boolean canGoForward() { return test(view::canGoForward); }
        @Override public String url() { String u = get(view::url, ""); return u == null ? "" : u; }
        @Override public boolean loading() { return test(view::loading); }
        @Override public boolean ready() { return test(view::ready); }
        @Override public void resize(int widthPx, int heightPx) { run(() -> view.resize(widthPx, heightPx)); }
        @Override public int widthPx() { return number(view::widthPx); }
        @Override public int heightPx() { return number(view::heightPx); }
        @Override @Nullable public ResourceLocation texture() { return get(view::texture, null); }
        @Override public void mouseMove(int x, int y) { run(() -> view.mouseMove(x, y)); }
        @Override public void mousePress(int x, int y, int button) { run(() -> view.mousePress(x, y, button)); }
        @Override public void mouseRelease(int x, int y, int button) { run(() -> view.mouseRelease(x, y, button)); }
        @Override public void mouseWheel(int x, int y, double amount, int modifiers) { run(() -> view.mouseWheel(x, y, amount, modifiers)); }
        @Override public void keyPress(int key, int scan, int mods) { run(() -> view.keyPress(key, scan, mods)); }
        @Override public void keyRelease(int key, int scan, int mods) { run(() -> view.keyRelease(key, scan, mods)); }
        @Override public void charTyped(char c, int mods) { run(() -> view.charTyped(c, mods)); }
        @Override public void focus(boolean focused) { run(() -> view.focus(focused)); }
        @Override public void zoomPercent(int percent) { run(() -> view.zoomPercent(percent)); }
        @Override public void runScript(String js) { run(() -> view.runScript(js)); }
        @Override public void runScriptInSubframes(String js) { run(() -> view.runScriptInSubframes(js)); }
        @Override public void onConsole(Consumer<String> sink) { run(() -> view.onConsole(sink)); }
        @Override @Nullable public ResourceLocation snapshot() { return get(view::snapshot, null); }

        /** Always tried once, even after a failure: the browser may still hold Chromium's resources. */
        @Override
        public void close() {
            try {
                view.close();
            } catch (LinkageError e) {
                fail(e);
            }
        }
    }
}
