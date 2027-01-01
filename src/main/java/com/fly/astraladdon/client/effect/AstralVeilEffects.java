package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.visual.AstralVeilImpact;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class AstralVeilEffects {

    private static final ColorWrapper STARLIGHT = ColorWrapper.of(130, 184, 255);
    private static final ColorWrapper VIOLET = ColorWrapper.of(178, 138, 255);
    private static final ColorWrapper DEEP_VIOLET = ColorWrapper.of(132, 108, 245);
    private static final ColorWrapper CORE = ColorWrapper.of(238, 246, 255);

    public static void hit(AstralVeilImpact impact, RandomSource random) {
        Vec3 normal = impact.normal().lengthSqr() > 1.0E-6D ? impact.normal().normalize() : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 side = Math.abs(normal.y) > 0.9D
                ? new Vec3(1.0D, 0.0D, 0.0D)
                : normal.cross(new Vec3(0.0D, 1.0D, 0.0D)).normalize();
        Vec3 up = side.cross(normal).normalize();

        mote(impact.point(), Vec3.ZERO, CORE, 0.42F, 7, 0.92F);

        for (int i = 0; i < 10; i++) {
            double angle = i * Math.TAU / 10.0D + random.nextDouble() * 0.25D;
            Vec3 radial = side.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            Vec3 pos = impact.point().add(radial.scale(0.14D));
            Vec3 motion = radial.scale(0.11D + random.nextDouble() * 0.05D).add(normal.scale(0.04D));
            mote(pos, motion, i % 2 == 0 ? VIOLET : STARLIGHT, 0.14F + random.nextFloat() * 0.06F, 11, 0.85F);
        }

        for (int i = 0; i < 12; i++) {
            Vec3 point = impact.point().add(spread(random, 0.12D));
            Vec3 motion = normal.scale(0.11D).add(spread(random, 0.24D));
            mote(point, motion, i % 3 == 0 ? CORE : VIOLET, 0.09F + random.nextFloat() * 0.10F,
                    9 + random.nextInt(4), 0.88F);
        }
    }

    public static void tick(ClientLevel level, long now) {
        Minecraft client = Minecraft.getInstance();
        RandomSource random = level.random;
        boolean localFirstPerson = client.options.getCameraType().isFirstPerson();

        for (Player player : level.players()) {
            if (!player.isAlive() || player.getExistingData(AttachmentsAA.ASTRAL_VEIL).orElse(0L) <= now) {
                continue;
            }

            boolean firstPerson = localFirstPerson && player == client.player;
            Vec3 look = firstPerson ? player.getLookAngle() : Vec3.ZERO;
            double radius = firstPerson ? 1.06D : 0.94D;
            double eyeY = player.getEyeHeight();

            for (int i = 0; i < 3; i++) {
                double angle = now * 0.23D + i * Math.TAU / 3.0D;
                double y = 0.96D + 0.62D * Math.cos(angle * 1.5D + i * 0.7D);
                Vec3 offset = new Vec3(radius * Math.cos(angle), y, radius * Math.sin(angle));

                float sightFade = firstPersonFade(firstPerson, look, offset, eyeY);
                if (sightFade <= 0.05F) continue;

                Vec3 pos = player.position().add(offset);
                Vec3 motion = new Vec3(-Math.sin(angle) * 0.018D, 0.022D, Math.cos(angle) * 0.018D);

                ColorWrapper haloColor = switch (i) {
                    case 0 -> STARLIGHT;
                    case 1 -> VIOLET;
                    default -> DEEP_VIOLET;
                };
                mote(pos, motion, haloColor, 0.24F, 15, 0.56F * sightFade);
                mote(pos, motion, i == 0 ? CORE : VIOLET, 0.13F, 12, 0.84F * sightFade);
            }

            if (now % 2 == 0) {
                double angle = random.nextDouble() * Math.TAU;
                double band = random.nextFloat();
                double y = 0.15D + band * 1.65D;
                double domeRadius = (firstPerson ? 1.08D : 0.96D) * (0.82D + 0.22D * Mth.sin((float) (band * Mth.PI)));
                Vec3 offset = new Vec3(Math.cos(angle) * domeRadius, y, Math.sin(angle) * domeRadius);
                float sightFade = firstPersonFade(firstPerson, look, offset, eyeY);
                if (sightFade > 0.08F) {
                    Vec3 pos = player.position().add(offset);
                    mote(pos, new Vec3(0.0D, 0.028D + random.nextDouble() * 0.014D, 0.0D),
                            random.nextBoolean() ? VIOLET : STARLIGHT,
                            0.14F + random.nextFloat() * 0.07F, 14 + random.nextInt(6), 0.64F * sightFade);
                }
            }
        }
    }

    private static float firstPersonFade(boolean firstPerson, Vec3 look, Vec3 offset, double eyeY) {
        if (!firstPerson) return 1.0F;
        if (Math.abs(offset.y - eyeY) > 0.42D) return 0.72F;
        Vec3 horizontalDir = new Vec3(offset.x, 0.0D, offset.z).normalize();
        Vec3 horizontalLook = new Vec3(look.x, 0.0D, look.z);
        if (horizontalLook.lengthSqr() < 1.0E-4D) return 0.55F;
        double dot = horizontalDir.dot(horizontalLook.normalize());
        return dot > 0.65D ? 0.0F : 0.55F;
    }

    private static Vec3 spread(RandomSource random, double speed) {
        return new Vec3(random.nextDouble() - 0.5D, random.nextDouble() - 0.5D,
                random.nextDouble() - 0.5D).scale(2.0D * speed);
    }

    private static void mote(Vec3 point, Vec3 motion, ColorWrapper color, float scale, int age, float opacity) {
        EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH).spawn(new Vector3(point))
                .setScale(scale)
                .setAlpha(opacity)
                .color(FXColorFunction.constant(color))
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(age)
                .setMotion(new Vector3(motion));
    }
}
