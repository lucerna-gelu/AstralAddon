package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.entity.RadianceBeamPath;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

class RadiancePrismImpactEffects {

    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Map<Integer, RadianceTargetMotes> TARGET_MOTES = new HashMap<>();
    private static final double TRAIL_SPACING = 0.24;
    private static final int TRAIL_SAMPLE_LIMIT = 40;

    static void sweep(Player caster, RadianceBeamPath previous, RadianceBeamPath current, long now) {
        if (previous.focused() != current.focused()) {
            previous = current;
        }
        RandomSource random = caster.getRandom();
        for (int ray = 0; ray < current.rays(); ray++) {
            RadianceBeamPath.RayEnd start = previous.traceEnd(caster, ray);
            RadianceBeamPath.RayEnd finish = current.traceEnd(caster, ray);
            if (start.block() == null && finish.block() == null) continue;
            Vec3 from = start.end();
            Vec3 to = finish.end();
            double distance = from.distanceTo(to);
            if (distance < TRAIL_SPACING * 0.5) {
                if (finish.block() != null && (now + ray) % 2 == 0) {
                    spark(finish.block(), current.focused(), random);
                }
                continue;
            }
            Vec3 normal = sharedNormal(start.block(), finish.block());
            int limit = normal != null || current.focused() ? TRAIL_SAMPLE_LIMIT : 16;
            int samples = Mth.clamp(Mth.ceil(distance / TRAIL_SPACING), 1, limit);
            for (int step = 1; step <= samples; step++) {
                float progress = step / (float) samples;
                BlockHitResult hit;
                if (step == samples) {
                    hit = finish.block();
                } else if (normal != null) {
                    // Space samples along the surface instead of bunching them by aim angle.
                    Vec3 at = from.lerp(to, progress);
                    hit = RadianceBeamPath.trace(caster, at.add(normal.scale(0.13)), at.subtract(normal.scale(0.13)));
                } else {
                    hit = interpolate(previous, current, progress).traceEnd(caster, ray).block();
                }
                if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
                    spark(hit, current.focused(), random);
                }
            }
        }
    }

    static void updateTargets(ClientLevel level, Map<Integer, Boolean> contacts, long now) {
        for (Map.Entry<Integer, Boolean> entry : contacts.entrySet()) {
            if (!(level.getEntity(entry.getKey()) instanceof LivingEntity target) || !target.isAlive()) continue;
            RadianceTargetMotes motes = TARGET_MOTES.get(entry.getKey());
            if (motes == null || !motes.tracks(target)) {
                motes = new RadianceTargetMotes(target, now);
                TARGET_MOTES.put(entry.getKey(), motes);
            }
            motes.refresh(entry.getValue(), now);
        }
        TARGET_MOTES.values().removeIf(motes -> motes.expired(now));
    }

    static void clearTargets() {
        TARGET_MOTES.clear();
    }

    private static Vec3 sharedNormal(BlockHitResult from, BlockHitResult to) {
        if (from == null || to == null || from.getDirection() != to.getDirection()) return null;
        Vec3 normal = Vec3.atLowerCornerOf(from.getDirection().getNormal());
        return Math.abs(to.getLocation().subtract(from.getLocation()).dot(normal)) < 0.035 ? normal : null;
    }

    private static RadianceBeamPath interpolate(RadianceBeamPath from, RadianceBeamPath to, float partial) {
        return new RadianceBeamPath(from.origin().lerp(to.origin(), partial),
                from.aim().lerp(to.aim(), partial).normalize(), Mth.lerp(partial, from.age(), to.age()),
                Mth.lerp(partial, from.limit(), to.limit()));
    }

    private static void spark(BlockHitResult hit, boolean focused, RandomSource random) {
        Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
        Vec3 across = normal.cross(Math.abs(normal.y) < 0.9 ? UP : new Vec3(1, 0, 0)).normalize();
        Vec3 along = normal.cross(across);
        double scatter = focused ? 0.13 : 0.07;
        Vec3 onFace = hit.getLocation().add(normal.scale(0.055))
                .add(across.scale((random.nextDouble() - 0.5) * scatter))
                .add(along.scale((random.nextDouble() - 0.5) * scatter));
        int pinnedTicks = 2 + random.nextInt(3);
        Vec3 surfaceUp = UP.subtract(normal.scale(Math.min(0, UP.dot(normal))));
        Vector3 drift = new Vector3(surfaceUp.scale(0.045 + random.nextDouble() * 0.027)
                .add(normal.scale(0.012)).add(across.scale((random.nextDouble() - 0.5) * 0.024)));
        EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE).spawn(new Vector3(onFace))
                .setScale((focused ? 0.105F : 0.085F) + random.nextFloat() * 0.07F)
                .setAlpha(0.92F).alpha(FXAlphaFunction.FADE_OUT).color(FXColorFunction.WHITE)
                .motion((fx, motion) -> fx.getAge() < pinnedTicks ? new Vector3() : drift.copy())
                .setMaxAge(pinnedTicks + 13 + random.nextInt(8));
    }
}
