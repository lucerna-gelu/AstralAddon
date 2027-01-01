package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.entity.BottledStarProjectile;
import com.fly.astraladdon.common.event.handler.BottledStarsHandler;
import com.fly.astraladdon.common.visual.BottledStarsEffect;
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
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public class BottledStarsEffects {

    private static final ColorWrapper STARLIGHT = ColorWrapper.of(145, 190, 255);
    private static final ColorWrapper VIOLET = ColorWrapper.of(177, 152, 248);
    private static final ColorWrapper CORE = ColorWrapper.of(227, 247, 255);

    public static void play(BottledStarsEffect effect, RandomSource random) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        switch (effect.kind()) {
            case RESCUE -> descent(effect.origin(), effect.detail());
            case SHOCKWAVE -> shockwave(effect.origin(), random);
            case STAR_IMPACT -> {
                for (int i = 0; i < 5; i++) {
                    mote(effect.origin(), spread(random, 0.21D), i == 0 ? CORE : STARLIGHT, 0.15F, 8, 0.85F);
                }
            }
        }
    }

    @SubscribeEvent
    public static void tickStar(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof BottledStarProjectile star)
                || !star.level().isClientSide()
                || star.isRemoved()) {
            return;
        }
        Vec3 start = star.trailStart();
        Vec3 end = star.trailEnd();
        if (start.distanceToSqr(end) < 1.0E-4D) return;
        for (int i = 0; i < 3; i++) {
            mote(start.lerp(end, (i + 0.5D) / 3.0D), Vec3.ZERO,
                    i == 0 ? STARLIGHT : VIOLET, 0.14F - 0.025F * i, 6, 0.7F);
        }
    }

    private static void descent(Vec3 ground, Vec3 top) {
        Vec3 foot = ground.add(0.0D, 0.12D, 0.0D);
        // Layer three offset light beams into one wide shaft.
        descentBeam(foot.add(-0.88D, 0.0D, 0.44D), top.add(-0.58D, 0.0D, 0.29D), 8.3D, 5.2D, CORE, 0.70F);
        descentBeam(foot.add(0.88D, 0.0D, -0.44D), top.add(0.58D, 0.0D, -0.29D), 7.8D, 4.9D, ColorWrapper.WHITE, 0.76F);
        descentBeam(foot, top, 7.0D, 4.7D, ColorWrapper.WHITE, 1.0F);
    }

    private static void descentBeam(Vec3 foot, Vec3 top, double footWidth, double topWidth,
                                    ColorWrapper color, float opacity) {
        Vec3 leadingEdge = top.lerp(foot, 0.42D);
        VFXLightBeam beam = StarlightVfxUtil.spawnCustomLightBeam(
                leadingEdge, top, footWidth, topWidth, color, opacity, BottledStarsHandler.DESCENT_TICKS + 14);
        beam.position((fx, position, motion) -> {
            float t = Mth.clamp(fx.getAge() / (BottledStarsHandler.DESCENT_TICKS - 1.0F), 0.0F, 1.0F);
            return new Vector3(leadingEdge.lerp(foot, t * (2.0F - t)));
        });
        beam.alpha((fx, alpha, partial) -> {
            float age = fx.getAge() + partial;
            float fade = 1.0F - Mth.clamp((age - BottledStarsHandler.DESCENT_TICKS) / 14.0F, 0.0F, 1.0F);
            return alpha * fade * fade;
        });
    }

    private static void shockwave(Vec3 ground, RandomSource random) {
        BottledStarsWave.spawn(ground);
        Vec3 center = ground.add(0.0D, 0.33D, 0.0D);
        EffectHelper.Builder<EffectTemplate<VFXFacingParticle>, VFXFacingParticle> particles =
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
        particles.spawn(new Vector3(center.add(0.0D, 0.58D, 0.0D)))
                .setScale(4.0F)
                .setAlpha(1.0F)
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(7);
        double startingAngle = random.nextDouble() * Math.TAU;
        for (int i = 0; i < 64; i++) {
            double angle = startingAngle + (i + random.nextDouble()) * Math.TAU / 64.0D;
            Vec3 direction = new Vec3(Math.cos(angle), 0.0D, Math.sin(angle));
            Vec3 position = center.add(direction.scale(random.nextDouble() * 1.6D));
            Vec3 motion = direction.scale(0.52D + random.nextDouble() * 0.73D)
                    .add(0.0D, 0.04D + random.nextDouble() * 0.24D, 0.0D);
            particles.spawn(new Vector3(position))
                    .setScale(0.15F + random.nextFloat() * 0.32F)
                    .setAlpha(0.88F)
                    .color(FXColorFunction.constant(i % 4 == 0 ? CORE : ColorWrapper.WHITE))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(motion))
                    .setGravity(Vector3.y(-0.027D))
                    .setMaxAge(8 + random.nextInt(8));
        }
    }

    private static Vec3 spread(RandomSource random, double speed) {
        return new Vec3(random.nextDouble() - 0.5D, random.nextDouble() - 0.5D,
                random.nextDouble() - 0.5D).scale(2.0D * speed);
    }

    private static VFXFacingParticle mote(Vec3 origin, Vec3 motion, ColorWrapper color,
                                          float scale, int age, float opacity) {
        return StarlightVfxUtil.spawnDepthMote(origin, motion, scale, color, opacity, age);
    }
}
