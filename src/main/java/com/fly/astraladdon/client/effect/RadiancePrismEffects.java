package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.fly.astraladdon.client.render.PixelStar;
import com.fly.astraladdon.client.render.StellarManaSky;
import com.fly.astraladdon.client.sound.ClientSoundsAA;
import com.fly.astraladdon.common.entity.RadianceBeamPath;
import com.fly.astraladdon.common.entity.RadianceBoltProjectile;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.visual.RadianceBeamEffect;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public class RadiancePrismEffects {

    private static final ColorWrapper PEACH = ColorWrapper.opaque(0xFFB88C);
    private static final ColorWrapper LILAC = ColorWrapper.opaque(0xB8A0FF);
    private static final ColorWrapper BOLT_CORE = ColorWrapper.WHITE;
    private static final ColorWrapper BOLT_HALO = ColorWrapper.opaque(0xF6F9FF);
    private static final int[] RAY_COLORS = {0xFF7E9A, 0xFFC085, 0xFFE686, 0x8EFFC7, 0x81CBFF, 0xC1A2FF};
    private static final int FOCUSED_COLOR = 0xEDF4FF;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Map<Integer, BeamFrames> BEAMS = new HashMap<>();

    private static final RenderType BEAM = RenderTypesAA.QUADS_DEPTH;
    private static final RenderType STAR = RenderTypesAA.PIXEL_STAR_DEPTH;

    private static ClientLevel effectLevel;

    public static void beam(RadianceBeamEffect frame) {
        Minecraft client = Minecraft.getInstance();
        useLevel(client.level);
        if (effectLevel == null) return;
        if (frame.age() < 0) {
            BeamFrames stopped = BEAMS.remove(frame.ownerId());
            if (stopped != null) {
                stopped.stopAudio();
                dissolve(stopped, 1F);
            }
            return;
        }
        BeamFrames old = BEAMS.get(frame.ownerId());
        if (old != null && frame.age() == old.current().age()) return;
        if (old == null || frame.age() < old.current().age()) {
            if (old != null) {
                old.stopAudio();
            }
            BeamFrames fresh = new BeamFrames(frame, effectLevel.getGameTime());
            fresh.syncAudio();
            BEAMS.put(frame.ownerId(), fresh);
        } else {
            old.accept(frame, effectLevel.getGameTime());
            old.syncAudio();
        }
        if (!frame.focused()) {
            RandomSource random = effectLevel.random;
            Vec3 origin = frame.origin();
            Vec3 start = origin.add(spread(random, 0.42));
            mote(start, origin.subtract(start).scale(0.25), frame.age() % 2 == 0 ? PEACH : LILAC, 0.12F, 5);
        }
    }

    public static boolean isFocused(LivingEntity caster) {
        BeamFrames frames = BEAMS.get(caster.getId());
        return caster.level() == effectLevel && frames != null && frames.current().focused();
    }

    public static void boltImpact(Vec3 point, RandomSource random) {
        mote(point, Vec3.ZERO, BOLT_CORE, 0.46F, 5);
        for (int i = 0; i < 12; i++) {
            mote(point, spread(random, 0.27), i % 3 == 0 ? BOLT_CORE : BOLT_HALO, 0.085F, 7 + random.nextInt(5));
        }
    }

    public static void clear() {
        useLevel(null);
    }

    @SubscribeEvent
    public static void tickBolt(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof RadianceBoltProjectile bolt) || !bolt.level().isClientSide() || bolt.isRemoved()) {
            return;
        }
        LucernaLight.track(bolt);
        RandomSource random = bolt.getRandom();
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

    public static void tick(ClientLevel activeLevel, long now) {
        Minecraft client = Minecraft.getInstance();
        useLevel(activeLevel);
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
        ParticleStatus particleSetting = client.options.particles().get();
        Camera camera = client.gameRenderer.getMainCamera();
        Vec3 cameraPosition = camera.getPosition();
        boolean localFirstPerson = client.options.getCameraType().isFirstPerson() && camera.getEntity() == client.player;
        for (BeamFrames frames : BEAMS.values()) {
            frames.tickVisual();
            if (now - frames.tick() > 2) continue;
            RadianceBeamEffect frame = frames.current();
            if (effectLevel.getEntity(frame.ownerId()) instanceof Player caster) {
                RadianceBeamPath path = frames.renderPath(1F);
                if (!frame.trace().tracking()) {
                    RadiancePrismImpactEffects.sweep(caster, frames.renderPath(0F), path, now);
                }
                double cameraDistance = path.origin().distanceToSqr(cameraPosition);
                if (cameraDistance <= 64 * 64) {
                    ParticleStatus density = cameraDistance > 30 * 30 && particleSetting == ParticleStatus.ALL
                            ? ParticleStatus.DECREASED : particleSetting;
                    if (path.focused() && !frames.focusBurstEmitted) {
                        frames.focusBurstEmitted = true;
                        if (frame.age() <= RadianceBeamPath.CHARGE_TICKS + 2) {
                            RadianceBeamPierceEffects.emitFocusBurstParticles(path, density, effectLevel.random);
                        }
                    }
                    if (path.focused() && frame.trace().tracking()) {
                        frames.portalTrack.emitSparks(path, now, caster.getId(), density, effectLevel.random);
                        RadianceBeamPierceEffects.emitTargetHitSparks(path.point(0, path.limit()), path.aim(),
                                now, caster.getId(), density, effectLevel.random);
                    }
                    RadiancePrismChannelEffects.riseAlongBeam(caster, path, now, frame.trace().tracking(), density,
                            localFirstPerson && caster == client.player ? camera : null);
                } else if (path.focused()) {
                    frames.focusBurstEmitted = true;
                }
            }
            for (int targetId : frame.trace().illuminated()) {
                illuminated.merge(targetId, frame.focused(), (a, b) -> a || b);
            }
        }
        RadiancePrismImpactEffects.updateTargets(effectLevel, illuminated, now);
    }

    public static void render(MultiBufferSource.BufferSource buffers, RenderLevelStageEvent event,
                              ClientLevel activeLevel, float partial, long now) {
        Minecraft client = Minecraft.getInstance();
        useLevel(activeLevel);
        if (BEAMS.isEmpty()) return;
        Camera camera = event.getCamera();
        Vec3 cameraRight = new Vector3(1, 0, 0).rotate(camera.rotation()).toVector3d();
        Vec3 cameraUp = new Vector3(0, 1, 0).rotate(camera.rotation()).toVector3d();
        Vector3f look = camera.getLookVector();
        Vec3 cameraForward = new Vec3(look.x(), look.y(), look.z());
        Vec3 camPos = camera.getPosition();
        VertexConsumer beamBuffer = buffers.getBuffer(BEAM);
        boolean hasPiercing = false;
        boolean hasAnyRings = false;
        for (BeamFrames frames : BEAMS.values()) {
            float fade = 1 - Mth.clamp((effectLevel.getGameTime() - frames.tick() - 1F) / 4F, 0, 1);
            RadianceBeamEffect frame = frames.current();
            RadianceBeamPath path = frames.renderPath(partial);
            Player caster = effectLevel.getEntity(frame.ownerId()) instanceof Player player ? player : null;
            boolean firstPerson = caster != null && caster == client.player && caster == camera.getEntity()
                    && client.options.getCameraType().isFirstPerson();
            frames.visiblePath = path;
            frames.renderFade = fade;
            frames.renderFirstPerson = firstPerson;
            frames.renderRotation = Mth.lerp(partial, frames.previousRotation, frames.rotation);
            boolean piercing = path.focused() && frame.trace().tracking();
            frames.portalTrack.update(effectLevel, path, piercing);
            if (piercing) {
                hasPiercing = true;
            }
            if (frames.portalTrack.hasRings()) {
                hasAnyRings = true;
            }
            RayContact primaryContact = drawBeam(beamBuffer, camPos, cameraRight, cameraForward, path, frame, caster,
                    fade, firstPerson, frames.portalTrack);
            frames.renderContact = resolveContactSurface(path, frame, primaryContact, camPos, cameraRight, cameraUp);
            frames.portalTrack.drawFocusBurst(beamBuffer, camPos, cameraForward, path, frames.renderRotation,
                    fade, firstPerson);
            if (frames.portalTrack.hasRings()) {
                frames.portalTrack.drawRings(beamBuffer, camPos, cameraForward, path, frames.renderRotation,
                        fade, false, firstPerson);
            }
            if (frames.renderContact != null) {
                RadianceBeamPierceEffects.drawContactGlow(beamBuffer, frames.renderContact.center(),
                        frames.renderContact.u(), frames.renderContact.v(),
                        path.age(), fade, frames.renderContact.targetHit());
            }
        }
        buffers.endBatch(BEAM);

        if (hasPiercing || hasAnyRings) {
            VertexConsumer occludedBeamBuffer = buffers.getBuffer(RadianceBeamPierceEffects.BEAM_OCCLUDED);
            for (BeamFrames frames : BEAMS.values()) {
                RadianceBeamPath path = frames.visiblePath;
                RadianceBeamEffect frame = frames.current();
                if (path == null) continue;
                if (path.focused() && frame.trace().tracking()) {
                    RadianceBeamPierceEffects.drawOccludedBeam(occludedBeamBuffer, camPos, cameraRight, cameraForward,
                            path, frames.renderFade, frames.renderFirstPerson);
                }
                if (frames.portalTrack.hasRings()) {
                    frames.portalTrack.drawRings(occludedBeamBuffer, camPos, cameraForward, path, frames.renderRotation,
                            frames.renderFade, true, frames.renderFirstPerson);
                }
            }
            buffers.endBatch(RadianceBeamPierceEffects.BEAM_OCCLUDED);
        }

        VertexConsumer starBuffer = buffers.getBuffer(STAR);
        for (BeamFrames frames : BEAMS.values()) {
            RadianceBeamPath path = frames.visiblePath;
            if (path == null) continue;
            Vec3 relativeOrigin = path.origin().subtract(camPos);
            float hover = RadianceBeamPath.hoverProgress(path.age());
            int chargeColor = FastColor.ARGB32.lerp(hover, 0xFFE7CB, FOCUSED_COLOR);
            RadianceBeamEffect.Trace trace = frames.current().trace();
            RadiancePrismChannelEffects.StarAppearance appearance = RadiancePrismChannelEffects.starAppearance(
                    path, chargeColor, trace.targetId() >= 0, trace.tracking(),
                    path.age() - frames.acquiredAt, path.age() - frames.lockedAt);
            double radius = Mth.lerp(path.chargeProgress(), 0.13, 0.26) * appearance.size();
            float opacity = frames.renderFade * appearance.brightness();
            if (frames.renderFirstPerson) {
                radius *= Mth.lerp(hover, 0.44, 1.0);
                float clearance = sightOpacity(relativeOrigin, cameraForward, radius);
                radius *= Mth.lerp(clearance, 0.55, 1.0);
                opacity *= Mth.lerp(clearance, 0.22F, 1F);
            }
            drawFacingStar(starBuffer, path, relativeOrigin, radius,
                    Math.round(235 * opacity) << 24 | appearance.color(), frames.renderRotation);
            if (frames.renderContact != null) {
                RadianceBeamPierceEffects.drawContactStar(starBuffer, frames.renderContact.center(),
                        frames.renderContact.u(), frames.renderContact.v(),
                        path.age(), frames.renderRotation, frames.renderFade, frames.renderContact.targetHit());
            }
        }
        buffers.endBatch(STAR);

        if (hasPiercing) {
            for (BeamFrames frames : BEAMS.values()) {
                RadianceBeamPath path = frames.visiblePath;
                RadianceBeamEffect frame = frames.current();
                if (path == null || !path.focused() || !frame.trace().tracking()) continue;
                if (frame.trace().targetId() < 0) continue;
                if (effectLevel.getEntity(frame.ownerId()) instanceof Player caster
                        && effectLevel.getEntity(frame.trace().targetId()) instanceof LivingEntity target) {
                    RadianceBeamPierceEffects.renderOccludedTargetStar(buffers, camera, caster, target,
                            partial, path.age(), frames.renderFade);
                }
            }
        }
    }

    static float nearBeamOpacity(Vec3 relative, Vec3 forward, double radius) {
        float distanceFade = (float) Mth.clamp((relative.lengthSqr() - 16) / 48, 0, 1);
        return distanceFade >= 1F ? 1F : Mth.lerp(distanceFade, sightOpacity(relative, forward, radius), 1F);
    }

    static float sightOpacity(Vec3 relative, Vec3 forward, double radius) {
        double depth = relative.dot(forward);
        if (depth <= 0.05) return 0F;
        // Measure from the nearest glow edge so the beam center passes beside the crosshair smoothly.
        double clearance = Math.sqrt(Math.max(0, relative.lengthSqr() - depth * depth)) - radius;
        float visibility = (float) Mth.clamp((clearance / depth - 0.025) / 0.095, 0, 1);
        return visibility * visibility * (3F - 2F * visibility);
    }

    static float taper(float progress, double length) {
        double tail = Math.min(length, Mth.clamp(length * 0.23, 1.2, 7.0));
        float visibility = (float) Mth.clamp((1 - progress) * length / tail, 0, 1);
        return visibility * visibility * (3F - 2F * visibility);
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

    private static void useLevel(ClientLevel level) {
        if (effectLevel != level) {
            effectLevel = level;
            BEAMS.values().forEach(BeamFrames::stopAudioImmediate);
            BEAMS.clear();
            RadiancePrismImpactEffects.clearTargets();
        }
    }

    private static void dissolve(BeamFrames frames, float opacity) {
        RadianceBeamPath path = frames.visiblePath != null ? frames.visiblePath : frames.renderPath(1F);
        RadianceBeamEffect frame = frames.current();
        Player caster = effectLevel.getEntity(frame.ownerId()) instanceof Player player ? player : null;
        Vec3 origin = path.origin();
        RandomSource random = effectLevel.random;
        EffectHelper.Builder<EffectTemplate<VFXFacingParticle>, VFXFacingParticle> particles =
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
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

    private static void drawFacingStar(VertexConsumer vertices, RadianceBeamPath path, Vec3 center, double radius,
                                       int tint, float rotation) {
        Vec3 forward = path.aim();
        Vec3 right = RadiancePrismChannelEffects.planeRight(forward);
        Vec3 up = forward.cross(right);
        PixelStar.draw(vertices, right, up, center.x, center.y, center.z, radius, tint,
                2 * StellarManaSky.FOUR_POINT_STAR_ANCHOR, rotation);
    }

    @Nullable
    private static ContactSurface resolveContactSurface(RadianceBeamPath path, RadianceBeamEffect frame,
                                                        @Nullable RayContact primaryContact, Vec3 camPos,
                                                        Vec3 cameraRight, Vec3 cameraUp) {
        if (!path.focused() || primaryContact == null || !primaryContact.hit()) return null;
        if (frame.trace().tracking()) {
            Vec3 center = path.point(0, primaryContact.reach()).subtract(camPos);
            double dist = center.length();
            if (dist > 0.35) {
                double pull = 0.42;
                if (frame.trace().targetId() >= 0
                        && effectLevel.getEntity(frame.trace().targetId()) instanceof LivingEntity target) {
                    pull = Mth.clamp(target.getBbWidth() * 0.55 + 0.12, 0.32, 1.15);
                }
                center = center.scale(Math.max(0.25, dist - pull) / dist);
            }
            return new ContactSurface(center, cameraRight, cameraUp, true);
        }
        BlockHitResult block = primaryContact.block();
        if (block != null) {
            Vec3 normal = Vec3.atLowerCornerOf(block.getDirection().getNormal());
            Vec3 u = normal.cross(Math.abs(normal.y) < 0.9 ? UP : new Vec3(1, 0, 0)).normalize();
            Vec3 v = normal.cross(u);
            Vec3 center = block.getLocation().add(normal.scale(0.024)).subtract(camPos);
            return new ContactSurface(center, u, v, false);
        }
        return null;
    }

    @Nullable
    private static RayContact drawBeam(VertexConsumer vertices, Vec3 camera, Vec3 cameraRight, Vec3 cameraForward,
                                       RadianceBeamPath path, RadianceBeamEffect frame, Player caster, float opacity,
                                       boolean firstPerson, RadianceBeamPierceEffects.PortalTrack portalTrack) {
        Vec3 start = path.origin().subtract(camera);
        RayContact primaryContact = null;
        for (int ray = 0; ray < path.rays(); ray++) {
            RayContact contact = visibleContact(path, frame, caster, ray);
            if (ray == 0) {
                primaryContact = contact;
            }
            float reach = contact.reach();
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
            float[] knots = ray == 0 && path.focused() && portalTrack != null && portalTrack.hasPhasedSpans()
                    ? portalTrack.sampleFractions(samples, rayLength) : null;
            int steps = knots != null ? knots.length - 1 : samples;
            float bloom = Mth.clamp((path.age() - RadianceBeamPath.CHARGE_TICKS) / 5F, 0F, 1F);
            double width = path.focused() ? Mth.lerp(bloom, 0.177, 0.52 + 0.035 * Mth.sin(path.age() * 0.48F))
                    : 0.105 + 0.072 * path.chargeProgress();
            float rayOpacity = ray == 0 ? opacity
                    : opacity * Mth.clamp((1F - path.chargeProgress()) * 4F, 0F, 1F);
            int color = rayColor(path, ray);
            int coreColor = FastColor.ARGB32.lerp(0.30F, color, 0xFFFFFF);
            boolean solidEnd = path.focused() && frame.trace().tracking();
            for (int sample = 1; sample <= steps; sample++) {
                float segmentStart = knots != null ? knots[sample - 1] : (float) (sample - 1) / samples;
                float segment = knots != null ? knots[sample] : (float) sample / samples;
                Vec3 to = start.lerp(end, segment);
                float a = solidEnd ? 1F : taper(segmentStart, rayLength);
                float b = solidEnd ? 1F : taper(segment, rayLength);
                double distA = segmentStart * rayLength;
                double distB = segment * rayLength;
                float phasedA = knots != null ? portalTrack.phasedWeight(distA) : 0F;
                float phasedB = knots != null ? portalTrack.phasedWeight(distB) : 0F;
                double startWidth = width * a * Mth.lerp(phasedA, 1.0, 0.68);
                double endWidth = width * b * Mth.lerp(phasedB, 1.0, 0.68);
                if (firstPerson) {
                    // Slim down the near-camera section so the player can still see the aimed target.
                    startWidth *= Mth.lerp(Mth.clamp(segmentStart * reach * 9F, 0F, 1F), 0.22, 1.0);
                    endWidth *= Mth.lerp(Mth.clamp(segment * reach * 9F, 0F, 1F), 0.22, 1.0);
                    a *= nearBeamOpacity(from, cameraForward, startWidth);
                    b *= nearBeamOpacity(to, cameraForward, endWidth);
                }
                float waveA = phasedA > 0.001F ? Mth.lerp(phasedA, 1F, RadianceBeamPierceEffects.phasedWave(distA, path.age())) : 1F;
                float waveB = phasedB > 0.001F ? Mth.lerp(phasedB, 1F, RadianceBeamPierceEffects.phasedWave(distB, path.age())) : 1F;
                float fromRimScale = Mth.lerp(phasedA, 0.43F, 0.24F) * waveA;
                float toRimScale = Mth.lerp(phasedB, 0.43F, 0.24F) * waveB;
                float fromCoreScale = Mth.lerp(phasedA, 0.88F, 0.56F) * waveA;
                float toCoreScale = Mth.lerp(phasedB, 0.88F, 0.56F) * waveB;
                int fromColor = RadianceBeamPierceEffects.blendBeamColor(color, phasedA);
                int toColor = RadianceBeamPierceEffects.blendBeamColor(color, phasedB);
                int fromCore = RadianceBeamPierceEffects.blendCoreColor(coreColor, phasedA);
                int toCore = RadianceBeamPierceEffects.blendCoreColor(coreColor, phasedB);
                glowStrip(vertices, from, to, side, startWidth, endWidth,
                        rayOpacity * a, rayOpacity * b, fromRimScale, toRimScale, fromCoreScale, toCoreScale,
                        fromColor, toColor, fromCore, toCore);
                glowStrip(vertices, from, to, normal, startWidth * 0.75, endWidth * 0.75,
                        rayOpacity * a * 0.56F, rayOpacity * b * 0.56F,
                        fromRimScale, toRimScale, fromCoreScale, toCoreScale,
                        fromColor, toColor, fromCore, toCore);
                from = to;
            }
        }
        return primaryContact;
    }

    private static RayContact visibleContact(RadianceBeamPath path, RadianceBeamEffect frame, Player caster, int ray) {
        if (path.focused() && frame.trace().tracking()) return new RayContact(path.limit(), true, null);
        if (caster != null) {
            RadianceBeamPath.RayEnd end = path.traceEnd(caster, ray);
            return new RayContact(end.reach(), end.block() != null, end.block());
        }
        float reach = frame.reach().get(Math.min(ray, frame.reach().size() - 1));
        return new RayContact(reach, reach < path.limit() - 1E-4F, null);
    }

    private static float visibleReach(RadianceBeamPath path, RadianceBeamEffect frame, Player caster, int ray) {
        return visibleContact(path, frame, caster, ray).reach();
    }

    private static int rayColor(RadianceBeamPath path, int ray) {
        if (path.focused()) return FOCUSED_COLOR;
        float mixing = Mth.clamp((path.chargeProgress() - 0.72F) / 0.28F, 0F, 1F);
        return FastColor.ARGB32.lerp(mixing, RAY_COLORS[ray], FOCUSED_COLOR);
    }

    private static void glowStrip(VertexConsumer vertices, Vec3 from, Vec3 to, Vec3 side, double a, double b,
                                  float fromAlpha, float toAlpha, float fromRimScale, float toRimScale,
                                  float fromCoreScale, float toCoreScale, int fromColor, int toColor,
                                  int fromCoreColor, int toCoreColor) {
        double fax = side.x * a;
        double fay = side.y * a;
        double faz = side.z * a;
        double tbx = side.x * b;
        double tby = side.y * b;
        double tbz = side.z * b;
        int fromRim = Math.round(255 * fromAlpha * fromRimScale) << 24 | fromColor;
        int toRim = Math.round(255 * toAlpha * toRimScale) << 24 | toColor;
        for (int sign = -1; sign <= 1; sign += 2) {
            vertices.addVertex((float) from.x, (float) from.y, (float) from.z).setColor(fromRim);
            vertices.addVertex((float) to.x, (float) to.y, (float) to.z).setColor(toRim);
            vertices.addVertex((float) (to.x + tbx * sign), (float) (to.y + tby * sign), (float) (to.z + tbz * sign)).setColor(toColor);
            vertices.addVertex((float) (from.x + fax * sign), (float) (from.y + fay * sign), (float) (from.z + faz * sign)).setColor(fromColor);
        }
        double cfx = fax * 0.31;
        double cfy = fay * 0.31;
        double cfz = faz * 0.31;
        double ctx = tbx * 0.31;
        double cty = tby * 0.31;
        double ctz = tbz * 0.31;
        int fromCore = Math.round(255 * fromAlpha * fromCoreScale) << 24 | fromCoreColor;
        int toCore = Math.round(255 * toAlpha * toCoreScale) << 24 | toCoreColor;
        vertices.addVertex((float) (from.x + cfx), (float) (from.y + cfy), (float) (from.z + cfz)).setColor(fromCore);
        vertices.addVertex((float) (to.x + ctx), (float) (to.y + cty), (float) (to.z + ctz)).setColor(toCore);
        vertices.addVertex((float) (to.x - ctx), (float) (to.y - cty), (float) (to.z - ctz)).setColor(toCore);
        vertices.addVertex((float) (from.x - cfx), (float) (from.y - cfy), (float) (from.z - cfz)).setColor(fromCore);
    }

    private record RayContact(float reach, boolean hit, @Nullable BlockHitResult block) {}

    private record ContactSurface(Vec3 center, Vec3 u, Vec3 v, boolean targetHit) {}

    private static class BeamFrames {

        private final RadianceBeamPierceEffects.PortalTrack portalTrack = new RadianceBeamPierceEffects.PortalTrack();
        private RadianceBeamEffect current;
        private long tick;
        private int acquiredAt = Integer.MAX_VALUE;
        private int lockedAt = Integer.MAX_VALUE;
        private float rotation;
        private float previousRotation;
        private float spinSpeed = 0.13F;
        private RadianceBeamEffect previousPose;
        private RadianceBeamEffect pose;
        private RadianceBeamPath visiblePath;
        private float renderFade;
        private boolean renderFirstPerson;
        private float renderRotation;
        private boolean focusBurstEmitted;
        @Nullable
        private ContactSurface renderContact;
        private ClientSoundsAA.TrackingSound chargeSound;
        private ClientSoundsAA.TrackingSound loopSound;

        private BeamFrames(RadianceBeamEffect initial, long tick) {
            this.accept(initial, tick);
            this.previousPose = initial;
            this.pose = initial;
            this.rotation = initial.age() * this.spinSpeed;
            this.previousRotation = this.rotation;
        }

        private void accept(RadianceBeamEffect frame, long tick) {
            RadianceBeamEffect.Trace trace = frame.trace();
            boolean newTarget = this.current == null || this.current.trace().targetId() != trace.targetId();
            if (trace.targetId() >= 0 && newTarget) {
                this.acquiredAt = frame.age();
            }
            if (trace.tracking() && (newTarget || !this.current.trace().tracking())) {
                this.lockedAt = frame.age();
            }
            this.current = frame;
            this.tick = tick;
        }

        private void syncAudio() {
            if (!this.current.focused()) {
                if (this.chargeSound == null) {
                    this.chargeSound = ClientSoundsAA.startTracking(
                            SoundsAA.RADIANCE_BEAM_CHARGE.get(), this::audioOrigin, false, 1.0F, 2, 4, null);
                }
            } else {
                if (this.chargeSound != null) {
                    this.chargeSound.fadeOut();
                    this.chargeSound = null;
                }
                if (this.loopSound == null) {
                    this.loopSound = ClientSoundsAA.startTracking(
                            SoundsAA.RADIANCE_BEAM_LOOP.get(), this::audioOrigin, true, 1.0F, 5, 7, null);
                }
            }
        }

        private void stopAudio() {
            if (this.chargeSound != null) {
                this.chargeSound.fadeOut();
                this.chargeSound = null;
            }
            if (this.loopSound != null) {
                this.loopSound.fadeOut();
                this.loopSound = null;
            }
        }

        private void stopAudioImmediate() {
            if (this.chargeSound != null) {
                this.chargeSound.stopImmediately();
                this.chargeSound = null;
            }
            if (this.loopSound != null) {
                this.loopSound.stopImmediately();
                this.loopSound = null;
            }
        }

        private Vec3 audioOrigin() {
            return this.visiblePath != null ? this.visiblePath.origin() : this.current.origin();
        }

        private RadianceBeamEffect current() {
            return this.current;
        }

        private long tick() {
            return this.tick;
        }

        private void tickVisual() {
            this.previousPose = this.pose;
            this.pose = this.current;
            this.previousRotation = this.rotation;
            RadianceBeamEffect.Trace trace = this.pose.trace();
            float targetSpin = 0.13F;
            if (trace.tracking()) {
                targetSpin = this.pose.age() - this.lockedAt < 3 ? 0.43F : 0.19F;
            } else if (trace.targetId() >= 0) {
                targetSpin = 0.33F;
            }
            this.spinSpeed = Mth.approach(this.spinSpeed, targetSpin, 0.055F);
            this.rotation += this.spinSpeed;
        }

        private RadianceBeamPath renderPath(float partial) {
            float age = Mth.lerp(partial, this.previousPose.age(), this.pose.age());
            Vec3 guide = this.previousPose.guide().lerp(this.pose.guide(), partial).normalize();
            if (!(effectLevel.getEntity(this.pose.ownerId()) instanceof Player caster)) {
                return new RadianceBeamPath(this.previousPose.origin().lerp(this.pose.origin(), partial),
                        guide, age, Mth.lerp(partial, this.previousPose.trace().limit(), this.pose.trace().limit()));
            }
            Vec3 eye = caster.getEyePosition(partial);
            float distance = Mth.lerp(partial, this.previousPose.trace().distance(), this.pose.trace().distance());
            if (this.pose.trace().tracking() && effectLevel.getEntity(this.pose.trace().targetId()) instanceof LivingEntity target) {
                Vec3 center = target.getBoundingBox().getCenter().add(target.getPosition(partial).subtract(target.position()));
                Vec3 offset = center.subtract(eye);
                if (offset.lengthSqr() > 1E-8) {
                    // Finish the handoff within this frame pair, then follow the target at render time.
                    boolean sameTarget = this.previousPose.trace().tracking()
                            && this.previousPose.trace().targetId() == this.pose.trace().targetId();
                    float follow = sameTarget ? 1F : partial;
                    guide = this.previousPose.guide().lerp(offset.normalize(), follow).normalize();
                    distance = Mth.lerp(follow, this.previousPose.trace().distance(), (float) offset.length());
                }
            }
            RadianceBeamEffect.Hover previousHover = this.previousPose.hover();
            RadianceBeamEffect.Hover hover = this.pose.hover();
            float offset = Mth.lerp(partial, previousHover.progress(), hover.progress());
            Vec2 restSide = new Vec2(Mth.lerp(partial, previousHover.side(), hover.side()),
                    Mth.lerp(partial, previousHover.lift(), hover.lift()));
            return RadianceBeamPath.directed(caster, eye, guide, distance, age, offset, restSide, this.pose.trace().targetId() < 0);
        }
    }
}
