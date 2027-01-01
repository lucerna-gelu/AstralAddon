package com.fly.astraladdon.client.effect;

import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXLightBeam;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

public class StarlightVfxUtil {

    public static void spawnLightBeam(Vec3 from, Vec3 to, double startWidth, double endWidth,
                                      ColorWrapper color, float alpha, int maxAge, FXAlphaFunction alphaFn) {
        EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM)
                .spawn(new Vector3(from))
                .setup(new Vector3(to), startWidth, endWidth)
                .color(FXColorFunction.constant(color))
                .setAlpha(alpha)
                .alpha(alphaFn)
                .setMaxAge(maxAge);
    }

    public static void spawnDualLightBeam(Vec3 from, Vec3 to, double outerWidth, double coreWidth,
                                          ColorWrapper outerColor, ColorWrapper coreColor,
                                          float outerAlpha, float coreAlpha, int maxAge, FXAlphaFunction alphaFn) {
        spawnLightBeam(from, to, outerWidth, outerWidth, outerColor, outerAlpha, maxAge, alphaFn);
        spawnLightBeam(from, to, coreWidth, coreWidth, coreColor, coreAlpha, maxAge, alphaFn);
    }

    public static void spawnAstralPillar(Vec3 from, Vec3 to, double outerStartWidth, double outerEndWidth,
                                         double coreStartWidth, double coreEndWidth,
                                         ColorWrapper outerColor, ColorWrapper coreColor,
                                         float outerAlpha, float coreAlpha, int outerAge, int coreAge,
                                         FXAlphaFunction alphaFn) {
        spawnLightBeam(from, to, outerStartWidth, outerEndWidth, outerColor, outerAlpha, outerAge, alphaFn);
        spawnTransferBeam(new Vector3(from), new Vector3(to), coreStartWidth, coreEndWidth,
                coreColor, coreAlpha, coreAge, alphaFn);
    }

    public static void spawnTransferBeam(Vec3 from, Vec3 to, double width, ColorWrapper color,
                                         float alpha, int maxAge) {
        spawnTransferBeam(new Vector3(from), new Vector3(to), width, width, color, alpha, maxAge, FXAlphaFunction.FADE_OUT);
    }

    public static void spawnTransferBeam(Vector3 from, Vector3 to, double startWidth, double endWidth,
                                         ColorWrapper color, float alpha, int maxAge, FXAlphaFunction alphaFn) {
        EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM_TRANSFER)
                .spawn(from)
                .setup(to, startWidth, endWidth)
                .color(FXColorFunction.constant(color))
                .setAlpha(alpha)
                .alpha(alphaFn)
                .setMaxAge(maxAge);
    }

    public static VFXLightBeam spawnCustomLightBeam(Vec3 from, Vec3 to, double startWidth, double endWidth,
                                                    ColorWrapper color, float alpha, int maxAge) {
        VFXLightBeam beam = EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM)
                .spawn(new Vector3(from))
                .setup(new Vector3(to), startWidth, endWidth);
        beam.color(FXColorFunction.constant(color))
                .setAlpha(alpha)
                .setMaxAge(maxAge);
        return beam;
    }

    public static VFXFacingParticle spawnMote(Vec3 position, Vec3 motion, float scale, ColorWrapper color,
                                              float alpha, int maxAge) {
        return spawnMote(EffectTemplatesAS.GENERIC_PARTICLE, position, motion, scale, color, alpha, maxAge);
    }

    public static VFXFacingParticle spawnDepthMote(Vec3 position, Vec3 motion, float scale, ColorWrapper color,
                                                   float alpha, int maxAge) {
        return spawnMote(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH, position, motion, scale, color, alpha, maxAge);
    }

    public static VFXFacingParticle spawnMote(EffectTemplate<VFXFacingParticle> template, Vec3 position, Vec3 motion,
                                              float scale, ColorWrapper color, float alpha, int maxAge) {
        VFXFacingParticle particle = EffectHelper.of(template).spawn(new Vector3(position));
        particle.setScale(scale)
                .setAlpha(alpha)
                .color(FXColorFunction.constant(color))
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(maxAge);
        if (motion.lengthSqr() > 1.0E-10D) {
            particle.setMotion(new Vector3(motion));
        }
        return particle;
    }

    public static void spawnDualCoreMote(Vec3 position, Vec3 motion, float outerScale, float coreScale,
                                         ColorWrapper outerColor, ColorWrapper coreColor,
                                         float outerAlpha, float coreAlpha, int maxAge) {
        spawnMote(position, motion, outerScale, outerColor, outerAlpha, maxAge);
        spawnMote(position, motion, coreScale, coreColor, coreAlpha, Math.max(4, maxAge - 4));
    }

    public static void spawnBurst(Vec3 origin, int count, double minSpeed, double maxSpeed,
                                  float minScale, float maxScale, ColorWrapper color, float alpha,
                                  int minAge, int maxAge, RandomSource random) {
        int actual = budgetCount(origin, count);
        for (int i = 0; i < actual; i++) {
            double theta = random.nextDouble() * Math.TAU;
            double phi = Math.acos(2.0D * random.nextDouble() - 1.0D);
            double speed = Mth.lerp(random.nextDouble(), minSpeed, maxSpeed);
            Vec3 motion = new Vec3(
                    Math.sin(phi) * Math.cos(theta) * speed,
                    Math.cos(phi) * speed,
                    Math.sin(phi) * Math.sin(theta) * speed);
            float scale = Mth.lerp(random.nextFloat(), minScale, maxScale);
            int life = minAge + (maxAge > minAge ? random.nextInt(maxAge - minAge + 1) : 0);
            spawnMote(origin, motion, scale, color, alpha, life);
        }
    }

    public static int budgetCount(Vec3 center, int requested) {
        if (requested <= 0) return 0;
        Minecraft minecraft = Minecraft.getInstance();
        float factor = 1.0F;
        if (minecraft.options != null) {
            ParticleStatus status = minecraft.options.particles().get();
            if (status == ParticleStatus.MINIMAL) {
                factor *= 0.30F;
            } else if (status == ParticleStatus.DECREASED) {
                factor *= 0.60F;
            }
        }
        if (minecraft.gameRenderer != null && minecraft.gameRenderer.getMainCamera() != null) {
            double distSqr = minecraft.gameRenderer.getMainCamera().getPosition().distanceToSqr(center);
            if (distSqr > 96.0D * 96.0D) {
                factor *= 0.25F;
            } else if (distSqr > 48.0D * 48.0D) {
                factor *= 0.55F;
            }
        }
        return Math.max(1, Math.round(requested * factor));
    }
}
