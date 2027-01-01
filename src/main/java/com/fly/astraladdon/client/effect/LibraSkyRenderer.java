package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.client.render.StarRainTrail;
import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.lib.ConstellationsAA;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.constellation.star.StarConnection;
import hellfirepvp.astralsorcery.common.constellation.star.StarLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

class LibraSkyRenderer {

    static final int COLOR_MOON_WHITE = 0xFFFFFF;
    static final int COLOR_ICE_WHITE = 0xEAF4FF;
    static final int COLOR_STAR_SILVER = 0xCFE6FF;
    static final int COLOR_LIBRA_THEME = ConstellationsAA.LIBRA_THEME_COLOR.getColor() & 0xFFFFFF;

    static final double BASE_CANOPY_HEIGHT = 15.0;
    static final double CHARGE_CANOPY_HEIGHT = 11.2;
    static final double DISK_OUTER_RADIUS = 17.0;
    static final double DISK_PROJECTION_RADIUS = 15.2;

    private static final double LIBRA_WORLD_SPAN = 4.2;
    private static final double LIBRA_CLEAR_RADIUS = 2.6;
    private static final int RING_SEGMENTS = 96;
    private static final double[] RING_COS = new double[RING_SEGMENTS + 1];
    private static final double[] RING_SIN = new double[RING_SEGMENTS + 1];
    private static final int FIELD_STAR_COUNT = 280;
    private static final FieldStar[] FIELD_STARS = buildFieldStars();
    private static final int[][] FIELD_WHISPERS = buildFieldWhispers(FIELD_STARS);

    static {
        for (int i = 0; i <= RING_SEGMENTS; i++) {
            double angle = i * Math.TAU / RING_SEGMENTS;
            RING_COS[i] = Math.cos(angle);
            RING_SIN[i] = Math.sin(angle);
        }
    }

    static void renderCelestialDiskGeometry(VertexConsumer starLines, VertexConsumer skyStars,
                                            Vec3 canopyCenter, Vec3 camRight, Vec3 camUp,
                                            double spin, float time, float alpha, float activeBoost,
                                            float charge, float verdictFlare) {
        if (alpha <= 0.01F) return;

        float calmAlpha = alpha * Mth.lerp(activeBoost, 0.48F, 0.95F);
        int rimGlow = FastColor.ARGB32.lerp(activeBoost * 0.45F, COLOR_STAR_SILVER, COLOR_MOON_WHITE);

        drawFeatheredDiskRing(starLines, canopyCenter, DISK_OUTER_RADIUS, 0.28 + activeBoost * 0.08, rimGlow, calmAlpha * 0.34F);
        drawFeatheredDiskRing(starLines, canopyCenter, DISK_OUTER_RADIUS, 0.068, COLOR_MOON_WHITE, calmAlpha * 0.70F);
        for (int i = 0; i < 4; i++) {
            double angle = spin + i * (Math.PI * 0.5);
            Vec3 point = canopyCenter.add(Math.cos(angle) * DISK_OUTER_RADIUS, 0.0, Math.sin(angle) * DISK_OUTER_RADIUS);
            ConstellationRenderer.star(skyStars, point, camRight, camUp, 0.095 + activeBoost * 0.035,
                    COLOR_LIBRA_THEME, calmAlpha * 0.88F, 0.20F + activeBoost * 0.50F);
        }

        double cosSpin = Math.cos(spin);
        double sinSpin = Math.sin(spin);
        int particleStride = switch (Minecraft.getInstance().options.particles().get()) {
            case MINIMAL -> 3;
            case DECREASED -> 2;
            case ALL -> 1;
        };
        int configStride = Math.max(1, (int) Math.round(1.0 / Math.max(0.25, ModConfigAA.starfieldDensity())));
        int starStride = Math.max(particleStride, configStride);
        Vec3[] fieldWorld = new Vec3[FIELD_STAR_COUNT];
        for (int i = 0; i < FIELD_STAR_COUNT; i++) {
            FieldStar fieldStar = FIELD_STARS[i];
            double worldX = fieldStar.x * cosSpin - fieldStar.z * sinSpin;
            double worldZ = fieldStar.x * sinSpin + fieldStar.z * cosSpin;
            Vec3 pos = canopyCenter.add(worldX, fieldStar.yOffset, worldZ);
            fieldWorld[i] = pos;
            if (i % starStride != 0 && !fieldStar.bright) continue;

            float twinkle = 0.56F + 0.44F * Mth.sin(time * fieldStar.twinkleSpeed + fieldStar.phase);
            float starAlpha = alpha * Mth.lerp(activeBoost, 0.62F, 0.96F) * twinkle;
            double size = fieldStar.size * (1.0 + activeBoost * 0.20);
            if (fieldStar.bright) {
                ConstellationRenderer.star(skyStars, pos, camRight, camUp, size, fieldStar.color, starAlpha,
                        0.14F + activeBoost * 0.38F);
            } else {
                drawCompactFieldStar(skyStars, pos, camRight, camUp, size, fieldStar.color, starAlpha);
            }

            if (charge > 0.08F && fieldStar.bright) {
                double prevAngle = spin - charge * 0.085;
                double prevX = fieldStar.x * Math.cos(prevAngle) - fieldStar.z * Math.sin(prevAngle);
                double prevZ = fieldStar.x * Math.sin(prevAngle) + fieldStar.z * Math.cos(prevAngle);
                Vec3 prevPos = canopyCenter.add(prevX, fieldStar.yOffset, prevZ);
                Vec3 radial = new Vec3(worldX, 0.0, worldZ).normalize().scale(0.045);
                drawFeatheredQuad(starLines, prevPos, pos, radial, radial, fieldStar.color, 0F, starAlpha * charge * 0.56F);
            }
        }

        float whisperAlpha = alpha * Mth.lerp(activeBoost, 0.13F, 0.28F);
        for (int[] pair : FIELD_WHISPERS) {
            Vec3 start = fieldWorld[pair[0]];
            Vec3 end = fieldWorld[pair[1]];
            Vec3 tangent = end.subtract(start);
            Vec3 side = new Vec3(-tangent.z, 0.0, tangent.x);
            if (side.lengthSqr() > 1.0E-6) {
                side = side.normalize().scale(0.040);
                drawFeatheredQuad(starLines, start, end, side, side, COLOR_ICE_WHITE, whisperAlpha, whisperAlpha);
            }
        }

        BaseConstellation libra = ConstellationsAA.LIBRA;
        int themeRgb = libra.getConstellationColor().getColor() & 0xFFFFFF;
        int lineRgb = verdictFlare > 0.25F ? FastColor.ARGB32.lerp(verdictFlare, themeRgb, COLOR_MOON_WHITE) : themeRgb;
        float libraAlpha = alpha * Mth.lerp(activeBoost, 0.86F, 1.0F);
        float libraFlare = Mth.clamp(0.14F + activeBoost * 0.78F, 0F, 1F);
        double gridScale = LIBRA_WORLD_SPAN / BaseConstellation.STAR_GRID_WIDTH_HEIGHT;
        double halfGrid = BaseConstellation.STAR_GRID_WIDTH_HEIGHT * 0.5;

        for (StarConnection conn : libra.getStarConnections()) {
            Vec3 from = constellationStarPos(canopyCenter, conn.getLeft(), halfGrid, gridScale, cosSpin, sinSpin);
            Vec3 to = constellationStarPos(canopyCenter, conn.getRight(), halfGrid, gridScale, cosSpin, sinSpin);
            ConstellationRenderer.connection(skyStars, from, to, 0.068, lineRgb, 1F, libraAlpha * 0.92F, libraFlare);
        }

        for (StarLocation star : libra.getStars()) {
            Vec3 pos = constellationStarPos(canopyCenter, star, halfGrid, gridScale, cosSpin, sinSpin);
            boolean fulcrum = star.x() == 16 && star.y() == 12;
            boolean primary = fulcrum || star.y() == 12 || (star.x() == 16 && star.y() == 4);
            double starSize = fulcrum ? 0.090 : (primary ? 0.066 : 0.048);
            ConstellationRenderer.star(skyStars, pos, camRight, camUp, starSize,
                    fulcrum ? COLOR_MOON_WHITE : themeRgb, libraAlpha, libraFlare);
        }
    }

    static void drawStraightStarCord(VertexConsumer ribbons, VertexConsumer stars,
                                     Vec3 topStar, Vec3 mobAnchor, Vec3 camRight, Vec3 camUp,
                                     int mobColor, float debtRatio, float emphasis,
                                     float canopyAlpha, float judgeProgress) {
        Vec3 dir = mobAnchor.subtract(topStar);
        if (dir.lengthSqr() < 1.0E-6) return;

        float normDebt = Mth.clamp(debtRatio, 0F, 1F);
        float overDebt = Mth.clamp(debtRatio - 1.0F, 0F, 1.0F);
        boolean judging = judgeProgress >= 0F;

        double outerHalfW = (0.026 + normDebt * 0.064 + overDebt * 0.038) * (1.0 + emphasis * 0.42);
        double midHalfW = outerHalfW * 0.48;
        double coreHalfW = outerHalfW * 0.22;
        float cordAlpha = canopyAlpha * Mth.clamp(0.28F + normDebt * 0.52F + overDebt * 0.16F + emphasis * 0.28F, 0F, 1F);

        int outerRgb = FastColor.ARGB32.lerp(emphasis * 0.42F, mobColor, judging ? COLOR_LIBRA_THEME : COLOR_MOON_WHITE);
        int coreRgb = FastColor.ARGB32.lerp(judging ? 0.88F : 0.72F, mobColor, COLOR_MOON_WHITE);

        int steps = 10;
        Vec3 prevPos = topStar;
        Vec3 prevSide = ribbonSide(prevPos, dir, camRight);
        float prevProfile = 0.48F;

        for (int i = 1; i <= steps; i++) {
            float fraction = i / (float) steps;
            Vec3 curPos = topStar.lerp(mobAnchor, fraction);
            Vec3 curSide = ribbonSide(curPos, dir, camRight);
            if (curSide.dot(prevSide) < 0.0) {
                curSide = curSide.scale(-1.0);
            }

            float tipTaper = fraction > 0.85F ? Mth.lerp((fraction - 0.85F) / 0.15F, 1F, 0.22F) : 1F;
            float curProfile = (0.48F + 0.52F * Mth.sin(fraction * Mth.PI)) * tipTaper;
            float alphaStart = cordAlpha * (0.48F + 0.52F * prevProfile);
            float alphaEnd = cordAlpha * (0.48F + 0.52F * curProfile);

            StarRainTrail.strip(ribbons, prevPos, curPos,
                    prevSide.scale(outerHalfW * prevProfile), curSide.scale(outerHalfW * curProfile),
                    outerRgb, alphaStart * 0.28F, alphaEnd * 0.28F);
            StarRainTrail.strip(ribbons, prevPos, curPos,
                    prevSide.scale(midHalfW * prevProfile), curSide.scale(midHalfW * curProfile),
                    outerRgb, alphaStart * 0.56F, alphaEnd * 0.56F);
            StarRainTrail.strip(ribbons, prevPos, curPos,
                    prevSide.scale(coreHalfW * prevProfile), curSide.scale(coreHalfW * curProfile),
                    coreRgb, alphaStart * 0.92F, alphaEnd * 0.92F);

            prevPos = curPos;
            prevSide = curSide;
            prevProfile = curProfile;
        }

        if (judging) {
            float headFraction = easeInCubic(judgeProgress);
            float tailFraction = Math.max(0F, headFraction - 0.34F);
            float pulseFade = Mth.clamp(Math.min(judgeProgress * 5F, (1F - judgeProgress) * 6F + 0.35F), 0F, 1F);
            Vec3 headPoint = topStar.lerp(mobAnchor, headFraction);
            Vec3 tailPoint = topStar.lerp(mobAnchor, tailFraction);
            int pulseColor = FastColor.ARGB32.lerp(0.45F, mobColor, COLOR_LIBRA_THEME);
            LibraJudgmentRenderer.drawStraightStarTrail(ribbons, headPoint, tailPoint, camRight,
                    pulseColor, 0.11, 0.042, canopyAlpha * pulseFade);
            ConstellationRenderer.star(stars, headPoint, camRight, camUp, 0.105,
                    COLOR_MOON_WHITE, canopyAlpha * pulseFade, 0.72F);
        }
    }

    static void renderDebtorMiniAxis(VertexConsumer skyStars, Vec3 center, Vec3 camRight, Vec3 camUp,
                                     float entityWidth, float debt, int mobColor, float alpha, float time) {
        if (alpha <= 0.02F) return;
        float tiltRad = Mth.clamp(0.18F + debt * 0.48F, 0.18F, 0.90F);
        float sway = Mth.sin(time * 0.11F) * 0.03F;
        double span = Mth.clamp(entityWidth * 0.62, 0.46, 0.98);

        Vec3 horiz = horizontalRight(center, camRight);
        Vec3 up = new Vec3(0.0, 1.0, 0.0);
        Vec3 axisDir = horiz.scale(Math.cos(tiltRad + sway)).add(up.scale(-Math.sin(tiltRad + sway)));
        Vec3 south = center.subtract(axisDir.scale(span));
        Vec3 north = center.add(axisDir.scale(span));

        ConstellationRenderer.connection(skyStars, south, north, 0.056, mobColor, 1F, alpha * 0.88F, 0.28F);
        ConstellationRenderer.star(skyStars, center, camRight, camUp, 0.044, COLOR_MOON_WHITE, alpha, 0.25F);
        ConstellationRenderer.star(skyStars, south, camRight, camUp, 0.050 + Math.min(debt, 1F) * 0.020,
                mobColor, alpha, 0.45F);
        ConstellationRenderer.star(skyStars, north, camRight, camUp, 0.038, COLOR_STAR_SILVER, alpha * 0.90F, 0.15F);
    }

    static Vec3 libraFulcrumPos(Vec3 canopyCenter, double spin) {
        double gridScale = LIBRA_WORLD_SPAN / BaseConstellation.STAR_GRID_WIDTH_HEIGHT;
        double halfGrid = BaseConstellation.STAR_GRID_WIDTH_HEIGHT * 0.5;
        double localX = (16 - halfGrid) * gridScale;
        double localZ = (12 - halfGrid) * gridScale;
        double cosSpin = Math.cos(spin);
        double sinSpin = Math.sin(spin);
        return canopyCenter.add(localX * cosSpin - localZ * sinSpin, 0.0, localX * sinSpin + localZ * cosSpin);
    }

    static void drawFeatheredDiskRing(VertexConsumer starLines, Vec3 center,
                                      double radius, double halfWidth, int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        for (int i = 0; i < RING_SEGMENTS; i++) {
            Vec3 normalStart = new Vec3(RING_COS[i], 0.0, RING_SIN[i]);
            Vec3 normalEnd = new Vec3(RING_COS[i + 1], 0.0, RING_SIN[i + 1]);
            Vec3 pointStart = center.add(normalStart.scale(radius));
            Vec3 pointEnd = center.add(normalEnd.scale(radius));
            drawFeatheredQuad(starLines, pointStart, pointEnd,
                    normalStart.scale(halfWidth), normalEnd.scale(halfWidth), rgb, alpha, alpha);
        }
    }

    static void drawFeatheredQuad(VertexConsumer vertices, Vec3 start, Vec3 end,
                                  Vec3 startSide, Vec3 endSide, int rgb, float alphaStart, float alphaEnd) {
        int colorStart = color(rgb, alphaStart);
        int colorEnd = color(rgb, alphaEnd);
        Vec3 corner0 = start.subtract(startSide);
        Vec3 corner1 = start.add(startSide);
        Vec3 corner2 = end.add(endSide);
        Vec3 corner3 = end.subtract(endSide);
        vertices.addVertex((float) corner0.x, (float) corner0.y, (float) corner0.z).setUv(0F, 0F).setColor(colorStart);
        vertices.addVertex((float) corner1.x, (float) corner1.y, (float) corner1.z).setUv(0F, 1F).setColor(colorStart);
        vertices.addVertex((float) corner2.x, (float) corner2.y, (float) corner2.z).setUv(1F, 1F).setColor(colorEnd);
        vertices.addVertex((float) corner3.x, (float) corner3.y, (float) corner3.z).setUv(1F, 0F).setColor(colorEnd);
    }

    static Vec3 projectOffsetToDisk(double dx, double dz) {
        double dist = Math.hypot(dx, dz);
        if (dist <= DISK_PROJECTION_RADIUS || dist < 1.0E-4) {
            return new Vec3(dx, 0.0, dz);
        }
        double scale = DISK_PROJECTION_RADIUS / dist;
        return new Vec3(dx * scale, 0.0, dz * scale);
    }

    static Vec3 ribbonSide(Vec3 point, Vec3 tangent, Vec3 right) {
        double lenSqr = tangent.lengthSqr();
        if (lenSqr < 1.0E-8) return right;
        Vec3 direction = tangent.scale(1.0 / Math.sqrt(lenSqr));
        Vec3 side = direction.cross(point);
        double sideSqr = side.lengthSqr();
        if (sideSqr > 1.0E-6) return side.scale(1.0 / Math.sqrt(sideSqr));
        Vec3 fallback = right.subtract(direction.scale(right.dot(direction)));
        return fallback.lengthSqr() > 1.0E-6 ? fallback.normalize() : right;
    }

    static Vec3 horizontalRight(Vec3 toPoint, Vec3 fallbackRight) {
        Vec3 flat = new Vec3(-toPoint.z, 0.0, toPoint.x);
        if (flat.lengthSqr() < 1.0E-6) {
            Vec3 fallback = new Vec3(fallbackRight.x, 0.0, fallbackRight.z);
            return fallback.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : fallback.normalize();
        }
        return flat.normalize();
    }

    static float easeInCubic(float progress) {
        float clamped = Mth.clamp(progress, 0F, 1F);
        return clamped * clamped * clamped;
    }

    static float easeOutCubic(float progress) {
        float inv = 1F - Mth.clamp(progress, 0F, 1F);
        return 1F - inv * inv * inv;
    }

    static float easeInOutCubic(float progress) {
        float clamped = Mth.clamp(progress, 0F, 1F);
        return clamped < 0.5F
                ? 4F * clamped * clamped * clamped
                : 1F - (float) Math.pow(-2F * clamped + 2F, 3) * 0.5F;
    }

    static int color(int rgb, float alpha) {
        return Math.round(255F * Mth.clamp(alpha, 0F, 1F)) << 24 | (rgb & 0xFFFFFF);
    }

    private static Vec3 constellationStarPos(Vec3 center, StarLocation star, double halfGrid, double scale,
                                             double cosSpin, double sinSpin) {
        double localX = (star.x() - halfGrid) * scale;
        double localZ = (star.y() - halfGrid) * scale;
        double rotX = localX * cosSpin - localZ * sinSpin;
        double rotZ = localX * sinSpin + localZ * cosSpin;
        return center.add(rotX, 0.0, rotZ);
    }

    private static void drawCompactFieldStar(VertexConsumer vertices, Vec3 center, Vec3 right, Vec3 up,
                                             double radius, int rgb, float alpha) {
        if (alpha <= 0.01F || radius <= 1.0E-4) return;
        int red = (rgb >> 16) & 0xFF;
        int green = (rgb >> 8) & 0xFF;
        int blue = rgb & 0xFF;
        int coreColor = FastColor.ARGB32.color(Mth.clamp(Math.round(alpha * 255F), 0, 255),
                Math.min(255, red + 55), Math.min(255, green + 55), Math.min(255, blue + 55));
        int edgeColor = FastColor.ARGB32.color(0, red, green, blue);
        float centerX = (float) center.x;
        float centerY = (float) center.y;
        float centerZ = (float) center.z;
        float rightX = (float) (right.x * radius);
        float rightY = (float) (right.y * radius);
        float rightZ = (float) (right.z * radius);
        float upX = (float) (up.x * radius);
        float upY = (float) (up.y * radius);
        float upZ = (float) (up.z * radius);

        vertices.addVertex(centerX, centerY, centerZ).setColor(coreColor);
        vertices.addVertex(centerX + rightX, centerY + rightY, centerZ + rightZ).setColor(edgeColor);
        vertices.addVertex(centerX + upX, centerY + upY, centerZ + upZ).setColor(edgeColor);

        vertices.addVertex(centerX, centerY, centerZ).setColor(coreColor);
        vertices.addVertex(centerX + upX, centerY + upY, centerZ + upZ).setColor(edgeColor);
        vertices.addVertex(centerX - rightX, centerY - rightY, centerZ - rightZ).setColor(edgeColor);

        vertices.addVertex(centerX, centerY, centerZ).setColor(coreColor);
        vertices.addVertex(centerX - rightX, centerY - rightY, centerZ - rightZ).setColor(edgeColor);
        vertices.addVertex(centerX - upX, centerY - upY, centerZ - upZ).setColor(edgeColor);

        vertices.addVertex(centerX, centerY, centerZ).setColor(coreColor);
        vertices.addVertex(centerX - upX, centerY - upY, centerZ - upZ).setColor(edgeColor);
        vertices.addVertex(centerX + rightX, centerY + rightY, centerZ + rightZ).setColor(edgeColor);
    }

    private static FieldStar[] buildFieldStars() {
        Random random = new Random(0x4C4942524132L);
        FieldStar[] stars = new FieldStar[FIELD_STAR_COUNT];
        int[] palette = {
                0xFFFFFF,
                0xF4F9FF,
                0xFFFBF0,
                0xF3EEFF,
                0xE6F2FF,
                0xFBF3E0
        };
        double innerSq = LIBRA_CLEAR_RADIUS * LIBRA_CLEAR_RADIUS;
        double outerSq = (DISK_OUTER_RADIUS - 0.55) * (DISK_OUTER_RADIUS - 0.55);
        double goldenAngle = Math.PI * (3.0 - Math.sqrt(5.0));

        for (int i = 0; i < FIELD_STAR_COUNT; i++) {
            double fraction = (i + 0.5 + (random.nextDouble() - 0.5) * 0.72) / FIELD_STAR_COUNT;
            double radius = Math.sqrt(Mth.lerp(Mth.clamp(fraction, 0.005, 0.995), innerSq, outerSq));
            double theta = i * goldenAngle + (random.nextDouble() - 0.5) * 0.52;
            double x = Math.cos(theta) * radius;
            double z = Math.sin(theta) * radius;
            double yOffset = (random.nextDouble() - 0.5) * 0.24;
            boolean bright = random.nextDouble() < 0.15;
            double size = bright ? (0.068 + random.nextDouble() * 0.026) : (0.028 + random.nextDouble() * 0.028);
            int color = palette[random.nextInt(palette.length)];
            float phase = random.nextFloat() * Mth.TWO_PI;
            float speed = 0.030F + random.nextFloat() * 0.068F;
            stars[i] = new FieldStar(x, yOffset, z, size, color, phase, speed, bright);
        }
        return stars;
    }

    private static int[][] buildFieldWhispers(FieldStar[] stars) {
        List<int[]> pairs = new ArrayList<>();
        for (int i = 0; i < stars.length && pairs.size() < 22; i++) {
            if (!stars[i].bright) continue;
            int best = -1;
            double bestDistSq = 15.0;
            for (int j = i + 1; j < stars.length; j++) {
                double dx = stars[i].x - stars[j].x;
                double dz = stars[i].z - stars[j].z;
                double distSq = dx * dx + dz * dz;
                if (distSq > 2.4 && distSq < bestDistSq) {
                    bestDistSq = distSq;
                    best = j;
                }
            }
            if (best >= 0) {
                pairs.add(new int[]{i, best});
            }
        }
        return pairs.toArray(new int[0][]);
    }

    private record FieldStar(double x, double yOffset, double z, double size, int color,
                             float phase, float twinkleSpeed, boolean bright) {
    }
}
