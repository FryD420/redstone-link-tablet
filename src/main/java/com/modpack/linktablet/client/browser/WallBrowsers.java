package com.modpack.linktablet.client.browser;

import com.modpack.linktablet.LinkTabletMod;
import com.modpack.linktablet.Program;
import com.modpack.linktablet.block.SurfaceRules;
import com.modpack.linktablet.block.TabletBlockEntity;
import com.modpack.linktablet.block.TabletScreenMath;
import com.modpack.linktablet.browser.BrowserPage;
import com.modpack.linktablet.browser.BrowserUrls;
import com.modpack.linktablet.browser.BrowserViewport;
import com.modpack.linktablet.browser.LiveBudget;
import com.modpack.linktablet.browser.WallSync;
import com.modpack.linktablet.client.ClientPrefs;
import com.modpack.linktablet.compat.SableCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Browser-wall lifecycle on this viewer's client (1.15.0): which walls run
 * a live browser ({@link LiveBudget}: 4 nearest within 48 blocks, frozen
 * past 52, the open panel's wall always live), freezing to a half-size
 * snapshot, releasing walls nobody has seen for 100 ticks, and the
 * per-player hide switch. Every browser it opens is closed again — on
 * freeze, expiry, hide, page removal, or logout. No MCEF types.
 */
@EventBusSubscriber(modid = LinkTabletMod.MOD_ID, value = Dist.CLIENT)
public final class WallBrowsers {

    /** What a wall face (and its control panel) shows right now. */
    public record WallFrame(State state, @Nullable ResourceLocation texture, String host) {
        public enum State { HIDDEN, NO_PAGE, MISSING, STARTING, FAILED, LOADING, LIVE, FROZEN, ASLEEP }

        static WallFrame of(State state) {
            return new WallFrame(state, null, "");
        }
    }

    /** Spike S6 passed: a frozen wall keeps a half-size still of its last frame. */
    public static final boolean FREEZE_SNAPSHOT = true;

    private static final long NO_PIN = Long.MIN_VALUE;

    private static final class Wall {
        final long key;
        @Nullable
        PageView view;
        String loadedTarget = "";
        int zoom = -1;
        int vpW, vpH;
        @Nullable
        ResourceLocation snapshot;
        long snapshotSeq;
        boolean wasLive;
        long lastCandidate;
        /** Tick of the last "YouTube moved on, go back" reload (watch-page guard). */
        long lastGuardReload = -1000;
        /** The page agent's last report (Task 9); NONE while no live page. */
        WallSync.MediaInfo media = WallSync.MediaInfo.NONE;

        Wall(long key) {
            this.key = key;
        }
    }

    private static final Map<Long, Wall> WALLS = new HashMap<>();
    /** Controller key → client tick the renderer last drew its face. */
    private static final Map<Long, Long> TOUCHED = new HashMap<>();
    private static long pinned = NO_PIN;
    private static long tick;
    private static long snapshotCounter;

    private WallBrowsers() {}

    // ------------------------------------------------------------------
    // Queries (renderer, panel, sync driver)
    // ------------------------------------------------------------------

    /** The renderer's and the panel's view of a wall; also marks it seen. */
    public static WallFrame frame(TabletBlockEntity controller) {
        long key = controller.getBlockPos().asLong();
        TOUCHED.put(key, tick);
        if (!ClientPrefs.browserWallPages()) return WallFrame.of(WallFrame.State.HIDDEN);
        BrowserPage page = controller.getBrowserPage();
        if (page.isEmpty()) return WallFrame.of(WallFrame.State.NO_PAGE);
        switch (BrowserEngines.get().status()) {
            case MISSING -> { return WallFrame.of(WallFrame.State.MISSING); }
            case STARTING -> { return WallFrame.of(WallFrame.State.STARTING); }
            case FAILED -> { return WallFrame.of(WallFrame.State.FAILED); }
            default -> { }
        }
        String host = hostOf(page.url());
        Wall w = WALLS.get(key);
        if (w != null && w.view != null) {
            ResourceLocation texture = w.view.texture();
            if (texture != null) return new WallFrame(WallFrame.State.LIVE, texture, host);
            if (w.snapshot != null) return new WallFrame(WallFrame.State.FROZEN, w.snapshot, host);
            return new WallFrame(WallFrame.State.LOADING, null, host);
        }
        if (w != null && w.snapshot != null) return new WallFrame(WallFrame.State.FROZEN, w.snapshot, host);
        return new WallFrame(WallFrame.State.ASLEEP, null, host);
    }

    /** The wall whose control panel is open stays live. */
    public static void pin(BlockPos controller) {
        pinned = controller.asLong();
    }

    public static void unpin(BlockPos controller) {
        if (pinned == controller.asLong()) pinned = NO_PIN;
    }

    @Nullable
    public static PageView live(BlockPos controller) {
        Wall w = WALLS.get(controller.asLong());
        return w == null ? null : w.view;
    }

    /** The wall page's last report (media + max scroll), NONE when there is none. */
    public static WallSync.MediaInfo media(BlockPos controller) {
        Wall w = WALLS.get(controller.asLong());
        return w == null ? WallSync.MediaInfo.NONE : w.media;
    }

    public static Map<BlockPos, PageView> liveViews() {
        Map<BlockPos, PageView> out = new HashMap<>();
        for (Wall w : WALLS.values()) {
            if (w.view != null) out.put(BlockPos.of(w.key), w.view);
        }
        return out;
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        tick++;
        if (mc.level == null || mc.player == null) {
            if (!WALLS.isEmpty()) releaseAll();
            TOUCHED.clear();
            return;
        }
        if (!ClientPrefs.browserWallPages()) {
            // hide switch: no wall browsers, no snapshots, no sound
            if (!WALLS.isEmpty()) releaseAll();
            return;
        }
        if (BrowserEngines.get().status() == BrowserStatus.FAILED) {
            // the engine turned itself off (MCEF failed, or no longer
            // matches this mod): close every wall browser it left behind
            if (!WALLS.isEmpty()) releaseAll();
            return;
        }
        if (tick % LiveBudget.REEVALUATE_TICKS == 0) reevaluate(mc.level, mc.player.getEyePosition());
        follow(mc.level);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        releaseAll();
        TOUCHED.clear();
        pinned = NO_PIN;
    }

    private static boolean isPageWall(TabletBlockEntity be) {
        return !be.isSurfacePart() && be.currentProgram() == Program.BROWSER && !be.getBrowserPage().isEmpty();
    }

    private static void reevaluate(ClientLevel level, Vec3 eye) {
        // 1. Scan loaded chunks around the player: walls BEHIND the player
        //    (frustum-culled, so never rendered) still count
        Map<Long, TabletBlockEntity> found = new HashMap<>();
        int radius = (int) Math.ceil(LiveBudget.FREEZE_RANGE / 16.0) + 1;
        int pcx = Mth.floor(eye.x) >> 4, pcz = Mth.floor(eye.z) >> 4;
        for (int cx = pcx - radius; cx <= pcx + radius; cx++) {
            for (int cz = pcz - radius; cz <= pcz + radius; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, false);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof TabletBlockEntity tablet && isPageWall(tablet)) {
                        found.put(tablet.getBlockPos().asLong(), tablet);
                    }
                }
            }
        }
        // 2. Plus walls the renderer drew recently (Sable plots the scan
        //    can't see), plus the pinned wall
        TOUCHED.values().removeIf(at -> tick - at > LiveBudget.EXPIRE_TICKS);
        Set<Long> keys = new HashSet<>(LiveBudget.candidates(found.keySet(), TOUCHED, tick));
        if (pinned != NO_PIN) keys.add(pinned);

        List<LiveBudget.Candidate> candidates = new ArrayList<>();
        Map<Long, TabletBlockEntity> walls = new HashMap<>();
        for (long key : keys) {
            TabletBlockEntity be = found.get(key);
            if (be == null) {
                BlockPos pos = BlockPos.of(key);
                if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof TabletBlockEntity t && isPageWall(t)) {
                    be = t;
                }
            }
            if (be == null) continue;
            Wall w = WALLS.get(key);
            candidates.add(new LiveBudget.Candidate(key, distance(level, be, eye), w != null && w.wasLive));
            walls.put(key, be);
        }

        // 3. Apply the budget: freeze EVERY open browser outside the live
        //    set first (a wall left behind by a teleport is no candidate
        //    any more, but its browser is still open), then open the rest
        Set<Long> live = LiveBudget.select(candidates, pinned);
        Set<Long> withViews = new HashSet<>();
        for (Wall w : WALLS.values()) {
            if (w.view != null) withViews.add(w.key);
        }
        for (long key : LiveBudget.toFreeze(withViews, live)) {
            Wall w = WALLS.get(key);
            freeze(w);
            w.wasLive = false;
        }
        boolean engineReady = BrowserEngines.get().status() == BrowserStatus.READY;
        for (LiveBudget.Candidate c : candidates) {
            Wall w = WALLS.computeIfAbsent(c.key(), Wall::new);
            w.lastCandidate = tick;
            boolean isLive = live.contains(c.key());
            if (isLive && w.view == null && engineReady) open(w, walls.get(c.key()));
            w.wasLive = isLive;
        }

        // 4. Release walls nobody has scanned or seen for a while
        WALLS.values().removeIf(w -> {
            if (tick - w.lastCandidate <= LiveBudget.EXPIRE_TICKS) return false;
            release(w);
            return true;
        });
    }

    /** The wall's member-centre box (controller and far corner) placed in world space, Sable-aware. Shared with the sound mix. */
    static Vec3[] worldBox(ClientLevel level, TabletBlockEntity be) {
        BlockPos pos = be.getBlockPos();
        Vec3 first = Vec3.atCenterOf(pos);
        Vec3 last = first;
        if (be.isSurfaceController()) {
            BlockState state = be.getBlockState();
            BlockPos far = pos.relative(TabletScreenMath.screenRight(state), be.getSurfaceW() - 1)
                    .relative(TabletScreenMath.screenDown(state), be.getSurfaceH() - 1);
            last = Vec3.atCenterOf(far);
        }
        return new Vec3[]{SableCompat.toWorldPoint(level, pos, first), SableCompat.toWorldPoint(level, pos, last)};
    }

    /** Eye → nearest point of the wall's world-space member-centre box. */
    private static double distance(ClientLevel level, TabletBlockEntity be, Vec3 eye) {
        Vec3[] box = worldBox(level, be);
        return SurfaceRules.nearestPoint(eye, box[0], box[1]).distanceTo(eye);
    }

    private static BrowserViewport viewportOf(TabletBlockEntity be) {
        return BrowserViewport.forSurface(be.getSurfaceW(), be.getSurfaceH(), be.effectiveRotation());
    }

    private static void open(Wall w, TabletBlockEntity be) {
        if (!ClientPrefs.browserWallPages()) return;
        BrowserPage page = be.getBrowserPage();
        BrowserViewport vp = viewportOf(be);
        String target = BrowserUrls.wallTarget(page.url());
        PageView view = BrowserEngines.get().open(target, vp.width(), vp.height(), PageView.Kind.WALL);
        if (view == null) return;
        view.zoomPercent(page.zoomPercent());
        view.onConsole(body -> {
            WallSync.MediaInfo info = WallSync.parseReport(body);
            if (info != null) w.media = info;
        });
        w.view = view;
        w.loadedTarget = target;
        w.zoom = page.zoomPercent();
        w.vpW = vp.width();
        w.vpH = vp.height();
    }

    /** Follow the controller's synced state on every live wall: page, zoom, size. */
    private static void follow(ClientLevel level) {
        for (Wall w : WALLS.values()) {
            if (w.view == null) continue;
            BlockPos pos = BlockPos.of(w.key);
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof TabletBlockEntity be) || !isPageWall(be)) {
                // page cleared, program switched, wall broken: nothing to keep
                closeView(w);
                releaseSnapshot(w);
                continue;
            }
            BrowserPage page = be.getBrowserPage();
            String target = BrowserUrls.wallTarget(page.url());
            if (!target.equals(w.loadedTarget)) {
                w.view.load(target);
                w.loadedTarget = target;
            } else if (BrowserUrls.leftTargetVideo(target, w.view.url()) && tick - w.lastGuardReload > 40) {
                // YouTube auto-advanced to another video: back to the one
                // the controller picked (sync then seeks to the timeline)
                w.lastGuardReload = tick;
                w.view.load(target);
            }
            if (page.zoomPercent() != w.zoom) {
                w.view.zoomPercent(page.zoomPercent());
                w.zoom = page.zoomPercent();
            }
            BrowserViewport vp = viewportOf(be);
            if (vp.width() != w.vpW || vp.height() != w.vpH) {
                w.view.resize(vp.width(), vp.height());
                w.vpW = vp.width();
                w.vpH = vp.height();
            }
            // live again: the stale still has served its purpose
            if (w.snapshot != null && w.view.ready()) releaseSnapshot(w);
        }
    }

    private static void freeze(Wall w) {
        if (w.view == null) return;
        if (FREEZE_SNAPSHOT && w.view.ready()) {
            ResourceLocation still = w.view.snapshot();
            if (still != null) {
                releaseSnapshot(w);
                w.snapshot = still;
                w.snapshotSeq = ++snapshotCounter;
                capSnapshots();
            }
        }
        closeView(w);
    }

    /** Keep at most {@link LiveBudget#MAX_FROZEN} stills; the oldest go first. */
    private static void capSnapshots() {
        List<Wall> frozen = new ArrayList<>();
        for (Wall w : WALLS.values()) {
            if (w.snapshot != null) frozen.add(w);
        }
        frozen.sort((a, b) -> Long.compare(a.snapshotSeq, b.snapshotSeq));
        for (int i = 0; i < frozen.size() - LiveBudget.MAX_FROZEN; i++) releaseSnapshot(frozen.get(i));
    }

    private static void closeView(Wall w) {
        if (w.view != null) {
            w.view.close();
            w.view = null;
        }
        w.media = WallSync.MediaInfo.NONE;
    }

    private static void releaseSnapshot(Wall w) {
        if (w.snapshot != null) {
            BrowserTextures.release(w.snapshot);
            w.snapshot = null;
        }
    }

    private static void release(Wall w) {
        closeView(w);
        releaseSnapshot(w);
    }

    private static void releaseAll() {
        for (Wall w : WALLS.values()) release(w);
        WALLS.clear();
    }

    private static String hostOf(String url) {
        try {
            String host = URI.create(url).getHost();
            return host == null ? "" : host;
        } catch (IllegalArgumentException e) {
            return "";
        }
    }
}
