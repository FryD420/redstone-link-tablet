package com.modpack.linktablet.browser;

import java.util.BitSet;

/**
 * Small reusable slot numbers, lowest free first (1.15.0). Browser
 * textures take their NAMES from these: {@code RenderType.text} keeps one
 * render type per texture name for the whole session, so a fresh name per
 * live view or freeze would grow that cache forever, while reused slots
 * stop at the most textures ever alive at once. Pure, pinned by tests.
 */
public final class SlotPool {

    private final BitSet used = new BitSet();

    public int acquire() {
        int slot = used.nextClearBit(0);
        used.set(slot);
        return slot;
    }

    /** Gives a slot back; a slot that isn't held is ignored. */
    public void release(int slot) {
        if (slot >= 0) used.clear(slot);
    }
}
