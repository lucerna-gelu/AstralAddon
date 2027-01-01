package com.fly.astraladdon.common.libra;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Per-player karma ledger carried by Libra, tracking per-entity damage ratios and
 * overflow species debts when a judged non-player target's debt exceeded 100%.
 */
public class LibraDebt {

    public static final LibraDebt EMPTY = new LibraDebt(Map.of(), Map.of());

    public static final Codec<LibraDebt> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.DOUBLE)
                    .optionalFieldOf("entity_debts", Map.of()).forGetter(LibraDebt::entityDebts),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.DOUBLE)
                    .optionalFieldOf("species_debts", Map.of()).forGetter(LibraDebt::speciesDebts)
    ).apply(instance, LibraDebt::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, LibraDebt> STREAM_CODEC = StreamCodec.of(
            LibraDebt::write, LibraDebt::read);

    private static final int MAX_TRACKED_ENTITIES = 256;
    private static final double EPSILON = 1.0E-5;

    private final Map<UUID, Double> entityDebts;
    private final Map<ResourceLocation, Double> speciesDebts;

    public LibraDebt(Map<UUID, Double> entityDebts, Map<ResourceLocation, Double> speciesDebts) {
        this.entityDebts = sanitizeEntities(entityDebts);
        this.speciesDebts = sanitizeSpecies(speciesDebts);
    }

    public Map<UUID, Double> entityDebts() {
        return this.entityDebts;
    }

    public Map<ResourceLocation, Double> speciesDebts() {
        return this.speciesDebts;
    }

    public double entityDebt(UUID entityId) {
        return this.entityDebts.getOrDefault(entityId, 0.0);
    }

    public double speciesDebt(EntityType<?> type) {
        return this.speciesDebt(BuiltInRegistries.ENTITY_TYPE.getKey(type));
    }

    public double speciesDebt(ResourceLocation typeId) {
        return this.speciesDebts.getOrDefault(typeId, 0.0);
    }

    public boolean hasEntityDebts() {
        return !this.entityDebts.isEmpty();
    }

    public boolean hasSpeciesDebts() {
        return !this.speciesDebts.isEmpty();
    }

    public boolean isEmpty() {
        return this.entityDebts.isEmpty() && this.speciesDebts.isEmpty();
    }

    public double maxRecordedDebt() {
        double max = 0.0;
        for (double value : this.entityDebts.values()) {
            if (value > max) {
                max = value;
            }
        }
        for (double value : this.speciesDebts.values()) {
            if (value > max) {
                max = value;
            }
        }
        return max;
    }

    public LibraDebt addEntityDebt(UUID entityId, double ratio) {
        if (!Double.isFinite(ratio) || ratio <= EPSILON) return this;
        LinkedHashMap<UUID, Double> next = new LinkedHashMap<>(this.entityDebts);
        Double removed = next.remove(entityId);
        double previous = removed != null ? removed : 0.0;
        next.put(entityId, previous + ratio);
        return new LibraDebt(next, this.speciesDebts);
    }

    public LibraDebt removeEntityDebt(UUID entityId) {
        if (!this.entityDebts.containsKey(entityId)) return this;
        LinkedHashMap<UUID, Double> next = new LinkedHashMap<>(this.entityDebts);
        next.remove(entityId);
        return new LibraDebt(next, this.speciesDebts);
    }

    public LibraDebt subtractEntityDebt(UUID entityId, double amount) {
        double current = this.entityDebts.getOrDefault(entityId, 0.0);
        if (current <= EPSILON || !Double.isFinite(amount) || amount <= EPSILON) return this;
        LinkedHashMap<UUID, Double> next = new LinkedHashMap<>(this.entityDebts);
        double remaining = current - amount;
        if (remaining <= EPSILON) {
            next.remove(entityId);
        } else {
            next.put(entityId, remaining);
        }
        return new LibraDebt(next, this.speciesDebts);
    }

    public LibraDebt addSpeciesDebt(ResourceLocation typeId, double ratio) {
        if (typeId == null || !Double.isFinite(ratio) || ratio <= EPSILON) return this;
        LinkedHashMap<ResourceLocation, Double> next = new LinkedHashMap<>(this.speciesDebts);
        next.merge(typeId, ratio, Double::sum);
        return new LibraDebt(this.entityDebts, next);
    }

    public LibraDebt subtractSpeciesDebt(ResourceLocation typeId, double amount) {
        double current = this.speciesDebts.getOrDefault(typeId, 0.0);
        if (current <= EPSILON || !Double.isFinite(amount) || amount <= EPSILON) return this;
        LinkedHashMap<ResourceLocation, Double> next = new LinkedHashMap<>(this.speciesDebts);
        double remaining = current - amount;
        if (remaining <= EPSILON) {
            next.remove(typeId);
        } else {
            next.put(typeId, remaining);
        }
        return new LibraDebt(this.entityDebts, next);
    }

    private static Map<UUID, Double> sanitizeEntities(Map<UUID, Double> input) {
        if (input == null || input.isEmpty()) return Map.of();
        LinkedHashMap<UUID, Double> cleaned = new LinkedHashMap<>();
        for (Map.Entry<UUID, Double> entry : input.entrySet()) {
            Double value = entry.getValue();
            if (entry.getKey() != null && value != null && Double.isFinite(value) && value > EPSILON) {
                cleaned.put(entry.getKey(), value);
            }
        }
        while (cleaned.size() > MAX_TRACKED_ENTITIES) {
            Iterator<UUID> it = cleaned.keySet().iterator();
            it.next();
            it.remove();
        }
        return cleaned.isEmpty() ? Map.of() : Collections.unmodifiableMap(cleaned);
    }

    private static Map<ResourceLocation, Double> sanitizeSpecies(Map<ResourceLocation, Double> input) {
        if (input == null || input.isEmpty()) return Map.of();
        LinkedHashMap<ResourceLocation, Double> cleaned = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Double> entry : input.entrySet()) {
            Double value = entry.getValue();
            if (entry.getKey() != null && value != null && Double.isFinite(value) && value > EPSILON) {
                cleaned.put(entry.getKey(), value);
            }
        }
        return cleaned.isEmpty() ? Map.of() : Collections.unmodifiableMap(cleaned);
    }

    private static void write(RegistryFriendlyByteBuf buf, LibraDebt state) {
        buf.writeVarInt(state.entityDebts.size());
        for (Map.Entry<UUID, Double> entry : state.entityDebts.entrySet()) {
            buf.writeUUID(entry.getKey());
            buf.writeDouble(entry.getValue());
        }
        buf.writeVarInt(state.speciesDebts.size());
        for (Map.Entry<ResourceLocation, Double> entry : state.speciesDebts.entrySet()) {
            buf.writeResourceLocation(entry.getKey());
            buf.writeDouble(entry.getValue());
        }
    }

    private static LibraDebt read(RegistryFriendlyByteBuf buf) {
        int rawEntityCount = Math.max(0, buf.readVarInt());
        int entityLimit = MAX_TRACKED_ENTITIES * 2;
        Map<UUID, Double> entities = new LinkedHashMap<>(Math.min(rawEntityCount, entityLimit));
        for (int i = 0; i < rawEntityCount; i++) {
            UUID id = buf.readUUID();
            double value = buf.readDouble();
            if (i < entityLimit) {
                entities.put(id, value);
            }
        }
        int rawSpeciesCount = Math.max(0, buf.readVarInt());
        int speciesLimit = 1024;
        Map<ResourceLocation, Double> species = new LinkedHashMap<>(Math.min(rawSpeciesCount, speciesLimit));
        for (int i = 0; i < rawSpeciesCount; i++) {
            ResourceLocation id = buf.readResourceLocation();
            double value = buf.readDouble();
            if (i < speciesLimit) {
                species.put(id, value);
            }
        }
        return new LibraDebt(entities, species);
    }
}
