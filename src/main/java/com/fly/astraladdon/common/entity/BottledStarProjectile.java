package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.event.handler.BottledStarsHandler;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.lib.EntitiesAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.util.CooldownTracker;
import com.fly.astraladdon.common.visual.BottledStarsEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public final class BottledStarProjectile extends StellarTrackingProjectile {
    private static final int FAN_TICKS = 5;
    private static final int LIFETIME = 35;
    private static final float DAMAGE = 3.0F;
    private static final CooldownTracker HIT_SOUND_COOLDOWN = new CooldownTracker();
    private UUID targetId;

    public BottledStarProjectile(EntityType<? extends BottledStarProjectile> type, Level level) {
        super(type, level);
    }

    public static void launch(ServerLevel level, ServerPlayer player, LivingEntity target, Vec3 origin, Vec3 direction) {
        var star = EntitiesAA.BOTTLED_STAR.get().create(level);
        if (star == null) return;
        star.setOwner(player);
        star.targetId = target.getUUID();
        star.setPos(origin.add(direction.scale(0.35)));
        star.setDeltaMovement(direction.normalize().scale(0.55));
        level.addFreshEntity(star);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) return;
        if (tickCount >= LIFETIME || !(getOwner() instanceof ServerPlayer player) || !player.isAlive()
                || player.serverLevel() != level
                || targetId == null || !(level.getEntity(targetId) instanceof LivingEntity target)
                || !BottledStarsHandler.isHostile(player, target)) {
            discard();
            return;
        }

        Vec3 motion = getDeltaMovement();
        if (tickCount > FAN_TICKS) {
            Vec3 desired = target.getBoundingBox().getCenter().subtract(position()).normalize();
            double speed = Math.min(1.05, motion.length() + 0.11);
            motion = motion.normalize().lerp(desired, 0.36).normalize().scale(speed);
            setDeltaMovement(motion);
        }
        Vec3 end = position().add(motion);
        var wall = level.clip(new ClipContext(position(), end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        var box = target.getBoundingBox().inflate(0.16);
        var hit = box.clip(position(), wall.getLocation());
        if (tickCount > FAN_TICKS && (hit.isPresent() || box.contains(position()))) {
            AstralBladeCombat.hurtIndependently(target, DamageTypesAA.source(level, DamageTypesAA.BOTTLED_STAR, this, player),
                    ModConfigAA.bottledStarsBoltDamage());
            finish(level, hit.orElse(position()));
        } else if (wall.getType() != HitResult.Type.MISS) {
            finish(level, wall.getLocation());
        } else {
            setPos(end);
        }
    }

    private void finish(ServerLevel level, Vec3 point) {
        new BottledStarsEffect(BottledStarsEffect.Kind.STAR_IMPACT, getId(), point, Vec3.ZERO)
                .sendToNearby(level, BlockPos.containing(point));
        UUID key = getOwner() != null ? getOwner().getUUID() : getUUID();
        if (HIT_SOUND_COOLDOWN.tryAcquire(key, level.getGameTime(), 3)) {
            SoundsAA.play(level, point.x, point.y, point.z,
                    SoundsAA.BOTTLED_STARS_STAR_HIT, SoundSource.PLAYERS,
                    0.56F, 0.92F + level.random.nextFloat() * 0.22F);
        }
        discard();
    }

    public static void clearCooldowns() {
        HIT_SOUND_COOLDOWN.clear();
    }
}
