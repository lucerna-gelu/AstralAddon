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
 * Persistent server storage for the Spectral Artifact authority ("星界虚影" / Astral Phantasm):
 * tracks granted players and their damage-adaptation memories (unlimited during combat,
 * trimmed to the top {@value #RETAINED_SLOTS} highest peak-damage sources upon leaving combat).
 */
public final class SpectralData extends SavedData {
    public static final int RETAINED_SLOTS = 5;
    private static final String NAME = "astraladdon_spectral_authority";
    private static final Factory<SpectralData> FACTORY = new Factory<>(SpectralData::new, SpectralData::load);

    private final Set<UUID> granted = new HashSet<>();
    private final Map<UUID, Map<String, AdaptationEntry>> adaptations = new HashMap<>();
    private final Map<UUID, Long> lastCombatHit = new HashMap<>();

    public static SpectralData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    public boolean has(UUID playerId) {
        return granted.contains(playerId);
    }

    public Set<UUID> grantedOwners() {
        return Set.copyOf(granted);
    }

    public boolean grant(UUID playerId) {
        if (!granted.add(playerId)) return false;
        setDirty();
        return true;
    }

    public boolean revoke(UUID playerId) {
        if (!granted.remove(playerId)) return false;
        adaptations.remove(playerId);
        lastCombatHit.remove(playerId);
        setDirty();
        return true;
    }

    public Map<String, AdaptationEntry> entriesFor(UUID playerId) {
        return adaptations.computeIfAbsent(playerId, ignored -> new LinkedHashMap<>());
    }

    public Map<String, AdaptationEntry> existingEntries(UUID playerId) {
        return adaptations.getOrDefault(playerId, Map.of());
    }

    public void markCombatHit(UUID playerId, long gameTime) {
        lastCombatHit.put(playerId, gameTime);
    }

    public long lastCombatHit(UUID playerId) {
        return lastCombatHit.getOrDefault(playerId, -100000L);
    }

    /**
     * Retains only the top {@value #RETAINED_SLOTS} highest-threat sources (sorted by peak raw damage,
     * then adaptation stage, then recency) once the player has left combat.
     */
    public boolean trimToTopRetained(UUID playerId) {
        int limit = ModConfigAA.spectralRetainedAdaptationSlots();
        Map<String, AdaptationEntry> map = adaptations.get(playerId);
        if (map == null || map.size() <= limit) return false;
        List<Map.Entry<String, AdaptationEntry>> sorted = new ArrayList<>(map.entrySet());
        sorted.sort(THREAT_ORDER);
        Map<String, AdaptationEntry> retained = new LinkedHashMap<>(limit);
        for (int i = 0; i < limit; i++) {
            var e = sorted.get(i);
            retained.put(e.getKey(), e.getValue());
        }
        adaptations.put(playerId, retained);
        setDirty();
        return true;
    }

    private static final Comparator<Map.Entry<String, AdaptationEntry>> THREAT_ORDER = (a, b) -> {
        int cmp = Float.compare(b.getValue().peakRawDamage, a.getValue().peakRawDamage);
        if (cmp != 0) return cmp;
        cmp = Integer.compare(b.getValue().stage, a.getValue().stage);
        if (cmp != 0) return cmp;
        return Long.compare(b.getValue().lastHitTick, a.getValue().lastHitTick);
    };

    private static SpectralData load(CompoundTag tag, HolderLookup.Provider registries) {
        SpectralData data = new SpectralData();
        for (Tag entryTag : tag.getList("players", Tag.TAG_COMPOUND)) {
            CompoundTag pTag = (CompoundTag) entryTag;
            if (!pTag.hasUUID("uuid")) continue;
            UUID id = pTag.getUUID("uuid");
            data.granted.add(id);
            Map<String, AdaptationEntry> map = new LinkedHashMap<>();
            for (Tag aTag : pTag.getList("adaptations", Tag.TAG_COMPOUND)) {
                CompoundTag adapt = (CompoundTag) aTag;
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

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag players = new ListTag();
        for (UUID id : granted) {
            CompoundTag pTag = new CompoundTag();
            pTag.putUUID("uuid", id);
            Map<String, AdaptationEntry> map = adaptations.get(id);
            if (map != null && !map.isEmpty()) {
                int limit = ModConfigAA.spectralRetainedAdaptationSlots();
                List<Map.Entry<String, AdaptationEntry>> toSave = new ArrayList<>(map.entrySet());
                if (toSave.size() > limit) {
                    toSave.sort(THREAT_ORDER);
                    toSave = toSave.subList(0, limit);
                }
                ListTag list = new ListTag();
                for (var e : toSave) {
                    CompoundTag aTag = new CompoundTag();
                    aTag.putString("key", e.getKey());
                    aTag.putInt("stage", e.getValue().stage);
                    aTag.putFloat("peak", e.getValue().peakRawDamage);
                    aTag.putLong("last_hit", e.getValue().lastHitTick);
                    list.add(aTag);
                }
                pTag.put("adaptations", list);
            }
            players.add(pTag);
        }
        tag.put("players", players);
        return tag;
    }

    public static final class AdaptationEntry {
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
