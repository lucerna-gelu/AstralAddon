package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.lib.EntitiesAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.util.CombatHelperAA;
import com.fly.astraladdon.common.visual.RainySeasonEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;

public class RainySeasonStarProjectile extends StellarTrackingProjectile {

    public static final int FORM_TICKS = 16;
    public static final int TRAIL_LENGTH = 26;

    private static final int MAX_LIFETIME = 120;
    private static final double START_SPEED = 0.25;
    private static final double ACCELERATION = 0.085;
    private static final double MAX_SPEED = 1.95;
    private static final double SPAWN_HEIGHT = 38.0;

    public final Deque<Vec3> trail = new ArrayDeque<>();
    public long lastSparkleTick = -1L;

    @Nullable
    private UUID targetId;
    private Vec3 anchorGroundPos = Vec3.ZERO;
    private Vec3 aimCenter = Vec3.ZERO;
    private double fallSpeed = START_SPEED;
    private double hoverHeight = SPAWN_HEIGHT;

    public RainySeasonStarProjectile(EntityType<? extends RainySeasonStarProjectile> type, Level level) {
        super(type, level);
    }

    public static void launch(ServerLevel level, ServerPlayer owner, LivingEntity target) {
        RainySeasonStarProjectile star = EntitiesAA.RAINY_SEASON_STAR.get().create(level);
        if (star == null) return;
        star.setOwner(owner);
        star.targetId = target.getUUID();
        star.anchorGroundPos = target.position();
        star.aimCenter = target.getBoundingBox().getCenter();
        star.hoverHeight = clearHeightAbove(level, owner, star.aimCenter);
        star.setPos(star.aimCenter.add(0, star.hoverHeight, 0));
        level.addFreshEntity(star);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public void tick() {
        super.tick();

        if (this.level().isClientSide()) {
            this.trail.addFirst(this.position());
            while (this.trail.size() > TRAIL_LENGTH) {
                this.trail.removeLast();
            }
            return;
        }
        ServerLevel level = (ServerLevel) this.level();
        if (!(this.getOwner() instanceof ServerPlayer owner) || !owner.isAlive() || owner.serverLevel() != level) {
            this.discard();
            return;
        }

        LivingEntity tracked = null;
        if (this.targetId != null && level.getEntity(this.targetId) instanceof LivingEntity living && living.isAlive()) {
            tracked = living;
            this.anchorGroundPos = living.position();
            this.aimCenter = living.getBoundingBox().getCenter();
        }

        if (this.tickCount < FORM_TICKS) {
            this.setPos(this.aimCenter.add(0, this.hoverHeight, 0));
            return;
        }
        if (this.tickCount >= MAX_LIFETIME) {
            this.impact(level, owner, tracked, this.aimCenter);
            return;
        }

        Vec3 current = this.position();
        Vec3 toAim = this.aimCenter.subtract(current);
        double remaining = toAim.length();
        this.fallSpeed = Math.min(MAX_SPEED, this.fallSpeed + ACCELERATION);
        if (remaining <= this.fallSpeed || remaining < 0.25) {
            this.impact(level, owner, tracked, this.aimCenter);
            return;
        }

        Vec3 step = toAim.scale(this.fallSpeed / remaining);
        this.setDeltaMovement(step);
        Vec3 next = current.add(step);

        if (tracked != null) {
            AABB box = tracked.getBoundingBox().inflate(0.26);
            if (box.contains(current) || box.contains(next) || box.clip(current, next).isPresent()) {
                this.impact(level, owner, tracked, this.aimCenter);
                return;
            }
        }

        BlockHitResult wall = level.clip(new ClipContext(current, next, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this));
        if (wall.getType() == HitResult.Type.BLOCK) {
            this.anchorGroundPos = wall.getLocation();
            this.impact(level, owner, tracked, wall.getLocation());
            return;
        }

        this.setPos(next);
    }

    private void impact(ServerLevel level, ServerPlayer owner, @Nullable LivingEntity tracked, Vec3 impactPoint) {
        DamageSource source = DamageTypesAA.source(level, DamageTypesAA.STAR_RAIN, this, owner);

        double impactRadius = RainySeasonCombat.STAR_IMPACT_RADIUS;
        double impactSqr = impactRadius * impactRadius;
        boolean hitTracked = false;
        float meteorDamage = ModConfigAA.rainySeasonMeteorDamage();
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(impactPoint, impactRadius * 2, impactRadius * 2, impactRadius * 2),
                candidate -> CombatHelperAA.canHit(owner, candidate))) {
            if (victim == tracked || victim.getBoundingBox().getCenter().distanceToSqr(impactPoint) <= impactSqr) {
                CombatHelperAA.hurtIndependently(victim, source, meteorDamage);
                if (victim == tracked) {
                    hitTracked = true;
                }
            }
        }
        if (!hitTracked && tracked != null && tracked.isAlive() && CombatHelperAA.canHit(owner, tracked)) {
            CombatHelperAA.hurtIndependently(tracked, source, meteorDamage);
        }

        RainySeasonEffect.starImpact(impactPoint).sendToNearby(level, BlockPos.containing(impactPoint));
        SoundsAA.play(level, impactPoint.x, impactPoint.y, impactPoint.z,
                SoundsAA.RAINY_SEASON_STAR_IMPACT, SoundSource.PLAYERS, 0.92F, 1.0F);

        LivingEntity followTarget = tracked != null && tracked.isAlive() ? tracked : null;
        Vec3 fieldOrigin = followTarget != null ? followTarget.position() : this.anchorGroundPos;
        RainySeasonCombat.startDownpour(level, owner, followTarget, fieldOrigin);
        this.discard();
    }

    private static double clearHeightAbove(ServerLevel level, ServerPlayer owner, Vec3 center) {
        Vec3 top = center.add(0, SPAWN_HEIGHT, 0);
        BlockHitResult ceiling = level.clip(new ClipContext(center, top, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, owner));
        if (ceiling.getType() == HitResult.Type.BLOCK) {
            return Math.max(0.6, ceiling.getLocation().y - center.y - 0.4);
        }
        return SPAWN_HEIGHT;
    }
}
