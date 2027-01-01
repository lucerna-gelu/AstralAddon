package com.fly.astraladdon.common.util;

import com.fly.astraladdon.mixin.AccessorLivingEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

import javax.annotation.Nullable;

public class CombatHelperAA {

    public static boolean hurtIndependently(LivingEntity victim, DamageSource source, float damage) {
        AccessorLivingEntity cooldown = (AccessorLivingEntity) victim;
        int remaining = victim.invulnerableTime;
        float lastHurt = cooldown.astraladdon$getLastHurt();
        try {
            return victim.hurt(source, damage);
        } finally {
            // Preserve extended invulnerability granted during hurt (e.g. Totem or phase transitions).
            if (victim.invulnerableTime <= 20) {
                victim.invulnerableTime = remaining;
                cooldown.astraladdon$setLastHurt(lastHurt);
            }
        }
    }

    @Nullable
    public static LivingEntity unwrapLiving(@Nullable Entity entity) {
        if (entity instanceof PartEntity<?> part) {
            entity = part.getParent();
        }
        return entity instanceof LivingEntity living ? living : null;
    }

    public static boolean canHit(Player player, LivingEntity target) {
        if (target == player || !target.isAlive() || target.isSpectator() || target instanceof ArmorStand) {
            return false;
        }
        if (player.isAlliedTo(target) || target.isAlliedTo(player)) {
            return false;
        }
        if (target instanceof OwnableEntity ownable && player.getUUID().equals(ownable.getOwnerUUID())) {
            return false;
        }
        if (target instanceof TamableAnimal tamable && tamable.isTame() && tamable.getOwnerUUID() != null) {
            return false;
        }
        return !(target instanceof Player victim) || player.canHarmPlayer(victim);
    }

    public static boolean isHostile(ServerPlayer owner, LivingEntity candidate) {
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

    public static boolean hasLineOfSight(Level level, Player player, Vec3 eye, LivingEntity target) {
        return level.clip(new ClipContext(eye, target.getBoundingBox().getCenter(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS
                || level.clip(new ClipContext(eye, target.getEyePosition(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    public static double cursorScore(Level level, Player player, Vec3 eye, Vec3 look, Vec3 rayEnd,
                                     LivingEntity candidate, double maxRange, double maxAngleRad,
                                     double widthPadding, boolean requiresSight) {
        Vec3 center = candidate.getBoundingBox().getCenter();
        Vec3 offset = center.subtract(eye);
        double dist = offset.length();
        if (dist > maxRange || dist < 1.0E-4D) return Double.MAX_VALUE;

        AABB box = candidate.getBoundingBox().inflate(0.35D);
        boolean directClip = box.contains(eye) || box.clip(eye, rayEnd).isPresent();
        double effectiveAngle = 0.0D;
        if (!directClip) {
            double cos = Mth.clamp(look.dot(offset.scale(1.0D / dist)), -1.0D, 1.0D);
            double angularHalfWidth = Math.atan2(candidate.getBbWidth() * 0.5D + widthPadding, dist);
            effectiveAngle = Math.max(0.0D, Math.acos(cos) - angularHalfWidth);
            if (effectiveAngle > maxAngleRad) return Double.MAX_VALUE;
        }

        if (requiresSight && !hasLineOfSight(level, player, eye, candidate)) return Double.MAX_VALUE;
        return directClip ? dist * 0.0005D : 0.05D + effectiveAngle + dist * 0.0004D;
    }

    @Nullable
    public static LivingEntity findCursorTarget(Player player, double maxRange, double maxAngleRad,
                                                boolean requiresSight) {
        Level level = player.level();
        Vec3 eye = player.getEyePosition(1F);
        Vec3 look = player.getViewVector(1F).normalize();
        Vec3 rayEnd = eye.add(look.scale(maxRange));
        double conePad = maxRange * Math.sin(maxAngleRad) + 4.0D;
        AABB searchBounds = new AABB(eye, rayEnd).inflate(conePad);

        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, searchBounds,
                target -> canHit(player, target))) {
            double score = cursorScore(level, player, eye, look, rayEnd, candidate, maxRange, maxAngleRad,
                    0.25D, requiresSight);
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }
}
