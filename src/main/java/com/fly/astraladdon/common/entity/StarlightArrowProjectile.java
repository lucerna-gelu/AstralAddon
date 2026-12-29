package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.lib.EntitiesAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class StarlightArrowProjectile extends AbstractArrow implements IEntityWithComplexSpawn {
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

    private UUID lockedTarget;
    private int flightTicks;
    private double clientNominalSpeed;

    public StarlightArrowProjectile(EntityType<? extends StarlightArrowProjectile> type, Level level) {
        super(type, level);
    }

    public StarlightArrowProjectile(Level level, LivingEntity shooter, ItemStack ammo,
                                    @Nullable ItemStack bow, @Nullable LivingEntity target) {
        super(EntitiesAA.STARLIGHT_ARROW.get(), shooter, level, ammo.copyWithCount(1), bow);
        lockedTarget = target == null ? null : target.getUUID();
        entityData.set(LOCKED_TARGET_ID, target == null ? -1 : target.getId());
    }

    private StarlightArrowProjectile(ServerLevel level, Vec3 start, ServerPlayer shooter, @Nullable ItemStack bow) {
        super(EntitiesAA.STARLIGHT_ARROW.get(), start.x, start.y, start.z, level, ItemsAA.STARLIGHT_ARROW.toStack(), bow);
        setOwner(shooter);
        entityData.set(FALLING, true);
    }

    static void rain(ServerPlayer player, ItemStack bow, Vec3 start, Vec3 direction, float velocity) {
        var level = player.serverLevel();
        ItemStack weapon = bow.isEmpty() ? null : bow;
        var arrow = new StarlightArrowProjectile(level, start, player, weapon);
        arrow.setBaseDamage(ModConfigAA.nightHunterVolleyArrowBaseDamage());
        arrow.shoot(direction.x, direction.y, direction.z, velocity, 0);
        if (weapon != null) {
            EnchantmentHelper.onProjectileSpawned(level, weapon, arrow, item -> {});
        }
        level.addFreshEntity(arrow);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FALLING, false);
        builder.define(EMBEDDED, false);
        builder.define(LOCKED_TARGET_ID, -1);
    }

    public boolean falling() {
        return entityData.get(FALLING);
    }

    public boolean embedded() {
        return level().isClientSide() ? entityData.get(EMBEDDED) : inGround;
    }

    public Vec3 shaftDirection() {
        return Vec3.directionFromRotation(-getXRot(), -getYRot());
    }

    @Override
    public void shoot(double x, double y, double z, float velocity, float inaccuracy) {
        super.shoot(x, y, z, falling() ? velocity : velocity * FOCUS_SPEED, inaccuracy);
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
    public void onAboveBubbleCol(boolean downwards) {
    }

    @Override
    public void tick() {
        if (!embedded() && !falling()) {
            if (level() instanceof ServerLevel serverLevel) {
                if (lockedTarget != null) {
                    if (serverLevel.getEntity(lockedTarget) instanceof LivingEntity target) {
                        guide(serverLevel, position(), target);
                    } else {
                        clearLock();
                    }
                }
            } else {
                int targetId = entityData.get(LOCKED_TARGET_ID);
                if (targetId >= 0 && level().getEntity(targetId) instanceof LivingEntity target) {
                    guide(level(), position(), target);
                }
            }
        }
        super.tick();
        if (level().isClientSide()) {
            // Keep nominal speed in sync with vanilla 0.99 air drag so we can detect 3.9-clamped motion packets.
            if (!embedded() && clientNominalSpeed > 0.0) {
                clientNominalSpeed *= 0.99;
            }
        } else if (!isRemoved()) {
            entityData.set(EMBEDDED, inGround);
            if (inGround) {
                clearLock();
                if (inGroundTime >= (falling() ? RAIN_GROUND_TICKS : FOCUS_GROUND_TICKS)) discard();
            } else if (++flightTicks >= (falling() ? RAIN_FLIGHT_TICKS : FOCUS_FLIGHT_TICKS)) {
                discard();
            }
        }
    }

    @Override
    public void lerpMotion(double x, double y, double z) {
        // Vanilla ClientboundSetEntityMotionPacket clamps each axis to [-3.9, 3.9], which slows and bends
        // full-draw Focus arrows (~4.95 blocks/tick). Ignore clamped packets while client homing/prediction is active.
        if (level().isClientSide() && !embedded() && !falling() && clientNominalSpeed > 3.85) {
            double maxAxis = Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z)));
            if (maxAxis >= 3.85) {
                return;
            }
        }
        super.lerpMotion(x, y, z);
        if (level().isClientSide()) {
            clientNominalSpeed = Math.sqrt(x * x + y * y + z * z);
        }
    }

    private void clearLock() {
        lockedTarget = null;
        if (!level().isClientSide() && entityData.get(LOCKED_TARGET_ID) != -1) {
            entityData.set(LOCKED_TARGET_ID, -1);
        }
    }

    private void guide(Level level, Vec3 start, LivingEntity target) {
        if (!(getOwner() instanceof Player player) || !RainySeasonCombat.canHit(player, target)) {
            clearLock();
            return;
        }

        Vec3 motion = getDeltaMovement();
        double speed = motion.length();
        if (speed < 0.01) return;

        Vec3 center = target.getBoundingBox().getCenter();
        double distance = center.distanceTo(start);
        Vec3 aim = center;
        if (distance > speed * 1.35) {
            double leadTicks = Math.min(5.0, distance / speed * 0.68);
            Vec3 predicted = center.add(target.getKnownMovement().scale(leadTicks));
            if (canGuideTo(level, start, predicted)) aim = predicted;
        }
        if (aim == center && !canGuideTo(level, start, center)) {
            aim = target.getEyePosition();
            if (!canGuideTo(level, start, aim)) return;
        }

        Vec3 offset = aim.subtract(start);
        if (offset.lengthSqr() < 1.0E-6) return;
        Vec3 heading = motion.scale(1 / speed);
        Vec3 toward = offset.normalize();
        double alignment = Mth.clamp(heading.dot(toward), -1.0, 1.0);
        if (alignment < -0.5) {
            clearLock();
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
        setDeltaMovement(heading.scale(Math.cos(turn)).add(across.scale(Math.sin(turn))).scale(speed));
    }

    private boolean canGuideTo(Level level, Vec3 start, Vec3 end) {
        return level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        if (!super.canHitEntity(entity)) return false;
        if (!falling()) return true;
        return getOwner() instanceof Player player && entity instanceof LivingEntity target
                && RainySeasonCombat.canHit(player, target);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        clearLock();
        Vec3 start = position();
        Vec3 motion = getDeltaMovement();
        var targetBounds = result.getEntity() instanceof LivingEntity target ? target.getBoundingBox() : null;
        if (falling()) {
            hitWithVolleyArrow(result);
        } else {
            hitWithFocusArrow(result);
        }
        if (targetBounds != null && level() instanceof ServerLevel level) {
            StarlightArrowEffect.impact(getId(), start, motion, targetBounds, falling(), isRemoved()).send(level);
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        Vec3 start = position();
        Vec3 motion = getDeltaMovement();
        clearLock();
        super.onHitBlock(result);
        if (level() instanceof ServerLevel level) {
            entityData.set(EMBEDDED, inGround);
            if (inGround && motion.lengthSqr() > 1.0E-4) {
                StarlightArrowEffect.blockImpact(getId(), start, motion, result.getLocation(), falling()).send(level);
            }
        }
    }

    private void hitWithFocusArrow(EntityHitResult result) {
        // The vanilla hit calculation scales damage by velocity. Keep the bow's original damage scale.
        setDeltaMovement(getDeltaMovement().scale(1.0 / FOCUS_SPEED));
        super.onHitEntity(result);
        setDeltaMovement(getDeltaMovement().scale(FOCUS_SPEED));
        if (level() instanceof ServerLevel level) {
            SoundsAA.play(level, getX(), getY(), getZ(),
                    SoundsAA.STARLIGHT_ARROW_HIT, SoundSource.PLAYERS,
                    0.68F, 0.96F + random.nextFloat() * 0.12F);
        }
    }

    private void hitWithVolleyArrow(EntityHitResult result) {
        if (!(level() instanceof ServerLevel level)) return;
        if (result.getEntity() instanceof LivingEntity victim && getOwner() instanceof Player owner
                && RainySeasonCombat.canHit(owner, victim)) {
            var source = DamageTypesAA.source(level, DamageTypesAA.VOLLEY_ARROW, this, owner);
            ItemStack weapon = getWeaponItem();
            double baseDamage = getBaseDamage();
            if (weapon != null && !weapon.isEmpty()) {
                baseDamage = EnchantmentHelper.modifyDamage(level, weapon, victim, source, (float) baseDamage);
            }
            float damage = Mth.ceil(Mth.clamp(getDeltaMovement().length() * baseDamage, 0.0, Integer.MAX_VALUE));
            int prevFireTicks = victim.getRemainingFireTicks();
            if (isOnFire()) {
                victim.igniteForSeconds(5.0F);
            }
            if (AstralBladeCombat.hurtIndependently(victim, source, damage)) {
                doKnockback(victim, source);
                if (weapon != null && !weapon.isEmpty()) {
                    EnchantmentHelper.doPostAttackEffectsWithItemSource(level, victim, source, weapon);
                }
                if (VOLLEY_HIT_SOUND_COOLDOWN.tryAcquire(owner.getUUID(), level.getGameTime(), 2)) {
                    SoundsAA.play(level, getX(), getY(), getZ(),
                            SoundsAA.STARLIGHT_ARROW_HIT, SoundSource.PLAYERS,
                            0.54F, 0.94F + random.nextFloat() * 0.22F);
                }
            } else {
                victim.setRemainingFireTicks(prevFireTicks);
            }
        }
        discard();
    }

    @Override
    public void playSound(SoundEvent sound, float volume, float pitch) {
        // Suppress vanilla AbstractArrow hit sound so SoundsAA.STARLIGHT_ARROW_HIT owns audio & subtitles.
        if (sound == SoundEvents.ARROW_HIT || sound == getHitGroundSoundEvent()) {
            return;
        }
        super.playSound(sound, volume, pitch);
    }

    public static void removeCooldown(UUID playerId) {
        VOLLEY_HIT_SOUND_COOLDOWN.remove(playerId);
    }

    public static void clearCooldowns() {
        VOLLEY_HIT_SOUND_COOLDOWN.clear();
    }

    @Override
    public void playerTouch(Player player) {
        if (!isRemoved() && inGround && player.isAlive() && !player.isSpectator() && level() instanceof ServerLevel level) {
            StarlightArrowEffect.dissolve(getId(), position(), shaftDirection(), falling()).send(level);
            SoundsAA.play(level, getX(), getY(), getZ(),
                    SoundsAA.STARLIGHT_ARROW_DISSOLVE, SoundSource.PLAYERS,
                    0.48F, 0.96F + random.nextFloat() * 0.16F);
            discard();
        }
    }

    @Override
    public void setOwner(@Nullable Entity owner) {
        if (owner != getOwner()) clearLock();
        super.setOwner(owner);
        pickup = Pickup.DISALLOWED;
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return ItemsAA.STARLIGHT_ARROW.toStack();
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
        Vec3 movement = getDeltaMovement();
        buffer.writeDouble(movement.x);
        buffer.writeDouble(movement.y);
        buffer.writeDouble(movement.z);
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buffer) {
        double vx = buffer.readDouble();
        double vy = buffer.readDouble();
        double vz = buffer.readDouble();
        setDeltaMovement(vx, vy, vz);
        clientNominalSpeed = Math.sqrt(vx * vx + vy * vy + vz * vz);
    }
}
