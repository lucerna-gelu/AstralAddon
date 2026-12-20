package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.event.handler.StellarManaHandler;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.visual.RadianceBeamEffect;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public final class RadiancePrismCombat {
    public static final int BOLT_COST = 3;
    public static final int SHOT_INTERVAL = 7;
    public static final int BEAM_COST = 3;
    public static final int BEAM_COST_INTERVAL = 10;
    private static final float FOCUSED_DAMAGE = 3F;
    private static final int CHARGE_DAMAGE_INTERVAL = 4;

    private RadiancePrismCombat() {}

    public static boolean canUse(Player player) {
        return StellarMana.canUseEquipment(player);
    }

    public static final class CastState {
        private long nextShot;
        private float yaw;
        private float pitch;
    }

    public static boolean shoot(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isUsingItem()
                || !player.getMainHandItem().is(ItemsAA.RADIANCE_PRISM) || !canUse(player)) return false;
        var cast = player.getData(AttachmentsAA.RADIANCE_PRISM);
        long now = player.serverLevel().getGameTime();
        if (now < cast.nextShot || StellarManaHandler.availableGlimmer(player) < BOLT_COST) return false;
        var bolt = RadianceBoltProjectile.launch(player);
        if (bolt == null) return false;
        if (!StellarManaHandler.spend(player, BOLT_COST, StellarManaSpendEffect.Style.SPARK_SCATTER)) {
            bolt.discard();
            return false;
        }
        cast.nextShot = now + SHOT_INTERVAL;
        SoundsAA.play(player.serverLevel(), player.getX(), player.getEyeY(), player.getZ(),
                SoundsAA.RADIANCE_BOLT_CAST, SoundSource.PLAYERS,
                0.78F, 0.94F + player.getRandom().nextFloat() * 0.14F);
        return true;
    }

    public static boolean beginChannel(ServerPlayer player) {
        if (StellarManaHandler.availableGlimmer(player) < BEAM_COST) {
            SoundsAA.playInsufficient(player);
            return false;
        }
        var cast = player.getData(AttachmentsAA.RADIANCE_PRISM);
        cast.yaw = player.getYRot();
        cast.pitch = player.getXRot();
        return true;
    }

    public static void endChannel(ServerPlayer player) {
        new RadianceBeamEffect(player.getId(), -1, player.position(), Vec3.ZERO, RadianceBeamEffect.Trace.EMPTY)
                .sendToNearby(player.serverLevel(), player.blockPosition());
        SoundsAA.play(player.serverLevel(), player.getX(), player.getEyeY(), player.getZ(),
                SoundsAA.RADIANCE_BEAM_RELEASE, SoundSource.PLAYERS,
                0.68F, 0.96F + player.getRandom().nextFloat() * 0.08F);
    }

    public static void channel(ServerPlayer player, int age) {
        if (!player.isAlive() || player.isSpectator() || player.getUsedItemHand() != InteractionHand.MAIN_HAND
                || !player.getMainHandItem().is(ItemsAA.RADIANCE_PRISM) || !canUse(player)) {
            player.stopUsingItem();
            return;
        }
        if (age % BEAM_COST_INTERVAL == 0 && !StellarManaHandler.spend(player, BEAM_COST, StellarManaSpendEffect.Style.STREAM_SIPHON)) {
            player.stopUsingItem();
            return;
        }
        var cast = player.getData(AttachmentsAA.RADIANCE_PRISM);
        boolean focused = age >= RadianceBeamPath.CHARGE_TICKS;
        if (age == RadianceBeamPath.CHARGE_TICKS) {
            SoundsAA.play(player.serverLevel(), player.getX(), player.getEyeY(), player.getZ(),
                    SoundsAA.RADIANCE_BEAM_FOCUS, SoundSource.PLAYERS, 0.92F, 1.0F);
        }
        cast.yaw = approachAngle(cast.yaw, player.getYRot(), focused ? 4F : 8F);
        cast.pitch = approachAngle(cast.pitch, player.getXRot(), focused ? 3.2F : 6.4F);
        Vec3 aim = Vec3.directionFromRotation(new Vec2(cast.pitch, cast.yaw));
        Vec3 eye = player.getEyePosition();
        Vec3 muzzle = RadianceBeamPath.muzzle(player, aim, eye);
        if (RadianceBeamPath.blocked(player, eye, muzzle)) {
            // Keep the source on the player's side if they press against a wall.
            muzzle = eye.add(aim.scale(0.05));
        }
        var beam = new RadianceBeamPath(muzzle, aim, age);
        boolean dealDamage = focused || (age >= RadianceBeamPath.EARLY_DAMAGE_TICK && age % CHARGE_DAMAGE_INTERVAL == 0);
        var reach = new ArrayList<Float>(beam.rays());
        Map<LivingEntity, Integer> hits = new HashMap<>();
        for (int ray = 0; ray < beam.rays(); ray++) {
            reach.add(traceRay(player, beam, ray, hits));
        }
        if (dealDamage && !hits.isEmpty()) {
            var source = DamageTypesAA.source(player.serverLevel(), DamageTypesAA.PRISM_BEAM, player);
            // Keep the previous maximum charge damage as the six rays converge.
            hits.forEach((target, rays) ->
                    AstralBladeCombat.hurtIndependently(target, source, focused ? FOCUSED_DAMAGE : Math.min(rays, 3) * 0.8F));
        }
        var hitIds = new ArrayList<Integer>(hits.size());
        for (var target : hits.keySet()) {
            hitIds.add(target.getId());
        }
        var trace = new RadianceBeamEffect.Trace(reach, hitIds);
        new RadianceBeamEffect(player.getId(), age, muzzle, aim, trace)
                .sendToNearby(player.serverLevel(), BlockPos.containing(muzzle));
    }

    private static float traceRay(ServerPlayer player, RadianceBeamPath beam, int ray, Map<LivingEntity, Integer> hits) {
        var trace = beam.traceEnd(player, ray);
        Vec3 from = beam.origin();
        Vec3 end = trace.end();
        double thickness = beam.focused() ? 0.32 : 0.13;
        var candidates = player.level().getEntitiesOfClass(LivingEntity.class,
                new AABB(from, end).inflate(thickness), entity -> canHit(player, entity));
        for (var target : candidates) {
            var box = target.getBoundingBox().inflate(thickness);
            var touch = box.contains(from) ? from : box.clip(from, end).orElse(null);
            if (touch != null && !RadianceBeamPath.blocked(player, touch, target.getBoundingBox().getCenter())) {
                hits.merge(target, 1, Integer::sum);
            }
        }
        return trace.reach();
    }

    static boolean canHit(ServerPlayer player, LivingEntity target) {
        return target != player && target.isAlive() && !target.isSpectator() && !player.isAlliedTo(target)
                && !target.isAlliedTo(player) && (!(target instanceof Player victim) || player.canHarmPlayer(victim));
    }

    private static float approachAngle(float from, float to, float maxStep) {
        return from + Mth.clamp(Mth.wrapDegrees(to - from), -maxStep, maxStep);
    }
}
