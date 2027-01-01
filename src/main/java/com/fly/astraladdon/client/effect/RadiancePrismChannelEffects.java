package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.entity.RadianceBeamPath;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.ParticleStatus;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;

class RadiancePrismChannelEffects {

    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 NORTH = new Vec3(0, 0, 1);
    private static final int CYAN = 0x60F4E1;
    private static final int ICE = 0xAFEAFF;
    private static final ColorWrapper VIOLET_MOTE = ColorWrapper.opaque(0xBC9EFF);
    private static final ColorWrapper ICE_MOTE = ColorWrapper.opaque(0xA8E3FF);
    private static final ColorWrapper SILVER_MOTE = ColorWrapper.opaque(0xEDF7FF);
    private static final double EMISSION_PHASE_STEP = 0.6180339887498949;

    static Vec3 planeRight(Vec3 forward) {
        return (Math.abs(forward.y) < 0.985 ? UP : NORTH).cross(forward).normalize();
    }

    static StarAppearance starAppearance(RadianceBeamPath path, int baseColor, boolean hasTarget, boolean locked,
                                         float acquisitionAge, float lockAge) {
        if (!path.focused()) return new StarAppearance(1F, 1F, baseColor);
        float breathe = 0.5F + 0.5F * Mth.sin(path.age() * 0.27F);
        float lockPulse = lockAge < 0F ? 0F : 1F - Mth.clamp(lockAge / 9F, 0F, 1F);
        lockPulse *= lockPulse;
        if (lockPulse > 0F) {
            return new StarAppearance(1F + 0.46F * lockPulse, Mth.lerp(lockPulse, 0.90F, 1.08F),
                    FastColor.ARGB32.lerp(lockPulse, ICE, CYAN));
        }
        if (locked) return new StarAppearance(1F, 0.90F, ICE);
        if (hasTarget) {
            float buildup = Mth.clamp(acquisitionAge / 5F, 0F, 1F);
            return new StarAppearance(1F + buildup * (0.05F + 0.09F * breathe), 0.82F + 0.15F * breathe,
                    FastColor.ARGB32.lerp(buildup * (0.65F + 0.35F * breathe), ICE, CYAN));
        }
        return new StarAppearance(0.94F + 0.06F * breathe, 0.77F + 0.10F * breathe, ICE);
    }

    static void riseAlongBeam(Player caster, RadianceBeamPath path, long tick, boolean locked, ParticleStatus setting,
                              @Nullable Camera firstPerson) {
        if (!path.focused() || setting == ParticleStatus.MINIMAL) return;
        boolean fullDensity = setting == ParticleStatus.ALL;
        int interval;
        int maxParticles;
        if (locked && fullDensity) {
            interval = 1;
            maxParticles = 8;
        } else if (fullDensity) {
            interval = 2;
            maxParticles = 4;
        } else {
            interval = 3;
            maxParticles = 3;
        }
        long emissionTick = tick + caster.getId();
        if (emissionTick % interval != 0) return;
        RadianceBeamPath.RayEnd end = path.traceEnd(caster, 0, locked);
        double length = path.origin().distanceTo(end.end());
        double start = Math.min(0.35, length * 0.12);
        double finish = length - Math.min(0.28, length * 0.12);
        if (finish - start < 0.30) return;
        int count = Mth.clamp(Mth.ceil((finish - start) / 4.2), 1, maxParticles);
        RandomSource random = caster.getRandom();
        Vec3 right = planeRight(path.aim());
        Vec3 up = path.aim().cross(right);
        Vec3 wallNormal = end.block() == null ? Vec3.ZERO : Vec3.atLowerCornerOf(end.block().getDirection().getNormal());
        EffectHelper.Builder<EffectTemplate<VFXFacingParticle>, VFXFacingParticle> motes =
                EffectHelper.of(RadianceTargetMotes.TEMPLATE);
        Vec3 cameraPosition = firstPerson == null ? Vec3.ZERO : firstPerson.getPosition();
        Vector3f look = firstPerson == null ? null : firstPerson.getLookVector();
        Vec3 view = look == null ? Vec3.ZERO : new Vec3(look.x(), look.y(), look.z());
        double forwardDepth = path.origin().subtract(cameraPosition).dot(view);
        double directionDepth = path.aim().dot(view);
        double nearDepth = forwardDepth + start * directionDepth;
        double farDepth = forwardDepth + finish * directionDepth;
        // Keep world-space coverage while also filling the long projected section close to a first-person camera.
        int projectedCount = nearDepth > 0.35 && farDepth > nearDepth * 2 ? count / 2 : 0;
        int worldCount = count - projectedCount;
        // Shift the sample grid each emission so particles fill gaps between prior ticks.
        double phase = Mth.frac((emissionTick / interval) * EMISSION_PHASE_STEP);
        for (int i = 0; i < count; i++) {
            double fraction;
            if (i < worldCount) {
                fraction = (i + phase) / worldCount;
            } else {
                double screenFraction = (i - worldCount + phase) / projectedCount;
                fraction = screenFraction * nearDepth / Mth.lerp(screenFraction, farDepth, nearDepth);
            }
            double distance = Mth.lerp(fraction, start, finish);
            double depth = forwardDepth + distance * directionDepth;
            double angle = random.nextDouble() * Math.TAU;
            Vec3 outward = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            Vec3 position = path.origin().add(path.aim().scale(distance))
                    .add(outward.scale(0.30 + random.nextDouble() * 0.25));
            double rise = 0.052 + random.nextDouble() * 0.041;
            if (firstPerson != null) {
                // Slow nearby sparks so they do not sweep across the entire viewport.
                rise *= Mth.clamp(depth / 5, 0.36, 1);
            }
            boolean glint = random.nextInt(5) == 0;
            int lifetime = 13 + random.nextInt(10);
            if (end.block() != null) {
                double clearance = position.subtract(end.end()).dot(wallNormal) - 0.04;
                if (clearance <= 0) continue;
                if (wallNormal.y < 0) {
                    lifetime = Math.min(lifetime, Mth.floor(clearance / rise));
                }
                if (lifetime < 6) continue;
            }
            int fadeAge = lifetime;
            ColorWrapper color;
            if (glint) {
                color = SILVER_MOTE;
            } else {
                color = random.nextBoolean() ? ICE_MOTE : VIOLET_MOTE;
            }
            float scale = (glint ? 0.13F : 0.078F) + random.nextFloat() * 0.045F;
            if (firstPerson != null) {
                scale *= (float) Mth.clamp(depth / 4.5, 0.56, 1);
            }
            motes.spawn(new Vector3(position))
                    .setScale(scale)
                    .setAlpha(locked ? 0.91F : 0.63F)
                    .color(FXColorFunction.constant(color))
                    .alpha((fx, alpha, partial) -> {
                        float age = fx.getAge() + partial;
                        return alpha * Mth.clamp(age / 2.5F, 0F, 1F)
                                * Mth.clamp((fadeAge - age) / 8F, 0F, 1F);
                    })
                    .setMotion(Vector3.y(rise))
                    .setMaxAge(lifetime);
        }
    }

    record StarAppearance(float size, float brightness, int color) {}
}
