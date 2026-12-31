package com.modpack.linktablet.client.browser;

import com.modpack.linktablet.LinkTabletMod;
import com.modpack.linktablet.block.TabletBlockEntity;
import com.modpack.linktablet.browser.BrowserPage;
import com.modpack.linktablet.browser.BrowserPlayback;
import com.modpack.linktablet.browser.WallSync;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Drives every live wall page (1.15.0): every
 * {@link WallSync#SYNC_INTERVAL_TICKS} ticks it hands the page agent the
 * wall's synced state (scroll now; media and sound in later steps). The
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
        WallBrowsers.liveViews().forEach((pos, view) -> {
            if (!view.ready()) return;
            if (!(mc.level.getBlockEntity(pos) instanceof TabletBlockEntity be)) return;
            BrowserPage page = be.getBrowserPage();
            if (page.isEmpty()) return;
            BrowserPlayback pb = be.getBrowserPlayback();
            WallSync.MediaTarget media = new WallSync.MediaTarget(pb.playing(),
                    WallSync.expectedSeconds(pb, Util.getMillis()));
            WallSync.SyncState state = new WallSync.SyncState(page.scrollX(), page.scrollY(), true, media);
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
