package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.attunement.BladeCombatStats;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;

public class BladeClientMarks {

    private static final Map<Integer, Long> FROZEN = new HashMap<>();
    private static final Map<Integer, Map<Integer, Long>> CHAIN_TARGETS = new HashMap<>();

    private static ClientLevel level;

    public static boolean isChainTarget(Entity entity) {
        if (CHAIN_TARGETS.isEmpty() || !(entity instanceof LivingEntity living) || !living.isAlive() || entity.level() != level) {
            return false;
        }
        Map<Integer, Long> chains = CHAIN_TARGETS.get(entity.getId());
        if (chains == null || chains.isEmpty()) {
            return false;
        }
        long now = level.getGameTime();
        for (long expiry : chains.values()) {
            if (now < expiry) return true;
        }
        return false;
    }

    public static boolean hasBladeTimeStop(Entity entity) {
        if (entity.level() != level || level == null) {
            return false;
        }
        Long expiry = FROZEN.get(entity.getId());
        return expiry != null && expiry >= level.getGameTime();
    }

    public static void tick(ClientLevel current) {
        useLevel(current);
        if (current == null || current.getGameTime() % 20 != 0) {
            return;
        }
        long now = current.getGameTime();
        if (!FROZEN.isEmpty()) {
            FROZEN.values().removeIf(expiry -> expiry < now);
        }
        if (!CHAIN_TARGETS.isEmpty()) {
            CHAIN_TARGETS.values().removeIf(chains -> {
                chains.values().removeIf(expiry -> expiry <= now);
                return chains.isEmpty();
            });
        }
    }

    public static void useLevel(ClientLevel current) {
        if (level != current) {
            level = current;
            FROZEN.clear();
            CHAIN_TARGETS.clear();
        }
    }

    static void markChainTarget(ClientLevel current, int id, int bladeId) {
        useLevel(current);
        long now = current.getGameTime();
        CHAIN_TARGETS.values().removeIf(chains -> {
            chains.values().removeIf(expiry -> expiry <= now);
            return chains.isEmpty();
        });
        CHAIN_TARGETS.computeIfAbsent(id, key -> new HashMap<>()).put(bladeId, now + 10);
    }

    static boolean isChainTarget(int id, int bladeId) {
        Map<Integer, Long> chains = CHAIN_TARGETS.get(id);
        return level != null && chains != null && chains.getOrDefault(bladeId, 0L) > level.getGameTime();
    }

    static void clearChainTarget(int id, int bladeId) {
        Map<Integer, Long> chains = CHAIN_TARGETS.get(id);
        if (chains != null) {
            chains.remove(bladeId);
            if (chains.isEmpty()) {
                CHAIN_TARGETS.remove(id);
            }
        }
    }

    static void markTimeStop(ClientLevel current, int id) {
        useLevel(current);
        long time = current.getGameTime();
        FROZEN.values().removeIf(expiry -> expiry < time);
        FROZEN.put(id, time + BladeCombatStats.HOROLOGIUM_TICKS + 4);
    }
}
