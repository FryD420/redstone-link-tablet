package com.modpack.linktablet.browser;

import com.modpack.linktablet.Program;
import org.junit.jupiter.api.Test;

import static com.modpack.linktablet.config.LinkTabletServerConfig.WallPages.EVERYONE;
import static com.modpack.linktablet.config.LinkTabletServerConfig.WallPages.OPERATORS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WallPagePolicyTest {

    @Test
    void operatorsModeAllowsOnlyOpsAndTheSingleplayerOwner() {
        assertFalse(WallPagePolicy.allowed(OPERATORS, false, false));
        assertTrue(WallPagePolicy.allowed(OPERATORS, true, false));
        assertTrue(WallPagePolicy.allowed(OPERATORS, false, true));
    }

    @Test
    void everyoneModeAllowsAll() {
        assertTrue(WallPagePolicy.allowed(EVERYONE, false, false));
    }

    @Test
    void programChangeTouchingBrowserNeedsPermission() {
        assertTrue(WallPagePolicy.programChangeNeedsPermission(Program.BROWSER, Program.LAUNCHER));
        assertTrue(WallPagePolicy.programChangeNeedsPermission(Program.LAUNCHER, Program.BROWSER));
        assertFalse(WallPagePolicy.programChangeNeedsPermission(Program.BROWSER, Program.BROWSER));
        assertFalse(WallPagePolicy.programChangeNeedsPermission(Program.CLOCK, Program.LAUNCHER));
    }

    @Test
    void placementDropsPageWithoutPermission() {
        var page = new BrowserPage("https://a.com", 100, 0, 0);
        assertEquals(BrowserPage.EMPTY, WallPagePolicy.pageOnPlacement(false, page));
        assertEquals(page, WallPagePolicy.pageOnPlacement(true, page));
    }
}
