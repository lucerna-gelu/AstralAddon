package com.fly.astraladdon.common.event.handler;

import com.fly.astraladdon.common.entity.AstralBladeCombat;
import com.fly.astraladdon.common.entity.StarlightArrowProjectile;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.visual.DeathConstellationEffect;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

public final class DeathConstellationHandler {
    private static final int PRISM_GLOW = 0xFFC85A;
    private static final int STAR_RAIN_GLOW = 0x8BE8FF;
    private static final int STARLIGHT_ARROW_GLOW = 0xB49AFF;
    private static final int BOTTLED_STAR_GLOW = 0xFFE898;
    private static final int LIBRA_FATE_GLOW = 0xF2D88A;

    private DeathConstellationHandler() {}

    public static void onLivingDeath(LivingDeathEvent event) {
        var victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel) || victim instanceof Player) return;
        var source = event.getSource();
        int glowColor;
        if (source.is(DamageTypesAA.PRISM_BOLT) || source.is(DamageTypesAA.PRISM_BEAM)) {
            glowColor = PRISM_GLOW;
        } else if (source.is(DamageTypesAA.BLADE) || source.is(DamageTypesAA.BLADE_ECHO) || source.is(DamageTypesAA.STARFIRE)) {
            glowColor = AstralBladeCombat.deathConstellationColor(source);
        } else if (source.is(DamageTypesAA.STAR_RAIN)) {
            glowColor = STAR_RAIN_GLOW;
        } else if (source.is(DamageTypesAA.VOLLEY_ARROW) || source.getDirectEntity() instanceof StarlightArrowProjectile) {
            // Focus uses the vanilla arrow damage type, with the star arrow as the direct entity.
            glowColor = STARLIGHT_ARROW_GLOW;
        } else if (source.is(DamageTypesAA.BOTTLED_STAR)) {
            glowColor = BOTTLED_STAR_GLOW;
        } else if (source.is(DamageTypesAA.LIBRA_FATE)) {
            glowColor = LIBRA_FATE_GLOW;
        } else {
            return;
        }
        var claim = WhereStarsReturnHandler.claim(victim, source);
        if (claim != null) {
            DeathConstellationEffect.send(victim, glowColor, claim.absorber(), claim.flightTicks(), claim.absorbMainStar());
        } else {
            DeathConstellationEffect.send(victim, glowColor);
        }
    }
}
