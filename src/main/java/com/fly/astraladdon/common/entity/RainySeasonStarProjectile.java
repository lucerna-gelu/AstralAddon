package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.lib.EntitiesAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.visual.RainySeasonEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;

public final class RainySeasonStarProjectile extends StellarTrackingProjectile {
    /** Ticks the star hangs and brightens high above the target before plunging down. */
    public static final int FORM_TICKS = 16;
    public static final int TRAIL_LENGTH = 26;
    private static final int MAX_LIFETIME = 120;
    private static final double START_SPEED = 0.25;
    private static final double ACCELERATION = 0.085;
    private static final double MAX_SPEED = 1.95;
    private static final double SPAWN_HEIGHT = 38.0;

    @Nullable
    private UUID targetId;
    private Vec3 anchorGroundPos = Vec3.ZERO;
    private Vec3 aimCenter = Vec3.ZERO;
    private double fallSpeed = START_SPEED;
    private double hoverHeight = SPAWN_HEIGHT;

    /** Client-only render history, newest first. */
    public final Deque<Vec3> trail = new ArrayDeque<>();
    public long lastSparkleTick = -1;

    public RainySeasonStarProjectile(EntityType<? extends RainySeasonStarProjectile> type, Level level) {
        super(type, level);
    }

    public static void launch(ServerLevel level, ServerPlayer owner, LivingEntity target) {
        var star = EntitiesAA.RAINY_SEASON_STAR.get().create(level);
        if (star == null) return;
        star.setOwner(owner);
        star.targetId = target.getUUID();
        star.anchorGroundPos = target.position();
        star.aimCenter = target.getBoundingBox().getCenter();
        star.hoverHeight = clearHeightAbove(level, owner, star.aimCenter);
        star.setPos(star.aimCenter.add(0, star.hoverHeight, 0));
        level.addFreshEntity(star);
    }

    private static double clearHeightAbove(ServerLevel level, ServerPlayer owner, Vec3 center) {
        Vec3 top = center.add(0, SPAWN_HEIGHT, 0);
        var ceiling = level.clip(new ClipContext(center, top, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
        if (ceiling.getType() == HitResult.Type.BLOCK) {
            return Math.max(0.6, ceiling.getLocation().y - center.y - 0.4);
        }
        return SPAWN_HEIGHT;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            trail.addFirst(position());
            while (trail.size() > TRAIL_LENGTH) trail.removeLast();
            return;
        }
        ServerLevel level = (ServerLevel) level();
        if (!(getOwner() instanceof ServerPlayer owner) || !owner.isAlive() || owner.serverLevel() != level) {
            discard();
            return;
        }

        LivingEntity tracked = null;
        if (targetId != null && level.getEntity(targetId) instanceof LivingEntity living && living.isAlive()) {
            tracked = living;
            anchorGroundPos = living.position();
            aimCenter = living.getBoundingBox().getCenter();
        }

        if (tickCount < FORM_TICKS) {
            // Hang overhead, following the target so the player can see what is coming.
            setPos(aimCenter.add(0, hoverHeight, 0));
            return;
        }
        if (tickCount >= MAX_LIFETIME) {
            impact(level, owner, tracked, aimCenter);
            return;
        }

        Vec3 current = position();
        Vec3 toAim = aimCenter.subtract(current);
        double remaining = toAim.length();
        fallSpeed = Math.min(MAX_SPEED, fallSpeed + ACCELERATION);
        if (remaining <= fallSpeed || remaining < 0.25) {
            impact(level, owner, tracked, aimCenter);
            return;
        }

        Vec3 step = toAim.scale(fallSpeed / remaining);
        setDeltaMovement(step);
        Vec3 next = current.add(step);

        if (tracked != null) {
            var box = tracked.getBoundingBox().inflate(0.26);
            if (box.contains(current) || box.contains(next) || box.clip(current, next).isPresent()) {
                impact(level, owner, tracked, aimCenter);
                return;
            }
        }

        var wall = level.clip(new ClipContext(current, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (wall.getType() == HitResult.Type.BLOCK) {
            anchorGroundPos = wall.getLocation();
            impact(level, owner, tracked, wall.getLocation());
            return;
        }

        setPos(next);
    }

    private void impact(ServerLevel level, ServerPlayer owner, @Nullable LivingEntity tracked, Vec3 impactPoint) {
        var source = DamageTypesAA.source(level, DamageTypesAA.STAR_RAIN, this, owner);

        // Flat 40 damage with no falloff across the 10-block impact radius (including the tracked target once).
        double impactRadius = RainySeasonCombat.STAR_IMPACT_RADIUS;
        double impactSqr = impactRadius * impactRadius;
        boolean hitTracked = false;
        float meteorDamage = ModConfigAA.rainySeasonMeteorDamage();
        for (var victim : level.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(impactPoint, impactRadius * 2, impactRadius * 2, impactRadius * 2),
                candidate -> RainySeasonCombat.canHit(owner, candidate))) {
            if (victim == tracked || victim.getBoundingBox().getCenter().distanceToSqr(impactPoint) <= impactSqr) {
                AstralBladeCombat.hurtIndependently(victim, source, meteorDamage);
                if (victim == tracked) hitTracked = true;
            }
        }
        if (!hitTracked && tracked != null && tracked.isAlive() && RainySeasonCombat.canHit(owner, tracked)) {
            AstralBladeCombat.hurtIndependently(tracked, source, meteorDamage);
        }

        RainySeasonEffect.starImpact(impactPoint).sendToNearby(level, BlockPos.containing(impactPoint));
        SoundsAA.play(level, impactPoint.x, impactPoint.y, impactPoint.z,
                SoundsAA.RAINY_SEASON_STAR_IMPACT, SoundSource.PLAYERS, 0.92F, 1.0F);

        LivingEntity followTarget = tracked != null && tracked.isAlive() ? tracked : null;
        Vec3 fieldOrigin = followTarget != null ? followTarget.position() : anchorGroundPos;
        RainySeasonCombat.startDownpour(level, owner, followTarget, fieldOrigin);
        discard();
    }
}
