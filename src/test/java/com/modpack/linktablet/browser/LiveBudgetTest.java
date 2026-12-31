package com.modpack.linktablet.browser;

import com.modpack.linktablet.browser.LiveBudget.Candidate;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiveBudgetTest {

    @Test
    void nearestFourWithinRangeGoLive() {
        var c = List.of(new Candidate(1, 5, false), new Candidate(2, 10, false), new Candidate(3, 15, false),
                new Candidate(4, 20, false), new Candidate(5, 25, false), new Candidate(6, 30, false));
        assertEquals(Set.of(1L, 2L, 3L, 4L), LiveBudget.select(c, -1));
    }

    @Test
    void beyondLiveRangeStaysFrozen() {
        assertTrue(LiveBudget.select(List.of(new Candidate(1, 49, false)), -1).isEmpty());
    }

    @Test
    void hysteresisHoldsALiveWallToFiftyTwo() {
        assertEquals(Set.of(1L), LiveBudget.select(List.of(new Candidate(1, 50, true)), -1));
        assertTrue(LiveBudget.select(List.of(new Candidate(1, 53, true)), -1).isEmpty());
    }

    @Test
    void pinnedWallIsAlwaysLiveAndCounts() {
        var c = List.of(new Candidate(9, 60, false), new Candidate(1, 1, false), new Candidate(2, 2, false),
                new Candidate(3, 3, false), new Candidate(4, 4, false));
        assertEquals(Set.of(9L, 1L, 2L, 3L), LiveBudget.select(c, 9));
    }

    @Test
    void unrenderedNearbyWallStaysACandidate() {
        assertTrue(LiveBudget.candidates(Set.of(7L), Map.of(), 1000).contains(7L));
        assertTrue(LiveBudget.candidates(Set.of(), Map.of(9L, 950L), 1000).contains(9L));
        assertFalse(LiveBudget.candidates(Set.of(), Map.of(9L, 850L), 1000).contains(9L));
    }
}
