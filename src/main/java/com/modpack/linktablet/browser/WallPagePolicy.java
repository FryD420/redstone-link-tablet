package com.modpack.linktablet.browser;

import com.modpack.linktablet.Program;
import com.modpack.linktablet.api.TabletProgram;
import com.modpack.linktablet.config.LinkTabletServerConfig;
import net.minecraft.server.level.ServerPlayer;

/**
 * Who may put web pages on walls (1.15.0, "wall safety option 2"): a wall
 * page loads on every nearby player's game, so the server setting
 * {@code wallPages} decides (operators by default; the owner of a
 * singleplayer world always counts). After that, the screen lock and the
 * usual config rules guard the wall — see
 * {@code ModNetworking.mayEditBrowserWall}, the one choke point.
 */
public final class WallPagePolicy {

    private WallPagePolicy() {}

    public static boolean allowed(LinkTabletServerConfig.WallPages mode, boolean operator, boolean singleplayerOwner) {
        return mode == LinkTabletServerConfig.WallPages.EVERYONE || operator || singleplayerOwner;
    }

    /** Switching a wall's program to or from the Browser is a page change too. */
    public static boolean programChangeNeedsPermission(TabletProgram from, TabletProgram to) {
        return from != to && (from == Program.BROWSER || to == Program.BROWSER);
    }

    /** A page-carrying tablet item placed by someone not allowed loses its page. */
    public static BrowserPage pageOnPlacement(boolean placerAllowed, BrowserPage fromItem) {
        return placerAllowed ? fromItem : BrowserPage.EMPTY;
    }

    public static boolean mayPutPages(ServerPlayer player) {
        return allowed(LinkTabletServerConfig.wallPages(), player.hasPermissions(2),
                player.server.isSingleplayerOwner(player.getGameProfile()));
    }
}
