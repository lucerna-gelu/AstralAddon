package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.attunement.BladeSocket;
import com.fly.astraladdon.common.attunement.BladeCombatStats;
import com.fly.astraladdon.common.item.AstralBladeItem;
import com.fly.astraladdon.common.perk.BladeAttunementPerks;
import com.fly.astraladdon.common.perk.BladePlayerBonuses;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.crystal.CrystalProperty;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AstralBladeBindings extends SavedData {

    private static final Factory<AstralBladeBindings> FACTORY =
            new Factory<>(AstralBladeBindings::new, AstralBladeBindings::load);
    private final Map<UUID, Binding> blades = new HashMap<>();
    // ServerLevel only exposes tracked entities. Keep a reference while the blade is still registered in a hidden chunk.
    private final Map<UUID, WeakReference<AstralBladeEntity>> activeEntities = new HashMap<>();

    public static AstralBladeBindings get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "astraladdon_blade_bindings");
    }

    @Nullable
    public UUID getBlade(UUID ownerId) {
        Binding binding = blades.get(ownerId);
        return binding == null ? null : binding.bladeId();
    }

    @Nullable
    public UUID getStowedItem(UUID ownerId) {
        Binding binding = blades.get(ownerId);
        return binding == null ? null : binding.stowedItem();
    }

    @Nullable
    public AstralBladeEntity getActiveEntity(UUID bladeId) {
        var reference = activeEntities.get(bladeId);
        AstralBladeEntity blade = reference == null ? null : reference.get();
        if (blade == null || blade.isRemoved()) {
            activeEntities.remove(bladeId);
            return null;
        }
        return blade;
    }

    public void trackActiveEntity(AstralBladeEntity blade) {
        activeEntities.put(blade.getUUID(), new WeakReference<>(blade));
    }

    public boolean isCurrentItem(UUID ownerId, UUID itemId) {
        return itemId.equals(getStowedItem(ownerId));
    }

    public boolean bind(UUID ownerId, CrystalAttributesComponent attributes) {
        if (blades.containsKey(ownerId)) {
            return false;
        }
        blades.put(ownerId, new Binding(UUID.randomUUID(), null, attributes, List.of()));
        setDirty();
        return true;
    }

    // Removing the binding also revokes all copies of its stowed item, even in unloaded containers.
    @Nullable
    public UUID unbind(UUID ownerId) {
        Binding previous = blades.remove(ownerId);
        if (previous == null) return null;
        combat.remove(ownerId);
        activeEntities.remove(previous.bladeId());
        setDirty();
        return previous.bladeId();
    }

    public boolean stow(UUID ownerId, UUID bladeId, UUID itemId) {
        Binding binding = blades.get(ownerId);
        if (binding == null || !binding.bladeId().equals(bladeId) || binding.stowedItem() != null) {
            return false;
        }
        blades.put(ownerId, new Binding(bladeId, itemId, binding.attributes(), binding.slots()));
        activeEntities.remove(bladeId);
        setDirty();
        return true;
    }

    public boolean recall(UUID ownerId) {
        UUID token = getStowedItem(ownerId);
        return token != null && release(ownerId, token);
    }

    // A stow token is single-use, including every copy in unloaded containers or other dimensions.
    public boolean release(UUID ownerId, UUID itemId) {
        Binding binding = blades.get(ownerId);
        if (binding == null || !itemId.equals(binding.stowedItem())) {
            return false;
        }
        blades.put(ownerId, new Binding(binding.bladeId(), null, binding.attributes(), binding.slots()));
        setDirty();
        return true;
    }

    public List<BladeSocket> getSlots(UUID ownerId, UUID bladeId) {
        Binding binding = blades.get(ownerId);
        return binding != null && binding.bladeId().equals(bladeId) ? binding.slots() : List.of();
    }

    public CrystalAttributesComponent getAttributes(UUID ownerId, UUID bladeId) {
        Binding binding = blades.get(ownerId);
        return binding != null && binding.bladeId().equals(bladeId) ? binding.attributes() : CrystalAttributesComponent.defaultEmpty();
    }

    public void finishUpgrade(UUID ownerId, CrystalAttributesComponent attributes, @Nullable BladeAttunement expansion) {
        Binding binding = blades.get(ownerId);
        if (binding == null) {
            return;
        }
        List<BladeSocket> slots = new ArrayList<>(binding.slots());
        if (expansion != null) {
            slots.add(new BladeSocket(expansion, false));
        }
        blades.put(ownerId, new Binding(binding.bladeId(), null, attributes, List.copyOf(slots)));
        setDirty();
    }

    // A null property clears only the attributes used by blade combat. Keep the existing item token and sockets.
    public boolean changeCrystal(ServerPlayer owner, @Nullable CrystalProperty property, int tier) {
        UUID id = owner.getUUID();
        Binding binding = blades.get(id);
        if (binding == null) return false;
        var attributes = binding.attributes();
        if (property == null) {
            for (var key : BladeAttunement.crystalProperties()) {
                if (attributes.getAttributeTier(key) > 0) attributes = attributes.setAttributeTier(key, 0);
            }
        } else {
            attributes = attributes.setAttributeTier(property, tier);
        }

        var level = owner.serverLevel();
        if (binding.stowedItem() == null) {
            if (!(level.getEntity(binding.bladeId()) instanceof AstralBladeEntity blade) || blade.isAttuning()) return false;
        } else {
            var inventory = owner.getInventory();
            boolean found = false;
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                var stack = inventory.getItem(i);
                if (AstralBladeItem.isBoundTo(stack, level, id)) {
                    stack.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, attributes);
                    found = true;
                }
            }
            if (!found) return false;
            inventory.setChanged();
        }

        blades.put(id, new Binding(binding.bladeId(), binding.stowedItem(), attributes, binding.slots()));
        setDirty();
        return true;
    }

    public int focusedCount(UUID ownerId) {
        Binding binding = blades.get(ownerId);
        return binding == null ? 0 : BladeSocket.focusedCount(binding.slots());
    }

    public boolean grantEmptySlots(ServerPlayer owner, BladeAttunement star, int count) {
        UUID ownerId = owner.getUUID();
        Binding binding = blades.get(ownerId);
        if (binding == null || binding.stowedItem() != null || count <= 0) return false;
        List<BladeSocket> slots = new ArrayList<>(binding.slots());
        for (int i = 0; i < count; i++) slots.add(new BladeSocket(star, false, true));
        blades.put(ownerId, new Binding(binding.bladeId(), null, binding.attributes(), List.copyOf(slots)));
        setDirty();
        return true;
    }

    // Administrator grants persist on the same blade and do not consume the player's earned capacity.
    // Replacing or clearing attunements leaves paid focus slots in place, ready to be filled again.
    public boolean changeAttunements(ServerPlayer owner, @Nullable BladeAttunement star, boolean replace) {
        UUID ownerId = owner.getUUID();
        Binding binding = blades.get(ownerId);
        if (binding == null || binding.stowedItem() != null) return false;
        List<BladeSocket> slots = new ArrayList<>(binding.slots());
        if (replace) {
            slots.removeIf(BladeSocket::granted);
            slots.replaceAll(slot -> new BladeSocket(slot.star(), false));
        }
        if (star != null && !fillFocusedSlots(slots, star, BladeAttunementPerks.capacity(owner))) {
            slots.add(new BladeSocket(star, true, true));
        }
        blades.put(ownerId, new Binding(binding.bladeId(), null, binding.attributes(), List.copyOf(slots)));
        setDirty();
        return true;
    }

    // All echoes share the owner's equipment lookup and immutable stats during a server tick.
    private final Map<UUID, CachedStats> combat = new HashMap<>();
    private record CachedStats(Binding binding, int tick, int capacity, BladeCombatStats stats) {}

    public void evictCombatCache(UUID ownerId) {
        combat.remove(ownerId);
    }

    public BladeCombatStats combatStats(ServerPlayer owner) {
        UUID id = owner.getUUID();
        Binding binding = blades.get(id);
        int tick = owner.serverLevel().getServer().getTickCount();
        CachedStats last = combat.get(id);
        if (last != null && last.binding == binding && last.tick == tick) return last.stats;
        int capacity = binding == null || binding.slots.isEmpty() ? 0 : BladeAttunementPerks.capacity(owner);
        var bonuses = BladePlayerBonuses.capture(owner);
        BladeCombatStats stats = last != null && last.binding == binding && last.capacity == capacity
                && last.stats.bonuses().equals(bonuses) ? last.stats
                : new BladeCombatStats(binding == null ? CrystalAttributesComponent.defaultEmpty() : binding.attributes,
                        availableSlots(binding, capacity), bonuses);
        combat.put(id, new CachedStats(binding, tick, capacity, stats));
        return stats;
    }

    public List<BladeSocket> availableSlots(ServerPlayer owner) {
        return availableSlots(blades.get(owner.getUUID()), BladeAttunementPerks.capacity(owner));
    }

    private static List<BladeSocket> availableSlots(Binding binding, int remaining) {
        return binding == null ? List.of() : BladeSocket.available(binding.slots(), remaining);
    }

    public boolean canAttune(ServerPlayer owner, BladeAttunement star) {
        return availableSlots(owner).stream().anyMatch(slot -> slot.star() == star && !slot.filled());
    }

    public boolean attune(ServerPlayer owner, BladeAttunement attunement) {
        UUID ownerId = owner.getUUID();
        Binding binding = blades.get(ownerId);
        if (binding == null || binding.stowedItem() != null) {
            return false;
        }
        int capacity = BladeAttunementPerks.capacity(owner);
        List<BladeSocket> slots = new ArrayList<>(binding.slots());
        if (!fillFocusedSlots(slots, attunement, capacity)) {
            return false;
        }
        blades.put(ownerId, new Binding(binding.bladeId(), null, binding.attributes(), List.copyOf(slots)));
        setDirty();
        return true;
    }

    private static boolean fillFocusedSlots(List<BladeSocket> slots, BladeAttunement star, int remaining) {
        boolean found = false;
        for (int i = 0; i < slots.size(); i++) {
            BladeSocket slot = slots.get(i);
            if (!slot.granted() && remaining-- <= 0) continue;
            if (slot.star() == star && !slot.filled()) {
                found = true;
                slots.set(i, new BladeSocket(star, true, slot.granted()));
            }
        }
        return found;
    }

    private static AstralBladeBindings load(CompoundTag tag, HolderLookup.Provider registries) {
        AstralBladeBindings bindings = new AstralBladeBindings();
        for (Tag entry : tag.getList("bindings", Tag.TAG_COMPOUND)) {
            CompoundTag binding = (CompoundTag) entry;
            if (binding.hasUUID("owner") && binding.hasUUID("blade")) {
                UUID stowedItem = binding.hasUUID("stowed_item") ? binding.getUUID("stowed_item") : null;
                var attributes = binding.contains("crystal_attributes")
                        ? CrystalAttributesComponent.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE),
                                binding.get("crystal_attributes")).result().orElseGet(CrystalAttributesComponent::defaultEmpty)
                        : CrystalAttributesComponent.defaultEmpty();
                bindings.blades.put(binding.getUUID("owner"),
                        new Binding(binding.getUUID("blade"), stowedItem, attributes, BladeSocket.read(binding)));
            }
        }
        return bindings;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag bindings = new ListTag();
        blades.forEach((ownerId, binding) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("owner", ownerId);
            entry.putUUID("blade", binding.bladeId());
            if (binding.stowedItem() != null) {
                entry.putUUID("stowed_item", binding.stowedItem());
            }
            BladeSocket.write(entry, binding.slots());
            entry.put("crystal_attributes", CrystalAttributesComponent.CODEC.encodeStart(
                    registries.createSerializationContext(NbtOps.INSTANCE), binding.attributes()).getOrThrow());
            bindings.add(entry);
        });
        tag.put("bindings", bindings);
        return tag;
    }

    private record Binding(UUID bladeId, @Nullable UUID stowedItem, CrystalAttributesComponent attributes,
                           List<BladeSocket> slots) {}
}
