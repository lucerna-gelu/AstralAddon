package com.fly.astraladdon.client.render;

import com.fly.astraladdon.AstralAddon;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class ConstellationRenderer {
    public static final RenderType TYPE = RenderType.create(AstralAddon.key("constellation").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 8192, false, false,
            RenderTypeBuilder.builder().shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture().disableDepth().disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).build());

    private static final int WHITE = 0xFFFFFF;
    private static final int LINE_STEPS = 12;
    private static final double LINE_WIDTH_SCALE = 0.70;
    private static final Vec3[] STAR_OUTLINE = buildStarOutline();

    private ConstellationRenderer() {}

    public static void star(VertexConsumer vertices, Vec3 point, Vec3 right, Vec3 up, double radius,
                            int glowColor, float alpha) {
        star(vertices, point, right, up, radius, glowColor, alpha, 0F);
    }

    public static void star(VertexConsumer vertices, Vec3 point, Vec3 right, Vec3 up, double radius,
                            int glowColor, float alpha, float flare) {
        flare = Mth.clamp(flare, 0F, 1F);
        // Wallpaper radii relative to its white core: 7/10/13 at rest and 9/13/17/21 on hover.
        // The caller supplies the white core radius, so the halo can breathe independently of size.
        if (flare > 0) {
            double outer = radius * Mth.lerp(flare, 13.0 / 7.0, 21.0 / 9.0);
            starLayer(vertices, point, right, up, outer * 1.24, glowColor, alpha * flare * 0.13F, 0.0F);
            starLayer(vertices, point, right, up, outer, glowColor, alpha * flare / 6F, 0.18F);
        }
        starLayer(vertices, point, right, up, radius * Mth.lerp(flare, 13.0 / 7.0, 17.0 / 9.0),
                glowColor, alpha * 0.25F, 0.34F * flare);
        starLayer(vertices, point, right, up, radius * Mth.lerp(flare, 10.0 / 7.0, 13.0 / 9.0),
                glowColor, alpha * 0.50F, Mth.lerp(flare, 0.25F, 0.62F));
        starLayer(vertices, point, right, up, radius, WHITE, alpha, Mth.lerp(flare, 0.85F, 1.0F));
    }

    public static void connection(VertexConsumer vertices, Vec3 from, Vec3 to, double radius,
                                  int glowColor, float progress, float alpha, float flare) {
        Vec3 span = to.subtract(from);
        Vec3 normal = span.cross(from.add(to)).normalize();
        if (normal.lengthSqr() == 0 || progress <= 0) return;
        flare = Mth.clamp(flare, 0F, 1F);
        double unit = radius / 7.0 * LINE_WIDTH_SCALE;
        // Canvas hover doubles the glow blur, turns the stroke white and widens the tapered core.
        if (flare > 0) {
            ribbon(vertices, from, span, normal, unit * 1.20, unit * 4.5, progress,
                    false, color(glowColor, alpha * flare * 0.36F));
        }
        int stroke = FastColor.ARGB32.lerp(flare, glowColor, WHITE);
        ribbon(vertices, from, span, normal, unit * Mth.lerp(flare, 0.6, 1.25), 0.0, progress,
                false, color(stroke, alpha * Mth.lerp(flare, 0.70F, 0.92F)));
        ribbon(vertices, from, span, normal, unit * Mth.lerp(flare, 0.9, 1.75), unit * 0.55, progress,
                true, color(WHITE, alpha));
    }

    /** Four curved tips like the full constellation star, sampled more sparsely at small joints. */
    public static void spectralCorner(VertexConsumer vertices, Vec3 point, Vec3 right, Vec3 up,
                                      double radius, int glowColor, float alpha, boolean near) {
        int stride = near ? 2 : 4;
        starLayer(vertices, point, right, up, radius * 1.8, glowColor, alpha * 0.42f, 0, stride);
        starLayer(vertices, point, right, up, radius, WHITE, alpha, 0.92f, stride);
    }

    /** A single strand fading to a transparent point half a block below the upper star. */
    public static void spectralDrop(VertexConsumer vertices, Vec3 top, Vec3 right, int glowColor, float alpha) {
        Vec3 tip = top.add(0, -0.5, 0);
        Vec3 core = right.scale(0.014);
        Vec3 halo = right.scale(0.050);
        int tint = color(glowColor, alpha * 0.64f);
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

    /**
     * Draws a smooth death-constellation-styled curved ribbon (closed circle/ring or open arc)
     * with a crisp white core flanked by feathered colored glow wings.
     */
    public static void spectralCurve(VertexConsumer vertices, Vec3[] points, boolean closed,
                                     double coreWidth, double featherScale, int glowColor,
                                     float alpha, boolean taperEnds) {
        int n = points.length;
        if (n < 2 || alpha < 0.01F) return;
        int clear = glowColor & 0xFFFFFF;
        int tint = color(glowColor, alpha * 0.64F);
        int core = color(WHITE, alpha);
        double minTip = coreWidth * 0.10;

        Vec3[] normals = new Vec3[n];
        for (int i = 0; i < n; i++) {
            Vec3 prev = i > 0 ? points[i - 1] : (closed ? points[n - 1] : points[0]);
            Vec3 next = i + 1 < n ? points[i + 1] : (closed ? points[0] : points[n - 1]);
            Vec3 tangent = next.subtract(prev);
            Vec3 normal = tangent.cross(points[i]);
            double lenSqr = normal.lengthSqr();
            normals[i] = lenSqr > 1.0E-8 ? normal.scale(1.0 / Math.sqrt(lenSqr)) : Vec3.ZERO;
        }

        int segCount = closed ? n : n - 1;
        for (int i = 0; i < segCount; i++) {
            int j = (i + 1) % n;
            Vec3 p0 = points[i], p1 = points[j];
            Vec3 n0 = normals[i], n1 = normals[j];
            if (n0.lengthSqr() == 0.0 || n1.lengthSqr() == 0.0) continue;
            if (n0.dot(n1) < 0.0) n1 = n1.scale(-1.0);

            double s0 = taperEnds ? Math.sin(Math.PI * i / (double) segCount) : 1.0;
            double s1 = taperEnds ? Math.sin(Math.PI * (i + 1) / (double) segCount) : 1.0;
            double w0 = taperEnds ? Math.max(coreWidth * s0, minTip) : coreWidth;
            double w1 = taperEnds ? Math.max(coreWidth * s1, minTip) : coreWidth;

            Vec3 off0 = n0.scale(w0), off1 = n1.scale(w1);
            Vec3 f0 = off0.scale(featherScale), f1 = off1.scale(featherScale);

            Vec3 a = p0.subtract(off0), b = p0.add(off0);
            Vec3 c = p1.add(off1), d = p1.subtract(off1);

            if (taperEnds) {
                float a0 = (float) Math.max(0.05, s0);
                float a1 = (float) Math.max(0.05, s1);
                int t0 = color(glowColor, alpha * 0.64F * a0);
                int t1 = color(glowColor, alpha * 0.64F * a1);
                int k0 = color(WHITE, alpha * a0);
                int k1 = color(WHITE, alpha * a1);
                quadGrad(vertices, a.subtract(f0), a, d, d.subtract(f1), clear, t0, t1, clear);
                quadGrad(vertices, b, b.add(f0), c.add(f1), c, t0, clear, clear, t1);
                quadGrad(vertices, a, b, c, d, k0, k0, k1, k1);
            } else {
                quad(vertices, a.subtract(f0), a, d, d.subtract(f1), clear, tint);
                quad(vertices, b, b.add(f0), c.add(f1), c, tint, clear);
                quad(vertices, a, b, c, d, core, core);
            }
        }
    }

    /** A shared width profile for footing edges and every posed echo. */
    public static void spectralConnection(VertexConsumer vertices, Vec3 from, Vec3 to,
                                          int glowColor, float alpha, boolean near) {
        Vec3 normal = from.cross(to).normalize();
        if (normal.lengthSqr() == 0 || alpha < 0.01f) return;
        double width = near ? 0.014 : 0.016;
        int tint = color(glowColor, alpha * 0.64f);
        int core = color(WHITE, alpha);
        int steps = near ? 4 : 2;
        Vec3 p = from, w = normal.scale(width);
        double softness = near ? 2.6 : 1.65;
        Vec3 feather = w.scale(softness);
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            Vec3 q = i == steps ? to : from.lerp(to, t);
            // Inverse of the death constellation's sine taper, with a continuous central thread.
            Vec3 next = normal.scale(width * (1 - 0.62 * Math.sin(Math.PI * t)));
            Vec3 nextFeather = next.scale(softness);
            Vec3 a = p.subtract(w), b = p.add(w), c = q.add(next), d = q.subtract(next);
            quad(vertices, a.subtract(feather), a, d, d.subtract(nextFeather), glowColor, tint);
            quad(vertices, b, b.add(feather), c.add(nextFeather), c, tint, glowColor);
            quad(vertices, a, b, c, d, core, core);
            p = q;
            w = next;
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
            double t = Math.min((double) step / LINE_STEPS, progress);
            Vec3 center = from.add(span.scale(t));
            // Same sine profile as the canvas line: narrow at the stars, widest in the middle.
            Vec3 offset = normal.scale(tapered ? Math.max(width * Math.sin(Math.PI * t), tipWidth) : width);
            Vec3 a = previousCenter.subtract(previousOffset);
            Vec3 b = previousCenter.add(previousOffset);
            Vec3 c = center.add(offset);
            Vec3 d = center.subtract(offset);
            quad(vertices, a, b, c, d, tint, tint);
            if (featherWidth > 0) {
                quad(vertices, a.subtract(feather), a, d, d.subtract(feather), clear, tint);
                quad(vertices, b, b.add(feather), c.add(feather), c, tint, clear);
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

    private static Vec3 starPoint(Vec3 origin, Vec3 right, Vec3 up, Vec3 point, double radius) {
        return origin.add(right.scale(point.x * radius)).add(up.scale(point.y * radius));
    }

    private static Vec3[] buildStarOutline() {
        int stepsPerCurve = 8;
        Vec3[] outline = new Vec3[4 * stepsPerCurve + 1];
        for (int i = 0; i < stepsPerCurve; i++) {
            double t = i / (double) stepsPerCurve;
            // Quadratic Bézier from the top tip to the right tip, with the center as its control point.
            double x = t * t;
            double y = (1 - t) * (1 - t);
            outline[i] = new Vec3(x, y, 0);
            outline[stepsPerCurve + i] = new Vec3(y, -x, 0);
            outline[2 * stepsPerCurve + i] = new Vec3(-x, -y, 0);
            outline[3 * stepsPerCurve + i] = new Vec3(-y, x, 0);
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
                                 int ca, int cb, int cc, int cd) {
        vertex(vertices, a, ca);
        vertex(vertices, b, cb);
        vertex(vertices, c, cc);
        vertex(vertices, a, ca);
        vertex(vertices, c, cc);
        vertex(vertices, d, cd);
    }

    private static int color(int rgb, float alpha) {
        return Math.round(255 * Mth.clamp(alpha, 0F, 1F)) << 24 | (rgb & 0xFFFFFF);
    }
}
