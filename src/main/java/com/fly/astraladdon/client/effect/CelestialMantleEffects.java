package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.gui.StellarShieldHud;
import com.fly.astraladdon.common.visual.CelestialMantleGuard;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class CelestialMantleEffects {

    private static final ColorWrapper GOLD = ColorWrapper.of(255, 207, 123);
    private static final ColorWrapper LILAC = ColorWrapper.of(193, 159, 255);
    private static final int FOLD_TICKS = 12;

    public static void guard(CelestialMantleGuard effect, RandomSource random) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || !(client.level.getEntity(effect.playerId()) instanceof Player player)) {
            return;
        }
        if (player == client.player) {
            StellarShieldHud.guard(player, effect.healthWithoutGuard(), effect.prevented(), random.nextLong());
        }

        Vec3 normal = effect.direction().normalize();
        Vec3 axis = Math.abs(normal.y) > 0.9D ? new Vec3(0.0D, 0.0D, 1.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 cross = axis.cross(normal).normalize();
        Vec3 up = normal.cross(cross);
        Vec3 front = normal.scale(Math.max(0.62D, player.getBbWidth() * 0.65D));
        Vec3 center = player.getBoundingBox().getCenter();
        EffectHelper.Builder<EffectTemplate<VFXFacingParticle>, VFXFacingParticle> particles =
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH);
        particles.spawn(new Vector3(center.add(front)))
                .setScale(0.39F)
                .setAlpha(0.97F)
                .color(FXColorFunction.constant(GOLD))
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(6);

        int motes = 11 + Mth.ceil(Math.min(9.0F, effect.prevented()));
        for (int i = 0; i < motes; i++) {
            double angle = -Math.PI * 0.75D + 1.5D * Math.PI * i / (motes - 1);
            Vec3 radial = cross.scale(Math.cos(angle) * 0.82D).add(up.scale(Math.sin(angle) * 1.05D));
            Vec3 curl = normal.cross(radial).scale(i % 2 == 0 ? 0.24D : -0.24D);
            double bend = 0.13D + random.nextDouble() * 0.12D;
            VFXFacingParticle mote = particles.spawn(new Vector3(center.add(front).add(radial)));
            mote.position((fx, position, motion) -> {
                float t = Mth.clamp(fx.getAge() / (float) FOLD_TICKS, 0.0F, 1.0F);
                Vec3 offset = front.add(radial.scale((1.0F - t) * (1.0F - t)))
                        .add(curl.scale(Math.sin(t * Math.PI)))
                        .add(normal.scale(bend * Math.sin(t * Math.PI)));
                return new Vector3(player.getBoundingBox().getCenter().add(offset));
            });
            mote.setScale(0.09F + random.nextFloat() * 0.10F)
                    .setAlpha(0.9F)
                    .color(FXColorFunction.constant(i % 3 == 0 ? LILAC : GOLD))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMaxAge(FOLD_TICKS);
        }
    }
}
