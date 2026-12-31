package com.modpack.linktablet.browser;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class WallSyncTest {

    @Test
    void stateJsonIsCompactAndOrdered() {
        assertEquals("{\"sx\":0,\"sy\":240,\"gain\":1.0,\"pan\":0.0}", new WallSync.SyncState(0, 240, 1.0, 0.0, null).toJson());
    }

    @Test
    void stateCarriesTheMediaTarget() {
        assertEquals("{\"sx\":0,\"sy\":0,\"gain\":1.0,\"pan\":0.0,\"media\":{\"playing\":true,\"pos\":12.5}}",
                new WallSync.SyncState(0, 0, 1.0, 0.0, new WallSync.MediaTarget(true, 12.5)).toJson());
    }

    @Test
    void noMediaTargetOmitsTheKey() {
        assertEquals("{\"sx\":0,\"sy\":0,\"gain\":1.0,\"pan\":0.0}", new WallSync.SyncState(0, 0, 1.0, 0.0, null).toJson());
    }

    @Test
    void expectedSecondsFromPlayback() {
        assertEquals(33.0, WallSync.expectedSeconds(new BrowserPlayback(true, 30_000, 1000), 4000), 1e-9);
    }

    // Review fix 2: the main frame installs the sound guard (G) before the
    // agent (A); the agent's sync hands the mix to the guard
    @Test
    void scriptInstallsGuardAndAgentOnceThenSyncs() {
        assertEquals("(function(){if(!window.__linktabletGuard){G}if(!window.__linktablet){A}window.__linktablet.sync({});})();",
                WallSync.script("G", "A", "{}"));
    }

    // Review fix 2: every OTHER frame (iframes, cross-site ones included)
    // gets the guard, installed once, and this viewer's mix
    @Test
    void frameScriptInstallsTheGuardOnceThenMixes() {
        assertEquals("(function(){if(!window.__linktabletGuard){G}window.__linktabletGuard.mix(0.5,-0.8);})();",
                WallSync.frameScript("G", 0.5, -0.8));
        assertEquals("(function(){if(!window.__linktabletGuard){G}window.__linktabletGuard.mix(0.123,0.0);})();",
                WallSync.frameScript("G", 0.12345, 0.0));
    }

    @Test
    void parseReportReadsFields() {
        assertEquals(new WallSync.MediaInfo(true, 19.0, 3.5, false, 0, 1200),
                WallSync.parseReport("{\"m\":true,\"d\":19.0,\"c\":3.5,\"p\":false,\"sx\":0,\"sy\":1200}"));
    }

    @Test
    void parseReportToleratesGarbage() {
        assertNull(WallSync.parseReport("not json"));
        assertEquals(WallSync.MediaInfo.NONE, WallSync.parseReport("{}"));
    }
}
