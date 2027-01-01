package com.fly.astraladdon.common.util;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class CooldownTracker {

    public static final long UNSET = Long.MIN_VALUE;
    private static final int PRUNE_THRESHOLD = 64;

    private final Map<UUID, Long> lastTicks = new HashMap<>();

    public static boolean ready(long now, long lastTick, long cooldownTicks) {
        return lastTick == UNSET || now < lastTick || now - lastTick >= cooldownTicks;
    }

    public boolean tryAcquire(UUID key, long now, long cooldownTicks) {
        Long last = this.lastTicks.get(key);
        if (last != null && !ready(now, last, cooldownTicks)) {
            return false;
        }
        if (this.lastTicks.size() > PRUNE_THRESHOLD) {
            this.lastTicks.values().removeIf(tick -> ready(now, tick, cooldownTicks));
        }
        this.lastTicks.put(key, now);
        return true;
    }

    public void remove(UUID key) {
        this.lastTicks.remove(key);
    }

    public void clear() {
        this.lastTicks.clear();
    }
}
