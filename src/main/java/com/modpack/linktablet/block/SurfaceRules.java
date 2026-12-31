package com.modpack.linktablet.block;

import com.modpack.linktablet.network.ModNetworking;
import net.minecraft.world.phys.Vec3;

/**
 * Merged-wall rules (1.15.0): the size cap, the scanner's walk guard, the
 * signal cap and the reach geometry. Pure (no Minecraft state), so the
 * scanner, the block entity, every payload range check and the browser
 * wall code all share ONE copy — and the unit tests pin it.
 */
public final class SurfaceRules {

    /** Merged-wall cap, screen-space (a billboard's shape). Was 4×3 before 1.15.0. */
    public static final int MAX_W = 16;
    public static final int MAX_H = 9;

    /**
     * BFS guard: 4 × the largest wall, the original 48 = 4 × 12 ratio, so
     * a dissolve still visits every member of two joined max walls.
     */
    public static final int MAX_WALK = 4 * MAX_W * MAX_H;

    /**
     * Signal cap for a whole merged wall: today's 4×3 maximum (12 × 32).
     * A 16×9 wall at 32 per member would allow 4,608 signals — enough to
     * risk oversized block packets — so no existing wall changes and big
     * walls stop here.
     */
    public static final int MAX_SURFACE_SIGNALS = 384;

    private SurfaceRules() {}

    /** Filled-rectangle-or-nothing within the cap; a single tablet is never a surface. */
    public static boolean validSurface(int w, int h, int members) {
        return w <= MAX_W && h <= MAX_H && members == w * h && members > 1;
    }

    /** Every member adds a full tablet's worth of signals, up to {@link #MAX_SURFACE_SIGNALS}. */
    public static int maxSignalsFor(int members) {
        return Math.min(ModNetworking.MAX_SIGNALS * members, MAX_SURFACE_SIGNALS);
    }

    /** The point of the axis-aligned box spanning {@code a}..{@code b} nearest {@code eye} (componentwise clamp). */
    public static Vec3 nearestPoint(Vec3 eye, Vec3 a, Vec3 b) {
        return new Vec3(
                clamp(eye.x, Math.min(a.x, b.x), Math.max(a.x, b.x)),
                clamp(eye.y, Math.min(a.y, b.y), Math.max(a.y, b.y)),
                clamp(eye.z, Math.min(a.z, b.z), Math.max(a.z, b.z)));
    }

    /**
     * Squared reach distance to a surface whose member-block centres span
     * {@code firstCenter}..{@code lastCenter} (the controller and the far
     * corner). A standalone tablet passes its own centre twice, which is
     * exactly the old centre-distance rule.
     */
    public static double reachDistSqr(Vec3 eye, Vec3 firstCenter, Vec3 lastCenter) {
        return eye.distanceToSqr(nearestPoint(eye, firstCenter, lastCenter));
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : Math.min(v, hi);
    }
}
