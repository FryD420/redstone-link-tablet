package com.modpack.linktablet.client.browser;

import com.modpack.linktablet.LinkTabletMod;
import com.modpack.linktablet.block.SurfaceRules;
import com.modpack.linktablet.block.TabletBlockEntity;
import com.modpack.linktablet.browser.BrowserPage;
import com.modpack.linktablet.browser.BrowserPlayback;
import com.modpack.linktablet.browser.WallAudioMix;
import com.modpack.linktablet.browser.WallSync;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Drives every live wall page (1.15.0): every
 * {@link WallSync#SYNC_INTERVAL_TICKS} ticks it hands the page agent the
 * wall's synced state: scroll, the video timeline, and this viewer's sound
 * mix ({@link WallAudioMix}, computed from where they stand). The
 * agent is read ONCE from the mod's own classpath — never through the
 * resource manager, so no resource pack (server-pushed ones included) can
 * swap the script that runs inside every viewer's wall pages.
 */
@EventBusSubscriber(modid = LinkTabletMod.MOD_ID, value = Dist.CLIENT)
public final class WallSyncDriver {

    private static final String AGENT_PATH = "/assets/linktablet/browser/agent.js";
    private static final String AGENT = loadAgent();
    private static long tick;

    private WallSyncDriver() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (++tick % WallSync.SYNC_INTERVAL_TICKS != 0 || AGENT.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        // sound mix inputs: the game's own listener (the camera), its right
        // vector, the Master and Jukebox/Note Blocks sliders, the pause menu
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 ear = camera.getPosition();
        Vector3f left = camera.getLeftVector();
        Vec3 right = new Vec3(-left.x(), -left.y(), -left.z());
        float master = mc.options.getSoundSourceVolume(SoundSource.MASTER);
        float records = mc.options.getSoundSourceVolume(SoundSource.RECORDS);
        boolean paused = mc.isPaused();
        long now = Util.getMillis();
        WallBrowsers.liveViews().forEach((pos, view) -> {
            if (!view.ready()) return;
            if (!(mc.level.getBlockEntity(pos) instanceof TabletBlockEntity be)) return;
            BrowserPage page = be.getBrowserPage();
            if (page.isEmpty()) return;
            Vec3[] box = WallBrowsers.worldBox(mc.level, be);
            Vec3 nearest = SurfaceRules.nearestPoint(ear, box[0], box[1]);
            double distance = nearest.distanceTo(ear);
            double rightDot = distance > 1e-6 ? nearest.subtract(ear).normalize().dot(right) : 0.0;
            WallAudioMix.Mix mix = WallAudioMix.mix(distance, rightDot, master, records, paused,
                    WallAudioMix.PAN_ENABLED);
            BrowserPlayback pb = be.getBrowserPlayback();
            WallSync.MediaTarget media = new WallSync.MediaTarget(pb.playing(), WallSync.expectedSeconds(pb, now));
            WallSync.SyncState state = new WallSync.SyncState(page.scrollX(), page.scrollY(), mix.gain(), mix.pan(), media);
            view.runScript(WallSync.script(AGENT, state.toJson()));
        });
    }

    private static String loadAgent() {
        try (InputStream in = WallSyncDriver.class.getResourceAsStream(AGENT_PATH)) {
            if (in == null) throw new IOException("missing " + AGENT_PATH);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LoggerFactory.getLogger("linktablet-browser").warn("Wall page agent unavailable — walls won't sync", e);
            return "";
        }
    }
}
