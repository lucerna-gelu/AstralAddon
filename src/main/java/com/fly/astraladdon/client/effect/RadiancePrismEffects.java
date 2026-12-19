package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.PixelStar;
import com.fly.astraladdon.client.render.StellarManaSky;
import com.fly.astraladdon.client.sound.RadianceBeamSound;
import com.fly.astraladdon.common.entity.RadianceBeamPath;
import com.fly.astraladdon.common.entity.RadianceBoltProjectile;
import com.fly.astraladdon.common.visual.RadianceBeamEffect;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.HashMap;
import java.util.Map;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class RadiancePrismEffects {
    private static final ColorWrapper PEACH = ColorWrapper.opaque(0xFFB88C);
    private static final ColorWrapper LILAC = ColorWrapper.opaque(0xB8A0FF);
    private static final ColorWrapper BOLT_CORE = ColorWrapper.WHITE;
    private static final ColorWrapper BOLT_HALO = ColorWrapper.opaque(0xF6F9FF);
    private static final int[] RAY_COLORS = {0xFF7E9A, 0xFFC085, 0xFFE686, 0x8EFFC7, 0x81CBFF, 0xC1A2FF};
    private static final int FOCUSED_COLOR = 0xEDF4FF;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Map<Integer, BeamFrames> BEAMS = new HashMap<>();
    private static ClientLevel effectLevel;

    private static final RenderType BEAM = RenderType.create("astraladdon:radiance_prism_beam",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 16384, false, false,
            RenderTypeBuilder.builder().shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture().disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).particleShaderTarget().build());
    private static final RenderType STAR = PixelStar.renderType("radiance_prism_muzzle", false,
            StellarManaSky.FOUR_POINT_STAR, Blending.ADDITIVE_ALPHA);

    private RadiancePrismEffects() {}

    public static void beam(RadianceBeamEffect frame) {
        var client = Minecraft.getInstance();
        useLevel(client.level);
        if (effectLevel == null) return;
        if (frame.age() < 0) {
            var stopped = BEAMS.remove(frame.ownerId());
            if (stopped != null) {
                stopped.stopAudio();
                dissolve(stopped, 1F);
            }
            return;
        }
        var old = BEAMS.get(frame.ownerId());
        if (old == null || frame.age() <= old.current().age()) {
            if (old != null) old.stopAudio();
            var fresh = new BeamFrames(frame, effectLevel.getGameTime());
            fresh.syncAudio();
            BEAMS.put(frame.ownerId(), fresh);
        } else {
            old.accept(frame, effectLevel.getGameTime());
            old.syncAudio();
        }
        if (!new RadianceBeamPath(frame.origin(), frame.aim(), frame.age()).focused()) {
            var random = effectLevel.random;
            Vec3 origin = frame.origin();
            Vec3 start = origin.add(spread(random, 0.42));
            mote(start, origin.subtract(start).scale(0.25), frame.age() % 2 == 0 ? PEACH : LILAC, 0.12F, 5);
        }
    }

    public static void boltImpact(Vec3 point, RandomSource random) {
        mote(point, Vec3.ZERO, BOLT_CORE, 0.46F, 5);
        for (int i = 0; i < 12; i++) {
            mote(point, spread(random, 0.27), i % 3 == 0 ? BOLT_CORE : BOLT_HALO, 0.085F, 7 + random.nextInt(5));
        }
    }

    @SubscribeEvent
    public static void tickBolt(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof RadianceBoltProjectile bolt) || !bolt.level().isClientSide() || bolt.isRemoved()) return;
        LucernaLight.track(bolt);
        var random = bolt.getRandom();
        if (!bolt.flying()) {
            Vec3 position = bolt.position();
            for (int i = 0; i < 5; i++) {
                Vec3 offset = spread(random, 0.36);
                mote(position.add(offset), offset.scale(-0.31), i % 2 == 0 ? BOLT_CORE : BOLT_HALO, 0.075F, 4);
            }
        } else {
            Vec3 previous = bolt.trailStart();
            Vec3 end = bolt.trailEnd();
            if (previous.distanceToSqr(end) < 1E-4) return;
            for (int i = 0; i < 4; i++) {
                Vec3 sample = previous.lerp(end, (i + 0.35) / 4);
                mote(sample.add(spread(random, 0.072)), spread(random, 0.018),
                        i == 0 ? BOLT_CORE : BOLT_HALO, 0.13F - i * 0.012F, 5 + random.nextInt(5));
            }
        }
    }

    private static void mote(Vec3 pos, Vec3 motion, ColorWrapper color, float scale, int life) {
        EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE).spawn(new Vector3(pos))
                .setAlpha(0.82F).setScale(scale).alpha(FXAlphaFunction.FADE_OUT)
                .color(FXColorFunction.constant(color))
                .setMotion(new Vector3(motion)).setMaxAge(life);
    }

    private static Vec3 spread(RandomSource random, double range) {
        return new Vec3(random.nextDouble() * 2 - 1, random.nextDouble() * 2 - 1, random.nextDouble() * 2 - 1).scale(range);
    }

    public static void clear() {
        useLevel(null);
    }

    private static void useLevel(ClientLevel level) {
        if (effectLevel != level) {
            effectLevel = level;
            BEAMS.values().forEach(BeamFrames::stopAudioImmediate);
            BEAMS.clear();
            RadiancePrismImpactEffects.clearTargets();
        }
    }

    @SubscribeEvent
    public static void tickBeams(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        useLevel(client.level);
        if (effectLevel == null || client.isPaused()) return;
        long now = effectLevel.getGameTime();
        if (BEAMS.isEmpty()) {
            RadiancePrismImpactEffects.updateTargets(effectLevel, Map.of(), now);
            return;
        }
        BEAMS.values().removeIf(beam -> {
            if (now - beam.tick() <= 4) return false;
            beam.stopAudio();
            dissolve(beam, 0.35F);
            return true;
        });
        Map<Integer, Boolean> illuminated = BEAMS.isEmpty() ? Map.of() : new HashMap<>();
        for (var frames : BEAMS.values()) {
            frames.tickVisual();
            if (now - frames.tick() > 2) continue;
            var frame = frames.current();
            if (effectLevel.getEntity(frame.ownerId()) instanceof Player caster) {
                RadiancePrismImpactEffects.sweep(caster, frames.renderPath(0F), frames.renderPath(1F), now);
            }
            for (int targetId : frame.trace().illuminated()) {
                illuminated.merge(targetId, frame.age() >= RadianceBeamPath.CHARGE_TICKS, (a, b) -> a || b);
            }
        }
        RadiancePrismImpactEffects.updateTargets(effectLevel, illuminated, now);
    }

    private static void dissolve(BeamFrames frames, float opacity) {
        var path = frames.visiblePath != null ? frames.visiblePath : frames.renderPath(1F);
        var frame = frames.current();
        Player caster = effectLevel.getEntity(frame.ownerId()) instanceof Player player ? player : null;
        Vec3 origin = path.origin();
        var random = effectLevel.random;
        var particles = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
        for (int ray = 0; ray < path.rays(); ray++) {
            float reach = visibleReach(path, frame, caster, ray);
            double length = reach * path.range();
            if (length < 0.02) continue;
            int count = Math.min(path.focused() ? 52 : 18, Mth.ceil(length * (path.focused() ? 1.65 : 0.95)));
            ColorWrapper color = ColorWrapper.opaque(rayColor(path, ray));
            Vec3 end = path.point(ray, reach);
            double scatter = path.focused() ? 0.28 : 0.11;
            for (int i = 0; i < count; i++) {
                double progress = (i + 0.2 + random.nextDouble() * 0.6) / count;
                Vec3 position = origin.lerp(end, progress).add(spread(random, scatter * taper((float) progress, length)));
                Vec3 drift = new Vec3((random.nextDouble() - 0.5) * 0.07, 0.028 + random.nextDouble() * 0.061,
                        (random.nextDouble() - 0.5) * 0.07);
                boolean bright = i % 4 == 0;
                particles.spawn(new Vector3(position))
                        .setAlpha(opacity * (bright ? 0.9F : 0.72F))
                        .setScale((bright ? 0.14F : 0.08F) + random.nextFloat() * 0.055F)
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .color(FXColorFunction.constant(bright ? BOLT_CORE : color))
                        .setMotion(new Vector3(drift))
                        .setGravity(Vector3.y(0.00035F))
                        .setMaxAge(16 + random.nextInt(13));
            }
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var client = Minecraft.getInstance();
        useLevel(client.level);
        if (effectLevel == null || BEAMS.isEmpty()) return;
        var camera = event.getCamera();
        Vec3 cameraRight = new Vector3(1, 0, 0).rotate(camera.rotation()).toVector3d();
        var buffers = client.renderBuffers().bufferSource();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Vec3 camPos = camera.getPosition();
        var beamBuffer = buffers.getBuffer(BEAM);
        for (var frames : BEAMS.values()) {
            float fade = 1 - Mth.clamp((effectLevel.getGameTime() - frames.tick() - 1F) / 4F, 0, 1);
            var frame = frames.current();
            var path = frames.renderPath(partial);
            Player caster = effectLevel.getEntity(frame.ownerId()) instanceof Player player ? player : null;
            boolean firstPerson = caster != null && caster == client.player && caster == camera.getEntity()
                    && client.options.getCameraType().isFirstPerson();
            if (firstPerson) {
                Vec3 eye = caster.getEyePosition(partial);
                Vec3 origin = RadianceBeamPath.muzzle(caster, path.aim(), eye);
                if (RadianceBeamPath.blocked(caster, eye, origin)) origin = eye.add(path.aim().scale(0.05));
                path = new RadianceBeamPath(origin, path.aim(), path.age());
            }
            frames.visiblePath = path;
            frames.renderFade = fade;
            frames.renderFirstPerson = firstPerson;
            drawBeam(beamBuffer, camPos, cameraRight, path, frame, caster, fade, firstPerson);
        }
        buffers.endBatch(BEAM);

        var starBuffer = buffers.getBuffer(STAR);
        for (var frames : BEAMS.values()) {
            var path = frames.visiblePath;
            if (path == null) continue;
            Vec3 relativeOrigin = path.origin().subtract(camPos);
            double radius = path.focused() ? 0.33 : 0.13 + path.chargeProgress() * 0.15;
            if (frames.renderFirstPerson) radius *= 0.44;
            PixelStar.draw(starBuffer, camera, new Vector3(relativeOrigin), radius,
                    Math.round(235 * frames.renderFade) << 24 | (path.focused() ? FOCUSED_COLOR : 0xFFE7CB),
                    2 * StellarManaSky.FOUR_POINT_STAR_ANCHOR, path.age() * 0.19F);
        }
        buffers.endBatch(STAR);
    }

    private static void drawBeam(VertexConsumer vertices, Vec3 camera, Vec3 cameraRight, RadianceBeamPath path,
                                 RadianceBeamEffect frame, Player caster, float opacity, boolean firstPerson) {
        Vec3 start = path.origin().subtract(camera);
        for (int ray = 0; ray < path.rays(); ray++) {
            float reach = visibleReach(path, frame, caster, ray);
            if (reach <= 0.0001F) continue;
            Vec3 end = path.point(ray, reach).subtract(camera);
            Vec3 delta = end.subtract(start);
            double deltaLenSqr = delta.lengthSqr();
            if (deltaLenSqr < 1.0E-8) continue;
            Vec3 heading = delta.scale(1.0 / Math.sqrt(deltaLenSqr));
            Vec3 side = cameraRight.subtract(heading.scale(cameraRight.dot(heading)));
            if (side.lengthSqr() < 0.1) {
                side = heading.cross(UP);
            }
            side = side.normalize();
            Vec3 normal = heading.cross(side);

            Vec3 from = start;
            double rayLength = path.range() * reach;
            int samples = path.focused() ? Mth.clamp(Mth.ceil(rayLength / 1.6), 8, 48) : 16;
            double width = path.focused() ? 0.52 + 0.035 * Mth.sin(path.age() * 0.48F)
                    : 0.105 + 0.072 * path.chargeProgress();
            int color = rayColor(path, ray);
            int coreColor = FastColor.ARGB32.lerp(0.30F, color, 0xFFFFFF);
            for (int sample = 1; sample <= samples; sample++) {
                float segment = (float) sample / samples;
                Vec3 to = start.lerp(end, segment);
                float segmentStart = (float) (sample - 1) / samples;
                float a = taper(segmentStart, rayLength);
                float b = taper(segment, rayLength);
                double startWidth = width * a;
                double endWidth = width * b;
                if (firstPerson) {
                    // Keep the near-camera section slim so the player can still see the aimed target.
                    startWidth *= Mth.lerp(Mth.clamp(segmentStart * reach * 9F, 0F, 1F), 0.22, 1.0);
                    endWidth *= Mth.lerp(Mth.clamp(segment * reach * 9F, 0F, 1F), 0.22, 1.0);
                }
                glowStrip(vertices, from, to, side, startWidth, endWidth, opacity * a, opacity * b, color, coreColor);
                glowStrip(vertices, from, to, normal, startWidth * 0.75, endWidth * 0.75,
                        opacity * a * 0.56F, opacity * b * 0.56F, color, coreColor);
                from = to;
            }
        }
    }

    private static float visibleReach(RadianceBeamPath path, RadianceBeamEffect frame, Player caster, int ray) {
        return caster != null ? path.clippedReach(caster, ray)
                : frame.reach().get(Math.min(ray, frame.reach().size() - 1));
    }

    private static int rayColor(RadianceBeamPath path, int ray) {
        if (path.focused()) return FOCUSED_COLOR;
        float mixing = Mth.clamp((path.chargeProgress() - 0.72F) / 0.28F, 0F, 1F);
        return FastColor.ARGB32.lerp(mixing, RAY_COLORS[ray], FOCUSED_COLOR);
    }

    private static float taper(float progress, double length) {
        double tail = Math.min(length, Mth.clamp(length * 0.23, 1.2, 7.0));
        float visibility = (float) Mth.clamp((1 - progress) * length / tail, 0, 1);
        return visibility * visibility * (3F - 2F * visibility);
    }

    private static void glowStrip(VertexConsumer vertices, Vec3 from, Vec3 to, Vec3 side, double a, double b,
                                  float fromAlpha, float toAlpha, int color, int coreColor) {
        double fax = side.x * a, fay = side.y * a, faz = side.z * a;
        double tbx = side.x * b, tby = side.y * b, tbz = side.z * b;
        int fromRim = Math.round(255 * fromAlpha * 0.43F) << 24 | color;
        int toRim = Math.round(255 * toAlpha * 0.43F) << 24 | color;
        for (int sign = -1; sign <= 1; sign += 2) {
            vertices.addVertex((float) from.x, (float) from.y, (float) from.z).setColor(fromRim);
            vertices.addVertex((float) to.x, (float) to.y, (float) to.z).setColor(toRim);
            vertices.addVertex((float) (to.x + tbx * sign), (float) (to.y + tby * sign), (float) (to.z + tbz * sign)).setColor(color);
            vertices.addVertex((float) (from.x + fax * sign), (float) (from.y + fay * sign), (float) (from.z + faz * sign)).setColor(color);
        }
        double cfx = fax * 0.31, cfy = fay * 0.31, cfz = faz * 0.31;
        double ctx = tbx * 0.31, cty = tby * 0.31, ctz = tbz * 0.31;
        int fromCore = Math.round(255 * fromAlpha * 0.88F) << 24 | coreColor;
        int toCore = Math.round(255 * toAlpha * 0.88F) << 24 | coreColor;
        vertices.addVertex((float) (from.x + cfx), (float) (from.y + cfy), (float) (from.z + cfz)).setColor(fromCore);
        vertices.addVertex((float) (to.x + ctx), (float) (to.y + cty), (float) (to.z + ctz)).setColor(toCore);
        vertices.addVertex((float) (to.x - ctx), (float) (to.y - cty), (float) (to.z - ctz)).setColor(toCore);
        vertices.addVertex((float) (from.x - cfx), (float) (from.y - cfy), (float) (from.z - cfz)).setColor(fromCore);
    }

    private static final class BeamFrames {
        private RadianceBeamEffect current;
        private long tick;
        private RadianceBeamPath previousPose;
        private RadianceBeamPath pose;
        private RadianceBeamPath visiblePath;
        private float renderFade;
        private boolean renderFirstPerson;
        private RadianceBeamSound chargeSound;
        private RadianceBeamSound loopSound;

        private BeamFrames(RadianceBeamEffect initial, long tick) {
            accept(initial, tick);
            previousPose = pose = new RadianceBeamPath(initial.origin(), initial.aim(), initial.age());
        }

        private void accept(RadianceBeamEffect frame, long tick) {
            current = frame;
            this.tick = tick;
        }

        private void syncAudio() {
            boolean focused = current.age() >= RadianceBeamPath.CHARGE_TICKS;
            if (!focused) {
                if (chargeSound == null) {
                    chargeSound = RadianceBeamSound.startCharge(this::audioOrigin);
                }
            } else {
                if (chargeSound != null) {
                    chargeSound.fadeOut();
                    chargeSound = null;
                }
                if (loopSound == null) {
                    loopSound = RadianceBeamSound.startLoop(this::audioOrigin);
                }
            }
        }

        private void stopAudio() {
            if (chargeSound != null) {
                chargeSound.fadeOut();
                chargeSound = null;
            }
            if (loopSound != null) {
                loopSound.fadeOut();
                loopSound = null;
            }
        }

        private void stopAudioImmediate() {
            if (chargeSound != null) {
                chargeSound.stopImmediately();
                chargeSound = null;
            }
            if (loopSound != null) {
                loopSound.stopImmediately();
                loopSound = null;
            }
        }

        private Vec3 audioOrigin() {
            return visiblePath != null ? visiblePath.origin() : current.origin();
        }

        private RadianceBeamEffect current() {
            return current;
        }

        private long tick() {
            return tick;
        }

        private void tickVisual() {
            previousPose = pose;
            // Advance this pair once per client tick, even when packets arrive late or in a burst.
            pose = new RadianceBeamPath(pose.origin().lerp(current.origin(), 0.78),
                    pose.aim().lerp(current.aim(), 0.72).normalize(), current.age());
        }

        private RadianceBeamPath renderPath(float partial) {
            float age = Mth.lerp(partial, previousPose.age(), pose.age());
            return new RadianceBeamPath(previousPose.origin().lerp(pose.origin(), partial),
                    previousPose.aim().lerp(pose.aim(), partial).normalize(), age);
        }
    }
}
