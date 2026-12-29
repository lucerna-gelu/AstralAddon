package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.TrailCurve;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class BladeStrikeTrail {
    private static final int MAX_POINTS = 18;
    private static final int FADE_TICKS = 12;
    private static final int ECHO_FADE_TICKS = 6;
    private static final double MIN_SAMPLE_DIST_SQR = 0.12;
    private static final double MAX_JUMP_SQUARED = 10.0 * 10.0;
    private static final double MAX_TRAIL_LENGTH = 6.8;
    private static final double ECHO_TRAIL_LENGTH = 4.2;
    private static final double HILT_BACK_OFFSET = 0.34;
    private static final double OUTER_HALF_WIDTH = 0.062;
    private static final double INNER_HALF_WIDTH = 0.022;
    private static final int DEFAULT_TINT = 0xE6F0FF;
    private static final int CORE_WHITE = 0xFFFFFF;
    private static final int DARK_DEFAULT_TINT = 0x3D4678;
    private static final int DARK_CORE_TINT = 0x99A6D9;
    private static final float PULSE_HOLD_TICKS = 8.0F;
    private static final float PULSE_FADE_TICKS = 8.0F;
    private static final long PULSE_TOTAL_TICKS = (long) (PULSE_HOLD_TICKS + PULSE_FADE_TICKS);
    private static final int MAX_VISIBLE_BANDS = 3;

    // Visual priority when multiple constellations proc simultaneously (highest priority sits closest to the hilt;
    // DISCIDIA sits at the tail end so special procs shine clearly instead of being drowned by every-hit crimson).
    private static final BladeAttunement[] BAND_PRIORITY = {
            BladeAttunement.LUCERNA,
            BladeAttunement.BOOTES,
            BladeAttunement.HOROLOGIUM,
            BladeAttunement.PELOTRIO,
            BladeAttunement.AEVITAS,
            BladeAttunement.ARMARA,
            BladeAttunement.EVORSIO,
            BladeAttunement.FORNAX,
            BladeAttunement.OCTANS,
            BladeAttunement.DISCIDIA
    };

    private static final int[] OUTER_PALETTE = new int[BladeAttunement.values().length];
    private static final int[] CORE_PALETTE = new int[BladeAttunement.values().length];
    private static final boolean[] ENABLED_ATTUNEMENT = new boolean[BladeAttunement.values().length];

    static {
        registerPalette(BladeAttunement.DISCIDIA, 0xF02218, 0xFFA39C);
        registerPalette(BladeAttunement.EVORSIO, 0xFF4D1A, 0xFFB38A);
        registerPalette(BladeAttunement.FORNAX, 0xFF8014, 0xFFD48A);
        registerPalette(BladeAttunement.ARMARA, 0xFFAA14, 0xFFE680);
        registerPalette(BladeAttunement.LUCERNA, 0xFFE23B, 0xFFF9BD);
        registerPalette(BladeAttunement.AEVITAS, 0x18FF68, 0xA8FFCA);
        registerPalette(BladeAttunement.BOOTES, 0x22F0DC, 0xB5FFF7);
        registerPalette(BladeAttunement.OCTANS, 0x24BEFF, 0xB3ECFF);
        registerPalette(BladeAttunement.HOROLOGIUM, 0xB04CFF, 0xE6BDFF);
        registerPalette(BladeAttunement.PELOTRIO, 0xFF4EB8, 0xFFC4EA);
    }

    private static final RenderType RIBBON_DEPTH = RenderType.create("astraladdon:blade_strike_ribbon",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 16384, false, false,
            RenderTypeBuilder.builder().shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture().disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).particleShaderTarget().build());

    private static final RenderType RIBBON_XRAY = RenderType.create("astraladdon:blade_strike_ribbon_xray",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 16384, false, false,
            RenderTypeBuilder.builder().shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture().disableDepth().disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).particleShaderTarget().build());

    private static final Map<Integer, Ribbon> RIBBONS = new HashMap<>();
    private static final List<Ribbon> FADING_RIBBONS = new ArrayList<>();
    private static final Map<Integer, TrailPulse> PULSES = new HashMap<>();
    private static ClientLevel trailLevel;
    private static long trailTick;

    private BladeStrikeTrail() {}

    private static void registerPalette(BladeAttunement star, int outerRgb, int coreRgb) {
        int idx = star.ordinal();
        OUTER_PALETTE[idx] = outerRgb;
        CORE_PALETTE[idx] = coreRgb;
        ENABLED_ATTUNEMENT[idx] = true;
    }

    public static void clear() {
        useLevel(null);
    }

    public static void breakTrail(int bladeId) {
        if (bladeId < 0) {
            return;
        }
        Ribbon existing = RIBBONS.remove(bladeId);
        if (existing != null) {
            existing.active = false;
            if (existing.points.size() >= 2 && FADING_RIBBONS.size() < 48) {
                FADING_RIBBONS.add(existing);
            }
        }
    }

    public static void pulse(int bladeId, BladeAttunement star) {
        if (bladeId < 0 || !ENABLED_ATTUNEMENT[star.ordinal()]) {
            return;
        }
        useLevel(Minecraft.getInstance().level);
        if (trailLevel == null) {
            return;
        }
        PULSES.computeIfAbsent(bladeId, id -> new TrailPulse()).trigger(star.ordinal(), trailTick);
    }

    public static void pulseMask(int bladeId, int mask) {
        if (bladeId < 0 || mask == 0) {
            return;
        }
        useLevel(Minecraft.getInstance().level);
        if (trailLevel == null) {
            return;
        }
        TrailPulse pulse = null;
        for (int i = 0; i < ENABLED_ATTUNEMENT.length; i++) {
            if (ENABLED_ATTUNEMENT[i] && (mask & (1 << i)) != 0) {
                if (pulse == null) {
                    pulse = PULSES.computeIfAbsent(bladeId, id -> new TrailPulse());
                }
                pulse.trigger(i, trailTick);
            }
        }
    }

    public static void tick(ClientLevel current) {
        useLevel(current);
        if (trailLevel == null || Minecraft.getInstance().isPaused()) {
            return;
        }
        long now = ++trailTick;
        RIBBONS.values().removeIf(ribbon -> now - ribbon.lastStrikeTick > ribbon.fadeTicks());
        FADING_RIBBONS.removeIf(ribbon -> now - ribbon.lastStrikeTick > ribbon.fadeTicks());
        PULSES.values().removeIf(pulse -> now - pulse.latestTick > PULSE_TOTAL_TICKS + 4);
    }

    public static void onEchoShatter(ClientLevel level, int echoId, boolean wasStriking, Vec3 impactPos) {
        if (echoId < 0 || level == null) {
            return;
        }
        useLevel(level);
        Ribbon ribbon = RIBBONS.get(echoId);
        if (ribbon == null) {
            if (!wasStriking) {
                return;
            }
            if (!(level.getEntity(echoId) instanceof AstralBladeEntity echo) || !echo.isEcho()) {
                return;
            }
            Vec3 start = echo.position();
            if (start.distanceToSqr(impactPos) < 0.04) {
                return;
            }
            ribbon = new Ribbon(echo, start);
            ribbon.echo = true;
            ribbon.darkTwin = echo.isDarkTwin();
            RIBBONS.put(echoId, ribbon);
        }
        ribbon.finishAtImpact(impactPos, trailTick);
    }

    public static void sample(AstralBladeEntity blade, Vec3 previous, Vec3 current) {
        if (!(blade.level() instanceof ClientLevel level)) {
            return;
        }
        useLevel(level);
        Ribbon existing = RIBBONS.get(blade.getId());
        if (existing != null && existing.finishedAtImpact) {
            return;
        }
        if (!blade.isStriking() || blade.isRecalled() || blade.isAttuning() || blade.isVoidHidden()) {
            if (existing != null) {
                existing.active = false;
            }
            return;
        }
        Vec3 currLook = blade.getViewVector(1.0F);
        Vec3 currHilt = current.subtract(currLook.scale(HILT_BACK_OFFSET));
        Ribbon ribbon = existing;
        if (ribbon == null || !ribbon.active) {
            if (ribbon != null && ribbon.points.size() >= 2 && FADING_RIBBONS.size() < 48) {
                FADING_RIBBONS.add(ribbon);
            }
            Vec3 prevHilt = previous.subtract(currLook.scale(HILT_BACK_OFFSET));
            ribbon = new Ribbon(blade, prevHilt);
            RIBBONS.put(blade.getId(), ribbon);
        } else {
            ribbon.blade = blade;
        }
        ribbon.active = true;
        ribbon.echo = blade.isEcho();
        ribbon.darkTwin = blade.isDarkTwin();
        // Only append trail geometry when the blade center actually moved so in-place turns don't knot around the hilt.
        if (previous.distanceToSqr(current) > 0.0025) {
            ribbon.sample(previous.subtract(currLook.scale(HILT_BACK_OFFSET)), currHilt, trailTick);
        } else {
            ribbon.lastStrikeTick = trailTick;
        }
    }

    private static void useLevel(ClientLevel level) {
        if (trailLevel != level) {
            RIBBONS.clear();
            FADING_RIBBONS.clear();
            PULSES.clear();
            trailLevel = level;
            trailTick = 0;
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES
                || (RIBBONS.isEmpty() && FADING_RIBBONS.isEmpty())) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.level != trailLevel || trailLevel == null) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        var camera = event.getCamera();
        Vec3 cameraPos = camera.getPosition();
        Vec3 right = new Vector3(1, 0, 0).rotate(camera.rotation()).toVector3d();
        var buffers = client.renderBuffers().bufferSource();

        // Pass 1: Depth-tested crisp luminous ribbon in open air.
        VertexConsumer depthVerts = buffers.getBuffer(RIBBON_DEPTH);
        for (Ribbon ribbon : RIBBONS.values()) {
            renderRibbon(depthVerts, ribbon, cameraPos, right, partial, 0.44F, 0.58F);
        }
        for (Ribbon ribbon : FADING_RIBBONS) {
            renderRibbon(depthVerts, ribbon, cameraPos, right, partial, 0.44F, 0.58F);
        }
        buffers.endBatch(RIBBON_DEPTH);

        // Pass 2: Depth-disabled translucent see-through ribbon visible through walls and targets.
        VertexConsumer xrayVerts = buffers.getBuffer(RIBBON_XRAY);
        for (Ribbon ribbon : RIBBONS.values()) {
            renderRibbon(xrayVerts, ribbon, cameraPos, right, partial, 0.28F, 0.38F);
        }
        for (Ribbon ribbon : FADING_RIBBONS) {
            renderRibbon(xrayVerts, ribbon, cameraPos, right, partial, 0.28F, 0.38F);
        }
        buffers.endBatch(RIBBON_XRAY);
    }

    private static void renderRibbon(VertexConsumer vertices, Ribbon ribbon, Vec3 camera, Vec3 right,
                                     float partial, float outerAlphaScale, float coreAlphaScale) {
        AstralBladeEntity blade = ribbon.blade;
        boolean striking = ribbon.active && !ribbon.finishedAtImpact && !blade.isRemoved() && blade.isStriking()
                && !blade.isRecalled() && !blade.isAttuning() && trailTick == ribbon.lastStrikeTick;
        float fadeElapsed = ribbon.finishedAtImpact
                ? (trailTick - ribbon.lastStrikeTick + partial)
                : (trailTick - ribbon.lastStrikeTick - 1 + partial);
        float linearFade = Mth.clamp(1.0F - fadeElapsed / ribbon.fadeTicks(), 0.0F, 1.0F);
        float opacity = striking ? 1.0F : (float) Math.pow(linearFade, 1.35);
        if (opacity <= 0.01F || ribbon.points.isEmpty()) {
            return;
        }
        Vec3 head = striking
                ? blade.getPosition(partial).subtract(blade.getViewVector(partial).scale(HILT_BACK_OFFSET))
                : ribbon.points.getLast();
        if (head.distanceToSqr(camera) > 128.0 * 128.0) {
            return;
        }

        List<Vec3> path = new ArrayList<>(ribbon.points.size() + 1);
        path.add(head.subtract(camera));
        var it = ribbon.points.descendingIterator();
        if (striking && it.hasNext()) {
            it.next();
        }
        while (it.hasNext()) {
            Vec3 point = it.next().subtract(camera);
            if (point.distanceToSqr(path.getLast()) < 1.0E-5) {
                continue;
            }
            path.add(point);
        }
        if (path.size() < 2) {
            return;
        }

        List<Vec3> curve = TrailCurve.smooth(path);
        double maxTrail = ribbon.echo ? ECHO_TRAIL_LENGTH : MAX_TRAIL_LENGTH;
        double maxLen = Math.min(maxTrail, polylineLength(curve));
        if (maxLen < 0.06) {
            return;
        }

        int[] bandOuter = new int[MAX_VISIBLE_BANDS];
        int[] bandCore = new int[MAX_VISIBLE_BANDS];
        float[] bandWeight = new float[MAX_VISIBLE_BANDS];
        int bandCount = 0;
        float maxWeight = 0.0F;

        if (ribbon.echo) {
            int pelotrio = BladeAttunement.PELOTRIO.ordinal();
            bandOuter[0] = OUTER_PALETTE[pelotrio];
            bandCore[0] = CORE_PALETTE[pelotrio];
            bandWeight[0] = 1.0F;
            bandCount = 1;
        } else {
            TrailPulse pulse = PULSES.get(blade.getId());
            if (pulse != null) {
                for (BladeAttunement star : BAND_PRIORITY) {
                    int idx = star.ordinal();
                    float weight = pulseWeight(pulse.ticks[idx], partial);
                    if (weight <= 0.001F) {
                        continue;
                    }
                    bandOuter[bandCount] = OUTER_PALETTE[idx];
                    bandCore[bandCount] = CORE_PALETTE[idx];
                    bandWeight[bandCount] = weight;
                    if (weight > maxWeight) {
                        maxWeight = weight;
                    }
                    if (++bandCount == MAX_VISIBLE_BANDS) {
                        break;
                    }
                }
            }
        }

        // Order bands so band 0 sits toward the tail and the highest-priority proc sits near the hilt (t = 1).
        for (int a = 0, b = bandCount - 1; a < b; a++, b--) {
            int tmpOuter = bandOuter[a];
            bandOuter[a] = bandOuter[b];
            bandOuter[b] = tmpOuter;
            int tmpCore = bandCore[a];
            bandCore[a] = bandCore[b];
            bandCore[b] = tmpCore;
            float tmpWeight = bandWeight[a];
            bandWeight[a] = bandWeight[b];
            bandWeight[b] = tmpWeight;
        }

        double widthScale = ribbon.echo ? 0.72 : (1.0 + 0.22 * maxWeight);
        float alphaScale = ribbon.echo ? 0.82F : (1.0F + 0.18F * maxWeight);
        if (ribbon.darkTwin && !ribbon.echo && bandCount == 0) {
            // Keep Dark Sword's un-pulsed default ribbon moody instead of additive-blooming back to white.
            alphaScale *= 0.82F;
        }
        int baseOuterRgb = ribbon.darkTwin ? DARK_DEFAULT_TINT : DEFAULT_TINT;
        int baseCoreRgb = ribbon.darkTwin ? DARK_CORE_TINT : CORE_WHITE;

        Vec3 previous = curve.getFirst();
        Vec3 previousSide = ribbonSide(previous, curve.get(1).subtract(previous), right);
        double total = 0.0;
        float startT = 1.0F;

        for (int i = 1; i < curve.size() && total < maxLen; i++) {
            Vec3 point = curve.get(i);
            double step = point.distanceTo(previous);
            if (step < 1.0E-4) {
                continue;
            }
            Vec3 next = i + 1 < curve.size() ? curve.get(i + 1) : point;
            Vec3 side = ribbonSide(point, next.subtract(previous), right);
            if (side.dot(previousSide) < 0.0) {
                side = side.scale(-1.0);
            }

            double used = Math.min(step, maxLen - total);
            Vec3 tail = previous.lerp(point, used / step);
            total += used;
            float endT = (float) Math.max(0.0, 1.0 - total / maxLen);

            int outerHeadColor = sampleBandColor(baseOuterRgb, bandOuter, bandWeight, bandCount, startT, 1.0F, ribbon.echo);
            int outerTailColor = sampleBandColor(baseOuterRgb, bandOuter, bandWeight, bandCount, endT, 1.0F, ribbon.echo);
            double wStart = OUTER_HALF_WIDTH * widthScale * Math.pow(startT, 0.78);
            double wEnd = OUTER_HALF_WIDTH * widthScale * Math.pow(endT, 0.78);
            float aStart = Math.min(1.0F, outerAlphaScale * alphaScale * opacity * (float) Math.pow(startT, 0.90));
            float aEnd = Math.min(1.0F, outerAlphaScale * alphaScale * opacity * (float) Math.pow(endT, 0.90));
            gradientStrip(vertices, previous, tail, previousSide.scale(wStart), side.scale(wEnd),
                    outerHeadColor, outerTailColor, aStart, aEnd);

            float coreStart = Math.max(0F, (startT - 0.18F) / 0.82F);
            float coreEnd = Math.max(0F, (endT - 0.18F) / 0.82F);
            if (coreStart > 0.001F || coreEnd > 0.001F) {
                int coreHeadColor = sampleBandColor(baseCoreRgb, bandCore, bandWeight, bandCount, startT, 0.85F, ribbon.echo);
                int coreTailColor = sampleBandColor(baseCoreRgb, bandCore, bandWeight, bandCount, endT, 0.85F, ribbon.echo);
                double iwStart = INNER_HALF_WIDTH * widthScale * coreStart * coreStart;
                double iwEnd = INNER_HALF_WIDTH * widthScale * coreEnd * coreEnd;
                gradientStrip(vertices, previous, tail, previousSide.scale(iwStart), side.scale(iwEnd),
                        coreHeadColor, coreTailColor,
                        Math.min(1.0F, coreAlphaScale * alphaScale * opacity * coreStart),
                        Math.min(1.0F, coreAlphaScale * alphaScale * opacity * coreEnd));
            }

            previous = tail;
            previousSide = side;
            startT = endT;
        }
    }

    private static float pulseWeight(long startTick, float partial) {
        if (startTick < 0L) {
            return 0.0F;
        }
        float age = (trailTick - startTick) + partial;
        if (age < 0.0F || age >= PULSE_HOLD_TICKS + PULSE_FADE_TICKS) {
            return 0.0F;
        }
        if (age <= PULSE_HOLD_TICKS) {
            return 1.0F;
        }
        float t = (age - PULSE_HOLD_TICKS) / PULSE_FADE_TICKS;
        return 1.0F - t * t * (3.0F - 2.0F * t);
    }

    private static int sampleBandColor(int baseRgb, int[] palette, float[] weights, int count,
                                       float t, float tintStrength, boolean fullSolid) {
        if (count == 0) {
            return baseRgb;
        }
        float sweep = (fullSolid ? 1.0F : Mth.lerp(t, 0.72F, 1.0F)) * tintStrength;
        if (count == 1) {
            return lerpRgb(baseRgb, palette[0], weights[0] * sweep);
        }
        // Smoothly distribute 2-3 simultaneous procs as consecutive aurora bands along the ribbon length.
        float scaled = Mth.clamp(t, 0.0F, 1.0F) * (count - 1);
        int low = Math.min(count - 2, (int) Math.floor(scaled));
        float frac = scaled - low;
        float smooth = frac * frac * (3.0F - 2.0F * frac);
        int lowColor = lerpRgb(baseRgb, palette[low], weights[low] * sweep);
        int highColor = lerpRgb(baseRgb, palette[low + 1], weights[low + 1] * sweep);
        return lerpRgb(lowColor, highColor, smooth);
    }

    private static int lerpRgb(int from, int to, float t) {
        float clamped = Mth.clamp(t, 0.0F, 1.0F);
        int r = (int) Mth.lerp(clamped, (from >> 16) & 0xFF, (to >> 16) & 0xFF);
        int g = (int) Mth.lerp(clamped, (from >> 8) & 0xFF, (to >> 8) & 0xFF);
        int b = (int) Mth.lerp(clamped, from & 0xFF, to & 0xFF);
        return (r << 16) | (g << 8) | b;
    }

    private static void gradientStrip(VertexConsumer vertices, Vec3 head, Vec3 tail, Vec3 headSide, Vec3 tailSide,
                                      int headColor, int tailColor, float headAlpha, float tailAlpha) {
        float hr = ((headColor >> 16) & 0xFF) / 255.0F;
        float hg = ((headColor >> 8) & 0xFF) / 255.0F;
        float hb = (headColor & 0xFF) / 255.0F;
        float tr = ((tailColor >> 16) & 0xFF) / 255.0F;
        float tg = ((tailColor >> 8) & 0xFF) / 255.0F;
        float tb = (tailColor & 0xFF) / 255.0F;
        vertices.addVertex((float) (head.x - headSide.x), (float) (head.y - headSide.y), (float) (head.z - headSide.z))
                .setColor(hr, hg, hb, headAlpha);
        vertices.addVertex((float) (head.x + headSide.x), (float) (head.y + headSide.y), (float) (head.z + headSide.z))
                .setColor(hr, hg, hb, headAlpha);
        vertices.addVertex((float) (tail.x + tailSide.x), (float) (tail.y + tailSide.y), (float) (tail.z + tailSide.z))
                .setColor(tr, tg, tb, tailAlpha);
        vertices.addVertex((float) (tail.x - tailSide.x), (float) (tail.y - tailSide.y), (float) (tail.z - tailSide.z))
                .setColor(tr, tg, tb, tailAlpha);
    }

    private static double polylineLength(List<Vec3> pts) {
        double sum = 0.0;
        for (int i = 1; i < pts.size(); i++) {
            sum += pts.get(i).distanceTo(pts.get(i - 1));
        }
        return sum;
    }

    private static Vec3 ribbonSide(Vec3 point, Vec3 tangent, Vec3 right) {
        double lenSqr = tangent.lengthSqr();
        if (lenSqr < 1.0E-8) return right;
        Vec3 direction = tangent.scale(1.0 / Math.sqrt(lenSqr));
        Vec3 side = direction.cross(point);
        double sideSqr = side.lengthSqr();
        if (sideSqr > 1.0E-6) return side.scale(1.0 / Math.sqrt(sideSqr));
        Vec3 fallback = right.subtract(direction.scale(right.dot(direction)));
        return fallback.lengthSqr() > 1.0E-6 ? fallback.normalize() : right;
    }

    private static final class TrailPulse {
        private final long[] ticks = new long[BladeAttunement.values().length];
        private long latestTick = -1L;

        private TrailPulse() {
            Arrays.fill(ticks, -1L);
        }

        private void trigger(int ordinal, long tick) {
            ticks[ordinal] = tick;
            if (tick > latestTick) {
                latestTick = tick;
            }
        }
    }

    private static final class Ribbon {
        private AstralBladeEntity blade;
        private final Deque<Vec3> points = new ArrayDeque<>(MAX_POINTS);
        private long lastStrikeTick;
        private boolean active;
        private boolean echo;
        private boolean darkTwin;
        private boolean finishedAtImpact;

        private Ribbon(AstralBladeEntity blade, Vec3 start) {
            this.blade = blade;
            this.darkTwin = blade.isDarkTwin();
            this.points.addLast(start);
            this.lastStrikeTick = trailTick;
        }

        private void finishAtImpact(Vec3 impactPos, long tick) {
            // Trim any client-predicted last sample that overshot past the server's exact impact point.
            if (points.size() >= 2) {
                Vec3 last = points.removeLast();
                Vec3 prev = points.getLast();
                Vec3 toImpact = impactPos.subtract(prev);
                Vec3 toLast = last.subtract(prev);
                if (toImpact.lengthSqr() > 1.0E-4 && toLast.dot(toImpact) < toImpact.lengthSqr() - 0.02) {
                    points.addLast(last);
                }
            }
            if (points.isEmpty() || points.peekLast().distanceToSqr(impactPos) > 1.0E-4) {
                if (points.size() == MAX_POINTS) {
                    points.removeFirst();
                }
                points.addLast(impactPos);
            }
            lastStrikeTick = tick;
            active = false;
            finishedAtImpact = true;
        }

        private int fadeTicks() {
            return echo ? ECHO_FADE_TICKS : FADE_TICKS;
        }

        private void sample(Vec3 previous, Vec3 current, long tick) {
            if (!points.isEmpty() && points.peekLast().distanceToSqr(current) > MAX_JUMP_SQUARED) {
                points.clear();
                points.addLast(previous);
            }
            if (points.isEmpty() || points.peekLast().distanceToSqr(current) > MIN_SAMPLE_DIST_SQR) {
                if (points.size() == MAX_POINTS) {
                    points.removeFirst();
                }
                points.addLast(current);
            }
            lastStrikeTick = tick;
        }
    }
}
