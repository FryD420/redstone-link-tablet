package com.modpack.linktablet.browser;

import net.minecraft.nbt.CompoundTag;

/**
 * A browser wall's shared video timeline (1.15.0): playing or paused, and
 * where. {@code anchorMs} is the LOCAL monotonic clock reading at which
 * {@code positionMs} was true — it is never sent or saved. The server
 * writes the position AT SEND TIME and every reader anchors it to its own
 * clock, so all viewers (and late joiners) agree to within network
 * latency, with no clock skew between machines.
 *
 * <p>FROZEN disk form once shipped: BE NBT {@code browser_playback} =
 * {@code {playing, pos_ms}}; block-only (never on the item), never written
 * idle.
 */
public record BrowserPlayback(boolean playing, long positionMs, long anchorMs) {

    public static final BrowserPlayback IDLE = new BrowserPlayback(false, 0, 0);
    /** A day — far beyond any video, and a sane clamp for hostile input. */
    public static final long MAX_POSITION_MS = 86_400_000L;

    public long positionAt(long nowMs) {
        long pos = playing ? positionMs + (nowMs - anchorMs) : positionMs;
        return clamp(pos);
    }

    /** Paused at the very start: nothing worth saving. */
    public boolean isIdle() {
        return !playing && positionMs == 0;
    }

    public BrowserPlayback play(long nowMs) {
        return playing ? this : new BrowserPlayback(true, positionAt(nowMs), nowMs);
    }

    public BrowserPlayback pause(long nowMs) {
        return new BrowserPlayback(false, positionAt(nowMs), nowMs);
    }

    public BrowserPlayback seek(long toMs, long nowMs) {
        return new BrowserPlayback(playing, clamp(toMs), nowMs);
    }

    /** Writes {@code {playing, pos_ms}} with the position at {@code nowMs}; anchors are never serialized. */
    public void save(CompoundTag tag, long nowMs) {
        tag.putBoolean("playing", playing);
        tag.putLong("pos_ms", positionAt(nowMs));
    }

    /** Reads a saved timeline, anchored to the READER's clock. */
    public static BrowserPlayback load(CompoundTag tag, long nowMs) {
        return new BrowserPlayback(tag.getBoolean("playing"), clamp(tag.getLong("pos_ms")), nowMs);
    }

    private static long clamp(long ms) {
        return Math.max(0L, Math.min(MAX_POSITION_MS, ms));
    }
}
