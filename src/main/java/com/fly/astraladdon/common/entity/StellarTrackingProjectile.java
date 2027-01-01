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

    public Vec3 trailStart() {
        return this.trailStart == null ? this.position() : this.trailStart;
    }

    public Vec3 trailEnd() {
        return this.trailEnd == null ? this.position() : this.trailEnd;
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        Vec3 target = new Vec3(x, y, z);
        if (!this.level().isClientSide() || this.distanceToSqr(target) > 64) {
            this.trackingSteps = 0;
            this.trailStart = target;
            this.trailEnd = target;
            super.lerpTo(x, y, z, yaw, pitch, steps);

            if (this.level().isClientSide()) {
                this.setOldPosAndRot();
            }
            return;
        }
        this.trackingTarget = target;
        this.trackingYaw = yaw;
        this.trackingPitch = pitch;
        this.trackingSteps = 2;
    }

    @Override
    public double lerpTargetX() {
        return this.trackingSteps == 0 ? this.getX() : this.trackingTarget.x;
    }

    @Override
    public double lerpTargetY() {
        return this.trackingSteps == 0 ? this.getY() : this.trackingTarget.y;
    }

    @Override
    public double lerpTargetZ() {
        return this.trackingSteps == 0 ? this.getZ() : this.trackingTarget.z;
    }

    @Override
    public void tick() {
        super.tick();

        if (!this.level().isClientSide()) return;
        // Emit along the last completed visual segment, behind the interpolated projectile.
        this.trailStart = this.trailEnd == null ? this.position() : this.trailEnd;
        this.trailEnd = this.position();
        if (this.trackingSteps > 0) {
            this.lerpPositionAndRotationStep(this.trackingSteps--, this.trackingTarget.x, this.trackingTarget.y,
                    this.trackingTarget.z, this.trackingYaw, this.trackingPitch);
        }
    }
}
