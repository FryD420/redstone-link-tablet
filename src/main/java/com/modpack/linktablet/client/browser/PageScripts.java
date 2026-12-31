package com.modpack.linktablet.client.browser;

import com.modpack.linktablet.browser.BrowserUrls;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Small page scripts the browser engine injects (1.15.0). Engine-neutral page JS. */
public final class PageScripts {

    private PageScripts() {}

    /**
     * Handheld popups, opened in place. JCEF cancels every popup of an
     * off-screen browser before any handler sees it (spike S8), so without
     * this a {@code target=_blank} link or {@code window.open} would do
     * nothing at all. Injected on every main-frame load: new-window link
     * clicks (target, middle-click, Ctrl/Shift/Cmd-click) and
     * {@code window.open} report the absolute target on the console
     * channel ({@code linktablet:open:<url>}); the engine opens it in the
     * same view only if {@link BrowserUrls#popupTarget} accepts it.
     */
    public static final String HANDHELD_POPUPS = """
            (function(){if(window.__linktabletPopups)return;window.__linktabletPopups=1;
            function go(u){try{u=new URL(String(u),location.href).href;}catch(e){return;}console.log('linktablet:%s'+u);}
            window.open=function(u){if(u)go(u);return null;};
            function onClick(e){var n=e.target;while(n&&n.nodeType===1&&n.tagName!=='A')n=n.parentElement;
            if(!n||n.nodeType!==1||typeof n.href!=='string'||!n.href)return;
            var t=(n.getAttribute('target')||'').toLowerCase();
            var fresh=(t&&t!=='_self'&&t!=='_top'&&t!=='_parent')||e.button===1||e.ctrlKey||e.metaKey||e.shiftKey;
            if(fresh){e.preventDefault();e.stopPropagation();go(n.href);}}
            document.addEventListener('click',onClick,true);document.addEventListener('auxclick',onClick,true);})();
            """.formatted(BrowserUrls.POPUP_PREFIX);

    /**
     * The wall sound guard ({@code assets/linktablet/browser/guard.js}),
     * injected into EVERY frame of a wall page (iframes, cross-site ones
     * included) when the frame starts and finishes loading, and again with
     * each sync: the frame's media elements and Web Audio start silent and
     * play only through this viewer's mix, and a page can't raise the
     * volume or unmute.
     */
    public static final String WALL_GUARD = classpathScript("/assets/linktablet/browser/guard.js");

    /**
     * A page script shipped in the mod jar, read from the mod's own
     * CLASSPATH — never through the resource manager, so no resource pack
     * (server-pushed ones included) can swap what runs inside every
     * viewer's wall pages. Empty (and logged) when missing; walls then
     * don't sync.
     */
    public static String classpathScript(String path) {
        try (InputStream in = PageScripts.class.getResourceAsStream(path)) {
            if (in == null) throw new IOException("missing " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LoggerFactory.getLogger("linktablet-browser").warn("Wall page script unavailable — walls won't sync", e);
            return "";
        }
    }
}
