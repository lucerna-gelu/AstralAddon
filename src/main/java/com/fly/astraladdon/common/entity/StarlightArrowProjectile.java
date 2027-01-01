package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.lib.EntitiesAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.util.CombatHelperAA;
import com.fly.astraladdon.common.util.CooldownTracker;
import com.fly.astraladdon.common.visual.StarlightArrowEffect;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;

import javax.annotation.Nullable;
import java.util.UUID;

public class StarlightArrowProjectile extends AbstractArrow implements IEntityWithComplexSpawn {

    private static final CooldownTracker VOLLEY_HIT_SOUND_COOLDOWN = new CooldownTracker();
    private static final float FOCUS_SPEED = 1.65F;
    private static final int FOCUS_FLIGHT_TICKS = 90;
    private static final int RAIN_FLIGHT_TICKS = 24;
    private static final int FOCUS_GROUND_TICKS = 30 * 20;
    private static final int RAIN_GROUND_TICKS = 6 * 20;
    private static final EntityDataAccessor<Boolean> FALLING =
            SynchedEntityData.defineId(StarlightArrowProjectile.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> EMBEDDED =
            SynchedEntityData.defineId(StarlightArrowProjectile.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> LOCKED_TARGET_ID =
            SynchedEntityData.defineId(StarlightArrowProjectile.class, EntityDataSerializers.INT);

    @Nullable
    private UUID lockedTarget;
    private int flightTicks;
    private double clientNominalSpeed;

    public StarlightArrowProjectile(EntityType<? extends StarlightArrowProjectile> type, Level level) {
        super(type, level);
    }

    public StarlightArrowProjectile(Level level, LivingEntity shooter, ItemStack ammo,
                                    @Nullable ItemStack bow, @Nullable LivingEntity target) {
        super(EntitiesAA.STARLIGHT_ARROW.get(), shooter, level, ammo.copyWithCount(1), bow);

        this.lockedTarget = target == null ? null : target.getUUID();
        this.entityData.set(LOCKED_TARGET_ID, target == null ? -1 : target.getId());
    }

    private StarlightArrowProjectile(ServerLevel level, Vec3 start, ServerPlayer shooter, @Nullable ItemStack bow) {
        super(EntitiesAA.STARLIGHT_ARROW.get(), start.x, start.y, start.z, level, ItemsAA.STARLIGHT_ARROW.toStack(), bow);

        this.setOwner(shooter);
        this.entityData.set(FALLING, true);
    }

    static void rain(ServerPlayer player, ItemStack bow, Vec3 start, Vec3 direction, float velocity) {
        ServerLevel level = player.serverLevel();
        ItemStack weapon = bow.isEmpty() ? null : bow;
        StarlightArrowProjectile arrow = new StarlightArrowProjectile(level, start, player, weapon);
        arrow.setBaseDamage(ModConfigAA.nightHunterVolleyArrowBaseDamage());
        arrow.shoot(direction.x, direction.y, direction.z, velocity, 0F);
        if (weapon != null) {
            EnchantmentHelper.onProjectileSpawned(level, weapon, arrow, item -> {});
        }
        level.addFreshEntity(arrow);
    }

    public static void removeCooldown(UUID playerId) {
        VOLLEY_HIT_SOUND_COOLDOWN.remove(playerId);
    }

    public static void clearCooldowns() {
        VOLLEY_HIT_SOUND_COOLDOWN.clear();
    }

    public boolean falling() {
        return this.entityData.get(FALLING);
    }

    public boolean embedded() {
        return this.level().isClientSide() ? this.entityData.get(EMBEDDED) : this.inGround;
    }

    public Vec3 shaftDirection() {
        return Vec3.directionFromRotation(-this.getXRot(), -this.getYRot());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);

        builder.define(FALLING, false);
        builder.define(EMBEDDED, false);
        builder.define(LOCKED_TARGET_ID, -1);
    }

    @Override
    public void shoot(double x, double y, double z, float velocity, float inaccuracy) {
        super.shoot(x, y, z, this.falling() ? velocity : velocity * FOCUS_SPEED, inaccuracy);
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    @Override
    protected boolean updateInWaterStateAndDoFluidPushing() {
        // Skip fluid contact so the vanilla arrow tick uses its air drag and lava cannot ignite it.
        return false;
    }

    @Override
    public void onInsideBubbleColumn(boolean downwards) {
        // Bubble columns apply thrust separately from fluid currents.
    }

    @Override
    public void onAboveBubbleCol(boolean downwards) {}

    @Override
    public void tick() {
        if (!this.embedded() && !this.falling()) {
            if (this.level() instanceof ServerLevel serverLevel) {
                if (this.lockedTarget != null) {
                    if (serverLevel.getEntity(this.lockedTarget) instanceof LivingEntity target) {
                        this.guide(serverLevel, this.position(), target);
                    } else {
                        this.clearLock();
                    }
                }
            } else {
                int targetId = this.entityData.get(LOCKED_TARGET_ID);
                if (targetId >= 0 && this.level().getEntity(targetId) instanceof LivingEntity target) {
                    this.guide(this.level(), this.position(), target);
                }
            }
        }
        super.tick();

        if (this.level().isClientSide()) {
            // Keep nominal speed in sync with vanilla 0.99 air drag so we can detect 3.9-clamped motion packets.
            if (!this.embedded() && this.clientNominalSpeed > 0.0) {
                this.clientNominalSpeed *= 0.99;
            }
        } else if (!this.isRemoved()) {
            this.entityData.set(EMBEDDED, this.inGround);
            if (this.inGround) {
                this.clearLock();
                if (this.inGroundTime >= (this.falling() ? RAIN_GROUND_TICKS : FOCUS_GROUND_TICKS)) {
                    this.discard();
                }
            } else if (++this.flightTicks >= (this.falling() ? RAIN_FLIGHT_TICKS : FOCUS_FLIGHT_TICKS)) {
                this.discard();
            }
        }
    }

    @Override
    public void lerpMotion(double x, double y, double z) {
        // Vanilla ClientboundSetEntityMotionPacket clamps each axis to [-3.9, 3.9], which slows and bends
        // full-draw Focus arrows (~4.95 blocks/tick). Ignore clamped packets while client homing/prediction is active.
        if (this.level().isClientSide() && !this.embedded() && !this.falling() && this.clientNominalSpeed > 3.85) {
            double maxAxis = Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z)));
            if (maxAxis >= 3.85) {
                return;
            }
        }
        super.lerpMotion(x, y, z);

        if (this.level().isClientSide()) {
            this.clientNominalSpeed = Math.sqrt(x * x + y * y + z * z);
        }
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        if (!super.canHitEntity(entity)) return false;
        if (!this.falling()) return true;
        return this.getOwner() instanceof Player player && entity instanceof LivingEntity target
                && RainySeasonCombat.canHit(player, target);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        this.clearLock();
        Vec3 start = this.position();
        Vec3 motion = this.getDeltaMovement();
        AABB targetBounds = result.getEntity() instanceof LivingEntity target ? target.getBoundingBox() : null;
        if (this.falling()) {
            this.hitWithVolleyArrow(result);
        } else {
            this.hitWithFocusArrow(result);
        }
        if (targetBounds != null && this.level() instanceof ServerLevel level) {
            StarlightArrowEffect.impact(this.getId(), start, motion, targetBounds, this.falling(), this.isRemoved()).send(level);
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        Vec3 start = this.position();
        Vec3 motion = this.getDeltaMovement();
        this.clearLock();
        super.onHitBlock(result);

        if (this.level() instanceof ServerLevel level) {
            this.entityData.set(EMBEDDED, this.inGround);
            if (this.inGround && motion.lengthSqr() > 1.0E-4) {
                StarlightArrowEffect.blockImpact(this.getId(), start, motion, result.getLocation(), this.falling()).send(level);
            }
        }
    }

    @Override
    public void playSound(SoundEvent sound, float volume, float pitch) {
        // Suppress vanilla AbstractArrow hit sound so SoundsAA.STARLIGHT_ARROW_HIT owns audio and subtitles.
        if (sound == SoundEvents.ARROW_HIT || sound == this.getHitGroundSoundEvent()) {
            return;
        }
        super.playSound(sound, volume, pitch);
    }

    @Override
    public void playerTouch(Player player) {
        if (!this.isRemoved() && this.inGround && player.isAlive() && !player.isSpectator()
                && this.level() instanceof ServerLevel level) {
            StarlightArrowEffect.dissolve(this.getId(), this.position(), this.shaftDirection(), this.falling()).send(level);
            SoundsAA.play(level, this.getX(), this.getY(), this.getZ(),
                    SoundsAA.STARLIGHT_ARROW_DISSOLVE, SoundSource.PLAYERS,
                    0.48F, 0.96F + this.random.nextFloat() * 0.16F);
            this.discard();
        }
    }

    @Override
    public void setOwner(@Nullable Entity owner) {
        if (owner != this.getOwner()) {
            this.clearLock();
        }
        super.setOwner(owner);

        this.pickup = Pickup.DISALLOWED;
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return ItemsAA.STARLIGHT_ARROW.toStack();
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
        Vec3 movement = this.getDeltaMovement();
        buffer.writeDouble(movement.x);
        buffer.writeDouble(movement.y);
        buffer.writeDouble(movement.z);
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buffer) {
        double vx = buffer.readDouble();
        double vy = buffer.readDouble();
        double vz = buffer.readDouble();
        this.setDeltaMovement(vx, vy, vz);
        this.clientNominalSpeed = Math.sqrt(vx * vx + vy * vy + vz * vz);
    }

    private void clearLock() {
        this.lockedTarget = null;
        if (!this.level().isClientSide() && this.entityData.get(LOCKED_TARGET_ID) != -1) {
            this.entityData.set(LOCKED_TARGET_ID, -1);
        }
    }

    private void guide(Level level, Vec3 start, LivingEntity target) {
        if (!(this.getOwner() instanceof Player player) || !RainySeasonCombat.canHit(player, target)) {
            this.clearLock();
            return;
        }

        Vec3 motion = this.getDeltaMovement();
        double speed = motion.length();
        if (speed < 0.01) return;

        Vec3 center = target.getBoundingBox().getCenter();
        double distance = center.distanceTo(start);
        Vec3 aim = center;
        if (distance > speed * 1.35) {
            double leadTicks = Math.min(5.0, distance / speed * 0.68);
            Vec3 predicted = center.add(target.getKnownMovement().scale(leadTicks));
            if (this.canGuideTo(level, start, predicted)) {
                aim = predicted;
            }
        }
        if (aim == center && !this.canGuideTo(level, start, center)) {
            aim = target.getEyePosition();
            if (!this.canGuideTo(level, start, aim)) return;
        }

        Vec3 offset = aim.subtract(start);
        if (offset.lengthSqr() < 1.0E-6) return;
        Vec3 heading = motion.scale(1 / speed);
        Vec3 toward = offset.normalize();
        double alignment = Mth.clamp(heading.dot(toward), -1.0, 1.0);
        if (alignment < -0.5) {
            this.clearLock();
            return;
        }
        double angle = Math.acos(alignment);
        if (angle < 1.0E-4) return;

        // Smooth quadratic ease keeps long-range arcs graceful while preserving reliable close-range lock hits.
        double close = Mth.clamp(speed * 2.6 / Math.max(distance, speed), 0.0, 1.0);
        double maxTurnDeg = Mth.lerp(close * close, 20.0, 62.0);
        double turn = Math.min(angle, Math.toRadians(maxTurnDeg));
        Vec3 lateral = toward.subtract(heading.scale(alignment));
        if (lateral.lengthSqr() < 1.0E-8) return;
        Vec3 across = lateral.normalize();
        this.setDeltaMovement(heading.scale(Math.cos(turn)).add(across.scale(Math.sin(turn))).scale(speed));
    }

    private boolean canGuideTo(Level level, Vec3 start, Vec3 end) {
        return level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    private void hitWithFocusArrow(EntityHitResult result) {
        // The vanilla hit calculation scales damage by velocity. Keep the bow's original damage scale.
        this.setDeltaMovement(this.getDeltaMovement().scale(1.0 / FOCUS_SPEED));
        super.onHitEntity(result);

        this.setDeltaMovement(this.getDeltaMovement().scale(FOCUS_SPEED));
        if (this.level() instanceof ServerLevel level) {
            SoundsAA.play(level, this.getX(), this.getY(), this.getZ(),
                    SoundsAA.STARLIGHT_ARROW_HIT, SoundSource.PLAYERS,
                    0.68F, 0.96F + this.random.nextFloat() * 0.12F);
        }
    }

    private void hitWithVolleyArrow(EntityHitResult result) {
        if (!(this.level() instanceof ServerLevel level)) return;
        if (result.getEntity() instanceof LivingEntity victim && this.getOwner() instanceof Player owner
                && RainySeasonCombat.canHit(owner, victim)) {
            DamageSource source = DamageTypesAA.source(level, DamageTypesAA.VOLLEY_ARROW, this, owner);
            ItemStack weapon = this.getWeaponItem();
            double baseDamage = this.getBaseDamage();
            if (weapon != null && !weapon.isEmpty()) {
                baseDamage = EnchantmentHelper.modifyDamage(level, weapon, victim, source, (float) baseDamage);
            }
            float damage = Mth.ceil(Mth.clamp(this.getDeltaMovement().length() * baseDamage, 0.0, Integer.MAX_VALUE));
            int prevFireTicks = victim.getRemainingFireTicks();
            if (this.isOnFire()) {
                victim.igniteForSeconds(5.0F);
            }
            if (CombatHelperAA.hurtIndependently(victim, source, damage)) {
                this.doKnockback(victim, source);
                if (weapon != null && !weapon.isEmpty()) {
                    EnchantmentHelper.doPostAttackEffectsWithItemSource(level, victim, source, weapon);
                }
                if (VOLLEY_HIT_SOUND_COOLDOWN.tryAcquire(owner.getUUID(), level.getGameTime(), 2)) {
                    SoundsAA.play(level, this.getX(), this.getY(), this.getZ(),
                            SoundsAA.STARLIGHT_ARROW_HIT, SoundSource.PLAYERS,
                            0.54F, 0.94F + this.random.nextFloat() * 0.22F);
                }
            } else {
                victim.setRemainingFireTicks(prevFireTicks);
            }
        }
        this.discard();
    }
}
