package com.fly.astraladdon.common.event.handler;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.entity.BottledStarProjectile;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.starlight.StarShield;
import com.fly.astraladdon.common.visual.BottledStarsEffect;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import hellfirepvp.astralsorcery.common.integration.IntegrationCurios;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class BottledStarsHandler {

    public static final double SHOCKWAVE_RADIUS = 10.0;
    public static final int DESCENT_TICKS = 4;
    public static final int VEIL_TICKS = 200;

    private static final int MAX_BOLTS = 12;
    private static final int BOLTS_PER_TARGET = 3;
    private static final Map<ServerLevel, List<PendingBurst>> BURSTS = new HashMap<>();

    public static boolean rescue(ServerPlayer player, DamageSource source, float previousHealth) {
        if (previousHealth <= 0F || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        return activate(player, previousHealth);
    }

    public static boolean activate(ServerPlayer player) {
        return player.isAlive() && activate(player, player.getHealth());
    }

    public static boolean canUse(ServerPlayer player) {
        return StellarMana.canUseEquipment(player);
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        List<PendingBurst> bursts = BURSTS.get(level);
        if (bursts == null) return;
        List<PendingBurst> ready = new ArrayList<>();
        bursts.removeIf(burst -> {
            if (burst.impactAt() > level.getGameTime()) return false;
            ready.add(burst);
            return true;
        });
        if (bursts.isEmpty()) {
            BURSTS.remove(level);
        }
        for (PendingBurst burst : ready) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(burst.owner());
            if (player != null && player.isAlive() && player.serverLevel() == level) {
                shockwave(level, player, burst);
            }
        }
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            BURSTS.remove(level);
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        BURSTS.clear();
    }

    public static boolean isHostile(ServerPlayer player, LivingEntity target) {
        if (!(target instanceof Mob mob) || !target.isAlive() || player.isAlliedTo(target) || target.isAlliedTo(player)) {
            return false;
        }
        if (target instanceof OwnableEntity ownable && player.getUUID().equals(ownable.getOwnerUUID())) {
            return false;
        }
        return mob.getTarget() == player || (target instanceof NeutralMob neutral ? neutral.isAngryAt(player) : target instanceof Enemy);
    }

    private static boolean equipped(ServerPlayer player) {
        return !IntegrationCurios.getCurio(player, stack -> stack.is(ItemsAA.BOTTLED_STARS)).isEmpty();
    }

    private static boolean activate(ServerPlayer player, float health) {
        if (player.isSpectator() || !equipped(player) || !canUse(player)
                || !StellarManaHandler.spendStars(player, ModConfigAA.bottledStarsRescueStarCost(),
                        StellarManaSpendEffect.Style.STAR_SHATTER)) {
            return false;
        }

        player.setHealth(health);
        StarShield.fill(player);
        int veilTicks = ModConfigAA.bottledStarsVeilDurationTicks();
        if (veilTicks > 0) {
            AstralVeilHandler.apply(player, veilTicks);
        }
        callStarlight(player.serverLevel(), player);
        return true;
    }

    private static void callStarlight(ServerLevel level, ServerPlayer player) {
        Vec3 origin = player.position();
        Vec3 eye = player.getEyePosition();
        double height = level.canSeeSky(BlockPos.containing(eye)) ? 23.0 : 8.0;
        Vec3 above = eye.add(0, height, 0);
        BlockHitResult ceiling = level.clip(new ClipContext(eye, above, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (ceiling.getType() == HitResult.Type.BLOCK) {
            above = ceiling.getLocation().add(0, -0.05, 0);
        }
        new BottledStarsEffect(BottledStarsEffect.Kind.RESCUE, player.getId(), origin, above)
                .sendToNearby(level, player.blockPosition());
        SoundsAA.play(level, origin.x, origin.y + 1.0, origin.z,
                SoundsAA.BOTTLED_STARS_RESCUE, SoundSource.PLAYERS, 1.0F, 1.0F);
        BURSTS.computeIfAbsent(level, key -> new ArrayList<>())
                .add(new PendingBurst(player.getUUID(), origin, eye, level.getGameTime() + DESCENT_TICKS));
    }

    private static void shockwave(ServerLevel level, ServerPlayer player, PendingBurst burst) {
        Vec3 origin = burst.origin();
        new BottledStarsEffect(BottledStarsEffect.Kind.SHOCKWAVE, player.getId(), origin, Vec3.ZERO)
                .sendToNearby(level, BlockPos.containing(origin));
        SoundsAA.play(level, origin.x, origin.y + 0.6, origin.z,
                SoundsAA.BOTTLED_STARS_SHOCKWAVE, SoundSource.PLAYERS, 0.96F, 1.0F);
        double radiusSqr = SHOCKWAVE_RADIUS * SHOCKWAVE_RADIUS;
        AABB bounds = AABB.ofSize(origin.add(0, 0.9, 0), SHOCKWAVE_RADIUS * 2, 9.8, SHOCKWAVE_RADIUS * 2);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, bounds,
                target -> target.position().subtract(origin).horizontalDistanceSqr() <= radiusSqr
                        && isHostile(player, target)
                        && level.clip(new ClipContext(burst.eye(), target.getEyePosition(), ClipContext.Block.COLLIDER,
                                ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS);
        targets.sort(Comparator.comparingDouble(target -> target.distanceToSqr(origin)));
        for (LivingEntity target : targets) {
            Vec3 away = target.position().subtract(origin);
            double distance = away.horizontalDistance();
            target.knockback(0.7 + 1.05 * (1.0 - distance / SHOCKWAVE_RADIUS), -away.x, -away.z);
        }

        int count = Math.min(MAX_BOLTS, targets.size() * BOLTS_PER_TARGET);
        double rotation = player.getRandom().nextDouble() * Math.TAU;
        for (int i = 0; i < count; i++) {
            double angle = rotation + Math.TAU * i / count;
            Vec3 direction = new Vec3(Math.cos(angle), 0.35 + player.getRandom().nextDouble() * 0.4, Math.sin(angle));
            BottledStarProjectile.launch(level, player, targets.get(i % targets.size()), origin.add(0, 0.95, 0), direction);
        }
    }

    private record PendingBurst(UUID owner, Vec3 origin, Vec3 eye, long impactAt) {}
}
