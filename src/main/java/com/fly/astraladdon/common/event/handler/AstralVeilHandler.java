package com.fly.astraladdon.common.event.handler;

import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.visual.AstralVeilImpact;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public class AstralVeilHandler {

    public static void apply(ServerPlayer player, int duration) {
        long until = player.level().getGameTime() + duration;
        if (until > player.getExistingData(AttachmentsAA.ASTRAL_VEIL).orElse(0L)) {
            player.setData(AttachmentsAA.ASTRAL_VEIL, until);
        }
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Long until = player.getExistingDataOrNull(AttachmentsAA.ASTRAL_VEIL);
        if (until != null && until <= player.level().getGameTime()) {
            player.removeData(AttachmentsAA.ASTRAL_VEIL);
        }
    }

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !veiled(player)) return;
        DamageSource source = event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || source.is(DamageTypes.STING)
                || source.is(DamageTypeTags.IS_PROJECTILE)) {
            event.setCanceled(true);
            Vec3 center = player.getBoundingBox().getCenter();
            Vec3 sourcePos = source.getSourcePosition();
            Vec3 normal = sourcePos == null ? player.getLookAngle() : sourcePos.subtract(center).normalize();
            if (normal.lengthSqr() < 1.0E-6) {
                normal = player.getLookAngle();
            }
            Vec3 hitPoint = center.add(normal.scale(0.85));
            veilFlash(player, hitPoint, normal);
            SoundsAA.play(player.serverLevel(), hitPoint.x, hitPoint.y, hitPoint.z,
                    SoundsAA.ASTRAL_VEIL_ABSORB, SoundSource.PLAYERS,
                    0.82F, 0.94F + player.getRandom().nextFloat() * 0.14F);
        }
    }

    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getRayTraceResult() instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof ServerPlayer player) || !veiled(player)) {
            return;
        }
        Projectile projectile = event.getProjectile();
        if (projectile.getOwner() == player) return;
        Vec3 center = player.getBoundingBox().getCenter();
        Vec3 normal = hit.getLocation().subtract(center).multiply(1, 0, 1).normalize();
        Vec3 velocity = projectile.getDeltaMovement();
        if (normal.lengthSqr() < 1.0E-6 || velocity.dot(normal) >= 0) {
            normal = velocity.scale(-1).normalize();
        }
        if (normal.lengthSqr() < 1.0E-6) {
            normal = player.getLookAngle().multiply(1, 0, 1).normalize();
            if (normal.lengthSqr() < 1.0E-6) {
                normal = new Vec3(0, 0, 1);
            }
        }
        Vec3 reflected = velocity.subtract(normal.scale(2 * velocity.dot(normal)));
        if (reflected.lengthSqr() < 0.25) {
            reflected = normal.scale(0.5);
        }
        Vec3 launchVelocity = reflected.add(0, 0.08, 0);
        Vec3 pushPos = projectile.position().add(normal.scale(0.35));
        event.setCanceled(true);
        ProjectileDeflection deflection = (shot, target, random) -> {
            shot.setPos(pushPos);
            shot.setDeltaMovement(launchVelocity);
            shot.hasImpulse = true;
            shot.hurtMarked = true;
        };
        projectile.deflect(deflection, player, projectile.getOwner(), false);
        Vec3 hitPoint = hit.getLocation();
        veilFlash(player, hitPoint, normal);
        SoundsAA.play(player.serverLevel(), hitPoint.x, hitPoint.y, hitPoint.z,
                SoundsAA.ASTRAL_VEIL_DEFLECT, SoundSource.PLAYERS,
                0.86F, 0.94F + player.getRandom().nextFloat() * 0.16F);
    }

    private static boolean veiled(ServerPlayer player) {
        Long until = player.getExistingDataOrNull(AttachmentsAA.ASTRAL_VEIL);
        if (until == null) return false;
        if (until <= player.level().getGameTime()) {
            player.removeData(AttachmentsAA.ASTRAL_VEIL);
            return false;
        }
        return true;
    }

    private static void veilFlash(ServerPlayer player, Vec3 point, Vec3 normal) {
        new AstralVeilImpact(point, normal)
                .sendToNearby(player.serverLevel(), BlockPos.containing(point));
    }
}
