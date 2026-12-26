package com.fly.astraladdon.common.event.handler;

import com.fly.astraladdon.common.entity.LibraCombat;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

public final class LibraHandler {
    private LibraHandler() {}

    /**
     * Registered at EventPriority.HIGH (below AstralVeilHandler at HIGHEST) so attacks completely
     * swallowed/deflected by Astral Veil are NOT recorded, while all armor, enchantments, resistance,
     * shield blocking, Star Shield, and Celestial Mantle have NOT yet reduced the damage.
     */
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LibraCombat.recordRawDamage(player, event.getSource(), event.getOriginalAmount());
        }
    }

    /**
     * Triggers afterlife species karma immediately whenever the Libra owner attacks a creature of
     * a debt-bearing species (even beyond the 24-block passive radius).
     */
    public static void onDamageDealt(LivingDamageEvent.Post event) {
        if (event.getSource().is(DamageTypesAA.LIBRA_FATE)) return;
        if (event.getSource().getEntity() instanceof ServerPlayer attacker
                && event.getEntity() instanceof LivingEntity victim
                && victim != attacker) {
            LibraCombat.onPlayerAttackedTarget(attacker, victim);
        }
    }
}
