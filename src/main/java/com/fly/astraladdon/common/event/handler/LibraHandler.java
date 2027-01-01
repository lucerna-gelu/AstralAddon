package com.fly.astraladdon.common.event.handler;

import com.fly.astraladdon.common.entity.LibraCombat;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.mixin.AccessorLivingEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

public class LibraHandler {

    // Registered at HIGH (below AstralVeilHandler at HIGHEST) so deflected hits are skipped,
    // while armor, resistance, Star Shield, and Celestial Mantle have not yet reduced the damage.
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        DamageSource source = event.getSource();
        float effectiveRaw = event.getOriginalAmount();
        if (player.invulnerableTime > 10 && !source.is(DamageTypeTags.BYPASSES_COOLDOWN)) {
            float lastHurt = ((AccessorLivingEntity) player).astraladdon$getLastHurt();
            if (event.getAmount() <= lastHurt) return;
            effectiveRaw = Math.max(0F, effectiveRaw - lastHurt);
        }
        LibraCombat.recordRawDamage(player, source, effectiveRaw);
    }

    // Triggers afterlife species karma immediately when attacking a debt-bearing species beyond passive range.
    public static void onDamageDealt(LivingDamageEvent.Post event) {
        if (event.getSource().is(DamageTypesAA.LIBRA_FATE)) return;
        LivingEntity victim = event.getEntity();
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && victim != attacker) {
            LibraCombat.onPlayerAttackedTarget(attacker, victim);
        }
    }
}
