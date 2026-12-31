package com.modpack.linktablet.client.browser;

import org.jetbrains.annotations.Nullable;

/** The browser engine seam (1.15.0); {@link BrowserEngines#get()} supplies the one instance. */
public interface BrowserEngine {

    BrowserStatus status();

    /** Opens a page, or returns null when the engine isn't {@link BrowserStatus#READY}. */
    @Nullable
    PageView open(String url, int widthPx, int heightPx, PageView.Kind kind);
}
