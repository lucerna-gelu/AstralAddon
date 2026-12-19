package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.attunement.BladeCombatStats;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;

public final class BladeClientMarks {
    private static ClientLevel level;
    private static final Map<Integer, Long> frozen = new HashMap<>();
    private static final Map<Integer, Map<Integer, Long>> chainTargets = new HashMap<>();

    private BladeClientMarks() {}

    public static boolean isChainTarget(Entity entity) {
        if (chainTargets.isEmpty() || !(entity instanceof LivingEntity living) || !living.isAlive() || entity.level() != level) {
            return false;
        }
        var chains = chainTargets.get(entity.getId());
        if (chains == null || chains.isEmpty()) {
            return false;
        }
        long now = level.getGameTime();
        for (long expiry : chains.values()) {
            if (now < expiry) return true;
        }
        return false;
    }

    static void markChainTarget(ClientLevel current, int id, int bladeId) {
        useLevel(current);
        long now = current.getGameTime();
        chainTargets.values().removeIf(chains -> {
            chains.values().removeIf(expiry -> expiry <= now);
            return chains.isEmpty();
        });
        chainTargets.computeIfAbsent(id, key -> new HashMap<>()).put(bladeId, now + 10);
    }

    static boolean isChainTarget(int id, int bladeId) {
        var chains = chainTargets.get(id);
        return level != null && chains != null && chains.getOrDefault(bladeId, 0L) > level.getGameTime();
    }

    static void clearChainTarget(int id, int bladeId) {
        var chains = chainTargets.get(id);
        if (chains != null) {
            chains.remove(bladeId);
            if (chains.isEmpty()) {
                chainTargets.remove(id);
            }
        }
    }

    static void markTimeStop(ClientLevel current, int id) {
        useLevel(current);
        long time = current.getGameTime();
        frozen.values().removeIf(expiry -> expiry < time);
        frozen.put(id, time + BladeCombatStats.HOROLOGIUM_TICKS + 4);
    }

    public static boolean hasBladeTimeStop(Entity entity) {
        if (entity.level() != level || level == null) {
            return false;
        }
        Long expiry = frozen.get(entity.getId());
        return expiry != null && expiry >= level.getGameTime();
    }

    public static void tick(ClientLevel current) {
        useLevel(current);
        if (current == null || current.getGameTime() % 20 != 0) {
            return;
        }
        long now = current.getGameTime();
        if (!frozen.isEmpty()) {
            frozen.values().removeIf(expiry -> expiry < now);
        }
        if (!chainTargets.isEmpty()) {
            chainTargets.values().removeIf(chains -> {
                chains.values().removeIf(expiry -> expiry <= now);
                return chains.isEmpty();
            });
        }
    }

    public static void useLevel(ClientLevel current) {
        if (level != current) {
            level = current;
            frozen.clear();
            chainTargets.clear();
        }
    }
}
