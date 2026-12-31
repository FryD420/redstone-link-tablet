package com.modpack.linktablet.browser;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class WallSyncTest {

    @Test
    void stateJsonIsCompactAndOrdered() {
        assertEquals("{\"sx\":0,\"sy\":240,\"muted\":true}", new WallSync.SyncState(0, 240, true, null).toJson());
    }

    @Test
    void stateCarriesTheMediaTarget() {
        assertEquals("{\"sx\":0,\"sy\":0,\"muted\":true,\"media\":{\"playing\":true,\"pos\":12.5}}",
                new WallSync.SyncState(0, 0, true, new WallSync.MediaTarget(true, 12.5)).toJson());
    }

    @Test
    void noMediaTargetOmitsTheKey() {
        assertEquals("{\"sx\":0,\"sy\":0,\"muted\":true}", new WallSync.SyncState(0, 0, true, null).toJson());
    }

    @Test
    void expectedSecondsFromPlayback() {
        assertEquals(33.0, WallSync.expectedSeconds(new BrowserPlayback(true, 30_000, 1000), 4000), 1e-9);
    }

    @Test
    void scriptInstallsOnceThenSyncs() {
        assertEquals("(function(){if(!window.__linktablet){A}window.__linktablet.sync({});})();", WallSync.script("A", "{}"));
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
