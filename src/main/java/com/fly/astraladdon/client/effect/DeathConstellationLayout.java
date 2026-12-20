package com.fly.astraladdon.client.effect;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

record DeathConstellationLayout(Vec3 center, List<Star> stars, List<Connection> connections) {
    private static final float MAX_REVEAL_TICKS = 7.4F;

    record Star(Vec3 position, double size, float arrival) {}

    record Connection(int from, int to, float start, float end) {}

    @Nullable
    static DeathConstellationLayout fromSurface(List<Vec3> samples, double extent, UUID id) {
        if (samples.size() < 3) return null;
        RandomSource random = randomFor(id);
        List<Vec3> points = selectPoints(samples, extent, random, Math.max(0.06, extent * 0.135));
        return points.size() < 3 ? null : assemble(points, extent, random);
    }

    static DeathConstellationLayout fromBounds(Vec3 center, double width, double height, double extent, UUID id) {
        RandomSource random = randomFor(id);
        double halfWidth = Math.max(0.2, width) * 0.5;
        double halfHeight = Math.max(0.2, height) * 0.5;
        double rotation = random.nextDouble() * Math.TAU;
        var samples = new ArrayList<Vec3>(12);
        for (int band = -1; band <= 1; band++) {
            for (int side = 0; side < 4; side++) {
                double heightFraction = 0.64 * band + (random.nextDouble() - 0.5) * 0.38;
                double radius = halfWidth * Math.sqrt(1 - heightFraction * heightFraction);
                double angle = rotation + Math.TAU * (side + band * 0.31 + random.nextDouble() * 0.58) / 4;
                samples.add(center.add(radius * Math.cos(angle), halfHeight * heightFraction, radius * Math.sin(angle)));
            }
        }
        // A very small or narrow bounding box still needs three anchors to make a constellation.
        return assemble(selectPoints(samples, extent, random, 0.04), extent, random);
    }

    private static RandomSource randomFor(UUID id) {
        return RandomSource.create(id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(), 23));
    }

    private static List<Vec3> selectPoints(List<Vec3> samples, double extent, RandomSource random, double spacing) {
        int count = extent > 2.5 ? 6 + random.nextInt(2) : 5 + random.nextInt(3);
        int seed = mainStar(samples, random);
        var points = new ArrayList<Vec3>(count);
        double[] nearest = new double[samples.size()];
        Arrays.fill(nearest, Double.POSITIVE_INFINITY);
        points.add(samples.get(seed));
        while (points.size() < count) {
            Vec3 last = points.getLast();
            double farthest = 0;
            for (int i = 0; i < samples.size(); i++) {
                nearest[i] = Math.min(nearest[i], last.distanceToSqr(samples.get(i)));
                farthest = Math.max(farthest, nearest[i]);
            }
            if (farthest < spacing * spacing) break;

            // Draw only from well-separated faces near the best distance, with room for a different silhouette.
            double cutoff = Math.max(spacing * spacing, farthest * 0.53);
            int chosen = -1;
            int eligible = 0;
            for (int i = 0; i < nearest.length; i++) {
                if (nearest[i] >= cutoff && random.nextInt(++eligible) == 0) chosen = i;
            }
            points.add(samples.get(chosen));
        }
        return points;
    }

    private static int mainStar(List<Vec3> samples, RandomSource random) {
        double bottom = Double.POSITIVE_INFINITY;
        double top = Double.NEGATIVE_INFINITY;
        for (Vec3 point : samples) {
            bottom = Math.min(bottom, point.y);
            top = Math.max(top, point.y);
        }
        double target = Mth.lerp(0.27 + 0.68 * random.nextDouble(), bottom, top);
        double nearest = Double.POSITIVE_INFINITY;
        for (Vec3 point : samples) nearest = Math.min(nearest, Math.abs(point.y - target));
        double limit = nearest + (top - bottom) * 0.105;
        int chosen = 0;
        int eligible = 0;
        for (int i = 0; i < samples.size(); i++) {
            if (Math.abs(samples.get(i).y - target) <= limit && random.nextInt(++eligible) == 0) chosen = i;
        }
        return chosen;
    }

    private static DeathConstellationLayout assemble(List<Vec3> points, double extent, RandomSource random) {
        Form[] forms = Form.values();
        Form form = forms[random.nextInt(forms.length)];
        var tree = new ArrayList<Edge>(points.size() - 1);
        var degree = new int[points.size()];
        var arrival = new float[points.size()];
        var linked = new boolean[points.size()];
        linked[0] = true;

        Edge closing = form == Form.TRIANGLE ? triangle(points, extent, random) : null;
        if (closing != null) {
            tree.add(new Edge(0, closing.from));
            tree.add(new Edge(0, closing.to));
            degree[0] = 2;
            degree[closing.from] = degree[closing.to] = 1;
            linked[closing.from] = linked[closing.to] = true;
        }

        while (tree.size() < points.size() - 1) {
            int source = form == Form.BRANCH && degree[0] < 3 ? 0 : -1;
            Edge edge = chooseEdge(points, linked, degree, form == Form.CHAIN ? 2 : 3, source, random);
            tree.add(edge);
            linked[edge.to] = true;
            degree[edge.from]++;
            degree[edge.to]++;
        }

        float latest = 0F;
        for (Edge edge : tree) {
            double distance = points.get(edge.from).distanceTo(points.get(edge.to));
            arrival[edge.to] = arrival[edge.from] + (float) (0.88 + 1.15 * Math.min(1.0, distance / extent));
            latest = Math.max(latest, arrival[edge.to]);
        }
        float rate = latest > MAX_REVEAL_TICKS ? MAX_REVEAL_TICKS / latest : 1F;
        var connections = new ArrayList<Connection>(points.size());
        for (Edge edge : tree) {
            connections.add(new Connection(edge.from, edge.to, arrival[edge.from] * rate + 0.28F, arrival[edge.to] * rate));
        }
        if (closing != null) {
            int from = arrival[closing.from] > arrival[closing.to] ? closing.to : closing.from;
            int to = from == closing.from ? closing.to : closing.from;
            float start = Math.max(arrival[from], arrival[to]) * rate + 0.37F;
            connections.add(new Connection(from, to, start, start + 1.28F));
        }

        var stars = new ArrayList<Star>(points.size());
        Vec3 center = Vec3.ZERO;
        for (int i = 0; i < points.size(); i++) {
            Vec3 point = points.get(i);
            center = center.add(point);
            double size = i == 0 ? 1.22 : 0.77 + random.nextDouble() * 0.24;
            stars.add(new Star(point, size, arrival[i] * rate));
        }
        return new DeathConstellationLayout(center.scale(1.0 / points.size()), List.copyOf(stars), List.copyOf(connections));
    }

    private static Edge chooseEdge(List<Vec3> points, boolean[] linked, int[] degree, int maxDegree,
                                   int source, RandomSource random) {
        double best = Double.POSITIVE_INFINITY;
        Edge edge = null;
        for (int i = 0; i < points.size(); i++) {
            if (!linked[i] || degree[i] >= maxDegree || (source >= 0 && i != source)) continue;
            for (int j = 0; j < points.size(); j++) {
                if (linked[j]) continue;
                // Weight the shorter edges without always taking the same shortest match.
                double score = points.get(i).distanceToSqr(points.get(j)) * (0.74 + 0.57 * random.nextDouble());
                if (score < best) {
                    best = score;
                    edge = new Edge(i, j);
                }
            }
        }
        // A partial tree always has a vertex with unused degree, or the branch root is still being seeded.
        return Objects.requireNonNull(edge);
    }

    @Nullable
    private static Edge triangle(List<Vec3> points, double extent, RandomSource random) {
        Vec3 root = points.getFirst();
        double maxSide = extent * 0.80;
        double best = Double.POSITIVE_INFINITY;
        Edge closing = null;
        for (int i = 1; i < points.size(); i++) {
            Vec3 first = points.get(i).subtract(root);
            double a = first.length();
            if (a > maxSide) continue;
            for (int j = i + 1; j < points.size(); j++) {
                Vec3 second = points.get(j).subtract(root);
                double b = second.length();
                double c = first.distanceTo(second);
                if (Math.max(b, c) > maxSide || first.cross(second).lengthSqr() < 0.15 * a * a * b * b) continue;
                double score = (a + b + c) * (0.82 + 0.36 * random.nextDouble());
                if (score < best) {
                    best = score;
                    closing = new Edge(i, j);
                }
            }
        }
        return closing;
    }

    private enum Form { CHAIN, BRANCH, TRIANGLE }

    private record Edge(int from, int to) {}
}
