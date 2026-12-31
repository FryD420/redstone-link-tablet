package com.modpack.linktablet.client.browser;

import org.jetbrains.annotations.Nullable;

/** Engine state the Browser screens and wall faces show (1.15.0). */
public enum BrowserStatus {
    /** MCEF isn't installed on this client. */
    MISSING("gui.linktablet.browser.needs_mcef"),
    /** MCEF is installed but Chromium is still downloading or starting. */
    STARTING("gui.linktablet.browser.starting"),
    /** Pages can be opened. */
    READY(null),
    /** MCEF is installed but couldn't start or couldn't be bound. */
    FAILED("gui.linktablet.browser.failed");

    @Nullable
    private final String noticeKey;

    BrowserStatus(@Nullable String noticeKey) {
        this.noticeKey = noticeKey;
    }

    /** Lang key of the notice shown in place of a page; null when READY. */
    @Nullable
    public String noticeKey() {
        return noticeKey;
    }
}
