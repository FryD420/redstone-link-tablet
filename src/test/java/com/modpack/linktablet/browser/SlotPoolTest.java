package com.modpack.linktablet.browser;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Review fix 3: RenderType.text keeps one render type per texture NAME for
// the whole session, so browser textures take their names from small
// reused slots instead of a fresh name per live view or freeze
class SlotPoolTest {

    @Test
    void releasedSlotsAreReusedLowestFirst() {
        SlotPool pool = new SlotPool();
        assertEquals(0, pool.acquire());
        assertEquals(1, pool.acquire());
        assertEquals(2, pool.acquire());
        pool.release(1);
        pool.release(7);                  // never handed out: nothing happens
        assertEquals(1, pool.acquire());
        assertEquals(3, pool.acquire());
    }

    @Test
    void endlessFreezeCyclesNeverNeedMoreNamesThanThePeak() {
        SlotPool pool = new SlotPool();
        Set<Integer> names = new HashSet<>();
        ArrayDeque<Integer> held = new ArrayDeque<>();
        for (int i = 0; i < 10_000; i++) {
            int slot = pool.acquire();
            names.add(slot);
            held.add(slot);
            if (held.size() > LiveBudget.MAX_FROZEN) pool.release(held.poll());   // the oldest still goes
        }
        assertEquals(LiveBudget.MAX_FROZEN + 1, names.size());
    }
}
