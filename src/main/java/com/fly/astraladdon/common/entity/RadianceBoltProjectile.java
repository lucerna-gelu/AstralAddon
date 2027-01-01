package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.event.handler.BottledStarsHandler;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.lib.EntitiesAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.util.CombatHelperAA;
import com.fly.astraladdon.common.visual.RadianceBoltImpact;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

public class RadianceBoltProjectile extends StellarTrackingProjectile {

    public static final int GATHER_TICKS = 3;

    private static final int LIFETIME = 80;
    private static final double SPEED = 0.88;
    private static final double STRAIGHT_DISTANCE = 2.0;
    private static final EntityDataAccessor<Boolean> FLYING =
            SynchedEntityData.defineId(RadianceBoltProjectile.class, EntityDataSerializers.BOOLEAN);

    @Nullable
    private UUID targetId;
    private double straightDistanceRemaining = STRAIGHT_DISTANCE;

    public RadianceBoltProjectile(EntityType<? extends RadianceBoltProjectile> type, Level level) {
        super(type, level);
    }

    @Nullable
    static RadianceBoltProjectile launch(ServerPlayer owner) {
        ServerLevel level = owner.serverLevel();
        RadianceBoltProjectile bolt = EntitiesAA.RADIANCE_BOLT.get().create(level);
        if (bolt == null) return null;
        bolt.setOwner(owner);
        bolt.setPos(launchOrigin(owner, owner.getLookAngle()));
        return level.addFreshEntity(bolt) ? bolt : null;
    }

    public boolean flying() {
        return this.entityData.get(FLYING);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(FLYING, false);
    }

    @Override
    public void tick() {
        super.tick();

        if (!(this.level() instanceof ServerLevel level)) return;
        if (this.tickCount >= LIFETIME || !(this.getOwner() instanceof ServerPlayer owner) || !owner.isAlive()
                || owner.serverLevel() != level) {
            this.discard();
            return;
        }
        if (!this.flying()) {
            if (!owner.getMainHandItem().is(ItemsAA.RADIANCE_PRISM)) {
                this.discard();
                return;
            }
            Vec3 aim = owner.getLookAngle();
            this.setPos(launchOrigin(owner, aim));
            if (this.tickCount < GATHER_TICKS) return;
            this.entityData.set(FLYING, true);
            this.setDeltaMovement(aim.scale(SPEED));
        }
        Vec3 motion = this.getDeltaMovement();
        double distance = motion.length();
        if (distance < 1E-6) return;
        Vec3 heading = motion.scale(1 / distance);
        if (this.straightDistanceRemaining > 0) {
            double straightStep = Math.min(this.straightDistanceRemaining, distance);
            this.moveAndHit(level, owner, heading.scale(straightStep));
            this.straightDistanceRemaining -= straightStep;
            distance -= straightStep;
            if (this.isRemoved() || distance < 1E-6) return;
        }
        LivingEntity target = this.findTarget(level, owner, heading);
        if (target != null) {
            Vec3 toward = target.getBoundingBox().getCenter().subtract(this.position()).normalize();
            heading = heading.lerp(toward, 0.27).normalize();
            this.setDeltaMovement(heading.scale(SPEED));
        }
        this.moveAndHit(level, owner, heading.scale(distance));
    }

    @Nullable
    private LivingEntity findTarget(ServerLevel level, ServerPlayer owner, Vec3 heading) {
        if (this.targetId != null && level.getEntity(this.targetId) instanceof LivingEntity locked
                && this.canGuide(level, owner, locked, heading)) {
            return locked;
        }
        Vec3 pos = this.position();
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(13),
                entity -> CombatHelperAA.isHostile(owner, entity))) {
            Vec3 offset = candidate.getBoundingBox().getCenter().subtract(pos);
            double distSqr = offset.lengthSqr();
            if (distSqr > 13 * 13 || distSqr < 1E-12) continue;
            double dist = Math.sqrt(distSqr);
            double dot = (heading.x * offset.x + heading.y * offset.y + heading.z * offset.z) / dist;
            if (dot < 0.35) continue;
            double score = dist + 8.0 * (1.0 - dot);
            if (score >= bestScore) continue;
            if (this.clip(level, pos, pos.add(offset)).getType() != HitResult.Type.MISS) continue;
            bestScore = score;
            best = candidate;
        }
        this.targetId = best == null ? null : best.getUUID();
        return best;
    }

    private boolean canGuide(ServerLevel level, ServerPlayer owner, LivingEntity target, Vec3 heading) {
        Vec3 offset = target.getBoundingBox().getCenter().subtract(this.position());
        return offset.lengthSqr() <= 13 * 13 && heading.dot(offset.normalize()) >= 0.35
                && CombatHelperAA.isHostile(owner, target)
                && this.clip(level, this.position(), this.position().add(offset)).getType() == HitResult.Type.MISS;
    }

    private void moveAndHit(ServerLevel level, ServerPlayer owner, Vec3 motion) {
        Vec3 start = this.position();
        HitResult wall = this.clip(level, start, start.add(motion));
        Vec3 end = wall.getLocation();
        LivingEntity hit = null;
        double closest = Double.MAX_VALUE;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(0.18),
                candidate -> CombatHelperAA.canHit(owner, candidate))) {
            AABB box = target.getBoundingBox().inflate(0.18);
            Vec3 at = box.contains(start) ? start : box.clip(start, end).orElse(null);
            if (at != null && at.distanceToSqr(start) < closest) {
                closest = at.distanceToSqr(start);
                hit = target;
            }
        }
        if (hit != null) {
            CombatHelperAA.hurtIndependently(hit, DamageTypesAA.source(level, DamageTypesAA.PRISM_BOLT, this, owner),
                    ModConfigAA.radiancePrismBoltDamage());
            this.finish(level, start.add(motion.normalize().scale(Math.sqrt(closest))));
        } else if (wall.getType() == HitResult.Type.BLOCK) {
            this.finish(level, end);
        } else {
            this.setPos(end);
        }
    }

    private HitResult clip(ServerLevel level, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
    }

    private void finish(ServerLevel level, Vec3 point) {
        RadianceBoltImpact.at(point).sendToNearby(level, BlockPos.containing(point));
        SoundsAA.play(level, point.x, point.y, point.z, SoundsAA.RADIANCE_BOLT_HIT, SoundSource.PLAYERS,
                0.76F, 0.94F + level.random.nextFloat() * 0.16F);
        this.discard();
    }

    private static Vec3 launchOrigin(ServerPlayer owner, Vec3 aim) {
        Vec3 eye = owner.getEyePosition();
        Vec3 muzzle = RadianceBeamPath.muzzle(owner, aim, eye);
        BlockHitResult clip = owner.level().clip(new ClipContext(eye, muzzle, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, owner));
        return clip.getType() == HitResult.Type.MISS ? muzzle : eye;
    }
}
