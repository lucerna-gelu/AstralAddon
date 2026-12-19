package com.fly.astraladdon.client.render;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

final class StellarSkyField {
    static final double SKY_DISTANCE = 95;
    private static final int CANDIDATE_COUNT = 64;
    private static final int MAX_BACKGROUND_COUNT = 1000;
    // Discovered constellation stars have a half-width of 1 at a sky distance of 100.
    private static final double CONSTELLATION_HALF_ANGLE = 1.0 / 100;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private StellarSkyField() {}

    static int backgroundCount(int capacity) {
        return Mth.clamp(capacity, 1, MAX_BACKGROUND_COUNT);
    }

    static Layout create(int primaryCount, long primaryOrderSeed, int backgroundCount, long glimmerOrderSeed) {
        var random = RandomSource.create(423290L);
        var candidates = new ArrayList<Vec3>(CANDIDATE_COUNT);
        for (int i = 0; i < CANDIDATE_COUNT; i++) {
            double altitude = 0.35 + random.nextDouble() * 0.55;
            candidates.add(direction(random.nextDouble() * Math.TAU, altitude));
        }
        var sites = placePrimaries(candidates, primaryCount);
        int[] primaryOrder = shuffleOrder(primaryCount, primaryOrderSeed);
        int[] rankBySite = new int[primaryCount];
        for (int rank = 0; rank < primaryCount; rank++) {
            rankBySite[primaryOrder[rank]] = rank;
        }

        var primaryStars = new ArrayList<Primary>(primaryCount);
        var primaryByRank = new Primary[primaryCount];
        for (int site = 0; site < primaryCount; site++) {
            int rank = rankBySite[site];
            Vec3 dir = sites.get(site);
            double size = SKY_DISTANCE * CONSTELLATION_HALF_ANGLE * (1.08 + random.nextFloat() * 0.07);
            var primary = new Primary(dir, primaryQuad(dir, size), size, rank, random.nextFloat() * Mth.TWO_PI);
            primaryStars.add(primary);
            primaryByRank[rank] = primary;
        }

        // Grow the same background star field deterministically as capacity expands.
        var background = RandomSource.create(820381L);
        int[] glimmerOrder = shuffleOrder(backgroundCount, glimmerOrderSeed);
        int[] glimmerRankByIndex = new int[backgroundCount];
        for (int rank = 0; rank < backgroundCount; rank++) {
            glimmerRankByIndex[glimmerOrder[rank]] = rank;
        }

        var stars = new ArrayList<Star>(backgroundCount);
        var starByRank = new Star[backgroundCount];
        for (int i = 0; i < backgroundCount; i++) {
            Vec3 dir = direction(background.nextDouble() * Math.TAU, 0.045 + background.nextDouble() * 0.955);
            float size = 0.09F + background.nextFloat() * 0.19F;
            float opacity = 0.32F + background.nextFloat() * 0.48F;
            float phase = background.nextFloat() * Mth.TWO_PI;
            int color = i % 4 == 0 ? 0xBAAFE7 : 0xBFCEFF;
            int rank = glimmerRankByIndex[i];
            var star = new Star(dir, backgroundMesh(dir, size), size, color, opacity, phase, rank);
            stars.add(star);
            starByRank[rank] = star;
        }

        return new Layout(List.copyOf(primaryStars), primaryByRank, List.copyOf(stars), starByRank, rankBySite);
    }

    private static List<Vec3> placePrimaries(List<Vec3> candidates, int count) {
        var selected = new ArrayList<Vec3>(count);
        selected.add(candidates.removeFirst());
        while (selected.size() < count) {
            int farthest = 0;
            double bestSeparation = -1;
            for (int i = 0; i < candidates.size(); i++) {
                double nearest = Double.POSITIVE_INFINITY;
                for (Vec3 placed : selected) {
                    nearest = Math.min(nearest, placed.distanceToSqr(candidates.get(i)));
                }
                if (nearest > bestSeparation) {
                    bestSeparation = nearest;
                    farthest = i;
                }
            }
            selected.add(candidates.remove(farthest));
        }
        return selected;
    }

    private static int[] shuffleOrder(int count, long seed) {
        int[] order = new int[count];
        for (int i = 0; i < count; i++) {
            order[i] = i;
        }
        if (seed == 0 || count <= 1) return order;
        var random = RandomSource.create(seed);
        for (int i = count - 1; i > 0; i--) {
            int swap = random.nextInt(i + 1);
            int tmp = order[i];
            order[i] = order[swap];
            order[swap] = tmp;
        }
        return order;
    }

    private static Vec3 direction(double azimuth, double y) {
        double horizontal = Math.sqrt(1 - y * y);
        return new Vec3(horizontal * Math.cos(azimuth), y, horizontal * Math.sin(azimuth));
    }

    static Vec3 tangentRight(Vec3 direction) {
        Vec3 cross = direction.cross(UP);
        if (cross.lengthSqr() < 1E-6) return new Vec3(1, 0, 0);
        return cross.normalize();
    }

    static Vec3 tangentUp(Vec3 direction, Vec3 right) {
        return right.cross(direction).normalize();
    }

    static float smoothStep(float start, float end, float value) {
        float t = Mth.clamp((value - start) / (end - start), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static Vec3[] backgroundMesh(Vec3 direction, float size) {
        Vec3 center = direction.scale(SKY_DISTANCE);
        Vec3 right = tangentRight(direction).scale(size);
        Vec3 up = tangentUp(direction, right).scale(size);
        Vec3 top = center.add(up);
        Vec3 east = center.add(right);
        Vec3 bottom = center.subtract(up);
        Vec3 west = center.subtract(right);
        return new Vec3[]{top, west, bottom, top, bottom, east};
    }

    private static Vec3[] primaryQuad(Vec3 direction, double size) {
        Vec3 right = tangentRight(direction).scale(size * 2);
        Vec3 up = tangentUp(direction, right).scale(size * 2);
        Vec3 topLeft = direction.scale(SKY_DISTANCE)
                .subtract(right.scale(StellarManaSky.FOUR_POINT_STAR_ANCHOR))
                .add(up.scale(StellarManaSky.FOUR_POINT_STAR_ANCHOR));
        Vec3 bottomLeft = topLeft.subtract(up);
        return new Vec3[]{topLeft, bottomLeft, bottomLeft.add(right), topLeft.add(right)};
    }

    private static float flicker(float animationTime, float phase) {
        return 0.93F + 0.07F * Mth.sin(animationTime * 0.09F + phase);
    }

    record Layout(List<Primary> primaries, Primary[] primaryByRank, List<Star> stars, Star[] starByRank,
                  int[] rankBySite) {}

    record Primary(Vec3 direction, Vec3[] vertices, double size, int rank, float phase) {
        float alpha(float charge, float animationTime) {
            if (charge <= 0F) return 0F;
            return smoothStep(0.05F, 0.95F, charge) * flicker(animationTime, phase);
        }
    }

    record Star(Vec3 direction, Vec3[] vertices, float size, int color, float opacity, float phase, int rank) {
        float alpha(double litStars, float animationTime) {
            float charge = (float) Mth.clamp(litStars - rank, 0.0, 1.0);
            if (charge <= 0F) return 0F;
            return opacity * smoothStep(0F, 1F, charge) * flicker(animationTime, phase);
        }
    }
}
