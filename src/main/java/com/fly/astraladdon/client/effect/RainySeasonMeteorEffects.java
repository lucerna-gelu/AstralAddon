package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.fly.astraladdon.client.render.PixelStar;
import com.fly.astraladdon.client.render.StarlightDrawUtil;
import com.fly.astraladdon.common.entity.RainySeasonCombat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXLightBeam;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.List;

class RainySeasonMeteorEffects {

    private static final ColorWrapper FX_ICE_BLUE = ColorWrapper.of(139, 232, 255);
    private static final ColorWrapper FX_STAR_GOLD = ColorWrapper.of(255, 230, 145);
    private static final int WAVE_SEGMENTS = 72;
    private static final double[] WAVE_COS = new double[WAVE_SEGMENTS];
    private static final double[] WAVE_SIN = new double[WAVE_SEGMENTS];
    private static final double[] WAVE_GROUND_SCRATCH = new double[WAVE_SEGMENTS];

    private static final List<ImpactWave> IMPACT_WAVES = new ArrayList<>();
    private static final List<ImpactFlash> IMPACT_FLASHES = new ArrayList<>();

    static {
        for (int i = 0; i < WAVE_SEGMENTS; i++) {
            double angle = i * Math.TAU / WAVE_SEGMENTS;
            WAVE_COS[i] = Math.cos(angle);
            WAVE_SIN[i] = Math.sin(angle);
        }
    }

    static void clear() {
        IMPACT_WAVES.clear();
        IMPACT_FLASHES.clear();
    }

    static boolean hasActiveEffects() {
        return !IMPACT_WAVES.isEmpty() || !IMPACT_FLASHES.isEmpty();
    }

    static void tick() {
        IMPACT_WAVES.removeIf(wave -> ++wave.age >= wave.maxAge);
        IMPACT_FLASHES.removeIf(flash -> ++flash.age >= flash.maxAge);
    }

    static void addArrowHitFlash(Vec3 hitPos, int color) {
        if (IMPACT_FLASHES.size() < RainySeasonEffects.MAX_RIPPLES) {
            IMPACT_FLASHES.add(new ImpactFlash(hitPos, 0.30, 0.60, 10, color, color, 0.012, 0.18));
        }
    }

    static void spawnStarImpact(ClientLevel level, Vec3 point) {
        RandomSource random = level.random;
        double groundY = RainySeasonEffects.fastGroundY(level, point.x, point.y + 1.5, point.z);
        Vec3 ground = Double.isNaN(groundY) ? point : new Vec3(point.x, groundY + 0.04, point.z);

        IMPACT_WAVES.add(new ImpactWave(ground, RainySeasonCombat.STAR_IMPACT_RADIUS, 11F, 24));
        RainySeasonEffects.addRipple(ground, 0.5F, (float) RainySeasonCombat.STAR_IMPACT_RADIUS * 0.72F,
                16, RainySeasonEffects.COLOR_ICE_BLUE);

        Vec3 beamTop = ground.add(0, 30.0, 0);
        BlockHitResult ceiling = level.clip(new ClipContext(ground.add(0, 0.5, 0), beamTop, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, CollisionContext.empty()));
        if (ceiling.getType() == HitResult.Type.BLOCK) {
            beamTop = ceiling.getLocation();
        }
        spawnImpactPillar(ground, beamTop, 5.4, 2.8, FX_ICE_BLUE, 0.62F, 15);
        spawnImpactPillar(ground, beamTop, 3.2, 1.5, FX_STAR_GOLD, 0.86F, 13);
        spawnImpactPillar(ground, beamTop, 1.6, 0.7, ColorWrapper.WHITE, 1.0F, 11);

        EffectHelper.Builder<EffectTemplate<VFXFacingParticle>, VFXFacingParticle> particles =
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
        particles.spawn(new Vector3(ground.add(0, 0.85, 0)))
                .color(FXColorFunction.constant(RainySeasonEffects.FX_CORE_WHITE))
                .setScale(6.2F).setAlpha(1F).alpha(FXAlphaFunction.FADE_OUT).setMaxAge(9);
        particles.spawn(new Vector3(ground.add(0, 0.85, 0)))
                .color(FXColorFunction.constant(FX_STAR_GOLD))
                .setScale(8.8F).setAlpha(0.75F).alpha(FXAlphaFunction.FADE_OUT).setMaxAge(12);
        IMPACT_FLASHES.add(new ImpactFlash(point.add(0, 0.3, 0), 1.2, 5.6, 15,
                RainySeasonEffects.COLOR_STAR_GOLD, RainySeasonEffects.COLOR_ICE_BLUE, 0, 0));

        double startAngle = random.nextDouble() * Math.TAU;
        Vec3 burstOrigin = ground.add(0, 0.35, 0);
        for (int i = 0; i < 72; i++) {
            double angle = startAngle + (i + random.nextDouble()) * Math.TAU / 72.0;
            Vec3 dir = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 pos = burstOrigin.add(dir.scale(random.nextDouble() * 1.4));
            Vec3 motion = dir.scale(0.68 + random.nextDouble() * 0.92)
                    .add(0, 0.06 + random.nextDouble() * 0.28, 0);
            ColorWrapper tint = switch (i % 3) {
                case 0 -> FX_STAR_GOLD;
                case 1 -> ColorWrapper.WHITE;
                default -> FX_ICE_BLUE;
            };
            particles.spawn(new Vector3(pos))
                    .setScale(0.20F + random.nextFloat() * 0.36F).setAlpha(0.92F)
                    .color(FXColorFunction.constant(tint))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(motion)).setGravity(Vector3.y(-0.026))
                    .setMaxAge(10 + random.nextInt(8));
        }

        int burstSparkCap = RainySeasonEffects.MAX_SPARKS + 60;
        for (int i = 0; i < 40; i++) {
            double angle = random.nextDouble() * Math.TAU;
            double speed = 0.24 + random.nextDouble() * 0.48;
            Vec3 vel = new Vec3(Math.cos(angle) * speed, 0.14 + random.nextDouble() * 0.34, Math.sin(angle) * speed);
            int color = switch (i % 3) {
                case 0 -> RainySeasonEffects.COLOR_STAR_GOLD;
                case 1 -> RainySeasonEffects.COLOR_MOON_WHITE;
                default -> RainySeasonEffects.COLOR_ICE_BLUE;
            };
            if (!RainySeasonEffects.addImpactSpark(point, vel, 0.022F, 14 + random.nextInt(10),
                    color, 0.11F + random.nextFloat() * 0.07F, burstSparkCap)) {
                break;
            }
        }
        int emberSparkCap = RainySeasonEffects.MAX_SPARKS + 84;
        for (int i = 0; i < 24; i++) {
            double r = RainySeasonCombat.STAR_IMPACT_RADIUS * 0.85 * Math.sqrt(random.nextDouble());
            double angle = random.nextDouble() * Math.TAU;
            double ex = ground.x + Math.cos(angle) * r;
            double ez = ground.z + Math.sin(angle) * r;
            double ey = RainySeasonEffects.fastGroundY(level, ex, ground.y + 4.5, ez);
            if (Double.isNaN(ey)) {
                ey = ground.y;
            }
            Vec3 vel = new Vec3((random.nextDouble() - 0.5) * 0.03, 0.08 + random.nextDouble() * 0.12,
                    (random.nextDouble() - 0.5) * 0.03);
            int color = i % 2 == 0 ? RainySeasonEffects.COLOR_STAR_GOLD : RainySeasonEffects.COLOR_MOON_WHITE;
            if (!RainySeasonEffects.addImpactSpark(new Vec3(ex, ey + 0.15, ez), vel, -0.002F,
                    22 + random.nextInt(14), color, 0.075F + random.nextFloat() * 0.045F, emberSparkCap)) {
                break;
            }
        }

        for (int i = 0; i < 56; i++) {
            double r = RainySeasonCombat.STAR_IMPACT_RADIUS * Math.sqrt(random.nextDouble());
            double angle = random.nextDouble() * Math.TAU;
            double ex = ground.x + Math.cos(angle) * r;
            double ez = ground.z + Math.sin(angle) * r;
            double ey = RainySeasonEffects.fastGroundY(level, ex, ground.y + 6.0, ez);
            if (Double.isNaN(ey)) {
                ey = ground.y;
            }
            RainySeasonEffects.spawnGroundGlowMote(new Vec3(ex, ey + 0.06, ez), random, 0.18F, 0.24F, 40, 30);
        }
    }

    static void renderWaves(VertexConsumer vertices, ClientLevel level, Vec3 camPos, float partial) {
        for (ImpactWave wave : IMPACT_WAVES) {
            renderImpactWave(vertices, level, camPos, wave, partial);
        }
    }

    static void renderFlashes(MultiBufferSource.BufferSource buffers, Vec3 camPos, Vec3 cameraRight, Vec3 cameraUp,
                              float partial) {
        if (IMPACT_FLASHES.isEmpty()) return;
        VertexConsumer glyphBuf = buffers.getBuffer(RenderTypesAA.PIXEL_STAR_DEPTH);
        for (ImpactFlash flash : IMPACT_FLASHES) {
            float p = Mth.clamp((flash.age + partial) / flash.maxAge, 0F, 1F);
            float expand = 1F - (1F - p) * (1F - p) * (1F - p);
            float fade = (1F - p) * (1F - p);
            Vec3 relative = flash.pos.subtract(camPos);
            double distance = relative.length();
            double radius = Mth.lerp(expand, flash.startRadius, flash.maxRadius);
            radius *= Math.max(1.0, distance * flash.minAngularRadius / flash.maxRadius);
            double viewBias = 1.0 - flash.viewBias / Math.max(distance, 0.9);
            relative = relative.scale(viewBias);
            radius *= viewBias;
            int colorAlpha = Math.round(235 * fade);
            int whiteAlpha = Math.round(255 * fade * (1F - p * 0.35F));
            PixelStar.draw(glyphBuf, cameraRight, cameraUp, relative.x, relative.y, relative.z, radius,
                    (colorAlpha << 24) | flash.tint, 0F);
            PixelStar.draw(glyphBuf, cameraRight, cameraUp, relative.x, relative.y, relative.z, radius * 0.68,
                    (whiteAlpha << 24) | 0xFFFFFF, 0F);
            PixelStar.draw(glyphBuf, cameraRight, cameraUp, relative.x, relative.y, relative.z, radius * 0.55,
                    (Math.round(190 * fade) << 24) | flash.accent, Mth.HALF_PI * 0.5F);
        }
        buffers.endBatch(RenderTypesAA.PIXEL_STAR_DEPTH);
    }

    private static void spawnImpactPillar(Vec3 foot, Vec3 top, double footWidth, double topWidth,
                                          ColorWrapper color, float opacity, int maxAge) {
        VFXLightBeam beam = StarlightVfxUtil.spawnCustomLightBeam(
                foot.add(0, 0.08, 0), top, footWidth, topWidth, color, opacity, maxAge);
        beam.alpha((fx, alpha, partial) -> {
            float t = Mth.clamp((fx.getAge() + partial) / maxAge, 0F, 1F);
            float fade = 1F - t;
            return alpha * fade * fade;
        });
    }

    private static void renderImpactWave(VertexConsumer vertices, ClientLevel level, Vec3 camPos, ImpactWave wave,
                                         float partial) {
        float age = wave.age + partial;
        float progress = Mth.clamp(age / wave.expansionTicks, 0F, 1F);
        float fade = 1F - Mth.clamp((age - 3F) / (wave.maxAge - 3F), 0F, 1F);
        fade *= fade;
        if (fade <= 0.005F) return;

        double radius = Mth.lerp(progress * (2F - progress), 0.85, wave.maxRadius);
        double wake = Math.max(0.0, radius - 2.65);
        double shoulder = Math.max(0.0, radius - 0.65);
        double leading = radius + 0.85;
        double curtainTopR = Math.max(0.0, radius - 0.38);

        Vec3 origin = wave.center;
        double topProbe = origin.y + 6.0;
        double cx = origin.x - camPos.x;
        double cz = origin.z - camPos.z;

        for (int i = 0; i < WAVE_SEGMENTS; i++) {
            double gx = origin.x + WAVE_COS[i] * radius;
            double gz = origin.z + WAVE_SIN[i] * radius;
            double gy = RainySeasonEffects.fastGroundY(level, gx, topProbe, gz);
            WAVE_GROUND_SCRATCH[i] = Double.isNaN(gy) ? origin.y : gy;
        }

        for (int i = 0; i < WAVE_SEGMENTS; i++) {
            int next = (i + 1) % WAVE_SEGMENTS;
            double yA = WAVE_GROUND_SCRATCH[i] - camPos.y;
            double yB = WAVE_GROUND_SCRATCH[next] - camPos.y;
            if (Math.abs(yA - yB) > 2.5) {
                yB = yA;
            }
            double c0 = WAVE_COS[i];
            double s0 = WAVE_SIN[i];
            double c1 = WAVE_COS[next];
            double s1 = WAVE_SIN[next];

            StarlightDrawUtil.drawWaveStrip(vertices, cx, cz, c0, s0, c1, s1,
                    wake, yA + 0.14, yB + 0.14, 0.55F, 0.91F, 1.0F, 0F,
                    shoulder, yA + 0.18, yB + 0.18, 0.65F, 0.92F, 1.0F, 0.38F * fade);
            StarlightDrawUtil.drawWaveStrip(vertices, cx, cz, c0, s0, c1, s1,
                    shoulder, yA + 0.18, yB + 0.18, 0.85F, 0.93F, 1.0F, 0.38F * fade,
                    radius, yA + 0.52, yB + 0.52, 1.0F, 0.95F, 0.72F, 0.98F * fade);
            StarlightDrawUtil.drawWaveStrip(vertices, cx, cz, c0, s0, c1, s1,
                    radius, yA + 0.52, yB + 0.52, 1.0F, 0.96F, 0.78F, 0.98F * fade,
                    leading, yA + 0.18, yB + 0.18, 1.0F, 0.90F, 0.56F, 0F);
            StarlightDrawUtil.drawWaveStrip(vertices, cx, cz, c0, s0, c1, s1,
                    radius, yA + 0.52, yB + 0.52, 1.0F, 0.96F, 0.82F, 0.82F * fade,
                    curtainTopR, yA + 1.95, yB + 1.95, 0.70F, 0.92F, 1.0F, 0F);
        }
    }

    private static class ImpactWave {

        private final Vec3 center;
        private final double maxRadius;
        private final float expansionTicks;
        private final int maxAge;
        private int age;

        private ImpactWave(Vec3 center, double maxRadius, float expansionTicks, int maxAge) {
            this.center = center;
            this.maxRadius = maxRadius;
            this.expansionTicks = expansionTicks;
            this.maxAge = maxAge;
        }
    }

    private static class ImpactFlash {

        private final Vec3 pos;
        private final double startRadius;
        private final double maxRadius;
        private final int maxAge;
        private final int tint;
        private final int accent;
        private final double minAngularRadius;
        private final double viewBias;
        private int age;

        private ImpactFlash(Vec3 pos, double startRadius, double maxRadius, int maxAge,
                            int tint, int accent, double minAngularRadius, double viewBias) {
            this.pos = pos;
            this.startRadius = startRadius;
            this.maxRadius = maxRadius;
            this.maxAge = maxAge;
            this.tint = tint;
            this.accent = accent;
            this.minAngularRadius = minAngularRadius;
            this.viewBias = viewBias;
        }
    }
}
