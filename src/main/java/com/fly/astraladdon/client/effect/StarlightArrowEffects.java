package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.entity.StarlightArrowProjectile;
import com.fly.astraladdon.common.visual.StarlightArrowEffect;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public class StarlightArrowEffects {

    public static final int RAIN_TINT = 0x8BE8FF;
    public static final int FOCUS_TINT = 0xC5E5FF;

    private static final ColorWrapper RAIN = ColorWrapper.of(139, 232, 255);
    private static final ColorWrapper FOCUS = ColorWrapper.of(197, 229, 255);

    @SubscribeEvent
    public static void onArrowTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof StarlightArrowProjectile arrow)
                || !arrow.level().isClientSide() || arrow.isRemoved() || !arrow.embedded()
                || (arrow.tickCount + arrow.getId()) % 4 != 0) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.gameRenderer.getMainCamera().getPosition().distanceToSqr(arrow.position()) > 40 * 40) return;
        RandomSource random = arrow.getRandom();
        Vec3 origin = arrow.position().subtract(arrow.shaftDirection().scale(0.08 + 0.74 * random.nextDouble()));
        ColorWrapper color = arrow.falling() ? RAIN : FOCUS;
        mote(origin.add(0, 0.08, 0), drift(random, 0.015, 0.022), color, 0.095F, 22 + random.nextInt(8));
        mote(origin.add(0, 0.08, 0), new Vec3(0, 0.025, 0), ColorWrapper.WHITE, 0.042F, 16);
    }

    public static void play(StarlightArrowEffect effect, RandomSource random) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        if (effect.kind() != StarlightArrowEffect.Kind.DISSOLVE) {
            StarlightArrowTrail.onImpact(level, effect);
            if (effect.kind() != StarlightArrowEffect.Kind.BLOCK_IMPACT) {
                RainySeasonEffects.arrowHit(level, random, effect.position(), effect.falling() ? RAIN_TINT : FOCUS_TINT);
            }
            return;
        }

        ColorWrapper color = effect.falling() ? RAIN : FOCUS;
        for (int i = 0; i < 12; i++) {
            Vec3 origin = effect.position().subtract(effect.direction().scale(0.08 + 0.64 * (i / 11.0)));
            mote(origin.add(0, 0.045, 0), drift(random, 0.065, 0.038),
                    i % 3 == 0 ? ColorWrapper.WHITE : color, 0.065F + random.nextFloat() * 0.05F,
                    16 + random.nextInt(12));
        }
    }

    private static Vec3 drift(RandomSource random, double spread, double lift) {
        double angle = random.nextDouble() * Math.TAU;
        double radius = spread * random.nextDouble();
        return new Vec3(Math.cos(angle) * radius, lift * (0.65 + random.nextDouble() * 0.8), Math.sin(angle) * radius);
    }

    private static void mote(Vec3 origin, Vec3 motion, ColorWrapper color, float scale, int age) {
        EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH).spawn(new Vector3(origin))
                .setScale(scale).setAlpha(0.9F).color(FXColorFunction.constant(color))
                .alpha(FXAlphaFunction.FADE_OUT).setMotion(new Vector3(motion)).setMaxAge(age);
    }
}
