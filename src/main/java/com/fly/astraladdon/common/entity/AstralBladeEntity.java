package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.attunement.BladeCombatStats;
import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.event.handler.AstralBladeHandler;
import com.fly.astraladdon.common.lib.EntitiesAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.recipe.attunement.BladeAttunementRecipe;
import com.fly.astraladdon.common.util.CooldownTracker;
import com.fly.astraladdon.common.visual.BladeLucernaTargets;
import com.fly.astraladdon.common.visual.BladeVisualEffect;
import com.fly.astraladdon.mixin.BladeChunkMapAccessor;
import com.fly.astraladdon.mixin.BladeTrackedEntityAccessor;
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
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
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
    private static final EntityDataAccessor<Boolean> DARK_TWIN =
            SynchedEntityData.defineId(AstralBladeEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SOVEREIGN =
            SynchedEntityData.defineId(AstralBladeEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> VOID_HIDDEN =
            SynchedEntityData.defineId(AstralBladeEntity.class, EntityDataSerializers.BOOLEAN);
    private static final int AERIAL_CLEAVE_COOLDOWN_TICKS = 80;
    private static final int AERIAL_CLEAVE_MIN_COOLDOWN_TICKS = 44;
    private static final double AERIAL_CLEAVE_HEIGHT = 5.5;
    private static final int AERIAL_CLEAVE_ASCEND_TICKS = 2;
    private static final int AERIAL_CLEAVE_CHARGE_TICKS = 5;
    private static final int AERIAL_CLEAVE_SLAM_TICKS = 2;
    private static final float AERIAL_CLEAVE_RADIUS = 6.0F;
    private static final double AERIAL_CLEAVE_PULL_RADIUS = AERIAL_CLEAVE_RADIUS + 5.0;
    private static final float AERIAL_CLEAVE_DAMAGE_MULT = 1.8F;
    private static final double RIFT_BLINK_MIN_DIST = 6.0;
    private static final double RIFT_TRAVEL_EQUIV_DIST = RIFT_BLINK_MIN_DIST + 4.0;
    private static final double DARK_OWNER_DISTANCE_WEIGHT = 0.15;
    private static final double RIFT_ORBIT_RETURN_DIST = 5.5;
    private static final int RIFT_FLY_IN_TICKS = 6;
    private static final int RIFT_VOID_TICKS = 6;
    private static final int RIFT_EMERGE_TICKS = 4;
    private static final byte WARD_FLASH = 80;
    private static final byte LEECH_FLASH = 81;
    private static final byte BOTH_FLASHES = 82;
    private static final double ORBIT_RADIUS = 2.0;
    private static final double ORBIT_SPEED = 0.075;
    private static final double RETURN_SPEED = 0.62;
    private static final double GUARD_RETURN_SPEED_MULTIPLIER = 1.55;
    private static final double RECALL_SPEED = 0.92;
    private static final double RECALL_DISTANCE = 1.35;
    private static final double RECALL_UNDER_DROP = 0.78;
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
    private static final double LOCAL_HOVER_RANGE = 16.0;
    private static final double CROSSHAIR_BOX_INFLATE = 0.28;
    private static final double CROSSHAIR_FOCUS_SIN = 0.208; // ~12 degrees from hitbox edge
    private static final double CROSSHAIR_FOCUS_MIN_DOT = 0.85;
    private static final double VIEW_CONE_INNER_DOT = 0.978; // ~12 degrees
    private static final double VIEW_CONE_OUTER_DOT = 0.574; // ~55 degrees
    private static final double VIEW_BEHIND_DOT = -0.174; // ~100 degrees
    private static final double CLOSE_BLADE_NO_PENALTY_DIST = 3.5;
    private static final int COMBAT_MEMORY_TICKS = 50;
    private static final double BYPASS_LATERAL_NEAR = 1.65;
    private static final double BYPASS_LATERAL_FAR = 2.65;
    private static final double BYPASS_UP_HEIGHT = 1.85;
    private static final double BYPASS_DIAG_SIDE = 1.55;
    private static final double BYPASS_DIAG_UP = 1.45;
    private static final double PIERCE_SWEEP_INFLATE = 0.28;
    private static final double PASS_THROUGH_MIN_CLEARANCE = 1.25;
    private static final double PASS_THROUGH_MAX_CLEARANCE = 1.75;
    private static final double PASS_THROUGH_MAX_BODY_HALF = 2.8;
    private static final double PASS_THROUGH_MIN_SPEED = 0.55;
    private static final double PASS_THROUGH_DRAG = 0.84;
    private static final int MAX_PASS_THROUGH_TICKS = 4;
    private static final int MIN_TURNAROUND_TICKS = 4;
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
    @Nullable
    private PassThrough passThrough;
    @Nullable
    private Turnaround turnaround;
    private int turnSign = 1;
    private final Set<UUID> passHitTargets = new HashSet<>();
    private final Map<UUID, Long> engagedMemory = new HashMap<>();
    private final Map<UUID, Boolean> senseCache = new HashMap<>();
    private long senseCacheTick = Long.MIN_VALUE;
    @Nullable
    private Boolean bladeConnectedCache;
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
    private Vec3 flightVelocity = Vec3.ZERO;
    private float lerpYaw;
    private float lerpPitch;
    private static final CooldownTracker ECHO_SLASH_COOLDOWN = new CooldownTracker();
    private static final CooldownTracker ECHO_SHATTER_COOLDOWN = new CooldownTracker();

    public static void clearSoundCooldowns() {
        ECHO_SLASH_COOLDOWN.clear();
        ECHO_SHATTER_COOLDOWN.clear();
    }

    private long wardFlash = -100;
    private long leechFlash = -100;
    private long lastLucernaSoundTick = CooldownTracker.UNSET;
    private long lastSlashSoundTick = CooldownTracker.UNSET;
    private long lastPelotrioSoundTick = CooldownTracker.UNSET;
    private long lastRiftSoundTick = -100000L;
    private long lastAerialCleaveTick = -100000L;
    @Nullable
    private AerialCleave aerialCleave;
    @Nullable
    private RiftTransition riftTransition;
    private int untrackedTicks;
    private boolean hasOrbitBaseY;
    private double lastGroundY;
    private double prevOrbitBaseY;
    private double orbitBaseY;

    public AstralBladeEntity(EntityType<? extends AstralBladeEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        // Client ticks apply network interpolation even when the blade flies offscreen or through a wall.
        noCulling = level.isClientSide();
    }

    public void initialize(ServerPlayer owner, UUID bladeId) {
        ownerId = owner.getUUID();
        entityData.set(VISUAL_OWNER, owner.getId());
        entityData.set(DARK_TWIN, false);
        entityData.set(SOVEREIGN, AstralBladeBindings.get(owner.serverLevel().getServer()).isCrowned(ownerId));
        setUUID(bladeId);
        resetOrbitBaseY(owner);
        setPos(orbitPosition(owner));
    }

    public void initializeDarkTwin(ServerPlayer owner) {
        ownerId = owner.getUUID();
        entityData.set(VISUAL_OWNER, owner.getId());
        entityData.set(DARK_TWIN, true);
        entityData.set(SOVEREIGN, true);
        resetOrbitBaseY(owner);
        ServerLevel level = owner.serverLevel();
        AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
        stats = bindings.darkTwinStats(owner);
        entityData.set(VISUAL_ATTUNEMENTS, stats.mask());

        Vec3 courtyardPos = GuidingStarRitual.courtyardBladePosition(owner, true);
        if (courtyardPos != null) {
            entityData.set(VOID_HIDDEN, false);
            setPos(courtyardPos);
            setOldPosAndRot();
            return;
        }

        Vec3 spawnPos = orbitPosition(owner);
        Vec3 initialFace = owner.getLookAngle();
        LivingEntity initialTarget = null;
        if (!AstralBladeHandler.isRecallHeld(owner) && stats.damage() > 0 && Double.isFinite(stats.cooldown())) {
            TargetChoice choice = selectNextTarget(level, owner);
            if (choice != null) {
                initialTarget = choice.target();
                combatMode = choice.mode();
                guardIntercept = choice.guardIntercept();
                rememberEngaged(initialTarget);
                spawnPos = computeRiftArrivalPos(owner, initialTarget);
                initialFace = initialTarget.getBoundingBox().getCenter().subtract(spawnPos);
            }
        }
        // Start hidden inside the tearing void rift; emerges cleanly once the rift opens.
        entityData.set(VOID_HIDDEN, true);
        Vec3 dir = initialFace.lengthSqr() > 1.0E-4 ? initialFace.normalize() : new Vec3(0, 0, 1);
        riftTransition = RiftTransition.emerge(initialTarget, spawnPos, dir);
        setPos(spawnPos);
        face(dir);
        setOldPosAndRot();
    }

    public void announceDarkTwinArrival(ServerLevel level) {
        if (!isDarkTwin()) return;
        lastRiftSoundTick = level.getGameTime();
        BladeVisualEffect.send(level, BladeVisualEffect.Kind.RIFT_ARRIVE, position(), getId(), getId());
        SoundsAA.play(level, getX(), getY(), getZ(),
                SoundsAA.ASTRAL_BLADE_RIFT, SoundSource.PLAYERS,
                0.62F, 1.00F + random.nextFloat() * 0.14F);
    }

    public void vanishIntoRift() {
        if (isRemoved()) return;
        if (riftTransition != null && riftTransition.kind == RiftKind.VANISH) return;
        if (level() instanceof ServerLevel level) {
            clearChainOutline();
            target = null;
            followUp = null;
            passThrough = null;
            turnaround = null;
            pierceChain = null;
            Vec3 look = getLookAngle();
            Vec3 dir = look.lengthSqr() > 1.0E-4 ? look.normalize() : new Vec3(0, 0, 1);
            Vec3 portalPos = position().add(dir.scale(0.95));
            riftTransition = RiftTransition.vanish(position(), portalPos, dir);
            entityData.set(VOID_HIDDEN, false);
            entityData.set(STRIKING, true);
            entityData.set(VISUAL_TARGET, -1);
            BladeVisualEffect.send(level, BladeVisualEffect.Kind.RIFT_VANISH, portalPos, getId(), getId());
            SoundsAA.play(level, portalPos.x, portalPos.y, portalPos.z,
                    SoundsAA.ASTRAL_BLADE_RIFT, SoundSource.PLAYERS,
                    0.56F, 0.82F + random.nextFloat() * 0.10F);
            return;
        }
        discard();
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            if (!isEcho() && level().getEntity(visualOwner()) instanceof Player clientOwner) {
                updateOrbitBaseY(clientOwner);
            }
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
        if (!isEcho()) {
            updateOrbitBaseY(owner);
        }
        AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
        UUID bladeId = bindings.getBlade(ownerId);
        boolean crowned = bindings.isCrowned(ownerId);
        entityData.set(SOVEREIGN, crowned);
        if (isDarkTwin() && !isEcho()) {
            if (riftTransition != null && riftTransition.kind == RiftKind.VANISH) {
                tickRiftTransition(level, owner);
                return;
            }
            if (!crowned || bladeId == null || bindings.getStowedItem(ownerId) != null) {
                vanishIntoRift();
                return;
            }
            AstralBladeEntity trackedTwin = bindings.getActiveDarkTwin(ownerId);
            if (trackedTwin == null) {
                bindings.trackActiveDarkTwin(ownerId, this);
            } else if (trackedTwin != this) {
                discard();
                return;
            }
        } else if (bladeId == null || bindings.getStowedItem(ownerId) != null
                || (!isEcho() && !bladeId.equals(getUUID()))) {
            discard();
            return;
        }
        if (hasCustomName()) setCustomName(null);
        stats = isDarkTwin() ? bindings.darkTwinStats(owner) : bindings.combatStats(owner);
        entityData.set(VISUAL_ATTUNEMENTS, stats.mask());

        if (isEcho()) {
            boolean validVolley = false;
            if (volley != null) {
                if (isDarkTwin()) {
                    AstralBladeEntity twin = bindings.getActiveDarkTwin(ownerId);
                    validVolley = crowned && twin != null && twin.getUUID().equals(volley.bladeId);
                } else {
                    validVolley = bladeId.equals(volley.bladeId);
                }
            }
            if (echoLaunch == null || !validVolley || !hasAttunement(BladeAttunement.PELOTRIO)) {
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

        Vec3 ceremonial = GuidingStarRitual.courtyardBladePosition(owner, isDarkTwin());
        if (ceremonial != null) {
            if (riftTransition != null) {
                riftTransition = null;
                entityData.set(VOID_HIDDEN, false);
            }
            if (target != null || followUp != null || passThrough != null || turnaround != null || aerialCleave != null) {
                finishStrike();
            }
            Vec3 step = ceremonial.subtract(position());
            boolean fastOrbit = GuidingStarRitual.isCourtyardBladeFastOrbit(owner, isDarkTwin());
            boolean upright = GuidingStarRitual.isCoronationBladeUpright(owner);
            if (entityData.get(STRIKING) != fastOrbit) {
                entityData.set(STRIKING, fastOrbit);
            }
            entityData.set(RECALLED, false);
            setDeltaMovement(upright || step.lengthSqr() > 36.0 ? Vec3.ZERO : step);
            setPos(ceremonial);
            if (upright || step.lengthSqr() < 1.0E-4) {
                setYRot((getYRot() + 4.5F) % 360.0F);
                setXRot(0.0F);
            } else {
                setYRot((float) Math.toDegrees(Math.atan2(-step.x, step.z)));
                setXRot((float) -Math.toDegrees(Math.atan2(step.y, step.horizontalDistance())));
            }
            return;
        }
        if (!isDarkTwin() && hasAttunement(BladeAttunement.LUCERNA)) {
            updateLucerna(level, owner);
        }

        if (returnToOwnerIfTooFar(owner)) {
            ensureTracked(level, owner, false);
            return;
        }
        if (!ensureTracked(level, owner, true)) return;

        boolean recalled = AstralBladeHandler.isRecallHeld(owner);
        entityData.set(RECALLED, !isDarkTwin() && recalled);
        Vec3 destination = recalled && !isDarkTwin() ? recallPosition(owner) : orbitPosition(owner);
        double targetRange = targetRange();

        if (recalled) {
            if (isDarkTwin()) {
                if (target != null || followUp != null || passThrough != null || turnaround != null || aerialCleave != null) {
                    finishStrike();
                }
                engagedMemory.clear();
                // Let any in-progress void rift finish cleanly (redirecting combat rifts to mirror orbit)
                // instead of cancelling & respawning a new rift every tick!
                if (riftTransition != null) {
                    if (riftTransition.kind == RiftKind.TRAVEL) {
                        riftTransition.targetEntity = null;
                    }
                    tickRiftTransition(level, owner);
                    return;
                }
                moveOrRiftToOrbit(level, owner, destination);
                return;
            }
            if (target != null || followUp != null || passThrough != null || turnaround != null || aerialCleave != null) {
                finishStrike();
            }
            engagedMemory.clear();
            moveRecall(owner);
            return;
        }

        if (riftTransition != null) {
            tickRiftTransition(level, owner);
            return;
        }

        if (aerialCleave != null) {
            tickAerialCleave(level, owner);
            return;
        }

        if (!Double.isFinite(stats.cooldown()) || stats.damage() <= 0 || !AstralBladeCombat.canAffordStrike(owner)) {
            if (target != null || followUp != null || passThrough != null || turnaround != null) finishStrike();
            if (isDarkTwin()) {
                moveOrRiftToOrbit(level, owner, destination);
            } else {
                moveReturnToOrbit(destination, RETURN_SPEED);
            }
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
                        rememberEngaged(target);
                    }
                }
                strike(level, owner, target);
                return;
            }
        }

        // Only throttle empty scans. A ready blade can strike again without snapping back to orbit first.
        if (attackCooldown > 0) attackCooldown--;
        if (idleScanDelay > 0) idleScanDelay--;
        if (passThrough != null) {
            if (combatMode != CombatMode.GUARD) {
                LivingEntity urgent = findUrgentGuardTarget(level, owner);
                if (urgent != null) {
                    combatMode = CombatMode.GUARD;
                    followUp = null;
                    hoverNextTarget = null;
                    turnaround = null;
                    if (attackCooldown > 0 && distanceToSqr(urgent) <= LOCAL_HOVER_RANGE * LOCAL_HOVER_RANGE) {
                        Vec3 exitDir = passThrough.direction;
                        endPassThrough(true);
                        beginTurnaround(owner, urgent, exitDir, attackCooldown);
                        return;
                    }
                    endPassThrough(attackCooldown == 0);
                }
            }
            if (passThrough != null) {
                if (attackCooldown == 0 && passThrough.clearedBody(position())) {
                    endPassThrough(canKeepFollowUp(owner) || hasReadyLocalTarget(level, owner));
                    idleScanDelay = 0;
                } else {
                    tickPassThrough(level, owner);
                    return;
                }
            }
        }
        if (turnaround != null) {
            if (combatMode != CombatMode.GUARD) {
                LivingEntity urgent = findUrgentGuardTarget(level, owner);
                if (urgent != null) {
                    combatMode = CombatMode.GUARD;
                    followUp = null;
                    hoverNextTarget = null;
                    if (turnaround.anchor != urgent) {
                        if (attackCooldown > 0 && distanceToSqr(urgent) <= LOCAL_HOVER_RANGE * LOCAL_HOVER_RANGE) {
                            Vec3 currentDir = getLookAngle();
                            endTurnaround(true);
                            beginTurnaround(owner, urgent, currentDir, attackCooldown);
                        } else {
                            endTurnaround(attackCooldown == 0);
                        }
                    }
                }
            }
            if (turnaround != null) {
                if (attackCooldown == 0) {
                    endTurnaround(canKeepFollowUp(owner) || hasReadyLocalTarget(level, owner));
                    idleScanDelay = 0;
                } else if (tickTurnaround(level, owner)) {
                    return;
                }
            }
        }
        if (followUp != null) {
            boolean interruptedByGuard = combatMode != CombatMode.GUARD && findUrgentGuardTarget(level, owner) != null;
            if (interruptedByGuard || stats.cooldown() > 10 || !canContinueTarget(owner, followUp)) {
                followUp = null;
                if (attackCooldown > 0) {
                    entityData.set(STRIKING, false);
                    entityData.set(VISUAL_TARGET, -1);
                }
            } else if (attackCooldown > 0) {
                // Stay poised on the far side after passing through and turn the tip back toward the foe.
                Vec3 aim = followUp.getBoundingBox().getCenter();
                turnToward(aim.subtract(position()), 0.55F);
                return;
            } else {
                target = followUp;
                followUp = null;
                passHitTargets.clear();
                if (isDarkTwin() && maybeBeginRiftToTarget(level, owner, target)) {
                    return;
                }
                strike(level, owner, target);
                return;
            }
        }
        if (attackCooldown == 0 && idleScanDelay == 0) {
            hoverNextTarget = null;
            TargetChoice choice = selectNextTarget(level, owner);
            if (choice != null) {
                if (isAerialCleaveReady(level)) {
                    combatMode = choice.mode();
                    LivingEntity anchor = selectAerialCleaveAnchor(level, owner, choice.target());
                    if (anchor != null) {
                        rememberEngaged(anchor);
                        beginAerialCleave(level, owner, anchor);
                        return;
                    }
                }
                target = choice.target();
                combatMode = choice.mode();
                guardIntercept = choice.guardIntercept();
                passHitTargets.clear();
                rememberEngaged(target);
                if (isDarkTwin() && maybeBeginRiftToTarget(level, owner, target)) {
                    return;
                }
                strike(level, owner, target);
                return;
            }
            idleScanDelay = 5;
        }
        if (attackCooldown > 0) {
            if (combatMode != CombatMode.GUARD) {
                LivingEntity guard = findGuardAnchor(level, owner);
                if (guard != null) {
                    combatMode = CombatMode.GUARD;
                    hoverNextTarget = null;
                    if (distanceToSqr(guard) <= LOCAL_HOVER_RANGE * LOCAL_HOVER_RANGE) {
                        beginTurnaround(owner, guard, getLookAngle(), attackCooldown);
                        if (turnaround != null) {
                            return;
                        }
                    }
                    entityData.set(STRIKING, false);
                    entityData.set(VISUAL_TARGET, -1);
                    if (isDarkTwin()) {
                        moveOrRiftToOrbit(level, owner, destination);
                    } else {
                        moveReturnToOrbit(destination, RETURN_SPEED * GUARD_RETURN_SPEED_MULTIPLIER);
                    }
                    return;
                }
            }
            if (hoverNextTarget != null && !canHoverToward(owner, hoverNextTarget)) {
                hoverNextTarget = null;
            }
            if (hoverNextTarget == null && (attackCooldown == 1 || tickCount % 3 == 0)) {
                hoverNextTarget = findNextAnchor(level, owner);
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
        if (entityData.get(STRIKING)) {
            entityData.set(STRIKING, false);
            entityData.set(VISUAL_TARGET, -1);
        }
        if (isDarkTwin()) {
            moveOrRiftToOrbit(level, owner, destination);
        } else {
            moveReturnToOrbit(destination, RETURN_SPEED);
        }
    }

    public boolean returnToOwnerIfTooFar(ServerPlayer owner) {
        double returnRange = (stats == null ? BladeCombatStats.BASE_TARGET_RANGE : targetRange()) + 5.5;
        if (isAttuning() || GuidingStarRitual.courtyardBladePosition(owner, isDarkTwin()) != null
                || distanceToSqr(owner) <= returnRange * returnRange) return false;

        boolean recalled = AstralBladeHandler.isRecallHeld(owner);
        if (riftTransition != null && riftTransition.kind != RiftKind.VANISH) {
            riftTransition = null;
            entityData.set(VOID_HIDDEN, false);
        }
        finishStrike();
        engagedMemory.clear();
        resetOrbitBaseY(owner);
        entityData.set(RECALLED, !isDarkTwin() && recalled);
        Vec3 destination = recalled && !isDarkTwin() ? recallPosition(owner) : orbitPosition(owner);
        if (isDarkTwin() && level() instanceof ServerLevel level) {
            Vec3 dir = owner.getLookAngle().lengthSqr() > 1.0E-4 ? owner.getLookAngle().normalize() : new Vec3(0, 0, 1);
            setPos(destination);
            face(dir);
            setOldPosAndRot();
            hasImpulse = true;
            entityData.set(VOID_HIDDEN, true);
            riftTransition = RiftTransition.emerge(null, destination, dir);
            announceDarkTwinArrival(level);
            return true;
        }
        setPos(destination);
        setOldPosAndRot();
        hasImpulse = true;
        return true;
    }

    /**
     * Re-pairs the blade with nearby clients if ChunkMap dropped or skipped tracking while the destination chunk
     * was still pending in PlayerChunkSender (e.g. after teleporting or flying rapidly into newly streamed chunks).
     */
    public boolean ensureTracked(ServerLevel level, ServerPlayer owner, boolean fromBladeTick) {
        if (isRemoved() || owner.connection == null) {
            return false;
        }
        var entityMap = ((BladeChunkMapAccessor) level.getChunkSource().chunkMap).astraladdon$getEntityMap();
        Object entry = entityMap.get(getId());
        if (entry instanceof BladeTrackedEntityAccessor tracked) {
            untrackedTicks = 0;
            if (!tracked.astraladdon$getSeenBy().contains(owner.connection)) {
                tracked.astraladdon$updatePlayers(level.players());
            }
            return true;
        }
        // If the blade's chunk is already ticking the entity yet ChunkMap has no tracker entry, respawn cleanly.
        if (fromBladeTick && ++untrackedTicks > 10) {
            discard();
            return false;
        }
        return true;
    }

    private void resetOrbitBaseY(Player owner) {
        double y = owner.getY();
        lastGroundY = y;
        prevOrbitBaseY = y;
        orbitBaseY = y;
        hasOrbitBaseY = true;
    }

    private void updateOrbitBaseY(Player owner) {
        double ownerY = owner.getY();
        if (!hasOrbitBaseY || Math.abs(ownerY - orbitBaseY) > 10.0) {
            resetOrbitBaseY(owner);
            return;
        }
        prevOrbitBaseY = orbitBaseY;
        boolean freeVertical = owner.getAbilities().flying
                || owner.isFallFlying()
                || owner.isInWater()
                || owner.onClimbable()
                || owner.isPassenger();
        if (owner.onGround() || freeVertical) {
            lastGroundY = ownerY;
        } else {
            double dy = ownerY - lastGroundY;
            if (dy > 1.65) {
                // High launches (Jump Boost / Wind Charge / Slime): follow excess height smoothly
                lastGroundY = ownerY - 1.25;
            } else if (dy < -0.65) {
                // Stepping down slopes or falling off ledges: descend smoothly with the player
                lastGroundY = ownerY;
            }
            // Normal sprint-jump arc (-0.65 .. +1.65): hold lastGroundY steady so orbit never bobs!
        }
        double rate = freeVertical ? 0.22 : 0.14;
        orbitBaseY = Mth.lerp(rate, orbitBaseY, lastGroundY);
    }

    public double orbitBaseY(Player owner) {
        return hasOrbitBaseY ? orbitBaseY : owner.getY();
    }

    public double orbitBaseY(Player owner, float partialTick) {
        return hasOrbitBaseY ? Mth.lerp(partialTick, prevOrbitBaseY, orbitBaseY) : owner.getY();
    }

    private Vec3 orbitPosition(ServerPlayer owner) {
        double baseY = orbitBaseY(owner);
        Vec3 desired = orbitPoint(owner, baseY, isDarkTwin() ? Math.PI : 0.0);
        if (hasAttunement(BladeAttunement.LUCERNA)) {
            return desired;
        }
        double eyeY = Mth.clamp(baseY + owner.getEyeHeight(), owner.getY() + 0.4, owner.getEyeY());
        return limitToOpenSpace(owner, new Vec3(owner.getX(), eyeY, owner.getZ()), desired);
    }

    public static Vec3 orbitPoint(Player owner, double phaseOffset) {
        return orbitPoint(owner, owner.getY(), phaseOffset);
    }

    public static Vec3 orbitPoint(Player owner, double baseY, double phaseOffset) {
        double phase = owner.level().getGameTime() * ORBIT_SPEED + phaseOffset;
        return new Vec3(
                owner.getX() + Math.cos(phase) * ORBIT_RADIUS,
                baseY + owner.getBbHeight() + 0.75 + Math.sin(phase * 2.0) * 0.14,
                owner.getZ() + Math.sin(phase) * ORBIT_RADIUS);
    }

    private Vec3 recallPosition(ServerPlayer owner) {
        return limitToOpenSpace(owner, owner.getEyePosition(),
                owner.getEyePosition().add(owner.getLookAngle().scale(RECALL_DISTANCE)));
    }

    private Vec3 limitToOpenSpace(ServerPlayer owner, Vec3 desired) {
        return limitToOpenSpace(owner, owner.getEyePosition(), desired);
    }

    private Vec3 limitToOpenSpace(ServerPlayer owner, Vec3 origin, Vec3 desired) {
        HitResult obstruction = level().clip(new ClipContext(origin, desired, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, owner));
        if (obstruction.getType() == HitResult.Type.MISS) {
            return desired;
        }
        Vec3 openSpace = obstruction.getLocation().subtract(origin);
        return origin.add(openSpace.normalize().scale(Math.max(0.0, openSpace.length() - 0.16)));
    }

    private boolean canTarget(ServerPlayer owner, LivingEntity candidate) {
        return isHostileInRange(owner, candidate) && canSenseTarget(owner, candidate);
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
        return owner.distanceToSqr(candidate) <= range * range && canSenseTarget(owner, candidate);
    }

    private boolean canSenseTarget(ServerPlayer owner, LivingEntity candidate) {
        if (hasAttunement(BladeAttunement.LUCERNA)) {
            return true;
        }
        long now = level().getGameTime();
        if (senseCacheTick != now) {
            senseCacheTick = now;
            senseCache.clear();
            bladeConnectedCache = null;
            if (!engagedMemory.isEmpty() && (now & 31L) == 0L) {
                engagedMemory.values().removeIf(expire -> expire < now);
            }
        }
        UUID id = candidate.getUUID();
        Boolean cached = senseCache.get(id);
        if (cached != null) {
            return cached;
        }
        Long expire = engagedMemory.get(id);
        boolean engaged = expire != null && expire >= now;
        boolean sensed = computeSensoryAccess(owner, candidate);
        if (sensed) {
            if (engaged) {
                engagedMemory.put(id, now + COMBAT_MEMORY_TICKS);
            }
            senseCache.put(id, Boolean.TRUE);
            return true;
        }
        senseCache.put(id, engaged);
        return engaged;
    }

    private boolean isLucernaWallTarget(ServerPlayer owner, LivingEntity victim) {
        if (!hasAttunement(BladeAttunement.LUCERNA)) {
            return false;
        }
        long now = level().getGameTime();
        if (senseCacheTick != now) {
            senseCacheTick = now;
            senseCache.clear();
            bladeConnectedCache = null;
        }
        return !computeSensoryAccess(owner, victim);
    }

    private boolean computeSensoryAccess(ServerPlayer owner, LivingEntity candidate) {
        Vec3 ownerEye = owner.getEyePosition();
        if (hasMultiPointLos(ownerEye, candidate)) {
            return true;
        }
        boolean bladeConnected = isBladeConnectedToOwner(owner);
        if (bladeConnected && hasMultiPointLos(position(), candidate)) {
            return true;
        }
        if (hasOneHopBypass(ownerEye, candidate)) {
            return true;
        }
        return bladeConnected && hasOneHopBypass(position(), candidate);
    }

    private boolean isBladeConnectedToOwner(ServerPlayer owner) {
        if (bladeConnectedCache != null) {
            return bladeConnectedCache;
        }
        Vec3 ownerEye = owner.getEyePosition();
        Vec3 bladePos = position();
        boolean connected = clearRay(ownerEye, bladePos) || hasOneHopBypassToPoint(ownerEye, bladePos, bladePos);
        bladeConnectedCache = connected;
        return connected;
    }

    private boolean canReachFrom(Vec3 origin, LivingEntity candidate) {
        return hasMultiPointLos(origin, candidate) || hasOneHopBypass(origin, candidate);
    }

    private boolean hasMultiPointLos(Vec3 origin, LivingEntity candidate) {
        Vec3 eye = candidate.getEyePosition();
        if (clearRay(origin, eye)) {
            return true;
        }
        AABB box = candidate.getBoundingBox();
        Vec3 center = box.getCenter();
        if (clearRay(origin, center)) {
            return true;
        }
        Vec3 low = new Vec3(center.x, Mth.lerp(0.25, box.minY, box.maxY), center.z);
        if (clearRay(origin, low)) {
            return true;
        }
        Vec3 toCenter = center.subtract(origin);
        Vec3 horiz = new Vec3(toCenter.x, 0.0, toCenter.z);
        if (horiz.lengthSqr() > 1.0E-4) {
            double sideOffset = Math.max(0.35, candidate.getBbWidth() * 0.45);
            Vec3 side = new Vec3(-horiz.z, 0.0, horiz.x).normalize().scale(sideOffset);
            if (clearRay(origin, center.add(side)) || clearRay(origin, center.subtract(side))) {
                return true;
            }
        }
        return false;
    }

    private boolean hasOneHopBypass(Vec3 origin, LivingEntity candidate) {
        return hasOneHopBypassToPoint(origin, candidate.getBoundingBox().getCenter(), candidate.getEyePosition());
    }

    private boolean hasOneHopBypassToPoint(Vec3 origin, Vec3 primaryTarget, Vec3 secondaryTarget) {
        HitResult hit = level().clip(new ClipContext(origin, primaryTarget, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this));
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
        // When standing flush against a trunk/corner, offset laterally from just in front of the obstacle;
        // otherwise anchor slightly past the hit plane so 1-2 block trunks and low walls clear cleanly on both legs.
        double anchorDist = hitDist < 0.85
                ? Math.max(0.0, hitDist - 0.15)
                : hitDist + Math.min(0.65, remaining * 0.5);
        Vec3 anchor = origin.add(rayDir.scale(anchorDist));

        Vec3 horiz = new Vec3(toTarget.x, 0.0, toTarget.z);
        Vec3 right = horiz.lengthSqr() > 1.0E-4
                ? new Vec3(-horiz.z, 0.0, horiz.x).normalize()
                : new Vec3(1.0, 0.0, 0.0);

        return isBypassWaypointClear(origin, anchor.add(right.scale(BYPASS_LATERAL_NEAR)), primaryTarget, secondaryTarget)
                || isBypassWaypointClear(origin, anchor.subtract(right.scale(BYPASS_LATERAL_NEAR)), primaryTarget, secondaryTarget)
                || isBypassWaypointClear(origin, anchor.add(0.0, BYPASS_UP_HEIGHT, 0.0), primaryTarget, secondaryTarget)
                || isBypassWaypointClear(origin, anchor.add(right.scale(BYPASS_LATERAL_FAR)), primaryTarget, secondaryTarget)
                || isBypassWaypointClear(origin, anchor.subtract(right.scale(BYPASS_LATERAL_FAR)), primaryTarget, secondaryTarget)
                || isBypassWaypointClear(origin, anchor.add(right.scale(BYPASS_DIAG_SIDE)).add(0.0, BYPASS_DIAG_UP, 0.0), primaryTarget, secondaryTarget)
                || isBypassWaypointClear(origin, anchor.subtract(right.scale(BYPASS_DIAG_SIDE)).add(0.0, BYPASS_DIAG_UP, 0.0), primaryTarget, secondaryTarget);
    }

    private boolean isBypassWaypointClear(Vec3 origin, Vec3 waypoint, Vec3 primaryTarget, Vec3 secondaryTarget) {
        if (!clearRay(origin, waypoint)) {
            return false;
        }
        return clearRay(waypoint, primaryTarget)
                || (!secondaryTarget.equals(primaryTarget) && clearRay(waypoint, secondaryTarget));
    }

    private boolean clearRay(Vec3 from, Vec3 to) {
        if (from.distanceToSqr(to) < 1.0E-4) {
            return true;
        }
        return level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    private void rememberEngaged(LivingEntity candidate) {
        long now = level().getGameTime();
        UUID id = candidate.getUUID();
        engagedMemory.put(id, now + COMBAT_MEMORY_TICKS);
        if (senseCacheTick == now) {
            senseCache.put(id, Boolean.TRUE);
        }
    }

    private void rememberEngagedIfAbsent(LivingEntity candidate) {
        long now = level().getGameTime();
        UUID id = candidate.getUUID();
        Long expire = engagedMemory.get(id);
        if (expire == null || expire < now) {
            engagedMemory.put(id, now + COMBAT_MEMORY_TICKS);
            if (senseCacheTick == now) {
                senseCache.put(id, Boolean.TRUE);
            }
        }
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
            return new TargetChoice(assist, CombatMode.ASSIST, false);
        }

        // Tier 3: Sweep — balance blade travel distance, owner proximity, and owner view/crosshair focus.
        if (candidates.isEmpty()) return null;
        boolean canPhase = hasAttunement(BladeAttunement.LUCERNA);
        Vec3 ownerEye = owner.getEyePosition();
        Vec3 ownerLook = owner.getLookAngle();
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (var candidate : candidates) {
            double score = sweepScore(owner, ownerEye, ownerLook, canPhase, candidate);
            if (score >= bestScore) continue;
            if (!canPhase && !clearPath(position(), candidate.getBoundingBox().getCenter())) {
                score += 6.0;
                if (score >= bestScore) continue;
            }
            bestScore = score;
            best = candidate;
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
        // Dark Twin rifts across any distance > 6 blocks in constant time: keep local-cluster melee
        // cleanup cheap (<= 6), cap long-distance travel cost flat, and lighten owner-tether weight.
        double score = isDarkTwin()
                ? (Math.min(bladeDist, RIFT_TRAVEL_EQUIV_DIST) + DARK_OWNER_DISTANCE_WEIGHT * ownerDist)
                : (bladeDist + OWNER_DISTANCE_WEIGHT * ownerDist);
        score *= viewPriorityFactor(owner, ownerEye, ownerLook, canPhase, candidate, bladeDist);
        if (candidate.getUUID().equals(lastStruckTargetId)) score *= 0.65;
        if (isDarkTwin()) {
            var bindings = AstralBladeBindings.get(owner.serverLevel().getServer());
            var whiteSword = bindings.getActiveEntity(bindings.getBlade(owner.getUUID()));
            if (whiteSword != null && whiteSword.currentTargetId() == candidate.getId()) {
                score *= 1.45;
            }
        }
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
        boolean inSight = dot > 0.0 && clearRay(ownerEye, candidate.getEyePosition());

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
        return valid && distanceToSqr(candidate) <= LOCAL_HOVER_RANGE * LOCAL_HOVER_RANGE;
    }

    @Nullable
    private LivingEntity findGuardAnchor(ServerLevel level, ServerPlayer owner) {
        LivingEntity recentAttacker = recentOwnerAttacker(owner, GUARD_RECENT_HURT_TICKS);
        double radius = guardRadius();
        double radiusSqr = radius * radius;
        var guardPool = level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(radius),
                candidate -> owner.distanceToSqr(candidate) <= radiusSqr && canTarget(owner, candidate));
        if (recentAttacker != null && !guardPool.contains(recentAttacker)) {
            guardPool = new ArrayList<>(guardPool);
            guardPool.add(recentAttacker);
        }
        return guardPool.isEmpty() ? null : pickBestGuard(owner, guardPool, recentAttacker);
    }

    @Nullable
    private LivingEntity findNextAnchor(ServerLevel level, ServerPlayer owner) {
        // Strictly follow Guard > Assist > Sweep so cooldown turnaround never contradicts combat tier priority.
        LivingEntity guard = findGuardAnchor(level, owner);
        if (guard != null && distanceToSqr(guard) <= LOCAL_HOVER_RANGE * LOCAL_HOVER_RANGE) {
            return guard;
        }
        return findLocalHoverTarget(level, owner);
    }

    private boolean hasReadyLocalTarget(ServerLevel level, ServerPlayer owner) {
        return findNextAnchor(level, owner) != null;
    }

    @Nullable
    private LivingEntity findLocalHoverTarget(ServerLevel level, ServerPlayer owner) {
        LivingEntity assist = AstralBladeCombat.ownerAssistTarget(owner);
        if (assist != null && canHoverToward(owner, assist)) return assist;
        double rangeSqr = LOCAL_HOVER_RANGE * LOCAL_HOVER_RANGE;
        var nearby = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(LOCAL_HOVER_RANGE),
                candidate -> distanceToSqr(candidate) <= rangeSqr && canTarget(owner, candidate));
        boolean canPhase = hasAttunement(BladeAttunement.LUCERNA);
        Vec3 ownerEye = owner.getEyePosition();
        Vec3 ownerLook = owner.getLookAngle();
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (var candidate : nearby) {
            double score = sweepScore(owner, ownerEye, ownerLook, canPhase, candidate);
            if (score >= bestScore) continue;
            if (!canPhase && !clearPath(position(), candidate.getBoundingBox().getCenter())) {
                score += 6.0;
                if (score >= bestScore) continue;
            }
            bestScore = score;
            best = candidate;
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
            double effectiveRange = targetRange();
            if (entityData.get(SOVEREIGN)) {
                effectiveRange = Math.max(effectiveRange,
                        AstralBladeBindings.get(level.getServer()).darkTwinStats(owner).targetRange());
            }
            double highlightRange = effectiveRange + LUCERNA_HIGHLIGHT_EXTRA_RANGE;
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

    private Vec3 strikeDirection(Vec3 offset) {
        if (offset.lengthSqr() > 1.0E-6) {
            return offset.normalize();
        }
        Vec3 look = getLookAngle();
        return look.lengthSqr() > 1.0E-6 ? look.normalize() : new Vec3(0, 0, 1);
    }

    private void strike(ServerLevel level, ServerPlayer owner, LivingEntity victim) {
        if (isDarkTwin() && !isEcho() && pierceChain == null && maybeBeginRiftToTarget(level, owner, victim)) {
            return;
        }
        Vec3 from = position();
        Vec3 aim = victim.getBoundingBox().getCenter();
        Vec3 offset = aim.subtract(from);
        Vec3 direction = strikeDirection(offset);
        face(direction);
        entityData.set(STRIKING, true);
        if (!isEcho()) {
            entityData.set(VISUAL_TARGET, victim.getId());
            if ((strikeTicks == 0 || strikeTicks % 6 == 0) && isLucernaWallTarget(owner, victim)) {
                sendTrailPulse(level, BladeAttunement.LUCERNA);
            }
        }

        double speed = isEcho()
                ? Math.min(ECHO_DASH_START + echoDashTicks++ * ECHO_DASH_ACCELERATION, ECHO_DASH_MAX_SPEED)
                : strikeSpeed();
        double distToTarget = offset.length();
        Vec3 next = from.add(direction.scale(Math.min(distToTarget, speed)));
        if (isEcho() && !clearPath(from, next)) {
            finishStrike();
            return;
        }
        if (pierceChain != null && pierceChain.linkPending) {
            BladeVisualEffect.send(level, BladeVisualEffect.Kind.BOOTES_LINK, from, victim.getId(), getId());
            float chainPitch = Math.min(1.55F, 0.96F + pierceChain.targetsHit.size() * 0.09F);
            SoundsAA.play(level, getX(), getY(), getZ(),
                    SoundsAA.ASTRAL_BLADE_BOOTES, SoundSource.PLAYERS, 0.70F, chainPitch);
            pierceChain.linkPending = false;
            pierceChain.outlinedTarget = victim.getId();
        }
        if (!isEcho()) {
            pierceAlongPath(level, owner, from, next, victim);
        }
        flightVelocity = next.subtract(from);
        setPos(next);
        if (distToTarget <= speed) {
            clearChainOutline();
            if (isEcho()) {
                if (AstralBladeCombat.hit(this, owner, victim)
                        && ECHO_SLASH_COOLDOWN.tryAcquire(owner.getUUID(), level.getGameTime(), 2)) {
                    SoundsAA.play(level, aim.x, aim.y, aim.z,
                            SoundsAA.ASTRAL_BLADE_SLASH, SoundSource.PLAYERS,
                            0.36F, 1.22F + random.nextFloat() * 0.14F);
                }
                finishStrike();
                return;
            }
            passHitTargets.add(victim.getUUID());
            if (applyBladeHit(level, owner, victim, aim)) {
                lastStruckTargetId = victim.isAlive() ? victim.getUUID() : null;
                if (isAerialCleaveReady(level)) {
                    LivingEntity cleaveAnchor = selectAerialCleaveAnchor(level, owner,
                            victim.isAlive() ? victim : findLocalHoverTarget(level, owner));
                    if (cleaveAnchor != null) {
                        rememberEngaged(cleaveAnchor);
                        beginAerialCleave(level, owner, cleaveAnchor);
                        return;
                    }
                }
                if (hasAttunement(BladeAttunement.BOOTES) && continuePiercing(level, owner, victim, aim)) {
                    return;
                }
                boolean keepFollowUp = victim.isAlive() && stats.cooldown() <= 10
                        && (pierceChain == null || pierceChain.targetsHit.size() == 1);
                CombatMode preservedMode = combatMode;
                double carry = Math.max(0.0, speed - distToTarget);
                beginPassThrough(level, owner, victim, aim, direction, speed, carry,
                        preservedMode, keepFollowUp ? victim : null);
                return;
            }
            finishStrike();
        }
    }

    private boolean applyBladeHit(ServerLevel level, ServerPlayer owner, LivingEntity victim, Vec3 impact) {
        if (!AstralBladeCombat.hit(this, owner, victim)) {
            return false;
        }
        long now = level.getGameTime();
        if (isLucernaWallTarget(owner, victim)) {
            sendTrailPulse(level, BladeAttunement.LUCERNA);
        }
        if (BladeLucernaTargets.canSend(owner)) {
            new BladeVisualEffect(BladeVisualEffect.Kind.LUCERNA_HIT, victim.getId(), impact, getId(), 0).sendEffect(owner);
            if (hasAttunement(BladeAttunement.LUCERNA) && CooldownTracker.ready(now, lastLucernaSoundTick, 12)) {
                lastLucernaSoundTick = now;
                SoundsAA.playPersonal(owner, SoundsAA.ASTRAL_BLADE_LUCERNA, SoundSource.PLAYERS,
                        0.46F, 0.96F + random.nextFloat() * 0.12F);
            }
        }
        if (now != lastSlashSoundTick) {
            lastSlashSoundTick = now;
            SoundsAA.play(level, impact.x, impact.y, impact.z,
                    SoundsAA.ASTRAL_BLADE_SLASH, SoundSource.PLAYERS,
                    0.64F, 0.94F + random.nextFloat() * 0.14F);
        }
        level.sendParticles(ParticleTypes.END_ROD, impact.x, impact.y, impact.z, 3, 0.15, 0.20, 0.15, 0.012);
        rememberEngagedIfAbsent(victim);
        spawnEcho(level, owner, victim, impact);
        return true;
    }

    private void pierceAlongPath(ServerLevel level, ServerPlayer owner, Vec3 from, Vec3 to,
                                 @Nullable LivingEntity skipTarget) {
        Vec3 segment = to.subtract(from);
        double segLenSqr = segment.lengthSqr();
        if (segLenSqr < 1.0E-8 || !AstralBladeCombat.canAffordStrike(owner)) {
            return;
        }
        AABB sweep = new AABB(from, to).inflate(PIERCE_SWEEP_INFLATE);
        var candidates = level.getEntitiesOfClass(LivingEntity.class, sweep,
                candidate -> canPierceCollateral(owner, candidate, skipTarget));
        if (candidates.isEmpty()) {
            return;
        }
        var hitOrder = new ArrayList<CollateralHit>(candidates.size());
        for (var candidate : candidates) {
            AABB box = candidate.getBoundingBox().inflate(PIERCE_SWEEP_INFLATE);
            Vec3 hitPoint;
            if (box.contains(from)) {
                hitPoint = from;
            } else {
                var clipped = box.clip(from, to);
                if (clipped.isEmpty()) continue;
                hitPoint = clipped.get();
            }
            Vec3 center = candidate.getBoundingBox().getCenter();
            double progress = hitPoint.subtract(from).dot(segment) / segLenSqr;
            hitOrder.add(new CollateralHit(candidate, center, progress));
        }
        if (hitOrder.size() > 1) {
            hitOrder.sort((a, b) -> Double.compare(a.progress(), b.progress()));
        }
        for (var hit : hitOrder) {
            if (!AstralBladeCombat.canAffordStrike(owner)) break;
            LivingEntity victim = hit.entity();
            if (!victim.isAlive() || !passHitTargets.add(victim.getUUID())) continue;
            applyBladeHit(level, owner, victim, hit.impact());
        }
    }

    private boolean canPierceCollateral(ServerPlayer owner, LivingEntity candidate, @Nullable LivingEntity skipTarget) {
        if (candidate == skipTarget || !candidate.isAlive() || passHitTargets.contains(candidate.getUUID())) {
            return false;
        }
        if (!canSenseTarget(owner, candidate)) {
            return false;
        }
        return isHostileTo(owner, candidate)
                || (candidate == AstralBladeCombat.ownerAssistTarget(owner) && canAssistTarget(owner, candidate));
    }

    private void beginPassThrough(ServerLevel level, ServerPlayer owner, LivingEntity victim, Vec3 impact,
                                  Vec3 strikeDir, double initialSpeed, double carryDistance,
                                  CombatMode preservedMode, @Nullable LivingEntity nextFollowUp) {
        clearChainOutline();
        target = null;
        pierceChain = null;
        guardIntercept = false;
        hoverNextTarget = null;
        turnaround = null;
        strikeTicks = 0;
        idleScanDelay = 0;
        combatMode = preservedMode;
        followUp = nextFollowUp;
        startAttackCooldown();

        double horiz = strikeDir.horizontalDistance();
        double halfExtent = Math.min(PASS_THROUGH_MAX_BODY_HALF,
                Math.hypot(horiz * victim.getBbWidth() * 0.5, Math.abs(strikeDir.y) * victim.getBbHeight() * 0.5));
        double clearance = Mth.clamp(PASS_THROUGH_MIN_CLEARANCE + 0.025 * attackCooldown,
                PASS_THROUGH_MIN_CLEARANCE, PASS_THROUGH_MAX_CLEARANCE) * (0.88 + random.nextDouble() * 0.28);
        // Give a killing blow a slightly longer follow-through so the slash finishes gracefully before banking home.
        if (!victim.isAlive()) {
            clearance += 0.45;
        }
        double desiredDist = halfExtent + clearance;

        ExitTrajectory exit = computePassThroughExit(owner, impact, strikeDir, desiredDist);
        if (exit.distance() <= 0.12) {
            flightVelocity = exit.direction().scale(Math.max(PASS_THROUGH_MIN_SPEED, initialSpeed * 0.8));
            finishPassThroughAndTurn(level, owner, exit.direction());
            return;
        }

        double clearBodyDist = Math.min(exit.distance(), halfExtent + 0.65);
        passThrough = new PassThrough(impact, exit.direction(), exit.distance(), initialSpeed, clearBodyDist);
        face(exit.direction());
        entityData.set(STRIKING, true);
        flightVelocity = exit.direction().scale(initialSpeed);

        if (carryDistance > 0.05) {
            double carry = Math.min(carryDistance, exit.distance() * 0.55);
            Vec3 afterHit = impact.add(exit.direction().scale(carry));
            pierceAlongPath(level, owner, impact, afterHit, victim);
            setPos(afterHit);
            passThrough.traveled += carry;
        }
    }

    private void tickPassThrough(ServerLevel level, ServerPlayer owner) {
        PassThrough state = passThrough;
        if (state == null) return;
        Vec3 from = position();
        // Gently pitch steep downward dives upward over multiple ticks instead of a hard kink on impact.
        if (state.direction.y < -0.14 && state.direction.horizontalDistance() > 0.08
                && clipPassThroughDistance(from, state.direction, 1.35) < 1.15) {
            Vec3 leveled = new Vec3(state.direction.x, 0.06, state.direction.z).normalize();
            state.direction = state.direction.lerp(leveled, 0.28).normalize();
        }
        double remaining = Math.max(0.0, state.targetDistance - state.traveled);
        double step = Math.min(remaining, Math.max(PASS_THROUGH_MIN_SPEED, state.speed));
        Vec3 next = from.add(state.direction.scale(step));
        double maxFromOwner = targetRange() + 3.5;
        if (next.distanceToSqr(owner.position()) > maxFromOwner * maxFromOwner) {
            Vec3 clamped = owner.position().add(next.subtract(owner.position()).normalize().scale(maxFromOwner));
            step = clamped.distanceTo(from);
            next = clamped;
            remaining = step;
        }
        turnToward(state.direction, 0.65F);
        pierceAlongPath(level, owner, from, next, null);
        flightVelocity = next.subtract(from);
        setPos(next);
        state.traveled += step;
        state.speed = Math.max(PASS_THROUGH_MIN_SPEED, state.speed * PASS_THROUGH_DRAG);
        state.ticks++;
        if (remaining <= step + 0.05 || state.ticks >= MAX_PASS_THROUGH_TICKS) {
            finishPassThroughAndTurn(level, owner, state.direction);
        }
    }

    private void finishPassThroughAndTurn(ServerLevel level, ServerPlayer owner, Vec3 exitDir) {
        boolean keepFollowUp = canKeepFollowUp(owner);
        LivingEntity guardAnchor = findGuardAnchor(level, owner);
        if (guardAnchor != null && combatMode != CombatMode.GUARD) {
            combatMode = CombatMode.GUARD;
            followUp = null;
            if (attackCooldown > 0 && distanceToSqr(guardAnchor) <= LOCAL_HOVER_RANGE * LOCAL_HOVER_RANGE) {
                endPassThrough(true);
                beginTurnaround(owner, guardAnchor, exitDir, attackCooldown);
            } else {
                endPassThrough(attackCooldown <= 0);
            }
            return;
        }
        LivingEntity anchor = keepFollowUp ? followUp
                : guardAnchor != null && distanceToSqr(guardAnchor) <= LOCAL_HOVER_RANGE * LOCAL_HOVER_RANGE
                ? guardAnchor : findLocalHoverTarget(level, owner);
        boolean keepPose = keepFollowUp || (anchor != null && attackCooldown > 0);
        endPassThrough(keepPose);
        if (attackCooldown <= 0) {
            return;
        }
        if (anchor != null) {
            beginTurnaround(owner, anchor, exitDir, attackCooldown);
            if (turnaround == null && !keepFollowUp) {
                entityData.set(STRIKING, false);
                entityData.set(VISUAL_TARGET, -1);
            }
        }
    }

    private void beginTurnaround(ServerPlayer owner, LivingEntity anchor, Vec3 entryDir, int duration) {
        if (duration <= 0) {
            return;
        }
        rememberEngagedIfAbsent(anchor);
        Vec3 anchorCenter = anchor.getBoundingBox().getCenter();
        Vec3 q0 = position().subtract(anchorCenter);
        Vec3 dir = entryDir.lengthSqr() > 1.0E-6 ? entryDir.normalize() : strikeDirection(q0);
        if (duration < MIN_TURNAROUND_TICKS) {
            // Very short cooldown (1-3 ticks): smoothly coast and bank toward the next target instead of jumping a cubic arc.
            turnaround = Turnaround.shortCoast(anchor, dir, duration, Math.min(0.65, strikeSpeed() * 0.45));
            entityData.set(STRIKING, true);
            entityData.set(VISUAL_TARGET, anchor.getId());
            return;
        }
        Vec3 horizDir = new Vec3(dir.x, 0.0, dir.z);
        if (horizDir.lengthSqr() < 0.04) {
            double yawRad = Math.toRadians(getYRot());
            horizDir = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
        } else {
            horizDir = horizDir.normalize();
        }
        Vec3 right = new Vec3(-horizDir.z, 0.0, horizDir.x);

        double arcScale = Mth.clamp(duration / 14.0, 0.45, 1.35);
        // Keep azimuth in 32-95 deg so curves sweep cleanly outside the target hitbox without crossing back through it mid-cooldown.
        double swingRad = Math.toRadians(32.0 + random.nextDouble() * 63.0);
        double distScale = 0.86 + random.nextDouble() * 0.32;
        double handleScale = 0.86 + random.nextDouble() * 0.32;
        double endElevation = Mth.lerp(random.nextDouble(), -0.08, 0.85);
        double midLiftScale = 0.65 + random.nextDouble() * 0.70;
        int preferredSign = random.nextFloat() < 0.72F ? turnSign : -turnSign;
        // Near the outer edge of targeting range, prefer curving back inward toward the owner's side.
        if (anchorCenter.distanceToSqr(owner.position()) > Mth.square(targetRange() * 0.60)) {
            double inwardDot = right.dot(owner.position().subtract(anchorCenter));
            if (Math.abs(inwardDot) > 0.25) {
                preferredSign = inwardDot >= 0.0 ? 1 : -1;
            }
        }

        int chosenSign = preferredSign;
        Turnaround candidate = buildTurnaround(owner, anchor, anchorCenter, q0, dir, right.scale(chosenSign),
                arcScale, duration, swingRad, distScale, handleScale, endElevation, midLiftScale, false, false);
        if (candidate == null) {
            chosenSign = -preferredSign;
            candidate = buildTurnaround(owner, anchor, anchorCenter, q0, dir, right.scale(chosenSign),
                    arcScale, duration, swingRad, distScale, handleScale, endElevation, midLiftScale, false, false);
        }
        if (candidate == null) {
            chosenSign = preferredSign;
            candidate = buildTurnaround(owner, anchor, anchorCenter, q0, dir, right.scale(chosenSign),
                    arcScale * 0.55, duration, swingRad, distScale, handleScale, Math.max(0.45, endElevation), midLiftScale,
                    true, false);
        }
        if (candidate == null) {
            // All open-air arcs touch blocks; allow phasing through walls while preferring the side with more open air.
            Turnaround firstArc = buildTurnaround(owner, anchor, anchorCenter, q0, dir, right.scale(preferredSign),
                    arcScale, duration, swingRad, distScale, handleScale, endElevation, midLiftScale, false, true);
            Turnaround otherArc = buildTurnaround(owner, anchor, anchorCenter, q0, dir, right.scale(-preferredSign),
                    arcScale, duration, swingRad, distScale, handleScale, endElevation, midLiftScale, false, true);
            if (firstArc != null && otherArc != null) {
                if (countClearSegments(anchorCenter, otherArc) > countClearSegments(anchorCenter, firstArc)) {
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
            candidate = Turnaround.shortCoast(anchor, dir, duration, Math.min(0.55, strikeSpeed() * 0.40));
        }
        turnSign = -chosenSign;
        turnaround = candidate;
        entityData.set(STRIKING, true);
        entityData.set(VISUAL_TARGET, anchor.getId());
    }

    private int countClearSegments(Vec3 anchorCenter, Turnaround arc) {
        int clear = 0;
        Vec3 prev = anchorCenter.add(arc.q0);
        for (int i = 1; i <= 4; i++) {
            Vec3 sample = anchorCenter.add(evalCubic(arc.q0, arc.q1, arc.q2, arc.q3, i / 4.0));
            if (clearPath(prev, sample)) clear++;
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
            // Switching to a farther cluster member: bank smoothly toward its approaching flank.
            Vec3 approachDir = q0.scale(1.0 / distToAnchor);
            double maxCruise = duration * Math.min(0.85, strikeSpeed() * 0.72);
            double endDist = Math.max(launchDist, distToAnchor - maxCruise * 0.75);
            double flank = Math.min(1.9, launchDist * (0.30 + 0.30 * Math.sin(swingRad)));
            q3 = approachDir.scale(endDist)
                    .add(side.scale(flank))
                    .add(0.0, endY, 0.0);
        } else {
            // End at a varied 3D azimuth & elevation around the target so each strike enters from a fresh angle.
            double backCos = Math.cos(swingRad);
            double sideSin = Math.sin(swingRad);
            Vec3 horizExit = new Vec3(dir.x, 0.0, dir.z);
            Vec3 flatDir = horizExit.lengthSqr() > 0.04 ? horizExit.normalize() : new Vec3(-side.z, 0.0, side.x);
            q3 = flatDir.scale(launchDist * backCos)
                    .add(side.scale(launchDist * (highLoop ? sideSin * 0.65 : sideSin)))
                    .add(0.0, endY, 0.0);
        }
        Vec3 q3Dir = q3.lengthSqr() > 1.0E-6 ? q3.normalize() : side;

        // Preserve exact G1 tangent continuity at both ends:
        // Q1 lies strictly along entry `dir` (matched to exit speed) and Q2 lies strictly behind Q3 along `q3Dir`
        // so entering from PassThrough and diving into the next strike have zero polygonal kinks.
        double exitSpeed = Math.max(PASS_THROUGH_MIN_SPEED, flightVelocity.length());
        double handleOut = Mth.clamp(exitSpeed * duration / 3.0, 1.35, 3.60) * handleScale;
        double handleIn = Mth.clamp(strikeSpeed() * duration / 3.0, 1.45, 3.75) * handleScale;

        double tetherLimit = targetRange() + 3.5;
        Vec3 ownerPos = owner.position();
        q3 = clampRelativeToOwner(ownerPos, anchorCenter, q3, tetherLimit);
        q3Dir = q3.lengthSqr() > 1.0E-6 ? q3.normalize() : side;

        Vec3 q1 = scaleRayInsideTether(ownerPos, anchorCenter, q0, dir, handleOut, tetherLimit);
        Vec3 q2 = scaleRayInsideTether(ownerPos, anchorCenter, q3, q3Dir, handleIn, tetherLimit);

        if (!allowPhasing) {
            Vec3 prev = anchorCenter.add(q0);
            for (int i = 1; i <= 4; i++) {
                double u = i / 4.0;
                Vec3 sample = anchorCenter.add(evalCubic(q0, q1, q2, q3, u));
                if (!clearPath(prev, sample)) {
                    return null;
                }
                prev = sample;
            }
        }
        return new Turnaround(anchor, anchorCenter, q0, q1, q2, q3, duration);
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

    private boolean tickTurnaround(ServerLevel level, ServerPlayer owner) {
        Turnaround state = turnaround;
        if (state == null) return false;
        if (combatMode != CombatMode.GUARD) {
            LivingEntity guard = findGuardAnchor(level, owner);
            if (guard != null) {
                combatMode = CombatMode.GUARD;
                if (guard != state.anchor) {
                    followUp = null;
                    if (attackCooldown > 0 && distanceToSqr(guard) <= LOCAL_HOVER_RANGE * LOCAL_HOVER_RANGE) {
                        Vec3 currentDir = getLookAngle();
                        endTurnaround(true);
                        beginTurnaround(owner, guard, currentDir, attackCooldown);
                        return turnaround != null && tickTurnaround(level, owner);
                    }
                    endTurnaround(false);
                    return false;
                }
            }
        }
        if (!canHoverToward(owner, state.anchor) && !(state.anchor == followUp && canContinueTarget(owner, state.anchor))) {
            Vec3 currentDir = getLookAngle();
            LivingEntity previousAnchor = state.anchor;
            endTurnaround(false);
            followUp = null;
            LivingEntity replacement = findNextAnchor(level, owner);
            if (replacement != null && replacement != previousAnchor && attackCooldown > 0) {
                beginTurnaround(owner, replacement, currentDir, attackCooldown);
                if (turnaround != null) {
                    return tickTurnaround(level, owner);
                }
            }
            return false;
        }

        state.step++;
        Vec3 anchorCenter = state.anchor.getBoundingBox().getCenter();
        if (state.shortCoast) {
            Vec3 toTarget = anchorCenter.subtract(position());
            Vec3 from = position();
            Vec3 next = from.add(state.coastDir.scale(state.coastSpeed));
            double maxFromOwnerSqr = Mth.square(targetRange() + 4.0);
            if (next.distanceToSqr(owner.position()) <= maxFromOwnerSqr) {
                flightVelocity = next.subtract(from);
                setPos(next);
            }
            state.coastSpeed *= 0.62;
            float turnFrac = Mth.clamp(0.45F + 0.35F * (state.step / (float) state.duration), 0.45F, 0.85F);
            turnToward(toTarget, turnFrac);
            if (state.step >= state.duration) {
                endTurnaround(canKeepFollowUp(owner) || attackCooldown <= 1);
            }
            return true;
        }

        double denom = Math.max(1.0, state.duration - 1.0);
        double u = Mth.clamp(state.step / denom, 0.0, 1.0);
        // Smooth the tracked target anchor so 1-block terrain steps/jumps or knockback never inject jagged kinks into the curve.
        double anchorLerp = u > 0.72 ? 0.42 : 0.22;
        state.smoothedAnchor = state.smoothedAnchor.lerp(anchorCenter, anchorLerp);
        Vec3 from = position();
        Vec3 targetPos = state.smoothedAnchor.add(evalCubic(state.q0, state.q1, state.q2, state.q3, u));
        Vec3 delta = targetPos.subtract(from);
        double deltaLenSqr = delta.lengthSqr();
        // Only abort on genuine long-range target teleports (e.g. Enderman); clamp fast Bézier/knockback steps smoothly.
        if (deltaLenSqr > 6.5 * 6.5) {
            endTurnaround(canKeepFollowUp(owner));
            return false;
        }
        double maxMove = Math.max(2.4, strikeSpeed() * 1.65);
        if (deltaLenSqr > maxMove * maxMove) {
            targetPos = from.add(delta.scale(maxMove / Math.sqrt(deltaLenSqr)));
        }
        flightVelocity = targetPos.subtract(from);
        setPos(targetPos);

        Vec3 rawTangent = evalCubicDerivative(state.q0, state.q1, state.q2, state.q3, u);
        Vec3 toTarget = anchorCenter.subtract(targetPos);
        Vec3 aimDir = rawTangent.lengthSqr() > 1.0E-6 ? rawTangent.normalize() : toTarget;
        if (u > 0.72 && toTarget.lengthSqr() > 1.0E-6) {
            double t = Mth.clamp((u - 0.72) / 0.28, 0.0, 1.0);
            double smooth = t * t * (3.0 - 2.0 * t);
            aimDir = aimDir.lerp(toTarget.normalize(), smooth);
        }
        if (aimDir.lengthSqr() > 1.0E-6) {
            turnToward(aimDir, (float) Mth.lerp(u, 0.48, 0.78));
        }
        if (state.step >= state.duration) {
            endTurnaround(canKeepFollowUp(owner) || attackCooldown <= 1);
        }
        return true;
    }

    private void endTurnaround(boolean keepStrikePose) {
        turnaround = null;
        if (!keepStrikePose) {
            entityData.set(STRIKING, false);
            entityData.set(VISUAL_TARGET, -1);
        }
    }

    private static Vec3 evalCubic(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double u) {
        double inv = 1.0 - u;
        double inv2 = inv * inv;
        double u2 = u * u;
        return p0.scale(inv2 * inv)
                .add(p1.scale(3.0 * inv2 * u))
                .add(p2.scale(3.0 * inv * u2))
                .add(p3.scale(u2 * u));
    }

    private static Vec3 evalCubicDerivative(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double u) {
        double inv = 1.0 - u;
        return p1.subtract(p0).scale(3.0 * inv * inv)
                .add(p2.subtract(p1).scale(6.0 * inv * u))
                .add(p3.subtract(p2).scale(3.0 * u * u));
    }

    private boolean canKeepFollowUp(ServerPlayer owner) {
        if (followUp != null && stats.cooldown() <= 10 && canContinueTarget(owner, followUp)) {
            if (combatMode == CombatMode.GUARD) {
                double radiusSqr = Mth.square(guardRadius());
                boolean stillGuard = owner.distanceToSqr(followUp) <= radiusSqr
                        || followUp == recentOwnerAttacker(owner, GUARD_RECENT_HURT_TICKS);
                if (!stillGuard && owner.level() instanceof ServerLevel level
                        && findUrgentGuardTarget(level, owner) != null) {
                    followUp = null;
                    return false;
                }
            }
            return true;
        }
        followUp = null;
        return false;
    }

    private void endPassThrough(boolean keepStrikePose) {
        passThrough = null;
        passHitTargets.clear();
        if (!keepStrikePose) {
            entityData.set(STRIKING, false);
            entityData.set(VISUAL_TARGET, -1);
        }
    }

    private ExitTrajectory computePassThroughExit(ServerPlayer owner, Vec3 impact, Vec3 strikeDir, double desiredDist) {
        // Keep exit direction strictly collinear with strikeDir at impact (zero corner kink);
        // any downward-dive leveling happens gradually across PassThrough ticks.
        double bestDist = desiredDist;
        // Keep the pass-through apex inside the owner's tether radius so edge strikes never trigger teleport return.
        double maxFromOwner = targetRange() + 3.5;
        Vec3 end = impact.add(strikeDir.scale(bestDist));
        if (end.distanceToSqr(owner.position()) > maxFromOwner * maxFromOwner) {
            bestDist = clampDistanceWithinRadius(owner.position(), impact, strikeDir, bestDist, maxFromOwner);
            end = impact.add(strikeDir.scale(bestDist));
        }
        return new ExitTrajectory(strikeDir, end, bestDist);
    }

    private double clipPassThroughDistance(Vec3 origin, Vec3 dir, double maxDist) {
        if (hasAttunement(BladeAttunement.LUCERNA)) {
            return maxDist;
        }
        Vec3 end = origin.add(dir.scale(maxDist));
        HitResult hit = level().clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this));
        if (hit.getType() == HitResult.Type.MISS) {
            return maxDist;
        }
        return Math.max(0.0, hit.getLocation().distanceTo(origin) - 0.22);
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
                        && !passHitTargets.contains(candidate.getUUID())
                        && isWithinPierceRange(impact, candidate)
                        && canTarget(owner, candidate)
                        && (hasAttunement(BladeAttunement.LUCERNA) || canReachFrom(impact, candidate)));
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
        if (target != null) {
            rememberEngaged(target);
        }
        strikeTicks = 0;
        chain.linkPending = target != null;
        return chain.linkPending;
    }

    private boolean isWithinPierceRange(Vec3 impact, LivingEntity candidate) {
        double range = stats.linkRange();
        return candidate.getBoundingBox().getCenter().distanceToSqr(impact) <= range * range;
    }

    private void spawnEcho(ServerLevel level, ServerPlayer owner, LivingEntity victim, Vec3 origin) {
        if (isEcho() || !hasAttunement(BladeAttunement.PELOTRIO)) {
            return;
        }
        int count = BladeCombatStats.roll(stats.echoes(), random);
        EchoVolley group = new EchoVolley(getUUID());
        double start = Math.toRadians(getYRot()) + Math.PI / 2;
        for (int i = 0; i < count; i++) {
            AstralBladeEntity echo = EntitiesAA.ASTRAL_BLADE.get().create(level);
            if (echo == null) continue;
            echo.volley = group;
            echo.echoDelay = i * 2;
            echo.ownerId = owner.getUUID();
            echo.entityData.set(ECHO, true);
            echo.entityData.set(DARK_TWIN, isDarkTwin());
            echo.entityData.set(SOVEREIGN, isSovereign());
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
            sendTrailPulse(level, BladeAttunement.PELOTRIO);
            long now = level.getGameTime();
            if (CooldownTracker.ready(now, lastPelotrioSoundTick, 2)) {
                lastPelotrioSoundTick = now;
                SoundsAA.play(level, origin.x, origin.y, origin.z,
                        SoundsAA.ASTRAL_BLADE_PELOTRIO, SoundSource.PLAYERS,
                        0.66F, 0.95F + random.nextFloat() * 0.12F);
            }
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
                BladeVisualEffect.send(level, BladeVisualEffect.Kind.ECHO_SHATTER,
                        getBoundingBox().getCenter(), getId(), isStriking() ? getId() : -1);
                UUID soundKey = ownerId != null ? ownerId : getUUID();
                if (ECHO_SHATTER_COOLDOWN.tryAcquire(soundKey, level.getGameTime(), 3)) {
                    SoundsAA.play(level, getX(), getY(), getZ(),
                            SoundsAA.ASTRAL_BLADE_ECHO_SHATTER, SoundSource.PLAYERS,
                            0.42F, 1.04F + random.nextFloat() * 0.20F);
                }
            }
            discard();
            return;
        }
        clearChainOutline();
        aerialCleave = null;
        passThrough = null;
        turnaround = null;
        passHitTargets.clear();
        followUp = null;
        hoverNextTarget = null;
        target = null;
        pierceChain = null;
        guardIntercept = false;
        combatMode = CombatMode.SWEEP;
        strikeTicks = 0;
        startAttackCooldown();
        entityData.set(STRIKING, false);
        entityData.set(VISUAL_TARGET, -1);
    }

    private void startAttackCooldown() {
        double cooldown = (stats == null || !Double.isFinite(stats.cooldown())
                ? BladeCombatStats.BASE_ATTACK_COOLDOWN : stats.cooldown()) + cooldownRemainder;
        attackCooldown = (int) Math.floor(cooldown);
        cooldownRemainder = cooldown - attackCooldown;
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

    private void sendTrailPulse(ServerLevel level, BladeAttunement attunement) {
        if (!isEcho()) {
            BladeVisualEffect.send(level, BladeVisualEffect.Kind.TRAIL_PULSE,
                    position(), 1 << attunement.ordinal(), getId());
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

    public boolean isDarkTwin() {
        return entityData.get(DARK_TWIN);
    }

    public boolean isSovereign() {
        return entityData.get(SOVEREIGN);
    }

    public boolean isVoidHidden() {
        return entityData.get(VOID_HIDDEN);
    }

    public int currentTargetId() {
        return target != null && target.isAlive() ? target.getId() : -1;
    }

    private int aerialCleaveCooldownTicks() {
        if (stats == null) return AERIAL_CLEAVE_COOLDOWN_TICKS;
        // Base 4.0s (80t) at Sovereign's 1-layer Vicio baseline; additional Vicio sockets & focus
        // smoothly compress cooldown down toward 2.2s (44t).
        double extraVicio = Math.max(0.0, stats.strength(BladeAttunement.VICIO) - 1.0);
        double reduction = extraVicio / (extraVicio + 1.2);
        return Math.max(AERIAL_CLEAVE_MIN_COOLDOWN_TICKS,
                (int) Math.round(Mth.lerp(reduction, AERIAL_CLEAVE_COOLDOWN_TICKS, AERIAL_CLEAVE_MIN_COOLDOWN_TICKS)));
    }

    private boolean isAerialCleaveReady(ServerLevel level) {
        return !isEcho() && !isDarkTwin() && isSovereign() && aerialCleave == null
                && level.getGameTime() - lastAerialCleaveTick >= aerialCleaveCooldownTicks();
    }

    @Nullable
    private LivingEntity selectAerialCleaveAnchor(ServerLevel level, ServerPlayer owner, @Nullable LivingEntity preferred) {
        double range = targetRange();
        var candidates = level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(range),
                candidate -> canTarget(owner, candidate));
        if (preferred != null && preferred.isAlive() && !candidates.contains(preferred) && canContinueTarget(owner, preferred)) {
            candidates = new ArrayList<>(candidates);
            candidates.add(preferred);
        }
        if (candidates.isEmpty()) return null;
        if (candidates.size() == 1) return candidates.getFirst();

        double directR2 = Mth.square(AERIAL_CLEAVE_RADIUS);
        double pullR2 = Mth.square(AERIAL_CLEAVE_PULL_RADIUS);
        double guardR2 = Mth.square(guardRadius());
        LivingEntity best = candidates.getFirst();
        double bestScore = Double.NEGATIVE_INFINITY;
        for (LivingEntity c : candidates) {
            Vec3 center = c.position();
            int directCount = 0;
            int pullCount = 0;
            for (LivingEntity other : candidates) {
                double d2 = other.position().distanceToSqr(center);
                if (d2 <= directR2) {
                    directCount++;
                } else if (d2 <= pullR2) {
                    pullCount++;
                }
            }
            // Prioritize the densest enemy cluster (direct cleave hits weighted highest, plus pull-in zone).
            double score = directCount * 3.0 + pullCount * 1.2;
            if (c == preferred) score += 0.8;
            if (owner.distanceToSqr(c) <= guardR2) score += 0.5;
            score -= Math.sqrt(distanceToSqr(c)) * 0.02;
            if (score > bestScore) {
                bestScore = score;
                best = c;
            }
        }
        return best;
    }

    private void pullEnemiesTowardCleave(ServerLevel level, ServerPlayer owner, AerialCleave state) {
        Vec3 center = state.targetGround;
        double pullR2 = Mth.square(AERIAL_CLEAVE_PULL_RADIUS);
        var nearby = level.getEntitiesOfClass(LivingEntity.class,
                new AABB(center, center).inflate(AERIAL_CLEAVE_PULL_RADIUS, 7.0, AERIAL_CLEAVE_PULL_RADIUS),
                e -> e.isAlive() && !(e instanceof Player) && !(e instanceof EnderDragon) && !e.isPassenger()
                        && e.position().distanceToSqr(center) <= pullR2
                        && (isHostileTo(owner, e) || (e == state.anchor && canContinueTarget(owner, e))));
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

    private void beginAerialCleave(ServerLevel level, ServerPlayer owner, LivingEntity anchor) {
        lastAerialCleaveTick = level.getGameTime();
        clearChainOutline();
        passThrough = null;
        turnaround = null;
        passHitTargets.clear();
        followUp = null;
        hoverNextTarget = null;
        target = null;
        pierceChain = null;
        guardIntercept = false;
        strikeTicks = 0;

        Vec3 ground = anchor.position();
        aerialCleave = new AerialCleave(anchor, position(), ground);
        entityData.set(STRIKING, true);
        entityData.set(VISUAL_TARGET, anchor.getId());
    }

    private void tickAerialCleave(ServerLevel level, ServerPlayer owner) {
        AerialCleave state = aerialCleave;
        if (state == null) return;
        if (state.anchor != null && state.anchor.isAlive() && state.anchor.level() == level
                && owner.distanceToSqr(state.anchor) <= Mth.square(targetRange() + 6.0)) {
            state.targetGround = state.anchor.position();
        }
        Vec3 apex = state.targetGround.add(0.0, AERIAL_CLEAVE_HEIGHT, 0.0);
        state.ticks++;
        int chargeEnd = AERIAL_CLEAVE_ASCEND_TICKS + AERIAL_CLEAVE_CHARGE_TICKS;
        int slamEnd = chargeEnd + AERIAL_CLEAVE_SLAM_TICKS;

        if (state.ticks <= AERIAL_CLEAVE_ASCEND_TICKS) {
            double t = state.ticks / (double) AERIAL_CLEAVE_ASCEND_TICKS;
            double inv = 1.0 - t;
            double ease = 1.0 - inv * inv * inv;
            Vec3 next = state.startPos.lerp(apex, ease);
            Vec3 step = next.subtract(position());
            flightVelocity = step;
            setPos(next);
            turnToward(state.targetGround.subtract(next), 0.75F);
            if (state.ticks == AERIAL_CLEAVE_ASCEND_TICKS) {
                BladeVisualEffect.sendRadius(level, BladeVisualEffect.Kind.AERIAL_CLEAVE_CHARGE,
                        apex, state.anchor != null ? state.anchor.getId() : -1, getId(), AERIAL_CLEAVE_RADIUS);
            }
            return;
        }

        if (state.ticks <= chargeEnd) {
            double ct = (state.ticks - AERIAL_CLEAVE_ASCEND_TICKS) / (double) AERIAL_CLEAVE_CHARGE_TICKS;
            Vec3 poised = apex.add(0.0, 0.35 * Math.sin(ct * Math.PI * 0.5), 0.0);
            flightVelocity = poised.subtract(position());
            setPos(poised);
            setXRot(Mth.lerp(0.65F, getXRot(), 89.0F));
            setYRot((getYRot() + 28.0F) % 360.0F);
            pullEnemiesTowardCleave(level, owner, state);
            return;
        }

        double st = (state.ticks - chargeEnd) / (double) AERIAL_CLEAVE_SLAM_TICKS;
        double slamEase = st * st;
        Vec3 slamEndPos = state.targetGround.add(0.0, 0.55, 0.0);
        Vec3 next = apex.lerp(slamEndPos, slamEase);
        flightVelocity = next.subtract(position());
        setPos(next);
        setXRot(89.0F);

        if (state.ticks >= slamEnd) {
            Vec3 impact = state.targetGround.add(0.0, 0.35, 0.0);
            BladeVisualEffect.sendRadius(level, BladeVisualEffect.Kind.AERIAL_CLEAVE_IMPACT,
                    impact, -1, getId(), AERIAL_CLEAVE_RADIUS);
            SoundsAA.play(level, impact.x, impact.y, impact.z,
                    SoundsAA.ASTRAL_BLADE_CLEAVE, SoundSource.PLAYERS,
                    0.96F, 0.94F + random.nextFloat() * 0.12F);
            double rSqr = Mth.square(AERIAL_CLEAVE_RADIUS);
            var victims = level.getEntitiesOfClass(LivingEntity.class,
                    new AABB(impact, impact).inflate(AERIAL_CLEAVE_RADIUS),
                    e -> e.isAlive() && e.getBoundingBox().getCenter().distanceToSqr(impact) <= rSqr
                            && (isHostileTo(owner, e) || (e == state.anchor && canContinueTarget(owner, e))));
            for (LivingEntity victim : victims) {
                if (AstralBladeCombat.hit(this, owner, victim, ModConfigAA.sovereignCleaveDamageMultiplier())) {
                    rememberEngagedIfAbsent(victim);
                }
            }
            aerialCleave = null;
            lastAerialCleaveTick = level.getGameTime();
            entityData.set(STRIKING, false);
            entityData.set(VISUAL_TARGET, -1);
            attackCooldown = Math.max(4, Math.min(8, (int) Math.ceil(stats.cooldown())));
            idleScanDelay = 0;
        }
    }

    private boolean maybeBeginRiftToTarget(ServerLevel level, ServerPlayer owner, LivingEntity victim) {
        if (!isDarkTwin() || riftTransition != null) return false;
        double distSqr = position().distanceToSqr(victim.getBoundingBox().getCenter());
        if (distSqr <= RIFT_BLINK_MIN_DIST * RIFT_BLINK_MIN_DIST) return false;
        Vec3 arrival = computeRiftArrivalPos(owner, victim);
        beginRiftTravel(level, victim, arrival);
        return true;
    }

    private void moveOrRiftToOrbit(ServerLevel level, ServerPlayer owner, Vec3 orbitDestination) {
        double distSqr = position().distanceToSqr(orbitDestination);
        if (riftTransition == null && distSqr > RIFT_ORBIT_RETURN_DIST * RIFT_ORBIT_RETURN_DIST) {
            beginRiftTravel(level, null, orbitDestination);
            return;
        }
        moveReturnToOrbit(orbitDestination, RETURN_SPEED);
    }

    private void beginRiftTravel(ServerLevel level, @Nullable LivingEntity targetEntity, Vec3 initialArrival) {
        clearChainOutline();
        passThrough = null;
        turnaround = null;
        followUp = null;
        pierceChain = null;
        Vec3 start = position();
        Vec3 toDest = initialArrival.subtract(start);
        Vec3 dir = toDest.lengthSqr() > 1.0E-4 ? toDest.normalize() : new Vec3(0, 0, 1);
        Vec3 departRift = start.add(dir.scale(1.05));
        riftTransition = RiftTransition.travel(targetEntity, start, departRift, initialArrival);
        entityData.set(VOID_HIDDEN, false);
        entityData.set(STRIKING, true);
        face(dir);
        BladeVisualEffect.send(level, BladeVisualEffect.Kind.RIFT_DEPART, departRift, getId(), getId());
        long now = level.getGameTime();
        if (now - lastRiftSoundTick >= 4) {
            lastRiftSoundTick = now;
            SoundsAA.play(level, departRift.x, departRift.y, departRift.z,
                    SoundsAA.ASTRAL_BLADE_RIFT, SoundSource.PLAYERS,
                    0.56F, 0.90F + random.nextFloat() * 0.12F);
        }
    }

    private void tickRiftTransition(ServerLevel level, ServerPlayer owner) {
        RiftTransition state = riftTransition;
        if (state == null) return;
        state.ticks++;

        switch (state.kind) {
            case VANISH -> {
                if (state.ticks <= 5) {
                    double t = state.ticks / 5.0;
                    Vec3 next = state.startPos.lerp(state.departRiftPos, t * t);
                    flightVelocity = next.subtract(position());
                    setPos(next);
                    face(state.exitDir);
                } else {
                    entityData.set(VOID_HIDDEN, true);
                    entityData.set(STRIKING, false);
                    discard();
                }
            }
            case EMERGE -> {
                int openWait = 5;
                if (state.ticks <= openWait) {
                    entityData.set(VOID_HIDDEN, true);
                    entityData.set(STRIKING, false);
                    return;
                }
                if (state.ticks == openWait + 1) {
                    entityData.set(VOID_HIDDEN, false);
                    if (state.targetEntity != null && state.targetEntity.isAlive() && canContinueTarget(owner, state.targetEntity)) {
                        target = state.targetEntity;
                        state.exitDir = state.targetEntity.getBoundingBox().getCenter().subtract(state.arrivalRiftPos);
                        if (state.exitDir.lengthSqr() > 1.0E-4) state.exitDir = state.exitDir.normalize();
                        entityData.set(STRIKING, true);
                        entityData.set(VISUAL_TARGET, target.getId());
                    }
                    face(state.exitDir);
                }
                int emergeStep = state.ticks - openWait;
                Vec3 endPos = state.arrivalRiftPos.add(state.exitDir.scale(0.85));
                double t = Mth.clamp(emergeStep / (double) RIFT_EMERGE_TICKS, 0.0, 1.0);
                Vec3 next = state.arrivalRiftPos.lerp(endPos, 1.0 - (1.0 - t) * (1.0 - t));
                flightVelocity = next.subtract(position());
                setPos(next);
                face(state.exitDir);
                if (emergeStep >= RIFT_EMERGE_TICKS) {
                    riftTransition = null;
                }
            }
            case TRAVEL -> {
                int voidEnd = RIFT_FLY_IN_TICKS + RIFT_VOID_TICKS;
                int totalEnd = voidEnd + RIFT_EMERGE_TICKS;
                if (state.ticks <= RIFT_FLY_IN_TICKS) {
                    // Fly smoothly INTO the opening departure void rift.
                    double t = state.ticks / (double) RIFT_FLY_IN_TICKS;
                    double ease = t * t;
                    Vec3 next = state.startPos.lerp(state.departRiftPos, ease);
                    flightVelocity = next.subtract(position());
                    setPos(next);
                    turnToward(state.departRiftPos.subtract(state.startPos), 0.75F);
                    if (state.ticks == RIFT_FLY_IN_TICKS) {
                        entityData.set(VOID_HIDDEN, true);
                        entityData.set(STRIKING, false);
                        flightVelocity = Vec3.ZERO;
                    }
                    return;
                }
                if (state.ticks <= voidEnd) {
                    entityData.set(VOID_HIDDEN, true);
                    entityData.set(STRIKING, false);
                    // Halfway through void transit, tear open the arrival rift beside the live target (or mirror orbit).
                    if (state.ticks == RIFT_FLY_IN_TICKS + 2) {
                        boolean ownerRecalling = AstralBladeHandler.isRecallHeld(owner);
                        LivingEntity live = ownerRecalling ? null : state.targetEntity;
                        if (!ownerRecalling && (live == null || !live.isAlive() || !canContinueTarget(owner, live))) {
                            TargetChoice fallback = selectNextTarget(level, owner);
                            live = fallback != null ? fallback.target() : null;
                            state.targetEntity = live;
                        } else if (ownerRecalling) {
                            state.targetEntity = null;
                        }
                        if (live != null) {
                            state.arrivalRiftPos = computeRiftArrivalPos(owner, live);
                            Vec3 aim = live.getBoundingBox().getCenter().subtract(state.arrivalRiftPos);
                            state.exitDir = aim.lengthSqr() > 1.0E-4 ? aim.normalize() : new Vec3(0, 0, 1);
                        } else {
                            state.arrivalRiftPos = orbitPosition(owner);
                            Vec3 look = owner.getLookAngle();
                            state.exitDir = look.lengthSqr() > 1.0E-4 ? look.normalize() : new Vec3(0, 0, 1);
                        }
                        BladeVisualEffect.send(level, BladeVisualEffect.Kind.RIFT_ARRIVE,
                                state.arrivalRiftPos, getId(), getId());
                        long now = level.getGameTime();
                        if (now - lastRiftSoundTick >= 3) {
                            lastRiftSoundTick = now;
                            SoundsAA.play(level, state.arrivalRiftPos.x, state.arrivalRiftPos.y, state.arrivalRiftPos.z,
                                    SoundsAA.ASTRAL_BLADE_RIFT, SoundSource.PLAYERS,
                                    0.60F, 1.04F + random.nextFloat() * 0.14F);
                        }
                    }
                    return;
                }
                if (state.ticks == voidEnd + 1) {
                    setPos(state.arrivalRiftPos);
                    face(state.exitDir);
                    setOldPosAndRot();
                    hasImpulse = true;
                    entityData.set(VOID_HIDDEN, false);
                    if (state.targetEntity != null && state.targetEntity.isAlive() && canContinueTarget(owner, state.targetEntity)) {
                        target = state.targetEntity;
                        strikeTicks = 0;
                        entityData.set(STRIKING, true);
                        entityData.set(VISUAL_TARGET, target.getId());
                    } else {
                        target = null;
                        entityData.set(STRIKING, false);
                        entityData.set(VISUAL_TARGET, -1);
                    }
                }
                int emergeStep = state.ticks - voidEnd;
                Vec3 endPos = state.arrivalRiftPos.add(state.exitDir.scale(0.90));
                double t = Mth.clamp(emergeStep / (double) RIFT_EMERGE_TICKS, 0.0, 1.0);
                Vec3 next = state.arrivalRiftPos.lerp(endPos, 1.0 - (1.0 - t) * (1.0 - t));
                flightVelocity = next.subtract(position());
                setPos(next);
                face(state.exitDir);
                if (state.ticks >= totalEnd) {
                    riftTransition = null;
                }
            }
        }
    }

    private Vec3 computeRiftArrivalPos(ServerPlayer owner, LivingEntity victim) {
        Vec3 center = victim.getBoundingBox().getCenter();
        double baseAngle = random.nextDouble() * Math.TAU;
        double radius = Math.max(1.85, victim.getBbWidth() * 0.5 + 1.55);
        for (int attempt = 0; attempt < 6; attempt++) {
            double angle = baseAngle + attempt * (Math.TAU / 6.0);
            Vec3 candidate = center.add(Math.cos(angle) * radius, 0.45 + random.nextDouble() * 0.45, Math.sin(angle) * radius);
            if (clearPath(candidate, center)) {
                return candidate;
            }
        }
        Vec3 above = center.add(0.0, Math.max(1.3, victim.getBbHeight() * 0.75 + 0.6), 0.0);
        return clearPath(above, center) ? above : center.add(0.0, 0.8, 0.0);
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

    public void beginCoronation(ServerPlayer owner) {
        stopAttunement();
        finishStrike();
        engagedMemory.clear();
        entityData.set(RECALLED, false);
        setPos(orbitPosition(owner));
        setOldPosAndRot();
        ensureTracked(owner.serverLevel(), owner, false);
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
        flightVelocity = step;
        setPos(position().add(step));
    }

    private void moveReturnToOrbit(Vec3 orbitDestination, double maxSpeed) {
        Vec3 from = position();
        Vec3 toDest = orbitDestination.subtract(from);
        double dist = toDest.length();
        if (dist <= 1.35) {
            moveToward(orbitDestination, maxSpeed);
            return;
        }
        // Steer velocity smoothly out of combat momentum into a sweeping tip-first glide back to orbit.
        double desiredSpeed = Mth.clamp(dist * 0.30, 0.32, maxSpeed);
        Vec3 desiredVel = toDest.scale(desiredSpeed / dist);
        double steer = dist > 3.5 ? 0.24 : 0.36;
        flightVelocity = flightVelocity.lengthSqr() < 1.0E-4
                ? desiredVel
                : flightVelocity.lerp(desiredVel, steer);
        double velLen = flightVelocity.length();
        if (velLen > maxSpeed) {
            flightVelocity = flightVelocity.scale(maxSpeed / velLen);
        }
        if (velLen > 0.05) {
            turnToward(flightVelocity, 0.45F);
        }
        setPos(from.add(flightVelocity));
    }

    private void moveRecall(ServerPlayer owner) {
        Vec3 from = position();
        Vec3 presentPos = recallPosition(owner);
        double distToPresent = presentPos.distanceTo(from);
        if (distToPresent <= 0.40) {
            Vec3 step = presentPos.subtract(from).scale(0.45);
            flightVelocity = step;
            setPos(from.add(step));
            setYRot(Mth.rotLerp(0.45F, getYRot(), owner.getYRot()));
            setXRot(Mth.lerp(0.45F, getXRot(), owner.getXRot()));
            return;
        }
        // Swoop tip-first toward a point below the crosshair, then curve gracefully upward into the presentation position.
        Vec3 underPos = limitToOpenSpace(owner, presentPos.add(0.0, -RECALL_UNDER_DROP, 0.0));
        double liftT = 1.0 - Mth.clamp((distToPresent - 0.35) / 1.45, 0.0, 1.0);
        double smoothLift = liftT * liftT * (3.0 - 2.0 * liftT);
        Vec3 waypoint = underPos.lerp(presentPos, smoothLift);

        Vec3 toWaypoint = waypoint.subtract(from);
        double wpDist = toWaypoint.length();
        if (wpDist > 1.0E-4) {
            double desiredSpeed = Mth.clamp(distToPresent * 0.46, 0.24, RECALL_SPEED);
            Vec3 desiredVel = toWaypoint.scale(Math.min(wpDist, desiredSpeed) / wpDist);
            double steer = distToPresent > 2.2 ? 0.30 : 0.46;
            flightVelocity = flightVelocity.lengthSqr() < 1.0E-4
                    ? desiredVel
                    : flightVelocity.lerp(desiredVel, steer);
            double velLen = flightVelocity.length();
            if (velLen > RECALL_SPEED) {
                flightVelocity = flightVelocity.scale(RECALL_SPEED / velLen);
            }
            if (velLen > 0.05) {
                turnToward(flightVelocity, 0.50F);
            }
            setPos(from.add(flightVelocity));
        }
    }

    public boolean isStriking() {
        return entityData.get(STRIKING);
    }

    public boolean isRecalled() {
        return entityData.get(RECALLED);
    }

    @Override
    public boolean isPickable() {
        return !isDarkTwin() && isRecalled() && !isRemoved();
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
        if (GuidingStarRitual.coronationPosition(owner) != null) return InteractionResult.FAIL;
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
        // Echoes and striking/pass-through dashes update every tick on the server; extra smoothing dulls their apex.
        lerpSteps = isEcho() || isStriking() ? Math.min(steps, 1) : steps;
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
        builder.define(DARK_TWIN, false);
        builder.define(SOVEREIGN, false);
        builder.define(VOID_HIDDEN, false);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    private enum CombatMode { GUARD, ASSIST, SWEEP }

    private record TargetChoice(LivingEntity target, CombatMode mode, boolean guardIntercept) {}

    private record CollateralHit(LivingEntity entity, Vec3 impact, double progress) {}

    private record ExitTrajectory(Vec3 direction, Vec3 end, double distance) {}

    private static final class PassThrough {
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
            return ticks >= 1 && position.distanceToSqr(impact) >= clearBodyDistSqr;
        }
    }

    private static final class Turnaround {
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

    private record EchoLaunch(Vec3 origin, Vec3 hover, UUID source) {}

    private static final class AerialCleave {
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

    private enum RiftKind { TRAVEL, EMERGE, VANISH }

    private static final class RiftTransition {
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
            Vec3 d = arrivalRift.subtract(start);
            return new RiftTransition(RiftKind.TRAVEL, target, start, departRift, arrivalRift,
                    d.lengthSqr() > 1.0E-4 ? d.normalize() : new Vec3(0, 0, 1));
        }

        private static RiftTransition emerge(@Nullable LivingEntity target, Vec3 arrivalRift, Vec3 exitDir) {
            return new RiftTransition(RiftKind.EMERGE, target, arrivalRift, arrivalRift, arrivalRift, exitDir);
        }

        private static RiftTransition vanish(Vec3 start, Vec3 portalPos, Vec3 dir) {
            return new RiftTransition(RiftKind.VANISH, null, start, portalPos, portalPos, dir);
        }
    }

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
