package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

class AstralBladeKinematics {

    static final double RETURN_SPEED = 0.62;
    static final double GUARD_RETURN_SPEED_MULTIPLIER = 1.55;

    private static final double ORBIT_RADIUS = 2.0;
    private static final double ORBIT_SPEED = 0.075;
    private static final double RECALL_SPEED = 0.92;
    private static final double RECALL_DISTANCE = 1.35;
    private static final double RECALL_UNDER_DROP = 0.78;
    private static final double PASS_THROUGH_MIN_CLEARANCE = 1.25;
    private static final double PASS_THROUGH_MAX_CLEARANCE = 1.75;
    private static final double PASS_THROUGH_MAX_BODY_HALF = 2.8;
    private static final double PASS_THROUGH_MIN_SPEED = 0.55;
    private static final double PASS_THROUGH_DRAG = 0.84;
    private static final int MAX_PASS_THROUGH_TICKS = 4;
    private static final int MIN_TURNAROUND_TICKS = 4;

    private final AstralBladeEntity blade;
    private Vec3 flightVelocity = Vec3.ZERO;
    @Nullable
    private PassThrough passThrough;
    @Nullable
    private Turnaround turnaround;
    private int turnSign = 1;
    private boolean hasOrbitBaseY;
    private double lastGroundY;
    private double prevOrbitBaseY;
    private double orbitBaseY;

    AstralBladeKinematics(AstralBladeEntity blade) {
        this.blade = blade;
    }

    static Vec3 orbitPoint(Player owner, double baseY, double phaseOffset) {
        double phase = owner.level().getGameTime() * ORBIT_SPEED + phaseOffset;
        return new Vec3(
                owner.getX() + Math.cos(phase) * ORBIT_RADIUS,
                baseY + owner.getBbHeight() + 0.75 + Math.sin(phase * 2.0) * 0.14,
                owner.getZ() + Math.sin(phase) * ORBIT_RADIUS);
    }

    void resetOrbitBaseY(Player owner) {
        double y = owner.getY();
        this.lastGroundY = y;
        this.prevOrbitBaseY = y;
        this.orbitBaseY = y;
        this.hasOrbitBaseY = true;
    }

    void updateOrbitBaseY(Player owner) {
        double ownerY = owner.getY();
        if (!this.hasOrbitBaseY || Math.abs(ownerY - this.orbitBaseY) > 10.0) {
            this.resetOrbitBaseY(owner);
            return;
        }
        this.prevOrbitBaseY = this.orbitBaseY;
        boolean freeVertical = owner.getAbilities().flying
                || owner.isFallFlying()
                || owner.isInWater()
                || owner.onClimbable()
                || owner.isPassenger();
        if (owner.onGround() || freeVertical) {
            this.lastGroundY = ownerY;
        } else {
            double dy = ownerY - this.lastGroundY;
            if (dy > 1.65) {
                // Follow high launches while ignoring normal sprint-jump bobbing.
                this.lastGroundY = ownerY - 1.25;
            } else if (dy < -0.65) {
                this.lastGroundY = ownerY;
            }
        }
        double rate = freeVertical ? 0.22 : 0.14;
        this.orbitBaseY = Mth.lerp(rate, this.orbitBaseY, this.lastGroundY);
    }

    double orbitBaseY(Player owner) {
        return this.hasOrbitBaseY ? this.orbitBaseY : owner.getY();
    }

    double orbitBaseY(Player owner, float partialTick) {
        return this.hasOrbitBaseY ? Mth.lerp(partialTick, this.prevOrbitBaseY, this.orbitBaseY) : owner.getY();
    }

    Vec3 orbitPosition(ServerPlayer owner) {
        double baseY = this.orbitBaseY(owner);
        Vec3 desired = orbitPoint(owner, baseY, this.blade.isDarkTwin() ? Math.PI : 0.0);
        if (this.blade.hasAttunement(BladeAttunement.LUCERNA)) {
            return desired;
        }
        double eyeY = Mth.clamp(baseY + owner.getEyeHeight(), owner.getY() + 0.4, owner.getEyeY());
        return this.limitToOpenSpace(owner, new Vec3(owner.getX(), eyeY, owner.getZ()), desired);
    }

    Vec3 recallPosition(ServerPlayer owner) {
        return this.limitToOpenSpace(owner, owner.getEyePosition(),
                owner.getEyePosition().add(owner.getLookAngle().scale(RECALL_DISTANCE)));
    }

    Vec3 limitToOpenSpace(ServerPlayer owner, Vec3 desired) {
        return this.limitToOpenSpace(owner, owner.getEyePosition(), desired);
    }

    Vec3 limitToOpenSpace(ServerPlayer owner, Vec3 origin, Vec3 desired) {
        HitResult obstruction = this.blade.level().clip(new ClipContext(origin, desired, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, owner));
        if (obstruction.getType() == HitResult.Type.MISS) {
            return desired;
        }
        Vec3 openSpace = obstruction.getLocation().subtract(origin);
        return origin.add(openSpace.normalize().scale(Math.max(0.0, openSpace.length() - 0.16)));
    }

    void setFlightVelocity(Vec3 velocity) {
        this.flightVelocity = velocity;
    }

    boolean isPassingThrough() {
        return this.passThrough != null;
    }

    boolean isTurningAround() {
        return this.turnaround != null;
    }

    boolean hasActiveManeuver() {
        return this.passThrough != null || this.turnaround != null;
    }

    void clearManeuvers() {
        this.passThrough = null;
        this.turnaround = null;
    }

    Vec3 getPassThroughDirection() {
        return this.passThrough != null ? this.passThrough.direction : this.blade.getLookAngle();
    }

    boolean hasPassThroughClearedBody(Vec3 pos) {
        return this.passThrough != null && this.passThrough.clearedBody(pos);
    }

    @Nullable
    LivingEntity getTurnaroundAnchor() {
        return this.turnaround != null ? this.turnaround.anchor : null;
    }

    Vec3 strikeDirection(Vec3 offset) {
        if (offset.lengthSqr() > 1.0E-6) {
            return offset.normalize();
        }
        Vec3 look = this.blade.getLookAngle();
        return look.lengthSqr() > 1.0E-6 ? look.normalize() : new Vec3(0, 0, 1);
    }

    void face(Vec3 direction) {
        this.turnToward(direction, 1F);
    }

    void turnToward(Vec3 direction, float fraction) {
        if (direction.lengthSqr() > 0.0001) {
            float yaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
            float pitch = (float) Math.toDegrees(Math.atan2(-direction.y, direction.horizontalDistance()));
            this.blade.setYRot(Mth.rotLerp(fraction, this.blade.getYRot(), yaw));
            this.blade.setXRot(Mth.lerp(fraction, this.blade.getXRot(), pitch));
        }
    }

    void moveToward(Vec3 destination, double speed) {
        Vec3 step = destination.subtract(this.blade.position()).scale(0.4);
        if (step.lengthSqr() > speed * speed) {
            step = step.normalize().scale(speed);
        }
        this.flightVelocity = step;
        this.blade.setPos(this.blade.position().add(step));
    }

    void moveReturnToOrbit(Vec3 orbitDestination, double maxSpeed) {
        Vec3 from = this.blade.position();
        Vec3 toDest = orbitDestination.subtract(from);
        double dist = toDest.length();
        if (dist <= 1.35) {
            this.moveToward(orbitDestination, maxSpeed);
            return;
        }
        // Steer velocity smoothly out of combat momentum into a tip-first glide back to orbit.
        double desiredSpeed = Mth.clamp(dist * 0.30, 0.32, maxSpeed);
        Vec3 desiredVel = toDest.scale(desiredSpeed / dist);
        double steer = dist > 3.5 ? 0.24 : 0.36;
        this.flightVelocity = this.flightVelocity.lengthSqr() < 1.0E-4
                ? desiredVel
                : this.flightVelocity.lerp(desiredVel, steer);
        double velLen = this.flightVelocity.length();
        if (velLen > maxSpeed) {
            this.flightVelocity = this.flightVelocity.scale(maxSpeed / velLen);
        }
        if (velLen > 0.05) {
            this.turnToward(this.flightVelocity, 0.45F);
        }
        this.blade.setPos(from.add(this.flightVelocity));
    }

    void moveRecall(ServerPlayer owner) {
        Vec3 from = this.blade.position();
        Vec3 presentPos = this.recallPosition(owner);
        double distToPresent = presentPos.distanceTo(from);
        if (distToPresent <= 0.40) {
            Vec3 step = presentPos.subtract(from).scale(0.45);
            this.flightVelocity = step;
            this.blade.setPos(from.add(step));
            this.blade.setYRot(Mth.rotLerp(0.45F, this.blade.getYRot(), owner.getYRot()));
            this.blade.setXRot(Mth.lerp(0.45F, this.blade.getXRot(), owner.getXRot()));
            return;
        }
        // Swoop tip-first toward a point below the crosshair, then curve upward into presentation.
        Vec3 underPos = this.limitToOpenSpace(owner, presentPos.add(0.0, -RECALL_UNDER_DROP, 0.0));
        double liftT = 1.0 - Mth.clamp((distToPresent - 0.35) / 1.45, 0.0, 1.0);
        double smoothLift = liftT * liftT * (3.0 - 2.0 * liftT);
        Vec3 waypoint = underPos.lerp(presentPos, smoothLift);

        Vec3 toWaypoint = waypoint.subtract(from);
        double wpDist = toWaypoint.length();
        if (wpDist > 1.0E-4) {
            double desiredSpeed = Mth.clamp(distToPresent * 0.46, 0.24, RECALL_SPEED);
            Vec3 desiredVel = toWaypoint.scale(Math.min(wpDist, desiredSpeed) / wpDist);
            double steer = distToPresent > 2.2 ? 0.30 : 0.46;
            this.flightVelocity = this.flightVelocity.lengthSqr() < 1.0E-4
                    ? desiredVel
                    : this.flightVelocity.lerp(desiredVel, steer);
            double velLen = this.flightVelocity.length();
            if (velLen > RECALL_SPEED) {
                this.flightVelocity = this.flightVelocity.scale(RECALL_SPEED / velLen);
            }
            if (velLen > 0.05) {
                this.turnToward(this.flightVelocity, 0.50F);
            }
            this.blade.setPos(from.add(this.flightVelocity));
        }
    }

    void beginPassThrough(ServerLevel level, ServerPlayer owner, LivingEntity victim, Vec3 impact,
                          Vec3 strikeDir, double initialSpeed, double carryDistance,
                          AstralBladeTargeting.CombatMode preservedMode, @Nullable LivingEntity nextFollowUp) {
        this.turnaround = null;
        this.blade.prepareForPassThrough(preservedMode, nextFollowUp);

        double horiz = strikeDir.horizontalDistance();
        double halfExtent = Math.min(PASS_THROUGH_MAX_BODY_HALF,
                Math.hypot(horiz * victim.getBbWidth() * 0.5, Math.abs(strikeDir.y) * victim.getBbHeight() * 0.5));
        double clearance = Mth.clamp(PASS_THROUGH_MIN_CLEARANCE + 0.025 * this.blade.getAttackCooldown(),
                PASS_THROUGH_MIN_CLEARANCE, PASS_THROUGH_MAX_CLEARANCE) * (0.88 + this.blade.getRandom().nextDouble() * 0.28);
        if (!victim.isAlive()) {
            clearance += 0.45;
        }
        double desiredDist = halfExtent + clearance;

        ExitTrajectory exit = this.computePassThroughExit(owner, impact, strikeDir, desiredDist);
        if (exit.distance() <= 0.12) {
            this.flightVelocity = exit.direction().scale(Math.max(PASS_THROUGH_MIN_SPEED, initialSpeed * 0.8));
            this.finishPassThroughAndTurn(level, owner, exit.direction());
            return;
        }

        double clearBodyDist = Math.min(exit.distance(), halfExtent + 0.65);
        this.passThrough = new PassThrough(impact, exit.direction(), exit.distance(), initialSpeed, clearBodyDist);
        this.face(exit.direction());
        this.blade.setStrikingFlag(true);
        this.flightVelocity = exit.direction().scale(initialSpeed);

        if (carryDistance > 0.05) {
            double carry = Math.min(carryDistance, exit.distance() * 0.55);
            Vec3 afterHit = impact.add(exit.direction().scale(carry));
            this.blade.pierceAlongPath(level, owner, impact, afterHit, victim);
            this.blade.setPos(afterHit);
            this.passThrough.traveled += carry;
        }
    }

    void tickPassThrough(ServerLevel level, ServerPlayer owner) {
        PassThrough state = this.passThrough;
        if (state == null) return;
        Vec3 from = this.blade.position();
        // Gently pitch steep downward dives upward over multiple ticks instead of kinking on impact.
        if (state.direction.y < -0.14 && state.direction.horizontalDistance() > 0.08
                && this.clipPassThroughDistance(from, state.direction, 1.35) < 1.15) {
            Vec3 leveled = new Vec3(state.direction.x, 0.06, state.direction.z).normalize();
            state.direction = state.direction.lerp(leveled, 0.28).normalize();
        }
        double remaining = Math.max(0.0, state.targetDistance - state.traveled);
        double step = Math.min(remaining, Math.max(PASS_THROUGH_MIN_SPEED, state.speed));
        Vec3 next = from.add(state.direction.scale(step));
        double maxFromOwner = this.blade.targetRange() + 3.5;
        if (next.distanceToSqr(owner.position()) > maxFromOwner * maxFromOwner) {
            Vec3 clamped = owner.position().add(next.subtract(owner.position()).normalize().scale(maxFromOwner));
            step = clamped.distanceTo(from);
            next = clamped;
            remaining = step;
        }
        this.turnToward(state.direction, 0.65F);
        this.blade.pierceAlongPath(level, owner, from, next, null);
        this.flightVelocity = next.subtract(from);
        this.blade.setPos(next);
        state.traveled += step;
        state.speed = Math.max(PASS_THROUGH_MIN_SPEED, state.speed * PASS_THROUGH_DRAG);
        state.ticks++;
        if (remaining <= step + 0.05 || state.ticks >= MAX_PASS_THROUGH_TICKS) {
            this.finishPassThroughAndTurn(level, owner, state.direction);
        }
    }

    void endPassThrough(boolean keepStrikePose) {
        this.passThrough = null;
        this.blade.clearPassHitTargets();
        if (!keepStrikePose) {
            this.blade.clearStrikePose();
        }
    }

    void beginTurnaround(ServerPlayer owner, LivingEntity anchor, Vec3 entryDir, int duration) {
        if (duration <= 0) {
            return;
        }
        this.blade.getTargeting().rememberEngagedIfAbsent(anchor);
        Vec3 anchorCenter = anchor.getBoundingBox().getCenter();
        Vec3 q0 = this.blade.position().subtract(anchorCenter);
        Vec3 dir = entryDir.lengthSqr() > 1.0E-6 ? entryDir.normalize() : this.strikeDirection(q0);
        if (duration < MIN_TURNAROUND_TICKS) {
            this.turnaround = Turnaround.shortCoast(anchor, dir, duration, Math.min(0.65, this.blade.strikeSpeed() * 0.45));
            this.blade.setStrikePose(anchor.getId());
            return;
        }
        Vec3 horizDir = new Vec3(dir.x, 0.0, dir.z);
        if (horizDir.lengthSqr() < 0.04) {
            double yawRad = Math.toRadians(this.blade.getYRot());
            horizDir = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
        } else {
            horizDir = horizDir.normalize();
        }
        Vec3 right = new Vec3(-horizDir.z, 0.0, horizDir.x);

        RandomSource rand = this.blade.getRandom();
        double arcScale = Mth.clamp(duration / 14.0, 0.45, 1.35);
        // Keep azimuth in 32-95 deg so curves sweep cleanly outside the target hitbox.
        double swingRad = Math.toRadians(32.0 + rand.nextDouble() * 63.0);
        double distScale = 0.86 + rand.nextDouble() * 0.32;
        double handleScale = 0.86 + rand.nextDouble() * 0.32;
        double endElevation = Mth.lerp(rand.nextDouble(), -0.08, 0.85);
        double midLiftScale = 0.65 + rand.nextDouble() * 0.70;
        int preferredSign = rand.nextFloat() < 0.72F ? this.turnSign : -this.turnSign;
        if (anchorCenter.distanceToSqr(owner.position()) > Mth.square(this.blade.targetRange() * 0.60)) {
            double inwardDot = right.dot(owner.position().subtract(anchorCenter));
            if (Math.abs(inwardDot) > 0.25) {
                preferredSign = inwardDot >= 0.0 ? 1 : -1;
            }
        }

        int chosenSign = preferredSign;
        Turnaround candidate = this.buildTurnaround(owner, anchor, anchorCenter, q0, dir, right.scale(chosenSign),
                arcScale, duration, swingRad, distScale, handleScale, endElevation, midLiftScale, false, false);
        if (candidate == null) {
            chosenSign = -preferredSign;
            candidate = this.buildTurnaround(owner, anchor, anchorCenter, q0, dir, right.scale(chosenSign),
                    arcScale, duration, swingRad, distScale, handleScale, endElevation, midLiftScale, false, false);
        }
        if (candidate == null) {
            chosenSign = preferredSign;
            candidate = this.buildTurnaround(owner, anchor, anchorCenter, q0, dir, right.scale(chosenSign),
                    arcScale * 0.55, duration, swingRad, distScale, handleScale, Math.max(0.45, endElevation), midLiftScale,
                    true, false);
        }
        if (candidate == null) {
            // All open-air arcs touch blocks; allow phasing while preferring the side with more open air.
            Turnaround firstArc = this.buildTurnaround(owner, anchor, anchorCenter, q0, dir, right.scale(preferredSign),
                    arcScale, duration, swingRad, distScale, handleScale, endElevation, midLiftScale, false, true);
            Turnaround otherArc = this.buildTurnaround(owner, anchor, anchorCenter, q0, dir, right.scale(-preferredSign),
                    arcScale, duration, swingRad, distScale, handleScale, endElevation, midLiftScale, false, true);
            if (firstArc != null && otherArc != null) {
                if (this.countClearSegments(anchorCenter, otherArc) > this.countClearSegments(anchorCenter, firstArc)) {
                    chosenSign = -preferredSign;
                    candidate = otherArc;
                } else {
                    chosenSign = preferredSign;
                    candidate = firstArc;
                }
            } else if (firstArc != null) {
                chosenSign = preferredSign;
                candidate = firstArc;
            } else if (otherArc != null) {
                chosenSign = -preferredSign;
                candidate = otherArc;
            }
        }
        if (candidate == null) {
            candidate = Turnaround.shortCoast(anchor, dir, duration, Math.min(0.55, this.blade.strikeSpeed() * 0.40));
        }
        this.turnSign = -chosenSign;
        this.turnaround = candidate;
        this.blade.setStrikePose(anchor.getId());
    }

    boolean tickTurnaround(ServerLevel level, ServerPlayer owner) {
        Turnaround state = this.turnaround;
        if (state == null) return false;
        AstralBladeTargeting targeting = this.blade.getTargeting();
        if (this.blade.getCombatMode() != AstralBladeTargeting.CombatMode.GUARD) {
            LivingEntity guard = targeting.findGuardAnchor(level, owner);
            if (guard != null) {
                this.blade.setCombatMode(AstralBladeTargeting.CombatMode.GUARD);
                if (guard != state.anchor) {
                    this.blade.clearFollowUp();
                    if (this.blade.getAttackCooldown() > 0
                            && this.blade.distanceToSqr(guard) <= AstralBladeTargeting.LOCAL_HOVER_RANGE * AstralBladeTargeting.LOCAL_HOVER_RANGE) {
                        Vec3 currentDir = this.blade.getLookAngle();
                        this.endTurnaround(true);
                        this.beginTurnaround(owner, guard, currentDir, this.blade.getAttackCooldown());
                        return this.turnaround != null && this.tickTurnaround(level, owner);
                    }
                    this.endTurnaround(false);
                    return false;
                }
            }
        }
        if (!targeting.canHoverToward(owner, state.anchor)
                && !(state.anchor == this.blade.getFollowUp() && targeting.canContinueTarget(owner, state.anchor))) {
            Vec3 currentDir = this.blade.getLookAngle();
            LivingEntity previousAnchor = state.anchor;
            this.endTurnaround(false);
            this.blade.clearFollowUp();
            LivingEntity replacement = targeting.findNextAnchor(level, owner);
            if (replacement != null && replacement != previousAnchor && this.blade.getAttackCooldown() > 0) {
                this.beginTurnaround(owner, replacement, currentDir, this.blade.getAttackCooldown());
                if (this.turnaround != null) {
                    return this.tickTurnaround(level, owner);
                }
            }
            return false;
        }

        state.step++;
        Vec3 anchorCenter = state.anchor.getBoundingBox().getCenter();
        if (state.shortCoast) {
            Vec3 toTarget = anchorCenter.subtract(this.blade.position());
            Vec3 from = this.blade.position();
            Vec3 next = from.add(state.coastDir.scale(state.coastSpeed));
            double maxFromOwnerSqr = Mth.square(this.blade.targetRange() + 4.0);
            if (next.distanceToSqr(owner.position()) <= maxFromOwnerSqr) {
                this.flightVelocity = next.subtract(from);
                this.blade.setPos(next);
            }
            state.coastSpeed *= 0.62;
            float turnFrac = Mth.clamp(0.45F + 0.35F * (state.step / (float) state.duration), 0.45F, 0.85F);
            this.turnToward(toTarget, turnFrac);
            if (state.step >= state.duration) {
                this.endTurnaround(this.blade.canKeepFollowUp(owner) || this.blade.getAttackCooldown() <= 1);
            }
            return true;
        }

        double denom = Math.max(1.0, state.duration - 1.0);
        double prog = Mth.clamp(state.step / denom, 0.0, 1.0);
        // Smooth the tracked target anchor so terrain steps or knockback do not kink the curve.
        double anchorLerp = prog > 0.72 ? 0.42 : 0.22;
        state.smoothedAnchor = state.smoothedAnchor.lerp(anchorCenter, anchorLerp);
        Vec3 from = this.blade.position();
        Vec3 targetPos = state.smoothedAnchor.add(evalCubic(state.q0, state.q1, state.q2, state.q3, prog));
        Vec3 delta = targetPos.subtract(from);
        double deltaLenSqr = delta.lengthSqr();
        if (deltaLenSqr > 6.5 * 6.5) {
            this.endTurnaround(this.blade.canKeepFollowUp(owner));
            return false;
        }
        double maxMove = Math.max(2.4, this.blade.strikeSpeed() * 1.65);
        if (deltaLenSqr > maxMove * maxMove) {
            targetPos = from.add(delta.scale(maxMove / Math.sqrt(deltaLenSqr)));
        }
        this.flightVelocity = targetPos.subtract(from);
        this.blade.setPos(targetPos);

        Vec3 rawTangent = evalCubicDerivative(state.q0, state.q1, state.q2, state.q3, prog);
        Vec3 toTarget = anchorCenter.subtract(targetPos);
        Vec3 aimDir = rawTangent.lengthSqr() > 1.0E-6 ? rawTangent.normalize() : toTarget;
        if (prog > 0.72 && toTarget.lengthSqr() > 1.0E-6) {
            double blend = Mth.clamp((prog - 0.72) / 0.28, 0.0, 1.0);
            double smooth = blend * blend * (3.0 - 2.0 * blend);
            aimDir = aimDir.lerp(toTarget.normalize(), smooth);
        }
        if (aimDir.lengthSqr() > 1.0E-6) {
            this.turnToward(aimDir, (float) Mth.lerp(prog, 0.48, 0.78));
        }
        if (state.step >= state.duration) {
            this.endTurnaround(this.blade.canKeepFollowUp(owner) || this.blade.getAttackCooldown() <= 1);
        }
        return true;
    }

    void endTurnaround(boolean keepStrikePose) {
        this.turnaround = null;
        if (!keepStrikePose) {
            this.blade.clearStrikePose();
        }
    }

    private void finishPassThroughAndTurn(ServerLevel level, ServerPlayer owner, Vec3 exitDir) {
        AstralBladeTargeting targeting = this.blade.getTargeting();
        boolean keepFollowUp = this.blade.canKeepFollowUp(owner);
        LivingEntity guardAnchor = targeting.findGuardAnchor(level, owner);
        int cooldown = this.blade.getAttackCooldown();
        if (guardAnchor != null && this.blade.getCombatMode() != AstralBladeTargeting.CombatMode.GUARD) {
            this.blade.setCombatMode(AstralBladeTargeting.CombatMode.GUARD);
            this.blade.clearFollowUp();
            if (cooldown > 0
                    && this.blade.distanceToSqr(guardAnchor) <= AstralBladeTargeting.LOCAL_HOVER_RANGE * AstralBladeTargeting.LOCAL_HOVER_RANGE) {
                this.endPassThrough(true);
                this.beginTurnaround(owner, guardAnchor, exitDir, cooldown);
            } else {
                this.endPassThrough(cooldown <= 0);
            }
            return;
        }
        LivingEntity anchor = keepFollowUp ? this.blade.getFollowUp()
                : guardAnchor != null
                        && this.blade.distanceToSqr(guardAnchor) <= AstralBladeTargeting.LOCAL_HOVER_RANGE * AstralBladeTargeting.LOCAL_HOVER_RANGE
                ? guardAnchor : targeting.findLocalHoverTarget(level, owner);
        boolean keepPose = keepFollowUp || (anchor != null && cooldown > 0);
        this.endPassThrough(keepPose);
        if (cooldown <= 0) {
            return;
        }
        if (anchor != null) {
            this.beginTurnaround(owner, anchor, exitDir, cooldown);
            if (this.turnaround == null && !keepFollowUp) {
                this.blade.clearStrikePose();
            }
        }
    }

    private int countClearSegments(Vec3 anchorCenter, Turnaround arc) {
        int clear = 0;
        Vec3 prev = anchorCenter.add(arc.q0);
        for (int i = 1; i <= 4; i++) {
            Vec3 sample = anchorCenter.add(evalCubic(arc.q0, arc.q1, arc.q2, arc.q3, i / 4.0));
            if (this.blade.clearPath(prev, sample)) {
                clear++;
            }
            prev = sample;
        }
        return clear;
    }

    @Nullable
    private Turnaround buildTurnaround(ServerPlayer owner, LivingEntity anchor, Vec3 anchorCenter, Vec3 q0,
                                       Vec3 dir, Vec3 side, double arcScale, int duration,
                                       double swingRad, double distScale, double handleScale,
                                       double endElevation, double midLiftScale,
                                       boolean highLoop, boolean allowPhasing) {
        double bodyHalf = Math.min(PASS_THROUGH_MAX_BODY_HALF, anchor.getBbWidth() * 0.5);
        double launchDist = (bodyHalf + 1.85 + 1.15 * arcScale) * distScale;
        double lift = ((highLoop ? 1.15 : 0.30) + 0.55 * arcScale) * midLiftScale;
        double endY = highLoop
                ? lift * 0.95
                : endElevation * Math.max(0.65, Math.min(2.0, anchor.getBbHeight() * 0.55));
        double distToAnchor = q0.length();

        Vec3 q3;
        if (distToAnchor > bodyHalf + 4.5) {
            Vec3 approachDir = q0.scale(1.0 / distToAnchor);
            double maxCruise = duration * Math.min(0.85, this.blade.strikeSpeed() * 0.72);
            double endDist = Math.max(launchDist, distToAnchor - maxCruise * 0.75);
            double flank = Math.min(1.9, launchDist * (0.30 + 0.30 * Math.sin(swingRad)));
            q3 = approachDir.scale(endDist)
                    .add(side.scale(flank))
                    .add(0.0, endY, 0.0);
        } else {
            double backCos = Math.cos(swingRad);
            double sideSin = Math.sin(swingRad);
            Vec3 horizExit = new Vec3(dir.x, 0.0, dir.z);
            Vec3 flatDir = horizExit.lengthSqr() > 0.04 ? horizExit.normalize() : new Vec3(-side.z, 0.0, side.x);
            q3 = flatDir.scale(launchDist * backCos)
                    .add(side.scale(launchDist * (highLoop ? sideSin * 0.65 : sideSin)))
                    .add(0.0, endY, 0.0);
        }
        Vec3 q3Dir = q3.lengthSqr() > 1.0E-6 ? q3.normalize() : side;

        // Preserve G1 tangent continuity at both ends so entry and next strike have no kinks.
        double exitSpeed = Math.max(PASS_THROUGH_MIN_SPEED, this.flightVelocity.length());
        double handleOut = Mth.clamp(exitSpeed * duration / 3.0, 1.35, 3.60) * handleScale;
        double handleIn = Mth.clamp(this.blade.strikeSpeed() * duration / 3.0, 1.45, 3.75) * handleScale;

        double tetherLimit = this.blade.targetRange() + 3.5;
        Vec3 ownerPos = owner.position();
        q3 = clampRelativeToOwner(ownerPos, anchorCenter, q3, tetherLimit);
        q3Dir = q3.lengthSqr() > 1.0E-6 ? q3.normalize() : side;

        Vec3 q1 = scaleRayInsideTether(ownerPos, anchorCenter, q0, dir, handleOut, tetherLimit);
        Vec3 q2 = scaleRayInsideTether(ownerPos, anchorCenter, q3, q3Dir, handleIn, tetherLimit);

        if (!allowPhasing) {
            Vec3 prev = anchorCenter.add(q0);
            for (int i = 1; i <= 4; i++) {
                double prog = i / 4.0;
                Vec3 sample = anchorCenter.add(evalCubic(q0, q1, q2, q3, prog));
                if (!this.blade.clearPath(prev, sample)) {
                    return null;
                }
                prev = sample;
            }
        }
        return new Turnaround(anchor, anchorCenter, q0, q1, q2, q3, duration);
    }

    private ExitTrajectory computePassThroughExit(ServerPlayer owner, Vec3 impact, Vec3 strikeDir, double desiredDist) {
        double bestDist = desiredDist;
        double maxFromOwner = this.blade.targetRange() + 3.5;
        Vec3 end = impact.add(strikeDir.scale(bestDist));
        if (end.distanceToSqr(owner.position()) > maxFromOwner * maxFromOwner) {
            bestDist = clampDistanceWithinRadius(owner.position(), impact, strikeDir, bestDist, maxFromOwner);
            end = impact.add(strikeDir.scale(bestDist));
        }
        return new ExitTrajectory(strikeDir, end, bestDist);
    }

    private double clipPassThroughDistance(Vec3 origin, Vec3 dir, double maxDist) {
        if (this.blade.hasAttunement(BladeAttunement.LUCERNA)) {
            return maxDist;
        }
        Vec3 end = origin.add(dir.scale(maxDist));
        HitResult hit = this.blade.level().clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this.blade));
        if (hit.getType() == HitResult.Type.MISS) {
            return maxDist;
        }
        return Math.max(0.0, hit.getLocation().distanceTo(origin) - 0.22);
    }

    private static Vec3 scaleRayInsideTether(Vec3 ownerPos, Vec3 anchorCenter, Vec3 baseRel, Vec3 rayDir,
                                             double desiredLen, double maxDist) {
        Vec3 originWorld = anchorCenter.add(baseRel);
        double clampedLen = clampDistanceWithinRadius(ownerPos, originWorld, rayDir, desiredLen, maxDist);
        return baseRel.add(rayDir.scale(clampedLen));
    }

    private static Vec3 clampRelativeToOwner(Vec3 ownerPos, Vec3 anchorCenter, Vec3 relPoint, double maxDist) {
        Vec3 world = anchorCenter.add(relPoint);
        Vec3 fromOwner = world.subtract(ownerPos);
        double distSqr = fromOwner.lengthSqr();
        if (distSqr <= maxDist * maxDist || distSqr < 1.0E-6) {
            return relPoint;
        }
        return ownerPos.add(fromOwner.scale(maxDist / Math.sqrt(distSqr))).subtract(anchorCenter);
    }

    private static double clampDistanceWithinRadius(Vec3 center, Vec3 origin, Vec3 dir, double maxDist, double radius) {
        Vec3 rel = origin.subtract(center);
        double b = rel.dot(dir);
        double c = rel.lengthSqr() - radius * radius;
        if (c >= 0.0) {
            return b < 0.0 ? Math.min(maxDist, -b) : 0.0;
        }
        double disc = b * b - c;
        return Math.min(maxDist, Math.max(0.0, -b + Math.sqrt(Math.max(0.0, disc))));
    }

    private static Vec3 evalCubic(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double prog) {
        double inv = 1.0 - prog;
        double inv2 = inv * inv;
        double prog2 = prog * prog;
        return p0.scale(inv2 * inv)
                .add(p1.scale(3.0 * inv2 * prog))
                .add(p2.scale(3.0 * inv * prog2))
                .add(p3.scale(prog2 * prog));
    }

    private static Vec3 evalCubicDerivative(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double prog) {
        double inv = 1.0 - prog;
        return p1.subtract(p0).scale(3.0 * inv * inv)
                .add(p2.subtract(p1).scale(6.0 * inv * prog))
                .add(p3.subtract(p2).scale(3.0 * prog * prog));
    }

    private record ExitTrajectory(Vec3 direction, Vec3 end, double distance) {}

    private static class PassThrough {

        private final Vec3 impact;
        private Vec3 direction;
        private final double targetDistance;
        private final double clearBodyDistSqr;
        private double traveled;
        private double speed;
        private int ticks;

        private PassThrough(Vec3 impact, Vec3 direction, double targetDistance, double initialSpeed, double clearBodyDist) {
            this.impact = impact;
            this.direction = direction;
            this.targetDistance = targetDistance;
            this.speed = initialSpeed;
            this.clearBodyDistSqr = clearBodyDist * clearBodyDist;
        }

        private boolean clearedBody(Vec3 position) {
            return this.ticks >= 1 && position.distanceToSqr(this.impact) >= this.clearBodyDistSqr;
        }
    }

    private static class Turnaround {

        private final LivingEntity anchor;
        private Vec3 smoothedAnchor;
        private final boolean shortCoast;
        private final Vec3 q0;
        private final Vec3 q1;
        private final Vec3 q2;
        private final Vec3 q3;
        private final Vec3 coastDir;
        private double coastSpeed;
        private final int duration;
        private int step;

        private Turnaround(LivingEntity anchor, Vec3 initialAnchor, Vec3 q0, Vec3 q1, Vec3 q2, Vec3 q3, int duration) {
            this.anchor = anchor;
            this.smoothedAnchor = initialAnchor;
            this.shortCoast = false;
            this.q0 = q0;
            this.q1 = q1;
            this.q2 = q2;
            this.q3 = q3;
            this.coastDir = Vec3.ZERO;
            this.duration = duration;
        }

        private Turnaround(LivingEntity anchor, Vec3 coastDir, int duration, double coastSpeed) {
            this.anchor = anchor;
            this.smoothedAnchor = anchor.getBoundingBox().getCenter();
            this.shortCoast = true;
            this.q0 = Vec3.ZERO;
            this.q1 = Vec3.ZERO;
            this.q2 = Vec3.ZERO;
            this.q3 = Vec3.ZERO;
            this.coastDir = coastDir;
            this.coastSpeed = coastSpeed;
            this.duration = duration;
        }

        private static Turnaround shortCoast(LivingEntity anchor, Vec3 coastDir, int duration, double coastSpeed) {
            return new Turnaround(anchor, coastDir, duration, coastSpeed);
        }
    }
}
