package com.modpack.linktablet.browser;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class WallSyncTest {

    @Test
    void stateJsonIsCompactAndOrdered() {
        assertEquals("{\"sx\":0,\"sy\":240,\"muted\":true}", new WallSync.SyncState(0, 240, true).toJson());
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
