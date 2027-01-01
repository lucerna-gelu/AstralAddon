package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.client.sound.ClientSoundsAA;
import com.fly.astraladdon.common.event.handler.WhereStarsReturnHandler;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.util.CooldownTracker;
import com.fly.astraladdon.common.visual.DeathConstellationEffect;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4fStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.UUID;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public class DeathConstellationEffects {

    private static final int CAPTURE_TICKS = 3;
    private static final int BASE_DURATION = 27;
    private static final int TIME_SCALE = 3;
    private static final int MAX_EFFECTS = 72;
    private static final int MAX_FACE_SAMPLES = 512;

    private static final SequencedMap<Integer, Death> DEATHS = new LinkedHashMap<>();
    // Keep the smoke replacement attached to the entity even after the constellation has faded.
    private static final Map<Entity, UUID> REPLACED_DEATHS = new WeakHashMap<>();
    private static ClientLevel level;
    private static long lastDissolveSoundTick = CooldownTracker.UNSET;

    public static void play(DeathConstellationEffect effect) {
        useLevel(Minecraft.getInstance().level);
        if (level == null) return;
        Entity entity = level.getEntity(effect.entityId());
        if (entity != null && entity.getUUID().equals(effect.entityUuid())) {
            REPLACED_DEATHS.put(entity, effect.entityUuid());
        }
        Death old = DEATHS.get(effect.entityId());
        if (old != null && old.effect.entityUuid().equals(effect.entityUuid())) return;
        if (DEATHS.size() >= MAX_EFFECTS) {
            DEATHS.pollFirstEntry();
        }
        long now = level.getGameTime();
        DEATHS.put(effect.entityId(), new Death(effect, now));
        if (CooldownTracker.ready(now, lastDissolveSoundTick, 6)) {
            lastDissolveSoundTick = now;
            Vec3 soundPos = entity != null ? entity.getBoundingBox().getCenter() : effect.center();
            ClientSoundsAA.playWorld(soundPos, SoundsAA.DEATH_CONSTELLATION_DISSOLVE.get(),
                    0.44F, 0.94F + level.random.nextFloat() * 0.16F);
        }
    }

    public static void clear() {
        DEATHS.clear();
        REPLACED_DEATHS.clear();
        level = null;
        lastDissolveSoundTick = CooldownTracker.UNSET;
    }

    public static boolean hideModel(Entity entity) {
        Death death = getDeath(entity);
        return death != null && death.captured;
    }

    public static boolean replacesDeathPoof(Entity entity) {
        return entity.level() == level
                && (entity.getUUID().equals(REPLACED_DEATHS.get(entity)) || getDeath(entity) != null);
    }

    @Nullable
    public static SurfaceCapture beginCapture(Entity entity) {
        Death death = getDeath(entity);
        if (death == null || death.layout != null) return null;
        return new SurfaceCapture(death, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        useLevel(Minecraft.getInstance().level);
        if (level == null) return;
        long now = level.getGameTime();
        DEATHS.values().removeIf(death -> {
            long start = death.layout == null ? death.received : death.started;
            int maxTicks = death.effect.absorberId() >= 0
                    ? WhereStarsReturnHandler.DETACH_TICKS + 18
                    : BASE_DURATION * TIME_SCALE;
            return now - start >= maxTicks;
        });
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL
                || DEATHS.isEmpty()
                || level != Minecraft.getInstance().level
                || level == null) {
            return;
        }
        long now = level.getGameTime();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Camera camera = event.getCamera();
        Vec3 cameraPosition = camera.getPosition();
        Vec3 right = new Vector3(1.0D, 0.0D, 0.0D).rotate(camera.rotation()).toVector3d();
        Vec3 up = new Vector3(0.0D, 1.0D, 0.0D).rotate(camera.rotation()).toVector3d();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        // Draw after world translucency is composited, reusing the world render's view transform.
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix().mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        try {
            VertexConsumer vertices = buffers.getBuffer(ConstellationRenderer.TYPE);
            for (Death death : DEATHS.values()) {
                if (death.layout == null && now - death.received >= CAPTURE_TICKS) {
                    death.useFallback(now);
                }
                if (death.layout != null) {
                    float age = (now - death.started + partialTick) / TIME_SCALE;
                    death.render(vertices, cameraPosition, right, up, age);
                }
            }
            buffers.endBatch(ConstellationRenderer.TYPE);
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void useLevel(@Nullable ClientLevel current) {
        if (level != current) {
            level = current;
            lastDissolveSoundTick = CooldownTracker.UNSET;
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

    private static float window(float age, float from, float to) {
        return Mth.clamp((age - from) / (to - from), 0.0F, 1.0F);
    }

    private static float easedWindow(float age, float from, float to) {
        return (float) Mth.smoothstep(window(age, from, to));
    }

    public static class SurfaceCapture implements VertexConsumer {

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

        public void finish() {
            if (this.samples.size() < 3 || level == null) return;
            DeathConstellationLayout layout = DeathConstellationLayout.fromSurface(
                    this.samples, this.death.extent, this.death.effect.entityUuid());
            if (layout == null) return;
            this.death.start(layout, level.getGameTime());
            this.death.captured = true;
        }

        @Override
        public VertexConsumer addVertex(float vx, float vy, float vz) {
            if (this.samples.size() == MAX_FACE_SAMPLES) return this;
            // The body model emits quads in render space; each face center lies inside the silhouette.
            this.x += vx;
            this.y += vy;
            this.z += vz;
            if (++this.corners == 4) {
                this.samples.add(this.camera.add(this.x * 0.25D, this.y * 0.25D, this.z * 0.25D));
                this.x = 0.0D;
                this.y = 0.0D;
                this.z = 0.0D;
                this.corners = 0;
            }
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float nx, float ny, float nz) {
            return this;
        }
    }

    private static class Death {

        private final DeathConstellationEffect effect;
        private final double extent;
        private final long received;
        private long started;
        private boolean captured;
        private boolean detached;
        @Nullable
        private DeathConstellationLayout layout;
        private List<Spark> sparks = List.of();

        private Death(DeathConstellationEffect effect, long received) {
            this.effect = effect;
            this.received = received;
            this.extent = Math.max(0.35D, Math.max(effect.width(), effect.height()));
        }

        private void start(DeathConstellationLayout layout, long now) {
            this.layout = layout;
            this.started = now;
            RandomSource random = RandomSource.create(this.effect.entityUuid().getLeastSignificantBits());
            List<Spark> fragments = new ArrayList<>();
            for (DeathConstellationLayout.Star star : layout.stars()) {
                Vec3 point = star.position();
                Vec3 scatter = point.subtract(layout.center()).scale(0.28D);
                for (int i = 0; i < 3; i++) {
                    Vec3 drift = scatter.add((random.nextDouble() - 0.5D) * 0.3D,
                            0.15D + random.nextDouble() * 0.34D,
                            (random.nextDouble() - 0.5D) * 0.3D);
                    fragments.add(new Spark(point, drift,
                            10.0F + random.nextFloat() * 5.0F,
                            0.16F + random.nextFloat() * 0.17F));
                }
            }
            this.sparks = fragments;
        }

        private void useFallback(long now) {
            DeathConstellationLayout fallback = DeathConstellationLayout.fromBounds(
                    this.effect.center(), this.effect.width(), this.effect.height(),
                    this.extent, this.effect.entityUuid());
            this.start(fallback, now);
        }

        private void render(VertexConsumer vertices, Vec3 camera, Vec3 right, Vec3 up, float age) {
            DeathConstellationLayout shape = this.layout;
            if (shape == null) return;
            double radius = Mth.clamp(this.extent * 0.046D, 0.027D, 0.23D);
            boolean returning = this.effect.absorberId() >= 0;
            float detachAge = WhereStarsReturnHandler.DETACH_TICKS / (float) TIME_SCALE;

            if (returning && !this.detached && age >= detachAge) {
                this.detached = true;
                this.handOffToReturn(shape, radius);
            }

            float lineAlpha = returning
                    ? 1.0F - window(age, 7.0F, detachAge + 0.5F)
                    : 1.0F - window(age, 10.0F, 17.0F);
            float flareFade = returning
                    ? 1.0F - easedWindow(age, 8.2F, detachAge + 1.2F)
                    : 1.0F - easedWindow(age, 13.0F, 21.0F);
            float starFade = returning
                    ? 1.0F - window(age, detachAge, detachAge + 4.5F)
                    : 1.0F - window(age, 15.0F, 24.0F);
            float lift = returning ? 0.0F : window(age, 11.0F, BASE_DURATION);
            double rise = lift * lift * Mth.clamp(this.extent * 0.17D, 0.16D, 0.65D);

            if (starFade > 0.0F) {
                List<DeathConstellationLayout.Star> stars = shape.stars();
                Vec3[] positions = new Vec3[stars.size()];
                for (int i = 0; i < stars.size(); i++) {
                    Vec3 point = stars.get(i).position();
                    Vec3 drift = point.subtract(shape.center()).scale(0.30D * lift * lift);
                    positions[i] = point.add(drift).add(0.0D, rise, 0.0D).subtract(camera);
                }
                for (DeathConstellationLayout.Connection edge : shape.connections()) {
                    float progress = window(age, edge.start(), edge.end());
                    if (progress <= 0.0F || lineAlpha <= 0.0F) continue;
                    float flare = easedWindow(age, edge.start(), edge.end() + 0.7F) * flareFade;
                    ConstellationRenderer.connection(vertices, positions[edge.from()], positions[edge.to()],
                            radius, this.effect.glowColor(), progress,
                            lineAlpha * Math.min(1.0F, progress * 2.0F), flare);
                }
                for (int i = 0; i < stars.size(); i++) {
                    if (this.detached && (i > 0 || this.effect.absorbMainStar())) continue;
                    DeathConstellationLayout.Star star = stars.get(i);
                    float localAge = age - star.arrival();
                    float alpha = easedWindow(localAge, 0.0F, 1.65F) * starFade;
                    if (alpha <= 0.0F) continue;
                    float returnPulse = returning ? easedWindow(age, 7.4F, detachAge) * 0.45F : 0.0F;
                    float flare = Mth.clamp(easedWindow(localAge, 0.52F, 2.8F) * flareFade + returnPulse, 0.0F, 1.0F);
                    double coreRadius = radius * star.size() * (1.0D - 0.4D * lift) * (1.0D + flare * (2.0D / 7.0D));
                    ConstellationRenderer.star(vertices, positions[i], right, up, coreRadius,
                            this.effect.glowColor(), alpha, flare);
                }
            }
            for (Spark spark : this.sparks) {
                float travel = window(age, spark.starts(), BASE_DURATION);
                if (travel <= 0.0F || travel >= 1.0F) continue;
                Vec3 position = spark.origin().add(spark.drift().scale(travel)).subtract(camera);
                float alpha = Mth.clamp(travel * 6.0F, 0.0F, 1.0F) * (1.0F - travel) * (returning ? 0.52F : 0.77F);
                ConstellationRenderer.star(vertices, position, right, up, radius * spark.size(),
                        this.effect.glowColor(), alpha);
            }
        }

        private void handOffToReturn(DeathConstellationLayout shape, double baseRadius) {
            List<DeathConstellationLayout.Star> stars = shape.stars();
            List<WhereStarsReturnEffects.StarSeed> seeds = new ArrayList<>(stars.size());
            for (int i = 0; i < stars.size(); i++) {
                boolean isMain = i == 0;
                if (isMain && !this.effect.absorbMainStar()) continue;
                DeathConstellationLayout.Star star = stars.get(i);
                seeds.add(new WhereStarsReturnEffects.StarSeed(star.position(), baseRadius * star.size(), isMain));
            }
            WhereStarsReturnEffects.spawnFromConstellation(
                    this.effect.absorberId(), this.effect.glowColor(), this.effect.flightTicks(),
                    shape.center(), seeds);
        }
    }

    private record Spark(Vec3 origin, Vec3 drift, float starts, float size) {}
}
