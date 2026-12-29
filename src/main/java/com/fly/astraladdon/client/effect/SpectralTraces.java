package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.gui.SpectralScreenOverlay;
import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.common.spectral.SpectralAuthority;
import com.fly.astraladdon.common.spectral.SpectralMovement;
import com.fly.astraladdon.common.visual.SpectralEffect;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * World-space movement samples and death-constellation-styled combat traces for「星界虚影」:
 * <ul>
 *   <li>Original condensing starlight block outlines for Ghost Footing.</li>
 *   <li>Original starlight collision-box afterimages &amp; randomized dual split boxes on 5-stage immunity.</li>
 *   <li>Death-constellation-styled ({@link ConstellationRenderer}) curved rings, tapered arcs, star connections,
 *       and curved 4-point Bézier stars (zero pixelated star sprites) for progressive 5-stage adaptation rings,
 *       directional immunity arcs, and projectile pass-through traces.</li>
 * </ul>
 */
final class SpectralTraces {
    private static final int STAGE_1_RGB = 0x74D4FF;
    private static final int STAGE_2_RGB = 0x58A6FF;
    private static final int STAGE_3_RGB = 0x7B7BFF;
    private static final int STAGE_4_RGB = 0x9E5BFF;
    private static final int[] STAGE_GRADIENT = {STAGE_1_RGB, STAGE_2_RGB, STAGE_3_RGB, STAGE_4_RGB};
    private static final int PURPLE = 0x8C5BFF;

    private static final Vec3 UP = new Vec3(0, 1, 0), X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1);
    private static final Map<Integer, Motion> MOTION = new HashMap<>();
    private static final ArrayDeque<Hit> HITS = new ArrayDeque<>();
    private static final ArrayDeque<AdaptRing> ADAPT_RINGS = new ArrayDeque<>();
    private static final ArrayDeque<PhaseArc> PHASE_ARCS = new ArrayDeque<>();
    private static final Map<BlockPos, Tile> TILES = new HashMap<>();
    private static final double[] COS = new double[33], SIN = new double[33];
    private static int clock;
    private static Vec3 right, up;

    static {
        for (int i = 0; i <= 32; i++) {
            COS[i] = Math.cos(i * Math.TAU / 32);
            SIN[i] = Math.sin(i * Math.TAU / 32);
        }
    }

    private record Hit(SpectralEffect effect, int born) {}

    private static final class Tile {
        final AABB box;
        final int born = clock;
        int touched = clock;

        Tile(BlockPos block) {
            box = new AABB(block);
        }
    }

    private static final class AdaptRing {
        final int playerId;
        final Vec3 fallbackPos;
        final int stage;
        final int maxStage;
        final boolean complete;
        final boolean grant;
        final int born;
        final int duration;
        final double baseYaw;

        AdaptRing(int playerId, Vec3 fallbackPos, int stage, int maxStage,
                  boolean complete, boolean grant, int duration, double baseYaw) {
            this.playerId = playerId;
            this.fallbackPos = fallbackPos;
            this.stage = stage;
            this.maxStage = Math.max(1, maxStage);
            this.complete = complete;
            this.grant = grant;
            this.born = clock;
            this.duration = duration;
            this.baseYaw = baseYaw;
        }

        float progress() {
            return complete || grant ? 1.0F : Mth.clamp(stage / (float) maxStage, 0.0F, 1.0F);
        }
    }

    private static final class PhaseArc {
        final int playerId;
        final Vec3 fallbackPos;
        final Vec3 incomingDir;
        final int born;

        PhaseArc(int playerId, Vec3 fallbackPos, Vec3 incomingDir) {
            this.playerId = playerId;
            this.fallbackPos = fallbackPos;
            this.incomingDir = incomingDir;
            this.born = clock;
        }
    }

    private static final int TRAIL_INTERVAL = 4;
    private static final int TRAIL_LIFETIME = 10;
    private record Afterimage(AABB box, int born) {}

    private static final class Motion {
        final Player player;
        final ArrayDeque<Afterimage> trail = new ArrayDeque<>();
        int shift = -100, lastImage = -TRAIL_INTERVAL;
        Vec3 splitDirA = X;
        Vec3 splitDirB = X.scale(-1);
        double splitDistA = 0.31;
        double splitDistB = 0.31;
        int sampled, wall = -100, overlap = -100, entered;
        Vec3 forward = Z;
        Vec3 last;

        Motion(Player player) {
            this.player = player;
            last = player.position();
        }

        void sample(ClientLevel level, boolean near) {
            Vec3 pos = player.position();
            Vec3 delta = pos.subtract(last).multiply(1, 0, 1);
            last = pos;
            if (delta.lengthSqr() > 0.0001) forward = delta.normalize();
            double seam = SpectralMovement.phaseHeight(player);
            if (seam > 0) {
                if (near && clock - lastImage >= TRAIL_INTERVAL) {
                    trail.addLast(new Afterimage(player.getBoundingBox(), clock));
                    lastImage = clock;
                }
                double height = Math.min(seam + 0.035, player.getBbHeight());
                if (clock - wall > 7 || (delta.lengthSqr() > 0.002 && clock % 8 == 0)) {
                    SpectralEffects.dust(pos.add(0, height, 0), forward.scale(-0.035), 4, level.random);
                }
                wall = clock;
            }

            if (near && !player.isPassenger() && !level.getEntities(player, player.getBoundingBox().deflate(0.055),
                    e -> e.isAlive() && !e.isSpectator() && (e instanceof LivingEntity || e.canBeCollidedWith())).isEmpty()) {
                if (clock - overlap > 6) {
                    entered = clock;
                    SpectralEffects.dust(pos.add(0, 0.85, 0), forward.scale(-0.06), 5, level.random);
                }
                overlap = clock;
            } else if (clock - overlap == 2) {
                SpectralEffects.dust(pos.add(0, 0.7, 0), UP.scale(0.025), 3, level.random);
            }
        }
    }

    static void clear() {
        MOTION.clear();
        HITS.clear();
        ADAPT_RINGS.clear();
        PHASE_ARCS.clear();
        TILES.clear();
        clock = 0;
    }

    static boolean isEmpty() {
        return TILES.isEmpty() && HITS.isEmpty() && ADAPT_RINGS.isEmpty()
                && PHASE_ARCS.isEmpty() && !SpectralPlayerLayer.hasSamples();
    }

    static void tick(Minecraft mc, ClientLevel level) {
        clock++;
        HITS.removeIf(hit -> clock - hit.born >= 13);
        TILES.values().removeIf(t -> clock - t.touched > 9);
        ADAPT_RINGS.removeIf(r -> clock - r.born >= r.duration);
        PHASE_ARCS.removeIf(a -> clock - a.born >= 11);

        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        for (Player p : level.players()) {
            if (!p.isAlive() || p.isSpectator() || !SpectralAuthority.has(p)) continue;
            double distance = camera.distanceToSqr(p.position());
            if (distance > 64 * 64 || (p != mc.player && mc.player != null && p.isInvisibleTo(mc.player))) continue;
            Motion state = MOTION.get(p.getId());
            if (state == null || state.player != p) {
                state = new Motion(p);
                MOTION.put(p.getId(), state);
            }
            state.sampled = clock;
            while (!state.trail.isEmpty() && clock - state.trail.getFirst().born >= TRAIL_LIFETIME) {
                state.trail.removeFirst();
            }
            if ((clock & 1) == 0) state.sample(level, distance < 32 * 32);
            if (SpectralMovement.isGhostFootingNow(p)) {
                BlockPos block = BlockPos.containing(p.getX(), p.getY() - 0.08, p.getZ());
                if (TILES.size() < 96 || TILES.containsKey(block)) {
                    TILES.computeIfAbsent(block, Tile::new).touched = clock;
                }
            }
        }
        MOTION.values().removeIf(m -> m.sampled != clock);
    }

    static void spawnAdaptationRing(SpectralEffect fx, RandomSource random) {
        Minecraft mc = Minecraft.getInstance();
        boolean isGrant = fx.kind() == SpectralEffect.Kind.GRANT;
        boolean isComplete = fx.kind() == SpectralEffect.Kind.ADAPT_COMPLETE;
        int maxStage = Math.max(1, fx.maxStage());
        int stage = isGrant || isComplete ? maxStage : Mth.clamp(fx.stage(), 1, Math.max(1, maxStage - 1));
        int duration = isGrant ? 30 : (isComplete ? 24 : 20);
        if (ADAPT_RINGS.size() >= 24) ADAPT_RINGS.removeFirst();
        AdaptRing ring = new AdaptRing(fx.playerId(), fx.position(), stage, maxStage,
                isComplete, isGrant, duration, random.nextDouble() * Math.TAU);
        ADAPT_RINGS.addLast(ring);

        if (mc.player != null && mc.player.getId() == fx.playerId()) {
            float progress = ring.progress();
            int rgb = stageColor(stage, maxStage, isComplete, isGrant);
            float strength = isGrant ? 0.34F : (isComplete ? 0.30F : 0.14F + progress * 0.125F);
            float dur = isComplete || isGrant ? 0.48F : 0.28F;
            SpectralScreenOverlay.triggerPulse(rgb, strength, dur, 0.9F, 0.9F, 0.7F, 0.7F);
        }
    }

    static void impact(SpectralEffect fx, RandomSource random) {
        Minecraft mc = Minecraft.getInstance();
        if (fx.kind() == SpectralEffect.Kind.PHASE_PASS) {
            if (HITS.size() >= 32) HITS.removeFirst();
            HITS.addLast(new Hit(fx, clock));
            SpectralEffects.dust(fx.position().add(fx.direction()), fx.direction().normalize().scale(0.09), 6, random);
            if (mc.player != null && mc.player.getId() == fx.playerId()) {
                SpectralScreenOverlay.triggerDirectionalPulse(mc.player, fx.direction(), STAGE_2_RGB, 0.22F, 0.28F);
            }
            return;
        }
        if (mc.level == null || !(mc.level.getEntity(fx.playerId()) instanceof Player p)) return;
        Motion state = MOTION.computeIfAbsent(p.getId(), id -> new Motion(p));
        state.shift = clock;
        Vec3 dir = fx.direction().lengthSqr() > 1.0E-4 ? fx.direction().normalize() : state.forward;

        // Randomize both split collision-box directions, non-rigid angle between them, vertical stagger, and distances!
        Vec3 baseSide = dir.cross(UP);
        double baseAngle = baseSide.lengthSqr() > 0.01
                ? Math.atan2(baseSide.z, baseSide.x)
                : random.nextDouble() * Math.TAU;
        double angleA = baseAngle + (random.nextDouble() - 0.5) * 1.92; // ±55° deflection
        double sepAngle = Math.toRadians(125.0 + random.nextDouble() * 110.0); // 125°..235° apart
        double angleB = angleA + sepAngle;
        double liftA = (random.nextDouble() - 0.45) * 0.26;
        double liftB = (random.nextDouble() - 0.45) * 0.26;
        state.splitDirA = new Vec3(Math.cos(angleA), liftA, Math.sin(angleA)).normalize();
        state.splitDirB = new Vec3(Math.cos(angleB), liftB, Math.sin(angleB)).normalize();
        state.splitDistA = 0.22 + random.nextDouble() * 0.24;
        state.splitDistB = 0.22 + random.nextDouble() * 0.24;

        if (PHASE_ARCS.size() >= 24) PHASE_ARCS.removeFirst();
        PHASE_ARCS.addLast(new PhaseArc(p.getId(), fx.position(), dir));
        SpectralEffects.dust(fx.position(), dir.scale(0.07), 8, random);

        if (mc.player == p) {
            SpectralScreenOverlay.triggerDirectionalPulse(p, dir, PURPLE, 0.30F, 0.36F);
        }
    }

    record Echo(Vec3 offsetA, Vec3 offsetB, float light, boolean split, boolean through) {}

    static void collectAfterimages(Camera camera, float partial) {
        Vec3 eye = camera.getPosition();
        for (Motion m : MOTION.values()) {
            if (m.trail.isEmpty() || m.player.isInvisible() || m.player.isRemoved()
                    || (camera.getEntity() == m.player && !camera.isDetached())) continue;
            for (Afterimage image : m.trail) {
                float remaining = 1.0F - (clock - image.born + partial) / TRAIL_LIFETIME;
                SpectralPlayerLayer.addBox(image.box, eye,
                        new Echo(Vec3.ZERO, Vec3.ZERO, 0.84F * remaining * remaining, false, true));
            }
        }
    }

    static Echo echo(Player player, float partial) {
        Motion m = MOTION.get(player.getId());
        if (m == null || m.player != player) return null;
        float age = clock - m.shift + partial;
        if (age < 10.0F) {
            double separation = Math.sin(Math.PI * Math.sqrt(Mth.clamp(age / 10.0F, 0.0F, 1.0F)));
            return new Echo(
                    m.splitDirA.scale(m.splitDistA * separation),
                    m.splitDirB.scale(m.splitDistB * separation),
                    (float) (0.92 * separation),
                    true,
                    clock - Math.max(m.overlap, m.wall) < 5);
        }
        if (clock - m.overlap >= 8) return null;
        float since = clock - m.entered + partial;
        float tail = clock - m.overlap + partial;
        float fade = Math.min(1.0F, (since + 1.0F) / 3.0F) * Mth.clamp((8.0F - tail) / 6.0F, 0.0F, 1.0F);
        return new Echo(Vec3.ZERO, Vec3.ZERO, (since > 12 ? 0.46F : 0.78F) * fade, false, true);
    }

    static void render(MultiBufferSource.BufferSource buffers, ClientLevel level, Camera camera, float partial) {
        right = new Vec3(camera.getLeftVector()).scale(-1);
        up = new Vec3(camera.getUpVector());
        Vec3 eye = camera.getPosition();

        // Pass 1: Original condensing starlight block outlines for Ghost Footing.
        if (!TILES.isEmpty()) {
            VertexConsumer edges = buffers.getBuffer(GuidingStarEffects.STARLIGHT_RIBBONS);
            VertexConsumer stars = buffers.getBuffer(GuidingStarEffects.STARLIGHT_STARS);
            for (Tile tile : TILES.values()) {
                float age = clock - tile.born + partial;
                float tail = clock - tile.touched + partial;
                float alpha = Math.min(1.0F, (age + 1.0F) / 2.0F) * Mth.clamp((10.0F - tail) / 9.0F, 0.0F, 1.0F);
                GuidingStarEffects.drawCondensingStarlightOutline(edges, stars, tile.box, eye, right, up,
                        0, alpha, (clock % 24000 + partial) * 0.38F, true);
            }
            buffers.endBatch(GuidingStarEffects.STARLIGHT_RIBBONS);
            buffers.endBatch(GuidingStarEffects.STARLIGHT_STARS);
        }

        // Pass 2: Starlight collision-box wireframes & randomized split echoes.
        if (SpectralPlayerLayer.hasSamples()) {
            SpectralPlayerLayer.draw(buffers, right, up);
        }

        // Pass 3: All death-constellation-styled rings, tapered arcs, star connections & curved 4-point stars
        // rendered in one clean TRIANGLES pass (zero pixelated stellar_star_white.png sprites!).
        if (!ADAPT_RINGS.isEmpty() || !PHASE_ARCS.isEmpty() || !HITS.isEmpty()) {
            VertexConsumer stars = buffers.getBuffer(GuidingStarEffects.STARLIGHT_STARS);
            for (AdaptRing ring : ADAPT_RINGS) {
                drawAdaptRing(stars, level, ring, eye, partial);
            }
            for (PhaseArc arc : PHASE_ARCS) {
                drawPhaseArc(stars, level, arc, eye, partial);
            }
            for (Hit hit : HITS) {
                drawHit(stars, hit, eye, partial);
            }
            buffers.endBatch(GuidingStarEffects.STARLIGHT_STARS);
        }
    }

    private static void drawAdaptRing(VertexConsumer verts, ClientLevel level, AdaptRing ring, Vec3 eye, float partial) {
        float age = clock - ring.born + partial;
        float t = Mth.clamp(age / ring.duration, 0.0F, 1.0F);
        float fade = Mth.clamp(age / 3.0F, 0.0F, 1.0F) * (1.0F - t * t);
        if (fade <= 0.015F) return;

        Entity owner = level.getEntity(ring.playerId);
        Vec3 centerWorld = owner != null && owner.isAlive()
                ? owner.getPosition(partial).add(0.0, owner.getBbHeight() * 0.56, 0.0)
                : ring.fallbackPos;
        Vec3 c = centerWorld.subtract(eye);
        if (c.lengthSqr() > 64.0 * 64.0) return;

        boolean dual = ring.complete || ring.grant;
        float progress = ring.progress();
        int primaryRgb = stageColor(ring.stage, ring.maxStage, ring.complete, ring.grant);
        float expand = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        double baseR = dual ? Mth.lerp(expand, 0.55, 1.48) : Mth.lerp(expand, 0.52, 0.92 + progress * 0.55);
        double tilt = dual ? 0.28 : 0.20;
        double spin = ring.baseYaw + age * (dual ? 0.15 : 0.11);
        boolean near = c.lengthSqr() < 16.0 * 16.0;

        int outerNodes = resolveNodeCount(ring, progress);
        drawTiltedConstellationRing(verts, c, baseR, tilt, spin, primaryRgb, fade, outerNodes, progress, near);
        if (dual) {
            double innerR = Mth.lerp(expand, 0.42, 1.06);
            drawTiltedConstellationRing(verts, c, innerR, -tilt * 1.15, -spin * 1.1, PURPLE, fade * 0.92F, outerNodes, 1.0F, near);
        }
    }

    private static int resolveNodeCount(AdaptRing ring, float progress) {
        if (ring.grant) {
            return Mth.clamp(ring.maxStage, 5, 12);
        }
        if (ring.complete) {
            return Mth.clamp(ring.maxStage, 3, 12);
        }
        if (ring.maxStage <= 12) {
            return Mth.clamp(ring.stage, 1, ring.maxStage);
        }
        return Mth.clamp(Math.round(progress * 12.0F), 1, 12);
    }

    private static void drawTiltedConstellationRing(VertexConsumer verts, Vec3 center, double radius, double tilt,
                                                    double spin, int rgb, float alpha, int nodeCount, float progress, boolean near) {
        Vec3 axisU = new Vec3(Math.cos(spin), Math.sin(tilt), Math.sin(spin)).normalize();
        Vec3 axisV = UP.cross(axisU);
        if (axisV.lengthSqr() < 1.0E-4) axisV = X;
        axisV = axisV.normalize();
        Vec3 ringNormal = axisU.cross(axisV).normalize();
        axisV = ringNormal.cross(axisU).normalize();

        Vec3[] ringPts = new Vec3[32];
        for (int i = 0; i < 32; i++) {
            ringPts[i] = center.add(axisU.scale(COS[i] * radius)).add(axisV.scale(SIN[i] * radius));
        }
        ConstellationRenderer.spectralCurve(verts, ringPts, true, 0.011, 2.7, rgb, alpha * 0.92F, false);

        // Light up `nodeCount` (1..12) death-constellation Bézier 4-point stars evenly around the ring.
        double crowdScale = nodeCount > 6 ? 6.0 / nodeCount : 1.0;
        double starSize = (0.068 + 0.040 * progress) * crowdScale * (0.75 + 0.25 * alpha);
        Vec3[] nodes = new Vec3[nodeCount];
        for (int n = 0; n < nodeCount; n++) {
            double a = (n / (double) nodeCount) * Math.TAU;
            Vec3 pt = center.add(axisU.scale(Math.cos(a) * radius)).add(axisV.scale(Math.sin(a) * radius));
            nodes[n] = pt;
            if (pt.lengthSqr() > 0.02) {
                ConstellationRenderer.star(verts, pt, right, up, starSize, rgb, alpha, 0.45F);
            }
        }

        // At 3+ lit nodes, trace symmetric star-polygon death-constellation connections between the lit nodes.
        if (nodeCount >= 3) {
            int step = starPolygonStep(nodeCount);
            for (int n = 0; n < nodeCount; n++) {
                ConstellationRenderer.spectralConnection(verts, nodes[n], nodes[(n + step) % nodeCount],
                        rgb, alpha * 0.62F, near);
            }
        }
    }

    private static int starPolygonStep(int nodeCount) {
        if (nodeCount <= 4) return 1;
        if (nodeCount <= 6) return 2;
        return Math.max(2, (nodeCount - 1) / 2);
    }

    private static void drawPhaseArc(VertexConsumer verts, ClientLevel level, PhaseArc arc, Vec3 eye, float partial) {
        float age = clock - arc.born + partial;
        float t = Mth.clamp(age / 11.0F, 0.0F, 1.0F);
        float fade = 1.0F - t * t;
        if (fade <= 0.02F) return;

        Entity owner = level.getEntity(arc.playerId);
        Vec3 centerWorld = owner != null && owner.isAlive()
                ? owner.getPosition(partial).add(0.0, owner.getBbHeight() * 0.54, 0.0)
                : arc.fallbackPos;
        Vec3 c = centerWorld.subtract(eye);
        if (c.lengthSqr() > 48.0 * 48.0) return;

        Vec3 face = arc.incomingDir.multiply(1.0, 0.0, 1.0);
        if (face.lengthSqr() < 1.0E-4) face = Z;
        face = face.normalize().scale(-1.0);
        Vec3 tangent = new Vec3(-face.z, 0.0, face.x);

        double radius = Mth.lerp(1.0F - (1.0F - t) * (1.0F - t), 0.56, 1.05);
        int segs = 14;
        double span = 1.65;
        Vec3[] pts = new Vec3[segs + 1];
        for (int i = 0; i <= segs; i++) {
            double u = (i / (double) segs) * 2.0 - 1.0;
            double ang = u * span * 0.5;
            Vec3 radial = face.scale(Math.cos(ang)).add(tangent.scale(Math.sin(ang)));
            pts[i] = c.add(radial.scale(radius)).add(0.0, u * 0.16, 0.0);
        }
        ConstellationRenderer.spectralCurve(verts, pts, false, 0.016, 2.8, PURPLE, fade, true);

        Vec3 apex = pts[segs / 2];
        if (apex.lengthSqr() > 0.02) {
            ConstellationRenderer.star(verts, apex, right, up, 0.092 * (0.65 + 0.35 * fade), PURPLE, fade, 0.55F);
        }
    }

    private static void drawHit(VertexConsumer verts, Hit hit, Vec3 eye, float partial) {
        SpectralEffect fx = hit.effect;
        Vec3 center = fx.position().subtract(eye);
        if (center.lengthSqr() > 64.0 * 64.0) return;
        float t = Mth.clamp((clock - hit.born + partial) / 13.0F, 0.0F, 1.0F);
        float alpha = 1.0F - t * t;
        boolean close = center.lengthSqr() < 16.0 * 16.0;
        Vec3 direction = fx.direction().normalize();
        if (direction.lengthSqr() < 0.01) direction = Z;
        Vec3 side = Math.abs(direction.y) > 0.98 ? X : direction.cross(UP).normalize();
        Vec3 vertical = side.cross(direction).normalize();
        Vec3 exit = center.add(fx.direction());
        double radius = 0.11 + 0.31 * (1.0 - (1.0 - t) * (1.0 - t));

        drawCircleRing(verts, center, side.scale(radius), vertical.scale(radius), STAGE_2_RGB, alpha, close);
        drawCircleRing(verts, exit, side.scale(radius * 0.76), vertical.scale(radius * 0.76), PURPLE, alpha, close);
        ConstellationRenderer.spectralConnection(verts, center, exit, STAGE_2_RGB, alpha, close);

        if (center.lengthSqr() > 0.02) {
            ConstellationRenderer.star(verts, center, right, up, 0.088 * alpha, STAGE_2_RGB, alpha, 0.50F);
        }
        if (exit.lengthSqr() > 0.02) {
            ConstellationRenderer.star(verts, exit, right, up, 0.064 * alpha, PURPLE, alpha, 0.45F);
        }
    }

    private static void drawCircleRing(VertexConsumer verts, Vec3 origin, Vec3 axis, Vec3 vertical,
                                       int color, float alpha, boolean close) {
        int count = close ? 24 : 16;
        Vec3[] pts = new Vec3[count];
        for (int i = 0; i < count; i++) {
            double ang = i * Math.TAU / count;
            pts[i] = origin.add(axis.scale(Math.cos(ang))).add(vertical.scale(Math.sin(ang)));
        }
        ConstellationRenderer.spectralCurve(verts, pts, true, close ? 0.010 : 0.012, close ? 2.5 : 1.9, color, alpha, false);
    }

    private static int stageColor(int stage, int maxStage, boolean complete, boolean grant) {
        if (complete || grant) return STAGE_2_RGB;
        int intermediateMax = maxStage - 1;
        float t = intermediateMax <= 1
                ? Mth.clamp(stage / (float) Math.max(1, maxStage), 0.0F, 1.0F)
                : Mth.clamp((stage - 1) / (float) (intermediateMax - 1), 0.0F, 1.0F);
        float scaled = t * (STAGE_GRADIENT.length - 1);
        int idx = Math.min(STAGE_GRADIENT.length - 2, (int) scaled);
        float frac = scaled - idx;
        return FastColor.ARGB32.lerp(frac, STAGE_GRADIENT[idx], STAGE_GRADIENT[idx + 1]) & 0xFFFFFF;
    }

    private SpectralTraces() {}
}
