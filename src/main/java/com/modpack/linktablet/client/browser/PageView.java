package com.modpack.linktablet.client.browser;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * One live browser page (1.15.0), engine-neutral: everything outside
 * {@code client/browser/mcef/} talks to pages only through this. Calls
 * come from the client thread.
 */
public interface PageView {

    enum Kind {
        /** The personal handheld browser: input, browser controls, the player's own cursor. */
        HANDHELD,
        /** A wall page: no input, no cursor changes, driven by the wall sync. */
        WALL
    }

    void load(String url);

    void back();

    void forward();

    void reload();

    boolean canGoBack();

    boolean canGoForward();

    String url();

    boolean loading();

    /** The GL texture exists AND the main frame finished loading at least once. */
    boolean ready();

    void resize(int widthPx, int heightPx);

    int widthPx();

    int heightPx();

    /** A registered texture for the page once {@link #ready()}, else null. */
    @Nullable
    ResourceLocation texture();

    void mouseMove(int x, int y);

    void mousePress(int x, int y, int button);

    void mouseRelease(int x, int y, int button);

    void mouseWheel(int x, int y, double amount, int modifiers);

    void keyPress(int key, int scan, int mods);

    void keyRelease(int key, int scan, int mods);

    void charTyped(char c, int mods);

    void focus(boolean focused);

    void zoomPercent(int percent);

    /** Runs {@code js} in the main frame. */
    void runScript(String js);

    /**
     * Runs {@code js} in every frame EXCEPT the main one (iframes,
     * cross-site ones included) — how the wall sound guard and its mix
     * reach a page's embedded players.
     */
    void runScriptInSubframes(String js);

    /** Receives this page's {@code linktablet:}-prefixed console lines (prefix stripped), consumed by the engine. */
    void onConsole(java.util.function.Consumer<String> sink);

    /**
     * A half-size still of the current frame, registered under a reused
     * still name ({@link BrowserTextures#registerStill}) — the frozen
     * wall's picture. Null when there's no frame yet. The CALLER releases
     * it, through {@link BrowserTextures#release}.
     */
    @Nullable
    ResourceLocation snapshot();

    /** Releases the browser and its texture; the view is dead afterwards. */
    void close();
}
