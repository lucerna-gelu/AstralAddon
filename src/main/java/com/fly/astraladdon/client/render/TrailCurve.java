package com.fly.astraladdon.client.render;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class TrailCurve {
    private static final int MIN_SUBDIVISIONS = 4;
    private static final int MAX_SUBDIVISIONS = 10;
    private static final double BLOCKS_PER_STEP = 0.45;
    private static final double ALPHA = 0.5; // Centripetal Catmull-Rom: no cusps, loops, or overshoot

    private TrailCurve() {}

    /**
     * Generates a C1-continuous centripetal Catmull-Rom spline passing through all control points.
     * Eliminates straight-segment + small-fillet polygonal kinks even at high projectile speeds (~5 blocks/tick).
     */
    public static List<Vec3> smooth(List<Vec3> path) {
        int n = path.size();
        if (n < 3) return path;

        List<Vec3> curve = new ArrayList<>(n * 6);
        curve.add(path.getFirst());

        for (int i = 0; i < n - 1; i++) {
            Vec3 p1 = path.get(i);
            Vec3 p2 = path.get(i + 1);
            double segLen = p1.distanceTo(p2);
            if (segLen < 1.0E-4) continue;

            Vec3 p0 = i > 0 ? path.get(i - 1) : p1.scale(2.0).subtract(p2);
            Vec3 p3 = i + 2 < n ? path.get(i + 2) : p2.scale(2.0).subtract(p1);

            int steps = Math.clamp((int) Math.ceil(segLen / BLOCKS_PER_STEP), MIN_SUBDIVISIONS, MAX_SUBDIVISIONS);
            double t0 = 0.0;
            double t1 = knot(t0, p0, p1);
            double t2 = knot(t1, p1, p2);
            double t3 = knot(t2, p2, p3);

            for (int step = 1; step <= steps; step++) {
                double t = t1 + (t2 - t1) * ((double) step / steps);
                curve.add(eval(p0, p1, p2, p3, t0, t1, t2, t3, t));
            }
        }
        return curve;
    }

    private static double knot(double prev, Vec3 a, Vec3 b) {
        double distSqr = a.distanceToSqr(b);
        return prev + Math.max(1.0E-4, Math.pow(distSqr, ALPHA * 0.5));
    }

    private static Vec3 eval(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3,
                             double t0, double t1, double t2, double t3, double t) {
        Vec3 a1 = lerp(p0, p1, t0, t1, t);
        Vec3 a2 = lerp(p1, p2, t1, t2, t);
        Vec3 a3 = lerp(p2, p3, t2, t3, t);
        Vec3 b1 = lerp(a1, a2, t0, t2, t);
        Vec3 b2 = lerp(a2, a3, t1, t3, t);
        return lerp(b1, b2, t1, t2, t);
    }

    private static Vec3 lerp(Vec3 a, Vec3 b, double ta, double tb, double t) {
        double span = tb - ta;
        if (span < 1.0E-6) return a;
        return a.lerp(b, (t - ta) / span);
    }
}
