package com.modpack.linktablet.client.screen;

import com.modpack.linktablet.browser.BrowserLayout;
import com.modpack.linktablet.browser.BrowserUrls;
import com.modpack.linktablet.client.ClientHooks;
import com.modpack.linktablet.client.ClientPrefs;
import com.modpack.linktablet.client.SignalView;
import com.modpack.linktablet.client.UISounds;
import com.modpack.linktablet.client.browser.BrowserEngines;
import com.modpack.linktablet.client.browser.BrowserStatus;
import com.modpack.linktablet.client.browser.PageView;
import com.modpack.linktablet.client.screen.chrome.Chrome;
import com.modpack.linktablet.client.screen.chrome.ChromeEditBox;
import com.modpack.linktablet.theme.ScreenTheme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * The handheld Browser (1.15.0): a full personal web browser filling the
 * screen — toolbar (Home, Back, Forward, Reload, address bar) over the
 * page. Personal: nothing here is sent to the server or anyone else. The
 * page lives exactly as long as this screen (closing the tablet stops it,
 * sound included), and reopens at the last page next time.
 */
public class BrowserScreen extends Screen {

    private final SignalView view;
    @Nullable
    private PageView page;
    /** Set once the page has been opened: a window resize re-calls init() WITHOUT removed() (the TwitchScreen lesson). */
    private boolean opened;
    private ChromeEditBox addressBox;
    private BrowserLayout.Handheld layout;
    /** The pointer was over the page last move — leaving restores the arrow once. */
    private boolean pointerInPage;

    public BrowserScreen(SignalView view) {
        super(Component.translatable("program.linktablet.browser"));
        this.view = view;
    }

    private ScreenTheme theme() {
        return view.theme();
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    @Override
    protected void init() {
        super.init();
        layout = BrowserLayout.handheld(width, height);
        BrowserLayout.Rect a = layout.address();
        String text = addressBox != null ? addressBox.getValue() : ClientPrefs.browserLastUrl();
        addressBox = new ChromeEditBox(font, a.x() + 4, a.y() + 5, a.w() - 8, a.h() - 10,
                Component.translatable("gui.linktablet.tip.browser.address"));
        addressBox.setMaxLength(BrowserUrls.MAX_URL);
        addressBox.setHint(Component.translatable("gui.linktablet.browser.address.hint"));
        addressBox.setValue(text);
        if (page != null) {
            page.resize(viewportPxW(), viewportPxH());
        } else {
            ensurePage();
        }
    }

    /** Opens the page once — at init, or later if the engine was still starting then. */
    private void ensurePage() {
        if (opened || BrowserEngines.get().status() != BrowserStatus.READY) return;
        opened = true;
        page = BrowserEngines.get().open(ClientPrefs.browserLastUrl(), viewportPxW(), viewportPxH(),
                PageView.Kind.HANDHELD);
    }

    @Override
    public void tick() {
        super.tick();
        ensurePage();
        if (page != null && !addressBox.isFocused()) {
            String url = page.url();
            if (!url.isEmpty() && !url.equals(addressBox.getValue())) addressBox.setValue(url);
        }
    }

    @Override
    public void removed() {
        if (page != null) {
            String url = BrowserUrls.normalize(page.url());   // http(s) pages only
            if (url != null) ClientPrefs.setBrowserLastUrl(url);
            page.close();
            page = null;
        }
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------
    // Geometry
    // ------------------------------------------------------------------

    private double guiScale() {
        return minecraft != null ? minecraft.getWindow().getGuiScale() : 1.0;
    }

    private int viewportPxW() {
        BrowserLayout.Rect v = layout.viewport();
        return Math.max(1, BrowserLayout.toBrowserPx(v.x() + v.w(), v.x(), guiScale()));
    }

    private int viewportPxH() {
        BrowserLayout.Rect v = layout.viewport();
        return Math.max(1, BrowserLayout.toBrowserPx(v.y() + v.h(), v.y(), guiScale()));
    }

    // ------------------------------------------------------------------
    // Render
    // ------------------------------------------------------------------

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        ScreenTheme theme = theme();
        BrowserLayout.Rect bar = layout.toolbar();
        BrowserLayout.Rect vp = layout.viewport();
        Chrome.panel(graphics, bar.x() - 4, bar.y() - 4, bar.w() + 8, vp.y() + vp.h() - bar.y() + 8, theme);

        glyph(graphics, 0, mouseX, mouseY, true, "gui.linktablet.home");
        glyph(graphics, 1, mouseX, mouseY, page != null && page.canGoBack(), "gui.linktablet.tip.browser.back");
        glyph(graphics, 2, mouseX, mouseY, page != null && page.canGoForward(), "gui.linktablet.tip.browser.forward");
        glyph(graphics, 3, mouseX, mouseY, page != null, "gui.linktablet.tip.browser.reload");
        // the reserved right slot: show/hide wall pages (this player only)
        BrowserLayout.Rect eye = layout.rightSlot();
        boolean wallPages = ClientPrefs.browserWallPages();
        HeaderGlyphs.eye(graphics, eye.x(), eye.y(),
                eye.contains(mouseX, mouseY) ? theme.glyphHover : wallPages ? theme.accent : theme.textFaint, wallPages);
        ScreenTips.glyph(eye.x(), eye.y(), wallPages
                ? "gui.linktablet.tip.browser.wall_pages.on" : "gui.linktablet.tip.browser.wall_pages.off");
        addressBox.render(graphics, mouseX, mouseY, partialTick);
        BrowserLayout.Rect a = layout.address();
        ScreenTips.add(a.x(), a.y(), a.w(), a.h(), "gui.linktablet.tip.browser.address");

        graphics.fill(vp.x(), vp.y(), vp.x() + vp.w(), vp.y() + vp.h(), 0xFF000000);
        BrowserStatus status = BrowserEngines.get().status();
        ResourceLocation texture = page != null ? page.texture() : null;
        if (status == BrowserStatus.READY && texture != null) {
            int tw = page.widthPx(), th = page.heightPx();
            graphics.blit(texture, vp.x(), vp.y(), vp.w(), vp.h(), 0f, 0f, tw, th, tw, th);
        } else if (status == BrowserStatus.READY) {
            notice(graphics, theme, Component.translatable("gui.linktablet.browser.loading"), null);
        } else {
            Component hint = status == BrowserStatus.MISSING
                    ? Component.translatable("gui.linktablet.browser.needs_mcef.hint") : null;
            notice(graphics, theme, Component.translatable(status.noticeKey()), hint);
        }
        ScreenTips.draw(graphics, font, mouseX, mouseY);
    }

    private void glyph(GuiGraphics g, int slot, int mouseX, int mouseY, boolean enabled, String tip) {
        BrowserLayout.Rect r = layout.slot(slot);
        ScreenTheme theme = theme();
        int color = !enabled ? (theme.textFaint & 0x00FFFFFF) | 0x66000000
                : r.contains(mouseX, mouseY) ? theme.glyphHover : theme.textFaint;
        switch (slot) {
            case 0 -> HeaderGlyphs.home(g, r.x(), r.y(), color);
            case 1 -> HeaderGlyphs.back(g, r.x(), r.y(), color);
            case 2 -> HeaderGlyphs.forward(g, r.x(), r.y(), color);
            default -> HeaderGlyphs.reload(g, r.x(), r.y(), color);
        }
        ScreenTips.glyph(r.x(), r.y(), tip);
    }

    private void notice(GuiGraphics g, ScreenTheme theme, Component line, @Nullable Component hint) {
        BrowserLayout.Rect vp = layout.viewport();
        int cx = vp.x() + vp.w() / 2;
        int cy = vp.y() + vp.h() / 2 - (hint != null ? 9 : 4);
        g.drawCenteredString(font, line, cx, cy, 0xFFE0E0E0);
        if (hint != null) g.drawCenteredString(font, hint, cx, cy + 13, 0xFF9AA0A8);
    }

    // ------------------------------------------------------------------
    // Toolbar input
    // ------------------------------------------------------------------

    private boolean inPage(double mouseX, double mouseY) {
        return page != null && layout.viewport().contains(mouseX, mouseY);
    }

    private int pageX(double mouseX) {
        return BrowserLayout.toBrowserPx(mouseX, layout.viewport().x(), guiScale());
    }

    private int pageY(double mouseY) {
        return BrowserLayout.toBrowserPx(mouseY, layout.viewport().y(), guiScale());
    }

    private static int glfwMods() {
        return (hasShiftDown() ? GLFW.GLFW_MOD_SHIFT : 0)
                | (hasControlDown() ? GLFW.GLFW_MOD_CONTROL : 0)
                | (hasAltDown() ? GLFW.GLFW_MOD_ALT : 0);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (inPage(mouseX, mouseY)) {
            page.mouseMove(pageX(mouseX), pageY(mouseY));
            pointerInPage = true;
        } else if (pointerInPage) {
            // a page's cursor (hand, I-beam, cursor:none) must not follow
            // the player into the toolbar: restore the arrow once
            long window = minecraft.getWindow().getWindow();
            GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
            GLFW.glfwSetCursor(window, 0L);
            pointerInPage = false;
        }
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (page != null) page.mouseRelease(pageX(mouseX), pageY(mouseY), button);
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (inPage(mouseX, mouseY)) {
            page.mouseWheel(pageX(mouseX), pageY(mouseY), scrollY, glfwMods());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Standalone EditBox (no widget registration): vanilla's
        // mouseClicked repositions the cursor but never focuses — the
        // StoreScreen search-box shape
        if (addressBox.mouseClicked(mouseX, mouseY, button)) {
            addressBox.setFocused(true);
            return true;
        }
        if (addressBox.isFocused()) addressBox.setFocused(false);   // no commit
        if (inPage(mouseX, mouseY)) {
            page.focus(true);
            page.mousePress(pageX(mouseX), pageY(mouseY), button);
            return true;
        }
        if (button == 0) {
            if (layout.slot(0).contains(mouseX, mouseY)) {
                UISounds.tick(1.2F);
                ClientHooks.returnHome(view);
                return true;
            }
            if (page != null && layout.slot(1).contains(mouseX, mouseY)) {
                if (page.canGoBack()) { UISounds.tick(1.0F); page.back(); }
                return true;
            }
            if (page != null && layout.slot(2).contains(mouseX, mouseY)) {
                if (page.canGoForward()) { UISounds.tick(1.0F); page.forward(); }
                return true;
            }
            if (page != null && layout.slot(3).contains(mouseX, mouseY)) {
                UISounds.tick(1.0F);
                page.reload();
                return true;
            }
            if (layout.rightSlot().contains(mouseX, mouseY)) {
                ClientPrefs.setBrowserWallPages(!ClientPrefs.browserWallPages());
                UISounds.tick(ClientPrefs.browserWallPages() ? 1.5F : 1.0F);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) return super.keyPressed(keyCode, scanCode, modifiers); // ESC closes, never forwarded
        if (addressBox.isFocused()) {
            if (keyCode == 257 || keyCode == 335) {   // Enter / numpad Enter
                commitAddress();
                return true;
            }
            addressBox.keyPressed(keyCode, scanCode, modifiers);
            return true;   // typing never reaches vanilla keys
        }
        if (page != null) {
            // every key goes to the page — E, T, F3 never reach vanilla while typing in a page
            page.keyPress(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 || addressBox.isFocused()) return super.keyReleased(keyCode, scanCode, modifiers);
        if (page != null) {
            page.keyRelease(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (addressBox.isFocused()) return addressBox.charTyped(codePoint, modifiers);
        if (page != null) {
            if (codePoint != 0) page.charTyped(codePoint, modifiers);
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    private void commitAddress() {
        String url = BrowserUrls.normalize(addressBox.getValue());
        if (url == null) {
            UISounds.tick(0.7F);
            return;
        }
        addressBox.setFocused(false);
        if (page != null) {
            page.load(url);
            ClientPrefs.setBrowserLastUrl(url);
        }
    }

    @Override
    public void onClose() {
        UISounds.close();
        super.onClose();
    }
}
