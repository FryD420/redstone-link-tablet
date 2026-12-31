package com.modpack.linktablet.client.browser.mcef;

import com.cinemamod.mcef.MCEF;
import com.cinemamod.mcef.MCEFBrowser;
import com.cinemamod.mcef.MCEFClient;
import com.modpack.linktablet.client.browser.BrowserEngine;
import com.modpack.linktablet.client.browser.BrowserEngines;
import com.modpack.linktablet.client.browser.BrowserStatus;
import com.modpack.linktablet.client.browser.PageView;
import org.cef.CefSettings;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.handler.CefDisplayHandlerAdapter;
import org.cef.handler.CefLoadHandlerAdapter;
import org.cef.network.CefRequest;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * The MCEF engine (1.15.0). With {@link McefPageView}, the ONLY code that
 * names MCEF/JCEF types; {@code BrowserEngines} constructs it by name.
 *
 * <p>JCEF hooks are single-slot (first caller wins, silently). This engine
 * only uses MCEF's fan-out load/display lists and claims NO slot: never
 * the audio slot (its a78e832 packet handler leaks native memory), and
 * not the life-span (popup) slot either — JCEF cancels every popup of an
 * off-screen browser natively before Java sees it (spike S8), so a
 * handler could never fire, and claiming it would also make JCEF route
 * every browser's {@code doClose} through us.
 */
public final class McefEngine implements BrowserEngine {

    static final String CONSOLE_PREFIX = "linktablet:";

    /** Our live views by browser identity (callbacks arrive on the client thread). */
    private final Map<CefBrowser, McefPageView> views = new IdentityHashMap<>();
    private volatile Boolean initResult;
    private boolean handlersInstalled;

    public McefEngine() {
        // MCEF clears its init listeners after init — only register while still pending
        if (!MCEF.isInitialized()) MCEF.scheduleForInit(ok -> initResult = ok);
    }

    @Override
    public BrowserStatus status() {
        if (MCEF.isInitialized()) {
            installHandlers();
            return BrowserStatus.READY;
        }
        return Boolean.FALSE.equals(initResult) ? BrowserStatus.FAILED : BrowserStatus.STARTING;
    }

    @Override
    @Nullable
    public PageView open(String url, int widthPx, int heightPx, PageView.Kind kind) {
        if (status() != BrowserStatus.READY) return null;
        int w = Math.max(1, widthPx), h = Math.max(1, heightPx);
        MCEFBrowser browser = MCEF.createBrowser(url, false, w, h);
        if (kind == PageView.Kind.WALL) {
            // walls take no input and must never touch the player's cursor
            browser.setCursorChangeListener(cursor -> {});
            browser.useBrowserControls(false);
        }
        McefPageView view = new McefPageView(this, browser, kind, w, h);
        views.put(browser, view);
        return view;
    }

    void forget(CefBrowser browser) {
        views.remove(browser);
    }

    private void installHandlers() {
        if (handlersInstalled) return;
        handlersInstalled = true;
        MCEFClient client = MCEF.getClient();
        // EVERY frame's loads, not just the main frame's: a wall's iframes
        // (embedded players, cross-site ones included, and frames that load
        // later) get the sound guard as they start. Callbacks are MCEF
        // calling US, outside GuardedEngine: a broken MCEF link here turns
        // the browser off too instead of escaping into MCEF's message loop.
        client.addLoadHandler(new CefLoadHandlerAdapter() {
            @Override
            public void onLoadStart(CefBrowser browser, CefFrame frame, CefRequest.TransitionType transitionType) {
                try {
                    McefPageView view = views.get(browser);
                    if (view != null && frame != null) view.onFrameStarted(frame);
                } catch (LinkageError e) {
                    BrowserEngines.broken(e);
                }
            }

            @Override
            public void onLoadEnd(CefBrowser browser, CefFrame frame, int httpStatusCode) {
                try {
                    McefPageView view = views.get(browser);
                    if (view != null && frame != null) view.onFrameLoaded(frame);
                } catch (LinkageError e) {
                    BrowserEngines.broken(e);
                }
            }
        });
        client.addDisplayHandler(new CefDisplayHandlerAdapter() {
            @Override
            public boolean onConsoleMessage(CefBrowser browser, CefSettings.LogSeverity level,
                                            String message, String source, int line) {
                try {
                    McefPageView view = views.get(browser);
                    if (view == null || message == null || !message.startsWith(CONSOLE_PREFIX)) return false;
                    view.onConsoleLine(message.substring(CONSOLE_PREFIX.length()));
                    return true;
                } catch (LinkageError e) {
                    BrowserEngines.broken(e);
                    return false;
                }
            }
        });
    }
}
