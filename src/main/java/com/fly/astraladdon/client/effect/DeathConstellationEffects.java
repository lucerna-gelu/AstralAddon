package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.client.sound.ClientSoundsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.visual.DeathConstellationEffect;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.UUID;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class DeathConstellationEffects {
    private static final int CAPTURE_TICKS = 3;
    private static final int DURATION = 27;
    private static final int MAX_EFFECTS = 72;
    private static final int MAX_FACE_SAMPLES = 512;
    private static final SequencedMap<Integer, Death> DEATHS = new LinkedHashMap<>();
    // Keep the smoke replacement attached to the entity even after the constellation has faded.
    private static final Map<Entity, UUID> REPLACED_DEATHS = new WeakHashMap<>();
    private static ClientLevel level;
    private static long lastDissolveSoundTick = Long.MIN_VALUE;

    private DeathConstellationEffects() {}

    public static void play(DeathConstellationEffect effect) {
        useLevel(Minecraft.getInstance().level);
        if (level == null) return;
        Entity entity = level.getEntity(effect.entityId());
        if (entity != null && entity.getUUID().equals(effect.entityUuid())) {
            REPLACED_DEATHS.put(entity, effect.entityUuid());
        }
        Death old = DEATHS.get(effect.entityId());
        if (old != null && old.effect.entityUuid().equals(effect.entityUuid())) return;
        if (DEATHS.size() >= MAX_EFFECTS) DEATHS.pollFirstEntry();
        long now = level.getGameTime();
        DEATHS.put(effect.entityId(), new Death(effect, now));
        if (now - lastDissolveSoundTick >= 6) {
            lastDissolveSoundTick = now;
            Vec3 soundPos = entity != null ? entity.getBoundingBox().getCenter() : effect.center();
            ClientSoundsAA.playWorld(soundPos, SoundsAA.DEATH_CONSTELLATION_DISSOLVE.get(),
                    0.44F, 0.94F + level.random.nextFloat() * 0.16F);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        useLevel(Minecraft.getInstance().level);
        if (level == null) return;
        long now = level.getGameTime();
        DEATHS.values().removeIf(death -> now - (death.points.isEmpty() ? death.received : death.started) >= DURATION);
    }

    private static void useLevel(@Nullable ClientLevel current) {
        if (level != current) {
            level = current;
            lastDissolveSoundTick = Long.MIN_VALUE;
            DEATHS.clear();
            REPLACED_DEATHS.clear();
        }
    }

    @Nullable
    private static Death getDeath(Entity entity) {
        if (entity.level() != level || DEATHS.isEmpty()) return null;
        Death death = DEATHS.get(entity.getId());
        return death != null && death.effect.entityUuid().equals(entity.getUUID()) ? death : null;
    }

    public static boolean hideModel(Entity entity) {
        Death death = getDeath(entity);
        return death != null && death.captured;
    }

    public static boolean replacesDeathPoof(Entity entity) {
        return entity.level() == level && (entity.getUUID().equals(REPLACED_DEATHS.get(entity)) || getDeath(entity) != null);
    }

    @Nullable
    public static SurfaceCapture beginCapture(Entity entity) {
        Death death = getDeath(entity);
        if (death == null || !death.points.isEmpty()) return null;
        return new SurfaceCapture(death, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || DEATHS.isEmpty()
                || level != Minecraft.getInstance().level || level == null) return;
        long now = level.getGameTime();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        var camera = event.getCamera();
        Vec3 cameraPosition = camera.getPosition();
        Vec3 right = new Vector3(1, 0, 0).rotate(camera.rotation()).toVector3d();
        Vec3 up = new Vector3(0, 1, 0).rotate(camera.rotation()).toVector3d();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        // Draw after world translucency is composited, reusing the world render's view transform.
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix().mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        try {
            var vertices = buffers.getBuffer(ConstellationRenderer.TYPE);
            for (Death death : DEATHS.values()) {
                if (death.points.isEmpty() && now - death.received >= CAPTURE_TICKS) death.useFallback(now);
                if (!death.points.isEmpty()) death.render(vertices, cameraPosition, right, up, now - death.started + partialTick);
            }
            buffers.endBatch(ConstellationRenderer.TYPE);
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    public static final class SurfaceCapture implements VertexConsumer {
        private final Death death;
        private final Vec3 camera;
        private final List<Vec3> samples = new ArrayList<>();
        private double x;
        private double y;
        private double z;
        private int corners;

        private SurfaceCapture(Death death, Vec3 camera) {
            this.death = death;
            this.camera = camera;
        }

        @Override
        public VertexConsumer addVertex(float vx, float vy, float vz) {
            if (samples.size() == MAX_FACE_SAMPLES) return this;
            // The body model emits quads in render space. Each face center is inside the model silhouette.
            x += vx;
            y += vy;
            z += vz;
            if (++corners == 4) {
                samples.add(camera.add(x * 0.25, y * 0.25, z * 0.25));
                x = y = z = 0;
                corners = 0;
            }
            return this;
        }

        public void finish() {
            if (samples.size() < 3 || level == null) return;
            List<Vec3> points = selectPoints(samples, death.extent);
            if (points.size() < 3) return;
            death.start(points, level.getGameTime());
            death.captured = true;
        }

        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float nx, float ny, float nz) { return this; }
    }

    static List<Vec3> selectPoints(List<Vec3> samples, double extent) {
        int count = extent > 2.5 ? 7 : 6;
        double spacing = Math.max(0.06, extent * 0.16);
        List<Vec3> points = new ArrayList<>(count);
        points.add(samples.stream().max(Comparator.comparingDouble(point -> point.y)).orElseThrow());
        while (points.size() < count) {
            Vec3 farthest = null;
            double best = spacing * spacing;
            for (Vec3 candidate : samples) {
                double nearest = Double.POSITIVE_INFINITY;
                for (Vec3 point : points) nearest = Math.min(nearest, point.distanceToSqr(candidate));
                if (nearest > best) {
                    best = nearest;
                    farthest = candidate;
                }
            }
            if (farthest == null) break;
            points.add(farthest);
        }
        return points;
    }

    private record Edge(int from, int to) {}

    private static List<Edge> connect(List<Vec3> points, double extent) {
        var edges = new ArrayList<Edge>();
        boolean[] linked = new boolean[points.size()];
        linked[0] = true;
        while (edges.size() + 1 < points.size()) {
            double shortest = Double.POSITIVE_INFINITY;
            Edge next = null;
            for (int i = 0; i < points.size(); i++) {
                if (!linked[i]) continue;
                for (int j = 0; j < points.size(); j++) {
                    if (linked[j]) continue;
                    double distance = points.get(i).distanceToSqr(points.get(j));
                    if (distance < shortest) {
                        shortest = distance;
                        next = new Edge(i, j);
                    }
                }
            }
            edges.add(next);
            linked[next.to()] = true;
        }
        // Close up to two short triangles like the reference constellation, keeping the rest open.
        for (int i = 0; i < 2; i++) {
            Edge extra = shortTriangle(points, edges, extent * 0.65);
            if (extra == null) break;
            edges.add(extra);
        }
        return edges;
    }

    @Nullable
    private static Edge shortTriangle(List<Vec3> points, List<Edge> edges, double maxLength) {
        double best = maxLength * maxLength;
        Edge found = null;
        for (int center = 0; center < points.size(); center++) {
            for (int a = 0; a < points.size(); a++) {
                if (!hasEdge(edges, center, a)) continue;
                for (int b = a + 1; b < points.size(); b++) {
                    if (!hasEdge(edges, center, b) || hasEdge(edges, a, b)) continue;
                    Vec3 first = points.get(a).subtract(points.get(center));
                    Vec3 second = points.get(b).subtract(points.get(center));
                    double distance = first.distanceToSqr(second);
                    if (distance < best && first.normalize().cross(second.normalize()).lengthSqr() > 0.19) {
                        best = distance;
                        found = new Edge(a, b);
                    }
                }
            }
        }
        return found;
    }

    private static boolean hasEdge(List<Edge> edges, int a, int b) {
        return edges.contains(new Edge(a, b)) || edges.contains(new Edge(b, a));
    }

    private static final class Death {
        private final DeathConstellationEffect effect;
        private final double extent;
        private final long received;
        private long started;
        private boolean captured;
        private Vec3 center;
        private List<Vec3> points = List.of();
        private List<Edge> edges = List.of();
        private List<Spark> sparks = List.of();

        private Death(DeathConstellationEffect effect, long received) {
            this.effect = effect;
            this.received = received;
            extent = Math.max(0.35, Math.max(effect.width(), effect.height()));
        }

        private void start(List<Vec3> points, long now) {
            this.points = points;
            started = now;
            center = points.stream().reduce(Vec3.ZERO, Vec3::add).scale(1.0 / points.size());
            edges = connect(points, extent);
            var random = RandomSource.create(effect.entityUuid().getLeastSignificantBits());
            var fragments = new ArrayList<Spark>();
            for (Vec3 point : points) {
                Vec3 scatter = point.subtract(center).scale(0.28);
                for (int i = 0; i < 3; i++) {
                    Vec3 drift = scatter.add((random.nextDouble() - 0.5) * 0.3,
                            0.15 + random.nextDouble() * 0.34, (random.nextDouble() - 0.5) * 0.3);
                    fragments.add(new Spark(point, drift, 10 + random.nextFloat() * 5, 0.16F + random.nextFloat() * 0.17F));
                }
            }
            sparks = fragments;
        }

        private void useFallback(long now) {
            Vec3 center = effect.center();
            double w = Math.max(0.2, effect.width());
            double h = Math.max(0.2, effect.height());
            float angle = (float) ((effect.entityUuid().getLeastSignificantBits() & 255) * (Math.TAU / 256));
            List<Vec3> offsets = List.of(new Vec3(0, h * 0.36, 0), new Vec3(w * 0.32, h * 0.1, w * 0.18),
                    new Vec3(-w * 0.30, -h * 0.07, w * 0.13), new Vec3(w * 0.14, -h * 0.36, -w * 0.22),
                    new Vec3(-w * 0.16, h * 0.13, -w * 0.34));
            start(offsets.stream().map(offset -> center.add(offset.yRot(angle))).toList(), now);
        }

        private void render(VertexConsumer vertices, Vec3 camera, Vec3 right, Vec3 up, float age) {
            double radius = Mth.clamp(extent * 0.046, 0.027, 0.23);
            float lineAlpha = 1 - window(age, 10, 17);
            float lift = window(age, 11, DURATION);
            double rise = lift * lift * Mth.clamp(extent * 0.17, 0.16, 0.65);
            if (lineAlpha > 0) {
                for (int i = 0; i < edges.size(); i++) {
                    Edge edge = edges.get(i);
                    float progress = window(age, 1F + i * 0.62F, 4.5F + i * 0.62F);
                    ConstellationRenderer.connection(vertices, points.get(edge.from()).subtract(camera),
                            points.get(edge.to()).subtract(camera), radius, effect.glowColor(), progress, lineAlpha * progress);
                }
            }
            float starAlpha = window(age, 0, 2.2F) * (1 - window(age, 15, 24));
            for (int i = 0; i < points.size() && starAlpha > 0; i++) {
                Vec3 point = points.get(i);
                Vec3 drift = point.subtract(center).scale(0.30 * lift * lift);
                ConstellationRenderer.star(vertices, point.add(drift).add(0, rise, 0).subtract(camera),
                        right, up, radius * (i == 0 ? 1.15 : 0.92) * (1 - 0.4 * lift), effect.glowColor(), starAlpha);
            }
            for (Spark spark : sparks) {
                float travel = window(age, spark.starts(), DURATION);
                if (travel <= 0 || travel >= 1) continue;
                Vec3 position = spark.origin().add(spark.drift().scale(travel)).subtract(camera);
                float alpha = Mth.clamp(travel * 6, 0, 1) * (1 - travel) * 0.77F;
                ConstellationRenderer.star(vertices, position, right, up, radius * spark.size(), effect.glowColor(), alpha);
            }
        }
    }

    private static float window(float age, float from, float to) {
        return Mth.clamp((age - from) / (to - from), 0F, 1F);
    }

    private record Spark(Vec3 origin, Vec3 drift, float starts, float size) {}
}
