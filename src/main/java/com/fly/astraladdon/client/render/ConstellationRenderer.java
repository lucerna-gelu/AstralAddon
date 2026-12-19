package com.fly.astraladdon.client.render;

import com.fly.astraladdon.AstralAddon;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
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
    private static final Vec3[] STAR_OUTLINE = buildStarOutline();

    private ConstellationRenderer() {}

    public static void star(VertexConsumer vertices, Vec3 point, Vec3 right, Vec3 up, double radius,
                            int glowColor, float alpha) {
        // The wallpaper's resting star uses a 7 px white path and two tinted copies at 10 and 13 px.
        starLayer(vertices, point, right, up, radius * (13.0 / 7.0), glowColor, alpha * 0.25F, 0.0F);
        starLayer(vertices, point, right, up, radius * (10.0 / 7.0), glowColor, alpha * 0.50F, 0.25F);
        starLayer(vertices, point, right, up, radius, WHITE, alpha, 0.85F);
    }

    public static void connection(VertexConsumer vertices, Vec3 from, Vec3 to, double radius,
                                  int glowColor, float progress, float alpha) {
        Vec3 span = to.subtract(from);
        Vec3 normal = span.cross(from.add(to)).normalize();
        if (normal.lengthSqr() == 0 || progress <= 0) return;
        ribbon(vertices, from, span, normal, radius * (0.6 / 7.0), progress, false, color(glowColor, alpha * 0.70F));
        ribbon(vertices, from, span, normal, radius / 7.0, progress, true, color(WHITE, alpha));
    }

    private static void ribbon(VertexConsumer vertices, Vec3 from, Vec3 span, Vec3 normal, double width,
                               float progress, boolean tapered, int tint) {
        Vec3 previousCenter = from;
        Vec3 previousOffset = normal.scale(tapered ? width * 0.1 : width);
        Vec3 feather = normal.scale(width * 0.55);
        int clear = tint & 0xFFFFFF;
        int steps = Mth.ceil(progress * LINE_STEPS);
        for (int step = 1; step <= steps; step++) {
            double t = Math.min((double) step / LINE_STEPS, progress);
            Vec3 center = from.add(span.scale(t));
            // Same sine profile as the canvas line: narrow at the stars, widest in the middle.
            Vec3 offset = normal.scale(width * (tapered ? Math.max(0.9 * Math.sin(Math.PI * t), 0.1) : 1.0));
            Vec3 a = previousCenter.subtract(previousOffset);
            Vec3 b = previousCenter.add(previousOffset);
            Vec3 c = center.add(offset);
            Vec3 d = center.subtract(offset);
            quad(vertices, a, b, c, d, tint, tint);
            if (tapered) {
                quad(vertices, a.subtract(feather), a, d, d.subtract(feather), clear, tint);
                quad(vertices, b, b.add(feather), c.add(feather), c, tint, clear);
            }
            previousCenter = center;
            previousOffset = offset;
        }
    }

    private static void starLayer(VertexConsumer vertices, Vec3 point, Vec3 right, Vec3 up, double radius,
                                  int rgb, float alpha, float edgeAlpha) {
        int centerTint = color(rgb, alpha);
        int edgeTint = color(rgb, alpha * edgeAlpha);
        Vec3 previous = starPoint(point, right, up, STAR_OUTLINE[0], radius);
        for (int i = 1; i < STAR_OUTLINE.length; i++) {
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

    private static int color(int rgb, float alpha) {
        return Math.round(255 * Mth.clamp(alpha, 0F, 1F)) << 24 | (rgb & 0xFFFFFF);
    }
}
