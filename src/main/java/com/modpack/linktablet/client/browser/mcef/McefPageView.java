package com.modpack.linktablet.client.browser.mcef;

import com.cinemamod.mcef.MCEFBrowser;
import com.modpack.linktablet.LinkTabletMod;
import com.modpack.linktablet.browser.BrowserUrls;
import com.modpack.linktablet.client.browser.BrowserTexture;
import com.modpack.linktablet.client.browser.PageScripts;
import com.modpack.linktablet.client.browser.PageView;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.cef.browser.CefFrame;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.util.Vector;
import java.util.function.Consumer;

/** One MCEF browser behind the engine-neutral {@link PageView} (1.15.0). */
final class McefPageView implements PageView {

    private static int serial;

    private final McefEngine engine;
    private final MCEFBrowser browser;
    private final Kind kind;
    private int widthPx, heightPx;
    private int zoomPercent = 100;
    private boolean loadedOnce;
    private boolean closed;
    @Nullable
    private ResourceLocation texture;
    @Nullable
    Consumer<String> consoleSink;

    McefPageView(McefEngine engine, MCEFBrowser browser, Kind kind, int widthPx, int heightPx) {
        this.engine = engine;
        this.browser = browser;
        this.kind = kind;
        this.widthPx = widthPx;
        this.heightPx = heightPx;
    }

    Kind kind() {
        return kind;
    }

    /**
     * A frame — the main one or any iframe, including ones that load later —
     * started loading a new document: on a wall it gets the sound guard
     * before its own scripts can make a sound.
     */
    void onFrameStarted(CefFrame frame) {
        if (kind == Kind.WALL) inject(frame, PageScripts.WALL_GUARD);
    }

    /**
     * A frame finished loading: walls inject the guard again (a no-op where
     * it already runs). The MAIN frame now counts as ready, and zoom is
     * per-document in CEF — re-apply it.
     */
    void onFrameLoaded(CefFrame frame) {
        if (kind == Kind.WALL) inject(frame, PageScripts.WALL_GUARD);
        if (!frame.isMain()) return;
        loadedOnce = true;
        applyZoom();
        // handheld popups open in place (JCEF cancels off-screen popups natively)
        if (kind == Kind.HANDHELD) runScript(PageScripts.HANDHELD_POPUPS);
    }

    private void inject(CefFrame frame, String js) {
        if (!closed && !js.isEmpty()) frame.executeJavaScript(js, frame.getURL(), 0);
    }

    /** A {@code linktablet:}-prefixed console line from this page (prefix stripped). */
    void onConsoleLine(String body) {
        if (body.startsWith(BrowserUrls.POPUP_PREFIX)) {
            // only the handheld follows popups; a wall page never navigates itself
            String target = kind == Kind.HANDHELD ? BrowserUrls.popupTarget(body) : null;
            if (target != null) load(target);
            return;
        }
        Consumer<String> sink = consoleSink;
        if (sink != null) sink.accept(body);
    }

    @Override
    public void load(String url) {
        if (!closed) browser.loadURL(url);
    }

    @Override
    public void back() {
        if (!closed && browser.canGoBack()) browser.goBack();
    }

    @Override
    public void forward() {
        if (!closed && browser.canGoForward()) browser.goForward();
    }

    @Override
    public void reload() {
        if (!closed) browser.reload();
    }

    @Override
    public boolean canGoBack() {
        return !closed && browser.canGoBack();
    }

    @Override
    public boolean canGoForward() {
        return !closed && browser.canGoForward();
    }

    @Override
    public String url() {
        String url = closed ? null : browser.getURL();
        return url == null ? "" : url;
    }

    @Override
    public boolean loading() {
        return !closed && browser.isLoading();
    }

    @Override
    public boolean ready() {
        return !closed && loadedOnce && browser.getRenderer().getTextureID() != 0;
    }

    @Override
    public void resize(int widthPx, int heightPx) {
        int w = Math.max(1, widthPx), h = Math.max(1, heightPx);
        if (closed || (w == this.widthPx && h == this.heightPx)) return;
        this.widthPx = w;
        this.heightPx = h;
        browser.resize(w, h);
    }

    @Override
    public int widthPx() {
        return widthPx;
    }

    @Override
    public int heightPx() {
        return heightPx;
    }

    @Override
    @Nullable
    public ResourceLocation texture() {
        if (!ready()) return null;
        if (texture == null) {
            texture = ResourceLocation.fromNamespaceAndPath(LinkTabletMod.MOD_ID, "browser/page_" + (serial++));
            Minecraft.getInstance().getTextureManager()
                    .register(texture, new BrowserTexture(() -> browser.getRenderer().getTextureID()));
        }
        return texture;
    }

    @Override
    public void mouseMove(int x, int y) {
        if (!closed) browser.sendMouseMove(x, y);
    }

    @Override
    public void mousePress(int x, int y, int button) {
        if (!closed) browser.sendMousePress(x, y, button);
    }

    @Override
    public void mouseRelease(int x, int y, int button) {
        if (!closed) browser.sendMouseRelease(x, y, button);
    }

    @Override
    public void mouseWheel(int x, int y, double amount, int modifiers) {
        if (!closed) browser.sendMouseWheel(x, y, amount, modifiers);
    }

    @Override
    public void keyPress(int key, int scan, int mods) {
        if (!closed) browser.sendKeyPress(key, scan, mods);
    }

    @Override
    public void keyRelease(int key, int scan, int mods) {
        if (!closed) browser.sendKeyRelease(key, scan, mods);
    }

    @Override
    public void charTyped(char c, int mods) {
        if (!closed) browser.sendKeyTyped(c, mods);
    }

    @Override
    public void focus(boolean focused) {
        if (!closed) browser.setFocus(focused);
    }

    @Override
    public void zoomPercent(int percent) {
        zoomPercent = percent;
        applyZoom();
    }

    private void applyZoom() {
        if (!closed) browser.setZoomLevel(Math.log(zoomPercent / 100.0) / Math.log(1.2));
    }

    @Override
    public void onConsole(Consumer<String> sink) {
        this.consoleSink = sink;
    }

    @Override
    public void runScript(String js) {
        if (!closed) browser.executeJavaScript(js, browser.getURL(), 0);
    }

    @Override
    public void runScriptInSubframes(String js) {
        if (closed) return;
        Vector<Long> ids = browser.getFrameIdentifiers();
        if (ids == null) return;
        for (Long id : ids) {
            if (id == null) continue;
            CefFrame frame = browser.getFrame(id);
            if (frame == null) continue;
            try {
                if (frame.isValid() && !frame.isMain()) frame.executeJavaScript(js, frame.getURL(), 0);
            } finally {
                frame.dispose();   // frames we look up are ours to release (callback frames are not)
            }
        }
    }

    @Override
    @Nullable
    public ResourceLocation snapshot() {
        if (!ready()) return null;
        int id = browser.getRenderer().getTextureID();
        RenderSystem.bindTexture(id);
        // read the REAL texture size: MCEF reallocates on the next paint
        // after a resize, and downloading into a smaller image would
        // overrun it
        int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        if (w <= 0 || h <= 0) return null;
        NativeImage full = new NativeImage(w, h, false);
        full.downloadTexture(0, false);   // spike S6: upright, colours right
        NativeImage half = new NativeImage(Math.max(1, w / 2), Math.max(1, h / 2), false);
        full.resizeSubRectTo(0, 0, w, h, half);
        full.close();
        ResourceLocation location = ResourceLocation.fromNamespaceAndPath(LinkTabletMod.MOD_ID,
                "browser/frozen_" + (serial++));
        Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(half));
        return location;
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        consoleSink = null;
        // CLOSE RULE: MCEF's default listener answers close() with
        // glfwSetInputMode(NORMAL), which releases the player's captured
        // mouse mid-game (spike S7) — swap in a no-op first
        browser.setCursorChangeListener(cursor -> {});
        if (kind == Kind.HANDHELD) {
            // put the arrow back if the page left a hand/I-beam cursor (shape only, never the input mode)
            GLFW.glfwSetCursor(Minecraft.getInstance().getWindow().getWindow(), 0L);
        }
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(texture);
            texture = null;
        }
        browser.close();
        engine.forget(browser);
    }
}
