package com.fly.astraladdon.common.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

abstract class StellarTrackingProjectile extends Projectile {
    private Vec3 trackingTarget;
    private int trackingSteps;
    private float trackingYaw;
    private float trackingPitch;
    private Vec3 trailStart;
    private Vec3 trailEnd;

    protected StellarTrackingProjectile(EntityType<? extends StellarTrackingProjectile> type, Level level) {
        super(type, level);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        Vec3 target = new Vec3(x, y, z);
        if (!level().isClientSide() || distanceToSqr(target) > 64) {
            trackingSteps = 0;
            trailStart = trailEnd = target;
            super.lerpTo(x, y, z, yaw, pitch, steps);
            if (level().isClientSide()) setOldPosAndRot();
            return;
        }
        trackingTarget = target;
        trackingYaw = yaw;
        trackingPitch = pitch;
        trackingSteps = 2;
    }

    @Override
    public double lerpTargetX() {
        return trackingSteps == 0 ? getX() : trackingTarget.x;
    }

    @Override
    public double lerpTargetY() {
        return trackingSteps == 0 ? getY() : trackingTarget.y;
    }

    @Override
    public double lerpTargetZ() {
        return trackingSteps == 0 ? getZ() : trackingTarget.z;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) return;
        // Emit along the last completed visual segment, behind the interpolated projectile.
        trailStart = trailEnd == null ? position() : trailEnd;
        trailEnd = position();
        if (trackingSteps > 0) {
            lerpPositionAndRotationStep(trackingSteps--, trackingTarget.x, trackingTarget.y, trackingTarget.z,
                    trackingYaw, trackingPitch);
        }
    }

    public Vec3 trailStart() {
        return trailStart == null ? position() : trailStart;
    }

    public Vec3 trailEnd() {
        return trailEnd == null ? position() : trailEnd;
    }
}
