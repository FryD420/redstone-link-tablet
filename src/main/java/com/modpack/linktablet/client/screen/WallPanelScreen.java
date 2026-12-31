package com.modpack.linktablet.client.screen;

import com.modpack.linktablet.block.TabletBlockEntity;
import com.modpack.linktablet.browser.BrowserLayout;
import com.modpack.linktablet.browser.BrowserPage;
import com.modpack.linktablet.browser.BrowserPlayback;
import com.modpack.linktablet.browser.BrowserUrls;
import com.modpack.linktablet.browser.BrowserViewport;
import com.modpack.linktablet.browser.PanelView;
import com.modpack.linktablet.browser.WallPagePolicy;
import com.modpack.linktablet.browser.WallSync;
import com.modpack.linktablet.client.ClientHooks;
import com.modpack.linktablet.client.ClientPrefs;
import com.modpack.linktablet.client.SignalView;
import com.modpack.linktablet.client.UISounds;
import com.modpack.linktablet.client.browser.WallBrowsers;
import com.modpack.linktablet.client.screen.chrome.Chrome;
import com.modpack.linktablet.client.screen.chrome.ChromeEditBox;
import com.modpack.linktablet.config.LinkTabletServerConfig;
import com.modpack.linktablet.network.ModNetworking;
import com.modpack.linktablet.theme.ScreenTheme;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * A browser wall's control panel (1.15.0) — where the wall is RUN: the
 * page, its zoom and its scroll, previewed exactly as the wall shows it.
 * Whoever may edit the wall (the {@code wallPages} server setting, then
 * the screen lock) gets the controls; everyone else gets a view-only
 * panel. The edit rights here are a client PREDICTION — the server
 * re-checks every payload ({@code ModNetworking.mayEditBrowserWall}).
 * While open, this wall stays live for the viewer.
 */
public class WallPanelScreen extends Screen {

    private static final int GLYPH = 12;

    private final SignalView view;
    private final BlockPos pos;
    private ChromeEditBox addressBox;
    private boolean pinned;

    // scroll/zoom the panel has asked for, shown until the wall syncs back
    private PanelView pendingView = PanelView.NONE;
    // seek bar drag preview (0..1), -1 when not dragging
    private double seekPreview = -1;
    private boolean viewDirty;
    private long ticks, lastViewSent = -100;

    public WallPanelScreen(SignalView view) {
        super(Component.translatable("program.linktablet.browser"));
        this.view = view;
        this.pos = view instanceof SignalView.Block block ? block.pos() : BlockPos.ZERO;
    }

    // ------------------------------------------------------------------
    // State
    // ------------------------------------------------------------------

    @Nullable
    private TabletBlockEntity controller() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getBlockEntity(pos) instanceof TabletBlockEntity be)) return null;
        return be.resolveController();
    }

    private BrowserPage page() {
        TabletBlockEntity c = controller();
        return c == null ? BrowserPage.EMPTY : c.getBrowserPage();
    }

    private boolean policyAllows() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        return player != null && WallPagePolicy.allowed(LinkTabletServerConfig.wallPages(),
                player.hasPermissions(2), mc.isLocalServer());
    }

    private static boolean holdingWrench() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && (player.getMainHandItem().is(Tags.Items.TOOLS_WRENCH)
                || player.getOffhandItem().is(Tags.Items.TOOLS_WRENCH));
    }

    private boolean lockedOut() {
        TabletBlockEntity c = controller();
        return c != null && c.isLocked() && !holdingWrench();
    }

    /** Client prediction of {@code mayEditBrowserWall}. */
    private boolean canEdit() {
        return policyAllows() && !lockedOut();
    }

    private ScreenTheme theme() {
        return view.theme();
    }

    // ------------------------------------------------------------------
    // Geometry
    // ------------------------------------------------------------------

    /** Always with the play row's space reserved, so a media report arriving
     * mid-edit never shifts the address box (the row fills in when a page
     * has media). */
    private int bodyHeight() {
        return BrowserLayout.panelBodyHeight(true);
    }

    private int playRowY() {
        return previewBox().y() + BrowserLayout.PREVIEW_H + BrowserLayout.VIEW_ROW
                + (BrowserLayout.PLAY_ROW - GLYPH) / 2;
    }

    private int playX() {
        return left() + 6;
    }

    private int seekX() {
        return left() + 24;
    }

    private int seekW() {
        return BrowserLayout.PANEL_W - 24 - 78;
    }

    private int seekY() {
        return playRowY() + 3;
    }

    private boolean overSeek(double mx, double my) {
        return mx >= seekX() - 2 && mx < seekX() + seekW() + 2 && my >= seekY() - 3 && my < seekY() + 9;
    }

    private double seekFraction(double mx) {
        return Math.max(0.0, Math.min(1.0, (mx - seekX()) / Math.max(1, seekW())));
    }

    private int left() {
        return (width - BrowserLayout.PANEL_W) / 2;
    }

    private int top() {
        return (height - bodyHeight()) / 2;
    }

    private int glyphY() {
        return top() + 8;
    }

    private int homeX() {
        return left() + 4;
    }

    private int eyeX() {
        return homeX() + GLYPH + 4;
    }

    private BrowserLayout.Rect addressWell() {
        return new BrowserLayout.Rect(left() + 6, top() + BrowserLayout.HEADER + 3, BrowserLayout.PANEL_W - 12, 20);
    }

    private BrowserLayout.Rect previewBox() {
        return new BrowserLayout.Rect(left() + 6, top() + BrowserLayout.HEADER + BrowserLayout.ADDRESS_ROW,
                BrowserLayout.PANEL_W - 12, BrowserLayout.PREVIEW_H);
    }

    private int viewRowY() {
        return previewBox().y() + BrowserLayout.PREVIEW_H + (BrowserLayout.VIEW_ROW - GLYPH) / 2;
    }

    private int zoomOutX() {
        return left() + BrowserLayout.PANEL_W / 2 - 34;
    }

    private int zoomInX() {
        return left() + BrowserLayout.PANEL_W / 2 + 22;
    }

    private static boolean over(double mx, double my, int x, int y) {
        return mx >= x && mx < x + GLYPH && my >= y && my < y + GLYPH;
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    @Override
    protected void init() {
        super.init();
        BrowserLayout.Rect a = addressWell();
        String text = addressBox != null ? addressBox.getValue() : page().url();
        addressBox = new ChromeEditBox(font, a.x() + 4, a.y() + 5, a.w() - 8, a.h() - 10,
                Component.translatable("gui.linktablet.tip.browser.address"));
        addressBox.setMaxLength(BrowserUrls.MAX_URL);
        addressBox.setHint(Component.translatable("gui.linktablet.browser.address.hint"));
        addressBox.setValue(text);
        if (!pinned) {
            WallBrowsers.pin(pos);
            pinned = true;
        }
    }

    @Override
    public void removed() {
        if (pinned) {
            WallBrowsers.unpin(pos);
            pinned = false;
        }
        super.removed();
    }

    @Override
    public void tick() {
        super.tick();
        ticks++;
        TabletBlockEntity c = controller();
        if (c == null) {
            onClose();   // the wall is gone
            return;
        }
        boolean editable = canEdit();
        addressBox.setEditable(editable);
        if (!editable && addressBox.isFocused()) addressBox.setFocused(false);
        if (!addressBox.isFocused()) {
            String url = c.getBrowserPage().url();
            if (!url.equals(addressBox.getValue())) addressBox.setValue(url);
        }
        // wheel scrolling: at most one view update per 4 ticks
        BrowserPage page = c.getBrowserPage();
        if (viewDirty && ticks - lastViewSent >= WallSync.SYNC_INTERVAL_TICKS) {
            sendView(page);
        }
        if (!viewDirty) {
            // drop what the wall caught up with; give up if the server said no
            pendingView = ticks - lastViewSent > 40 ? PanelView.NONE : pendingView.settled(page);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------
    // Render
    // ------------------------------------------------------------------

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        ScreenTheme theme = theme();
        TabletBlockEntity c = controller();
        int left = left(), top = top();
        boolean editable = canEdit();

        Chrome.panel(graphics, left - 6, top - 2, BrowserLayout.PANEL_W + 12, bodyHeight() + 4, theme);
        Component title = getTitle();
        int titleW = font.width(title);
        Chrome.plaque(graphics, width / 2 - titleW / 2 - 6, top + 2, titleW + 12, 18, theme.rowBg);
        graphics.drawString(font, title, width / 2 - titleW / 2, top + 7, theme.textPrimary, theme.textShadow);

        if (editable) {
            HeaderGlyphs.home(graphics, homeX(), glyphY(), over(mouseX, mouseY, homeX(), glyphY())
                    ? theme.glyphHover : theme.textFaint);
            ScreenTips.glyph(homeX(), glyphY(), "gui.linktablet.home");
        }
        boolean wallPages = ClientPrefs.browserWallPages();
        int eyeX = editable ? eyeX() : homeX();
        HeaderGlyphs.eye(graphics, eyeX, glyphY(), over(mouseX, mouseY, eyeX, glyphY())
                ? theme.glyphHover : wallPages ? theme.accent : theme.textFaint, wallPages);
        ScreenTips.glyph(eyeX, glyphY(), wallPages
                ? "gui.linktablet.tip.browser.wall_pages.on" : "gui.linktablet.tip.browser.wall_pages.off");
        if (!editable) {
            Component badge = Component.translatable("gui.linktablet.browser.view_only");
            int bw = font.width(badge) + 8;
            int bx = left + BrowserLayout.PANEL_W - 4 - bw;
            Chrome.plaque(graphics, bx, glyphY() - 2, bw, 16, theme.rowBg);
            graphics.drawString(font, badge, bx + 4, glyphY() + 2, theme.textMuted, theme.textShadow);
            ScreenTips.add(bx, glyphY() - 2, bw, 16, policyAllows()
                    ? "gui.linktablet.tip.browser.view_only.locked" : "gui.linktablet.tip.browser.view_only.admins");
        }
        Chrome.railH(graphics, left - 4, top + BrowserLayout.HEADER - 8, BrowserLayout.PANEL_W + 8, theme.bodyOuter);

        addressBox.render(graphics, mouseX, mouseY, partialTick);
        BrowserLayout.Rect a = addressWell();
        ScreenTips.add(a.x(), a.y(), a.w(), a.h(), "gui.linktablet.tip.browser.address");

        renderPreview(graphics, theme, c);

        BrowserPage page = c == null ? BrowserPage.EMPTY : c.getBrowserPage();
        String zoom = (page.isEmpty() ? page.zoomPercent() : pendingView.target(page).zoomPercent()) + "%";
        graphics.drawCenteredString(font, zoom, left + BrowserLayout.PANEL_W / 2, viewRowY() + 2, theme.textPrimary);
        if (editable && !page.isEmpty()) {
            HeaderGlyphs.zoomOut(graphics, zoomOutX(), viewRowY(), over(mouseX, mouseY, zoomOutX(), viewRowY())
                    ? theme.glyphHover : theme.textFaint);
            ScreenTips.glyph(zoomOutX(), viewRowY(), "gui.linktablet.tip.browser.zoom_out");
            HeaderGlyphs.zoomIn(graphics, zoomInX(), viewRowY(), over(mouseX, mouseY, zoomInX(), viewRowY())
                    ? theme.glyphHover : theme.textFaint);
            ScreenTips.glyph(zoomInX(), viewRowY(), "gui.linktablet.tip.browser.zoom_in");
        }
        if (c != null && !page.isEmpty()) renderPlayRow(graphics, theme, c, editable, mouseX, mouseY);
        ScreenTips.draw(graphics, font, mouseX, mouseY);
    }

    /** Watch together: play/pause, the seek bar, the time — controls only for those who may edit. */
    private void renderPlayRow(GuiGraphics g, ScreenTheme theme, TabletBlockEntity c, boolean editable,
                               int mouseX, int mouseY) {
        WallSync.MediaInfo media = WallBrowsers.media(pos);
        if (!media.hasMedia()) return;
        BrowserPlayback pb = c.getBrowserPlayback();
        long posMs = pb.positionAt(Util.getMillis());
        int glyphColor = !editable ? theme.textMuted
                : over(mouseX, mouseY, playX(), playRowY()) ? theme.glyphHover : theme.textFaint;
        if (pb.playing()) {
            HeaderGlyphs.pause(g, playX(), playRowY(), glyphColor);
        } else {
            HeaderGlyphs.play(g, playX(), playRowY(), glyphColor);
        }
        if (editable) {
            ScreenTips.glyph(playX(), playRowY(), pb.playing()
                    ? "gui.linktablet.tip.browser.pause" : "gui.linktablet.tip.browser.play");
        }
        boolean live = media.durationS() <= 0;
        if (!live) {
            double fraction = seekPreview >= 0 ? seekPreview
                    : Math.max(0.0, Math.min(1.0, posMs / 1000.0 / media.durationS()));
            int fillW = (int) Math.round(fraction * seekW());
            Chrome.sliderTrack(g, seekX(), seekY(), seekW(), theme.bodyOuter);
            Chrome.sliderFill(g, seekX(), seekY(), seekW(), seekX(), fillW, theme.accent);
            if (editable) {
                Chrome.sliderKnob(g, seekX() + fillW - 4, seekY() - 3, theme.textPrimary);
                ScreenTips.add(seekX(), seekY() - 3, seekW(), 12, "gui.linktablet.tip.browser.seek");
            }
            if (seekPreview >= 0) posMs = Math.round(seekPreview * media.durationS() * 1000);
        }
        String time = live
                ? BrowserLayout.clock(posMs) + " / " + Component.translatable("gui.linktablet.browser.live").getString()
                : BrowserLayout.timeLabel(posMs, media.durationS());
        int right = left() + BrowserLayout.PANEL_W - 6;
        g.drawString(font, time, right - font.width(time), playRowY() + 2, theme.textPrimary, theme.textShadow);
    }

    private void sendPlayback(byte action, long positionMs) {
        PacketDistributor.sendToServer(new ModNetworking.BrowserPlaybackPayload(view.target(), action, positionMs));
    }

    private void renderPreview(GuiGraphics g, ScreenTheme theme, @Nullable TabletBlockEntity c) {
        BrowserLayout.Rect box = previewBox();
        g.fill(box.x(), box.y(), box.x() + box.w(), box.y() + box.h(), 0xFF000000);
        if (c == null) return;
        WallBrowsers.WallFrame frame = WallBrowsers.frame(c);
        BrowserViewport vp = BrowserViewport.forSurface(c.getSurfaceW(), c.getSurfaceH(), c.effectiveRotation());
        if ((frame.state() == WallBrowsers.WallFrame.State.LIVE || frame.state() == WallBrowsers.WallFrame.State.FROZEN)
                && frame.texture() != null) {
            BrowserLayout.Rect r = BrowserLayout.fitPreview(box.w(), box.h(), vp.width(), vp.height());
            g.blit(frame.texture(), box.x() + r.x(), box.y() + r.y(), r.w(), r.h(),
                    0f, 0f, vp.width(), vp.height(), vp.width(), vp.height());
            if (canEdit()) ScreenTips.add(box.x() + r.x(), box.y() + r.y(), r.w(), r.h(), "gui.linktablet.tip.browser.preview");
            return;
        }
        Component line;
        Component hint = null;
        switch (frame.state()) {
            case HIDDEN -> line = Component.translatable("gui.linktablet.browser.hidden");
            case NO_PAGE -> line = Component.translatable("gui.linktablet.browser.no_page");
            case MISSING -> {
                line = Component.translatable("gui.linktablet.browser.needs_mcef");
                hint = Component.translatable("gui.linktablet.browser.needs_mcef.hint");
            }
            case STARTING -> line = Component.translatable("gui.linktablet.browser.starting");
            case FAILED -> line = Component.translatable("gui.linktablet.browser.failed");
            case ASLEEP -> {
                line = Component.literal(frame.host());
                hint = Component.translatable("gui.linktablet.browser.asleep");
            }
            default -> line = Component.translatable("gui.linktablet.browser.loading");
        }
        int cx = box.x() + box.w() / 2;
        int cy = box.y() + box.h() / 2 - (hint != null ? 9 : 4);
        g.drawCenteredString(font, line, cx, cy, 0xFFE0E0E0);
        if (hint != null) g.drawCenteredString(font, hint, cx, cy + 13, 0xFF9AA0A8);
    }

    // ------------------------------------------------------------------
    // Input
    // ------------------------------------------------------------------

    /** Sends the pending view laid over the synced page — never a mix of stale and new values. */
    private void sendView(BrowserPage synced) {
        BrowserPage t = pendingView.target(synced);
        PacketDistributor.sendToServer(new ModNetworking.SetBrowserViewPayload(view.target(),
                t.zoomPercent(), t.scrollX(), t.scrollY()));
        lastViewSent = ticks;
        viewDirty = false;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (canEdit() && addressBox.mouseClicked(mouseX, mouseY, button)) {
            addressBox.setFocused(true);
            return true;
        }
        if (addressBox.isFocused()) addressBox.setFocused(false);
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        boolean editable = canEdit();
        if (editable && over(mouseX, mouseY, homeX(), glyphY())) {
            UISounds.tick(1.2F);
            ClientHooks.returnHome(view);
            return true;
        }
        int eyeX = editable ? eyeX() : homeX();
        if (over(mouseX, mouseY, eyeX, glyphY())) {
            ClientPrefs.setBrowserWallPages(!ClientPrefs.browserWallPages());
            UISounds.tick(ClientPrefs.browserWallPages() ? 1.5F : 1.0F);
            return true;
        }
        BrowserPage page = page();
        if (editable && !page.isEmpty() && WallBrowsers.media(pos).hasMedia()) {
            TabletBlockEntity c = controller();
            if (c != null && over(mouseX, mouseY, playX(), playRowY())) {
                BrowserPlayback pb = c.getBrowserPlayback();
                boolean playing = pb.playing();
                UISounds.tick(playing ? 1.0F : 1.4F);
                if (!playing && BrowserLayout.playRestarts(pb.positionAt(Util.getMillis()),
                        WallBrowsers.media(pos).durationS())) {
                    // a finished video starts over, like any player
                    sendPlayback(ModNetworking.BrowserPlaybackPayload.SEEK, 0);
                }
                sendPlayback(playing ? ModNetworking.BrowserPlaybackPayload.PAUSE
                        : ModNetworking.BrowserPlaybackPayload.PLAY, 0);
                return true;
            }
            if (WallBrowsers.media(pos).durationS() > 0 && overSeek(mouseX, mouseY)) {
                seekPreview = seekFraction(mouseX);
                return true;
            }
        }
        if (editable && !page.isEmpty()) {
            if (over(mouseX, mouseY, zoomOutX(), viewRowY()) || over(mouseX, mouseY, zoomInX(), viewRowY())) {
                int dir = over(mouseX, mouseY, zoomInX(), viewRowY()) ? 1 : -1;
                int shown = pendingView.target(page).zoomPercent();
                PanelView next = pendingView.zoomed(dir, page);
                if (next.target(page).zoomPercent() != shown) {
                    UISounds.tick(dir > 0 ? 1.3F : 1.1F);
                    pendingView = next;
                    sendView(page);
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (seekPreview >= 0) {
            seekPreview = seekFraction(mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (seekPreview >= 0) {
            WallSync.MediaInfo media = WallBrowsers.media(pos);
            if (canEdit() && media.durationS() > 0) {
                UISounds.tick(1.2F);
                sendPlayback(ModNetworking.BrowserPlaybackPayload.SEEK,
                        Math.round(seekFraction(mouseX) * media.durationS() * 1000));
            }
            seekPreview = -1;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        BrowserPage page = page();
        if (!canEdit() || page.isEmpty() || !previewBox().contains(mouseX, mouseY) || scrollY == 0) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        WallSync.MediaInfo media = WallBrowsers.media(pos);
        int step = (int) Math.round(-scrollY * BrowserLayout.SCROLL_STEP_PX);
        pendingView = hasShiftDown()
                ? pendingView.scrolled(step, 0, media.maxScrollX(), media.maxScrollY(), page)
                : pendingView.scrolled(0, step, media.maxScrollX(), media.maxScrollY(), page);
        viewDirty = true;
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) return super.keyPressed(keyCode, scanCode, modifiers);
        if (addressBox.isFocused()) {
            if (keyCode == 257 || keyCode == 335) {
                commitAddress();
                return true;
            }
            addressBox.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (addressBox.isFocused()) return addressBox.charTyped(codePoint, modifiers);
        return super.charTyped(codePoint, modifiers);
    }

    private void commitAddress() {
        if (!canEdit()) return;
        String raw = addressBox.getValue().trim();
        String url = raw.isEmpty() ? "" : BrowserUrls.normalize(raw);
        if (url == null) {
            UISounds.tick(0.7F);
            return;
        }
        addressBox.setFocused(false);
        UISounds.tick(1.2F);
        PacketDistributor.sendToServer(new ModNetworking.SetBrowserPagePayload(view.target(), url));
    }

    @Override
    public void onClose() {
        UISounds.close();
        super.onClose();
    }
}
