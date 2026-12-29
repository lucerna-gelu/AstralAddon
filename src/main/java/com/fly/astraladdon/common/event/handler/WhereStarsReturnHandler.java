package com.fly.astraladdon.common.event.handler;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.util.CooldownTracker;
import hellfirepvp.astralsorcery.common.integration.IntegrationCurios;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class WhereStarsReturnHandler {
    public static final double ABSORB_RADIUS = 32.0;
    public static final int DETACH_TICKS = 27;
    public static final int COMPANION_COUNT = 5;
    public static final int COMPANION_STAGGER = 2;
    public static final int MAIN_STAR_DELAY = 8;
    public static final int ORBIT_HOLD_TICKS = 90;
    public static final int MAX_ORBITING = 6;
    private static final double ABSORB_RADIUS_SQR = ABSORB_RADIUS * ABSORB_RADIUS;
    private static final float[] CHIME_PITCHES = {0.95F, 1.05F, 1.18F, 1.32F, 1.42F};

    private static final Map<UUID, PlayerReturnState> PLAYER_STATES = new HashMap<>();

    private WhereStarsReturnHandler() {}

    public static boolean hasCharm(Player player) {
        return !player.isSpectator() && player.isAlive()
                && StellarMana.canUseEquipment(player)
                && !IntegrationCurios.getCurio(player, stack -> stack.is(ItemsAA.WHERE_STARS_RETURN)).isEmpty();
    }

    @Nullable
    public static Claim claim(LivingEntity victim, DamageSource source) {
        if (!(victim.level() instanceof ServerLevel level)) return null;
        ServerPlayer absorber = findAbsorber(level, victim, source);
        if (absorber == null) return null;

        float maxHealth = Math.max(1F, victim.getMaxHealth());
        boolean weakPassive = maxHealth <= 10F && !(victim instanceof Enemy);
        double glimmerTotal = (weakPassive
                ? Mth.clamp(6.0 + 0.6 * maxHealth, 6.0, 12.0)
                : Mth.clamp(12.0 + 4.0 * Math.sqrt(maxHealth), 12.0, 160.0))
                * ModConfigAA.whereStarsReturnGlimmerMultiplier();
        double starAmount = (weakPassive
                ? 0.0
                : Mth.clamp(0.10 + 0.04 * Math.sqrt(maxHealth), 0.10, 2.0))
                * ModConfigAA.whereStarsReturnStarMultiplier();

        if (glimmerTotal <= 1.0E-6 && starAmount <= 1.0E-6) return null;

        double distance = Math.sqrt(absorber.distanceToSqr(victim));
        int flightTicks = Mth.clamp((int) Math.round(14.0 + distance * 0.65), 14, 42);
        long now = level.getGameTime();
        long baseArrival = now + DETACH_TICKS + flightTicks;

        var state = PLAYER_STATES.computeIfAbsent(absorber.getUUID(), ignored -> new PlayerReturnState());
        if (glimmerTotal > 1.0E-6) {
            double glimmerPerStar = glimmerTotal / COMPANION_COUNT;
            for (int i = 0; i < COMPANION_COUNT; i++) {
                state.pending.add(new PendingStar(baseArrival + (long) i * COMPANION_STAGGER, glimmerPerStar, 0.0));
            }
        }
        if (starAmount > 1.0E-6) {
            state.pending.add(new PendingStar(baseArrival + MAIN_STAR_DELAY, 0.0, starAmount));
        }
        return new Claim(absorber, flightTicks, starAmount > 1.0E-6);
    }

    @Nullable
    private static ServerPlayer findAbsorber(ServerLevel level, LivingEntity victim, DamageSource source) {
        if (source.getEntity() instanceof ServerPlayer killer && killer.serverLevel() == level && hasCharm(killer)) {
            return killer;
        }
        ServerPlayer nearest = null;
        double radius = ModConfigAA.whereStarsReturnAbsorbRadius();
        double bestDist = radius * radius;
        for (ServerPlayer candidate : level.players()) {
            double dist = candidate.distanceToSqr(victim);
            if (dist <= bestDist && hasCharm(candidate)) {
                bestDist = dist;
                nearest = candidate;
            }
        }
        return nearest;
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var state = PLAYER_STATES.get(player.getUUID());
        if (state == null) return;
        if (!hasCharm(player)) {
            PLAYER_STATES.remove(player.getUUID());
            return;
        }

        long now = player.serverLevel().getGameTime();
        boolean absorbedGlimmer = false;
        boolean absorbedStar = false;

        Iterator<PendingStar> pendingIt = state.pending.iterator();
        while (pendingIt.hasNext()) {
            PendingStar star = pendingIt.next();
            if (now < star.arriveAt) continue;
            pendingIt.remove();
            if (star.glimmer > 0.0) {
                if (StellarManaHandler.restoreGlimmer(player, star.glimmer) > 0.0) {
                    absorbedGlimmer = true;
                } else {
                    enqueueOrbiting(state, new OrbitingStar(now + ORBIT_HOLD_TICKS, star.glimmer, 0.0));
                }
            } else if (star.stars > 0.0) {
                if (StellarManaHandler.restoreStars(player, star.stars) > 0.0) {
                    absorbedStar = true;
                } else {
                    enqueueOrbiting(state, new OrbitingStar(now + ORBIT_HOLD_TICKS, 0.0, star.stars));
                }
            }
        }

        if (!state.orbiting.isEmpty()) {
            var mana = StellarManaHandler.currentState(player);
            boolean needsGlimmer = mana.mana() + 1.0E-6 < mana.capacity();
            boolean needsStars = mana.stars() + 1.0E-6 < mana.starCapacity();
            Iterator<OrbitingStar> orbitIt = state.orbiting.iterator();
            while (orbitIt.hasNext()) {
                OrbitingStar orb = orbitIt.next();
                if (now >= orb.expiresAt) {
                    orbitIt.remove();
                    continue;
                }
                if (orb.glimmer > 0.0 && needsGlimmer) {
                    if (StellarManaHandler.restoreGlimmer(player, orb.glimmer) > 0.0) {
                        absorbedGlimmer = true;
                        orbitIt.remove();
                        mana = StellarManaHandler.currentState(player);
                        needsGlimmer = mana.mana() + 1.0E-6 < mana.capacity();
                    }
                } else if (orb.stars > 0.0 && needsStars) {
                    if (StellarManaHandler.restoreStars(player, orb.stars) > 0.0) {
                        absorbedStar = true;
                        orbitIt.remove();
                        mana = StellarManaHandler.currentState(player);
                        needsStars = mana.stars() + 1.0E-6 < mana.starCapacity();
                    }
                }
            }
        }

        if (absorbedGlimmer && CooldownTracker.ready(now, state.lastGlimmerChime, 3)) {
            boolean chaining = state.lastGlimmerChime != CooldownTracker.UNSET
                    && now >= state.lastGlimmerChime && now - state.lastGlimmerChime <= 16;
            state.chimeStep = chaining ? (state.chimeStep + 1) % CHIME_PITCHES.length : 0;
            state.lastGlimmerChime = now;
            SoundsAA.playPersonal(player, SoundsAA.WHERE_STARS_RETURN_GLIMMER, SoundSource.PLAYERS,
                    0.34F, CHIME_PITCHES[state.chimeStep]);
        }
        if (absorbedStar && CooldownTracker.ready(now, state.lastStarChime, 4)) {
            state.lastStarChime = now;
            SoundsAA.playPersonal(player, SoundsAA.WHERE_STARS_RETURN_STAR, SoundSource.PLAYERS, 0.52F, 1.0F);
        }

        if (state.pending.isEmpty() && state.orbiting.isEmpty()) {
            PLAYER_STATES.remove(player.getUUID());
        }
    }

    private static void enqueueOrbiting(PlayerReturnState state, OrbitingStar star) {
        while (state.orbiting.size() >= MAX_ORBITING) {
            state.orbiting.pollFirst();
        }
        state.orbiting.addLast(star);
    }

    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        PLAYER_STATES.remove(event.getEntity().getUUID());
    }

    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        PLAYER_STATES.remove(event.getEntity().getUUID());
    }

    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        PLAYER_STATES.remove(event.getEntity().getUUID());
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        PLAYER_STATES.clear();
    }

    public record Claim(ServerPlayer absorber, int flightTicks, boolean absorbMainStar) {}

    private record PendingStar(long arriveAt, double glimmer, double stars) {}

    private record OrbitingStar(long expiresAt, double glimmer, double stars) {}

    private static final class PlayerReturnState {
        private final List<PendingStar> pending = new ArrayList<>();
        private final Deque<OrbitingStar> orbiting = new ArrayDeque<>();
        private long lastGlimmerChime = Long.MIN_VALUE;
        private long lastStarChime = Long.MIN_VALUE;
        private int chimeStep;
    }
}
