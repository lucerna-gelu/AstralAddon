package com.fly.astraladdon.common.lib;

import com.fly.astraladdon.AstralAddon;
import com.mojang.serialization.Codec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

public final class DataMapsAA {
    private static final Codec<Integer> DRAW_TICKS = Codec.intRange(4, 200);
    public static final DataMapType<Item, Integer> BOW_DRAW_TICKS = DataMapType.builder(
            AstralAddon.key("bow_draw_ticks"), Registries.ITEM, DRAW_TICKS).synced(DRAW_TICKS, false).build();

    private DataMapsAA() {}

    public static void register(RegisterDataMapTypesEvent event) {
        event.register(BOW_DRAW_TICKS);
    }
}
