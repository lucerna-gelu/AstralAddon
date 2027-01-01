package com.fly.astraladdon.common.spectral;

import com.fly.astraladdon.common.config.ModConfigAA;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Persistent server storage for Astral Phantasm authority grants and damage-adaptation memories.
 */
public class SpectralData extends SavedData {

    public static final int RETAINED_SLOTS = 5;

    private static final String NAME = "astraladdon_spectral_authority";
    private static final Factory<SpectralData> FACTORY = new Factory<>(SpectralData::new, SpectralData::load);
    private static final Comparator<Map.Entry<String, AdaptationEntry>> THREAT_ORDER = (first, second) -> {
        int cmp = Float.compare(second.getValue().peakRawDamage, first.getValue().peakRawDamage);
        if (cmp != 0) return cmp;
        cmp = Integer.compare(second.getValue().stage, first.getValue().stage);
        if (cmp != 0) return cmp;
        return Long.compare(second.getValue().lastHitTick, first.getValue().lastHitTick);
    };

    private final Set<UUID> granted = new HashSet<>();
    private final Map<UUID, Map<String, AdaptationEntry>> adaptations = new HashMap<>();
    private final Map<UUID, Long> lastCombatHit = new HashMap<>();

    public static SpectralData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    public boolean has(UUID playerId) {
        return this.granted.contains(playerId);
    }

    public Set<UUID> grantedOwners() {
        return Set.copyOf(this.granted);
    }

    public boolean grant(UUID playerId) {
        if (!this.granted.add(playerId)) return false;
        this.setDirty();
        return true;
    }

    public boolean revoke(UUID playerId) {
        if (!this.granted.remove(playerId)) return false;
        this.adaptations.remove(playerId);
        this.lastCombatHit.remove(playerId);
        this.setDirty();
        return true;
    }

    public Map<String, AdaptationEntry> entriesFor(UUID playerId) {
        return this.adaptations.computeIfAbsent(playerId, ignored -> new LinkedHashMap<>());
    }

    public Map<String, AdaptationEntry> existingEntries(UUID playerId) {
        return this.adaptations.getOrDefault(playerId, Map.of());
    }

    public void markCombatHit(UUID playerId, long gameTime) {
        this.lastCombatHit.put(playerId, gameTime);
    }

    public long lastCombatHit(UUID playerId) {
        return this.lastCombatHit.getOrDefault(playerId, -100000L);
    }

    /**
     * Retains only the highest-threat sources (by peak raw damage, then stage, then recency)
     * once the player leaves combat.
     */
    public boolean trimToTopRetained(UUID playerId) {
        int limit = ModConfigAA.spectralRetainedAdaptationSlots();
        Map<String, AdaptationEntry> map = this.adaptations.get(playerId);
        if (map == null || map.size() <= limit) return false;
        List<Map.Entry<String, AdaptationEntry>> sorted = new ArrayList<>(map.entrySet());
        sorted.sort(THREAT_ORDER);
        Map<String, AdaptationEntry> retained = new LinkedHashMap<>(limit);
        for (int i = 0; i < limit; i++) {
            Map.Entry<String, AdaptationEntry> entry = sorted.get(i);
            retained.put(entry.getKey(), entry.getValue());
        }
        this.adaptations.put(playerId, retained);
        this.setDirty();
        return true;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag players = new ListTag();
        for (UUID id : this.granted) {
            CompoundTag playerTag = new CompoundTag();
            playerTag.putUUID("uuid", id);
            Map<String, AdaptationEntry> map = this.adaptations.get(id);
            if (map != null && !map.isEmpty()) {
                int limit = ModConfigAA.spectralRetainedAdaptationSlots();
                List<Map.Entry<String, AdaptationEntry>> toSave = new ArrayList<>(map.entrySet());
                if (toSave.size() > limit) {
                    toSave.sort(THREAT_ORDER);
                    toSave = toSave.subList(0, limit);
                }
                ListTag list = new ListTag();
                for (Map.Entry<String, AdaptationEntry> entry : toSave) {
                    CompoundTag adaptTag = new CompoundTag();
                    adaptTag.putString("key", entry.getKey());
                    adaptTag.putInt("stage", entry.getValue().stage);
                    adaptTag.putFloat("peak", entry.getValue().peakRawDamage);
                    adaptTag.putLong("last_hit", entry.getValue().lastHitTick);
                    list.add(adaptTag);
                }
                playerTag.put("adaptations", list);
            }
            players.add(playerTag);
        }
        tag.put("players", players);
        return tag;
    }

    private static SpectralData load(CompoundTag tag, HolderLookup.Provider registries) {
        SpectralData data = new SpectralData();
        for (Tag entryTag : tag.getList("players", Tag.TAG_COMPOUND)) {
            CompoundTag playerTag = (CompoundTag) entryTag;
            if (!playerTag.hasUUID("uuid")) continue;
            UUID id = playerTag.getUUID("uuid");
            data.granted.add(id);
            Map<String, AdaptationEntry> map = new LinkedHashMap<>();
            for (Tag adaptEntry : playerTag.getList("adaptations", Tag.TAG_COMPOUND)) {
                CompoundTag adapt = (CompoundTag) adaptEntry;
                String key = adapt.getString("key");
                if (key.isEmpty()) continue;
                int stage = Math.clamp(adapt.getInt("stage"), 1, 20);
                float peak = Math.max(0.0F, adapt.getFloat("peak"));
                long lastHit = adapt.getLong("last_hit");
                map.put(key, new AdaptationEntry(stage, peak, lastHit, -100000L));
            }
            if (!map.isEmpty()) {
                data.adaptations.put(id, map);
            }
        }
        return data;
    }

    public static class AdaptationEntry {

        public int stage;
        public float peakRawDamage;
        public long lastHitTick;
        public long lastStepTick;

        public AdaptationEntry(int stage, float peakRawDamage, long lastHitTick, long lastStepTick) {
            this.stage = stage;
            this.peakRawDamage = peakRawDamage;
            this.lastHitTick = lastHitTick;
            this.lastStepTick = lastStepTick;
        }
    }
}
