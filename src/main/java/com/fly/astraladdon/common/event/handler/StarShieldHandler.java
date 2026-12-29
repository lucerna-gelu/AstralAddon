package com.fly.astraladdon.common.event.handler;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.item.CelestialMantleItem;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.starlight.StarShield;
import com.fly.astraladdon.common.visual.CelestialMantleGuard;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class StarShieldHandler {
    private StarShieldHandler() {}

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        float missing = player.getMaxHealth() - StarShield.amount(player);
        if (missing < 0) {
            StarShield.clampToMaxHealth(player);
            return;
        }
        if (missing == 0 || player.isSpectator() || player.tickCount % 20 != 0
                || !hasActiveMantle(player)) return;

        float perSec = ModConfigAA.celestialMantleShieldChargePerSecond();
        if (perSec <= 0F) return;
        float charge = Math.min(perSec, missing);
        double costPerPoint = ModConfigAA.celestialMantleShieldChargeGlimmerPerPoint();
        if (costPerPoint > 1.0E-6) {
            double available = StellarManaHandler.availableGlimmer(player);
            charge = (float) Math.min(charge, available / costPerPoint);
            if (charge <= 1.0E-4F) return;
        }
        if (StellarManaHandler.spendForShieldCharge(player, (float) (charge * costPerPoint))) {
            StarShield.add(player, charge);
            if (StarShield.amount(player) >= player.getMaxHealth() - 1.0E-4F) {
                SoundsAA.playPersonal(player, SoundsAA.STAR_SHIELD_FULL, SoundSource.PLAYERS, 0.48F, 1.0F);
            }
        }
    }

    public static void onDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || event.getSource().is(DamageTypesAA.LIBRA_FATE)) return;

        // NeoForge applies vanilla absorption after this event. Leave that part of the damage intact.
        float damage = event.getNewDamage();
        float remaining = damage - player.getAbsorptionAmount();
        if (remaining <= 0) return;

        boolean mantle = hasActiveMantle(player);
        if (mantle) StarShield.clampToMaxHealth(player);
        Vec3 center = player.getBoundingBox().getCenter();
        Vec3 source = event.getSource().getSourcePosition();
        Vec3 direction = source == null ? player.getLookAngle() : source.subtract(center).normalize();
        if (direction.lengthSqr() < 1E-6) direction = player.getLookAngle();

        float shielded = StarShield.absorb(player, remaining, direction);
        remaining -= shielded;
        float guarded = 0;
        if (remaining > 0 && mantle) {
            float maxGuard = remaining * ModConfigAA.celestialMantleDamageReductionRatio();
            if (maxGuard > 0F) {
                double costPerPoint = ModConfigAA.celestialMantleDamageGuardGlimmerPerPoint();
                if (costPerPoint <= 1.0E-6) {
                    guarded = maxGuard;
                } else {
                    double spent = StellarManaHandler.spendUpTo(
                            player, maxGuard * costPerPoint, StellarManaSpendEffect.Style.SHIELD_WEAVE);
                    guarded = (float) Math.min(maxGuard, spent / costPerPoint);
                }
            }
            if (guarded > 0) {
                new CelestialMantleGuard(player.getId(), direction, player.getHealth() - remaining, guarded)
                        .sendToNearby(player.serverLevel(), player.blockPosition());
                SoundsAA.play(player.serverLevel(), player.getX(), player.getY() + 0.9, player.getZ(),
                        SoundsAA.CELESTIAL_MANTLE_GUARD, SoundSource.PLAYERS,
                        0.78F, 0.95F + player.getRandom().nextFloat() * 0.12F);
            }
        }
        if (shielded > 0 || guarded > 0) event.setNewDamage(Math.max(0, damage - shielded - guarded));
    }

    private static boolean hasActiveMantle(ServerPlayer player) {
        return CelestialMantleItem.isEquipped(player) && StellarMana.canUseEquipment(player);
    }
}
