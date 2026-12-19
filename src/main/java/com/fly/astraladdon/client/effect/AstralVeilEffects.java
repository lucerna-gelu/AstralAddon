package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.visual.AstralVeilImpact;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * High-visibility active defensive shroud for Astral Veil: three rapid blue-violet celestial silk
 * ribbons weaving around the player plus crisp deflection bursts on impact.
 */
@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class AstralVeilEffects {
    private static final ColorWrapper STARLIGHT = ColorWrapper.of(130, 184, 255);
    private static final ColorWrapper VIOLET = ColorWrapper.of(178, 138, 255);
    private static final ColorWrapper DEEP_VIOLET = ColorWrapper.of(132, 108, 245);
    private static final ColorWrapper CORE = ColorWrapper.of(238, 246, 255);

    private AstralVeilEffects() {}

    public static void hit(AstralVeilImpact impact, RandomSource random) {
        Vec3 normal = impact.normal().lengthSqr() > 1.0E-6 ? impact.normal().normalize() : new Vec3(0, 1, 0);
        Vec3 side = Math.abs(normal.y) > 0.9 ? new Vec3(1, 0, 0) : normal.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(normal).normalize();

        // Crisp central deflection flash.
        mote(impact.point(), Vec3.ZERO, CORE, 0.42F, 7, 0.92F);

        // Expanding tangential ring ripple perpendicular to the deflected blow.
        for (int i = 0; i < 10; i++) {
            double a = i * Math.TAU / 10.0 + random.nextDouble() * 0.25;
            Vec3 radial = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
            Vec3 pos = impact.point().add(radial.scale(0.14));
            Vec3 motion = radial.scale(0.11 + random.nextDouble() * 0.05).add(normal.scale(0.04));
            mote(pos, motion, i % 2 == 0 ? VIOLET : STARLIGHT, 0.14F + random.nextFloat() * 0.06F, 11, 0.85F);
        }

        // Radial spark scatter along the deflection cone.
        for (int i = 0; i < 12; i++) {
            Vec3 point = impact.point().add(spread(random, 0.12));
            Vec3 motion = normal.scale(0.11).add(spread(random, 0.24));
            mote(point, motion, i % 3 == 0 ? CORE : VIOLET, 0.09F + random.nextFloat() * 0.10F, 9 + random.nextInt(4), 0.88F);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        var level = client.level;
        if (level == null || client.isPaused()) return;
        long now = level.getGameTime();
        RandomSource random = level.random;
        boolean localFirstPerson = client.options.getCameraType().isFirstPerson();

        for (Player player : level.players()) {
            if (!player.isAlive() || player.getExistingData(AttachmentsAA.ASTRAL_VEIL).orElse(0L) <= now) continue;

            boolean fp = localFirstPerson && player == client.player;
            Vec3 look = fp ? player.getLookAngle() : Vec3.ZERO;
            double radius = fp ? 1.06 : 0.94;
            double eyeY = player.getEyeHeight();

            // Three continuous flowing blue-violet ribbons wrapping the outer protective barrier.
            for (int i = 0; i < 3; i++) {
                double angle = now * 0.23 + i * Math.TAU / 3.0;
                double y = 0.96 + 0.62 * Math.cos(angle * 1.5 + i * 0.7);
                Vec3 offset = new Vec3(radius * Math.cos(angle), y, radius * Math.sin(angle));

                float sightFade = firstPersonFade(fp, look, offset, eyeY);
                if (sightFade <= 0.05F) continue;

                Vec3 pos = player.position().add(offset);
                // Slight tangential follow + upward lift so ribbons read as flowing starlight silk.
                Vec3 motion = new Vec3(-Math.sin(angle) * 0.018, 0.022, Math.cos(angle) * 0.018);

                // Soft outer violet-starlight halo + bright inner core.
                ColorWrapper haloColor = i == 0 ? STARLIGHT : (i == 1 ? VIOLET : DEEP_VIOLET);
                mote(pos, motion, haloColor, 0.24F, 15, 0.56F * sightFade);
                mote(pos, motion, i == 0 ? CORE : VIOLET, 0.13F, 12, 0.84F * sightFade);
            }

            // Periodic outer barrier shimmer wisps along the upper/lower dome boundary.
            if (now % 2 == 0) {
                double angle = random.nextDouble() * Math.TAU;
                double band = random.nextFloat();
                double y = 0.15 + band * 1.65;
                double domeRadius = (fp ? 1.08 : 0.96) * (0.82 + 0.22 * Mth.sin((float) (band * Mth.PI)));
                Vec3 offset = new Vec3(Math.cos(angle) * domeRadius, y, Math.sin(angle) * domeRadius);
                float sightFade = firstPersonFade(fp, look, offset, eyeY);
                if (sightFade > 0.08F) {
                    Vec3 pos = player.position().add(offset);
                    mote(pos, new Vec3(0, 0.028 + random.nextDouble() * 0.014, 0),
                            random.nextBoolean() ? VIOLET : STARLIGHT,
                            0.14F + random.nextFloat() * 0.07F, 14 + random.nextInt(6), 0.64F * sightFade);
                }
            }
        }
    }

    private static float firstPersonFade(boolean fp, Vec3 look, Vec3 offset, double eyeY) {
        if (!fp) return 1.0F;
        if (Math.abs(offset.y - eyeY) > 0.42) return 0.72F;
        Vec3 horizontalDir = new Vec3(offset.x, 0, offset.z).normalize();
        Vec3 horizontalLook = new Vec3(look.x, 0, look.z);
        if (horizontalLook.lengthSqr() < 1.0E-4) return 0.55F;
        double dot = horizontalDir.dot(horizontalLook.normalize());
        return dot > 0.65 ? 0.0F : 0.55F;
    }

    private static Vec3 spread(RandomSource random, double speed) {
        return new Vec3(random.nextDouble() - 0.5, random.nextDouble() - 0.5,
                random.nextDouble() - 0.5).scale(2 * speed);
    }

    private static void mote(Vec3 point, Vec3 motion, ColorWrapper color, float scale, int age, float opacity) {
        EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH).spawn(new Vector3(point))
                .setScale(scale).setAlpha(opacity).color(FXColorFunction.constant(color))
                .alpha(FXAlphaFunction.FADE_OUT).setMaxAge(age).setMotion(new Vector3(motion));
    }
}
