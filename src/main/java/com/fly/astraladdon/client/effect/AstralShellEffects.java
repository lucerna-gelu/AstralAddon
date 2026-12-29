package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.event.handler.AstralShellHandler;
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
 * Envelops players wearing the Astral Shell in a clear, ethereal body-hugging veil of rising
 * ice-cyan and pale-gold starlight motes, distinct from Astral Veil's wider blue-violet shroud.
 */
@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class AstralShellEffects {
    private static final ColorWrapper ICE_CYAN = ColorWrapper.of(140, 214, 255);
    private static final ColorWrapper PALE_GOLD = ColorWrapper.of(246, 236, 198);
    private static final ColorWrapper CORE = ColorWrapper.of(240, 250, 255);

    private AstralShellEffects() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        var level = client.level;
        if (level == null || client.isPaused()) return;
        long now = level.getGameTime();

        RandomSource random = level.random;
        boolean localFirstPerson = client.options.getCameraType().isFirstPerson();
        for (Player player : level.players()) {
            if (!player.isAlive() || player.isInvisible() || player.isSpectator() || !AstralShellHandler.hasActiveArmor(player)) {
                continue;
            }
            boolean fp = localFirstPerson && player == client.player;
            float maxHeight = fp ? Math.max(0.55F, player.getEyeHeight() - 0.36F) : player.getBbHeight() * 0.98F;

            // 1. Continuous rising body-silhouette starlight mist from ankles/torso upward.
            for (int i = 0; i < 2; i++) {
                float heightFrac = random.nextFloat();
                double y = 0.06 + heightFrac * (maxHeight - 0.08);
                double profile = 0.46 + 0.15 * Mth.sin(heightFrac * Mth.PI);
                double radius = profile + (random.nextDouble() - 0.5) * 0.10;
                double angle = random.nextDouble() * Math.TAU;
                Vec3 pos = player.position().add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);

                Vec3 motion = new Vec3((random.nextDouble() - 0.5) * 0.008,
                        0.022 + random.nextDouble() * 0.018,
                        (random.nextDouble() - 0.5) * 0.008);
                ColorWrapper color = switch (random.nextInt(5)) {
                    case 0 -> CORE;
                    case 1 -> PALE_GOLD;
                    default -> ICE_CYAN;
                };
                float scale = 0.10F + random.nextFloat() * 0.06F;
                float alpha = (fp ? 0.42F : 0.62F) + random.nextFloat() * 0.18F;
                int age = 16 + random.nextInt(9);
                mote(pos, motion, color, scale, age, alpha);
            }

            // 2. Flowing starlight wake when moving.
            Vec3 vel = player.getDeltaMovement();
            if (vel.horizontalDistanceSqr() > 0.0020 && now % 2 == 0) {
                double y = 0.18 + random.nextDouble() * (maxHeight - 0.24);
                Vec3 back = new Vec3(-vel.x, 0, -vel.z).normalize().scale(0.32 + random.nextDouble() * 0.24);
                Vec3 pos = player.position().add(back.x + (random.nextDouble() - 0.5) * 0.34, y,
                        back.z + (random.nextDouble() - 0.5) * 0.34);
                mote(pos, new Vec3(0, 0.024 + random.nextDouble() * 0.012, 0),
                        random.nextInt(3) == 0 ? PALE_GOLD : ICE_CYAN,
                        0.12F + random.nextFloat() * 0.05F, 18 + random.nextInt(7), fp ? 0.46F : 0.68F);
            }
        }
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
