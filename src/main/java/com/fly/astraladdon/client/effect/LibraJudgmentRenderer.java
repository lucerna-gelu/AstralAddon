package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.client.render.StarRainTrail;
import com.fly.astraladdon.client.render.TrailCurve;
import com.fly.astraladdon.common.lib.ConstellationsAA;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

class LibraJudgmentRenderer {

    private static final ColorWrapper FX_WHITE = ColorWrapper.of(248, 252, 255);
    private static final ColorWrapper FX_LIBRA = ConstellationsAA.LIBRA_THEME_COLOR;

    static void renderWeighSurge(VertexConsumer ribbons, VertexConsumer stars,
                                 Vec3 playerPos, Vec3 canopyWorld,
                                 Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                 LibraEffects.WeighSurgeVisual surge, long now, float partial) {
        float age = now - surge.startTick + partial;
        if (age < 0F || age >= surge.duration + 5F) return;
        float progress = Mth.clamp(age / surge.duration, 0F, 1F);
        float fade = age > surge.duration ? 1F - (age - surge.duration) / 5F : 1F;

        Vec3 startWorld = LibraEffects.resolveInterpolatedCenter(surge.attackerId, surge.anchor, partial);
        Vec3 diskOffset = LibraSkyRenderer.projectOffsetToDisk(startWorld.x - playerPos.x, startWorld.z - playerPos.z);
        Vec3 start = startWorld.subtract(camPos);
        Vec3 end = canopyWorld.add(diskOffset.x, 0.0, diskOffset.z).subtract(camPos);

        Vec3 control = start.lerp(end, surge.ctrlBias).add(
                Math.cos(surge.launchAngle) * surge.launchRadius,
                surge.launchLift,
                Math.sin(surge.launchAngle) * surge.launchRadius);

        float headProgress = LibraSkyRenderer.easeOutCubic(progress);
        float tailProgress = Math.max(0F, headProgress - 0.42F);

        int samples = 8;
        List<Vec3> controlPoints = new ArrayList<>(samples + 1);
        for (int i = 0; i <= samples; i++) {
            float fraction = Mth.lerp(i / (float) samples, headProgress, tailProgress);
            controlPoints.add(bezier(start, control, end, fraction));
        }
        List<Vec3> smooth = TrailCurve.smooth(controlPoints);
        drawSmoothTaperedTrail(ribbons, smooth, camRight, surge.mobColor, 0.085, 0.030, fade);

        if (age <= surge.duration + 1F) {
            Vec3 headPos = bezier(start, control, end, headProgress);
            ConstellationRenderer.star(stars, headPos, camRight, camUp, 0.095 * fade, surge.mobColor, fade, 0.65F);
        }
    }

    static void renderKarmaAscent(VertexConsumer ribbons, VertexConsumer stars, ClientLevel level,
                                  double currentDiskHeight, Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                  LibraEffects.KarmaAscentVisual ascent, long now, float partial) {
        float age = now - ascent.startTick() + partial;
        if (age < 0F || age >= ascent.duration() + 5F) return;
        float progress = Mth.clamp(age / ascent.duration(), 0F, 1F);
        float fade = age > ascent.duration() ? 1F - (age - ascent.duration()) / 5F : 1F;

        Entity owner = level.getEntity(ascent.ownerId());
        Vec3 start = ascent.fromPos().subtract(camPos);
        Vec3 end = owner != null
                ? owner.getPosition(partial).add(0.0, currentDiskHeight, 0.0).subtract(camPos)
                : start.add(0.0, 12.0, 0.0);
        Vec3 control = start.lerp(end, ascent.ctrlBias()).add(
                Math.cos(ascent.launchAngle()) * ascent.launchRadius(),
                ascent.launchLift(),
                Math.sin(ascent.launchAngle()) * ascent.launchRadius());

        float headProgress = LibraSkyRenderer.easeInOutCubic(progress);
        float tailProgress = Math.max(0F, headProgress - 0.38F);

        int samples = 8;
        List<Vec3> controlPoints = new ArrayList<>(samples + 1);
        for (int i = 0; i <= samples; i++) {
            float fraction = Mth.lerp(i / (float) samples, headProgress, tailProgress);
            controlPoints.add(bezier(start, control, end, fraction));
        }
        List<Vec3> smooth = TrailCurve.smooth(controlPoints);
        drawSmoothTaperedTrail(ribbons, smooth, camRight, ascent.mobColor(), 0.078, 0.028, fade);

        if (age <= ascent.duration() + 1F) {
            Vec3 headPos = bezier(start, control, end, headProgress);
            ConstellationRenderer.star(stars, headPos, camRight, camUp, 0.095 * fade, ascent.mobColor(), fade, 0.60F);
        }
    }

    static void drawStraightStarTrail(VertexConsumer ribbons, Vec3 head, Vec3 tail, Vec3 camRight,
                                      int tint, double outerHalfW, double innerHalfW, float opacity) {
        int segments = 4;
        List<Vec3> points = new ArrayList<>(segments + 1);
        for (int i = 0; i <= segments; i++) {
            points.add(head.lerp(tail, i / (float) segments));
        }
        drawSmoothTaperedTrail(ribbons, points, camRight, tint, outerHalfW, innerHalfW, opacity);
    }

    static void renderInnocent(VertexConsumer skyStars, VertexConsumer starLines,
                               Vec3 camPos, Vec3 camRight, Vec3 camUp,
                               LibraEffects.InnocentVisual innocent, long now, float partial) {
        float progress = Mth.clamp((now - innocent.startTick() + partial) / innocent.duration(), 0F, 1F);
        float alpha = Mth.sin(progress * Mth.PI) * 0.72F;
        if (alpha <= 0.02F) return;

        Vec3 center = LibraEffects.resolveInterpolatedCenter(innocent.targetId(), innocent.anchor(), partial).subtract(camPos);
        Vec3 horiz = LibraSkyRenderer.horizontalRight(center, camRight);
        double span = 0.65 + progress * 0.42;
        Vec3 left = center.subtract(horiz.scale(span));
        Vec3 right = center.add(horiz.scale(span));
        Vec3 up = new Vec3(0.0, 0.10, 0.0);

        LibraSkyRenderer.drawFeatheredQuad(starLines, left, right, up, up, LibraSkyRenderer.COLOR_STAR_SILVER,
                alpha * 0.85F, alpha * 0.85F);
        ConstellationRenderer.star(skyStars, center, camRight, camUp, 0.055, LibraSkyRenderer.COLOR_MOON_WHITE, alpha, 0.20F);
    }

    static void renderJudgment(VertexConsumer skyStars, VertexConsumer ribbons,
                               Vec3 camPos, Vec3 camRight, Vec3 camUp,
                               LibraEffects.JudgmentVisual judgment, long now, float partial) {
        float age = now - judgment.startTick + partial;
        float total = judgment.delay + 7F;
        if (age < 0F || age >= total) return;

        Vec3 worldCenter = LibraEffects.resolveInterpolatedCenter(judgment.targetId, judgment.anchor, partial);
        double scale = LibraEffects.resolveEntityScale(judgment.targetId);
        Vec3 center = worldCenter.subtract(camPos);

        float unfold = LibraSkyRenderer.easeOutCubic(Mth.clamp(age / 3.2F, 0F, 1F));
        float snapProgress = Mth.clamp((age - judgment.delay * 0.25F) / (judgment.delay * 0.75F), 0F, 1F);
        float snapEase = snapProgress < 1F ? LibraSkyRenderer.easeInOutCubic(snapProgress) : 1F;
        float fadeOut = age > judgment.delay ? 1F - Mth.clamp((age - judgment.delay) / 7F, 0F, 1F) : 1F;
        float alpha = unfold * fadeOut;
        if (alpha <= 0.02F) return;

        float startAngle = Mth.clamp(0.34F + judgment.ratio * 0.50F, 0.34F, 1.04F);
        float currentAngle = startAngle * (1F - snapEase);
        if (age >= judgment.delay) {
            float post = age - judgment.delay;
            currentAngle = Mth.sin(post * 1.9F) * 0.032F * (1F - Mth.clamp(post / 4.5F, 0F, 1F));
        }

        double span = (1.18 + Math.min(judgment.ratio, 1.4) * 0.20) * scale * unfold;
        Vec3 horiz = LibraSkyRenderer.horizontalRight(center, camRight);
        Vec3 up = new Vec3(0.0, 1.0, 0.0);
        Vec3 beamDir = horiz.scale(Math.cos(currentAngle)).add(up.scale(-Math.sin(currentAngle)));
        Vec3 south = center.subtract(beamDir.scale(span));
        Vec3 north = center.add(beamDir.scale(span));

        int accent = FastColor.ARGB32.lerp(0.35F, judgment.mobColor, LibraSkyRenderer.COLOR_LIBRA_THEME);
        int beamColor = age >= judgment.delay
                ? LibraSkyRenderer.COLOR_MOON_WHITE
                : FastColor.ARGB32.lerp(snapEase * 0.65F, accent, LibraSkyRenderer.COLOR_MOON_WHITE);
        float flare = age >= judgment.delay ? fadeOut : snapEase * 0.75F;

        if (snapEase > 0.06F && age <= judgment.delay + 1.5F) {
            drawArcTrail(ribbons, center, horiz, up, span, startAngle, currentAngle, -1, accent, alpha * 0.62F, 0.026 * scale);
            drawArcTrail(ribbons, center, horiz, up, span, startAngle, currentAngle, 1, LibraSkyRenderer.COLOR_STAR_SILVER,
                    alpha * 0.55F, 0.022 * scale);
        }

        ConstellationRenderer.connection(skyStars, south, north, 0.095 * scale, beamColor, unfold, alpha * 0.96F, flare);
        ConstellationRenderer.star(skyStars, center, camRight, camUp, (0.075 + flare * 0.035) * scale,
                LibraSkyRenderer.COLOR_MOON_WHITE, alpha, flare);
        ConstellationRenderer.star(skyStars, south, camRight, camUp, (0.078 + Math.min(judgment.ratio, 1.2) * 0.032) * scale,
                accent, alpha, Math.max(0.40F, flare));
        ConstellationRenderer.star(skyStars, north, camRight, camUp, (0.068 + flare * 0.024) * scale,
                LibraSkyRenderer.COLOR_STAR_SILVER, alpha, flare);
    }

    static void renderEquinoxCut(VertexConsumer stars, Vec3 camPos, Vec3 camRight,
                                 LibraEffects.EquinoxCutVisual cut, long now, float partial) {
        float age = now - cut.startTick + partial;
        if (age < 0F || age >= LibraEffects.EquinoxCutVisual.DURATION) return;

        float snapDuration = 2.0F;
        float openProgress = Mth.clamp(age / snapDuration, 0F, 1F);
        float pinchProgress = age <= snapDuration
                ? 0F
                : Mth.clamp((age - snapDuration) / (LibraEffects.EquinoxCutVisual.DURATION - snapDuration), 0F, 1F);

        float horizScale = (0.28F + 0.72F * LibraSkyRenderer.easeOutCubic(openProgress))
                * (1.0F + 0.18F * LibraSkyRenderer.easeOutCubic(pinchProgress));
        float popVertical = 0.45F + 0.55F * LibraSkyRenderer.easeOutCubic(Mth.clamp(age / 1.4F, 0F, 1F));
        float invPinch = 1F - pinchProgress;
        float outerVertical = popVertical * (float) Math.pow(invPinch, 2.35);
        float midVertical = popVertical * (float) Math.pow(invPinch, 2.15);
        float coreVertical = popVertical * (float) Math.pow(invPinch, 1.85);
        float alpha = Mth.clamp(1F - (float) Math.pow(pinchProgress, 2.3), 0F, 1F);
        if (alpha <= 0.015F) return;

        Vec3 center = LibraEffects.resolveInterpolatedCenter(cut.targetId, cut.anchor, partial).subtract(camPos);
        Vec3 horiz = LibraSkyRenderer.horizontalRight(center, camRight);
        Vec3 up = new Vec3(0.0, 1.0, 0.0);

        int glow = FastColor.ARGB32.lerp(0.38F, cut.mobColor, LibraSkyRenderer.COLOR_LIBRA_THEME);
        int midTint = FastColor.ARGB32.lerp(0.52F, glow, LibraSkyRenderer.COLOR_MOON_WHITE);

        double halfLen = (3.85 + Math.min(cut.ratio, 1.5) * 1.35) * cut.scale * horizScale;
        double outerHeight = 0.56 * cut.scale * outerVertical;
        double midHeight = 0.28 * cut.scale * midVertical;
        double coreHeight = 0.14 * cut.scale * coreVertical;

        if (outerHeight > 0.002) {
            drawDiamondSlash(stars, center, horiz, up, halfLen, outerHeight, glow, alpha * 0.62F, 0.0F);
        }
        if (midHeight > 0.002) {
            drawDiamondSlash(stars, center, horiz, up, halfLen * 0.96, midHeight, midTint, alpha * 0.86F, alpha * 0.18F);
        }
        if (coreHeight > 0.001) {
            drawDiamondSlash(stars, center, horiz, up, halfLen * 1.06, coreHeight, LibraSkyRenderer.COLOR_MOON_WHITE,
                    alpha, alpha * 0.42F);
        }
    }

    static void spawnCutSparks(ClientLevel level, Vec3 center, double scale, int mobColor) {
        if (level == null) return;
        RandomSource random = level.random;
        ColorWrapper mobFx = ColorWrapper.opaque(mobColor);
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 toCenter = center.subtract(cam.getPosition());
        Vec3 shearAxis = LibraSkyRenderer.horizontalRight(toCenter, new Vec3(1.0, 0.0, 0.0));

        double clampedScale = Math.min(2.4, scale);
        double wakeSpan = 2.4 * clampedScale;

        int wakeCount = (int) Mth.clamp(14 + scale * 6, 14, 28);
        for (int i = 0; i < wakeCount; i++) {
            double along = (random.nextDouble() * 2.0 - 1.0) * wakeSpan;
            double posX = center.x + shearAxis.x * along;
            double posY = center.y + (random.nextDouble() - 0.5) * 0.24 * clampedScale;
            double posZ = center.z + shearAxis.z * along;
            double driftOut = Math.signum(along) * (0.03 + random.nextDouble() * 0.06);
            double velX = shearAxis.x * driftOut + (random.nextDouble() - 0.5) * 0.03;
            double velZ = shearAxis.z * driftOut + (random.nextDouble() - 0.5) * 0.03;
            double velY = (random.nextDouble() - 0.35) * 0.05;
            ColorWrapper tint = pickSparkTint(i, mobFx);
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(new Vector3(posX, posY, posZ))
                    .setScale(0.16F + random.nextFloat() * 0.20F)
                    .setAlpha(0.92F)
                    .color(FXColorFunction.constant(tint))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(velX, velY, velZ))
                    .setMaxAge(12 + random.nextInt(12));
        }

        int burstCount = (int) Mth.clamp(18 + scale * 8, 18, 34);
        for (int i = 0; i < burstCount; i++) {
            double velX;
            double velY;
            double velZ;
            if (i < burstCount * 2 / 3) {
                double sign = i % 2 == 0 ? 1.0 : -1.0;
                double speed = (0.14 + random.nextDouble() * 0.26) * clampedScale;
                double jitter = (random.nextDouble() - 0.5) * 0.06;
                velX = shearAxis.x * sign * speed + (-shearAxis.z) * jitter;
                velZ = shearAxis.z * sign * speed + shearAxis.x * jitter;
                velY = (random.nextDouble() - 0.5) * 0.04;
            } else {
                double angle = random.nextDouble() * Math.TAU;
                double speed = (0.04 + random.nextDouble() * 0.11) * clampedScale;
                velX = Math.cos(angle) * speed;
                velZ = Math.sin(angle) * speed;
                velY = 0.03 + random.nextDouble() * 0.08;
            }
            ColorWrapper tint = pickSparkTint(i, mobFx);
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(new Vector3(center.x, center.y, center.z))
                    .setScale(0.20F + random.nextFloat() * 0.22F)
                    .setAlpha(0.90F)
                    .color(FXColorFunction.constant(tint))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(velX, velY, velZ))
                    .setMaxAge(14 + random.nextInt(12));
        }
    }

    private static ColorWrapper pickSparkTint(int index, ColorWrapper mobFx) {
        return switch (index % 3) {
            case 0 -> FX_WHITE;
            case 1 -> mobFx;
            default -> FX_LIBRA;
        };
    }

    private static void drawSmoothTaperedTrail(VertexConsumer ribbons, List<Vec3> curve, Vec3 camRight,
                                               int tint, double outerHalfW, double innerHalfW, float opacity) {
        if (curve.size() < 2 || opacity <= 0.01F) return;
        double totalLen = 0.0;
        for (int i = 1; i < curve.size(); i++) {
            totalLen += curve.get(i).distanceTo(curve.get(i - 1));
        }
        if (totalLen < 0.04) return;

        Vec3 prev = curve.getFirst();
        Vec3 prevSide = LibraSkyRenderer.ribbonSide(prev, curve.get(1).subtract(prev), camRight);
        double travelled = 0.0;
        float startT = 1.0F;

        for (int i = 1; i < curve.size(); i++) {
            Vec3 cur = curve.get(i);
            double step = cur.distanceTo(prev);
            if (step < 1.0E-4) continue;
            Vec3 next = i + 1 < curve.size() ? curve.get(i + 1) : cur;
            Vec3 side = LibraSkyRenderer.ribbonSide(cur, next.subtract(prev), camRight);
            if (side.dot(prevSide) < 0.0) {
                side = side.scale(-1.0);
            }

            travelled += step;
            float endT = (float) Math.max(0.0, 1.0 - travelled / totalLen);

            double widthStart = outerHalfW * Math.pow(startT, 0.85);
            double widthEnd = outerHalfW * Math.pow(endT, 0.85);
            float alphaStart = 0.74F * opacity * (float) Math.pow(startT, 0.90);
            float alphaEnd = 0.74F * opacity * (float) Math.pow(endT, 0.90);
            StarRainTrail.strip(ribbons, prev, cur, prevSide.scale(widthStart), side.scale(widthEnd), tint, alphaStart, alphaEnd);

            float coreStart = Math.max(0F, (startT - 0.22F) / 0.78F);
            float coreEnd = Math.max(0F, (endT - 0.22F) / 0.78F);
            if (coreStart > 0.001F || coreEnd > 0.001F) {
                StarRainTrail.strip(ribbons, prev, cur,
                        prevSide.scale(innerHalfW * coreStart * coreStart), side.scale(innerHalfW * coreEnd * coreEnd),
                        LibraSkyRenderer.COLOR_MOON_WHITE, 0.92F * opacity * coreStart, 0.92F * opacity * coreEnd);
            }

            prev = cur;
            prevSide = side;
            startT = endT;
        }
    }

    private static void drawDiamondSlash(VertexConsumer vertices, Vec3 center, Vec3 horiz, Vec3 up,
                                         double halfLen, double halfHeight, int rgb,
                                         float centerAlpha, float edgeAlpha) {
        Vec3 left = center.subtract(horiz.scale(halfLen));
        Vec3 right = center.add(horiz.scale(halfLen));
        Vec3 top = center.add(up.scale(halfHeight));
        Vec3 bottom = center.subtract(up.scale(halfHeight));

        int colorCenter = LibraSkyRenderer.color(rgb, centerAlpha);
        int colorTip = LibraSkyRenderer.color(rgb, 0F);
        int colorPeak = LibraSkyRenderer.color(rgb, edgeAlpha);

        addTriangle(vertices, center, left, top, colorCenter, colorTip, colorPeak);
        addTriangle(vertices, center, top, right, colorCenter, colorPeak, colorTip);
        addTriangle(vertices, center, right, bottom, colorCenter, colorTip, colorPeak);
        addTriangle(vertices, center, bottom, left, colorCenter, colorPeak, colorTip);
    }

    private static void addTriangle(VertexConsumer vertices, Vec3 a, Vec3 b, Vec3 c,
                                    int colorA, int colorB, int colorC) {
        vertices.addVertex((float) a.x, (float) a.y, (float) a.z).setColor(colorA);
        vertices.addVertex((float) b.x, (float) b.y, (float) b.z).setColor(colorB);
        vertices.addVertex((float) c.x, (float) c.y, (float) c.z).setColor(colorC);
    }

    private static void drawArcTrail(VertexConsumer ribbons, Vec3 center, Vec3 horiz, Vec3 up,
                                     double radius, float fromAngle, float toAngle, int side,
                                     int rgb, float alpha, double width) {
        int steps = 12;
        Vec3 prev = null;
        Vec3 prevNormal = null;
        float prevAlpha = 0F;
        for (int i = 0; i <= steps; i++) {
            float fraction = i / (float) steps;
            float angle = Mth.lerp(fraction, fromAngle, toAngle);
            Vec3 dir = horiz.scale(Math.cos(angle) * side).add(up.scale(-Math.sin(angle) * side));
            Vec3 point = center.add(dir.scale(radius));
            float curAlpha = alpha * fraction * fraction;
            if (prev != null) {
                StarRainTrail.strip(ribbons, prev, point, prevNormal.scale(width * fraction), dir.scale(width * fraction),
                        rgb, prevAlpha, curAlpha);
            }
            prev = point;
            prevNormal = dir;
            prevAlpha = curAlpha;
        }
    }

    private static Vec3 bezier(Vec3 a, Vec3 b, Vec3 c, float progress) {
        float inv = 1F - progress;
        return a.scale(inv * inv).add(b.scale(2F * inv * progress)).add(c.scale(progress * progress));
    }
}
