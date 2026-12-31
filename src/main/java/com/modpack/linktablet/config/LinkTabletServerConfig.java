package com.modpack.linktablet.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The mod's first server config (1.15.0), file
 * {@code config/linktablet-server.toml} in the game or server folder
 * (NeoForge 21.1; a copy in a world's {@code serverconfig} folder only
 * overrides it for that world). Synced to clients, so a wall's control
 * panel can predict whether its viewer may edit it.
 */
public final class LinkTabletServerConfig {

    /** Who may put web pages on placed tablets and merged walls. */
    public enum WallPages { OPERATORS, EVERYONE }

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.EnumValue<WallPages> WALL_PAGES;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        WALL_PAGES = builder
                .comment("Who may put web pages on placed tablets and walls. OPERATORS = server operators "
                        + "(and the owner of a singleplayer world). EVERYONE = any player allowed to configure "
                        + "the tablet. A wall page loads on every nearby player's game, so keep OPERATORS on "
                        + "public servers.")
                .defineEnum("wallPages", WallPages.OPERATORS);
        SPEC = builder.build();
    }

    private LinkTabletServerConfig() {}

    /** The configured mode, or OPERATORS while the config isn't loaded (e.g. not in a world). */
    public static WallPages wallPages() {
        try {
            WallPages mode = WALL_PAGES.get();
            return mode != null ? mode : WallPages.OPERATORS;
        } catch (IllegalStateException notLoaded) {
            return WallPages.OPERATORS;
        }
    }
}
