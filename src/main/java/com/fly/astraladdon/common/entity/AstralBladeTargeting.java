package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.visual.BladeLucernaTargets;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

class AstralBladeTargeting {

    static final double LOCAL_HOVER_RANGE = 16.0;
    static final int GUARD_RECENT_HURT_TICKS = 70;

    private static final double RIFT_TRAVEL_EQUIV_DIST = AstralBladeSovereign.RIFT_BLINK_MIN_DIST + 4.0;
    private static final double DARK_OWNER_DISTANCE_WEIGHT = 0.15;
    private static final double LUCERNA_HIGHLIGHT_EXTRA_RANGE = 8.0;
    private static final double MAX_GUARD_RADIUS = 12.0;
    private static final double GUARD_RADIUS_RATIO = 0.40;
    private static final double URGENT_GUARD_RADIUS = 6.0;
    private static final double GUARD_INTERCEPT_DISTANCE = 8.0;
    private static final int URGENT_HURT_TICKS = 20;
    private static final double OWNER_DISTANCE_WEIGHT = 0.35;
    private static final double CROSSHAIR_BOX_INFLATE = 0.28;
    private static final double CROSSHAIR_FOCUS_SIN = 0.208;
    private static final double CROSSHAIR_FOCUS_MIN_DOT = 0.85;
    private static final double VIEW_CONE_INNER_DOT = 0.978;
    private static final double VIEW_CONE_OUTER_DOT = 0.574;
    private static final double VIEW_BEHIND_DOT = -0.174;
    private static final double CLOSE_BLADE_NO_PENALTY_DIST = 3.5;
    private static final int COMBAT_MEMORY_TICKS = 50;
    private static final double BYPASS_LATERAL_NEAR = 1.65;
    private static final double BYPASS_LATERAL_FAR = 2.65;
    private static final double BYPASS_UP_HEIGHT = 1.85;
    private static final double BYPASS_DIAG_SIDE = 1.55;
    private static final double BYPASS_DIAG_UP = 1.45;

    private final AstralBladeEntity blade;
    private final Map<UUID, Long> engagedMemory = new HashMap<>();
    private final Map<UUID, Boolean> senseCache = new HashMap<>();
    private long senseCacheTick = Long.MIN_VALUE;
    @Nullable
    private Boolean bladeConnectedCache;

    AstralBladeTargeting(AstralBladeEntity blade) {
        this.blade = blade;
    }

    static boolean isHostileTo(ServerPlayer owner, LivingEntity candidate) {
        if (candidate instanceof Player || !candidate.isAlive()
                || owner.isAlliedTo(candidate) || candidate.isAlliedTo(owner)) {
            return false;
        }
        if (candidate instanceof OwnableEntity ownable && owner.getUUID().equals(ownable.getOwnerUUID())) {
            return false;
        }
        boolean targetingOwner = candidate instanceof Mob mob && mob.getTarget() == owner;
        return candidate instanceof NeutralMob neutral
                ? targetingOwner || neutral.isAngryAt(owner)
                : targetingOwner || candidate instanceof Enemy;
    }

    void clearEngagedMemory() {
        this.engagedMemory.clear();
    }

    boolean canTarget(ServerPlayer owner, LivingEntity candidate) {
        return this.isHostileInRange(owner, candidate) && this.canSenseTarget(owner, candidate);
    }

    boolean canAssistTarget(ServerPlayer owner, LivingEntity candidate) {
        if (candidate instanceof Player || !candidate.isAlive()
                || owner.isAlliedTo(candidate) || candidate.isAlliedTo(owner)) {
            return false;
        }
        if (candidate instanceof OwnableEntity ownable && owner.getUUID().equals(ownable.getOwnerUUID())) {
            return false;
        }
        double range = this.blade.targetRange();
        return owner.distanceToSqr(candidate) <= range * range && this.canSenseTarget(owner, candidate);
    }

    boolean canSenseTarget(ServerPlayer owner, LivingEntity candidate) {
        if (this.blade.hasAttunement(BladeAttunement.LUCERNA)) {
            return true;
        }
        long now = this.blade.level().getGameTime();
        if (this.senseCacheTick != now) {
            this.senseCacheTick = now;
            this.senseCache.clear();
            this.bladeConnectedCache = null;
            if (!this.engagedMemory.isEmpty() && (now & 31L) == 0L) {
                this.engagedMemory.values().removeIf(expire -> expire < now);
            }
        }
        UUID id = candidate.getUUID();
        Boolean cached = this.senseCache.get(id);
        if (cached != null) {
            return cached;
        }
        Long expire = this.engagedMemory.get(id);
        boolean engaged = expire != null && expire >= now;
        boolean sensed = this.computeSensoryAccess(owner, candidate);
        if (sensed) {
            if (engaged) {
                this.engagedMemory.put(id, now + COMBAT_MEMORY_TICKS);
            }
            this.senseCache.put(id, Boolean.TRUE);
            return true;
        }
        this.senseCache.put(id, engaged);
        return engaged;
    }

    boolean isLucernaWallTarget(ServerPlayer owner, LivingEntity victim) {
        if (!this.blade.hasAttunement(BladeAttunement.LUCERNA)) {
            return false;
        }
        long now = this.blade.level().getGameTime();
        if (this.senseCacheTick != now) {
            this.senseCacheTick = now;
            this.senseCache.clear();
            this.bladeConnectedCache = null;
        }
        return !this.computeSensoryAccess(owner, victim);
    }

    boolean canReachFrom(Vec3 origin, LivingEntity candidate) {
        return this.hasMultiPointLos(origin, candidate) || this.hasOneHopBypass(origin, candidate);
    }

    boolean clearRay(Vec3 from, Vec3 to) {
        if (from.distanceToSqr(to) < 1.0E-4) {
            return true;
        }
        return this.blade.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this.blade)).getType() == HitResult.Type.MISS;
    }

    void rememberEngaged(LivingEntity candidate) {
        long now = this.blade.level().getGameTime();
        UUID id = candidate.getUUID();
        this.engagedMemory.put(id, now + COMBAT_MEMORY_TICKS);
        if (this.senseCacheTick == now) {
            this.senseCache.put(id, Boolean.TRUE);
        }
    }

    void rememberEngagedIfAbsent(LivingEntity candidate) {
        long now = this.blade.level().getGameTime();
        UUID id = candidate.getUUID();
        Long expire = this.engagedMemory.get(id);
        if (expire == null || expire < now) {
            this.engagedMemory.put(id, now + COMBAT_MEMORY_TICKS);
            if (this.senseCacheTick == now) {
                this.senseCache.put(id, Boolean.TRUE);
            }
        }
    }

    boolean canContinueTarget(ServerPlayer owner, LivingEntity candidate) {
        return this.blade.getCombatMode() == CombatMode.ASSIST
                ? this.canAssistTarget(owner, candidate)
                : this.canTarget(owner, candidate);
    }

    double guardRadius() {
        return Math.min(MAX_GUARD_RADIUS, this.blade.targetRange() * GUARD_RADIUS_RATIO);
    }

    @Nullable
    LivingEntity recentOwnerAttacker(ServerPlayer owner, int windowTicks) {
        LivingEntity attacker = owner.getLastHurtByMob();
        if (attacker == null || owner.tickCount - owner.getLastHurtByMobTimestamp() > windowTicks) return null;
        return this.canTarget(owner, attacker) ? attacker : null;
    }

    @Nullable
    LivingEntity findUrgentGuardTarget(ServerLevel level, ServerPlayer owner) {
        LivingEntity recent = this.recentOwnerAttacker(owner, URGENT_HURT_TICKS);
        double urgentRadius = Math.min(URGENT_GUARD_RADIUS, this.guardRadius());
        List<LivingEntity> close = level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(urgentRadius),
                candidate -> owner.distanceToSqr(candidate) <= urgentRadius * urgentRadius && this.canTarget(owner, candidate));
        if (recent != null && !close.contains(recent)) {
            close = new ArrayList<>(close);
            close.add(recent);
        }
        return close.isEmpty() ? null : this.pickBestGuard(owner, close, recent);
    }

    @Nullable
    TargetChoice selectNextTarget(ServerLevel level, ServerPlayer owner) {
        double range = this.blade.targetRange();
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(range),
                candidate -> this.canTarget(owner, candidate));

        // Tier 1: Guard close threats and recent owner attackers first.
        LivingEntity recentAttacker = this.recentOwnerAttacker(owner, GUARD_RECENT_HURT_TICKS);
        double guardRadiusSqr = Mth.square(this.guardRadius());
        List<LivingEntity> guardPool = new ArrayList<>();
        for (LivingEntity candidate : candidates) {
            if (candidate == recentAttacker || owner.distanceToSqr(candidate) <= guardRadiusSqr) {
                guardPool.add(candidate);
            }
        }
        if (recentAttacker != null && !guardPool.contains(recentAttacker)) {
            guardPool.add(recentAttacker);
        }
        if (!guardPool.isEmpty()) {
            LivingEntity guard = this.pickBestGuard(owner, guardPool, recentAttacker);
            if (guard != null) {
                boolean intercept = this.blade.distanceToSqr(guard) > GUARD_INTERCEPT_DISTANCE * GUARD_INTERCEPT_DISTANCE;
                return new TargetChoice(guard, CombatMode.GUARD, intercept);
            }
        }

        // Tier 2: Assist targets the owner personally damaged recently.
        LivingEntity assist = AstralBladeCombat.ownerAssistTarget(owner);
        if (assist != null && this.canAssistTarget(owner, assist)) {
            return new TargetChoice(assist, CombatMode.ASSIST, false);
        }

        // Tier 3: Sweep by blade distance, owner proximity, and owner crosshair focus.
        if (candidates.isEmpty()) return null;
        boolean canPhase = this.blade.hasAttunement(BladeAttunement.LUCERNA);
        Vec3 ownerEye = owner.getEyePosition();
        Vec3 ownerLook = owner.getLookAngle();
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            double score = this.sweepScore(owner, ownerEye, ownerLook, candidate);
            if (score >= bestScore) continue;
            if (!canPhase && !this.blade.clearPath(this.blade.position(), candidate.getBoundingBox().getCenter())) {
                score += 6.0;
                if (score >= bestScore) continue;
            }
            bestScore = score;
            best = candidate;
        }
        return best != null ? new TargetChoice(best, CombatMode.SWEEP, false) : null;
    }

    boolean canHoverToward(ServerPlayer owner, LivingEntity candidate) {
        boolean valid = candidate == AstralBladeCombat.ownerAssistTarget(owner)
                ? this.canAssistTarget(owner, candidate)
                : this.canTarget(owner, candidate);
        return valid && this.blade.distanceToSqr(candidate) <= LOCAL_HOVER_RANGE * LOCAL_HOVER_RANGE;
    }

    @Nullable
    LivingEntity findGuardAnchor(ServerLevel level, ServerPlayer owner) {
        LivingEntity recentAttacker = this.recentOwnerAttacker(owner, GUARD_RECENT_HURT_TICKS);
        double radius = this.guardRadius();
        double radiusSqr = radius * radius;
        List<LivingEntity> guardPool = level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(radius),
                candidate -> owner.distanceToSqr(candidate) <= radiusSqr && this.canTarget(owner, candidate));
        if (recentAttacker != null && !guardPool.contains(recentAttacker)) {
            guardPool = new ArrayList<>(guardPool);
            guardPool.add(recentAttacker);
        }
        return guardPool.isEmpty() ? null : this.pickBestGuard(owner, guardPool, recentAttacker);
    }

    @Nullable
    LivingEntity findNextAnchor(ServerLevel level, ServerPlayer owner) {
        // Keep Guard > Assist > Sweep consistent during cooldown turnarounds.
        LivingEntity guard = this.findGuardAnchor(level, owner);
        if (guard != null && this.blade.distanceToSqr(guard) <= LOCAL_HOVER_RANGE * LOCAL_HOVER_RANGE) {
            return guard;
        }
        return this.findLocalHoverTarget(level, owner);
    }

    boolean hasReadyLocalTarget(ServerLevel level, ServerPlayer owner) {
        return this.findNextAnchor(level, owner) != null;
    }

    @Nullable
    LivingEntity findLocalHoverTarget(ServerLevel level, ServerPlayer owner) {
        LivingEntity assist = AstralBladeCombat.ownerAssistTarget(owner);
        if (assist != null && this.canHoverToward(owner, assist)) return assist;
        double rangeSqr = LOCAL_HOVER_RANGE * LOCAL_HOVER_RANGE;
        List<LivingEntity> nearby = level.getEntitiesOfClass(LivingEntity.class,
                this.blade.getBoundingBox().inflate(LOCAL_HOVER_RANGE),
                candidate -> this.blade.distanceToSqr(candidate) <= rangeSqr && this.canTarget(owner, candidate));
        boolean canPhase = this.blade.hasAttunement(BladeAttunement.LUCERNA);
        Vec3 ownerEye = owner.getEyePosition();
        Vec3 ownerLook = owner.getLookAngle();
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity candidate : nearby) {
            double score = this.sweepScore(owner, ownerEye, ownerLook, candidate);
            if (score >= bestScore) continue;
            if (!canPhase && !this.blade.clearPath(this.blade.position(), candidate.getBoundingBox().getCenter())) {
                score += 6.0;
                if (score >= bestScore) continue;
            }
            bestScore = score;
            best = candidate;
        }
        return best;
    }

    boolean isHostileInRange(ServerPlayer owner, LivingEntity candidate) {
        double range = this.blade.targetRange();
        return owner.distanceToSqr(candidate) <= range * range && isHostileTo(owner, candidate);
    }

    void updateLucerna(ServerLevel level, ServerPlayer owner) {
        if (this.blade.tickCount % 8 == 0 && BladeLucernaTargets.canSend(owner)) {
            double effectiveRange = this.blade.targetRange();
            if (this.blade.isSovereign()) {
                effectiveRange = Math.max(effectiveRange,
                        AstralBladeBindings.get(level.getServer()).darkTwinStats(owner).targetRange());
            }
            double highlightRange = effectiveRange + LUCERNA_HIGHLIGHT_EXTRA_RANGE;
            double highlightRangeSqr = highlightRange * highlightRange;
            List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class,
                    owner.getBoundingBox().inflate(highlightRange),
                    candidate -> owner.distanceToSqr(candidate) <= highlightRangeSqr && isHostileTo(owner, candidate));
            int count = Math.min(targets.size(), 4096);
            List<Integer> ids = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                ids.add(targets.get(i).getId());
            }
            new BladeLucernaTargets(ids).sendEffect(owner);
        }
    }

    private boolean computeSensoryAccess(ServerPlayer owner, LivingEntity candidate) {
        Vec3 ownerEye = owner.getEyePosition();
        if (this.hasMultiPointLos(ownerEye, candidate)) {
            return true;
        }
        boolean bladeConnected = this.isBladeConnectedToOwner(owner);
        if (bladeConnected && this.hasMultiPointLos(this.blade.position(), candidate)) {
            return true;
        }
        if (this.hasOneHopBypass(ownerEye, candidate)) {
            return true;
        }
        return bladeConnected && this.hasOneHopBypass(this.blade.position(), candidate);
    }

    private boolean isBladeConnectedToOwner(ServerPlayer owner) {
        if (this.bladeConnectedCache != null) {
            return this.bladeConnectedCache;
        }
        Vec3 ownerEye = owner.getEyePosition();
        Vec3 bladePos = this.blade.position();
        boolean connected = this.clearRay(ownerEye, bladePos)
                || this.hasOneHopBypassToPoint(ownerEye, bladePos, bladePos);
        this.bladeConnectedCache = connected;
        return connected;
    }

    private boolean hasMultiPointLos(Vec3 origin, LivingEntity candidate) {
        Vec3 eye = candidate.getEyePosition();
        if (this.clearRay(origin, eye)) {
            return true;
        }
        AABB box = candidate.getBoundingBox();
        Vec3 center = box.getCenter();
        if (this.clearRay(origin, center)) {
            return true;
        }
        Vec3 low = new Vec3(center.x, Mth.lerp(0.25, box.minY, box.maxY), center.z);
        if (this.clearRay(origin, low)) {
            return true;
        }
        Vec3 toCenter = center.subtract(origin);
        Vec3 horiz = new Vec3(toCenter.x, 0.0, toCenter.z);
        if (horiz.lengthSqr() > 1.0E-4) {
            double sideOffset = Math.max(0.35, candidate.getBbWidth() * 0.45);
            Vec3 side = new Vec3(-horiz.z, 0.0, horiz.x).normalize().scale(sideOffset);
            if (this.clearRay(origin, center.add(side)) || this.clearRay(origin, center.subtract(side))) {
                return true;
            }
        }
        return false;
    }

    private boolean hasOneHopBypass(Vec3 origin, LivingEntity candidate) {
        return this.hasOneHopBypassToPoint(origin, candidate.getBoundingBox().getCenter(), candidate.getEyePosition());
    }

    private boolean hasOneHopBypassToPoint(Vec3 origin, Vec3 primaryTarget, Vec3 secondaryTarget) {
        HitResult hit = this.blade.level().clip(new ClipContext(origin, primaryTarget, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this.blade));
        if (hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        Vec3 toTarget = primaryTarget.subtract(origin);
        double totalDist = toTarget.length();
        if (totalDist < 0.25) {
            return true;
        }
        Vec3 rayDir = toTarget.scale(1.0 / totalDist);
        double hitDist = hit.getLocation().distanceTo(origin);
        double remaining = Math.max(0.0, totalDist - hitDist);
        // When standing flush against a trunk or corner, offset laterally from just in front of the obstacle;
        // otherwise anchor slightly past the hit plane so narrow obstacles clear on both legs.
        double anchorDist = hitDist < 0.85
                ? Math.max(0.0, hitDist - 0.15)
                : hitDist + Math.min(0.65, remaining * 0.5);
        Vec3 anchor = origin.add(rayDir.scale(anchorDist));

        Vec3 horiz = new Vec3(toTarget.x, 0.0, toTarget.z);
        Vec3 right = horiz.lengthSqr() > 1.0E-4
                ? new Vec3(-horiz.z, 0.0, horiz.x).normalize()
                : new Vec3(1.0, 0.0, 0.0);

        return this.isBypassWaypointClear(origin, anchor.add(right.scale(BYPASS_LATERAL_NEAR)), primaryTarget, secondaryTarget)
                || this.isBypassWaypointClear(origin, anchor.subtract(right.scale(BYPASS_LATERAL_NEAR)), primaryTarget, secondaryTarget)
                || this.isBypassWaypointClear(origin, anchor.add(0.0, BYPASS_UP_HEIGHT, 0.0), primaryTarget, secondaryTarget)
                || this.isBypassWaypointClear(origin, anchor.add(right.scale(BYPASS_LATERAL_FAR)), primaryTarget, secondaryTarget)
                || this.isBypassWaypointClear(origin, anchor.subtract(right.scale(BYPASS_LATERAL_FAR)), primaryTarget, secondaryTarget)
                || this.isBypassWaypointClear(origin, anchor.add(right.scale(BYPASS_DIAG_SIDE)).add(0.0, BYPASS_DIAG_UP, 0.0),
                        primaryTarget, secondaryTarget)
                || this.isBypassWaypointClear(origin, anchor.subtract(right.scale(BYPASS_DIAG_SIDE)).add(0.0, BYPASS_DIAG_UP, 0.0),
                        primaryTarget, secondaryTarget);
    }

    private boolean isBypassWaypointClear(Vec3 origin, Vec3 waypoint, Vec3 primaryTarget, Vec3 secondaryTarget) {
        if (!this.clearRay(origin, waypoint)) {
            return false;
        }
        return this.clearRay(waypoint, primaryTarget)
                || (!secondaryTarget.equals(primaryTarget) && this.clearRay(waypoint, secondaryTarget));
    }

    @Nullable
    private LivingEntity pickBestGuard(ServerPlayer owner, List<LivingEntity> pool, @Nullable LivingEntity recentAttacker) {
        boolean canPhase = this.blade.hasAttunement(BladeAttunement.LUCERNA);
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity candidate : pool) {
            double ownerDist = Math.sqrt(owner.distanceToSqr(candidate));
            double bladeDist = Math.sqrt(this.blade.distanceToSqr(candidate));
            double score = ownerDist + 0.12 * bladeDist;
            if (candidate == recentAttacker) {
                score *= 0.55;
            }
            if (candidate instanceof Creeper) {
                score *= 0.75;
            }
            if (!canPhase && !this.blade.clearPath(this.blade.position(), candidate.getBoundingBox().getCenter())) {
                score += 18.0;
            }
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private double sweepScore(ServerPlayer owner, Vec3 ownerEye, Vec3 ownerLook, LivingEntity candidate) {
        double bladeDist = Math.sqrt(this.blade.distanceToSqr(candidate));
        double ownerDist = Math.sqrt(owner.distanceToSqr(candidate));
        // Dark Twin rifts across distances > 6 blocks in constant time, so cap long-distance travel cost flat.
        double score = this.blade.isDarkTwin()
                ? (Math.min(bladeDist, RIFT_TRAVEL_EQUIV_DIST) + DARK_OWNER_DISTANCE_WEIGHT * ownerDist)
                : (bladeDist + OWNER_DISTANCE_WEIGHT * ownerDist);
        score *= this.viewPriorityFactor(ownerEye, ownerLook, candidate, bladeDist);
        if (candidate.getUUID().equals(this.blade.getLastStruckTargetId())) {
            score *= 0.65;
        }
        if (this.blade.isDarkTwin()) {
            AstralBladeBindings bindings = AstralBladeBindings.get(owner.serverLevel().getServer());
            AstralBladeEntity whiteSword = bindings.getActiveEntity(bindings.getBlade(owner.getUUID()));
            if (whiteSword != null && whiteSword.currentTargetId() == candidate.getId()) {
                score *= 1.45;
            }
        }
        float health = candidate.getHealth();
        if (health <= this.blade.stats().damage() || health / Math.max(1F, candidate.getMaxHealth()) < 0.30F) {
            score *= 0.78;
        }
        return score;
    }

    private double viewPriorityFactor(Vec3 ownerEye, Vec3 ownerLook, LivingEntity candidate, double bladeDist) {
        AABB box = candidate.getBoundingBox().inflate(CROSSHAIR_BOX_INFLATE);
        Vec3 toCenter = box.getCenter().subtract(ownerEye);
        double eyeDist = toCenter.length();
        if (eyeDist < 1.0E-4) return 0.50;

        double dot = ownerLook.dot(toCenter) / eyeDist;
        boolean inSight = dot > 0.0 && this.clearRay(ownerEye, candidate.getEyePosition());

        boolean directHit = dot > 0.5 && (box.contains(ownerEye)
                || box.clip(ownerEye, ownerEye.add(ownerLook.scale(eyeDist + 2.0))).isPresent());
        double sinEdge = 1.0;
        if (directHit) {
            sinEdge = 0.0;
        } else if (dot > CROSSHAIR_FOCUS_MIN_DOT) {
            double proj = Math.max(0.0, toCenter.dot(ownerLook));
            Vec3 rayPt = ownerEye.add(ownerLook.scale(proj));
            double cx = Mth.clamp(rayPt.x, box.minX, box.maxX);
            double cy = Mth.clamp(rayPt.y, box.minY, box.maxY);
            double cz = Mth.clamp(rayPt.z, box.minZ, box.maxZ);
            double distToBox = Math.sqrt(Mth.square(rayPt.x - cx) + Mth.square(rayPt.y - cy) + Mth.square(rayPt.z - cz));
            sinEdge = distToBox / Math.max(1.0, eyeDist);
        }

        double factor;
        if (directHit || (dot > CROSSHAIR_FOCUS_MIN_DOT && sinEdge <= CROSSHAIR_FOCUS_SIN)) {
            double progress = directHit ? 0.0 : Mth.clamp(sinEdge / CROSSHAIR_FOCUS_SIN, 0.0, 1.0);
            double ease = progress * progress;
            factor = inSight ? Mth.lerp(ease, 0.42, 0.62) : Mth.lerp(ease, 0.64, 0.78);
        } else if (dot >= VIEW_CONE_OUTER_DOT) {
            double progress = Mth.clamp((VIEW_CONE_INNER_DOT - dot) / (VIEW_CONE_INNER_DOT - VIEW_CONE_OUTER_DOT), 0.0, 1.0);
            factor = inSight ? Mth.lerp(progress, 0.64, 0.88) : Mth.lerp(progress, 0.80, 0.96);
        } else if (dot >= VIEW_BEHIND_DOT) {
            double progress = Mth.clamp((VIEW_CONE_OUTER_DOT - dot) / (VIEW_CONE_OUTER_DOT - VIEW_BEHIND_DOT), 0.0, 1.0);
            factor = Mth.lerp(progress, inSight ? 0.88 : 0.96, 1.04);
        } else {
            double progress = Mth.clamp((VIEW_BEHIND_DOT - dot) / (1.0 + VIEW_BEHIND_DOT), 0.0, 1.0);
            factor = Mth.lerp(progress, 1.04, 1.14);
        }

        if (bladeDist <= CLOSE_BLADE_NO_PENALTY_DIST) {
            factor = Math.min(factor, 1.0);
        }
        return factor;
    }

    enum CombatMode {
        GUARD,
        ASSIST,
        SWEEP
    }

    record TargetChoice(LivingEntity target, CombatMode mode, boolean guardIntercept) {}
}
