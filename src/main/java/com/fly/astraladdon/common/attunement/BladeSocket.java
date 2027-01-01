package com.fly.astraladdon.common.attunement;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

public record BladeSocket(BladeAttunement star, boolean filled, boolean granted) {

    public BladeSocket(BladeAttunement star, boolean filled) {
        this(star, filled, false);
    }

    public static int focusedCount(List<BladeSocket> slots) {
        return (int) slots.stream().filter(slot -> !slot.granted()).count();
    }

    // Earned slots retain their insertion order even when empty. Command grants never consume capacity.
    public static List<BladeSocket> available(List<BladeSocket> slots, int capacity) {
        if (capacity >= slots.size()) return slots;
        List<BladeSocket> result = new ArrayList<>();
        for (BladeSocket slot : slots) {
            if (slot.granted() || capacity-- > 0) {
                result.add(slot);
            }
        }
        return result;
    }

    public static List<BladeSocket> read(CompoundTag tag) {
        List<BladeSocket> slots = new ArrayList<>();
        if (!tag.contains("blade_slots", Tag.TAG_LIST)) {
            // Earlier bindings and stowed items contained only fully attuned constellations.
            for (Tag id : tag.getList("attunements", Tag.TAG_STRING)) {
                BladeAttunement star = BladeAttunement.fromId(id.getAsString());
                if (star != null) {
                    slots.add(new BladeSocket(star, true));
                }
            }
        } else {
            for (Tag entry : tag.getList("blade_slots", Tag.TAG_COMPOUND)) {
                CompoundTag slot = (CompoundTag) entry;
                BladeAttunement star = BladeAttunement.fromId(slot.getString("star"));
                if (star != null) {
                    slots.add(new BladeSocket(star, slot.getBoolean("filled"), slot.getBoolean("granted")));
                }
            }
        }
        return List.copyOf(slots);
    }

    public static void write(CompoundTag tag, List<BladeSocket> slots) {
        ListTag list = new ListTag();
        for (BladeSocket slot : slots) {
            CompoundTag entry = new CompoundTag();
            entry.putString("star", slot.star().id().toString());
            entry.putBoolean("filled", slot.filled());
            if (slot.granted()) {
                entry.putBoolean("granted", true);
            }
            list.add(entry);
        }
        tag.put("blade_slots", list);
    }
}
