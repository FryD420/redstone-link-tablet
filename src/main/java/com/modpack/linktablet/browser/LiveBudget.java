package com.modpack.linktablet.browser;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which browser walls run live on this viewer's client (1.15.0): live
 * within 48 blocks, frozen past 52 (the gap is hysteresis, so a wall at
 * the edge doesn't flap), at most 4 at once, nearest first; the wall whose
 * control panel is open is always live. Pure, so the rules are pinned by
 * tests; {@code WallBrowsers} applies them on the client.
 */
public final class LiveBudget {

    public static final double LIVE_RANGE = 48.0;
    public static final double FREEZE_RANGE = 52.0;
    public static final int MAX_LIVE = 4;
    public static final int REEVALUATE_TICKS = 10;
    /** A wall nobody scanned or rendered for this long releases its browser and snapshot. */
    public static final int EXPIRE_TICKS = 100;
    public static final int MAX_FROZEN = 16;

    private LiveBudget() {}

    /** One wall under consideration; {@code key} is the controller's packed position. */
    public record Candidate(long key, double distance, boolean wasLive) {}

    /**
     * Walls found by the chunk scan plus walls the renderer touched within
     * {@link #EXPIRE_TICKS} — a wall behind the player (frustum-culled, so
     * never rendered) stays a candidate through the scan, and a wall the
     * scan can't see (a Sable vehicle's plot) through the renderer.
     */
    public static Set<Long> candidates(Set<Long> scanned, Map<Long, Long> touchedAtTick, long nowTick) {
        Set<Long> out = new HashSet<>(scanned);
        touchedAtTick.forEach((key, at) -> {
            if (nowTick - at <= EXPIRE_TICKS) out.add(key);
        });
        return out;
    }

    /**
     * The live set: the pinned wall (if it is a candidate) always, then the
     * nearest walls within {@link #LIVE_RANGE} — or within
     * {@link #FREEZE_RANGE} if already live — up to {@link #MAX_LIVE} in
     * total. A {@code pinnedKey} matching no candidate pins nothing.
     */
    public static Set<Long> select(List<Candidate> candidates, long pinnedKey) {
        Set<Long> live = new LinkedHashSet<>();
        for (Candidate c : candidates) {
            if (c.key() == pinnedKey) {
                live.add(c.key());
                break;
            }
        }
        List<Candidate> byDistance = new ArrayList<>(candidates);
        byDistance.sort(Comparator.comparingDouble(Candidate::distance));
        for (Candidate c : byDistance) {
            if (live.size() >= MAX_LIVE) break;
            if (c.key() == pinnedKey) continue;
            if (c.distance() <= LIVE_RANGE || (c.wasLive() && c.distance() <= FREEZE_RANGE)) live.add(c.key());
        }
        return live;
    }

    /**
     * Which open browsers freeze now: EVERY one outside the live set — not
     * only candidates that lost their place, but walls that dropped out of
     * the candidates while still open (left behind by a teleport or fast
     * flight, neither scanned nor rendered), or more than
     * {@link #MAX_LIVE} would run until they expired.
     */
    public static Set<Long> toFreeze(Set<Long> withViews, Set<Long> live) {
        Set<Long> out = new HashSet<>(withViews);
        out.removeAll(live);
        return out;
    }
}
