package com.fly.astraladdon.client.render;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class TrailCurve {

    private static final int MIN_SUBDIVISIONS = 4;
    private static final int MAX_SUBDIVISIONS = 10;
    private static final double BLOCKS_PER_STEP = 0.45;
    // Centripetal Catmull-Rom parameterization avoids cusps and overshoot on sharp turns.
    private static final double ALPHA = 0.5;

    public static List<Vec3> smooth(List<Vec3> path) {
        int count = path.size();
        if (count < 3) return path;

        List<Vec3> curve = new ArrayList<>(count * 6);
        curve.add(path.getFirst());

        for (int i = 0; i < count - 1; i++) {
            Vec3 point1 = path.get(i);
            Vec3 point2 = path.get(i + 1);
            double segLen = point1.distanceTo(point2);
            if (segLen < 1.0E-4) continue;

            Vec3 point0 = i > 0 ? path.get(i - 1) : point1.scale(2.0).subtract(point2);
            Vec3 point3 = i + 2 < count ? path.get(i + 2) : point2.scale(2.0).subtract(point1);

            int steps = Math.clamp((int) Math.ceil(segLen / BLOCKS_PER_STEP), MIN_SUBDIVISIONS, MAX_SUBDIVISIONS);
            double knot0 = 0.0;
            double knot1 = knot(knot0, point0, point1);
            double knot2 = knot(knot1, point1, point2);
            double knot3 = knot(knot2, point2, point3);

            for (int step = 1; step <= steps; step++) {
                double param = knot1 + (knot2 - knot1) * ((double) step / steps);
                curve.add(eval(point0, point1, point2, point3, knot0, knot1, knot2, knot3, param));
            }
        }
        return curve;
    }

    private static double knot(double prev, Vec3 a, Vec3 b) {
        double distSqr = a.distanceToSqr(b);
        return prev + Math.max(1.0E-4, Math.pow(distSqr, ALPHA * 0.5));
    }

    private static Vec3 eval(Vec3 point0, Vec3 point1, Vec3 point2, Vec3 point3,
                             double knot0, double knot1, double knot2, double knot3, double param) {
        Vec3 interpA1 = lerp(point0, point1, knot0, knot1, param);
        Vec3 interpA2 = lerp(point1, point2, knot1, knot2, param);
        Vec3 interpA3 = lerp(point2, point3, knot2, knot3, param);
        Vec3 interpB1 = lerp(interpA1, interpA2, knot0, knot2, param);
        Vec3 interpB2 = lerp(interpA2, interpA3, knot1, knot3, param);
        return lerp(interpB1, interpB2, knot1, knot2, param);
    }

    private static Vec3 lerp(Vec3 a, Vec3 b, double knotA, double knotB, double param) {
        double span = knotB - knotA;
        if (span < 1.0E-6) return a;
        return a.lerp(b, (param - knotA) / span);
    }
}
