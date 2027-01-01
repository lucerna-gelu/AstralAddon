package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.event.handler.StellarManaHandler;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.visual.RadianceBeamEffect;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class RadiancePrismCombat {

    public static final int SHOT_INTERVAL = 7;
    public static final int BEAM_COST_INTERVAL = 10;

    private static final double LOCK_ANGLE = Math.toRadians(8);
    private static final double LOCK_CONE_COS = Math.cos(LOCK_ANGLE);
    private static final double FOCUSED_HIT_MARGIN = 0.65;
    private static final double TURN_ANGLE = Math.toRadians(4);
    private static final double TURN_COS = Math.cos(TURN_ANGLE);
    private static final double TURN_SIN = Math.sin(TURN_ANGLE);

    public static double boltCost() {
        return ModConfigAA.radiancePrismBoltGlimmerCost();
    }

    public static double beamCost() {
        return ModConfigAA.radiancePrismBeamGlimmerCostPerHalfSec();
    }

    public static boolean canUse(Player player) {
        return StellarMana.canUseEquipment(player);
    }

    public static boolean shoot(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isUsingItem()
                || !player.getMainHandItem().is(ItemsAA.RADIANCE_PRISM) || !canUse(player)) {
            return false;
        }
        CastState cast = player.getData(AttachmentsAA.RADIANCE_PRISM);
        long now = player.serverLevel().getGameTime();
        double cost = boltCost();
        if (now < cast.nextShot || StellarManaHandler.availableGlimmer(player) + 1.0E-6 < cost) return false;
        RadianceBoltProjectile bolt = RadianceBoltProjectile.launch(player);
        if (bolt == null) return false;
        if (!StellarManaHandler.spend(player, cost, StellarManaSpendEffect.Style.SPARK_SCATTER)) {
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
        if (StellarManaHandler.availableGlimmer(player) + 1.0E-6 < beamCost()) {
            SoundsAA.playInsufficient(player);
            return false;
        }
        CastState cast = player.getData(AttachmentsAA.RADIANCE_PRISM);
        cast.channelLevel = player.serverLevel();
        cast.lockedTarget = null;
        cast.lastSelectedTarget = null;
        cast.tracking = false;
        cast.distance = (float) RadianceBeamPath.maxRange();
        cast.offsetProgress = 0F;
        cast.origin = player.getEyePosition();
        cast.guide = player.getLookAngle();
        cast.restSide = new Vec2(player.getMainArm() == HumanoidArm.RIGHT ? 0.48F : -0.48F, -0.88F).normalized();
        return true;
    }

    public static void endChannel(ServerPlayer player) {
        CastState cast = player.getData(AttachmentsAA.RADIANCE_PRISM);
        ServerLevel level = cast.channelLevel;
        if (level == null) return;
        cast.channelLevel = null;
        cast.lockedTarget = null;
        Vec3 origin = cast.origin;
        new RadianceBeamEffect(player.getId(), -1, origin, Vec3.ZERO, RadianceBeamEffect.Hover.EMPTY,
                RadianceBeamEffect.Trace.EMPTY)
                .sendToNearby(level, BlockPos.containing(origin));
        SoundsAA.play(level, origin.x, origin.y, origin.z,
                SoundsAA.RADIANCE_BEAM_RELEASE, SoundSource.PLAYERS,
                0.68F, 0.96F + player.getRandom().nextFloat() * 0.08F);
    }

    public static void channel(ServerPlayer player, int age) {
        CastState cast = player.getData(AttachmentsAA.RADIANCE_PRISM);
        ServerLevel level = player.serverLevel();
        if (!player.isAlive() || player.isSpectator() || player.getUsedItemHand() != InteractionHand.MAIN_HAND
                || !player.getMainHandItem().is(ItemsAA.RADIANCE_PRISM) || !canUse(player) || cast.channelLevel != level) {
            player.stopUsingItem();
            return;
        }
        Vec3 eye = player.getEyePosition();
        if (age % BEAM_COST_INTERVAL == 0 && !StellarManaHandler.spend(player, beamCost(), StellarManaSpendEffect.Style.STREAM_SIPHON)) {
            player.stopUsingItem();
            return;
        }
        LivingEntity target = age >= RadianceBeamPath.CHARGE_TICKS ? focusTarget(player, cast, eye) : null;
        Vec3 guide = steer(player, cast, eye, target);
        cast.offsetProgress = Mth.approach(cast.offsetProgress, target == null ? 0F : 1F, 0.14F);
        RadianceBeamPath beam = RadianceBeamPath.directed(player, eye, guide, cast.distance, age, cast.offsetProgress,
                cast.restSide, target == null);
        Vec3 origin = beam.origin();
        cast.origin = origin;
        if (target != null && !target.getUUID().equals(cast.lastSelectedTarget)) {
            DeferredHolder<SoundEvent, SoundEvent> cue = cast.lastSelectedTarget == null
                    ? SoundsAA.RADIANCE_TARGET_ACQUIRE
                    : SoundsAA.RADIANCE_TARGET_SWITCH;
            cast.lastSelectedTarget = target.getUUID();
            SoundsAA.play(level, origin.x, origin.y, origin.z, cue, SoundSource.PLAYERS, 0.82F, 1.0F);
        }
        if (age == RadianceBeamPath.CHARGE_TICKS) {
            SoundsAA.play(level, origin.x, origin.y, origin.z,
                    SoundsAA.RADIANCE_BEAM_FOCUS, SoundSource.PLAYERS, 0.92F, 1.0F);
        }
        List<Float> reach = new ArrayList<>(beam.rays());
        List<Integer> illuminated = new ArrayList<>();
        for (int ray = 0; ray < beam.rays(); ray++) {
            RadianceBeamPath.RayEnd end = beam.traceEnd(player, ray, cast.tracking);
            reach.add(end.reach());
            if (cast.tracking && target != null) {
                damageBeam(player, origin, end.end(), target, illuminated);
            }
        }
        RadianceBeamEffect.Trace trace = new RadianceBeamEffect.Trace(reach, illuminated, target == null ? -1 : target.getId(),
                cast.tracking, cast.distance, beam.limit());
        RadianceBeamEffect.Hover hover = new RadianceBeamEffect.Hover(cast.offsetProgress, cast.restSide.x, cast.restSide.y);
        new RadianceBeamEffect(player.getId(), age, origin, guide, hover, trace)
                .sendToNearby(level, BlockPos.containing(origin));
    }

    static boolean canHit(ServerPlayer player, LivingEntity target) {
        return target != player && target.isAlive() && !target.isSpectator() && !player.isAlliedTo(target)
                && !target.isAlliedTo(player) && (!(target instanceof Player victim) || player.canHarmPlayer(victim));
    }

    @Nullable
    private static LivingEntity focusTarget(ServerPlayer player, CastState cast, Vec3 eye) {
        double maxRange = RadianceBeamPath.maxRange();
        double lockRangeSqr = maxRange * maxRange;
        if (cast.lockedTarget != null && player.serverLevel().getEntity(cast.lockedTarget) instanceof LivingEntity locked
                && RainySeasonCombat.canHit(player, locked)
                && eye.distanceToSqr(locked.getBoundingBox().getCenter()) <= lockRangeSqr) {
            return locked;
        }
        LivingEntity target = findFocusTarget(player, eye, player.getLookAngle());
        if (target == null && cast.lockedTarget != null) {
            cast.restSide = sideInView(player, cast.origin.subtract(eye), cast.restSide);
        }
        cast.tracking = false;
        cast.lockedTarget = target == null ? null : target.getUUID();
        return target;
    }

    private static Vec3 steer(ServerPlayer player, CastState cast, Vec3 eye, @Nullable LivingEntity target) {
        Vec3 offset = target == null ? player.getLookAngle().scale(RadianceBeamPath.maxRange())
                : target.getBoundingBox().getCenter().subtract(eye);
        double distance = offset.length();
        Vec3 desired = distance > 1E-4 ? offset.scale(1 / distance) : cast.guide;
        double alignment = cast.guide.dot(desired);
        if (target != null && (cast.tracking || alignment >= TURN_COS)) {
            cast.tracking = true;
            cast.guide = desired;
            cast.distance = (float) distance;
        } else {
            cast.guide = alignment >= TURN_COS ? desired : turnStep(cast.guide, desired, alignment);
            float delta = (float) distance - cast.distance;
            cast.distance = Mth.approach(cast.distance, (float) distance, Math.max(1F, Math.abs(delta) * 0.35F));
        }
        return cast.guide;
    }

    private static Vec3 turnStep(Vec3 from, Vec3 to, double alignment) {
        Vec3 tangent = to.subtract(from.scale(alignment));
        if (tangent.lengthSqr() < 1E-12) {
            // Diametrically opposite headings have no preferred turning plane.
            tangent = from.cross(Math.abs(from.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0));
        }
        return from.scale(TURN_COS).add(tangent.normalize().scale(TURN_SIN)).normalize();
    }

    private static Vec2 sideInView(ServerPlayer player, Vec3 guide, Vec2 fallback) {
        Vec3 view = player.getLookAngle();
        Vec3 right = Vec3.directionFromRotation(0, player.getYRot() + 90);
        Vec3 up = right.cross(view);
        Vec2 side = new Vec2((float) guide.dot(right), (float) guide.dot(up));
        return side.lengthSquared() > 1E-6F ? side.normalized() : fallback;
    }

    @Nullable
    private static LivingEntity findFocusTarget(ServerPlayer player, Vec3 eye, Vec3 aim) {
        double maxRange = RadianceBeamPath.maxRange();
        double lockRangeSqr = maxRange * maxRange;
        Vec3 end = eye.add(aim.scale(maxRange));
        double padding = maxRange * Math.sin(LOCK_ANGLE) + 1;
        List<LivingEntity> candidates = player.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(padding),
                entity -> RainySeasonCombat.canHit(player, entity));
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            Vec3 center = candidate.getBoundingBox().getCenter();
            Vec3 offset = center.subtract(eye);
            if (offset.lengthSqr() > lockRangeSqr) continue;
            AABB box = candidate.getBoundingBox().inflate(0.35);
            Vec3 direct = box.contains(eye) ? eye : box.clip(eye, end).orElse(null);
            double alignment = aim.dot(offset.normalize());
            if (direct == null && alignment < LOCK_CONE_COS) continue;
            // A direct crosshair hit wins over the cone, and the nearest direct hit wins ties.
            double score = direct != null ? eye.distanceTo(direct) / maxRange
                    : 1 + (1 - alignment) + offset.length() * 0.0001;
            if (score < bestScore && !RadianceBeamPath.blocked(player, eye, center)) {
                best = candidate;
                bestScore = score;
            }
        }
        return best;
    }

    private static void damageBeam(ServerPlayer player, Vec3 from, Vec3 end, LivingEntity locked, List<Integer> illuminated) {
        List<LivingEntity> candidates = player.level().getEntitiesOfClass(LivingEntity.class,
                new AABB(from, end).inflate(FOCUSED_HIT_MARGIN), entity -> RainySeasonCombat.canHit(player, entity));
        if (candidates.isEmpty()) return;
        DamageSource source = DamageTypesAA.source(player.serverLevel(), DamageTypesAA.PRISM_BEAM, player);
        float damage = ModConfigAA.radiancePrismBeamDamagePerTick();
        for (LivingEntity target : candidates) {
            AABB box = target.getBoundingBox().inflate(FOCUSED_HIT_MARGIN);
            Vec3 touch = box.contains(from) ? from : box.clip(from, end).orElse(null);
            if (touch != null && (target == locked || !RadianceBeamPath.blocked(player, touch, target.getBoundingBox().getCenter()))) {
                AstralBladeCombat.hurtIndependently(target, source, damage);
                illuminated.add(target.getId());
            }
        }
    }

    public static class CastState {

        private long nextShot;
        private Vec3 guide = Vec3.ZERO;
        private Vec2 restSide = Vec2.ZERO;
        private float distance;
        private float offsetProgress;
        private boolean tracking;
        @Nullable
        private ServerLevel channelLevel;
        @Nullable
        private UUID lockedTarget;
        @Nullable
        private UUID lastSelectedTarget;
        private Vec3 origin = Vec3.ZERO;
    }
}
