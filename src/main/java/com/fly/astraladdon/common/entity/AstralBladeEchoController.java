package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.attunement.BladeCombatStats;
import com.fly.astraladdon.common.lib.EntitiesAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.util.CooldownTracker;
import com.fly.astraladdon.common.visual.BladeVisualEffect;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

class AstralBladeEchoController {

    private static final int ECHO_LAUNCH_TICKS = 6;
    private static final int ECHO_HOVER_TICKS = 14;
    private static final int ECHO_HOVER_END = ECHO_LAUNCH_TICKS + ECHO_HOVER_TICKS;
    private static final int ECHO_AIM_TICKS = 5;
    private static final int ECHO_LIFETIME = ECHO_HOVER_END + ECHO_AIM_TICKS + 16;
    private static final double ECHO_LAUNCH_DISTANCE = 3.25;
    private static final double ECHO_HOVER_WAVE = 0.16;
    private static final float ECHO_HOVER_PITCH = -72F;
    private static final double ECHO_DASH_START = 1.05;
    private static final double ECHO_DASH_ACCELERATION = 0.40;
    private static final double[] ECHO_HOVER_SCALE = {1.0, 0.55};

    private static final CooldownTracker ECHO_SLASH_COOLDOWN = new CooldownTracker();
    private static final CooldownTracker ECHO_SHATTER_COOLDOWN = new CooldownTracker();

    private final AstralBladeEntity blade;
    @Nullable
    private EchoLaunch echoLaunch;
    private int echoAimTicks;
    private int echoDelay;
    @Nullable
    private EchoVolley volley;
    private int echoDashTicks;
    private long lastPelotrioSoundTick = CooldownTracker.UNSET;

    AstralBladeEchoController(AstralBladeEntity blade) {
        this.blade = blade;
    }

    static void clearSoundCooldowns() {
        ECHO_SLASH_COOLDOWN.clear();
        ECHO_SHATTER_COOLDOWN.clear();
    }

    boolean isValidActiveEcho(AstralBladeBindings bindings, UUID ownerId, UUID bladeId, boolean crowned) {
        if (this.echoLaunch == null || this.volley == null || !this.blade.hasAttunement(BladeAttunement.PELOTRIO)) {
            return false;
        }
        if (this.blade.isDarkTwin()) {
            AstralBladeEntity twin = bindings.getActiveDarkTwin(ownerId);
            return crowned && twin != null && twin.getUUID().equals(this.volley.bladeId);
        }
        return bladeId.equals(this.volley.bladeId);
    }

    double nextDashSpeed() {
        return Math.min(ECHO_DASH_START + this.echoDashTicks++ * ECHO_DASH_ACCELERATION,
                AstralBladeEntity.ECHO_DASH_MAX_SPEED);
    }

    boolean tryAcquireSlashSound(UUID ownerId, long now) {
        return ECHO_SLASH_COOLDOWN.tryAcquire(ownerId, now, 2);
    }

    void spawnEcho(ServerLevel level, ServerPlayer owner, LivingEntity victim, Vec3 origin) {
        if (this.blade.isEcho() || !this.blade.hasAttunement(BladeAttunement.PELOTRIO)) {
            return;
        }
        int count = BladeCombatStats.roll(this.blade.stats().echoes(), this.blade.getRandom());
        EchoVolley group = new EchoVolley(this.blade.getUUID());
        double start = Math.toRadians(this.blade.getYRot()) + Math.PI / 2;
        for (int i = 0; i < count; i++) {
            AstralBladeEntity echo = EntitiesAA.ASTRAL_BLADE.get().create(level);
            if (echo == null) continue;
            double angle = start + i * Math.TAU / count;
            Vec3 hover = this.findEchoHover(origin, new Vec3(Math.cos(angle), 0, Math.sin(angle)));
            echo.initializeEcho(owner, this.blade.isDarkTwin(), this.blade.isSovereign(), this.blade.visualAttunements(),
                    origin, hover, ECHO_HOVER_PITCH);
            AstralBladeEchoController echoCtrl = echo.getEchoController();
            echoCtrl.volley = group;
            echoCtrl.echoDelay = i * 2;
            echoCtrl.echoLaunch = new EchoLaunch(origin, hover, victim.getUUID());
            level.addFreshEntity(echo);
        }
        if (count > 0) {
            this.blade.sendTrailPulse(level, BladeAttunement.PELOTRIO);
            long now = level.getGameTime();
            if (CooldownTracker.ready(now, this.lastPelotrioSoundTick, 2)) {
                this.lastPelotrioSoundTick = now;
                SoundsAA.play(level, origin.x, origin.y, origin.z,
                        SoundsAA.ASTRAL_BLADE_PELOTRIO, SoundSource.PLAYERS,
                        0.66F, 0.95F + this.blade.getRandom().nextFloat() * 0.12F);
            }
        }
    }

    void tickEcho(ServerLevel level, ServerPlayer owner) {
        if (this.echoLaunch == null || this.blade.tickCount >= ECHO_LIFETIME + this.echoDelay) {
            this.blade.finishStrike();
            return;
        }
        if (this.blade.tickCount <= ECHO_LAUNCH_TICKS) {
            double progress = this.blade.tickCount / (double) ECHO_LAUNCH_TICKS;
            Vec3 next = this.echoLaunch.origin().lerp(this.echoLaunch.hover(), 1 - (1 - progress) * (1 - progress));
            if (this.blade.clearPath(this.blade.position(), next)) {
                this.blade.setPos(next);
            }
            if (this.blade.tickCount == ECHO_LAUNCH_TICKS) {
                this.echoLaunch = new EchoLaunch(this.echoLaunch.origin(), this.blade.position(), this.echoLaunch.source());
            }
            return;
        }
        if (this.blade.tickCount <= ECHO_HOVER_END + this.echoDelay) {
            this.bobEcho();
            this.blade.setYRot(this.blade.getYRot() + 10F);
            if (this.blade.tickCount == ECHO_HOVER_END + this.echoDelay) {
                this.acquireEchoTarget(level, owner);
            }
            return;
        }
        LivingEntity target = this.blade.getTarget();
        if (target == null || !this.canEchoTarget(owner, target)) {
            if (this.echoDashTicks == 0) {
                this.acquireEchoTarget(level, owner);
            } else {
                this.blade.finishStrike();
            }
        } else if (this.echoAimTicks > 0) {
            this.bobEcho();
            this.blade.getKinematics().turnToward(target.getBoundingBox().getCenter().subtract(this.blade.position()),
                    1F / this.echoAimTicks);
            this.echoAimTicks--;
        } else {
            this.blade.strike(level, owner, target);
        }
    }

    void finishEcho(@Nullable UUID ownerId) {
        if (this.blade.level() instanceof ServerLevel level) {
            BladeVisualEffect.send(level, BladeVisualEffect.Kind.ECHO_SHATTER,
                    this.blade.getBoundingBox().getCenter(), this.blade.getId(),
                    this.blade.isStriking() ? this.blade.getId() : -1);
            UUID soundKey = ownerId != null ? ownerId : this.blade.getUUID();
            if (ECHO_SHATTER_COOLDOWN.tryAcquire(soundKey, level.getGameTime(), 3)) {
                SoundsAA.play(level, this.blade.getX(), this.blade.getY(), this.blade.getZ(),
                        SoundsAA.ASTRAL_BLADE_ECHO_SHATTER, SoundSource.PLAYERS,
                        0.42F, 1.04F + this.blade.getRandom().nextFloat() * 0.20F);
            }
        }
        this.blade.discard();
    }

    private Vec3 findEchoHover(Vec3 origin, Vec3 forward) {
        Vec3 side = new Vec3(-forward.z, 0, forward.x);
        for (double scale : ECHO_HOVER_SCALE) {
            double distance = ECHO_LAUNCH_DISTANCE * scale;
            for (int i = 0; i < 4; i++) {
                Vec3 dir = switch (i) {
                    case 0 -> forward;
                    case 1 -> side;
                    case 2 -> side.reverse();
                    default -> forward.reverse();
                };
                Vec3 candidate = origin.add(dir.scale(distance)).add(0, 1.3, 0);
                if (this.blade.clearPath(origin, candidate)) {
                    return candidate;
                }
            }
        }
        Vec3 above = origin.add(0, 1.0, 0);
        return this.blade.clearPath(origin, above) ? above : origin;
    }

    private void acquireEchoTarget(ServerLevel level, ServerPlayer owner) {
        if (this.echoLaunch == null || this.volley == null) {
            this.blade.finishStrike();
            return;
        }
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class,
                this.blade.getBoundingBox().inflate(this.blade.stats().echoTargetRange()),
                candidate -> this.canEchoTarget(owner, candidate));
        LivingEntity best = null;
        int bestAssigned = Integer.MAX_VALUE;
        boolean bestIsSource = true;
        double bestDist = Double.MAX_VALUE;
        UUID sourceId = this.echoLaunch.source();
        for (LivingEntity candidate : candidates) {
            int assigned = this.volley.assigned.getOrDefault(candidate.getUUID(), 0);
            if (assigned > bestAssigned) continue;
            boolean isSource = candidate.getUUID().equals(sourceId);
            if (assigned == bestAssigned && isSource && !bestIsSource) continue;
            double dist = this.blade.distanceToSqr(candidate);
            if (assigned < bestAssigned || (!isSource && bestIsSource) || dist < bestDist) {
                best = candidate;
                bestAssigned = assigned;
                bestIsSource = isSource;
                bestDist = dist;
            }
        }
        this.blade.setTarget(best);
        if (best == null) {
            this.blade.finishStrike();
        } else {
            this.volley.assigned.merge(best.getUUID(), 1, Integer::sum);
            this.echoAimTicks = ECHO_AIM_TICKS;
        }
    }

    private void bobEcho() {
        if (this.echoLaunch == null) return;
        double phase = (this.blade.tickCount - ECHO_LAUNCH_TICKS) * 0.36;
        Vec3 hover = this.echoLaunch.hover();
        Vec3 next = new Vec3(this.blade.position().x, hover.y + Math.sin(phase) * ECHO_HOVER_WAVE, this.blade.position().z);
        if (this.blade.clearPath(this.blade.position(), next)) {
            this.blade.setPos(next);
        }
    }

    private boolean canEchoTarget(ServerPlayer owner, LivingEntity candidate) {
        return this.blade.getTargeting().isHostileInRange(owner, candidate)
                && this.blade.position().distanceToSqr(candidate.getBoundingBox().getCenter())
                        <= Mth.square(this.blade.stats().echoTargetRange())
                && this.blade.clearPath(this.blade.position(), candidate.getBoundingBox().getCenter());
    }

    private record EchoLaunch(Vec3 origin, Vec3 hover, UUID source) {}

    private static class EchoVolley {

        private final UUID bladeId;
        private final Map<UUID, Integer> assigned = new HashMap<>();

        private EchoVolley(UUID bladeId) {
            this.bladeId = bladeId;
        }
    }
}
