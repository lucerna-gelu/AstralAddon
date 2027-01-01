package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.event.handler.StellarManaHandler;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.util.CooldownTracker;
import com.fly.astraladdon.common.visual.RainySeasonEffect;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

public class RainySeasonCombat {

    public static final int OPEN_TICKS = 6;
    public static final int GLIMMER_COST_INTERVAL = 10;

    public static final double RAIN_RADIUS = 20.0;
    public static final double RAIN_MAX_Y = 5.5;
    public static final int RAIN_HIT_INTERVAL = 6;

    public static final double LOCK_RANGE = 160.0;
    public static final double LOCK_KEEP_RANGE = 176.0;
    public static final double LOCK_MAX_ANGLE_RAD = Math.toRadians(12.0);
    public static final double LOCK_KEEP_ANGLE_RAD = Math.toRadians(36.0);
    public static final int LOCK_CHARGE_TICKS = 36;
    public static final int LOCK_COOLDOWN_TICKS = 16;

    public static final double STAR_IMPACT_RADIUS = 10.0;

    public static final double DOWNPOUR_RADIUS = 10.0;
    public static final double DOWNPOUR_MAX_Y = 6.0;
    public static final int DOWNPOUR_DURATION = 300;
    public static final int DOWNPOUR_HIT_INTERVAL = 4;

    private static final int HIT_SOUND_COOLDOWN = 4;
    private static final int RAIN_TOGGLE_SOUND_COOLDOWN = 8;

    private static final AtomicInteger NEXT_DOWNPOUR_ID = new AtomicInteger(1);
    private static final Map<ServerLevel, List<DownpourField>> DOWNPOURS = new HashMap<>();

    public static double rainGlimmerCost() {
        return ModConfigAA.rainySeasonRainGlimmerCostPerHalfSec();
    }

    public static int meteorStarCost() {
        return ModConfigAA.rainySeasonMeteorStarCost();
    }

    public static boolean canUse(Player player) {
        return StellarMana.canUseEquipment(player);
    }

    public static boolean isRaining(ServerPlayer player) {
        return player.getData(AttachmentsAA.RAINY_SEASON).raining;
    }

    public static void setRaining(ServerPlayer player, boolean active) {
        CastState cast = player.getData(AttachmentsAA.RAINY_SEASON);
        long now = player.serverLevel().getGameTime();
        if (!active) {
            if (cast.raining) {
                stopRain(player, cast);
            }
            return;
        }
        if (cast.raining || now == cast.lastRainToggleTick) return;
        if (!player.isAlive() || player.isSpectator()
                || !player.getMainHandItem().is(ItemsAA.RAINY_SEASON)
                || !canUse(player)) {
            return;
        }
        if (StellarManaHandler.availableGlimmer(player) + 1.0E-6 < rainGlimmerCost()) {
            SoundsAA.playInsufficient(player);
            return;
        }
        cast.raining = true;
        cast.rainAge = 0;
        cast.lastRainToggleTick = now;
        if (!isLocking(player) && CooldownTracker.ready(now, cast.lastRainSoundTick, RAIN_TOGGLE_SOUND_COOLDOWN)) {
            cast.lastRainSoundTick = now;
            SoundsAA.play(player.serverLevel(), player.getX(), player.getEyeY(), player.getZ(),
                    SoundsAA.RAINY_SEASON_OPEN, SoundSource.PLAYERS, 0.80F, 1.0F);
        }
    }

    public static void clearPlayerState(ServerPlayer player) {
        CastState cast = player.getData(AttachmentsAA.RAINY_SEASON);
        if (cast.raining) {
            stopRain(player, cast);
        }
        cast.resetLock();
    }

    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearPlayerState(player);
        }
    }

    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearPlayerState(player);
        }
    }

    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearPlayerState(player);
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        DOWNPOURS.clear();
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        CastState cast = player.getData(AttachmentsAA.RAINY_SEASON);
        if (!cast.raining) return;
        if (!player.isAlive() || player.isSpectator()
                || !player.getMainHandItem().is(ItemsAA.RAINY_SEASON)
                || !canUse(player)) {
            stopRain(player, cast);
            return;
        }
        int age = cast.rainAge;
        if (age % GLIMMER_COST_INTERVAL == 0 && !StellarManaHandler.spend(
                player, rainGlimmerCost(), StellarManaSpendEffect.Style.STAR_DRIZZLE)) {
            stopRain(player, cast);
            return;
        }
        ServerLevel level = player.serverLevel();
        if (age >= OPEN_TICKS) {
            long now = level.getGameTime();
            boolean allowSound = CooldownTracker.ready(now, cast.lastHitSoundTick, HIT_SOUND_COOLDOWN);
            if (strikeField(level, player, player.position(),
                    RAIN_RADIUS, RAIN_MAX_Y, age, RAIN_HIT_INTERVAL, ModConfigAA.rainySeasonRainDamage(), allowSound) && allowSound) {
                cast.lastHitSoundTick = now;
            }
            if (age % 2 == 0) {
                RainySeasonEffect.umbrellaField(player.getId(), player.position())
                        .sendToNearby(level, player.blockPosition());
            }
        }
        cast.rainAge = age + 1;
    }

    public static boolean beginLockChannel(ServerPlayer player) {
        if (!StellarManaHandler.hasStars(player, meteorStarCost())) {
            SoundsAA.playInsufficient(player);
            return false;
        }
        CastState cast = player.getData(AttachmentsAA.RAINY_SEASON);
        cast.resetLock();
        if (!cast.raining) {
            SoundsAA.play(player.serverLevel(), player.getX(), player.getEyeY(), player.getZ(),
                    SoundsAA.RAINY_SEASON_OPEN, SoundSource.PLAYERS, 0.80F, 1.0F);
        }
        return true;
    }

    public static void endLockChannel(ServerPlayer player) {
        CastState cast = player.getData(AttachmentsAA.RAINY_SEASON);
        cast.resetLock();
        if (!cast.raining) {
            SoundsAA.play(player.serverLevel(), player.getX(), player.getEyeY(), player.getZ(),
                    SoundsAA.RAINY_SEASON_CLOSE, SoundSource.PLAYERS, 0.72F, 1.0F);
        }
    }

    public static void updateLock(ServerPlayer player, int targetId) {
        CastState cast = player.getData(AttachmentsAA.RAINY_SEASON);
        if (targetId < 0 || !player.isAlive() || player.isSpectator()
                || !player.isUsingItem() || !player.getUseItem().is(ItemsAA.RAINY_SEASON)
                || !canUse(player)) {
            cast.resetLock();
            return;
        }
        long now = player.serverLevel().getGameTime();
        if (now < cast.nextLockAllowed || !StellarManaHandler.hasStars(player, meteorStarCost())) {
            cast.resetLock();
            return;
        }
        boolean keeping = cast.lockedTargetId == targetId;
        if (!keeping && now == cast.lastLockPacketTick) {
            return;
        }
        cast.lastLockPacketTick = now;
        double maxRange = keeping ? LOCK_KEEP_RANGE : LOCK_RANGE;
        double maxAngle = keeping ? LOCK_KEEP_ANGLE_RAD : LOCK_MAX_ANGLE_RAD;
        if (!(player.serverLevel().getEntity(targetId) instanceof LivingEntity target)
                || !isValidLockedTarget(player, target, maxRange, maxAngle)) {
            cast.resetLock();
            return;
        }
        if (!keeping) {
            cast.lockedTargetId = targetId;
            cast.lockTicks = 0;
        }
    }

    public static void tickLockChannel(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.getUsedItemHand() != InteractionHand.MAIN_HAND
                || !player.getMainHandItem().is(ItemsAA.RAINY_SEASON) || !canUse(player)) {
            player.stopUsingItem();
            return;
        }
        tickLockCharge(player.serverLevel(), player);
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        List<DownpourField> fields = DOWNPOURS.get(level);
        if (fields == null || fields.isEmpty()) return;

        Iterator<DownpourField> iterator = fields.iterator();
        while (iterator.hasNext()) {
            DownpourField field = iterator.next();
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(field.ownerId);
            if (owner == null || !owner.isAlive() || owner.isSpectator() || owner.serverLevel() != level) {
                RainySeasonEffect.downpourEnd(field.id, field.anchorPos)
                        .sendToNearby(level, BlockPos.containing(field.anchorPos));
                iterator.remove();
                continue;
            }

            int trackedNetId = RainySeasonEffect.STATIONARY;
            if (field.trackedTargetId != null) {
                if (level.getEntity(field.trackedTargetId) instanceof LivingEntity tracked && tracked.isAlive()) {
                    field.anchorPos = tracked.position();
                    trackedNetId = tracked.getId();
                } else {
                    // Target died or disappeared: freeze the downpour field in place at its last position.
                    field.trackedTargetId = null;
                }
            }

            long now = level.getGameTime();
            boolean allowSound = CooldownTracker.ready(now, field.lastHitSoundTick, HIT_SOUND_COOLDOWN);
            if (strikeField(level, owner, field.anchorPos,
                    DOWNPOUR_RADIUS, DOWNPOUR_MAX_Y,
                    field.age, DOWNPOUR_HIT_INTERVAL, ModConfigAA.rainySeasonDownpourDamage(), allowSound) && allowSound) {
                field.lastHitSoundTick = now;
            }
            if (field.age % 2 == 0) {
                RainySeasonEffect.downpourField(field.id, trackedNetId, field.anchorPos)
                        .sendToNearby(level, BlockPos.containing(field.anchorPos));
            }

            field.age++;
            if (field.age >= DOWNPOUR_DURATION) {
                RainySeasonEffect.downpourEnd(field.id, field.anchorPos)
                        .sendToNearby(level, BlockPos.containing(field.anchorPos));
                iterator.remove();
            }
        }

        if (fields.isEmpty()) {
            DOWNPOURS.remove(level);
        }
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            DOWNPOURS.remove(level);
        }
    }

    @Nullable
    public static LivingEntity findCursorTarget(Player player) {
        return findCursorTarget(player, true);
    }

    @Nullable
    public static LivingEntity findCursorTarget(Player player, boolean requiresSight) {
        Level level = player.level();
        Vec3 eye = player.getEyePosition(1F);
        Vec3 look = player.getViewVector(1F).normalize();
        Vec3 rayEnd = eye.add(look.scale(LOCK_RANGE));
        double conePad = LOCK_RANGE * Math.sin(LOCK_MAX_ANGLE_RAD) + 4.0;
        AABB searchBounds = new AABB(eye, rayEnd).inflate(conePad);

        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, searchBounds,
                target -> canHit(player, target))) {
            double score = cursorScore(level, player, eye, look, rayEnd, candidate, LOCK_RANGE, LOCK_MAX_ANGLE_RAD,
                    requiresSight);
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    public static boolean isValidLockedTarget(Player player, LivingEntity target, double maxRange, double maxAngleRad) {
        return isValidLockedTarget(player, target, maxRange, maxAngleRad, true);
    }

    public static boolean isValidLockedTarget(Player player, LivingEntity target, double maxRange, double maxAngleRad,
                                              boolean requiresSight) {
        if (!canHit(player, target)) return false;
        Vec3 eye = player.getEyePosition(1F);
        Vec3 look = player.getViewVector(1F).normalize();
        Vec3 rayEnd = eye.add(look.scale(maxRange));
        return cursorScore(player.level(), player, eye, look, rayEnd, target, maxRange, maxAngleRad,
                requiresSight) < Double.MAX_VALUE;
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

    static void startDownpour(ServerLevel level, ServerPlayer owner, @Nullable LivingEntity target, Vec3 origin) {
        int id = NEXT_DOWNPOUR_ID.getAndIncrement();
        UUID trackedUuid = target != null && target.isAlive() ? target.getUUID() : null;
        int trackedNetId = target != null && target.isAlive() ? target.getId() : RainySeasonEffect.STATIONARY;
        DownpourField field = new DownpourField(id, owner.getUUID(), trackedUuid, origin);
        DOWNPOURS.computeIfAbsent(level, key -> new ArrayList<>()).add(field);
        RainySeasonEffect.downpourField(id, trackedNetId, origin)
                .sendToNearby(level, BlockPos.containing(origin));
    }

    private static boolean isLocking(ServerPlayer player) {
        return player.isUsingItem() && player.getUseItem().is(ItemsAA.RAINY_SEASON);
    }

    private static void stopRain(ServerPlayer player, CastState cast) {
        long now = player.serverLevel().getGameTime();
        boolean hadActiveRain = cast.rainAge > 0;
        cast.raining = false;
        cast.rainAge = 0;
        cast.lastRainToggleTick = now;
        if (hadActiveRain) {
            RainySeasonEffect.umbrellaEnd(player.getId(), player.position())
                    .sendToNearby(player.serverLevel(), player.blockPosition());
        }
        if (!isLocking(player) && hadActiveRain && CooldownTracker.ready(now, cast.lastRainSoundTick, RAIN_TOGGLE_SOUND_COOLDOWN)) {
            cast.lastRainSoundTick = now;
            SoundsAA.play(player.serverLevel(), player.getX(), player.getEyeY(), player.getZ(),
                    SoundsAA.RAINY_SEASON_CLOSE, SoundSource.PLAYERS, 0.72F, 1.0F);
        }
    }

    private static void tickLockCharge(ServerLevel level, ServerPlayer player) {
        CastState cast = player.getData(AttachmentsAA.RAINY_SEASON);
        if (cast.lockedTargetId < 0) return;
        long now = level.getGameTime();
        int starCost = meteorStarCost();
        if (now < cast.nextLockAllowed || !StellarManaHandler.hasStars(player, starCost)) {
            cast.resetLock();
            return;
        }
        if (!(level.getEntity(cast.lockedTargetId) instanceof LivingEntity target)
                || !isValidLockedTarget(player, target, LOCK_KEEP_RANGE, LOCK_KEEP_ANGLE_RAD)) {
            cast.resetLock();
            return;
        }

        cast.lockTicks++;
        if (cast.lockTicks >= LOCK_CHARGE_TICKS) {
            if (StellarManaHandler.spendStars(player, starCost, StellarManaSpendEffect.Style.STAR_RIPPLE)) {
                RainySeasonStarProjectile.launch(level, player, target);
                SoundsAA.play(level, player.getX(), player.getEyeY(), player.getZ(),
                        SoundsAA.RAINY_SEASON_STAR_CAST, SoundSource.PLAYERS, 0.88F, 1.05F);
                cast.nextLockAllowed = now + LOCK_COOLDOWN_TICKS;
            }
            cast.resetLock();
        }
    }

    private static boolean strikeField(ServerLevel level, ServerPlayer owner, Vec3 center,
                                       double radius, double maxY,
                                       int age, int interval, float damage, boolean playSound) {
        double radiusSqr = radius * radius;
        double top = center.y + maxY;
        AABB bounds = new AABB(center.x - radius, level.getMinBuildHeight(), center.z - radius,
                center.x + radius, top, center.z + radius);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, bounds, entity -> {
            if (Math.floorMod(age + entity.getId(), interval) != 0) return false;
            double dx = entity.getX() - center.x;
            double dz = entity.getZ() - center.z;
            return dx * dx + dz * dz <= radiusSqr
                    && canHit(owner, entity)
                    && canRainReach(level, owner, center, top, entity);
        });
        if (candidates.isEmpty()) return false;

        DamageSource source = DamageTypesAA.source(level, DamageTypesAA.STAR_RAIN, owner);
        boolean struckAny = false;
        for (LivingEntity victim : candidates) {
            if (AstralBladeCombat.hurtIndependently(victim, source, damage)) {
                struckAny = true;
            }
        }
        if (struckAny && playSound) {
            SoundsAA.play(level, center.x, center.y + 1.0, center.z,
                    SoundsAA.RAINY_SEASON_HIT, SoundSource.PLAYERS,
                    0.52F, 0.94F + level.random.nextFloat() * 0.24F);
        }
        return struckAny;
    }

    private static boolean canRainReach(ServerLevel level, ServerPlayer owner, Vec3 fieldCenter, double top,
                                        LivingEntity target) {
        Vec3 targetCenter = target.getBoundingBox().getCenter();
        // Open sky or air straight above the target allows stars to fall down regardless of depth.
        Vec3 columnTop = new Vec3(targetCenter.x, Math.max(top, targetCenter.y + 1.0), targetCenter.z);
        BlockPos columnPos = BlockPos.containing(columnTop);
        if (level.getBlockState(columnPos).getCollisionShape(level, columnPos).isEmpty()
                && level.clip(new ClipContext(columnTop, targetCenter, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, owner)).getType() == HitResult.Type.MISS) {
            return true;
        }
        // Otherwise the rain reaches whatever the umbrella itself can see (caves, under overhangs).
        Vec3 fieldCanopy = fieldCenter.add(0, 1.6, 0);
        return level.clip(new ClipContext(fieldCanopy, targetCenter, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, owner)).getType() == HitResult.Type.MISS;
    }

    private static double cursorScore(Level level, Player player, Vec3 eye, Vec3 look, Vec3 rayEnd,
                                      LivingEntity candidate, double maxRange, double maxAngleRad, boolean requiresSight) {
        Vec3 center = candidate.getBoundingBox().getCenter();
        Vec3 offset = center.subtract(eye);
        double dist = offset.length();
        if (dist > maxRange || dist < 1.0E-4) return Double.MAX_VALUE;

        AABB box = candidate.getBoundingBox().inflate(0.35);
        boolean directClip = box.contains(eye) || box.clip(eye, rayEnd).isPresent();
        double effectiveAngle = 0.0;
        if (!directClip) {
            double cos = Mth.clamp(look.dot(offset.scale(1.0 / dist)), -1.0, 1.0);
            double angularHalfWidth = Math.atan2(candidate.getBbWidth() * 0.5 + 0.25, dist);
            effectiveAngle = Math.max(0.0, Math.acos(cos) - angularHalfWidth);
            if (effectiveAngle > maxAngleRad) return Double.MAX_VALUE;
        }

        if (requiresSight && !hasLineOfSight(level, player, eye, candidate)) return Double.MAX_VALUE;

        // Prioritize cursor accuracy even at long range, using distance only as a light tie-breaker.
        return directClip ? dist * 0.0005 : 0.05 + effectiveAngle + dist * 0.0004;
    }

    private static boolean hasLineOfSight(Level level, Player player, Vec3 eye, LivingEntity target) {
        return level.clip(new ClipContext(eye, target.getBoundingBox().getCenter(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS
                || level.clip(new ClipContext(eye, target.getEyePosition(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    public static class CastState {

        private boolean raining;
        private int rainAge;
        private long lastRainToggleTick = CooldownTracker.UNSET;
        private long lastRainSoundTick = CooldownTracker.UNSET;
        private long lastHitSoundTick = CooldownTracker.UNSET;
        private int lockedTargetId = -1;
        private int lockTicks;
        private long nextLockAllowed;
        private long lastLockPacketTick = CooldownTracker.UNSET;

        void resetLock() {
            this.lockedTargetId = -1;
            this.lockTicks = 0;
        }
    }

    private static class DownpourField {

        private final int id;
        private final UUID ownerId;
        @Nullable
        private UUID trackedTargetId;
        private Vec3 anchorPos;
        private int age;
        private long lastHitSoundTick = CooldownTracker.UNSET;

        private DownpourField(int id, UUID ownerId, @Nullable UUID trackedTargetId, Vec3 anchorPos) {
            this.id = id;
            this.ownerId = ownerId;
            this.trackedTargetId = trackedTargetId;
            this.anchorPos = anchorPos;
        }
    }
}
