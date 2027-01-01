package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.event.handler.AstralBladeHandler;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.visual.BladeVisualEffect;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

class AstralBladeSovereign {

    static final double RIFT_BLINK_MIN_DIST = 6.0;

    private static final int AERIAL_CLEAVE_COOLDOWN_TICKS = 80;
    private static final int AERIAL_CLEAVE_MIN_COOLDOWN_TICKS = 44;
    private static final double AERIAL_CLEAVE_HEIGHT = 5.5;
    private static final int AERIAL_CLEAVE_ASCEND_TICKS = 2;
    private static final int AERIAL_CLEAVE_CHARGE_TICKS = 5;
    private static final int AERIAL_CLEAVE_SLAM_TICKS = 2;
    private static final float AERIAL_CLEAVE_RADIUS = 6.0F;
    private static final double AERIAL_CLEAVE_PULL_RADIUS = AERIAL_CLEAVE_RADIUS + 5.0;
    private static final double RIFT_ORBIT_RETURN_DIST = 5.5;
    private static final int RIFT_FLY_IN_TICKS = 6;
    private static final int RIFT_VOID_TICKS = 6;
    private static final int RIFT_EMERGE_TICKS = 4;

    private final AstralBladeEntity blade;
    private long lastRiftSoundTick = -100000L;
    private long lastAerialCleaveTick = -100000L;
    @Nullable
    private AerialCleave aerialCleave;
    @Nullable
    private RiftTransition riftTransition;

    AstralBladeSovereign(AstralBladeEntity blade) {
        this.blade = blade;
    }

    boolean isCleaving() {
        return this.aerialCleave != null;
    }

    void clearAerialCleave() {
        this.aerialCleave = null;
    }

    boolean hasRiftTransition() {
        return this.riftTransition != null;
    }

    boolean isVanishing() {
        return this.riftTransition != null && this.riftTransition.kind == RiftKind.VANISH;
    }

    void recordRiftSoundTick(long tick) {
        this.lastRiftSoundTick = tick;
    }

    void startEmerge(@Nullable LivingEntity initialTarget, Vec3 spawnPos, Vec3 dir) {
        this.riftTransition = RiftTransition.emerge(initialTarget, spawnPos, dir);
    }

    void startVanish(ServerLevel level) {
        Vec3 look = this.blade.getLookAngle();
        Vec3 dir = look.lengthSqr() > 1.0E-4 ? look.normalize() : new Vec3(0, 0, 1);
        Vec3 portalPos = this.blade.position().add(dir.scale(0.95));
        this.riftTransition = RiftTransition.vanish(this.blade.position(), portalPos, dir);
        this.blade.setVoidHidden(false);
        this.blade.setStrikePose(-1);
        BladeVisualEffect.send(level, BladeVisualEffect.Kind.RIFT_VANISH, portalPos, this.blade.getId(), this.blade.getId());
        SoundsAA.play(level, portalPos.x, portalPos.y, portalPos.z,
                SoundsAA.ASTRAL_BLADE_RIFT, SoundSource.PLAYERS,
                0.56F, 0.82F + this.blade.getRandom().nextFloat() * 0.10F);
    }

    void redirectTravelToOrbit() {
        if (this.riftTransition != null && this.riftTransition.kind == RiftKind.TRAVEL) {
            this.riftTransition.targetEntity = null;
        }
    }

    void clearRift() {
        if (this.riftTransition != null) {
            this.riftTransition = null;
            this.blade.setVoidHidden(false);
        }
    }

    void clearNonVanishRift() {
        if (this.riftTransition != null && this.riftTransition.kind != RiftKind.VANISH) {
            this.riftTransition = null;
            this.blade.setVoidHidden(false);
        }
    }

    boolean isAerialCleaveReady(ServerLevel level) {
        return !this.blade.isEcho() && !this.blade.isDarkTwin() && this.blade.isSovereign()
                && this.aerialCleave == null
                && level.getGameTime() - this.lastAerialCleaveTick >= this.aerialCleaveCooldownTicks();
    }

    @Nullable
    LivingEntity selectAerialCleaveAnchor(ServerLevel level, ServerPlayer owner, @Nullable LivingEntity preferred) {
        AstralBladeTargeting targeting = this.blade.getTargeting();
        double range = this.blade.targetRange();
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(range),
                candidate -> targeting.canTarget(owner, candidate));
        if (preferred != null && preferred.isAlive() && !candidates.contains(preferred)
                && targeting.canContinueTarget(owner, preferred)) {
            candidates = new ArrayList<>(candidates);
            candidates.add(preferred);
        }
        if (candidates.isEmpty()) return null;
        if (candidates.size() == 1) return candidates.getFirst();

        double directR2 = Mth.square(AERIAL_CLEAVE_RADIUS);
        double pullR2 = Mth.square(AERIAL_CLEAVE_PULL_RADIUS);
        double guardR2 = Mth.square(targeting.guardRadius());
        LivingEntity best = candidates.getFirst();
        double bestScore = Double.NEGATIVE_INFINITY;
        for (LivingEntity candidate : candidates) {
            Vec3 center = candidate.position();
            int directCount = 0;
            int pullCount = 0;
            for (LivingEntity other : candidates) {
                double distSqr = other.position().distanceToSqr(center);
                if (distSqr <= directR2) {
                    directCount++;
                } else if (distSqr <= pullR2) {
                    pullCount++;
                }
            }
            // Prioritize the densest enemy cluster, weighting direct cleave hits highest.
            double score = directCount * 3.0 + pullCount * 1.2;
            if (candidate == preferred) {
                score += 0.8;
            }
            if (owner.distanceToSqr(candidate) <= guardR2) {
                score += 0.5;
            }
            score -= Math.sqrt(this.blade.distanceToSqr(candidate)) * 0.02;
            if (score > bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    void beginAerialCleave(ServerLevel level, LivingEntity anchor) {
        this.lastAerialCleaveTick = level.getGameTime();
        this.blade.prepareForAerialCleave(anchor.getId());
        Vec3 ground = anchor.position();
        this.aerialCleave = new AerialCleave(anchor, this.blade.position(), ground);
    }

    void tickAerialCleave(ServerLevel level, ServerPlayer owner) {
        AerialCleave state = this.aerialCleave;
        if (state == null) return;
        AstralBladeTargeting targeting = this.blade.getTargeting();
        AstralBladeKinematics kinematics = this.blade.getKinematics();
        if (state.anchor != null && state.anchor.isAlive() && state.anchor.level() == level
                && owner.distanceToSqr(state.anchor) <= Mth.square(this.blade.targetRange() + 6.0)) {
            state.targetGround = state.anchor.position();
        }
        Vec3 apex = state.targetGround.add(0.0, AERIAL_CLEAVE_HEIGHT, 0.0);
        state.ticks++;
        int chargeEnd = AERIAL_CLEAVE_ASCEND_TICKS + AERIAL_CLEAVE_CHARGE_TICKS;
        int slamEnd = chargeEnd + AERIAL_CLEAVE_SLAM_TICKS;

        if (state.ticks <= AERIAL_CLEAVE_ASCEND_TICKS) {
            double prog = state.ticks / (double) AERIAL_CLEAVE_ASCEND_TICKS;
            double inv = 1.0 - prog;
            double ease = 1.0 - inv * inv * inv;
            Vec3 next = state.startPos.lerp(apex, ease);
            kinematics.setFlightVelocity(next.subtract(this.blade.position()));
            this.blade.setPos(next);
            kinematics.turnToward(state.targetGround.subtract(next), 0.75F);
            if (state.ticks == AERIAL_CLEAVE_ASCEND_TICKS) {
                BladeVisualEffect.sendRadius(level, BladeVisualEffect.Kind.AERIAL_CLEAVE_CHARGE,
                        apex, state.anchor != null ? state.anchor.getId() : -1, this.blade.getId(), AERIAL_CLEAVE_RADIUS);
            }
            return;
        }

        if (state.ticks <= chargeEnd) {
            double chargeProg = (state.ticks - AERIAL_CLEAVE_ASCEND_TICKS) / (double) AERIAL_CLEAVE_CHARGE_TICKS;
            Vec3 poised = apex.add(0.0, 0.35 * Math.sin(chargeProg * Math.PI * 0.5), 0.0);
            kinematics.setFlightVelocity(poised.subtract(this.blade.position()));
            this.blade.setPos(poised);
            this.blade.setXRot(Mth.lerp(0.65F, this.blade.getXRot(), 89.0F));
            this.blade.setYRot((this.blade.getYRot() + 28.0F) % 360.0F);
            this.pullEnemiesTowardCleave(level, owner, state);
            return;
        }

        double slamProg = (state.ticks - chargeEnd) / (double) AERIAL_CLEAVE_SLAM_TICKS;
        double slamEase = slamProg * slamProg;
        Vec3 slamEndPos = state.targetGround.add(0.0, 0.55, 0.0);
        Vec3 next = apex.lerp(slamEndPos, slamEase);
        kinematics.setFlightVelocity(next.subtract(this.blade.position()));
        this.blade.setPos(next);
        this.blade.setXRot(89.0F);

        if (state.ticks >= slamEnd) {
            Vec3 impact = state.targetGround.add(0.0, 0.35, 0.0);
            BladeVisualEffect.sendRadius(level, BladeVisualEffect.Kind.AERIAL_CLEAVE_IMPACT,
                    impact, -1, this.blade.getId(), AERIAL_CLEAVE_RADIUS);
            SoundsAA.play(level, impact.x, impact.y, impact.z,
                    SoundsAA.ASTRAL_BLADE_CLEAVE, SoundSource.PLAYERS,
                    0.96F, 0.94F + this.blade.getRandom().nextFloat() * 0.12F);
            double radiusSqr = Mth.square(AERIAL_CLEAVE_RADIUS);
            List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class,
                    new AABB(impact, impact).inflate(AERIAL_CLEAVE_RADIUS),
                    entity -> entity.isAlive() && entity.getBoundingBox().getCenter().distanceToSqr(impact) <= radiusSqr
                            && (AstralBladeTargeting.isHostileTo(owner, entity)
                                    || (entity == state.anchor && targeting.canContinueTarget(owner, entity))));
            for (LivingEntity victim : victims) {
                if (AstralBladeCombat.hit(this.blade, owner, victim, ModConfigAA.sovereignCleaveDamageMultiplier())) {
                    targeting.rememberEngagedIfAbsent(victim);
                }
            }
            this.aerialCleave = null;
            this.lastAerialCleaveTick = level.getGameTime();
            this.blade.finishAerialCleaveCooldown();
        }
    }

    boolean maybeBeginRiftToTarget(ServerLevel level, ServerPlayer owner, LivingEntity victim) {
        if (!this.blade.isDarkTwin() || this.riftTransition != null) return false;
        double distSqr = this.blade.position().distanceToSqr(victim.getBoundingBox().getCenter());
        if (distSqr <= RIFT_BLINK_MIN_DIST * RIFT_BLINK_MIN_DIST) return false;
        Vec3 arrival = this.computeRiftArrivalPos(victim);
        this.beginRiftTravel(level, victim, arrival);
        return true;
    }

    void moveOrRiftToOrbit(ServerLevel level, Vec3 orbitDestination) {
        double distSqr = this.blade.position().distanceToSqr(orbitDestination);
        if (this.riftTransition == null && distSqr > RIFT_ORBIT_RETURN_DIST * RIFT_ORBIT_RETURN_DIST) {
            this.beginRiftTravel(level, null, orbitDestination);
            return;
        }
        this.blade.getKinematics().moveReturnToOrbit(orbitDestination, AstralBladeKinematics.RETURN_SPEED);
    }

    void tickRiftTransition(ServerLevel level, ServerPlayer owner) {
        RiftTransition state = this.riftTransition;
        if (state == null) return;
        AstralBladeKinematics kinematics = this.blade.getKinematics();
        AstralBladeTargeting targeting = this.blade.getTargeting();
        state.ticks++;

        switch (state.kind) {
            case VANISH -> {
                if (state.ticks <= 5) {
                    double prog = state.ticks / 5.0;
                    Vec3 next = state.startPos.lerp(state.departRiftPos, prog * prog);
                    kinematics.setFlightVelocity(next.subtract(this.blade.position()));
                    this.blade.setPos(next);
                    kinematics.face(state.exitDir);
                } else {
                    this.blade.setVoidHidden(true);
                    this.blade.setStrikingFlag(false);
                    this.blade.discard();
                }
            }
            case EMERGE -> {
                int openWait = 5;
                if (state.ticks <= openWait) {
                    this.blade.setVoidHidden(true);
                    this.blade.setStrikingFlag(false);
                    return;
                }
                if (state.ticks == openWait + 1) {
                    this.blade.setVoidHidden(false);
                    if (state.targetEntity != null && state.targetEntity.isAlive()
                            && targeting.canContinueTarget(owner, state.targetEntity)) {
                        this.blade.setTarget(state.targetEntity);
                        state.exitDir = state.targetEntity.getBoundingBox().getCenter().subtract(state.arrivalRiftPos);
                        if (state.exitDir.lengthSqr() > 1.0E-4) {
                            state.exitDir = state.exitDir.normalize();
                        }
                        this.blade.setStrikePose(state.targetEntity.getId());
                    }
                    kinematics.face(state.exitDir);
                }
                int emergeStep = state.ticks - openWait;
                Vec3 endPos = state.arrivalRiftPos.add(state.exitDir.scale(0.85));
                double prog = Mth.clamp(emergeStep / (double) RIFT_EMERGE_TICKS, 0.0, 1.0);
                Vec3 next = state.arrivalRiftPos.lerp(endPos, 1.0 - (1.0 - prog) * (1.0 - prog));
                kinematics.setFlightVelocity(next.subtract(this.blade.position()));
                this.blade.setPos(next);
                kinematics.face(state.exitDir);
                if (emergeStep >= RIFT_EMERGE_TICKS) {
                    this.riftTransition = null;
                }
            }
            case TRAVEL -> {
                int voidEnd = RIFT_FLY_IN_TICKS + RIFT_VOID_TICKS;
                int totalEnd = voidEnd + RIFT_EMERGE_TICKS;
                if (state.ticks <= RIFT_FLY_IN_TICKS) {
                    double prog = state.ticks / (double) RIFT_FLY_IN_TICKS;
                    double ease = prog * prog;
                    Vec3 next = state.startPos.lerp(state.departRiftPos, ease);
                    kinematics.setFlightVelocity(next.subtract(this.blade.position()));
                    this.blade.setPos(next);
                    kinematics.turnToward(state.departRiftPos.subtract(state.startPos), 0.75F);
                    if (state.ticks == RIFT_FLY_IN_TICKS) {
                        this.blade.setVoidHidden(true);
                        this.blade.setStrikingFlag(false);
                        kinematics.setFlightVelocity(Vec3.ZERO);
                    }
                    return;
                }
                if (state.ticks <= voidEnd) {
                    this.blade.setVoidHidden(true);
                    this.blade.setStrikingFlag(false);
                    if (state.ticks == RIFT_FLY_IN_TICKS + 2) {
                        boolean ownerRecalling = AstralBladeHandler.isRecallHeld(owner);
                        LivingEntity live = ownerRecalling ? null : state.targetEntity;
                        if (!ownerRecalling && (live == null || !live.isAlive() || !targeting.canContinueTarget(owner, live))) {
                            AstralBladeTargeting.TargetChoice fallback = targeting.selectNextTarget(level, owner);
                            live = fallback != null ? fallback.target() : null;
                            state.targetEntity = live;
                        } else if (ownerRecalling) {
                            state.targetEntity = null;
                        }
                        if (live != null) {
                            state.arrivalRiftPos = this.computeRiftArrivalPos(live);
                            Vec3 aim = live.getBoundingBox().getCenter().subtract(state.arrivalRiftPos);
                            state.exitDir = aim.lengthSqr() > 1.0E-4 ? aim.normalize() : new Vec3(0, 0, 1);
                        } else {
                            state.arrivalRiftPos = kinematics.orbitPosition(owner);
                            Vec3 look = owner.getLookAngle();
                            state.exitDir = look.lengthSqr() > 1.0E-4 ? look.normalize() : new Vec3(0, 0, 1);
                        }
                        BladeVisualEffect.send(level, BladeVisualEffect.Kind.RIFT_ARRIVE,
                                state.arrivalRiftPos, this.blade.getId(), this.blade.getId());
                        long now = level.getGameTime();
                        if (now - this.lastRiftSoundTick >= 3) {
                            this.lastRiftSoundTick = now;
                            SoundsAA.play(level, state.arrivalRiftPos.x, state.arrivalRiftPos.y, state.arrivalRiftPos.z,
                                    SoundsAA.ASTRAL_BLADE_RIFT, SoundSource.PLAYERS,
                                    0.60F, 1.04F + this.blade.getRandom().nextFloat() * 0.14F);
                        }
                    }
                    return;
                }
                if (state.ticks == voidEnd + 1) {
                    this.blade.setPos(state.arrivalRiftPos);
                    kinematics.face(state.exitDir);
                    this.blade.setOldPosAndRot();
                    this.blade.hasImpulse = true;
                    this.blade.setVoidHidden(false);
                    if (state.targetEntity != null && state.targetEntity.isAlive()
                            && targeting.canContinueTarget(owner, state.targetEntity)) {
                        this.blade.setTarget(state.targetEntity);
                        this.blade.resetStrikeTicks();
                        this.blade.setStrikePose(state.targetEntity.getId());
                    } else {
                        this.blade.setTarget(null);
                        this.blade.clearStrikePose();
                    }
                }
                int emergeStep = state.ticks - voidEnd;
                Vec3 endPos = state.arrivalRiftPos.add(state.exitDir.scale(0.90));
                double prog = Mth.clamp(emergeStep / (double) RIFT_EMERGE_TICKS, 0.0, 1.0);
                Vec3 next = state.arrivalRiftPos.lerp(endPos, 1.0 - (1.0 - prog) * (1.0 - prog));
                kinematics.setFlightVelocity(next.subtract(this.blade.position()));
                this.blade.setPos(next);
                kinematics.face(state.exitDir);
                if (state.ticks >= totalEnd) {
                    this.riftTransition = null;
                }
            }
        }
    }

    Vec3 computeRiftArrivalPos(LivingEntity victim) {
        Vec3 center = victim.getBoundingBox().getCenter();
        RandomSource rand = this.blade.getRandom();
        double baseAngle = rand.nextDouble() * Math.TAU;
        double radius = Math.max(1.85, victim.getBbWidth() * 0.5 + 1.55);
        for (int attempt = 0; attempt < 6; attempt++) {
            double angle = baseAngle + attempt * (Math.TAU / 6.0);
            Vec3 candidate = center.add(Math.cos(angle) * radius, 0.45 + rand.nextDouble() * 0.45, Math.sin(angle) * radius);
            if (this.blade.clearPath(candidate, center)) {
                return candidate;
            }
        }
        Vec3 above = center.add(0.0, Math.max(1.3, victim.getBbHeight() * 0.75 + 0.6), 0.0);
        return this.blade.clearPath(above, center) ? above : center.add(0.0, 0.8, 0.0);
    }

    private int aerialCleaveCooldownTicks() {
        if (this.blade.stats() == null) return AERIAL_CLEAVE_COOLDOWN_TICKS;
        double extraVicio = Math.max(0.0, this.blade.stats().strength(BladeAttunement.VICIO) - 1.0);
        double reduction = extraVicio / (extraVicio + 1.2);
        return Math.max(AERIAL_CLEAVE_MIN_COOLDOWN_TICKS,
                (int) Math.round(Mth.lerp(reduction, AERIAL_CLEAVE_COOLDOWN_TICKS, AERIAL_CLEAVE_MIN_COOLDOWN_TICKS)));
    }

    private void pullEnemiesTowardCleave(ServerLevel level, ServerPlayer owner, AerialCleave state) {
        Vec3 center = state.targetGround;
        double pullR2 = Mth.square(AERIAL_CLEAVE_PULL_RADIUS);
        AstralBladeTargeting targeting = this.blade.getTargeting();
        List<LivingEntity> nearby = level.getEntitiesOfClass(LivingEntity.class,
                new AABB(center, center).inflate(AERIAL_CLEAVE_PULL_RADIUS, 7.0, AERIAL_CLEAVE_PULL_RADIUS),
                entity -> entity.isAlive() && !(entity instanceof Player) && !(entity instanceof EnderDragon) && !entity.isPassenger()
                        && entity.position().distanceToSqr(center) <= pullR2
                        && (AstralBladeTargeting.isHostileTo(owner, entity)
                                || (entity == state.anchor && targeting.canContinueTarget(owner, entity))));
        for (LivingEntity mob : nearby) {
            Vec3 toCenter = center.subtract(mob.position());
            Vec3 horiz = new Vec3(toCenter.x, 0.0, toCenter.z);
            double horizDist = horiz.length();
            if (horizDist <= 1.25) {
                Vec3 vel = mob.getDeltaMovement();
                mob.setDeltaMovement(vel.x * 0.65, vel.y, vel.z * 0.65);
                mob.hurtMarked = true;
                continue;
            }
            double kbRes = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE) != null
                    ? Mth.clamp(mob.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0)
                    : 0.0;
            double resist = 1.0 - 0.45 * kbRes;
            double pullSpeed = Mth.clamp(0.24 + (horizDist - 1.25) * 0.055, 0.24, 0.72) * resist;
            Vec3 dir = horiz.scale(1.0 / horizDist);
            Vec3 vel = mob.getDeltaMovement();
            double vx = Mth.lerp(0.62, vel.x, dir.x * pullSpeed);
            double vz = Mth.lerp(0.62, vel.z, dir.z * pullSpeed);
            double vy = mob.onGround()
                    ? Math.max(vel.y, 0.11 * resist)
                    : Mth.lerp(0.25, vel.y, Mth.clamp(toCenter.y * 0.18, -0.35, 0.22));
            mob.setDeltaMovement(vx, vy, vz);
            mob.hurtMarked = true;
        }
    }

    private void beginRiftTravel(ServerLevel level, @Nullable LivingEntity targetEntity, Vec3 initialArrival) {
        this.blade.prepareForRiftTravel();
        Vec3 start = this.blade.position();
        Vec3 toDest = initialArrival.subtract(start);
        Vec3 dir = toDest.lengthSqr() > 1.0E-4 ? toDest.normalize() : new Vec3(0, 0, 1);
        Vec3 departRift = start.add(dir.scale(1.05));
        this.riftTransition = RiftTransition.travel(targetEntity, start, departRift, initialArrival);
        this.blade.setVoidHidden(false);
        this.blade.setStrikingFlag(true);
        this.blade.getKinematics().face(dir);
        BladeVisualEffect.send(level, BladeVisualEffect.Kind.RIFT_DEPART, departRift, this.blade.getId(), this.blade.getId());
        long now = level.getGameTime();
        if (now - this.lastRiftSoundTick >= 4) {
            this.lastRiftSoundTick = now;
            SoundsAA.play(level, departRift.x, departRift.y, departRift.z,
                    SoundsAA.ASTRAL_BLADE_RIFT, SoundSource.PLAYERS,
                    0.56F, 0.90F + this.blade.getRandom().nextFloat() * 0.12F);
        }
    }

    private static class AerialCleave {

        @Nullable
        private final LivingEntity anchor;
        private final Vec3 startPos;
        private Vec3 targetGround;
        private int ticks;

        private AerialCleave(@Nullable LivingEntity anchor, Vec3 startPos, Vec3 targetGround) {
            this.anchor = anchor;
            this.startPos = startPos;
            this.targetGround = targetGround;
        }
    }

    private enum RiftKind {
        TRAVEL,
        EMERGE,
        VANISH
    }

    private static class RiftTransition {

        private final RiftKind kind;
        @Nullable
        private LivingEntity targetEntity;
        private final Vec3 startPos;
        private final Vec3 departRiftPos;
        private Vec3 arrivalRiftPos;
        private Vec3 exitDir;
        private int ticks;

        private RiftTransition(RiftKind kind, @Nullable LivingEntity targetEntity,
                               Vec3 startPos, Vec3 departRiftPos, Vec3 arrivalRiftPos, Vec3 exitDir) {
            this.kind = kind;
            this.targetEntity = targetEntity;
            this.startPos = startPos;
            this.departRiftPos = departRiftPos;
            this.arrivalRiftPos = arrivalRiftPos;
            this.exitDir = exitDir;
        }

        private static RiftTransition travel(@Nullable LivingEntity target, Vec3 start, Vec3 departRift, Vec3 arrivalRift) {
            Vec3 delta = arrivalRift.subtract(start);
            return new RiftTransition(RiftKind.TRAVEL, target, start, departRift, arrivalRift,
                    delta.lengthSqr() > 1.0E-4 ? delta.normalize() : new Vec3(0, 0, 1));
        }

        private static RiftTransition emerge(@Nullable LivingEntity target, Vec3 arrivalRift, Vec3 exitDir) {
            return new RiftTransition(RiftKind.EMERGE, target, arrivalRift, arrivalRift, arrivalRift, exitDir);
        }

        private static RiftTransition vanish(Vec3 start, Vec3 portalPos, Vec3 dir) {
            return new RiftTransition(RiftKind.VANISH, null, start, portalPos, portalPos, dir);
        }
    }
}
