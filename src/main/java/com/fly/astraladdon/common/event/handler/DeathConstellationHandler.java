package com.fly.astraladdon.common.event.handler;

import com.fly.astraladdon.common.entity.AstralBladeCombat;
import com.fly.astraladdon.common.entity.StarlightArrowProjectile;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.visual.DeathConstellationEffect;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Triggers death-constellation visuals whenever a non-player creature is slain by a registered
 * Astral Addon magical damage type or custom damage source matcher.
 */
public final class DeathConstellationHandler {
    private static final int PRISM_GLOW = 0xFFC85A;
    private static final int STAR_RAIN_GLOW = 0x8BE8FF;
    private static final int STARLIGHT_ARROW_GLOW = 0xB49AFF;
    private static final int BOTTLED_STAR_GLOW = 0xFFE898;
    private static final int LIBRA_FATE_GLOW = 0xF2D88A;

    private record SourceMatcher(Predicate<DamageSource> predicate, ToIntFunction<DamageSource> colorResolver) {}

    private static final Map<ResourceKey<DamageType>, ToIntFunction<DamageSource>> DAMAGE_TYPE_COLORS = new LinkedHashMap<>();
    private static final List<SourceMatcher> CUSTOM_MATCHERS = new CopyOnWriteArrayList<>();

    static {
        register(DamageTypesAA.PRISM_BOLT, PRISM_GLOW);
        register(DamageTypesAA.PRISM_BEAM, PRISM_GLOW);
        register(DamageTypesAA.BLADE, AstralBladeCombat::deathConstellationColor);
        register(DamageTypesAA.BLADE_ECHO, AstralBladeCombat::deathConstellationColor);
        register(DamageTypesAA.STARFIRE, AstralBladeCombat::deathConstellationColor);
        register(DamageTypesAA.STAR_RAIN, STAR_RAIN_GLOW);
        register(DamageTypesAA.VOLLEY_ARROW, STARLIGHT_ARROW_GLOW);
        register(DamageTypesAA.BOTTLED_STAR, BOTTLED_STAR_GLOW);
        register(DamageTypesAA.LIBRA_FATE, LIBRA_FATE_GLOW);
        // Focus arrows use the vanilla arrow damage type with StarlightArrowProjectile as direct entity.
        registerMatcher(source -> source.getDirectEntity() instanceof StarlightArrowProjectile, source -> STARLIGHT_ARROW_GLOW);
    }

    private DeathConstellationHandler() {}

    public static void register(ResourceKey<DamageType> damageType, int glowColor) {
        DAMAGE_TYPE_COLORS.put(damageType, source -> glowColor);
    }

    public static void register(ResourceKey<DamageType> damageType, ToIntFunction<DamageSource> colorResolver) {
        DAMAGE_TYPE_COLORS.put(damageType, colorResolver);
    }

    public static void registerMatcher(Predicate<DamageSource> predicate, ToIntFunction<DamageSource> colorResolver) {
        CUSTOM_MATCHERS.add(new SourceMatcher(predicate, colorResolver));
    }

    public static void onLivingDeath(LivingDeathEvent event) {
        var victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel) || victim instanceof Player) return;
        var source = event.getSource();
        Integer glowColor = resolveGlowColor(source);
        if (glowColor == null) return;
        var claim = WhereStarsReturnHandler.claim(victim, source);
        if (claim != null) {
            DeathConstellationEffect.send(victim, glowColor, claim.absorber(), claim.flightTicks(), claim.absorbMainStar());
        } else {
            DeathConstellationEffect.send(victim, glowColor);
        }
    }

    private static Integer resolveGlowColor(DamageSource source) {
        var keyOpt = source.typeHolder().unwrapKey();
        if (keyOpt.isPresent()) {
            ToIntFunction<DamageSource> resolver = DAMAGE_TYPE_COLORS.get(keyOpt.get());
            if (resolver != null) return resolver.applyAsInt(source);
        }
        for (SourceMatcher matcher : CUSTOM_MATCHERS) {
            if (matcher.predicate().test(source)) {
                return matcher.colorResolver().applyAsInt(source);
            }
        }
        return null;
    }
}
