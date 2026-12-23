package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.attunement.BladeCombatStats;
import com.fly.astraladdon.common.event.handler.AstralBladeHandler;
import com.fly.astraladdon.common.lib.EntitiesAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.recipe.attunement.BladeAttunementRecipe;
import com.fly.astraladdon.common.visual.BladeLucernaTargets;
import com.fly.astraladdon.common.visual.BladeVisualEffect;
import hellfirepvp.astralsorcery.common.tile.TileAttunementAltar;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class AstralBladeEntity extends Entity {

    private static final EntityDataAccessor<Boolean> STRIKING =
            SynchedEntityData.defineId(AstralBladeEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> RECALLED =
            SynchedEntityData.defineId(AstralBladeEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> ECHO =
            SynchedEntityData.defineId(AstralBladeEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> VISUAL_ATTUNEMENTS =
            SynchedEntityData.defineId(AstralBladeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> VISUAL_OWNER =
            SynchedEntityData.defineId(AstralBladeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> VISUAL_TARGET =
            SynchedEntityData.defineId(AstralBladeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<BlockPos>> ATTUNEMENT_ALTAR =
            SynchedEntityData.defineId(AstralBladeEntity.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private static final byte WARD_FLASH = 80;
    private static final byte LEECH_FLASH = 81;
    private static final byte BOTH_FLASHES = 82;
    private static final double ORBIT_RADIUS = 2.0;
    private static final double ORBIT_SPEED = 0.075;
    private static final double RETURN_SPEED = 0.55;
    private static final double GUARD_RETURN_SPEED_MULTIPLIER = 1.65;
    private static final double RECALL_SPEED = 0.8;
    private static final double RECALL_DISTANCE = 1.35;
    private static final double LUCERNA_HIGHLIGHT_EXTRA_RANGE = 8.0;
    private static final double STRIKE_SPEED = 1.0;
    private static final double GUARD_STRIKE_SPEED_MULTIPLIER = 1.50;
    private static final double MAX_GUARD_RADIUS = 12.0;
    private static final double GUARD_RADIUS_RATIO = 0.40;
    private static final double URGENT_GUARD_RADIUS = 6.0;
    private static final double GUARD_INTERCEPT_DISTANCE = 8.0;
    private static final int GUARD_RECENT_HURT_TICKS = 70;
    private static final int URGENT_HURT_TICKS = 20;
    private static final double OWNER_DISTANCE_WEIGHT = 0.35;
    private static final double LOCAL_HOVER_RANGE = 14.0;
    private static final double CROSSHAIR_BOX_INFLATE = 0.28;
    private static final double CROSSHAIR_FOCUS_SIN = 0.208; // ~12 degrees from hitbox edge
    private static final double CROSSHAIR_FOCUS_MIN_DOT = 0.85;
    private static final double VIEW_CONE_INNER_DOT = 0.978; // ~12 degrees
    private static final double VIEW_CONE_OUTER_DOT = 0.574; // ~55 degrees
    private static final double VIEW_BEHIND_DOT = -0.174; // ~100 degrees
    private static final double CLOSE_BLADE_NO_PENALTY_DIST = 3.5;
    private static final int MAX_STRIKE_TICKS = 30;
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
    public static final double ECHO_DASH_MAX_SPEED = 1.85;

    private UUID ownerId;
    @Nullable
    private LivingEntity target;
    private CombatMode combatMode = CombatMode.SWEEP;
    private boolean guardIntercept;
    @Nullable
    private UUID lastStruckTargetId;
    @Nullable
    private LivingEntity hoverNextTarget;
    private int strikeTicks;
    private int attackCooldown;
    private double cooldownRemainder;
    private int idleScanDelay;
    @Nullable
    private LivingEntity followUp;
    private Vec3 pullback = Vec3.ZERO;
    private int pullbackDuration;
    private BladeCombatStats stats;
    @Nullable
    private PierceChain pierceChain;
    @Nullable
    private EchoLaunch echoLaunch;
    private int echoAimTicks;
    private int echoDelay;
    private EchoVolley volley;
    private int echoDashTicks;
    private int lerpSteps;
    private Vec3 lerpPosition = Vec3.ZERO;
    private float lerpYaw;
    private float lerpPitch;
    private long wardFlash = -100;
    private long leechFlash = -100;
    private long lastLucernaSoundTick = Long.MIN_VALUE;

    public AstralBladeEntity(EntityType<? extends AstralBladeEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        // Client ticks apply network interpolation even when the blade flies offscreen or through a wall.
        noCulling = level.isClientSide();
    }

    public void initialize(ServerPlayer owner, UUID bladeId) {
        ownerId = owner.getUUID();
        entityData.set(VISUAL_OWNER, owner.getId());
        setUUID(bladeId);
        setPos(orbitPosition(owner));
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            if (lerpSteps > 0) {
                lerpPositionAndRotationStep(lerpSteps--, lerpPosition.x, lerpPosition.y, lerpPosition.z, lerpYaw, lerpPitch);
            }
            return;
        }

        ServerPlayer owner = ownerId == null ? null : level.getServer().getPlayerList().getPlayer(ownerId);
        if (owner == null || owner.serverLevel() != level || !owner.isAlive() || owner.isSpectator()
                || !AstralBladeHandler.canUse(owner)) {
            discard();
            return;
        }
        AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
        UUID bladeId = bindings.getBlade(ownerId);
        if (bladeId == null || bindings.getStowedItem(ownerId) != null
                || (!isEcho() && !bladeId.equals(getUUID()))) {
            discard();
            return;
        }
        stats = bindings.combatStats(owner);
        entityData.set(VISUAL_ATTUNEMENTS, stats.mask());

        if (isEcho()) {
            if (echoLaunch == null || !bladeId.equals(volley.bladeId) || !hasAttunement(BladeAttunement.PELOTRIO)) {
                discard();
            } else {
                tickEcho(level, owner);
            }
            return;
        }

        if (isAttuning()) {
            if (activeAttunement() != null) return;
            stopAttunement();
        }

        if (hasAttunement(BladeAttunement.LUCERNA)) {
            updateLucerna(level, owner);
        }

        if (returnToOwnerIfTooFar(owner)) return;

        boolean recalled = AstralBladeHandler.isRecallHeld(owner);
        entityData.set(RECALLED, recalled);
        Vec3 destination = recalled ? recallPosition(owner) : orbitPosition(owner);
        double targetRange = targetRange();

        if (recalled) {
            if (target != null || followUp != null) {
                finishStrike();
            }
            setYRot(owner.getYRot());
            setXRot(owner.getXRot());
            moveToward(destination, RECALL_SPEED);
            return;
        }

        if (!Double.isFinite(stats.cooldown()) || stats.damage() <= 0 || !AstralBladeCombat.canAffordStrike(owner)) {
            if (target != null || followUp != null) finishStrike();
            moveToward(destination, RETURN_SPEED);
            return;
        }

        if (target != null) {
            if (++strikeTicks > Math.max(MAX_STRIKE_TICKS, targetRange + 8) || !canContinueTarget(owner, target)
                    || (pierceChain != null && (!hasAttunement(BladeAttunement.BOOTES)
                        || !isWithinPierceRange(pierceChain.lastImpact, target)))) {
                finishStrike();
            } else {
                if (combatMode != CombatMode.GUARD && pierceChain == null) {
                    LivingEntity urgent = findUrgentGuardTarget(level, owner);
                    if (urgent != null && urgent != target) {
                        target = urgent;
                        combatMode = CombatMode.GUARD;
                        guardIntercept = true;
                        strikeTicks = 0;
                        followUp = null;
                        hoverNextTarget = null;
                    }
                }
                strike(level, owner, target);
                return;
            }
        }

        // Only throttle empty scans. A ready blade can strike again without snapping back to orbit first.
        if (attackCooldown > 0) attackCooldown--;
        if (idleScanDelay > 0) idleScanDelay--;
        if (followUp != null) {
            boolean interruptedByGuard = combatMode != CombatMode.GUARD && findUrgentGuardTarget(level, owner) != null;
            if (interruptedByGuard || stats.cooldown() > 10 || !canContinueTarget(owner, followUp)
                    || !clearPath(position(), followUp.getBoundingBox().getCenter())) {
                followUp = null;
                entityData.set(STRIKING, false);
            } else if (attackCooldown > 0) {
                // Keep the tip on the foe between fast hits. Ease backwards instead of flipping into orbit pose.
                Vec3 aim = followUp.getBoundingBox().getCenter();
                double t = 1 - attackCooldown / (double) pullbackDuration;
                Vec3 retreat = aim.add(pullback.scale(t * (2 - t)));
                if (clearPath(position(), retreat)) moveToward(retreat, RETURN_SPEED);
                turnToward(aim.subtract(position()), 0.45F);
                return;
            } else {
                target = followUp;
                followUp = null;
                strike(level, owner, target);
                return;
            }
        }
        if (attackCooldown == 0 && idleScanDelay == 0) {
            hoverNextTarget = null;
            TargetChoice choice = selectNextTarget(level, owner);
            if (choice != null) {
                target = choice.target();
                combatMode = choice.mode();
                guardIntercept = choice.guardIntercept();
                strike(level, owner, target);
                return;
            }
            idleScanDelay = 5;
        }
        if (attackCooldown > 0) {
            if (hasGuardThreat(level, owner)) {
                hoverNextTarget = null;
                moveToward(destination, RETURN_SPEED * GUARD_RETURN_SPEED_MULTIPLIER);
                return;
            }
            if (hoverNextTarget != null && !canHoverToward(owner, hoverNextTarget)) {
                hoverNextTarget = null;
            }
            if (hoverNextTarget == null && (attackCooldown == 1 || tickCount % 3 == 0)) {
                hoverNextTarget = findLocalHoverTarget(level, owner);
            }
            if (hoverNextTarget != null) {
                // Stay poised near the current cluster instead of flying back toward the owner mid-cooldown.
                Vec3 aim = hoverNextTarget.getBoundingBox().getCenter();
                Vec3 toAim = aim.subtract(position());
                double dist = toAim.length();
                if (dist > 1.0E-4 && dist < 1.8) {
                    Vec3 standoff = aim.subtract(toAim.scale(2.2 / dist));
                    if (clearPath(position(), standoff)) moveToward(standoff, RETURN_SPEED * 0.55);
                }
                turnToward(toAim, 0.35F);
                return;
            }
        }
        moveToward(destination, RETURN_SPEED);
    }

    public boolean returnToOwnerIfTooFar(ServerPlayer owner) {
        double returnRange = (stats == null ? BladeCombatStats.BASE_TARGET_RANGE : targetRange()) + 4;
        if (isAttuning() || distanceToSqr(owner) <= returnRange * returnRange) return false;

        boolean recalled = AstralBladeHandler.isRecallHeld(owner);
        finishStrike();
        entityData.set(RECALLED, recalled);
        setPos(recalled ? recallPosition(owner) : orbitPosition(owner));
        return true;
    }

    private Vec3 orbitPosition(ServerPlayer owner) {
        Vec3 desired = orbitPoint(owner, 0);
        return hasAttunement(BladeAttunement.LUCERNA) ? desired : limitToOpenSpace(owner, desired);
    }

    public static Vec3 orbitPoint(Player owner, double phaseOffset) {
        double phase = owner.level().getGameTime() * ORBIT_SPEED + phaseOffset;
        return owner.position().add(Math.cos(phase) * ORBIT_RADIUS,
                owner.getBbHeight() + 0.75 + Math.sin(phase * 2.0) * 0.14,
                Math.sin(phase) * ORBIT_RADIUS);
    }

    private Vec3 recallPosition(ServerPlayer owner) {
        return limitToOpenSpace(owner, owner.getEyePosition().add(owner.getLookAngle().scale(RECALL_DISTANCE)));
    }

    private Vec3 limitToOpenSpace(ServerPlayer owner, Vec3 desired) {
        Vec3 eye = owner.getEyePosition();
        HitResult obstruction = level().clip(new ClipContext(eye, desired, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, owner));
        if (obstruction.getType() == HitResult.Type.MISS) {
            return desired;
        }
        Vec3 openSpace = obstruction.getLocation().subtract(eye);
        return eye.add(openSpace.normalize().scale(Math.max(0.0, openSpace.length() - 0.16)));
    }

    private boolean canTarget(ServerPlayer owner, LivingEntity candidate) {
        return isHostileInRange(owner, candidate)
                && (hasAttunement(BladeAttunement.LUCERNA) || owner.hasLineOfSight(candidate));
    }

    private boolean canAssistTarget(ServerPlayer owner, LivingEntity candidate) {
        if (candidate instanceof Player || !candidate.isAlive()
                || owner.isAlliedTo(candidate) || candidate.isAlliedTo(owner)) {
            return false;
        }
        if (candidate instanceof OwnableEntity ownable && owner.getUUID().equals(ownable.getOwnerUUID())) {
            return false;
        }
        double range = targetRange();
        return owner.distanceToSqr(candidate) <= range * range
                && (hasAttunement(BladeAttunement.LUCERNA) || owner.hasLineOfSight(candidate));
    }

    private boolean canContinueTarget(ServerPlayer owner, LivingEntity candidate) {
        return combatMode == CombatMode.ASSIST ? canAssistTarget(owner, candidate) : canTarget(owner, candidate);
    }

    private double guardRadius() {
        return Math.min(MAX_GUARD_RADIUS, targetRange() * GUARD_RADIUS_RATIO);
    }

    @Nullable
    private LivingEntity recentOwnerAttacker(ServerPlayer owner, int windowTicks) {
        LivingEntity attacker = owner.getLastHurtByMob();
        if (attacker == null || owner.tickCount - owner.getLastHurtByMobTimestamp() > windowTicks) return null;
        return canTarget(owner, attacker) ? attacker : null;
    }

    @Nullable
    private LivingEntity findUrgentGuardTarget(ServerLevel level, ServerPlayer owner) {
        LivingEntity recent = recentOwnerAttacker(owner, URGENT_HURT_TICKS);
        double urgentRadius = Math.min(URGENT_GUARD_RADIUS, guardRadius());
        var close = level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(urgentRadius),
                candidate -> owner.distanceToSqr(candidate) <= urgentRadius * urgentRadius && canTarget(owner, candidate));
        if (recent != null && !close.contains(recent)) {
            close = new ArrayList<>(close);
            close.add(recent);
        }
        return close.isEmpty() ? null : pickBestGuard(owner, close, recent);
    }

    private boolean hasGuardThreat(ServerLevel level, ServerPlayer owner) {
        if (recentOwnerAttacker(owner, GUARD_RECENT_HURT_TICKS) != null) return true;
        double radius = guardRadius();
        double radiusSqr = radius * radius;
        var nearby = level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(radius),
                candidate -> owner.distanceToSqr(candidate) <= radiusSqr && canTarget(owner, candidate));
        return !nearby.isEmpty();
    }

    @Nullable
    private TargetChoice selectNextTarget(ServerLevel level, ServerPlayer owner) {
        double range = targetRange();
        var candidates = level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(range),
                candidate -> canTarget(owner, candidate));

        // Tier 1: Guard — protect owner from close threats or recent attackers first.
        LivingEntity recentAttacker = recentOwnerAttacker(owner, GUARD_RECENT_HURT_TICKS);
        double guardRadiusSqr = Mth.square(guardRadius());
        var guardPool = new ArrayList<LivingEntity>();
        for (var candidate : candidates) {
            if (candidate == recentAttacker || owner.distanceToSqr(candidate) <= guardRadiusSqr) {
                guardPool.add(candidate);
            }
        }
        if (recentAttacker != null && !guardPool.contains(recentAttacker)) {
            guardPool.add(recentAttacker);
        }
        if (!guardPool.isEmpty()) {
            LivingEntity guard = pickBestGuard(owner, guardPool, recentAttacker);
            if (guard != null) {
                boolean intercept = distanceToSqr(guard) > GUARD_INTERCEPT_DISTANCE * GUARD_INTERCEPT_DISTANCE;
                return new TargetChoice(guard, CombatMode.GUARD, intercept);
            }
        }

        // Tier 2: Assist — focus the target the owner personally attacked recently.
        LivingEntity assist = AstralBladeCombat.ownerAssistTarget(owner);
        if (assist != null && canAssistTarget(owner, assist)) {
            if (hasAttunement(BladeAttunement.LUCERNA)
                    || clearPath(position(), assist.getBoundingBox().getCenter())
                    || distanceToSqr(owner) <= 16.0) {
                return new TargetChoice(assist, CombatMode.ASSIST, false);
            }
        }

        // Tier 3: Sweep — balance blade travel distance, owner proximity, and owner view/crosshair focus.
        if (candidates.isEmpty()) return null;
        boolean canPhase = hasAttunement(BladeAttunement.LUCERNA);
        Vec3 ownerEye = owner.getEyePosition();
        Vec3 ownerLook = owner.getLookAngle();
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (var candidate : candidates) {
            if (!canPhase && !clearPath(position(), candidate.getBoundingBox().getCenter())) continue;
            double score = sweepScore(owner, ownerEye, ownerLook, canPhase, candidate);
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best != null ? new TargetChoice(best, CombatMode.SWEEP, false) : null;
    }

    @Nullable
    private LivingEntity pickBestGuard(ServerPlayer owner, List<LivingEntity> pool, @Nullable LivingEntity recentAttacker) {
        boolean canPhase = hasAttunement(BladeAttunement.LUCERNA);
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (var candidate : pool) {
            double ownerDist = Math.sqrt(owner.distanceToSqr(candidate));
            double bladeDist = Math.sqrt(distanceToSqr(candidate));
            double score = ownerDist + 0.12 * bladeDist;
            if (candidate == recentAttacker) score *= 0.55;
            if (candidate instanceof Creeper) score *= 0.75;
            if (!canPhase && !clearPath(position(), candidate.getBoundingBox().getCenter())) score += 18.0;
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private double sweepScore(ServerPlayer owner, Vec3 ownerEye, Vec3 ownerLook, boolean canPhase, LivingEntity candidate) {
        double bladeDist = Math.sqrt(distanceToSqr(candidate));
        double ownerDist = Math.sqrt(owner.distanceToSqr(candidate));
        double score = bladeDist + OWNER_DISTANCE_WEIGHT * ownerDist;
        score *= viewPriorityFactor(owner, ownerEye, ownerLook, canPhase, candidate, bladeDist);
        if (candidate.getUUID().equals(lastStruckTargetId)) score *= 0.65;
        float health = candidate.getHealth();
        if (health <= stats.damage() || health / Math.max(1F, candidate.getMaxHealth()) < 0.30F) {
            score *= 0.78;
        }
        return score;
    }

    private double viewPriorityFactor(ServerPlayer owner, Vec3 ownerEye, Vec3 ownerLook,
                                      boolean canPhase, LivingEntity candidate, double bladeDist) {
        AABB box = candidate.getBoundingBox().inflate(CROSSHAIR_BOX_INFLATE);
        Vec3 toCenter = box.getCenter().subtract(ownerEye);
        double eyeDist = toCenter.length();
        if (eyeDist < 1.0E-4) return 0.50;

        double dot = ownerLook.dot(toCenter) / eyeDist;
        boolean inSight = !canPhase || (dot > 0.0 && owner.hasLineOfSight(candidate));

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
            double t = directHit ? 0.0 : Mth.clamp(sinEdge / CROSSHAIR_FOCUS_SIN, 0.0, 1.0);
            double ease = t * t;
            factor = inSight ? Mth.lerp(ease, 0.42, 0.62) : Mth.lerp(ease, 0.64, 0.78);
        } else if (dot >= VIEW_CONE_OUTER_DOT) {
            double t = Mth.clamp((VIEW_CONE_INNER_DOT - dot) / (VIEW_CONE_INNER_DOT - VIEW_CONE_OUTER_DOT), 0.0, 1.0);
            factor = inSight ? Mth.lerp(t, 0.64, 0.88) : Mth.lerp(t, 0.80, 0.96);
        } else if (dot >= VIEW_BEHIND_DOT) {
            double t = Mth.clamp((VIEW_CONE_OUTER_DOT - dot) / (VIEW_CONE_OUTER_DOT - VIEW_BEHIND_DOT), 0.0, 1.0);
            factor = Mth.lerp(t, inSight ? 0.88 : 0.96, 1.04);
        } else {
            double t = Mth.clamp((VIEW_BEHIND_DOT - dot) / (1.0 + VIEW_BEHIND_DOT), 0.0, 1.0);
            factor = Mth.lerp(t, 1.04, 1.14);
        }

        // Never penalize a target right next to the blade tip so local cleanup stays crisp.
        if (bladeDist <= CLOSE_BLADE_NO_PENALTY_DIST) {
            factor = Math.min(factor, 1.0);
        }
        return factor;
    }

    private boolean canHoverToward(ServerPlayer owner, LivingEntity candidate) {
        boolean valid = candidate == AstralBladeCombat.ownerAssistTarget(owner)
                ? canAssistTarget(owner, candidate)
                : canTarget(owner, candidate);
        return valid && distanceToSqr(candidate) <= LOCAL_HOVER_RANGE * LOCAL_HOVER_RANGE
                && clearPath(position(), candidate.getBoundingBox().getCenter());
    }

    @Nullable
    private LivingEntity findLocalHoverTarget(ServerLevel level, ServerPlayer owner) {
        LivingEntity assist = AstralBladeCombat.ownerAssistTarget(owner);
        if (assist != null && canHoverToward(owner, assist)) return assist;
        double rangeSqr = LOCAL_HOVER_RANGE * LOCAL_HOVER_RANGE;
        var nearby = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(LOCAL_HOVER_RANGE),
                candidate -> distanceToSqr(candidate) <= rangeSqr && canTarget(owner, candidate)
                        && clearPath(position(), candidate.getBoundingBox().getCenter()));
        boolean canPhase = hasAttunement(BladeAttunement.LUCERNA);
        Vec3 ownerEye = owner.getEyePosition();
        Vec3 ownerLook = owner.getLookAngle();
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (var candidate : nearby) {
            double score = sweepScore(owner, ownerEye, ownerLook, canPhase, candidate);
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private boolean isHostileInRange(ServerPlayer owner, LivingEntity candidate) {
        double range = targetRange();
        return owner.distanceToSqr(candidate) <= range * range && isHostileTo(owner, candidate);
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
        boolean hostile = candidate instanceof NeutralMob neutral
                ? targetingOwner || neutral.isAngryAt(owner)
                : targetingOwner || candidate instanceof Enemy;
        return hostile;
    }

    private void updateLucerna(ServerLevel level, ServerPlayer owner) {
        if (tickCount % 8 == 0 && BladeLucernaTargets.canSend(owner)) {
            double highlightRange = targetRange() + LUCERNA_HIGHLIGHT_EXTRA_RANGE;
            double highlightRangeSqr = highlightRange * highlightRange;
            var targets = level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(highlightRange),
                    candidate -> owner.distanceToSqr(candidate) <= highlightRangeSqr && isHostileTo(owner, candidate));
            int count = Math.min(targets.size(), 4096);
            var ids = new ArrayList<Integer>(count);
            for (int i = 0; i < count; i++) {
                ids.add(targets.get(i).getId());
            }
            new BladeLucernaTargets(ids).sendEffect(owner);
        }
    }

    private double strikeSpeed() {
        // Most of Vicio's gain comes from cooldown. Ease into faster dashes without speeding up orbit or recall.
        double k = stats.strength(BladeAttunement.VICIO);
        double speed = STRIKE_SPEED * (1 + 0.9 * k / (2 + k));
        return guardIntercept ? speed * GUARD_STRIKE_SPEED_MULTIPLIER : speed;
    }

    private void strike(ServerLevel level, ServerPlayer owner, LivingEntity victim) {
        Vec3 aim = victim.getBoundingBox().getCenter();
        Vec3 offset = aim.subtract(position());
        Vec3 direction = offset.normalize();
        face(direction);
        entityData.set(STRIKING, true);
        if (!isEcho() && hasAttunement(BladeAttunement.LUCERNA)) {
            entityData.set(VISUAL_TARGET, victim.getId());
        }

        double speed = isEcho()
                ? Math.min(ECHO_DASH_START + echoDashTicks++ * ECHO_DASH_ACCELERATION, ECHO_DASH_MAX_SPEED)
                : strikeSpeed();
        Vec3 next = position().add(direction.scale(Math.min(offset.length(), speed)));
        if (!clearPath(position(), next)) {
            finishStrike();
            return;
        }
        if (pierceChain != null && pierceChain.linkPending) {
            BladeVisualEffect.send(level, BladeVisualEffect.Kind.BOOTES_LINK, position(), victim.getId(), getId());
            float chainPitch = Math.min(1.55F, 0.96F + pierceChain.targetsHit.size() * 0.09F);
            SoundsAA.play(level, getX(), getY(), getZ(),
                    SoundsAA.ASTRAL_BLADE_BOOTES, SoundSource.PLAYERS, 0.70F, chainPitch);
            pierceChain.linkPending = false;
            pierceChain.outlinedTarget = victim.getId();
        }
        setPos(next);
        if (offset.lengthSqr() <= speed * speed) {
            clearChainOutline();
            if (AstralBladeCombat.hit(this, owner, victim)) {
                if (!isEcho()) {
                    lastStruckTargetId = victim.isAlive() ? victim.getUUID() : null;
                    if (hasAttunement(BladeAttunement.LUCERNA) && BladeLucernaTargets.canSend(owner)) {
                        new BladeVisualEffect(BladeVisualEffect.Kind.LUCERNA_HIT, victim.getId(), aim).sendEffect(owner);
                        long now = level.getGameTime();
                        if (now - lastLucernaSoundTick >= 12) {
                            lastLucernaSoundTick = now;
                            SoundsAA.playPersonal(owner, SoundsAA.ASTRAL_BLADE_LUCERNA, SoundSource.PLAYERS,
                                    0.46F, 0.96F + random.nextFloat() * 0.12F);
                        }
                    }
                    SoundsAA.play(level, aim.x, aim.y, aim.z,
                            SoundsAA.ASTRAL_BLADE_SLASH, SoundSource.PLAYERS,
                            0.64F, 0.94F + random.nextFloat() * 0.14F);
                    level.sendParticles(ParticleTypes.END_ROD, aim.x, aim.y, aim.z, 3, 0.15, 0.20, 0.15, 0.012);
                } else {
                    SoundsAA.play(level, aim.x, aim.y, aim.z,
                            SoundsAA.ASTRAL_BLADE_SLASH, SoundSource.PLAYERS,
                            0.36F, 1.22F + random.nextFloat() * 0.14F);
                }
                spawnEcho(level, owner, victim);
                if (!isEcho() && hasAttunement(BladeAttunement.BOOTES) && continuePiercing(level, owner, victim, aim)) {
                    return;
                }
                if (!isEcho() && victim.isAlive() && stats.cooldown() <= 10
                        && (pierceChain == null || pierceChain.targetsHit.size() == 1)) {
                    CombatMode preservedMode = combatMode;
                    finishStrike();
                    combatMode = preservedMode;
                    followUp = victim;
                    pullbackDuration = attackCooldown;
                    pullback = direction.reverse().scale(Math.min(strikeSpeed(), 0.36 * attackCooldown));
                    entityData.set(STRIKING, true);
                    return;
                }
            }
            finishStrike();
        }
    }

    private boolean continuePiercing(ServerLevel level, ServerPlayer owner, LivingEntity struck, Vec3 impact) {
        if (pierceChain == null) {
            pierceChain = new PierceChain(BladeCombatStats.roll(stats.targets(), random));
        }
        PierceChain chain = pierceChain;
        chain.targetsHit.add(struck.getUUID());
        chain.lastImpact = impact;
        if (chain.targetsHit.size() >= chain.limit) {
            return false;
        }

        AABB search = new AABB(impact, impact).inflate(stats.linkRange());
        var candidates = level.getEntitiesOfClass(LivingEntity.class, search,
                candidate -> !chain.targetsHit.contains(candidate.getUUID())
                        && isWithinPierceRange(impact, candidate)
                        && canTarget(owner, candidate)
                        && clearPath(impact, candidate.getBoundingBox().getCenter()));
        LivingEntity nearest = null;
        double nearestDist = Double.MAX_VALUE;
        for (var candidate : candidates) {
            double dist = candidate.getBoundingBox().getCenter().distanceToSqr(impact);
            if (dist < nearestDist) {
                nearestDist = dist;
                nearest = candidate;
            }
        }
        target = nearest;
        strikeTicks = 0;
        chain.linkPending = target != null;
        return chain.linkPending;
    }

    private boolean isWithinPierceRange(Vec3 impact, LivingEntity candidate) {
        double range = stats.linkRange();
        return candidate.getBoundingBox().getCenter().distanceToSqr(impact) <= range * range;
    }

    private void spawnEcho(ServerLevel level, ServerPlayer owner, LivingEntity victim) {
        if (isEcho() || !hasAttunement(BladeAttunement.PELOTRIO)) {
            return;
        }
        int count = BladeCombatStats.roll(stats.echoes(), random);
        EchoVolley group = new EchoVolley(getUUID());
        Vec3 origin = position();
        double start = Math.toRadians(getYRot()) + Math.PI / 2;
        for (int i = 0; i < count; i++) {
            AstralBladeEntity echo = EntitiesAA.ASTRAL_BLADE.get().create(level);
            if (echo == null) continue;
            echo.volley = group;
            echo.echoDelay = i * 2;
            echo.ownerId = owner.getUUID();
            echo.entityData.set(ECHO, true);
            echo.entityData.set(VISUAL_OWNER, owner.getId());
            echo.entityData.set(VISUAL_ATTUNEMENTS, visualAttunements());
            double angle = start + i * Math.TAU / count;
            Vec3 hover = findEchoHover(origin, new Vec3(Math.cos(angle), 0, Math.sin(angle)));
            echo.setPos(origin);
            echo.face(hover.subtract(origin));
            echo.setXRot(ECHO_HOVER_PITCH);
            echo.echoLaunch = new EchoLaunch(origin, hover, victim.getUUID());
            level.addFreshEntity(echo);
        }
        if (count > 0) {
            SoundsAA.play(level, origin.x, origin.y, origin.z,
                    SoundsAA.ASTRAL_BLADE_PELOTRIO, SoundSource.PLAYERS,
                    0.66F, 0.95F + random.nextFloat() * 0.12F);
        }
    }

    private static final double[] ECHO_HOVER_SCALE = {1.0, 0.55};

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
                if (clearPath(origin, candidate)) {
                    return candidate;
                }
            }
        }
        Vec3 above = origin.add(0, 1.0, 0);
        return clearPath(origin, above) ? above : origin;
    }

    private void tickEcho(ServerLevel level, ServerPlayer owner) {
        if (tickCount >= ECHO_LIFETIME + echoDelay) {
            finishStrike();
            return;
        }
        if (tickCount <= ECHO_LAUNCH_TICKS) {
            double progress = tickCount / (double) ECHO_LAUNCH_TICKS;
            Vec3 next = echoLaunch.origin().lerp(echoLaunch.hover(), 1 - (1 - progress) * (1 - progress));
            if (clearPath(position(), next)) {
                setPos(next);
            }
            if (tickCount == ECHO_LAUNCH_TICKS) {
                echoLaunch = new EchoLaunch(echoLaunch.origin(), position(), echoLaunch.source());
            }
            return;
        }
        if (tickCount <= ECHO_HOVER_END + echoDelay) {
            bobEcho();
            setYRot(getYRot() + 10F);
            if (tickCount == ECHO_HOVER_END + echoDelay) {
                acquireEchoTarget(level, owner);
            }
            return;
        }
        if (target == null || !canEchoTarget(owner, target)) {
            if (echoDashTicks == 0) {
                acquireEchoTarget(level, owner);
            } else {
                finishStrike();
            }
        } else if (echoAimTicks > 0) {
            bobEcho();
            turnToward(target.getBoundingBox().getCenter().subtract(position()), 1F / echoAimTicks);
            echoAimTicks--;
        } else {
            strike(level, owner, target);
        }
    }

    private void acquireEchoTarget(ServerLevel level, ServerPlayer owner) {
        var candidates = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(stats.echoTargetRange()),
                candidate -> canEchoTarget(owner, candidate));
        LivingEntity best = null;
        int bestAssigned = Integer.MAX_VALUE;
        boolean bestIsSource = true;
        double bestDist = Double.MAX_VALUE;
        UUID sourceId = echoLaunch.source();
        for (var candidate : candidates) {
            int assigned = volley.assigned.getOrDefault(candidate.getUUID(), 0);
            if (assigned > bestAssigned) continue;
            boolean isSource = candidate.getUUID().equals(sourceId);
            if (assigned == bestAssigned && isSource && !bestIsSource) continue;
            double dist = distanceToSqr(candidate);
            if (assigned < bestAssigned || (!isSource && bestIsSource) || dist < bestDist) {
                best = candidate;
                bestAssigned = assigned;
                bestIsSource = isSource;
                bestDist = dist;
            }
        }
        target = best;
        if (target == null) {
            finishStrike();
        } else {
            volley.assigned.merge(target.getUUID(), 1, Integer::sum);
            echoAimTicks = ECHO_AIM_TICKS;
        }
    }

    private void bobEcho() {
        double phase = (tickCount - ECHO_LAUNCH_TICKS) * 0.36;
        Vec3 hover = echoLaunch.hover();
        Vec3 next = new Vec3(position().x, hover.y + Math.sin(phase) * ECHO_HOVER_WAVE, position().z);
        if (clearPath(position(), next)) {
            setPos(next);
        }
    }

    private boolean canEchoTarget(ServerPlayer owner, LivingEntity candidate) {
        return isHostileInRange(owner, candidate)
                && position().distanceToSqr(candidate.getBoundingBox().getCenter()) <= Mth.square(stats.echoTargetRange())
                && clearPath(position(), candidate.getBoundingBox().getCenter());
    }

    private boolean clearPath(Vec3 from, Vec3 to) {
        return hasAttunement(BladeAttunement.LUCERNA) || level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    private void face(Vec3 direction) {
        turnToward(direction, 1F);
    }

    private void turnToward(Vec3 direction, float fraction) {
        if (direction.lengthSqr() > 0.0001) {
            float yaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
            float pitch = (float) Math.toDegrees(Math.atan2(-direction.y, direction.horizontalDistance()));
            setYRot(Mth.rotLerp(fraction, getYRot(), yaw));
            setXRot(Mth.lerp(fraction, getXRot(), pitch));
        }
    }

    private void finishStrike() {
        if (isEcho()) {
            if (level() instanceof ServerLevel level) {
                BladeVisualEffect.send(level, BladeVisualEffect.Kind.ECHO_SHATTER, this);
                SoundsAA.play(level, getX(), getY(), getZ(),
                        SoundsAA.ASTRAL_BLADE_ECHO_SHATTER, SoundSource.PLAYERS,
                        0.42F, 1.04F + random.nextFloat() * 0.20F);
            }
            discard();
            return;
        }
        clearChainOutline();
        followUp = null;
        hoverNextTarget = null;
        target = null;
        pierceChain = null;
        guardIntercept = false;
        combatMode = CombatMode.SWEEP;
        strikeTicks = 0;
        double cooldown = (stats == null || !Double.isFinite(stats.cooldown())
                ? BladeCombatStats.BASE_ATTACK_COOLDOWN : stats.cooldown()) + cooldownRemainder;
        attackCooldown = (int) Math.floor(cooldown);
        cooldownRemainder = cooldown - attackCooldown;
        entityData.set(STRIKING, false);
        entityData.set(VISUAL_TARGET, -1);
    }

    private void clearChainOutline() {
        if (pierceChain != null && pierceChain.outlinedTarget >= 0 && level() instanceof ServerLevel level) {
            BladeVisualEffect.send(level, BladeVisualEffect.Kind.BOOTES_END, position(), pierceChain.outlinedTarget, getId());
            pierceChain.outlinedTarget = -1;
        }
    }

    private double targetRange() {
        return stats.targetRange();
    }

    BladeCombatStats stats() {
        return stats;
    }

    public boolean hasAttunement(BladeAttunement attunement) {
        return stats != null && stats.count(attunement) > 0;
    }

    public int visualAttunements() {
        return entityData.get(VISUAL_ATTUNEMENTS);
    }

    public boolean hasVisualAttunement(BladeAttunement attunement) {
        return (visualAttunements() & (1 << attunement.ordinal())) != 0;
    }

    public int visualOwner() {
        return entityData.get(VISUAL_OWNER);
    }

    public int visualTarget() {
        return entityData.get(VISUAL_TARGET);
    }

    public void flashWardOrLeech(ServerLevel level, boolean ward, boolean leech) {
        if (ward || leech) {
            level.broadcastEntityEvent(this, ward ? (leech ? BOTH_FLASHES : WARD_FLASH) : LEECH_FLASH);
        }
    }

    @Override
    public void handleEntityEvent(byte event) {
        long now = level().getGameTime();
        switch (event) {
            case WARD_FLASH -> wardFlash = now;
            case LEECH_FLASH -> leechFlash = now;
            case BOTH_FLASHES -> {
                wardFlash = now;
                leechFlash = now + 5;
            }
            default -> super.handleEntityEvent(event);
        }
    }

    public float wardFlash(float partialTick) {
        return flashAt(wardFlash, partialTick);
    }

    public float leechFlash(float partialTick) {
        return flashAt(leechFlash, partialTick);
    }

    private float flashAt(long start, float partialTick) {
        float age = level().getGameTime() - start + partialTick;
        return age >= 0 && age < 5 ? (1 - age / 5) : 0;
    }

    public boolean isEcho() {
        return entityData.get(ECHO);
    }

    public void startAttunement(BlockPos altar) {
        finishStrike();
        entityData.set(RECALLED, false);
        entityData.set(ATTUNEMENT_ALTAR, Optional.of(altar.immutable()));
    }

    public boolean isAttuningAt(BlockPos altar) {
        return altar.equals(entityData.get(ATTUNEMENT_ALTAR).orElse(null));
    }

    public boolean isAttuning() {
        return entityData.get(ATTUNEMENT_ALTAR).isPresent();
    }

    public void stopAttunement() {
        entityData.set(ATTUNEMENT_ALTAR, Optional.empty());
    }

    @Nullable
    public BlockPos attunementAltar() {
        return entityData.get(ATTUNEMENT_ALTAR).orElse(null);
    }

    @Nullable
    public BladeAttunementRecipe.Active activeAttunement() {
        BlockPos pos = attunementAltar();
        if (pos != null && level().getBlockEntity(pos) instanceof TileAttunementAltar altar
                && altar.getTileData().getActiveRecipe().orElse(null) instanceof BladeAttunementRecipe.Active active
                && active.isFor(getUUID())) return active;
        return null;
    }

    private void moveToward(Vec3 destination, double speed) {
        Vec3 step = destination.subtract(position()).scale(0.4);
        if (step.lengthSqr() > speed * speed) {
            step = step.normalize().scale(speed);
        }
        setPos(position().add(step));
    }

    public boolean isStriking() {
        return entityData.get(STRIKING);
    }

    public boolean isRecalled() {
        return entityData.get(RECALLED);
    }

    @Override
    public boolean isPickable() {
        return isRecalled() && !isRemoved();
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !isPickable()) {
            return InteractionResult.PASS;
        }
        if (level().isClientSide) {
            return visualOwner() == player.getId() ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer owner) || !owner.getUUID().equals(ownerId)
                || !AstralBladeHandler.isRecallHeld(owner)
                || position().distanceToSqr(recallPosition(owner)) > 0.5 * 0.5) {
            return InteractionResult.PASS;
        }
        InteractionResult ritual = BladeAttunementRecipe.tryStart(owner, this);
        if (ritual != InteractionResult.PASS) {
            return ritual;
        }
        return AstralBladeHandler.stowBlade(owner, this) ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    @Override
    protected AABB makeBoundingBox() {
        return super.makeBoundingBox().move(0.0, -getBbHeight() * 0.5, 0.0);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        lerpPosition = new Vec3(x, y, z);
        lerpYaw = yaw;
        lerpPitch = pitch;
        // The echo already turns gradually on the server. Extra tick smoothing hides its short aim and lunge.
        lerpSteps = isEcho() ? Math.min(steps, 1) : steps;
    }

    @Override
    public double lerpTargetX() {
        return lerpSteps > 0 ? lerpPosition.x : getX();
    }

    @Override
    public double lerpTargetY() {
        return lerpSteps > 0 ? lerpPosition.y : getY();
    }

    @Override
    public double lerpTargetZ() {
        return lerpSteps > 0 ? lerpPosition.z : getZ();
    }

    @Override
    public float lerpTargetYRot() {
        return lerpSteps > 0 ? lerpYaw : getYRot();
    }

    @Override
    public float lerpTargetXRot() {
        return lerpSteps > 0 ? lerpPitch : getXRot();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(0.9);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STRIKING, false);
        builder.define(RECALLED, false);
        builder.define(ECHO, false);
        builder.define(VISUAL_ATTUNEMENTS, 0);
        builder.define(VISUAL_OWNER, -1);
        builder.define(VISUAL_TARGET, -1);
        builder.define(ATTUNEMENT_ALTAR, Optional.empty());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    private enum CombatMode { GUARD, ASSIST, SWEEP }

    private record TargetChoice(LivingEntity target, CombatMode mode, boolean guardIntercept) {}

    private record EchoLaunch(Vec3 origin, Vec3 hover, UUID source) {}

    private static final class EchoVolley {
        private final UUID bladeId;
        private final Map<UUID, Integer> assigned = new HashMap<>();

        private EchoVolley(UUID bladeId) {
            this.bladeId = bladeId;
        }
    }

    private static final class PierceChain {
        private final int limit;

        private PierceChain(int limit) {
            this.limit = limit;
        }

        private boolean linkPending;
        private int outlinedTarget = -1;
        private final Set<UUID> targetsHit = new HashSet<>();
        private Vec3 lastImpact;
    }
}
