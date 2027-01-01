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

class SpectralTraces {

    private static final int STAGE_1_RGB = 0x74D4FF;
    private static final int STAGE_2_RGB = 0x58A6FF;
    private static final int STAGE_3_RGB = 0x7B7BFF;
    private static final int STAGE_4_RGB = 0x9E5BFF;
    private static final int[] STAGE_GRADIENT = {STAGE_1_RGB, STAGE_2_RGB, STAGE_3_RGB, STAGE_4_RGB};
    private static final int PURPLE = 0x8C5BFF;
    private static final int TRAIL_INTERVAL = 4;
    private static final int TRAIL_LIFETIME = 10;

    private static final Vec3 UP = new Vec3(0.0D, 1.0D, 0.0D);
    private static final Vec3 X = new Vec3(1.0D, 0.0D, 0.0D);
    private static final Vec3 Z = new Vec3(0.0D, 0.0D, 1.0D);
    private static final double[] COS = new double[33];
    private static final double[] SIN = new double[33];

    private static final Map<Integer, Motion> MOTION = new HashMap<>();
    private static final ArrayDeque<Hit> HITS = new ArrayDeque<>();
    private static final ArrayDeque<AdaptRing> ADAPT_RINGS = new ArrayDeque<>();
    private static final ArrayDeque<PhaseArc> PHASE_ARCS = new ArrayDeque<>();
    private static final Map<BlockPos, Tile> TILES = new HashMap<>();
    private static int clock;
    private static Vec3 right;
    private static Vec3 up;

    static {
        for (int i = 0; i <= 32; i++) {
            COS[i] = Math.cos(i * Math.TAU / 32.0D);
            SIN[i] = Math.sin(i * Math.TAU / 32.0D);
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
        return TILES.isEmpty()
                && HITS.isEmpty()
                && ADAPT_RINGS.isEmpty()
                && PHASE_ARCS.isEmpty()
                && !SpectralPlayerLayer.hasSamples();
    }

    static void tick(Minecraft mc, ClientLevel level) {
        clock++;
        HITS.removeIf(hit -> clock - hit.born >= 13);
        TILES.values().removeIf(tile -> clock - tile.touched > 9);
        ADAPT_RINGS.removeIf(ring -> clock - ring.born >= ring.duration);
        PHASE_ARCS.removeIf(arc -> clock - arc.born >= 11);

        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        for (Player player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || !SpectralAuthority.has(player)) continue;
            double distance = camera.distanceToSqr(player.position());
            if (distance > 64.0D * 64.0D || (player != mc.player && mc.player != null && player.isInvisibleTo(mc.player))) {
                continue;
            }
            Motion state = MOTION.get(player.getId());
            if (state == null || state.player != player) {
                state = new Motion(player);
                MOTION.put(player.getId(), state);
            }
            state.sampled = clock;
            while (!state.trail.isEmpty() && clock - state.trail.getFirst().born >= TRAIL_LIFETIME) {
                state.trail.removeFirst();
            }
            if ((clock & 1) == 0) {
                state.sample(level, distance < 32.0D * 32.0D);
            }
            if (SpectralMovement.isGhostFootingNow(player)) {
                BlockPos block = BlockPos.containing(player.getX(), player.getY() - 0.08D, player.getZ());
                if (TILES.size() < 96 || TILES.containsKey(block)) {
                    TILES.computeIfAbsent(block, Tile::new).touched = clock;
                }
            }
        }
        MOTION.values().removeIf(state -> state.sampled != clock);
    }

    static void spawnAdaptationRing(SpectralEffect fx, RandomSource random) {
        Minecraft mc = Minecraft.getInstance();
        boolean isGrant = fx.kind() == SpectralEffect.Kind.GRANT;
        boolean isComplete = fx.kind() == SpectralEffect.Kind.ADAPT_COMPLETE;
        int maxStage = Math.max(1, fx.maxStage());
        int stage = isGrant || isComplete ? maxStage : Mth.clamp(fx.stage(), 1, Math.max(1, maxStage - 1));
        int duration;
        if (isGrant) {
            duration = 30;
        } else if (isComplete) {
            duration = 24;
        } else {
            duration = 20;
        }
        if (ADAPT_RINGS.size() >= 24) {
            ADAPT_RINGS.removeFirst();
        }
        AdaptRing ring = new AdaptRing(fx.playerId(), fx.position(), stage, maxStage,
                isComplete, isGrant, duration, random.nextDouble() * Math.TAU);
        ADAPT_RINGS.addLast(ring);

        if (mc.player != null && mc.player.getId() == fx.playerId()) {
            float progress = ring.progress();
            int rgb = stageColor(stage, maxStage, isComplete, isGrant);
            float strength;
            if (isGrant) {
                strength = 0.34F;
            } else if (isComplete) {
                strength = 0.30F;
            } else {
                strength = 0.14F + progress * 0.125F;
            }
            float dur = isComplete || isGrant ? 0.48F : 0.28F;
            SpectralScreenOverlay.triggerPulse(rgb, strength, dur, 0.9F, 0.9F, 0.7F, 0.7F);
        }
    }

    static void impact(SpectralEffect fx, RandomSource random) {
        Minecraft mc = Minecraft.getInstance();
        if (fx.kind() == SpectralEffect.Kind.PHASE_PASS) {
            if (HITS.size() >= 32) {
                HITS.removeFirst();
            }
            HITS.addLast(new Hit(fx, clock));
            SpectralEffects.dust(fx.position().add(fx.direction()), fx.direction().normalize().scale(0.09D), 6, random);
            if (mc.player != null && mc.player.getId() == fx.playerId()) {
                SpectralScreenOverlay.triggerDirectionalPulse(mc.player, fx.direction(), STAGE_2_RGB, 0.22F, 0.28F);
            }
            return;
        }
        if (mc.level == null || !(mc.level.getEntity(fx.playerId()) instanceof Player player)) return;
        Motion state = MOTION.computeIfAbsent(player.getId(), id -> new Motion(player));
        state.shift = clock;
        Vec3 dir = fx.direction().lengthSqr() > 1.0E-4D ? fx.direction().normalize() : state.forward;

        Vec3 baseSide = dir.cross(UP);
        double baseAngle = baseSide.lengthSqr() > 0.01D
                ? Math.atan2(baseSide.z, baseSide.x)
                : random.nextDouble() * Math.TAU;
        double angleA = baseAngle + (random.nextDouble() - 0.5D) * 1.92D;
        double sepAngle = Math.toRadians(125.0D + random.nextDouble() * 110.0D);
        double angleB = angleA + sepAngle;
        double liftA = (random.nextDouble() - 0.45D) * 0.26D;
        double liftB = (random.nextDouble() - 0.45D) * 0.26D;
        state.splitDirA = new Vec3(Math.cos(angleA), liftA, Math.sin(angleA)).normalize();
        state.splitDirB = new Vec3(Math.cos(angleB), liftB, Math.sin(angleB)).normalize();
        state.splitDistA = 0.22D + random.nextDouble() * 0.24D;
        state.splitDistB = 0.22D + random.nextDouble() * 0.24D;

        if (PHASE_ARCS.size() >= 24) {
            PHASE_ARCS.removeFirst();
        }
        PHASE_ARCS.addLast(new PhaseArc(player.getId(), fx.position(), dir));
        SpectralEffects.dust(fx.position(), dir.scale(0.07D), 8, random);

        if (mc.player == player) {
            SpectralScreenOverlay.triggerDirectionalPulse(player, dir, PURPLE, 0.30F, 0.36F);
        }
    }

    static void collectAfterimages(Camera camera, float partial) {
        Vec3 eye = camera.getPosition();
        for (Motion state : MOTION.values()) {
            if (state.trail.isEmpty() || state.player.isInvisible() || state.player.isRemoved()
                    || (camera.getEntity() == state.player && !camera.isDetached())) {
                continue;
            }
            for (Afterimage image : state.trail) {
                float remaining = 1.0F - (clock - image.born + partial) / TRAIL_LIFETIME;
                SpectralPlayerLayer.addBox(image.box, eye,
                        new Echo(Vec3.ZERO, Vec3.ZERO, 0.84F * remaining * remaining, false, true));
            }
        }
    }

    static Echo echo(Player player, float partial) {
        Motion state = MOTION.get(player.getId());
        if (state == null || state.player != player) return null;
        float age = clock - state.shift + partial;
        if (age < 10.0F) {
            double separation = Math.sin(Math.PI * Math.sqrt(Mth.clamp(age / 10.0F, 0.0F, 1.0F)));
            return new Echo(
                    state.splitDirA.scale(state.splitDistA * separation),
                    state.splitDirB.scale(state.splitDistB * separation),
                    (float) (0.92D * separation),
                    true,
                    clock - Math.max(state.overlap, state.wall) < 5);
        }
        if (clock - state.overlap >= 8) return null;
        float since = clock - state.entered + partial;
        float tail = clock - state.overlap + partial;
        float fade = Math.min(1.0F, (since + 1.0F) / 3.0F) * Mth.clamp((8.0F - tail) / 6.0F, 0.0F, 1.0F);
        return new Echo(Vec3.ZERO, Vec3.ZERO, (since > 12.0F ? 0.46F : 0.78F) * fade, false, true);
    }

    static void render(MultiBufferSource.BufferSource buffers, ClientLevel level, Camera camera, float partial) {
        right = new Vec3(camera.getLeftVector()).scale(-1.0D);
        up = new Vec3(camera.getUpVector());
        Vec3 eye = camera.getPosition();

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

        if (SpectralPlayerLayer.hasSamples()) {
            SpectralPlayerLayer.draw(buffers, right, up);
        }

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
                ? owner.getPosition(partial).add(0.0D, owner.getBbHeight() * 0.56D, 0.0D)
                : ring.fallbackPos;
        Vec3 center = centerWorld.subtract(eye);
        if (center.lengthSqr() > 64.0D * 64.0D) return;

        boolean dual = ring.complete || ring.grant;
        float progress = ring.progress();
        int primaryRgb = stageColor(ring.stage, ring.maxStage, ring.complete, ring.grant);
        float expand = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        double baseR = dual ? Mth.lerp(expand, 0.55D, 1.48D) : Mth.lerp(expand, 0.52D, 0.92D + progress * 0.55D);
        double tilt = dual ? 0.28D : 0.20D;
        double spin = ring.baseYaw + age * (dual ? 0.15D : 0.11D);
        boolean near = center.lengthSqr() < 16.0D * 16.0D;

        int outerNodes = resolveNodeCount(ring, progress);
        drawTiltedConstellationRing(verts, center, baseR, tilt, spin, primaryRgb, fade, outerNodes, progress, near);
        if (dual) {
            double innerR = Mth.lerp(expand, 0.42D, 1.06D);
            drawTiltedConstellationRing(verts, center, innerR, -tilt * 1.15D, -spin * 1.1D,
                    PURPLE, fade * 0.92F, outerNodes, 1.0F, near);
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
                                                    double spin, int rgb, float alpha, int nodeCount,
                                                    float progress, boolean near) {
        Vec3 axisU = new Vec3(Math.cos(spin), Math.sin(tilt), Math.sin(spin)).normalize();
        Vec3 axisV = UP.cross(axisU);
        if (axisV.lengthSqr() < 1.0E-4D) {
            axisV = X;
        }
        axisV = axisV.normalize();
        Vec3 ringNormal = axisU.cross(axisV).normalize();
        axisV = ringNormal.cross(axisU).normalize();

        Vec3[] ringPts = new Vec3[32];
        for (int i = 0; i < 32; i++) {
            ringPts[i] = center.add(axisU.scale(COS[i] * radius)).add(axisV.scale(SIN[i] * radius));
        }
        ConstellationRenderer.spectralCurve(verts, ringPts, true, 0.011D, 2.7D, rgb, alpha * 0.92F, false);

        double crowdScale = nodeCount > 6 ? 6.0D / nodeCount : 1.0D;
        double starSize = (0.068D + 0.040D * progress) * crowdScale * (0.75D + 0.25D * alpha);
        Vec3[] nodes = new Vec3[nodeCount];
        for (int n = 0; n < nodeCount; n++) {
            double angle = (n / (double) nodeCount) * Math.TAU;
            Vec3 pt = center.add(axisU.scale(Math.cos(angle) * radius)).add(axisV.scale(Math.sin(angle) * radius));
            nodes[n] = pt;
            if (pt.lengthSqr() > 0.02D) {
                ConstellationRenderer.star(verts, pt, right, up, starSize, rgb, alpha, 0.45F);
            }
        }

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
                ? owner.getPosition(partial).add(0.0D, owner.getBbHeight() * 0.54D, 0.0D)
                : arc.fallbackPos;
        Vec3 center = centerWorld.subtract(eye);
        if (center.lengthSqr() > 48.0D * 48.0D) return;

        Vec3 face = arc.incomingDir.multiply(1.0D, 0.0D, 1.0D);
        if (face.lengthSqr() < 1.0E-4D) {
            face = Z;
        }
        face = face.normalize().scale(-1.0D);
        Vec3 tangent = new Vec3(-face.z, 0.0D, face.x);

        double radius = Mth.lerp(1.0F - (1.0F - t) * (1.0F - t), 0.56D, 1.05D);
        int segments = 14;
        double span = 1.65D;
        Vec3[] pts = new Vec3[segments + 1];
        for (int i = 0; i <= segments; i++) {
            double param = (i / (double) segments) * 2.0D - 1.0D;
            double angle = param * span * 0.5D;
            Vec3 radial = face.scale(Math.cos(angle)).add(tangent.scale(Math.sin(angle)));
            pts[i] = center.add(radial.scale(radius)).add(0.0D, param * 0.16D, 0.0D);
        }
        ConstellationRenderer.spectralCurve(verts, pts, false, 0.016D, 2.8D, PURPLE, fade, true);

        Vec3 apex = pts[segments / 2];
        if (apex.lengthSqr() > 0.02D) {
            ConstellationRenderer.star(verts, apex, right, up, 0.092D * (0.65D + 0.35D * fade), PURPLE, fade, 0.55F);
        }
    }

    private static void drawHit(VertexConsumer verts, Hit hit, Vec3 eye, float partial) {
        SpectralEffect fx = hit.effect;
        Vec3 center = fx.position().subtract(eye);
        if (center.lengthSqr() > 64.0D * 64.0D) return;
        float t = Mth.clamp((clock - hit.born + partial) / 13.0F, 0.0F, 1.0F);
        float alpha = 1.0F - t * t;
        boolean close = center.lengthSqr() < 16.0D * 16.0D;
        Vec3 direction = fx.direction().normalize();
        if (direction.lengthSqr() < 0.01D) {
            direction = Z;
        }
        Vec3 side = Math.abs(direction.y) > 0.98D ? X : direction.cross(UP).normalize();
        Vec3 vertical = side.cross(direction).normalize();
        Vec3 exit = center.add(fx.direction());
        double radius = 0.11D + 0.31D * (1.0D - (1.0D - t) * (1.0D - t));

        drawCircleRing(verts, center, side.scale(radius), vertical.scale(radius), STAGE_2_RGB, alpha, close);
        drawCircleRing(verts, exit, side.scale(radius * 0.76D), vertical.scale(radius * 0.76D), PURPLE, alpha, close);
        ConstellationRenderer.spectralConnection(verts, center, exit, STAGE_2_RGB, alpha, close);

        if (center.lengthSqr() > 0.02D) {
            ConstellationRenderer.star(verts, center, right, up, 0.088D * alpha, STAGE_2_RGB, alpha, 0.50F);
        }
        if (exit.lengthSqr() > 0.02D) {
            ConstellationRenderer.star(verts, exit, right, up, 0.064D * alpha, PURPLE, alpha, 0.45F);
        }
    }

    private static void drawCircleRing(VertexConsumer verts, Vec3 origin, Vec3 axis, Vec3 vertical,
                                       int color, float alpha, boolean close) {
        int count = close ? 24 : 16;
        Vec3[] pts = new Vec3[count];
        for (int i = 0; i < count; i++) {
            double angle = i * Math.TAU / count;
            pts[i] = origin.add(axis.scale(Math.cos(angle))).add(vertical.scale(Math.sin(angle)));
        }
        ConstellationRenderer.spectralCurve(verts, pts, true,
                close ? 0.010D : 0.012D, close ? 2.5D : 1.9D, color, alpha, false);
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

    record Echo(Vec3 offsetA, Vec3 offsetB, float light, boolean split, boolean through) {}

    private record Hit(SpectralEffect effect, int born) {}

    private record Afterimage(AABB box, int born) {}

    private static class Tile {

        final AABB box;
        final int born = clock;
        int touched = clock;

        Tile(BlockPos block) {
            this.box = new AABB(block);
        }
    }

    private static class AdaptRing {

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
            return this.complete || this.grant ? 1.0F : Mth.clamp(this.stage / (float) this.maxStage, 0.0F, 1.0F);
        }
    }

    private static class PhaseArc {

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

    private static class Motion {

        final Player player;
        final ArrayDeque<Afterimage> trail = new ArrayDeque<>();
        int shift = -100;
        int lastImage = -TRAIL_INTERVAL;
        Vec3 splitDirA = X;
        Vec3 splitDirB = X.scale(-1.0D);
        double splitDistA = 0.31D;
        double splitDistB = 0.31D;
        int sampled;
        int wall = -100;
        int overlap = -100;
        int entered;
        Vec3 forward = Z;
        Vec3 last;

        Motion(Player player) {
            this.player = player;
            this.last = player.position();
        }

        void sample(ClientLevel level, boolean near) {
            Vec3 pos = this.player.position();
            Vec3 delta = pos.subtract(this.last).multiply(1.0D, 0.0D, 1.0D);
            this.last = pos;
            if (delta.lengthSqr() > 0.0001D) {
                this.forward = delta.normalize();
            }
            double seam = SpectralMovement.phaseHeight(this.player);
            if (seam > 0.0D) {
                if (near && clock - this.lastImage >= TRAIL_INTERVAL) {
                    this.trail.addLast(new Afterimage(this.player.getBoundingBox(), clock));
                    this.lastImage = clock;
                }
                double height = Math.min(seam + 0.035D, this.player.getBbHeight());
                if (clock - this.wall > 7 || (delta.lengthSqr() > 0.002D && clock % 8 == 0)) {
                    SpectralEffects.dust(pos.add(0.0D, height, 0.0D), this.forward.scale(-0.035D), 4, level.random);
                }
                this.wall = clock;
            }

            if (near && !this.player.isPassenger() && !level.getEntities(this.player,
                    this.player.getBoundingBox().deflate(0.055D),
                    e -> e.isAlive() && !e.isSpectator() && (e instanceof LivingEntity || e.canBeCollidedWith()))
                    .isEmpty()) {
                if (clock - this.overlap > 6) {
                    this.entered = clock;
                    SpectralEffects.dust(pos.add(0.0D, 0.85D, 0.0D), this.forward.scale(-0.06D), 5, level.random);
                }
                this.overlap = clock;
            } else if (clock - this.overlap == 2) {
                SpectralEffects.dust(pos.add(0.0D, 0.7D, 0.0D), UP.scale(0.025D), 3, level.random);
            }
        }
    }
}
