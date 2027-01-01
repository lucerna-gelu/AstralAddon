package com.fly.astraladdon.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class StarlightDrawUtil {

    private static final int DEFAULT_RING_SEGMENTS = 64;
    private static final int IMPACT_RING_SEGMENTS = 96;
    private static final double[] RING_COS = new double[DEFAULT_RING_SEGMENTS];
    private static final double[] RING_SIN = new double[DEFAULT_RING_SEGMENTS];
    private static final double[] IMPACT_COS = new double[IMPACT_RING_SEGMENTS];
    private static final double[] IMPACT_SIN = new double[IMPACT_RING_SEGMENTS];

    static {
        for (int i = 0; i < DEFAULT_RING_SEGMENTS; i++) {
            double angle = i * Math.TAU / DEFAULT_RING_SEGMENTS;
            RING_COS[i] = Math.cos(angle);
            RING_SIN[i] = Math.sin(angle);
        }
        for (int i = 0; i < IMPACT_RING_SEGMENTS; i++) {
            double angle = i * Math.TAU / IMPACT_RING_SEGMENTS;
            IMPACT_COS[i] = Math.cos(angle);
            IMPACT_SIN[i] = Math.sin(angle);
        }
    }

    public static int color(int rgb, float alpha) {
        return Math.round(255F * Mth.clamp(alpha, 0F, 1F)) << 24 | (rgb & 0xFFFFFF);
    }

    public static int shadeColor(int rgb, float brightness) {
        int red = Mth.clamp(Math.round(((rgb >> 16) & 0xFF) * brightness), 0, 255);
        int green = Mth.clamp(Math.round(((rgb >> 8) & 0xFF) * brightness), 0, 255);
        int blue = Mth.clamp(Math.round((rgb & 0xFF) * brightness), 0, 255);
        return (red << 16) | (green << 8) | blue;
    }

    public static float easeInCubic(float t) {
        float clamped = Mth.clamp(t, 0F, 1F);
        return clamped * clamped * clamped;
    }

    public static float easeOutCubic(float t) {
        float inv = 1F - Mth.clamp(t, 0F, 1F);
        return 1F - inv * inv * inv;
    }

    public static float easeInOutCubic(float t) {
        float clamped = Mth.clamp(t, 0F, 1F);
        return clamped < 0.5F
                ? 4F * clamped * clamped * clamped
                : 1F - (float) Math.pow(-2F * clamped + 2F, 3) * 0.5F;
    }

    public static float smoothstep(float edge0, float edge1, float value) {
        float t = Mth.clamp((value - edge0) / (edge1 - edge0), 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    public static Vec3 bezier(Vec3 p0, Vec3 p1, Vec3 p2, double t) {
        double inv = 1.0D - t;
        return new Vec3(
                inv * inv * p0.x + 2.0D * inv * t * p1.x + t * t * p2.x,
                inv * inv * p0.y + 2.0D * inv * t * p1.y + t * t * p2.y,
                inv * inv * p0.z + 2.0D * inv * t * p1.z + t * t * p2.z);
    }

    public static Vec3 horizontalRight(Vec3 look) {
        Vec3 right = new Vec3(-look.z, 0.0D, look.x);
        return right.lengthSqr() < 1.0E-4D ? new Vec3(1.0D, 0.0D, 0.0D) : right.normalize();
    }

    public static Vec3 ribbonSide(Vec3 direction, Vec3 viewDir) {
        Vec3 side = direction.cross(viewDir);
        if (side.lengthSqr() < 1.0E-6D) {
            side = new Vec3(-direction.z, 0.0D, direction.x);
            if (side.lengthSqr() < 1.0E-6D) {
                return new Vec3(1.0D, 0.0D, 0.0D);
            }
        }
        return side.normalize();
    }

    public static void addQuad(VertexConsumer vertices, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                               int colorA, int colorB, int colorC, int colorD) {
        vertices.addVertex((float) a.x, (float) a.y, (float) a.z).setColor(colorA);
        vertices.addVertex((float) b.x, (float) b.y, (float) b.z).setColor(colorB);
        vertices.addVertex((float) c.x, (float) c.y, (float) c.z).setColor(colorC);
        vertices.addVertex((float) d.x, (float) d.y, (float) d.z).setColor(colorD);
    }

    public static void addBillboardQuad(VertexConsumer vertices, PoseStack.Pose pose,
                                        float radius, float uvMax, int argb) {
        vertices.addVertex(pose, -radius, -radius, 0F).setUv(0F, uvMax).setColor(argb);
        vertices.addVertex(pose, radius, -radius, 0F).setUv(uvMax, uvMax).setColor(argb);
        vertices.addVertex(pose, radius, radius, 0F).setUv(uvMax, 0F).setColor(argb);
        vertices.addVertex(pose, -radius, radius, 0F).setUv(0F, 0F).setColor(argb);
    }

    public static void drawWaveRing(VertexConsumer vertices, Vec3 center, double radius,
                                    double innerTrail, double outerTrail, double crestHeight,
                                    int rgb, float peakAlpha) {
        if (peakAlpha <= 0.008F) return;
        double inner = Math.max(0.06D, radius - innerTrail);
        double outer = radius + outerTrail;
        float red = ((rgb >> 16) & 0xFF) / 255F;
        float green = ((rgb >> 8) & 0xFF) / 255F;
        float blue = (rgb & 0xFF) / 255F;
        float innerY = (float) (center.y + 0.04D);
        float crestY = (float) (center.y + crestHeight);
        float outerY = (float) (center.y + 0.06D);

        for (int i = 0; i < DEFAULT_RING_SEGMENTS; i++) {
            int next = (i + 1) % DEFAULT_RING_SEGMENTS;
            double c0 = RING_COS[i];
            double s0 = RING_SIN[i];
            double c1 = RING_COS[next];
            double s1 = RING_SIN[next];

            drawWaveStrip(vertices, center.x, center.z, c0, s0, c1, s1,
                    inner, innerY, innerY, red, green, blue, 0F,
                    radius, crestY, crestY, red, green, blue, peakAlpha);
            drawWaveStrip(vertices, center.x, center.z, c0, s0, c1, s1,
                    radius, crestY, crestY, red, green, blue, peakAlpha,
                    outer, outerY, outerY, red, green, blue, 0F);
        }
    }

    public static void drawImpactWaveRing(VertexConsumer vertices, Vec3 center, double radius,
                                          double wakeRadius, double shoulderRadius, double outerRadius,
                                          double crestHeight, double curtainHeight, double curtainRadius,
                                          int rgb, float peakAlpha) {
        if (peakAlpha <= 0.008F) return;
        float red = ((rgb >> 16) & 0xFF) / 255F;
        float green = ((rgb >> 8) & 0xFF) / 255F;
        float blue = (rgb & 0xFF) / 255F;
        double wakeY = center.y + 0.15D;
        double shoulderY = center.y + 0.16D;
        double crestY = center.y + crestHeight;
        double outerY = center.y + 0.20D;
        double curtainY = center.y + curtainHeight;
        float shoulderAlpha = peakAlpha * (0.32F / 0.95F);
        float curtainAlpha = peakAlpha * (0.72F / 0.95F);

        for (int i = 0; i < IMPACT_RING_SEGMENTS; i++) {
            int next = (i + 1) % IMPACT_RING_SEGMENTS;
            double c0 = IMPACT_COS[i];
            double s0 = IMPACT_SIN[i];
            double c1 = IMPACT_COS[next];
            double s1 = IMPACT_SIN[next];

            drawWaveStrip(vertices, center.x, center.z, c0, s0, c1, s1,
                    wakeRadius, wakeY, wakeY, red, green, blue, 0F,
                    shoulderRadius, shoulderY, shoulderY, red, green, blue, shoulderAlpha);
            drawWaveStrip(vertices, center.x, center.z, c0, s0, c1, s1,
                    shoulderRadius, shoulderY, shoulderY, red, green, blue, shoulderAlpha,
                    radius, crestY, crestY, red, green, blue, peakAlpha);
            drawWaveStrip(vertices, center.x, center.z, c0, s0, c1, s1,
                    radius, crestY, crestY, red, green, blue, peakAlpha,
                    outerRadius, outerY, outerY, red, green, blue, 0F);
            if (curtainHeight > crestHeight + 0.04D) {
                drawWaveStrip(vertices, center.x, center.z, c0, s0, c1, s1,
                        radius, crestY, crestY, red, green, blue, curtainAlpha,
                        curtainRadius, curtainY, curtainY, red, green, blue, 0F);
            }
        }
    }

    public static void drawWaveStrip(VertexConsumer vertices, double cx, double cz,
                                     double c0, double s0, double c1, double s1,
                                     double rIn, double yIn0, double yIn1,
                                     float crIn, float cgIn, float cbIn, float aIn,
                                     double rOut, double yOut0, double yOut1,
                                     float crOut, float cgOut, float cbOut, float aOut) {
        vertices.addVertex((float) (cx + c0 * rIn), (float) yIn0, (float) (cz + s0 * rIn))
                .setColor(crIn, cgIn, cbIn, aIn);
        vertices.addVertex((float) (cx + c1 * rIn), (float) yIn1, (float) (cz + s1 * rIn))
                .setColor(crIn, cgIn, cbIn, aIn);
        vertices.addVertex((float) (cx + c1 * rOut), (float) yOut1, (float) (cz + s1 * rOut))
                .setColor(crOut, cgOut, cbOut, aOut);
        vertices.addVertex((float) (cx + c0 * rOut), (float) yOut0, (float) (cz + s0 * rOut))
                .setColor(crOut, cgOut, cbOut, aOut);
    }

    public static void drawTaperedRibbon(VertexConsumer vertices, List<Vec3> relativePoints,
                                         double outerWidth, double coreWidth,
                                         int outerRgb, int coreRgb, float alpha) {
        int count = relativePoints.size();
        if (count < 2 || alpha <= 0.008F) return;
        for (int i = 0; i < count - 1; i++) {
            float startFrac = i / (float) (count - 1);
            float endFrac = (i + 1) / (float) (count - 1);
            float startScale = Mth.sin(startFrac * Mth.PI);
            float endScale = Mth.sin(endFrac * Mth.PI);
            Vec3 start = relativePoints.get(i);
            Vec3 end = relativePoints.get(i + 1);
            Vec3 dir = end.subtract(start);
            if (dir.lengthSqr() < 1.0E-8D) continue;
            Vec3 side = ribbonSide(dir, start.scale(-1.0D));
            StarRainTrail.strip(vertices, start, end,
                    side.scale(outerWidth * startScale), side.scale(outerWidth * endScale),
                    outerRgb, alpha * 0.56F * startScale, alpha * 0.56F * endScale);
            if (coreWidth > 0.0D) {
                StarRainTrail.strip(vertices, start, end,
                        side.scale(coreWidth * startScale), side.scale(coreWidth * endScale),
                        coreRgb, alpha * 0.90F * startScale, alpha * 0.90F * endScale);
            }
        }
    }
}
