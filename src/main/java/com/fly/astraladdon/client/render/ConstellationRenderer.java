package com.fly.astraladdon.client.render;

import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class ConstellationRenderer {

    public static final RenderType TYPE = RenderTypesAA.TRIANGLES_XRAY;

    private static final int WHITE = 0xFFFFFF;
    private static final int LINE_STEPS = 12;
    private static final double LINE_WIDTH_SCALE = 0.70;
    private static final Vec3[] STAR_OUTLINE = buildStarOutline();

    public static void star(VertexConsumer vertices, Vec3 point, Vec3 right, Vec3 up, double radius,
                            int glowColor, float alpha) {
        star(vertices, point, right, up, radius, glowColor, alpha, 0F);
    }

    public static void star(VertexConsumer vertices, Vec3 point, Vec3 right, Vec3 up, double radius,
                            int glowColor, float alpha, float flare) {
        star(vertices, point, right, up, radius, glowColor, alpha, flare, 0F, 1);
    }

    public static void star(VertexConsumer vertices, Vec3 point, Vec3 right, Vec3 up, double radius,
                            int glowColor, float alpha, float flare, float rotation) {
        star(vertices, point, right, up, radius, glowColor, alpha, flare, rotation, 1);
    }

    public static void star(VertexConsumer vertices, Vec3 point, Vec3 right, Vec3 up, double radius,
                            int glowColor, float alpha, float flare, float rotation, int stride) {
        if (alpha <= 0.004F || radius <= 1.0E-5D) return;
        Vec3 drawRight = right;
        Vec3 drawUp = up;
        if (Math.abs(rotation) > 1.0E-4F) {
            double cos = Math.cos(rotation);
            double sin = Math.sin(rotation);
            drawRight = right.scale(cos).add(up.scale(sin));
            drawUp = up.scale(cos).subtract(right.scale(sin));
        }
        int step = Math.max(1, stride);
        flare = Mth.clamp(flare, 0F, 1F);
        // Halo radii are scaled relative to the white core so flare can expand independently of base size.
        if (flare > 0F) {
            double outer = radius * Mth.lerp(flare, 13.0 / 7.0, 21.0 / 9.0);
            starLayer(vertices, point, drawRight, drawUp, outer * 1.24, glowColor, alpha * flare * 0.13F, 0F, step);
            starLayer(vertices, point, drawRight, drawUp, outer, glowColor, alpha * flare / 6F, 0.18F, step);
        }
        starLayer(vertices, point, drawRight, drawUp, radius * Mth.lerp(flare, 13.0 / 7.0, 17.0 / 9.0),
                glowColor, alpha * 0.25F, 0.34F * flare, step);
        starLayer(vertices, point, drawRight, drawUp, radius * Mth.lerp(flare, 10.0 / 7.0, 13.0 / 9.0),
                glowColor, alpha * 0.50F, Mth.lerp(flare, 0.25F, 0.62F), step);
        starLayer(vertices, point, drawRight, drawUp, radius, WHITE, alpha, Mth.lerp(flare, 0.85F, 1.0F), step);
    }

    public static void star(VertexConsumer vertices, PoseStack.Pose pose, double radius,
                            int glowColor, float alpha, float flare) {
        if (alpha <= 0.004F || radius <= 1.0E-5D) return;
        flare = Mth.clamp(flare, 0F, 1F);
        if (flare > 0F) {
            double outer = radius * Mth.lerp(flare, 13.0 / 7.0, 21.0 / 9.0);
            starLayerPose(vertices, pose, outer * 1.24, glowColor, alpha * flare * 0.13F, 0F);
            starLayerPose(vertices, pose, outer, glowColor, alpha * flare / 6F, 0.18F);
        }
        starLayerPose(vertices, pose, radius * Mth.lerp(flare, 13.0 / 7.0, 17.0 / 9.0),
                glowColor, alpha * 0.25F, 0.34F * flare);
        starLayerPose(vertices, pose, radius * Mth.lerp(flare, 10.0 / 7.0, 13.0 / 9.0),
                glowColor, alpha * 0.50F, Mth.lerp(flare, 0.25F, 0.62F));
        starLayerPose(vertices, pose, radius, WHITE, alpha, Mth.lerp(flare, 0.85F, 1.0F));
    }

    public static void horizontalRing(VertexConsumer vertices, Vec3 center, double radius,
                                      double coreWidth, double featherScale, int glowColor,
                                      float alpha, int segments) {
        if (alpha <= 0.008F || radius <= 1.0E-4D || segments < 8) return;
        Vec3[] points = new Vec3[segments];
        for (int i = 0; i < segments; i++) {
            double angle = i * Math.TAU / segments;
            points[i] = new Vec3(center.x + Math.cos(angle) * radius, center.y, center.z + Math.sin(angle) * radius);
        }
        spectralCurve(vertices, points, true, coreWidth, featherScale, glowColor, alpha, false);
    }

    public static void connection(VertexConsumer vertices, Vec3 from, Vec3 to, double radius,
                                  int glowColor, float progress, float alpha, float flare) {
        Vec3 span = to.subtract(from);
        Vec3 normal = span.cross(from.add(to)).normalize();
        if (normal.lengthSqr() == 0.0 || progress <= 0F) return;
        flare = Mth.clamp(flare, 0F, 1F);
        double unit = radius / 7.0 * LINE_WIDTH_SCALE;
        if (flare > 0F) {
            ribbon(vertices, from, span, normal, unit * 1.20, unit * 4.5, progress,
                    false, color(glowColor, alpha * flare * 0.36F));
        }
        int stroke = FastColor.ARGB32.lerp(flare, glowColor, WHITE);
        ribbon(vertices, from, span, normal, unit * Mth.lerp(flare, 0.6, 1.25), 0.0, progress,
                false, color(stroke, alpha * Mth.lerp(flare, 0.70F, 0.92F)));
        ribbon(vertices, from, span, normal, unit * Mth.lerp(flare, 0.9, 1.75), unit * 0.55, progress,
                true, color(WHITE, alpha));
    }

    public static void spectralCorner(VertexConsumer vertices, Vec3 point, Vec3 right, Vec3 up,
                                      double radius, int glowColor, float alpha, boolean near) {
        int stride = near ? 2 : 4;
        starLayer(vertices, point, right, up, radius * 1.8, glowColor, alpha * 0.42F, 0F, stride);
        starLayer(vertices, point, right, up, radius, WHITE, alpha, 0.92F, stride);
    }

    public static void spectralDrop(VertexConsumer vertices, Vec3 top, Vec3 right, int glowColor, float alpha) {
        Vec3 tip = top.add(0.0, -0.5, 0.0);
        Vec3 core = right.scale(0.014);
        Vec3 halo = right.scale(0.050);
        int tint = color(glowColor, alpha * 0.64F);
        vertex(vertices, top.subtract(halo), glowColor);
        vertex(vertices, top.subtract(core), tint);
        vertex(vertices, tip, glowColor);
        vertex(vertices, top.subtract(core), color(WHITE, alpha));
        vertex(vertices, top.add(core), color(WHITE, alpha));
        vertex(vertices, tip, WHITE);
        vertex(vertices, top.add(core), tint);
        vertex(vertices, top.add(halo), glowColor);
        vertex(vertices, tip, glowColor);
    }

    public static void spectralCurve(VertexConsumer vertices, Vec3[] points, boolean closed,
                                     double coreWidth, double featherScale, int glowColor,
                                     float alpha, boolean taperEnds) {
        int count = points.length;
        if (count < 2 || alpha < 0.01F) return;
        int clear = glowColor & 0xFFFFFF;
        int tint = color(glowColor, alpha * 0.64F);
        int core = color(WHITE, alpha);
        double minTip = coreWidth * 0.10;

        Vec3[] normals = new Vec3[count];
        for (int i = 0; i < count; i++) {
            Vec3 prev = i > 0 ? points[i - 1] : (closed ? points[count - 1] : points[0]);
            Vec3 next = i + 1 < count ? points[i + 1] : (closed ? points[0] : points[count - 1]);
            Vec3 tangent = next.subtract(prev);
            Vec3 normal = tangent.cross(points[i]);
            double lenSqr = normal.lengthSqr();
            normals[i] = lenSqr > 1.0E-8 ? normal.scale(1.0 / Math.sqrt(lenSqr)) : Vec3.ZERO;
        }

        int segCount = closed ? count : count - 1;
        for (int i = 0; i < segCount; i++) {
            int nextIndex = (i + 1) % count;
            Vec3 start = points[i];
            Vec3 end = points[nextIndex];
            Vec3 startNormal = normals[i];
            Vec3 endNormal = normals[nextIndex];
            if (startNormal.lengthSqr() == 0.0 || endNormal.lengthSqr() == 0.0) continue;
            if (startNormal.dot(endNormal) < 0.0) {
                endNormal = endNormal.scale(-1.0);
            }

            double startTaper = taperEnds ? Math.sin(Math.PI * i / (double) segCount) : 1.0;
            double endTaper = taperEnds ? Math.sin(Math.PI * (i + 1) / (double) segCount) : 1.0;
            double startWidth = taperEnds ? Math.max(coreWidth * startTaper, minTip) : coreWidth;
            double endWidth = taperEnds ? Math.max(coreWidth * endTaper, minTip) : coreWidth;

            Vec3 startOffset = startNormal.scale(startWidth);
            Vec3 endOffset = endNormal.scale(endWidth);
            Vec3 startFeather = startOffset.scale(featherScale);
            Vec3 endFeather = endOffset.scale(featherScale);

            Vec3 startLeft = start.subtract(startOffset);
            Vec3 startRight = start.add(startOffset);
            Vec3 endRight = end.add(endOffset);
            Vec3 endLeft = end.subtract(endOffset);

            if (taperEnds) {
                float startAlpha = (float) Math.max(0.05, startTaper);
                float endAlpha = (float) Math.max(0.05, endTaper);
                int startTint = color(glowColor, alpha * 0.64F * startAlpha);
                int endTint = color(glowColor, alpha * 0.64F * endAlpha);
                int startCore = color(WHITE, alpha * startAlpha);
                int endCore = color(WHITE, alpha * endAlpha);
                quadGrad(vertices, startLeft.subtract(startFeather), startLeft, endLeft, endLeft.subtract(endFeather),
                        clear, startTint, endTint, clear);
                quadGrad(vertices, startRight, startRight.add(startFeather), endRight.add(endFeather), endRight,
                        startTint, clear, clear, endTint);
                quadGrad(vertices, startLeft, startRight, endRight, endLeft,
                        startCore, startCore, endCore, endCore);
            } else {
                quad(vertices, startLeft.subtract(startFeather), startLeft, endLeft, endLeft.subtract(endFeather),
                        clear, tint);
                quad(vertices, startRight, startRight.add(startFeather), endRight.add(endFeather), endRight,
                        tint, clear);
                quad(vertices, startLeft, startRight, endRight, endLeft, core, core);
            }
        }
    }

    public static void spectralConnection(VertexConsumer vertices, Vec3 from, Vec3 to,
                                          int glowColor, float alpha, boolean near) {
        Vec3 normal = from.cross(to).normalize();
        if (normal.lengthSqr() == 0.0 || alpha < 0.01F) return;
        double width = near ? 0.014 : 0.016;
        int tint = color(glowColor, alpha * 0.64F);
        int core = color(WHITE, alpha);
        int steps = near ? 4 : 2;
        Vec3 current = from;
        Vec3 halfWidth = normal.scale(width);
        double softness = near ? 2.6 : 1.65;
        Vec3 feather = halfWidth.scale(softness);
        for (int i = 1; i <= steps; i++) {
            double progress = (double) i / steps;
            Vec3 nextPoint = i == steps ? to : from.lerp(to, progress);
            // Pinch toward the midpoint while keeping a continuous central thread.
            Vec3 nextHalfWidth = normal.scale(width * (1.0 - 0.62 * Math.sin(Math.PI * progress)));
            Vec3 nextFeather = nextHalfWidth.scale(softness);
            Vec3 startLeft = current.subtract(halfWidth);
            Vec3 startRight = current.add(halfWidth);
            Vec3 endRight = nextPoint.add(nextHalfWidth);
            Vec3 endLeft = nextPoint.subtract(nextHalfWidth);
            quad(vertices, startLeft.subtract(feather), startLeft, endLeft, endLeft.subtract(nextFeather), glowColor, tint);
            quad(vertices, startRight, startRight.add(feather), endRight.add(nextFeather), endRight, tint, glowColor);
            quad(vertices, startLeft, startRight, endRight, endLeft, core, core);
            current = nextPoint;
            halfWidth = nextHalfWidth;
            feather = nextFeather;
        }
    }

    private static void ribbon(VertexConsumer vertices, Vec3 from, Vec3 span, Vec3 normal, double width,
                               double featherWidth, float progress, boolean tapered, int tint) {
        Vec3 previousCenter = from;
        double tipWidth = width * 0.1;
        Vec3 previousOffset = normal.scale(tapered ? tipWidth : width);
        Vec3 feather = normal.scale(featherWidth);
        int clear = tint & 0xFFFFFF;
        int steps = Mth.ceil(progress * LINE_STEPS);
        for (int step = 1; step <= steps; step++) {
            double fraction = Math.min((double) step / LINE_STEPS, progress);
            Vec3 center = from.add(span.scale(fraction));
            Vec3 offset = normal.scale(tapered ? Math.max(width * Math.sin(Math.PI * fraction), tipWidth) : width);
            Vec3 startLeft = previousCenter.subtract(previousOffset);
            Vec3 startRight = previousCenter.add(previousOffset);
            Vec3 endRight = center.add(offset);
            Vec3 endLeft = center.subtract(offset);
            quad(vertices, startLeft, startRight, endRight, endLeft, tint, tint);
            if (featherWidth > 0.0) {
                quad(vertices, startLeft.subtract(feather), startLeft, endLeft, endLeft.subtract(feather), clear, tint);
                quad(vertices, startRight, startRight.add(feather), endRight.add(feather), endRight, tint, clear);
            }
            previousCenter = center;
            previousOffset = offset;
        }
    }

    private static void starLayer(VertexConsumer vertices, Vec3 point, Vec3 right, Vec3 up, double radius,
                                  int rgb, float alpha, float edgeAlpha) {
        starLayer(vertices, point, right, up, radius, rgb, alpha, edgeAlpha, 1);
    }

    private static void starLayer(VertexConsumer vertices, Vec3 point, Vec3 right, Vec3 up, double radius,
                                  int rgb, float alpha, float edgeAlpha, int stride) {
        int centerTint = color(rgb, alpha);
        int edgeTint = color(rgb, alpha * edgeAlpha);
        Vec3 previous = starPoint(point, right, up, STAR_OUTLINE[0], radius);
        for (int i = stride; i < STAR_OUTLINE.length; i += stride) {
            Vec3 next = starPoint(point, right, up, STAR_OUTLINE[i], radius);
            vertex(vertices, point, centerTint);
            vertex(vertices, previous, edgeTint);
            vertex(vertices, next, edgeTint);
            previous = next;
        }
    }

    private static void starLayerPose(VertexConsumer vertices, PoseStack.Pose pose, double radius,
                                      int rgb, float alpha, float edgeAlpha) {
        int centerTint = color(rgb, alpha);
        int edgeTint = color(rgb, alpha * edgeAlpha);
        Vec3 prev = STAR_OUTLINE[0];
        for (int i = 1; i < STAR_OUTLINE.length; i++) {
            Vec3 next = STAR_OUTLINE[i];
            vertices.addVertex(pose, 0F, 0F, 0F).setColor(centerTint);
            vertices.addVertex(pose, (float) (prev.x * radius), (float) (prev.y * radius), 0F).setColor(edgeTint);
            vertices.addVertex(pose, (float) (next.x * radius), (float) (next.y * radius), 0F).setColor(edgeTint);
            prev = next;
        }
    }

    private static Vec3 starPoint(Vec3 origin, Vec3 right, Vec3 up, Vec3 point, double radius) {
        return origin.add(right.scale(point.x * radius)).add(up.scale(point.y * radius));
    }

    private static Vec3[] buildStarOutline() {
        int stepsPerCurve = 8;
        Vec3[] outline = new Vec3[4 * stepsPerCurve + 1];
        for (int i = 0; i < stepsPerCurve; i++) {
            double fraction = i / (double) stepsPerCurve;
            // Quadratic Bezier from the top tip to the right tip with the center as control point.
            double x = fraction * fraction;
            double y = (1.0 - fraction) * (1.0 - fraction);
            outline[i] = new Vec3(x, y, 0.0);
            outline[stepsPerCurve + i] = new Vec3(y, -x, 0.0);
            outline[2 * stepsPerCurve + i] = new Vec3(-x, -y, 0.0);
            outline[3 * stepsPerCurve + i] = new Vec3(-y, x, 0.0);
        }
        outline[outline.length - 1] = outline[0];
        return outline;
    }

    private static void vertex(VertexConsumer vertices, Vec3 point, int tint) {
        vertices.addVertex((float) point.x, (float) point.y, (float) point.z).setColor(tint);
    }

    private static void quad(VertexConsumer vertices, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int nearTint, int farTint) {
        vertex(vertices, a, nearTint);
        vertex(vertices, b, farTint);
        vertex(vertices, c, farTint);
        vertex(vertices, a, nearTint);
        vertex(vertices, c, farTint);
        vertex(vertices, d, nearTint);
    }

    private static void quadGrad(VertexConsumer vertices, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                 int colorA, int colorB, int colorC, int colorD) {
        vertex(vertices, a, colorA);
        vertex(vertices, b, colorB);
        vertex(vertices, c, colorC);
        vertex(vertices, a, colorA);
        vertex(vertices, c, colorC);
        vertex(vertices, d, colorD);
    }

    private static int color(int rgb, float alpha) {
        return Math.round(255 * Mth.clamp(alpha, 0F, 1F)) << 24 | (rgb & 0xFFFFFF);
    }
}
