package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.entity.BottledStarProjectile;
import com.fly.astraladdon.common.event.handler.BottledStarsHandler;
import com.fly.astraladdon.common.visual.BottledStarsEffect;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class BottledStarsEffects {
    private static final ColorWrapper STARLIGHT = ColorWrapper.of(145, 190, 255);
    private static final ColorWrapper VIOLET = ColorWrapper.of(177, 152, 248);
    private static final ColorWrapper CORE = ColorWrapper.of(227, 247, 255);

    private BottledStarsEffects() {}

    public static void play(BottledStarsEffect effect, RandomSource random) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        switch (effect.kind()) {
            case RESCUE -> descent(effect.origin(), effect.detail());
            case SHOCKWAVE -> shockwave(effect.origin(), random);
            case STAR_IMPACT -> {
                for (int i = 0; i < 5; i++) {
                    mote(effect.origin(), spread(random, 0.21), i == 0 ? CORE : STARLIGHT, 0.15F, 8, 0.85F);
                }
            }
        }
    }

    private static void descent(Vec3 ground, Vec3 top) {
        Vec3 foot = ground.add(0, 0.12, 0);
        // Layer the native celestial-strike beam texture into one wide, white shaft.
        descentBeam(foot.add(-0.88, 0, 0.44), top.add(-0.58, 0, 0.29), 8.3, 5.2, CORE, 0.70F);
        descentBeam(foot.add(0.88, 0, -0.44), top.add(0.58, 0, -0.29), 7.8, 4.9, ColorWrapper.WHITE, 0.76F);
        descentBeam(foot, top, 7.0, 4.7, ColorWrapper.WHITE, 1F);
    }

    private static void descentBeam(Vec3 foot, Vec3 top, double footWidth, double topWidth, ColorWrapper color, float opacity) {
        Vec3 leadingEdge = top.lerp(foot, 0.42);
        var beam = EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM).spawn(new Vector3(leadingEdge))
                .setup(new Vector3(top), footWidth, topWidth);
        beam.position((fx, position, motion) -> {
            float t = Mth.clamp(fx.getAge() / (BottledStarsHandler.DESCENT_TICKS - 1F), 0F, 1F);
            return new Vector3(leadingEdge.lerp(foot, t * (2F - t)));
        });
        beam.setAlpha(opacity).color(FXColorFunction.constant(color))
                .alpha((fx, alpha, partial) -> {
                    float age = fx.getAge() + partial;
                    float fade = 1F - Mth.clamp((age - BottledStarsHandler.DESCENT_TICKS) / 14F, 0F, 1F);
                    return alpha * fade * fade;
                })
                .setMaxAge(BottledStarsHandler.DESCENT_TICKS + 14);
    }

    private static void shockwave(Vec3 ground, RandomSource random) {
        BottledStarsWave.spawn(ground);
        Vec3 center = ground.add(0, 0.33, 0);
        var particles = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
        particles.spawn(new Vector3(center.add(0, 0.58, 0)))
                .setScale(4.0F).setAlpha(1F).alpha(FXAlphaFunction.FADE_OUT).setMaxAge(7);
        double startingAngle = random.nextDouble() * Math.TAU;
        for (int i = 0; i < 64; i++) {
            double angle = startingAngle + (i + random.nextDouble()) * Math.TAU / 64;
            Vec3 direction = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 position = center.add(direction.scale(random.nextDouble() * 1.6));
            Vec3 motion = direction.scale(0.52 + random.nextDouble() * 0.73)
                    .add(0, 0.04 + random.nextDouble() * 0.24, 0);
            particles.spawn(new Vector3(position))
                    .setScale(0.15F + random.nextFloat() * 0.32F).setAlpha(0.88F)
                    .color(FXColorFunction.constant(i % 4 == 0 ? CORE : ColorWrapper.WHITE))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(motion)).setGravity(Vector3.y(-0.027))
                    .setMaxAge(8 + random.nextInt(8));
        }
    }

    @SubscribeEvent
    public static void tickStar(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof BottledStarProjectile star) || !star.level().isClientSide() || star.isRemoved()) return;
        Vec3 start = star.trailStart();
        Vec3 end = star.trailEnd();
        if (start.distanceToSqr(end) < 1E-4) return;
        for (int i = 0; i < 3; i++) {
            mote(start.lerp(end, (i + 0.5) / 3.0), Vec3.ZERO,
                    i == 0 ? STARLIGHT : VIOLET, 0.14F - 0.025F * i, 6, 0.7F);
        }
    }

    private static Vec3 spread(RandomSource random, double speed) {
        return new Vec3(random.nextDouble() - 0.5, random.nextDouble() - 0.5,
                random.nextDouble() - 0.5).scale(2 * speed);
    }

    private static VFXFacingParticle mote(
            Vec3 origin, Vec3 motion, ColorWrapper color, float scale, int age, float opacity) {
        var fx = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH).spawn(new Vector3(origin));
        fx.setScale(scale).setAlpha(opacity).color(FXColorFunction.constant(color))
                .alpha(FXAlphaFunction.FADE_OUT).setMaxAge(age).setMotion(new Vector3(motion));
        return fx;
    }
}
