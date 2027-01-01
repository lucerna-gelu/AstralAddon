package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.attunement.BladeCombatStats;
import com.fly.astraladdon.common.event.handler.AstralBladeHandler;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.recipe.attunement.BladeAttunementRecipe;
import com.fly.astraladdon.common.util.CooldownTracker;
import com.fly.astraladdon.common.visual.BladeLucernaTargets;
import com.fly.astraladdon.common.visual.BladeVisualEffect;
import com.fly.astraladdon.mixin.AccessorChunkMap;
import com.fly.astraladdon.mixin.AccessorTrackedEntity;
import hellfirepvp.astralsorcery.common.tile.TileAttunementAltar;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class AstralBladeEntity extends Entity {

    public static final double ECHO_DASH_MAX_SPEED = 1.85;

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

    private static final byte WARD_FLASH = 80;
    private static final byte LEECH_FLASH = 81;
    private static final byte BOTH_FLASHES = 82;
    private static final double STRIKE_SPEED = 1.0;
    private static final double GUARD_STRIKE_SPEED_MULTIPLIER = 1.50;
    private static final double PIERCE_SWEEP_INFLATE = 0.28;
    private static final int MAX_STRIKE_TICKS = 30;

    private final AstralBladeTargeting targeting = new AstralBladeTargeting(this);
    private final AstralBladeKinematics kinematics = new AstralBladeKinematics(this);
    private final AstralBladeSovereign sovereign = new AstralBladeSovereign(this);
    private final AstralBladeEchoController echoes = new AstralBladeEchoController(this);
    private final Set<UUID> passHitTargets = new HashSet<>();

    @Nullable
    private UUID ownerId;
    @Nullable
    private LivingEntity target;
    private AstralBladeTargeting.CombatMode combatMode = AstralBladeTargeting.CombatMode.SWEEP;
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
    private BladeCombatStats stats;
    @Nullable
    private PierceChain pierceChain;
    private int lerpSteps;
    private Vec3 lerpPosition = Vec3.ZERO;
    private float lerpYaw;
    private float lerpPitch;
    private long wardFlash = -100L;
    private long leechFlash = -100L;
    private long lastLucernaSoundTick = CooldownTracker.UNSET;
    private long lastSlashSoundTick = CooldownTracker.UNSET;
    private int untrackedTicks;

    public AstralBladeEntity(EntityType<? extends AstralBladeEntity> type, Level level) {
        super(type, level);

        this.noPhysics = true;
        // Client ticks apply network interpolation even when the blade flies offscreen or through walls.
        this.noCulling = level.isClientSide();
    }

    public static void clearSoundCooldowns() {
        AstralBladeEchoController.clearSoundCooldowns();
    }

    public static Vec3 orbitPoint(Player owner, double phaseOffset) {
        return AstralBladeKinematics.orbitPoint(owner, owner.getY(), phaseOffset);
    }

    public static Vec3 orbitPoint(Player owner, double baseY, double phaseOffset) {
        return AstralBladeKinematics.orbitPoint(owner, baseY, phaseOffset);
    }

    static boolean isHostileTo(ServerPlayer owner, LivingEntity candidate) {
        return AstralBladeTargeting.isHostileTo(owner, candidate);
    }

    public void initialize(ServerPlayer owner, UUID bladeId) {
        this.ownerId = owner.getUUID();
        this.entityData.set(VISUAL_OWNER, owner.getId());
        this.entityData.set(DARK_TWIN, false);
        this.entityData.set(SOVEREIGN, AstralBladeBindings.get(owner.serverLevel().getServer()).isCrowned(this.ownerId));
        this.setUUID(bladeId);
        this.kinematics.resetOrbitBaseY(owner);
        this.setPos(this.kinematics.orbitPosition(owner));
    }

    public void initializeDarkTwin(ServerPlayer owner) {
        this.ownerId = owner.getUUID();
        this.entityData.set(VISUAL_OWNER, owner.getId());
        this.entityData.set(DARK_TWIN, true);
        this.entityData.set(SOVEREIGN, true);
        this.kinematics.resetOrbitBaseY(owner);
        ServerLevel level = owner.serverLevel();
        AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
        this.stats = bindings.darkTwinStats(owner);
        this.entityData.set(VISUAL_ATTUNEMENTS, this.stats.mask());

        Vec3 courtyardPos = GuidingStarRitual.courtyardBladePosition(owner, true);
        if (courtyardPos != null) {
            this.entityData.set(VOID_HIDDEN, false);
            this.setPos(courtyardPos);
            this.setOldPosAndRot();
            return;
        }

        Vec3 spawnPos = this.kinematics.orbitPosition(owner);
        Vec3 initialFace = owner.getLookAngle();
        LivingEntity initialTarget = null;
        if (!AstralBladeHandler.isRecallHeld(owner) && this.stats.damage() > 0 && Double.isFinite(this.stats.cooldown())) {
            AstralBladeTargeting.TargetChoice choice = this.targeting.selectNextTarget(level, owner);
            if (choice != null) {
                initialTarget = choice.target();
                this.combatMode = choice.mode();
                this.guardIntercept = choice.guardIntercept();
                this.targeting.rememberEngaged(initialTarget);
                spawnPos = this.sovereign.computeRiftArrivalPos(initialTarget);
                initialFace = initialTarget.getBoundingBox().getCenter().subtract(spawnPos);
            }
        }
        this.entityData.set(VOID_HIDDEN, true);
        Vec3 dir = initialFace.lengthSqr() > 1.0E-4 ? initialFace.normalize() : new Vec3(0, 0, 1);
        this.sovereign.startEmerge(initialTarget, spawnPos, dir);
        this.setPos(spawnPos);
        this.kinematics.face(dir);
        this.setOldPosAndRot();
    }

    public void announceDarkTwinArrival(ServerLevel level) {
        if (!this.isDarkTwin()) return;
        this.sovereign.recordRiftSoundTick(level.getGameTime());
        BladeVisualEffect.send(level, BladeVisualEffect.Kind.RIFT_ARRIVE, this.position(), this.getId(), this.getId());
        SoundsAA.play(level, this.getX(), this.getY(), this.getZ(),
                SoundsAA.ASTRAL_BLADE_RIFT, SoundSource.PLAYERS,
                0.62F, 1.00F + this.random.nextFloat() * 0.14F);
    }

    public void vanishIntoRift() {
        if (this.isRemoved() || this.sovereign.isVanishing()) return;
        if (this.level() instanceof ServerLevel level) {
            this.clearChainOutline();
            this.target = null;
            this.followUp = null;
            this.kinematics.clearManeuvers();
            this.pierceChain = null;
            this.sovereign.startVanish(level);
            return;
        }
        this.discard();
    }

    public boolean returnToOwnerIfTooFar(ServerPlayer owner) {
        double returnRange = (this.stats == null ? BladeCombatStats.BASE_TARGET_RANGE : this.targetRange()) + 5.5;
        if (this.isAttuning() || GuidingStarRitual.courtyardBladePosition(owner, this.isDarkTwin()) != null
                || this.distanceToSqr(owner) <= returnRange * returnRange) {
            return false;
        }

        boolean recalled = AstralBladeHandler.isRecallHeld(owner);
        this.sovereign.clearNonVanishRift();
        this.finishStrike();
        this.targeting.clearEngagedMemory();
        this.kinematics.resetOrbitBaseY(owner);
        this.entityData.set(RECALLED, !this.isDarkTwin() && recalled);
        Vec3 destination = recalled && !this.isDarkTwin()
                ? this.kinematics.recallPosition(owner)
                : this.kinematics.orbitPosition(owner);
        if (this.isDarkTwin() && this.level() instanceof ServerLevel level) {
            Vec3 dir = owner.getLookAngle().lengthSqr() > 1.0E-4 ? owner.getLookAngle().normalize() : new Vec3(0, 0, 1);
            this.setPos(destination);
            this.kinematics.face(dir);
            this.setOldPosAndRot();
            this.hasImpulse = true;
            this.entityData.set(VOID_HIDDEN, true);
            this.sovereign.startEmerge(null, destination, dir);
            this.announceDarkTwinArrival(level);
            return true;
        }
        this.setPos(destination);
        this.setOldPosAndRot();
        this.hasImpulse = true;
        return true;
    }

    public boolean ensureTracked(ServerLevel level, ServerPlayer owner, boolean fromBladeTick) {
        if (this.isRemoved() || owner.connection == null) {
            return false;
        }
        Int2ObjectMap<?> entityMap = ((AccessorChunkMap) level.getChunkSource().chunkMap).astraladdon$getEntityMap();
        Object entry = entityMap.get(this.getId());
        if (entry instanceof AccessorTrackedEntity tracked) {
            this.untrackedTicks = 0;
            if (!tracked.astraladdon$getSeenBy().contains(owner.connection)) {
                tracked.astraladdon$updatePlayers(level.players());
            }
            return true;
        }
        // Respawn if the chunk is ticking this entity yet ChunkMap dropped its tracker entry.
        if (fromBladeTick && ++this.untrackedTicks > 10) {
            this.discard();
            return false;
        }
        return true;
    }

    public double orbitBaseY(Player owner) {
        return this.kinematics.orbitBaseY(owner);
    }

    public double orbitBaseY(Player owner, float partialTick) {
        return this.kinematics.orbitBaseY(owner, partialTick);
    }

    public boolean hasAttunement(BladeAttunement attunement) {
        return this.stats != null && this.stats.count(attunement) > 0;
    }

    public int visualAttunements() {
        return this.entityData.get(VISUAL_ATTUNEMENTS);
    }

    public boolean hasVisualAttunement(BladeAttunement attunement) {
        return (this.visualAttunements() & (1 << attunement.ordinal())) != 0;
    }

    public int visualOwner() {
        return this.entityData.get(VISUAL_OWNER);
    }

    public int visualTarget() {
        return this.entityData.get(VISUAL_TARGET);
    }

    public void flashWardOrLeech(ServerLevel level, boolean ward, boolean leech) {
        if (ward || leech) {
            level.broadcastEntityEvent(this, ward ? (leech ? BOTH_FLASHES : WARD_FLASH) : LEECH_FLASH);
        }
    }

    public float wardFlash(float partialTick) {
        return this.flashAt(this.wardFlash, partialTick);
    }

    public float leechFlash(float partialTick) {
        return this.flashAt(this.leechFlash, partialTick);
    }

    public boolean isEcho() {
        return this.entityData.get(ECHO);
    }

    public boolean isDarkTwin() {
        return this.entityData.get(DARK_TWIN);
    }

    public boolean isSovereign() {
        return this.entityData.get(SOVEREIGN);
    }

    public boolean isVoidHidden() {
        return this.entityData.get(VOID_HIDDEN);
    }

    public int currentTargetId() {
        return this.target != null && this.target.isAlive() ? this.target.getId() : -1;
    }

    public void startAttunement(BlockPos altar) {
        this.finishStrike();
        this.entityData.set(RECALLED, false);
        this.entityData.set(ATTUNEMENT_ALTAR, Optional.of(altar.immutable()));
    }

    public boolean isAttuningAt(BlockPos altar) {
        return altar.equals(this.entityData.get(ATTUNEMENT_ALTAR).orElse(null));
    }

    public boolean isAttuning() {
        return this.entityData.get(ATTUNEMENT_ALTAR).isPresent();
    }

    public void beginCoronation(ServerPlayer owner) {
        this.stopAttunement();
        this.finishStrike();
        this.targeting.clearEngagedMemory();
        this.entityData.set(RECALLED, false);
        this.setPos(this.kinematics.orbitPosition(owner));
        this.setOldPosAndRot();
        this.ensureTracked(owner.serverLevel(), owner, false);
    }

    public void stopAttunement() {
        this.entityData.set(ATTUNEMENT_ALTAR, Optional.empty());
    }

    @Nullable
    public BlockPos attunementAltar() {
        return this.entityData.get(ATTUNEMENT_ALTAR).orElse(null);
    }

    @Nullable
    public BladeAttunementRecipe.Active activeAttunement() {
        BlockPos pos = this.attunementAltar();
        if (pos != null && this.level().getBlockEntity(pos) instanceof TileAttunementAltar altar
                && altar.getTileData().getActiveRecipe().orElse(null) instanceof BladeAttunementRecipe.Active active
                && active.isFor(this.getUUID())) {
            return active;
        }
        return null;
    }

    public boolean isStriking() {
        return this.entityData.get(STRIKING);
    }

    public boolean isRecalled() {
        return this.entityData.get(RECALLED);
    }

    @Override
    public void tick() {
        super.tick();

        if (!(this.level() instanceof ServerLevel level)) {
            if (!this.isEcho() && this.level().getEntity(this.visualOwner()) instanceof Player clientOwner) {
                this.kinematics.updateOrbitBaseY(clientOwner);
            }
            if (this.lerpSteps > 0) {
                this.lerpPositionAndRotationStep(this.lerpSteps--, this.lerpPosition.x, this.lerpPosition.y,
                        this.lerpPosition.z, this.lerpYaw, this.lerpPitch);
            }
            return;
        }

        ServerPlayer owner = this.ownerId == null ? null : level.getServer().getPlayerList().getPlayer(this.ownerId);
        if (owner == null || owner.serverLevel() != level || !owner.isAlive() || owner.isSpectator()
                || !AstralBladeHandler.canUse(owner)) {
            this.discard();
            return;
        }
        if (!this.isEcho()) {
            this.kinematics.updateOrbitBaseY(owner);
        }
        AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
        UUID bladeId = bindings.getBlade(this.ownerId);
        boolean crowned = bindings.isCrowned(this.ownerId);
        this.entityData.set(SOVEREIGN, crowned);
        if (this.isDarkTwin() && !this.isEcho()) {
            if (this.sovereign.isVanishing()) {
                this.sovereign.tickRiftTransition(level, owner);
                return;
            }
            if (!crowned || bladeId == null || bindings.getStowedItem(this.ownerId) != null) {
                this.vanishIntoRift();
                return;
            }
            AstralBladeEntity trackedTwin = bindings.getActiveDarkTwin(this.ownerId);
            if (trackedTwin == null) {
                bindings.trackActiveDarkTwin(this.ownerId, this);
            } else if (trackedTwin != this) {
                this.discard();
                return;
            }
        } else if (bladeId == null || bindings.getStowedItem(this.ownerId) != null
                || (!this.isEcho() && !bladeId.equals(this.getUUID()))) {
            this.discard();
            return;
        }
        if (this.hasCustomName()) {
            this.setCustomName(null);
        }
        this.stats = this.isDarkTwin() ? bindings.darkTwinStats(owner) : bindings.combatStats(owner);
        this.entityData.set(VISUAL_ATTUNEMENTS, this.stats.mask());

        if (this.isEcho()) {
            if (!this.echoes.isValidActiveEcho(bindings, this.ownerId, bladeId, crowned)) {
                this.discard();
            } else {
                this.echoes.tickEcho(level, owner);
            }
            return;
        }

        if (this.isAttuning()) {
            if (this.activeAttunement() != null) return;
            this.stopAttunement();
        }

        Vec3 ceremonial = GuidingStarRitual.courtyardBladePosition(owner, this.isDarkTwin());
        if (ceremonial != null) {
            this.tickCeremonialPose(owner, ceremonial);
            return;
        }
        if (!this.isDarkTwin() && this.hasAttunement(BladeAttunement.LUCERNA)) {
            this.targeting.updateLucerna(level, owner);
        }

        if (this.returnToOwnerIfTooFar(owner)) {
            this.ensureTracked(level, owner, false);
            return;
        }
        if (!this.ensureTracked(level, owner, true)) return;

        boolean recalled = AstralBladeHandler.isRecallHeld(owner);
        this.entityData.set(RECALLED, !this.isDarkTwin() && recalled);
        Vec3 destination = recalled && !this.isDarkTwin()
                ? this.kinematics.recallPosition(owner)
                : this.kinematics.orbitPosition(owner);

        if (recalled) {
            this.tickRecalled(level, owner, destination);
            return;
        }
        if (this.sovereign.hasRiftTransition()) {
            this.sovereign.tickRiftTransition(level, owner);
            return;
        }
        if (this.sovereign.isCleaving()) {
            this.sovereign.tickAerialCleave(level, owner);
            return;
        }
        if (!Double.isFinite(this.stats.cooldown()) || this.stats.damage() <= 0 || !AstralBladeCombat.canAffordStrike(owner)) {
            if (this.hasActiveCombatState()) {
                this.finishStrike();
            }
            this.returnToOrbit(level, destination, AstralBladeKinematics.RETURN_SPEED);
            return;
        }

        this.tickCombat(level, owner, destination);
    }

    @Override
    public void handleEntityEvent(byte event) {
        long now = this.level().getGameTime();
        switch (event) {
            case WARD_FLASH -> this.wardFlash = now;
            case LEECH_FLASH -> this.leechFlash = now;
            case BOTH_FLASHES -> {
                this.wardFlash = now;
                this.leechFlash = now + 5;
            }
            default -> super.handleEntityEvent(event);
        }
    }

    @Override
    public boolean isPickable() {
        return !this.isDarkTwin() && this.isRecalled() && !this.isRemoved();
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !this.isPickable()) {
            return InteractionResult.PASS;
        }
        if (this.level().isClientSide) {
            return this.visualOwner() == player.getId() ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer owner) || !owner.getUUID().equals(this.ownerId)
                || !AstralBladeHandler.isRecallHeld(owner)
                || this.position().distanceToSqr(this.kinematics.recallPosition(owner)) > 0.5 * 0.5) {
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
        return super.makeBoundingBox().move(0.0, -this.getBbHeight() * 0.5, 0.0);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        this.lerpPosition = new Vec3(x, y, z);
        this.lerpYaw = yaw;
        this.lerpPitch = pitch;
        // Echoes and striking dashes update every server tick; extra smoothing dulls their apex.
        this.lerpSteps = this.isEcho() || this.isStriking() ? Math.min(steps, 1) : steps;
    }

    @Override
    public double lerpTargetX() {
        return this.lerpSteps > 0 ? this.lerpPosition.x : this.getX();
    }

    @Override
    public double lerpTargetY() {
        return this.lerpSteps > 0 ? this.lerpPosition.y : this.getY();
    }

    @Override
    public double lerpTargetZ() {
        return this.lerpSteps > 0 ? this.lerpPosition.z : this.getZ();
    }

    @Override
    public float lerpTargetYRot() {
        return this.lerpSteps > 0 ? this.lerpYaw : this.getYRot();
    }

    @Override
    public float lerpTargetXRot() {
        return this.lerpSteps > 0 ? this.lerpPitch : this.getXRot();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(0.9);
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

    BladeCombatStats stats() {
        return this.stats;
    }

    double targetRange() {
        return this.stats.targetRange();
    }

    AstralBladeTargeting getTargeting() {
        return this.targeting;
    }

    AstralBladeKinematics getKinematics() {
        return this.kinematics;
    }

    AstralBladeEchoController getEchoController() {
        return this.echoes;
    }

    @Nullable
    LivingEntity getTarget() {
        return this.target;
    }

    void setTarget(@Nullable LivingEntity target) {
        this.target = target;
    }

    AstralBladeTargeting.CombatMode getCombatMode() {
        return this.combatMode;
    }

    void setCombatMode(AstralBladeTargeting.CombatMode mode) {
        this.combatMode = mode;
    }

    @Nullable
    UUID getLastStruckTargetId() {
        return this.lastStruckTargetId;
    }

    int getAttackCooldown() {
        return this.attackCooldown;
    }

    @Nullable
    LivingEntity getFollowUp() {
        return this.followUp;
    }

    void clearFollowUp() {
        this.followUp = null;
    }

    void clearPassHitTargets() {
        this.passHitTargets.clear();
    }

    void resetStrikeTicks() {
        this.strikeTicks = 0;
    }

    void setVoidHidden(boolean hidden) {
        this.entityData.set(VOID_HIDDEN, hidden);
    }

    void setStrikingFlag(boolean striking) {
        this.entityData.set(STRIKING, striking);
    }

    void setStrikePose(int targetId) {
        this.entityData.set(STRIKING, true);
        this.entityData.set(VISUAL_TARGET, targetId);
    }

    void clearStrikePose() {
        this.entityData.set(STRIKING, false);
        this.entityData.set(VISUAL_TARGET, -1);
    }

    void initializeEcho(ServerPlayer owner, boolean darkTwin, boolean sovereignFlag, int attunements,
                        Vec3 origin, Vec3 hover, float hoverPitch) {
        this.ownerId = owner.getUUID();
        this.entityData.set(ECHO, true);
        this.entityData.set(DARK_TWIN, darkTwin);
        this.entityData.set(SOVEREIGN, sovereignFlag);
        this.entityData.set(VISUAL_OWNER, owner.getId());
        this.entityData.set(VISUAL_ATTUNEMENTS, attunements);
        this.setPos(origin);
        this.kinematics.face(hover.subtract(origin));
        this.setXRot(hoverPitch);
    }

    void prepareForPassThrough(AstralBladeTargeting.CombatMode preservedMode, @Nullable LivingEntity nextFollowUp) {
        this.clearChainOutline();
        this.target = null;
        this.pierceChain = null;
        this.guardIntercept = false;
        this.hoverNextTarget = null;
        this.strikeTicks = 0;
        this.idleScanDelay = 0;
        this.combatMode = preservedMode;
        this.followUp = nextFollowUp;
        this.startAttackCooldown();
    }

    void prepareForAerialCleave(int anchorId) {
        this.clearChainOutline();
        this.kinematics.clearManeuvers();
        this.passHitTargets.clear();
        this.followUp = null;
        this.hoverNextTarget = null;
        this.target = null;
        this.pierceChain = null;
        this.guardIntercept = false;
        this.strikeTicks = 0;
        this.setStrikePose(anchorId);
    }

    void finishAerialCleaveCooldown() {
        this.clearStrikePose();
        this.attackCooldown = Math.max(4, Math.min(8, (int) Math.ceil(this.stats.cooldown())));
        this.idleScanDelay = 0;
    }

    void prepareForRiftTravel() {
        this.clearChainOutline();
        this.kinematics.clearManeuvers();
        this.followUp = null;
        this.pierceChain = null;
    }

    boolean clearPath(Vec3 from, Vec3 to) {
        return this.hasAttunement(BladeAttunement.LUCERNA)
                || this.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    double strikeSpeed() {
        double strength = this.stats.strength(BladeAttunement.VICIO);
        double speed = STRIKE_SPEED * (1 + 0.9 * strength / (2 + strength));
        return this.guardIntercept ? speed * GUARD_STRIKE_SPEED_MULTIPLIER : speed;
    }

    boolean canKeepFollowUp(ServerPlayer owner) {
        if (this.followUp != null && this.stats.cooldown() <= 10 && this.targeting.canContinueTarget(owner, this.followUp)) {
            if (this.combatMode == AstralBladeTargeting.CombatMode.GUARD) {
                double radiusSqr = Mth.square(this.targeting.guardRadius());
                boolean stillGuard = owner.distanceToSqr(this.followUp) <= radiusSqr
                        || this.followUp == this.targeting.recentOwnerAttacker(owner, AstralBladeTargeting.GUARD_RECENT_HURT_TICKS);
                if (!stillGuard && owner.level() instanceof ServerLevel level
                        && this.targeting.findUrgentGuardTarget(level, owner) != null) {
                    this.followUp = null;
                    return false;
                }
            }
            return true;
        }
        this.followUp = null;
        return false;
    }

    void sendTrailPulse(ServerLevel level, BladeAttunement attunement) {
        if (!this.isEcho()) {
            BladeVisualEffect.send(level, BladeVisualEffect.Kind.TRAIL_PULSE,
                    this.position(), 1 << attunement.ordinal(), this.getId());
        }
    }

    void strike(ServerLevel level, ServerPlayer owner, LivingEntity victim) {
        if (this.isDarkTwin() && !this.isEcho() && this.pierceChain == null
                && this.sovereign.maybeBeginRiftToTarget(level, owner, victim)) {
            return;
        }
        Vec3 from = this.position();
        Vec3 aim = victim.getBoundingBox().getCenter();
        Vec3 offset = aim.subtract(from);
        Vec3 direction = this.kinematics.strikeDirection(offset);
        this.kinematics.face(direction);
        this.entityData.set(STRIKING, true);
        if (!this.isEcho()) {
            this.entityData.set(VISUAL_TARGET, victim.getId());
            if ((this.strikeTicks == 0 || this.strikeTicks % 6 == 0)
                    && this.targeting.isLucernaWallTarget(owner, victim)) {
                this.sendTrailPulse(level, BladeAttunement.LUCERNA);
            }
        }

        double speed = this.isEcho() ? this.echoes.nextDashSpeed() : this.strikeSpeed();
        double distToTarget = offset.length();
        Vec3 next = from.add(direction.scale(Math.min(distToTarget, speed)));
        if (this.isEcho() && !this.clearPath(from, next)) {
            this.finishStrike();
            return;
        }
        if (this.pierceChain != null && this.pierceChain.linkPending) {
            BladeVisualEffect.send(level, BladeVisualEffect.Kind.BOOTES_LINK, from, victim.getId(), this.getId());
            float chainPitch = Math.min(1.55F, 0.96F + this.pierceChain.targetsHit.size() * 0.09F);
            SoundsAA.play(level, this.getX(), this.getY(), this.getZ(),
                    SoundsAA.ASTRAL_BLADE_BOOTES, SoundSource.PLAYERS, 0.70F, chainPitch);
            this.pierceChain.linkPending = false;
            this.pierceChain.outlinedTarget = victim.getId();
        }
        if (!this.isEcho()) {
            this.pierceAlongPath(level, owner, from, next, victim);
        }
        this.kinematics.setFlightVelocity(next.subtract(from));
        this.setPos(next);
        if (distToTarget <= speed) {
            this.clearChainOutline();
            if (this.isEcho()) {
                if (AstralBladeCombat.hit(this, owner, victim)
                        && this.echoes.tryAcquireSlashSound(owner.getUUID(), level.getGameTime())) {
                    SoundsAA.play(level, aim.x, aim.y, aim.z,
                            SoundsAA.ASTRAL_BLADE_SLASH, SoundSource.PLAYERS,
                            0.36F, 1.22F + this.random.nextFloat() * 0.14F);
                }
                this.finishStrike();
                return;
            }
            this.passHitTargets.add(victim.getUUID());
            if (this.applyBladeHit(level, owner, victim, aim)) {
                this.lastStruckTargetId = victim.isAlive() ? victim.getUUID() : null;
                if (this.sovereign.isAerialCleaveReady(level)) {
                    LivingEntity cleaveAnchor = this.sovereign.selectAerialCleaveAnchor(level, owner,
                            victim.isAlive() ? victim : this.targeting.findLocalHoverTarget(level, owner));
                    if (cleaveAnchor != null) {
                        this.targeting.rememberEngaged(cleaveAnchor);
                        this.sovereign.beginAerialCleave(level, cleaveAnchor);
                        return;
                    }
                }
                if (this.hasAttunement(BladeAttunement.BOOTES) && this.continuePiercing(level, owner, victim, aim)) {
                    return;
                }
                boolean keepFollowUp = victim.isAlive() && this.stats.cooldown() <= 10
                        && (this.pierceChain == null || this.pierceChain.targetsHit.size() == 1);
                AstralBladeTargeting.CombatMode preservedMode = this.combatMode;
                double carry = Math.max(0.0, speed - distToTarget);
                this.kinematics.beginPassThrough(level, owner, victim, aim, direction, speed, carry,
                        preservedMode, keepFollowUp ? victim : null);
                return;
            }
            this.finishStrike();
        }
    }

    void pierceAlongPath(ServerLevel level, ServerPlayer owner, Vec3 from, Vec3 to, @Nullable LivingEntity skipTarget) {
        Vec3 segment = to.subtract(from);
        double segLenSqr = segment.lengthSqr();
        if (segLenSqr < 1.0E-8 || !AstralBladeCombat.canAffordStrike(owner)) {
            return;
        }
        AABB sweep = new AABB(from, to).inflate(PIERCE_SWEEP_INFLATE);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, sweep,
                candidate -> this.canPierceCollateral(owner, candidate, skipTarget));
        if (candidates.isEmpty()) {
            return;
        }
        List<CollateralHit> hitOrder = new ArrayList<>(candidates.size());
        for (LivingEntity candidate : candidates) {
            AABB box = candidate.getBoundingBox().inflate(PIERCE_SWEEP_INFLATE);
            Vec3 hitPoint;
            if (box.contains(from)) {
                hitPoint = from;
            } else {
                Optional<Vec3> clipped = box.clip(from, to);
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
        for (CollateralHit hit : hitOrder) {
            if (!AstralBladeCombat.canAffordStrike(owner)) {
                break;
            }
            LivingEntity victim = hit.entity();
            if (!victim.isAlive() || !this.passHitTargets.add(victim.getUUID())) continue;
            this.applyBladeHit(level, owner, victim, hit.impact());
        }
    }

    void finishStrike() {
        if (this.isEcho()) {
            this.echoes.finishEcho(this.ownerId);
            return;
        }
        this.clearChainOutline();
        this.sovereign.clearAerialCleave();
        this.kinematics.clearManeuvers();
        this.passHitTargets.clear();
        this.followUp = null;
        this.hoverNextTarget = null;
        this.target = null;
        this.pierceChain = null;
        this.guardIntercept = false;
        this.combatMode = AstralBladeTargeting.CombatMode.SWEEP;
        this.strikeTicks = 0;
        this.startAttackCooldown();
        this.clearStrikePose();
    }

    private boolean hasActiveCombatState() {
        return this.target != null || this.followUp != null || this.kinematics.hasActiveManeuver()
                || this.sovereign.isCleaving();
    }

    private void tickCeremonialPose(ServerPlayer owner, Vec3 ceremonial) {
        this.sovereign.clearRift();
        if (this.hasActiveCombatState()) {
            this.finishStrike();
        }
        Vec3 step = ceremonial.subtract(this.position());
        boolean fastOrbit = GuidingStarRitual.isCourtyardBladeFastOrbit(owner, this.isDarkTwin());
        boolean upright = GuidingStarRitual.isCoronationBladeUpright(owner);
        if (this.entityData.get(STRIKING) != fastOrbit) {
            this.entityData.set(STRIKING, fastOrbit);
        }
        this.entityData.set(RECALLED, false);
        this.setDeltaMovement(upright || step.lengthSqr() > 36.0 ? Vec3.ZERO : step);
        this.setPos(ceremonial);
        if (upright || step.lengthSqr() < 1.0E-4) {
            this.setYRot((this.getYRot() + 4.5F) % 360.0F);
            this.setXRot(0.0F);
        } else {
            this.setYRot((float) Math.toDegrees(Math.atan2(-step.x, step.z)));
            this.setXRot((float) -Math.toDegrees(Math.atan2(step.y, step.horizontalDistance())));
        }
    }

    private void tickRecalled(ServerLevel level, ServerPlayer owner, Vec3 destination) {
        if (this.hasActiveCombatState()) {
            this.finishStrike();
        }
        this.targeting.clearEngagedMemory();
        if (this.isDarkTwin()) {
            // Let any in-progress void rift finish cleanly instead of cancelling and respawning every tick.
            if (this.sovereign.hasRiftTransition()) {
                this.sovereign.redirectTravelToOrbit();
                this.sovereign.tickRiftTransition(level, owner);
                return;
            }
            this.sovereign.moveOrRiftToOrbit(level, destination);
            return;
        }
        this.kinematics.moveRecall(owner);
    }

    private void tickCombat(ServerLevel level, ServerPlayer owner, Vec3 destination) {
        double targetRange = this.targetRange();
        if (this.target != null) {
            if (++this.strikeTicks > Math.max(MAX_STRIKE_TICKS, targetRange + 8)
                    || !this.targeting.canContinueTarget(owner, this.target)
                    || (this.pierceChain != null && (!this.hasAttunement(BladeAttunement.BOOTES)
                            || !this.isWithinPierceRange(this.pierceChain.lastImpact, this.target)))) {
                this.finishStrike();
            } else {
                if (this.combatMode != AstralBladeTargeting.CombatMode.GUARD && this.pierceChain == null) {
                    LivingEntity urgent = this.targeting.findUrgentGuardTarget(level, owner);
                    if (urgent != null && urgent != this.target) {
                        this.target = urgent;
                        this.combatMode = AstralBladeTargeting.CombatMode.GUARD;
                        this.guardIntercept = true;
                        this.strikeTicks = 0;
                        this.followUp = null;
                        this.hoverNextTarget = null;
                        this.targeting.rememberEngaged(this.target);
                    }
                }
                this.strike(level, owner, this.target);
                return;
            }
        }

        if (this.attackCooldown > 0) {
            this.attackCooldown--;
        }
        if (this.idleScanDelay > 0) {
            this.idleScanDelay--;
        }

        if (this.kinematics.isPassingThrough()) {
            if (this.combatMode != AstralBladeTargeting.CombatMode.GUARD) {
                LivingEntity urgent = this.targeting.findUrgentGuardTarget(level, owner);
                if (urgent != null) {
                    this.combatMode = AstralBladeTargeting.CombatMode.GUARD;
                    this.followUp = null;
                    this.hoverNextTarget = null;
                    if (this.attackCooldown > 0
                            && this.distanceToSqr(urgent) <= AstralBladeTargeting.LOCAL_HOVER_RANGE * AstralBladeTargeting.LOCAL_HOVER_RANGE) {
                        Vec3 exitDir = this.kinematics.getPassThroughDirection();
                        this.kinematics.endPassThrough(true);
                        this.kinematics.beginTurnaround(owner, urgent, exitDir, this.attackCooldown);
                        return;
                    }
                    this.kinematics.endPassThrough(this.attackCooldown == 0);
                }
            }
            if (this.kinematics.isPassingThrough()) {
                if (this.attackCooldown == 0 && this.kinematics.hasPassThroughClearedBody(this.position())) {
                    this.kinematics.endPassThrough(this.canKeepFollowUp(owner) || this.targeting.hasReadyLocalTarget(level, owner));
                    this.idleScanDelay = 0;
                } else {
                    this.kinematics.tickPassThrough(level, owner);
                    return;
                }
            }
        }

        if (this.kinematics.isTurningAround()) {
            if (this.combatMode != AstralBladeTargeting.CombatMode.GUARD) {
                LivingEntity urgent = this.targeting.findUrgentGuardTarget(level, owner);
                if (urgent != null) {
                    this.combatMode = AstralBladeTargeting.CombatMode.GUARD;
                    this.followUp = null;
                    this.hoverNextTarget = null;
                    if (this.kinematics.getTurnaroundAnchor() != urgent) {
                        if (this.attackCooldown > 0
                                && this.distanceToSqr(urgent) <= AstralBladeTargeting.LOCAL_HOVER_RANGE * AstralBladeTargeting.LOCAL_HOVER_RANGE) {
                            Vec3 currentDir = this.getLookAngle();
                            this.kinematics.endTurnaround(true);
                            this.kinematics.beginTurnaround(owner, urgent, currentDir, this.attackCooldown);
                        } else {
                            this.kinematics.endTurnaround(this.attackCooldown == 0);
                        }
                    }
                }
            }
            if (this.kinematics.isTurningAround()) {
                if (this.attackCooldown == 0) {
                    this.kinematics.endTurnaround(this.canKeepFollowUp(owner) || this.targeting.hasReadyLocalTarget(level, owner));
                    this.idleScanDelay = 0;
                } else if (this.kinematics.tickTurnaround(level, owner)) {
                    return;
                }
            }
        }

        if (this.followUp != null) {
            boolean interruptedByGuard = this.combatMode != AstralBladeTargeting.CombatMode.GUARD
                    && this.targeting.findUrgentGuardTarget(level, owner) != null;
            if (interruptedByGuard || this.stats.cooldown() > 10 || !this.targeting.canContinueTarget(owner, this.followUp)) {
                this.followUp = null;
                if (this.attackCooldown > 0) {
                    this.clearStrikePose();
                }
            } else if (this.attackCooldown > 0) {
                Vec3 aim = this.followUp.getBoundingBox().getCenter();
                this.kinematics.turnToward(aim.subtract(this.position()), 0.55F);
                return;
            } else {
                this.target = this.followUp;
                this.followUp = null;
                this.passHitTargets.clear();
                if (this.isDarkTwin() && this.sovereign.maybeBeginRiftToTarget(level, owner, this.target)) {
                    return;
                }
                this.strike(level, owner, this.target);
                return;
            }
        }

        if (this.attackCooldown == 0 && this.idleScanDelay == 0) {
            this.hoverNextTarget = null;
            AstralBladeTargeting.TargetChoice choice = this.targeting.selectNextTarget(level, owner);
            if (choice != null) {
                if (this.sovereign.isAerialCleaveReady(level)) {
                    this.combatMode = choice.mode();
                    LivingEntity anchor = this.sovereign.selectAerialCleaveAnchor(level, owner, choice.target());
                    if (anchor != null) {
                        this.targeting.rememberEngaged(anchor);
                        this.sovereign.beginAerialCleave(level, anchor);
                        return;
                    }
                }
                this.target = choice.target();
                this.combatMode = choice.mode();
                this.guardIntercept = choice.guardIntercept();
                this.passHitTargets.clear();
                this.targeting.rememberEngaged(this.target);
                if (this.isDarkTwin() && this.sovereign.maybeBeginRiftToTarget(level, owner, this.target)) {
                    return;
                }
                this.strike(level, owner, this.target);
                return;
            }
            this.idleScanDelay = 5;
        }

        if (this.attackCooldown > 0) {
            if (this.combatMode != AstralBladeTargeting.CombatMode.GUARD) {
                LivingEntity guard = this.targeting.findGuardAnchor(level, owner);
                if (guard != null) {
                    this.combatMode = AstralBladeTargeting.CombatMode.GUARD;
                    this.hoverNextTarget = null;
                    if (this.distanceToSqr(guard) <= AstralBladeTargeting.LOCAL_HOVER_RANGE * AstralBladeTargeting.LOCAL_HOVER_RANGE) {
                        this.kinematics.beginTurnaround(owner, guard, this.getLookAngle(), this.attackCooldown);
                        if (this.kinematics.isTurningAround()) {
                            return;
                        }
                    }
                    this.clearStrikePose();
                    this.returnToOrbit(level, destination,
                            AstralBladeKinematics.RETURN_SPEED * AstralBladeKinematics.GUARD_RETURN_SPEED_MULTIPLIER);
                    return;
                }
            }
            if (this.hoverNextTarget != null && !this.targeting.canHoverToward(owner, this.hoverNextTarget)) {
                this.hoverNextTarget = null;
            }
            if (this.hoverNextTarget == null && (this.attackCooldown == 1 || this.tickCount % 3 == 0)) {
                this.hoverNextTarget = this.targeting.findNextAnchor(level, owner);
            }
            if (this.hoverNextTarget != null) {
                Vec3 aim = this.hoverNextTarget.getBoundingBox().getCenter();
                Vec3 toAim = aim.subtract(this.position());
                double dist = toAim.length();
                if (dist > 1.0E-4 && dist < 1.8) {
                    Vec3 standoff = aim.subtract(toAim.scale(2.2 / dist));
                    if (this.clearPath(this.position(), standoff)) {
                        this.kinematics.moveToward(standoff, AstralBladeKinematics.RETURN_SPEED * 0.55);
                    }
                }
                this.kinematics.turnToward(toAim, 0.35F);
                return;
            }
        }

        if (this.entityData.get(STRIKING)) {
            this.clearStrikePose();
        }
        this.returnToOrbit(level, destination, AstralBladeKinematics.RETURN_SPEED);
    }

    private void returnToOrbit(ServerLevel level, Vec3 destination, double speed) {
        if (this.isDarkTwin()) {
            this.sovereign.moveOrRiftToOrbit(level, destination);
        } else {
            this.kinematics.moveReturnToOrbit(destination, speed);
        }
    }

    private boolean applyBladeHit(ServerLevel level, ServerPlayer owner, LivingEntity victim, Vec3 impact) {
        if (!AstralBladeCombat.hit(this, owner, victim)) {
            return false;
        }
        long now = level.getGameTime();
        if (this.targeting.isLucernaWallTarget(owner, victim)) {
            this.sendTrailPulse(level, BladeAttunement.LUCERNA);
        }
        if (BladeLucernaTargets.canSend(owner)) {
            new BladeVisualEffect(BladeVisualEffect.Kind.LUCERNA_HIT, victim.getId(), impact, this.getId(), 0).sendEffect(owner);
            if (this.hasAttunement(BladeAttunement.LUCERNA) && CooldownTracker.ready(now, this.lastLucernaSoundTick, 12)) {
                this.lastLucernaSoundTick = now;
                SoundsAA.playPersonal(owner, SoundsAA.ASTRAL_BLADE_LUCERNA, SoundSource.PLAYERS,
                        0.46F, 0.96F + this.random.nextFloat() * 0.12F);
            }
        }
        if (now != this.lastSlashSoundTick) {
            this.lastSlashSoundTick = now;
            SoundsAA.play(level, impact.x, impact.y, impact.z,
                    SoundsAA.ASTRAL_BLADE_SLASH, SoundSource.PLAYERS,
                    0.64F, 0.94F + this.random.nextFloat() * 0.14F);
        }
        level.sendParticles(ParticleTypes.END_ROD, impact.x, impact.y, impact.z, 3, 0.15, 0.20, 0.15, 0.012);
        this.targeting.rememberEngagedIfAbsent(victim);
        this.echoes.spawnEcho(level, owner, victim, impact);
        return true;
    }

    private boolean canPierceCollateral(ServerPlayer owner, LivingEntity candidate, @Nullable LivingEntity skipTarget) {
        if (candidate == skipTarget || !candidate.isAlive() || this.passHitTargets.contains(candidate.getUUID())) {
            return false;
        }
        if (!this.targeting.canSenseTarget(owner, candidate)) {
            return false;
        }
        return AstralBladeTargeting.isHostileTo(owner, candidate)
                || (candidate == AstralBladeCombat.ownerAssistTarget(owner) && this.targeting.canAssistTarget(owner, candidate));
    }

    private boolean continuePiercing(ServerLevel level, ServerPlayer owner, LivingEntity struck, Vec3 impact) {
        if (this.pierceChain == null) {
            this.pierceChain = new PierceChain(BladeCombatStats.roll(this.stats.targets(), this.random));
        }
        PierceChain chain = this.pierceChain;
        chain.targetsHit.add(struck.getUUID());
        chain.lastImpact = impact;
        if (chain.targetsHit.size() >= chain.limit) {
            return false;
        }

        AABB search = new AABB(impact, impact).inflate(this.stats.linkRange());
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, search,
                candidate -> !chain.targetsHit.contains(candidate.getUUID())
                        && !this.passHitTargets.contains(candidate.getUUID())
                        && this.isWithinPierceRange(impact, candidate)
                        && this.targeting.canTarget(owner, candidate)
                        && (this.hasAttunement(BladeAttunement.LUCERNA) || this.targeting.canReachFrom(impact, candidate)));
        LivingEntity nearest = null;
        double nearestDist = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            double dist = candidate.getBoundingBox().getCenter().distanceToSqr(impact);
            if (dist < nearestDist) {
                nearestDist = dist;
                nearest = candidate;
            }
        }
        this.target = nearest;
        if (this.target != null) {
            this.targeting.rememberEngaged(this.target);
        }
        this.strikeTicks = 0;
        chain.linkPending = this.target != null;
        return chain.linkPending;
    }

    private boolean isWithinPierceRange(Vec3 impact, LivingEntity candidate) {
        double range = this.stats.linkRange();
        return candidate.getBoundingBox().getCenter().distanceToSqr(impact) <= range * range;
    }

    private void startAttackCooldown() {
        double cooldown = (this.stats == null || !Double.isFinite(this.stats.cooldown())
                ? BladeCombatStats.BASE_ATTACK_COOLDOWN : this.stats.cooldown()) + this.cooldownRemainder;
        this.attackCooldown = (int) Math.floor(cooldown);
        this.cooldownRemainder = cooldown - this.attackCooldown;
    }

    private void clearChainOutline() {
        if (this.pierceChain != null && this.pierceChain.outlinedTarget >= 0 && this.level() instanceof ServerLevel level) {
            BladeVisualEffect.send(level, BladeVisualEffect.Kind.BOOTES_END, this.position(),
                    this.pierceChain.outlinedTarget, this.getId());
            this.pierceChain.outlinedTarget = -1;
        }
    }

    private float flashAt(long start, float partialTick) {
        float age = this.level().getGameTime() - start + partialTick;
        return age >= 0F && age < 5F ? (1F - age / 5F) : 0F;
    }

    private record CollateralHit(LivingEntity entity, Vec3 impact, double progress) {}

    private static class PierceChain {

        private final int limit;
        private boolean linkPending;
        private int outlinedTarget = -1;
        private final Set<UUID> targetsHit = new HashSet<>();
        private Vec3 lastImpact;

        private PierceChain(int limit) {
            this.limit = limit;
        }
    }
}
