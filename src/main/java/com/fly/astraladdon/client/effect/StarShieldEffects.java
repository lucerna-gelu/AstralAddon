package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.gui.StellarShieldHud;
import com.fly.astraladdon.common.starlight.StarShield;
import com.fly.astraladdon.common.visual.StarShieldImpact;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

public class StarShieldEffects {

    private static final ColorWrapper CORE = ColorWrapper.of(231, 252, 255);
    private static final ColorWrapper BLUE = ColorWrapper.of(123, 194, 255);
    private static final ColorWrapper VIOLET = ColorWrapper.of(176, 157, 250);
    private static final Map<Player, StarShieldOrbit> ORBITS = new HashMap<>();

    private static ClientLevel effectLevel;

    public static void clear() {
        ORBITS.values().forEach(StarShieldOrbit::requestRemoval);
        ORBITS.clear();
        effectLevel = null;
    }

    public static void shatter(StarShieldImpact impact, RandomSource random) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (level == null || !(level.getEntity(impact.playerId()) instanceof Player player)) {
            return;
        }
        if (player == client.player) {
            StellarShieldHud.shatter(player, impact.before(), impact.after(), random.nextLong());
        }
        int before = StarShieldOrbit.count(player, impact.before());
        int after = StarShieldOrbit.count(player, impact.after());
        StarShieldOrbit orbit = ORBITS.computeIfAbsent(player, StarShieldOrbit::spawn);
        if (after < before) {
            for (int i = after; i < before; i++) {
                breakStar(player, orbit.offset(i, 0.0F), random, before - after == 1 ? 12 : 7);
            }
            return;
        }
        int closest = 0;
        double alignment = -Double.MAX_VALUE;
        long now = level.getGameTime();
        for (int i = 0; i < before; i++) {
            if (!orbit.visible(i, now)) continue;
            double dot = radial(orbit.offset(i, 0.0F)).dot(impact.direction());
            if (dot > alignment) {
                alignment = dot;
                closest = i;
            }
        }
        if (alignment == -Double.MAX_VALUE) return;
        orbit.hide(closest, now);
        breakStar(player, orbit.offset(closest, 0.0F), random, 11);
    }

    public static void tick(ClientLevel level, long now) {
        if (level != effectLevel) {
            ORBITS.values().forEach(StarShieldOrbit::requestRemoval);
            ORBITS.clear();
            effectLevel = level;
        }
        ORBITS.entrySet().removeIf(entry -> {
            if (entry.getKey().isAlive() && StarShield.amount(entry.getKey()) > 0.0F && !entry.getValue().isRemoved()) {
                return false;
            }
            entry.getValue().requestRemoval();
            return true;
        });
        for (Player player : level.players()) {
            if (player.isAlive() && StarShield.amount(player) > 0.0F) {
                ORBITS.computeIfAbsent(player, StarShieldOrbit::spawn);
            }
        }
    }

    private static Vec3 radial(Vec3 offset) {
        return new Vec3(offset.x, 0.0D, offset.z).normalize();
    }

    private static void breakStar(Player player, Vec3 offset, RandomSource random, int shards) {
        Vector3 center = new Vector3(player.position().add(offset));
        Vec3 direction = radial(offset);
        VFXFacingParticle flash = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH).spawn(center.copy());
        flash.setScale(0.38F)
                .setAlpha(0.95F)
                .color(FXColorFunction.constant(CORE))
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(5);
        for (int i = 0; i < shards; i++) {
            Vec3 velocity = direction.scale(0.07D + random.nextDouble() * 0.16D)
                    .add((random.nextDouble() - 0.5D) * 0.3D,
                            (random.nextDouble() - 0.35D) * 0.24D,
                            (random.nextDouble() - 0.5D) * 0.3D);
            ColorWrapper tint;
            if (i % 3 == 0) {
                tint = CORE;
            } else if (i % 2 == 0) {
                tint = BLUE;
            } else {
                tint = VIOLET;
            }
            VFXFacingParticle fragment = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH).spawn(center.copy());
            fragment.setScale(0.061F + random.nextFloat() * 0.09F)
                    .setAlpha(0.90F)
                    .color(FXColorFunction.constant(tint))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(velocity))
                    .setGravity(Vector3.y(-0.006D))
                    .setMaxAge(10 + random.nextInt(9));
        }
    }
}
