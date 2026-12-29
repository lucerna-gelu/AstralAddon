package com.fly.astraladdon.client.event.handler;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.BladeAfterimages;
import com.fly.astraladdon.client.effect.BladeClientMarks;
import com.fly.astraladdon.client.effect.BladeEffects;
import com.fly.astraladdon.client.effect.BladeFlareTrail;
import com.fly.astraladdon.client.effect.BladeHighlightEffects;
import com.fly.astraladdon.client.effect.BladeStrikeTrail;
import com.fly.astraladdon.client.effect.LucernaLight;
import com.fly.astraladdon.client.gui.BladeDirectionHud;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class AstralBladeTrailHandler {

    private static final ColorWrapper HALO = ColorWrapper.of(255, 227, 154);

    private AstralBladeTrailHandler() {}

    @SubscribeEvent
    public static void onClientTickPre(ClientTickEvent.Pre event) {
        BladeStrikeTrail.tick(Minecraft.getInstance().level);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        BladeClientMarks.tick(level);
        BladeEffects.tick(level);
        BladeHighlightEffects.tick(level);
        BladeAfterimages.tick(level);
        LucernaLight.tick(level);
    }

    @SubscribeEvent
    public static void onBladeTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof AstralBladeEntity blade) || !blade.level().isClientSide() || blade.isRemoved()) {
            return;
        }
        LucernaLight.track(blade);
        Minecraft client = Minecraft.getInstance();
        Entity camera = client.getCameraEntity();
        if (!blade.isEcho() && client.player != null && blade.visualOwner() == client.player.getId()) {
            BladeDirectionHud.trackLocalBlade(blade);
            if (blade.level() instanceof ClientLevel level
                    && level.getEntity(blade.visualTarget()) instanceof LivingEntity target && target.isAlive()) {
                BladeHighlightEffects.markTarget(level, target.getId(), target.getBoundingBox().getCenter(),
                        blade.hasVisualAttunement(BladeAttunement.LUCERNA));
            }
        }
        if (camera == null) {
            return;
        }
        double distance = blade.distanceToSqr(camera);
        float renderDistance = client.gameRenderer.getRenderDistance();
        Vec3 previous = blade.getPosition(0.0F);
        Vec3 current = blade.position();
        if (blade.isVoidHidden()) {
            return;
        }
        if (distance < renderDistance * renderDistance) {
            if (!blade.isEcho()) {
                BladeFlareTrail.emit(blade);
            }
            BladeStrikeTrail.sample(blade, previous, current);
        }
        if (distance > 48.0 * 48.0) {
            return;
        }

        if (blade.hasVisualAttunement(BladeAttunement.LUCERNA) && !blade.isStriking() && !blade.isEcho()
                && !blade.isDarkTwin() && !blade.isRecalled() && !blade.isAttuning() && blade.tickCount % 2 == 0
                && blade.level().getEntity(blade.visualOwner()) instanceof Player owner) {
            orbitHalo(owner, blade.orbitBaseY(owner), current);
        }

        double travel = previous.distanceTo(current);
        double maxTravel = blade.isEcho() ? AstralBladeEntity.ECHO_DASH_MAX_SPEED + 0.35 : 3.25;
        if (travel < 0.045 || travel > maxTravel) {
            return;
        }

        if (blade.isEcho()) {
            echoTrail(blade, previous, current, travel);
        } else if (blade.isStriking() && blade.hasVisualAttunement(BladeAttunement.VICIO)) {
            BladeAfterimages.sample(blade, previous, current, travel);
        }
    }

    private static void echoTrail(AstralBladeEntity blade, Vec3 previous, Vec3 current, double travel) {
        var random = blade.getRandom();
        var particles = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
        int samples = Math.min(2, (int) Math.ceil(travel / 0.20));
        ColorWrapper color = BladeEffects.color(BladeAttunement.PELOTRIO);
        for (int i = 0; i < samples; i++) {
            Vec3 position = previous.lerp(current, (i + 0.5) / samples);
            particles.spawn(new Vector3(position))
                    .setScale(0.05F + random.nextFloat() * 0.035F)
                    .setAlpha(0.33F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .color(FXColorFunction.constant(color))
                    .setMaxAge(5);
        }
    }

    private static void orbitHalo(Player owner, double baseY, Vec3 bladePosition) {
        var particles = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
        for (int i = 0; i < 6; i++) {
            Vec3 point = AstralBladeEntity.orbitPoint(owner, baseY, Math.TAU * (2 * i + (owner.tickCount / 2 % 2)) / 12);
            boolean ahead = point.distanceToSqr(bladePosition) < 1;
            particles.spawn(new Vector3(point))
                    .setScale(ahead ? 0.15F : 0.10F)
                    .setAlpha(ahead ? 0.46F : 0.18F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .color(FXColorFunction.constant(HALO))
                    .setMaxAge(10);
        }
    }
}
