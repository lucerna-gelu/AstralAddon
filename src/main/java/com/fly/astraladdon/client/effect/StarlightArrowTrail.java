package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.StarRainTrail;
import com.fly.astraladdon.client.render.TrailCurve;
import com.fly.astraladdon.common.entity.StarlightArrowProjectile;
import com.fly.astraladdon.common.visual.StarlightArrowEffect;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public class StarlightArrowTrail {

    private static final int MAX_POINTS = 18;
    private static final int FADE_TICKS = 5;
    private static final double MAX_JUMP_SQUARED = 12.0 * 12.0;
    private static final double VOLLEY_LENGTH = 4.6;
    private static final double FOCUS_LENGTH = 9.0;
    // Offset trail start behind the crossguard so the front shaft stays unobstructed.
    private static final double CORE_BACK_FOCUS = 0.68;
    private static final double CORE_BACK_VOLLEY = 0.56;
    private static final double FOCUS_OUTER_HALF_WIDTH = 0.082;
    private static final double FOCUS_INNER_HALF_WIDTH = 0.030;
    private static final double VOLLEY_OUTER_HALF_WIDTH = 0.070;
    private static final double VOLLEY_INNER_HALF_WIDTH = 0.025;

    private static final Map<Integer, Trail> TRAILS = new HashMap<>();
    private static final List<Trail> FADING_IMPACTS = new ArrayList<>();

    private static ClientLevel trailLevel;
    private static long trailTick;

    public static void clear() {
        useLevel(null);
    }

    @SubscribeEvent
    public static void onArrowJoin(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof StarlightArrowProjectile arrow && event.getLevel() instanceof ClientLevel level) {
            useLevel(level);
            TRAILS.put(arrow.getId(), new Trail(arrow, arrow.position()));
        }
    }

    @SubscribeEvent
    public static void onArrowTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof StarlightArrowProjectile arrow)
                || !(arrow.level() instanceof ClientLevel level)) {
            return;
        }
        useLevel(level);
        Trail trail = TRAILS.get(arrow.getId());
        if (trail != null && trail.finishedAtImpact) return;
        if (arrow.embedded() || arrow.isRemoved()) {
            if (trail != null && !trail.ended) {
                trail.sample(arrow.position(), trailTick);
                trail.ended = true;
                trail.blockImpact = arrow.embedded();
            }
        } else {
            if (trail == null) {
                trail = new Trail(arrow, previousRenderPosition(arrow));
                TRAILS.put(arrow.getId(), trail);
            }
            trail.ended = false;
            trail.updateDirection(arrow);
            Vec3 position = arrow.position();
            if (!arrow.falling()) {
                while (!trail.points.isEmpty()
                        && position.subtract(trail.points.getLast().pos).dot(trail.direction) < -0.04) {
                    trail.points.removeLast();
                }
            }
            trail.sample(position, trailTick);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Pre event) {
        Minecraft client = Minecraft.getInstance();
        useLevel(client.level);
        if (trailLevel != null && !client.isPaused()) {
            long now = ++trailTick;
            TRAILS.values().removeIf(trail -> now - trail.lastFlightTick > FADE_TICKS);
            FADING_IMPACTS.removeIf(trail -> now - trail.lastFlightTick > FADE_TICKS);
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES
                || (TRAILS.isEmpty() && FADING_IMPACTS.isEmpty())) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.level != trailLevel || trailLevel == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Camera camera = event.getCamera();
        Vec3 cameraPosition = camera.getPosition();
        Vec3 right = new Vector3(1, 0, 0).rotate(camera.rotation()).toVector3d();
        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
        VertexConsumer vertices = buffers.getBuffer(StarRainTrail.GEOMETRY);
        for (Trail trail : TRAILS.values()) {
            renderTrail(vertices, trail, cameraPosition, right, partial);
        }
        for (Trail trail : FADING_IMPACTS) {
            renderTrail(vertices, trail, cameraPosition, right, partial);
        }
        buffers.endBatch(StarRainTrail.GEOMETRY);
    }

    static void onImpact(ClientLevel level, StarlightArrowEffect effect) {
        useLevel(level);
        Trail trail = TRAILS.get(effect.arrowId());
        if (trail == null && level.getEntity(effect.arrowId()) instanceof StarlightArrowProjectile arrow) {
            trail = new Trail(arrow, effect.start());
            TRAILS.put(effect.arrowId(), trail);
        }
        if (trail == null) return;
        trail.finishAt(effect);
        if (effect.kind() == StarlightArrowEffect.Kind.IMPACT) {
            FADING_IMPACTS.add(trail);
            TRAILS.put(effect.arrowId(), new Trail(trail.arrow, effect.position()));
        }
    }

    private static void useLevel(ClientLevel level) {
        if (trailLevel != level) {
            TRAILS.clear();
            FADING_IMPACTS.clear();
            trailLevel = level;
            trailTick = 0;
        }
    }

    private static void renderTrail(VertexConsumer vertices, Trail trail, Vec3 camera, Vec3 right, float partial) {
        StarlightArrowProjectile arrow = trail.arrow;
        boolean flying = !trail.ended && !arrow.isRemoved() && !arrow.embedded() && trail.lastFlightTick == trailTick;
        float opacity = flying ? 1F : 1F - (trailTick - trail.lastFlightTick + partial) / FADE_TICKS;
        if (opacity <= 0F || trail.points.isEmpty()) return;
        Vec3 head = flying ? previousRenderPosition(arrow).lerp(arrow.position(), partial) : trail.points.getLast().pos;
        if (head.distanceToSqr(camera) > 192 * 192) return;
        if (arrow.falling()) {
            drawVolley(vertices, trail, head, camera, right, opacity, flying);
        } else if (trail.points.size() >= 2) {
            drawFocus(vertices, trail, head, camera, right, opacity, flying);
        }
    }

    private static Vec3 previousRenderPosition(StarlightArrowProjectile arrow) {
        return new Vec3(arrow.xOld, arrow.yOld, arrow.zOld);
    }

    private static void drawVolley(VertexConsumer vertices, Trail trail, Vec3 head, Vec3 camera, Vec3 right,
                                   float opacity, boolean flying) {
        double travelled = head.subtract(trail.launch).dot(trail.direction);
        if (travelled <= 0.05) return;
        boolean entityImpact = trail.finishedAtImpact && !trail.blockImpact;
        double leadSkip = entityImpact ? 0.0 : Math.min(travelled * 0.42, CORE_BACK_VOLLEY);
        double length = Math.min(travelled - leadSkip, VOLLEY_LENGTH);
        if (length <= 0.05) return;

        Vec3 start = head.subtract(trail.direction.scale(leadSkip)).subtract(camera);
        Vec3 end = start.subtract(trail.direction.scale(length));
        Vec3 midWhite = start.subtract(trail.direction.scale(length * 0.48));
        Vec3 side = ribbonSide(start, trail.direction, right);

        StarRainTrail.strip(vertices, start, end, side.scale(VOLLEY_OUTER_HALF_WIDTH), Vec3.ZERO,
                StarlightArrowEffects.RAIN_TINT, 0.62F * opacity, 0F);
        StarRainTrail.strip(vertices, start, midWhite, side.scale(VOLLEY_INNER_HALF_WIDTH), Vec3.ZERO,
                0xFFFFFF, 0.84F * opacity, 0F);
    }

    private static void drawFocus(VertexConsumer vertices, Trail trail, Vec3 head, Vec3 camera, Vec3 right,
                                  float opacity, boolean flying) {
        int tint = StarlightArrowEffects.FOCUS_TINT;
        List<Vec3> path = new ArrayList<>(trail.points.size() + 1);
        path.add(head.subtract(camera));
        Iterator<Sample> points = trail.points.descendingIterator();
        // Skip the newest raw point while flying because head is the interpolated frame position.
        if (flying && points.hasNext()) {
            points.next();
        }
        while (points.hasNext()) {
            Vec3 point = points.next().pos.subtract(camera);
            Vec3 offset = point.subtract(path.getLast());
            if (offset.lengthSqr() < 1.0E-6) continue;
            if (path.size() == 1 && flying && trail.direction.lengthSqr() > 0.0 && offset.dot(trail.direction) > 0.02) {
                continue;
            }
            path.add(point);
        }
        if (path.size() < 2) return;

        List<Vec3> curve = TrailCurve.smooth(path);
        double curveLen = polylineLength(curve);
        if (curveLen < 0.04) return;

        // Extend into the impact point on entity hit so the flash connects with the ribbon.
        boolean entityImpact = trail.finishedAtImpact && !trail.blockImpact;
        double leadSkip = entityImpact ? 0.0 : Math.min(curveLen * 0.45, CORE_BACK_FOCUS);
        List<Vec3> visible = trimFront(curve, leadSkip);
        if (visible.size() < 2) return;

        double maxTrailLen = Math.min(FOCUS_LENGTH, polylineLength(visible));
        if (maxTrailLen < 0.04) return;

        Vec3 previous = visible.getFirst();
        Vec3 previousSide = ribbonSide(previous, visible.get(1).subtract(previous), right);
        double total = 0.0;
        float startT = 1F;

        for (int i = 1; i < visible.size() && total < maxTrailLen; i++) {
            Vec3 point = visible.get(i);
            Vec3 offset = point.subtract(previous);
            double step = offset.length();
            if (step < 1.0E-4) continue;

            Vec3 next = i + 1 < visible.size() ? visible.get(i + 1) : point;
            Vec3 side = ribbonSide(point, next.subtract(previous), right);
            if (side.dot(previousSide) < 0.0) {
                side = side.scale(-1);
            }

            double used = Math.min(step, maxTrailLen - total);
            Vec3 tail = previous.lerp(point, used / step);
            total += used;
            float endT = (float) Math.max(0.0, 1.0 - total / maxTrailLen);

            double wStart = FOCUS_OUTER_HALF_WIDTH * Math.pow(startT, 0.85);
            double wEnd = FOCUS_OUTER_HALF_WIDTH * Math.pow(endT, 0.85);
            float aStart = 0.74F * opacity * (float) Math.pow(startT, 0.90);
            float aEnd = 0.74F * opacity * (float) Math.pow(endT, 0.90);
            StarRainTrail.strip(vertices, previous, tail, previousSide.scale(wStart), side.scale(wEnd),
                    tint, aStart, aEnd);

            float coreStart = Math.max(0F, (startT - 0.22F) / 0.78F);
            float coreEnd = Math.max(0F, (endT - 0.22F) / 0.78F);
            if (coreStart > 0.001F || coreEnd > 0.001F) {
                double iwStart = FOCUS_INNER_HALF_WIDTH * coreStart * coreStart;
                double iwEnd = FOCUS_INNER_HALF_WIDTH * coreEnd * coreEnd;
                StarRainTrail.strip(vertices, previous, tail, previousSide.scale(iwStart), side.scale(iwEnd),
                        0xFFFFFF, 0.92F * opacity * coreStart, 0.92F * opacity * coreEnd);
            }

            previous = tail;
            previousSide = side;
            startT = endT;
        }
    }

    private static double polylineLength(List<Vec3> pts) {
        double sum = 0.0;
        for (int i = 1; i < pts.size(); i++) {
            sum += pts.get(i).distanceTo(pts.get(i - 1));
        }
        return sum;
    }

    private static List<Vec3> trimFront(List<Vec3> pts, double skip) {
        if (skip <= 1.0E-4 || pts.size() < 2) return pts;
        double remaining = skip;
        for (int i = 1; i < pts.size(); i++) {
            Vec3 a = pts.get(i - 1);
            Vec3 b = pts.get(i);
            double seg = a.distanceTo(b);
            if (seg <= 1.0E-5) continue;
            if (remaining < seg) {
                List<Vec3> out = new ArrayList<>(pts.size() - i + 1);
                out.add(a.lerp(b, remaining / seg));
                for (int j = i; j < pts.size(); j++) {
                    out.add(pts.get(j));
                }
                return out;
            }
            remaining -= seg;
        }
        return List.of();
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

    private record Sample(Vec3 pos, long tick) {}

    private static class Trail {

        private final StarlightArrowProjectile arrow;
        private final Deque<Sample> points = new ArrayDeque<>(MAX_POINTS);
        private Vec3 launch;
        private Vec3 direction = Vec3.ZERO;
        private long lastFlightTick;
        private boolean ended;
        private boolean finishedAtImpact;
        private boolean blockImpact;

        private Trail(StarlightArrowProjectile arrow, Vec3 launch) {
            this.arrow = arrow;
            this.launch = launch;
            this.points.add(new Sample(launch, trailTick));
            this.lastFlightTick = trailTick;
        }

        private void updateDirection(StarlightArrowProjectile arrow) {
            Vec3 velocity = arrow.getDeltaMovement();
            if (velocity.lengthSqr() < 1.0E-6) return;
            Vec3 next = velocity.normalize();
            if (arrow.falling() && this.direction.lengthSqr() > 0.0 && this.direction.dot(next) < 0.95) {
                this.launch = previousRenderPosition(arrow);
            }
            this.direction = next;
        }

        private void sample(Vec3 position, long tick) {
            Sample previous = this.points.peekLast();
            double distance = previous == null ? Double.POSITIVE_INFINITY : previous.pos.distanceToSqr(position);
            if (distance > MAX_JUMP_SQUARED) {
                this.points.clear();
            }
            if (distance > 1.0E-4) {
                if (this.points.size() == MAX_POINTS) {
                    this.points.removeFirst();
                }
                this.points.addLast(new Sample(position, tick));
            }
            this.lastFlightTick = tick;
        }

        private void finishAt(StarlightArrowEffect effect) {
            if (effect.direction().lengthSqr() > 0.0) {
                this.direction = effect.direction();
            }
            // Drop recent predicted samples that overshot the impact while keeping earlier curve history.
            while (!this.points.isEmpty()) {
                Sample last = this.points.getLast();
                boolean recentPrediction = last.tick >= trailTick - 1;
                double along = last.pos.subtract(effect.start()).dot(this.direction);
                if (along >= -0.15 || (recentPrediction && last.pos.distanceToSqr(effect.start()) < 0.64)) {
                    this.points.removeLast();
                } else {
                    break;
                }
            }
            if (effect.position().subtract(effect.start()).dot(this.direction) > 0.05) {
                if (this.points.isEmpty() || this.points.getLast().pos.distanceToSqr(effect.start()) > 0.04) {
                    this.sample(effect.start(), trailTick);
                }
                if (effect.start().subtract(this.launch).dot(this.direction) < 0.0) {
                    this.launch = effect.start();
                }
            }
            this.sample(effect.position(), trailTick);
            this.ended = true;
            this.finishedAtImpact = true;
            this.blockImpact = effect.kind() == StarlightArrowEffect.Kind.BLOCK_IMPACT;
        }
    }
}
