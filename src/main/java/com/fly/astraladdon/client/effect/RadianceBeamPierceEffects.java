package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.render.PixelStar;
import com.fly.astraladdon.client.render.StellarManaSky;
import com.fly.astraladdon.client.render.TargetLockStar;
import com.fly.astraladdon.common.entity.RadianceBeamPath;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

class RadianceBeamPierceEffects {

    static final int OCCLUDED_BEAM_HALO = 0x8AA4FF;
    static final int OCCLUDED_BEAM_CORE = 0xC9F1FF;

    private static final RenderStateShard.DepthTestStateShard GREATER_DEPTH_TEST =
            new RenderStateShard.DepthTestStateShard(">", GL11.GL_GREATER);

    static final RenderType BEAM_OCCLUDED = RenderType.create("astraladdon:radiance_prism_beam_occluded",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 8192, false, false,
            occludedBeamState());

    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int MAX_CROSSINGS = 4;
    private static final int MAX_RINGS = MAX_CROSSINGS * 2;
    private static final double MIN_SEGMENT_THICKNESS = 0.015;
    private static final double MERGE_GAP = 0.025;
    private static final double ENDPOINT_MARGIN = 0.06;
    private static final double THIN_BARRIER_THRESHOLD = 0.25;
    private static final double RING_STANDOFF = 0.26;
    private static final double MIN_MUZZLE_CLEARANCE = 0.42;
    private static final double MIN_TARGET_CLEARANCE = 0.36;
    private static final double MATCH_WINDOW = 2.8;
    private static final float GRACE_TICKS = 1.6F;
    private static final float FADE_IN_SPEED = 0.26F;
    private static final float FADE_OUT_SPEED = 0.22F;
    private static final double DISTANCE_SMOOTH_RATE = 0.72;
    private static final double PHASE_TRANSITION_HALF = 0.14;
    private static final float FOCUS_BURST_TICKS = 9.5F;
    private static final int RING_SEGMENTS = 28;
    private static final int CONTACT_DISC_SEGMENTS = 16;

    private static final int ENTRY_RING_HALO = 0x68BFFF;
    private static final int ENTRY_RING_CORE = 0x9CE8FF;
    private static final int EXIT_RING_HALO = 0x8598FF;
    private static final int EXIT_RING_CORE = 0xBCB0FF;
    private static final int OCCLUDED_RING_HALO = 0x728AFF;
    private static final int OCCLUDED_RING_CORE = 0x9EB8FF;
    private static final int FOCUS_BURST_OUTER_CORE = 0xD2F5FF;
    private static final int FOCUS_BURST_OUTER_EDGE = 0x84C8FF;
    private static final int FOCUS_BURST_INNER_CORE = 0xEFEBFF;
    private static final int FOCUS_BURST_INNER_EDGE = 0xA8AAFF;
    private static final int CONTACT_HALO = 0x88D2FF;
    private static final int CONTACT_CORE = 0xE6F7FF;
    private static final int CONTACT_STAR = 0xF2FAFF;
    private static final int LOCK_STAR_TINT = 0x8EEAFF;

    private static final ColorWrapper SPARK_CYAN = ColorWrapper.opaque(0x98E4FF);
    private static final ColorWrapper SPARK_LILAC = ColorWrapper.opaque(0xB8A6FF);
    private static final ColorWrapper SPARK_SILVER = ColorWrapper.opaque(0xE8F4FF);

    static void drawOccludedBeam(VertexConsumer vertices, Vec3 camera, Vec3 cameraRight, Vec3 cameraForward,
                                 RadianceBeamPath path, float opacity, boolean firstPerson) {
        float reach = path.limit();
        if (reach <= 0.0001F) return;
        Vec3 start = path.origin().subtract(camera);
        Vec3 end = path.point(0, reach).subtract(camera);
        Vec3 delta = end.subtract(start);
        double deltaLenSqr = delta.lengthSqr();
        if (deltaLenSqr < 1.0E-8) return;
        Vec3 heading = delta.scale(1.0 / Math.sqrt(deltaLenSqr));
        Vec3 side = cameraRight.subtract(heading.scale(cameraRight.dot(heading)));
        if (side.lengthSqr() < 0.1) {
            side = heading.cross(UP);
        }
        side = side.normalize();
        Vec3 normal = heading.cross(side);

        double rayLength = path.range() * reach;
        int samples = Mth.clamp(Mth.ceil(rayLength / 1.5), 10, 48);
        float bloom = Mth.clamp((path.age() - RadianceBeamPath.CHARGE_TICKS) / 5F, 0F, 1F);
        double width = Mth.lerp(bloom, 0.14, 0.35 + 0.022 * Mth.sin(path.age() * 0.48F));

        Vec3 from = start;
        for (int sample = 1; sample <= samples; sample++) {
            float segmentStart = (float) (sample - 1) / samples;
            float segment = (float) sample / samples;
            Vec3 to = start.lerp(end, segment);
            float a = 1F;
            float b = 1F;
            double startWidth = width;
            double endWidth = width;
            if (firstPerson) {
                startWidth *= Mth.lerp(Mth.clamp(segmentStart * reach * 9F, 0F, 1F), 0.25, 1.0);
                endWidth *= Mth.lerp(Mth.clamp(segment * reach * 9F, 0F, 1F), 0.25, 1.0);
                a *= RadiancePrismEffects.nearBeamOpacity(from, cameraForward, startWidth);
                b *= RadiancePrismEffects.nearBeamOpacity(to, cameraForward, endWidth);
            }
            float waveA = phasedWave(segmentStart * rayLength, path.age());
            float waveB = phasedWave(segment * rayLength, path.age());
            float alphaA = opacity * a * waveA;
            float alphaB = opacity * b * waveB;
            occludedStrip(vertices, from, to, side, startWidth, endWidth, alphaA, alphaB);
            occludedStrip(vertices, from, to, normal, startWidth * 0.72, endWidth * 0.72, alphaA * 0.52F, alphaB * 0.52F);
            from = to;
        }
    }

    static float phasedWave(double distanceAlongBeam, float age) {
        return 0.76F + 0.24F * Mth.sin((float) (distanceAlongBeam * 1.35 - age * 0.52));
    }

    static int blendBeamColor(int normalColor, float phased) {
        return phased <= 0.001F ? normalColor : FastColor.ARGB32.lerp(phased, normalColor, OCCLUDED_BEAM_HALO);
    }

    static int blendCoreColor(int normalCore, float phased) {
        return phased <= 0.001F ? normalCore : FastColor.ARGB32.lerp(phased, normalCore, OCCLUDED_BEAM_CORE);
    }

    static void renderOccludedTargetStar(MultiBufferSource.BufferSource buffers, Camera camera, Player caster,
                                         LivingEntity target, float partial, float age, float fade) {
        if (caster == null || !target.isAlive() || fade <= 0.05F) return;
        Vec3 targetCenter = target.getBoundingBox().getCenter()
                .add(target.getPosition(partial).subtract(target.position()));
        if (!RadianceBeamPath.blocked(caster, camera.getPosition(), targetCenter)) return;
        float pulse = (0.48F + 0.42F * Mth.sin(age * 0.26F)) * fade;
        TargetLockStar.render(buffers, camera, target, partial, pulse, LOCK_STAR_TINT, 1.0F);
    }

    static void drawContactGlow(VertexConsumer vertices, Vec3 center, Vec3 u, Vec3 v,
                                float age, float opacity, boolean targetHit) {
        if (opacity <= 0.01F) return;
        float pulse = 0.5F + 0.5F * Mth.sin(age * 0.42F);
        double outerRadius = (targetHit ? 0.44 : 0.34) * (0.92 + 0.12 * pulse);
        double innerRadius = outerRadius * 0.14;
        float alpha = opacity * (targetHit ? 0.36F : 0.34F) * (0.86F + 0.14F * pulse);
        drawSoftDisc(vertices, center, u, v, innerRadius, outerRadius, CONTACT_CORE, CONTACT_HALO, alpha);
    }

    static void drawContactStar(VertexConsumer vertices, Vec3 center, Vec3 u, Vec3 v,
                                float age, float rotation, float opacity, boolean targetHit) {
        if (opacity <= 0.01F) return;
        float pulse = 0.5F + 0.5F * Mth.sin(age * 0.42F);
        double radius = (targetHit ? 0.27 : 0.21) * (0.90 + 0.14 * pulse);
        float alpha = opacity * (targetHit ? 0.78F : 0.74F);
        int tint = Math.round(255 * Mth.clamp(alpha, 0F, 1F)) << 24 | CONTACT_STAR;
        PixelStar.draw(vertices, u, v, center.x, center.y, center.z, radius, tint,
                2F * StellarManaSky.FOUR_POINT_STAR_ANCHOR, -rotation * 0.75F);
    }

    static void emitFocusBurstParticles(RadianceBeamPath path, ParticleStatus setting, RandomSource random) {
        if (setting == ParticleStatus.MINIMAL) return;
        int count = setting == ParticleStatus.ALL ? 12 : 6;
        Vec3 right = RadiancePrismChannelEffects.planeRight(path.aim());
        Vec3 up = path.aim().cross(right);
        Vec3 origin = path.origin();
        EffectHelper.Builder<EffectTemplate<VFXFacingParticle>, VFXFacingParticle> particles =
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
        for (int i = 0; i < count; i++) {
            double angle = i * Math.TAU / count + (random.nextDouble() - 0.5) * 0.22;
            Vec3 radial = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            Vec3 pos = origin.add(radial.scale(0.10));
            Vec3 motion = radial.scale(0.072 + random.nextDouble() * 0.048)
                    .add(path.aim().scale(0.018 + random.nextDouble() * 0.018));
            ColorWrapper color;
            if (i % 3 == 0) {
                color = SPARK_SILVER;
            } else {
                color = i % 2 == 0 ? SPARK_CYAN : SPARK_LILAC;
            }
            particles.spawn(new Vector3(pos))
                    .setScale(0.062F + random.nextFloat() * 0.042F)
                    .setAlpha(0.80F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .color(FXColorFunction.constant(color))
                    .setMotion(new Vector3(motion))
                    .setMaxAge(8 + random.nextInt(5));
        }
    }

    static void emitTargetHitSparks(Vec3 point, Vec3 incomingDir, long tick, int casterId,
                                    ParticleStatus setting, RandomSource random) {
        if (setting == ParticleStatus.MINIMAL) return;
        int interval = setting == ParticleStatus.ALL ? 2 : 3;
        if ((tick + casterId) % interval != 0) return;
        int count = setting == ParticleStatus.ALL ? 2 : 1;
        EffectHelper.Builder<EffectTemplate<VFXFacingParticle>, VFXFacingParticle> particles =
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
        Vec3 back = incomingDir.scale(-0.025);
        for (int i = 0; i < count; i++) {
            Vec3 scatter = new Vec3(random.nextDouble() * 2 - 1, random.nextDouble() * 2 - 1,
                    random.nextDouble() * 2 - 1);
            if (scatter.lengthSqr() < 1E-4) {
                scatter = UP;
            }
            Vec3 dir = scatter.normalize();
            Vec3 start = point.add(dir.scale(0.14 + random.nextDouble() * 0.16));
            Vec3 motion = dir.scale(0.045 + random.nextDouble() * 0.045).add(back).add(0, 0.012, 0);
            ColorWrapper color;
            if (i == 0) {
                color = SPARK_SILVER;
            } else {
                color = random.nextBoolean() ? SPARK_CYAN : SPARK_LILAC;
            }
            particles.spawn(new Vector3(start))
                    .setScale(0.056F + random.nextFloat() * 0.036F)
                    .setAlpha(0.76F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .color(FXColorFunction.constant(color))
                    .setMotion(new Vector3(motion))
                    .setMaxAge(6 + random.nextInt(5));
        }
    }

    private static RenderType.CompositeState occludedBeamState() {
        RenderTypeBuilder state = RenderTypeBuilder.builder()
                .shader(RenderStateShard.POSITION_COLOR_SHADER)
                .disableTexture().disableDepthMask().disableCull()
                .blend(Blending.ADDITIVE_ALPHA).particleShaderTarget();
        state.vanillaBuilder().setDepthTestState(GREATER_DEPTH_TEST);
        return state.build();
    }

    private static void occludedStrip(VertexConsumer vertices, Vec3 from, Vec3 to, Vec3 side, double a, double b,
                                      float fromAlpha, float toAlpha) {
        double fax = side.x * a;
        double fay = side.y * a;
        double faz = side.z * a;
        double tbx = side.x * b;
        double tby = side.y * b;
        double tbz = side.z * b;
        int fromRim = Math.round(255 * fromAlpha * 0.24F) << 24 | OCCLUDED_BEAM_HALO;
        int toRim = Math.round(255 * toAlpha * 0.24F) << 24 | OCCLUDED_BEAM_HALO;
        for (int sign = -1; sign <= 1; sign += 2) {
            vertices.addVertex((float) from.x, (float) from.y, (float) from.z).setColor(fromRim);
            vertices.addVertex((float) to.x, (float) to.y, (float) to.z).setColor(toRim);
            vertices.addVertex((float) (to.x + tbx * sign), (float) (to.y + tby * sign), (float) (to.z + tbz * sign))
                    .setColor(OCCLUDED_BEAM_HALO);
            vertices.addVertex((float) (from.x + fax * sign), (float) (from.y + fay * sign), (float) (from.z + faz * sign))
                    .setColor(OCCLUDED_BEAM_HALO);
        }
        double cfx = fax * 0.30;
        double cfy = fay * 0.30;
        double cfz = faz * 0.30;
        double ctx = tbx * 0.30;
        double cty = tby * 0.30;
        double ctz = tbz * 0.30;
        int fromCore = Math.round(255 * fromAlpha * 0.56F) << 24 | OCCLUDED_BEAM_CORE;
        int toCore = Math.round(255 * toAlpha * 0.56F) << 24 | OCCLUDED_BEAM_CORE;
        vertices.addVertex((float) (from.x + cfx), (float) (from.y + cfy), (float) (from.z + cfz)).setColor(fromCore);
        vertices.addVertex((float) (to.x + ctx), (float) (to.y + cty), (float) (to.z + ctz)).setColor(toCore);
        vertices.addVertex((float) (to.x - ctx), (float) (to.y - cty), (float) (to.z - ctz)).setColor(toCore);
        vertices.addVertex((float) (from.x - cfx), (float) (from.y - cfy), (float) (from.z - cfz)).setColor(fromCore);
    }

    private static void drawSoftDisc(VertexConsumer vertices, Vec3 center, Vec3 u, Vec3 v,
                                     double innerRadius, double outerRadius, int innerColor, int outerColor, float alpha) {
        int innerTint = Math.round(255 * Mth.clamp(alpha, 0F, 1F)) << 24 | innerColor;
        double prevCos = 1.0;
        double prevSin = 0.0;
        for (int i = 1; i <= CONTACT_DISC_SEGMENTS; i++) {
            double angle = i * Math.TAU / CONTACT_DISC_SEGMENTS;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            addPlaneVertex(vertices, center, u, v, prevCos * innerRadius, prevSin * innerRadius, innerTint);
            addPlaneVertex(vertices, center, u, v, cos * innerRadius, sin * innerRadius, innerTint);
            addPlaneVertex(vertices, center, u, v, cos * outerRadius, sin * outerRadius, outerColor);
            addPlaneVertex(vertices, center, u, v, prevCos * outerRadius, prevSin * outerRadius, outerColor);
            prevCos = cos;
            prevSin = sin;
        }
    }

    private static List<RawRing> collectRawRings(Level level, Vec3 from, Vec3 to, double totalLength) {
        if (totalLength < 0.20) return List.of();
        Vec3 dir = to.subtract(from).scale(1.0 / totalLength);
        List<WallCrossing> crossings = new ArrayList<>(MAX_CROSSINGS);
        CrossingTracker tracker = new CrossingTracker(crossings);

        BlockGetter.traverseBlocks(from, to, null, (unused, pos) -> {
            if (!level.hasChunkAt(pos)) return Boolean.TRUE;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || RadianceBeamPath.passesThrough(state)) return null;
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) return null;
            BlockHitResult in = shape.clip(from, to, pos);
            if (in == null) return null;
            BlockHitResult out = shape.clip(to, from, pos);
            double tIn = in.getLocation().subtract(from).dot(dir);
            double tOut = out != null ? out.getLocation().subtract(from).dot(dir) : totalLength;
            if (tOut < tIn) {
                double swap = tIn;
                tIn = tOut;
                tOut = swap;
            }
            if (tOut - tIn < MIN_SEGMENT_THICKNESS) return null;
            return tracker.accept(tIn, tOut) ? Boolean.TRUE : null;
        }, unused -> Boolean.FALSE);

        tracker.finish();
        if (crossings.isEmpty()) return List.of();

        List<RawRing> result = new ArrayList<>(crossings.size() * 2);
        for (int i = 0; i < crossings.size(); i++) {
            WallCrossing crossing = crossings.get(i);
            boolean hasEntry = crossing.start > ENDPOINT_MARGIN;
            boolean hasExit = crossing.end < totalLength - ENDPOINT_MARGIN;
            boolean thin = crossing.end - crossing.start < THIN_BARRIER_THRESHOLD;
            boolean paired = !thin && (hasEntry || hasExit);

            double prevExit = i == 0 ? 0.0 : crossings.get(i - 1).end;
            double nextEntry = i + 1 < crossings.size() ? crossings.get(i + 1).start : totalLength;

            if (hasEntry) {
                double gapBefore = Math.max(0.0, crossing.start - prevExit);
                double backoff = Math.min(RING_STANDOFF, Math.max(0.04, gapBefore * 0.42));
                double pos = Math.max(MIN_MUZZLE_CLEARANCE, crossing.start - backoff);
                if (pos < totalLength - MIN_TARGET_CLEARANCE) {
                    result.add(new RawRing(pos, false, paired));
                }
            }
            if (hasExit && (!thin || !hasEntry)) {
                double gapAfter = Math.max(0.0, nextEntry - crossing.end);
                double pushout = Math.min(RING_STANDOFF, Math.max(0.04, gapAfter * 0.42));
                double pos = Math.min(totalLength - MIN_TARGET_CLEARANCE, crossing.end + pushout);
                if (pos > MIN_MUZZLE_CLEARANCE) {
                    result.add(new RawRing(pos, true, paired));
                }
            }
        }
        return result;
    }

    private static void drawFeatheredRing(VertexConsumer vertices, Vec3 center, Vec3 u, Vec3 v,
                                          double radius, double halfWidth, int coreColor, int edgeColor,
                                          float alpha, float rotation, boolean shimmerEnabled) {
        double inner = Math.max(0.02, radius - halfWidth);
        double outer = radius + halfWidth;
        double prevCos = 1.0;
        double prevSin = 0.0;
        float prevShimmer = shimmerEnabled ? 0.68F + 0.32F * Mth.sin(-rotation * 2.0F) : 1F;
        for (int i = 1; i <= RING_SEGMENTS; i++) {
            double angle = i * Math.TAU / RING_SEGMENTS;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            float shimmer = shimmerEnabled ? 0.68F + 0.32F * Mth.sin((float) (angle * 4.0 - rotation * 2.0)) : 1F;
            int tintA = Math.round(255 * Mth.clamp(alpha * prevShimmer, 0F, 1F)) << 24 | coreColor;
            int tintB = Math.round(255 * Mth.clamp(alpha * shimmer, 0F, 1F)) << 24 | coreColor;

            addPlaneVertex(vertices, center, u, v, prevCos * inner, prevSin * inner, edgeColor);
            addPlaneVertex(vertices, center, u, v, cos * inner, sin * inner, edgeColor);
            addPlaneVertex(vertices, center, u, v, cos * radius, sin * radius, tintB);
            addPlaneVertex(vertices, center, u, v, prevCos * radius, prevSin * radius, tintA);

            addPlaneVertex(vertices, center, u, v, prevCos * radius, prevSin * radius, tintA);
            addPlaneVertex(vertices, center, u, v, cos * radius, sin * radius, tintB);
            addPlaneVertex(vertices, center, u, v, cos * outer, sin * outer, edgeColor);
            addPlaneVertex(vertices, center, u, v, prevCos * outer, prevSin * outer, edgeColor);

            prevCos = cos;
            prevSin = sin;
            prevShimmer = shimmer;
        }
    }

    private static void drawOrbitTicks(VertexConsumer vertices, Vec3 center, Vec3 u, Vec3 v,
                                       double innerRadius, double outerRadius, double halfWidth,
                                       int color, float alpha, float rotation) {
        int baseTint = Math.round(255 * Mth.clamp(alpha, 0F, 1F)) << 24 | color;
        for (int i = 0; i < 4; i++) {
            double angle = rotation + i * Mth.HALF_PI;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            double tx = -sin * halfWidth;
            double ty = cos * halfWidth;
            double ix = cos * innerRadius;
            double iy = sin * innerRadius;
            double ox = cos * outerRadius;
            double oy = sin * outerRadius;
            for (int sign = -1; sign <= 1; sign += 2) {
                addPlaneVertex(vertices, center, u, v, ix, iy, baseTint);
                addPlaneVertex(vertices, center, u, v, ox, oy, color);
                addPlaneVertex(vertices, center, u, v, ox + tx * sign * 0.4, oy + ty * sign * 0.4, color);
                addPlaneVertex(vertices, center, u, v, ix + tx * sign, iy + ty * sign, color);
            }
        }
    }

    private static void addPlaneVertex(VertexConsumer vertices, Vec3 center, Vec3 u, Vec3 v,
                                       double x, double y, int color) {
        vertices.addVertex(
                        (float) (center.x + u.x * x + v.x * y),
                        (float) (center.y + u.y * x + v.y * y),
                        (float) (center.z + u.z * x + v.z * y))
                .setColor(color);
    }

    private static float smoothstep(double value) {
        float t = (float) Mth.clamp(value, 0.0, 1.0);
        return t * t * (3F - 2F * t);
    }

    private static float easeInOut(float value) {
        float t = Mth.clamp(value, 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    static class PortalTrack {

        private final List<TrackedRing> rings = new ArrayList<>(MAX_RINGS);
        private final List<PhasedSpan> phasedSpans = new ArrayList<>(MAX_CROSSINGS);
        private Vec3 basisRight;
        private Vec3 basisUp;
        private float lastAge = Float.NaN;

        void clear() {
            this.rings.clear();
            this.phasedSpans.clear();
            this.basisRight = null;
            this.basisUp = null;
            this.lastAge = Float.NaN;
        }

        boolean hasRings() {
            return !this.rings.isEmpty();
        }

        boolean hasPhasedSpans() {
            return !this.phasedSpans.isEmpty();
        }

        void update(Level level, RadianceBeamPath path, boolean piercing) {
            float age = path.age();
            float dt = Float.isNaN(this.lastAge) ? 0.5F : Mth.clamp(age - this.lastAge, 0F, 1.5F);
            this.lastAge = age;
            this.updateBasis(path.aim());

            double totalLength = path.range() * path.limit();
            List<RawRing> rawRings = piercing
                    ? collectRawRings(level, path.origin(), path.point(0, path.limit()), totalLength)
                    : List.of();
            this.reconcileRings(rawRings, totalLength, dt);
            this.rebuildPhasedSpans(totalLength);
        }

        float phasedWeight(double distance) {
            if (this.phasedSpans.isEmpty()) return 0F;
            float weight = 0F;
            for (PhasedSpan span : this.phasedSpans) {
                float enter = span.start <= 0.001
                        ? 1F
                        : smoothstep((distance - (span.start - PHASE_TRANSITION_HALF)) / (2.0 * PHASE_TRANSITION_HALF));
                float leave = span.end >= Double.MAX_VALUE
                        ? 1F
                        : 1F - smoothstep((distance - (span.end - PHASE_TRANSITION_HALF)) / (2.0 * PHASE_TRANSITION_HALF));
                float inside = enter * leave * span.weight;
                if (inside > weight) {
                    weight = inside;
                }
            }
            return weight;
        }

        float[] sampleFractions(int baseSamples, double rayLength) {
            if (this.phasedSpans.isEmpty() || rayLength <= 0.1) return null;
            float[] buffer = new float[baseSamples + 1 + this.phasedSpans.size() * 4];
            int count = 0;
            for (int i = 0; i <= baseSamples; i++) {
                buffer[count++] = (float) i / baseSamples;
            }
            for (PhasedSpan span : this.phasedSpans) {
                count = addKnot(buffer, count, (span.start - PHASE_TRANSITION_HALF) / rayLength);
                count = addKnot(buffer, count, (span.start + PHASE_TRANSITION_HALF) / rayLength);
                count = addKnot(buffer, count, (span.end - PHASE_TRANSITION_HALF) / rayLength);
                count = addKnot(buffer, count, (span.end + PHASE_TRANSITION_HALF) / rayLength);
            }
            Arrays.sort(buffer, 0, count);
            int unique = 1;
            for (int i = 1; i < count; i++) {
                if (buffer[i] - buffer[unique - 1] > 1E-4F) {
                    buffer[unique++] = buffer[i];
                }
            }
            return Arrays.copyOf(buffer, unique);
        }

        void drawRings(VertexConsumer vertices, Vec3 camera, Vec3 cameraForward, RadianceBeamPath path,
                       float rotation, float opacity, boolean occluded, boolean firstPerson) {
            if (this.rings.isEmpty() || opacity <= 0.01F || this.basisRight == null || this.basisUp == null) {
                return;
            }
            float bloom = Mth.clamp((path.age() - RadianceBeamPath.CHARGE_TICKS) / 5F, 0F, 1F);
            Vec3 origin = path.origin();
            Vec3 dir = path.aim();
            float baseLayer = occluded ? opacity * 0.21F : opacity * 0.50F;
            for (TrackedRing ring : this.rings) {
                float ringAlpha = baseLayer * easeInOut(ring.alpha);
                if (ringAlpha <= 0.01F) continue;
                Vec3 center = origin.add(dir.scale(ring.distance)).subtract(camera);
                float pulse = 0.5F + 0.5F * Mth.sin(path.age() * 0.26F + (ring.exit ? 1.7F : 0F));
                float appearScale = Mth.lerp(easeInOut(ring.alpha), 0.72F, 1.0F);
                double scale = Mth.lerp(bloom, 0.65, 1.0) * appearScale * (0.97 + 0.045 * pulse);
                if (firstPerson && center.lengthSqr() < 9.0) {
                    float distBlend = (float) Mth.clamp((center.lengthSqr() - 2.25) / 6.75, 0.0, 1.0);
                    float clearance = RadiancePrismEffects.sightOpacity(center, cameraForward, 0.34 * scale);
                    float nearFade = Mth.lerp(distBlend, Mth.lerp(clearance, 0.12F, 1F), 1F);
                    ringAlpha *= nearFade;
                    scale *= Mth.lerp(nearFade, 0.72, 1.0);
                    if (ringAlpha <= 0.01F) continue;
                }
                int haloColor;
                int coreColor;
                if (occluded) {
                    haloColor = OCCLUDED_RING_HALO;
                    coreColor = OCCLUDED_RING_CORE;
                } else {
                    haloColor = ring.exit ? EXIT_RING_HALO : ENTRY_RING_HALO;
                    coreColor = ring.exit ? EXIT_RING_CORE : ENTRY_RING_CORE;
                }
                float spin = ring.exit ? -rotation * 0.58F : rotation * 0.58F;

                drawFeatheredRing(vertices, center, this.basisRight, this.basisUp, 0.33 * scale, 0.085 * scale,
                        haloColor, haloColor, ringAlpha * 0.30F, spin, false);
                drawFeatheredRing(vertices, center, this.basisRight, this.basisUp, 0.33 * scale, 0.022 * scale,
                        coreColor, haloColor, ringAlpha, spin, true);
                drawOrbitTicks(vertices, center, this.basisRight, this.basisUp, 0.355 * scale, 0.425 * scale,
                        0.013 * scale, coreColor, ringAlpha * 0.72F, -spin * 0.85F);
            }
        }

        void drawFocusBurst(VertexConsumer vertices, Vec3 camera, Vec3 cameraForward, RadianceBeamPath path,
                            float rotation, float opacity, boolean firstPerson) {
            float focusAge = path.age() - RadianceBeamPath.CHARGE_TICKS;
            if (focusAge < 0F || focusAge >= FOCUS_BURST_TICKS || opacity <= 0.01F
                    || this.basisRight == null || this.basisUp == null) {
                return;
            }
            float p = focusAge / FOCUS_BURST_TICKS;
            float ease = 1F - (1F - p) * (1F - p) * (1F - p);
            Vec3 center = path.origin().subtract(camera);
            double outerRadius = Mth.lerp(ease, 0.16, 0.88);
            double innerRadius = Mth.lerp(ease, 0.10, 0.54);
            float burstAlpha = opacity * (float) Math.pow(1F - p, 1.55) * 0.62F;
            if (firstPerson) {
                float clearance = RadiancePrismEffects.sightOpacity(center, cameraForward, outerRadius * 0.55);
                burstAlpha *= Mth.lerp(clearance, 0.24F, 1F);
            }
            if (burstAlpha <= 0.01F) return;

            drawFeatheredRing(vertices, center, this.basisRight, this.basisUp, outerRadius, Mth.lerp(p, 0.044, 0.012),
                    FOCUS_BURST_OUTER_CORE, FOCUS_BURST_OUTER_EDGE, burstAlpha, rotation * 0.6F, true);
            drawFeatheredRing(vertices, center, this.basisRight, this.basisUp, innerRadius, Mth.lerp(p, 0.024, 0.008),
                    FOCUS_BURST_INNER_CORE, FOCUS_BURST_INNER_EDGE, burstAlpha * 0.62F, -rotation * 0.9F, false);
        }

        void emitSparks(RadianceBeamPath path, long tick, int casterId, ParticleStatus setting, RandomSource random) {
            if (this.rings.isEmpty() || setting == ParticleStatus.MINIMAL || this.basisRight == null || this.basisUp == null) {
                return;
            }
            int interval = setting == ParticleStatus.ALL ? 3 : 4;
            if ((tick + casterId) % interval != 0) return;
            EffectHelper.Builder<EffectTemplate<VFXFacingParticle>, VFXFacingParticle> sparks =
                    EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
            Vec3 origin = path.origin();
            Vec3 dir = path.aim();
            int emitted = 0;
            for (TrackedRing ring : this.rings) {
                if (ring.alpha < 0.45F) continue;
                if (emitted++ >= 4) {
                    break;
                }
                Vec3 center = origin.add(dir.scale(ring.distance));
                double angle = random.nextDouble() * Math.TAU;
                Vec3 radial = this.basisRight.scale(Math.cos(angle)).add(this.basisUp.scale(Math.sin(angle)));
                Vec3 tangent = this.basisRight.scale(-Math.sin(angle)).add(this.basisUp.scale(Math.cos(angle)));
                Vec3 start = center.add(radial.scale(0.32 + random.nextDouble() * 0.05));
                Vec3 motion = radial.scale(0.018 + random.nextDouble() * 0.018)
                        .add(tangent.scale(ring.exit ? -0.014 : 0.014))
                        .add(0, 0.008, 0);
                ColorWrapper color;
                if (random.nextInt(3) == 0) {
                    color = SPARK_SILVER;
                } else {
                    color = ring.exit ? SPARK_LILAC : SPARK_CYAN;
                }
                sparks.spawn(new Vector3(start))
                        .setScale(0.048F + random.nextFloat() * 0.032F)
                        .setAlpha(0.56F * ring.alpha)
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .color(FXColorFunction.constant(color))
                        .setMotion(new Vector3(motion))
                        .setMaxAge(8 + random.nextInt(5));
            }
        }

        private void updateBasis(Vec3 forward) {
            if (this.basisRight == null) {
                this.basisRight = RadiancePrismChannelEffects.planeRight(forward);
            } else {
                // Parallel-transport the perpendicular basis so rings do not flip near zenith/nadir.
                Vec3 projected = this.basisRight.subtract(forward.scale(this.basisRight.dot(forward)));
                this.basisRight = projected.lengthSqr() > 1E-6
                        ? projected.normalize()
                        : RadiancePrismChannelEffects.planeRight(forward);
            }
            this.basisUp = forward.cross(this.basisRight).normalize();
        }

        private void reconcileRings(List<RawRing> rawRings, double totalLength, float dt) {
            boolean[] ringMatched = new boolean[this.rings.size()];
            boolean[] rawMatched = new boolean[rawRings.size()];

            // Greedy closest-pair matching between existing and new rings of the same side.
            while (true) {
                int bestRing = -1;
                int bestRaw = -1;
                double bestDelta = MATCH_WINDOW;
                for (int i = 0; i < this.rings.size(); i++) {
                    if (ringMatched[i]) continue;
                    TrackedRing tracked = this.rings.get(i);
                    for (int j = 0; j < rawRings.size(); j++) {
                        if (rawMatched[j]) continue;
                        RawRing raw = rawRings.get(j);
                        if (tracked.exit != raw.exit) continue;
                        double delta = Math.abs(tracked.distance - raw.distance);
                        if (delta < bestDelta) {
                            bestDelta = delta;
                            bestRing = i;
                            bestRaw = j;
                        }
                    }
                }
                if (bestRing < 0) {
                    break;
                }
                ringMatched[bestRing] = true;
                rawMatched[bestRaw] = true;
                TrackedRing tracked = this.rings.get(bestRing);
                RawRing raw = rawRings.get(bestRaw);
                tracked.targetDistance = raw.distance;
                tracked.paired = raw.paired;
                tracked.unseenTicks = 0F;
                if (dt > 0F) {
                    double follow = 1.0 - Math.exp(-dt * DISTANCE_SMOOTH_RATE);
                    tracked.distance = Mth.lerp(follow, tracked.distance, tracked.targetDistance);
                    tracked.alpha = Mth.approach(tracked.alpha, 1F, dt * FADE_IN_SPEED);
                }
            }

            double minClamp = Math.min(MIN_MUZZLE_CLEARANCE, totalLength * 0.4);
            double maxClamp = Math.max(minClamp, totalLength - MIN_TARGET_CLEARANCE);
            for (int i = this.rings.size() - 1; i >= 0; i--) {
                if (ringMatched[i]) continue;
                TrackedRing tracked = this.rings.get(i);
                tracked.distance = Mth.clamp(tracked.distance, minClamp, maxClamp);
                if (dt > 0F) {
                    tracked.unseenTicks += dt;
                    if (tracked.unseenTicks > GRACE_TICKS) {
                        tracked.alpha = Mth.approach(tracked.alpha, 0F, dt * FADE_OUT_SPEED);
                    }
                }
                if (tracked.alpha <= 0.005F) {
                    this.rings.remove(i);
                }
            }

            for (int j = 0; j < rawRings.size(); j++) {
                if (rawMatched[j] || this.rings.size() >= MAX_RINGS) continue;
                RawRing raw = rawRings.get(j);
                TrackedRing fresh = new TrackedRing(raw.exit, raw.distance, raw.paired);
                if (dt > 0F) {
                    fresh.alpha = Mth.approach(0F, 1F, dt * FADE_IN_SPEED);
                }
                this.rings.add(fresh);
            }
        }

        private void rebuildPhasedSpans(double totalLength) {
            this.phasedSpans.clear();
            if (this.rings.isEmpty() || totalLength <= 0.1) return;

            List<TrackedRing> sorted = new ArrayList<>(this.rings.size());
            for (TrackedRing ring : this.rings) {
                if (ring.paired && ring.alpha > 0.02F) {
                    sorted.add(ring);
                }
            }
            if (sorted.isEmpty()) return;
            sorted.sort((a, b) -> Double.compare(a.distance, b.distance));

            TrackedRing openEntry = null;
            for (TrackedRing ring : sorted) {
                if (!ring.exit) {
                    openEntry = ring;
                } else if (openEntry != null) {
                    if (ring.distance > openEntry.distance + 0.05) {
                        this.phasedSpans.add(new PhasedSpan(openEntry.distance, ring.distance,
                                Math.min(openEntry.alpha, ring.alpha)));
                    }
                    openEntry = null;
                } else if (ring.distance > 0.05) {
                    // Beam originated inside a solid block and exits at this ring.
                    this.phasedSpans.add(new PhasedSpan(0.0, ring.distance, ring.alpha));
                }
            }
            if (openEntry != null && totalLength > openEntry.distance + 0.05) {
                // Target is embedded inside a solid block after this entry ring.
                this.phasedSpans.add(new PhasedSpan(openEntry.distance, totalLength, openEntry.alpha));
            }
        }

        private static int addKnot(float[] buffer, int count, double fraction) {
            if (fraction > 0.001 && fraction < 0.999) {
                buffer[count++] = (float) fraction;
            }
            return count;
        }
    }

    private record WallCrossing(double start, double end) {}

    private record RawRing(double distance, boolean exit, boolean paired) {}

    private record PhasedSpan(double start, double end, float weight) {}

    private static class TrackedRing {

        private final boolean exit;
        private double distance;
        private double targetDistance;
        private boolean paired;
        private float alpha;
        private float unseenTicks;

        private TrackedRing(boolean exit, double distance, boolean paired) {
            this.exit = exit;
            this.distance = distance;
            this.targetDistance = distance;
            this.paired = paired;
        }
    }

    private static class CrossingTracker {

        private final List<WallCrossing> crossings;
        private boolean active;
        private double start;
        private double end;

        private CrossingTracker(List<WallCrossing> crossings) {
            this.crossings = crossings;
        }

        private boolean accept(double tIn, double tOut) {
            if (!this.active) {
                this.active = true;
                this.start = tIn;
                this.end = tOut;
                return false;
            }
            if (tIn <= this.end + MERGE_GAP) {
                if (tOut > this.end) {
                    this.end = tOut;
                }
                return false;
            }
            this.crossings.add(new WallCrossing(this.start, this.end));
            if (this.crossings.size() >= MAX_CROSSINGS) {
                this.active = false;
                return true;
            }
            this.start = tIn;
            this.end = tOut;
            return false;
        }

        private void finish() {
            if (this.active && this.crossings.size() < MAX_CROSSINGS) {
                this.crossings.add(new WallCrossing(this.start, this.end));
            }
            this.active = false;
        }
    }
}
